package friends;

import java.util.*;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.event.*;
import org.bukkit.inventory.ItemStack;
import static friends.SpiderEvent.Kind.*;

public final class Probe extends Friends {
    final List<SpiderEvent.Kind> events = new ArrayList<>();
    @EventHandler
    public void join(org.bukkit.event.player.PlayerJoinEvent e) {
        if (!Boolean.getBoolean("clientTest")) return;
        Player player = e.getPlayer();
        Location at = player.getWorld().getSpawnLocation().add(8.5, 5, 8.5);
        for (int x=-5;x<=5;x++) for(int z=-5;z<=5;z++)
            at.clone().add(x,-1,z).getBlock().setType(Material.STONE);
        for (int x=-4;x<=4;x++) for(int z=2;z<=5;z++) for(int y=0;y<3;y++)
            at.clone().add(x,y,z).getBlock().setType(Material.STONE);
        Spider s = at.getWorld().spawn(at, Spider.class, false, null);
        getConfig().set("ordinary.chance",1.0);
        player.getInventory().setItemInMainHand(new ItemStack(Material.ROTTEN_FLESH,2));
        new org.bukkit.event.player.PlayerInteractEntityEvent(player,s).callEvent();
        check(player.getInventory().getItemInMainHand().getAmount()==1 && events.contains(TAMED), "player tame");
        player.teleport(at.clone().add(0,0,-2));
        Bukkit.getScheduler().runTaskLater(this, () -> {
            try {
                check(!ai.allowed(s,player), "owner protection");
                s.setTarget(player);
                ai.tick(s);
                check(s.getTarget()==null, "owner target cleared");
                check(Controls.read(player).forward()==1, "Java input");
                var enemy = at.getWorld().spawn(at.clone().add(3,0,0), Cow.class);
                enemy.damage(1,player);
                ai.tick(s);
                check(s.getTarget()==enemy, "assist");
                enemy.remove();
                player.getInventory().setItemInMainHand(new ItemStack(Material.SADDLE));
                new org.bukkit.event.player.PlayerInteractEntityEvent(player,s).callEvent();
                if (!RIDING_ENABLED) {
                    check(!player.isInsideVehicle() && !events.contains(MOUNTED), "riding disabled");
                    verifyAura(player, at);
                    return;
                }
                check(player.getVehicle()==s, "mount");
                double z = s.getZ();
                Bukkit.getScheduler().runTaskLater(this, () -> {
                    check(s.getZ() > z+.5 && player.getVehicle()==s && events.contains(MOUNTED), "ridden movement");
                    check(events.contains(CLIMBED) && s.getY()>=at.getY()+2.9, "mounted wall");
                    player.leaveVehicle();
                    Bukkit.getScheduler().runTaskLater(this, () -> {
                        check(events.contains(DISMOUNTED) && !player.isInsideVehicle(), "dismount");
                        finish();
                    }, 3);
                }, 24);
            } catch (Throwable error) { error.printStackTrace(); Bukkit.shutdown(); }
        }, 20);
    }
    void verifyAura(Player viewer, Location origin) {
        var center = origin.clone().add(0, 10, 0);
        for (int x=-7; x<=7; x++) for (int z=-7; z<=7; z++) for (int y=-1; y<=4; y++)
            if (Math.abs(x)==7 || Math.abs(z)==7 || y==-1 || y==4)
                center.clone().add(x,y,z).getBlock().setType(Material.STONE, false);
        viewer.teleport(center);
        getConfig().set("companionship", false);
        List<Spider> group = new ArrayList<>();
        for (int x=-5; x<=5; x+=2) for (int z=-5; z<=5; z+=2) {
            var pos = center.clone().add(x,0,z);
            Spider pet = group.size()%2 == 0 ? pos.getWorld().spawn(pos, Spider.class)
                    : pos.getWorld().spawn(pos, CaveSpider.class);
            pet.setAware(false);
            pets.assign(pet, viewer.getUniqueId(), TAMED);
            group.add(pet);
        }
        Bukkit.getScheduler().runTaskLater(this, () -> {
            try {
                check(center.clone().add(0,1,0).getBlock().getLightLevel()==0, "dark room");
                var timing = diagnostics.log.operation();
                int deliveries = 0;
                for (var pet : group) {
                    int received = 0;
                    for (int tick=0; tick<aura.interval(); tick++) received += aura.display(pet, tick);
                    if (received != 1) throw new AssertionError(pet.getType() + " deliveries=" + received);
                    deliveries += received;
                }
                timing.stop();
                check(deliveries == 36, "36 pets, one viewer, 16 simulated ticks in " + timing.micros() + " us");
                finish();
            } catch (Throwable error) { error.printStackTrace(); Bukkit.shutdown(); }
        }, 30);
    }

