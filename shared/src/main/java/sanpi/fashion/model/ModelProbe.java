package sanpi.fashion.model;
import java.nio.file.*;
/** Read-only CLI for inspecting actual model attachment ranges. */
public final class ModelProbe {
    public static void main(String[] args)throws Exception{
        ArmourModel m=ArmourModel.read(Files.readAllBytes(Paths.get(args[0])));
        System.out.println("version="+m.version+" type="+m.type+" properties="+m.properties);
        for(ArmourModel.Part p:m.parts){int[] min={999,999,999},max={-999,-999,-999};for(ArmourModel.Cube c:p.cubes){int[] xyz={c.x,c.y,c.z};for(int i=0;i<3;i++){min[i]=Math.min(min[i],xyz[i]);max[i]=Math.max(max[i],xyz[i]);}}
            int visible=0;java.util.Set<Integer> paints=new java.util.HashSet<>();for(ArmourModel.Cube c:p.cubes)for(int paint:c.paints){paints.add(paint);if(paint!=255)visible++;}
            System.out.println(p.name+" cubes="+p.cubes.size()+" min="+java.util.Arrays.toString(min)+" max="+java.util.Arrays.toString(max)+" paints="+paints+" visibleFaces="+visible);}
    }
}
