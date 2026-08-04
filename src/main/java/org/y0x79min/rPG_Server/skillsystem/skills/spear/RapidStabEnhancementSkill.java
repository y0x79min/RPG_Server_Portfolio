package org.y0x79min.rPG_Server.skillsystem.skills.spear;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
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

public final class RapidStabEnhancementSkill implements ActiveSkill {

    public static final String ID = "normal.spear.third.rapid_stab_enhancement";
    public static final int REQUIRED_PLAYER_LEVEL = 70;
    public static final int REQUIRED_CHEONCHANGJIN_LEVEL = 10;

    public static final int LARGE_SPEAR_COUNT = 3;
    public static final int DAMAGE_HITS_PER_TARGET = 2;
    public static final int MAX_TARGETS_PER_SPEAR = 7;
    public static final double LARGE_SPEAR_RANGE = 25.0;
    public static final float LARGE_SPEAR_SCALE = 3.0f;

    private static final long[] LAUNCH_DELAYS = { 0L, 13L, 26L };
    private static final double LARGE_SPEAR_SPEED = 1.0;
    private static final long DISPLAY_START_DELAY_TICKS = 1L;
    private static final long DISPLAY_CLEANUP_GRACE_TICKS = 10L;
    private static final double LARGE_SPEAR_HIT_RADIUS = 1.25;
    private static final double START_FORWARD_OFFSET = 1.35;
    private static final double START_HEIGHT_OFFSET = -0.12;
    private static final double LARGE_TRIDENT_RIGHT_OFFSET = 1.5;

    private static final Quaternionf SPEAR_LEFT_ROTATION =
            new Quaternionf(new AxisAngle4f((float) Math.toRadians(-45.0), 0f, 0f, 1f));
    private static final Quaternionf SPEAR_RIGHT_ROTATION =
            new Quaternionf(new AxisAngle4f((float) Math.toRadians(90.0), 0f, 0f, 1f));
    private static final Quaternionf SPEAR_DOWN_RIGHT_ROTATION =
            new Quaternionf(new AxisAngle4f((float) Math.toRadians(-90.0), 0f, 0f, 1f));
    private static final Quaternionf TRIDENT_LEFT_ROTATION =
            new Quaternionf(new AxisAngle4f((float) Math.toRadians(90.0), 1f, 0f, 0f));
    private static final Quaternionf TRIDENT_RIGHT_ROTATION = new Quaternionf();

    private static final Particle.DustOptions SPEAR_DUST =
            new Particle.DustOptions(Color.fromRGB(90, 225, 255), 1.35f);
    private static final Particle.DustOptions SPEAR_CORE_DUST =
            new Particle.DustOptions(Color.fromRGB(225, 255, 255), 0.95f);
    private static final Particle.DustOptions HIT_DUST =
            new Particle.DustOptions(Color.fromRGB(115, 155, 255), 1.55f);

