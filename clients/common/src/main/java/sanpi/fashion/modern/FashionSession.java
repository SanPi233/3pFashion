package sanpi.fashion.modern;

import sanpi.fashion.model.FashionCapabilities;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** All mutable session state belongs to the game thread. The decoder owns only one bounded payload. */
public final class FashionSession {
    public record Skin(String name, String hash, String ext) {}
    public record Worn(String slot, Skin skin) {}
    private record Download(Skin skin, byte[] data) {}
    private static final int MAX_BYTES = 16 << 20, MAX_CACHE = 96 << 20;
    private final Consumer<byte[]> send;
    private final Consumer<String> release;
    private final Map<String,Skin> catalog = new HashMap<>();
    private final Map<String,String> categories = new HashMap<>();
    private final Map<UUID,NpcPerformance> actions = new HashMap<>();
    private int sources;
    private final Map<UUID,List<Worn>> worn = new HashMap<>();
    private final Set<String> broken = new HashSet<>();
    private final LinkedHashMap<String,Outfit> models = new LinkedHashMap<>(16, .75F, true);
    private UUID backend;
    private Object connection;
    private int age, nextHello, received, timeout, weight;
    private boolean ready;
    private Download download;
    private Skin pending;
    private CompletableFuture<Outfit> parsing;
    private Skin decoding;
    private boolean cancelled;

    public FashionSession(Consumer<byte[]> send, Consumer<String> release) {
        this.send = send;
        this.release = release;
    }

    public boolean ready() { return ready; }
    public List<Worn> worn(UUID id) { return worn.getOrDefault(id, List.of()); }
    public Skin find(String name) { return catalog.get(name); }
    public Outfit get(Skin skin) { return skin == null ? null : models.get(skin.hash); }
    public NpcPerformance.Frame action(UUID owner, float partial) {
        NpcPerformance current = actions.get(owner);
        return current == null ? null : current.frame(age,partial);
    }

    public boolean weapon(Worn piece) {
        return "weapon".equals(categories.get(piece.skin.name));
    }

    /** Resolve the visible weapon independently of a physical ItemStack. A shop preview may have none. */
    public Skin held(UUID owner, boolean offHand, String itemTag) {
        return held(owner,offHand,itemTag,!itemTag.isEmpty());
    }
    public Skin held(UUID owner, boolean offHand, String itemTag, boolean hasItem) {
        if (!ready) return null;
        Skin tagged = (sources & (offHand ? 2 : 1)) != 0 ? find(itemTag) : null;
        Skin chosen = tagged;
        for (Worn piece : worn(owner)) {
            if (piece.slot.startsWith("entity:") || !weapon(piece)
                    || piece.slot.equals("off-hand") != offHand) continue;
            // The presented stack can change before the next server equipment scan.
            if (piece.slot.equals("main-hand") && (!hasItem || tagged!=null && !piece.skin.equals(tagged))) continue;
            chosen = piece.skin;
            break;
        }
        if (chosen == null) return null;
        if (get(chosen) != null) return chosen;
        request(chosen);
        return null;
    }

    /** Suppress the original item, but never suppress a weapon that replaces its own vanilla item. */
    boolean hideItem(UUID owner, boolean left, Skin replacement) {
        int bit = left ? Outfit.HIDE_LEFT : Outfit.HIDE_RIGHT;
        for (Worn piece : worn(owner)) {
            if (replacement!=null && replacement.hash.equals(piece.skin.hash) && weapon(piece)) continue;
            Outfit model = get(piece.skin);
            if (model!=null && (model.mask & bit)!=0) return true;
        }
        return false;
    }

    /** Hide a vanilla third-person item only once the replacement is drawable. */
    public int visualMask(UUID owner, boolean mainLeft) {
        int result = mask(owner);
        for (Worn piece : worn(owner)) {
            Outfit model = get(piece.skin);
            if (model == null || !weapon(piece) || model.grip == null) continue;
            boolean left = mainLeft != piece.slot.equals("off-hand");
            result |= left ? Outfit.HIDE_LEFT : Outfit.HIDE_RIGHT;
        }
        return result;
    }

