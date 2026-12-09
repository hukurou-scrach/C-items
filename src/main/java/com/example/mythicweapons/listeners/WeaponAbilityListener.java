package com.example.mythicweapons.listeners;

import com.example.mythicweapons.items.ItemFactory;
import net.kyori.adventure.text.minimessage.MiniMessage;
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
    private final Set<UUID> explosiveArrows = new HashSet<>();
    private final Set<UUID> reflectingPlayers = new HashSet<>();
    private final Map<String, Long> cooldowns = new HashMap<>();
    private boolean breaking3x3 = false;

    public WeaponAbilityListener(Plugin plugin, ItemFactory factory) {
        this.plugin = plugin;
        this.factory = factory;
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
            String msg = plugin.getConfig().getString("messages.cooldown", "<red>Cooldown: %time%s")
                    .replace("%time%", String.format(Locale.US, "%.1f", remaining));
            player.sendActionBar(MiniMessage.miniMessage().deserialize(msg));
            return false;
        }

        cooldowns.put(mapKey, now + (long) (cdSeconds * 1000));
        return true;
    }

    // 1. 3X3 PICKAXE（掘った面に対して平面3x3）
    @EventHandler
    public void onBreak(BlockBreakEvent event) {
        if (breaking3x3) return;
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (!"3x3_pickaxe".equals(getId(tool))) return;
        if (!checkCooldown(player, "pickaxe")) return;

        RayTraceResult ray = player.rayTraceBlocks(6.0);
        BlockFace face = (ray != null && ray.getHitBlockFace() != null) ? ray.getHitBlockFace() : BlockFace.UP;

        breaking3x3 = true;
        Block center = event.getBlock();

        for (int a = -1; a <= 1; a++) {
            for (int b = -1; b <= 1; b++) {
                if (a == 0 && b == 0) continue;
                Block target = switch (face) {
                    case UP, DOWN -> center.getRelative(a, 0, b);
                    case NORTH, SOUTH -> center.getRelative(a, b, 0);
                    case EAST, WEST -> center.getRelative(0, b, a);
                    default -> center.getRelative(a, 0, b);
                };
                if (!target.isEmpty() && target.getType().getHardness() >= 0) {
                    target.breakNaturally(tool);
                }
            }
        }
        breaking3x3 = false;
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
                Location loc = player.getLocation().add(player.getLocation().getDirection().multiply(4));
                player.getWorld().spawnParticle(Particle.CLOUD, loc, 80, 2.5, 2.5, 2.5, 0.05);
                for (Entity entity : player.getWorld().getNearbyEntities(loc, 4, 4, 4)) {
                    if (entity instanceof LivingEntity living && !entity.equals(player)) {
                        living.addPotionEffect(new PotionEffect(PotionEffectType.LEVITATION, 60, 1));
                    }
                }
            } else {
                if (!checkCooldown(player, "zeus-lightning")) return;
                Block target = player.getTargetBlockExact(30);
                Location strikeLoc = (target != null) ? target.getLocation() : player.getLocation().add(player.getLocation().getDirection().multiply(10));
                player.getWorld().strikeLightning(strikeLoc);
            }
        }

        // ARES'S CLEAVER
        if ("ares_cleaver".equals(mainId)) {
            if (player.isSneaking()) {
                if (!checkCooldown(player, "ares-aura")) return;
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
                if (!checkCooldown(player, "ares-dash")) return;
                // 前方へ勢いよく突進するダッシュ
                Vector dir = player.getLocation().getDirection().setY(0);
                if (dir.lengthSquared() > 0) {
                    dir.normalize().multiply(3.2);
                }
                dir.setY(0.35);
                player.setVelocity(dir);
                player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_FLAP, 1.0f, 1.4f);
                player.getWorld().spawnParticle(Particle.FLAME, player.getLocation().add(0, 1, 0), 25, 0.4, 0.4, 0.4, 0.08);
            }
        }

        // MEDUSA'S SHILD（オフハンド必須＋スニーク＋右クリックで50%反射）
        String offId = getId(player.getInventory().getItemInOffHand());
        if ("medusa_shield".equals(offId) && player.isSneaking()) {
            if (!checkCooldown(player, "medusa-shield")) return;
            reflectingPlayers.add(player.getUniqueId());
            player.getWorld().spawnParticle(Particle.PORTAL, player.getLocation().add(0, 1, 0), 25, 0.6, 0.8, 0.6, 0.1);
            Bukkit.getScheduler().runTaskLater(plugin, () -> reflectingPlayers.remove(player.getUniqueId()), 40L);
        }
    }

    // 4. APOLLO'S BOW（爆発する矢＆スニーク時16本同時発射）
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

    // 5. MEDUSA'S SHILD ダメージ反射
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
