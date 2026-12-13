package friends;

import java.util.*;
import io.papermc.paper.event.entity.EntityMoveEvent;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import static friends.SpiderEvent.Kind.*;

final class Riding implements Listener {
    private final Friends plugin;
    private final Records pets;
    private final Map<UUID, Double> starts = new HashMap<>();
    private final Set<UUID> climbed = new HashSet<>();

    Riding(Friends plugin, Records pets) {
        this.plugin = plugin;
        this.pets = pets;
    }

    boolean mount(Spider s, Player p, ItemStack hand) {
        if (pets.isJuvenile(s) || s instanceof CaveSpider || !plugin.getConfig().getBoolean("riding") || !s.isOnGround()
                || !p.isOnline() || p.getFallDistance() > 0 || !p.collidesAt(p.getLocation().subtract(0, .06, 0))
                || s.isInsideVehicle() || p.isInsideVehicle() || s.isLeashed()
                || !p.getUniqueId().equals(pets.owner(s)) || !p.hasLineOfSight(s)
                || !hand.getType().name().equals(plugin.getConfig().getString("mount-item"))
                || !headroom(s, new Vector()) || landing(s.getLocation(), p) == null) return false;
        if (!s.addPassenger(p)) return false;
        s.setTarget(null);
        s.getPathfinder().stopPathfinding();
        pets.emit(s, MOUNTED);
        return true;
    }

    void clear(Spider s) {
        starts.remove(s.getUniqueId());
        climbed.remove(s.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void dismount(EntityDismountEvent e) {
        if (!(e.getDismounted() instanceof Spider s) || !(e.getEntity() instanceof Player p)
                || !p.getUniqueId().equals(pets.owner(s)) || s instanceof CaveSpider) return;
        Location safe = landing(s.getLocation(), p);
        if (safe == null && e.isCancellable() && p.isOnline() && !s.isDead() && !s.isOnGround()) {
            e.setCancelled(true);
            return;
        }
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (p.getVehicle() == s) return;
            clear(s);
            if (safe != null && p.isOnline() && !p.isDead() && !p.isInsideVehicle()
                    && p.getWorld() == safe.getWorld() && p.getLocation().distanceSquared(safe) < 16
                    && valid(safe, p) && p.collidesAt(p.getLocation())) p.teleport(safe);
            pets.emit(s, DISMOUNTED);
        });
    }

    static Location landing(Location center, Entity entity) {
        for (int y : new int[]{0, 1, -1})
            for (int x = -2; x <= 2; x++)
                for (int z = -2; z <= 2; z++) {
                    if (Math.max(Math.abs(x), Math.abs(z)) != 2) continue;
                    Location at = center.toCenterLocation().add(x, y - .5, z);
                    if (valid(at, entity)) return at;
                }
        return null;
    }

    private static boolean valid(Location at, Entity entity) {
        double r = entity.getWidth() / 2;
        if (!clearSpace(at, r, entity.getHeight()) || at.getBlockY() <= at.getWorld().getMinHeight()) return false;
        Material floor = at.clone().subtract(0,1,0).getBlock().getType();
        return floor.isOccluding() && floor != Material.MAGMA_BLOCK && floor != Material.CACTUS
                && floor != Material.CAMPFIRE && !entity.collidesAt(at);
    }

    static boolean clearSpace(Location at, double r, double height) {
        World world = at.getWorld();
        if (at.getY() < world.getMinHeight() || at.getY() + height > world.getMaxHeight()) return false;
        for (int x = Location.locToBlock(at.getX()-r); x <= Location.locToBlock(at.getX()+r); x++)
            for (int z = Location.locToBlock(at.getZ()-r); z <= Location.locToBlock(at.getZ()+r); z++) {
                if (!world.isChunkLoaded(x >> 4, z >> 4)
                        || !world.getWorldBorder().isInside(new Location(world, x+.5, at.getY(), z+.5))) return false;
                for (int y = at.getBlockY(); y < at.getY()+height; y++)
                    if (!world.getBlockAt(x,y,z).getType().isAir()) return false;
            }
        return true;
    }

    private boolean headroom(Spider s, Vector move) {
        Location seat = s.getLocation().add(0, s.getHeight() * .7, 0);
        return clearSpace(seat.add(move), .34, 2.1);
    }

    @EventHandler(ignoreCancelled = true)
    public void checkRiderSpace(EntityMoveEvent e) {
        if (!(e.getEntity() instanceof Spider s) || s.getPassengers().isEmpty()
                || !(s.getPassengers().getFirst() instanceof Player player)
                || !player.getUniqueId().equals(pets.owner(s))) return;
        Location seat = e.getTo().clone().add(0, s.getHeight() * .7, 0);
        if (!clearSpace(seat, .34, 2.1)) e.setCancelled(true);
    }

    void tick(Spider s) {
        if (pets.isJuvenile(s) || s instanceof CaveSpider || !(s.getPassengers().getFirst() instanceof Player p)
                || !p.getUniqueId().equals(pets.owner(s))) return;
        var config = plugin.getConfig();
        if (!config.getBoolean("riding")) {
            if (s.isOnGround()) s.removePassenger(p);
            return;
        }
        s.getPathfinder().stopPathfinding();
        steer(s, Controls.read(p));
    }

    void steer(Spider s, Controls input) {
        var config = plugin.getConfig();
        Vector move = input.movement(config.getDouble("speed"));
        // During descent, stop pushing into the wall to avoid vanilla auto-ascent.
        // Keep checking for contact because isClimbing clears without a horizontal collision.
        boolean adjacent = input.down() && starts.containsKey(s.getUniqueId())
                && s.collidesAt(s.getLocation().add(move));
        boolean wall = config.getBoolean("climbing") && (s.isClimbing() || adjacent) && input.forward() > 0;
        if (wall) {
            double speed = Math.clamp(config.getDouble("climb-speed"), 0, .3);
            if (input.down()) move.zero();
            move.setY(input.down() ? -speed : speed);
            double start = starts.computeIfAbsent(s.getUniqueId(), key -> s.getY());
            if (s.getY() - start >= 1 && climbed.add(s.getUniqueId())) pets.emit(s, CLIMBED);
        } else {
            clear(s);
            if (s.isClimbing() && !config.getBoolean("climbing")) move.zero();
            move.setY(s.isClimbing() ? Math.min(0, s.getVelocity().getY()) : s.getVelocity().getY());
        }
        // Native physics resolves feet and wall collisions. Reserve extra space for step-up.
        Vector check = move.clone().setY(Math.max(.6, move.getY()));
        if (!headroom(s, check) || !headroom(s, move.clone().setY(0))) {
            move.zero().setY(Math.min(0, s.getVelocity().getY()));
        }
        s.setRotation(input.yaw(), 0);
        s.setVelocity(move);
    }
}
