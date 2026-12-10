package com.example.mythicweapons;

import com.example.mythicweapons.hooks.WorldGuardHook;
import com.example.mythicweapons.items.ItemFactory;
import com.example.mythicweapons.listeners.WeaponAbilityListener;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public class MythicWeaponsPlugin extends JavaPlugin implements TabCompleter {

    private static final List<String> WEAPON_ARGS = List.of("pickaxe", "axe", "cleaver", "bow", "shield", "elytra");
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
            player.sendMessage("§c使い方: /mythicgive <pickaxe|axe|cleaver|bow|shield|elytra>");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "pickaxe" -> player.getInventory().addItem(itemFactory.create3x3Pickaxe());
            case "axe" -> player.getInventory().addItem(itemFactory.createZeusAxe());
            case "cleaver" -> player.getInventory().addItem(itemFactory.createAresCleaver());
            case "bow" -> player.getInventory().addItem(itemFactory.createApolloBow());
            case "shield" -> player.getInventory().addItem(itemFactory.createMedusaShield());
            case "elytra" -> player.getInventory().addItem(itemFactory.createDragonElytra());
            default -> player.sendMessage("§c不明なアイテムです。");
        }
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (command.getName().equalsIgnoreCase("mythicgive") && args.length == 1) {
            String input = args[0].toLowerCase();
            return WEAPON_ARGS.stream()
                    .filter(s -> s.startsWith(input))
                    .toList();
        }
        return List.of();
    }
}
