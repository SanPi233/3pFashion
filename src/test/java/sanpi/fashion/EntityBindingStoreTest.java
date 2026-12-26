package sanpi.fashion;
import org.junit.Test;
import java.nio.file.*;
import java.util.*;
import static org.junit.Assert.*;
public class EntityBindingStoreTest {
    @Test public void bindingsRoundTripAndClearWithoutChangingNames()throws Exception{
        Path dir=Files.createTempDirectory("fashion-entities-");EntityBindingStore store=new EntityBindingStore(dir.resolve("entities.yml"));UUID id=UUID.randomUUID();
        Map<UUID,List<String>> map=new HashMap<>();map.put(id,Arrays.asList("名字 有空格","极光冠"));store.save(map);assertEquals(map,store.load());map.clear();store.save(map);assertTrue(store.load().isEmpty());
    }
    @Test public void malformedExistingBindingIsNotSilentlyOverwritten()throws Exception{
        Path file=Files.createTempFile("fashion-invalid-",".yml");byte[] invalid="version: 9\nentities: []\n".getBytes("UTF-8");Files.write(file,invalid);
        try{new EntityBindingStore(file).load();fail("invalid schema accepted");}catch(java.io.IOException expected){}
        assertArrayEquals(invalid,Files.readAllBytes(file));
    }
}
