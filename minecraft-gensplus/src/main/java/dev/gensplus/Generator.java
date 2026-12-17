package dev.gensplus;

import java.util.UUID;

/** A placed generator. Position is stored as world name + block coordinates. */
public final class Generator {
    final UUID owner;
    final String world;
    final int x, y, z;
    int tier;
    int secondsLeft;

    Generator(UUID owner, String world, int x, int y, int z, int tier) {
        this.owner = owner;
        this.world = world;
        this.x = x;
        this.y = y;
        this.z = z;
        this.tier = tier;
    }

    String key() {
        return GenStore.key(world, x, y, z);
    }
}
