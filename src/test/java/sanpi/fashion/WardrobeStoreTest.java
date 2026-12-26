package sanpi.fashion;

import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import sanpi.fashion.WardrobeStore.Piece;
import sanpi.fashion.WardrobeStore.Snapshot;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public class WardrobeStoreTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();
    private final UUID owner = UUID.randomUUID();
    private Path root() { return folder.getRoot().toPath(); }

    // Use an opaque two-byte item in unit tests. The Paper smoke test covers the real NBT codec.
    private static class Codec implements WardrobeStore.Codec {
        public byte[] encode(ItemStack item) { return new byte[]{(byte)item.getDurability(), (byte)item.getAmount()}; }
        public ItemStack decode(byte[] raw) { return new ItemStack(Material.PAPER,raw[1],raw[0]); }
        public String skin(ItemStack item) { return "skin " + item.getDurability(); }
    }

    private WardrobeStore store() { return new WardrobeStore(root(),new Codec()); }
    private ItemStack item() { return new ItemStack(Material.PAPER,7,(short)42); }

    @Test public void oneItemRoundTripWithHiddenStateAndSafeCopies() throws Exception {
        WardrobeStore store=store();
        ItemStack original=item();
        Snapshot initial=store.load(owner);
        assertTrue(initial.items.isEmpty());
        AtomicInteger handoffs=new AtomicInteger();
        Snapshot first=store.change(initial,"body",store.capture(original),handoffs::incrementAndGet);
        assertEquals(7,original.getAmount());
        assertFalse(first.items.get("body").hidden);
        first.items.get("body").copy().setAmount(22);
        store.change(first,"body",first.items.get("body").toggle(),null);
        Snapshot next=store().load(owner);
        Piece piece=next.items.get("body");
        assertTrue(piece.hidden);
        assertEquals("skin 42",piece.skin);
        assertEquals(1,piece.copy().getAmount());
        assertEquals(42,piece.copy().getDurability());
        assertTrue(store.load(UUID.randomUUID()).items.isEmpty());
        assertThrows(UnsupportedOperationException.class, () -> next.items.clear());
        store.change(next,"body",null,handoffs::incrementAndGet);
        assertTrue(store.load(owner).items.isEmpty());
        assertEquals(2,handoffs.get());
    }

    @Test public void staleSnapshotsAndBrokenFilesCannotTouchInventory() throws Exception {
        WardrobeStore store=store();
        Snapshot empty=store.load(owner);
        Snapshot first=store.change(empty,"head",store.capture(item()),()->{});
        AtomicInteger transfers=new AtomicInteger();
        assertThrows(IOException.class,()->store.change(empty,"back",store.capture(item()),transfers::incrementAndGet));
        Path path=root().resolve(owner+".dat");
        byte[] raw=Files.readAllBytes(path);
        raw[raw.length-1]^=1;
        Files.write(path,raw);
        assertThrows(IOException.class,()->store.load(owner));
        assertThrows(IOException.class,()->store.change(first,"head",null,transfers::incrementAndGet));
        assertArrayEquals(raw,Files.readAllBytes(path));
        assertEquals(0,transfers.get());
    }

    @Test public void failedChecksumStopsBeforeDecodingNbt() throws Exception {
        WardrobeStore original=store();
        original.change(original.load(owner),"head",original.capture(item()),()->{});
        Path path=root().resolve(owner+".dat");
        byte[] raw=Files.readAllBytes(path);
        raw[raw.length-5]^=1;
        Files.write(path,raw);
        WardrobeStore checked=new WardrobeStore(root(),new Codec(){
            public ItemStack decode(byte[] bytes) { throw new AssertionError("Decoded corrupt data"); }
        });
        assertThrows(IOException.class,()->checked.load(owner));
    }

    @Test public void storageLimitDoesNotLoseItemsOrStartAHandoff() throws Exception {
        WardrobeStore large=new WardrobeStore(root(),new Codec(){
            public byte[] encode(ItemStack item) { return java.util.Arrays.copyOf(super.encode(item),131072); }
        });
        Piece piece=large.capture(item());
        Snapshot current=large.load(owner);
        for (int i=0;i<15;i++) current=large.change(current,"slot"+i,piece,()->{});
        Snapshot full=current;
        assertThrows(WardrobeStore.CapacityException.class,
                ()->large.change(full,"extra",piece,()->fail("Cannot accept another item")));
        assertEquals(15,large.load(owner).items.size());
        large.change(full,"slot0",null,()->{});
        assertEquals(14,large.load(owner).items.size());
        assertFalse(Files.exists(root().resolve(owner+".pending")));
    }

    @Test public void foreignOrTruncatedRecordsAreNeverReplacedWithEmptyStock() throws Exception {
        WardrobeStore store=store();
        store.change(store.load(owner),"head",store.capture(item()),()->{});
        UUID other=UUID.randomUUID();
        Path target=root().resolve(other+".dat");
        Files.copy(root().resolve(owner+".dat"),target);
        assertThrows(IOException.class,()->store.load(other));
        Files.write(target,new byte[]{1,2,3});
        assertThrows(IOException.class,()->store.load(other));
        assertEquals(3,Files.size(target));
    }

    @Test public void interruptedHandoffPreservesBothVersionsAndBlocksReplay() throws Exception {
        WardrobeStore store=store();
        Snapshot current=store.change(store.load(owner),"head",store.capture(item()),()->{});
        Path previous=root().resolve(owner+".dat");
        byte[] before=Files.readAllBytes(previous);
        AtomicInteger attempts=new AtomicInteger();
        assertThrows(IllegalStateException.class,()->store.change(current,"head",null,()->{
            attempts.incrementAndGet();
            throw new IllegalStateException("simulated player data write failure");
        }));
        assertArrayEquals(before,Files.readAllBytes(previous));
        assertTrue(Files.exists(root().resolve(owner+".pending")));
        assertThrows(IOException.class,()->store().load(owner));
        assertThrows(IOException.class,()->store.change(current,"head",null,attempts::incrementAndGet));
        assertEquals(1,attempts.get());
    }

    @Test public void rejectedItemsNeverEnterTheStore() {
        WardrobeStore tooBig = new WardrobeStore(root(),new Codec() {
            public byte[] encode(ItemStack ignored) { return new byte[131073]; }
        });
        assertThrows(IOException.class,()->tooBig.capture(item()));
        WardrobeStore changed = new WardrobeStore(root(),new Codec() {
            public ItemStack decode(byte[] raw) { return new ItemStack(Material.PAPER); }
        });
        assertThrows(IOException.class,()->changed.capture(item()));
    }

    @Test public void refusedWritesDoNotStartTransfers() throws Exception {
        Path path=root().resolve("blocked");
        WardrobeStore store=new WardrobeStore(path,new Codec());
        Snapshot start=store.load(owner);
        Files.createFile(path);
        AtomicInteger called=new AtomicInteger();
        assertThrows(IOException.class,()->store.change(start,"body",store.capture(item()),called::incrementAndGet));
        assertEquals(0,called.get());
    }

    @Test public void returnsRequireAnEmptyStorageCell() {
        ItemStack[] contents = new ItemStack[36];
        java.util.Arrays.fill(contents,item());
        PlayerInventory bag=(PlayerInventory)Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class[]{PlayerInventory.class},(proxy, method, args) -> {
                    if ("getStorageContents".equals(method.getName())) return contents;
                    if ("getHeldItemSlot".equals(method.getName())) return 0;
                    throw new AssertionError(method.getName());
                });
        assertEquals(-1,Wardrobe.freeCell(bag));
        contents[32]=new ItemStack(Material.AIR);
        assertEquals(32,Wardrobe.freeCell(bag));
        contents[0]=null;
        assertEquals(32,Wardrobe.freeCell(bag));
        contents[32]=item();
        contents[2]=null;
        assertEquals(2,Wardrobe.freeCell(bag));
        contents[2]=item();
        assertEquals(0,Wardrobe.freeCell(bag));
    }
}
