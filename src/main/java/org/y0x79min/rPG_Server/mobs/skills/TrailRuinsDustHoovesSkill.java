package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.SkeletonHorse;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class TrailRuinsDustHoovesSkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 20L * 5L;
    private static final long CAST_TICKS = 34L;

    private static final long RAISE_TICKS = 10L;
    private static final long HOLD_TICKS = 4L;
    private static final long SLAM_TICKS = 8L;
    private static final long RECOVER_TICKS = 8L;

    private static final long IMPACT_TICK = RAISE_TICKS + HOLD_TICKS + SLAM_TICKS - 1L;

    private static final double TRIGGER_RANGE = 10.0;
    private static final double HIT_RANGE = 6.0;
    private static final double HIT_ANGLE_DEG = 65.0;
    private static final double KNOCKBACK = 1.15;
    private static final double UPWARD = 0.28;

    // 점프 회피 판정
    private static final double SHOCKWAVE_MAX_FEET_HEIGHT = 0.35;

    private static final float MAX_REAR_PITCH = -328.0f;
    private static final float SLAM_PITCH = 10.0f;
    private static final double MAX_REAR_LIFT = 0.84;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, Integer> castTasks = new HashMap<>();
    private final Map<UUID, Float> baseYaw = new HashMap<>();
    private final Map<UUID, Float> basePitch = new HashMap<>();
    private final Map<UUID, Double> baseY = new HashMap<>();

    // 스킬 시작 시 방향만 고정
    private final Map<UUID, Float> lockedYaw = new HashMap<>();

    public TrailRuinsDustHoovesSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "trail_ruins_dust_hooves";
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
        if (ThreadLocalRandom.current().nextDouble() > 0.52) return false;

        LivingEntity le = inst.getEntity();
        if (!(le instanceof SkeletonHorse horse)) return false;
        if (!horse.isValid() || horse.isDead()) return false;

        Player nearest = getNearestPlayer(horse, TRIGGER_RANGE);
        if (nearest == null) return false;

        if (horse instanceof Mob mob) {
            mob.setTarget(nearest);
        }
        return true;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof SkeletonHorse horse)) return;
        if (!horse.isValid() || horse.isDead()) return;

        Player target = getNearestPlayer(horse, TRIGGER_RANGE);
        if (target == null) return;

        if (horse instanceof Mob mob) {
            mob.setTarget(target);
        }

        UUID id = horse.getUniqueId();
        cancelCastTask(id);

        lockCaster(horse);

        Location startLoc = horse.getLocation().clone();
        baseYaw.put(id, startLoc.getYaw());
        basePitch.put(id, startLoc.getPitch());
        baseY.put(id, startLoc.getY());

        // ===== 발동 순간 방향만 고정 =====
        // 시작점은 말이고, 끝지점 방향만 현재 플레이어 위치 기준으로 고정
        float fixedYaw = computeYawTowards(horse.getLocation(), target.getLocation());
        lockedYaw.put(id, fixedYaw);

        World world = horse.getWorld();

        BukkitRunnable task = new BukkitRunnable() {
            long tick = 0L;
            boolean impacted = false;

            @Override
            public void run() {
                if (!horse.isValid() || horse.isDead()) {
                    restoreCaster(horse);
                    cancel();
                    return;
                }

                if (!inst.isCasting()) {
                    restoreCaster(horse);
                    cancel();
                    return;
                }

                Float facingYawObj = lockedYaw.get(id);
                if (facingYawObj == null) {
                    restoreCaster(horse);
                    cancel();
                    return;
                }

                float facingYaw = facingYawObj;

                horse.setVelocity(new Vector(0, 0, 0));

                if (tick < RAISE_TICKS) {
                    double progress = (tick + 1.0) / RAISE_TICKS;
                    double eased = easeOutCubic(progress);

                    applyRearPose(horse, facingYaw, eased);
                    spawnRaiseEffect(horse, eased, tick);

                    if (tick % 4L == 0L) {
                        world.playSound(
                                horse.getLocation(),
                                Sound.ENTITY_HORSE_BREATHE,
                                SoundCategory.HOSTILE,
                                0.95f,
                                0.72f + (float) (eased * 0.18)
                        );
                    }
                    if (tick % 6L == 0L) {
                        world.playSound(
                                horse.getLocation(),
                                Sound.ENTITY_SKELETON_HORSE_AMBIENT,
                                SoundCategory.HOSTILE,
                                0.85f,
                                0.9f
                        );
                    }
                } else if (tick < RAISE_TICKS + HOLD_TICKS) {
                    applyRearPose(horse, facingYaw, 1.0);
                    spawnHoldEffect(horse, tick);

                    if (tick % 2L == 0L) {
                        world.playSound(
                                horse.getLocation(),
                                Sound.ENTITY_HORSE_BREATHE,
                                SoundCategory.HOSTILE,
                                1.0f,
                                0.68f
                        );
                    }
                } else if (tick < RAISE_TICKS + HOLD_TICKS + SLAM_TICKS) {
                    double local = (tick - (RAISE_TICKS + HOLD_TICKS) + 1.0) / SLAM_TICKS;
                    double eased = easeInCubic(local);

                    applySlamPose(horse, facingYaw, eased);
                    spawnDescentEffect(horse, eased);

                    if (!impacted && tick >= IMPACT_TICK) {
                        impacted = true;

                        forceGroundPose(horse, facingYaw);

                        Location origin = getShockwaveOrigin(horse, facingYaw);

                        world.playSound(
                                origin,
                                Sound.ENTITY_GENERIC_EXPLODE,
                                SoundCategory.HOSTILE,
                                0.95f,
                                1.3f
                        );
                        world.playSound(
                                origin,
                                Sound.ENTITY_HORSE_GALLOP,
                                SoundCategory.HOSTILE,
                                1.35f,
                                0.72f
                        );
                        world.playSound(
                                origin,
                                Sound.BLOCK_GRAVEL_BREAK,
                                SoundCategory.HOSTILE,
                                1.35f,
                                0.8f
                        );
                        world.playSound(
                                origin,
                                Sound.BLOCK_ROOTED_DIRT_BREAK,
                                SoundCategory.HOSTILE,
                                1.0f,
                                0.7f
                        );

                        spawnImpactBurst(origin);
                        spawnGroundCone(origin, facingYaw);
                        damageFrontCone(inst, horse, origin, facingYaw);
                    }
                } else {
                    double local = (tick - (RAISE_TICKS + HOLD_TICKS + SLAM_TICKS) + 1.0) / RECOVER_TICKS;
                    double eased = Math.min(1.0, local);

                    recoverPose(horse, facingYaw, eased);

                    if (tick == RAISE_TICKS + HOLD_TICKS + SLAM_TICKS) {
                        world.spawnParticle(
                                Particle.SMOKE,
                                horse.getLocation().clone().add(0, 0.15, 0),
                                12,
                                0.5, 0.08, 0.5,
                                0.02
                        );
                    }
                }

                tick++;
                if (tick >= CAST_TICKS) {
                    restoreCaster(horse);
                    cancel();
                }
            }
        };

        int taskId = task.runTaskTimer(plugin, 0L, 1L).getTaskId();
        castTasks.put(id, taskId);
    }

    @Override
    public void cast(MonsterInstance inst) {
        // onCastStart 내부 타이머에서 처리
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le == null) return;

        cancelCastTask(le.getUniqueId());

        if (le instanceof SkeletonHorse horse) {
            restoreCaster(horse);
        }
    }

    private void lockCaster(SkeletonHorse horse) {
        UUID id = horse.getUniqueId();

        if (horse instanceof Mob mob) {
            prevAi.put(id, mob.hasAI());
            mob.setAI(false);
        }

        horse.setGravity(false);
        horse.setVelocity(new Vector(0, 0, 0));
    }

    private void restoreCaster(SkeletonHorse horse) {
        UUID id = horse.getUniqueId();

        if (horse instanceof Mob mob) {
            Boolean old = prevAi.remove(id);
            mob.setAI(old != null ? old : true);
        }

        horse.setGravity(true);
        horse.setVelocity(new Vector(0, 0, 0));

        lockedYaw.remove(id);

        Float yaw = baseYaw.remove(id);
        Float pitch = basePitch.remove(id);
        Double y = baseY.remove(id);

        if (yaw != null && pitch != null && y != null && horse.isValid() && !horse.isDead()) {
            Location loc = horse.getLocation().clone();
            loc.setYaw(yaw);
            loc.setPitch(0.0f);
            loc.setY(y);
            horse.teleport(loc);
        }
    }

    private void applyRearPose(SkeletonHorse horse, float yaw, double progress) {
        UUID id = horse.getUniqueId();
        Double groundY = baseY.get(id);
        if (groundY == null) groundY = horse.getLocation().getY();

        float pitch = (float) lerp(0.0, MAX_REAR_PITCH, progress);
        double lift = lerp(0.0, MAX_REAR_LIFT, progress);

        Location loc = horse.getLocation().clone();
        loc.setYaw(yaw);
        loc.setPitch(pitch);
        loc.setY(groundY + lift);
        horse.teleport(loc);
    }

    private void applySlamPose(SkeletonHorse horse, float yaw, double progress) {
        UUID id = horse.getUniqueId();
        Double groundY = baseY.get(id);
        if (groundY == null) groundY = horse.getLocation().getY();

        float pitch = (float) lerp(MAX_REAR_PITCH, SLAM_PITCH, progress);
        double lift = lerp(MAX_REAR_LIFT, 0.0, progress);

        Location loc = horse.getLocation().clone();
        loc.setYaw(yaw);
        loc.setPitch(pitch);
        loc.setY(groundY + lift);
        horse.teleport(loc);
    }

    private void forceGroundPose(SkeletonHorse horse, float yaw) {
        UUID id = horse.getUniqueId();
        Double groundY = baseY.get(id);
        if (groundY == null) groundY = horse.getLocation().getY();

        Location loc = horse.getLocation().clone();
        loc.setYaw(yaw);
        loc.setPitch(SLAM_PITCH);
        loc.setY(groundY);
        horse.teleport(loc);
    }

    private void recoverPose(SkeletonHorse horse, float yaw, double progress) {
        UUID id = horse.getUniqueId();
        Double groundY = baseY.get(id);
        if (groundY == null) groundY = horse.getLocation().getY();

        float pitch = (float) lerp(SLAM_PITCH, 0.0, progress);

        Location loc = horse.getLocation().clone();
        loc.setYaw(yaw);
        loc.setPitch(pitch);
        loc.setY(groundY);
        horse.teleport(loc);
    }

    private void spawnRaiseEffect(SkeletonHorse horse, double progress, long tick) {
        World world = horse.getWorld();
        Location body = horse.getLocation().clone().add(0, 0.8, 0);

        world.spawnParticle(Particle.ASH, body, 6, 0.28, 0.18, 0.28, 0.01);
        world.spawnParticle(Particle.SMOKE, body, 4, 0.22, 0.18, 0.22, 0.01);

        Vector forward = flatDirection(horse);
        Vector right = rightVector(forward);
        Location hoofBase = horse.getLocation().clone().add(forward.clone().multiply(0.95)).add(0, 0.08, 0);

        double spread = 0.22 + (progress * 0.15);
        for (int i = -1; i <= 1; i += 2) {
            Location hoof = hoofBase.clone().add(right.clone().multiply(i * 0.28));
            world.spawnParticle(
                    Particle.BLOCK,
                    hoof,
                    4,
                    spread * 0.2, 0.03, spread * 0.2,
                    0.01,
                    Material.SUSPICIOUS_GRAVEL.createBlockData()
            );
            world.spawnParticle(
                    Particle.CLOUD,
                    hoof,
                    2,
                    0.05, 0.01, 0.05,
                    0.003
            );
        }

        if (tick % 3L == 0L) {
            Location chest = horse.getLocation().clone().add(0, 1.15, 0);
            world.spawnParticle(Particle.SMALL_GUST, chest, 2, 0.1, 0.08, 0.1, 0.01);
        }
    }

    private void spawnHoldEffect(SkeletonHorse horse, long tick) {
        World world = horse.getWorld();
        Location chest = horse.getLocation().clone().add(0, 1.0, 0);

        world.spawnParticle(Particle.ASH, chest, 8, 0.35, 0.25, 0.35, 0.01);
        world.spawnParticle(Particle.SMOKE, chest, 5, 0.22, 0.18, 0.22, 0.01);

        Vector forward = flatDirection(horse);
        Location front = horse.getLocation().clone().add(forward.multiply(1.0)).add(0, 0.12, 0);
        world.spawnParticle(
                Particle.BLOCK,
                front,
                6,
                0.22, 0.03, 0.22,
                0.01,
                Material.COARSE_DIRT.createBlockData()
        );

        if (tick % 2L == 0L) {
            world.spawnParticle(Particle.CLOUD, front, 3, 0.08, 0.02, 0.08, 0.002);
        }
    }

    private void spawnDescentEffect(SkeletonHorse horse, double progress) {
        World world = horse.getWorld();
        Vector forward = flatDirection(horse);
        Vector right = rightVector(forward);

        Location hoofBase = horse.getLocation().clone().add(forward.clone().multiply(0.95)).add(0, 0.05, 0);
        double intensity = 0.2 + progress * 0.5;

        for (int i = -1; i <= 1; i += 2) {
            Location hoof = hoofBase.clone().add(right.clone().multiply(i * 0.28));
            world.spawnParticle(
                    Particle.SMOKE,
                    hoof,
                    3,
                    0.04 + intensity * 0.06, 0.01, 0.04 + intensity * 0.06,
                    0.01
            );
        }
    }

    // 시작점은 항상 말의 앞발 쪽
    private Location getShockwaveOrigin(SkeletonHorse horse, float facingYaw) {
        Vector forward = yawToDirection(facingYaw);
        Location origin = horse.getLocation().clone()
                .add(forward.clone().multiply(1.15))
                .add(0, 0.05, 0);
        return stickToGround(horse.getWorld(), origin);
    }

    private void spawnImpactBurst(Location origin) {
        World world = origin.getWorld();
        if (world == null) return;

        Location center = origin.clone().add(0, 0.08, 0);

        world.spawnParticle(Particle.EXPLOSION, center, 1, 0, 0, 0, 0);
        world.spawnParticle(Particle.CLOUD, center, 36, 0.9, 0.08, 0.9, 0.03);
        world.spawnParticle(Particle.SMOKE, center, 34, 0.85, 0.06, 0.85, 0.02);
        world.spawnParticle(
                Particle.BLOCK,
                center,
                75,
                1.0, 0.08, 1.0,
                0.03,
                Material.SUSPICIOUS_GRAVEL.createBlockData()
        );
        world.spawnParticle(
                Particle.BLOCK,
                center,
                48,
                0.85, 0.05, 0.85,
                0.025,
                Material.COARSE_DIRT.createBlockData()
        );
    }

    // 말 -> 고정된 플레이어 방향 연장선으로 HIT_RANGE 만큼 부채꼴
    private void spawnGroundCone(Location origin, float facingYaw) {
        World world = origin.getWorld();
        if (world == null) return;

        Location base = origin.clone().add(0, 0.05, 0);
        Vector forward = yawToDirection(facingYaw);

        double halfAngle = Math.toRadians(HIT_ANGLE_DEG / 2.0);

        for (double radius = 0.8; radius <= HIT_RANGE; radius += 0.45) {
            int points = Math.max(10, (int) Math.round(12 + radius * 5.0));

            for (int i = 0; i <= points; i++) {
                double t = (double) i / (double) points;
                double angle = -halfAngle + (halfAngle * 2.0 * t);

                Vector dir = rotateAroundY(forward.clone(), angle).normalize();
                Location p = base.clone().add(dir.multiply(radius));
                p = stickToGround(world, p);

                world.spawnParticle(
                        Particle.BLOCK,
                        p,
                        3,
                        0.08, 0.02, 0.08,
                        0.01,
                        Material.SUSPICIOUS_GRAVEL.createBlockData()
                );
                world.spawnParticle(
                        Particle.BLOCK,
                        p,
                        2,
                        0.06, 0.015, 0.06,
                        0.01,
                        Material.COARSE_DIRT.createBlockData()
                );
                world.spawnParticle(
                        Particle.CLOUD,
                        p.clone().add(0, 0.03, 0),
                        1,
                        0.04, 0.01, 0.04,
                        0.001
                );
                world.spawnParticle(
                        Particle.SMOKE,
                        p.clone().add(0, 0.05, 0),
                        1,
                        0.03, 0.02, 0.03,
                        0.002
                );
            }
        }
    }

    // 판정도 origin = 말, 방향 = 고정 yaw
    private void damageFrontCone(MonsterInstance inst, SkeletonHorse horse, Location origin, float facingYaw) {
        World world = horse.getWorld();
        Location base = origin.clone().add(0, 0.05, 0);
        Vector forward = yawToDirection(facingYaw);

        double cosThreshold = Math.cos(Math.toRadians(HIT_ANGLE_DEG / 2.0));
        double damage = getSkillDamage(inst);

        for (Player player : world.getPlayers()) {
            if (!isValidPlayer(player)) continue;

            Location playerLoc = player.getLocation();
            Vector to = playerLoc.toVector().subtract(base.toVector());
            double dist = to.clone().setY(0).length();
            if (dist > HIT_RANGE || dist < 0.0001) continue;

            Vector flat = to.clone().setY(0);
            if (flat.lengthSquared() <= 0.0001) continue;
            flat.normalize();

            if (forward.dot(flat) < cosThreshold) continue;

            // 점프해서 발 떠 있으면 충격파 회피
            if (isAirborneForShockwave(player)) continue;

            damagePlayer(inst, player, damage);
            player.setVelocity(player.getVelocity().add(flat.multiply(KNOCKBACK).setY(UPWARD)));

            world.spawnParticle(
                    Particle.BLOCK,
                    player.getLocation().clone().add(0, 0.1, 0),
                    16,
                    0.22, 0.12, 0.22,
                    0.02,
                    Material.SUSPICIOUS_GRAVEL.createBlockData()
            );
            world.spawnParticle(
                    Particle.SMOKE,
                    player.getLocation().clone().add(0, 0.2, 0),
                    8,
                    0.18, 0.12, 0.18,
                    0.01
            );
        }
    }

    private boolean isAirborneForShockwave(Player player) {
        if (player.isFlying() || player.isGliding()) return true;
        if (player.isInsideVehicle()) return false;
        if (player.isOnGround()) return false;

        Location loc = player.getLocation();
        World world = loc.getWorld();
        if (world == null) return false;

        double feetY = loc.getY();
        int blockX = loc.getBlockX();
        int blockZ = loc.getBlockZ();

        int startY = Math.min(world.getMaxHeight() - 1, loc.getBlockY());
        int minY = Math.max(world.getMinHeight(), loc.getBlockY() - 4);

        for (int y = startY; y >= minY; y--) {
            if (world.getBlockAt(blockX, y, blockZ).getType().isSolid()) {
                double topY = y + 1.0;
                return (feetY - topY) > SHOCKWAVE_MAX_FEET_HEIGHT;
            }
        }

        return true;
    }

    private double getSkillDamage(MonsterInstance inst) {
        try {
            return Math.max(1.0, inst.getStats().getAttack() * 1.15);
        } catch (Exception e) {
            return 10.0;
        }
    }

    private Player getNearestPlayer(SkeletonHorse horse, double range) {
        Player nearest = null;
        double best = range * range;

        for (Player p : horse.getWorld().getPlayers()) {
            if (!isValidPlayer(p)) continue;

            double dist = p.getLocation().distanceSquared(horse.getLocation());
            if (dist <= best) {
                best = dist;
                nearest = p;
            }
        }
        return nearest;
    }

    private boolean isValidPlayer(Player p) {
        return p != null
                && p.isOnline()
                && !p.isDead()
                && p.getGameMode() != GameMode.SPECTATOR;
    }

    private float computeYawTowards(Location from, Location to) {
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    private Vector flatDirection(SkeletonHorse horse) {
        Vector forward = horse.getLocation().getDirection().clone().setY(0);
        if (forward.lengthSquared() <= 0.0001) forward = new Vector(0, 0, 1);
        return forward.normalize();
    }

    private Vector yawToDirection(float yaw) {
        double rad = Math.toRadians(yaw);
        double x = -Math.sin(rad);
        double z = Math.cos(rad);
        Vector forward = new Vector(x, 0, z);
        if (forward.lengthSquared() <= 0.0001) forward = new Vector(0, 0, 1);
        return forward.normalize();
    }

    private Vector rotateAroundY(Vector vec, double angle) {
        double cos = Math.cos(angle);
        double sin = Math.sin(angle);
        double x = vec.getX() * cos - vec.getZ() * sin;
        double z = vec.getX() * sin + vec.getZ() * cos;
        return new Vector(x, 0, z);
    }

    private Vector rightVector(Vector forward) {
        return new Vector(-forward.getZ(), 0, forward.getX()).normalize();
    }

    private Location stickToGround(World world, Location loc) {
        int x = loc.getBlockX();
        int z = loc.getBlockZ();
        int startY = Math.max(world.getMinHeight() + 1, loc.getBlockY() + 2);
        int minY = Math.max(world.getMinHeight() + 1, loc.getBlockY() - 3);

        for (int y = startY; y >= minY; y--) {
            if (world.getBlockAt(x, y - 1, z).getType().isSolid()) {
                return new Location(world, loc.getX(), y, loc.getZ(), loc.getYaw(), loc.getPitch());
            }
        }
        return loc;
    }

    private void cancelCastTask(UUID casterId) {
        Integer oldTaskId = castTasks.remove(casterId);
        if (oldTaskId != null) {
            Bukkit.getScheduler().cancelTask(oldTaskId);
        }
    }

    private double lerp(double a, double b, double t) {
        return a + (b - a) * Math.max(0.0, Math.min(1.0, t));
    }

    private double easeOutCubic(double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        return 1.0 - Math.pow(1.0 - t, 3.0);
    }

    private double easeInCubic(double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        return t * t * t;
    }
}
