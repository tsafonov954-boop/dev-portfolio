package dev.gensplus;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.*;

public final class GensPlus extends JavaPlugin {
    static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    final List<Tier> tiers = new ArrayList<>();
    GenStore store;
    NamespacedKey genKey;   // on generator items: tier level
    NamespacedKey dropKey;  // on dropped items: tier level they came from
    int defaultLimit;
    boolean onlyOwnerOnline;
    double startBalance;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        genKey = new NamespacedKey(this, "gen_tier");
        dropKey = new NamespacedKey(this, "gen_drop");
        loadSettings();
        store = new GenStore(new java.io.File(getDataFolder(), "data.yml"));
        store.load();
        getServer().getPluginManager().registerEvents(new GenListener(this), this);
        Bukkit.getScheduler().runTaskTimer(this, this::tickGenerators, 20L, 20L);
        Bukkit.getScheduler().runTaskTimer(this, this::save, 20L * 60, 20L * 60);
        getLogger().info("GensPlus enabled with " + tiers.size() + " tiers and "
                + store.all().size() + " generators.");
    }

    @Override
    public void onDisable() {
        save();
    }

    void save() {
        try {
            store.saveIfDirty();
        } catch (IOException e) {
            getLogger().warning("Could not save data.yml: " + e.getMessage());
        }
    }

    void loadSettings() {
        reloadConfig();
        defaultLimit = getConfig().getInt("default-limit", 10);
        onlyOwnerOnline = getConfig().getBoolean("only-when-owner-online", true);
        startBalance = getConfig().getDouble("start-balance", 0.0);
        tiers.clear();
        int level = 1;
        for (Map<?, ?> m : getConfig().getMapList("tiers")) {
            Material block = Material.matchMaterial(String.valueOf(m.get("block")));
            Material drop = Material.matchMaterial(String.valueOf(m.get("drop")));
            if (block == null || !block.isBlock() || drop == null || !drop.isItem()) {
                getLogger().warning("Tier " + level + " has a wrong block or drop, skipped.");
                continue;
            }
            tiers.add(new Tier(level++, String.valueOf(m.get("name")), block, drop,
                    Math.max(1, num(m.get("interval-seconds"), 5).intValue()),
                    num(m.get("sell-price"), 1).doubleValue(),
                    num(m.get("upgrade-cost"), 0).doubleValue()));
        }
    }

    private static Number num(Object o, Number def) {
        return o instanceof Number n ? n : def;
    }

    Tier tier(int level) {
        return level >= 1 && level <= tiers.size() ? tiers.get(level - 1) : null;
    }

    // ---------- items ----------

    ItemStack genItem(Tier t, int amount) {
        ItemStack item = new ItemStack(t.block(), amount);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(color(t.name()).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                color("&7Drops: &f" + pretty(t.drop()) + " &7every &f" + t.intervalSeconds() + "s"),
                color("&7Sell price: &a$" + money(t.sellPrice()) + " &7each"),
                color("&7Shift + right click to upgrade")));
        meta.getPersistentDataContainer().set(genKey, PersistentDataType.INTEGER, t.level());
        item.setItemMeta(meta);
        return item;
    }

    ItemStack dropItem(Tier t) {
        ItemStack item = new ItemStack(t.drop());
        ItemMeta meta = item.getItemMeta();
        meta.lore(List.of(color("&7Generator drop &8(/sell)")));
        meta.getPersistentDataContainer().set(dropKey, PersistentDataType.INTEGER, t.level());
        item.setItemMeta(meta);
        return item;
    }

    Integer tierOf(ItemStack item, NamespacedKey key) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(key, PersistentDataType.INTEGER);
    }

    // ---------- generator loop ----------

    private void tickGenerators() {
        for (Generator g : store.all()) {
            Tier t = tier(g.tier);
            if (t == null) continue;
            if (--g.secondsLeft > 0) continue;
            g.secondsLeft = t.intervalSeconds();
            if (onlyOwnerOnline && Bukkit.getPlayer(g.owner) == null) continue;
            World w = Bukkit.getWorld(g.world);
            if (w == null || !w.isChunkLoaded(g.x >> 4, g.z >> 4)) continue;
            Location loc = new Location(w, g.x + 0.5, g.y + 1.1, g.z + 0.5);
            w.dropItem(loc, dropItem(t), it -> it.setVelocity(new org.bukkit.util.Vector(0, 0.1, 0)));
        }
    }

    // ---------- economy ----------

    double balance(Player p) {
        return store.balance(p.getUniqueId(), startBalance);
    }

    void addBalance(UUID id, double amount) {
        store.setBalance(id, store.balance(id, startBalance) + amount);
    }

    int limit(Player p) {
        if (p.hasPermission("gens.limit.unlimited")) return Integer.MAX_VALUE;
        int best = defaultLimit;
        for (PermissionAttachmentInfo info : p.getEffectivePermissions()) {
            String perm = info.getPermission();
            if (info.getValue() && perm.startsWith("gens.limit.")) {
                try {
                    best = Math.max(best, Integer.parseInt(perm.substring("gens.limit.".length())));
                } catch (NumberFormatException ignored) {
                }
            }
        }
        return best;
    }

    // ---------- messages ----------

    static Component color(String s) {
        return LEGACY.deserialize(s);
    }

    void send(CommandSender to, String path, String... pairs) {
        String text = getConfig().getString("messages." + path, path);
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            text = text.replace("%" + pairs[i] + "%", pairs[i + 1]);
        }
        to.sendMessage(color(getConfig().getString("messages.prefix", "") + text));
    }

    static String money(double v) {
        return String.format(Locale.US, "%,.2f", v);
    }

    static String pretty(Material m) {
        String s = m.name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    // ---------- commands ----------

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        switch (cmd.getName().toLowerCase(Locale.ROOT)) {
            case "sell" -> {
                if (!(sender instanceof Player p)) return true;
                sell(p);
            }
            case "balance" -> {
                if (!(sender instanceof Player p)) return true;
                send(p, "balance", "balance", money(balance(p)));
            }
            case "gens" -> gensCommand(sender, args);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void sell(Player p) {
        double total = 0;
        int count = 0;
        ItemStack[] contents = p.getInventory().getStorageContents();
        for (int i = 0; i < contents.length; i++) {
            Integer level = tierOf(contents[i], dropKey);
            Tier t = level == null ? null : tier(level);
            if (t == null) continue;
            total += t.sellPrice() * contents[i].getAmount();
            count += contents[i].getAmount();
            contents[i] = null;
        }
        if (count == 0) {
            send(p, "nothing-to-sell");
            return;
        }
        p.getInventory().setStorageContents(contents);
        addBalance(p.getUniqueId(), total);
        send(p, "sold", "amount", String.valueOf(count), "money", money(total),
                "balance", money(balance(p)));
    }

    private void gensCommand(CommandSender s, String[] args) {
        String sub = args.length == 0 ? "list" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "list" -> {
                s.sendMessage(color("&6Generator tiers:"));
                for (Tier t : tiers) {
                    String up = tier(t.level() + 1) == null ? "max" : "$" + money(t.upgradeCost());
                    s.sendMessage(color("&e" + t.level() + ". " + t.name() + " &7- " + pretty(t.drop())
                            + " every " + t.intervalSeconds() + "s, sells $" + money(t.sellPrice())
                            + ", upgrade " + up));
                }
                if (s instanceof Player p) {
                    s.sendMessage(color("&7Your generators: &f" + store.countOwned(p.getUniqueId())
                            + "/" + (limit(p) == Integer.MAX_VALUE ? "∞" : limit(p))));
                }
            }
            case "give" -> {
                if (!s.hasPermission("gens.admin")) { s.sendMessage(color("&cNo permission.")); return; }
                if (args.length < 3) { s.sendMessage(color("&eUsage: /gens give <player> <tier> [amount]")); return; }
                Player target = Bukkit.getPlayerExact(args[1]);
                Tier t = tier(parseInt(args[2], -1));
                int amount = args.length > 3 ? Math.max(1, Math.min(64, parseInt(args[3], 1))) : 1;
                if (target == null || t == null) { s.sendMessage(color("&cUnknown player or tier.")); return; }
                target.getInventory().addItem(genItem(t, amount)).values()
                        .forEach(left -> target.getWorld().dropItem(target.getLocation(), left));
                send(s, "given", "amount", String.valueOf(amount), "tier", t.name(), "player", target.getName());
            }
            case "money" -> {
                if (!s.hasPermission("gens.admin")) { s.sendMessage(color("&cNo permission.")); return; }
                if (args.length < 3) { s.sendMessage(color("&eUsage: /gens money <player> <amount>")); return; }
                Player target = Bukkit.getPlayerExact(args[1]);
                double amount;
                try { amount = Double.parseDouble(args[2]); } catch (NumberFormatException e) { amount = Double.NaN; }
                if (target == null || Double.isNaN(amount)) { s.sendMessage(color("&cUnknown player or amount.")); return; }
                addBalance(target.getUniqueId(), amount);
                send(s, "money-given", "money", money(amount), "player", target.getName());
            }
            case "reload" -> {
                if (!s.hasPermission("gens.admin")) { s.sendMessage(color("&cNo permission.")); return; }
                loadSettings();
                s.sendMessage(color("&aGensPlus reloaded: " + tiers.size() + " tiers."));
            }
            default -> s.sendMessage(color("&e/gens list, /sell, /balance"
                    + (s.hasPermission("gens.admin") ? ", /gens give, /gens money, /gens reload" : "")));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command cmd, String alias, String[] args) {
        if (!cmd.getName().equalsIgnoreCase("gens")) return List.of();
        if (args.length == 1) {
            List<String> subs = new ArrayList<>(List.of("list"));
            if (s.hasPermission("gens.admin")) subs.addAll(List.of("give", "money", "reload"));
            return subs.stream().filter(x -> x.startsWith(args[0].toLowerCase(Locale.ROOT))).toList();
        }
        if (args.length == 2 && s.hasPermission("gens.admin")) return null; // player names
        if (args.length == 3 && args[0].equalsIgnoreCase("give")) {
            List<String> out = new ArrayList<>();
            for (Tier t : tiers) out.add(String.valueOf(t.level()));
            return out;
        }
        return List.of();
    }

    private static int parseInt(String s, int def) {
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return def; }
    }
}
