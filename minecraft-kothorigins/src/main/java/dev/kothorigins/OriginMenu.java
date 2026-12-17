package dev.kothorigins;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Chest menu. Works for Bedrock players too, because Geyser shows chest menus natively. */
final class OriginMenu implements InventoryHolder {

    private final Inventory inventory;
    private final Map<Integer, String> slots = new HashMap<>();

    OriginMenu(KothOrigins plugin, Player viewer) {
        List<Origin> list = new ArrayList<>(plugin.registry().all());
        int size = list.size() <= 7 ? 27 : 54;
        this.inventory = Bukkit.createInventory(this, size, Text.of(plugin.raw("menu-title")));

        int[] layout = list.size() <= 4 ? new int[]{10, 12, 14, 16} : null;
        Origin current = plugin.registry().of(viewer);
        int next = 10;
        for (int i = 0; i < list.size(); i++) {
            int slot;
            if (layout != null) {
                slot = layout[i];
            } else {
                while (next % 9 == 0 || next % 9 == 8) next++;
                slot = next++;
            }
            if (slot >= size) break;
            Origin o = list.get(i);
            inventory.setItem(slot, icon(o, current != null && current.id().equals(o.id())));
            slots.put(slot, o.id());
        }
    }

    private static ItemStack icon(Origin o, boolean selected) {
        ItemStack item = new ItemStack(o.icon());
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.item(o.displayName()));
        List<String> lore = new ArrayList<>(o.description());
        lore.add("");
        if (o.primary() != null) {
            lore.add("&eF &7/ &e/ability 1&7: &f" + o.primary().name() + " &8(" + o.primary().cooldownLabel() + ")");
        }
        if (o.secondary() != null) {
            lore.add("&eShift+F &7/ &e/ability 2&7: &f" + o.secondary().name() + " &8(" + o.secondary().cooldownLabel() + ")");
        }
        lore.add("");
        lore.add(selected ? "&aYour current origin" : "&eClick to choose");
        meta.lore(Text.items(lore));
        if (selected) meta.setEnchantmentGlintOverride(true);
        item.setItemMeta(meta);
        return item;
    }

    String originAt(int rawSlot) {
        return slots.get(rawSlot);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
