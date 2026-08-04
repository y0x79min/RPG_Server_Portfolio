package org.y0x79min.rPG_Server.skillsystem.skills.sword;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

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
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public final class SlaughterSkill implements ActiveSkill {

    public static final String ID = "normal.sword.second.slaughter";

    private static final String REQUIRED_SKILL_ID = "normal.sword.second.samgyeok_cham";
    private static final int REQUIRED_SKILL_LEVEL = 5;
    private static final int REQUIRED_PLAYER_LEVEL = 50;

    private static final double TARGET_RANGE = 8.0;
    private static final double TARGET_RAY_SIZE = 0.42;
    private static final int HIT_COUNT = 10;
    private static final long HIT_INTERVAL_TICKS = 2L;
    private static final int CAST_DELAY_TICKS = 4;
    private static final int SEQUENCE_TICKS = 20;
    private static final double COOLDOWN_SECONDS = 20.0;
    private static final double MANA_COST = 200.0;
    private static final double AREA_DAMAGE_PERCENT = 30.0;
    private static final double AREA_DAMAGE_RADIUS = 2.70 * 1.3;
    private static final int AREA_DAMAGE_MAX_TARGETS = 5;

    private static final double SLASH_HALF_LENGTH = 2.70 * 1.3;
    private static final double FAKE_SLASH_LENGTH_MULTIPLIER = 1.20;
    private static final double FAKE_SLASH_CENTER_OFFSET_MIN = 0.95 * 1.3;
    private static final double FAKE_SLASH_CENTER_OFFSET_MAX = 1.45 * 1.3;
    private static final int SLASH_POINTS = 36;
    private static final Particle.DustOptions EDGE_DUST = new Particle.DustOptions(Color.fromRGB(18, 8, 28), 0.72f);
    private static final Particle.DustOptions CORE_DUST = new Particle.DustOptions(Color.fromRGB(115, 62, 185), 0.58f);
    private static final Particle.DustOptions TRAIL_GLOW_DUST = new Particle.DustOptions(Color.fromRGB(45, 120, 135),
            0.62f);

    private final Map<UUID, TargetAnchor> pendingTargets = new ConcurrentHashMap<>();

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "도륙내기";
    }

    @Override
    public String description(int level) {
        int safeLevel = Math.max(1, level);
        int next = safeLevel + 1;
        return "§7십자선에 조준한 §f§l" + (int) TARGET_RANGE + "칸§7 이내 적 한 명을 도륙합니다."
                + "\n§7직접 피해량: §f§l" + (int) Math.round(damagePercent(safeLevel))
                + "%§7, 총 §f§l" + HIT_COUNT + "회"
                + "\n§7시전 위치 반경 §f§l"
                + String.format(java.util.Locale.US, "%.1f", AREA_DAMAGE_RADIUS)
                + "칸§7의 적 최대 §f§l" + AREA_DAMAGE_MAX_TARGETS
                + "마리§7에게 §f§l" + (int) AREA_DAMAGE_PERCENT
                + "%§7의 피해를 총 §f§l" + HIT_COUNT + "회§7 줍니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(safeLevel)) + "초"
                + " §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(safeLevel))
                + "\n\n§c다음레벨:"
                + "\n§7직접 피해량: §f§l" + (int) Math.round(damagePercent(next))
                + "%§7, 총 §f§l" + HIT_COUNT + "회";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.SWORD;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.SECOND;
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
        return COOLDOWN_SECONDS;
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
        return SEQUENCE_TICKS;
    }

    @Override
    public boolean canCancelRecovery() {
        return false;
    }

    @Override
    public double damagePercent(int level) {
        return 50.0 + Math.max(0, level - 1);
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return player != null && player.isOnline() && !player.isDead();
    }

    @Override
    public void onCastStart(SkillSystemManager manager, Player player, PlayerState state, int level) {
        LivingEntity target = findTarget(manager, player);
        UUID playerId = player.getUniqueId();
        TargetAnchor anchor = new TargetAnchor(
                target == null ? null : target.getUniqueId(),
                target == null ? fallbackCenter(player) : targetCenter(target));
        pendingTargets.put(playerId, anchor);
        Bukkit.getScheduler().runTaskLater(manager.getPlugin(),
                () -> pendingTargets.remove(playerId, anchor), CAST_DELAY_TICKS + 20L);

        Location loc = player.getEyeLocation().add(player.getEyeLocation().getDirection().normalize().multiply(0.7));
        World world = loc.getWorld();
        if (world == null)
            return;
        world.playSound(loc, Sound.ENTITY_ILLUSIONER_PREPARE_MIRROR, SoundCategory.PLAYERS, 0.45f, 1.65f);
        world.spawnParticle(Particle.WITCH, loc, 12, 0.18, 0.18, 0.18, 0.02);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        TargetAnchor anchor = pendingTargets.remove(player.getUniqueId());
        if (anchor == null)
            anchor = new TargetAnchor(null, fallbackCenter(player));

        String castKey = manager.nextCastKey(player) + ".slaughter";
        SkillSystemManager.SkillDamageSnapshot snapshot = manager.createSkillDamageSnapshot(player);

        LivingEntity initialTarget = resolveTarget(manager, player, anchor);
        Location initialCenter = initialTarget == null
                ? anchor.lastLocation.clone()
                : targetCenter(initialTarget);
        List<LivingEntity> surroundingTargets = findInitialAreaTargets(
                manager,
                player,
                initialCenter,
                initialTarget);

        player.swingMainHand();
        for (int hitIndex = 0; hitIndex < HIT_COUNT; hitIndex++) {
            final int index = hitIndex;
            manager.getPlugin().getServer().getScheduler().runTaskLater(manager.getPlugin(), () -> {
                if (!player.isOnline() || player.isDead())
                    return;

                spawnRandomSlash(manager, initialCenter, index);
                playHitSounds(initialCenter, index);

                if (isLockedTargetValid(manager, player, initialTarget)) {
                    manager.applySkillDamage(
                            player,
                            initialTarget,
                            damagePercent(level),
                            castKey,
                            id(),
                            snapshot);
                }
                applyLockedAreaDamage(
                        manager,
                        player,
                        surroundingTargets,
                        castKey,
                        snapshot);
            }, hitIndex * HIT_INTERVAL_TICKS);
        }
        return true;
    }

    private List<LivingEntity> findInitialAreaTargets(
            SkillSystemManager manager,
            Player player,
            Location center,
            LivingEntity primaryTarget) {
        List<LivingEntity> lockedTargets = new ArrayList<>();
        if (center == null || center.getWorld() == null) {
            return lockedTargets;
        }

        List<LivingEntity> targets = new ArrayList<>(
                manager.findSkillTargets(player, center, AREA_DAMAGE_RADIUS));
        targets.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(center)));

        for (LivingEntity target : targets) {
            if (target == null || !target.isValid() || target.isDead()) {
                continue;
            }
            if (primaryTarget != null && target.getUniqueId().equals(primaryTarget.getUniqueId())) {
                continue;
            }

            lockedTargets.add(target);
            if (lockedTargets.size() >= AREA_DAMAGE_MAX_TARGETS) {
                break;
            }
        }
        return lockedTargets;
    }

    private void applyLockedAreaDamage(
            SkillSystemManager manager,
            Player player,
            List<LivingEntity> targets,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot snapshot) {
        for (LivingEntity target : targets) {
            if (!isLockedTargetValid(manager, player, target)) {
                continue;
            }

            manager.applySkillDamage(
                    player,
                    target,
                    AREA_DAMAGE_PERCENT,
                    castKey,
                    id(),
                    snapshot);
            spawnAreaHitEffect(target);
        }
    }

    private boolean isLockedTargetValid(
            SkillSystemManager manager,
            Player player,
            LivingEntity target) {
        return target != null
                && target.isValid()
                && !target.isDead()
                && target.getHealth() > 0
                && manager.isValidSkillTarget(player, target);
    }

    private void spawnAreaHitEffect(LivingEntity target) {
        Location hit = target.getLocation().clone().add(0, target.getHeight() * 0.5, 0);
        World world = hit.getWorld();
        if (world == null) {
            return;
        }

        world.spawnParticle(Particle.DUST, hit, 5, 0.16, 0.16, 0.16, 0, EDGE_DUST, true);
        world.spawnParticle(Particle.WITCH, hit, 2, 0.12, 0.12, 0.12, 0.01);
    }

    private LivingEntity findTarget(SkillSystemManager manager, Player player) {
        if (manager == null || player == null || !player.isOnline() || player.isDead())
            return null;

        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection();
        if (direction.lengthSquared() <= 1.0E-6)
            return null;

        RayTraceResult result = player.getWorld().rayTraceEntities(
                eye,
                direction.normalize(),
                TARGET_RANGE,
                TARGET_RAY_SIZE,
                entity -> entity instanceof LivingEntity living
                        && manager.isValidSkillTarget(player, living)
                        && player.hasLineOfSight(living));

        Entity hit = result == null ? null : result.getHitEntity();
        return hit instanceof LivingEntity living ? living : null;
    }

    private boolean isValidTarget(SkillSystemManager manager, Player player, LivingEntity target) {
        return target != null
                && target.isValid()
                && !target.isDead()
                && target.getHealth() > 0.0
                && target.getWorld() == player.getWorld()
                && manager.isValidSkillTarget(player, target);
    }

    private LivingEntity resolveTarget(SkillSystemManager manager, Player player, TargetAnchor anchor) {
        if (anchor == null || anchor.targetId == null)
            return null;
        Entity rawTarget = Bukkit.getEntity(anchor.targetId);
        return rawTarget instanceof LivingEntity living && isValidTarget(manager, player, living) ? living : null;
    }

    private Location fallbackCenter(Player player) {
        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection();
        if (direction.lengthSquared() <= 1.0E-6)
            direction = new Vector(0.0, 0.0, 1.0);
        return player.getLocation()
                .add(0.0, player.getHeight() * 0.55, 0.0)
                .add(direction.normalize().multiply(2.0));
    }

    private Location targetCenter(LivingEntity target) {
        return target.getLocation().add(0.0, target.getHeight() * 0.55, 0.0);
    }

    private void spawnRandomSlash(SkillSystemManager manager, Location center, int hitIndex) {
        Location slashCenter = center.clone();
        World world = slashCenter.getWorld();
        if (world == null)
            return;

        ThreadLocalRandom random = ThreadLocalRandom.current();
        double angle = random.nextDouble(Math.PI * 2.0);
        double vertical = random.nextDouble(-0.65, 0.66);
        Vector slashDirection = new Vector(Math.cos(angle), vertical, Math.sin(angle)).normalize();
        Vector fakeSlashDirection = rotateAroundAxis(
                slashDirection,
                new Vector(0.0, 1.0, 0.0),
                random.nextBoolean() ? Math.toRadians(38.0) : Math.toRadians(-38.0));
        if (Math.abs(fakeSlashDirection.dot(slashDirection)) > 0.92) {
            fakeSlashDirection = new Vector(-slashDirection.getZ(), slashDirection.getY(), slashDirection.getX()).normalize();
        }
        Vector offsetA = slashDirection.clone().crossProduct(fakeSlashDirection);
        if (offsetA.lengthSquared() <= 1.0E-6) {
            offsetA = new Vector(-slashDirection.getZ(), 0.0, slashDirection.getX());
        }
        offsetA.normalize();

        Vector offsetB = fakeSlashDirection.clone().crossProduct(offsetA);
        if (offsetB.lengthSquared() <= 1.0E-6) {
            offsetB = new Vector(0.0, 1.0, 0.0);
        }
        offsetB.normalize();

        double offsetAngle = random.nextDouble(Math.PI * 2.0);
        double offsetDistance = random.nextDouble(FAKE_SLASH_CENTER_OFFSET_MIN, FAKE_SLASH_CENTER_OFFSET_MAX);
        Vector fakeOffset = offsetA.clone().multiply(Math.cos(offsetAngle))
                .add(offsetB.clone().multiply(Math.sin(offsetAngle) * 0.55))
                .normalize()
                .multiply(offsetDistance);

        Location start = slashCenter.clone().subtract(slashDirection.clone().multiply(SLASH_HALF_LENGTH));
        Location fakeCenter = slashCenter.clone().add(fakeOffset);
        final Vector finalFakeSlashDirection = fakeSlashDirection.clone();
        final Location fakeStart = fakeCenter.clone()
                .subtract(fakeSlashDirection.clone().multiply(SLASH_HALF_LENGTH * FAKE_SLASH_LENGTH_MULTIPLIER));

        for (int animationTick = 0; animationTick < 2; animationTick++) {
            final int segment = animationTick;
            manager.getPlugin().getServer().getScheduler().runTaskLater(manager.getPlugin(), () -> {
                if (slashCenter.getWorld() == null)
                    return;

                double fromProgress = segment * 0.5;
                double toProgress = segment == 0 ? 0.5 : 1.0;
                Location fromLoc = start.clone().add(slashDirection.clone().multiply(SLASH_HALF_LENGTH * 2.0
                        * fromProgress));
                Location toLoc = start.clone().add(slashDirection.clone().multiply(SLASH_HALF_LENGTH * 2.0
                        * toProgress));
                spawnThickSlashLine(world, fromLoc, toLoc, hitIndex + segment);

                spawnFakeSlashSegment(world, fakeStart, finalFakeSlashDirection, segment, hitIndex);
            }, animationTick);
        }

        world.spawnParticle(Particle.CRIT, slashCenter, 5, 0.12, 0.12, 0.12, 0.02);
    }

    private void spawnFakeSlashSegment(World world, Location start, Vector direction, int segment, int hitIndex) {
        double fullLength = SLASH_HALF_LENGTH * 2.0 * FAKE_SLASH_LENGTH_MULTIPLIER;
        double fromProgress = segment * 0.5;
        double toProgress = segment == 0 ? 0.5 : 1.0;
        Location fromLoc = start.clone().add(direction.clone().multiply(fullLength * fromProgress));
        Location toLoc = start.clone().add(direction.clone().multiply(fullLength * toProgress));
        spawnThickSlashLine(world, fromLoc, toLoc, hitIndex + segment + 3);
    }

    private void spawnThickSlashLine(World world, Location from, Location to, int seed) {
        if (world == null || from == null || to == null) {
            return;
        }

        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (length <= 0.001) {
            return;
        }

        int points = Math.max(4, (int) Math.ceil(length / 0.18));
        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i <= points; i++) {
            double progress = i / (double) points;
            Location particle = from.clone().add(delta.clone().multiply(progress));
            particle.add(
                    random.nextDouble(-0.035, 0.035),
                    random.nextDouble(-0.035, 0.035),
                    random.nextDouble(-0.035, 0.035));

            world.spawnParticle(Particle.DUST, particle, 1, 0.010, 0.010, 0.010, 0.0, EDGE_DUST, true);
            world.spawnParticle(Particle.DUST, particle, 1, 0.014, 0.014, 0.014, 0.0, CORE_DUST, true);
            if ((i + seed) % 3 == 0) {
                world.spawnParticle(Particle.DUST, particle, 1, 0.006, 0.006, 0.006, 0.0, TRAIL_GLOW_DUST, true);
            }
            if ((i + seed) % 5 == 0) {
                world.spawnParticle(Particle.WITCH, particle, 1, 0.018, 0.018, 0.018, 0.0);
            }
        }
    }

    private Vector rotateAroundAxis(Vector vector, Vector axis, double radians) {
        Vector v = vector.clone();
        Vector k = axis.clone();
        if (k.lengthSquared() <= 1.0E-6) {
            return v;
        }
        k.normalize();

        double cos = Math.cos(radians);
        double sin = Math.sin(radians);
        Vector term1 = v.clone().multiply(cos);
        Vector term2 = k.clone().crossProduct(v).multiply(sin);
        Vector term3 = k.clone().multiply(k.dot(v) * (1.0 - cos));
        return term1.add(term2).add(term3).normalize();
    }

    private void playHitSounds(Location center, int hitIndex) {
        World world = center.getWorld();
        if (world == null)
            return;

        float pitch = 0.78f + (hitIndex % 5) * 0.08f;
        world.playSound(center, Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.72f, pitch);
        world.playSound(center, Sound.ENTITY_WITHER_SHOOT, SoundCategory.PLAYERS, 0.24f, 1.45f + hitIndex * 0.025f);
        world.playSound(center, Sound.ITEM_TRIDENT_RIPTIDE_1, SoundCategory.PLAYERS, 0.22f, 1.7f);
    }

    private static final class TargetAnchor {
        private final UUID targetId;
        private volatile Location lastLocation;

        private TargetAnchor(UUID targetId, Location lastLocation) {
            this.targetId = targetId;
            this.lastLocation = lastLocation.clone();
        }
    }
}
