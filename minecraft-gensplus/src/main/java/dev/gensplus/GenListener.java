package dev.gensplus;

import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.List;

final class GenListener implements Listener {
    private final GensPlus plugin;

    GenListener(GensPlus plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Integer level = plugin.tierOf(e.getItemInHand(), plugin.genKey);
        if (level == null) return;
        Tier t = plugin.tier(level);
        Player p = e.getPlayer();
        if (t == null) { e.setCancelled(true); return; }
        int limit = plugin.limit(p);
        long owned = plugin.store.countOwned(p.getUniqueId());
        if (owned >= limit) {
            e.setCancelled(true);
            plugin.send(p, "limit-reached", "limit", String.valueOf(limit));
            return;
        }
        Block b = e.getBlockPlaced();
        Generator g = new Generator(p.getUniqueId(), b.getWorld().getName(), b.getX(), b.getY(), b.getZ(), t.level());
        g.secondsLeft = t.intervalSeconds();
        plugin.store.add(g);
        plugin.send(p, "placed", "tier", t.name(), "count", String.valueOf(owned + 1),
                "limit", limit == Integer.MAX_VALUE ? "∞" : String.valueOf(limit));
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Generator g = plugin.store.at(e.getBlock());
        if (g == null) return;
        Player p = e.getPlayer();
        if (!g.owner.equals(p.getUniqueId()) && !p.hasPermission("gens.admin")) {
            e.setCancelled(true);
            plugin.send(p, "not-owner");
            return;
        }
        e.setDropItems(false);
        e.setExpToDrop(0);
        plugin.store.remove(g);
        Tier t = plugin.tier(g.tier);
        if (t != null) {
            p.getInventory().addItem(plugin.genItem(t, 1)).values()
                    .forEach(left -> p.getWorld().dropItem(p.getLocation(), left));
            plugin.send(p, "picked-up", "tier", t.name());
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK
                || e.getHand() != EquipmentSlot.HAND || !e.getPlayer().isSneaking()
                || e.getClickedBlock() == null) return;
        Generator g = plugin.store.at(e.getClickedBlock());
        if (g == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        if (!g.owner.equals(p.getUniqueId())) { plugin.send(p, "not-owner"); return; }
        Tier current = plugin.tier(g.tier);
        Tier next = plugin.tier(g.tier + 1);
        if (current == null || next == null) { plugin.send(p, "max-tier"); return; }
        double cost = current.upgradeCost();
        double balance = plugin.balance(p);
        if (balance < cost) {
            plugin.send(p, "not-enough-money", "cost", GensPlus.money(cost), "balance", GensPlus.money(balance));
            return;
        }
        plugin.addBalance(p.getUniqueId(), -cost);
        g.tier = next.level();
        g.secondsLeft = next.intervalSeconds();
        plugin.store.markDirty();
        e.getClickedBlock().setType(next.block());
        plugin.send(p, "upgraded", "tier", next.name(), "cost", GensPlus.money(cost));
    }

    // Generators can't be blown up or pushed by pistons.
    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        e.blockList().removeIf(b -> plugin.store.at(b) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        e.blockList().removeIf(b -> plugin.store.at(b) != null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        if (anyGen(e.getBlocks())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (anyGen(e.getBlocks())) e.setCancelled(true);
    }

    private boolean anyGen(List<Block> blocks) {
        for (Block b : blocks) if (plugin.store.at(b) != null) return true;
        return false;
    }
}
