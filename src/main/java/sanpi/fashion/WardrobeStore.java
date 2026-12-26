package sanpi.fashion;

import org.bukkit.inventory.ItemStack;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;

/**
 * One local writer, one snapshot per UUID. Never rebuild player items from GUI icons.
 * A pending transaction keeps both sides of an interrupted inventory transfer for review.
 */
final class WardrobeStore {
    private static final int MAGIC = 0x33505701; // 3PW, format 1
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_ITEM = 128 * 1024;
    private static final int MAX_ENTRIES = 128; // includes retired slots

    /** A full but otherwise valid wardrobe can still be emptied. No disk mutation has started. */
    static final class CapacityException extends IOException {
        CapacityException() { super("时装栏容量已满，请先取回物品"); }
    }

    interface Codec {
        byte[] encode(ItemStack item) throws IOException;
        ItemStack decode(byte[] raw) throws IOException;
        String skin(ItemStack item);
    }

    static final class Piece {
        private final ItemStack item;
        private final byte[] raw;
        final String skin;
        final boolean hidden;

        private Piece(ItemStack item, byte[] raw, String skin, boolean hidden) {
            this.item = item;
            this.raw = raw;
            this.skin = skin;
            this.hidden = hidden;
        }

        boolean collection() {return item==null;}
        static Piece owned(String name,boolean hidden) {
            if(name==null || name.trim().isEmpty() || name.length()>512)
                throw new IllegalArgumentException("无效收藏名");
            return new Piece(null,name.getBytes(java.nio.charset.StandardCharsets.UTF_8),name,hidden);
        }
        ItemStack copy() {
            if(collection())throw new IllegalStateException("收藏不可取出为物品");
            return item.clone();
        }
        Piece toggle() { return new Piece(item, raw, skin, !hidden); }
    }

    static final class Snapshot {
        final UUID owner;
        final Map<String, Piece> items;
        private final byte[] baseline;

        private Snapshot(UUID owner, Map<String, Piece> items, byte[] baseline) {
            this.owner = owner;
            this.items = Collections.unmodifiableMap(items);
            this.baseline = baseline;
        }
    }

    private final Path folder;
    private final Codec codec;

    WardrobeStore(Path folder, Codec codec) {
        this.folder = folder;
        this.codec = codec;
    }

    /** Validate a round trip before accepting an item from a player's inventory. */
    Piece capture(ItemStack source) throws IOException {
        ItemStack one = source.clone();
        one.setAmount(1);
        byte[] raw = codec.encode(one);
        if (raw.length == 0 || raw.length > MAX_ITEM) throw new IOException("时装物品过大");
        Piece saved = decode(raw, false);
        if (saved.skin == null || !saved.skin.equals(codec.skin(one)))
            throw new IOException("时装物品还原后标识不一致");
        return saved;
    }

    private Piece decode(byte[] raw, boolean hidden) throws IOException {
        ItemStack item = codec.decode(raw);
        if (item == null || item.getType() == org.bukkit.Material.AIR || item.getAmount() != 1)
            throw new IOException("时装栏单格必须为一件物品");
        return new Piece(item, raw, codec.skin(item), hidden);
    }

    private Path file(UUID id) { return folder.resolve(id + ".dat"); }
    private Path pending(UUID id) { return folder.resolve(id + ".pending"); }

