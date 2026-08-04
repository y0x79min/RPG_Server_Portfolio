package org.y0x79min.rPG_Server.skillsystem.skills.bow;

import org.bukkit.*;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class TripleShotSkill implements ActiveSkill {

    private static final double RANGE = 15.0;
    private static final double HIT_RADIUS = 2.0;
    private static final int MAX_HITS = 7;

    @Override
    public String id() {
        return "normal.triple_shot";
    }

    @Override
    public String displayName() {
        return "트리플샷";
    }

    @Override
    public String description(int level) {
        int next = level + 1;

        return "§7전방으로 사거리 §f§l"+(int)RANGE+"블럭§7인 삼중 관통 화살을 발사해"
                + "\n범위 안의 적 §f§l최대 7마리§7에게 각각 §f§l" + (int) Math.round(damagePercent(level)) + "%§7의 피해를 줍니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(level)) + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(level))
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.BOW;
    }

    @Override
    public int requiredPlayerLevel() {
        return 22;
    }

    @Override
    public double cooldownSeconds(int level) {
        int safeLevel = Math.min(10, Math.max(1, level));
        return 9.0 - (safeLevel - 1) * (2.0 / 9.0);
    }

    @Override
    public double manaCost(int level) {
        return 100;
    }

    @Override
    public int castDelayTicks(int level) {
        return 6;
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
    public double damagePercent(int level) {
        return 350.0 + (Math.max(1, level) - 1) * 18.0;
    }

    @Override
public void onCastStart(SkillSystemManager manager, Player player, PlayerState state, int level) {
    int totalTicks = castDelayTicks(level);
    if (totalTicks <= 0) return;

    World world = player.getWorld();

    // 관통샷처럼 활 당기는 소리
    world.playSound(player.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, 4.1f, 1.20f);

    new BukkitRunnable() {
        int tick = 0;

        @Override
        public void run() {
            if (!player.isOnline() || player.isDead()) {
                cancel();
                return;
            }

            if (tick >= totalTicks) {
                cancel();
                return;
            }

            Location eye = player.getEyeLocation();
            Vector dir = eye.getDirection().normalize();

            Vector right = rightVector(dir);
            Vector up = upVector(dir, right);

            // 캐스팅 파티클 자체를 활 쪽 아래로 내림
            Location bowPoint = eye.clone()
                    .add(dir.clone().multiply(0.65))
                    .add(right.clone().multiply(0.24))
                    .add(up.clone().multiply(-0.40));

            double progress = (tick + 1) / (double) totalTicks;

            Particle.DustOptions cyan = new Particle.DustOptions(Color.fromRGB(55, 235, 255), 1.05f);
            Particle.DustOptions pale = new Particle.DustOptions(Color.fromRGB(185, 255, 255), 0.85f);

            // 모이는 기운
            for (int i = 0; i < 14; i++) {
                double angle = (Math.PI * 2.0 * i / 14.0) + (tick * 0.55);
                double radius = 0.75 - (0.45 * progress);

                Location p = bowPoint.clone()
                        .add(right.clone().multiply(Math.cos(angle) * radius))
                        .add(up.clone().multiply(Math.sin(angle) * radius * 0.45))
                        .add(dir.clone().multiply(0.85 - progress * 0.55));

                world.spawnParticle(
                        Particle.DUST,
                        p,
                        1,
                        0.01,
                        0.01,
                        0.01,
                        0.0,
                        i % 2 == 0 ? cyan : pale,
                        true
                );

                if (i % 4 == 0) {
                    world.spawnParticle(Particle.BUBBLE_POP, p, 1, 0.02, 0.02, 0.02, 0.0);
                }

                if (i % 5 == 0) {
                    world.spawnParticle(Particle.GLOW, p, 1, 0.015, 0.015, 0.015, 0.0);
                }
            }

            // 관통샷처럼 중간 당기는 소리
            if (tick == Math.max(1, totalTicks / 2)) {
                world.playSound(player.getLocation(), Sound.ITEM_CROSSBOW_LOADING_MIDDLE, 2.85f, 1.35f);
            }

            tick++;
        }
    }.runTaskTimer(manager.getPlugin(), 0L, 1L);
}

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        Location eye = player.getEyeLocation().clone();
        Vector centerDir = eye.getDirection().normalize();

        Vector right = rightVector(centerDir);
        Vector visualUp = upVector(centerDir, right);

        Location centerStart = eye.clone()
                .add(centerDir.clone().multiply(0.8))
                .add(right.clone().multiply(0.62))
                .add(visualUp.clone().multiply(-0.16));

        // 이펙트 시작점만 0.3블럭씩 벌림.
        // 판정 시작점은 centerStart 그대로라 중앙 직선 판정은 안 틀어짐.
        Location upStart = centerStart.clone()
                .add(visualUp.clone().multiply(0.30));

        Location leftStart = centerStart.clone()
                .add(right.clone().multiply(-0.65))
                .add(visualUp.clone().multiply(-0.45));

        Location rightStart = centerStart.clone()
                .add(right.clone().multiply(0.65))
                .add(visualUp.clone().multiply(-0.45));

                // 10블럭 앞 중앙 지점에서 3갈래 이펙트가 한번 모이도록 방향 계산
        Location twistPoint = centerStart.clone().add(centerDir.clone().multiply(4.0));

        Vector upShot = twistPoint.toVector()
                .subtract(upStart.toVector())
                .normalize();

        Vector leftDownShot = twistPoint.toVector()
                .subtract(leftStart.toVector())
                .normalize();

        Vector rightDownShot = twistPoint.toVector()
                .subtract(rightStart.toVector())
                .normalize();

        String castKey = manager.nextCastKey(player);
        Set<UUID> hit = new HashSet<>();

        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ARROW_SHOOT, 1.0f, 0.85f);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_GLOW_SQUID_SQUIRT, 0.8f, 1.35f);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, 0.45f, 1.65f);

        startTripleShotLine(
                manager,
                player,
                centerStart.clone(),
                upStart,
                leftStart,
                rightStart,
                centerDir,
                upShot,
                leftDownShot,
                rightDownShot,
                castKey,
                hit,
                level
        );

        return true;
    }

    private void startTripleShotLine(SkillSystemManager manager,
                                 Player player,
                                 Location centerStart,
                                 Location upStart,
                                 Location leftStart,
                                 Location rightStart,
                                 Vector centerDir,
                                 Vector upShot,
                                 Vector leftDownShot,
                                 Vector rightDownShot,
                                 String castKey,
                                 Set<UUID> hit,
                                 int level) {

        final int buildTicks = 8;
        final int fadeTicks = 8;
        final int totalTicks = buildTicks + fadeTicks;

        final double step = 0.5;
        final int segmentCount = (int) Math.floor(RANGE / step) + 1;
        final int segmentsPerTick = (int) Math.ceil((double) segmentCount / buildTicks);

        for (int tick = 0; tick < totalTicks; tick++) {
            final int currentTick = tick;

            Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> {
                if (!player.isOnline() || player.isDead()) return;
                if (hit.size() >= MAX_HITS) return;

                World world = player.getWorld();

                int startIndex;
                int endIndex;

                if (currentTick < buildTicks) {
                    startIndex = 0;
                    endIndex = Math.min(segmentCount - 1, ((currentTick + 1) * segmentsPerTick) - 1);
                } else {
                    int fadeStep = currentTick - buildTicks + 1;
                    startIndex = Math.min(segmentCount - 1, fadeStep * segmentsPerTick);
                    endIndex = segmentCount - 1;
                }

                if (startIndex > endIndex) return;

                for (int i = startIndex; i <= endIndex; i++) {
                    double dist = i * step;

                    Location centerPoint = centerStart.clone().add(centerDir.clone().multiply(dist));

                    Location upPoint = upStart.clone().add(upShot.clone().multiply(dist));
                    Location leftPoint = leftStart.clone().add(leftDownShot.clone().multiply(dist));
                    Location rightPoint = rightStart.clone().add(rightDownShot.clone().multiply(dist));

                    spawnArrowTrail(world, upPoint, i, 0);
                    spawnArrowTrail(world, leftPoint, i, 1);
                    spawnArrowTrail(world, rightPoint, i, 2);

                    // 판정은 이펙트 3갈래가 아니라 중앙 직선 20칸 기준.
                    // 중앙선 주변 반경 3블럭 안 몬스터만 최대 7마리까지 1회 피해.
                    List<LivingEntity> targets = manager.findSkillTargets(player, centerPoint, HIT_RADIUS);
                    targets.sort(Comparator.comparingDouble(le ->
                            le.getLocation().add(0, le.getHeight() * 0.5, 0).distanceSquared(centerPoint)
                    ));

                    for (LivingEntity le : targets) {
                        if (hit.size() >= MAX_HITS) break;
                        if (!hit.add(le.getUniqueId())) continue;

                        manager.applySkillDamage(player, le, damagePercent(level), castKey, id());

                        Location hitLoc = le.getLocation().add(0, le.getHeight() * 0.6, 0);

                        Particle.DustOptions hitDust = new Particle.DustOptions(Color.fromRGB(90, 245, 255), 1.45f);

                        le.getWorld().spawnParticle(Particle.DUST, hitLoc, 18, 0.25, 0.25, 0.25, 0.0, hitDust, true);
                        le.getWorld().spawnParticle(Particle.END_ROD, hitLoc, 10, 0.22, 0.22, 0.22, 0.025);
                        le.getWorld().spawnParticle(Particle.GLOW, hitLoc, 12, 0.28, 0.28, 0.28, 0.02);
                        le.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, hitLoc, 10, 0.24, 0.24, 0.24, 0.025);
                        le.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, hitLoc, 4, 0.18, 0.12, 0.18, 0.0);

                        le.getWorld().playSound(le.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 0.9f, 0.85f);
                        le.getWorld().playSound(le.getLocation(), Sound.ENTITY_GLOW_SQUID_AMBIENT, 0.45f, 1.55f);
                    }

                    if (hit.size() >= MAX_HITS) break;
                }
            }, tick);
        }
    }


