package sanpi.fashion.modern;

import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.TimeUnit;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.junit.Before;
import org.junit.Test;
import static org.junit.Assert.*;

/** Real protocol-3 frames and the public example. No game, browser, or live player data. */
public class AnimationTest {
    private final UUID origin=UUID.randomUUID(), first=UUID.randomUUID(), second=UUID.randomUUID();
    private final Object link=new Object();
    private final List<byte[]> sent=new ArrayList<>();
    private final FashionSession session=new FashionSession(sent::add,s->{});
    private byte[] bytes;
    private String hash;
    private final String other="a".repeat(64);

    @FunctionalInterface interface Writer { void write(DataOutputStream out) throws IOException; }
    private static void uuid(DataOutputStream out,UUID value) throws IOException {
        out.writeLong(value.getMostSignificantBits());
        out.writeLong(value.getLeastSignificantBits());
    }
    private void frame(UUID server,int op,Writer writer) throws IOException {
        var b=new ByteArrayOutputStream();
        try (var out=new DataOutputStream(b)) {
            out.writeByte(op);
            uuid(out,server);
            writer.write(out);
        }
        session.accept(b.toByteArray());
    }
    private void skin(DataOutputStream out,String name) throws IOException {
        out.writeUTF(name);
        out.writeUTF(name.equals("Unloaded") ? other : hash);
        out.writeUTF("bbmodel");
    }
    private void equip(UUID who,String slot,String skin) throws IOException {
        frame(origin,1,out->{uuid(out,who);out.writeByte(1);out.writeUTF(slot);skin(out,skin);});
    }
    private void cue(UUID who,String name,int face) throws IOException {
        frame(origin,10,out->{uuid(out,who);out.writeUTF(hash);out.writeUTF(name);out.writeByte(face);});
    }
    private void ticks(int n) { for (int i=0;i<n;i++) session.tick(link); }

    @Before public void join() throws Exception {
        bytes=Files.readAllBytes(Path.of("../../examples/0.10.0/npc/TideKeeper.bbmodel"));
        hash=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        ticks(10);
        frame(origin,5,out->{});
        frame(origin,8,out->{
            out.writeShort(3);
            skin(out,"Keeper");out.writeUTF("body");
            skin(out,"Weapon");out.writeUTF("weapon");
            skin(out,"Unloaded");out.writeUTF("weapon");
        });
        frame(origin,9,out->{out.writeByte(7);out.writeByte(0);out.writeByte(2);});
        equip(first,"entity:0","Keeper");
        ticks(1);
    }
    private Outfit load() throws Exception {
        for (int offset=0; offset<bytes.length;offset+=24000) {
            int start=offset, size=Math.min(24000,bytes.length-offset);
            frame(origin,3,out->{
                out.writeUTF(hash);out.writeUTF("bbmodel");out.writeInt(bytes.length);
                out.writeInt(start);out.writeInt(size);out.write(bytes,start,size);
            });
        }
        long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(6);
        while (session.get(session.find("Keeper"))==null && System.nanoTime()<until) {
            Thread.sleep(5); ticks(1);
        }
        Outfit out=session.get(session.find("Keeper"));
        assertNotNull(out);
        return out;
    }

