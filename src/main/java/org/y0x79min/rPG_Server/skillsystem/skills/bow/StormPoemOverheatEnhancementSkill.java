package org.y0x79min.rPG_Server.skillsystem.skills.bow;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public final class StormPoemOverheatEnhancementSkill implements ActiveSkill {

    public static final String ID = "normal.bow.third.storm_poem_overheat_enhancement";
    public static final int REQUIRED_PLAYER_LEVEL = 70;
    public static final int REQUIRED_STORM_POEM2_LEVEL = 10;

    public static final int VOLLEY_COUNT = 30;
    public static final int ARROWS_PER_VOLLEY = 3;
    public static final int MAX_TARGETS = 8;
    public static final double RADIUS = 6.0;
    public static final double BASE_BONUS_DAMAGE_PERCENT = 10.0;
    public static final double BONUS_DAMAGE_PERCENT_PER_LEVEL = 0.5;
    public static final int COMPRESSED_DAMAGE_HITS = StormPoem2Skill.OVERHEAT_TOTAL_ARROWS / 2;
    public static final long COMPRESSED_DAMAGE_INTERVAL_TICKS =
            StormPoem2Skill.OVERHEAT_SHOT_INTERVAL_TICKS * 2L;

    private static final String SOURCE_TAG = "rpg_storm_poem_overheat_enhancement_source";
    private static final String TRIGGERED_TAG = "rpg_storm_poem_overheat_enhancement_triggered";
    private static final String CANCELLED_TAG = "rpg_storm_poem_overheat_enhancement_cancelled";
    private static final String LAUNCHER_TAG = "rpg_storm_poem_overheat_launcher";
    private static final String TNT_DISPLAY_TAG = "rpg_storm_poem_overheat_tnt_display";

    private static final double ARROW_SPEED = 3.0;
    private static final float VISUAL_ARROW_SCALE = 0.5f;
    private static final float LAUNCHER_SCALE = 1.5f;
    private static final double LAUNCHER_HEIGHT_OFFSET = 1.8;
    private static final double LAUNCHER_RECOIL_DISTANCE = 0.38;
    private static final double EXPLOSION_RADIUS = ArrowBoomSkill.PARTICLE_RADIUS / 3.0;

    private static final Particle.DustOptions TRAIL_RED = new Particle.DustOptions(
            Color.fromRGB(255, 45, 25), 1.1f);
    private static final Particle.DustOptions TRAIL_ORANGE = new Particle.DustOptions(
            Color.fromRGB(255, 95, 35), 0.85f);
    private static final Particle.DustOptions AREA_RED = new Particle.DustOptions(
            Color.fromRGB(255, 35, 20), 1.15f);
    private static final Particle.DustOptions AREA_ORANGE = new Particle.DustOptions(
            Color.fromRGB(255, 125, 25), 0.95f);
    private static final Particle.DustOptions LAUNCHER_RED = new Particle.DustOptions(
            Color.fromRGB(255, 35, 15), 1.35f);
    private static final Particle.DustOptions LAUNCHER_ORANGE = new Particle.DustOptions(
            Color.fromRGB(255, 150, 25), 1.05f);
    private static final Particle.DustOptions HIT_RED = new Particle.DustOptions(
            Color.fromRGB(255, 50, 25), 1.0f);
    private static final Quaternionf VISUAL_ARROW_LEFT_ROTATION =
            new Quaternionf(new AxisAngle4f((float) Math.toRadians(-45.0), 0f, 0f, 1f));
    private static final Quaternionf VISUAL_ARROW_RIGHT_ROTATION =
            new Quaternionf(new AxisAngle4f((float) Math.toRadians(90.0), 0f, 0f, 1f));
    private static final Quaternionf VISUAL_ARROW_DOWN_RIGHT_ROTATION =
            new Quaternionf(new AxisAngle4f((float) Math.toRadians(-90.0), 0f, 0f, 1f));

    private final Set<Display> activeDisplays = new HashSet<>();

    public static double bonusDamagePercent(int level) {
        return BASE_BONUS_DAMAGE_PERCENT + Math.max(0, level - 1) * BONUS_DAMAGE_PERCENT_PER_LEVEL;
    }

    public static double enhancedOverheatDamagePercent(int stormPoemLevel, int enhancementLevel) {
        return (StormPoem2Skill.overheatDamagePercent(stormPoemLevel) * 2.0)
                + (bonusDamagePercent(enhancementLevel) * 2.0);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "폭풍의시 과열 강화";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        return "§7활성화하면 폭풍의시 과열모드를 공중 폭격으로 강화합니다."
                + "\n§7첫 화살이 꽂힌 반경 §f§l" + format(RADIUS) + "칸§7에 화살 §f§l"
                + (ARROWS_PER_VOLLEY * VOLLEY_COUNT) + "발§7을 발사합니다."
                + "\n§7최대 §f§l" + MAX_TARGETS + "마리§7에게 총 §f§l"
                + COMPRESSED_DAMAGE_HITS + "회§7 피해를 줍니다."
                + "\n§7강화 추가 피해량: §f§l" + format(damagePercent(level)) + "%"
                + "\n§c다음레벨:"
                + "\n§7강화 추가 피해량: §f§l" + format(damagePercent(next)) + "%";
    }

    private static String format(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001) {
            return String.format(Locale.US, "%.0f", value);
        }
        return String.format(Locale.US, "%.1f", value);
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.BOW;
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
        return Map.of(StormPoem2Skill.ID, REQUIRED_STORM_POEM2_LEVEL);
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
    public double damagePercent(int level) {
        return bonusDamagePercent(level) * 2.0;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    public boolean isEnabled(PlayerState state) {
        return state != null
                && state.isThirdJobCompleted()
                && state.getLevel() >= REQUIRED_PLAYER_LEVEL
                && state.getNormalSkillLevels().getOrDefault(StormPoem2Skill.ID, 1) >= REQUIRED_STORM_POEM2_LEVEL
                && state.isNormalSkillEnabled(ID);
    }

    public void prepareOverheatSource(SkillSystemManager manager, Player player, Arrow sourceArrow,
            int stormPoemLevel, int enhancementLevel, Vector aimDirection, String stormPoemCastKey) {
        if (manager == null || player == null || sourceArrow == null)
            return;

        Vector horizontalForward = safeHorizontalDirection(player, aimDirection);
        String enhancementCastKey = stormPoemCastKey + ".overheat_enhancement";
        PersistentDataContainer dc = sourceArrow.getPersistentDataContainer();
        dc.set(key(manager, "gacha_proc_key"), PersistentDataType.STRING, stormPoemCastKey);
        dc.set(key(manager, "gacha_proc_source_skill"), PersistentDataType.STRING, StormPoem2Skill.ID);
        dc.set(key(manager, "normal_skill_exp_cast_key"), PersistentDataType.STRING, stormPoemCastKey);
        dc.set(key(manager, "normal_skill_exp_skill_id"), PersistentDataType.STRING, StormPoem2Skill.ID);
        dc.set(key(manager, "storm_poem_overheat_enhancement"), PersistentDataType.BYTE, (byte) 1);
        dc.set(key(manager, "storm_poem_overheat_storm_level"), PersistentDataType.INTEGER,
                Math.max(1, stormPoemLevel));
        dc.set(key(manager, "storm_poem_overheat_enhancement_level"), PersistentDataType.INTEGER,
                Math.max(1, enhancementLevel));
        dc.set(key(manager, "storm_poem_overheat_enhancement_cast_key"), PersistentDataType.STRING,
                enhancementCastKey);
        dc.set(key(manager, "storm_poem_overheat_axis_x"), PersistentDataType.DOUBLE, horizontalForward.getX());
        dc.set(key(manager, "storm_poem_overheat_axis_z"), PersistentDataType.DOUBLE, horizontalForward.getZ());
        sourceArrow.addScoreboardTag(SOURCE_TAG);
        monitorPreparedSource(manager, player, sourceArrow);
    }

    public boolean tryTriggerImpact(SkillSystemManager manager, Player player, Arrow sourceArrow, Location impact) {
        if (manager == null || player == null || sourceArrow == null || impact == null || impact.getWorld() == null)
            return false;

        PersistentDataContainer dc = sourceArrow.getPersistentDataContainer();
        if (!dc.has(key(manager, "storm_poem_overheat_enhancement"), PersistentDataType.BYTE))
            return false;
        if (sourceArrow.getScoreboardTags().contains(CANCELLED_TAG) || !isHoldingBow(player))
            return false;
        if (sourceArrow.getScoreboardTags().contains(TRIGGERED_TAG))
            return false;

        sourceArrow.addScoreboardTag(TRIGGERED_TAG);
        Integer rawStormLevel = dc.get(key(manager, "storm_poem_overheat_storm_level"),
                PersistentDataType.INTEGER);
        Integer rawEnhancementLevel = dc.get(key(manager, "storm_poem_overheat_enhancement_level"),
                PersistentDataType.INTEGER);
        String castKey = dc.get(key(manager, "storm_poem_overheat_enhancement_cast_key"),
                PersistentDataType.STRING);
        Double axisX = dc.get(key(manager, "storm_poem_overheat_axis_x"), PersistentDataType.DOUBLE);
        Double axisZ = dc.get(key(manager, "storm_poem_overheat_axis_z"), PersistentDataType.DOUBLE);

        int stormLevel = Math.max(1, rawStormLevel == null ? 1 : rawStormLevel);
        int enhancementLevel = Math.max(1, rawEnhancementLevel == null ? 1 : rawEnhancementLevel);
        if (castKey == null || castKey.isBlank()) {
            castKey = manager.nextCastKey(player) + ".storm_poem_overheat_enhancement";
        }

        Vector shotDirection = new Vector(axisX == null ? 0.0 : axisX, 0.0, axisZ == null ? 0.0 : axisZ);
        shotDirection = safeHorizontalDirection(player, shotDirection);
        double percent = enhancedOverheatDamagePercent(stormLevel, enhancementLevel);
        launchBarrage(manager, player, impact.clone(), shotDirection, percent, castKey);
        return true;
    }

    private void launchBarrage(SkillSystemManager manager, Player player, Location center, Vector shotDirection,
            double percent, String castKey) {
        World world = center.getWorld();
        if (world == null)
            return;

        Vector forward = shotDirection.clone().normalize();
        Vector side = new Vector(-forward.getZ(), 0.0, forward.getX()).normalize();
        int travelTicks = Math.max(2, Math.min(24, (int) Math.ceil(
                player.getEyeLocation().clone().add(0.0, 2.0, 0.0).distance(center) / ARROW_SPEED)));

        spawnAreaFx(world, center, forward, side);
        world.playSound(center, Sound.ITEM_TRIDENT_RIPTIDE_3, SoundCategory.PLAYERS, 0.72f, 1.35f);
        world.playSound(center, Sound.ENTITY_BREEZE_CHARGE, SoundCategory.PLAYERS, 0.55f, 0.85f);

        List<OverheatLauncher> launchers = createLaunchers(manager, player, world, center, forward, side);
        AtomicBoolean cancelled = new AtomicBoolean(false);
        Runnable cancelBarrage = () -> {
            if (cancelled.compareAndSet(false, true)) {
                removeLaunchers(launchers);
            }
        };
        long durationTicks = (StormPoem2Skill.OVERHEAT_TOTAL_ARROWS - 1L)
                * StormPoem2Skill.OVERHEAT_SHOT_INTERVAL_TICKS;
        monitorBarrage(manager, player, world, durationTicks + travelTicks + 4L, cancelled, cancelBarrage);

        for (int wave = 0; wave < VOLLEY_COUNT; wave++) {
            int waveIndex = wave;
            long waveDelay = Math.round(waveIndex * durationTicks / (double) (VOLLEY_COUNT - 1));
            Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> {
                if (cancelled.get())
                    return;
                if (!canContinueBarrage(player, world) || launchers.isEmpty()) {
                    cancelBarrage.run();
                    return;
                }

                ThreadLocalRandom random = ThreadLocalRandom.current();
                for (int arrowIndex = 0; arrowIndex < ARROWS_PER_VOLLEY; arrowIndex++) {
                    OverheatLauncher launcher = launchers.get(arrowIndex % launchers.size());
                    Location launcherPoint = launcherPoint(player, launcher, forward, side, random);
                    Location end = randomCirclePoint(center, forward, side, random);
                    Vector fireDirection = safeDirection(
                            end.toVector().subtract(launcherPoint.toVector()), forward);
                    fireLauncher(manager, launcher, launcherPoint, fireDirection);
                    Location start = launcherPoint.clone();
                    boolean arrowBoomFx = arrowIndex == waveIndex % ARROWS_PER_VOLLEY;
                    launchVisualArrow(manager, player, world, start, end, travelTicks, arrowBoomFx, cancelled);
                }
            }, waveDelay);
        }

        for (int damageTick = 0; damageTick < COMPRESSED_DAMAGE_HITS; damageTick++) {
            long delay = travelTicks + damageTick * COMPRESSED_DAMAGE_INTERVAL_TICKS;
            Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> {
                if (cancelled.get())
                    return;
                if (!canContinueBarrage(player, world)) {
                    cancelBarrage.run();
                    return;
                }
                damageArea(manager, player, center, percent, castKey);
            }, delay);
        }

        Bukkit.getScheduler().runTaskLater(manager.getPlugin(),
                () -> removeLaunchers(launchers),
                durationTicks + 4L);
    }

    private List<OverheatLauncher> createLaunchers(SkillSystemManager manager, Player player, World world,
            Location targetCenter, Vector forward, Vector side) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        List<OverheatLauncher> launchers = new ArrayList<>();
        Material[] launcherTypes = { Material.CROSSBOW, Material.BOW, Material.CROSSBOW };
        double[] baseSideOffsets = { -1.25, 0.0, 1.25 };

        for (int i = 0; i < launcherTypes.length; i++) {
            double sideOffset = baseSideOffsets[i] + random.nextDouble(-0.22, 0.22);
            double forwardOffset = random.nextDouble(-0.45, 0.20);
            double heightOffset = LAUNCHER_HEIGHT_OFFSET;
            Location spawn = player.getEyeLocation().clone()
                    .add(side.clone().multiply(sideOffset))
                    .add(forward.clone().multiply(forwardOffset))
                    .add(0.0, heightOffset, 0.0);

            ItemStack item = createLauncherItem(launcherTypes[i]);
            ItemDisplay display = world.spawn(spawn, ItemDisplay.class, entity -> {
                entity.setItemStack(item);
                entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.THIRDPERSON_RIGHTHAND);
                entity.setTransformation(new Transformation(
                        new Vector3f(),
                        new Quaternionf(),
                        new Vector3f(LAUNCHER_SCALE, LAUNCHER_SCALE, LAUNCHER_SCALE),
                        new Quaternionf()));
                entity.setBrightness(new Display.Brightness(15, 15));
                entity.setInterpolationDelay(0);
                entity.setInterpolationDuration(1);
                entity.setGlowing(true);
                entity.setGlowColorOverride(Color.RED);
                entity.setPersistent(false);
                entity.addScoreboardTag(LAUNCHER_TAG);
            });

            OverheatLauncher launcher = new OverheatLauncher(display, sideOffset, forwardOffset, heightOffset);
            activeDisplays.add(display);
            applyLauncherPose(display, spawn, targetCenter.toVector().subtract(spawn.toVector()));
            world.spawnParticle(Particle.FLAME, spawn, 8, 0.18, 0.18, 0.18, 0.025);
            world.spawnParticle(Particle.DUST, spawn, 10, 0.18, 0.18, 0.18, 0.0, LAUNCHER_RED, true);
            launchers.add(launcher);
        }
        return launchers;
    }

    private ItemStack createLauncherItem(Material material) {
        ItemStack item = new ItemStack(material);
        if (material == Material.CROSSBOW
                && item.getItemMeta() instanceof org.bukkit.inventory.meta.CrossbowMeta crossbowMeta) {
            crossbowMeta.addChargedProjectile(new ItemStack(Material.ARROW));
            item.setItemMeta(crossbowMeta);
        }
        return item;
    }

    private Location launcherPoint(Player player, OverheatLauncher launcher, Vector forward, Vector side,
            ThreadLocalRandom random) {
        return player.getEyeLocation().clone()
                .add(side.clone().multiply(launcher.sideOffset() + random.nextDouble(-0.12, 0.12)))
                .add(forward.clone().multiply(launcher.forwardOffset() + random.nextDouble(-0.10, 0.10)))
                .add(0.0, launcher.heightOffset(), 0.0);
    }

    private void fireLauncher(SkillSystemManager manager, OverheatLauncher launcher, Location rest,
            Vector fireDirection) {
        ItemDisplay display = launcher.display();
        if (display == null || !display.isValid() || rest.getWorld() == null)
            return;

        Vector direction = safeDirection(fireDirection, new Vector(0.0, 0.0, 1.0));
        Vector horizontalRecoil = direction.clone().setY(0.0);
        if (horizontalRecoil.lengthSquared() < 0.0001) {
            horizontalRecoil = new Vector(0.0, 0.0, 1.0);
        } else {
            horizontalRecoil.normalize();
        }
        Location muzzle = rest.clone().add(direction.clone().multiply(0.48));
        Location recoil = rest.clone()
                .subtract(horizontalRecoil.multiply(LAUNCHER_RECOIL_DISTANCE))
                .add(0.0, 0.08, 0.0);

        applyLauncherPose(display, recoil, direction);
        World world = rest.getWorld();
        world.spawnParticle(Particle.ELECTRIC_SPARK, muzzle, 4, 0.08, 0.08, 0.08, 0.025);
        world.spawnParticle(Particle.DUST, muzzle, 5, 0.10, 0.08, 0.10, 0.0, LAUNCHER_ORANGE, true);
        world.spawnParticle(Particle.DUST, recoil, 4, 0.12, 0.10, 0.12, 0.0, LAUNCHER_RED, true);

        Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> {
            if (display.isValid()) {
                applyLauncherPose(display, rest, direction);
            }
        }, 1L);
    }

    private void applyLauncherPose(ItemDisplay display, Location location, Vector direction) {
        if (display == null || !display.isValid() || location == null || direction == null
                || direction.lengthSquared() < 0.0001) {
            return;
        }

        Vector normalized = direction.clone().normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-normalized.getX(), normalized.getZ()));
        float pitch = (float) Math.toDegrees(-Math.asin(normalized.getY()));
        Location pose = location.clone();
        pose.setYaw(yaw);
        pose.setPitch(pitch);
        display.teleport(pose);
        display.setRotation(yaw, pitch);
    }

    private void removeLaunchers(List<OverheatLauncher> launchers) {
        for (OverheatLauncher launcher : launchers) {
            ItemDisplay display = launcher.display();
            if (display == null || !display.isValid())
                continue;
            Location location = display.getLocation();
            World world = location.getWorld();
            if (world != null) {
                world.spawnParticle(Particle.SMOKE, location, 7, 0.15, 0.15, 0.15, 0.02);
            }
            removeTrackedDisplay(display);
        }
    }

    private Location randomCirclePoint(Location center, Vector forward, Vector side, ThreadLocalRandom random) {
        double angle = random.nextDouble(Math.PI * 2.0);
        double radiusScale = Math.sqrt(random.nextDouble()) * RADIUS;
        return center.clone()
                .add(forward.clone().multiply(Math.cos(angle) * radiusScale))
                .add(side.clone().multiply(Math.sin(angle) * radiusScale))
                .add(0.0, random.nextDouble(0.15, 0.75), 0.0);
    }

    private void launchVisualArrow(SkillSystemManager manager, Player player, World world, Location start,
            Location end, int travelTicks, boolean arrowBoomFx, AtomicBoolean cancelled) {
        Vector delta = end.toVector().subtract(start.toVector());
        Vector direction = safeDirection(delta, new Vector(0.0, -1.0, 0.0));
        ItemDisplay arrow = world.spawn(start, ItemDisplay.class, display -> {
            display.setItemStack(new ItemStack(Material.IRON_SPEAR));
            display.setPersistent(false);
            display.setInvulnerable(true);
            display.setSilent(true);
            display.setGravity(false);
            display.setGlowing(true);
            display.setGlowColorOverride(Color.RED);
            display.setViewRange(4.0f);
            display.setInterpolationDelay(0);
            display.setInterpolationDuration(1);
            display.setTeleportDuration(0);
        });
        activeDisplays.add(arrow);
        applyVisualArrowPose(arrow, start, direction);
        if (arrowBoomFx) {
            attachTntDisplay(world, arrow, start);
        }
        Bukkit.getScheduler().runTaskLater(
                manager.getPlugin(),
                () -> removeVisualArrow(arrow),
                Math.max(1, travelTicks) + 5L);
        world.playSound(start, Sound.ENTITY_ARROW_SHOOT, SoundCategory.PLAYERS, 0.16f, 1.55f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (cancelled.get() || !arrow.isValid() || !canContinueBarrage(player, world)) {
                    removeVisualArrow(arrow);
                    cancel();
                    return;
                }

                if (tick >= travelTicks) {
                    applyVisualArrowPose(arrow, end, direction);
                    world.spawnParticle(Particle.ENCHANTED_HIT, end, 8, 0.16, 0.12, 0.16, 0.02);
                    if (arrowBoomFx) {
                        spawnReducedExplosionFx(world, end);
                        world.playSound(end, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.38f, 1.65f);
                    } else {
                        world.playSound(end, Sound.ENTITY_ARROW_HIT, SoundCategory.PLAYERS, 0.20f, 1.85f);
                    }
                    removeVisualArrow(arrow);
                    cancel();
                    return;
                }

                double progress = (tick + 1.0) / Math.max(1, travelTicks);
                Location next = start.clone().add(delta.clone().multiply(Math.min(1.0, progress)));
                applyVisualArrowPose(arrow, next, direction);
                spawnVisualArrowTrail(world, next, direction, tick);
                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    private void monitorPreparedSource(SkillSystemManager manager, Player player, Arrow sourceArrow) {
        new BukkitRunnable() {
            int ticks;

            @Override
            public void run() {
                if (!sourceArrow.isValid() || sourceArrow.isDead()
                        || sourceArrow.getScoreboardTags().contains(TRIGGERED_TAG) || ticks++ >= 400) {
                    cancel();
                    return;
                }
                if (!isHoldingBow(player)) {
                    sourceArrow.addScoreboardTag(CANCELLED_TAG);
                    sourceArrow.remove();
                    cancel();
                }
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    private void monitorBarrage(SkillSystemManager manager, Player player, World world, long maximumTicks,
            AtomicBoolean cancelled, Runnable cancelBarrage) {
        new BukkitRunnable() {
            long ticks;

            @Override
            public void run() {
                if (cancelled.get()) {
                    cancel();
                    return;
                }
                if (!canContinueBarrage(player, world)) {
                    cancelBarrage.run();
                    cancel();
                    return;
                }
                if (ticks++ >= maximumTicks) {
                    cancel();
                }
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    private boolean canContinueBarrage(Player player, World world) {
        return player != null && player.isOnline() && !player.isDead()
                && player.getWorld() == world && isHoldingBow(player);
    }

    private boolean isHoldingBow(Player player) {
        return player != null
                && WeaponType.fromItem(player.getInventory().getItemInMainHand()) == WeaponType.BOW;
    }

    private void applyVisualArrowPose(ItemDisplay display, Location location, Vector direction) {
        if (display == null || !display.isValid()) {
            return;
        }

        Vector normalized = safeDirection(direction, new Vector(0.0, -1.0, 0.0));
        float yaw = (float) Math.toDegrees(Math.atan2(-normalized.getX(), normalized.getZ()));
        double horizontal = Math.sqrt(normalized.getX() * normalized.getX()
                + normalized.getZ() * normalized.getZ());
        float pitch = (float) Math.toDegrees(Math.atan2(-normalized.getY(), horizontal));
        boolean aimingDown = pitch > 0.0f;

        Location pose = location.clone();
        if (aimingDown) {
            pose.setYaw(yaw + 180.0f);
            pose.setPitch(90.0f - pitch);
        } else {
            pose.setYaw(yaw);
            pose.setPitch(pitch + 90.0f);
        }
        display.teleport(pose);
        display.setTransformation(new Transformation(
                new Vector3f(),
                new Quaternionf(VISUAL_ARROW_LEFT_ROTATION),
                new Vector3f(VISUAL_ARROW_SCALE, VISUAL_ARROW_SCALE, VISUAL_ARROW_SCALE),
                aimingDown
                        ? new Quaternionf(VISUAL_ARROW_DOWN_RIGHT_ROTATION)
                        : new Quaternionf(VISUAL_ARROW_RIGHT_ROTATION)));
    }

    private void spawnVisualArrowTrail(World world, Location location, Vector direction, int tick) {
        Location tail = location.clone().subtract(direction.clone().multiply(0.38));
        world.spawnParticle(Particle.DUST, tail, 1, 0.025, 0.025, 0.025, 0.0, TRAIL_RED, true);
        if (tick % 2 == 0) {
            world.spawnParticle(Particle.DUST, tail, 1, 0.02, 0.02, 0.02, 0.0, TRAIL_ORANGE, true);
        }
    }

    private void removeVisualArrow(ItemDisplay display) {
        if (display != null) {
            for (Entity passenger : new ArrayList<>(display.getPassengers())) {
                if (passenger instanceof Display passengerDisplay
                        && passenger.getScoreboardTags().contains(TNT_DISPLAY_TAG)) {
                    removeTrackedDisplay(passengerDisplay);
                }
            }
        }
        removeTrackedDisplay(display);
    }

    private void attachTntDisplay(World world, ItemDisplay arrow, Location start) {
        BlockDisplay tnt = world.spawn(start, BlockDisplay.class, display -> {
            display.setBlock(Bukkit.createBlockData(Material.TNT));
            display.setPersistent(false);
            display.setInvulnerable(true);
            display.setBrightness(new Display.Brightness(15, 15));
            display.addScoreboardTag(TNT_DISPLAY_TAG);
            display.setTransformation(new Transformation(
                    new Vector3f(-0.25f, -0.25f, -0.25f),
                    new Quaternionf(),
                    new Vector3f(0.50f, 0.50f, 0.50f),
                    new Quaternionf()));
        });
        activeDisplays.add(tnt);
        arrow.addPassenger(tnt);
    }

    private void removeTrackedDisplay(Display display) {
        if (display == null) {
            return;
        }
        activeDisplays.remove(display);
        if (display.isValid()) {
            display.remove();
        }
    }

    public void shutdown() {
        for (Display display : new ArrayList<>(activeDisplays)) {
            removeTrackedDisplay(display);
        }
        activeDisplays.clear();
    }

    private void spawnAreaFx(World world, Location center, Vector forward, Vector side) {
        int points = 64;
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / points;
            Location point = center.clone()
                    .add(forward.clone().multiply(Math.cos(angle) * RADIUS))
                    .add(side.clone().multiply(Math.sin(angle) * RADIUS))
                    .add(0.0, 0.15, 0.0);
            world.spawnParticle(Particle.DUST, point, 1, 0.02, 0.02, 0.02, 0.0,
                    i % 2 == 0 ? AREA_RED : AREA_ORANGE, true);
        }
    }

    private void damageArea(SkillSystemManager manager, Player player, Location center, double percent,
            String castKey) {
        World world = center.getWorld();
        if (world == null || player.getWorld() != world)
            return;

        List<LivingEntity> targets = new ArrayList<>();
        for (Entity entity : world.getNearbyEntities(center, RADIUS, RADIUS, RADIUS)) {
            if (!(entity instanceof LivingEntity target) || !manager.isValidSkillTarget(player, target))
                continue;

            Location bodyCenter = target.getLocation().add(0.0, target.getHeight() * 0.5, 0.0);
            if (Math.abs(bodyCenter.getY() - center.getY()) > RADIUS)
                continue;

            double dx = bodyCenter.getX() - center.getX();
            double dz = bodyCenter.getZ() - center.getZ();
            if (dx * dx + dz * dz > RADIUS * RADIUS)
                continue;
            targets.add(target);
        }

        targets.sort(Comparator.comparingDouble(target -> horizontalDistanceSquared(target, center)));
        int limit = Math.min(targets.size(), MAX_TARGETS);
        for (int i = 0; i < limit; i++) {
            LivingEntity target = targets.get(i);
            manager.applySkillDamage(player, target, percent, castKey, ID);
            target.getWorld().spawnParticle(Particle.DUST,
                    target.getLocation().add(0.0, target.getHeight() * 0.55, 0.0),
                    7, 0.22, 0.28, 0.22, 0.0, HIT_RED, true);
        }
    }

    private double horizontalDistanceSquared(LivingEntity target, Location center) {
        Location location = target.getLocation();
        double dx = location.getX() - center.getX();
        double dz = location.getZ() - center.getZ();
        return dx * dx + dz * dz;
    }

    private void spawnReducedExplosionFx(World world, Location center) {
        Location core = center.clone().add(0.0, 0.35, 0.0);
        world.spawnParticle(Particle.EXPLOSION, core, 1, 0.18, 0.12, 0.18, 0.02);
        world.spawnParticle(Particle.FLAME, core, 14,
                EXPLOSION_RADIUS * 0.55, EXPLOSION_RADIUS * 0.34, EXPLOSION_RADIUS * 0.55, 0.085);
        world.spawnParticle(Particle.SMOKE, core, 10,
                EXPLOSION_RADIUS * 0.50, EXPLOSION_RADIUS * 0.30, EXPLOSION_RADIUS * 0.50, 0.045);

        Particle.DustOptions red = new Particle.DustOptions(Color.fromRGB(255, 45, 20), 1.55f);
        Particle.DustOptions orange = new Particle.DustOptions(Color.fromRGB(255, 135, 25), 1.75f);
        int spherePoints = 9;
        double goldenAngle = Math.PI * (3.0 - Math.sqrt(5.0));
        for (int i = 0; i < spherePoints; i++) {
            double y = 1.0 - (2.0 * (i + 0.5) / spherePoints);
            double horizontal = Math.sqrt(Math.max(0.0, 1.0 - y * y));
            double angle = i * goldenAngle;
            Vector direction = new Vector(
                    Math.cos(angle) * horizontal,
                    y,
                    Math.sin(angle) * horizontal).normalize();
            double speed = 0.55 + (i % 5) * 0.055;
            Particle.DustOptions dust = (i & 1) == 0 ? orange : red;
            Location burstStart = core.clone().add(direction.clone().multiply(0.25));
            world.spawnParticle(Particle.DUST, burstStart, 0,
                    direction.getX() * speed,
                    direction.getY() * speed,
                    direction.getZ() * speed,
                    1.0, dust, true);
            world.spawnParticle(Particle.DUST,
                    core.clone().add(direction.clone().multiply(EXPLOSION_RADIUS * 0.72)),
                    1, 0.035, 0.035, 0.035, 0.0, dust, true);
            if (i % 3 == 0) {
                world.spawnParticle(Particle.FLAME, burstStart, 0,
                        direction.getX() * 0.35,
                        direction.getY() * 0.35,
                        direction.getZ() * 0.35,
                        0.9);
            }
        }

        int ringPoints = 24;
        for (int i = 0; i < ringPoints; i++) {
            double angle = Math.PI * 2.0 * i / ringPoints;
            Vector out = new Vector(Math.cos(angle), 0.0, Math.sin(angle));
            Location ring = center.clone().add(out.multiply(EXPLOSION_RADIUS)).add(0.0, 0.08, 0.0);
            world.spawnParticle(Particle.FLAME, ring, 2, 0.04, 0.02, 0.04, 0.015);
            world.spawnParticle(Particle.DUST, ring, 1, 0.035, 0.02, 0.035, 0.0, orange, true);
        }
    }

    private Vector safeHorizontalDirection(Player player, Vector direction) {
        Vector horizontal = direction == null ? new Vector() : direction.clone();
        horizontal.setY(0.0);
        if (horizontal.lengthSquared() < 0.0001) {
            horizontal = player.getEyeLocation().getDirection();
            horizontal.setY(0.0);
        }
        if (horizontal.lengthSquared() < 0.0001) {
            return new Vector(0.0, 0.0, 1.0);
        }
        return horizontal.normalize();
    }

    private Vector safeDirection(Vector direction, Vector fallback) {
        if (direction == null || direction.lengthSquared() < 0.0001) {
            return fallback.clone().normalize();
        }
        return direction.clone().normalize();
    }

    private NamespacedKey key(SkillSystemManager manager, String value) {
        return new NamespacedKey(manager.getPlugin(), value);
    }

    private record OverheatLauncher(
            ItemDisplay display,
            double sideOffset,
            double forwardOffset,
            double heightOffset) {
    }
}
