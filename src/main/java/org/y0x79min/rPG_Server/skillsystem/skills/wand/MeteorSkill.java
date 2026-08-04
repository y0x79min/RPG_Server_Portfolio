package org.y0x79min.rPG_Server.skillsystem.skills.wand;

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
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager.SkillDamageSnapshot;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public class MeteorSkill implements ActiveSkill {

    public static final String ID = "normal.wand.second.meteor";

    // 조건
    public static final int REQUIRED_PLAYER_LEVEL = 50;
    public static final int REQUIRED_FIRE_TORNADO_LEVEL = 5;

    // 기본 수치
    public static final double MANA_COST = 120.0;
    public static final double COOLDOWN_SECONDS = 20.0;
    public static final int CAST_DELAY_TICKS = 18;
    public static final int RECOVERY_TICKS = 8;

    // 피해
    public static final double DAMAGE_BASE_PERCENT = 150.0;
    public static final double DAMAGE_PER_LEVEL = 2.0;
    public static final int DAMAGE_HITS = 5;
    public static final int DAMAGE_INTERVAL_TICKS = 2;
    public static final double DAMAGE_RADIUS = 6.0;
    public static final double BURN_CHANCE_PERCENT = 50.0;

    // 낙하지점
    public static final double TARGET_FORWARD_DISTANCE = 5.0;
    public static final double IMPACT_Y_OFFSET = 0.20;

    // 캐스팅 파티클 위치: 오른손 쪽으로 빼서 화면 중앙 안 가리게
    public static final double CAST_FOCUS_FORWARD_OFFSET = 0.75;
    public static final double CAST_FOCUS_RIGHT_OFFSET = 1.05;
    public static final double CAST_FOCUS_Y_OFFSET = -0.55;

    // 메테오 낙하 연출
    public static final int METEOR_FALL_TICKS = 24;
    public static final int METEOR_IMPACT_HOLD_TICKS = 10;
    public static final double METEOR_START_HEIGHT = 16.0;

    // 중앙으로 정확히 떨어지게 0
    public static final double METEOR_START_BACK_OFFSET = 0.0;
    public static final double METEOR_START_SIDE_OFFSET = 0.0;

    // 메테오 크기/회전
    public static final double METEOR_CORE_SCALE = 2.84;
    public static final double METEOR_CHUNK_SCALE = 1.08;

    // 떨어지면서 위치 회전 안 함
    public static final double METEOR_ROTATION_SPEED = 0.0;

    // 마름모 각도만 고정
    public static final float METEOR_DIAMOND_X_ROTATION_DEG = 34.0f;
    public static final float METEOR_DIAMOND_Z_ROTATION_DEG = 45.0f;

    // 자체 회전 안 함
    public static final float METEOR_SELF_SPIN_SPEED = 0.0f;

    // BlockDisplay 시각적 불
    // 실제 불 크기는 클라 렌더 의존이라 파티클 화염도 같이 씀
    public static final int METEOR_VISUAL_FIRE_TICKS = 200;

    // 메테오 본체 화염 껍질
    public static final int BODY_FIRE_PARTICLES = 28;
    public static final int BODY_SMOKE_PARTICLES = 8;
    public static final double BODY_FIRE_RADIUS_MULTIPLIER = 0.86;
    public static final double BODY_FIRE_HEIGHT_MULTIPLIER = 0.95;

    // 낙하 파티클
    public static final int FALL_FLAME_PARTICLES = 42;
    public static final int FALL_SMOKE_PARTICLES = 20;
    public static final int FALL_DUST_PARTICLES = 15;
    public static final double FALL_TRAIL_LENGTH = 4.8;
    public static final double FALL_TRAIL_WIDTH = 1.55;

    // 캐스팅 파티클
    public static final int CAST_ORBIT_POINTS = 22;
    public static final double CAST_MAX_RING_RADIUS = 1.15;
    public static final double CAST_COLUMN_HEIGHT = 1.55;

    // 충돌 연출
    public static final int IMPACT_RING_POINTS = 72;
    public static final int IMPACT_FLAME_PARTICLES = 100;
    public static final int IMPACT_SMOKE_PARTICLES = 52;
    public static final int IMPACT_FIREWORK_PARTICLES = 32;
    // 메테오가 땅에 박히는 정도
    public static final double METEOR_LANDED_CENTER_Y_OFFSET = 0.65;

    public static final int MAX_TARGETS = 8;

    private static final Particle.DustOptions CAST_DUST = new Particle.DustOptions(
            Color.fromRGB(255, 85, 25), 1.15f);
    private static final Particle.DustOptions CAST_GOLD_DUST = new Particle.DustOptions(
            Color.fromRGB(255, 190, 45), 1.05f);
    private static final Particle.DustOptions DARK_DUST = new Particle.DustOptions(
            Color.fromRGB(45, 15, 10), 1.35f);
    private static final Particle.DustOptions IMPACT_DUST = new Particle.DustOptions(
            Color.fromRGB(255, 70, 15), 1.55f);
    private static final Particle.DustOptions FIRE_SHELL_DUST = new Particle.DustOptions(
            Color.fromRGB(255, 115, 20), 1.80f);

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "메테오";
    }

    @Override
    public String description(int level) {
        int next = level + 1;

        return "§7정신집중 후 전방 §f§l" + format1(TARGET_FORWARD_DISTANCE) + "블럭§7 지점에 거대한 메테오를 떨어뜨립니다."
                + "\n§7충돌 지점 반경 §f§l" + format1(DAMAGE_RADIUS) + "블럭§7 안의 적 최대 §f§l" + MAX_TARGETS + "§7마리에게"
                + "\n§f§l" + (int) Math.round(damagePercent(level)) + "%§7 피해를 §f§l"
                + DAMAGE_HITS + "회§7 줍니다."
                + "\n§7적중한 적마다 한 번만 §f§l" + (int) BURN_CHANCE_PERCENT + "%§7 확률로 §c화상§7을 부여합니다."
                + "\n§e쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(level))
                + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(level))
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next))
                + "%§7, 총 §f§l" + DAMAGE_HITS + "회";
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
        return Map.of(FireTornadoSkill.ID, REQUIRED_FIRE_TORNADO_LEVEL);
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
    public int stationaryPositionRecordDelayTicks(int level, int castDelayTicks, int recoveryTicks) {
        return Math.max(1, castDelayTicks + recoveryTicks + METEOR_FALL_TICKS + METEOR_IMPACT_HOLD_TICKS
                + DAMAGE_HITS * DAMAGE_INTERVAL_TICKS + 2);
    }

    @Override
    public double damagePercent(int level) {
        return DAMAGE_BASE_PERCENT + Math.max(0, level - 1) * DAMAGE_PER_LEVEL;
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return player != null && player.isOnline() && !player.isDead();
    }

    @Override
    public void onCastStart(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (manager == null || player == null || !player.isOnline() || player.isDead()) {
            return;
        }

        World world = player.getWorld();
        world.playSound(player.getLocation(), Sound.ENTITY_EVOKER_PREPARE_ATTACK, SoundCategory.PLAYERS, 0.85f, 0.65f);
        world.playSound(player.getLocation(), Sound.BLOCK_FIRE_AMBIENT, SoundCategory.PLAYERS, 0.75f, 0.65f);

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

                double progress = (tick + 1) / (double) maxTick;
                spawnCastingFocus(world, player, progress, tick);

                if (tick == 5) {
                    world.playSound(player.getLocation(), Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.PLAYERS,
                            0.75f, 1.45f);
                }
                if (tick == 10) {
                    world.playSound(player.getLocation(), Sound.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 0.65f,
                            0.65f);
                }

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (manager == null || player == null || !player.isOnline() || player.isDead()) {
            return false;
        }

        World world = player.getWorld();
        Vector forward = getFlatForward(player);
        Vector right = makeRightVector(forward);

        // 플레이어가 보는 방향 기준 5블럭 앞 = 스킬 중심
        Location impact = player.getLocation().clone()
                .add(forward.clone().multiply(TARGET_FORWARD_DISTANCE))
                .add(0.0, IMPACT_Y_OFFSET, 0.0);

        // 메테오는 impact 정확히 위에서 떨어짐
        Location start = impact.clone().add(0.0, METEOR_START_HEIGHT, 0.0);

        String castKey = manager.nextCastKey(player);
        SkillDamageSnapshot snapshot = manager.createSkillDamageSnapshot(player);

        world.playSound(player.getLocation(), Sound.ENTITY_EVOKER_CAST_SPELL, SoundCategory.PLAYERS, 0.85f, 0.75f);
        world.playSound(start, Sound.ENTITY_BLAZE_SHOOT, SoundCategory.PLAYERS, 1.0f, 0.55f);

        startMeteorFall(manager, player, world, start, impact, forward, right, level, castKey, snapshot);
        return true;
    }

    private void spawnCastingFocus(World world, Player player, double progress, int tick) {
        Location eye = player.getEyeLocation();
        Vector look = eye.getDirection();
        if (look == null || look.lengthSquared() <= 1.0E-6) {
            look = new Vector(0.0, 0.0, 1.0);
        } else {
            look = look.clone().normalize();
        }

        Vector flatForward = getFlatForward(player);
        Vector right = makeRightVector(flatForward);

        Location base = eye.clone()
                .add(look.clone().multiply(CAST_FOCUS_FORWARD_OFFSET))
                .add(right.clone().multiply(CAST_FOCUS_RIGHT_OFFSET))
                .add(0.0, CAST_FOCUS_Y_OFFSET, 0.0);

        double ringRadius = 0.22 + CAST_MAX_RING_RADIUS * progress;
        double angleBase = tick * 0.55;

        for (int i = 0; i < CAST_ORBIT_POINTS; i++) {
            double t = i / (double) CAST_ORBIT_POINTS;
            double angle = angleBase + t * Math.PI * 2.0;

            double side = Math.cos(angle) * ringRadius;
            double y = Math.sin(angle) * ringRadius;
            double frontWave = Math.sin(angle * 2.0 + tick * 0.35) * 0.10;

            Location p = base.clone()
                    .add(right.clone().multiply(side))
                    .add(look.clone().multiply(frontWave))
                    .add(0.0, y, 0.0);

            Particle.DustOptions dust = (i & 1) == 0 ? CAST_DUST : CAST_GOLD_DUST;
            world.spawnParticle(Particle.DUST, p, 1, dust);

            if (i % 4 == 0) {
                Vector toCenter = base.toVector().subtract(p.toVector());
                if (toCenter.lengthSquared() > 1.0E-6) {
                    toCenter.normalize();
                } else {
                    toCenter = new Vector(0.0, 1.0, 0.0);
                }

                world.spawnParticle(
                        Particle.FLAME,
                        p,
                        0,
                        toCenter.getX() * (0.12 + progress * 0.18),
                        toCenter.getY() * (0.12 + progress * 0.18),
                        toCenter.getZ() * (0.12 + progress * 0.18),
                        0.75);
            }
        }

        for (int i = 0; i < 11; i++) {
            double y = ThreadLocalRandom.current().nextDouble(-0.35, CAST_COLUMN_HEIGHT + progress * 0.85);
            double r = ThreadLocalRandom.current().nextDouble(0.05, 0.24 + progress * 0.45);
            double angle = ThreadLocalRandom.current().nextDouble(0.0, Math.PI * 2.0);

            Location p = base.clone()
                    .add(right.clone().multiply(Math.cos(angle) * r))
                    .add(look.clone().multiply(Math.sin(angle) * r * 0.45))
                    .add(0.0, y, 0.0);

            Vector toCenter = base.toVector().subtract(p.toVector());
            if (toCenter.lengthSquared() > 1.0E-6) {
                toCenter.normalize();
            } else {
                toCenter = new Vector(0.0, 1.0, 0.0);
            }

            world.spawnParticle(
                    Particle.FLAME,
                    p,
                    0,
                    toCenter.getX() * 0.10,
                    0.04 + progress * 0.06,
                    toCenter.getZ() * 0.10,
                    0.65);

            if (i % 3 == 0) {
                world.spawnParticle(Particle.SMOKE, p, 1, 0.035, 0.035, 0.035, 0.01);
            }
        }

        world.spawnParticle(Particle.DUST, base, 8, 0.10, 0.08, 0.10, 0.0, CAST_GOLD_DUST, true);
        world.spawnParticle(Particle.FLAME, base, 5, 0.07, 0.06, 0.07, 0.02);
    }

    private void startMeteorFall(SkillSystemManager manager,
            Player player,
            World world,
            Location start,
            Location impact,
            Vector forward,
            Vector right,
            int level,
            String castKey,
            SkillDamageSnapshot snapshot) {
        final SkillSystemManager finalManager = manager;
        final Player finalPlayer = player;
        final World finalWorld = world;
        final Location finalStart = start.clone();
        final Location finalImpact = impact.clone();
        final Vector finalForward = forward.clone();
        final Vector finalRight = right.clone();
        final int finalLevel = level;
        final String finalCastKey = castKey;
        final SkillDamageSnapshot finalSnapshot = snapshot;
        final MeteorDisplay meteor = spawnMeteorDisplay(finalWorld, finalStart);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!finalPlayer.isOnline() || finalPlayer.isDead()) {
                    meteor.remove();
                    cancel();
                    return;
                }

                double progress = Math.min(1.0, tick / (double) METEOR_FALL_TICKS);
                double eased = easeInOut(progress);

                Location current = lerp(
                        finalStart,
                        finalImpact.clone().add(0.0, METEOR_LANDED_CENTER_Y_OFFSET, 0.0),
                        eased);
                meteor.update(current, finalForward, finalRight, tick);
                spawnMeteorFallParticles(finalWorld, current, finalStart, finalImpact, tick, progress);

                if (tick >= METEOR_FALL_TICKS) {
                    Location landed = finalImpact.clone().add(0.0, METEOR_LANDED_CENTER_Y_OFFSET, 0.0);
                    meteor.update(landed, finalForward, finalRight, tick);
                    triggerMeteorImpact(finalManager, finalPlayer, finalWorld, finalImpact, finalLevel, finalCastKey,
                            finalSnapshot);
                    holdMeteorAfterImpact(finalManager, finalPlayer, finalWorld, meteor, landed, finalForward,
                            finalRight, tick);
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(finalManager.getPlugin(), 0L, 1L);
    }

    private void holdMeteorAfterImpact(SkillSystemManager manager,
            Player player,
            World world,
            MeteorDisplay meteor,
            Location landed,
            Vector forward,
            Vector right,
            int startTick) {
        final Player finalPlayer = player;
        final World finalWorld = world;
        final MeteorDisplay finalMeteor = meteor;
        final Location finalLanded = landed.clone();
        final Vector finalForward = forward.clone();
        final Vector finalRight = right.clone();
        final int finalStartTick = startTick;

        new BukkitRunnable() {
            int holdTick = 0;

            @Override
            public void run() {
                if (!finalPlayer.isOnline() || finalPlayer.isDead()) {
                    finalMeteor.remove();
                    cancel();
                    return;
                }

                if (holdTick >= METEOR_IMPACT_HOLD_TICKS) {
                    finalMeteor.remove();
                    cancel();
                    return;
                }

                finalMeteor.update(finalLanded, finalForward, finalRight, finalStartTick + holdTick);
                spawnMeteorBodyFire(finalWorld, finalLanded, finalStartTick + holdTick);

                Location fire = finalLanded.clone().add(0.0, -1.35, 0.0);
                finalWorld.spawnParticle(Particle.FLAME, fire, 16, 1.25, 0.35, 1.25, 0.055);
                finalWorld.spawnParticle(Particle.SMOKE, fire, 8, 1.15, 0.25, 1.15, 0.035);

                holdTick++;
            }
        }.runTaskTimer(manager.getPlugin(), 1L, 1L);
    }

    private MeteorDisplay spawnMeteorDisplay(World world, Location center) {
        List<MeteorPiece> pieces = new ArrayList<>();

        // 블럭디스플레이 1개만 생성
        pieces.add(spawnMeteorPiece(
                world,
                center,
                Material.MAGMA_BLOCK,
                0.0,
                0.0,
                0.0,
                METEOR_CORE_SCALE));

        return new MeteorDisplay(pieces);
    }

    private MeteorPiece spawnMeteorPiece(World world,
            Location center,
            Material material,
            double offsetX,
            double offsetY,
            double offsetZ,
            double scale) {
        Location loc = center.clone().add(offsetX, offsetY, offsetZ);

        BlockDisplay display = (BlockDisplay) world.spawnEntity(loc, EntityType.BLOCK_DISPLAY);
        BlockData data = material.createBlockData();

        display.setBlock(data);
        display.setPersistent(false);
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(1);
        display.setBrightness(new Display.Brightness(15, 15));

        // 블럭디스플레이 자체에 불붙은 표시
        display.setVisualFire(true);
        display.setFireTicks(METEOR_VISUAL_FIRE_TICKS);

        double rotationOffset = (offsetX * 0.37) + (offsetY * 0.51) + (offsetZ * 0.29);
        MeteorPiece piece = new MeteorPiece(display, new Vector(offsetX, offsetY, offsetZ), scale, rotationOffset);
        piece.updateTransform(0);

        return piece;
    }

    private void spawnMeteorFallParticles(World world,
            Location current,
            Location start,
            Location impact,
            int tick,
            double progress) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        Vector fallDir = impact.toVector().subtract(start.toVector());
        if (fallDir.lengthSquared() <= 1.0E-6) {
            fallDir = new Vector(0.0, -1.0, 0.0);
        } else {
            fallDir.normalize();
        }

        Vector backward = fallDir.clone().multiply(-1.0);
        Vector right = makeRightVectorFromDirection(fallDir);
        Vector upSide = right.clone().crossProduct(fallDir);
        if (upSide.lengthSquared() <= 1.0E-6) {
            upSide = new Vector(0.0, 1.0, 0.0);
        } else {
            upSide.normalize();
        }

        for (int i = 0; i < FALL_FLAME_PARTICLES; i++) {
            double back = random.nextDouble(0.35, FALL_TRAIL_LENGTH);
            double spread = random.nextDouble(0.0, FALL_TRAIL_WIDTH);
            double angle = random.nextDouble(0.0, Math.PI * 2.0);

            Location p = current.clone()
                    .add(backward.clone().multiply(back))
                    .add(right.clone().multiply(Math.cos(angle) * spread))
                    .add(upSide.clone().multiply(Math.sin(angle) * spread));

            world.spawnParticle(Particle.FLAME, p, 1, 0.10, 0.10, 0.10, 0.045);
        }

        for (int i = 0; i < FALL_SMOKE_PARTICLES; i++) {
            double back = random.nextDouble(0.8, FALL_TRAIL_LENGTH + 1.5);
            double spread = random.nextDouble(0.2, FALL_TRAIL_WIDTH + 0.9);
            double angle = random.nextDouble(0.0, Math.PI * 2.0);

            Location p = current.clone()
                    .add(backward.clone().multiply(back))
                    .add(right.clone().multiply(Math.cos(angle) * spread))
                    .add(upSide.clone().multiply(Math.sin(angle) * spread));

            world.spawnParticle(Particle.SMOKE, p, 1, 0.16, 0.16, 0.16, 0.035);
        }

        for (int i = 0; i < FALL_DUST_PARTICLES; i++) {
            double back = random.nextDouble(0.15, 2.2);
            double spread = random.nextDouble(0.0, 1.05);
            double angle = random.nextDouble(0.0, Math.PI * 2.0);

            Location p = current.clone()
                    .add(backward.clone().multiply(back))
                    .add(right.clone().multiply(Math.cos(angle) * spread))
                    .add(upSide.clone().multiply(Math.sin(angle) * spread));

            world.spawnParticle(Particle.DUST, p, 1, random.nextBoolean() ? IMPACT_DUST : DARK_DUST);
        }

        spawnMeteorBodyFire(world, current, tick);

        if (tick % 4 == 0) {
            world.playSound(current, Sound.BLOCK_FIRE_AMBIENT, SoundCategory.PLAYERS, 0.42f, 0.55f);
        }

        if (progress > 0.72 && tick % 2 == 0) {
            world.spawnParticle(Particle.FIREWORK, current, 5, 0.45, 0.45, 0.45, 0.04);
        }
    }

    private void spawnMeteorBodyFire(World world, Location center, int tick) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        double radius = METEOR_CORE_SCALE * BODY_FIRE_RADIUS_MULTIPLIER;
        double height = METEOR_CORE_SCALE * BODY_FIRE_HEIGHT_MULTIPLIER;

        for (int i = 0; i < BODY_FIRE_PARTICLES; i++) {
            double angle = random.nextDouble(0.0, Math.PI * 2.0);
            double r = random.nextDouble(radius * 0.28, radius);
            double y = random.nextDouble(-height * 0.48, height * 0.56);

            Location p = center.clone()
                    .add(Math.cos(angle) * r, y, Math.sin(angle) * r);

            world.spawnParticle(Particle.FLAME, p, 1, 0.06, 0.08, 0.06, 0.035);

            if (i % 5 == 0) {
                world.spawnParticle(Particle.DUST, p, 1, random.nextBoolean() ? FIRE_SHELL_DUST : IMPACT_DUST);
            }
        }

        for (int i = 0; i < BODY_SMOKE_PARTICLES; i++) {
            double angle = random.nextDouble(0.0, Math.PI * 2.0);
            double r = random.nextDouble(radius * 0.35, radius * 1.1);
            double y = random.nextDouble(-height * 0.45, height * 0.55);

            Location p = center.clone()
                    .add(Math.cos(angle) * r, y, Math.sin(angle) * r);

            world.spawnParticle(Particle.SMOKE, p, 1, 0.08, 0.08, 0.08, 0.025);
        }

        if (tick % 3 == 0) {
            world.spawnParticle(Particle.FLAME, center, 16, radius * 0.65, height * 0.38, radius * 0.65, 0.045);
            world.spawnParticle(Particle.DUST, center, 8, radius * 0.55, height * 0.28, radius * 0.55, 0.0,
                    FIRE_SHELL_DUST, true);
        }
    }

    private void triggerMeteorImpact(SkillSystemManager manager,
            Player player,
            World world,
            Location impact,
            int level,
            String castKey,
            SkillDamageSnapshot snapshot) {
        world.playSound(impact, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 1.35f, 0.55f);
        world.playSound(impact, Sound.ENTITY_FIREWORK_ROCKET_BLAST, SoundCategory.PLAYERS, 1.1f, 0.65f);
        world.playSound(impact, Sound.ITEM_FIRECHARGE_USE, SoundCategory.PLAYERS, 1.0f, 0.75f);

        spawnImpactParticles(world, impact);
        startMeteorDamage(manager, player, impact, level, castKey, snapshot);
    }

    private void spawnImpactParticles(World world, Location center) {
        world.spawnParticle(Particle.EXPLOSION, center, 4, 1.2, 0.45, 1.2, 0.0);
        world.spawnParticle(Particle.FIREWORK, center.clone().add(0.0, 0.8, 0.0), IMPACT_FIREWORK_PARTICLES, 1.65, 0.85,
                1.65, 0.08);
        world.spawnParticle(Particle.FLAME, center, IMPACT_FLAME_PARTICLES, 2.6, 0.65, 2.6, 0.11);
        world.spawnParticle(Particle.SMOKE, center, IMPACT_SMOKE_PARTICLES, 2.4, 0.85, 2.4, 0.075);
        world.spawnParticle(Particle.DUST, center.clone().add(0.0, 0.35, 0.0), 42, 1.75, 0.35, 1.75, 0.0, IMPACT_DUST,
                true);

        for (int ring = 0; ring < 3; ring++) {
            double radius = 1.4 + ring * 1.55;
            double y = 0.12 + ring * 0.06;

            for (int i = 0; i < IMPACT_RING_POINTS; i++) {
                double angle = i / (double) IMPACT_RING_POINTS * Math.PI * 2.0;
                Location p = center.clone()
                        .add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);

                Vector out = p.toVector().subtract(center.toVector());
                if (out.lengthSquared() <= 1.0E-6) {
                    out = new Vector(1.0, 0.0, 0.0);
                } else {
                    out.normalize();
                }

                world.spawnParticle(
                        Particle.FLAME,
                        p,
                        0,
                        out.getX() * (0.35 + ring * 0.10),
                        0.06 + ring * 0.02,
                        out.getZ() * (0.35 + ring * 0.10),
                        0.92);

                if (i % 4 == 0) {
                    world.spawnParticle(Particle.DUST, p, 1, ring % 2 == 0 ? IMPACT_DUST : DARK_DUST);
                }
            }
        }
    }

    private void startMeteorDamage(SkillSystemManager manager,
            Player player,
            Location center,
            int level,
            String castKey,
            SkillDamageSnapshot snapshot) {
        final SkillSystemManager finalManager = manager;
        final Player finalPlayer = player;
        final Location finalCenter = center.clone();
        final int finalLevel = level;
        final String finalCastKey = castKey;
        final SkillDamageSnapshot finalSnapshot = snapshot;
        final double percent = damagePercent(finalLevel);
        PlayerState currentState = finalManager.getPlugin().getPlayerStateManager().getState(finalPlayer.getUniqueId());
        final int fireEnchantLevel = currentState == null
                ? 1
                : Math.max(1, currentState.getNormalSkillLevels().getOrDefault(FireEnchantSkill.ID, 1));

        // 이 시전에서 데미지 받을 수 있는 대상 최대 8마리 제한
        final Set<UUID> damagedTargets = new HashSet<>();

        new BukkitRunnable() {
            int hit = 0;

            @Override
            public void run() {
                if (!finalPlayer.isOnline() || finalPlayer.isDead() || hit >= DAMAGE_HITS) {
                    cancel();
                    return;
                }

                pulseMeteorDamage(finalManager, finalPlayer, finalCenter, percent, hit, finalCastKey, finalSnapshot,
                        damagedTargets, fireEnchantLevel);
                spawnDamagePulse(finalCenter.getWorld(), finalCenter, hit);

                hit++;
            }
        }.runTaskTimer(finalManager.getPlugin(), 0L, Math.max(1L, DAMAGE_INTERVAL_TICKS));
    }

    private void pulseMeteorDamage(SkillSystemManager manager,
            Player player,
            Location center,
            double percent,
            int hitIndex,
            String castKey,
            SkillDamageSnapshot snapshot,
            Set<UUID> damagedTargets,
            int fireEnchantLevel) {
        List<LivingEntity> targets = manager.findSkillTargets(player, center, DAMAGE_RADIUS);

        // 가까운 적부터 최대 8마리 잡히게 정렬
        targets.sort(java.util.Comparator.comparingDouble(target -> target.getLocation().distanceSquared(center)));

        for (LivingEntity target : targets) {
            if (target == null || !target.isValid() || target.isDead()) {
                continue;
            }
            if (target.getLocation().distanceSquared(center) > DAMAGE_RADIUS * DAMAGE_RADIUS) {
                continue;
            }

            UUID targetId = target.getUniqueId();

            // 새 대상이면 최대 8마리까지만 등록
            boolean firstHit = !damagedTargets.contains(targetId);
            if (firstHit) {
                if (damagedTargets.size() >= MAX_TARGETS) {
                    continue;
                }
                damagedTargets.add(targetId);
            }

            String hitKey = castKey + ".meteor." + targetId + "." + hitIndex;
            manager.applySkillDamage(player, target, percent, hitKey, ID, snapshot);
            if (firstHit) {
                manager.tryApplyFireEnchantBurn(player, target, fireEnchantLevel, snapshot, BURN_CHANCE_PERCENT);
            }

            Location hitLoc = target.getLocation().add(0.0, target.getHeight() * 0.55, 0.0);
            target.getWorld().spawnParticle(Particle.FLAME, hitLoc, 10, 0.25, 0.22, 0.25, 0.035);
            target.getWorld().spawnParticle(Particle.DUST, hitLoc, 8, 0.22, 0.20, 0.22, 0.0, IMPACT_DUST, true);
        }
    }

    private void spawnDamagePulse(World world, Location center, int hit) {
        double radius = 1.2 + hit * 0.85;

        for (int i = 0; i < 42; i++) {
            double angle = i / 42.0 * Math.PI * 2.0;
            Location p = center.clone().add(Math.cos(angle) * radius, 0.18, Math.sin(angle) * radius);

            Vector out = p.toVector().subtract(center.toVector());
            if (out.lengthSquared() <= 1.0E-6) {
                out = new Vector(1.0, 0.0, 0.0);
            } else {
                out.normalize();
            }

            world.spawnParticle(
                    Particle.FLAME,
                    p,
                    0,
                    out.getX() * 0.22,
                    0.045,
                    out.getZ() * 0.22,
                    0.82);
        }

        if (hit % 2 == 0) {
            world.spawnParticle(Particle.SMOKE, center.clone().add(0.0, 0.25, 0.0), 12, radius * 0.35, 0.15,
                    radius * 0.35, 0.035);
        }
    }

    private static Vector getFlatForward(Player player) {
        Vector forward = player.getEyeLocation().getDirection();
        if (forward == null || forward.lengthSquared() <= 1.0E-6) {
            forward = new Vector(0.0, 0.0, 1.0);
        } else {
            forward = forward.clone();
        }

        forward.setY(0.0);
        if (forward.lengthSquared() <= 1.0E-6) {
            forward = player.getLocation().getDirection().clone();
            forward.setY(0.0);
        }
        if (forward.lengthSquared() <= 1.0E-6) {
            forward = new Vector(0.0, 0.0, 1.0);
        }

        return forward.normalize();
    }

    private static Vector makeRightVector(Vector forward) {
        Vector right = new Vector(-forward.getZ(), 0.0, forward.getX());
        if (right.lengthSquared() <= 1.0E-6) {
            return new Vector(1.0, 0.0, 0.0);
        }
        return right.normalize();
    }

    private static Vector makeRightVectorFromDirection(Vector direction) {
        Vector flat = direction.clone();
        flat.setY(0.0);

        if (flat.lengthSquared() <= 1.0E-6) {
            return new Vector(1.0, 0.0, 0.0);
        }

        flat.normalize();
        return new Vector(-flat.getZ(), 0.0, flat.getX()).normalize();
    }

    private static Location lerp(Location a, Location b, double t) {
        double x = a.getX() + (b.getX() - a.getX()) * t;
        double y = a.getY() + (b.getY() - a.getY()) * t;
        double z = a.getZ() + (b.getZ() - a.getZ()) * t;
        return new Location(a.getWorld(), x, y, z, a.getYaw(), a.getPitch());
    }

    private static double easeInOut(double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        return t < 0.5
                ? 2.0 * t * t
                : 1.0 - Math.pow(-2.0 * t + 2.0, 2.0) / 2.0;
    }

    private static String format1(double v) {
        return String.format(Locale.US, "%.1f", v);
    }

    private static final class MeteorDisplay {
        private final List<MeteorPiece> pieces;

        private MeteorDisplay(List<MeteorPiece> pieces) {
            this.pieces = pieces;
        }

        private void update(Location center, Vector forward, Vector right, int tick) {
            for (MeteorPiece piece : pieces) {
                Location loc = center.clone().add(piece.offset)
                        .add(right.clone().multiply(-1.55));
                if (piece.display != null && piece.display.isValid()) {
                    piece.display.teleport(loc);

                    // tick 넣어도 이제 회전값은 고정됨
                    piece.updateTransform(tick);
                    piece.display.setFireTicks(METEOR_VISUAL_FIRE_TICKS);
                }
            }
        }

        private void remove() {
            for (MeteorPiece piece : pieces) {
                if (piece.display != null && piece.display.isValid()) {
                    piece.display.remove();
                }
            }
            pieces.clear();
        }
    }

    private static final class MeteorPiece {
        private final BlockDisplay display;
        private final Vector offset;
        private final double scale;
        private final double rotationOffset;

        private MeteorPiece(BlockDisplay display, Vector offset, double scale, double rotationOffset) {
            this.display = display;
            this.offset = offset;
            this.scale = scale;
            this.rotationOffset = rotationOffset;
        }

        private void updateTransform(int tick) {
            if (display == null || !display.isValid()) {
                return;
            }

            float xRot = (float) Math.toRadians(METEOR_DIAMOND_X_ROTATION_DEG);
            float zRot = (float) Math.toRadians(METEOR_DIAMOND_Z_ROTATION_DEG);

            // 마름모 각도만 고정. 떨어지면서 빙글빙글 안 돎.
            Quaternionf rotation = new Quaternionf()
                    .rotateX(xRot)
                    .rotateZ(zRot);

            display.setTransformation(new Transformation(
                    new Vector3f((float) (-scale / 2.0), (float) (-scale / 2.0), (float) (-scale / 2.0)),
                    rotation,
                    new Vector3f((float) scale, (float) scale, (float) scale),
                    new Quaternionf()));
        }
    }
}
