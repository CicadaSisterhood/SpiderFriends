package friends;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.damage.DamageType;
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

    record Failure(int tick, int count, Location goal, boolean airborne) {
        int delay() { return 10 << Math.min(count - 1, 3); }

        boolean reset(Location current, boolean grounded) {
            return airborne && grounded || goal.getWorld() != current.getWorld()
                    || goal.distanceSquared(current) >= 64;
        }
    }
    private final Map<UUID, Failure> failures = new HashMap<>();

    private record Trace(String state, int tick) {}
    private final Map<UUID, Trace> traces = new HashMap<>();

    private static final int PROTECTION_TICKS = 60;
    private record Landing(int tick, Location destination) {}
    private final Map<UUID, Landing> landings = new HashMap<>();

    private String motion(Spider s) {
        Landing last = landings.get(s.getUniqueId());
        return "grounded=" + s.isOnGround() + " fallDistance=" + s.getFallDistance()
                + " verticalVelocity=" + s.getVelocity().getY()
                + (last == null ? " ticksSinceTeleport=none"
                        : " ticksSinceTeleport=" + (Bukkit.getCurrentTick() - last.tick)
                        + " lastTeleportDestination=" + position(last.destination));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void protectLanding(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Spider s)) return;
        DamageType type = e.getDamageSource().getDamageType();
        if (!type.equals(DamageType.FALL) && !type.equals(DamageType.STALAGMITE)) return;
        Landing last = landings.get(s.getUniqueId());
        if (last != null && Bukkit.getCurrentTick() - last.tick < PROTECTION_TICKS
                && pets.owner(s) != null) e.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void damageTrace(EntityDamageEvent e) {
        if (e.getEntity() instanceof Spider s && plugin.getConfig().getBoolean("teleport-debug")
                && pets.owner(s) != null)
            trace(s, "damage", null, motion(s) + " damageCause=" + e.getCause()
                    + " damageType=" + e.getDamageSource().getDamageType().getKey()
                    + " finalDamage=" + e.getFinalDamage() + " healthBefore=" + s.getHealth()
                    + " damageCancelled=" + e.isCancelled());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void deathTrace(EntityDeathEvent e) {
        if (e.getEntity() instanceof Spider s && plugin.getConfig().getBoolean("teleport-debug")
                && pets.owner(s) != null)
            trace(s, "death", null, motion(s) + " damageType=" + e.getDamageSource().getDamageType().getKey());
    }

    void forget(Spider s) {
        landings.remove(s.getUniqueId());
        failures.remove(s.getUniqueId());
        traces.remove(s.getUniqueId());
    }

    private static String position(Location at) {
        return String.format(Locale.ROOT, "%s(%.2f,%.2f,%.2f)", at.getWorld().getName(),
                at.getX(), at.getY(), at.getZ());
    }

    void trace(Spider s, String state, Location goal, String details) {
        if (!plugin.getConfig().getBoolean("teleport-debug")) return;
        int now = Bukkit.getCurrentTick();
        Trace last = traces.get(s.getUniqueId());
        if (details == null && last != null && last.state.equals(state) && now - last.tick < 100) return;
        if (details == null) traces.put(s.getUniqueId(), new Trace(state, now));
        else if (!state.equals("sample")) traces.remove(s.getUniqueId());
        Location from = s.getLocation();
        String target = goal == null ? "" : " goal=" + position(goal);
        if (goal != null && goal.getWorld() == from.getWorld())
            target += String.format(Locale.ROOT, " distance=%.3f", from.distance(goal));
        UUID owner = pets.owner(s);
        Player player = owner == null ? null : Bukkit.getPlayer(owner);
        if (player != null) {
            var v = player.getVelocity();
            target += " ownerGrounded=" + player.isOnGround() + " ownerFlying=" + player.isFlying()
                    + " ownerGameMode=" + player.getGameMode()
                    + String.format(Locale.ROOT, " ownerVelocity=(%.3f,%.3f,%.3f)", v.getX(), v.getY(), v.getZ());
        }
        Failure failed = failures.get(s.getUniqueId());
        plugin.getLogger().info("[teleport] tick=" + now + " spider=" + s.getUniqueId()
                + " owner=" + owner + " spiderWidth=" + s.getWidth()
                + " pathfindingActive=" + s.getPathfinder().hasPath()
                + " consecutiveFailures=" + (failed == null ? 0 : failed.count)
                + " state=" + state + " spiderAt=" + position(from) + target
                + " threshold=" + plugin.getConfig().getDouble("teleport-distance", 12)
                + (details == null ? "" : " " + details));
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
        Landing last = landings.get(s.getUniqueId());
        if (last != null && Bukkit.getCurrentTick() - last.tick <= 60 && config.getBoolean("teleport-debug"))
            trace(s, "sample", null, motion(s));
        String blocked = !config.getBoolean("companionship") ? "disabled"
                : !s.getPassengers().isEmpty() ? "passenger" : s.isLeashed() ? "leashed"
                : s.isInsideVehicle() ? "vehicle" : null;
        if (blocked != null) {
            failures.remove(s.getUniqueId());
            trace(s, blocked, null, null);
            return;
        }
        int[] anchor = s.getPersistentDataContainer().get(pets.stay, INTEGER_ARRAY);
        if (anchor != null) {
            failures.remove(s.getUniqueId());
            trace(s, "stay", null, null);
            Location home = new Location(s.getWorld(), anchor[0] + .5, anchor[1], anchor[2] + .5);
            if (home.isChunkLoaded() && home.distanceSquared(s.getLocation()) > 2.25)
                s.getPathfinder().moveTo(home);
            else s.getPathfinder().stopPathfinding();
            return;
        }
        UUID id = pets.owner(s);
        if (id == null || pets.mode(s) != SpiderAPI.Mode.FOLLOW) {
            failures.remove(s.getUniqueId());
            trace(s, id == null ? "unowned" : "not_following", null, null);
            return;
        }
        Player player = Bukkit.getPlayer(id);
        String unavailable = player == null ? "offline" : player.isDead() ? "dead"
                : player.getGameMode() == GameMode.SPECTATOR ? "spectator"
                : player.getWorld() != s.getWorld() ? "different_world" : null;
        if (unavailable != null) {
            failures.remove(s.getUniqueId());
            trace(s, unavailable, player == null ? null : player.getLocation(), null);
            return;
        }
        Location goal = player.getLocation();
        double distance = goal.distance(s.getLocation());
        if (distance >= config.getDouble("teleport-distance", 12)) {
            if (catchUp(s, goal, player.isOnGround() && !player.isFlying())) return;
        } else {
            failures.remove(s.getUniqueId());
            trace(s, "within_range", goal, null);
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

    boolean canRetry(Spider s, int now) {
        Failure failed = failures.get(s.getUniqueId());
        return failed == null || now - failed.tick >= failed.delay();
    }

    boolean catchUp(Spider s, Location goal, boolean grounded) {
        int now = Bukkit.getCurrentTick();
        UUID id = s.getUniqueId();
        Failure last = failures.get(id);
        if (last != null && last.reset(goal, grounded)) {
            failures.remove(id);
            last = null;
        } else if (last != null && !grounded && !last.airborne) {
            // Remember takeoff even if it happens entirely during the cooldown.
            failures.put(id, new Failure(last.tick, last.count, last.goal, true));
        }
        if (!canRetry(s, now)) {
            trace(s, "cooldown", goal, null);
            return false;
        }
        boolean debug = plugin.getConfig().getBoolean("teleport-debug");
        List<Attempt> attempts = debug ? new ArrayList<>() : null;
        long start = debug ? System.nanoTime() : 0;
        int previous = last == null ? 0 : last.count;
        Location at = search(s, goal, PRIMARY, grounded, attempts);
        boolean fallback = at == null && previous >= 2;
        if (fallback) at = search(s, goal, FALLBACK, grounded, attempts);
        String stats = debug ? "searchDurationMicros=" + (System.nanoTime() - start) / 1000
                + " fallback=" + fallback + " candidates=" + attempts.size()
                + " previousFailures=" + previous : null;
        if (at != null) {
            at.setDirection(s.getLocation().getDirection());
            Location before = debug ? s.getLocation() : null;
            if (s.teleport(at)) {
                failures.remove(id);
                if (debug) trace(s, "success", goal, "start=" + position(before)
                        + " initialDistance=" + before.distance(goal)
                        + " verticalOffset=" + (at.getBlockY() - goal.getBlockY())
                        + " " + stats + describe(attempts));
                s.getPathfinder().stopPathfinding();
                s.setFallDistance(0);
                landings.put(id, new Landing(now, s.getLocation()));
                return true;
            }
        }
        Failure failed = new Failure(now, previous + 1, goal.clone(), !grounded);
        failures.put(id, failed);
        if (debug) trace(s, at != null ? "teleport_denied" : "no_landing", goal,
                "retryTick=" + (now + failed.delay()) + " " + stats + describe(attempts));
        return false;
    }

    record Offset(int x, int z) {}
    static final List<Offset> PRIMARY = ring(2, 3);
    static final List<Offset> FALLBACK = ring(4, 5);
    private static final int[] HEIGHTS = {0, -1, 1, -2};

    private static List<Offset> ring(int min, int max) {
        List<Offset> offsets = new ArrayList<>();
        for (int x = -max; x <= max; x++)
            for (int z = -max; z <= max; z++)
                if (Math.max(Math.abs(x), Math.abs(z)) >= min) offsets.add(new Offset(x, z));
        return List.copyOf(offsets);
    }

    record Attempt(Offset offset, int dy, String reason) {}

    private static String describe(List<Attempt> attempts) {
        var text = new StringJoiner(" ", " attempts=", "");
        for (Attempt a : attempts)
            text.add(a.offset.x + "," + a.dy + "," + a.offset.z + "=" + (a.reason == null ? "valid" : a.reason));
        return text.toString();
    }

    static Location search(Spider s, Location goal, List<Offset> ring, boolean grounded, List<Attempt> attempts) {
        var choices = new ArrayList<>(ring);
        Collections.shuffle(choices);
        Location base = goal.toCenterLocation().subtract(0, .5, 0);
        for (int i = 0; i < Math.min(10, choices.size()); i++) {
            Offset offset = choices.get(i);
            for (int dy : HEIGHTS) {
                Location at = base.clone().add(offset.x, dy, offset.z);
                String reason = rejection(s, at, attempts != null);
                if (reason == null) reason = approachRisk(at, goal, grounded);
                if (attempts != null) attempts.add(new Attempt(offset, dy, reason));
                if (reason == null) return at;
            }
        }
        return null;
    }

    private static String approachRisk(Location at, Location goal, boolean grounded) {
        World world = at.getWorld();
        int floor = at.getBlockY()-1;
        if (!grounded) {
            // A flying owner can change direction over empty space. Require a broad shelf.
            for (int x = at.getBlockX()-2; x <= at.getBlockX()+2; x++)
                for (int z = at.getBlockZ()-2; z <= at.getBlockZ()+2; z++)
                    if (depth(world, x, floor, z, 1) < 0) return "narrow_shelf";
        }

        // Check the center line of the first few steps, without projecting beyond the owner.
        double dx = goal.getX()-at.getX(), dz = goal.getZ()-at.getZ();
        double span = Math.max(Math.abs(dx), Math.abs(dz));
        int steps = (int) Math.ceil(span);
        for (int i = 1; i <= Math.min(3, steps); i++) {
            int x = Location.locToBlock(at.getX() + dx*i/steps);
            int z = Location.locToBlock(at.getZ() + dz*i/steps);
            if (depth(world, x, floor, z, grounded ? 3 : 1) < 0) return "approach_drop";
        }
        return null;
    }

    static boolean safe(Spider s, Location at) {
        return rejection(s, at, false) == null;
    }

    private static boolean hazardous(org.bukkit.block.Block block) {
        if (block.isLiquid() || block.getBlockData() instanceof org.bukkit.block.data.Waterlogged water
                && water.isWaterlogged()) return true;
        return switch (block.getType()) {
            case MAGMA_BLOCK, FIRE, SOUL_FIRE, CAMPFIRE, SOUL_CAMPFIRE, CACTUS, SWEET_BERRY_BUSH,
                    WITHER_ROSE, POWDER_SNOW, POINTED_DRIPSTONE, BUBBLE_COLUMN, COBWEB,
                    NETHER_PORTAL, END_PORTAL, END_GATEWAY, WATER, LAVA -> true;
            default -> false;
        };
    }

    private static String blockPosition(org.bukkit.block.Block b) {
        return b.getX() + "," + b.getY() + "," + b.getZ();
    }

    // Depth below the expected floor, or -1 for a hazard or an unverified drop.
    private static int depth(World world, int x, int y, int z, int limit) {
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return -1;
        for (int d = 0; d <= limit && y-d >= world.getMinHeight(); d++) {
            var block = world.getBlockAt(x, y-d, z);
            if (hazardous(block)) return -1;
            if (block.getBlockData().isFaceSturdy(org.bukkit.block.BlockFace.UP,
                    org.bukkit.block.BlockSupport.FULL)) return d;
            if (!block.isPassable()) return -1;
        }
        return -1;
    }

    private static String rejection(Spider s, Location at, boolean debug) {
        World world = s.getWorld();
        double r = s.getWidth() / 2;
        if (at.getWorld() != world) return "different_world";
        if (at.getY() <= world.getMinHeight()
                || at.getY() + s.getHeight() > world.getMaxHeight()) return "height";
        var border = world.getWorldBorder();
        if (!border.isInside(at.clone().add(r, 0, r)) || !border.isInside(at.clone().subtract(r, 0, r)))
            return "border";
        int cx = at.getBlockX(), cz = at.getBlockZ(), yFloor = at.getBlockY()-1;
        if (depth(world, cx, yFloor, cz, 0) < 0) return "support";
        // Check at least one step around the landing, even for a narrow cave spider.
        int radius = Math.max(1, (int) Math.ceil(r - .5));
        for (int x = cx-radius; x <= cx+radius; x++)
            for (int z = cz-radius; z <= cz+radius; z++) {
                if ((x != cx || z != cz) && depth(world, x, yFloor, z, 3) < 0)
                    return debug ? "unsafe_edge@" + x + "," + yFloor + "," + z : "unsafe_edge";
                if (Math.abs(x-cx) >= r+.5 || Math.abs(z-cz) >= r+.5) continue;
                for (int y = at.getBlockY(); y < at.getY()+s.getHeight(); y++) {
                    var block = world.getBlockAt(x,y,z);
                    if (hazardous(block) || !block.isPassable())
                        return debug ? "obstruction:" + block.getType() + "@" + blockPosition(block) : "obstruction";
                }
            }
        return s.collidesAt(at) ? "collision" : null;
    }
}
