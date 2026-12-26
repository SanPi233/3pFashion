package sanpi.fashion;

import org.bukkit.*;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import sanpi.fashion.ShopCatalog.Offer;
import java.io.IOException;
import java.util.*;
import java.util.logging.Level;

/** Commerce is separate from the physical item store. Only a confirmed menu click can debit. */
final class FashionShop {
    static final String ACCESS="3pfashion.shop", BUY="3pfashion.buy";
    final FashionPlugin plugin;
    final Wardrobe wardrobe;
    final ShopMenu menu;
    final TryOn preview=new TryOn(()->System.nanoTime()/1_000_000L);
    final PurchaseLedger ledger;
    private final PlayerPointsBridge points=new PlayerPointsBridge();
    private final Set<UUID> errors=new HashSet<>();
    ShopCatalog catalog;

    FashionShop(FashionPlugin plugin,Wardrobe wardrobe,ShopCatalog catalog){
        this.plugin=plugin;this.wardrobe=wardrobe;this.catalog=catalog;
        ledger=new PurchaseLedger(plugin.getDataFolder().toPath().resolve("collections"));
        menu=new ShopMenu(this);
    }
    void reset(ShopCatalog next){
        if(ledger.busy())throw new IllegalStateException("点券订单处理中");
        menu.closeAll();preview.clear();ledger.clear();errors.clear();catalog=next;
    }
    void quit(UUID id){
        preview.cancel(id);menu.forget(id);ledger.forget(id);errors.remove(id);
    }
    void tick(){
        for(UUID id:preview.expire()) {
            Player player=Bukkit.getPlayer(id);
            if(player!=null)player.sendMessage(msg("expired","&7试穿结束，已恢复当前外观。"));
        }
    }
    String msg(String key,String defaultText){return plugin.text("shop."+key,defaultText);}
    boolean reject(Player p,String key,String fallback){p.sendMessage(msg(key,fallback));return false;}
    boolean valid(Player p){
        return p!=null && p.isOnline() && !p.isDead() && p.getGameMode()!=GameMode.SPECTATOR
                && p.hasPermission(Wardrobe.USE) && wardrobe.layout().enabled;
    }
    boolean entry(Player p) {
        return valid(p) && ((catalog.enabled&&p.hasPermission(ACCESS)&&!catalog.offers.isEmpty())||!owned(p).isEmpty());
    }
    Set<String> owned(Player p){
        UUID id=p.getUniqueId();
        if(errors.contains(id)||!p.isOnline())return Collections.emptySet();
        try{return ledger.account(id).bought.keySet();}
        catch(IOException|RuntimeException e){
            errors.add(id);plugin.getLogger().log(Level.SEVERE,"无法读取时装收藏 "+id,e);
            return Collections.emptySet();
        }
    }
    boolean owned(Player p,String skin){return owned(p).contains(skin);}
    boolean allowed(Player player,Offer offer){
        return valid(player)&&catalog.enabled&&player.hasPermission(ACCESS)&&offer!=null
                && catalog.offers.get(offer.skin)==offer
                && (offer.permission.isEmpty()||player.hasPermission(offer.permission));
    }
    boolean canOpen(Player p,boolean collection){
        return valid(p) && (collection || (catalog.enabled && p.hasPermission(ACCESS)));
    }
    boolean open(Player p,boolean collection){
        return menu.show(p,collection,0);
    }
    boolean cancel(Player player,boolean notify){
        boolean result=preview.cancel(player.getUniqueId());
        if(notify)player.sendMessage(result?msg("cancelled","&7已取消试穿。"):msg("no-preview","&7当前没有试穿。"));
        return result;
    }
    boolean tryOn(Player p,String name){
        Offer offer=catalog.offers.get(name);
        if(!allowed(p,offer)||!wardrobe.canWear(p,plugin.category(name))||!plugin.visibleModel(name))
            return reject(p,"unavailable","&c这件时装暂不可用。");
        if(!plugin.supports(p,name))return reject(p,"client","&e请连接能显示这件时装的 3pFashion 客户端。");
        if(Boolean.FALSE.equals(plugin.decoded(p,name)))return reject(p,"broken","&c这件时装无法显示，请联系管理员。");
        preview.start(p.getUniqueId(),name,catalog.seconds,catalog.publicPreview);
        p.sendMessage(msg("started","&a正在试穿 %name% &7· %seconds% 秒，F5 查看，/fashion cancel 取消")
                .replace("%seconds%",Integer.toString(catalog.seconds)).replace("%name%",offer.label));
        return true;
    }
    boolean wear(Player p,String name,String target) {
        if(!valid(p)||!owned(p,name))return reject(p,"not-owned","&e你还未拥有这件时装。");
        if(!wardrobe.wearOwned(p,name,target))return false;
        preview.cancel(p.getUniqueId());
        return true;
    }
    boolean ready(Player p,Offer offer){
        if(!allowed(p,offer)||!p.hasPermission(BUY)||!wardrobe.canWear(p,plugin.category(offer.skin))
                ||!plugin.visibleModel(offer.skin))return reject(p,"unavailable","&c这件时装暂不可用。");
        if(!plugin.supports(p,offer.skin))return reject(p,"client","&e请连接能显示这件时装的 3pFashion 客户端。");
        if(Boolean.FALSE.equals(plugin.decoded(p,offer.skin)))return reject(p,"broken","&c这件时装无法显示，请联系管理员。");
        if(owned(p,offer.skin))return reject(p,"already","&e已永久拥有，无需再次购买。");
        if(!wardrobe.collectionReady(p)||errors.contains(p.getUniqueId())||ledger.unresolved(p.getUniqueId()))
            return reject(p,"pending","&c订单或收藏需核对，请联系管理员。");
        return true;
    }
    int balance(Player p){
        try{return points.balance(p.getUniqueId());}
        catch(Exception|LinkageError e){return -1;}
    }
    boolean buy(Player p,Offer offer){
        if(!ready(p,offer))return false;
        if(!Boolean.TRUE.equals(plugin.decoded(p,offer.skin)))
            return reject(p,"loading","&e模型正在加载，请稍后重试，未扣点券。");
        UUID id=p.getUniqueId();
        try{
            PurchaseLedger.Result result=ledger.buy(id,offer.skin,offer.price,points);
            switch(result){
                case BOUGHT:
                    preview.cancel(id);
                    PurchaseLedger.Order order=ledger.account(id).bought.get(offer.skin);
                    plugin.getLogger().info("时装永久解锁 "+id+" "+order.summary());
                    p.sendMessage(msg("bought","&a已永久解锁 %name% &7· %price% 点券")
                            .replace("%name%",offer.label).replace("%price%",Integer.toString(offer.price)));
                    return true;
                case OWNED:return reject(p,"already","&e已永久拥有，无需再次购买。");
                case LOW:return reject(p,"low","&e点券不足。");
                case OFFLINE:return reject(p,"offline","&e点券服务不可用，暂时只能试穿。");
                case DECLINED:return reject(p,"declined","&c点券扣款未通过。");
                case BUSY:return reject(p,"busy","&e订单处理中。");
                default:
                    plugin.getLogger().severe("时装订单待核对，请使用 /fashion orders "+id);
                    return reject(p,"pending","&c订单或收藏需核对，请联系管理员。");
            }
        }catch(IOException|RuntimeException ex){
            plugin.getLogger().log(Level.SEVERE,"时装订单存档异常 "+id,ex);
            return reject(p,"pending","&c订单或收藏需核对，请联系管理员。");
        }
    }
    ItemStack icon(String name) {
        boolean found=name!=null && plugin.category(name)!=null;
        ItemStack stack=found?plugin.writeSkin(new ItemStack(Material.PAPER),name):new ItemStack(Material.BARRIER);
        ItemMeta meta=stack.getItemMeta();
        Offer offer=catalog.offers.get(name);
        meta.setDisplayName("§e"+(offer==null?name:offer.label));
        stack.setItemMeta(meta);return stack;
    }
    boolean command(CommandSender sender,String[] args)throws IOException{
        if(args.length==0)return false;
        String action=args[0].toLowerCase(Locale.ROOT);
        if(Arrays.asList("shop","owned","try","cancel").contains(action)){
            if(!(sender instanceof Player)){sender.sendMessage("请在游戏中执行。");return true;}
            Player p=(Player)sender;
            if(action.equals("cancel"))cancel(p,true);
            else if(action.equals("try")){
                if(args.length==1)p.sendMessage("/fashion try <模型名>");
                else tryOn(p,String.join(" ",Arrays.copyOfRange(args,1,args.length)));
            }else open(p,action.equals("owned"));
            return true;
        }
        if(!action.equals("orders")&&!action.equals("settle"))return false;
        if(!sender.hasPermission(Wardrobe.ADMIN)){
            sender.sendMessage(plugin.wardrobeText("forbidden","&c没有权限执行此操作。"));return true;
        }
        if(args.length<2){sender.sendMessage("/fashion orders <在线玩家或 UUID>");return true;}
        Player p=Bukkit.getPlayerExact(args[1]);
        UUID id=p==null?UUID.fromString(args[1]):p.getUniqueId();
        if(action.equals("orders")){
            PurchaseLedger.Order pending=ledger.review(id);
            sender.sendMessage(pending==null?"§7无待核对订单":"§c待核对 "+pending.summary());
            List<PurchaseLedger.Order> history=new ArrayList<>(ledger.account(id).bought.values());
            sender.sendMessage("§e永久收藏 "+history.size());
            for(int i=history.size()-1;i>=Math.max(0,history.size()-5);i--)sender.sendMessage("§7"+history.get(i).summary());
            return true;
        }
        if(!(sender instanceof ConsoleCommandSender) || args.length!=4 ||
                (!args[3].equals("paid") && !args[3].equals("unpaid"))){
            sender.sendMessage("仅控制台核账后执行 fashion settle <玩家或 UUID> <订单 UUID> <paid|unpaid>");
            return true;
        }
        ledger.resolve(id,UUID.fromString(args[2]),args[3].equals("paid"));
        errors.remove(id);menu.closeFor(id);plugin.invalidate(id);
        plugin.getLogger().info("已手工核对 "+id+" "+args[2]+" "+args[3]+"，未再次扣款");
        return true;
    }
}
