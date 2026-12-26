package sanpi.fashion;
import org.junit.Test;
import sanpi.fashion.model.ModelSelection;
import java.util.*;
import static org.junit.Assert.*;
public class ModelSelectionTest {
    @Test public void jwWinsBodyButEffectsStackAndDuplicateNamesDoNot(){
        LinkedHashMap<String,String> source=new LinkedHashMap<>();source.put("main-hand","A");source.put("jw:bag:16","B");source.put("head","B");source.put("api:e1","E1");source.put("api:e2","E2");source.put("api:e3","E3");
        Map<String,String> result=ModelSelection.select(source,n->n.startsWith("E")?"effect":"body",Arrays.asList("jw:*","head","main-hand","api:*"),2);
        assertEquals(Arrays.asList("B","E1","E2"),new ArrayList<>(result.values()));
    }
    @Test public void unknownModelCannotConsumeExclusiveGroup(){
        LinkedHashMap<String,String> source=new LinkedHashMap<>();source.put("head","missing");source.put("main-hand","valid");
        assertEquals(Collections.singletonList("valid"),new ArrayList<>(ModelSelection.select(source,n->n.equals("missing")?null:"body",Collections.emptyList(),2).values()));
    }
}
