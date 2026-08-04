package org.y0x79min.rPG_Server.skillsystem.skills.sword;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Color;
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

public final class EogiyeonggeomSkill implements ActiveSkill {

    public static final String ID = "normal.sword.third.eogiyeonggeom";

    private static final String REQUIRED_SKILL_ID = SlaughterSkill.ID;
    private static final int REQUIRED_SKILL_LEVEL = 10;
    private static final int REQUIRED_PLAYER_LEVEL = 60;

    private static final int EDGE_SWORD_COUNT = 8;
    private static final int CENTER_SWORD_COUNT = 4;
    private static final int SWORD_COUNT = EDGE_SWORD_COUNT + CENTER_SWORD_COUNT;
    private static final double SIDE_ANGLE_DEGREES = 0.0;
    private static final double TOP_DOWN_ANGLE_DEGREES = 0.0;
    private static final double RANGE = 13.0;
    private static final double BOX_HALF = 1.5;
    private static final int MAX_TARGETS = 7;
    private static final int HIT_COUNT = 4;
    private static final long HIT_INTERVAL_TICKS = 2L;
    private static final int CAST_DELAY_TICKS = 8;
    private static final int RECOVERY_TICKS = 6;
    private static final double LAUNCH_PROGRESS_TICKS = 5.0;
    private static final int LAUNCH_REMOVE_TICK = 6;
    private static final double PREPARE_START_FORWARD_OFFSET = 1.5;
    private static final double MANA_COST = 110.0;

    private static final Particle.DustOptions DARK_EDGE_DUST = new Particle.DustOptions(Color.fromRGB(8, 5, 14), 1.05f);
    private static final Particle.DustOptions DARK_CORE_DUST = new Particle.DustOptions(Color.fromRGB(70, 38, 115),
            0.82f);
    private static final Particle.DustOptions DARK_GLOW_DUST = new Particle.DustOptions(Color.fromRGB(45, 120, 135),
            0.62f);

    // RapidStabSkill 일반 창 기준 보정값.
    private static final Quaternionf SWORD_LEFT_ROTATION = new Quaternionf(
            new AxisAngle4f((float) Math.toRadians(-45.0), 0f, 0f, 1f));
    private static final Quaternionf SWORD_RIGHT_ROTATION = new Quaternionf(
            new AxisAngle4f((float) Math.toRadians(0.0), 0f, 0f, 1f));
    private static final Vector3f SWORD_SCALE = new Vector3f(1.2f, 1.2f, 1.2f);
    private static final double LAUNCH_END_SCALE_MULTIPLIER = 1.5;
    private static final Vector3f ZERO_SCALE = new Vector3f(0.0f, 0.0f, 0.0f);

