package sanpi.fashion;
import com.google.gson.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import sanpi.fashion.model.*;
import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static org.junit.Assert.*;

public class BbMeshTest {
    @Rule public TemporaryFolder files=new TemporaryFolder();
    static final String DOC="{textures:[{},{}],elements:[{type:'mesh',uuid:'m',origin:[1,2,3],rotation:[0,0,45],"+
        "vertices:{a:[0,0,0],b:[1,0,0],c:[1,1,0],d:[0,1,0]},"+
        "faces:{quad:{vertices:['a','c','b','d'],texture:0,uv:{a:[0,0],b:[1,0],c:[1,1],d:[0,1]}},"+
        "tri:{vertices:['a','c','d'],texture:1,uv:{a:[8,9],c:[9,9],d:[8,10]}},"+
        "edge:{vertices:['b','d']},off:{vertices:['a','c','d'],texture:null}}}],"+
        "outliner:[{name:'Head',children:['m']}]}";
    static Map<String,BbMesh> parse(String source)throws Exception{
        return BbMesh.readModel(new JsonParser().parse(source).getAsJsonObject());
    }
    @Test public void cornersAndUvFollowTheCorrectedPerimeter() throws Exception {
        BbMesh m=parse(DOC).get("m");
        assertEquals(2,m.batches.size());
        assertEquals(45,m.rotation[2],0);
        assertArrayEquals(new float[]{1,2,3,0,0, 2,2,3,1,0, 2,3,3,1,1,
                                      1,2,3,0,0, 2,3,3,1,1, 1,3,3,0,1},m.batches.get(0),0);
        assertEquals(8,m.batches.get(1)[3],0);
        assertEquals(15,m.batches.get(1).length);
        assertEquals(45,parse(DOC.replace("texture:1","texture:0")).get("m").batches.get(0).length);
        assertEquals(3,parse(DOC.replace("'a','c','b','d'","'b','a','c','d'")).get("m").batches.get(0)[1],0);
        assertTrue(parse(DOC.replace("name:'Head'","visibility:false")).isEmpty());
    }
    private void invalid(String json) throws Exception {
        try {parse(json);fail("Invalid input accepted");}
        catch(IOException expected){assertTrue(expected.getMessage().contains("mesh"));}
    }
    @Test public void rejectsMalformedGeometry()throws Exception{
        invalid(DOC.replace("'a','c','b','d'","'a','b','x'"));
        invalid(DOC.replace("texture:1","texture:2"));
        invalid(DOC.replace("type:'mesh'","type:'mesh',toonOutline:'invalid'"));
        invalid(DOC.replace("elements:[","elements:[{type:'cube',uuid:'m'},"));
        invalid(DOC.replace("a:[8,9]","a:[9]"));
        invalid(DOC.replace("a:[8,9]","a:[1e999,1]"));
        invalid(DOC.replace("'a','c','b','d'","'a','b','c','d','d'"));
        invalid(DOC.replace("['m']","[]"));
        invalid(DOC.replace("['m']","['m','m']"));
        invalid(DOC.replace("texture:1","texture:false").replace("texture:0","texture:null"));
        invalid(DOC.replace("texture:1","texture:false").replace("'a','c','b','d'","'a','a','a'"));
    }
    @Test public void handshakeAndLibraryFilter()throws Exception{
        ByteArrayOutputStream b=new ByteArrayOutputStream();
        FashionCapabilities.hello(new DataOutputStream(b));
        assertArrayEquals(new byte[]{0,0,0,0,3,3},b.toByteArray());
        DataInputStream in=new DataInputStream(new ByteArrayInputStream(b.toByteArray()));
        assertEquals(0,in.readByte());assertEquals(3,in.readInt());
        int flags=FashionCapabilities.readFlags(in);
        assertEquals(3,flags);
        assertEquals(1,FashionCapabilities.readFlags(new DataInputStream(new ByteArrayInputStream(new byte[]{1}))));
        assertEquals(0,FashionCapabilities.readFlags(in));
        assertEquals(0,FashionCapabilities.readFlags(new DataInputStream(new ByteArrayInputStream(new byte[]{(byte)128}))));
        Path root=files.getRoot().toPath();
        Files.write(root.resolve("old.bbmodel"),"{elements:[],outliner:[]}".getBytes(StandardCharsets.UTF_8));
        Files.write(root.resolve("new.bbmodel"),DOC.getBytes(StandardCharsets.UTF_8));
        Files.write(root.resolve("bad.bbmodel"),DOC.replace("texture:0","texture:2").getBytes(StandardCharsets.UTF_8));
        ModelLibrary library=new ModelLibrary(root);
        assertEquals(1,library.errors.size());
        assertEquals(2,library.assets.size());
        assertTrue(library.assets.get("old").supportedBy(0));
        assertTrue(library.assets.get("old").supportedBy(flags));
        assertFalse(library.assets.get("new").supportedBy(0));
        assertTrue(library.assets.get("new").supportedBy(flags));
    }
    @Test public void regressionLibrary()throws Exception{
        String dir=System.getProperty("fashion.library","examples/0.10.0/skin-library");
        for(ModelLibrary.Asset a:new ModelLibrary(Paths.get(dir)).assets.values())assertTrue(a.name,a.supportedBy(0));
    }
}
