package com.example.mythicweapons;

import com.example.mythicweapons.hooks.WorldGuardHook;
import com.example.mythicweapons.items.ItemFactory;
import com.example.mythicweapons.listeners.OlympianWeaponListener;
import com.example.mythicweapons.listeners.WeaponAbilityListener;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class MythicWeaponsPlugin extends JavaPlugin implements TabCompleter {

    private static final List<String> WEAPON_ARGS = List.of(
            "pickaxe", "axe", "cleaver", "bow", "shield", "elytra",
            "hera", "poseidon", "demeter", "athena", "artemis",
            "hephaestus", "aphrodite", "hermes", "dionysus"
    );
    private ItemFactory itemFactory;
    private WorldGuardHook worldGuardHook;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.itemFactory = new ItemFactory(this);
        this.worldGuardHook = new WorldGuardHook();

        if (worldGuardHook.isEnabled()) {
            getLogger().info("WorldGuard を検知しました。保護領域の判定を有効化します。");
        }

        getServer().getPluginManager().registerEvents(new WeaponAbilityListener(this, itemFactory, worldGuardHook), this);
        getServer().getPluginManager().registerEvents(new OlympianWeaponListener(this, itemFactory, worldGuardHook), this);

        if (getCommand("mythicgive") != null) {
            getCommand("mythicgive").setTabCompleter(this);
        }
        if (getCommand("mythicreload") != null) {
            getCommand("mythicreload").setTabCompleter(this);
        }
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (command.getName().equalsIgnoreCase("mythicreload")) {
            reloadConfig();
            String msg = getConfig().getString("messages.reloaded", "&aReloaded!");
            sender.sendMessage(ItemFactory.colorize(msg));
            return true;
        }

        if (!(sender instanceof Player player)) return true;
        if (args.length == 0) {
            player.sendMessage("§c使い方: /mythicgive <" + String.join("|", WEAPON_ARGS) + ">");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "pickaxe" -> player.getInventory().addItem(itemFactory.create3x3Pickaxe());
            case "axe" -> player.getInventory().addItem(itemFactory.createZeusAxe());
            case "cleaver" -> player.getInventory().addItem(itemFactory.createAresCleaver());
            case "bow" -> player.getInventory().addItem(itemFactory.createApolloBow());
            case "shield" -> player.getInventory().addItem(itemFactory.createMedusaShield());
            case "elytra" -> player.getInventory().addItem(itemFactory.createDragonElytra());
            case "hera" -> giveOlympian(player, Material.GOLDEN_SWORD, "hera_scepter", "hera");
            case "poseidon" -> giveOlympian(player, Material.TRIDENT, "poseidon_trident", "poseidon");
            case "demeter" -> giveOlympian(player, Material.DIAMOND_HOE, "demeter_scythe", "demeter");
            case "athena" -> giveOlympian(player, Material.NETHERITE_SWORD, "athena_spear", "athena");
            case "artemis" -> giveOlympian(player, Material.BOW, "artemis_bow", "artemis");
            case "hephaestus" -> giveOlympian(player, Material.MACE, "hephaestus_hammer", "hephaestus");
            case "aphrodite" -> giveOlympian(player, Material.GOLDEN_SWORD, "aphrodite_blade", "aphrodite");
            case "hermes" -> giveOlympian(player, Material.IRON_SWORD, "hermes_sword", "hermes");
            case "dionysus" -> giveOlympian(player, Material.NETHERITE_AXE, "dionysus_thyrsus", "dionysus");
            default -> player.sendMessage("§c不明なアイテムです。");
        }
        return true;
    }

    private void giveOlympian(Player player, Material material, String id, String configKey) {
        player.getInventory().addItem(itemFactory.createOlympianWeapon(material, id, configKey));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (command.getName().equalsIgnoreCase("mythicgive") && args.length == 1) {
            String input = args[0].toLowerCase();
            return WEAPON_ARGS.stream().filter(s -> s.startsWith(input)).toList();
        }
        return List.of();
    }
}
