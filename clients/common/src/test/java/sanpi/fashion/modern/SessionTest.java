package sanpi.fashion.modern;

import static org.junit.Assert.*;
import org.junit.Test;
import java.io.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.TimeUnit;

public class SessionTest {
    private final Object connection = new Object();
    private final UUID backend=UUID.randomUUID(), owner=UUID.randomUUID();
    private final List<byte[]> sent=new ArrayList<>();
    private final List<String> releases=new ArrayList<>();
    private final FashionSession session=new FashionSession(sent::add,releases::add);
    private byte[] data;
    private String hash;
    @FunctionalInterface interface Payload {void write(DataOutputStream out)throws Exception;}

    private static void uuid(DataOutputStream out,UUID id)throws IOException {
        out.writeLong(id.getMostSignificantBits());
        out.writeLong(id.getLeastSignificantBits());
    }
    private void packet(UUID id,int op,Payload p)throws Exception{
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();
        DataOutputStream out=new DataOutputStream(bytes);
        out.writeByte(op);uuid(out,id);p.write(out);
        session.accept(bytes.toByteArray());
    }
    private void skin(DataOutputStream out)throws IOException{
        out.writeUTF("冠");out.writeUTF(hash);out.writeUTF("armour");
    }
    private void chunk(int size,int offset,int first,int length)throws Exception{
        packet(backend,3,out->{
            out.writeUTF(hash);out.writeUTF("armour");
            out.writeInt(size);out.writeInt(offset);out.writeInt(length);out.write(data,first,length);
        });
    }
    private static byte[] twoCubes()throws Exception{
        var bytes=new ByteArrayOutputStream();
        var out=new DataOutputStream(bytes);
        out.writeInt(12);out.writeInt(3);
        out.writeUTF("hideLeftItem");out.writeByte(3);out.writeBoolean(true);
        out.writeUTF("overrideModelHead");out.writeByte(3);out.writeBoolean(true);
        out.writeUTF("hideOverlayArmRight");out.writeByte(3);out.writeBoolean(true);
        out.writeUTF("armourers:head");out.writeBoolean(false);
        out.writeByte(1);out.writeUTF("head.base");out.writeInt(2);
        for(int i=0;i<2;i++) {
            out.writeByte(i);out.writeByte(i);out.writeByte(-9);out.writeByte(0);
            for(int f=0;f<6;f++) out.writeInt(0xf67436ff);
        }
        out.writeInt(0);return bytes.toByteArray();
    }
    private void begin()throws Exception {
        for(int i=0;i<20;i++)session.tick(connection);
        assertEquals(1,sent.size());
        assertArrayEquals(new byte[]{0,0,0,0,3,7},sent.get(0));
        data=twoCubes();
        hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
        packet(backend,5,out->{});
        packet(backend,8,out->{out.writeShort(1);skin(out);out.writeUTF("head");});
        packet(backend,9,out->{out.writeByte(7);out.writeByte(0);out.writeByte(2);});
        assertTrue(session.ready());
    }
    private void show(UUID from)throws Exception{
        packet(from,1,out->{uuid(out,owner);out.writeByte(1);out.writeUTF("preview:shop");skin(out);});
    }
    private Outfit receive()throws Exception{
        show(backend);session.tick(connection);
        assertEquals(0,session.mask(owner));
        assertEquals(2,sent.size());
        try(var in=new DataInputStream(new ByteArrayInputStream(sent.get(1)))){
            assertEquals(2,in.readUnsignedByte());
            assertEquals(backend,new UUID(in.readLong(),in.readLong()));
            assertEquals("冠",in.readUTF());assertEquals(hash,in.readUTF());
        }
        chunk(data.length,0,0,12);
        chunk(data.length,7,12,10); // noncontiguous chunk ignored
        chunk(data.length,12,12,data.length-12);
        long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(5);
        while (session.get(session.find("冠"))==null && System.nanoTime()<until){
            session.tick(connection);
            Thread.sleep(2);
        }
        Outfit result=session.get(session.find("冠"));
        assertNotNull(result);
        return result;
    }
    @Test public void validSplitFrameAndTwoCubeCulling()throws Exception{
        begin();Outfit result=receive();
        assertEquals(1,result.batches.size());
        assertEquals(40*Outfit.STRIDE,result.batches.get(0).vertices().length);
        assertNotNull(result.icon);
        assertEquals(1,session.worn(owner).size());
        assertEquals(1|1<<9|Outfit.HIDE_LEFT,session.mask(owner));
        verifyStatus(true);
        packet(backend,4,out->uuid(out,owner));
        assertEquals(0,session.mask(owner));
        assertTrue(session.worn(owner).isEmpty());
        session.tick(null);
        assertEquals(List.of(hash),releases);
        assertFalse(session.ready());assertNull(session.find("冠"));
    }
    @Test public void foreignOrStaleDescriptorsAndOversizeFramesAreIgnored()throws Exception {
        begin();show(UUID.randomUUID());session.tick(connection);
        assertTrue(session.worn(owner).isEmpty());assertEquals(1,sent.size());
        show(backend);session.tick(connection);
        chunk(Integer.MAX_VALUE,0,0,4);
        chunk(1024,-1,0,8);
        assertNull(session.get(session.find("冠")));
        packet(UUID.randomUUID(),5,out->{});
        show(backend);session.tick(connection);
        assertTrue(session.worn(owner).isEmpty());
        assertFalse(session.ready());
        assertNull(session.find("冠"));
    }
    private void verifyStatus(boolean success)throws Exception {
        assertEquals(3,sent.size());
        try (var in=new DataInputStream(new ByteArrayInputStream(sent.get(2)))) {
            assertEquals(11,in.readUnsignedByte());
            assertEquals(backend,new UUID(in.readLong(),in.readLong()));
            assertEquals("冠",in.readUTF());assertEquals(hash,in.readUTF());
            assertEquals(success,in.readBoolean());assertEquals(0,in.available());
        }
    }
    @Test public void resetDuringParsingDoesNotAcknowledgeOldModel()throws Exception {
        begin();show(backend);session.tick(connection);
        chunk(data.length,0,0,data.length);
        packet(UUID.randomUUID(),5,out->{});
        for(int i=0;i<40;i++){session.tick(connection);Thread.sleep(2);}
        assertEquals(2,sent.size());
        assertFalse(session.ready());
        assertEquals(0,session.mask(owner));
    }
    @Test public void invalidDigestNeverReachesRenderer()throws Exception {
        begin();show(backend);session.tick(connection);data[data.length-10]^=1;
        chunk(data.length,0,0,data.length);
        for(int i=0;i<50;i++){session.tick(connection);Thread.sleep(2);}
        assertNull(session.get(session.find("冠")));
        verifyStatus(false);
    }
    @Test public void itemIconsPreserveStackCountsAndLeaveTooltipSpace()throws Exception {
        begin();receive();
        var sizes=new ArrayList<Integer>();
        var icons=new ChestIcons(new ChestIcons.View(){
            public void fill(int a,int b,int c,int d,int color){}
            public void draw(FashionSession.Skin s,Outfit o,int x,int y,int size){sizes.add(size);}
        },session,33,44,128,222);
        icons.slot(26,36,"冠",1);
        icons.slot(45,36,"冠",16);
        icons.slot(62,36,"unknown",1);
        icons.tooltip();
        assertEquals(List.of(16,96),sizes);
    }
    @Test public void catmullRomMatchesEndpointsAndCurvature() {
        assertEquals(2F,Blockbench.curve(-1,2,7,7,0),.0001F);
        assertEquals(7F,Blockbench.curve(-1,2,7,7,1),.0001F);
        assertEquals(4.6875F,Blockbench.curve(-1,2,7,7,.5F),.0001F);
    }
}