    private final Set<ItemDisplay> activeDisplays = new HashSet<>();

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "마구 찌르기 강화";
    }

    @Override
    public String description(int level) {
        int safe = Math.max(1, level);
        int next = safe + 1;
        return "§7활성화하면 마구 찌르기의 기존 공격을 유지하면서 대형 창을 추가로 발사합니다."
                + "\n§7대형 창을 §f§l" + LARGE_SPEAR_COUNT + "개§7 직선으로 발사합니다."
                + "\n§7대형 창 사거리: §f§l" + format(LARGE_SPEAR_RANGE) + "칸"
                + "\n§7대형 창 하나당 최대 §f§l" + MAX_TARGETS_PER_SPEAR + "마리§7 관통"
                + "\n§7피해량: §f§l" + format(damagePercent(safe))
                + "%§7, 총 §f§l" + DAMAGE_HITS_PER_TARGET + "회"
                + "\n\n§c다음레벨:"
                + "\n§7피해량: §f§l" + format(damagePercent(next))
                + "%§7, 총 §f§l" + DAMAGE_HITS_PER_TARGET + "회";
    }

    private static String format(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001) {
            return String.format(Locale.US, "%.0f", value);
        }
        return String.format(Locale.US, "%.1f", value);
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.SPEAR;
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
        return Map.of(CheonchangjinSkill.ID, REQUIRED_CHEONCHANGJIN_LEVEL);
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
        return 250.0 + Math.max(0, level - 1) * 3.0;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    public boolean isEnabled(PlayerState state) {
        return state != null
                && state.isThirdJobCompleted()
                && state.getLevel() >= REQUIRED_PLAYER_LEVEL
                && state.getNormalSkillLevels().getOrDefault(CheonchangjinSkill.ID, 1)
                        >= REQUIRED_CHEONCHANGJIN_LEVEL
                && state.isNormalSkillEnabled(ID);
    }

    public void launchForRapidStab(SkillSystemManager manager,
            Player player,
            PlayerState state,
            ItemStack spearItem,
            String rapidStabCastKey) {
        if (manager == null || player == null || state == null || spearItem == null
                || rapidStabCastKey == null || rapidStabCastKey.isBlank() || !isEnabled(state)) {
            return;
        }
        if (WeaponType.fromItem(spearItem) != WeaponType.SPEAR) {
            return;
        }

        int level = Math.max(1, state.getNormalSkillLevels().getOrDefault(ID, 1));
        double percent = damagePercent(level);
        String enhancementCastKey = rapidStabCastKey + ".rapid_stab_enhancement";
        SkillSystemManager.SkillDamageSnapshot snapshot = manager.createSkillDamageSnapshot(player);
        ItemStack displayItem = spearItem.clone();
        displayItem.setAmount(1);

        for (int volley = 0; volley < LARGE_SPEAR_COUNT; volley++) {
            int volleyIndex = volley;
            long delay = LAUNCH_DELAYS[Math.min(volley, LAUNCH_DELAYS.length - 1)];
            manager.getPlugin().getServer().getScheduler().runTaskLater(manager.getPlugin(), () -> {
                if (!player.isOnline() || player.isDead()) {
                    return;
                }
                launchLargeSpear(manager, player, displayItem, volleyIndex, percent, enhancementCastKey, snapshot);
            }, delay);
        }

        if (manager.getPlugin().getQuestManager() != null) {
            manager.getPlugin().getQuestManager().onNormalSkillUsed(player, requiredPlayerLevel());
        }
    }

    private void launchLargeSpear(SkillSystemManager manager,
            Player player,
            ItemStack spearItem,
            int volleyIndex,
            double percent,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot snapshot) {
        Vector direction = safeDirection(player.getEyeLocation().getDirection());
        boolean trident = spearItem.getType() == Material.TRIDENT;
        Location start = player.getEyeLocation().clone()
                .add(direction.clone().multiply(START_FORWARD_OFFSET))
                .add(0.0, START_HEIGHT_OFFSET, 0.0);
        World world = start.getWorld();
        if (world == null) {
            return;
        }

        ItemDisplay display = (ItemDisplay) world.spawnEntity(start, EntityType.ITEM_DISPLAY);
        display.setItemStack(spearItem.clone());
        display.setPersistent(false);
        display.setInvulnerable(true);
        display.setSilent(true);
        display.setGravity(false);
        display.setGlowing(true);
        display.setGlowColorOverride(Color.AQUA);
        display.setViewRange(4.0f);
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(1);
        display.setTeleportDuration(0);
        applyDisplayPose(display, start, direction, trident);
        activeDisplays.add(display);

        long maximumLifetime = DISPLAY_START_DELAY_TICKS
                + (long) Math.ceil(LARGE_SPEAR_RANGE / LARGE_SPEAR_SPEED)
                + DISPLAY_CLEANUP_GRACE_TICKS;
        manager.getPlugin().getServer().getScheduler().runTaskLater(
                manager.getPlugin(),
                () -> removeDisplay(display),
                maximumLifetime);

        world.playSound(start, Sound.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 0.95f,
                0.72f + volleyIndex * 0.10f);
        world.playSound(start, Sound.ENTITY_BREEZE_SHOOT, SoundCategory.PLAYERS, 0.75f,
                0.85f + volleyIndex * 0.08f);
        world.spawnParticle(Particle.FLASH, start, 1, 0.0, 0.0, 0.0, 0.0,
                Color.fromRGB(170, 245, 255), true);
        world.spawnParticle(Particle.DUST, start, 18, 0.28, 0.28, 0.28, 0.0, SPEAR_DUST, true);

        new BukkitRunnable() {
            final Set<UUID> hitTargets = new HashSet<>();
            Location previous = start.clone();
            double traveled;

            @Override
            public void run() {
                if (!display.isValid() || !player.isOnline() || player.isDead()
                        || display.getWorld() != player.getWorld()) {
                    removeDisplay(display);
                    cancel();
                    return;
                }
                if (traveled >= LARGE_SPEAR_RANGE) {
                    finishFlight(display, previous);
                    cancel();
                    return;
                }

                double step = Math.min(LARGE_SPEAR_SPEED, LARGE_SPEAR_RANGE - traveled);
                Location next = previous.clone().add(direction.clone().multiply(step));
                RayTraceResult blockHit = world.rayTraceBlocks(
                        previous,
                        direction,
                        step,
                        FluidCollisionMode.NEVER,
                        true);
                boolean blocked = blockHit != null && blockHit.getHitBlock() != null;
                if (blocked) {
                    next = blockHit.getHitPosition().toLocation(world);
                }

                applyDisplayPose(display, next, direction, trident);
                spawnFlightFx(world, next, direction);
                damageSegment(manager, player, previous, next, hitTargets, percent, castKey, snapshot);

                traveled += previous.distance(next);
                previous = next.clone();
                if (blocked) {
                    finishFlight(display, next);
                    cancel();
                }
            }
        }.runTaskTimer(manager.getPlugin(), DISPLAY_START_DELAY_TICKS, 1L);
    }

    private void damageSegment(SkillSystemManager manager,
            Player player,
            Location from,
            Location to,
            Set<UUID> hitTargets,
            double percent,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot snapshot) {
        if (hitTargets.size() >= MAX_TARGETS_PER_SPEAR || from.getWorld() == null || to.getWorld() == null) {
            return;
        }

        Vector segment = to.toVector().subtract(from.toVector());
        double lengthSquared = segment.lengthSquared();
        Location midpoint = from.clone().add(segment.clone().multiply(0.5));
        double searchX = Math.abs(segment.getX()) * 0.5 + LARGE_SPEAR_HIT_RADIUS + 1.0;
        double searchY = Math.abs(segment.getY()) * 0.5 + LARGE_SPEAR_HIT_RADIUS + 1.0;
        double searchZ = Math.abs(segment.getZ()) * 0.5 + LARGE_SPEAR_HIT_RADIUS + 1.0;

        List<LivingEntity> candidates = new ArrayList<>();
        for (Entity entity : from.getWorld().getNearbyEntities(midpoint, searchX, searchY, searchZ)) {
            if (!(entity instanceof LivingEntity target)
                    || hitTargets.contains(target.getUniqueId())
                    || !manager.isValidSkillTarget(player, target)) {
                continue;
            }

            Location body = target.getLocation().clone().add(0.0, target.getHeight() * 0.5, 0.0);
            double hitRadius = LARGE_SPEAR_HIT_RADIUS + Math.max(0.0, target.getWidth() * 0.35);
            if (distanceSquaredToSegment(body.toVector(), from.toVector(), to.toVector(), lengthSquared)
                    > hitRadius * hitRadius) {
                continue;
            }
            candidates.add(target);
        }

        candidates.sort(Comparator.comparingDouble(target ->
                projectionAlongSegment(target, from, segment, lengthSquared)));
        for (LivingEntity target : candidates) {
            if (hitTargets.size() >= MAX_TARGETS_PER_SPEAR) {
                break;
            }
            if (!hitTargets.add(target.getUniqueId())) {
                continue;
            }
            applyDamageHits(manager, player, target, percent, castKey, snapshot);
        }
    }

    private void applyDamageHits(SkillSystemManager manager,
            Player player,
            LivingEntity target,
            double percent,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot snapshot) {
        for (int hit = 0; hit < DAMAGE_HITS_PER_TARGET; hit++) {
            manager.applySkillDamage(player, target, percent, castKey, ID, snapshot);
        }

        Location hitLocation = target.getLocation().clone().add(0.0, target.getHeight() * 0.55, 0.0);
        World world = hitLocation.getWorld();
        if (world != null) {
            world.spawnParticle(Particle.DUST, hitLocation, 18, 0.28, 0.32, 0.28, 0.0, HIT_DUST, true);
            world.spawnParticle(Particle.ENCHANTED_HIT, hitLocation, 14, 0.25, 0.30, 0.25, 0.08);
            world.playSound(hitLocation, Sound.ITEM_TRIDENT_HIT, SoundCategory.PLAYERS, 0.72f, 0.82f);
        }
    }

    private double projectionAlongSegment(LivingEntity target,
            Location from,
            Vector segment,
            double lengthSquared) {
        if (lengthSquared <= 1.0E-9) {
            return 0.0;
        }
        Vector relative = target.getLocation().toVector().subtract(from.toVector());
        return Math.max(0.0, Math.min(1.0, relative.dot(segment) / lengthSquared));
    }

    private double distanceSquaredToSegment(Vector point,
            Vector start,
            Vector end,
            double lengthSquared) {
        if (lengthSquared <= 1.0E-9) {
            return point.distanceSquared(start);
        }
        Vector segment = end.clone().subtract(start);
        double t = point.clone().subtract(start).dot(segment) / lengthSquared;
        t = Math.max(0.0, Math.min(1.0, t));
        Vector closest = start.clone().add(segment.multiply(t));
        return point.distanceSquared(closest);
    }

    private void spawnFlightFx(World world, Location location, Vector direction) {
        Location tail = location.clone().subtract(direction.clone().multiply(1.25));
        world.spawnParticle(Particle.DUST, tail, 5, 0.12, 0.12, 0.12, 0.0, SPEAR_DUST, true);
        world.spawnParticle(Particle.DUST, tail, 3, 0.08, 0.08, 0.08, 0.0, SPEAR_CORE_DUST, true);
        world.spawnParticle(Particle.END_ROD, tail, 2, 0.10, 0.10, 0.10, 0.02);
    }

    private void finishFlight(ItemDisplay display, Location location) {
        World world = location.getWorld();
        if (world != null) {
            world.spawnParticle(Particle.DUST, location, 15, 0.25, 0.25, 0.25, 0.0, SPEAR_DUST, true);
            world.spawnParticle(Particle.END_ROD, location, 8, 0.20, 0.20, 0.20, 0.05);
        }
        removeDisplay(display);
    }

    private void removeDisplay(ItemDisplay display) {
        if (display == null) {
            return;
        }
        activeDisplays.remove(display);
        if (display.isValid()) {
            display.remove();
        }
    }

    public void shutdown() {
        for (ItemDisplay display : new ArrayList<>(activeDisplays)) {
            removeDisplay(display);
        }
        activeDisplays.clear();
    }

    private void applyDisplayPose(ItemDisplay display, Location location, Vector direction, boolean trident) {
        Vector normalized = safeDirection(direction);
        float yaw = (float) Math.toDegrees(Math.atan2(-normalized.getX(), normalized.getZ()));
        double horizontal = Math.sqrt(normalized.getX() * normalized.getX()
                + normalized.getZ() * normalized.getZ());
        float pitch = (float) Math.toDegrees(Math.atan2(-normalized.getY(), horizontal));
        boolean spearAimingDown = !trident && pitch > 0.0f;

        Location pose = location.clone();
        if (trident) {
            // 삼지창 디스플레이만 오른쪽으로 옮기고 파티클·비행 중심·타격 판정은 중앙을 유지한다.
            pose.add(rightVector(normalized).multiply(LARGE_TRIDENT_RIGHT_OFFSET));
        }
        if (spearAimingDown) {
            // 아래 조준은 피치와 yaw로 창축을 맞춘 뒤 right rotation으로 모델 앞뒤를 보정한다.
            pose.setYaw(yaw + 180.0f);
            pose.setPitch(90.0f - pitch);
        } else {
            pose.setYaw(yaw);
            pose.setPitch(trident ? pitch : pitch + 90.0f);
        }
        display.teleport(pose);
        display.setTransformation(new Transformation(
                new Vector3f(),
                trident ? new Quaternionf(TRIDENT_LEFT_ROTATION) : new Quaternionf(SPEAR_LEFT_ROTATION),
                new Vector3f(LARGE_SPEAR_SCALE, LARGE_SPEAR_SCALE, LARGE_SPEAR_SCALE),
                trident
                        ? new Quaternionf(TRIDENT_RIGHT_ROTATION)
                        : spearAimingDown
                                ? new Quaternionf(SPEAR_DOWN_RIGHT_ROTATION)
                                : new Quaternionf(SPEAR_RIGHT_ROTATION)));
    }

    private Vector safeDirection(Vector direction) {
        if (direction == null || direction.lengthSquared() <= 1.0E-6) {
            return new Vector(0.0, 0.0, 1.0);
        }
        return direction.clone().normalize();
    }

    private Vector rightVector(Vector direction) {
        Vector horizontal = direction.clone().setY(0.0);
        if (horizontal.lengthSquared() <= 1.0E-6) {
            horizontal = new Vector(0.0, 0.0, 1.0);
        } else {
            horizontal.normalize();
        }
        return new Vector(-horizontal.getZ(), 0.0, horizontal.getX()).normalize();
    }
}
