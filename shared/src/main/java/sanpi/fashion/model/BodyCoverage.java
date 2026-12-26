package sanpi.fashion.model;
import java.util.*;

/** Geometry attachment coverage, independent from the author's vanilla-skin visibility flags. */
public final class BodyCoverage {
    private BodyCoverage(){}
    public static Set<String> aw(ArmourModel model){
        Set<String> result=new LinkedHashSet<>();
        for(ArmourModel.Part part:model.parts){
            if(part.cubes.isEmpty())continue;
            String name=part.name.toLowerCase(Locale.ROOT);
            if(name.contains("head"))result.add("head");
            else if(name.contains("leftarm"))result.add("leftArm");
            else if(name.contains("rightarm"))result.add("rightArm");
            else if(name.contains("leftleg")||name.contains("leftfoot"))result.add("leftLeg");
            else if(name.contains("rightleg")||name.contains("rightfoot"))result.add("rightLeg");
            else if(name.contains("legs.skirt")){result.add("leftLeg");result.add("rightLeg");}
            else if(name.contains("chest")||name.equals("body"))result.add("body");
        }
        return Collections.unmodifiableSet(result);
    }
    public static String bbBone(String name){
        String n=name.toLowerCase(Locale.ROOT).replace("_","").replace(" ","");
        if(n.equals("head"))return "head";
        if(n.equals("body")||n.equals("chest"))return "body";
        if(n.equals("leftarm")||n.equals("leftforearm"))return "leftArm";
        if(n.equals("rightarm")||n.equals("rightforearm"))return "rightArm";
        if(n.equals("leftleg")||n.equals("leftforeleg"))return "leftLeg";
        if(n.equals("rightleg")||n.equals("rightforeleg"))return "rightLeg";
        return null;
    }
}
