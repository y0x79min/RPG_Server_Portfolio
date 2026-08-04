package org.y0x79min.rPG_Server.skillsystem.skills.wand;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class FireTornadoSkill implements ActiveSkill {

    public static final String ID = "normal.wand.second.fire_tornado";

    private static final String REQUIRED_ENERGY_BALL_ID = "normal.energy_ball";
    private static final int REQUIRED_ENERGY_BALL_LEVEL = 10;
    private static final String REQUIRED_FIRE_ENCHANT_ID = FireEnchantSkill.ID;
    private static final int REQUIRED_FIRE_ENCHANT_LEVEL = 5;

    private static final double PROJECTILE_RANGE = 10.0;
    private static final double PROJECTILE_SPEED = 0.55;

    private static final double TORNADO_RADIUS = 1.0;
    private static final double TORNADO_HEIGHT = 5.0;
    private static final double HIT_RADIUS = 3;
    private static final double HIT_RADIUS_SQ = HIT_RADIUS * HIT_RADIUS;

    private static final int SPLIT_HITS = 3;
    private static final long SPLIT_HIT_INTERVAL_TICKS = 2L;

    private static final int MAX_DAMAGED_TARGETS = 7;
    private static final int MAX_TARGETS_PER_TICK_SCAN = 12;

    private static final Particle.DustOptions FIRE_DUST = new Particle.DustOptions(Color.fromRGB(255, 80, 20), 1.25f);
    private static final Particle.DustOptions ORANGE_DUST = new Particle.DustOptions(Color.fromRGB(255, 145, 35),
            1.05f);
    private static final Particle.DustOptions DARK_SMOKE_DUST = new Particle.DustOptions(Color.fromRGB(55, 25, 18),
            1.15f);
    private static final Particle.DustOptions CAST_DUST = new Particle.DustOptions(Color.fromRGB(255, 95, 25), 1.05f);

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "플레임 샤워";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        return "§7전방으로 §f§l플레임 샤워§7를 발사합니다."
                + "\n§f§l" + format1(PROJECTILE_RANGE) + "블럭§7 전진하며, 범위에 닿은 적 최대 §f§l"
                + MAX_DAMAGED_TARGETS + "마리§7를 공격합니다."
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(level)) + "%"
                + "\n§7적중 시 §f§l30%§7 확률로 화염 상태를 부여합니다."
                + "\n§e쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(level)) + "초 §7/ §bMP소비: §f§l"
                + (int) Math.round(manaCost(level))
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(next)) + "초";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.WAND;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.SECOND;
    }

    @Override
    public Map<String, Integer> requiredNormalSkillLevels() {
        return Map.of(
                REQUIRED_ENERGY_BALL_ID, REQUIRED_ENERGY_BALL_LEVEL,
                REQUIRED_FIRE_ENCHANT_ID, REQUIRED_FIRE_ENCHANT_LEVEL);
    }

    @Override
    public int requiredPlayerLevel() {
        return 40;
    }

    @Override
    public double cooldownSeconds(int level) {
        int safe = Math.max(1, level);
        double value = 12.0 - Math.min(9, safe - 1) * (4.0 / 9.0);
        return Math.max(8.0, value);
    }

    @Override
    public double manaCost(int level) {
        return 120.0;
    }

    @Override
    public int castDelayTicks(int level) {
        // 마나 진공탄 10틱보다 4틱 더 김.
        return 14;
    }

    @Override
    public int recoveryTicks(int level) {
        return 8;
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
    public boolean lockSkillUseDuringCast() {
        return true;
    }

    @Override
    public boolean lockSkillUseDuringRecovery() {
        return true;
    }

    @Override
    public double damagePercent(int level) {
        // Lv.1 = 155%, Lv.10 = 200%, 이후 계속 성장.
        return 450.0 + Math.max(0, level - 1) * 5.0;
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return player != null && player.isOnline() && !player.isDead();
    }

    @Override
    public void onCastStart(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (player == null || !player.isOnline() || player.isDead()) {
            return;
        }

        World world = player.getWorld();
        world.playSound(player.getLocation(), Sound.BLOCK_FIRE_AMBIENT, SoundCategory.PLAYERS, 0.65f, 1.35f);
        world.playSound(player.getLocation(), Sound.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.35f, 1.65f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    cancel();
                    return;
                }

                int maxTick = castDelayTicks(level);
                if (tick >= maxTick) {
                    cancel();
                    return;
                }

                Location point = getCastPoint(player);
                double progress = (tick + 1) / (double) maxTick;
                spawnCastParticles(world, point, progress, tick);

                if (tick == 6) {
                    world.playSound(point, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.PLAYERS, 0.55f, 1.75f);
                }

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (player == null || !player.isOnline() || player.isDead()) {
            return false;
        }

        Vector direction = player.getEyeLocation().getDirection();
        if (direction.lengthSquared() <= 1.0E-6) {
            direction = new Vector(0.0, 0.0, 1.0);
        }
        direction.setY(0.0);
        if (direction.lengthSquared() <= 1.0E-6) {
            direction = player.getLocation().getDirection().setY(0.0);
        }
        if (direction.lengthSquared() <= 1.0E-6) {
            direction = new Vector(0.0, 0.0, 1.0);
        }
        direction.normalize();

        Location start = player.getLocation().clone()
                .add(direction.clone().multiply(1.25))
                .add(0.0, 0.10, 0.0);

        World world = player.getWorld();
        String castKey = manager.nextCastKey(player);
        SkillSystemManager.SkillDamageSnapshot damageSnapshot = manager.createSkillDamageSnapshot(player);
        int fireEnchantLevel = getFireEnchantLevel(state);

        world.playSound(start, Sound.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.9f, 0.75f);
        world.playSound(start, Sound.ITEM_FIRECHARGE_USE, SoundCategory.PLAYERS, 0.8f, 0.9f);

        Vector finalDirection = direction.clone();
        new BukkitRunnable() {
            double traveled = 0.0;
            int tick = 0;
            final Set<UUID> damaged = new HashSet<>();

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    cancel();
                    return;
                }

                traveled += PROJECTILE_SPEED;
                if (traveled > PROJECTILE_RANGE) {
                    spawnEndBurst(world, start.clone().add(finalDirection.clone().multiply(PROJECTILE_RANGE)));
                    cancel();
                    return;
                }

                Location base = start.clone().add(finalDirection.clone().multiply(traveled));
                spawnTornadoParticles(world, base, finalDirection, tick);
                damageNewTargets(manager, player, base, damaged, level, fireEnchantLevel, castKey, damageSnapshot);

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);

        return true;
    }

    private int getFireEnchantLevel(PlayerState state) {
        if (state == null || state.getNormalSkillLevels() == null) {
            return 1;
        }
        return Math.max(1, state.getNormalSkillLevels().getOrDefault(REQUIRED_FIRE_ENCHANT_ID, 1));
    }

    private Location getCastPoint(Player player) {
        Location eye = player.getEyeLocation().clone();

        Vector aimDir = eye.getDirection();
        if (aimDir.lengthSquared() <= 1.0E-6) {
            aimDir = new Vector(0.0, 0.0, 1.0);
        }
        aimDir.normalize();

        Vector flatForward = player.getLocation().getDirection().clone().setY(0.0);
        if (flatForward.lengthSquared() <= 1.0E-6) {
            flatForward = new Vector(0.0, 0.0, 1.0);
        }
        flatForward.normalize();

        Vector right = new Vector(-flatForward.getZ(), 0.0, flatForward.getX()).normalize();

        // 화면 오른쪽 아래 느낌. 너무 중앙을 가리지 않게 오른쪽/아래로 뺌.
        return eye
                .add(aimDir.clone().multiply(0.55))
                .add(right.clone().multiply(0.78))
                .add(0.0, -0.38, 0.0);
    }

    private void spawnCastParticles(World world, Location point, double progress, int tick) {
        double radius = 0.10 + progress * 0.18;
        world.spawnParticle(Particle.DUST, point, 4, radius, radius * 0.7, radius, 0.0, CAST_DUST, true);
        world.spawnParticle(Particle.FLAME, point, 3, radius * 0.8, radius * 0.55, radius * 0.8, 0.012);

        if (tick % 2 == 0) {
            world.spawnParticle(Particle.SMOKE, point, 1, radius * 0.55, radius * 0.35, radius * 0.55, 0.01);
        }
    }

    private void spawnTornadoParticles(World world, Location base, Vector moveDir, int tick) {
        if (world == null || base == null) {
            return;
        }

        Vector forward = moveDir == null ? new Vector(0, 0, 1) : moveDir.clone();
        forward.setY(0.0);

        if (forward.lengthSquared() <= 1.0E-6) {
            forward = new Vector(0, 0, 1);
        } else {
            forward.normalize();
        }

        Vector right = new Vector(-forward.getZ(), 0.0, forward.getX()).normalize();

        // 진행방향으로 여러 개의 작은 토네이도 덩어리를 만든다.
        // 숫자 올리면 더 꽉 차지만 파티클 많아짐.
        int miniTornadoCount = 3;

        for (int mini = 0; mini < miniTornadoCount; mini++) {
            double miniProgress = mini / (double) Math.max(1, miniTornadoCount - 1);

            // 현재 base 앞쪽으로 작은 토네이도들을 나열.
            // -0.45 ~ +1.15 정도로 분산시켜서 한 덩어리처럼 이어지게 함.
            double forwardOffset = -0.45 + miniProgress * 1.60;
            Location miniBase = base.clone().add(forward.clone().multiply(forwardOffset));

            // 각 미니 토네이도마다 각도 살짝 다르게.
            double phase = tick * 0.35 + mini * 1.85;

            int layers = 9;
            int basePointsPerRing = 5;

            for (int layer = 0; layer < layers; layer++) {
                double progress = layer / (layers - 1.0);
                double y = TORNADO_HEIGHT * progress;

                // 아래 얇고 위 넓은 뒤집힌 원뿔.
                // 미니 토네이도라 기존보다 살짝 압축.
                double radius = TORNADO_RADIUS * (0.10 + Math.pow(progress, 1.30) * 1.05);

                int ringPoints = basePointsPerRing;
                if (progress > 0.55) {
                    ringPoints += 2;
                }
                if (progress > 0.78) {
                    ringPoints += 2;
                }

                for (int i = 0; i < ringPoints; i++) {
                    double angle = phase + Math.PI * 2.0 * i / ringPoints;

                    Vector radial = right.clone().multiply(Math.cos(angle) * radius)
                            .add(forward.clone().multiply(Math.sin(angle) * radius));

                    Location p = miniBase.clone()
                            .add(radial)
                            .add(0.0, y, 0.0);

                    // 변기물처럼 빨려 들어갈 중심점.
                    // 그냥 아래 중심이 아니라, 진행방향 앞 + 아래 중심.
                    Location drain = miniBase.clone()
                            .add(forward.clone().multiply(0.75))
                            .add(0.0, 0.15, 0.0);

                    Vector inward = drain.toVector().subtract(p.toVector());
                    if (inward.lengthSquared() <= 1.0E-6) {
                        inward = forward.clone();
                    } else {
                        inward.normalize();
                    }

                    // 원 둘레를 따라 도는 방향.
                    // 이게 있어야 직선 흡입이 아니라 소용돌이 흡입처럼 보임.
                    Vector tangent = right.clone().multiply(-Math.sin(angle))
                            .add(forward.clone().multiply(Math.cos(angle)));

                    if (tangent.lengthSquared() <= 1.0E-6) {
                        tangent = right.clone();
                    } else {
                        tangent.normalize();
                    }

                    // 위쪽일수록 더 강하게 빨려 들어가고,
                    // 동시에 오른쪽으로 휘면서 내려감.
                    double inwardPower = 0.16 + progress * 0.12;
                    double tangentPower = 0.11 + progress * 0.08;
                    double forwardPower = 0.12 + miniProgress * 0.06;

                    Vector velocity = forward.clone().multiply(forwardPower)
                            .add(inward.multiply(inwardPower))
                            .add(tangent.multiply(tangentPower));

                    world.spawnParticle(
                            Particle.FLAME,
                            p,
                            0,
                            velocity.getX(),
                            velocity.getY(),
                            velocity.getZ(),
                            0.95);
                }
            }

            // 내부 채움. 원뿔이 비어 보이지 않게 랜덤 점도 같은 방식으로 빨려 들어가게 함.
            for (int i = 0; i < 12; i++) {
                double progress = Math.random();
                double y = TORNADO_HEIGHT * progress;

                double maxRadius = TORNADO_RADIUS * (0.06 + Math.pow(progress, 1.30) * 0.68);
                double angle = phase + Math.random() * Math.PI * 2.0;
                double r = Math.sqrt(Math.random()) * maxRadius;

                Vector radial = right.clone().multiply(Math.cos(angle) * r)
                        .add(forward.clone().multiply(Math.sin(angle) * r));

                Location p = miniBase.clone()
                        .add(radial)
                        .add(0.0, y, 0.0);

                Location drain = miniBase.clone()
                        .add(forward.clone().multiply(0.75))
                        .add(0.0, 0.12, 0.0);

                Vector inward = drain.toVector().subtract(p.toVector());
                if (inward.lengthSquared() <= 1.0E-6) {
                    inward = forward.clone();
                } else {
                    inward.normalize();
                }

                Vector tangent = right.clone().multiply(-Math.sin(angle))
                        .add(forward.clone().multiply(Math.cos(angle)));

                if (tangent.lengthSquared() <= 1.0E-6) {
                    tangent = right.clone();
                } else {
                    tangent.normalize();
                }

                Vector velocity = forward.clone().multiply(0.10 + miniProgress * 0.05)
                        .add(inward.multiply(0.14 + progress * 0.08))
                        .add(tangent.multiply(0.09 + progress * 0.06));

                world.spawnParticle(
                        Particle.FLAME,
                        p,
                        0,
                        velocity.getX(),
                        velocity.getY(),
                        velocity.getZ(),
                        0.85);
            }
        }

        if (tick % 5 == 0) {
            world.playSound(
                    base.clone().add(0.0, TORNADO_HEIGHT * 0.5, 0.0),
                    Sound.ITEM_FIRECHARGE_USE,
                    SoundCategory.PLAYERS,
                    0.30f,
                    0.85f);
        }
    }

    private void damageNewTargets(SkillSystemManager manager,
            Player player,
            Location base,
            Set<UUID> damaged,
            int level,
            int fireEnchantLevel,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot damageSnapshot) {
        World world = base.getWorld();
        if (world == null) {
            return;
        }
        if (damaged.size() >= MAX_DAMAGED_TARGETS) {
            return;
        }

        Location scanCenter = base.clone().add(0.0, TORNADO_HEIGHT * 0.5, 0.0);
        int checked = 0;

        for (Entity entity : world.getNearbyEntities(scanCenter, HIT_RADIUS, TORNADO_HEIGHT * 0.55, HIT_RADIUS)) {
            if (damaged.size() >= MAX_DAMAGED_TARGETS) {
                break;
            }
            if (checked++ >= MAX_TARGETS_PER_TICK_SCAN) {
                break;
            }
            if (!(entity instanceof LivingEntity target)) {
                continue;
            }
            if (damaged.contains(target.getUniqueId())) {
                continue;
            }
            if (!manager.isValidSkillTarget(player, target)) {
                continue;
            }
            if (!isInsideTornadoHitArea(base, target)) {
                continue;
            }

            damaged.add(target.getUniqueId());
            applySplitDamage(manager, player, target, level, fireEnchantLevel, castKey, damageSnapshot);
            spawnTargetCatchEffect(target);
        }
    }

    private boolean isInsideTornadoHitArea(Location base, LivingEntity target) {
        Location body = target.getLocation().clone().add(0.0, target.getHeight() * 0.5, 0.0);
        double dx = body.getX() - base.getX();
        double dz = body.getZ() - base.getZ();
        if ((dx * dx + dz * dz) > HIT_RADIUS_SQ) {
            return false;
        }

        double y = body.getY();
        return y >= base.getY() - 0.35 && y <= base.getY() + TORNADO_HEIGHT + 0.65;
    }

    private void applySplitDamage(SkillSystemManager manager,
            Player player,
            LivingEntity target,
            int level,
            int fireEnchantLevel,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot damageSnapshot) {
        double hitDamage = damagePercent(level) / SPLIT_HITS;
        UUID targetId = target.getUniqueId();

        for (int i = 0; i < SPLIT_HITS; i++) {
            final int hitIndex = i;
            manager.getPlugin().getServer().getScheduler().runTaskLater(manager.getPlugin(), () -> {
                if (!player.isOnline() || player.isDead()) {
                    return;
                }
                Entity raw = Bukkit.getEntity(targetId);
                if (!(raw instanceof LivingEntity living) || !living.isValid() || living.isDead()) {
                    return;
                }

                manager.applySkillDamage(
                        player,
                        living,
                        hitDamage,
                        castKey + ".tornado." + targetId + "." + hitIndex,
                        id(),
                        damageSnapshot);

                if (hitIndex == SPLIT_HITS - 1 && fireEnchantLevel > 0) {
                    manager.tryApplyFireEnchantBurn(player, living, fireEnchantLevel, damageSnapshot);
                }
            }, SPLIT_HIT_INTERVAL_TICKS * i);
        }
    }

    private void spawnTargetCatchEffect(LivingEntity target) {
        Location loc = target.getLocation().clone().add(0.0, target.getHeight() * 0.55, 0.0);
        World world = loc.getWorld();
        if (world == null) {
            return;
        }

        world.spawnParticle(Particle.FLAME, loc, 10, 0.25, 0.35, 0.25, 0.025);
        world.spawnParticle(Particle.DUST, loc, 8, 0.24, 0.32, 0.24, 0.0, FIRE_DUST, true);
        world.playSound(loc, Sound.ENTITY_BLAZE_HURT, SoundCategory.PLAYERS, 0.55f, 1.45f);
    }

    private void spawnEndBurst(World world, Location base) {
        Location center = base.clone().add(0.0, TORNADO_HEIGHT * 0.5, 0.0);
        world.spawnParticle(Particle.FLAME, center, 18, 0.75, 1.35, 0.75, 0.035);
        world.spawnParticle(Particle.SMOKE, center, 10, 0.55, 1.15, 0.55, 0.035);
        world.playSound(center, Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.PLAYERS, 0.45f, 1.4f);
    }

    private String format1(double value) {
        return String.format(Locale.US, "%.1f", value);
    }
}
