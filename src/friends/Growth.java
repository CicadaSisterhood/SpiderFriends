package friends;

import dev.papertrail.Diagnostics;
import dev.papertrail.paper.Snapshots;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.CaveSpider;
import org.bukkit.entity.Spider;
import org.bukkit.util.BoundingBox;
import static friends.SpiderEvent.Kind.*;
import static org.bukkit.persistence.PersistentDataType.LONG;

/** Entity time pauses naturally while the spider is unloaded. */
final class Growth {
    private final Friends plugin;
    private final Records pets;
    private final NamespacedKey modifier;
    private final Diagnostics trace;

    Growth(Friends plugin, Records pets) {
        this.plugin = plugin;
        this.pets = pets;
        modifier = new NamespacedKey(plugin, "juvenile_scale");
        trace = new Diagnostics(plugin.getName(), plugin.getPluginMeta().getVersion(),
                Bukkit::getCurrentTick, System::nanoTime, () -> plugin.getConfig().getBoolean("juveniles.debug"),
                1024, event -> plugin.getLogger().info("[growth] " + event.subject().id()
                        + " " + event.state() + " " + event.fields()),
                error -> plugin.getLogger().warning(error.toString()));
    }

    void birth(Spider child) {
        var config = plugin.getConfig();
        if (!config.getBoolean("juveniles.enabled", true)) return;
        long duration = 20L * Math.max(1, config.getInt("juveniles.growth-seconds", 1200));
        child.getPersistentDataContainer().set(pets.maturity, LONG, child.getTicksLived() + duration);
        scale(child);
    }

    private void scale(Spider s) {
        var attribute = s.getAttribute(Attribute.SCALE);
        if (attribute.getModifier(modifier) != null) return;
        String species = s instanceof CaveSpider ? "cave" : "ordinary";
        double size = plugin.getConfig().getDouble("juveniles." + species + ".scale", .6);
        if (!(size >= .25 && size < 1)) size = .6;
        attribute.addModifier(new AttributeModifier(modifier, size - 1,
                AttributeModifier.Operation.MULTIPLY_SCALAR_1));
    }

    void restore(Spider s) {
        if (!pets.isJuvenile(s)) return;
        scale(s);
        log(s, "growth_restored");
    }

    boolean accelerate(Spider s) {
        var config = plugin.getConfig();
        long remaining = pets.remainingGrowthTicks(s);
        double fraction = config.getDouble("juveniles.feeding.acceleration", .1);
        if (remaining == 0 || !config.getBoolean("juveniles.feeding.enabled", true)
                || !(fraction > 0 && fraction <= 1)) return false;
        long reduction = Math.max(20L, (long) (remaining / 20 * fraction) * 20);
        s.getPersistentDataContainer().set(pets.maturity, LONG,
                s.getTicksLived() + Math.max(0, remaining - reduction));
        log(s, "growth_accelerated");
        return true;
    }

    void tick(Spider s) {
        if (!pets.isJuvenile(s) || pets.remainingGrowthTicks(s) > 0) return;
        var attribute = s.getAttribute(Attribute.SCALE);
        var juvenile = attribute.getModifier(modifier);
        if (juvenile != null) {
            // Undo only our multiplicative factor when predicting the adult footprint.
            double factor = 1 + juvenile.getAmount();
            double r = s.getWidth() / (2 * factor);
            var adult = new BoundingBox(s.getX()-r, s.getY(), s.getZ()-r,
                    s.getX()+r, s.getY()+s.getHeight()/factor, s.getZ()+r);
            String blocked = s.isInsideVehicle() ? "vehicle" : !s.getPassengers().isEmpty() ? "passenger"
                    : s.wouldCollideUsing(adult) ? "collision" : null;
            if (blocked != null) {
                if (trace.enabled()) trace.state(Snapshots.subject(s), "growth", "maturation_blocked", 200,
                        fields -> {
                            fields.put("reason", blocked);
                            fields.put("adultWidth", adult.getWidthX());
                            fields.put("adultHeight", adult.getHeight());
                            fields.put("entity", Snapshots.entity(s));
                        });
                return;
            }
            attribute.removeModifier(modifier);
        }
        s.getPersistentDataContainer().remove(pets.maturity);
        log(s, "maturation_completed");
        plugin.feeding.feedback(s, Particle.HAPPY_VILLAGER);
        pets.emit(s, MATURED);
    }

    void log(Spider s, String state) {
        if (!trace.enabled()) return;
        trace.event(Snapshots.subject(s), "growth", state,
                fields -> {
                    fields.put("remainingTicks", pets.remainingGrowthTicks(s));
                    fields.put("entity", Snapshots.entity(s));
                });
    }
}
