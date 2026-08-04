package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.PolarBear;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class PolarBearGlacialPounceSkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 25L * 20L;
    private static final long CAST_TICKS = 10L * 20L;
    private static final double CAST_RANGE = 20.0;

    private static final long ROAR_LOCK_TICKS = 20L;
    private static final long ACTION_WINDOW_TICKS = 8L * 20L;
    private static final int MAX_POUNCES = 3;

    private static final double IMPACT_RADIUS = 3.0;
    private static final double IMPACT_DAMAGE_MULTIPLIER = 2.0;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();

    public PolarBearGlacialPounceSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "polar_bear_glacial_pounce";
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
        if( ThreadLocalRandom.current().nextDouble() > 0.10 ) return false;
        LivingEntity le = inst.getEntity();
        if (!(le instanceof PolarBear bear)) return false;
        if (bear.isDead() || !bear.isValid()) return false;
        if (PolarBearThunderFieldSkill.isAuraActive(bear.getUniqueId())) return false;

        LivingEntity target = bear.getTarget();
        if (!(target instanceof Player player)) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (!player.getWorld().equals(bear.getWorld())) return false;

        return bear.getLocation().distanceSquared(player.getLocation()) <= CAST_RANGE * CAST_RANGE;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof PolarBear bear)) return;
        if (!(bear instanceof Mob mob)) return;

        LivingEntity target = bear.getTarget();
        if (!(target instanceof Player player)) return;
        if (!player.isOnline() || player.isDead()) return;

        prevAi.put(bear.getUniqueId(), mob.hasAI());
        mob.setAI(false);
        bear.setVelocity(new Vector(0, 0, 0));
        bear.setStanding(true);

        World world = bear.getWorld();

        new BukkitRunnable() {
            long tick = 0;
            int pounceCount = 0;
            boolean launched = false;
            boolean pendingImpact = false;
            long lastLaunchTick = -999L;

            @Override
            public void run() {
                if (!isValidCaster(bear) || !inst.isCasting()) {
                    pendingImpact = false;
                    launched = false;
                    restoreBearState(bear);
                    cancel();
                    return;
                }

                LivingEntity currentTarget = bear.getTarget();
                if (!(currentTarget instanceof Player p) || !p.isOnline() || p.isDead()) {
                    pendingImpact = false;
                    launched = false;
                    restoreBearState(bear);
                    cancel();
                    return;
                }

                if (tick < ROAR_LOCK_TICKS) {
                    bear.setVelocity(new Vector(0, 0, 0));
                    bear.setStanding(true);
                    lookAtImmediately(bear, p.getLocation().clone().add(0, 1.0, 0));
                    spawnRoarEffect(bear);

                    if (tick == 0L) {
                        world.playSound(bear.getLocation(), Sound.ENTITY_POLAR_BEAR_WARNING, SoundCategory.HOSTILE, 1.5f, 0.7f);
                        world.playSound(bear.getLocation(), Sound.ENTITY_RAVAGER_ROAR, SoundCategory.HOSTILE, 1.2f, 0.8f);
                    }
                }

                if (tick == ROAR_LOCK_TICKS) {
                    restoreAI(bear);
                    bear.setStanding(false);
                }

                if (tick >= ROAR_LOCK_TICKS && tick < ROAR_LOCK_TICKS + ACTION_WINDOW_TICKS) {
                    if (bear.isOnGround()) {
                        if (pendingImpact) {
                            pendingImpact = false;
                            launched = false;
                            doImpact(inst, bear);
                        }

                        if (!launched && pounceCount < MAX_POUNCES && tick - lastLaunchTick >= 18L) {
                            launchTowardTarget(bear, p);
                            pounceCount++;
                            launched = true;
                            pendingImpact = true; // 실제 스킬 점프 착지만 충격파 예약
                            lastLaunchTick = tick;

                            world.playSound(
                                    bear.getLocation(),
                                    Sound.ENTITY_GOAT_LONG_JUMP,
                                    SoundCategory.HOSTILE,
                                    1.15f,
                                    0.8f
                            );
                        }
                    }
                }

                if (tick >= CAST_TICKS - 1) {
                    if (bear.isOnGround() && pendingImpact) {
                        pendingImpact = false;
                        launched = false;
                        doImpact(inst, bear);
                    }

                    pendingImpact = false;
                    launched = false;
                    restoreBearState(bear);
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        // 시간 처리형
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof PolarBear bear) {
            restoreBearState(bear);
        }
    }

    private void launchTowardTarget(PolarBear bear, Player target) {
        Location from = bear.getLocation();
        Location to = target.getLocation();

        Vector horizontal = to.toVector().subtract(from.toVector());
        horizontal.setY(0);

        double distance = horizontal.length();
        if (distance < 0.001) {
            horizontal = bear.getLocation().getDirection().setY(0);
            distance = horizontal.length();
        }
        if (distance < 0.001) {
            horizontal = new Vector(1, 0, 0);
            distance = 1.0;
        }

        horizontal.normalize();

        double horizontalSpeed = Math.min(0.55 + (distance * 0.035), 1.1);
        double verticalSpeed = 0.82 + Math.min(distance * 0.02, 0.28);

        Vector velocity = horizontal.multiply(horizontalSpeed);
        velocity.setY(verticalSpeed);
        bear.setVelocity(velocity);
    }

    private void doImpact(MonsterInstance inst, PolarBear bear) {
        World world = bear.getWorld();
        Location center = bear.getLocation().clone();

        spawnImpactParticles(world, center);

        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 1.0f, 0.8f);
        world.playSound(center, Sound.BLOCK_SNOW_BREAK, SoundCategory.HOSTILE, 1.25f, 0.75f);

        Collection<Entity> nearby = world.getNearbyEntities(
                center,
                IMPACT_RADIUS,
                1.6,
                IMPACT_RADIUS,
                e -> e instanceof Player
        );

        for (Entity e : nearby) {
            Player p = (Player) e;
            if (!p.isOnline() || p.isDead()) continue;

            double dx = p.getLocation().getX() - center.getX();
            double dz = p.getLocation().getZ() - center.getZ();
            double flatDistSq = dx * dx + dz * dz;
            if (flatDistSq > IMPACT_RADIUS * IMPACT_RADIUS) continue;

            double damage = inst.getStats().getAttack() * IMPACT_DAMAGE_MULTIPLIER;
            damagePlayer(inst, p, damage);

            Vector knock = p.getLocation().toVector().subtract(center.toVector());
            knock.setY(0);
            if (knock.lengthSquared() > 0.0001) {
                knock.normalize().multiply(0.85).setY(0.45);
                p.setVelocity(knock);
            }
        }
    }

    private void spawnRoarEffect(PolarBear bear) {
        World world = bear.getWorld();
        Location loc = bear.getLocation().clone().add(0, 1.0, 0);

        world.spawnParticle(Particle.ANGRY_VILLAGER, loc, 10, 0.65, 0.5, 0.65, 0.0);
        world.spawnParticle(Particle.CLOUD, loc, 14, 0.5, 0.22, 0.5, 0.03);
        world.spawnParticle(
                Particle.DUST,
                loc,
                10,
                0.4, 0.25, 0.4,
                0.0,
                new Particle.DustOptions(Color.fromRGB(220, 235, 255), 1.2f)
        );
    }

    private void spawnImpactParticles(World world, Location center) {
        BlockData snow = Material.SNOW_BLOCK.createBlockData();
        BlockData dirt = Material.DIRT.createBlockData();
        BlockData ice = Material.PACKED_ICE.createBlockData();
        Block underData = center.clone().subtract(0, 1, 0).getBlock();

        world.spawnParticle(Particle.EXPLOSION, center.clone().add(0, 0.1, 0), 3, 0.12, 0.05, 0.12, 0.0);
        world.spawnParticle(Particle.CLOUD, center.clone().add(0, 0.12, 0), 40, 0.95, 0.18, 0.95, 0.11);
        world.spawnParticle(Particle.SNOWFLAKE, center.clone().add(0, 0.18, 0), 36, 0.9, 0.2, 0.9, 0.06);

        for (int i = 0; i < 48; i++) {
            double angle = (Math.PI * 2.0 / 48.0) * i;
            double x = Math.cos(angle) * 1.4;
            double z = Math.sin(angle) * 1.4;

            Location particleLoc = center.clone().add(x, 0.18, z);

            double vx = Math.cos(angle) * ThreadLocalRandom.current().nextDouble(0.26, 0.42);
            double vz = Math.sin(angle) * ThreadLocalRandom.current().nextDouble(0.26, 0.42);
            double vy = ThreadLocalRandom.current().nextDouble(0.35, 0.68);

            world.spawnParticle(Particle.BLOCK, particleLoc, 4, vx, vy, vz, 0.9, snow);
            world.spawnParticle(Particle.BLOCK, particleLoc, 3, vx, vy + 0.05, vz, 0.9, dirt);
            world.spawnParticle(Particle.BLOCK, particleLoc, 2, vx, vy + 0.08, vz, 0.9, ice);
        }

        for (int shard = 0; shard < 20; shard++) {
            double angle = ThreadLocalRandom.current().nextDouble(0, Math.PI * 2.0);
            double speed = ThreadLocalRandom.current().nextDouble(0.18, 0.34);
            Vector velocity = new Vector(
                    Math.cos(angle) * speed,
                    ThreadLocalRandom.current().nextDouble(0.62, 0.95),
                    Math.sin(angle) * speed
            );

            Location start = center.clone().add(
                    ThreadLocalRandom.current().nextDouble(-0.4, 0.4),
                    0.2,
                    ThreadLocalRandom.current().nextDouble(-0.4, 0.4)
            );

            Material debrisMat = switch (shard % 3) {
                case 0 -> Material.SNOW_BLOCK;
                case 1 -> Material.DIRT;
                default -> Material.PACKED_ICE;
            };
            BlockData debrisData = debrisMat.createBlockData();

            new BukkitRunnable() {
                int life = 0;
                Location loc = start.clone();
                Vector vel = velocity.clone();

                @Override
                public void run() {
                    if (life >= 12) {
                        cancel();
                        return;
                    }

                    loc.add(vel);
                    vel.setY(vel.getY() - 0.08);

                    world.spawnParticle(Particle.BLOCK, loc, 2, 0.03, 0.03, 0.03, 0.02, debrisData);
                    world.spawnParticle(Particle.SNOWFLAKE, loc, 1, 0.02, 0.02, 0.02, 0.0);

                    life++;
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }

        for (double r = 0.5; r <= IMPACT_RADIUS; r += 0.35) {
            for (int i = 0; i < 20; i++) {
                double angle = (Math.PI * 2.0 / 20.0) * i;
                double x = Math.cos(angle) * r;
                double z = Math.sin(angle) * r;

                world.spawnParticle(
                        Particle.SNOWFLAKE,
                        center.clone().add(x, 0.12, z),
                        1,
                        0.03, 0.04, 0.03,
                        0.0
                );
            }
        }

        if (underData.getType().isSolid()) {
            world.spawnParticle(
                    Particle.BLOCK,
                    center.clone().add(0, 0.05, 0),
                    24,
                    0.95, 0.1, 0.95,
                    0.18,
                    underData.getBlockData()
            );
        }
    }

    private boolean isValidCaster(PolarBear bear) {
        return bear != null && bear.isValid() && !bear.isDead();
    }

    private void restoreBearState(PolarBear bear) {
        bear.setStanding(false);
        restoreAI(bear);
    }

    private void restoreAI(PolarBear bear) {
        if (!(bear instanceof Mob mob)) return;

        Boolean old = prevAi.remove(bear.getUniqueId());
        if (old != null) {
            mob.setAI(old);
        } else {
            mob.setAI(true);
        }
    }

    private void lookAtImmediately(PolarBear bear, Location targetLoc) {
        Location current = bear.getLocation();
        Vector dir = targetLoc.toVector().subtract(bear.getEyeLocation().toVector());

        double x = dir.getX();
        double y = dir.getY();
        double z = dir.getZ();

        double xz = Math.sqrt(x * x + z * z);
        float yaw = (float) Math.toDegrees(Math.atan2(-x, z));
        float pitch = (float) Math.toDegrees(-Math.atan2(y, xz));

        current.setYaw(yaw);
        current.setPitch(pitch);
        bear.teleport(current);
    }
}
