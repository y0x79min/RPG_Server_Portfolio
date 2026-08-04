package org.y0x79min.rPG_Server.skillsystem.skills.bow;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager.SkillDamageSnapshot;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public class BackstepShotSkill implements ActiveSkill {

    public static final String ID = "normal.bow.second.backstep_shot";

    // 조건
    public static final int REQUIRED_PLAYER_LEVEL = 50;
    public static final int REQUIRED_ARROW_BOOM_LEVEL = 5;

    // 기본 수치
    public static final double MANA_COST = 120.0;
    public static final double COOLDOWN_SECONDS = 20.0;
    public static final int CAST_DELAY_TICKS = 6;
    public static final int RECOVERY_TICKS = 4;
    public static final int DAMAGE_HITS = 5;
    public static final int DAMAGE_HIT_INTERVAL_TICKS = 1;
    public static final int MAX_TARGETS = 7;

    // 시작 위치
    public static final double START_FORWARD_OFFSET = 0.85;
    public static final double START_Y_OFFSET = -0.12;

    // 플레이어 빽스텝 힘
    public static final double BACKSTEP_BACK_POWER = 1.15;
    public static final double BACKSTEP_UP_POWER = 0.46;

    // 폭죽형 탄 줄기 조절값
    public static final int BURST_TRAIL_COUNT = 30; // 탄 줄기 개수
    public static final int BURST_TRAIL_LIFETIME_TICKS = 11; // 줄기 생존 틱
    public static final double BURST_FORWARD_SPEED = 1.25; // 진행방향 기본 속도
    public static final double BURST_FORWARD_RANDOM = 0.35; // 진행방향 속도 랜덤 추가
    public static final double BURST_SIDE_SPEED = 0.62; // 좌우 퍼짐
    public static final double BURST_UP_SPEED = 0.36; // 위쪽 퍼짐
    public static final double BURST_DOWN_SPEED = -0.03; // 아래쪽 시작 퍼짐
    public static final double BURST_GRAVITY_PER_TICK = 0.085; // 중력
    public static final double BURST_DRAG = 0.985; // 공기저항 느낌
    public static final double BURST_START_SPREAD = 0.10; // 시작점 랜덤 퍼짐
    public static final double BURST_PARTICLE_STEP = 0.16; // 줄기 보간 간격
    public static final double BURST_HIT_RADIUS = 0.95; // 줄기 주변 피격 반경
    public static final int BURST_FIREWORK_EVERY = 5; // 몇 스텝마다 폭죽 보조 파티클

    // 파티클 색/크기
    public static final float BLUE_DUST_SIZE = 1.25f;
    public static final float CYAN_DUST_SIZE = 1.05f;

    private static final Particle.DustOptions BLUE_DUST = new Particle.DustOptions(
            Color.fromRGB(45, 130, 255), BLUE_DUST_SIZE);
    private static final Particle.DustOptions CYAN_DUST = new Particle.DustOptions(
            Color.fromRGB(40, 255, 230), CYAN_DUST_SIZE);

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "빽스텝샷";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        return "§7바라보는 방향으로 화약탄을 터뜨립니다."
                + "\n§7플레이어는 반동으로 뒤쪽으로 튕겨나가며 거리를 벌립니다."
                + "\n§7적 최대 §f§l" + MAX_TARGETS + "마리§7를 공격합니다."
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(level))
                + "%§7, 총 §f§l" + DAMAGE_HITS + "회"
                + "\n§e쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(level))
                + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(level))
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next))
                + "%§7, 총 §f§l" + DAMAGE_HITS + "회";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.BOW;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.SECOND;
    }

    @Override
    public Map<String, Integer> requiredNormalSkillLevels() {
        return Map.of(ArrowBoomSkill.ID, REQUIRED_ARROW_BOOM_LEVEL);
    }

    @Override
    public int requiredPlayerLevel() {
        return REQUIRED_PLAYER_LEVEL;
    }

    @Override
    public double cooldownSeconds(int level) {
        // 테스트 끝나면 아래로 복구
        return COOLDOWN_SECONDS;
        // return 1.0;
    }

    @Override
    public double manaCost(int level) {
        return MANA_COST;
    }

    @Override
    public int castDelayTicks(int level) {
        return CAST_DELAY_TICKS;
    }

    @Override
    public int recoveryTicks(int level) {
        return RECOVERY_TICKS;
    }

    @Override
    public boolean canCancelRecovery() {
        return false;
    }

    @Override
    public boolean lockMovementDuringRecovery() {
        // 빽스텝 속도가 후딜 이동 잠금에 잡아먹히지 않게 둠.
        return false;
    }

    @Override
    public int stationaryPositionRecordDelayTicks(int level, int castDelayTicks, int recoveryTicks) {
        return Math.max(1, castDelayTicks + recoveryTicks + BURST_TRAIL_LIFETIME_TICKS + 1);
    }

    @Override
    public double damagePercent(int level) {
        return 150.0 + Math.max(0, level - 1) * 2.0;
    }

    @Override
    public void onCastStart(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (player == null || !player.isOnline()) {
            return;
        }

        World world = player.getWorld();
        Location eye = player.getEyeLocation();
        Vector dir = safeNormalize(eye.getDirection(), new Vector(0.0, 0.0, 1.0));
        Location point = eye.clone().add(dir.clone().multiply(0.75)).add(0.0, START_Y_OFFSET, 0.0);

        world.playSound(player.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, SoundCategory.PLAYERS, 0.65f, 1.75f);
        world.spawnParticle(Particle.DUST, point, 12, 0.12, 0.08, 0.12, 0.0, CYAN_DUST, true);
        world.spawnParticle(Particle.ELECTRIC_SPARK, point, 5, 0.08, 0.06, 0.08, 0.01);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (manager == null || player == null || !player.isOnline() || player.isDead()) {
            return false;
        }

        Location eye = player.getEyeLocation().clone();
        World world = eye.getWorld();
        if (world == null) {
            return false;
        }

        Vector forward = safeNormalize(eye.getDirection(), new Vector(0.0, 0.0, 1.0));
        Vector right = makeRightVector(forward);
        Vector up = makeUpVector(forward, right);
        Location start = eye.clone().add(forward.clone().multiply(START_FORWARD_OFFSET)).add(0.0, START_Y_OFFSET, 0.0);

        applyBackstepVelocity(player, forward);
        world.playSound(player.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, SoundCategory.PLAYERS, 0.82f, 1.45f);
        world.playSound(player.getLocation(), Sound.ITEM_CROSSBOW_SHOOT, SoundCategory.PLAYERS, 0.72f, 1.85f);

        String castKey = manager.nextCastKey(player);
        SkillDamageSnapshot snapshot = manager.createSkillDamageSnapshot(player);
        double percent = damagePercent(level);
        startForwardBurst(manager, player, world, start, forward, right, up, percent, castKey, snapshot);
        return true;
    }

    private void applyBackstepVelocity(Player player, Vector forward) {
        Vector horizontalForward = forward.clone();
        horizontalForward.setY(0.0);
        horizontalForward = safeNormalize(horizontalForward, new Vector(0.0, 0.0, 1.0));

        Vector velocity = horizontalForward.multiply(-BACKSTEP_BACK_POWER);
        velocity.setY(BACKSTEP_UP_POWER);
        final Vector finalVelocity = velocity;
        player.setVelocity(finalVelocity);
    }

    private void startForwardBurst(SkillSystemManager manager, Player player, World world, Location start,
            Vector forward, Vector right, Vector up, double percent, String castKey, SkillDamageSnapshot snapshot) {
        final SkillSystemManager finalManager = manager;
        final Player finalPlayer = player;
        final World finalWorld = world;
        final Location finalStart = start.clone();
        final Vector finalForward = forward.clone();
        final Vector finalRight = right.clone();
        final Vector finalUp = up.clone();
        final double finalPercent = percent;
        final String finalCastKey = castKey;
        final SkillDamageSnapshot finalSnapshot = snapshot;
        final List<BurstTrail> trails = createBurstTrails(finalStart, finalForward, finalRight, finalUp);
        final Set<UUID> damagedTargets = new HashSet<>();

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!finalPlayer.isOnline() || finalPlayer.isDead()) {
                    cancel();
                    return;
                }
                if (tick >= BURST_TRAIL_LIFETIME_TICKS || trails.isEmpty()) {
                    cancel();
                    return;
                }

                tickBurstTrails(finalWorld, trails, tick == 0);
                damageAroundTrails(finalManager, finalPlayer, trails, finalPercent, finalCastKey, finalSnapshot,
                        damagedTargets);

                trails.removeIf(trail -> trail.life <= 0);
                tick++;
            }
        }.runTaskTimer(finalManager.getPlugin(), 0L, 1L);
    }

    private List<BurstTrail> createBurstTrails(Location start, Vector forward, Vector right, Vector up) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<BurstTrail> trails = new ArrayList<>(BURST_TRAIL_COUNT);

        for (int i = 0; i < BURST_TRAIL_COUNT; i++) {
            double side = random.nextDouble(-BURST_SIDE_SPEED, BURST_SIDE_SPEED);
            double vertical = random.nextDouble(BURST_DOWN_SPEED, BURST_UP_SPEED);
            double forwardSpeed = BURST_FORWARD_SPEED + random.nextDouble(0.0, BURST_FORWARD_RANDOM);

            Location spawn = start.clone()
                    .add(forward.clone().multiply(0.35))
                    .add(right.clone().multiply(random.nextDouble(-BURST_START_SPREAD, BURST_START_SPREAD)))
                    .add(up.clone().multiply(random.nextDouble(-0.04, BURST_START_SPREAD)));

            Vector velocity = forward.clone().multiply(forwardSpeed)
                    .add(right.clone().multiply(side))
                    .add(up.clone().multiply(vertical));

            Particle.DustOptions dust = (i & 1) == 0 ? BLUE_DUST : CYAN_DUST;
            trails.add(new BurstTrail(spawn, velocity, BURST_TRAIL_LIFETIME_TICKS, dust));
        }

        return trails;
    }

    private void tickBurstTrails(World world, List<BurstTrail> trails, boolean firstTick) {
        if (firstTick && !trails.isEmpty()) {
            Location origin = trails.get(0).position.clone();
            world.spawnParticle(Particle.FIREWORK, origin, 18, 0.10, 0.08, 0.10, 0.02);
            world.spawnParticle(Particle.ELECTRIC_SPARK, origin, 10, 0.08, 0.06, 0.08, 0.01);
        }

        for (BurstTrail trail : trails) {
            if (trail.life <= 0) {
                continue;
            }

            trail.previousPosition = trail.position.clone();

            trail.position.add(trail.velocity);
            trail.velocity.multiply(BURST_DRAG);
            trail.velocity.setY(trail.velocity.getY() - BURST_GRAVITY_PER_TICK);
            trail.life--;

            Vector segment = trail.position.toVector().subtract(trail.previousPosition.toVector());
            double segmentLength = segment.length();

            int steps = Math.max(1, (int) Math.ceil(segmentLength / BURST_PARTICLE_STEP));
            Vector step = segment.clone().multiply(1.0 / steps);
            Location draw = trail.previousPosition.clone();

            for (int i = 0; i <= steps; i++) {
                world.spawnParticle(Particle.DUST, draw, 1, trail.dust);

                if (i % BURST_FIREWORK_EVERY == 0) {
                    world.spawnParticle(Particle.FIREWORK, draw, 1, 0.0, 0.0, 0.0, 0.0);
                }
                if ((i & 1) == 0) {
                    world.spawnParticle(Particle.ELECTRIC_SPARK, draw, 1, 0.0, 0.0, 0.0, 0.0);
                }

                draw.add(step);
            }
        }
    }

    private void damageAroundTrails(SkillSystemManager manager, Player player, List<BurstTrail> trails,
            double percent, String castKey, SkillDamageSnapshot snapshot, Set<UUID> damagedTargets) {
        if (damagedTargets.size() >= MAX_TARGETS) {
            return;
        }

        for (BurstTrail trail : trails) {
            if (damagedTargets.size() >= MAX_TARGETS) {
                return;
            }
            if (trail.life < 0) {
                continue;
            }

            Vector segment = trail.position.toVector().subtract(trail.previousPosition.toVector());
            double segmentLength = segment.length();

            Location mid = trail.previousPosition.clone().add(segment.clone().multiply(0.5));
            double searchRadius = Math.max(BURST_HIT_RADIUS + 0.35, BURST_HIT_RADIUS + (segmentLength * 0.5));

            List<LivingEntity> targets = manager.findSkillTargets(player, mid, searchRadius);
            targets.sort(java.util.Comparator.comparingDouble(target -> target.getLocation().distanceSquared(mid)));

            for (LivingEntity target : targets) {
                if (damagedTargets.size() >= MAX_TARGETS) {
                    return;
                }
                if (target == null || !target.isValid() || target.isDead()) {
                    continue;
                }
                if (damagedTargets.contains(target.getUniqueId())) {
                    continue;
                }
                if (!isNearTrailSegment(target, trail.previousPosition, trail.position, BURST_HIT_RADIUS)) {
                    continue;
                }

                damagedTargets.add(target.getUniqueId());
                startFiveHitDamage(manager, player, target, percent, castKey, snapshot);
            }
        }
    }

    private void startFiveHitDamage(SkillSystemManager manager, Player player, LivingEntity target, double percent,
            String castKey, SkillDamageSnapshot snapshot) {
        final SkillSystemManager finalManager = manager;
        final Player finalPlayer = player;
        final LivingEntity finalTarget = target;
        final double finalPercent = percent;
        final String finalCastKey = castKey;
        final SkillDamageSnapshot finalSnapshot = snapshot;

        new BukkitRunnable() {
            int hit = 0;

            @Override
            public void run() {
                if (!finalPlayer.isOnline() || finalPlayer.isDead() || finalTarget == null || !finalTarget.isValid()
                        || finalTarget.isDead() || hit >= DAMAGE_HITS) {
                    cancel();
                    return;
                }

                String hitKey = finalCastKey + ".backstep." + finalTarget.getUniqueId() + "." + hit;
                finalManager.applySkillDamage(finalPlayer, finalTarget, finalPercent, hitKey, ID, finalSnapshot);
                finalTarget.getWorld().spawnParticle(
                        Particle.DUST,
                        finalTarget.getLocation().add(0.0, finalTarget.getHeight() * 0.55, 0.0),
                        8,
                        0.20,
                        0.20,
                        0.20,
                        0.0,
                        hit % 2 == 0 ? BLUE_DUST : CYAN_DUST,
                        true);
                hit++;
            }
        }.runTaskTimer(finalManager.getPlugin(), 0L, Math.max(1L, DAMAGE_HIT_INTERVAL_TICKS));
    }

    private boolean isNearTrailSegment(LivingEntity target, Location from, Location to, double radius) {
        Location body = target.getLocation().add(0.0, target.getHeight() * 0.5, 0.0);

        double distanceSq = distancePointToSegmentSquared(
                body.toVector(),
                from.toVector(),
                to.toVector());

        return distanceSq <= radius * radius;
    }

    private double distancePointToSegmentSquared(Vector point, Vector segA, Vector segB) {
        Vector ab = segB.clone().subtract(segA);
        double abLenSq = ab.lengthSquared();

        if (abLenSq <= 1.0E-8) {
            Vector diff = point.clone().subtract(segA);
            return diff.lengthSquared();
        }

        double t = point.clone().subtract(segA).dot(ab) / abLenSq;
        t = Math.max(0.0, Math.min(1.0, t));

        Vector closest = segA.clone().add(ab.multiply(t));
        Vector diff = point.clone().subtract(closest);
        return diff.lengthSquared();
    }

    private static Vector makeRightVector(Vector forward) {
        Vector rawRight = forward.clone().crossProduct(new Vector(0.0, 1.0, 0.0));
        return safeNormalize(rawRight, new Vector(1.0, 0.0, 0.0));
    }

    private static Vector makeUpVector(Vector forward, Vector right) {
        Vector rawUp = right.clone().crossProduct(forward);
        return safeNormalize(rawUp, new Vector(0.0, 1.0, 0.0));
    }

    private static Vector safeNormalize(Vector vector, Vector fallback) {
        if (vector == null || vector.lengthSquared() <= 0.000001) {
            return fallback.clone();
        }
        return vector.clone().normalize();
    }

    private static final class BurstTrail {
        private Location previousPosition;
        private final Location position;
        private final Vector velocity;
        private int life;
        private final Particle.DustOptions dust;

        private BurstTrail(Location start, Vector velocity, int life, Particle.DustOptions dust) {
            this.previousPosition = start.clone();
            this.position = start.clone();
            this.velocity = velocity.clone();
            this.life = life;
            this.dust = dust;
        }
    }
}
