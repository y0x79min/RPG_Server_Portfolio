package org.y0x79min.rPG_Server.skillsystem.skills.sword;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public final class BaldoSkill implements ActiveSkill {

    public static final String ID = "normal.sword.third.baldo";
    public static final int REQUIRED_PLAYER_LEVEL = 70;
    public static final int REQUIRED_EOGIYEONGGEOM_LEVEL = 10;

    private static final int CAST_PARTICLE_POINTS = 405;
    private static final int DARK_FLASH_COUNT = 5;
    private static final double SLASH_FORWARD_DISTANCE = 3.45;
    private static final double SLASH_HALF_WIDTH = 2.75 * 3.0;
    private static final double SLASH_HALF_HEIGHT = 1.55 * 3.0;
    private static final double PARTICLE_THICKNESS = 0.075 * 3.0;
    private static final long DISPLAY_HOLD_TICKS = 12L;
    private static final long TARGET_DISPLAY_HOLD_TICKS = 9L;
    private static final int ADDITIONAL_HIT_COUNT = 5;
    private static final long ADDITIONAL_HIT_INTERVAL_TICKS = 2L;
    private static final double MAIN_TRAIL_THICKNESS = 0.1;
    private static final double TARGET_TRAIL_THICKNESS = 0.005;

    private static final Particle.DustOptions DARK_EDGE_DUST = new Particle.DustOptions(
            Color.fromRGB(8, 5, 14), 1.10f);
    private static final Particle.DustOptions DARK_CORE_DUST = new Particle.DustOptions(
            Color.fromRGB(55, 28, 90), 0.90f);
    private static final Particle.DustOptions DARK_INNER_DUST = new Particle.DustOptions(
            Color.fromRGB(105, 55, 145), 0.65f);
    private static final Particle.DustOptions TARGET_DARK_EDGE_DUST = new Particle.DustOptions(
            Color.fromRGB(8, 5, 14), 0.55f);
    private static final Particle.DustOptions TARGET_DARK_CORE_DUST = new Particle.DustOptions(
            Color.fromRGB(55, 28, 90), 0.45f);
    private static final Color DARK_FLASH_COLOR = Color.fromRGB(0, 0, 0);

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "발도술";
    }

    @Override
    public String description(int level) {
        return "§7활성화하면 §f§l태산 베기§7를 발도술로 강화합니다."
                + "\n§7태산 베기의 공격 범위가 §f§l1.5배§7 증가합니다."
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(level))
                + "%§7, 총 §f§l" + ADDITIONAL_HIT_COUNT + "회"
                + "\n§7태산 베기의 MP 소비량과 쿨타임은 그대로 유지됩니다."
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(level + 1))
                + "%§7, 총 §f§l" + ADDITIONAL_HIT_COUNT + "회";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.SWORD;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.THIRD;
    }

    @Override
    public boolean toggleSkill() {
        return true;
    }

    @Override
    public Map<String, Integer> requiredNormalSkillLevels() {
        return Map.of(EogiyeonggeomSkill.ID, REQUIRED_EOGIYEONGGEOM_LEVEL);
    }

    @Override
    public int requiredPlayerLevel() {
        return REQUIRED_PLAYER_LEVEL;
    }

    @Override
    public double cooldownSeconds(int level) {
        return 0.0;
    }

    @Override
    public double manaCost(int level) {
        return 0.0;
    }

    @Override
    public int castDelayTicks(int level) {
        return 0;
    }

    @Override
    public int recoveryTicks(int level) {
        return 0;
    }

    @Override
    public boolean canCancelRecovery() {
        return true;
    }

    @Override
    public boolean lockMovementDuringCast() {
        return false;
    }

    @Override
    public boolean lockMovementDuringRecovery() {
        return false;
    }

    @Override
    public boolean lockSkillUseDuringCast() {
        return false;
    }

    @Override
    public boolean lockSkillUseDuringRecovery() {
        return false;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    @Override
    public double damagePercent(int level) {
        return 150.0 + Math.max(0, level - 1) * 3.0;
    }

    public static boolean isEnabled(PlayerState state) {
        return state != null
                && state.isThirdJobCompleted()
                && state.getLevel() >= REQUIRED_PLAYER_LEVEL
                && state.getNormalSkillLevels().getOrDefault(EogiyeonggeomSkill.ID, 1) >= REQUIRED_EOGIYEONGGEOM_LEVEL
                && state.isNormalSkillEnabled(ID);
    }

    public static void playEnhancedTaesanSlash(SkillSystemManager manager, Player player) {
        if (manager == null || player == null || !player.isOnline() || player.isDead()) {
            return;
        }

        Location eye = player.getEyeLocation().clone();
        World world = eye.getWorld();
        if (world == null) {
            return;
        }

        Vector forward = safeDirection(eye.getDirection());
        Vector right = forward.clone().crossProduct(new Vector(0, 1, 0));
        if (right.lengthSquared() <= 1.0E-6) {
            right = new Vector(1, 0, 0);
        } else {
            right.normalize();
        }
        Vector up = right.clone().crossProduct(forward).normalize();

        Location center = eye.clone().add(forward.clone().multiply(SLASH_FORWARD_DISTANCE));
        Location start = center.clone()
                .subtract(right.clone().multiply(SLASH_HALF_WIDTH))
                .subtract(up.clone().multiply(SLASH_HALF_HEIGHT));
        Location end = center.clone()
                .add(right.clone().multiply(SLASH_HALF_WIDTH))
                .add(up.clone().multiply(SLASH_HALF_HEIGHT));

        BlockDisplay trail = spawnGrowingTrail(world, start);
        world.playSound(player.getLocation(), Sound.ENTITY_WITHER_SHOOT, SoundCategory.PLAYERS, 0.48f, 1.65f);
        world.playSound(player.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, SoundCategory.PLAYERS, 0.72f, 0.75f);

        spawnStraightSlashSegment(world, start, end, right, up, 0.0, 1.0);
        spawnDarkFlashes(world, start, end, right, up);
        updateGrowingTrail(trail, start, end, MAIN_TRAIL_THICKNESS);
        player.swingMainHand();
        manager.getPlugin().getServer().getScheduler().runTaskLater(
                manager.getPlugin(),
                () -> removeTrail(trail),
                DISPLAY_HOLD_TICKS);
    }

    public static void scheduleEnhancedDamage(
            SkillSystemManager manager,
            Player player,
            List<LivingEntity> targets,
            int level) {
        if (manager == null || player == null || targets == null || targets.isEmpty()) {
            return;
        }

        List<LivingEntity> hitTargets = new ArrayList<>(targets);
        String baldoCastKey = manager.nextCastKey(player) + ".baldo";
        SkillSystemManager.SkillDamageSnapshot snapshot = manager.createSkillDamageSnapshot(player);
        double damagePercent = new BaldoSkill().damagePercent(level);

        for (int hitIndex = 0; hitIndex < ADDITIONAL_HIT_COUNT; hitIndex++) {
            final int currentHit = hitIndex;
            manager.getPlugin().getServer().getScheduler().runTaskLater(manager.getPlugin(), () -> {
                if (!player.isOnline() || player.isDead()) {
                    return;
                }

                for (LivingEntity target : hitTargets) {
                    if (target == null || !target.isValid() || target.isDead()
                            || !manager.isValidSkillTarget(player, target)) {
                        continue;
                    }

                    if (currentHit == 0) {
                        spawnEnhancedHitEffect(target);
                    }

                    manager.applySkillDamage(
                            player,
                            target,
                            damagePercent,
                            baldoCastKey,
                            ID,
                            snapshot);
                    playTargetHitEffect(manager, target);
                }
            }, DISPLAY_HOLD_TICKS + hitIndex * ADDITIONAL_HIT_INTERVAL_TICKS);
        }
    }

    public static void spawnEnhancedHitEffect(LivingEntity target) {
        if (target == null || !target.isValid() || target.isDead()) {
            return;
        }

        Location hit = target.getLocation().clone().add(0, target.getHeight() * 0.55, 0);
        World world = hit.getWorld();
        if (world == null) {
            return;
        }

        world.spawnParticle(Particle.DUST, hit, 12, 0.22, 0.22, 0.22, 0, TARGET_DARK_EDGE_DUST, true);
        world.spawnParticle(Particle.DUST, hit, 8, 0.18, 0.18, 0.18, 0, TARGET_DARK_CORE_DUST, true);
        world.spawnParticle(Particle.WITCH, hit, 5, 0.18, 0.18, 0.18, 0.015);
        world.playSound(hit, Sound.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.PLAYERS, 0.8f, 0.72f);
    }

    private static void spawnStraightSlashSegment(
            World world,
            Location start,
            Location end,
            Vector right,
            Vector up,
            double fromProgress,
            double toProgress) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        for (int i = 0; i < CAST_PARTICLE_POINTS; i++) {
            double pointProgress = i / (double) Math.max(1, CAST_PARTICLE_POINTS - 1);
            double progress = fromProgress + (toProgress - fromProgress) * pointProgress;
            Location point = interpolate(start, end, progress)
                    .add(right.clone().multiply(random.nextDouble(-PARTICLE_THICKNESS, PARTICLE_THICKNESS)))
                    .add(up.clone().multiply(random.nextDouble(-PARTICLE_THICKNESS, PARTICLE_THICKNESS)));

            world.spawnParticle(Particle.DUST, point, 1, 0.01, 0.01, 0.01, 0, DARK_EDGE_DUST, true);
            world.spawnParticle(Particle.DUST, point, 1, 0.014, 0.014, 0.014, 0, DARK_CORE_DUST, true);

            if ((i & 1) == 0) {
                world.spawnParticle(Particle.DUST, point, 1, 0.006, 0.006, 0.006, 0, DARK_INNER_DUST, true);
            }
            if (i % 4 == 0) {
                world.spawnParticle(Particle.WITCH, point, 1, 0.02, 0.02, 0.02, 0);
            }
        }
    }

    private static void spawnDarkFlashes(
            World world,
            Location start,
            Location end,
            Vector right,
            Vector up) {
        ThreadLocalRandom random = ThreadLocalRandom.current();

        for (int i = 0; i < DARK_FLASH_COUNT; i++) {
            double progress = (i + 0.5) / DARK_FLASH_COUNT;
            Location flash = interpolate(start, end, progress)
                    .add(right.clone().multiply(random.nextDouble(-0.12, 0.12)))
                    .add(up.clone().multiply(random.nextDouble(-0.12, 0.12)));

            world.spawnParticle(
                    Particle.FLASH,
                    flash,
                    1,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    DARK_FLASH_COLOR,
                    true);
        }
    }

    private static BlockDisplay spawnGrowingTrail(World world, Location start) {
        Location spawnLocation = start.clone();
        spawnLocation.setYaw(0);
        spawnLocation.setPitch(0);

        BlockDisplay display = (BlockDisplay) world.spawnEntity(spawnLocation, EntityType.BLOCK_DISPLAY);
        display.setRotation(0, 0);
        display.setBlock(Material.BLACK_STAINED_GLASS.createBlockData());
        display.setBillboard(Display.Billboard.FIXED);
        display.setPersistent(false);
        display.setGlowing(true);
        display.setGlowColorOverride(Color.BLACK);
        display.setBrightness(new Display.Brightness(15, 15));
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(0);
        display.setTeleportDuration(0);
        display.setViewRange(32.0f);
        return display;
    }

    private static void updateGrowingTrail(
            BlockDisplay display,
            Location start,
            Location current,
            double thickness) {
        if (display == null || !display.isValid() || start == null || current == null) {
            return;
        }

        Vector delta = current.toVector().subtract(start.toVector());
        double length = delta.length();
        if (length <= 1.0E-4) {
            return;
        }

        Vector direction = delta.clone().normalize();
        Location midpoint = start.clone().add(delta.multiply(0.5));
        midpoint.setYaw(0);
        midpoint.setPitch(0);
        display.teleport(midpoint);
        display.setRotation(0, 0);

        Quaternionf rotation = new Quaternionf().rotationTo(
                0, 1, 0,
                (float) direction.getX(),
                (float) direction.getY(),
                (float) direction.getZ());
        float safeThickness = (float) Math.max(0.01, thickness);
        Vector3f translation = new Vector3f(safeThickness * 0.5f, (float) length * 0.5f,
                safeThickness * 0.5f);
        rotation.transform(translation);
        translation.negate();

        display.setTransformation(new Transformation(
                translation,
                rotation,
                new Vector3f(safeThickness, (float) length, safeThickness),
                new Quaternionf()));
    }

    private static void playTargetHitEffect(SkillSystemManager manager, LivingEntity target) {
        World world = target.getWorld();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        Location center = target.getLocation().clone().add(
                random.nextDouble(-0.18, 0.18),
                random.nextDouble(target.getHeight() * 0.18, target.getHeight() * 0.88),
                random.nextDouble(-0.18, 0.18));

        Vector direction = new Vector(
                random.nextDouble(-1.0, 1.0),
                random.nextDouble(-0.75, 0.76),
                random.nextDouble(-1.0, 1.0));
        if (direction.lengthSquared() <= 1.0E-6) {
            direction = new Vector(1, 0.35, 0);
        } else {
            direction.normalize();
        }

        double halfLength = random.nextDouble(0.85, 1.30);
        Location start = center.clone().subtract(direction.clone().multiply(halfLength));
        Location end = center.clone().add(direction.clone().multiply(halfLength));
        BlockDisplay hitTrail = spawnGrowingTrail(world, start);

        world.playSound(center, Sound.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.PLAYERS, 0.72f,
                random.nextFloat(0.75f, 1.05f));
        world.playSound(center, Sound.BLOCK_GLASS_HIT, SoundCategory.PLAYERS, 0.55f,
                random.nextFloat(0.85f, 1.25f));

        spawnTargetSlashParticles(world, start, end, 0.0, 1.0);
        updateGrowingTrail(hitTrail, start, end, TARGET_TRAIL_THICKNESS);
        manager.getPlugin().getServer().getScheduler().runTaskLater(
                manager.getPlugin(),
                () -> removeTrail(hitTrail),
                TARGET_DISPLAY_HOLD_TICKS);
    }

    private static void spawnTargetSlashParticles(
            World world,
            Location start,
            Location end,
            double fromProgress,
            double toProgress) {
        for (int i = 0; i < 16; i++) {
            double pointProgress = i / 15.0;
            double progress = fromProgress + (toProgress - fromProgress) * pointProgress;
            Location point = interpolate(start, end, progress);
            world.spawnParticle(Particle.DUST, point, 1, 0.005, 0.005, 0.005, 0,
                    TARGET_DARK_EDGE_DUST, true);
            if ((i & 1) == 0) {
                world.spawnParticle(Particle.DUST, point, 1, 0.004, 0.004, 0.004, 0,
                        TARGET_DARK_CORE_DUST, true);
            }
        }
    }

    private static Location interpolate(Location start, Location end, double progress) {
        double safeProgress = Math.max(0, Math.min(1, progress));
        return start.clone().add(end.toVector().subtract(start.toVector()).multiply(safeProgress));
    }

    private static Vector safeDirection(Vector direction) {
        if (direction == null || direction.lengthSquared() <= 1.0E-6) {
            return new Vector(0, 0, 1);
        }
        return direction.clone().normalize();
    }

    private static void removeTrail(BlockDisplay display) {
        if (display != null && display.isValid()) {
            display.remove();
        }
    }
}