private void spawnArrowTrail(World world, Location point, int index, int branch) {
    if (world == null || point == null) return;

    Particle.DustOptions core = new Particle.DustOptions(Color.fromRGB(40, 230, 255), 1.15f);
    Particle.DustOptions pale = new Particle.DustOptions(Color.fromRGB(180, 255, 255), 0.85f);
    Particle.DustOptions deep = new Particle.DustOptions(Color.fromRGB(20, 135, 255), 0.95f);

    Particle.DustOptions dust = switch (branch) {
        case 0 -> pale;
        case 1 -> core;
        case 2 -> deep;
        default -> core;
    };

    // 기존 물빛 코어 파티클은 그대로 유지
    world.spawnParticle(
            Particle.DUST,
            point,
            2,
            0.025,
            0.025,
            0.025,
            0.0,
            dust,
            true
    );


    // 기존 GLOW 유지
    if (index % 2 == 0) {
        world.spawnParticle(
                Particle.GLOW,
                point,
                1,
                0.025,
                0.025,
                0.025,
                0.006
        );
    }

    // END_ROD는 잔상이 너무 오래 남아서 제거
    // 기존 ELECTRIC_SPARK 유지
    if (index % 4 == 0) {
        world.spawnParticle(
                Particle.ELECTRIC_SPARK,
                point,
                1,
                0.035,
                0.035,
                0.035,
                0.01
        );
    }

    // 기존 ENTITY_EFFECT 유지
    if (index % 5 == 0) {
        world.spawnParticle(
                Particle.ENTITY_EFFECT,
                point,
                1,
                0.02,
                0.02,
                0.02,
                0.0,
                Color.fromRGB(80, 240, 255),
                true
        );
    }
}


    private Vector rightVector(Vector dir) {
        Vector flat = dir.clone();
        flat.setY(0.0);

        if (flat.lengthSquared() < 0.0001) {
            return new Vector(1, 0, 0);
        }

        flat.normalize();
        return new Vector(-flat.getZ(), 0, flat.getX()).normalize();
    }

    private Vector upVector(Vector dir, Vector right) {
        Vector up = right.clone().crossProduct(dir).normalize();

        if (up.lengthSquared() < 0.0001) {
            return new Vector(0, 1, 0);
        }

        return up;
    }
}