    @EventHandler public void record(SpiderEvent e) { events.add(e.kind); }

    @Override public void onEnable() {
        super.onEnable();
        getConfig().set("teleport-jsonl", true);
        getConfig().set("juveniles.debug", true);
        if (Boolean.getBoolean("clientTest")) {
            Bukkit.getScheduler().runTaskLater(this, Bukkit::shutdown, 400);
            return;
        }
        Bukkit.getScheduler().runTaskLater(this, () -> {
            try { verify(); }
            catch (Throwable failure) { failure.printStackTrace(); Bukkit.shutdown(); }
        }, 20);
    }

    void check(boolean value, String label) {
        if (!value) throw new AssertionError(label);
        getLogger().info("PASS " + label);
    }

    void verifyGrowth(Location at, CaveSpider cave, UUID owner, UUID a, UUID b) {
        Spider child = pets.loaded.values().stream().filter(pets::isJuvenile).findFirst().orElseThrow();
        check(pets.remainingGrowthTicks(child)==24000 && !feeding.ready(child)
                && child.getAttribute(org.bukkit.attribute.Attribute.SCALE).getValue()==.6, "juvenile size and breeding lock");
        var food = new ItemStack(Material.ROTTEN_FLESH, 3);
        check(!feeding.offer(child,owner.equals(a)?b:a,food,0) && food.getAmount()==3, "owner growth only");
        child.setHealth(child.getHealth()-1);
        check(feeding.offer(child,owner,new ItemStack(Material.BEEF),0)
                && pets.remainingGrowthTicks(child)==24000, "juvenile healing");
        ai.toggle(child);
        var wall = at.clone().add(1,0,0).getBlock();
        wall.setType(Material.STONE);
        getConfig().set("juveniles.feeding.acceleration",1.0);
        check(feeding.offer(child,owner,food,0) && pets.remainingGrowthTicks(child)==0
                && pets.isJuvenile(child) && !events.contains(MATURED), "defer growth beside wall");
        check(!feeding.offer(child,owner,food,0) && food.getAmount()==2, "no wasted growth food");
        wall.setType(Material.AIR);
        growth.tick(child);
        growth.tick(child);
        check(!pets.isJuvenile(child) && feeding.ready(child) && Collections.frequency(events,MATURED)==1
                && child.getAttribute(org.bukkit.attribute.Attribute.SCALE).getValue()==1 && pets.mode(child)==SpiderAPI.Mode.STAY,
                "safe maturation preserves stay");
        ai.toggle(child);
        getConfig().set("juveniles.feeding.acceleration",.1);
        var mate = at.getWorld().spawn(at, CaveSpider.class, false, null);
        pets.assign(mate,a,TAMED);
        var eyes = new ItemStack(Material.FERMENTED_SPIDER_EYE,3);
        feeding.offer(mate,a,eyes,0);
        feeding.breed(cave);
        Spider baby = pets.loaded.values().stream().filter(pets::isJuvenile).findFirst().orElseThrow();
        getConfig().set("breeding",false);
        check(baby instanceof CaveSpider && feeding.offer(baby,a,eyes,0)
                && pets.remainingGrowthTicks(baby)==21600 && !baby.getPersistentDataContainer().has(pets.love),
                "cave growth without breeding");
        pets.assign(baby,b,TRANSFERRED);
        check(pets.remainingGrowthTicks(baby)==21600, "growth survives transfer");
        getConfig().set("breeding",true);
    }

