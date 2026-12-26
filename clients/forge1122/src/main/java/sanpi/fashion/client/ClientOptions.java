package sanpi.fashion.client;
import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;

/** Local presentation settings, with exact skin-name overrides. */
final class ClientOptions {
    boolean icons=true,held=true,ground=true,tooltip=true;
    JsonObject root;
    void load(File configDir){
        Path file=new File(configDir,"threep-fashion.json").toPath();
        try{
            if(Files.exists(file))try(Reader r=Files.newBufferedReader(file,StandardCharsets.UTF_8)){root=new JsonParser().parse(r).getAsJsonObject();}
            else {root=new JsonObject();root.addProperty("inventoryIcons",true);root.addProperty("heldModels",true);root.addProperty("droppedModels",true);root.addProperty("tooltipPreview",true);root.addProperty("meshToon",true);root.addProperty("meshSkinning",true);root.addProperty("hairPhysics",true);
                JsonObject hand=new JsonObject();hand.addProperty("scale",.45);hand.addProperty("x",0);hand.addProperty("y",.2);hand.addProperty("z",0);hand.addProperty("yaw",25);hand.addProperty("pitch",0);hand.addProperty("roll",0);
                root.add("hand",hand);JsonObject dropped=new JsonParser().parse(hand.toString()).getAsJsonObject();dropped.addProperty("scale",.5);dropped.addProperty("yaw",0);root.add("ground",dropped);root.add("models",new JsonObject());
                Files.createDirectories(file.getParent());try(Writer w=Files.newBufferedWriter(file,StandardCharsets.UTF_8)){new GsonBuilder().setPrettyPrinting().create().toJson(root,w);}}
            icons=flag("inventoryIcons");held=flag("heldModels");ground=flag("droppedModels");tooltip=flag("tooltipPreview");ToonPass.enabled=flag("meshToon");BbRenderable.skinning=flag("meshSkinning");HairMotion.enabled=flag("hairPhysics");
        }catch(Exception e){root=new JsonObject();FashionClient.LOG.warn("Client presentation config invalid; using defaults",e);}
    }
    private boolean flag(String key){return !root.has(key)||root.get(key).getAsBoolean();}
    float value(String skin,String context,String key,float fallback){
        JsonObject section=root.has(context)&&root.get(context).isJsonObject()?root.getAsJsonObject(context):null;
        if(root.has("models")&&root.get("models").isJsonObject()){JsonObject models=root.getAsJsonObject("models");if(models.has(skin)&&models.get(skin).isJsonObject()){JsonObject model=models.getAsJsonObject(skin);if(model.has(context)&&model.get(context).isJsonObject())section=model.getAsJsonObject(context);}}
        try{float f=section!=null&&section.has(key)?section.get(key).getAsFloat():fallback;if(!Float.isFinite(f))return fallback;return Math.max(-360,Math.min(360,f));}catch(Exception e){return fallback;}
    }
}
