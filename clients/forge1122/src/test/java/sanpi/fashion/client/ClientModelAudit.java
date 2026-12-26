package sanpi.fashion.client;
import java.nio.file.*;
import java.util.*;
/** CPU-only actual-file validation, does not initialize an OpenGL context. */
public final class ClientModelAudit {
    public static void main(String[] args)throws Exception{
        coverageChecks();
        meshChecks();
        Path sample=Paths.get("../../examples/0.10.0/npc/TideKeeper.bbmodel");
        BbRenderable keeper=BbRenderable.read(Files.readAllBytes(sample));
        for (String name : Arrays.asList("greet","NOD","animation.keeper.bow")) {
            NpcAction action=new NpcAction(name,true,1);
            if(!action.advance(keeper,6,0) || !action.advance(keeper,15,.25F) || action.weight<.9F)
                throw new AssertionError("Playback failed "+name);
            if(action.advance(keeper,100,0))throw new AssertionError("Action replayed "+name);
        }
        if(keeper.findClip("missing")!=null)throw new AssertionError("Unknown action");
        System.out.println("TIDE_KEEPER_ACTIONS_OK=3");
        int[] ok={0};List<String> errors=new ArrayList<>();
        try(java.util.stream.Stream<Path> files=Files.walk(Paths.get(args[0]))){files.filter(Files::isRegularFile).filter(p->p.toString().endsWith(".bbmodel")).forEach(p->{try{BbRenderable.read(Files.readAllBytes(p));ok[0]++;}catch(Exception e){errors.add(p.getFileName()+": "+e);}});}
        System.out.println("BBMODEL_OK="+ok[0]+" FAILED="+errors.size());for(String error:errors)System.out.println(error);
        if(!errors.isEmpty())throw new IllegalStateException("Actual BBModel audit failed");
    }
    private static void meshChecks()throws Exception{
        if(!FashionClient.shouldHello(10,false)||!FashionClient.shouldHello(40,false)||!FashionClient.shouldHello(100,false)
                ||FashionClient.shouldHello(40,true)||FashionClient.shouldHello(100,true))throw new AssertionError("catalog retry");
        java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(2,2,java.awt.image.BufferedImage.TYPE_INT_ARGB),"png",out);
        String png=Base64.getEncoder().encodeToString(out.toByteArray());
        String json="{textures:[{source:'data:image/png;base64,"+png+"',uv_width:32,uv_height:16}],"+
            "elements:[{type:'mesh',uuid:'m',origin:[2,5,0],rotation:[0,0,90],"+
            "vertices:{a:[0,0,0],b:[2,0,0],c:[0,1,0]},faces:{f:{vertices:['a','b','c'],uv:{a:[0,0],b:[32,0],c:[0,16]},texture:0}}},"+
            "{type:'cube',uuid:'c',from:[0,0,0],to:[1,1,1],faces:{up:{texture:0,uv:[0,0,1,1]}}}],"+
            "outliner:[{name:'Head',origin:[2,5,0],rotation:[0,0,90],children:['m']},{name:'Body',children:['c']}]}";
        BbRenderable bb=BbRenderable.read(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        PreviewBounds b=bb.previewBounds();
        if(!bb.coveredParts().equals(new HashSet<>(Arrays.asList("head","body")))||
           Math.abs(b.minX+2f/16)>.0001||Math.abs(b.minY-19f/16)>.0001||
           Math.abs(b.maxX)>.0001||Math.abs(b.maxY-24f/16)>.0001)
            throw new AssertionError("transformed mesh / cube bounds and coverage");
        bb.dispose();
        System.out.println("BB_MESH_MIXED_OK=true NESTED_TRANSFORM_OK=true CATALOG_RETRY_OK=true");
    }
    private static void coverageChecks()throws Exception{
        String cube="{\"uuid\":\"c\",\"from\":[0,0,0],\"to\":[1,1,1],\"faces\":{\"north\":{\"texture\":0,\"uv\":[0,0,1,1]}}}";
        String json="{\"textures\":[],\"elements\":["+cube+"],\"outliner\":[{\"name\":\"root\",\"children\":[{\"name\":\"Head\",\"children\":[\"c\"]},{\"name\":\"Body\",\"children\":[]}]}]}";
        BbRenderable model=BbRenderable.read(json.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if(!model.coveredParts().equals(Collections.singleton("head"))||!model.hiddenParts().isEmpty())throw new AssertionError("BB coverage must not change skin flags or include empty bones");
        model=BbRenderable.read(json.replace("\"Head\"","\"left_foreleg\"").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if(!model.coveredParts().equals(Collections.singleton("leftLeg")))throw new AssertionError("BB nested leg geometry not covered");
        model=BbRenderable.read(json.replace("\"Head\"","\"effect\"").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        if(!model.coveredParts().isEmpty())throw new AssertionError("Unknown/effect group must not blanket-hide armor");
        System.out.println("BB_ARMOR_COVERAGE_OK=3 SKIN_FLAGS_UNCHANGED=true");
    }
}