    void verify() {
        World world = Bukkit.getWorlds().getFirst();
        Location at = world.getSpawnLocation().add(.5, 5, .5);
        at.getChunk().addPluginChunkTicket(this);
        UUID a = new UUID(1, 1), b = new UUID(2, 2);
        if (pets.hasTamed(a, EntityType.SPIDER)) {
            Spider saved = pets.loaded.values().stream().filter(s -> pets.mode(s) == SpiderAPI.Mode.STAY).findFirst().orElseThrow();
            check(a.equals(pets.owner(saved)) && pets.count(a) >= 2, "restart persistence");
            Spider baby = pets.loaded.values().stream().filter(pets::isJuvenile).findFirst().orElseThrow();
            // The chunk ticket loads the entity this tick. Paper refreshes its dimensions on tick.
            Bukkit.getScheduler().runTaskLater(this, () -> {
                try {
                    long left = pets.remainingGrowthTicks(baby);
                    check(baby instanceof CaveSpider && b.equals(pets.owner(baby)) && left > 20000 && left < 21600
                            && Math.abs(baby.getWidth()-.42)<.001, "juvenile restart persistence");
                    finish();
                } catch (Throwable error) { error.printStackTrace(); Bukkit.shutdown(); }
            }, 10);
            return;
        }
        Spider s = world.spawn(at, Spider.class, false, null);
        CaveSpider cave = world.spawn(at, CaveSpider.class, false, null);
        Spider other = world.spawn(at, Spider.class, false, null);
        ItemStack meat = new ItemStack(Material.ROTTEN_FLESH, 6);
        ItemStack eyes = new ItemStack(Material.FERMENTED_SPIDER_EYE, 2);
        check(!feeding.offer(cave,a,meat,0) && meat.getAmount()==6 && ai.allowed(cave,s), "wild");
        check(feeding.offer(s,a,meat,.99) && meat.getAmount()==5 && pets.owner(s)==null, "failure");
        check(feeding.offer(s,a,meat,0) && meat.getAmount()==4 && events.equals(List.of(TAMED)), "tame");
        restore(s);
        restore(s);
        check(pets.loaded.size()==1 && pets.count(a)==1 && !s.getRemoveWhenFarAway() && s.getDespawnInPeacefulOverride()==net.kyori.adventure.util.TriState.FALSE && s.isAware(), "restore");
        ai.toggle(s);
        check(pets.mode(s)==SpiderAPI.Mode.STAY, "stay");
        ai.toggle(s);
        check(pets.mode(s)==SpiderAPI.Mode.FOLLOW, "follow");
        ItemStack beef = new ItemStack(Material.BEEF,2);
        check(!feeding.offer(s,a,beef,0) && beef.getAmount()==2, "full");
        s.setHealth(s.getHealth()-2);
        check(feeding.offer(s,a,beef,0) && beef.getAmount()==1 && events.contains(HEALED), "heal");
        feeding.offer(cave,a,eyes,0);
        feeding.offer(cave,a,eyes,0);
        feeding.offer(s,a,meat,0);
        feeding.breed(s);
        check(pets.count(a)==2 && !ai.allowed(s,cave) && !events.contains(BRED), "species and family");
        feeding.offer(other,b,meat,0);
        feeding.offer(other,b,meat,0);
        feeding.breed(s);
        UUID id = s.getUniqueId().compareTo(other.getUniqueId()) < 0 ? a : b;
        check(pets.count(id)==(id.equals(a)?3:2) && events.contains(BRED) && !feeding.ready(s), "breed");
        verifyGrowth(at, cave, id, a, b);
        int before = pets.count(a);
        pets.assign(other, a, TRANSFERRED);
        check(pets.count(a) == before+1 && events.contains(TRANSFERRED), "transfer");
        getConfig().set("teleport-debug", true);
        other.damage(100);
        getConfig().set("teleport-debug", false);
        check(pets.count(a) == before && events.contains(DIED), "death");
        ai.toggle(s);

        check(Math.abs(new Controls(1,1,90,false).movement(2).length()-.4)<.0001, "diagonal speed cap");
        check(new Controls(1,0,90,false).movement(.25).getX() < -.24, "heading");
        Location floor = at.clone().add(0,-1,0);
        for (int x=-4;x<=4;x++) for(int z=-4;z<=4;z++)
            floor.clone().add(x,0,z).getBlock().setType(Material.STONE);
        check(Riding.clearSpace(at,.34,2.1), "open space");
        at.clone().add(0,2,0).getBlock().setType(Material.STONE);
        check(!Riding.clearSpace(at,.34,2.1), "ceiling");
        at.clone().add(0,2,0).getBlock().setType(Material.AIR);
        check(Riding.landing(at,s)!=null, "safe landing");
        Location center = at.toCenterLocation().subtract(0,.5,0);
        check(Companions.safe(s, center), "flat follow destination");
        var edge = center.clone().add(1,0,1).getBlock();
        for (var plant : List.of(Material.SHORT_GRASS, Material.TALL_GRASS, Material.LEAF_LITTER, Material.POPPY)) {
            edge.setType(plant, false);
            check(Companions.safe(s, center), "harmless vegetation " + plant);
        }
        for (var hazard : List.of(Material.STONE, Material.LAVA, Material.FIRE, Material.WATER,
                Material.SWEET_BERRY_BUSH, Material.WITHER_ROSE, Material.CACTUS, Material.POWDER_SNOW)) {
            edge.setType(hazard, false);
            check(!Companions.safe(s, center), "wide spider clearance " + hazard);
        }
        check(Companions.safe(cave, center), "narrow cave spider clearance");
        edge.setType(Material.AIR, false);
        var support = edge.getRelative(0,-1,0);
        support.setType(Material.AIR, false);
        check(!Companions.safe(s, center), "deep exposed corner");
        var lower = support.getRelative(0,-3,0);
        lower.setType(Material.STONE, false);
        check(Companions.safe(s, center), "three-block corner drop");
        for (var hazard : List.of(Material.POINTED_DRIPSTONE, Material.LAVA)) {
            lower.setType(hazard, false);
            check(!Companions.safe(s, center), "hazard below edge " + hazard);
        }
        lower.setType(Material.STONE, false);
        var footing = center.getBlock().getRelative(0,-1,0);
        footing.setType(Material.AIR, false);
        check(!Companions.safe(s, center), "missing center support");
        for (var solid : List.of(Material.GLASS, Material.ICE, Material.STONE)) {
            footing.setType(solid, false);
            check(Companions.safe(s, center), "sturdy footing " + solid);
        }
        for (var hazard : List.of(Material.MAGMA_BLOCK, Material.LAVA, Material.CAMPFIRE)) {
            support.setType(hazard, false);
            check(!Companions.safe(s, center), "unsafe support " + hazard);
        }
        support.setType(Material.STONE, false);
        check(!Companions.safe(s, center.clone().add(0,world.getMaxHeight()-center.getY(),0)), "world ceiling");
        World nether = Bukkit.getWorlds().stream().filter(w -> w.getEnvironment() == World.Environment.NETHER)
                .findFirst().orElseThrow();
        check(!Companions.safe(s, new Location(nether, center.getX(), center.getY(), center.getZ())), "other world");
        check(new HashSet<>(Companions.PRIMARY).size() == 40 && Companions.PRIMARY.stream()
                .allMatch(o -> Math.max(Math.abs(o.x()), Math.abs(o.z())) >= 2
                        && Math.max(Math.abs(o.x()), Math.abs(o.z())) <= 3), "distinct eligible columns");
        for (int dy : new int[]{0, 1, -1, 2}) {
            var found = Companions.search(s, center.clone().add(0,dy,0), Companions.PRIMARY, true, null);
            check(found != null && found.getY() == center.getY(), "terrain height from offset " + dy);
        }
        check(Companions.search(s, center.clone().add(0,3,0), Companions.PRIMARY, true, null) == null,
                "bounded vertical search");
        testIncident(s);
        int now = Bukkit.getCurrentTick();
        getConfig().set("teleport-debug", true);
        Location sky = center.clone().add(0,10,0);
        check(!ai.catchUp(s, sky, false), "no landing in midair");
        check(!ai.catchUp(s, sky, false), "debug respects cooldown");
        getConfig().set("teleport-debug", false);
        check(!ai.canRetry(s, now+9) && ai.canRetry(s, now+10) && ai.canRetry(cave, now), "per-spider retry delay");
        for (int i = 1; i <= 5; i++) {
            var failure = new Companions.Failure(now, i, sky, true);
            check(failure.delay() == Math.min(80, 10 << (i-1)), "backoff " + i);
            check(failure.reset(sky, true) && !failure.reset(sky, false)
                    && failure.reset(sky.clone().add(8,0,0), false), "landing and movement reset " + i);
        }
        check(Companions.FALLBACK.size() == 72 && Companions.FALLBACK.stream().allMatch(o ->
                Math.max(Math.abs(o.x()), Math.abs(o.z())) >= 4 && Math.max(Math.abs(o.x()), Math.abs(o.z())) <= 5),
                "bounded fallback ring");
        ai.forget(s);
        for (int y=0;y<9;y++) for(int z=-3;z<=3;z++)
            at.clone().add(2,y,z).getBlock().setType(Material.STONE);
        s.customName(net.kyori.adventure.text.Component.text("Charlotte"));
        // Drive a real tamed spider horizontally into the wall, without adding lift.
        ai.toggle(s);
        Bukkit.getScheduler().runTaskTimer(this, task -> {
            if (s.isClimbing() && s.getY()>at.getY()+1) {
                task.cancel();
                try {
                    check(events.contains(RENAMED), "rename");
                    check(s.isAware(), "natural wall climb");
                    testSteering(s);
                } catch (Throwable error) { error.printStackTrace(); Bukkit.shutdown(); }
            } else {
                s.setVelocity(s.getVelocity().setX(.22));
            }
        }, 1, 1);
        Bukkit.getScheduler().runTaskLater(this, Bukkit::shutdown, 240);
    }

