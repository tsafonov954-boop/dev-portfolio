package dev.kothorigins;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class KothOrigins extends JavaPlugin implements TabExecutor, Listener {

    private OriginRegistry registry;
    private AbilityService abilities;
    private NamespacedKey powerItemKey;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        registry = new OriginRegistry(this);
        abilities = new AbilityService(this);
        powerItemKey = new NamespacedKey(this, "power_item");
        reloadOrigins();

        for (String name : List.of("origin", "ability")) {
            PluginCommand cmd = getCommand(name);
            if (cmd != null) {
                cmd.setExecutor(this);
                cmd.setTabCompleter(this);
            }
        }
        getServer().getPluginManager().registerEvents(this, this);

        // keep passive effects on (survives milk, death and /effect clear)
        Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                Origin o = registry.of(p);
                if (o != null) o.passives().forEach(e -> e.applyPassive(p));
            }
        }, 40L, 40L);

        if (Bukkit.getPluginManager().getPlugin("floodgate") != null) {
            getLogger().info("Floodgate found: Bedrock players get the power item.");
        }
        getLogger().info("KothOrigins enabled with " + registry.all().size() + " origins.");
    }

    int reloadOrigins() {
        reloadConfig();
        registry.load(getConfig().getConfigurationSection("origins"), getLogger());
        return registry.all().size();
    }

    OriginRegistry registry() {
        return registry;
    }

    String raw(String messageKey) {
        return getConfig().getString("messages." + messageKey, messageKey);
    }

    void msg(CommandSender to, String messageKey) {
        msgRaw(to, raw(messageKey));
    }

    void msgRaw(CommandSender to, String text) {
        to.sendMessage(Text.of(raw("prefix") + text));
    }

    // ---------------------------------------------------------------- choosing

    void choose(Player p, Origin chosen, boolean forced) {
        Origin old = registry.of(p);
        if (!forced && old != null) {
            if (old.id().equals(chosen.id())) return;
            if (!getConfig().getBoolean("settings.allow-players-to-change") && !p.hasPermission("kothorigins.change")) {
                msg(p, "cannot-change");
                return;
            }
            long waitMs = getConfig().getLong("settings.change-cooldown-minutes") * 60_000L;
            long left = registry.lastChange(p) + waitMs - System.currentTimeMillis();
            if (left > 0 && !p.hasPermission("kothorigins.admin")) {
                msgRaw(p, raw("change-cooldown").replace("%minutes%", String.valueOf(left / 60_000L + 1)));
                return;
            }
        }
        if (old != null) old.passives().forEach(e -> p.removePotionEffect(e.type()));
        registry.set(p, chosen);
        abilities.resetCooldowns(p.getUniqueId());
        chosen.passives().forEach(e -> e.applyPassive(p));
        p.closeInventory();
        msgRaw(p, raw("chosen").replace("%origin%", chosen.displayName()));
        givePowerItemIfNeeded(p);
    }

    // -------------------------------------------------------------- power item

    private boolean wantsPowerItem(Player p) {
        String mode = getConfig().getString("settings.ability-item.give-to", "bedrock").toLowerCase(Locale.ROOT);
        return switch (mode) {
            case "all" -> true;
            case "bedrock" -> isBedrock(p.getUniqueId());
            default -> false;
        };
    }

    /** Floodgate is optional, so it is called by reflection and the plugin has no hard dependency. */
    private boolean isBedrock(UUID id) {
        if (Bukkit.getPluginManager().getPlugin("floodgate") == null) return false;
        try {
            Class<?> api = Class.forName("org.geysermc.floodgate.api.FloodgateApi");
            Object instance = api.getMethod("getInstance").invoke(null);
            return (boolean) api.getMethod("isFloodgatePlayer", UUID.class).invoke(instance, id);
        } catch (ReflectiveOperationException | ClassCastException e) {
            return false;
        }
    }

    private boolean isPowerItem(ItemStack item) {
        return item != null && item.hasItemMeta()
                && item.getItemMeta().getPersistentDataContainer().has(powerItemKey, PersistentDataType.BYTE);
    }

    private void givePowerItemIfNeeded(Player p) {
        if (registry.of(p) == null || !wantsPowerItem(p)) return;
        PlayerInventory inv = p.getInventory();
        for (ItemStack it : inv.getContents()) if (isPowerItem(it)) return;

        ConfigurationSection cfg = getConfig().getConfigurationSection("settings.ability-item");
        Material mat = Material.matchMaterial(cfg == null ? "NETHER_STAR" : cfg.getString("material", "NETHER_STAR"));
        ItemStack item = new ItemStack(mat == null ? Material.NETHER_STAR : mat);
        ItemMeta meta = item.getItemMeta();
        if (cfg != null) {
            meta.displayName(Text.item(cfg.getString("name", "Origin Power")));
            meta.lore(Text.items(cfg.getStringList("lore")));
        }
        meta.getPersistentDataContainer().set(powerItemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);

        int slot = cfg == null ? 8 : cfg.getInt("slot", 8);
        if (slot >= 0 && slot < 36 && inv.getItem(slot) == null) {
            inv.setItem(slot, item);
        } else {
            inv.addItem(item);
        }
    }

    // ------------------------------------------------------------------ events

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTaskLater(this, () -> {
            if (!p.isOnline()) return;
            if (registry.of(p) == null && getConfig().getBoolean("settings.open-menu-on-first-join")) {
                p.openInventory(new OriginMenu(this, p).getInventory());
            }
            givePowerItemIfNeeded(p);
        }, 20L);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        abilities.forget(e.getPlayer().getUniqueId());
    }

    @EventHandler(ignoreCancelled = true)
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (!getConfig().getBoolean("settings.use-swap-hand-key")) return;
        Player p = e.getPlayer();
        if (registry.of(p) == null) return;
        e.setCancelled(true);
        abilities.use(p, p.isSneaking() ? 2 : 1);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;
        if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (!isPowerItem(e.getItem())) return;
        e.setCancelled(true);
        abilities.use(e.getPlayer(), e.getPlayer().isSneaking() ? 2 : 1);
    }

    @EventHandler(ignoreCancelled = true)
    public void onFall(EntityDamageEvent e) {
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL && e.getEntity() instanceof Player p
                && abilities.fallProtected(p)) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof OriginMenu menu)) return;
        e.setCancelled(true);
        if (!(e.getWhoClicked() instanceof Player p)) return;
        if (e.getRawSlot() >= e.getInventory().getSize()) return;
        Origin chosen = registry.byId(menu.originAt(e.getRawSlot()));
        if (chosen != null) choose(p, chosen, false);
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent e) {
        if (e.getInventory().getHolder() instanceof OriginMenu) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent e) {
        if (isPowerItem(e.getItemDrop().getItemStack())) e.setCancelled(true);
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        e.getDrops().removeIf(this::isPowerItem);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        Bukkit.getScheduler().runTask(this, () -> givePowerItemIfNeeded(p));
    }

    // ---------------------------------------------------------------- commands

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("ability")) {
            if (!(sender instanceof Player p)) return true;
            int slot = args.length > 0 && args[0].equals("2") ? 2 : 1;
            abilities.use(p, slot);
            return true;
        }

        String sub = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "" -> {
                if (sender instanceof Player p) p.openInventory(new OriginMenu(this, p).getInventory());
            }
            case "info" -> {
                Player target = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : sender instanceof Player p ? p : null;
                if (target == null) { msg(sender, "player-not-found"); return true; }
                Origin o = registry.of(target);
                if (o == null) { msg(sender, "no-origin"); return true; }
                msgRaw(sender, raw("info").replace("%origin%", o.displayName())
                        .replace("%a1%", o.primary() == null ? "-" : o.primary().name())
                        .replace("%a2%", o.secondary() == null ? "-" : o.secondary().name()));
            }
            case "set", "reset" -> {
                if (!sender.hasPermission("kothorigins.admin")) return false;
                Player target = args.length > 1 ? Bukkit.getPlayerExact(args[1]) : null;
                if (target == null) { msg(sender, "player-not-found"); return true; }
                if (sub.equals("reset")) {
                    Origin old = registry.of(target);
                    if (old != null) old.passives().forEach(ef -> target.removePotionEffect(ef.type()));
                    registry.clear(target);
                    abilities.resetCooldowns(target.getUniqueId());
                    msgRaw(sender, raw("reset-other").replace("%player%", target.getName()));
                    target.openInventory(new OriginMenu(this, target).getInventory());
                    return true;
                }
                Origin o = args.length > 2 ? registry.byId(args[2]) : null;
                if (o == null) {
                    msgRaw(sender, raw("unknown-origin").replace("%list%", registry.idList()));
                    return true;
                }
                choose(target, o, true);
                msgRaw(sender, raw("set-other").replace("%player%", target.getName()).replace("%origin%", o.displayName()));
            }
            case "reload" -> {
                if (!sender.hasPermission("kothorigins.admin")) return false;
                int n = reloadOrigins();
                msgRaw(sender, raw("reloaded").replace("%count%", String.valueOf(n)));
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (command.getName().equalsIgnoreCase("ability")) {
            if (args.length == 1) out.addAll(List.of("1", "2"));
        } else if (args.length == 1) {
            out.add("info");
            if (sender.hasPermission("kothorigins.admin")) out.addAll(List.of("set", "reset", "reload"));
        } else if (args.length == 2 && List.of("info", "set", "reset").contains(args[0].toLowerCase(Locale.ROOT))) {
            Bukkit.getOnlinePlayers().forEach(p -> out.add(p.getName()));
        } else if (args.length == 3 && args[0].equalsIgnoreCase("set")) {
            out.addAll(registry.ids());
        }
        String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
        out.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(last));
        return out;
    }
}