    private byte[] read(UUID id) throws IOException {
        if (!Files.notExists(pending(id), LinkOption.NOFOLLOW_LINKS))
            throw new IOException("有未完成的背包交接，请先核对 " + pending(id));
        Path path = file(id);
        if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) return null;
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) || Files.size(path) > MAX_BYTES)
            throw new IOException("时装栏存档不可用 " + path);
        return Files.readAllBytes(path);
    }

    Snapshot load(UUID id) throws IOException {
        Map<String, Piece> items = new LinkedHashMap<>();
        byte[] raw = read(id);
        if (raw == null) return new Snapshot(id, items, null);
        if (raw.length < 26 || raw.length > MAX_BYTES) throw new IOException("时装栏存档长度异常");
        CRC32 crc = new CRC32();
        crc.update(raw, 0, raw.length - 4);
        if (ByteBuffer.wrap(raw).getInt(raw.length - 4) != (int) crc.getValue())
            throw new IOException("时装栏校验失败");
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(raw, 0, raw.length - 4))) {
            if (in.readInt() != MAGIC || !id.equals(new UUID(in.readLong(), in.readLong())))
                throw new IOException("时装栏存档版本或玩家不匹配");
            int count = in.readUnsignedShort();
            if (count > MAX_ENTRIES) throw new IOException("槽位数量超限");
            for (int i = 0; i < count; i++) {
                String key = in.readUTF();
                int flags = in.readUnsignedByte();
                int length = in.readInt();
                if (!valid(key) || items.containsKey(key) || flags > 3 ||
                    length < 1 || length > MAX_ITEM || length > in.available())
                    throw new IOException("时装槽位记录无效");
                byte[] bytes = new byte[length];
                in.readFully(bytes);
                if ((flags & 2) != 0) {
                    if (length > 2048) throw new IOException("收藏名过长");
                    String name=java.nio.charset.StandardCharsets.UTF_8.newDecoder()
                            .decode(java.nio.ByteBuffer.wrap(bytes)).toString();
                    if (name.trim().isEmpty() || name.length()>512) throw new IOException("无效收藏名");
                    items.put(key,Piece.owned(name,(flags & 1)!=0));
                } else items.put(key, decode(bytes, flags == 1));
            }
            if (in.read() != -1) throw new IOException("时装栏存档含多余数据");
        }
        return new Snapshot(id, items, raw);
    }

    private static boolean valid(String key) {
        return key != null && key.matches("[a-z0-9][a-z0-9_-]{0,31}");
    }

    private byte[] serialize(UUID id, Map<String, Piece> items) throws IOException {
        if (items.size() > MAX_ENTRIES) throw new CapacityException();
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(bytes)) {
            out.writeInt(MAGIC);
            out.writeLong(id.getMostSignificantBits());
            out.writeLong(id.getLeastSignificantBits());
            out.writeShort(items.size());
            for (Map.Entry<String, Piece> entry : items.entrySet()) {
                if (!valid(entry.getKey())) throw new IOException("无效槽位 ID");
                out.writeUTF(entry.getKey());
                Piece piece = entry.getValue();
                out.writeByte((piece.collection()?2:0) | (piece.hidden?1:0));
                out.writeInt(piece.raw.length);
                out.write(piece.raw);
                if (bytes.size() > MAX_BYTES - 4) throw new CapacityException();
            }
            CRC32 crc = new CRC32();
            crc.update(bytes.toByteArray());
            out.writeInt((int) crc.getValue());
        }
        return bytes.toByteArray();
    }

    /**
     * Write and sync the candidate before touching Bukkit. Only visibility edits can skip
     * the inventory handoff. A failed handoff or final rename deliberately keeps .pending.
     */
    Snapshot change(Snapshot old, String key, Piece value, Runnable transfer) throws IOException {
        UUID id = old.owner;
        Map<String, Piece> items = new LinkedHashMap<>(old.items);
        if (value == null) items.remove(key); else items.put(key, value);
        byte[] next = serialize(id, items);
        Files.createDirectories(folder);
        if (!Arrays.equals(read(id), old.baseline)) throw new IOException("时装栏存档已在外部更改");
        Path temp = Files.createTempFile(folder, id + "-", ".tmp");
        try {
            try (FileOutputStream stream = new FileOutputStream(temp.toFile())) {
                stream.write(next);
                stream.getFD().sync();
            }
            if (transfer == null) {
                Files.move(temp, file(id), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } else {
                Files.move(temp, pending(id));
                transfer.run();
                Files.move(pending(id), file(id), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temp);
        }
        return new Snapshot(id, items, next);
    }
}
