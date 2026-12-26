package sanpi.fashion;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.inventory.ItemStack;
import org.bukkit.command.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.event.*;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import sanpi.fashion.model.ModelSelection;
import sanpi.fashion.model.FashionCapabilities;
import sanpi.fashion.api.*;

public final class FashionPlugin extends JavaPlugin implements Listener,PluginMessageListener {
    public static final String CHANNEL="threep_fashion";
    private String channel=CHANNEL;
    private ModelLibrary library;
    private EquipmentReader equipment;
    private Wardrobe wardrobe;
    FashionShop shop;
    LegacyRules legacy=new LegacyRules();
    private LegacyMigration migration;
    private final Map<UUID,Viewer> viewers=new HashMap<>();
    private final Set<String> missing=new HashSet<>();
    private final CitizensBridge citizens=new CitizensBridge();
    private final NpcRules npcRules=new NpcRules();
    private final VisitTracker visits=new VisitTracker();
    private Map<UUID,CitizensBridge.Entry> active=Collections.emptyMap();
    private static long now(){return System.nanoTime()/1000000L;}
    private int clock;
    private final UUID backendSession=UUID.randomUUID();
    private final Map<UUID,Map<String,String>> observed=new HashMap<>(),effective=new HashMap<>();
    private final Map<UUID,List<String>> entityOverrides=new HashMap<>();
    private EntityBindingStore entityBindingStore;
    private final Map<String,List<String>> entityRules=new LinkedHashMap<>();
    private org.bukkit.configuration.file.YamlConfiguration modelConfig,entityConfig,language;
    private final List<String> defaultOrder=Arrays.asList("wardrobe:*","jw:*","head","chest","legs","feet","main-hand","off-hand","api:*");
    private static final class Transfer {ModelLibrary.Asset asset;int offset;Transfer(ModelLibrary.Asset a){asset=a;}}
    private static final class Viewer {
        final Map<UUID,Long> clicks=new HashMap<>();
        UUID world;int lastHello=-1000;int flags;
        final Map<UUID,String> signatures=new HashMap<>();
        final Deque<Transfer> transfers=new ArrayDeque<>();
        final Map<String,Boolean> decoded=new HashMap<>();
        void resetCatalog(){signatures.clear();transfers.clear();decoded.clear();}
    }
    @Override public void onEnable(){
        saveDefaultConfig();migration=new LegacyMigration(this);try{equipment=new EquipmentReader(this);if(equipment.platform.modern())channel="threep:fashion";entityBindingStore=new EntityBindingStore(new File(getDataFolder(),"entity-bindings.yml").toPath());entityOverrides.putAll(entityBindingStore.load());loadLibrary();}catch(Exception e){getLogger().log(java.util.logging.Level.SEVERE,"时装初始化失败",e);Bukkit.getPluginManager().disablePlugin(this);return;}
        getServer().getMessenger().registerOutgoingPluginChannel(this,channel);
        getServer().getMessenger().registerIncomingPluginChannel(this,channel,this);
        getServer().getPluginManager().registerEvents(this,this);
        getServer().getPluginManager().registerEvents(wardrobe.menu,this);
        getServer().getPluginManager().registerEvents(shop.menu,this);
        getServer().getServicesManager().register(FashionAPI.class,new FashionAPI(this),this,org.bukkit.plugin.ServicePriority.Normal);
        getServer().getScheduler().runTaskTimer(this,this::tick,1,1);
        getLogger().info("独立时装测试版已启用，模型="+library.assets.size()+"，旧 Lore 规则="+legacy.lore.size());
    }
    @Override public void onDisable(){
        if(shop!=null)shop.menu.closeAll();
        if(wardrobe!=null)wardrobe.disable();
        viewers.clear();observed.clear();effective.clear();
    }
    private YamlConfiguration readYaml(String name)throws Exception{
        YamlConfiguration cfg=new YamlConfiguration();
        cfg.load(new File(getDataFolder(),name));
        return cfg;
    }
    void refresh()throws Exception{
        loadLibrary();
        for(Player p:Bukkit.getOnlinePlayers()){
            Viewer viewer=viewers.get(p.getUniqueId());
            if(viewer==null)continue;
            viewer.resetCatalog();
            send(p,out->out.writeByte(5));sendCatalog(p);
        }
    }
    private void loadLibrary()throws Exception{
        for(String resource:Arrays.asList("models.yml","entities.yml","lang.yml","npc.yml","wardrobe.yml","shop.yml","migration.yml"))
            if(!new File(getDataFolder(),resource).exists())saveResource(resource,false);
        // Stage all inputs first. Invalid layouts must not close the old view or clear valid items.
        WardrobeLayout layout=WardrobeLayout.load(new File(getDataFolder(),"wardrobe.yml"));
        YamlConfiguration cfg=readYaml("config.yml"),models=readYaml("models.yml"),
                entities=readYaml("entities.yml"),messages=readYaml("lang.yml"),npcs=readYaml("npc.yml");
        String configured=cfg.getString("library","skin-library");
        if(configured.trim().isEmpty())throw new IOException("模型库路径不能为空");
        Path path=Paths.get(configured);
        if("skin-library".equals(configured))path=Files.createDirectories(getDataFolder().toPath().resolve(configured));
        ModelLibrary next=new ModelLibrary(path);
        LegacyRules nextLegacy=migration.merge(next);
        ShopCatalog catalog=new ShopCatalog(readYaml("shop.yml"),next.assets.keySet(),nextLegacy.prices);
        if(shop!=null&&shop.ledger.busy())throw new IllegalStateException("请在订单处理结束后重载");
        if(wardrobe==null){
            WardrobeStore store=new WardrobeStore(getDataFolder().toPath().resolve("wardrobe"),equipment.platform.modern()?new PlatformItems.PaperCodec(equipment):new WardrobeItemCodec(equipment));
            wardrobe=new Wardrobe(this,store,layout);
        }else wardrobe.reload(layout);
        reloadConfig();
        library=next;legacy=nextLegacy;missing.clear();
        modelConfig=models;entityConfig=entities;language=messages;
        entityRules.clear();entityRules.putAll(legacy.entities);for(Map<?,?> rule:entityConfig.getMapList("rules")){
            Object name=rule.get("name"),skins=rule.get("skins");if(!(name instanceof String)||!(skins instanceof List))continue;
            List<String> list=new ArrayList<>();for(Object skin:(List<?>)skins){if(skin instanceof String&&library.assets.containsKey(skin))list.add((String)skin);else getLogger().warning("实体规则模型不存在："+name+" -> "+skin);}
            entityRules.put(normalName((String)name),list);
        }
        if(shop==null)shop=new FashionShop(this,wardrobe,catalog);else shop.reset(catalog);
        for (String key:catalog.missing) if(!"AuroraCrown".equals(key))getLogger().warning("未上架缺失模型 "+key);
        npcRules.load(npcs,getLogger());
        observed.clear();effective.clear();
        for(String error:library.errors)getLogger().warning(error);
        getLogger().info("时装资源索引：可读="+library.assets.size()+"，错误="+library.errors.size());
    }
    @EventHandler public void quit(PlayerQuitEvent e){UUID uuid=e.getPlayer().getUniqueId();wardrobe.quit(uuid);shop.quit(uuid);visits.retain(uuid,Collections.emptySet(),now());viewers.remove(uuid);observed.remove(uuid);effective.remove(uuid);}
    @Override public void onPluginMessageReceived(String channel,Player player,byte[] bytes){
        if (!this.channel.equals(channel)) return;
        try(DataInputStream in=new DataInputStream(new ByteArrayInputStream(bytes))){
            int op=in.readUnsignedByte();
            if(op==0){if(in.readInt()!=FashionCapabilities.PROTOCOL)return;Viewer viewer=viewers.computeIfAbsent(player.getUniqueId(),id->new Viewer());
                if(clock-viewer.lastHello<10)return;viewer.lastHello=clock;viewer.flags=FashionCapabilities.readFlags(in);viewer.resetCatalog();viewer.world=player.getWorld().getUID();send(player,out->out.writeByte(5));sendCatalog(player);
                if(getConfig().getBoolean("log.handshake",false))getLogger().info("时装客户端握手："+player.getName());
            }else if(op==2){Viewer viewer=viewers.get(player.getUniqueId());if(viewer==null||viewer.transfers.size()>=8)return;
                if(in.readLong()!=backendSession.getMostSignificantBits()||in.readLong()!=backendSession.getLeastSignificantBits())return;
                String name=in.readUTF(),hash=in.readUTF();ModelLibrary.Asset a=library.assets.get(name);if(a==null||!a.supportedBy(viewer.flags)||!a.hash.equals(hash))return;
                for(Transfer transfer:viewer.transfers)if(transfer.asset.hash.equals(hash))return;
                viewer.transfers.add(new Transfer(a));
            }else if(op==11 && bytes.length<=1700) {
                UUID id=player.getUniqueId();
                Viewer viewer=viewers.get(id);
                if(viewer==null||(viewer.flags&FashionCapabilities.DECODE_STATUS)==0)return;
                if(in.readLong()!=backendSession.getMostSignificantBits()||in.readLong()!=backendSession.getLeastSignificantBits())return;
                ModelLibrary.Asset a=library.assets.get(in.readUTF());
                if(a==null||!a.supportedBy(viewer.flags)||!a.hash.equals(in.readUTF())||in.available()!=1)return;
                int status=in.readUnsignedByte();
                if(status>1)return;
                // A client can only block its own purchase. Price, ownership and debit stay authoritative here.
                viewer.decoded.put(a.hash,status==1);
                if(status==0) {
                    ModelLibrary.Asset preview=library.assets.get(shop.preview.current(id,id));
                    if(preview!=null && a.hash.equals(preview.hash)){
                        shop.cancel(player,false);
                        shop.reject(player,"broken","&c这件时装无法显示，请联系管理员。");
                    }
                }
            }
        }catch(IOException e){getLogger().fine("忽略无效时装消息："+player.getUniqueId());}
    }
    private void tick(){
        clock++;
        if(clock%5==0)shop.tick();
        if(clock%200==0)visits.prune(now());
        int period=Math.max(1,getConfig().getInt("scan-ticks",5));
        if(clock%period==0){
            boolean entities=getConfig().getBoolean("entities.enabled",true);
            active=entities?citizens.snapshot(getLogger()):Collections.emptyMap();
            Map<UUID,Map<String,String>> all=new HashMap<>();
            for(Player p:Bukkit.getOnlinePlayers())if(!active.containsKey(p.getUniqueId()))all.put(p.getUniqueId(),selected(p));
            for(Player viewer:Bukkit.getOnlinePlayers()){Viewer state=viewers.get(viewer.getUniqueId());if(state==null)continue;
                if(!viewer.getWorld().getUID().equals(state.world)){state.world=viewer.getWorld().getUID();state.resetCatalog();send(viewer,out->out.writeByte(5));sendCatalog(viewer);}
                Set<UUID> seen=new HashSet<>();double range=Math.max(16,getConfig().getDouble("view-distance",96));
                for(Player target:Bukkit.getOnlinePlayers()){
                    if(active.containsKey(target.getUniqueId())||target.getWorld()!=viewer.getWorld()||!viewer.canSee(target)||target.getLocation().distanceSquared(viewer.getLocation())>range*range)continue;
                    UUID uuid=target.getUniqueId();seen.add(uuid);
                    Map<String,ModelLibrary.Asset> selected=new LinkedHashMap<>();Set<String> names=new HashSet<>();
                    Map<String,String> viewed=all.get(uuid);
                    if(shop.preview.current(uuid,viewer.getUniqueId())!=null)
                        viewed=shop.preview.overlay(uuid,viewer.getUniqueId(),viewed,this::category,maxEffects());
                    for(Map.Entry<String,String> e:viewed.entrySet()){
                        ModelLibrary.Asset a=library.assets.get(e.getValue());
                        if(a==null){if(missing.add(e.getValue()))getLogger().warning("skin模型不存在：'"+e.getValue()+"'，玩家="+target.getName()+"，来源="+e.getKey());continue;}
                        if(a.supportedBy(state.flags)&&names.add(a.name)&&selected.size()<32)selected.put(e.getKey(),a);
                    }
                    StringBuilder sig=new StringBuilder();selected.forEach((slot,a)->sig.append(slot).append('\0').append(a.hash).append('\0'));
                    if(!sig.toString().equals(state.signatures.get(uuid))){
                        send(viewer,out->{out.writeByte(1);out.writeLong(uuid.getMostSignificantBits());out.writeLong(uuid.getLeastSignificantBits());out.writeByte(selected.size());
                            for(Map.Entry<String,ModelLibrary.Asset> e:selected.entrySet()){
                                // Protocol 3 AW clients recognize the left hand by this exact wire key.
                                out.writeUTF(ModelSelection.isOffHand(e.getKey())?"off-hand":e.getKey());
                                out.writeUTF(e.getValue().name);out.writeUTF(e.getValue().hash);out.writeUTF(e.getValue().extension);}});
                        state.signatures.put(uuid,sig.toString());
                    }
                }
                Set<UUID> present=new HashSet<>();
                long timestamp=now();
                if(entities){
                    Location here=viewer.getLocation();
                    for(CitizensBridge.Entry npc:active.values()){
                        LivingEntity entity=npc.entity;
                        if(entity.getWorld()!=viewer.getWorld()||entity==viewer||
                            (entity instanceof Player&&!viewer.canSee((Player)entity)))continue;
                        double distance=here.distanceSquared(entity.getLocation());
                        if(distance>range*range)continue;
                        NpcRules.Rule rule=npcRules.find(npc.id,npc.name);
                        List<String> names=namesFor(entity,npc,rule);
                        if(names==null||names.isEmpty())continue;
                        Map<String,String> picked=attachEntity(viewer,state,entity,names,seen);
                        if(rule==null||rule.greet.isEmpty()||!actions(state)||picked.isEmpty())continue;
                        String hash=actionHash(picked,rule.greet);
                        if(hash==null)continue;
                        present.add(npc.persistent);
                        boolean visible=distance<=rule.leave*rule.leave+4*rule.leave+4 &&
                            !viewer.isDead()&&viewer.getGameMode()!=GameMode.SPECTATOR &&
                            (!rule.sight||viewer.hasLineOfSight(entity));
                        VisitTracker.Event event=visits.update(viewer.getUniqueId(),npc.persistent,distance,
                            rule.enter,rule.leave,visible,timestamp,rule.cooldown);
                        if(event==VisitTracker.Event.ENTER)signal(viewer,entity,hash,rule.greet,rule.face);
                        if(event==VisitTracker.Event.LEAVE&&!rule.goodbye.isEmpty()){
                            String bye=actionHash(picked,rule.goodbye);
                            if(bye!=null)signal(viewer,entity,bye,rule.goodbye,rule.face);
                        }
                    }
                    for(Entity entity:viewer.getNearbyEntities(range,range,range)){
                        if(!(entity instanceof LivingEntity)||entity instanceof Player||entity.isDead()||
                           active.containsKey(entity.getUniqueId())||entity.getLocation().distanceSquared(here)>range*range)continue;
                        List<String> names=namesFor(entity,null,null);
                        if(names!=null&&!names.isEmpty())attachEntity(viewer,state,entity,names,seen);
                    }
                }
                visits.retain(viewer.getUniqueId(),present,timestamp);
                state.clicks.values().removeIf(until->timestamp>=until);
                for(UUID old:new HashSet<>(state.signatures.keySet()))if(!seen.contains(old)){send(viewer,out->{out.writeByte(4);out.writeLong(old.getMostSignificantBits());out.writeLong(old.getLeastSignificantBits());});state.signatures.remove(old);}
            }
        }
        for(Player player:Bukkit.getOnlinePlayers()){
            Viewer viewer=viewers.get(player.getUniqueId());if(viewer==null)continue;
            for(int n=0;n<2&&!viewer.transfers.isEmpty();n++){
                Transfer t=viewer.transfers.peek();int size=Math.min(24000,t.asset.bytes.length-t.offset),offset=t.offset;
                send(player,out->{out.writeByte(3);out.writeUTF(t.asset.hash);out.writeUTF(t.asset.extension);out.writeInt(t.asset.bytes.length);out.writeInt(offset);out.writeInt(size);out.write(t.asset.bytes,offset,size);});
                t.offset+=size;if(t.offset>=t.asset.bytes.length)viewer.transfers.remove();
            }
        }
    }
    private List<String> namesFor(Entity entity,CitizensBridge.Entry npc,NpcRules.Rule rule){
        List<String> list=entityOverrides.get(entity.getUniqueId());
        if(list==null&&npc!=null)list=entityOverrides.get(npc.persistent);
        if(list!=null)return list;
        if(rule!=null&&!rule.model.isEmpty())return Collections.singletonList(rule.model);
        if(npc!=null)list=entityRules.get(normalName(npc.name));
        if(list==null&&entity.getCustomName()!=null)list=entityRules.get(normalName(entity.getCustomName()));
        return list;
    }
    private Map<String,String> chooseEntity(Viewer state,List<String> names){
        LinkedHashMap<String,String> candidates=new LinkedHashMap<>();
        for(String name:names){
            ModelLibrary.Asset a=library.assets.get(name);
            if(a!=null&&a.supportedBy(state.flags))candidates.put("entity:"+candidates.size(),name);
            if(candidates.size()==32)break;
        }
        return pick(candidates);
    }
    private Map<String,String> attachEntity(Player viewer,Viewer state,Entity entity,List<String> names,Set<UUID> seen){
        UUID uuid=entity.getUniqueId();seen.add(uuid);
        Map<String,String> picked=chooseEntity(state,names);
        String sig=picked.toString();
        if(!sig.equals(state.signatures.get(uuid))){
            send(viewer,out->{
                out.writeByte(1);out.writeLong(uuid.getMostSignificantBits());out.writeLong(uuid.getLeastSignificantBits());
                out.writeByte(picked.size());
                for(Map.Entry<String,String> e:picked.entrySet()){
                    ModelLibrary.Asset a=library.assets.get(e.getValue());
                    out.writeUTF(e.getKey());out.writeUTF(a.name);out.writeUTF(a.hash);out.writeUTF(a.extension);
                }
            });
            state.signatures.put(uuid,sig);
        }
        return picked;
    }
    private static boolean actions(Viewer state){return (state.flags&FashionCapabilities.NPC_ACTION)!=0;}
    private String actionHash(Map<String,String> picked,String clip){
        if(clip==null||clip.isEmpty()||clip.length()>96)return null;
        for(String name:picked.values()){
            ModelLibrary.Asset a=library.assets.get(name);
            if(a!=null&&a.animations.contains(clip.toLowerCase(Locale.ROOT)))return a.hash;
        }
        return null;
    }
    private void signal(Player viewer,Entity target,String hash,String clip,boolean face){
        UUID uuid=target.getUniqueId();
        send(viewer,out->{
            out.writeByte(10);out.writeLong(uuid.getMostSignificantBits());out.writeLong(uuid.getLeastSignificantBits());
            out.writeUTF(hash);out.writeUTF(clip);out.writeBoolean(face);
        });
    }
    public boolean playNpcAction(Player viewer,LivingEntity entity,String clip,boolean face){
        Viewer state=viewers.get(viewer.getUniqueId());
        CitizensBridge.Entry npc=active.get(entity.getUniqueId());
        if(state==null||npc==null||!actions(state)||npc.entity!=entity||!entity.isValid()||
           entity.getWorld()!=viewer.getWorld()||viewer.isDead()||entity.isDead()||
           (entity instanceof Player&&!viewer.canSee((Player)entity)))return false;
        List<String> names=namesFor(entity,npc,npcRules.find(npc.id,npc.name));
        if(names==null)return false;
        Map<String,String> picked=chooseEntity(state,names);
        if(!picked.toString().equals(state.signatures.get(entity.getUniqueId())))return false;
        String hash=actionHash(picked,clip);
        if(hash==null)return false;
        signal(viewer,entity,hash,clip,face);
        return true;
    }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void click(org.bukkit.event.player.PlayerInteractEntityEvent e){
        if(e.getHand()!=org.bukkit.inventory.EquipmentSlot.HAND)return;
        CitizensBridge.Entry npc=active.get(e.getRightClicked().getUniqueId());
        if(npc==null)return;
        Player p=e.getPlayer();
        Viewer state=viewers.get(p.getUniqueId());
        NpcRules.Rule rule=npcRules.find(npc.id,npc.name);
        long time=now();
        if(state==null||rule==null||rule.click.isEmpty()||state.clicks.getOrDefault(npc.persistent,0L)>time||
            p.getWorld()!=npc.entity.getWorld()||p.getLocation().distanceSquared(npc.entity.getLocation())>36||
            (rule.sight&&!p.hasLineOfSight(npc.entity)))return;
        if(playNpcAction(p,npc.entity,rule.click,rule.face))state.clicks.put(npc.persistent,time+1000);
    }
    private void sendCatalog(Player player){
        Viewer viewer=viewers.get(player.getUniqueId());if(viewer==null)return;
        List<ModelLibrary.Asset> assets=new ArrayList<>();
        for(ModelLibrary.Asset asset:library.assets.values())if(asset.supportedBy(viewer.flags))assets.add(asset);
        for(int start=0;start<assets.size();start+=40){final int from=start,to=Math.min(start+40,assets.size());
            send(player,out->{out.writeByte(8);out.writeShort(to-from);for(int i=from;i<to;i++){ModelLibrary.Asset a=assets.get(i);out.writeUTF(a.name);out.writeUTF(a.hash);out.writeUTF(a.extension);out.writeUTF(category(a.name));}});
        }
        send(player,out->{out.writeByte(9);int flags=(getConfig().getBoolean("sources.main-hand",true)?1:0)|(getConfig().getBoolean("sources.off-hand",true)?2:0)|(getConfig().getBoolean("sources.armor",true)?4:0);out.writeByte(flags);List<String> order=priority();out.writeByte(order.size());for(String slot:order)out.writeUTF(slot);out.writeByte(maxEffects());});
    }
    private interface Writer{void write(DataOutputStream out)throws IOException;}
    private void send(Player player,Writer writer){try{ByteArrayOutputStream bytes=new ByteArrayOutputStream();writer.write(new DataOutputStream(bytes));byte[] body=bytes.toByteArray();ByteArrayOutputStream framed=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(framed);out.writeByte(body[0]);out.writeLong(backendSession.getMostSignificantBits());out.writeLong(backendSession.getLeastSignificantBits());out.write(body,1,body.length-1);if(framed.size()>32700)throw new IOException("消息超限");player.sendPluginMessage(this,channel,framed.toByteArray());}catch(Exception e){getLogger().warning("时装发送失败："+e.getMessage());}}
    @EventHandler public void respawn(org.bukkit.event.player.PlayerRespawnEvent event){shop.cancel(event.getPlayer(),false);invalidate(event.getPlayer().getUniqueId());Viewer viewer=viewers.get(event.getPlayer().getUniqueId());if(viewer!=null)viewer.signatures.clear();}
    @EventHandler public void changedWorld(org.bukkit.event.player.PlayerChangedWorldEvent event){shop.cancel(event.getPlayer(),false);invalidate(event.getPlayer().getUniqueId());Viewer viewer=viewers.get(event.getPlayer().getUniqueId());if(viewer!=null){viewer.world=null;viewer.signatures.clear();}}
    @EventHandler public void death(org.bukkit.event.entity.PlayerDeathEvent event){shop.cancel(event.getEntity(),false);}
    @Override public boolean onCommand(CommandSender sender,Command cmd,String label,String[] args){
        try{
            if(sender instanceof Player && (args.length==0 || (args.length==1 && args[0].equalsIgnoreCase("open")))){
                openWardrobe((Player)sender);return true;
            }
            if(shop.command(sender,args))return true;
            if(!sender.hasPermission(Wardrobe.ADMIN)){sender.sendMessage(wardrobeText("forbidden","&c没有权限执行此操作。"));return true;}
            if(args.length>0&&args[0].equalsIgnoreCase("migrate")){migration.command(sender,args);return true;}
            if(args.length>0&&(args[0].equalsIgnoreCase("open")||args[0].equalsIgnoreCase("view"))){
                boolean view=args[0].equalsIgnoreCase("view");
                if(args.length!=2||(view&&!(sender instanceof Player))){sender.sendMessage("/fashion "+args[0]+" <在线玩家>");return true;}
                Player target=Bukkit.getPlayerExact(args[1]);
                if(target==null){sender.sendMessage("§c玩家不在线。");return true;}
                if(view)wardrobe.open((Player)sender,target,true);
                else if(!openWardrobe(target))sender.sendMessage("§c未能打开时装栏。");
                return true;
            }
            if(args.length>0&&args[0].equalsIgnoreCase("reload")){refresh();sender.sendMessage("§a模型、时装栏、商城、实体规则及客户端目录已重载。");return true;}
            if(args.length>0&&args[0].equalsIgnoreCase("inspect")){
                Player p=args.length>1?Bukkit.getPlayerExact(args[1]):sender instanceof Player?(Player)sender:null;
                if(p==null){sender.sendMessage("/fashion inspect <玩家>");return true;}
                Map<String,String> items=sources(p),chosen=selected(p);sender.sendMessage("§e"+p.getName()+" skin来源="+items.size()+" 生效="+chosen.size());
                Set<String> hidden=wardrobe.hidden(p);
                wardrobe.items(p).forEach((key,item)->{if(!items.containsKey(Wardrobe.PREFIX+key))sender.sendMessage("§7"+Wardrobe.PREFIX+key+" -> "+readSkin(item)+(hidden.contains(key)?" [隐藏]":" [停用]"));});
                items.forEach((slot,name)->sender.sendMessage("§7"+slot+" -> "+name+" ["+(!library.assets.containsKey(name)?"缺失":chosen.containsKey(slot)?"生效:"+category(name):"被优先级/去重排除")+"]"));return true;
            }
            if(args.length>1&&args[0].equalsIgnoreCase("give")&&sender instanceof Player){String name=String.join(" ",Arrays.copyOfRange(args,1,args.length));if(!library.assets.containsKey(name)){sender.sendMessage(msg("model-missing","&c模型不存在：%skin%",name));return true;}
                Player p=(Player)sender;
                int cell=Wardrobe.freeCell(p.getInventory());
                if(cell<0){sender.sendMessage(msg("inventory-full","&c背包已满",name));return true;}
                Material material=Material.matchMaterial(getConfig().getString("give.material","PAPER"));
                if(material==null||material==Material.AIR||!material.isItem())material=Material.PAPER;
                ItemStack item=writeSkin(new ItemStack(material),name);
                org.bukkit.inventory.meta.ItemMeta meta=item.getItemMeta();
                meta.setDisplayName(color(getConfig().getString("give.name","&e%skin%").replace("%skin%",name).replace("%player%",p.getName())));
                List<String> lore=new ArrayList<>();
                for(String line:getConfig().getStringList("give.lore"))lore.add(color(line.replace("%skin%",name).replace("%player%",p.getName())));
                meta.setLore(lore);item.setItemMeta(meta);
                p.getInventory().setItem(cell,item);
                sender.sendMessage(msg("given","&a已给予时装物品：%skin%",name));
                wardrobe.hintIfHeld(p,cell);
                return true;}
            if(args.length>1&&(args[0].equalsIgnoreCase("entity")||args[0].equalsIgnoreCase("entityclear"))){
                UUID uuid=UUID.fromString(args[1]);LivingEntity target=null;for(World w:Bukkit.getWorlds())for(Entity e:w.getEntities())if(e.getUniqueId().equals(uuid)&&e instanceof LivingEntity)target=(LivingEntity)e;
                if(target==null){sender.sendMessage("§c实体未加载："+uuid);return true;}
                if(args[0].equalsIgnoreCase("entityclear"))entitySkins(target,null);else {if(args.length<3){sender.sendMessage("/fashion entity <UUID> <模型1|模型2>");return true;}entitySkins(target,Arrays.asList(String.join(" ",Arrays.copyOfRange(args,2,args.length)).split("\\|",-1)));}
                sender.sendMessage("§a实体时装已更新："+uuid);return true;
            }
            if(args.length>1&&args[0].equalsIgnoreCase("category")){String name=String.join(" ",Arrays.copyOfRange(args,1,args.length));sender.sendMessage(name+" -> "+category(name));return true;}
            sender.sendMessage("§e3pFashion 模型="+library.assets.size()+" 客户端="+viewers.size()+" /fashion shop | owned | try <模型> | cancel | orders <玩家> | open [玩家] | view <玩家> | inspect [玩家] | give <模型名> | category <模型> | entity <UUID> <模型1|模型2> | entityclear <UUID> | reload");
        }catch(IllegalArgumentException e){
            getLogger().warning("时装操作未完成，"+e.getMessage());
            sender.sendMessage("§c操作未完成，请检查参数和配置。");
        }catch(Exception e){getLogger().log(java.util.logging.Level.WARNING,"时装管理操作失败",e);sender.sendMessage("§c操作失败，详情见控制台");}return true;
    }
    private static String color(String text){return ChatColor.translateAlternateColorCodes('&',text);}
    String text(String key,String fallback){return color(language.getString(key,fallback));}
    boolean supports(Player p,String name) {
        Viewer viewer=viewers.get(p.getUniqueId());ModelLibrary.Asset asset=library.assets.get(name);
        return viewer!=null&&asset!=null&&asset.supportedBy(viewer.flags);
    }
    /** Null means still loading. Protocol 3 on 1.12.2 predates per-model feedback. */
    Boolean decoded(Player p,String name) {
        Viewer viewer=viewers.get(p.getUniqueId());
        ModelLibrary.Asset asset=library.assets.get(name);
        if(viewer==null||asset==null)return Boolean.FALSE;
        if((viewer.flags&FashionCapabilities.DECODE_STATUS)==0)return !equipment.platform.modern();
        return viewer.decoded.get(asset.hash);
    }
    boolean visibleModel(String skin){String type=category(skin);return type!=null&&(!"effect".equals(type)||maxEffects()>0);}
    public boolean openShop(Player p,boolean owned){return shop.open(p,owned);}
    public boolean preview(Player p,String skin){return shop.tryOn(p,skin);}
    public boolean cancelPreview(Player p){return shop.cancel(p,false);}
    public boolean equipCollection(Player p,String skin,String slot){return shop.wear(p,skin,slot);}
    public Map<String,String> wardrobeCollections(Player p){return wardrobe.collectionSlots(p);}
    public Set<String> collection(Player p){return shop.owned(p);}
    public boolean requestPurchase(Player p,String skin){return shop.menu.confirm(p,shop.catalog.offers.get(skin),0);}
    String wardrobeText(String key,String fallback){return color(language.getString("wardrobe."+key,fallback));}
    public boolean openWardrobe(Player player){return wardrobe.open(player,player,false);}
    public Map<String,ItemStack> wardrobeItems(Player player){return wardrobe.items(player);}
    public Set<String> hiddenWardrobeSlots(Player player){return wardrobe.hidden(player);}
    @Override public List<String> onTabComplete(CommandSender sender,Command command,String label,String[] args){
        List<String> values=new ArrayList<>();
        boolean admin=sender.hasPermission(Wardrobe.ADMIN);
        if(args.length==1){
            if(admin||sender.hasPermission(Wardrobe.USE))values.add("open");
            if(sender.hasPermission(Wardrobe.USE))values.addAll(Arrays.asList("owned","cancel"));
            if(sender.hasPermission(FashionShop.ACCESS))values.addAll(Arrays.asList("shop","try"));
            if(admin)values.addAll(Arrays.asList("migrate","orders","info","view","inspect","give","category","entity","entityclear","reload"));
        }else if(args.length>=2&&args[0].equalsIgnoreCase("try")&&sender instanceof Player){
            for(ShopCatalog.Offer o:shop.catalog.offers.values())if(shop.allowed((Player)sender,o))values.add(o.skin);
        }else if(args.length==2&&admin){
            String action=args[0].toLowerCase(Locale.ROOT);
            if(Arrays.asList("open","view","inspect","orders").contains(action))return null;
            if(action.equals("migrate"))values.addAll(Arrays.asList("check","apply","off"));
            if(action.equals("category")||action.equals("give"))values.addAll(skinNames());
        }
        if(args.length>0){
            String prefix=args[args.length-1].toLowerCase(Locale.ROOT);
            values.removeIf(value->!value.toLowerCase(Locale.ROOT).startsWith(prefix));
        }
        return values;
    }
    private String msg(String key,String fallback,String skin){return color(language.getString(key,fallback).replace("%skin%",skin));}
    private static String normalName(String name){return NpcRules.normalize(name);}
    private List<String> priority(){
        List<String> order=getConfig().getStringList("selection.priority");
        return order.isEmpty()?defaultOrder:WardrobeLayout.withPriority(order);
    }
    private int maxEffects(){return Math.max(0,Math.min(16,getConfig().getInt("selection.max-effects",2)));}
    public Set<String> skinNames(){return library.assets.keySet();}
    public String readExactSkin(ItemStack item){return equipment.exact(item);}
    public String readSkin(ItemStack item){return equipment.skin(item);}
    public ItemStack writeSkin(ItemStack item,String skin){if(skin!=null&&!library.assets.containsKey(skin))throw new IllegalArgumentException("未知skin: "+skin);try{return equipment.withSkin(item,skin);}catch(Exception e){throw new IllegalStateException(e);}}
    public String category(String skin){ModelLibrary.Asset asset=library.assets.get(skin);if(asset==null)return null;Object raw=modelConfig.get("categories");if(raw instanceof org.bukkit.configuration.ConfigurationSection){Object value=((org.bukkit.configuration.ConfigurationSection)raw).getValues(false).get(skin);if(value instanceof String&&!((String)value).isEmpty())return(String)value;}return asset.group;}
    private LinkedHashMap<String,String> pick(Map<String,String> candidates){return ModelSelection.select(candidates,this::category,priority(),maxEffects());}
    private Map<String,String> sources(Player player){
        Map<String,String> source=equipment.read(player);
        wardrobe.contribute(player,source);
        return source;
    }
    public Map<String,String> selected(Player player){UUID id=player.getUniqueId();Map<String,String> source=sources(player);if(!source.equals(observed.get(id))){observed.put(id,new LinkedHashMap<>(source));FashionUpdateEvent event=new FashionUpdateEvent(player,source);Bukkit.getPluginManager().callEvent(event);effective.put(id,pick(event.getCandidates()));}return new LinkedHashMap<>(effective.getOrDefault(id,Collections.emptyMap()));}
    public void invalidate(UUID id){observed.remove(id);effective.remove(id);}
    public void entitySkins(LivingEntity entity,List<String> skins){
        if(entity instanceof Player&&!citizens.snapshot(getLogger()).containsKey(entity.getUniqueId()))throw new IllegalArgumentException("玩家时装请使用FashionUpdateEvent");if(skins!=null){if(skins.size()>32)throw new IllegalArgumentException("实体模型最多32个");for(String skin:skins)if(!library.assets.containsKey(skin))throw new IllegalArgumentException("未知skin: "+skin);}
        Map<UUID,List<String>> next=new HashMap<>(entityOverrides);if(skins==null)next.remove(entity.getUniqueId());else next.put(entity.getUniqueId(),new ArrayList<>(skins));
        try{entityBindingStore.save(next);}catch(IOException e){throw new IllegalStateException("实体时装未保存，保留原绑定",e);}entityOverrides.clear();entityOverrides.putAll(next);
    }
}
