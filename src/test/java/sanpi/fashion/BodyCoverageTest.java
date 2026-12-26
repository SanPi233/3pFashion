package sanpi.fashion;
import org.junit.Test;
import sanpi.fashion.model.*;
import java.util.*;
import static org.junit.Assert.*;
public class BodyCoverageTest {
    private ArmourModel.Part part(String name,boolean populated){ArmourModel.Part p=new ArmourModel.Part();p.name=name;if(populated)p.cubes.add(new ArmourModel.Cube());return p;}
    @Test public void headAndLegsDoNotCoverTorsoOrArms(){
        ArmourModel m=new ArmourModel();m.parts.add(part("armourers:head.base",true));m.parts.add(part("armourers:legs.leftLeg",true));m.parts.add(part("armourers:legs.rightLeg",true));m.parts.add(part("armourers:chest.base",false));
        assertEquals(new HashSet<>(Arrays.asList("head","leftLeg","rightLeg")),BodyCoverage.aw(m));assertTrue(m.properties.isEmpty());
    }
    @Test public void weaponsWingsAndEmptyPartsDoNotHideArmor(){
        ArmourModel m=new ArmourModel();m.parts.add(part("armourers:sword.base",true));m.parts.add(part("armourers:wings.leftWing",true));m.parts.add(part("armourers:head.base",false));assertTrue(BodyCoverage.aw(m).isEmpty());
    }
    @Test public void footAndSkirtUseTheirLegNotTorso(){
        ArmourModel m=new ArmourModel();m.parts.add(part("armourers:feet.leftFoot",true));assertEquals(Collections.singleton("leftLeg"),BodyCoverage.aw(m));m.parts.add(part("armourers:legs.skirt",true));assertEquals(new HashSet<>(Arrays.asList("leftLeg","rightLeg")),BodyCoverage.aw(m));
    }
    @Test public void bbUsesKnownAttachmentBonesNotLooseNameMatching(){
        assertEquals("head",BodyCoverage.bbBone("Head"));assertEquals("leftArm",BodyCoverage.bbBone("left_forearm"));assertEquals("rightLeg",BodyCoverage.bbBone("Right ForeLeg"));assertNull(BodyCoverage.bbBone("head_effect_locator"));assertNull(BodyCoverage.bbBone("root"));
    }
}