    @Test public void queuedGreetingStartsAfterDecodeAndNeverLoops() throws Exception {
        cue(first,"GrEeT",1);
        ticks(70);
        assertNull(session.action(first,.4F));
        Outfit model=load();
        var a=session.action(first,.5F);
        assertNotNull(a);
        assertEquals(.025F,a.time(),.0001F);
        assertTrue(a.weight()>0 && a.weight()<1);
        assertNotNull(a.forSkin(hash));
        assertNull(a.forSkin(other));
        assertTrue(model.durations.keySet().containsAll(List.of("greet","animation.keeper.greet","bow","nod","idle")));
        ticks(13);
        assertEquals(1,session.action(first,0).weight(),.0001);
        ticks(30);
        assertTrue(session.action(first,.5F).weight()<.1F);
        ticks(1);
        assertNull(session.action(first,0));
        ticks(80);
        assertNull(session.action(first,0));
    }
    @Test public void twoActorsShareGeometryButNotActionOrTurn() throws Exception {
        Outfit model=load();
        equip(second,"entity:0","Keeper");
        cue(first,"animation.keeper.greet",1);
        cue(second,"NOD",0);
        ticks(10);
        var a=session.action(first,.5F);
        var b=session.action(second,.5F);
        assertEquals("animation.keeper.greet",a.clip());
        assertEquals("nod",b.clip());
        assertEquals(0F,b.turn(),0);
        var aim=a.aim(-8,12,0,0,0,0);
        assertEquals(78,aim.body(),.01);
        assertEquals(12,aim.head(),.01);
        assertEquals(-6,aim.pitch(),.01);
        assertEquals(new NpcPerformance.Aim(12,2,4),b.aim(-8,12,0,12,2,4));
        assertEquals(new NpcPerformance.Aim(12,2,4),a.aim(0,12,0,12,2,4));
        assertEquals(179F,a.aim(.05,0,-1,179,0,0).body(),.001);
        boolean armMoved=false;
        for (var batch:model.batches) {
            var transform=batch.transform();
            Matrix4f rest=transform.pose(.4F,"idle",null);
            Matrix4f wave=transform.pose(.4F,"idle",a);
            Matrix4f nod=transform.pose(.4F,"idle",b);
            if (batch.bone()==Outfit.Bone.RIGHT_ARM) {
                if (!wave.equals(rest,.01F)) armMoved=true;
                assertTrue(nod.equals(rest,.0001F));
            }
            assertTrue(transform.pose(.4F,"idle",null).equals(rest,.0001F));
        }
        assertTrue(armMoved);
        cue(second,"bow",1);
        assertEquals("bow",session.action(second,0).clip());
        assertEquals("animation.keeper.greet",session.action(first,0).clip());
        frame(origin,4,out->uuid(out,first));
        assertNull(session.action(first,0));
        assertNotNull(session.action(second,0));
        session.tick(null);
        assertNull(session.action(second,0));
    }
    @Test public void malformedAndMisdirectedSignalsDoNotInterruptPlayback() throws Exception {
        load();
        cue(first,"greet",1);
        ticks(8);
        cue(first,"unknown",1);
        cue(first,"bow",2);
        cue(first,"x".repeat(97),1);
        cue(second,"bow",1);
        frame(origin,10,out->{uuid(out,first);out.writeUTF(other);out.writeUTF("bow");out.writeBoolean(true);});
        frame(origin,10,out->{uuid(out,first);out.writeUTF(hash);out.writeUTF("bow");out.writeInt(1);});
        frame(UUID.randomUUID(),10,out->{uuid(out,first);out.writeUTF(hash);out.writeUTF("bow");out.writeBoolean(true);});
        assertEquals("greet",session.action(first,0).clip());
        assertEquals(.4F,session.action(first,0).time(),.001);
        assertNull(session.action(second,0));
        equip(first,"preview:shop","Keeper");
        cue(first,"nod",1);
        assertNull(session.action(first,0));
        equip(first,"entity:0","Keeper");
        cue(first,"nod",1);
        frame(UUID.randomUUID(),5,out->{});
        assertNull(session.action(first,0));
    }
    @Test public void staleCueIsDroppedEvenIfDownloadEventuallySucceeds() throws Exception {
        cue(first,"greet",1);
        ticks(201);
        load();
        assertNull(session.action(first,.4F));
    }
    @Test public void offhandAndTrialTakePrecedenceWithoutHidingDuringDownload() throws Exception {
        assertNull(session.held(first,false,"Keeper"));
        assertEquals(0,session.visualMask(first,false));
        load();
        assertEquals("Keeper",session.held(first,false,"Keeper").name());
        assertNull(session.held(first,true,""));
        equip(first,"preview:shop","Weapon");
        assertEquals("Weapon",session.held(first,false,"Keeper").name());
        assertEquals("Weapon",session.held(first,false,"").name());
        equip(first,"off-hand","Weapon");
        assertNull(session.held(first,false,""));
        assertEquals("Weapon",session.held(first,true,"").name());
        equip(first,"off-hand","Unloaded");
        assertNull(session.held(first,true,""));
        assertEquals(0,session.visualMask(first,true));
        session.tick(null);
        assertNull(session.held(first,false,"Keeper"));
    }
    @Test public void firstPersonSleevesReplaceOnlyTheirOwnArmAfterSuccessfulDraw() throws Exception {
        equip(first,"chest","Keeper");
        assertFalse(HandPose.sleeve(session,first,false,false,0,(m,h,p,t)->{fail();return true;}));
        load();
        for (boolean left : new boolean[]{false,true}) {
            var bones=EnumSet.noneOf(Outfit.Bone.class);
            assertTrue(HandPose.sleeve(session,first,left,false,.3F,(model,id,part,pose)->{
                assertEquals(hash,id);
                assertTrue(pose.isFinite());
                bones.add(part.bone());
                return true;
            }));
            assertEquals(EnumSet.of(left?Outfit.Bone.LEFT_ARM:Outfit.Bone.RIGHT_ARM),bones);
            assertFalse(HandPose.sleeve(session,first,left,true,.3F,(model,id,part,pose)->false));
        }
        assertTrue(session.hideItem(first,false,null));
        equip(first,"main-hand","Weapon");
        assertFalse(HandPose.sleeve(session,first,false,false,0,(m,h,p,t)->true));
        assertNull(session.held(first,false,"",false));
        assertEquals("Weapon",session.held(first,false,"",true).name());
        assertFalse(session.hideItem(first,false,session.find("Weapon")));
        assertTrue(session.hideItem(first,false,session.find("Unloaded")));
    }

