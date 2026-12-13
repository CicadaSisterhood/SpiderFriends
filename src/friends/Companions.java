package friends;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import static org.bukkit.persistence.PersistentDataType.INTEGER_ARRAY;
import static friends.SpiderEvent.Kind.MODE_CHANGED;

final class Companions implements Listener {
    private final Friends plugin;
    private final Records pets;
    private record Threat(UUID target, long expires) {}
    private final Map<UUID, Threat> threats = new HashMap<>();

    Companions(Friends plugin, Records pets) {
        this.plugin = plugin;
        this.pets = pets;
    }

    void clearThreats() { threats.clear(); }

    @EventHandler
    public void quit(org.bukkit.event.player.PlayerQuitEvent event) {
        threats.remove(event.getPlayer().getUniqueId());
    }

    void toggle(Spider s) {
        var data = s.getPersistentDataContainer();
        Location at = s.getLocation();
        if (data.has(pets.stay)) data.remove(pets.stay);
        else {
            data.set(pets.stay, INTEGER_ARRAY, new int[]{at.getBlockX(), at.getBlockY(), at.getBlockZ()});
            s.setTarget(null);
            s.getPathfinder().stopPathfinding();
        }
        pets.emit(s, MODE_CHANGED);
    }

    private UUID family(Entity e) {
        if (e instanceof Spider s) return pets.owner(s);
        if (e instanceof Tameable t) return t.getOwnerUniqueId();
        return e instanceof Player ? e.getUniqueId() : null;
    }

    boolean allowed(Spider s, Entity target) {
        UUID id = pets.owner(s);
        if (id == null) return true;
        Threat threat = threats.get(id);
        if (!(target instanceof LivingEntity living) || !living.isValid() || living.isInvulnerable()
                || threat == null || threat.expires < System.currentTimeMillis()
                || !threat.target.equals(target.getUniqueId()) || id.equals(family(target))
                || pets.mode(s) == SpiderAPI.Mode.STAY || !s.getPassengers().isEmpty()
                || !plugin.getConfig().getBoolean("companionship")) return false;
        Player owner = Bukkit.getPlayer(id);
        if (owner == null || owner.isDead() || owner.getWorld() != s.getWorld()
                || target.getWorld() != s.getWorld() || owner.getLocation().distanceSquared(target.getLocation()) > 400)
            return false;
        if (target instanceof Player p) {
            var team = owner.getScoreboard().getEntryTeam(owner.getName());
            return plugin.getConfig().getBoolean("combat.pvp") && p.getWorld().getPVP()
                    && (p.getGameMode() == GameMode.SURVIVAL || p.getGameMode() == GameMode.ADVENTURE)
                    && (team == null || team.allowFriendlyFire() || !team.hasEntry(p.getName()));
        }
        return family(target) == null && !(target instanceof ArmorStand);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void target(EntityTargetLivingEntityEvent event) {
        if (event.getEntity() instanceof Spider s && event.getTarget() != null && !allowed(s, event.getTarget()))
            event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void protect(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Spider s && !allowed(s, event.getEntity())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void observe(EntityDamageByEntityEvent event) {
        if (event.getFinalDamage() <= 0 || event.getCause() == EntityDamageEvent.DamageCause.THORNS) return;
        Entity attacker = event.getDamager();
        if (attacker instanceof Projectile arrow && arrow.getShooter() instanceof Entity shooter) attacker = shooter;
        if (!(attacker instanceof LivingEntity) || !(event.getEntity() instanceof LivingEntity victim)) return;
        if (attacker instanceof Player p) remember(p, victim, "assist");
        if (victim instanceof Player p) remember(p, attacker, "defend");
    }

    private void remember(Player player, Entity target, String action) {
        var config = plugin.getConfig();
        if (!config.getBoolean("combat." + action) || player.getUniqueId().equals(family(target))
                || (!(target instanceof Player) && family(target) != null)) return;
        threats.put(player.getUniqueId(), new Threat(target.getUniqueId(),
                System.currentTimeMillis() + config.getLong("combat.seconds") * 1000));
    }

    void tick(Spider s) {
        if (s.getTarget() != null && !allowed(s, s.getTarget())) s.setTarget(null);
        var config = plugin.getConfig();
        if (!config.getBoolean("companionship") || !s.getPassengers().isEmpty() || s.isLeashed() || s.isInsideVehicle()) return;
        int[] anchor = s.getPersistentDataContainer().get(pets.stay, INTEGER_ARRAY);
        if (anchor != null) {
            Location home = new Location(s.getWorld(), anchor[0] + .5, anchor[1], anchor[2] + .5);
            if (home.isChunkLoaded() && home.distanceSquared(s.getLocation()) > 2.25)
                s.getPathfinder().moveTo(home);
            else s.getPathfinder().stopPathfinding();
            return;
        }
        UUID id = pets.owner(s);
        Player player = Bukkit.getPlayer(id);
        if (player == null || player.isDead() || player.getGameMode() == GameMode.SPECTATOR) return;
        Location goal = player.getLocation();
        double distance = s.getWorld() == goal.getWorld() ? goal.distance(s.getLocation()) : Double.MAX_VALUE;
        if (distance >= config.getDouble("teleport-distance")) {
            Location safe = Riding.landing(goal, s);
            if (safe != null && s.teleport(safe)) return;
        }
        if (distance > 48) return;
        Threat threat = threats.get(id);
        if (threat != null && Bukkit.getEntity(threat.target) instanceof LivingEntity enemy && allowed(s, enemy)) {
            if (s.getTarget() != enemy) {
                var request = new EntityTargetLivingEntityEvent(s, enemy, EntityTargetEvent.TargetReason.CUSTOM);
                if (request.callEvent() && request.getTarget() == enemy) s.setTarget(enemy);
            }
        } else if (distance > config.getDouble("follow-distance")) s.getPathfinder().moveTo(player, 1.15);
    }
}
