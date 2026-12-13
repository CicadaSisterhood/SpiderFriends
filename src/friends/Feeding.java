package friends;

import java.util.*;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import static org.bukkit.persistence.PersistentDataType.LONG;
import static friends.SpiderEvent.Kind.*;

record Feeding(Friends plugin, Records pets) {
    void feedback(Spider s, Particle particle) {
        if (plugin.getConfig().getBoolean("particles"))
            s.getWorld().spawnParticle(particle, s.getLocation().add(0, s.getHeight(), 0), 6, .35, .2, .35, .01);
    }

    boolean offer(Spider s, UUID player, ItemStack hand, double roll) {
        var config = plugin.getConfig();
        String species = s instanceof CaveSpider ? "cave." : "ordinary.";
        String item = hand.getType().name();
        if (hand.isEmpty()) return false;
        if (pets.owner(s) == null) {
            if (!config.getBoolean("taming") || !item.equals(config.getString(species + "tame"))
                    || s.isInsideVehicle() || !s.getPassengers().isEmpty()) return false;
            hand.subtract();
            if (roll < config.getDouble(species + "chance")) {
                pets.assign(s, player, TAMED);
                feedback(s, Particle.HEART);
            } else feedback(s, Particle.SMOKE);
            return true;
        }
        if (!player.equals(pets.owner(s))) return false;
        double amount = config.getDouble("food." + item);
        double max = s.getAttribute(Attribute.MAX_HEALTH).getValue();
        if (config.getBoolean("healing") && amount > 0 && s.getHealth() < max) {
            hand.subtract();
            s.setHealth(Math.min(max, s.getHealth() + amount));
            feedback(s, Particle.HAPPY_VILLAGER);
            pets.emit(s, HEALED);
            return true;
        }
        if (!item.equals(config.getString(species + "breed"))) return false;
        if (pets.isJuvenile(s)) {
            if (!plugin.growth.accelerate(s)) return false;
            hand.subtract();
            feedback(s, Particle.HAPPY_VILLAGER);
            pets.emit(s, GROWTH_ACCELERATED);
            plugin.growth.tick(s);
            return true;
        }
        if (!config.getBoolean("breeding") || s.getHealth() < max || !ready(s)) return false;
        hand.subtract();
        s.getPersistentDataContainer().set(pets.love, LONG, System.currentTimeMillis() + 30000);
        feedback(s, Particle.HEART);
        return true;
    }

    boolean ready(Spider s) {
        return !pets.isJuvenile(s) && !active(s, pets.love) && !active(s, pets.cooldown);
    }

    private boolean active(Spider s, NamespacedKey key) {
        return s.getPersistentDataContainer().getOrDefault(key, LONG, 0L) > System.currentTimeMillis();
    }

    void breed(Spider s) {
        if (pets.isJuvenile(s) || !plugin.getConfig().getBoolean("breeding") || !active(s, pets.love)) return;
        for (Entity entity : s.getNearbyEntities(4, 2, 4)) {
            if (!(entity instanceof Spider mate) || mate == s || mate.getType() != s.getType()
                    || pets.isJuvenile(mate) || !active(mate, pets.love) || !s.hasLineOfSight(mate)) continue;
            UUID id = pets.owner(s.getUniqueId().compareTo(mate.getUniqueId()) < 0 ? s : mate);
            Class<? extends Spider> species = s instanceof CaveSpider ? CaveSpider.class : Spider.class;
            Spider child = s.getWorld().spawn(s.getLocation(), species,
                    org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.BREEDING, false, plugin.growth::birth);
            if (!child.isValid()) return;
            long end = System.currentTimeMillis() + 1000 * Math.max(1, plugin.getConfig().getLong("cooldown-seconds"));
            for (Spider parent : List.of(s, mate)) {
                parent.getPersistentDataContainer().remove(pets.love);
                parent.getPersistentDataContainer().set(pets.cooldown, LONG, end);
            }
            pets.assign(child, id, BRED);
            if (pets.isJuvenile(child)) plugin.growth.log(child, "juvenile_created");
            feedback(child, Particle.HEART);
            return;
        }
    }
}