    void testSteering(Spider s) {
        double start = s.getY();
        Bukkit.getScheduler().runTaskTimer(this, task -> {
            try {
                boolean descend = events.contains(CLIMBED);
                riding.steer(s, new Controls(1, 0, -90, descend));
                if (descend && s.getY() < start + .5) {
                    task.cancel();
                    check(Collections.frequency(events, CLIMBED) == 1, "wall ascent and descent");
                    testRecovery(s);
                }
            } catch (Throwable error) { error.printStackTrace(); Bukkit.shutdown(); }
        }, 1, 1);
    }

    void testIncident(Spider s) {
        // Saved cave surface: rows Z=-1299 through -1306, columns X=-69 through -67.
        // Positive cover counts mark dripstone, negative counts mark water,
        // substituting stone for buried ores and static water for flowing water.
        int[][] surface = {
            {39,48,35}, {48,48,48}, {34,48,30}, {31,32,31},
            {28,28,27}, {28,27,27}, {29,28,29}, {29,29,28}
        };
        int[][] cover = {
            {0,0,4}, {0,0,0}, {0,0,0}, {2,2,3},
            {0,0,0}, {1,0,1}, {-2,1,2}, {-1,-2,1}
        };
        World world = s.getWorld();
        for (int row=0; row<surface.length; row++) for (int col=0; col<3; col++) {
            int x = col-69, z = -1299-row, top = surface[row][col];
            int spikes = Math.max(0, cover[row][col]);
            int water = Math.max(0, -cover[row][col]);
            for (int y=24; y<=top; y++) {
                var block = world.getBlockAt(x,y,z);
                if (y > top-spikes) {
                    String shape = y == top ? "tip" : y == top-1 ? "frustum" : y == top-spikes+1 ? "base" : "middle";
                    block.setBlockData(Bukkit.createBlockData(
                            "minecraft:pointed_dripstone[vertical_direction=up,thickness=" + shape + "]"), false);
                } else block.setType(y > top-water ? Material.WATER : Material.STONE, false);
            }
        }
        var ledge = new Location(world,-67.5,49,-1299.5);
        var owner = new Location(world,-65.44,50.22,-1303.89);
        var offset = List.of(new Companions.Offset(-2,4));
        check(!s.collidesAt(ledge) && ledge.clone().subtract(0,1,0).getBlock().getType() == Material.STONE,
                "incident has clearance and center support");
        check(!Companions.safe(s, ledge) && Companions.search(s, owner, offset, true, null) == null,
                "reject recorded dripstone ledge at tick 1789");
        for (int x=-69;x<=-67;x++) for (int z=-1301;z<=-1299;z++)
            world.getBlockAt(x,48,z).setType(Material.STONE,false);
        check(Companions.safe(s, ledge), "leveling the four corners restores safe footing");
        var attempts = new ArrayList<Companions.Attempt>();
        check(Companions.search(s, owner, offset, true, attempts) == null
                && attempts.stream().anyMatch(a -> "approach_drop".equals(a.reason())),
                "owner-facing cliff beyond the landing");
        for (int x=-69;x<=-66;x++) for (int z=-1303;z<=-1302;z++)
            world.getBlockAt(x,48,z).setType(Material.STONE,false);
        check(ledge.equals(Companions.search(s, owner, offset, true, null)), "grounded owner with safe approach");
        check(Companions.search(s, owner, offset, false, null) == null, "wait above narrow shelf");
        for (int x=-70;x<=-66;x++) for (int z=-1302;z<=-1298;z++)
            world.getBlockAt(x,48,z).setType(Material.STONE,false);
        check(ledge.equals(Companions.search(s, owner, offset, false, null)), "airborne owner above broad shelf");
    }

