package dev.homesplus;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;

public final class HomesPlus extends JavaPlugin implements TabExecutor, Listener {

    private static final Pattern VALID_NAME = Pattern.compile("[A-Za-z0-9_-]{1,16}");

    private HomeStore store;
    private final Map<UUID, BukkitTask> pending = new HashMap<>();
    private final Map<UUID, Long> lastUse = new HashMap<>();

    @Override
    public void onEnable() {
        saveDefaultConfig();
        store = new HomeStore(getDataFolder(), getLogger());
        for (String name : List.of("sethome", "home", "delhome", "homes")) {
            PluginCommand cmd = getCommand(name);
            if (cmd != null) {
                cmd.setExecutor(this);
                cmd.setTabCompleter(this);
            }
        }
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("HomesPlus enabled.");
    }

    @Override
    public void onDisable() {
        pending.values().forEach(BukkitTask::cancel);
        pending.clear();
    }

    // ---------------------------------------------------------------- commands

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(msg("players-only", Map.of()));
            return true;
        }
        String name = args.length > 0 ? args[0] : getConfig().getString("default-home-name", "home");
        switch (command.getName().toLowerCase()) {
            case "sethome" -> setHome(player, name);
            case "home" -> goHome(player, name);
            case "delhome" -> {
                if (args.length == 0) return false;
                delHome(player, name);
            }
            case "homes" -> listHomes(player);
            default -> { return false; }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player) || args.length != 1) return Collections.emptyList();
        String cmd = command.getName().toLowerCase();
        if (!cmd.equals("home") && !cmd.equals("delhome")) return Collections.emptyList();
        List<String> out = new ArrayList<>();
        for (String h : store.homes(player.getUniqueId()).keySet()) {
            if (h.startsWith(args[0].toLowerCase())) out.add(h);
        }
        return out;
    }

    private void setHome(Player player, String name) {
        if (!VALID_NAME.matcher(name).matches()) {
            player.sendMessage(msg("bad-name", Map.of()));
            return;
        }
        Map<String, HomeStore.Home> homes = store.homes(player.getUniqueId());
        int limit = limitFor(player);
        boolean replacing = homes.containsKey(name.toLowerCase());
        if (!replacing && homes.size() >= limit) {
            player.sendMessage(msg("limit", Map.of("limit", limitText(limit))));
            return;
        }
        store.put(player.getUniqueId(), name, player.getLocation());
        player.sendMessage(msg("set", Map.of("name", name.toLowerCase())));
    }

    private void delHome(Player player, String name) {
        if (store.remove(player.getUniqueId(), name)) {
            player.sendMessage(msg("deleted", Map.of("name", name.toLowerCase())));
        } else {
            player.sendMessage(msg("not-found", Map.of("name", name)));
        }
    }

    private void listHomes(Player player) {
        Map<String, HomeStore.Home> homes = store.homes(player.getUniqueId());
        if (homes.isEmpty()) {
            player.sendMessage(msg("none", Map.of()));
            return;
        }
        player.sendMessage(msg("list", Map.of(
                "count", String.valueOf(homes.size()),
                "limit", limitText(limitFor(player)),
                "homes", String.join(", ", homes.keySet()))));
    }

    private void goHome(Player player, String name) {
        HomeStore.Home home = store.homes(player.getUniqueId()).get(name.toLowerCase());
        if (home == null) {
            player.sendMessage(msg("not-found", Map.of("name", name)));
            return;
        }
        Location target = home.toLocation();
        if (target == null) {
            player.sendMessage(msg("world-missing", Map.of()));
            return;
        }
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        long cooldownMs = getConfig().getInt("cooldown-seconds", 30) * 1000L;
        Long last = lastUse.get(id);
        if (!player.hasPermission("homesplus.bypass.cooldown") && last != null && now - last < cooldownMs) {
            long left = (cooldownMs - (now - last) + 999) / 1000;
            player.sendMessage(msg("cooldown", Map.of("seconds", String.valueOf(left))));
            return;
        }

        int warmup = player.hasPermission("homesplus.bypass.warmup") ? 0 : getConfig().getInt("warmup-seconds", 3);
        cancelPending(id, false);
        if (warmup <= 0) {
            teleport(player, target);
            return;
        }
        player.sendMessage(msg("warmup", Map.of("seconds", String.valueOf(warmup))));
        BukkitTask task = getServer().getScheduler().runTaskLater(this, () -> {
            pending.remove(id);
            if (player.isOnline()) teleport(player, target);
        }, warmup * 20L);
        pending.put(id, task);
    }

    private void teleport(Player player, Location target) {
        player.teleport(target);
        lastUse.put(player.getUniqueId(), System.currentTimeMillis());
        player.sendMessage(msg("teleported", Map.of()));
    }

    // ------------------------------------------------------- warmup cancelling

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        if (!pending.containsKey(event.getPlayer().getUniqueId()) || event.getTo() == null) return;
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from.getBlockX() != to.getBlockX() || from.getBlockY() != to.getBlockY()
                || from.getBlockZ() != to.getBlockZ()) {
            cancelPending(event.getPlayer().getUniqueId(), true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player player) {
            cancelPending(player.getUniqueId(), true);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        cancelPending(id, false);
        store.unload(id);
    }

    private void cancelPending(UUID id, boolean notify) {
        BukkitTask task = pending.remove(id);
        if (task == null) return;
        task.cancel();
        if (notify) {
            Player p = getServer().getPlayer(id);
            if (p != null) p.sendMessage(msg("cancelled", Map.of()));
        }
    }

    // ------------------------------------------------------------------ helpers

    /** Highest homesplus.limit.N the player has, or the default. Integer.MAX_VALUE means unlimited. */
    int limitFor(Player player) {
        if (player.hasPermission("homesplus.limit.unlimited")) return Integer.MAX_VALUE;
        int limit = getConfig().getInt("default-limit", 2);
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            String perm = info.getPermission().toLowerCase();
            if (info.getValue() && perm.startsWith("homesplus.limit.")) {
                try {
                    limit = Math.max(limit, Integer.parseInt(perm.substring("homesplus.limit.".length())));
                } catch (NumberFormatException ignored) {
                    // not a number, e.g. homesplus.limit.unlimited
                }
            }
        }
        return limit;
    }

    private static String limitText(int limit) {
        return limit == Integer.MAX_VALUE ? "∞" : String.valueOf(limit);
    }

    private String msg(String key, Map<String, String> vars) {
        String text = getConfig().getString("messages." + key, key);
        for (Map.Entry<String, String> v : vars.entrySet()) {
            text = text.replace("{" + v.getKey() + "}", v.getValue());
        }
        String prefix = getConfig().getString("messages.prefix", "");
        return ChatColor.translateAlternateColorCodes('&', prefix + text);
    }
}
