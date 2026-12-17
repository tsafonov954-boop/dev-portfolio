package dev.homesplus;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/** Stores each player's homes in plugins/HomesPlus/homes/<uuid>.yml, cached in memory. */
public final class HomeStore {

    /** A saved home. The world is kept by name so homes survive world unload/reload. */
    public record Home(String world, double x, double y, double z, float yaw, float pitch) {
        static Home of(Location l) {
            return new Home(l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
        }

        /** Returns null when the world isn't loaded. */
        Location toLocation() {
            World w = Bukkit.getWorld(world);
            return w == null ? null : new Location(w, x, y, z, yaw, pitch);
        }
    }

    private final File folder;
    private final Logger log;
    private final Map<UUID, Map<String, Home>> cache = new ConcurrentHashMap<>();

    public HomeStore(File dataFolder, Logger log) {
        this.folder = new File(dataFolder, "homes");
        this.log = log;
        if (!folder.exists() && !folder.mkdirs()) {
            log.warning("Could not create " + folder);
        }
    }

    public Map<String, Home> homes(UUID player) {
        return cache.computeIfAbsent(player, this::load);
    }

    public void put(UUID player, String name, Location where) {
        homes(player).put(name.toLowerCase(), Home.of(where));
        save(player);
    }

    public boolean remove(UUID player, String name) {
        boolean removed = homes(player).remove(name.toLowerCase()) != null;
        if (removed) save(player);
        return removed;
    }

    public void unload(UUID player) {
        cache.remove(player);
    }

    private Map<String, Home> load(UUID player) {
        Map<String, Home> result = new LinkedHashMap<>();
        File file = new File(folder, player + ".yml");
        if (!file.exists()) return result;
        YamlConfiguration yaml = YamlConfiguration.loadConfiguration(file);
        ConfigurationSection section = yaml.getConfigurationSection("homes");
        if (section == null) return result;
        for (String key : section.getKeys(false)) {
            ConfigurationSection h = section.getConfigurationSection(key);
            if (h == null) continue;
            result.put(key, new Home(h.getString("world", "world"), h.getDouble("x"), h.getDouble("y"),
                    h.getDouble("z"), (float) h.getDouble("yaw"), (float) h.getDouble("pitch")));
        }
        return result;
    }

    private void save(UUID player) {
        YamlConfiguration yaml = new YamlConfiguration();
        for (Map.Entry<String, Home> e : homes(player).entrySet()) {
            String p = "homes." + e.getKey() + ".";
            Home h = e.getValue();
            yaml.set(p + "world", h.world());
            yaml.set(p + "x", h.x());
            yaml.set(p + "y", h.y());
            yaml.set(p + "z", h.z());
            yaml.set(p + "yaw", (double) h.yaw());
            yaml.set(p + "pitch", (double) h.pitch());
        }
        try {
            yaml.save(new File(folder, player + ".yml"));
        } catch (IOException ex) {
            log.severe("Could not save homes for " + player + ": " + ex.getMessage());
        }
    }
}
