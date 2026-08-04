package org.y0x79min.rPG_Server.skillsystem.skills.sword;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class TaesanSlashSkill implements ActiveSkill {
    // =========================================================
    // 스킬 판정 설정
    // =========================================================
    private static final double HIT_RADIUS = 5.0;
    private static final double BALDO_HIT_RADIUS_MULTIPLIER = 1.5;
    private static final double HALF_HORIZONTAL_ANGLE_DEG = 60.0;
    private static final double HALF_VERTICAL_ANGLE_DEG = 35.0;
    private static final int MAX_TARGETS = 6;
// 화면 기준 부채꼴 파티클 각도
private static final double SWEEP_PARTICLE_HALF_ANGLE_DEG = 60.0;
    // =========================================================
    // 스킬 연출 설정
    // =========================================================
    private static final int CAST_DELAY_TICKS = 10;
    private static final int ANIMATION_TICKS = 5;

    // 메테오와 같은 1인칭 오른손 위치를 기준으로 하되 파티클 수는 적게 유지
    private static final double CAST_FOCUS_FORWARD_OFFSET = 0.75;
    private static final double CAST_FOCUS_RIGHT_OFFSET = 1.05;
    private static final double CAST_FOCUS_Y_OFFSET = -0.55;
    private static final int CAST_CONVERGE_PARTICLES = 6;

    // 스윕 궤적 반지름 설정
    private static final double SWEEP_RADIUS_START = 3.5;
    private static final double SWEEP_RADIUS_END = 3.5;
    private static final double SWEEP_RADIUS_STEP = 0.45;

    // 한 반지름 지점마다 생성할 스윕 파티클 개수
    private static final int SWEEP_PARTICLES_PER_POINT = 3;

    // 스윕 파티클 랜덤 크기 배율
    private static final double SWEEP_SCALE_MIN = 0.25;
    private static final double SWEEP_SCALE_MAX = 0.55;

    // 위치 랜덤 오차율
    private static final double SWEEP_RANDOM_POSITION_RATE = 0.30;

    // 각 스윕 파티클마다 베는 방향을 조금씩 회전
    private static final double SWEEP_BLADE_ROTATION_RANDOM_DEG = 22.0;

    // 왼쪽 아래 -> 오른쪽 위 ↗ 상승량
    private static final double SWEEP_DIAGONAL_Y_START = -0.25;
    private static final double SWEEP_DIAGONAL_Y_END = 1.55;

    // 스윕 기본 높이
    private static final double SWEEP_Y_PER_RADIUS = 0.06;

    // 베는 선 느낌을 위한 전방 이동 보정
    private static final double SWEEP_BLADE_FORWARD_SHIFT = 0.18;

        // 각 tick마다 현재 베기 각도 주변으로 추가로 퍼지는 부채꼴 두께
    private static final double SWEEP_FAN_THICKNESS_DEG = 14.0;

    // 한 반지름 지점마다 부채꼴 방향을 몇 갈래 찍을지
    private static final int SWEEP_FAN_LINES_PER_RADIUS = 3;


    // =========================================================
    // 추가 파티클 설정
    // =========================================================
    private static final int CRIT_PARTICLES_PER_SWEEP = 1;
    private static final double CRIT_OFFSET = 0.08;
    private static final double CRIT_SPEED = 0.01;

    private static final int ELECTRIC_SPARK_PARTICLES_PER_SWEEP = 1;
    private static final double ELECTRIC_SPARK_OFFSET = 0.06;
    private static final double ELECTRIC_SPARK_SPEED = 0.012;

    private static final int END_ROD_PARTICLES_PER_SWEEP = 1;
    private static final double END_ROD_OFFSET = 0.04;
    private static final double END_ROD_SPEED = 0.003;

    private static final int FIREWORK_PARTICLES_PER_SWEEP = 1;
    private static final double FIREWORK_OFFSET = 0.05;
    private static final double FIREWORK_SPEED = 0.008;

    private static final int DUST_PARTICLES_PER_SWEEP = 1;
    private static final double DUST_OFFSET = 0.05;

    // 타격 이펙트
    private static final int HIT_CRIT_COUNT = 12;
    private static final int HIT_SWEEP_COUNT = 2;
    private static final int HIT_SPARK_COUNT = 8;
    private static final int HIT_END_ROD_COUNT = 5;
    private static final int HIT_FIREWORK_COUNT = 7;
    private static final int HIT_DUST_COUNT = 10;

    // 사운드 틱
    private static final int SOUND_TICK_1 = 0;

    // 더스트 색
    private static final Particle.DustOptions SLASH_DUST_MAIN =
            new Particle.DustOptions(Color.fromRGB(235, 235, 255), 1.2f);
    private static final Particle.DustOptions SLASH_DUST_SUB =
            new Particle.DustOptions(Color.fromRGB(170, 220, 255), 0.9f);
    private static final Particle.DustOptions IMPACT_DUST =
            new Particle.DustOptions(Color.fromRGB(255, 255, 255), 1.35f);

    @Override
    public String id() {
        return "normal.taesan_slash";
    }

    @Override
    public String displayName() {
        return "태산 베기";
    }

    @Override
    public String description(int level) {
        int next = level + 1;

        return "§7태산을 베듯 크게 베어 전방의 "
                + "적 §f§l최대 6마리§7에게 각각 §f§l"
                + (int) Math.round(damagePercent(level)) + "%§7의 피해를 §f§l2회§7 줍니다."
                + "\n§7공격 범위: §f§l전방 " + (int) HIT_RADIUS + "칸"
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(level))
                + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(level))
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%§7, 총 §f§l2회"
                + "\n§7쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초"
                + "\n§7MP소비: §f§l" + (int) Math.round(manaCost(next));
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.SWORD;
    }

    @Override
    public int requiredPlayerLevel() {
        return 22;
    }

    @Override
    public double cooldownSeconds(int level) {
        int safeLevel = Math.min(10, Math.max(1, level));
        return 8.0 - (safeLevel - 1) * (3.0 / 9.0);
    }

    @Override
    public double manaCost(int level) {
        return 100;
    }

    @Override
    public int castDelayTicks(int level) {
        return CAST_DELAY_TICKS;
    }

    @Override
    public int castDelayTicks(Player player, PlayerState state, int level) {
        return BaldoSkill.isEnabled(state) ? 0 : CAST_DELAY_TICKS;
    }

    @Override
    public int recoveryTicks(int level) {
        return 5;
    }

    @Override
    public boolean canCancelRecovery() {
        return false;
    }

    @Override
    public boolean lockMovementDuringCast() {
        return true;
    }

    @Override
    public boolean lockMovementDuringRecovery() {
        return true;
    }

    @Override
    public double damagePercent(int level) {
        return 200.0 + (Math.max(1, level) - 1) * 10.0;
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    @Override
    public void onCastStart(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (BaldoSkill.isEnabled(state)) {
            return;
        }

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || tick >= CAST_DELAY_TICKS) {
                    cancel();
                    return;
                }

                spawnCastingFocus(player, tick);
                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    private void spawnCastingFocus(Player player, int tick) {
        Location eye = player.getEyeLocation();
        World world = eye.getWorld();
        if (world == null) {
            return;
        }

        Vector look = eye.getDirection();
        if (look.lengthSquared() < 0.0001) {
            look = new Vector(0, 0, 1);
        } else {
            look.normalize();
        }

        Vector flatForward = look.clone().setY(0);
        if (flatForward.lengthSquared() < 0.0001) {
            flatForward = new Vector(0, 0, 1);
        } else {
            flatForward.normalize();
        }

        Vector right = new Vector(-flatForward.getZ(), 0, flatForward.getX()).normalize();
        Location hand = eye.clone()
                .add(look.clone().multiply(CAST_FOCUS_FORWARD_OFFSET))
                .add(right.clone().multiply(CAST_FOCUS_RIGHT_OFFSET))
                .add(0, CAST_FOCUS_Y_OFFSET, 0);

        double progress = (tick + 1) / (double) CAST_DELAY_TICKS;
        double radius = 0.62 - (0.32 * progress);
        double angleBase = tick * 0.72;

        for (int i = 0; i < CAST_CONVERGE_PARTICLES; i++) {
            double angle = angleBase + (Math.PI * 2.0 * i / CAST_CONVERGE_PARTICLES);
            double depth = Math.sin(angle * 1.5 + tick * 0.4) * radius * 0.35;

            Location particleLocation = hand.clone()
                    .add(right.clone().multiply(Math.cos(angle) * radius))
                    .add(look.clone().multiply(depth))
                    .add(0, Math.sin(angle) * radius, 0);

            Vector towardHand = hand.toVector().subtract(particleLocation.toVector());
            if (towardHand.lengthSquared() > 0.0001) {
                towardHand.normalize().multiply(0.10 + progress * 0.08);
            }

            world.spawnParticle(
                    Particle.END_ROD,
                    particleLocation,
                    0,
                    towardHand.getX(),
                    towardHand.getY(),
                    towardHand.getZ(),
                    1.0);

            if ((i & 1) == 0) {
                world.spawnParticle(
                        Particle.DUST,
                        particleLocation,
                        1,
                        0,
                        0,
                        0,
                        0,
                        (i & 2) == 0 ? SLASH_DUST_MAIN : IMPACT_DUST,
                        true);
            }
        }

        world.spawnParticle(Particle.DUST, hand, 2, 0.06, 0.05, 0.06, 0, IMPACT_DUST, true);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        JavaPlugin plugin = manager.getPlugin();

        Location castLoc = player.getLocation().clone();
        Location eyeLoc = player.getEyeLocation().clone();
        Location hitOrigin = player.getLocation().clone().add(0, 1.0, 0);
        World world = castLoc.getWorld();
        if (world == null) return false;
        boolean baldoEnabled = BaldoSkill.isEnabled(state);

        Vector look3d = eyeLoc.getDirection();
        if (look3d.lengthSquared() < 0.0001) {
            look3d = new Vector(0, 0, 1);
        } else {
            look3d.normalize();
        }

        Vector flatForward = look3d.clone();
        flatForward.setY(0);
        if (flatForward.lengthSquared() < 0.0001) {
            flatForward = new Vector(0, 0, 1);
        } else {
            flatForward.normalize();
        }

        Vector right = new Vector(-flatForward.getZ(), 0, flatForward.getX());
        if (right.lengthSquared() < 0.0001) {
            right = new Vector(1, 0, 0);
        } else {
            right.normalize();
        }

        String castKey = manager.nextCastKey(player);
        double percent = damagePercent(level);

        world.playSound(castLoc, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 1.1f, 0.75f);
        world.playSound(castLoc, Sound.ITEM_TRIDENT_RIPTIDE_1, 0.75f, 0.85f);
        world.playSound(castLoc, Sound.ENTITY_ILLUSIONER_CAST_SPELL, 0.55f, 1.35f);


        List<LivingEntity> targets = findSectorTargetsLeftToRight(
                manager,
                player,
                hitOrigin, // 실제 몹 검색 중심. 코앞 몹 잡기용
                eyeLoc,    // 시야각 계산 기준. 위아래는 눈 기준으로 봄
                look3d,
                flatForward,
                right,
                baldoEnabled ? HIT_RADIUS * BALDO_HIT_RADIUS_MULTIPLIER : HIT_RADIUS
        );

        if (!baldoEnabled) {
            for (LivingEntity target : targets) {
                if (!target.isValid() || target.isDead()) continue;

                manager.applySkillDamage(player, target, percent, castKey, id());
                manager.applySkillDamage(player, target, percent, castKey, id());
                spawnHitEffect(target);
            }
        }

        if (baldoEnabled) {
            int baldoLevel = state.getNormalSkillLevels().getOrDefault(BaldoSkill.ID, 1);
            BaldoSkill.scheduleEnhancedDamage(
                    manager,
                    player,
                    targets,
                    baldoLevel);
            BaldoSkill.playEnhancedTaesanSlash(manager, player);
            return true;
        }

        Vector finalLook3d = look3d.clone();
        Vector finalRight = right.clone();
        Vector finalUp = finalRight.clone().crossProduct(finalLook3d).normalize();

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    cancel();
                    return;
                }

                if (tick >= ANIMATION_TICKS) {
                    cancel();
                    return;
                }

                Location now = player.getLocation().clone();
                World w = now.getWorld();
                if (w == null) {
                    cancel();
                    return;
                }

                double progress = tick / (double) Math.max(1, ANIMATION_TICKS - 1);
                spawnRandomSweepArc(w, player.getEyeLocation().clone(), finalLook3d, finalRight, finalUp, progress);

                if (tick == SOUND_TICK_1) {
                    float pitch = (float) ThreadLocalRandom.current().nextDouble(0.65, 1.05);
                    w.playSound(now, Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.8f, pitch);
                }

                player.swingMainHand();
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);

        return true;
    }


    private void spawnHitEffect(LivingEntity target) {
        Location hit = target.getLocation().add(0, target.getHeight() * 0.55, 0);
        World world = target.getWorld();

        world.spawnParticle(Particle.CRIT, hit,
                HIT_CRIT_COUNT, 0.22, 0.22, 0.22, 0.02);

        world.spawnParticle(Particle.SWEEP_ATTACK, hit,
                HIT_SWEEP_COUNT, 0.15, 0.15, 0.15, 0.0);

        world.spawnParticle(Particle.ELECTRIC_SPARK, hit,
                HIT_SPARK_COUNT, 0.18, 0.18, 0.18, 0.02);

        world.spawnParticle(Particle.END_ROD, hit,
                HIT_END_ROD_COUNT, 0.16, 0.16, 0.16, 0.008);

        world.spawnParticle(Particle.FIREWORK, hit,
                HIT_FIREWORK_COUNT, 0.18, 0.18, 0.18, 0.02);

        world.spawnParticle(Particle.DUST, hit,
                HIT_DUST_COUNT, 0.20, 0.20, 0.20, 0.0, IMPACT_DUST, true);

        world.playSound(hit, Sound.ENTITY_PLAYER_ATTACK_STRONG, 0.8f, 0.9f);
    }

    private void spawnRandomSweepArc(World world,
                                 Location eyeOrigin,
                                 Vector lookDir,
                                 Vector right,
                                 Vector up,
                                 double progress) {
    ThreadLocalRandom random = ThreadLocalRandom.current();

    // 왼쪽 -> 오른쪽 진행 각도
    double centerAngle = lerp(-SWEEP_PARTICLE_HALF_ANGLE_DEG, SWEEP_PARTICLE_HALF_ANGLE_DEG, progress);

    // 왼쪽 아래 -> 오른쪽 위 ↗
    double diagonalY = lerp(SWEEP_DIAGONAL_Y_START, SWEEP_DIAGONAL_Y_END, progress);

    for (double radius = SWEEP_RADIUS_START; radius <= SWEEP_RADIUS_END; radius += SWEEP_RADIUS_STEP) {

        for (int line = 0; line < SWEEP_FAN_LINES_PER_RADIUS; line++) {

            double lineProgress;
            if (SWEEP_FAN_LINES_PER_RADIUS <= 1) {
                lineProgress = 0.0;
            } else {
                lineProgress = (line / (double) (SWEEP_FAN_LINES_PER_RADIUS - 1)) - 0.5;
            }

            // 현재 베기 각도 주변으로 부채꼴 두께 생성
            double spreadAngle = centerAngle + (lineProgress * SWEEP_FAN_THICKNESS_DEG);

            for (int i = 0; i < SWEEP_PARTICLES_PER_POINT; i++) {

                double posError = radius * SWEEP_RANDOM_POSITION_RATE;

                double randomForward = random.nextDouble(-posError, posError);
                double randomSide = random.nextDouble(-posError, posError);
                double randomUp = random.nextDouble(-posError * 0.05, posError * 0.05);
                double bladeShift = random.nextDouble(-SWEEP_BLADE_FORWARD_SHIFT, SWEEP_BLADE_FORWARD_SHIFT);

                double bladeRot = random.nextDouble(
                        -SWEEP_BLADE_ROTATION_RANDOM_DEG,
                        SWEEP_BLADE_ROTATION_RANDOM_DEG
                );

                // 핵심:
                // lookDir 자체를 right 축 방향으로 회전시켜서 진짜 부채꼴 방향을 만듦.
                Vector fanDir = rotateInLookRightPlane(
                        lookDir,
                        right,
                        spreadAngle + bladeRot
                ).normalize();

                Location pLoc = eyeOrigin.clone()
                        .add(fanDir.clone().multiply(radius + randomForward + bladeShift))
                        .add(right.clone().multiply(randomSide))
                        .add(up.clone().multiply(diagonalY + (radius * SWEEP_Y_PER_RADIUS) + randomUp));

                double wantedScale = random.nextDouble(SWEEP_SCALE_MIN, SWEEP_SCALE_MAX);
                double offsetX = 2.0 - (wantedScale * 2.0);

                world.spawnParticle(
                        Particle.SWEEP_ATTACK,
                        pLoc,
                        0,
                        offsetX,
                        0.0,
                        0.0,
                        0.0
                );

                if (CRIT_PARTICLES_PER_SWEEP > 0) {
                    world.spawnParticle(
                            Particle.CRIT,
                            pLoc,
                            CRIT_PARTICLES_PER_SWEEP,
                            CRIT_OFFSET,
                            CRIT_OFFSET,
                            CRIT_OFFSET,
                            CRIT_SPEED
                    );
                }

                if (i % 2 == 0) {
                    if (ELECTRIC_SPARK_PARTICLES_PER_SWEEP > 0) {
                        world.spawnParticle(
                                Particle.ELECTRIC_SPARK,
                                pLoc,
                                ELECTRIC_SPARK_PARTICLES_PER_SWEEP,
                                ELECTRIC_SPARK_OFFSET,
                                ELECTRIC_SPARK_OFFSET,
                                ELECTRIC_SPARK_OFFSET,
                                ELECTRIC_SPARK_SPEED
                        );
                    }

                    if (END_ROD_PARTICLES_PER_SWEEP > 0) {
                        world.spawnParticle(
                                Particle.END_ROD,
                                pLoc,
                                END_ROD_PARTICLES_PER_SWEEP,
                                END_ROD_OFFSET,
                                END_ROD_OFFSET,
                                END_ROD_OFFSET,
                                END_ROD_SPEED
                        );
                    }

                    if (FIREWORK_PARTICLES_PER_SWEEP > 0) {
                        world.spawnParticle(
                                Particle.FIREWORK,
                                pLoc,
                                FIREWORK_PARTICLES_PER_SWEEP,
                                FIREWORK_OFFSET,
                                FIREWORK_OFFSET,
                                FIREWORK_OFFSET,
                                FIREWORK_SPEED
                        );
                    }

                    if (DUST_PARTICLES_PER_SWEEP > 0) {
                        world.spawnParticle(
                                Particle.DUST,
                                pLoc,
                                DUST_PARTICLES_PER_SWEEP,
                                DUST_OFFSET,
                                DUST_OFFSET,
                                DUST_OFFSET,
                                0.0,
                                random.nextBoolean() ? SLASH_DUST_MAIN : SLASH_DUST_SUB,
                                true
                        );
                    }
                }
            }
        }
    }
}
private Vector rotateInLookRightPlane(Vector lookDir, Vector right, double degrees) {
    double rad = Math.toRadians(degrees);
    double cos = Math.cos(rad);
    double sin = Math.sin(rad);

    return lookDir.clone().multiply(cos)
            .add(right.clone().multiply(sin));
}

    private List<LivingEntity> findSectorTargetsLeftToRight(SkillSystemManager manager,
                                                        Player player,
                                                        Location searchOrigin,
                                                        Location angleOrigin,
                                                        Vector look3d,
                                                        Vector flatForward,
                                                        Vector right,
                                                        double hitRadius) {
        List<SectorTarget> found = new ArrayList<>();
        Set<UUID> added = new HashSet<>();

        for (LivingEntity le : manager.findSkillTargets(player, searchOrigin, hitRadius)) {
            if (le == null || !le.isValid() || le.isDead()) continue;
            if (!added.add(le.getUniqueId())) continue;

            Location body = le.getLocation().add(0, le.getHeight() * 0.5, 0);

            // 거리 판정은 searchOrigin 기준.
            // 이래야 코앞 몹이 잘 잡힘.
            double dist = body.distance(searchOrigin);
            if (dist <= 0.001 || dist > hitRadius) continue;

            // 각도 판정은 angleOrigin, 즉 눈 위치 기준.
            // 이래야 위/아래 시야각이 제대로 반영됨.
            Vector to3d = body.toVector().subtract(angleOrigin.toVector());
            double dist3d = to3d.length();
            if (dist3d <= 0.001) continue;

            Vector toFlat = to3d.clone();
            toFlat.setY(0);

            double flatDist = toFlat.length();
            if (flatDist <= 0.001) continue;

            Vector toFlatNorm = toFlat.clone().normalize();

            // 좌우 수평각 판정
            double dotHorizontal = clamp(toFlatNorm.dot(flatForward), -1.0, 1.0);
            double horizontalAngle = Math.toDegrees(Math.acos(dotHorizontal));
            if (horizontalAngle > HALF_HORIZONTAL_ANGLE_DEG) continue;

            // 위아래 시야각 판정
            double lookFlatLen = Math.sqrt(
                    (look3d.getX() * look3d.getX())
                            + (look3d.getZ() * look3d.getZ())
            );

            double lookPitchDeg = Math.toDegrees(Math.atan2(look3d.getY(), lookFlatLen));
            double targetPitchDeg = Math.toDegrees(Math.atan2(to3d.getY(), flatDist));

            double verticalAngle = Math.abs(targetPitchDeg - lookPitchDeg);
            if (verticalAngle > HALF_VERTICAL_ANGLE_DEG) continue;

            // right 기준 음수면 왼쪽, 양수면 오른쪽
            double signedSide = toFlatNorm.dot(right);

            found.add(new SectorTarget(le, signedSide, dist));
        }

        found.sort(
                Comparator.comparingDouble(SectorTarget::side)
                        .thenComparingDouble(SectorTarget::distance)
        );

        List<LivingEntity> out = new ArrayList<>();
        for (SectorTarget st : found) {
            out.add(st.entity());
            if (out.size() >= MAX_TARGETS) break;
        }

        return out;
    }

    private Vector rotateHorizontal(Vector dir, double degrees) {
        double rad = Math.toRadians(degrees);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);

        double x = dir.getX() * cos - dir.getZ() * sin;
        double z = dir.getX() * sin + dir.getZ() * cos;

        return new Vector(x, 0, z);
    }

    private double lerp(double a, double b, double progress) {
        return a + ((b - a) * clamp(progress, 0.0, 1.0));
    }

    private double clamp(double value, double min, double max) {
        return Math.max(min, Math.min(max, value));
    }

    private record SectorTarget(
            LivingEntity entity,
            double side,
            double distance
    ) {
    }
}
