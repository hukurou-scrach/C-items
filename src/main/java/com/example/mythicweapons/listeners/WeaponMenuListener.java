package com.example.mythicweapons.listeners;

import com.example.mythicweapons.MythicWeaponsPlugin;
import com.example.mythicweapons.items.ItemFactory;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.List;

public class WeaponMenuListener implements Listener {
    private static final int[] ITEM_SLOTS = {
            10, 11, 12, 13, 14, 15, 16,
            19, 20, 21, 22, 23, 24, 25,
            28
    };

    private final MythicWeaponsPlugin plugin;
    private final NamespacedKey menuWeaponKey;

    public WeaponMenuListener(MythicWeaponsPlugin plugin) {
        this.plugin = plugin;
        this.menuWeaponKey = new NamespacedKey(plugin, "menu_weapon_argument");
    }

    public void open(Player player) {
        MenuHolder holder = new MenuHolder();
        Inventory inventory = Bukkit.createInventory(holder, 54, plugin.getMessage("menu-title"));
        holder.setInventory(inventory);

        List<String> weaponArgs = plugin.getWeaponArgs();
        for (int i = 0; i < weaponArgs.size() && i < ITEM_SLOTS.length; i++) {
            String argument = weaponArgs.get(i);
            ItemStack item = plugin.createWeapon(argument);
            if (item == null) continue;

            ItemMeta meta = item.getItemMeta();
            meta.getPersistentDataContainer().set(menuWeaponKey, PersistentDataType.STRING, argument);
            item.setItemMeta(meta);
            inventory.setItem(ITEM_SLOTS[i], item);
        }

        for (int slot = 0; slot < inventory.getSize(); slot++) {
            if (inventory.getItem(slot) == null) {
                inventory.setItem(slot, new ItemStack(Material.GRAY_STAINED_GLASS_PANE));
            }
        }
        player.openInventory(inventory);
    }

    @EventHandler
    public void onMenuClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder() instanceof MenuHolder)) return;
        event.setCancelled(true);

        if (!(event.getWhoClicked() instanceof Player player)
                || event.getClickedInventory() != event.getView().getTopInventory()) return;

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || !clicked.hasItemMeta()) return;
        String argument = clicked.getItemMeta().getPersistentDataContainer()
                .get(menuWeaponKey, PersistentDataType.STRING);
        if (argument == null) return;

        ItemStack weapon = plugin.createWeapon(argument);
        if (weapon == null) {
            plugin.getLogger().warning("Menu referenced an unknown weapon: " + argument);
            player.sendMessage(ItemFactory.colorize(plugin.getMessage("menu-failed")));
            return;
        }

        event.getWhoClicked().getInventory().addItem(weapon).values()
                .forEach(leftover -> player.getWorld().dropItemNaturally(player.getLocation(), leftover));
        player.sendMessage(ItemFactory.colorize(plugin.getMessage("menu-received")));
    }

    @EventHandler
    public void onMenuDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof MenuHolder) {
            event.setCancelled(true);
        }
    }

    private static final class MenuHolder implements InventoryHolder {
        private Inventory inventory;

        private void setInventory(Inventory inventory) {
            this.inventory = inventory;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }
}