    private final Map<UUID, PendingSwords> pending = new ConcurrentHashMap<>();

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "어기영검";
    }

    @Override
    public String description(int level) {
        int safe = Math.max(1, level);
        int next = safe + 1;
        return "§7네더라이트 검을 소환해 시야 방향으로 §f§l" + (int) RANGE + "칸§7 발사합니다."
                + "\n§7진행 경로의 적 최대 §f§l" + MAX_TARGETS + "마리§7를 공격합니다."
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(safe))
                + "%§7, 총 §f§l" + HIT_COUNT + "회"
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(safe)) + "초"
                + " §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(safe))
                + "\n\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next))
                + "%§7, 총 §f§l" + HIT_COUNT + "회"
                + "\n§7쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초";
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
    public Map<String, Integer> requiredNormalSkillLevels() {
        return Map.of(REQUIRED_SKILL_ID, REQUIRED_SKILL_LEVEL);
    }

    @Override
    public int requiredPlayerLevel() {
        return REQUIRED_PLAYER_LEVEL;
    }

    @Override
    public double cooldownSeconds(int level) {
        double value = 6.0 - (Math.min(Math.max(1, level), 10) - 1) * (3.0 / 9.0);
        return Math.max(3.0, value);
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
        return false;
    }

    @Override
    public boolean lockMovementDuringRecovery() {
        return false;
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
        return 150.0 + (Math.min(Math.max(1, level), 10) - 1) * 5.0;
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return player != null && player.isOnline() && !player.isDead();
    }

    @Override
    public void onCastStart(SkillSystemManager manager, Player player, PlayerState state, int level) {
        PendingSwords old = pending.remove(player.getUniqueId());
        if (old != null) {
            old.remove();
        }

        PendingSwords prepared = spawnPreparedSwords(player);
        pending.put(player.getUniqueId(), prepared);

        manager.getPlugin().getServer().getScheduler().runTaskLater(manager.getPlugin(), () -> {
            PendingSwords current = pending.get(player.getUniqueId());
            if (current == prepared) {
                current.remove();
                pending.remove(player.getUniqueId(), current);
            }
        }, CAST_DELAY_TICKS + 40L);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (manager == null || player == null || !player.isOnline() || player.isDead()) {
            return false;
        }

        PendingSwords swords = pending.remove(player.getUniqueId());
        if (swords == null || swords.displays().isEmpty()) {
            swords = spawnPreparedSwords(player);
        }

        SkillSystemManager.SkillDamageSnapshot snapshot = manager.createSkillDamageSnapshot(player);
        String castKey = manager.nextCastKey(player) + ".eogiyeonggeom";
        List<HitTarget> targets = findTargets(manager, player, swords.origin(), swords.direction(), swords.right(),
                swords.up());

        player.swingMainHand();
        playLaunchSound(player.getLocation());
        launchSwords(manager, player, swords);
        scheduleDamage(manager, player, level, castKey, snapshot, targets);
        return true;
    }

    private PendingSwords spawnPreparedSwords(Player player) {
        Location eye = player.getEyeLocation();
        Vector direction = safeDirection(eye.getDirection());
        Vector right = rightVector(direction, player);
        Vector up = right.clone().crossProduct(direction).normalize();

        Location origin = player.getLocation().clone()
                .add(0.0, player.getHeight() * 0.62, 0.0)
                .add(direction.clone().multiply(0.30 + PREPARE_START_FORWARD_OFFSET));

        float yaw = yawFromDirection(direction);
        float pitch = pitchFromDirection(direction);
        World world = player.getWorld();
        ItemStack sword = displaySwordItem(player);
        List<SwordState> swordStates = new ArrayList<>();

        for (int i = 0; i < EDGE_SWORD_COUNT; i++) {
            ScreenOffset offset = swordOffset(i);
            Vector launchDirection = launchDirection(direction, right, up, offset);
            float swordYaw = yawFromDirection(launchDirection);
            float swordPitch = pitchFromDirection(launchDirection);
            Location loc = origin.clone()
                    .add(right.clone().multiply(offset.x()))
                    .add(up.clone().multiply(offset.y()))
                    .subtract(direction.clone().multiply(0.35 + offset.depth()));

            ItemDisplay display = (ItemDisplay) world.spawnEntity(loc, EntityType.ITEM_DISPLAY);
            display.setItemStack(sword);
            display.setInterpolationDelay(0);
            display.setInterpolationDuration(1);
            display.setTeleportDuration(2);
            display.setGlowing(false);
            applySwordPose(display, loc, swordYaw, swordPitch, ZERO_SCALE);
            swordStates.add(new SwordState(display, launchDirection, swordYaw, swordPitch, i, loc.clone()));
        }

        playPrepareSound(origin);
        growPreparedSwords(player, origin, swordStates);

        return new PendingSwords(origin, direction, right, up, yaw, pitch, sword, swordStates);
    }

    private void playPrepareSound(Location origin) {
        World world = origin.getWorld();
        if (world == null) {
            return;
        }
        world.playSound(origin, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.PLAYERS, 0.90f, 1.28f);
        world.playSound(origin, Sound.ENTITY_ILLUSIONER_PREPARE_MIRROR, SoundCategory.PLAYERS, 0.72f, 0.72f);
        world.playSound(origin, Sound.BLOCK_BEACON_AMBIENT, SoundCategory.PLAYERS, 0.42f, 1.62f);
    }

    private void growPreparedSwords(Player player, Location origin, List<SwordState> swords) {
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    cancel();
                    return;
                }

                if (tick > CAST_DELAY_TICKS) {
                    cancel();
                    return;
                }

                if (tick == 4) {
                    playPrepareSound(origin);
                }

                float scale = (float) Math.min(1.0, tick / (double) CAST_DELAY_TICKS) * SWORD_SCALE.x;
                Vector3f currentScale = new Vector3f(scale, scale, scale);

                for (SwordState sword : swords) {
                    ItemDisplay display = sword.display();
                    if (display == null || !display.isValid()) {
                        continue;
                    }
                    applySwordPose(display, sword.prepareLocation(), sword.yaw(), sword.pitch(), currentScale);
                }

                tick++;
            }
        }.runTaskTimer(org.bukkit.plugin.java.JavaPlugin.getProvidingPlugin(getClass()), 0L, 1L);
    }

    private ItemStack displaySwordItem(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item == null || item.getType().isAir() || !item.getType().name().endsWith("_SWORD")) {
            return new ItemStack(Material.NETHERITE_SWORD);
        }

        ItemStack copy = item.clone();
        copy.setAmount(1);
        return copy;
    }

    private ScreenOffset swordOffset(int index) {
        return switch (index) {
            case 0 -> new ScreenOffset(-2.25, -0.35, 0.18);
            case 1 -> new ScreenOffset(-1.95, 0.55, 0.08);
            case 2 -> new ScreenOffset(-1.10, 1.24, 0.00);
            case 3 -> new ScreenOffset(-0.18, 1.55, -0.05);
            case 4 -> new ScreenOffset(0.86, 1.42, -0.02);
            case 5 -> new ScreenOffset(1.65, 0.82, 0.06);
            case 6 -> new ScreenOffset(2.18, 0.02, 0.14);
            default -> new ScreenOffset(2.00, -0.78, 0.22);
        };
    }

    private ScreenOffset randomCenterOffset() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return new ScreenOffset(
                random.nextDouble(-0.42, 0.43),
                random.nextDouble(-0.82, 0.02),
                random.nextDouble(-0.04, 0.28));
    }

    private void launchSwords(SkillSystemManager manager, Player player, PendingSwords swords) {
        for (int i = 0; i < swords.swords().size(); i++) {
            SwordState sword = swords.swords().get(i);
            ItemDisplay display = sword.display();
            if (display == null || !display.isValid()) {
                continue;
            }

            Location start = display.getLocation().clone();
            int swordIndex = sword.index();
            long launchDelay = (launchOrder(swordIndex) / 2) * 2L;

            launchSwordDisplay(manager, sword, start, launchDelay);
        }

        for (int i = 0; i < CENTER_SWORD_COUNT; i++) {
            int centerIndex = i;
            long launchDelay = i * 2L;
            manager.getPlugin().getServer().getScheduler().runTaskLater(manager.getPlugin(), () -> {
                if (!player.isOnline() || player.isDead()) {
                    return;
                }
                SwordState centerSword = spawnCenterSword(player, swords, centerIndex);
                launchSwordDisplay(manager, centerSword, centerSword.display().getLocation().clone(), 0L);
            }, launchDelay);
        }
    }

    private SwordState spawnCenterSword(Player player, PendingSwords swords, int centerIndex) {
        ScreenOffset offset = randomCenterOffset();
        Location loc = swords.origin().clone()
                .add(swords.right().clone().multiply(offset.x()))
                .add(swords.up().clone().multiply(offset.y()))
                .subtract(swords.direction().clone().multiply(0.18 + offset.depth()));

        Vector launchDirection = swords.direction().clone();
        float yaw = yawFromDirection(launchDirection);
        float pitch = pitchFromDirection(launchDirection);

        ItemDisplay display = (ItemDisplay) player.getWorld().spawnEntity(loc, EntityType.ITEM_DISPLAY);
        display.setItemStack(swords.displayItem().clone());
        display.setInterpolationDelay(0);
        display.setInterpolationDuration(1);
        display.setTeleportDuration(2);
        display.setGlowing(false);
        applySwordPose(display, loc, yaw, pitch);

        int swordIndex = EDGE_SWORD_COUNT + centerIndex;
        return new SwordState(display, launchDirection, yaw, pitch, swordIndex, loc.clone());
    }

    private void launchSwordDisplay(SkillSystemManager manager, SwordState sword, Location start, long delayTicks) {
        ItemDisplay display = sword.display();
        int swordIndex = sword.index();

        new BukkitRunnable() {
            int tick = 0;
            Location previousTail = start.clone().subtract(sword.direction().clone().multiply(0.62));

            @Override
            public void run() {
                if (!display.isValid()) {
                    cancel();
                    return;
                }

                if (tick > LAUNCH_REMOVE_TICK) {
                    display.remove();
                    cancel();
                    return;
                }

                double progress = Math.min(1.0, tick / LAUNCH_PROGRESS_TICKS);
                Location loc = start.clone().add(sword.direction().clone().multiply(RANGE * progress));
                Location tail = loc.clone().subtract(sword.direction().clone().multiply(0.62));
                double scaleMultiplier = 1.0 + (LAUNCH_END_SCALE_MULTIPLIER - 1.0) * progress;
                Vector3f launchScale = new Vector3f(
                        (float) (SWORD_SCALE.x * scaleMultiplier),
                        (float) (SWORD_SCALE.y * scaleMultiplier),
                        (float) (SWORD_SCALE.z * scaleMultiplier));
                applySwordPose(display, loc, sword.yaw(), sword.pitch(), launchScale);

                if (tick > 0 && tick <= LAUNCH_PROGRESS_TICKS) {
                    spawnTrailLine(display.getWorld(), previousTail, tail, swordIndex, tick);
                }
                previousTail = tail;

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), delayTicks, 1L);
    }

    private int launchOrder(int swordIndex) {
        return switch (swordIndex) {
            case 0 -> 0; // 왼쪽 가장 아래
            case 4 -> 1; // 오른쪽 맨 위
            case 1 -> 2; // 왼쪽 한 칸 위
            case 5 -> 3; // 오른쪽 한 칸 아래
            case 2 -> 4;
            case 6 -> 5;
            case 3 -> 6;
            case 7 -> 7;
            default -> swordIndex;
        };
    }

    private Vector launchDirection(Vector baseDirection, Vector right, Vector up, ScreenOffset offset) {
        Vector direction = baseDirection.clone();
        double side = 0.0;
        double vertical = 0.0;

        if (offset.x() < -0.50) {
            side = Math.tan(Math.toRadians(SIDE_ANGLE_DEGREES));
        } else if (offset.x() > 0.50) {
            side = -Math.tan(Math.toRadians(SIDE_ANGLE_DEGREES));
        }

        if (offset.y() > 1.0) {
            vertical = -Math.tan(Math.toRadians(TOP_DOWN_ANGLE_DEGREES));
        }

        direction.add(right.clone().multiply(side));
        direction.add(up.clone().multiply(vertical));
        return safeDirection(direction);
    }

    private void scheduleDamage(SkillSystemManager manager,
            Player player,
            int level,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot snapshot,
            List<HitTarget> targets) {
        for (HitTarget hitTarget : targets) {
            long reachDelay = reachDelayTicks(hitTarget.forward());
            for (int hit = 0; hit < HIT_COUNT; hit++) {
                int hitIndex = hit;
                LivingEntity target = hitTarget.target();
                manager.getPlugin().getServer().getScheduler().runTaskLater(manager.getPlugin(), () -> {
                    if (!player.isOnline() || player.isDead()) {
                        return;
                    }
                    if (!isLiveTarget(manager, player, target)) {
                        return;
                    }
                    manager.applySkillDamage(player, target, damagePercent(level), castKey, id(), snapshot);
                    spawnHitFx(target, hitIndex);
                }, reachDelay + hit * HIT_INTERVAL_TICKS);
            }
        }
    }

    private long reachDelayTicks(double forwardDistance) {
        double clamped = Math.max(0.0, Math.min(RANGE, forwardDistance));
        return Math.max(0L, Math.round((clamped / RANGE) * 4.0));
    }

    private List<HitTarget> findTargets(SkillSystemManager manager,
            Player player,
            Location origin,
            Vector direction,
            Vector right,
            Vector up) {
        List<TargetCandidate> candidates = new ArrayList<>();
        World world = origin.getWorld();
        if (world == null) {
            return List.of();
        }

        Location center = origin.clone().add(direction.clone().multiply(RANGE * 0.5));
        double searchRadius = RANGE * 0.5 + BOX_HALF + 1.0;

        for (Entity entity : world.getNearbyEntities(center, searchRadius, searchRadius, searchRadius)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            if (!manager.isValidSkillTarget(player, living)) {
                continue;
            }

            Location body = living.getLocation().clone().add(0.0, living.getHeight() * 0.55, 0.0);
            Vector rel = body.toVector().subtract(origin.toVector());
            double forward = rel.dot(direction);
            if (forward < 0.0 || forward > RANGE) {
                continue;
            }
            double side = Math.abs(rel.dot(right));
            double height = Math.abs(rel.dot(up));
            if (side > BOX_HALF || height > BOX_HALF) {
                continue;
            }

            candidates.add(new TargetCandidate(living, forward, side + height));
        }

        candidates.sort(Comparator
                .comparingDouble(TargetCandidate::forward)
                .thenComparingDouble(TargetCandidate::offset));

        List<HitTarget> out = new ArrayList<>();
        for (TargetCandidate candidate : candidates) {
            out.add(new HitTarget(candidate.target(), candidate.forward()));
            if (out.size() >= MAX_TARGETS) {
                break;
            }
        }
        return out;
    }

    private boolean isLiveTarget(SkillSystemManager manager, Player player, LivingEntity target) {
        return target != null
                && target.isValid()
                && !target.isDead()
                && target.getHealth() > 0.0
                && target.getWorld() == player.getWorld()
                && manager.isValidSkillTarget(player, target);
    }

    private void spawnTrailLine(World world, Location from, Location to, int swordIndex, int tick) {
        if (world == null || from == null || to == null) {
            return;
        }
        if (tick % 2 != 0) {
            return;
        }

        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (length <= 0.001) {
            return;
        }

        int points = Math.max(2, (int) Math.ceil(length / 0.55));
        for (int i = 0; i <= points; i++) {
            double progress = i / (double) points;
            Location point = from.clone().add(delta.clone().multiply(progress));

            world.spawnParticle(Particle.DUST, point, 1, 0.004, 0.004, 0.004, 0.0, DARK_EDGE_DUST, true);
            if ((i + swordIndex + tick) % 5 == 0) {
                world.spawnParticle(Particle.DUST, point, 1, 0.005, 0.005, 0.005, 0.0, DARK_CORE_DUST, true);
            }
        }
    }

    private void spawnHitFx(LivingEntity target, int hitIndex) {
        Location loc = target.getLocation().clone().add(0.0, target.getHeight() * 0.55, 0.0);
        World world = loc.getWorld();
        if (world == null) {
            return;
        }

        world.spawnParticle(Particle.DUST, loc, 4, 0.18, 0.14, 0.18, 0.0, DARK_EDGE_DUST, true);
        world.spawnParticle(Particle.DUST, loc, 2, 0.12, 0.10, 0.12, 0.0, DARK_CORE_DUST, true);
        if (hitIndex % 2 == 0) {
            world.spawnParticle(Particle.WITCH, loc, 1, 0.10, 0.08, 0.10, 0.01);
        }

        world.playSound(loc, Sound.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.PLAYERS, 0.75f, 0.82f + hitIndex * 0.08f);
        world.playSound(loc, Sound.ITEM_TRIDENT_HIT, SoundCategory.PLAYERS, 0.35f, 1.25f + hitIndex * 0.06f);
    }

    private void playLaunchSound(Location loc) {
        World world = loc.getWorld();
        if (world == null) {
            return;
        }
        world.playSound(loc, Sound.ENTITY_WITHER_SHOOT, SoundCategory.PLAYERS, 0.50f, 1.65f);
        world.playSound(loc, Sound.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 0.62f, 1.35f);
        world.playSound(loc, Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.72f, 0.72f);
    }

    private void applySwordPose(ItemDisplay display, Location loc, float yaw, float pitch) {
        applySwordPose(display, loc, yaw, pitch, SWORD_SCALE);
    }

    private void applySwordPose(ItemDisplay display, Location loc, float yaw, float pitch, Vector3f scale) {
        Location tp = loc.clone();
        tp.setYaw(yaw);
        tp.setPitch(correctSwordPitch(pitch));
        display.teleport(tp);
        display.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                new Quaternionf(SWORD_LEFT_ROTATION),
                new Vector3f(scale),
                new Quaternionf(SWORD_RIGHT_ROTATION)));
    }

    private float correctSwordPitch(float pitch) {
        if (Math.abs(pitch) < 0.01f) {
            return -90f;
        }
        return pitch + 90f;
    }

    private Vector safeDirection(Vector raw) {
        Vector direction = raw == null ? new Vector(0, 0, 1) : raw.clone();
        if (direction.lengthSquared() <= 1.0E-6) {
            direction = new Vector(0, 0, 1);
        }
        return direction.normalize();
    }

    private Vector rightVector(Vector direction, Player player) {
        Vector flat = player.getLocation().getDirection().clone().setY(0.0);
        if (flat.lengthSquared() <= 1.0E-6) {
            flat = direction.clone().setY(0.0);
        }
        if (flat.lengthSquared() <= 1.0E-6) {
            flat = new Vector(0, 0, 1);
        }
        flat.normalize();
        return new Vector(-flat.getZ(), 0.0, flat.getX()).normalize();
    }

    private float yawFromDirection(Vector dir) {
        Vector d = safeDirection(dir);
        return (float) Math.toDegrees(Math.atan2(-d.getX(), d.getZ()));
    }

    private float pitchFromDirection(Vector dir) {
        Vector d = safeDirection(dir);
        double horizontal = Math.sqrt(d.getX() * d.getX() + d.getZ() * d.getZ());
        return (float) Math.toDegrees(Math.atan2(-d.getY(), horizontal));
    }

    private record ScreenOffset(double x, double y, double depth) {
    }

    private record TargetCandidate(LivingEntity target, double forward, double offset) {
    }

    private record SwordState(ItemDisplay display, Vector direction, float yaw, float pitch, int index,
            Location prepareLocation) {
    }

    private record PendingSwords(
            Location origin,
            Vector direction,
            Vector right,
            Vector up,
            float yaw,
            float pitch,
            ItemStack displayItem,
            List<SwordState> swords) {

        private List<ItemDisplay> displays() {
            List<ItemDisplay> displays = new ArrayList<>();
            for (SwordState sword : swords) {
                displays.add(sword.display());
            }
            return displays;
        }

        private void remove() {
            for (SwordState sword : swords) {
                ItemDisplay display = sword.display();
                if (display != null && display.isValid()) {
                    display.remove();
                }
            }
        }
    }

    private record HitTarget(LivingEntity target, double forward) {
    }
}
