package friends;

import java.util.UUID;
import org.bukkit.entity.Spider;
import org.bukkit.entity.EntityType;

public interface SpiderAPI {
    enum Mode { FOLLOW, STAY }
    // Null for wild spiders
    UUID owner(Spider spider);
    Mode mode(Spider spider);
    boolean isJuvenile(Spider spider);
    /** Zero for adults and for juveniles waiting for room to grow. */
    long remainingGrowthTicks(Spider spider);
    int count(UUID owner);
    boolean hasTamed(UUID owner, EntityType species);
}
