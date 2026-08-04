package org.y0x79min.rPG_Server.skillsystem.skills.spear;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public final class SpearPrisonSkill implements ActiveSkill {

    public static final String ID = "normal.spear.second.spear_prison";

    private static final int REQUIRED_PLAYER_LEVEL = 50;
    private static final int REQUIRED_GHOST_SPEAR_LEVEL = 5;
    private static final double TARGET_RANGE = 8.0;
    private static final double TARGET_RAY_SIZE = 0.42;
    private static final int CAST_DELAY_TICKS = 2;
    private static final double COOLDOWN_SECONDS = 20.0;

    private static final int ORIGINAL_SPEAR_COUNT = 5;
    private static final int SPEAR_COUNT = 10;
    private static final float SPEAR_DISPLAY_SCALE = 1.3f;
    private static final int LAUNCH_INTERVAL_TICKS = 3;
    private static final int FLIGHT_TICKS = 5;
    private static final int EMBED_WAIT_TICKS = 10;
    private static final int EXIT_TICKS = 5;
    private static final int FINISHER_HITS = 5;
    private static final double EMBED_SPLASH_RADIUS = 1.5;
    private static final int EMBED_SPLASH_MAX_TARGETS = 5;
    private static final double FINISHER_SPLASH_RADIUS = 3.0;
    private static final int FINISHER_SPLASH_MAX_TARGETS = 6;
    private static final double SPLASH_DAMAGE_MULTIPLIER = 0.5;

    private static final int LAST_SPEAR_EMBED_TICK = (SPEAR_COUNT - 1) * LAUNCH_INTERVAL_TICKS + FLIGHT_TICKS;

    // 창이 전부 꽂히는 시점까지만 후딜.
    // 기존: + EMBED_WAIT_TICKS + EXIT_TICKS 까지 포함해서 너무 길었음.
    private static final int RECOVERY_TICKS = LAST_SPEAR_EMBED_TICK;

    private static final double SPEAR_EMBED_DEPTH = 0.0;
    private static final double TRIDENT_EMBED_DEPTH = 0.42;
    private static final double EXIT_SPEED = 1.35;

    private static final Particle.DustOptions PRISON_DUST = new Particle.DustOptions(Color.fromRGB(85, 220, 255), 0.9f);
    private static final Particle.DustOptions IMPACT_DUST = new Particle.DustOptions(Color.fromRGB(150, 90, 255),
            1.15f);

    private final Map<UUID, TargetAnchor> pendingTargets = new ConcurrentHashMap<>();

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "스피어 프리즌";
    }

    @Override
    public String description(int level) {
        int safeLevel = Math.max(1, level);
        int next = safeLevel + 1;
        return "§7십자선에 조준한 §f§l" + (int) TARGET_RANGE + "칸§7 이내 적 한 명에게 창 §f§l"
                + SPEAR_COUNT + "개§7를 사방에서 차례로 관통시킵니다."
                + "\n§7창 피해량: §f§l" + formatPercent(damagePercent(safeLevel)) + "%"
                + "\n§7창이 꽂힐 때 반경 §f§l" + formatPercent(EMBED_SPLASH_RADIUS)
                + "칸§7의 주변 적 최대 §f§l" + EMBED_SPLASH_MAX_TARGETS
                + "마리§7에게 §f§l" + formatPercent(damagePercent(safeLevel) * SPLASH_DAMAGE_MULTIPLIER)
                + "%§7 피해를 줍니다."
                + "\n§7마지막 관통 피해량: §f§l" + (int) Math.round(finisherDamagePercent(safeLevel))
                + "%§7, 총 §f§l" + FINISHER_HITS + "회"
                + "\n§7창이 빠질 때 반경 §f§l" + formatPercent(FINISHER_SPLASH_RADIUS)
                + "칸§7의 주변 적 최대 §f§l" + FINISHER_SPLASH_MAX_TARGETS
                + "마리§7에게 §f§l"
                + formatPercent(finisherDamagePercent(safeLevel) * SPLASH_DAMAGE_MULTIPLIER)
                + "%§7 피해를 총 §f§l" + FINISHER_HITS + "회§7 줍니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(safeLevel)) + "초"
                + " §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(safeLevel))
                + "\n\n§c다음레벨:"
                + "\n§7창 피해량: §f§l" + formatPercent(damagePercent(next)) + "%"
                + "\n§7마지막 관통 피해량: §f§l" + (int) Math.round(finisherDamagePercent(next))
                + "%§7, 총 §f§l" + FINISHER_HITS + "회";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.SPEAR;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.SECOND;
    }

    @Override
    public Map<String, Integer> requiredNormalSkillLevels() {
        return Map.of(GhostSpearSkill.ID, REQUIRED_GHOST_SPEAR_LEVEL);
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
        return 0.0;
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
    public int stationaryPositionRecordDelayTicks(int level, int castDelayTicks, int recoveryTicks) {
        return castDelayTicks + LAST_SPEAR_EMBED_TICK
                + EMBED_WAIT_TICKS + EXIT_TICKS + 1;
    }

    @Override
    public double damagePercent(int level) {
        // 창이 5개에서 8개로 늘어도 꽂히는 총 피해와 레벨당 총 증가량은 동일하다.
        return (50.0 + Math.max(0, level - 1)) * ORIGINAL_SPEAR_COUNT / SPEAR_COUNT;
    }

    public double finisherDamagePercent(int level) {
        // 기존 250% + 레벨당 5% 를 5등분.
        // 결과: 50% + 레벨당 1%, 이걸 5번 즉시 타격.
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

        Location loc = player.getEyeLocation().add(player.getEyeLocation().getDirection().normalize().multiply(0.65));
        World world = loc.getWorld();
        if (world == null)
            return;
        world.playSound(loc, Sound.ITEM_TRIDENT_RETURN, SoundCategory.PLAYERS, 0.7f, 0.72f);
        world.playSound(loc, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.PLAYERS, 0.45f, 1.55f);
        world.spawnParticle(Particle.DUST, loc, 16, 0.2, 0.2, 0.2, 0.0, PRISON_DUST, true);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        TargetAnchor anchor = pendingTargets.remove(player.getUniqueId());
        if (anchor == null)
            anchor = new TargetAnchor(null, fallbackCenter(player));

        ItemStack held = player.getInventory().getItemInMainHand().clone();
        held.setAmount(1);
        if (WeaponType.fromItem(held) != WeaponType.SPEAR)
            return false;

        String castKey = manager.nextCastKey(player) + ".spear_prison";
        SkillSystemManager.SkillDamageSnapshot snapshot = manager.createSkillDamageSnapshot(player);
        startPrison(manager, player, anchor, held, level, castKey, snapshot);
        return true;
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

    private void startPrison(SkillSystemManager manager,
            Player player,
            TargetAnchor anchor,
            ItemStack spearItem,
            int level,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot snapshot) {
        List<PrisonSpear> spears = new ArrayList<>();
        boolean trident = spearItem.getType() == Material.TRIDENT;

        new BukkitRunnable() {
            int tick;
            int launched;
            int allEmbeddedAt = -1;
            int exitStartedAt = -1;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    cleanup(spears);
                    cancel();
                    return;
                }

                LivingEntity liveTarget = resolveTarget(manager, player, anchor);
                if (liveTarget != null)
                    anchor.lastLocation = targetCenter(liveTarget);
                Location targetLocation = anchor.lastLocation.clone();

                if (launched < SPEAR_COUNT && tick == launched * LAUNCH_INTERVAL_TICKS) {
                    spears.add(spawnSpear(player, targetLocation, spearItem, trident, launched, tick));
                    launched++;
                }

                for (PrisonSpear spear : spears) {
                    updateSpear(manager, player, liveTarget, targetLocation, spear, trident, level, castKey, snapshot,
                            tick);
                }

                if (launched == SPEAR_COUNT && allEmbeddedAt < 0
                        && spears.stream().allMatch(spear -> spear.embedded)) {
                    allEmbeddedAt = tick;
                }

                if (allEmbeddedAt >= 0 && exitStartedAt < 0 && tick >= allEmbeddedAt + EMBED_WAIT_TICKS) {
                    exitStartedAt = tick;
                    for (PrisonSpear spear : spears)
                        spear.exiting = true;
                    playExitStart(targetLocation);
                }

                if (exitStartedAt >= 0 && tick >= exitStartedAt + EXIT_TICKS) {
                    if (liveTarget != null)
                        applyFinisherHits(manager, player, liveTarget, level, castKey, snapshot);
                    applyFinisherSplash(manager, player, targetLocation, liveTarget, level, castKey, snapshot);
                    spawnFinisherFx(targetLocation);
                    cleanup(spears);
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    private void applyFinisherHits(SkillSystemManager manager,
            Player player,
            LivingEntity target,
            int level,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot snapshot) {
        double perHitPercent = finisherDamagePercent(level);

        for (int i = 0; i < FINISHER_HITS; i++) {
            manager.applySkillDamage(player, target, perHitPercent, castKey, id(), snapshot);
        }
    }

    private void applyFinisherSplash(SkillSystemManager manager,
            Player player,
            Location center,
            LivingEntity primaryTarget,
            int level,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot snapshot) {
        List<LivingEntity> targets = nearbyTargets(
                manager, player, center, primaryTarget, FINISHER_SPLASH_RADIUS, FINISHER_SPLASH_MAX_TARGETS);
        double perHitPercent = finisherDamagePercent(level) * SPLASH_DAMAGE_MULTIPLIER;
        for (LivingEntity target : targets) {
            for (int hit = 0; hit < FINISHER_HITS; hit++) {
                manager.applySkillDamage(player, target, perHitPercent, castKey, id(), snapshot);
            }
        }
    }

    private PrisonSpear spawnSpear(Player player,
            Location targetCenter,
            ItemStack spearItem,
            boolean trident,
            int index,
            int launchTick) {
        Location start = incomingOrigin(player, targetCenter, index);
        Vector direction = targetCenter.toVector().subtract(start.toVector());
        if (direction.lengthSquared() <= 1.0E-6)
            direction = new Vector(0.0, -0.1, 1.0);
        direction.normalize();

        ItemDisplay display = start.getWorld().spawn(start, ItemDisplay.class, item -> {
            item.setItemStack(spearItem.clone());
            item.setPersistent(false);
            item.setInvulnerable(true);
            item.setSilent(true);
            item.setGravity(false);
            item.setGlowing(false);
            item.setInterpolationDelay(0);
            item.setInterpolationDuration(1);
        });
        GhostSpearManager.applyPrisonFlightPose(display, start, direction, trident, SPEAR_DISPLAY_SCALE);
        start.getWorld().playSound(start, Sound.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 0.72f,
                1.15f + index * 0.1f);
        return new PrisonSpear(display, start, direction, launchTick, index);
    }

    private void updateSpear(SkillSystemManager manager,
            Player player,
            LivingEntity target,
            Location targetCenter,
            PrisonSpear spear,
            boolean trident,
            int level,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot snapshot,
            int tick) {
        if (!spear.display.isValid())
            return;

        World world = spear.display.getWorld();
        if (spear.exiting) {
            Location next = spear.display.getLocation().add(spear.direction.clone().multiply(EXIT_SPEED));
            GhostSpearManager.applyPrisonFlightPose(spear.display, next, spear.direction, trident,
                    SPEAR_DISPLAY_SCALE);
            world.spawnParticle(Particle.END_ROD, next, 2, 0.04, 0.04, 0.04, 0.025);
            world.spawnParticle(Particle.DUST, next, 2, 0.04, 0.04, 0.04, 0.0, PRISON_DUST, true);
            return;
        }

        double embedDepth = trident ? TRIDENT_EMBED_DEPTH : SPEAR_EMBED_DEPTH;
        Location embeddedLocation = targetCenter.clone().add(spear.direction.clone().multiply(embedDepth));
        if (spear.embedded) {
            GhostSpearManager.applyPrisonFlightPose(spear.display, embeddedLocation, spear.direction, trident,
                    SPEAR_DISPLAY_SCALE);
            return;
        }

        double progress = Math.max(0.0, Math.min(1.0, (tick - spear.launchTick) / (double) FLIGHT_TICKS));
        double smooth = progress * progress * (3.0 - 2.0 * progress);
        Vector travel = embeddedLocation.toVector().subtract(spear.start.toVector()).multiply(smooth);
        Location next = spear.start.clone().add(travel);
        GhostSpearManager.applyPrisonFlightPose(spear.display, next, spear.direction, trident,
                SPEAR_DISPLAY_SCALE);
        world.spawnParticle(Particle.SOUL_FIRE_FLAME, next, 2, 0.04, 0.04, 0.04, 0.01);
        world.spawnParticle(Particle.DUST, next, 2, 0.035, 0.035, 0.035, 0.0, PRISON_DUST, true);
        applyEmbedFlightSplash(manager, player, next, target, spear, level, castKey, snapshot);

        if (progress >= 1.0) {
            spear.embedded = true;
            if (target != null)
                manager.applySkillDamage(player, target, damagePercent(level), castKey, id(), snapshot);
            spawnEmbedFx(targetCenter, spear.index);
        }
    }

    private void applyEmbedFlightSplash(SkillSystemManager manager,
            Player player,
            Location center,
            LivingEntity primaryTarget,
            PrisonSpear spear,
            int level,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot snapshot) {
        if (spear.splashHitTargets.size() >= EMBED_SPLASH_MAX_TARGETS) {
            return;
        }

        UUID primaryId = primaryTarget == null ? null : primaryTarget.getUniqueId();
        double percent = damagePercent(level) * SPLASH_DAMAGE_MULTIPLIER;
        List<LivingEntity> candidates = new ArrayList<>(manager.findSkillTargets(player, center, EMBED_SPLASH_RADIUS));
        candidates.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(center)));
        for (LivingEntity target : candidates) {
            if (primaryId != null && primaryId.equals(target.getUniqueId())) {
                continue;
            }
            if (!spear.splashHitTargets.add(target.getUniqueId())) {
                continue;
            }
            manager.applySkillDamage(player, target, percent, castKey, id(), snapshot);
            if (spear.splashHitTargets.size() >= EMBED_SPLASH_MAX_TARGETS) {
                break;
            }
        }
    }

    private List<LivingEntity> nearbyTargets(SkillSystemManager manager,
            Player player,
            Location center,
            LivingEntity excluded,
            double radius,
            int maxTargets) {
        List<LivingEntity> targets = new ArrayList<>();
        UUID excludedId = excluded == null ? null : excluded.getUniqueId();
        for (LivingEntity target : manager.findSkillTargets(player, center, radius)) {
            if (excludedId != null && excludedId.equals(target.getUniqueId())) {
                continue;
            }
            targets.add(target);
        }
        targets.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(center)));
        if (targets.size() > maxTargets) {
            return new ArrayList<>(targets.subList(0, maxTargets));
        }
        return targets;
    }

    private Location incomingOrigin(Player player, Location center, int index) {
        Vector forward = center.toVector().subtract(player.getEyeLocation().toVector());
        forward.setY(0.0);
        if (forward.lengthSquared() <= 1.0E-6)
            forward = player.getLocation().getDirection().clone().setY(0.0);
        if (forward.lengthSquared() <= 1.0E-6)
            forward = new Vector(0.0, 0.0, 1.0);
        forward.normalize();
        Vector right = new Vector(-forward.getZ(), 0.0, forward.getX()).normalize();

        return switch (index) {
            case 0 -> player.getEyeLocation().add(forward.clone().multiply(0.45));
            case 1 -> center.clone().add(right.clone().multiply(3.2)).subtract(forward.clone().multiply(1.4))
                    .add(0.0, -3.0, 0.0);
            case 2 -> center.clone().subtract(right.clone().multiply(4.0)).add(0.0, 0.80, 0.0);
            case 3 -> center.clone().add(forward.clone().multiply(2.7)).add(right.clone().multiply(1.8))
                    .add(0.0, -3.4, 0.0);
            case 4 -> center.clone().add(forward.clone().multiply(2.7)).subtract(right.clone().multiply(1.8))
                    .add(0.0, 3.4, 0.0);
            case 5 -> center.clone().add(right.clone().multiply(4.0)).add(0.0, 0.8, 0.0);
            case 6 -> center.clone().subtract(forward.clone().multiply(3.2)).subtract(right.clone().multiply(2.1))
                    .add(0.0, 1.4, 0.0);
            case 7 -> center.clone().add(forward.clone().multiply(1.2)).add(right.clone().multiply(3.4))
                    .add(0.0, 2.9, 0.0);
            case 8 -> center.clone().add(forward.clone().multiply(3.4)).subtract(right.clone().multiply(2.8))
                    .add(0.0, 1.2, 0.0);
            default -> center.clone().subtract(forward.clone().multiply(3.6))
                    .subtract(right.clone().multiply(0.8)).add(0.0, 0.4, 0.0);
        };
    }

    private static String formatPercent(double value) {
        if (Math.abs(value - Math.rint(value)) < 1.0E-9)
            return Integer.toString((int) Math.rint(value));
        return String.format(java.util.Locale.US, "%.3f", value)
                .replaceAll("0+$", "")
                .replaceAll("\\.$", "");
    }

    private Location targetCenter(LivingEntity target) {
        return target.getLocation().add(0.0, target.getHeight() * 0.52, 0.0);
    }

    private Location fallbackCenter(Player player) {
        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection();
        if (direction.lengthSquared() <= 1.0E-6)
            direction = new Vector(0.0, 0.0, 1.0);
        return player.getLocation()
                .add(0.0, player.getHeight() * 0.52, 0.0)
                .add(direction.normalize().multiply(2.0));
    }

    private LivingEntity resolveTarget(SkillSystemManager manager, Player player, TargetAnchor anchor) {
        if (anchor == null || anchor.targetId == null)
            return null;
        Entity rawTarget = Bukkit.getEntity(anchor.targetId);
        return rawTarget instanceof LivingEntity living && isValidTarget(manager, player, living) ? living : null;
    }

    private boolean isValidTarget(SkillSystemManager manager, Player player, LivingEntity target) {
        return target != null
                && target.isValid()
                && !target.isDead()
                && target.getHealth() > 0.0
                && target.getWorld() == player.getWorld()
                && manager.isValidSkillTarget(player, target);
    }

    private void spawnEmbedFx(Location center, int index) {
        World world = center.getWorld();
        if (world == null)
            return;
        world.spawnParticle(Particle.ENCHANTED_HIT, center, 13, 0.2, 0.2, 0.2, 0.08);
        world.spawnParticle(Particle.DUST, center, 12, 0.2, 0.2, 0.2, 0.0, IMPACT_DUST, true);
        world.spawnParticle(Particle.CRIT, center, 7, 0.16, 0.16, 0.16, 0.03);
        world.playSound(center, Sound.ITEM_TRIDENT_HIT, SoundCategory.PLAYERS, 0.8f, 1.0f + index * 0.1f);
        world.playSound(center, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.PLAYERS, 0.5f,
                1.25f + index * 0.08f);
    }

    private void playExitStart(Location center) {
        World world = center.getWorld();
        if (world == null)
            return;
        world.playSound(center, Sound.ITEM_TRIDENT_RETURN, SoundCategory.PLAYERS, 1.0f, 0.7f);
        world.playSound(center, Sound.ENTITY_ILLUSIONER_CAST_SPELL, SoundCategory.PLAYERS, 0.6f, 1.7f);
        world.spawnParticle(Particle.FLASH, center, 1, 0.0, 0.0, 0.0, 0.0,
                Color.fromRGB(165, 225, 255), true);
    }

    private void spawnFinisherFx(Location center) {
        World world = center.getWorld();
        if (world == null)
            return;
        world.spawnParticle(Particle.SWEEP_ATTACK, center, 8, 0.55, 0.55, 0.55, 0.05);
        world.spawnParticle(Particle.END_ROD, center, 28, 0.45, 0.45, 0.45, 0.12);
        world.spawnParticle(Particle.DUST, center, 30, 0.5, 0.5, 0.5, 0.0, IMPACT_DUST, true);
        world.playSound(center, Sound.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.PLAYERS, 1.0f, 0.72f);
        world.playSound(center, Sound.ITEM_TRIDENT_THUNDER, SoundCategory.PLAYERS, 0.65f, 1.45f);
    }

    private void cleanup(List<PrisonSpear> spears) {
        for (PrisonSpear spear : spears) {
            if (spear.display != null && spear.display.isValid())
                spear.display.remove();
        }
        spears.clear();
    }

    private static final class PrisonSpear {
        private final ItemDisplay display;
        private final Location start;
        private final Vector direction;
        private final int launchTick;
        private final int index;
        private final Set<UUID> splashHitTargets = new HashSet<>();
        private boolean embedded;
        private boolean exiting;

        private PrisonSpear(ItemDisplay display, Location start, Vector direction, int launchTick, int index) {
            this.display = display;
            this.start = start;
            this.direction = direction;
            this.launchTick = launchTick;
            this.index = index;
        }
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
