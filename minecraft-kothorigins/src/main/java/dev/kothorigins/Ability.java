package dev.kothorigins;

import org.bukkit.configuration.ConfigurationSection;

import java.util.List;
import java.util.Locale;

/** One active power. The type-specific values stay in {@code params}. */
record Ability(String name, Type type, long cooldownMillis, ConfigurationSection params,
               List<EffectSpec> selfEffects, List<EffectSpec> areaEffects) {

    enum Type { PROJECTILE, DASH, LEAP, BLINK, SHOCKWAVE, EFFECTS }

    static Type parseType(String raw) {
        try {
            return Type.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (RuntimeException e) {
            return null;
        }
    }

    String cooldownLabel() {
        long s = cooldownMillis / 1000;
        return s + "s";
    }
}
