package sanpi.fashion;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import java.io.IOException;
import java.nio.file.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;
import static sanpi.fashion.PurchaseLedger.Result.*;

public class PurchaseLedgerTest {
    @Rule public TemporaryFolder dir=new TemporaryFolder();
    final UUID owner=UUID.randomUUID();
    private Path folder(){return dir.getRoot().toPath();}
    private PurchaseLedger ledger(){return new PurchaseLedger(folder());}
    private static class Balance implements PurchaseLedger.Points {
        int total=300,calls;
        public int balance(UUID id){return total;}
        public boolean take(UUID id,int price)throws Exception{calls++;total-=price;return true;}
    }
    @Test public void onlyChargeOnceAcrossRestarts()throws Exception{
        Balance b=new Balance();PurchaseLedger a=ledger();
        assertEquals(BOUGHT,a.buy(owner,"帽子",100,b));
        assertEquals(OWNED,ledger().buy(owner,"帽子",100,b));
        assertEquals(LOW,a.buy(owner,"翅膀",300,b));
        assertEquals(200,b.total);assertEquals(1,b.calls);
        assertThrows(IllegalArgumentException.class,()->a.buy(owner,"任意",-2,b));
        assertThrows(UnsupportedOperationException.class,()->a.account(owner).bought.clear());
        assertTrue(a.account(UUID.randomUUID()).bought.isEmpty());
    }
    @Test public void failedProviderOrRejectedPaymentNeverGrants()throws Exception{
        Balance b=new Balance(){public boolean take(UUID id,int n){return false;}};
        PurchaseLedger a=ledger();
        assertEquals(DECLINED,a.buy(owner,"试验",45,b));
        assertTrue(a.account(owner).bought.isEmpty());assertFalse(a.unresolved(owner));
        assertEquals(OFFLINE,a.buy(owner,"试验",45,new Balance(){public int balance(UUID id){throw new IllegalStateException();}}));
        assertTrue(ledger().account(owner).bought.isEmpty());
    }
    @Test public void failedAfterDeductionIsNeverRetried()throws Exception{
        Balance b=new Balance(){public boolean take(UUID id,int n)throws Exception{super.take(id,n);throw new IOException();}};
        PurchaseLedger a=ledger();
        assertEquals(PENDING,a.buy(owner,"皇冠",60,b));
        PurchaseLedger next=ledger();
        assertEquals(PENDING,next.buy(owner,"皇冠",60,b));
        assertEquals(PENDING,next.buy(owner,"背饰",60,b));
        assertTrue(next.account(owner).bought.isEmpty());
        assertThrows(IOException.class,()->next.resolve(owner,UUID.randomUUID(),true));
        UUID order=next.review(owner).number;
        next.resolve(owner,order,true);
        assertEquals(OWNED,ledger().buy(owner,"皇冠",60,b));
        assertThrows(IOException.class,()->next.resolve(owner,order,true));
        assertEquals(1,b.calls);assertEquals(240,b.total);
    }
    @Test public void ambiguousDeclineAndReentryAreProtected()throws Exception{
        PurchaseLedger a=ledger();
        Balance b=new Balance(){public boolean take(UUID id,int n)throws Exception {
            assertEquals(BUSY,a.buy(owner,"重复",5,this));super.take(id,n);return false;
        }};
        assertEquals(PENDING,a.buy(owner,"A",20,b));
        a.resolve(owner,a.review(owner).number,false);
        assertFalse(a.unresolved(owner));assertTrue(ledger().account(owner).bought.isEmpty());
        assertEquals(1,b.calls);
    }
    @Test public void mismatchedAmountOrStaleProviderNeedsReviewWithoutReplay()throws Exception{
        PurchaseLedger a=ledger();
        Balance b=new Balance(){public boolean take(UUID id,int n)throws Exception{
            return super.take(id,n/2);
        }};
        assertEquals(PENDING,a.buy(owner,"wing",100,b));
        assertTrue(a.account(owner).bought.isEmpty());
        assertEquals(100,a.review(owner).price);
        assertEquals(PENDING,ledger().buy(owner,"wing",100,b));
        assertEquals(1,b.calls);
        assertEquals(250,b.total);
    }
    @Test public void staleOrCorruptDataNeverDebits()throws Exception{
        PurchaseLedger a=ledger();Balance b=new Balance();
        a.account(owner);
        assertEquals(BOUGHT,ledger().buy(owner,"A",30,b));
        assertThrows(IOException.class,()->a.buy(owner,"B",70,b));
        Path file=folder().resolve(owner+".dat");byte[] bytes=Files.readAllBytes(file);
        bytes[bytes.length-1]^=1;Files.write(file,bytes);
        assertThrows(IOException.class,()->ledger().buy(owner,"C",45,b));
        assertEquals(1,b.calls);assertEquals(270,b.total);
    }
    @Test public void overlayRestoresTheNewCurrentEquipmentAndNeverMutatesIt(){
        AtomicLong now=new AtomicLong(200);TryOn preview=new TryOn(now::get);
        Map<String,String> worn=new LinkedHashMap<>();worn.put("head","old");
        preview.start(owner,"crown",3,false);
        assertEquals("crown",preview.overlay(owner,owner,worn,n->"head",2).get("preview:shop"));
        assertEquals("old",worn.get("head"));
        assertSame(worn,preview.overlay(owner,UUID.randomUUID(),worn,n->"head",2));
        worn.put("head","new");now.addAndGet(3000);
        assertEquals("new",preview.overlay(owner,owner,worn,n->"head",2).get("head"));
        assertTrue(preview.expire().contains(owner));assertTrue(preview.expire().isEmpty());
        preview.start(owner,"crown",1,true);assertEquals("crown",preview.current(owner,UUID.randomUUID()));
        assertTrue(preview.cancel(owner));assertNull(preview.current(owner,owner));
    }
    @Test public void virtualPiecesNeverBecomeRealItems()throws Exception {
        WardrobeStore s=new WardrobeStore(folder(),null);
        WardrobeStore.Snapshot a=s.load(owner);
        s.change(a,"head",WardrobeStore.Piece.owned("王冠",true),null);
        WardrobeStore.Piece restored=s.load(owner).items.get("head");
        assertEquals("王冠",restored.skin);assertTrue(restored.collection());assertTrue(restored.hidden);
        assertThrows(IllegalStateException.class,restored::copy);
    }
}
