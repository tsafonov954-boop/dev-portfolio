package dev.kothorigins;

import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.entity.LivingEntity;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.logging.Logger;

/** One potion effect from the config: "name:amplifier[:seconds]". */
record EffectSpec(PotionEffectType type, int amplifier, int seconds) {

    void apply(LivingEntity target) {
        target.addPotionEffect(new PotionEffect(type, Math.max(1, seconds) * 20, amplifier, false, true, true));
    }

    void applyPassive(LivingEntity target) {
        // 15s, refreshed every 2s: avoids the night-vision flicker under 10s
        target.addPotionEffect(new PotionEffect(type, 300, amplifier, true, false, true));
    }

    static List<EffectSpec> parseAll(List<String> raw, String where, Logger log) {
        List<EffectSpec> out = new ArrayList<>();
        for (String line : raw) {
            EffectSpec spec = parse(line);
            if (spec == null) {
                log.warning("Unknown effect '" + line + "' in " + where + " (use names like speed, fire_resistance)");
            } else {
                out.add(spec);
            }
        }
        return out;
    }

    static EffectSpec parse(String line) {
        if (line == null || line.isBlank()) return null;
        String[] parts = line.trim().toLowerCase(Locale.ROOT).split(":");
        NamespacedKey key = NamespacedKey.fromString(parts[0]);
        if (key == null) return null;
        PotionEffectType type = Registry.EFFECT.get(key);
        if (type == null) return null;
        try {
            int amp = parts.length > 1 ? Integer.parseInt(parts[1]) : 0;
            int secs = parts.length > 2 ? Integer.parseInt(parts[2]) : 5;
            return new EffectSpec(type, Math.max(0, amp), secs);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
