package com.example.mythicweapons.listeners;

import com.example.mythicweapons.MythicWeaponsPlugin;
import com.example.mythicweapons.hooks.WorldGuardHook;
import com.example.mythicweapons.items.ItemFactory;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.*;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class WeaponAbilityListener implements Listener {

    private final MythicWeaponsPlugin plugin;
    private final ItemFactory factory;
    private final WorldGuardHook worldGuard;
    private final Set<UUID> explosiveArrows = new HashSet<>();
    private final Set<UUID> reflectingPlayers = new HashSet<>();
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Integer> dragonElytraHits = new HashMap<>();
    private final Set<UUID> dragonElytraLowHealthTriggered = new HashSet<>();
    private boolean breakingArea = false;

    public WeaponAbilityListener(MythicWeaponsPlugin plugin, ItemFactory factory, WorldGuardHook worldGuard) {
        this.plugin = plugin;
        this.factory = factory;
        this.worldGuard = worldGuard;
    }

    private String getId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(factory.weaponKey, PersistentDataType.STRING);
    }

    private boolean isWearingDragonElytra(Player player) {
        return "dragon_elytra".equals(getId(player.getInventory().getChestplate()));
    }

    private boolean checkCooldown(Player player, String abilityKey) {
        double defaultCooldown = "dragon-elytra-summon".equals(abilityKey) ? 90.0 : 0.0;
        double cdSeconds = plugin.getConfig().getDouble("cooldowns." + abilityKey, defaultCooldown);
        if (cdSeconds <= 0) return true;

        String mapKey = player.getUniqueId() + ":" + abilityKey;
        long now = System.currentTimeMillis();
        Long expire = cooldowns.get(mapKey);

        if (expire != null && now < expire) {
            double remaining = (expire - now) / 1000.0;
            String msg = plugin.getMessage("cooldown")
                    .replace("%time%", String.format(Locale.US, "%.1f", remaining));
            player.sendActionBar(ItemFactory.colorize(msg));
            return false;
        }

        cooldowns.put(mapKey, now + (long) (cdSeconds * 1000));
        return true;
    }

    private boolean canAffectLiving(Player attacker, LivingEntity target) {
        if (target.equals(attacker)) return false;
        if (target instanceof Player targetPlayer) {
            return worldGuard.canPvp(attacker, targetPlayer.getLocation());
        }
        return true;
    }

    // 1. 3X3 PICKAXE（掘った面に対して平面範囲採掘）
    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (breakingArea) return;
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (!"3x3_pickaxe".equals(getId(tool))) return;
        if (!checkCooldown(player, "pickaxe")) return;

        int radius = Math.max(1, plugin.getConfig().getInt("abilities.pickaxe.radius", 1));
        RayTraceResult ray = player.rayTraceBlocks(6.0);
        BlockFace face = (ray != null && ray.getHitBlockFace() != null) ? ray.getHitBlockFace() : BlockFace.UP;

        breakingArea = true;
        Block center = event.getBlock();

        try {
            for (int a = -radius; a <= radius; a++) {
                for (int b = -radius; b <= radius; b++) {
                    if (a == 0 && b == 0) continue;
                    Block target = switch (face) {
                        case UP, DOWN -> center.getRelative(a, 0, b);
                        case NORTH, SOUTH -> center.getRelative(a, b, 0);
                        case EAST, WEST -> center.getRelative(0, b, a);
                        default -> center.getRelative(a, 0, b);
                    };
                    if (!target.isEmpty() && target.getType().getHardness() >= 0 && worldGuard.canBuild(player, target.getLocation())) {
                        target.breakNaturally(tool);
                    }
                }
            }
        } finally {
            breakingArea = false;
        }
    }

    // 2 & 3 & 5. 右クリック / スニーク＋右クリック能力
    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        if (action == Action.RIGHT_CLICK_BLOCK && event.useItemInHand() == Event.Result.DENY) return;

        Player player = event.getPlayer();
        String mainId = getId(player.getInventory().getItemInMainHand());
        if (player.isSneaking() && GuardianMobListener.supportsGuardianSummon(mainId)) return;

        if ("3x3_pickaxe".equals(mainId)) {
            if (player.isSneaking()) {
                if (!checkCooldown(player, "pickaxe-vision")) return;
                int duration = plugin.getConfig().getInt("abilities.pickaxe.vision-seconds", 10) * 20;
                player.addPotionEffect(new PotionEffect(PotionEffectType.NIGHT_VISION, duration, 0));
                return;
            }
            if (!checkCooldown(player, "pickaxe-focus")) return;
            int duration = plugin.getConfig().getInt("abilities.pickaxe.focus-seconds", 6) * 20;
            player.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, duration, 1));
            return;
        }

        if (isWearingDragonElytra(player) && (mainId == null || "dragon_elytra".equals(mainId))) {
            if (player.isSneaking()) {
                if (!checkCooldown(player, "dragon-elytra-breath")) return;
                double radius = plugin.getConfig().getDouble("abilities.dragon-elytra.breath-radius", 5.0);
                double damage = plugin.getConfig().getDouble("abilities.dragon-elytra.breath-damage", 5.0);
                for (Entity entity : player.getWorld().getNearbyEntities(player.getLocation(), radius, radius, radius)) {
                    if (entity instanceof LivingEntity target && canAffectLiving(player, target)) {
                        target.damage(damage, player);
                        target.setFireTicks(Math.max(target.getFireTicks(), 100));
                    }
                }
                player.getWorld().spawnParticle(Particle.DRAGON_BREATH, player.getLocation().add(0, 1, 0), 60, 1.5, 0.8, 1.5, 0.05);
                player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_SHOOT, 1.0f, 1.0f);
                return;
            }
            if (!checkCooldown(player, "dragon-elytra-surge")) return;
            Vector surge = player.getLocation().getDirection().normalize()
                    .multiply(plugin.getConfig().getDouble("abilities.dragon-elytra.surge-power", 1.8));
            surge.setY(Math.max(0.35, surge.getY()));
            player.setVelocity(surge);
            player.getWorld().spawnParticle(Particle.CLOUD, player.getLocation(), 30, 0.5, 0.5, 0.5, 0.05);
            return;
        }

        // ZEUS'S AXE
        if ("zeus_axe".equals(mainId)) {
            if (player.isSneaking()) {
                if (!checkCooldown(player, "zeus-hurricane")) return;
                double dist = plugin.getConfig().getDouble("abilities.zeus.hurricane-distance", 4.0);
                double rad = plugin.getConfig().getDouble("abilities.zeus.hurricane-radius", 4.0);
                int levTicks = (int) (plugin.getConfig().getDouble("abilities.zeus.levitation-seconds", 3.0) * 20);
                int levAmp = Math.max(0, plugin.getConfig().getInt("abilities.zeus.levitation-amplifier", 1) - 1);

                Location loc = player.getLocation().add(player.getLocation().getDirection().multiply(dist));
                player.getWorld().spawnParticle(Particle.CLOUD, loc, 80, 2.5, 2.5, 2.5, 0.05);
                for (Entity entity : player.getWorld().getNearbyEntities(loc, rad, rad, rad)) {
                    if (entity instanceof LivingEntity living && canAffectLiving(player, living)) {
                        living.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, levTicks, levAmp));
                    }
                }
            } else {
                if (!checkCooldown(player, "zeus-lightning")) return;
                int maxDist = (int) Math.max(1, plugin.getConfig().getDouble("abilities.zeus.lightning-range", 30.0));
                Block target = player.getTargetBlockExact(maxDist);
                Location strikeLoc = (target != null)
                        ? target.getLocation()
                        : player.getLocation().add(player.getLocation().getDirection().multiply(Math.min(10, maxDist)));
                if (worldGuard.canPvp(player, strikeLoc)) {
                    player.getWorld().strikeLightning(strikeLoc);
                }
            }
        }

        // ARES'S CLEAVER
        if ("ares_cleaver".equals(mainId)) {
            if (player.isSneaking()) {
                if (!checkCooldown(player, "ares-aura")) return;
                double durationSec = plugin.getConfig().getDouble("abilities.ares.aura-duration-seconds", 5.0);
                double radius = plugin.getConfig().getDouble("abilities.ares.aura-radius", 3.5);
                double dmgPerSec = plugin.getConfig().getDouble("abilities.ares.aura-damage-per-second", 2.0);
                int totalSeconds = Math.max(1, (int) Math.round(durationSec));

                Location origin = player.getLocation().clone();
                World world = origin.getWorld();
                if (world == null) return;

                new BukkitRunnable() {
                    int elapsed = 0;

                    @Override
                    public void run() {
                        if (elapsed >= totalSeconds || !player.isOnline()) {
                            cancel();
                            return;
                        }

                        Location particleLoc = origin.clone().add(0, 1.0, 0);
                        world.spawnParticle(Particle.DRAGON_BREATH, particleLoc, 50, 1.5, 0.5, 1.5, 0.01, 1.0f);

                        for (Entity entity : world.getNearbyEntities(origin, radius, 2.5, radius)) {
                            if (entity instanceof LivingEntity living && !entity.equals(player)) {
                                if (living instanceof Player targetPlayer && !worldGuard.canPvp(player, targetPlayer.getLocation())) {
                                    continue;
                                }
                                living.damage(dmgPerSec, player);
                            }
                        }
                        elapsed++;
                    }
                }.runTaskTimer(plugin, 0L, 20L);
            } else {
                if (!checkCooldown(player, "ares-dash")) return;
                double dashPower = plugin.getConfig().getDouble("abilities.ares.dash-power", 3.2);
                double dashUpward = plugin.getConfig().getDouble("abilities.ares.dash-upward", 0.35);

                Vector dir = player.getLocation().getDirection().setY(0);
                if (dir.lengthSquared() > 0) {
                    dir.normalize().multiply(dashPower);
                }
                dir.setY(dashUpward);
                player.setVelocity(dir);
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 1.0f, 1.4f);
                player.getWorld().spawnParticle(Particle.FLAME, player.getLocation().add(0, 1, 0), 25, 0.4, 0.4, 0.4, 0.08);
            }
        }

        // MEDUSA'S SHIELD（オフハンド必須）
        String offId = getId(player.getInventory().getItemInOffHand());
        if ("medusa_shield".equals(offId)) {
            if (player.isSneaking()) {
                if (!checkCooldown(player, "medusa-shield")) return;
                long reflectTicks = (long) (plugin.getConfig().getDouble("abilities.medusa.reflect-duration-seconds", 2.0) * 20);
                UUID uuid = player.getUniqueId();
                reflectingPlayers.add(uuid);
                player.getWorld().spawnParticle(Particle.PORTAL, player.getLocation().add(0, 1, 0), 25, 0.6, 0.8, 0.6, 0.1);
                Bukkit.getScheduler().runTaskLater(plugin, () -> reflectingPlayers.remove(uuid), Math.max(1L, reflectTicks));
            } else {
                if (!checkCooldown(player, "medusa-gaze")) return;
                double radius = plugin.getConfig().getDouble("abilities.medusa.gaze-radius", 5.0);
                int duration = plugin.getConfig().getInt("abilities.medusa.gaze-seconds", 4) * 20;
                for (Entity entity : player.getWorld().getNearbyEntities(player.getLocation(), radius, radius, radius)) {
                    if (entity instanceof LivingEntity target && canAffectLiving(player, target)) {
                        target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, duration, 10));
                        target.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, duration, 1));
                    }
                }
                player.getWorld().spawnParticle(Particle.CRIT, player.getLocation().add(0, 1, 0), 35, 0.8, 0.8, 0.8, 0.05);
                player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.0f, 0.7f);
            }
        }
    }

    // 4. APOLLO'S BOW（爆発する矢＆スニーク時複数同時発射）
    @EventHandler
    public void onBowShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!"apollo_bow".equals(getId(event.getBow()))) return;

        if (player.isSneaking()) {
            if (!checkCooldown(player, "apollo-sneak-bow")) {
                event.setCancelled(true);
                return;
            }
        } else {
            if (!checkCooldown(player, "apollo-bow")) {
                event.setCancelled(true);
                return;
            }
        }

        if (event.getProjectile() instanceof Arrow arrow) {
            explosiveArrows.add(arrow.getUniqueId());
        }

        if (player.isSneaking()) {
            int extraCount = Math.max(0, plugin.getConfig().getInt("abilities.apollo.sneak-extra-arrows", 15));
            double yawStep = plugin.getConfig().getDouble("abilities.apollo.sneak-spread-yaw", 4.0);
            double pitchStep = plugin.getConfig().getDouble("abilities.apollo.sneak-spread-pitch", 2.5);

            Vector baseDir = event.getProjectile().getVelocity();
            double speed = baseDir.length();
            Vector rightAxis = player.getEyeLocation().getDirection().clone().crossProduct(new Vector(0, 1, 0));
            if (rightAxis.lengthSquared() < 1e-6) {
                rightAxis = new Vector(1, 0, 0);
            } else {
                rightAxis.normalize();
            }

            for (int i = 0; i < extraCount; i++) {
                double yawOffset = Math.toRadians((i - (extraCount - 1) / 2.0) * yawStep);
                double pitchOffset = Math.toRadians(((i % 3) - 1) * pitchStep);
                Vector spread = baseDir.clone().normalize()
                        .rotateAroundY(yawOffset)
                        .rotateAroundAxis(rightAxis, pitchOffset)
                        .multiply(speed);
                Arrow extra = player.launchProjectile(Arrow.class, spread);
                extra.setDamage(event.getProjectile() instanceof Arrow a ? a.getDamage() : 4.0);
                explosiveArrows.add(extra.getUniqueId());
            }
        }
    }

    @EventHandler
    public void onArrowHit(ProjectileHitEvent event) {
        if (!explosiveArrows.remove(event.getEntity().getUniqueId())) return;

        float power = (float) plugin.getConfig().getDouble("abilities.apollo.explosion-power", 2.5);
        boolean configBreakBlocks = plugin.getConfig().getBoolean("abilities.apollo.break-blocks", false);
        boolean damageShooter = plugin.getConfig().getBoolean("abilities.apollo.damage-shooter", false);
        Location loc = event.getEntity().getLocation();
        boolean allowBreak = configBreakBlocks
                && (!(event.getEntity().getShooter() instanceof Player shooter) || worldGuard.canBuild(shooter, loc));
        Entity shooter = event.getEntity().getShooter() instanceof Entity entity ? entity : null;
        boolean protectShooter = !damageShooter && shooter instanceof Player;
        if (protectShooter) protectedApolloShooters.add(shooter.getUniqueId());
        try {
            // Minecraft excludes the explosion source from its own blast damage. Use no source
            // when self-damage is enabled so the shooter is treated like any nearby entity.
            Entity explosionSource = damageShooter ? null : shooter;
            loc.getWorld().createExplosion(loc, power, false, allowBreak, explosionSource);
        } finally {
            if (protectShooter) protectedApolloShooters.remove(shooter.getUniqueId());
        }
        event.getEntity().remove();
    }

    private final Set<UUID> protectedApolloShooters = new HashSet<>();

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDragonElytraImmunity(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player player) || !isWearingDragonElytra(player)) return;

        boolean immuneToEndermen = plugin.getConfig().getBoolean("abilities.dragon-elytra.enderman-immunity", true);
        boolean immuneToCrystals = plugin.getConfig().getBoolean("abilities.dragon-elytra.end-crystal-immunity", true);
        if ((immuneToEndermen && event.getDamager() instanceof Enderman)
                || (immuneToCrystals && event.getDamager() instanceof EnderCrystal)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onApolloShooterExplosionDamage(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.ENTITY_EXPLOSION
                && event.getCause() != EntityDamageEvent.DamageCause.BLOCK_EXPLOSION) return;
        if (protectedApolloShooters.contains(event.getEntity().getUniqueId())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDragonElytraHit(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !isWearingDragonElytra(player)) return;
        double damage = event.getFinalDamage();
        if (damage <= 0) return;

        UUID uuid = player.getUniqueId();
        int hits = dragonElytraHits.getOrDefault(uuid, 0) + 1;
        int hitsPerKnockback = Math.max(1, plugin.getConfig().getInt("abilities.dragon-elytra.knockback-every-hits", 5));
        if (hits >= hitsPerKnockback) {
            dragonElytraHits.put(uuid, 0);
            knockBackNearbyEnemies(player);
        } else {
            dragonElytraHits.put(uuid, hits);
        }

        Attribute maxHealthAttribute = Attribute.MAX_HEALTH;
        double maxHealth = player.getAttribute(maxHealthAttribute) == null
                ? 20.0
                : player.getAttribute(maxHealthAttribute).getValue();
        double threshold = maxHealth * Math.max(0.0, Math.min(1.0,
                plugin.getConfig().getDouble("abilities.dragon-elytra.health-threshold", 0.5)));
        double healthBeforeDamage = player.getHealth();
        if (healthBeforeDamage > threshold) {
            dragonElytraLowHealthTriggered.remove(uuid);
        }
        double healthAfterDamage = Math.max(0.0, healthBeforeDamage - damage);
        if (healthAfterDamage <= threshold && !dragonElytraLowHealthTriggered.contains(uuid)) {
            // Trigger once per drop below the threshold; healing above it re-arms the ability.
            dragonElytraLowHealthTriggered.add(uuid);
            if (checkCooldown(player, "dragon-elytra-summon")) {
                summonEndermen(player);
            }
        }
    }

    private void knockBackNearbyEnemies(Player wearer) {
        double radius = Math.max(0.0, plugin.getConfig().getDouble("abilities.dragon-elytra.knockback-radius", 5.0));
        double strength = plugin.getConfig().getDouble("abilities.dragon-elytra.knockback-strength", 1.5);
        double upward = plugin.getConfig().getDouble("abilities.dragon-elytra.knockback-upward", 0.5);
        for (Entity entity : wearer.getWorld().getNearbyEntities(wearer.getLocation(), radius, radius, radius)) {
            if (!(entity instanceof LivingEntity target) || !canAffectLiving(wearer, target)) continue;
            Vector direction = target.getLocation().toVector().subtract(wearer.getLocation().toVector());
            if (direction.lengthSquared() < 1.0e-6) {
                direction = wearer.getLocation().getDirection().multiply(-1);
            }
            direction.normalize().multiply(strength).setY(upward);
            target.setVelocity(direction);
        }
        wearer.getWorld().spawnParticle(Particle.DRAGON_BREATH, wearer.getLocation().add(0, 1, 0), 35, 1.0, 0.6, 1.0, 0.03);
        wearer.getWorld().playSound(wearer.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 0.8f, 1.6f);
    }

    private void summonEndermen(Player wearer) {
        int count = Math.max(1, plugin.getConfig().getInt("abilities.dragon-elytra.summon-count", 5));
        int radius = Math.max(1, plugin.getConfig().getInt("abilities.dragon-elytra.summon-radius", 6));
        World world = wearer.getWorld();
        Location center = wearer.getLocation();
        for (int i = 0; i < count; i++) {
            double angle = ThreadLocalRandom.current().nextDouble(0, Math.PI * 2);
            int x = center.getBlockX() + (int) Math.round(Math.cos(angle) * radius);
            int z = center.getBlockZ() + (int) Math.round(Math.sin(angle) * radius);
            Location spawnLocation = world.getHighestBlockAt(x, z).getLocation().add(0.5, 1.0, 0.5);
            world.spawnEntity(spawnLocation, EntityType.ENDERMAN);
        }
        world.spawnParticle(Particle.PORTAL, center.clone().add(0, 1, 0), 80, 1.5, 1.0, 1.5, 0.1);
        world.playSound(center, Sound.ENTITY_ENDERMAN_SCREAM, 1.0f, 0.8f);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDragonElytraHealing(EntityRegainHealthEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        Attribute maxHealthAttribute = Attribute.MAX_HEALTH;
        double maxHealth = player.getAttribute(maxHealthAttribute) == null
                ? 20.0
                : player.getAttribute(maxHealthAttribute).getValue();
        double threshold = maxHealth * Math.max(0.0, Math.min(1.0,
                plugin.getConfig().getDouble("abilities.dragon-elytra.health-threshold", 0.5)));
        if (player.getHealth() + event.getAmount() > threshold) {
            dragonElytraLowHealthTriggered.remove(player.getUniqueId());
        }
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        dragonElytraHits.remove(uuid);
        dragonElytraLowHealthTriggered.remove(uuid);
        reflectingPlayers.remove(uuid);
        cooldowns.keySet().removeIf(key -> key.startsWith(uuid + ":"));
    }

    // MEDUSA'S SHIELD ダメージ反射
    @EventHandler
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        if (!reflectingPlayers.contains(victim.getUniqueId())) return;

        double ratio = plugin.getConfig().getDouble("abilities.medusa.reflect-ratio", 0.5);
        double reflected = event.getDamage() * ratio;
        if (event.getDamager() instanceof LivingEntity attacker && canAffectLiving(victim, attacker)) {
            attacker.damage(reflected, victim);
        }
    }
}
