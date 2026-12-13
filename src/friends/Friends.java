package friends;

import java.util.*;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import static friends.SpiderEvent.Kind.*;

public class Friends extends JavaPlugin implements Listener {
    static final boolean RIDING_ENABLED = false;

    Records pets;
    Aura aura;
    Feeding feeding;
    Growth growth;
    Companions ai;
    TeleportDiagnostics diagnostics;
    Riding riding;
    private final Map<UUID, Component> names = new HashMap<>();

    @Override public void onEnable() {
        saveDefaultConfig();
        aura = Aura.read(getConfig());
        pets = new Records(this);
        growth = new Growth(this, pets);
        feeding = new Feeding(this, pets);
        ai = new Companions(this, pets);
        diagnostics = new TeleportDiagnostics(this);
        riding = new Riding(this, pets);
        Bukkit.getServicesManager().register(SpiderAPI.class, pets, this, ServicePriority.Normal);
        for (Listener listener : List.of(this, ai))
            Bukkit.getPluginManager().registerEvents(listener, this);
        if (RIDING_ENABLED) Bukkit.getPluginManager().registerEvents(riding, this);
        for (World world : Bukkit.getWorlds()) world.getEntitiesByClass(Spider.class).forEach(this::restore);
        Bukkit.getScheduler().runTaskTimer(this, this::update, 1, 1);
    }

    @Override public void onDisable() {
        if (diagnostics != null) diagnostics.close();
    }

    private int ticks;
    private void update() {
        boolean slow = ++ticks % 10 == 0;
        for (Spider s : List.copyOf(pets.loaded.values())) {
            if (!s.isValid()) continue;
            aura.display(s, ticks);
            if (RIDING_ENABLED && !s.getPassengers().isEmpty()) riding.tick(s);
            if (!slow) continue;
            Component old = names.put(s.getUniqueId(), s.customName());
            if (!Objects.equals(old, s.customName())) pets.emit(s, RENAMED);
            ai.tick(s);
            growth.tick(s);
            feeding.breed(s);
        }
    }

    void restore(Spider s) {
        pets.track(s);
        if (pets.owner(s) != null) {
            names.put(s.getUniqueId(), s.customName());
            growth.restore(s);
        }
    }

    @EventHandler public void load(EntityAddToWorldEvent e) {
        if (e.getEntity() instanceof Spider s) restore(s);
    }

    @EventHandler public void remove(EntityRemoveEvent e) {
        if (!(e.getEntity() instanceof Spider s) || pets.owner(s) == null) return;
        names.remove(s.getUniqueId());
        pets.loaded.remove(s.getUniqueId());
        ai.forget(s);
        if (RIDING_ENABLED) riding.clear(s);
        if (e.getCause() != EntityRemoveEvent.Cause.UNLOAD && e.getCause() != EntityRemoveEvent.Cause.TRANSFORMATION)
            pets.forget(s);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void death(EntityDeathEvent e) {
        if (!(e.getEntity() instanceof Spider s) || pets.owner(s) == null) return;
        pets.forget(s);
        Player player = Bukkit.getPlayer(pets.owner(s));
        String message = getConfig().getString("messages.death", "");
        if (player != null && !message.isEmpty()) {
            String name = s.customName() == null ? s.getName() :
                    PlainTextComponentSerializer.plainText().serialize(s.customName());
            player.sendMessage(Component.text(message.replace("{name}", name)));
        }
        pets.emit(s, DIED);
    }

    @EventHandler(ignoreCancelled = true)
    public void interact(PlayerInteractEntityEvent event) {
        if (!(event.getRightClicked() instanceof Spider s) || event.getHand() != EquipmentSlot.HAND) return;
        Player p = event.getPlayer();
        if (p.getGameMode() == GameMode.SPECTATOR) return;
        var hand = p.getInventory().getItemInMainHand();
        if (hand.getType() == Material.NAME_TAG) return;
        boolean wild = pets.owner(s) == null;
        if (feeding.offer(s, p.getUniqueId(), hand, Math.random())) {
            if (wild && pets.owner(s) != null) restore(s);
            event.setCancelled(true);
        } else if (p.getUniqueId().equals(pets.owner(s)) && s.getPassengers().isEmpty()) {
            if (hand.isEmpty() && getConfig().getBoolean("companionship")) {
                ai.toggle(s);
                p.sendActionBar(Component.text(getConfig().getString(
                        "messages." + pets.mode(s).name().toLowerCase(Locale.ROOT), "")));
                event.setCancelled(true);
            } else if (RIDING_ENABLED && riding.mount(s, p, hand)) event.setCancelled(true);
        }
    }

    @Override public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1 && args[0].equalsIgnoreCase("reload")) {
            ai.clearThreats();
            reloadConfig();
            aura = Aura.read(getConfig());
            diagnostics.reload();
            sender.sendMessage("SpiderFriends configuration reloaded.");
            return true;
        }
        if (!(sender instanceof Player p) || !(p.getTargetEntity(8) instanceof Spider s) || pets.owner(s) == null) {
            sender.sendMessage("Look at a domesticated spider within eight blocks.");
            return true;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("owner") && s.getPassengers().isEmpty()) {
            Player target = Bukkit.getPlayerExact(args[1]);
            UUID id;
            try { id = target == null ? UUID.fromString(args[1]) : target.getUniqueId(); }
            catch (IllegalArgumentException invalid) { return false; }
            pets.assign(s, id, TRANSFERRED);
        } else if (args.length != 1 || !args[0].equalsIgnoreCase("inspect")) return false;
        sender.sendMessage(s.getUniqueId() + " owner=" + pets.owner(s) + " mode=" + pets.mode(s)
                + (pets.isJuvenile(s) ? " juvenile remainingTicks=" + pets.remainingGrowthTicks(s) : " adult")
                + " living=" + pets.count(pets.owner(s)));
        return true;
    }
}
