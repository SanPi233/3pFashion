package sanpi.fashion;

import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.inventory.*;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import sanpi.fashion.ShopCatalog.Offer;
import java.util.*;

/** Shop and collection screens contain only non-withdrawable display copies. */
final class ShopMenu implements Listener {
    private static final int SIZE=54, PER_PAGE=28;
    private static final class Window implements InventoryHolder {
        final UUID player;
        final ShopCatalog catalog;
        final boolean collection;
        final int page;
        final Inventory inventory;
        final Map<Integer,String> choices=new HashMap<>();
        int pages;
        boolean waiting,consumed;
        Offer confirm;
        long expires;
        Window(Player player,ShopCatalog catalog,boolean collection,int page,String title){
            this.player=player.getUniqueId();this.catalog=catalog;this.collection=collection;this.page=page;
            inventory=Bukkit.createInventory(this,SIZE,title);
        }
        @Override public Inventory getInventory(){return inventory;}
    }
    private final Map<UUID,Window> open=new HashMap<>();
    private final FashionShop shop;
    ShopMenu(FashionShop shop){this.shop=shop;}
    void forget(UUID id){open.remove(id);}
    void closeFor(UUID id){
        Window view=open.remove(id);Player p=Bukkit.getPlayer(id);
        if(view!=null&&p!=null&&MenuBridge.owns(p,view))p.closeInventory();
    }
    void closeAll(){for(UUID id:new ArrayList<>(open.keySet()))closeFor(id);}
    private String m(String key,String fallback){return shop.msg(key,fallback);}
    private static ItemStack label(ItemStack stack,String name,String... lore){
        ItemMeta meta=stack.getItemMeta();
        meta.setDisplayName(name);meta.setLore(Arrays.asList(lore));meta.addItemFlags(ItemFlag.values());
        stack.setItemMeta(meta);return stack;
    }
    private static ItemStack button(Material material,String title,String... lore){
        return label(new ItemStack(material),title,lore);
    }
    private void frame(Window w){
        ItemStack filler=label(MenuBridge.icon(shop.wardrobe.layout().filler,shop.wardrobe.layout().fillerData)," ");
        for(int i=0;i<SIZE;i++)
            if(i<9 || i>=45 || i%9==0 || i%9==8) w.inventory.setItem(i,filler);
    }
    private boolean display(Player p,Window w){
        if(!MenuBridge.owns(p.openInventory(w.inventory),w))return false;
        if(w.catalog!=shop.catalog||!shop.canOpen(p,w.collection)){p.closeInventory();return false;}
        open.put(w.player,w);return true;
    }
    boolean show(Player p,boolean collection,int requested){
        if(!shop.canOpen(p,collection))return shop.reject(p,"closed","&c暂时无法打开此界面。");
        Set<String> owned=shop.owned(p);
        List<String> names=new ArrayList<>();
        if(collection)names.addAll(owned);
        else for(Offer offer:shop.catalog.offers.values())if(shop.allowed(p,offer))names.add(offer.skin);
        int pages=Math.max(1,(names.size()+PER_PAGE-1)/PER_PAGE), page=Math.max(0,Math.min(pages-1,requested));
        String title=collection?m("collection-title","&8我的收藏"):m("title","&8时装商城");
        Window w=new Window(p,shop.catalog,collection,page,title+(pages>1?" "+(page+1)+"/"+pages:""));
        w.pages=pages;frame(w);
        int balance=collection ? -1 : shop.balance(p);
        Map<String,String> wearing=shop.wardrobe.collectionSlots(p);
        for(int i=0;i<PER_PAGE&&page*PER_PAGE+i<names.size();i++){
            String name=names.get(page*PER_PAGE+i);
            Offer offer=shop.catalog.offers.get(name);
            int slot=10+(i/7)*9+i%7;
            List<String> lore=new ArrayList<>();
            if(shop.plugin.category(name)==null)lore.add(m("missing","&c模型暂不可用"));
            else {
                w.choices.put(slot,name);
                if(owned.contains(name)){
                    lore.add(m("permanent","&a已永久拥有"));
                    lore.add(wearing.containsValue(name)?m("worn","&7已穿戴，左键显示"):m("wear","&7左键穿戴"));
                } else {
                    lore.add(price(offer));
                    lore.add(m("preview","&7左键试穿 %seconds% 秒").replace("%seconds%",Integer.toString(shop.catalog.seconds)));
                    if(p.hasPermission(FashionShop.BUY)&&balance>=0)lore.add(m("buy","&7右键购买"));
                }
            }
            w.inventory.setItem(slot,label(shop.icon(name),"§e"+(offer==null?name:offer.label),lore.toArray(new String[0])));
        }
        if(names.isEmpty())w.inventory.setItem(22,button(Material.BOOK,collection?m("none-owned","&7暂无收藏"):m("empty","&7暂无在售时装")));
        if(page>0)w.inventory.setItem(45,button(Material.ARROW,m("prev","&e上一页")));
        if(page+1<pages)w.inventory.setItem(53,button(Material.ARROW,m("next","&e下一页")));
        w.inventory.setItem(47,button(Material.ARMOR_STAND,m("back","&e时装栏")));
        if(!collection||shop.canOpen(p,false))w.inventory.setItem(49,button(Material.BOOK,
                collection?m("store","&a时装商城"):m("collection","&a我的收藏")));
        UUID id=p.getUniqueId();
        if(shop.preview.current(id,id)!=null)
            w.inventory.setItem(51,button(Material.BARRIER,m("stop","&c取消试穿")));
        else if(!collection){
            w.inventory.setItem(51,button(Material.EMERALD,balance<0?m("offline","&e点券服务不可用，暂时只能试穿。"):balance(balance)));
        }
        return display(p,w);
    }
    private String price(Offer offer){return m("price","&6%price% 点券").replace("%price%",Integer.toString(offer.price));}
    private String balance(int balance){return m("balance","&e余额 %balance% 点券").replace("%balance%",Integer.toString(balance));}
    boolean confirm(Player p,Offer offer,int page){
        if(!shop.ready(p,offer))return false;
        int balance=shop.balance(p);
        if(balance<0)return shop.reject(p,"offline","&e点券服务不可用，暂时只能试穿。");
        if(balance<offer.price)return shop.reject(p,"low","&e点券不足。");
        Window w=new Window(p,shop.catalog,false,page,m("confirm-title","&8确认购买"));
        w.confirm=offer;w.expires=System.nanoTime()+30_000_000_000L;frame(w);
        w.inventory.setItem(20,button(Material.EMERALD,m("confirm","&a确认购买"),price(offer),balance(balance)));
        w.inventory.setItem(22,label(shop.icon(offer.skin),"§e"+offer.label,price(offer),m("forever","&7永久解锁，收入收藏")));
        w.inventory.setItem(24,button(Material.BARRIER,m("cancel","&c取消")));
        return display(p,w);
    }
    @EventHandler(priority=EventPriority.HIGHEST,ignoreCancelled=true)
    public void click(InventoryClickEvent e) {
        InventoryHolder holder=e.getInventory().getHolder();
        if(!(holder instanceof Window))return;
        e.setCancelled(true);
        Window w=(Window)holder;
        if(!(e.getWhoClicked() instanceof Player)||w.waiting||w.consumed||e instanceof InventoryCreativeEvent)return;
        Player p=(Player)e.getWhoClicked();
        ClickType click=e.getClick();int slot=e.getRawSlot();
        if(click!=ClickType.LEFT&&click!=ClickType.RIGHT||slot<0||slot>=SIZE||
                !p.getUniqueId().equals(w.player)||open.get(w.player)!=w||!WardrobeMenu.empty(p.getItemOnCursor()))return;
        w.waiting=true;
        Bukkit.getScheduler().runTask(shop.plugin,()->{
            try{
                if(open.get(w.player)!=w||w.catalog!=shop.catalog||!MenuBridge.owns(p,w)
                        ||!shop.canOpen(p,w.collection)||!WardrobeMenu.empty(p.getItemOnCursor()))return;
                if(w.confirm!=null){
                    if(click!=ClickType.LEFT)return;
                    if(slot==24){show(p,false,w.page);return;}
                    if(slot!=20)return;
                    w.consumed=true;
                    if(System.nanoTime()>=w.expires) {
                        p.sendMessage(m("timeout","&e确认已过期，请重新选择。"));show(p,false,w.page);return;
                    }
                    boolean ok=shop.buy(p,w.confirm);
                    if(MenuBridge.owns(p,w))show(p,ok,ok?0:w.page);
                    return;
                }
                if(w.choices.containsKey(slot)){
                    String name=w.choices.get(slot);
                    if(shop.owned(p,name)){
                        if(click==ClickType.LEFT&&shop.wear(p,name,null))p.closeInventory();
                    }else if(!w.collection){
                        if(click==ClickType.LEFT){if(shop.tryOn(p,name))p.closeInventory();}
                        else confirm(p,w.catalog.offers.get(name),w.page);
                    }
                    return;
                }
                if(click!=ClickType.LEFT)return;
                if(slot==45&&w.page>0)show(p,w.collection,w.page-1);
                else if(slot==53&&w.page+1<w.pages)show(p,w.collection,w.page+1);
                else if(slot==47)shop.plugin.openWardrobe(p);
                else if(slot==49&&(!w.collection||shop.canOpen(p,false)))show(p,!w.collection,0);
                else if(slot==51&&shop.preview.current(w.player,w.player)!=null){
                    shop.cancel(p,true);show(p,w.collection,w.page);
                }
            }finally{w.waiting=false;}
        });
    }
    @EventHandler(priority=EventPriority.HIGHEST)
    public void drag(InventoryDragEvent e){if(e.getInventory().getHolder() instanceof Window)e.setCancelled(true);}
    @EventHandler(priority=EventPriority.MONITOR)
    public void close(InventoryCloseEvent e){
        InventoryHolder holder=e.getInventory().getHolder();
        if(holder instanceof Window)open.remove(e.getPlayer().getUniqueId(),holder);
    }
}
