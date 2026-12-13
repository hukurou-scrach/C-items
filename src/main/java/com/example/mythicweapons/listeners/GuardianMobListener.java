package com.example.mythicweapons.listeners;

import com.example.mythicweapons.MythicWeaponsPlugin;
import com.example.mythicweapons.hooks.WorldGuardHook;
import com.example.mythicweapons.items.ItemFactory;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.projectiles.ProjectileSource;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class GuardianMobListener implements Listener {
    private static final int GUARDIAN_COUNT = 20;
    private static final double DEFAULT_SUMMON_COOLDOWN_SECONDS = 60.0;
    private static final List<EntityType> GUARDIAN_TYPES = List.of(
            EntityType.ZOMBIE,
            EntityType.SKELETON,
            EntityType.CREEPER,
            EntityType.WITHER_SKELETON
    );

    private final MythicWeaponsPlugin plugin;
    private final ItemFactory itemFactory;
    private final WorldGuardHook worldGuard;
    private final NamespacedKey ownerKey;
    private final NamespacedKey targetKey;
    private final Map<UUID, Set<UUID>> guardiansByOwner = new HashMap<>();
    private final Map<UUID, Long> summonCooldowns = new HashMap<>();

    public GuardianMobListener(MythicWeaponsPlugin plugin, ItemFactory itemFactory, WorldGuardHook worldGuard) {
        this.plugin = plugin;
        this.itemFactory = itemFactory;
        this.worldGuard = worldGuard;
        this.ownerKey = new NamespacedKey(plugin, "guardian_owner");
        this.targetKey = new NamespacedKey(plugin, "guardian_target");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSummon(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || !event.getPlayer().isSneaking()) return;
        if (event.getAction() != Action.RIGHT_CLICK_AIR && event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK
                && event.useItemInHand() == Event.Result.DENY) return;

        Player owner = event.getPlayer();
        String argument = getWeaponArgument(owner.getInventory().getItemInMainHand());
        if (argument == null) return;

        event.setCancelled(true);
        if (!checkSummonCooldown(owner)) return;

        removeOwnerGuardians(owner.getUniqueId());

        Location center = owner.getLocation().clone();
        Vector direction = center.getDirection().setY(0);
        if (direction.lengthSquared() == 0) direction.setX(1);
        center.add(direction.normalize().multiply(1.5));

        for (int i = 0; i < GUARDIAN_COUNT; i++) {
            double angle = 2 * Math.PI * i / GUARDIAN_COUNT;
            Location spawnLocation = center.clone().add(Math.cos(angle) * 2.5, 0, Math.sin(angle) * 2.5);
            Entity entity = owner.getWorld().spawnEntity(
                    spawnLocation, GUARDIAN_TYPES.get(i % GUARDIAN_TYPES.size()));
            if (!(entity instanceof Mob guardian)) {
                entity.remove();
                removeOwnerGuardians(owner.getUniqueId());
                owner.sendMessage(ItemFactory.colorize(plugin.getMessage("guardian-failed")));
                return;
            }

            PersistentDataContainer data = guardian.getPersistentDataContainer();
            data.set(ownerKey, PersistentDataType.STRING, owner.getUniqueId().toString());
            guardian.setRemoveWhenFarAway(false);
            guardiansByOwner.computeIfAbsent(owner.getUniqueId(), ignored -> new HashSet<>()).add(guardian.getUniqueId());
            Bukkit.getScheduler().runTaskLater(plugin,
                    () -> removeGuardian(owner.getUniqueId(), guardian.getUniqueId()), 20L * 30L);
        }

        owner.sendMessage(ItemFactory.colorize(
                plugin.getMessage("guardian-summoned").replace("%count%", String.valueOf(GUARDIAN_COUNT))));
    }

    private boolean checkSummonCooldown(Player owner) {
        double cooldownSeconds = plugin.getConfig().getDouble(
                "cooldowns.guardian-summon", DEFAULT_SUMMON_COOLDOWN_SECONDS);
        if (cooldownSeconds <= 0) return true;

        long now = System.currentTimeMillis();
        long expires = summonCooldowns.getOrDefault(owner.getUniqueId(), 0L);
        if (now < expires) {
            String message = plugin.getMessage("cooldown")
                    .replace("%time%", String.format(Locale.US, "%.1f", (expires - now) / 1000.0));
            owner.sendActionBar(ItemFactory.colorize(message));
            return false;
        }

        summonCooldowns.put(owner.getUniqueId(), now + (long) (cooldownSeconds * 1000));
        return true;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOwnerDamaged(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player owner)) return;
        LivingEntity attacker = getLivingAttacker(event.getDamager());
        if (attacker == null || attacker.equals(owner) || getOwner(attacker) != null) return;
        if (attacker instanceof Player && !worldGuard.canPvp(owner, attacker.getLocation())) return;

        Set<UUID> guardianIds = guardiansByOwner.get(owner.getUniqueId());
        if (guardianIds == null) return;
        for (UUID guardianId : Set.copyOf(guardianIds)) {
            Entity entity = Bukkit.getEntity(guardianId);
            if (!(entity instanceof Mob guardian) || !entity.isValid()) continue;
            if (!guardian.getWorld().equals(owner.getWorld())) continue;
            guardian.getPersistentDataContainer().set(targetKey, PersistentDataType.STRING, attacker.getUniqueId().toString());
            guardian.setTarget(attacker);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onGuardianTarget(EntityTargetLivingEntityEvent event) {
        UUID ownerId = getOwner(event.getEntity());
        if (ownerId == null) return;

        UUID targetId = readUuid(event.getEntity().getPersistentDataContainer(), targetKey);
        LivingEntity target = event.getTarget();
        if (target == null || target.getUniqueId().equals(ownerId)
                || targetId == null || !target.getUniqueId().equals(targetId)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onGuardianAttack(EntityDamageByEntityEvent event) {
        UUID ownerId = getOwner(event.getDamager());
        if (ownerId == null) {
            if (event.getDamager() instanceof Projectile projectile
                    && projectile.getShooter() instanceof Entity shooter) {
                ownerId = getOwner(shooter);
            }
        }
        if (ownerId != null && event.getEntity().getUniqueId().equals(ownerId)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onGuardianCreeperExplode(EntityExplodeEvent event) {
        if (!(event.getEntity() instanceof Creeper creeper) || getOwner(creeper) == null) return;
        event.setCancelled(true);

        UUID targetId = readUuid(creeper.getPersistentDataContainer(), targetKey);
        Entity target = targetId == null ? null : Bukkit.getEntity(targetId);
        if (target instanceof LivingEntity living && living.isValid()
                && living.getWorld().equals(creeper.getWorld())
                && living.getLocation().distanceSquared(creeper.getLocation()) <= 16.0
                && !living.getUniqueId().equals(getOwner(creeper))) {
            living.damage(10.0, creeper);
        }
        creeper.remove();
    }

    @EventHandler
    public void onOwnerQuit(PlayerQuitEvent event) {
        UUID ownerId = event.getPlayer().getUniqueId();
        removeOwnerGuardians(ownerId);
        summonCooldowns.remove(ownerId);
    }

    public void removeAllGuardians() {
        for (UUID ownerId : Set.copyOf(guardiansByOwner.keySet())) {
            removeOwnerGuardians(ownerId);
        }
    }

    public static boolean supportsGuardianSummon(String weaponId) {
        return weaponId != null && getWeaponArgument(weaponId) != null;
    }

    private String getWeaponArgument(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        String weaponId = item.getItemMeta().getPersistentDataContainer()
                .get(itemFactory.weaponKey, PersistentDataType.STRING);
        if (weaponId == null) return null;
        return getWeaponArgument(weaponId);
    }

    private static String getWeaponArgument(String weaponId) {
        return switch (weaponId) {
            case "zeus_axe" -> "axe";
            case "ares_cleaver" -> "cleaver";
            case "apollo_bow" -> "bow";
            case "medusa_shield" -> "shield";
            case "dragon_elytra" -> "elytra";
            case "hera_scepter" -> "hera";
            case "poseidon_trident" -> "poseidon";
            case "demeter_scythe" -> "demeter";
            case "athena_spear" -> "athena";
            case "artemis_bow" -> "artemis";
            case "hephaestus_hammer" -> "hephaestus";
            case "aphrodite_blade" -> "aphrodite";
            case "hermes_sword" -> "hermes";
            case "dionysus_thyrsus" -> "dionysus";
            default -> null;
        };
    }

    private LivingEntity getLivingAttacker(Entity damager) {
        if (damager instanceof LivingEntity living) return living;
        if (damager instanceof Projectile projectile) {
            ProjectileSource shooter = projectile.getShooter();
            if (shooter instanceof LivingEntity living) return living;
        }
        return null;
    }

    private UUID getOwner(Entity entity) {
        return readUuid(entity.getPersistentDataContainer(), ownerKey);
    }

    private UUID readUuid(PersistentDataContainer data, NamespacedKey key) {
        String value = data.get(key, PersistentDataType.STRING);
        if (value == null) return null;
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private void removeOwnerGuardians(UUID ownerId) {
        Set<UUID> guardianIds = guardiansByOwner.remove(ownerId);
        if (guardianIds == null) return;
        for (UUID guardianId : guardianIds) {
            Entity entity = Bukkit.getEntity(guardianId);
            if (entity != null) entity.remove();
        }
    }

    private void removeGuardian(UUID ownerId, UUID guardianId) {
        Set<UUID> guardianIds = guardiansByOwner.get(ownerId);
        if (guardianIds == null || !guardianIds.remove(guardianId)) return;
        Entity entity = Bukkit.getEntity(guardianId);
        if (entity != null) entity.remove();
        if (guardianIds.isEmpty()) guardiansByOwner.remove(ownerId);
    }
}
