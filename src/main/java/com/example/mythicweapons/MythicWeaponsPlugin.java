package com.example.mythicweapons;

import com.example.mythicweapons.hooks.WorldGuardHook;
import com.example.mythicweapons.items.ItemFactory;
import com.example.mythicweapons.listeners.GuardianMobListener;
import com.example.mythicweapons.listeners.OlympianWeaponListener;
import com.example.mythicweapons.listeners.WeaponAbilityListener;
import com.example.mythicweapons.listeners.WeaponMenuListener;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.util.List;
import java.util.Locale;

public class MythicWeaponsPlugin extends JavaPlugin implements TabCompleter {

    private static final List<String> WEAPON_ARGS = List.of(
            "pickaxe", "axe", "cleaver", "bow", "shield", "elytra",
            "hera", "poseidon", "demeter", "athena", "artemis",
            "hephaestus", "aphrodite", "hermes", "dionysus"
    );
    private ItemFactory itemFactory;
    private WorldGuardHook worldGuardHook;
    private GuardianMobListener guardianMobListener;
    private WeaponMenuListener weaponMenuListener;
    private FileConfiguration messageConfig;
    private String language;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        reloadMessages();
        this.itemFactory = new ItemFactory(this);
        this.worldGuardHook = new WorldGuardHook();

        if (worldGuardHook.isEnabled()) {
            getLogger().info("WorldGuard を検知しました。保護領域の判定を有効化します。");
        }

        this.guardianMobListener = new GuardianMobListener(this, itemFactory, worldGuardHook);
        this.weaponMenuListener = new WeaponMenuListener(this);
        getServer().getPluginManager().registerEvents(guardianMobListener, this);
        getServer().getPluginManager().registerEvents(weaponMenuListener, this);
        getServer().getPluginManager().registerEvents(new WeaponAbilityListener(this, itemFactory, worldGuardHook), this);
        getServer().getPluginManager().registerEvents(new OlympianWeaponListener(this, itemFactory, worldGuardHook), this);

        if (getCommand("mythicmenu") != null) {
            getCommand("mythicmenu").setTabCompleter(this);
        }
        if (getCommand("mythicgive") != null) {
            getCommand("mythicgive").setTabCompleter(this);
        }
        if (getCommand("mythicreload") != null) {
            getCommand("mythicreload").setTabCompleter(this);
        }
    }

    @Override
    public void onDisable() {
        if (guardianMobListener != null) {
            guardianMobListener.removeAllGuardians();
        }
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (command.getName().equalsIgnoreCase("mythicreload")) {
            reloadConfig();
            reloadMessages();
            String msg = getMessage("reloaded");
            sender.sendMessage(ItemFactory.colorize(msg));
            return true;
        }

        if (command.getName().equalsIgnoreCase("mythicmenu")) {
            if (sender instanceof Player player) {
                weaponMenuListener.open(player);
            } else {
                sender.sendMessage(ItemFactory.colorize(getMessage("player-only")));
            }
            return true;
        }

        if (!(sender instanceof Player player)) return true;
        if (args.length == 0) {
            player.sendMessage(ItemFactory.colorize(getMessage("give-usage")
                    .replace("%weapons%", String.join("|", WEAPON_ARGS))));
            return true;
        }

        ItemStack weapon = createWeapon(args[0].toLowerCase());
        if (weapon == null) {
            player.sendMessage(ItemFactory.colorize(getMessage("unknown-item")));
        } else {
            player.getInventory().addItem(weapon);
        }
        return true;
    }

    public List<String> getWeaponArgs() {
        return WEAPON_ARGS;
    }

    public String getMessage(String key) {
        String message = messageConfig.getString("languages." + language + "." + key);
        if (message == null) {
            getLogger().warning("Missing message key '" + key + "' for language '" + language + "'.");
            message = messageConfig.getString("languages.en." + key, key);
        }
        return message;
    }

    private void reloadMessages() {
        File file = new File(getDataFolder(), "messages.yml");
        if (!file.exists()) {
            saveResource("messages.yml", false);
        }
        messageConfig = YamlConfiguration.loadConfiguration(file);
        language = messageConfig.getString("language", "en").toLowerCase(Locale.ROOT);
        if (!messageConfig.isConfigurationSection("languages." + language)) {
            getLogger().warning("Unsupported language '" + language + "' in messages.yml; using English.");
            language = "en";
        }
    }

    public @Nullable ItemStack createWeapon(String argument) {
        return switch (argument.toLowerCase()) {
            case "pickaxe" -> itemFactory.create3x3Pickaxe();
            case "axe" -> itemFactory.createZeusAxe();
            case "cleaver" -> itemFactory.createAresCleaver();
            case "bow" -> itemFactory.createApolloBow();
            case "shield" -> itemFactory.createMedusaShield();
            case "elytra" -> itemFactory.createDragonElytra();
            case "hera" -> itemFactory.createOlympianWeapon(Material.GOLDEN_SWORD, "hera_scepter", "hera");
            case "poseidon" -> itemFactory.createOlympianWeapon(Material.TRIDENT, "poseidon_trident", "poseidon");
            case "demeter" -> itemFactory.createOlympianWeapon(Material.DIAMOND_HOE, "demeter_scythe", "demeter");
            case "athena" -> itemFactory.createOlympianWeapon(Material.NETHERITE_SWORD, "athena_spear", "athena");
            case "artemis" -> itemFactory.createOlympianWeapon(Material.BOW, "artemis_bow", "artemis");
            case "hephaestus" -> itemFactory.createOlympianWeapon(Material.MACE, "hephaestus_hammer", "hephaestus");
            case "aphrodite" -> itemFactory.createOlympianWeapon(Material.GOLDEN_SWORD, "aphrodite_blade", "aphrodite");
            case "hermes" -> itemFactory.createOlympianWeapon(Material.IRON_SWORD, "hermes_sword", "hermes");
            case "dionysus" -> itemFactory.createOlympianWeapon(Material.NETHERITE_AXE, "dionysus_thyrsus", "dionysus");
            default -> null;
        };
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
