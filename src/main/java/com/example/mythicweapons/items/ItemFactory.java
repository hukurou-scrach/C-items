package com.example.mythicweapons.items;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

import java.util.List;

public class ItemFactory {

    private final Plugin plugin;
    public final NamespacedKey weaponKey;
    private final MiniMessage mm = MiniMessage.miniMessage();

    public ItemFactory(Plugin plugin) {
        this.plugin = plugin;
        this.weaponKey = new NamespacedKey(plugin, "mythic_weapon_id");
    }

    private Component parseText(String text) {
        if (text == null) return Component.empty();
        Component comp = text.contains("&")
                ? LegacyComponentSerializer.legacyAmpersand().deserialize(text)
                : mm.deserialize(text);
        return comp.decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }

    private ItemStack buildFromConfig(Material material, String id, String configKey) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();

        String rawName = plugin.getConfig().getString("items." + configKey + ".name", id);
        List<String> rawLore = plugin.getConfig().getStringList("items." + configKey + ".lore");

        meta.displayName(parseText(rawName));
        meta.lore(rawLore.stream().map(this::parseText).toList());
        meta.getPersistentDataContainer().set(weaponKey, PersistentDataType.STRING, id);
        item.setItemMeta(meta);
        return item;
    }

    public ItemStack create3x3Pickaxe() {
        ItemStack item = buildFromConfig(Material.NETHERITE_PICKAXE, "3x3_pickaxe", "pickaxe");
        item.addUnsafeEnchantment(Enchantment.FORTUNE, 3);
        item.addUnsafeEnchantment(Enchantment.EFFICIENCY, 5);
        item.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        item.addUnsafeEnchantment(Enchantment.MENDING, 1);
        return item;
    }

    public ItemStack createZeusAxe() {
        ItemStack item = buildFromConfig(Material.NETHERITE_AXE, "zeus_axe", "zeus");
        item.addUnsafeEnchantment(Enchantment.SHARPNESS, 5);
        item.addUnsafeEnchantment(Enchantment.SILK_TOUCH, 1);
        item.addUnsafeEnchantment(Enchantment.EFFICIENCY, 5);
        item.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        item.addUnsafeEnchantment(Enchantment.MENDING, 1);
        return item;
    }

    public ItemStack createAresCleaver() {
        ItemStack item = buildFromConfig(Material.NETHERITE_SWORD, "ares_cleaver", "ares");
        item.addUnsafeEnchantment(Enchantment.SHARPNESS, 5);
        item.addUnsafeEnchantment(Enchantment.SWEEPING_EDGE, 3);
        item.addUnsafeEnchantment(Enchantment.FIRE_ASPECT, 2);
        item.addUnsafeEnchantment(Enchantment.LOOTING, 3);
        item.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        item.addUnsafeEnchantment(Enchantment.MENDING, 1);
        return item;
    }

    public ItemStack createApolloBow() {
        ItemStack item = buildFromConfig(Material.BOW, "apollo_bow", "apollo");
        item.addUnsafeEnchantment(Enchantment.POWER, 5);
        item.addUnsafeEnchantment(Enchantment.FLAME, 1);
        item.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        item.addUnsafeEnchantment(Enchantment.INFINITY, 1);
        item.addUnsafeEnchantment(Enchantment.MENDING, 1);
        return item;
    }

    public ItemStack createMedusaShield() {
        ItemStack item = buildFromConfig(Material.SHIELD, "medusa_shield", "medusa");
        item.addUnsafeEnchantment(Enchantment.UNBREAKING, 3);
        item.addUnsafeEnchantment(Enchantment.MENDING, 1);
        return item;
    }
}
