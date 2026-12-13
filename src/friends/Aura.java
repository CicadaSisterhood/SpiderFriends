package friends;

import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Spider;

/** Presentation only. The caller supplies loaded pets and the current tick. */
record Aura(Particle type, Particle.DustOptions dust, int count, int interval, double rangeSquared) {
    static Aura read(ConfigurationSection config) {
        String name = config.getString("aura.type", "DUST");
        Particle type = "END_ROD".equalsIgnoreCase(name) ? Particle.END_ROD : Particle.DUST;
        String hex = config.getString("aura.color", "#FF85C2");
        int rgb = hex.matches("#[0-9a-fA-F]{6}") ? Integer.parseInt(hex.substring(1), 16) : 0xFF85C2;
        int range = Math.clamp(config.getInt("aura.distance", 24), 0, 32);
        return new Aura(type, type == Particle.DUST ? new Particle.DustOptions(Color.fromRGB(rgb), 1f) : null,
                Math.clamp(config.getInt("aura.count", 2), 0, 8),
                Math.max(1, config.getInt("aura.interval", 16)), range * range);
    }

    int display(Spider spider, int tick) {
        // Stagger nearby pets so a group doesn't flash on the same tick.
        if (count == 0 || rangeSquared == 0 || (tick + (long) spider.getEntityId()) % interval != 0)
            return 0;
        int recipients = 0;
        for (var viewer : spider.getTrackedBy()) {
            double dx = viewer.getX() - spider.getX();
            double dy = viewer.getY() - spider.getY();
            double dz = viewer.getZ() - spider.getZ();
            if (dx*dx + dy*dy + dz*dz > rangeSquared) continue;
            double spread = spider.getWidth() * .32;
            viewer.spawnParticle(type, spider.getX(), spider.getY() + spider.getHeight() + .12,
                    spider.getZ(), count, spread, .14, spread, 0, dust);
            recipients++;
        }
        return recipients;
    }
}
