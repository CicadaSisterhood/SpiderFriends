package friends;

import java.io.*;
import java.util.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.*;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.persistence.*;
import static org.bukkit.persistence.PersistentDataType.*;
import static friends.SpiderEvent.Kind.*;

final class Records implements SpiderAPI {
    final NamespacedKey ownerKey, stay, love, cooldown, maturity;
    final Map<UUID, Spider> loaded = new HashMap<>();
    private final File file;
    private final YamlConfiguration index;

    Records(Friends plugin) {
        ownerKey = new NamespacedKey(plugin, "owner");
        maturity = new NamespacedKey(plugin, "maturity_tick");
        stay = new NamespacedKey(plugin, "stay");
        love = new NamespacedKey(plugin, "love");
        cooldown = new NamespacedKey(plugin, "cooldown");
        file = new File(plugin.getDataFolder(), "records.yml");
        index = new YamlConfiguration();
        if (file.exists()) {
            try { index.load(file); }
            catch (IOException | InvalidConfigurationException error) {
                throw new IllegalStateException("Unable to load " + file, error);
            }
        }
    }

    public UUID owner(Spider s) {
        String id = s.getPersistentDataContainer().get(ownerKey, STRING);
        return id == null ? null : UUID.fromString(id);
    }

    public boolean isJuvenile(Spider s) {
        return s.getPersistentDataContainer().has(maturity, LONG);
    }

    public long remainingGrowthTicks(Spider s) {
        return Math.max(0L, s.getPersistentDataContainer().getOrDefault(maturity, LONG, 0L) - s.getTicksLived());
    }

    public Mode mode(Spider s) {
        if (owner(s) == null) return null;
        return s.getPersistentDataContainer().has(stay) ? Mode.STAY : Mode.FOLLOW;
    }

    public int count(UUID id) {
        var pets = index.getConfigurationSection("living");
        return pets == null ? 0 : Collections.frequency(pets.getValues(false).values(), id.toString());
    }

    public boolean hasTamed(UUID id, EntityType type) {
        return index.getBoolean("history." + id + "." + type);
    }

    private void save() {
        try {
            File temp = new File(file.getParentFile(), "records.yml.tmp");
            index.save(temp);
            Files.move(temp.toPath(), file.toPath(),
                    StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        }
        catch (IOException error) { throw new UncheckedIOException(error); }
    }

    void assign(Spider s, UUID id, SpiderEvent.Kind kind) {
        var data = s.getPersistentDataContainer();
        data.set(ownerKey, STRING, id.toString());
        data.remove(stay);
        data.remove(love);
        s.setTarget(null);
        if (kind == TAMED) index.set("history." + id + "." + s.getType(), true);
        track(s);
        emit(s, kind);
    }

    void track(Spider s) {
        UUID id = owner(s);
        if (id == null) return;
        loaded.put(s.getUniqueId(), s);
        s.setPersistent(true);
        s.setDespawnInPeacefulOverride(net.kyori.adventure.util.TriState.FALSE);
        s.setRemoveWhenFarAway(false);
        String key = "living." + s.getUniqueId();
        if (!id.toString().equals(index.getString(key))) {
            index.set(key, id.toString());
            save();
        }
    }

    void forget(Spider s) {
        loaded.remove(s.getUniqueId());
        String key = "living." + s.getUniqueId();
        if (index.contains(key)) {
            index.set(key, null);
            save();
        }
    }

    void emit(Spider s, SpiderEvent.Kind kind) {
        new SpiderEvent(s, owner(s), kind).callEvent();
    }
}