    void testRecovery(Spider s) {
        // Use a separate retry history because the normal tick sees the fixture owner as offline.
        var follower = new Companions(this, pets);
        Location home = s.getLocation();
        Location goal = home.toCenterLocation().add(0, 15.5, 0);
        s.setAware(false);
        for (int x=-6; x<=6; x++) for (int z=-6; z<=6; z++)
            goal.clone().add(x,-4,z).getBlock().setType(Material.STONE, false);
        for (var o : Companions.FALLBACK) {
            goal.clone().add(o.x(), -1, o.z()).getBlock().setType(Material.GRASS_BLOCK, false);
            goal.clone().add(o.x(), 0, o.z()).getBlock().setType(Material.SHORT_GRASS, false);
        }
        getConfig().set("teleport-debug", true);
        int start = Bukkit.getCurrentTick();
        check(!follower.catchUp(s, goal, true), "primary ring blocked");
        Bukkit.getScheduler().runTaskTimer(this, task -> {
            try {
                int elapsed = Bukkit.getCurrentTick() - start;
                if (elapsed < 30) {
                    check(!follower.catchUp(s, goal, true), "no early fallback at " + elapsed);
                    return;
                }
                task.cancel();
                check(follower.catchUp(s, goal, true), "fallback after two failures");
                var landed = s.getLocation().subtract(goal);
                double radius = Math.max(Math.abs(landed.getX()), Math.abs(landed.getZ()));
                check(radius >= 4 && radius <= 5 && landed.getY() == 0, "safe outer meadow");

                for (var o : Companions.PRIMARY)
                    goal.clone().add(o.x(), -1, o.z()).getBlock().setType(Material.ICE, false);
                check(s.teleport(home), "reset before landing");
                checkDamage(s, DamageType.FALL, false, "ordinary teleport");
                check(!ai.catchUp(s, goal.clone().add(0,4,0), false), "owner airborne");
                check(ai.catchUp(s, goal, true), "landing bypasses cooldown");
                ai.tick(s);
                testProtection(s, home);
            } catch (Throwable error) { error.printStackTrace(); Bukkit.shutdown(); }
        }, 10, 10);
    }

