package sanpi.fashion;
import org.junit.Test;
import sanpi.fashion.model.ArmourModel;
import java.nio.file.*;
import java.util.*;
import static org.junit.Assert.*;
public class ArmourLibraryTest {
    @Test public void readsActualLibrary() throws Exception {
        String dir=System.getProperty("fashion.library","examples/0.10.0/skin-library");
        List<String> failures=new ArrayList<>();int[] counts={0};
        try(java.util.stream.Stream<Path> files=Files.walk(Paths.get(dir))){files.filter(Files::isRegularFile).filter(p->p.toString().endsWith(".armour")||p.toString().endsWith(".dragonarmourers")).forEach(p->{try{ArmourModel m=ArmourModel.read(Files.readAllBytes(p));assertFalse(m.parts.isEmpty());counts[0]++;}catch(Exception e){failures.add(p.getFileName()+": "+e.getMessage());}});}
        System.out.println("AW parsed="+counts[0]+" failures="+failures.size());for(String failure:failures)System.out.println(failure);
        assertTrue("No readable actual AW files", counts[0]>0);
        assertTrue("Unreadable actual AW files: "+failures, failures.isEmpty());
    }
    @Test public void rejectsTruncatedInput() {try{ArmourModel.read(new byte[]{0,0,0,13});fail("truncated model");}catch(java.io.IOException expected){}}
}
