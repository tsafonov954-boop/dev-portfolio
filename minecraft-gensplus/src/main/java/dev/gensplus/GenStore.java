package dev.gensplus;

import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;

/** Keeps generators and balances in memory and saves them to data.yml. */
public final class GenStore {
    private final File file;
    private final Map<String, Generator> gens = new HashMap<>();
    private final Map<UUID, Double> balances = new HashMap<>();
    private boolean dirty;

    GenStore(File file) {
        this.file = file;
    }

    static String key(String world, int x, int y, int z) {
        return world + ";" + x + ";" + y + ";" + z;
    }

    static String key(Block b) {
        return key(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
    }

    Generator at(Block b) {
        return gens.get(key(b));
    }

    Collection<Generator> all() {
        return gens.values();
    }

    void add(Generator g) {
        gens.put(g.key(), g);
        dirty = true;
    }

    void remove(Generator g) {
        gens.remove(g.key());
        dirty = true;
    }

    void markDirty() {
        dirty = true;
    }

    long countOwned(UUID owner) {
        return gens.values().stream().filter(g -> g.owner.equals(owner)).count();
    }

    double balance(UUID id, double start) {
        return balances.getOrDefault(id, start);
    }

    void setBalance(UUID id, double value) {
        balances.put(id, value);
        dirty = true;
    }

    void load() {
        if (!file.exists()) return;
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        for (Map<?, ?> m : yml.getMapList("generators")) {
            try {
                Generator g = new Generator(
                        UUID.fromString(String.valueOf(m.get("owner"))),
                        String.valueOf(m.get("world")),
                        ((Number) m.get("x")).intValue(),
                        ((Number) m.get("y")).intValue(),
                        ((Number) m.get("z")).intValue(),
                        ((Number) m.get("tier")).intValue());
                gens.put(g.key(), g);
            } catch (RuntimeException ignored) {
                // skip a broken line instead of losing the whole file
            }
        }
        ConfigurationSection bal = yml.getConfigurationSection("balances");
        if (bal != null) {
            for (String id : bal.getKeys(false)) {
                try {
                    balances.put(UUID.fromString(id), bal.getDouble(id));
                } catch (IllegalArgumentException ignored) {
                }
            }
        }
    }

    void saveIfDirty() throws IOException {
        if (!dirty) return;
        YamlConfiguration yml = new YamlConfiguration();
        List<Map<String, Object>> list = new ArrayList<>();
        for (Generator g : gens.values()) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("owner", g.owner.toString());
            m.put("world", g.world);
            m.put("x", g.x);
            m.put("y", g.y);
            m.put("z", g.z);
            m.put("tier", g.tier);
            list.add(m);
        }
        yml.set("generators", list);
        for (Map.Entry<UUID, Double> e : balances.entrySet()) {
            yml.set("balances." + e.getKey(), e.getValue());
        }
        yml.save(file);
        dirty = false;
    }
}