    void checkDamage(Spider s, DamageType type, boolean protectedNow, String label) {
        double before = s.getHealth();
        s.setNoDamageTicks(0);
        s.damage(1, DamageSource.builder(type).build());
        check(protectedNow ? s.getHealth() == before : s.getHealth() < before,
                label + " " + type.getKey());
        s.setHealth(before);
    }

    void testProtection(Spider s, Location home) {
        checkDamage(s, DamageType.FALL, true, "companion landing");
        checkDamage(s, DamageType.STALAGMITE, true, "companion landing");
        checkDamage(s, DamageType.GENERIC, false, "unrelated damage");
        checkDamage(s, DamageType.FALLING_STALACTITE, false, "falling object");
        int start = Bukkit.getCurrentTick();
        Bukkit.getScheduler().runTaskTimer(this, task -> {
            try {
                int elapsed = Bukkit.getCurrentTick() - start;
                checkDamage(s, DamageType.FALL, elapsed < 60, "tick " + elapsed);
                checkDamage(s, DamageType.STALAGMITE, elapsed < 60, "tick " + elapsed);
                if (elapsed < 60) return;
                task.cancel();
                check(s.teleport(home), "return from ice");
                getConfig().set("teleport-debug", false);
                s.setAware(true);
                ai.toggle(s);
                finish();
            } catch (Throwable error) { error.printStackTrace(); Bukkit.shutdown(); }
        }, 59, 1);
    }

    void finish() {
        getLogger().info("PROBE PASS");
        Bukkit.shutdown();
    }
}
