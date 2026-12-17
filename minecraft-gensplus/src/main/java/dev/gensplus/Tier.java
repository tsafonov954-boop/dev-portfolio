package dev.gensplus;

import org.bukkit.Material;

/** One generator level from config.yml. Level 1 is the first entry. */
public record Tier(int level, String name, Material block, Material drop,
                   int intervalSeconds, double sellPrice, double upgradeCost) {
}
