package com.example.mythicweapons.listeners;

import com.example.mythicweapons.MythicWeaponsPlugin;
import com.example.mythicweapons.hooks.WorldGuardHook;
import com.example.mythicweapons.items.ItemFactory;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class OlympianWeaponListener implements Listener {
    private final MythicWeaponsPlugin plugin;
    private final ItemFactory factory;
    private final WorldGuardHook worldGuard;
    private final Map<String, Long> cooldowns = new HashMap<>();
    private final Map<UUID, Long> athenaGuard = new HashMap<>();
    private final Set<UUID> artemisArrows = new HashSet<>();

    public OlympianWeaponListener(MythicWeaponsPlugin plugin, ItemFactory factory, WorldGuardHook worldGuard) {
        this.plugin = plugin;
        this.factory = factory;
        this.worldGuard = worldGuard;
    }

    private String itemId(ItemStack item) {
        if (item == null || !item.hasItemMeta()) return null;
        return item.getItemMeta().getPersistentDataContainer().get(factory.weaponKey, PersistentDataType.STRING);
    }

    private boolean ready(Player player, String key, double defaultSeconds) {
        double seconds = plugin.getConfig().getDouble("cooldowns." + key, defaultSeconds);
        String mapKey = player.getUniqueId() + ":" + key;
        long now = System.currentTimeMillis();
        long expires = cooldowns.getOrDefault(mapKey, 0L);
        if (now < expires) {
            String text = plugin.getMessage("cooldown")
                    .replace("%time%", String.format(Locale.US, "%.1f", (expires - now) / 1000.0));
            player.sendActionBar(ItemFactory.colorize(text));
            return false;
        }
        cooldowns.put(mapKey, now + (long) (Math.max(0, seconds) * 1000));
        return true;
    }

    private boolean canAffect(Player attacker, LivingEntity target) {
        if (target.equals(attacker)) return false;
        return !(target instanceof Player targetPlayer) || worldGuard.canPvp(attacker, targetPlayer.getLocation());
    }

    private void forNearby(Player player, double radius, EntityAction action) {
        for (Entity entity : player.getWorld().getNearbyEntities(player.getLocation(), radius, radius, radius)) {
            if (entity instanceof LivingEntity living && canAffect(player, living)) action.apply(living);
        }
    }

    @EventHandler
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;
        if (action == Action.RIGHT_CLICK_BLOCK && event.useItemInHand() == Event.Result.DENY) return;

        Player player = event.getPlayer();
        String id = itemId(player.getInventory().getItemInMainHand());
        if (player.isSneaking() && GuardianMobListener.supportsGuardianSummon(id)) return;

        switch (id == null ? "" : id) {
            case "hera_scepter" -> {
                if (player.isSneaking()) {
                    if (!ready(player, "hera-blessing", 12)) return;
                    int duration = plugin.getConfig().getInt("abilities.hera.blessing-seconds", 8) * 20;
                    player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, duration, 1));
                    burst(player, Particle.ENCHANT, Sound.ITEM_TRIDENT_RETURN, 20);
                    return;
                }
                if (!ready(player, "hera-command", 12)) return;
                double radius = plugin.getConfig().getDouble("abilities.hera.radius", 6.0);
                forNearby(player, radius, target -> target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 100, 1)));
                burst(player, Particle.ENCHANT, Sound.ITEM_TRIDENT_RETURN, 30);
            }
            case "poseidon_trident" -> {
                if (player.isSneaking()) {
                    if (!ready(player, "poseidon-breath", 15)) return;
                    int duration = plugin.getConfig().getInt("abilities.poseidon.breath-seconds", 12) * 20;
                    player.addPotionEffect(new PotionEffect(PotionEffectType.WATER_BREATHING, duration, 0));
                    player.addPotionEffect(new PotionEffect(PotionEffectType.DOLPHINS_GRACE, duration, 0));
                    burst(player, Particle.SPLASH, Sound.ITEM_TRIDENT_RIPTIDE_1, 35);
                    return;
                }
                if (!ready(player, "poseidon-wave", 8)) return;
                double distance = plugin.getConfig().getDouble("abilities.poseidon.distance", 4.0);
                double radius = plugin.getConfig().getDouble("abilities.poseidon.radius", 4.0);
                Location center = player.getLocation().add(player.getLocation().getDirection().multiply(distance));
                player.getWorld().spawnParticle(Particle.SPLASH, center, 100, 1.5, 1.0, 1.5, 0.2);
                for (Entity entity : player.getWorld().getNearbyEntities(center, radius, radius, radius)) {
                    if (entity instanceof LivingEntity target && canAffect(player, target)) {
                        Vector push = target.getLocation().toVector().subtract(player.getLocation().toVector());
                        if (push.lengthSquared() > 0) push.normalize().multiply(1.4).setY(0.45);
                        target.setVelocity(push);
                        target.damage(plugin.getConfig().getDouble("abilities.poseidon.damage", 4.0), player);
                    }
                }
                player.getWorld().playSound(center, Sound.ITEM_TRIDENT_RIPTIDE_1, 1, 1);
            }
            case "demeter_scythe" -> {
                if (player.isSneaking()) {
                    if (!ready(player, "demeter-feast", 15)) return;
                    double saturation = (float) plugin.getConfig().getDouble("abilities.demeter.feast-saturation", 8.0);
                    double radius = plugin.getConfig().getDouble("abilities.demeter.radius", 6.0);
                    for (Entity entity : player.getWorld().getNearbyEntities(player.getLocation(), radius, radius, radius)) {
                        if (entity instanceof Player ally) {
                            ally.setFoodLevel(20);
                            ally.setSaturation((float) Math.min(20.0, ally.getSaturation() + saturation));
                        }
                    }
                    player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1, 0), 35, 1, 0.8, 1, 0.1);
                    player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1, 1.5f);
                    return;
                }
                if (!ready(player, "demeter-harvest", 15)) return;
                double radius = plugin.getConfig().getDouble("abilities.demeter.radius", 6.0);
                double healing = plugin.getConfig().getDouble("abilities.demeter.healing", 6.0);
                for (Entity entity : player.getWorld().getNearbyEntities(player.getLocation(), radius, radius, radius)) {
                    if (entity instanceof Player ally) {
                        double max = ally.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH) == null ? 20.0
                                : ally.getAttribute(org.bukkit.attribute.Attribute.MAX_HEALTH).getValue();
                        ally.setHealth(Math.min(max, ally.getHealth() + healing));
                        ally.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 60, 0));
                    }
                }
                player.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, player.getLocation().add(0, 1, 0), 35, 1, 0.8, 1, 0.1);
                player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1, 1.5f);
            }
            case "athena_spear" -> {
                if (player.isSneaking()) {
                    if (!ready(player, "athena-ward", 18)) return;
                    int duration = plugin.getConfig().getInt("abilities.athena.ward-seconds", 8) * 20;
                    player.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, duration, 1));
                    burst(player, Particle.END_ROD, Sound.ITEM_SHIELD_BLOCK, 35);
                    return;
                }
                if (!ready(player, "athena-aegis", 18)) return;
                double seconds = plugin.getConfig().getDouble("abilities.athena.duration-seconds", 5.0);
                long expiry = System.currentTimeMillis() + (long) (seconds * 1000);
                athenaGuard.put(player.getUniqueId(), expiry);
                Bukkit.getScheduler().runTaskLater(plugin, () -> athenaGuard.remove(player.getUniqueId(), expiry), Math.max(1L, (long) (seconds * 20)));
                burst(player, Particle.END_ROD, Sound.ITEM_SHIELD_BLOCK, 35);
            }
            case "hephaestus_hammer" -> {
                if (player.isSneaking()) {
                    if (!ready(player, "hephaestus-blessing", 15)) return;
                    int duration = plugin.getConfig().getInt("abilities.hephaestus.blessing-seconds", 8) * 20;
                    player.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, duration, 0));
                    player.addPotionEffect(new PotionEffect(PotionEffectType.FIRE_RESISTANCE, duration, 0));
                    burst(player, Particle.FLAME, Sound.ITEM_MACE_SMASH_GROUND, 35);
                    return;
                }
                if (!ready(player, "hephaestus-forge", 10)) return;
                double radius = plugin.getConfig().getDouble("abilities.hephaestus.radius", 5.0);
                double damage = plugin.getConfig().getDouble("abilities.hephaestus.damage", 6.0);
                forNearby(player, radius, target -> {
                    target.damage(damage, player);
                    target.setFireTicks(Math.max(target.getFireTicks(), 60));
                    Vector push = target.getLocation().toVector().subtract(player.getLocation().toVector());
                    if (push.lengthSquared() > 0) target.setVelocity(push.normalize().multiply(1.1).setY(0.5));
                });
                burst(player, Particle.FLAME, Sound.ITEM_MACE_SMASH_GROUND, 60);
            }
            case "aphrodite_blade" -> {
                if (player.isSneaking()) {
                    if (!ready(player, "aphrodite-pull", 12)) return;
                    double radius = plugin.getConfig().getDouble("abilities.aphrodite.pull-radius", 6.0);
                    double strength = plugin.getConfig().getDouble("abilities.aphrodite.pull-strength", 1.2);
                    for (Entity entity : player.getWorld().getNearbyEntities(player.getLocation(), radius, radius, radius)) {
                        if (!(entity instanceof LivingEntity target) || !canAffect(player, target)) continue;
                        Vector pull = player.getLocation().toVector().subtract(target.getLocation().toVector());
                        if (pull.lengthSquared() > 0) target.setVelocity(pull.normalize().multiply(strength).setY(0.25));
                    }
                    burst(player, Particle.HEART, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 25);
                    return;
                }
                if (!ready(player, "aphrodite-charm", 14)) return;
                double radius = plugin.getConfig().getDouble("abilities.aphrodite.radius", 5.0);
                forNearby(player, radius, target -> {
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 80, 0));
                    target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 80, 0));
                });
                burst(player, Particle.HEART, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 25);
            }
            case "hermes_sword" -> {
                if (player.isSneaking()) {
                    if (!ready(player, "hermes-vanish", 15)) return;
                    int duration = plugin.getConfig().getInt("abilities.hermes.vanish-seconds", 6) * 20;
                    player.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, duration, 0));
                    burst(player, Particle.CLOUD, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 20);
                    return;
                }
                if (!ready(player, "hermes-dash", 5)) return;
                Vector direction = player.getLocation().getDirection().normalize()
                        .multiply(plugin.getConfig().getDouble("abilities.hermes.dash-power", 2.2));
                direction.setY(Math.max(0.2, direction.getY() + 0.25));
                player.setVelocity(direction);
                player.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 60, 1));
                burst(player, Particle.CLOUD, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 20);
            }
            case "dionysus_thyrsus" -> {
                if (player.isSneaking()) {
                    if (!ready(player, "dionysus-toast", 15)) return;
                    player.setFoodLevel(20);
                    player.setSaturation((float) Math.min(20.0,
                            player.getSaturation() + plugin.getConfig().getDouble("abilities.dionysus.toast-saturation", 8.0)));
                    burst(player, Particle.WITCH, Sound.ENTITY_WITCH_DRINK, 35);
                    return;
                }
                if (!ready(player, "dionysus-frenzy", 12)) return;
                double radius = plugin.getConfig().getDouble("abilities.dionysus.radius", 5.0);
                forNearby(player, radius, target -> {
                    target.addPotionEffect(new PotionEffect(PotionEffectType.NAUSEA, 100, 0));
                    target.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 100, 0));
                });
                burst(player, Particle.WITCH, Sound.ENTITY_WITCH_DRINK, 35);
            }
            case "artemis_bow" -> {
                if (player.isSneaking()) {
                    if (!ready(player, "artemis-quiver", 15)) return;
                    int count = Math.max(1, plugin.getConfig().getInt("abilities.artemis.quiver-arrows", 8));
                    player.getInventory().addItem(new ItemStack(org.bukkit.Material.SPECTRAL_ARROW, count));
                    burst(player, Particle.CRIT, Sound.ITEM_CROSSBOW_LOADING_END, 25);
                    return;
                }
                if (!ready(player, "artemis-focus", 10)) return;
                int duration = plugin.getConfig().getInt("abilities.artemis.focus-seconds", 8) * 20;
                player.addPotionEffect(new PotionEffect(PotionEffectType.LUCK, duration, 0));
                burst(player, Particle.CRIT, Sound.ITEM_CROSSBOW_LOADING_END, 25);
            }
            default -> { }
        }
    }

    @EventHandler
    public void onArtemisBowShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player) || !"artemis_bow".equals(itemId(event.getBow()))) return;
        if (!ready(player, "artemis-shot", 1.5)) {
            event.setCancelled(true);
            return;
        }
        if (event.getProjectile() instanceof Arrow arrow) artemisArrows.add(arrow.getUniqueId());
    }

    @EventHandler
    public void onArtemisArrowHit(ProjectileHitEvent event) {
        if (!artemisArrows.remove(event.getEntity().getUniqueId())) return;
        if (!(event.getHitEntity() instanceof LivingEntity target)) return;
        if (!(event.getEntity().getShooter() instanceof Player shooter) || !canAffect(shooter, target)) return;
        target.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING,
                Math.max(1, plugin.getConfig().getInt("abilities.artemis.glowing-seconds", 8)) * 20, 0));
        target.getWorld().spawnParticle(Particle.CRIT, target.getLocation().add(0, 1, 0), 12, 0.3, 0.4, 0.3, 0.1);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAthenaGuard(EntityDamageEvent event) {
        if (!(event.getEntity() instanceof Player player)) return;
        Long expiry = athenaGuard.get(player.getUniqueId());
        if (expiry == null) return;
        if (System.currentTimeMillis() >= expiry) {
            athenaGuard.remove(player.getUniqueId());
            return;
        }
        double reduction = plugin.getConfig().getDouble("abilities.athena.damage-reduction", 0.65);
        event.setDamage(event.getDamage() * (1.0 - Math.max(0.0, Math.min(1.0, reduction))));
    }

    private void burst(Player player, Particle particle, Sound sound, int count) {
        Location location = player.getLocation().add(0, 1, 0);
        player.getWorld().spawnParticle(particle, location, count, 0.7, 0.8, 0.7, 0.05);
        player.playSound(location, sound, 1, 1);
    }

    @FunctionalInterface
    private interface EntityAction {
        void apply(LivingEntity entity);
    }
}
