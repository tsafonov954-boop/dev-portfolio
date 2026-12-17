package dev.kothorigins;

import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/** Loads origins from config.yml and stores each player's pick on the player (PDC), so no database is needed. */
final class OriginRegistry {

    private final Map<String, Origin> origins = new LinkedHashMap<>();
    private final NamespacedKey originKey;
    private final NamespacedKey changedKey;

    OriginRegistry(JavaPlugin plugin) {
        this.originKey = new NamespacedKey(plugin, "origin");
        this.changedKey = new NamespacedKey(plugin, "changed_at");
    }

    void load(ConfigurationSection root, Logger log) {
        origins.clear();
        if (root == null) {
            log.warning("No 'origins' section in config.yml");
            return;
        }
        for (String id : root.getKeys(false)) {
            ConfigurationSection sec = root.getConfigurationSection(id);
            if (sec == null) continue;
            String key = id.toLowerCase(Locale.ROOT);
            Material icon = Material.matchMaterial(sec.getString("icon", "NETHER_STAR"));
            if (icon == null || !icon.isItem()) {
                log.warning("Origin " + id + ": bad icon, using NETHER_STAR");
                icon = Material.NETHER_STAR;
            }
            Ability primary = loadAbility(sec.getConfigurationSection("abilities.primary"), id + ".primary", log);
            Ability secondary = loadAbility(sec.getConfigurationSection("abilities.secondary"), id + ".secondary", log);
            origins.put(key, new Origin(
                    key,
                    sec.getString("name", id),
                    icon,
                    sec.getStringList("description"),
                    EffectSpec.parseAll(sec.getStringList("passive-effects"), id + ".passive-effects", log),
                    primary,
                    secondary));
        }
    }

    private Ability loadAbility(ConfigurationSection sec, String where, Logger log) {
        if (sec == null) return null;
        Ability.Type type = Ability.parseType(sec.getString("type", ""));
        if (type == null) {
            log.warning("Ability " + where + ": unknown type '" + sec.getString("type") + "'");
            return null;
        }
        return new Ability(
                sec.getString("name", type.name()),
                type,
                Math.round(sec.getDouble("cooldown", 10) * 1000),
                sec,
                EffectSpec.parseAll(sec.getStringList("self-effects"), where + ".self-effects", log),
                EffectSpec.parseAll(sec.getStringList("area-effects"), where + ".area-effects", log));
    }

    Collection<Origin> all() {
        return origins.values();
    }

    Origin byId(String id) {
        return id == null ? null : origins.get(id.toLowerCase(Locale.ROOT));
    }

    String idList() {
        return String.join(", ", origins.keySet());
    }

    // ------------------------------------------------------------ player data

    Origin of(Player p) {
        return byId(p.getPersistentDataContainer().get(originKey, PersistentDataType.STRING));
    }

    void set(Player p, Origin origin) {
        PersistentDataContainer pdc = p.getPersistentDataContainer();
        pdc.set(originKey, PersistentDataType.STRING, origin.id());
        pdc.set(changedKey, PersistentDataType.LONG, System.currentTimeMillis());
    }

    void clear(Player p) {
        p.getPersistentDataContainer().remove(originKey);
    }

    long lastChange(Player p) {
        Long v = p.getPersistentDataContainer().get(changedKey, PersistentDataType.LONG);
        return v == null ? 0L : v;
    }

    List<String> ids() {
        return List.copyOf(origins.keySet());
    }
}
