package com.example.mythicweapons.hooks;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.protection.flags.Flags;
import com.sk89q.worldguard.protection.regions.RegionContainer;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

public class WorldGuardHook {

    private final boolean enabled;

    public WorldGuardHook() {
        this.enabled = Bukkit.getPluginManager().getPlugin("WorldGuard") != null;
    }

    public boolean isEnabled() {
        return enabled;
    }

    private RegionQuery getQuery() {
        if (!enabled) return null;
        RegionContainer container = WorldGuard.getInstance().getPlatform().getRegionContainer();
        return container.createQuery();
    }

    private LocalPlayer adaptPlayer(Player player) {
        return WorldGuardPlugin.inst().wrapPlayer(player);
    }

    public boolean canBuild(Player player, Location location) {
        if (!enabled || location == null || location.getWorld() == null) return true;
        RegionQuery query = getQuery();
        if (query == null) return true;
        return query.testState(BukkitAdapter.adapt(location), adaptPlayer(player), Flags.BUILD);
    }

    public boolean canPvp(Player attacker, Location targetLocation) {
        if (!enabled || targetLocation == null || targetLocation.getWorld() == null) return true;
        RegionQuery query = getQuery();
        if (query == null) return true;
        return query.testState(BukkitAdapter.adapt(targetLocation), adaptPlayer(attacker), Flags.PVP);
    }
}
