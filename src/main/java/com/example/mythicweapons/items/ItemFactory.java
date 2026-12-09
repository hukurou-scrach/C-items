package com.example.mythicweapons.items;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;

public class ItemFactory {

    public final NamespacedKey weaponKey;

    public ItemFactory(Plugin plugin) {
        this.weaponKey = new NamespacedKey(plugin, "mythic_weapon_id");
    }

    private ItemStack buildItem(Material material, String id, Component name, List<Component> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(name);
        meta.lore(lore);
        meta.getPersistentDataContainer().set(weaponKey, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack create3x3Pickaxe() {
        ItemStack item = buildItem(
                Material.NETHERITE_PICKAXE,
                "3x3_pickaxe",
                Component.text("3X3 PICKAXE", NamedTextColor.AQUA),
                List.of(Component.text("Mines in a 3x3 Radius!", NamedTextColor.AQUA))
        );
        item.addUnsafeEnchantment(Enchantment.FORTUNE, 3);
        item.addUnsafeEnchantment(Enchantment.EFFICIENCY, 5);
        item.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        item.addUnsafeEnchantment(Enchantment.MENDING, 1);
        return item;
    }

    public ItemStack createZeusAxe() {
        ItemStack item = buildItem(
                Material.NETHERITE_AXE,
                "zeus_axe",
                Component.text("ZEUS'S AXE", NamedTextColor.AQUA),
                List.of(
                        Component.text("Summons Lightning With Right Click", NamedTextColor.AQUA),
                        Component.text("Spawns a hurricane + Levitate With Sneak + Right Click", NamedTextColor.AQUA)
                )
        );
        item.addUnsafeEnchantment(Enchantment.SHARPNESS, 5);
        item.addUnsafeEnchantment(Enchantment.SILK_TOUCH, 1);
        item.addUnsafeEnchantment(Enchantment.EFFICIENCY, 5);
        item.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        item.addUnsafeEnchantment(Enchantment.MENDING, 1);
        return item;
    }

    public ItemStack createAresCleaver() {
        ItemStack item = buildItem(
                Material.NETHERITE_SWORD,
                "ares_cleaver",
                Component.text("ARES'S CLEAVER", NamedTextColor.RED),
                List.of(
                        Component.text("Dash With Right Click", NamedTextColor.RED),
                        Component.text("Dragon Aura (2 dmg/sec) With Sneak + Right Click", NamedTextColor.RED)
                )
        );
        item.addUnsafeEnchantment(Enchantment.SHARPNESS, 5);
        item.addUnsafeEnchantment(Enchantment.SWEEPING_EDGE, 3);
        item.addUnsafeEnchantment(Enchantment.FIRE_ASPECT, 2);
        item.addUnsafeEnchantment(Enchantment.LOOTING, 3);
        item.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        item.addUnsafeEnchantment(Enchantment.MENDING, 1);
        return item;
    }

    public ItemStack createApolloBow() {
        ItemStack item = buildItem(
                Material.BOW,
                "apollo_bow",
                Component.text("APOLLO'S BOW", NamedTextColor.GOLD),
                List.of(
                        Component.text("Shoots explosive arrows", NamedTextColor.GOLD),
                        Component.text("Shoot 16 arrows at once With Sneak + Shoot", NamedTextColor.GOLD)
                )
        );
        item.addUnsafeEnchantment(Enchantment.POWER, 5);
        item.addUnsafeEnchantment(Enchantment.FLAME, 1);
        item.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        item.addUnsafeEnchantment(Enchantment.INFINITY, 1);
        item.addUnsafeEnchantment(Enchantment.MENDING, 1);
        return item;
    }

    public ItemStack createMedusaShield() {
        ItemStack item = buildItem(
                Material.SHIELD,
                "medusa_shield",
                Component.text("MEDUSA'S SHILD", NamedTextColor.LIGHT_PURPLE),
                List.of(
                        Component.text("Reflects 50% of all damage with Sneak + Right Click", NamedTextColor.LIGHT_PURPLE),
                        Component.text("(Needs to be offhanded to work)", NamedTextColor.GRAY)
                )
        );
        item.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        item.addUnsafeEnchantment(Enchantment.MENDING, 1);
        return item;
    }
}
