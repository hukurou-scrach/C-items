package com.example.mythicweapons;

import com.example.mythicweapons.items.ItemFactory;
import com.example.mythicweapons.listeners.WeaponAbilityListener;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

public class MythicWeaponsPlugin extends JavaPlugin {

    private ItemFactory itemFactory;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.itemFactory = new ItemFactory(this);
        getServer().getPluginManager().registerEvents(new WeaponAbilityListener(this, itemFactory), this);
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (command.getName().equalsIgnoreCase("mythicreload")) {
            reloadConfig();
            String msg = getConfig().getString("messages.reloaded", "<green>Reloaded!");
            sender.sendMessage(MiniMessage.miniMessage().deserialize(msg));
            return true;
        }

        if (!(sender instanceof Player player)) return true;
        if (args.length == 0) {
            player.sendMessage("§c使い方: /mythicgive <pickaxe|axe|cleaver|bow|shield>");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "pickaxe" -> player.getInventory().addItem(itemFactory.create3x3Pickaxe());
            case "axe" -> player.getInventory().addItem(itemFactory.createZeusAxe());
            case "cleaver" -> player.getInventory().addItem(itemFactory.createAresCleaver());
            case "bow" -> player.getInventory().addItem(itemFactory.createApolloBow());
            case "shield" -> player.getInventory().addItem(itemFactory.createMedusaShield());
            default -> player.sendMessage("§c不明なアイテムです。");
        }
        return true;
    }
}