    @Test public void handMatricesAreMirroredAndReactToSwingEquipUseAndGuard() throws Exception {
        Outfit model=load();
        HandPose grip=model.grip;
        assertNotNull(grip);
        var r=grip.first(false,0,0,0,false);
        var l=grip.first(true,0,0,0,false);
        Vector3f v=new Vector3f(), w=new Vector3f();
        for(var b:model.batches) {
            var rm=new Matrix4f(r).mul(HandPose.assembled(b,0));
            var lm=new Matrix4f(l).mul(HandPose.assembled(b,0));
            for(int i=0;i<b.vertices().length;i+=Outfit.STRIDE) {
                float[] d=b.vertices();
                rm.transformPosition(d[i],d[i+1],d[i+2],v);
                lm.transformPosition(d[i],d[i+1],d[i+2],w);
                assertEquals(v.x,-w.x,.0001);
                assertEquals(v.y,w.y,.0001);
                assertEquals(v.z,w.z,.0001);
                assertTrue(v.z<-.05F && v.isFinite());
            }
        }
        assertFalse(grip.first(false,.32F,0,0,false).equals(r,.001F));
        assertTrue(grip.first(false,0,1,0,false).m31()<r.m31()-.5F);
        assertFalse(grip.first(false,0,0,16,false).equals(r,.001F));
        assertFalse(grip.first(false,0,0,0,true).equals(r,.001F));
        assertTrue(grip.first(false,Float.NaN,0,0,false).isFinite());
        assertEquals(1,HandPose.bowFrame(7));assertEquals(2,HandPose.bowFrame(8));assertEquals(3,HandPose.bowFrame(14));
        assertEquals("run",HandPose.motion(false,true,true));
        assertEquals("sneak",HandPose.motion(true,false,true));
        assertEquals(2,NpcPerformance.wrap(-358),0);
    }
}
