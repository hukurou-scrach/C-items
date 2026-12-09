package com.example.mythicweapons.listeners;

import com.example.mythicweapons.items.ItemFactory;
import org.bukkit.*;
import org.bukkit.block.Block;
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
import org.bukkit.util.Vector;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class WeaponAbilityListener implements Listener {

    private final Plugin plugin;
    private final ItemFactory factory;
    private final Set<UUID> explosiveArrows = new HashSet<>();
    private final Set<UUID> reflectingPlayers = new HashSet<>();
    private boolean breaking3x3 = false;

    public WeaponAbilityListener(Plugin plugin, ItemFactory factory) {
        this.plugin = plugin;
        this.factory = factory;
    }

    private String getId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(factory.weaponKey, PersistentDataType.STRING);
    }

    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (breaking3x3) return;
        String id = getId(event.getPlayer().getInventory().getItemInMainHand());
        if (!"3x3_pickaxe".equals(id)) return;

        breaking3x3 = true;
        Block center = event.getBlock();
        Player player = event.getPlayer();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx == 0 && dy == 0 && dz == 0) continue;
                    Block target = center.getRelative(dx, dy, dz);
                    if (!target.isEmpty() && target.getType().getHardness() >= 0) {
                        target.breakNaturally(player.getInventory().getItemInMainHand());
                    }
                }
            }
        }
        breaking3x3 = false;
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        Player player = event.getPlayer();
        String mainId = getId(player.getInventory().getItemInMainHand());

        if ("zeus_axe".equals(mainId)) {
            if (player.isSneaking()) {
                Location loc = player.getLocation().add(player.getLocation().getDirection().multiply(4));
                player.getWorld().spawnParticle(Particle.CLOUD, loc, 80, 2.5, 2.5, 2.5, 0.05);
                for (Entity entity : player.getWorld().getNearbyEntities(loc, 4, 4, 4)) {
                    if (entity instanceof LivingEntity living && !entity.equals(player)) {
                        living.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 60, 1));
                    }
                }
            } else {
                Block target = player.getTargetBlockExact(30);
                Location strikeLoc = (target != null) ? target.getLocation() : player.getLocation().add(player.getLocation().getDirection().multiply(10));
                player.getWorld().strikeLightning(strikeLoc);
            }
        }

        if ("ares_cleaver".equals(mainId)) {
            if (player.isSneaking()) {
                new BukkitRunnable() {
                    int ticks = 0;
                    @Override
                    public void run() {
                        if (ticks >= 5 || !player.isOnline()) {
                            cancel();
                            return;
                        }
                        player.getWorld().spawnParticle(Particle.DRAGON_BREATH, player.getLocation().add(0, 1, 0), 40, 2.5, 0.5, 2.5, 0.02);
                        for (Entity entity : player.getWorld().getNearbyEntities(player.getLocation(), 3.5, 3, 3.5)) {
                            if (entity instanceof LivingEntity living && !entity.equals(player)) {
                                living.damage(2.0, player);
                            }
                        }
                        ticks++;
                    }
                }.runTaskTimer(plugin, 0L, 20L);
            } else {
                Vector dash = player.getLocation().getDirection().normalize().multiply(1.8).setY(0.4);
                player.setVelocity(dash);
            }
        }

        String offId = getId(player.getInventory().getItemInOffHand());
        if ("medusa_shield".equals(offId) && player.isSneaking()) {
            reflectingPlayers.add(player.getUniqueId());
            player.getWorld().spawnParticle(Particle.PORTAL, player.getLocation().add(0, 1, 0), 25, 0.6, 0.8, 0.6, 0.1);
            Bukkit.getScheduler().runTaskLater(plugin, () -> reflectingPlayers.remove(player.getUniqueId()), 40L);
        }
    }

    @EventHandler
    public void onBowShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        if (!"apollo_bow".equals(getId(event.getBow()))) return;

        if (event.getProjectile() instanceof Arrow arrow) {
            explosiveArrows.add(arrow.getUniqueId());
        }

        if (player.isSneaking()) {
            Vector baseDir = event.getProjectile().getVelocity();
            double speed = baseDir.length();
            for (int i = 0; i < 15; i++) {
                double yawOffset = Math.toRadians((i - 7) * 4.0);
                double pitchOffset = Math.toRadians(((i % 3) - 1) * 2.5);
                Vector spread = baseDir.clone().normalize()
                        .rotateAroundY(yawOffset)
                        .rotateAroundAxis(player.getEyeLocation().getDirection().clone().crossProduct(new Vector(0, 1, 0)).normalize(), pitchOffset)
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
            Location loc = event.getEntity().getLocation();
            loc.getWorld().createExplosion(loc, 2.5f, false, false, (Entity) event.getEntity().getShooter());
            event.getEntity().remove();
        }
    }

    @EventHandler
    public void onDamage(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player victim)) return;
        if (!reflectingPlayers.contains(victim.getUniqueId())) return;

        double reflected = event.getDamage() * 0.5;
        if (event.getDamager() instanceof LivingEntity attacker) {
            attacker.damage(reflected, victim);
        }
    }
}
