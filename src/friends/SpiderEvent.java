package friends;

import java.util.UUID;
import org.bukkit.entity.Spider;
import org.bukkit.event.*;

public final class SpiderEvent extends Event {
    public enum Kind { TAMED, RENAMED, MODE_CHANGED, HEALED, BRED, MOUNTED, DISMOUNTED, CLIMBED, DIED, TRANSFERRED, GROWTH_ACCELERATED, MATURED }
    private static final HandlerList HANDLERS = new HandlerList();
    public final Spider spider;
    public final UUID owner;
    public final Kind kind;

    SpiderEvent(Spider spider, UUID owner, Kind kind) {
        this.spider = spider;
        this.owner = owner;
        this.kind = kind;
    }

    public HandlerList getHandlers() { return HANDLERS; }
    public static HandlerList getHandlerList() { return HANDLERS; }
}
