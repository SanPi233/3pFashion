package sanpi.fashion.client;

import io.netty.buffer.Unpooled;
import io.netty.channel.*;
import net.minecraft.client.Minecraft;
import net.minecraft.command.*;
import net.minecraft.network.*;
import net.minecraft.network.play.client.CPacketCustomPayload;
import net.minecraft.network.play.server.SPacketCustomPayload;
import net.minecraft.util.text.TextComponentString;
import net.minecraft.item.ItemStack;
import net.minecraft.client.entity.AbstractClientPlayer;
import net.minecraftforge.client.ClientCommandHandler;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.common.event.FMLInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPreInitializationEvent;
import net.minecraftforge.fml.common.event.FMLPostInitializationEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import java.io.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

@Mod(modid="threepfashion",name="3pFashion",version="0.10.0",acceptedMinecraftVersions="[1.12.2]",clientSideOnly=true,dependencies="after:dragonarmourers;after:dragoncore")
public final class FashionClient {
    static final Logger LOG=LogManager.getLogger("3pFashion");
    static final String CHANNEL="threep_fashion";
    static final class Attachment {
        String slot,name,hash,extension;
        String category="body";
        NpcAction action;
        Attachment(String s,String n,String h,String e){slot=s;name=n;hash=h;extension=e;}
    }
    final Map<UUID,List<Attachment>> wearing=new HashMap<>();
    final Map<String,Renderable> models=new HashMap<>();
    final Map<String,Integer> used=new HashMap<>();
    private UUID backend;
    private Object playerIdentity;
    final Map<String,Attachment> catalog=new HashMap<>();
    int sourceFlags;
    private final Set<String> failed=new HashSet<>(), loading=new HashSet<>();
    private final Deque<Attachment> requests=new ArrayDeque<>();
    private final ExecutorService loader=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"3pFashion-Models");t.setDaemon(true);return t;});
    private Attachment downloading;
    private ByteArrayOutputStream received;
    private int expectedSize,ticks,helloTicks,lastChunkTick;
    private boolean catalogReady;
    private long epoch;
    private NetworkManager network;
    private Object world;
    private Path cache;
    private boolean registered;
    int handshakes,rendered;
    ItemPresentation presentation;
    final ClientOptions options=new ClientOptions();
    boolean presentationReady(){return presentation!=null&&presentation.preview.tooltipRenders>20;}

    @Mod.EventHandler public void preInit(FMLPreInitializationEvent event){options.load(event.getModConfigurationDirectory());presentation=new ItemPresentation(this);MinecraftForge.EVENT_BUS.register(presentation);}
    @Mod.EventHandler public void postInit(FMLPostInitializationEvent event){presentation.installItemRenderers();}

    @Mod.EventHandler public void init(FMLInitializationEvent event){
        cache=new File(Minecraft.getMinecraft().mcDataDir,"threep-fashion/cache").toPath();
        MinecraftForge.EVENT_BUS.register(this);MinecraftForge.EVENT_BUS.register(new FashionRenderer(this));
        ClientCommandHandler.instance.registerCommand(new CommandBase(){
            public String getName(){return "fashionclient";}public String getUsage(ICommandSender s){return "/fashionclient [sync|status|reload]";}
            public int getRequiredPermissionLevel(){return 0;}
            public void execute(net.minecraft.server.MinecraftServer server,ICommandSender sender,String[] args){
                if(args.length>0&&args[0].equals("sync")){helloTicks=0;reset();}
                if(args.length>0&&args[0].equals("reload")){options.load(new File(Minecraft.getMinecraft().mcDataDir,"config"));presentation.preview.clear();}
                sender.sendMessage(new TextComponentString("3pFashion 握手="+handshakes+" 目录="+catalog.size()+" 玩家状态="+wearing.size()+" 模型="+models.size()+" 失败="+failed.size()+" 渲染调用="+rendered));
            }
        });
        LOG.info("Independent fashion module initialized");
    }
    @SubscribeEvent public void tick(TickEvent.ClientTickEvent event){
        if(event.phase!=TickEvent.Phase.END)return;ticks++;
        Minecraft mc=Minecraft.getMinecraft();NetworkManager current=mc.getConnection()==null?null:mc.getConnection().getNetworkManager();
        if(current!=network){network=current;registered=false;world=null;playerIdentity=null;helloTicks=0;reset();}
        if(network==null)return;
        Channel channel=network.channel();
        final NetworkManager capturedManager=network;
        if(channel.pipeline().get("threep_fashion_receiver")==null){
            channel.eventLoop().execute(()->{if(channel.pipeline().get("threep_fashion_receiver")==null)channel.pipeline().addBefore("packet_handler","threep_fashion_receiver",new ChannelDuplexHandler(){
                @Override public void channelRead(ChannelHandlerContext ctx,Object packet)throws Exception{
                    if(packet instanceof SPacketCustomPayload){SPacketCustomPayload p=(SPacketCustomPayload)packet;if(CHANNEL.equals(p.getChannelName())){
                        PacketBuffer b=p.getBufferData();if(b.readableBytes()<=32766){byte[] data=new byte[b.readableBytes()];b.getBytes(b.readerIndex(),data);mc.addScheduledTask(()->{if(network==capturedManager)receive(data);});}
                    }}super.channelRead(ctx,packet);
                }
            });});
        }
        if(mc.world!=world){world=mc.world;helloTicks=0;reset();}
        if(mc.player!=playerIdentity){playerIdentity=mc.player;helloTicks=0;reset();}
        if(mc.player==null||mc.world==null)return;
        if(!registered){sendRaw("REGISTER",CHANNEL.getBytes(java.nio.charset.StandardCharsets.UTF_8));registered=true;}
        // A repeated hello resets both transfer queues. Stop retries after the server completed the catalog.
        helloTicks++;if(shouldHello(helloTicks,catalogReady))send(sanpi.fashion.model.FashionCapabilities::hello);
        if(ticks%100==0)trimModels();
        if(downloading!=null&&ticks-lastChunkTick>600){LOG.warn("Model transfer timeout: {}",downloading.name);loading.remove(downloading.hash);failed.add(downloading.hash);downloading=null;received=null;}
        pump();
    }
    static boolean shouldHello(int elapsed,boolean ready){return !ready&&(elapsed==10||elapsed==40||elapsed==100);}
    private void reset(){epoch++;backend=null;catalogReady=false;wearing.clear();catalog.clear();sourceFlags=0;requests.clear();loading.clear();failed.clear();downloading=null;received=null;for(Renderable model:models.values())model.dispose();models.clear();used.clear();if(presentation!=null)presentation.preview.clear();}
    NpcAction advance(List<Attachment> list,float partial){
        for(Attachment a:list){
            if(a.action==null)continue;
            Renderable model=models.get(a.hash);
            if(model instanceof BbRenderable&&a.action.advance((BbRenderable)model,ticks,partial))return a.action;
            if(model!=null||a.action.expired(ticks))a.action=null;
        }
        return null;
    }
    private void receive(byte[] bytes){
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes))){
            int op=in.readUnsignedByte();
            UUID incoming=new UUID(in.readLong(),in.readLong());if(op!=5&&!incoming.equals(backend))return;
            if(op==5){reset();backend=incoming;handshakes++;LOG.info("Fashion server handshake received backend={}",backend);}
            else if(op==8){int count=in.readUnsignedShort();if(count>40)throw new IOException("catalog batch limit");for(int i=0;i<count;i++){String name=in.readUTF(),hash=in.readUTF(),ext=in.readUTF(),category=in.readUTF();if(!hash.matches("[0-9a-f]{64}")||!Arrays.asList("armour","dragonarmourers","bbmodel").contains(ext))throw new IOException("invalid catalog asset");Attachment a=new Attachment("item",name,hash,ext);a.category=category;catalog.put(name,a);}}
            else if(op==9){sourceFlags=in.readUnsignedByte();int count=in.readUnsignedByte();if(count>32)throw new IOException("priority limit");for(int i=0;i<count;i++)in.readUTF();in.readUnsignedByte();catalogReady=true;presentation.installItemRenderers();LOG.info("Fashion catalog ready: {} models",catalog.size());}
            else if(op==1){UUID uuid=new UUID(in.readLong(),in.readLong());int count=in.readUnsignedByte();if(count>32)throw new IOException("attachments limit");
                List<Attachment> list=new ArrayList<>();for(int i=0;i<count;i++){Attachment a=new Attachment(in.readUTF(),in.readUTF(),in.readUTF(),in.readUTF());
                    if(!a.hash.matches("[0-9a-f]{64}")||!Arrays.asList("armour","dragonarmourers","bbmodel").contains(a.extension))throw new IOException("invalid asset metadata");list.add(a);}
                wearing.put(uuid,list);for(Attachment a:list)ensure(a);
            }else if(op==10){
                UUID id=new UUID(in.readLong(),in.readLong());
                String hash=in.readUTF(),clip=in.readUTF();
                boolean face=in.readBoolean();
                List<Attachment> list=wearing.get(id);
                if(list==null||clip.isEmpty()||clip.length()>96||in.available()!=0)return;
                for(Attachment a:list)if(a.slot.startsWith("entity:")&&a.hash.equals(hash)&&"bbmodel".equals(a.extension)){
                    Renderable loaded=models.get(hash);
                    if(loaded instanceof BbRenderable&&((BbRenderable)loaded).findClip(clip)==null)return;
                    for(Attachment other:list)other.action=null;
                    a.action=new NpcAction(clip,face,ticks);
                    break;
                }
            }else if(op==4){wearing.remove(new UUID(in.readLong(),in.readLong()));}
            else if(op==3){String hash=in.readUTF(),ext=in.readUTF();int total=in.readInt(),offset=in.readInt(),length=in.readInt();
                if(downloading==null||!hash.equals(downloading.hash))return;
                if(!ext.equals(downloading.extension)||total<1||total>16*1024*1024||length<1||length>24000||in.available()!=length)throw new IOException("invalid asset chunk");
                if(offset==0){received=new ByteArrayOutputStream();expectedSize=total;}
                if(received==null||offset!=received.size()||total!=expectedSize||offset+length>total)throw new IOException("nonsequential asset chunk");
                byte[] part=new byte[length];in.readFully(part);received.write(part);lastChunkTick=ticks;
                if(received.size()==total){Attachment a=downloading;byte[] raw=received.toByteArray();
                    if(!hash(raw).equals(a.hash))throw new IOException("asset hash mismatch");
                    downloading=null;received=null;decode(a,raw,true);
                }
            }
        }catch(Exception e){LOG.warn("Fashion protocol error",e);if(bytes.length==0||bytes[0]!=3)return;if(downloading!=null){failed.add(downloading.hash);loading.remove(downloading.hash);}downloading=null;received=null;}
    }
    Attachment forItem(ItemStack stack){
        if(stack==null||stack.isEmpty()||!stack.hasTagCompound()||!stack.getTagCompound().hasKey("skin",8))return null;
        Attachment asset=catalog.get(stack.getTagCompound().getString("skin"));if(asset!=null)ensure(asset);return asset;
    }
    Renderable itemModel(ItemStack stack){Attachment a=forItem(stack);return a==null?null:model(a.hash);}
    Renderable model(String hash){Renderable model=models.get(hash);if(model!=null)used.put(hash,ticks);return model;}
    private void trimModels(){
        Set<String> pinned=new HashSet<>();for(List<Attachment> list:wearing.values())for(Attachment a:list)pinned.add(a.hash);
        List<String> ordered=new ArrayList<>(models.keySet());ordered.sort(Comparator.comparingInt(h->used.getOrDefault(h,0)));
        for(String hash:ordered){if(models.size()<=48)break;if(pinned.contains(hash))continue;Renderable removed=models.remove(hash);if(removed!=null)removed.dispose();used.remove(hash);presentation.preview.evict(hash);}
    }
    void prioritize(ItemStack stack){Attachment a=forItem(stack);if(a!=null&&requests.remove(a))requests.addFirst(a);}
    List<Attachment> attachmentsFor(AbstractClientPlayer player){
        return wearing.get(player.getUniqueID());
    }
    List<Attachment> attachmentsFor(net.minecraft.entity.EntityLivingBase entity){return wearing.get(entity.getUniqueID());}
    private void addLive(List<Attachment> list,Set<String> used,String slot,ItemStack item){Attachment a=forItem(item);if(a!=null&&used.add(a.hash))list.add(new Attachment(slot,a.name,a.hash,a.extension));}
    private void ensure(Attachment a){
        if(models.containsKey(a.hash)||failed.contains(a.hash)||!loading.add(a.hash))return;
        Path path=cache.resolve(a.hash+"."+a.extension);
        if(Files.isRegularFile(path)){
            try{if(Files.size(path)<=16*1024*1024){byte[] raw=Files.readAllBytes(path);if(hash(raw).equals(a.hash)){decode(a,raw,false);return;}}}catch(Exception e){LOG.warn("Fashion cache unreadable: {}",a.name);}
        }
        requests.add(a);
    }
    private void pump(){if(backend==null||downloading!=null||requests.isEmpty())return;downloading=requests.remove();lastChunkTick=ticks;Attachment a=downloading;send(out->{out.writeByte(2);out.writeLong(backend.getMostSignificantBits());out.writeLong(backend.getLeastSignificantBits());out.writeUTF(a.name);out.writeUTF(a.hash);});}
    private void decode(Attachment a,byte[] bytes,boolean save){long generation=epoch;
        loader.submit(()->{try{
            Renderable renderable=a.extension.equals("bbmodel")?BbRenderable.read(bytes):AwRenderable.read(bytes);
            if(save){Files.createDirectories(cache);Path tmp=Files.createTempFile(cache,a.hash,".part");try{Files.write(tmp,bytes);Files.move(tmp,cache.resolve(a.hash+"."+a.extension),StandardCopyOption.REPLACE_EXISTING);}finally{Files.deleteIfExists(tmp);}}
            Minecraft.getMinecraft().addScheduledTask(()->{if(generation!=epoch){renderable.dispose();return;}Renderable previous=models.put(a.hash,renderable);if(previous!=null)previous.dispose();used.put(a.hash,ticks);loading.remove(a.hash);LOG.info("Fashion decoded: {} ({})",a.name,a.extension);});
        }catch(Exception e){Minecraft.getMinecraft().addScheduledTask(()->{if(generation!=epoch)return;loading.remove(a.hash);failed.add(a.hash);LOG.warn("Fashion decode failed: "+a.name,e);});}});
    }
    interface Writer{void write(DataOutputStream out)throws IOException;}
    private void send(Writer action){try{ByteArrayOutputStream b=new ByteArrayOutputStream();action.write(new DataOutputStream(b));sendRaw(CHANNEL,b.toByteArray());}catch(IOException e){LOG.warn("Fashion send error",e);}}
    private void sendRaw(String channel,byte[] bytes){if(network!=null&&network.isChannelOpen())network.sendPacket(new CPacketCustomPayload(channel,new PacketBuffer(Unpooled.wrappedBuffer(bytes))));}
    private static String hash(byte[] bytes)throws Exception{StringBuilder s=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(bytes))s.append(String.format("%02x",b&255));return s.toString();}
}
