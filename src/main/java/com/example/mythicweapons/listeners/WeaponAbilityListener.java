package com.example.mythicweapons.listeners;

import com.example.mythicweapons.hooks.WorldGuardHook;
import com.example.mythicweapons.items.ItemFactory;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;

import java.util.*;

public class WeaponAbilityListener implements Listener {

    private final Plugin plugin;
    private final ItemFactory factory;
    private final WorldGuardHook worldGuard;
    private final Set<UUID> explosiveArrows = new HashSet<>();
    private final Set<UUID> reflectingPlayers = new HashSet<>();
    private final Map<String, Long> cooldowns = new HashMap<>();
    private boolean breakingArea = false;

    public WeaponAbilityListener(Plugin plugin, ItemFactory factory, WorldGuardHook worldGuard) {
        this.plugin = plugin;
        this.factory = factory;
        this.worldGuard = worldGuard;
    }

    private String getId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(factory.weaponKey, PersistentDataType.STRING);
    }

    private boolean checkCooldown(Player player, String abilityKey) {
        double cdSeconds = plugin.getConfig().getDouble("cooldowns." + abilityKey, 0.0);
        if (cdSeconds <= 0) return true;

        String mapKey = player.getUniqueId() + ":" + abilityKey;
        long now = System.currentTimeMillis();
        Long expire = cooldowns.get(mapKey);

        if (expire != null && now < expire) {
            double remaining = (expire - now) / 1000.0;
            String msg = plugin.getConfig().getString("messages.cooldown", "&cCooldown: %time%s")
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
        breakingArea = false;
    }

    // 2 & 3 & 5. 右クリック / スニーク＋右クリック能力
    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        String mainId = getId(player.getInventory().getItemInMainHand());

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

                AreaEffectCloud cloud = (AreaEffectCloud) world.spawnEntity(origin, EntityType.AREA_EFFECT_CLOUD);
                cloud.setParticle(Particle.DRAGON_BREATH);
                cloud.setColor(Color.fromRGB(200, 30, 255));
                cloud.setRadius((float) radius);
                cloud.setRadiusOnUse(0f);
                cloud.setRadiusPerTick(0f);
                cloud.setDuration(totalSeconds * 20);
                cloud.setWaitTime(0);
                cloud.setSource(player);

                new BukkitRunnable() {
                    int elapsed = 0;

                    @Override
                    public void run() {
                        if (elapsed >= totalSeconds || !cloud.isValid()) {
                            if (cloud.isValid()) {
                                cloud.remove();
                            }
                            cancel();
                            return;
                        }

                        Location center = cloud.getLocation();
                        world.spawnParticle(Particle.DRAGON_BREATH, center.clone().add(0, 0.5, 0), 35, radius * 0.5, 0.4, radius * 0.5, 0.02);

                        for (Entity entity : world.getNearbyEntities(center, radius, 2.5, radius)) {
                            if (entity instanceof LivingEntity living && !entity.equals(player)) {
                                if (living instanceof Player targetPlayer && !worldGuard.canPvp(player, targetPlayer.getLocation())) {
                                    continue;
                                }
                                living.setNoDamageTicks(0);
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

        // MEDUSA'S SHILD（オフハンド必須＋スニーク＋右クリックでダメージ反射）
        String offId = getId(player.getInventory().getItemInOffHand());
        if ("medusa_shield".equals(offId) && player.isSneaking()) {
            if (!checkCooldown(player, "medusa-shield")) return;
            long reflectTicks = (long) (plugin.getConfig().getDouble("abilities.medusa.reflect-duration-seconds", 2.0) * 20);
            UUID uuid = player.getUniqueId();
            reflectingPlayers.add(uuid);
            player.getWorld().spawnParticle(Particle.PORTAL, player.getLocation().add(0, 1, 0), 25, 0.6, 0.8, 0.6, 0.1);
            Bukkit.getScheduler().runTaskLater(plugin, () -> reflectingPlayers.remove(uuid), Math.max(1L, reflectTicks));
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
        if (explosiveArrows.remove(event.getEntity().getUniqueId())) {
            float power = (float) plugin.getConfig().getDouble("abilities.apollo.explosion-power", 2.5);
            boolean configBreakBlocks = plugin.getConfig().getBoolean("abilities.apollo.break-blocks", false);
            Location loc = event.getEntity().getLocation();
            boolean allowBreak = configBreakBlocks
                    && (!(event.getEntity().getShooter() instanceof Player shooter) || worldGuard.canBuild(shooter, loc));
            loc.getWorld().createExplosion(loc, power, false, allowBreak, (Entity) event.getEntity().getShooter());
            event.getEntity().remove();
        }
    }

    // 5. MEDUSA'S SHILD ダメージ反射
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
