package sanpi.fashion;
import com.google.gson.*;
import java.io.*;
import java.util.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import sanpi.fashion.model.*;
import static org.junit.Assert.*;

public class SkinRigTest{
    @Rule public TemporaryFolder tmp=new TemporaryFolder();
    static final String DOC=BbMeshTest.DOC.replace("name:'Head'","uuid:'h',name:'Head'")
        .replace("['m']","['m',{uuid:'t',children:[]}]")
        .replace("type:'mesh'","type:'mesh',skin:{bones:['h','t'],weights:{a:[1,0],b:[0.5,0.5],c:[0,1],d:[0,1]}}")
        .replace("{textures","{setting:{meshRig:{version:1,drivers:{t:{type:'hair',stage:1,strength:0.8}}}},textures");
    static SkinRig parse(String text)throws Exception{
        JsonObject f=new JsonParser().parse(text).getAsJsonObject();
        return SkinRig.read(f,BbMesh.readModel(f));
    }
    @Test public void reorderedUvCornersKeepOriginalWeights()throws Exception{
        SkinRig rig=parse(DOC);
        assertEquals(1,rig.drivers.get("t").stage);
        assertEquals(.8f,rig.drivers.get("t").strength,0);
        assertArrayEquals(new float[]{1,0,.5f,.5f,0,1,0,1},rig.skins.get("m").weights,0);
        BbMesh m=BbMeshTest.parse(DOC).get("m");
        assertArrayEquals(new int[]{0,1,2,0,2,3},m.indices.get(0));
        assertArrayEquals(new int[]{0,2,3},m.indices.get(1));
        assertNull(parse(BbMeshTest.DOC));
    }
    private void reject(String text)throws Exception{
        try{parse(text);fail("bad skin");}catch(IOException expected){assertTrue(expected.getMessage().contains("skin"));}
    }
    @Test public void invalidVertexWeightsAreRejected()throws Exception{
        reject(DOC.replace("a:[1,0]","z:[1,0]"));
        reject(DOC.replace("a:[1,0]","a:[0,0]"));
        reject(DOC.replace("a:[1,0]","a:[-0.1,1.1]"));
        reject(DOC.replace("a:[1,0]","a:[1e999,0]"));
        reject(DOC.replace("a:[1,0]","a:[0.3]"));
        reject(DOC.replace("a:[1,0]","a:[0.8,0.4]"));
    }
    @Test public void invalidDriversAndBonesAreRejected()throws Exception{
        reject(DOC.replace("strength:0.8","strength:3"));
        reject(DOC.replace("stage:1","stage:3"));
        reject(DOC.replace("stage:1","stage:0.5"));
        reject(DOC.replace("type:'hair'","type:'unknown'"));
        reject(DOC.replace("drivers:{t:","drivers:{u:"));
        reject(DOC.replace("bones:['h','t']","bones:['h','h']"));
        reject(DOC.replace("bones:['h','t']","bones:['h','z']"));
        reject(DOC.replace("uuid:'t'","uuid:'t',visibility:false"));
        reject(DOC.replace("version:1","version:9"));
    }
    @Test public void rigidClientsCanUseFallbackAndBadAssetsStayOut()throws Exception{
        Path root=tmp.getRoot().toPath();
        Files.write(root.resolve("ok.bbmodel"),DOC.getBytes(StandardCharsets.UTF_8));
        Files.write(root.resolve("broken.bbmodel"),DOC.replace("a:[1,0]","a:[0,0]").getBytes(StandardCharsets.UTF_8));
        ModelLibrary models=new ModelLibrary(root);
        assertEquals(1,models.assets.size());assertEquals(1,models.errors.size());
        assertTrue(models.assets.get("ok").supportedBy(1));assertFalse(models.assets.get("ok").supportedBy(0));
    }
}
