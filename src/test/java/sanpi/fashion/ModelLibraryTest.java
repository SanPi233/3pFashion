package sanpi.fashion;
import org.junit.Test;
import java.nio.file.*;
import static org.junit.Assert.*;
public class ModelLibraryTest {
    @Test public void exactSkinNamesAreNotNormalizedOrGuessed()throws Exception{
        ModelLibrary examples=new ModelLibrary(Paths.get("examples/0.10.0/skin-library"));
        assertTrue(examples.errors.toString(),examples.errors.isEmpty());
        assertEquals(3,examples.assets.size());
        assertNotNull(examples.assets.get("AuroraCrown"));
        assertNull(examples.assets.get("auroracrown"));
        assertNull(examples.assets.get(" AuroraCrown"));
        assertNull(examples.assets.get("AuroraCrown.armour"));
        assertEquals("weapon",examples.assets.get("CometBlade").group);
        assertEquals("back",examples.assets.get("TideWings").group);
        String library=System.getProperty("fashion.library");
        if (library!=null) {
            ModelLibrary models=new ModelLibrary(Paths.get(library));
            assertTrue(models.errors.toString(),models.errors.isEmpty());
            assertFalse(models.assets.isEmpty());
            if (System.getProperty("fashion.expectedModels")!=null)
                assertEquals(Integer.getInteger("fashion.expectedModels").intValue(),models.assets.size());
            System.out.println("INDEX_VALIDATED="+models.assets.size()+", EXACT_NBT_NAME=true");
        }
    }

    @Test public void publicNpcDemoExposesFullAndShortClipNames() throws Exception {
        ModelLibrary demo=new ModelLibrary(Paths.get("examples/0.10.0/npc"));
        assertTrue(demo.errors.toString(),demo.errors.isEmpty());
        assertEquals(1,demo.assets.size());
        ModelLibrary.Asset actor=demo.assets.get("TideKeeper");
        assertNotNull(actor);
        for (String name:new String[]{"idle","greet","nod","bow"}) {
            assertTrue(actor.animations.contains(name));
            assertTrue(actor.animations.contains("animation.keeper."+name));
        }
        assertFalse(actor.animations.contains("missing"));
    }
}
