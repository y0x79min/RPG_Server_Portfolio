package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class TowerZombieRushSkill implements MonsterSkill {
    private static final long COOLDOWN_TICKS = 20L * 5L;
    private static final long CAST_TICKS = 30L;
    private static final double PROC_CHANCE = 0.10;
    private static final double SEARCH_RANGE = 30.0;
    private static final double RUSH_SPEED = 1.15;
    private static final double HIT_RADIUS = 1.45;
    private static final double DAMAGE_SCALE = 1.0;
    private static final double HIT_UPWARD = 0.18;

    private final Plugin plugin;

    public TowerZombieRushSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "tower_zombie_rush";
    }

    @Override
    public long getCooldownTicks() {
        return COOLDOWN_TICKS;
    }

    @Override
    public long getCastTicks() {
        return CAST_TICKS;
    }

    @Override
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        LivingEntity entity = inst.getEntity();
        if (!(entity instanceof Zombie zombie) || !zombie.isValid() || zombie.isDead()) {
            return false;
        }
        if (ThreadLocalRandom.current().nextDouble() > PROC_CHANCE) {
            return false;
        }
        Player nearest = getNearestPlayer(zombie, SEARCH_RANGE);
        if (nearest == null) {
            return false;
        }
        zombie.setTarget(nearest);
        return true;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity entity = inst.getEntity();
        if (!(entity instanceof Zombie zombie) || !zombie.isValid() || zombie.isDead()) {
            return;
        }

        Player nearest = getNearestPlayer(zombie, SEARCH_RANGE);
        if (nearest == null) {
            return;
        }
        zombie.setTarget(nearest);

        Vector dir = nearest.getLocation().toVector().subtract(zombie.getLocation().toVector());
        dir.setY(0.0);
        if (dir.lengthSquared() <= 0.0001) {
            return;
        }
        dir.normalize();

        Location loc = zombie.getLocation().clone();
        loc.setDirection(dir);
        zombie.teleport(loc);

        Vector velocity = dir.clone().multiply(RUSH_SPEED);
        velocity.setY(Math.max(zombie.getVelocity().getY(), 0.08));
        zombie.setVelocity(velocity);

        World world = zombie.getWorld();
        world.playSound(zombie.getLocation(), Sound.ENTITY_HORSE_GALLOP, SoundCategory.HOSTILE, 0.85f, 1.35f);
        world.playSound(zombie.getLocation(), Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, SoundCategory.HOSTILE, 0.7f, 1.5f);

        startRushTrail(inst, zombie, dir);
    }

    @Override
    public void cast(MonsterInstance inst) {
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
    }

    private void startRushTrail(MonsterInstance inst, Zombie zombie, Vector dir) {
        Set<UUID> hitPlayers = new HashSet<>();
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!zombie.isValid() || zombie.isDead()) {
                    cancel();
                    return;
                }

                World world = zombie.getWorld();
                Location loc = zombie.getLocation().clone().add(0.0, 0.35, 0.0);
                world.spawnParticle(Particle.CLOUD, loc, 6, 0.25, 0.1, 0.25, 0.01);
                world.spawnParticle(Particle.SMOKE, loc, 4, 0.18, 0.1, 0.18, 0.01);
                world.spawnParticle(Particle.BLOCK, loc, 8, 0.3, 0.12, 0.3, 0.01,
                        Bukkit.createBlockData(Material.SUSPICIOUS_GRAVEL));

                for (Player player : world.getPlayers()) {
                    if (!isValidPlayer(player) || hitPlayers.contains(player.getUniqueId())) {
                        continue;
                    }
                    if (player.getLocation().distanceSquared(zombie.getLocation()) > HIT_RADIUS * HIT_RADIUS) {
                        continue;
                    }
                    hitPlayers.add(player.getUniqueId());
                    damagePlayer(inst, player, rushDamage(inst));
                    player.setVelocity(player.getVelocity().add(dir.clone().multiply(0.75).setY(HIT_UPWARD)));
                    world.playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK,
                            SoundCategory.HOSTILE, 0.85f, 1.2f);
                }

                tick++;
                if (tick >= CAST_TICKS) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private double rushDamage(MonsterInstance inst) {
        try {
            return Math.max(1.0, inst.getStats().getAttack() * DAMAGE_SCALE);
        } catch (Exception ignored) {
            return 5.0;
        }
    }

    private Player getNearestPlayer(Mob mob, double range) {
        Player nearest = null;
        double best = range * range;
        for (Player player : mob.getWorld().getPlayers()) {
            if (!isValidPlayer(player)) {
                continue;
            }
            double dist = player.getLocation().distanceSquared(mob.getLocation());
            if (dist <= best) {
                best = dist;
                nearest = player;
            }
        }
        return nearest;
    }

    private boolean isValidPlayer(Player player) {
        return player != null
                && player.isOnline()
                && !player.isDead()
                && player.getGameMode() != GameMode.SPECTATOR;
    }
}
