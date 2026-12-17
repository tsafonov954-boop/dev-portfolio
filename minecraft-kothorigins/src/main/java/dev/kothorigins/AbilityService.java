package dev.kothorigins;

import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.LargeFireball;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.SmallFireball;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.WindCharge;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Cooldowns and the actual effect of each ability type. */
final class AbilityService {

    private final KothOrigins plugin;
    private final Map<UUID, Map<String, Long>> cooldowns = new HashMap<>();
    private final Map<UUID, Long> noFallUntil = new HashMap<>();

    AbilityService(KothOrigins plugin) {
        this.plugin = plugin;
    }

    /** Called from the F key, the power item and /ability. */
    void use(Player p, int slot) {
        Origin origin = plugin.registry().of(p);
        if (origin == null) {
            plugin.msg(p, "no-origin");
            return;
        }
        Ability ability = origin.ability(slot);
        if (ability == null) return;
        if (p.getGameMode() == GameMode.SPECTATOR) return;

        String key = origin.id() + ":" + slot;
        long now = System.currentTimeMillis();
        Map<String, Long> mine = cooldowns.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>());
        Long readyAt = mine.get(key);
        if (readyAt != null && readyAt > now) {
            String secs = String.format(Locale.ROOT, "%.1f", (readyAt - now) / 1000.0);
            p.sendActionBar(Text.of(plugin.raw("on-cooldown")
                    .replace("%ability%", ability.name()).replace("%seconds%", secs)));
            return;
        }
        if (!execute(p, ability)) return;
        mine.put(key, now + ability.cooldownMillis());
        p.sendActionBar(Text.of(plugin.raw("used").replace("%ability%", ability.name())));
    }

    boolean fallProtected(Player p) {
        Long until = noFallUntil.get(p.getUniqueId());
        return until != null && until > System.currentTimeMillis();
    }

    void forget(UUID id) {
        cooldowns.remove(id);
        noFallUntil.remove(id);
    }

    void resetCooldowns(UUID id) {
        cooldowns.remove(id);
    }

    // ------------------------------------------------------------- execution

    private boolean execute(Player p, Ability a) {
        ConfigurationSection c = a.params();
        boolean ok = switch (a.type()) {
            case PROJECTILE -> projectile(p, c);
            case DASH -> dash(p, c);
            case LEAP -> leap(p, c);
            case BLINK -> blink(p, c);
            case SHOCKWAVE -> shockwave(p, c);
            case EFFECTS -> effects(p, a, c);
        };
        if (!ok) return false;
        double noFall = c.getDouble("no-fall-seconds", 0);
        if (noFall > 0) {
            noFallUntil.put(p.getUniqueId(), System.currentTimeMillis() + Math.round(noFall * 1000));
        }
        fx(p, c);
        return true;
    }

    private boolean projectile(Player p, ConfigurationSection c) {
        Class<? extends Projectile> type = switch (c.getString("projectile", "SMALL_FIREBALL").toUpperCase(Locale.ROOT)) {
            case "FIREBALL" -> LargeFireball.class;
            case "SNOWBALL" -> Snowball.class;
            case "WIND_CHARGE" -> WindCharge.class;
            default -> SmallFireball.class;
        };
        Vector velocity = p.getEyeLocation().getDirection().multiply(c.getDouble("speed", 1.5));
        Projectile proj = p.launchProjectile(type, velocity);
        if (proj instanceof Fireball fb) {
            fb.setYield((float) c.getDouble("explosion-power", 0));
            fb.setIsIncendiary(c.getBoolean("incendiary", false));
        }
        return true;
    }

    private boolean dash(Player p, ConfigurationSection c) {
        Vector dir = flatDirection(p);
        p.setVelocity(dir.multiply(c.getDouble("power", 1.8)).setY(c.getDouble("lift", 0.25)));
        return true;
    }

    private boolean leap(Player p, ConfigurationSection c) {
        Vector dir = flatDirection(p);
        p.setVelocity(dir.multiply(c.getDouble("forward", 1.0)).setY(c.getDouble("up", 1.0)));
        return true;
    }

    private boolean blink(Player p, ConfigurationSection c) {
        double distance = c.getDouble("distance", 10);
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        World world = p.getWorld();
        RayTraceResult hit = world.rayTraceBlocks(eye, dir, distance, FluidCollisionMode.NEVER, true);
        double reach = hit == null ? distance : hit.getHitPosition().distance(eye.toVector()) - 0.7;

        // walk back from the target until there is room for a player
        for (double d = reach; d >= 1.0; d -= 0.5) {
            Location feet = eye.clone().add(dir.clone().multiply(d)).subtract(0, p.getEyeHeight(), 0);
            if (feet.getBlock().isPassable() && feet.clone().add(0, 1, 0).getBlock().isPassable()) {
                feet.setYaw(p.getLocation().getYaw());
                feet.setPitch(p.getLocation().getPitch());
                Location from = p.getLocation();
                world.spawnParticle(Particle.PORTAL, from.add(0, 1, 0), 40, 0.3, 0.6, 0.3, 0.2);
                p.teleport(feet);
                p.setFallDistance(0);
                return true;
            }
        }
        plugin.msg(p, "blink-blocked");
        return false;
    }

    private boolean shockwave(Player p, ConfigurationSection c) {
        double r = c.getDouble("radius", 5);
        double damage = c.getDouble("damage", 4);
        double kb = c.getDouble("knockback", 1.2);
        double up = c.getDouble("up", 0.4);
        Vector center = p.getLocation().toVector();
        for (Entity e : p.getNearbyEntities(r, r, r)) {
            if (!(e instanceof LivingEntity target) || e.equals(p)) continue;
            if (target instanceof Player other && other.getGameMode() == GameMode.SPECTATOR) continue;
            if (target.getLocation().toVector().distanceSquared(center) > r * r) continue;
            if (damage > 0) target.damage(damage, p);
            Vector push = target.getLocation().toVector().subtract(center);
            push = push.lengthSquared() < 0.01 ? new Vector() : push.normalize().multiply(kb);
            target.setVelocity(push.setY(up));
        }
        return true;
    }

    private boolean effects(Player p, Ability a, ConfigurationSection c) {
        a.selfEffects().forEach(e -> e.apply(p));
        if (!a.areaEffects().isEmpty()) {
            double r = c.getDouble("radius", 5);
            for (Entity e : p.getNearbyEntities(r, r, r)) {
                if (!(e instanceof LivingEntity target) || e.equals(p)) continue;
                if (target instanceof Player other && other.getGameMode() == GameMode.SPECTATOR) continue;
                a.areaEffects().forEach(spec -> spec.apply(target));
            }
        }
        return true;
    }

    // ---------------------------------------------------------------- helpers

    /** Where the player faces, flattened, so looking at the sky does not give a zero vector. */
    private static Vector flatDirection(Player p) {
        double yaw = Math.toRadians(p.getLocation().getYaw());
        return new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    private void fx(Player p, ConfigurationSection c) {
        Location at = p.getLocation().add(0, 1, 0);
        String sound = c.getString("sound");
        if (sound != null && !sound.isBlank()) {
            p.getWorld().playSound(at, sound, SoundCategory.PLAYERS, 1f, 1f);
        }
        String particleName = c.getString("particle");
        if (particleName != null && !particleName.isBlank()) {
            try {
                Particle particle = Particle.valueOf(particleName.trim().toUpperCase(Locale.ROOT));
                if (particle.getDataType() == Void.class) {
                    double spread = Math.max(0.5, c.getDouble("radius", 1) / 2);
                    p.getWorld().spawnParticle(particle, at, c.getInt("particle-count", 20), spread, 0.5, spread, 0.05);
                }
            } catch (IllegalArgumentException ignored) {
                plugin.getLogger().warning("Unknown particle: " + particleName);
            }
        }
    }
}