    /** A missing or still downloading replacement must never hide the original player. */
    public int mask(UUID owner) {
        int result=0;
        for (Worn piece : worn(owner)) {
            Outfit model=get(piece.skin);
            if (model!=null) result |= model.mask;
        }
        return result;
    }

    private void reset(UUID next) {
        catalog.clear();
        worn.clear();
        categories.clear();
        actions.clear();
        sources = 0;
        broken.clear();
        pending = null;
        download = null;
        ready = false;
        cancelled = parsing != null;
        backend = next;
        for (String hash : models.keySet()) release.accept(hash);
        models.clear();
        weight = 0;
    }

    public void tick(Object current) {
        if (current != connection) {
            reset(null);
            connection = current;
            age = 0;
            nextHello = 8;
        }
        if (parsing != null && parsing.isDone()) {
            try {
                Outfit outfit = parsing.join();
                if (!cancelled) {
                    models.put(decoding.hash, outfit);
                    weight += outfit.bytes;
                    while (models.size() > 128 || weight > MAX_CACHE && models.size() > 1) {
                        String oldest = models.keySet().iterator().next();
                        weight -= models.remove(oldest).bytes;
                        release.accept(oldest);
                    }
                }
            } catch (RuntimeException error) {
                if (!cancelled) {
                    broken.add(decoding.hash);
                    System.err.println("[3pFashion] Invalid model " + decoding.hash + ": " +
                            (error.getCause() == null ? error : error.getCause()).getClass().getSimpleName());
                }
            }
            if (!cancelled) report(decoding,models.containsKey(decoding.hash));
            parsing = null;
            decoding = null;
            cancelled = false;
        }
        if (current == null) return;
        age++;
        if (!actions.isEmpty()) actions.values().removeIf(action ->
                broken.contains(action.hash()) || !action.advance(models.get(action.hash()),age));
        if (!ready && age >= nextHello) {
            // Servers without 3pFashion should not receive a continuous stream of handshakes.
            nextHello = age + (age < 200 ? 50 : 1200);
            send.accept(new byte[]{0,0,0,0,(byte)FashionCapabilities.PROTOCOL,
                    FashionCapabilities.BB_MESH | FashionCapabilities.NPC_ACTION | FashionCapabilities.DECODE_STATUS});
        }
        if (pending != null && age > timeout) {
            pending = null;
            download = null;
        }
        if (!ready || pending != null || parsing != null) return;
        for (List<Worn> pieces : worn.values()) {
            for (Worn piece : pieces) if (request(piece.skin)) return;
        }
    }

