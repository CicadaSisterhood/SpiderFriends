package friends;

import java.util.UUID;
import org.bukkit.entity.Spider;
import org.bukkit.entity.EntityType;

public interface SpiderAPI {
    enum Mode { FOLLOW, STAY }
    // Null for wild spiders
    UUID owner(Spider spider);
    Mode mode(Spider spider);
    int count(UUID owner);
    boolean hasTamed(UUID owner, EntityType species);
}
