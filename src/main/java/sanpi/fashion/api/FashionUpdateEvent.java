package sanpi.fashion.api;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import java.util.*;

/** Mutable candidate slots. Called on the server thread only when source equipment changes. */
public final class FashionUpdateEvent extends Event {
    private static final HandlerList HANDLERS=new HandlerList();
    private final Player player;private final LinkedHashMap<String,String> candidates;
    public FashionUpdateEvent(Player player,Map<String,String> candidates){this.player=player;this.candidates=new LinkedHashMap<>(candidates);}
    public Player getPlayer(){return player;}
    public Map<String,String> getCandidates(){return candidates;}
    public HandlerList getHandlers(){return HANDLERS;}public static HandlerList getHandlerList(){return HANDLERS;}
}