    /** Report only after checksum AND geometry/icon decoding, never on receipt of a chunk. */
    private void report(Skin skin, boolean success) {
        if (backend==null || !skin.equals(catalog.get(skin.name))) return;
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(11);
            out.writeLong(backend.getMostSignificantBits());
            out.writeLong(backend.getLeastSignificantBits());
            out.writeUTF(skin.name);
            out.writeUTF(skin.hash);
            out.writeBoolean(success);
            send.accept(bytes.toByteArray());
        } catch (IOException ignored) { /* no acknowledgement means the shop cannot debit */ }
    }

    public boolean request(Skin skin) {
        if (skin == null || !ready || pending != null || parsing != null || models.containsKey(skin.hash)
                || broken.contains(skin.hash) || !skin.equals(catalog.get(skin.name))) return false;
        try {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(buffer);
            out.writeByte(2);
            out.writeLong(backend.getMostSignificantBits());
            out.writeLong(backend.getLeastSignificantBits());
            out.writeUTF(skin.name);
            out.writeUTF(skin.hash);
            pending = skin;
            timeout = age + 300;
            send.accept(buffer.toByteArray());
            return true;
        } catch (IOException impossible) { throw new IllegalStateException(impossible); }
    }

    private static UUID uuid(DataInputStream in) throws IOException {
        return new UUID(in.readLong(), in.readLong());
    }
    private static Skin skin(DataInputStream in) throws IOException {
        Skin s = new Skin(in.readUTF(), in.readUTF(), in.readUTF());
        if (s.name.isEmpty() || s.name.length() > 512 || !s.hash.matches("[a-f0-9]{64}") ||
                !Set.of("armour","dragonarmourers","bbmodel").contains(s.ext)) throw new IOException("Bad model descriptor");
        return s;
    }

    public void accept(byte[] frame) {
        if (frame.length < 17 || frame.length > 32767) return;
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(frame))) {
            int op = in.readUnsignedByte();
            UUID origin = uuid(in);
            if (op == 5) {
                reset(origin);
                nextHello = age + 120;
                return;
            }
            if (!origin.equals(backend)) return;
            switch (op) {
                case 8 -> {
                    int count = in.readUnsignedShort();
                    if (count > 40 || catalog.size() + count > 16384) return;
                    Map<String,Skin> batch = new HashMap<>();
                    Map<String,String> groups = new HashMap<>();
                    for (int i=0; i<count; i++) {
                        Skin s = skin(in);
                        String category = in.readUTF();
                        if (category.length()>128) return;
                        batch.put(s.name, s);
                        groups.put(s.name,category);
                    }
                    if (in.available()!=0 || ready) return;
                    catalog.putAll(batch);
                    categories.putAll(groups);
                }
                case 9 -> {
                    sources = in.available() == 0 ? 7 : in.readUnsignedByte();
                    ready = true;
                }
                case 1 -> {
                    UUID entity = uuid(in);
                    int count = in.readUnsignedByte();
                    if (count > 32 || worn.size() >= 4096 && !worn.containsKey(entity)) return;
                    List<Worn> next = new ArrayList<>();
                    for (int i=0; i<count; i++) {
                        String slot = in.readUTF();
                        Skin s = skin(in);
                        if (slot.length() <= 128 && s.equals(catalog.get(s.name))) next.add(new Worn(slot, s));
                    }
                    if (in.available()!=0) return;
                    NpcPerformance playing = actions.get(entity);
                    if (playing != null && !attached(next,playing.hash())) actions.remove(entity);
                    if (next.isEmpty()) worn.remove(entity);
                    else worn.put(entity, List.copyOf(next));
                }
                case 4 -> {
                    UUID entity = uuid(in);
                    if (in.available()!=0) return;
                    worn.remove(entity);
                    actions.remove(entity);
                }
                case 10 -> {
                    UUID entity = uuid(in);
                    String hash = in.readUTF(), clip = in.readUTF();
                    int face = in.readUnsignedByte();
                    if (!ready || in.available()!=0 || face>1 || clip.isEmpty() || clip.length()>96
                            || hash.length()!=64 || broken.contains(hash) || !attached(worn(entity),hash)) return;
                    NpcPerformance next = new NpcPerformance(hash,clip,face==1,age);
                    if (next.advance(models.get(hash),age)) actions.put(entity,next);
                }
                case 3 -> chunk(in);
                default -> { /* extension for a different client capability */ }
            }
        } catch (IOException ignored) { /* ignore incomplete and corrupt frames */ }
    }

    private static boolean attached(List<Worn> pieces,String hash) {
        for (Worn piece : pieces) if (piece.slot.startsWith("entity:") &&
                piece.skin.ext.equals("bbmodel") && piece.skin.hash.equals(hash)) return true;
        return false;
    }

    private void chunk(DataInputStream in) throws IOException {
        if (pending == null || !pending.hash.equals(in.readUTF()) || !pending.ext.equals(in.readUTF())) return;
        int size = in.readInt(), offset = in.readInt(), length = in.readInt();
        if (size < 1 || size > MAX_BYTES || length < 1 || length != in.available() ||
                offset < 0 || offset > size - length) return;
        if (offset == 0 && download == null) {
            download = new Download(pending, new byte[size]);
            received = 0;
        }
        if (download == null || size != download.data.length || offset != received) return;
        in.readFully(download.data, offset, length);
        received += length;
        timeout = age + 300;
        if (received < size) return;
        Download copy = download;
        decoding = pending;
        pending = null;
        download = null;
        parsing = CompletableFuture.supplyAsync(() -> {
            try {
                String hash = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(copy.data));
                if (!hash.equals(copy.skin.hash)) throw new IOException("Model checksum mismatch");
                return Outfit.decode(copy.skin.ext, copy.data);
            } catch (Exception e) { throw new java.util.concurrent.CompletionException(e); }
        });
    }
}
