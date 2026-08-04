package org.y0x79min.rPG_Server.skillsystem.skills.spear;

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
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public final class CheonchangjinSkill implements ActiveSkill {

    public static final String ID = "normal.spear.third.cheonchangjin";

    private static final int REQUIRED_PLAYER_LEVEL = 60;
    private static final int REQUIRED_SPEAR_PRISON_LEVEL = 10;

    private static final double TARGET_RADIUS = 6.5;
    private static final int MAX_TARGETS = 6;
    private static final int TOTAL_SIGILS = 6;
    private static final int MAX_SIGILS_PER_TARGET = 3;
    private static final double SIGIL_GROUND_OFFSET = 0.08;
    private static final double TILTED_SIGIL_GROUND_OFFSET = 0.28;
    private static final double SIGIL_SIDE_OFFSET = 1.10;
    private static final double SIGIL_SIDE_TILT_DEGREES = 30.0;
    private static final double SIGIL_RADIUS = 0.52;
    private static final int SIGIL_POINTS = 26;

    private static final int CAST_DELAY_TICKS = 10;
    private static final int RECOVERY_TICKS = 6;
    private static final int FLIGHT_TICKS = 4;
    private static final int LINGER_TICKS = 17;
    private static final int EXIT_FLIGHT_TICKS = 4;
    private static final double EXIT_FLIGHT_SPEED = 1.35;
    private static final double EXIT_FLIGHT_DOWNWARD_BIAS = 0.35;
    private static final long HIT_INTERVAL_TICKS = 2L;
    private static final double MANA_COST = 110.0;
    private static final float SPEAR_SCALE = 1.5f;
    private static final double SPEAR_STOP_DISTANCE_MULTIPLIER = 1.08;
    private static final double TRIDENT_STOP_DISTANCE_MULTIPLIER = 2.0;
    private static final double FROZEN_HIT_RADIUS = 1.5;

    private static final Particle.DustOptions SIGIL_DUST =
            new Particle.DustOptions(Color.fromRGB(110, 225, 255), 0.78f);
    private static final Particle.DustOptions SIGIL_CORE_DUST =
            new Particle.DustOptions(Color.fromRGB(200, 250, 255), 0.62f);
    private static final Particle.DustOptions IMPACT_DUST =
            new Particle.DustOptions(Color.fromRGB(95, 210, 255), 1.0f);
    private static final Particle.DustOptions EXIT_TRAIL_DUST =
            new Particle.DustOptions(Color.fromRGB(145, 235, 255), 0.72f);

    private final Map<UUID, PendingCast> pending = new ConcurrentHashMap<>();

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "지풍창";
    }

    @Override
    public String description(int level) {
        int safe = Math.max(1, level);
        int next = safe + 1;
        return "§7주변 §f§l" + formatRange(TARGET_RADIUS) + "칸§7 안의 적 최대 §f§l" + MAX_TARGETS
                + "마리§7 발밑에 창진을 펼칩니다."
                + "\n§7가까운 대상일수록 더 많은 창진이 배치되며, 한 대상은 최대 §f§l" + MAX_SIGILS_PER_TARGET
                + "개§7까지 받습니다."
                + "\n§7창진마다 창이 바닥에서 솟아오르고, 대상은 창 개수에 따라 §f§l"
                + (int) Math.round(damagePercent(safe)) + "%§7 피해를 §f§l3~5회§7 입습니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(safe)) + "초"
                + " §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(safe))
                + "\n\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next))
                + "%§7, 총 §f§l3~5회"
                + "\n§7쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초";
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
    public Map<String, Integer> requiredNormalSkillLevels() {
        return Map.of(SpearPrisonSkill.ID, REQUIRED_SPEAR_PRISON_LEVEL);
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
        return 200.0 + (Math.min(Math.max(1, level), 10) - 1) * 5.0;
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (player == null || !player.isOnline() || player.isDead()) {
            return false;
        }
        return isSpearLikeItem(player.getInventory().getItemInMainHand());
    }

    @Override
    public void onCastStart(SkillSystemManager manager, Player player, PlayerState state, int level) {
        PendingCast old = pending.remove(player.getUniqueId());
        if (old != null) {
            old.cancelled = true;
        }

        List<LivingEntity> targets = findTargets(manager, player);
        List<TargetPlan> plans = createPlans(player, targets);
        PendingCast cast = new PendingCast(displaySpearItem(player), plans);
        pending.put(player.getUniqueId(), cast);

        Location soundLoc = player.getLocation().clone().add(0.0, 1.2, 0.0);
        World world = player.getWorld();
        world.playSound(soundLoc, Sound.BLOCK_CONDUIT_ACTIVATE, SoundCategory.PLAYERS, 0.55f, 1.65f);
        world.playSound(soundLoc, Sound.ITEM_TRIDENT_RETURN, SoundCategory.PLAYERS, 0.55f, 1.15f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (cast.cancelled || !player.isOnline() || player.isDead()) {
                    cancel();
                    return;
                }
                if (tick >= CAST_DELAY_TICKS) {
                    cancel();
                    return;
                }

                drawAllSigils(cast, tick);
                playSigilSound(cast, tick);

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);

        manager.getPlugin().getServer().getScheduler().runTaskLater(manager.getPlugin(), () -> {
            PendingCast current = pending.get(player.getUniqueId());
            if (current == cast) {
                current.cancelled = true;
                pending.remove(player.getUniqueId(), current);
            }
        }, CAST_DELAY_TICKS + 40L);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        PendingCast cast = pending.remove(player.getUniqueId());
        if (cast == null || cast.plans().isEmpty()) {
            List<LivingEntity> targets = findTargets(manager, player);
            cast = new PendingCast(displaySpearItem(player), createPlans(player, targets));
        }
        if (cast.plans().isEmpty()) {
            return false;
        }

        cast.cancelled = true;

        String castKey = manager.nextCastKey(player) + ".jipungchang";
        SkillSystemManager.SkillDamageSnapshot snapshot = manager.createSkillDamageSnapshot(player);
        boolean trident = cast.spearItem().getType() == Material.TRIDENT;

        for (TargetPlan plan : cast.plans()) {
            for (Sigil sigil : plan.sigils()) {
                launchSpear(manager, player, plan, sigil, cast.spearItem(), trident);
            }
            scheduleDamage(manager, player, plan, level, castKey, snapshot);
        }

        player.getWorld().playSound(player.getLocation(), Sound.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 0.72f, 0.85f);
        return true;
    }

    private List<LivingEntity> findTargets(SkillSystemManager manager, Player player) {
        List<LivingEntity> out = new ArrayList<>();
        Location origin = player.getLocation().clone().add(0.0, player.getHeight() * 0.5, 0.0);
        World world = player.getWorld();

        for (Entity entity : world.getNearbyEntities(origin, TARGET_RADIUS, TARGET_RADIUS, TARGET_RADIUS)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            if (!manager.isValidSkillTarget(player, living)) {
                continue;
            }
            if (living.getLocation().distanceSquared(origin) > TARGET_RADIUS * TARGET_RADIUS) {
                continue;
            }
            out.add(living);
        }

        out.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(origin)));
        if (out.size() > MAX_TARGETS) {
            return new ArrayList<>(out.subList(0, MAX_TARGETS));
        }
        return out;
    }

    private List<TargetPlan> createPlans(Player player, List<LivingEntity> targets) {
        List<TargetPlan> plans = new ArrayList<>();
        if (targets == null || targets.isEmpty()) {
            return createFallbackPlans(player);
        }

        Vector forward = player.getLocation().getDirection().setY(0.0);
        if (forward.lengthSquared() <= 1.0E-6) {
            forward = new Vector(0.0, 0.0, 1.0);
        }
        forward.normalize();
        Vector right = new Vector(-forward.getZ(), 0.0, forward.getX()).normalize();

        int targetCount = targets.size();
        int baseSigils = TOTAL_SIGILS / targetCount;
        int extra = TOTAL_SIGILS % targetCount;

        for (int i = 0; i < targetCount; i++) {
            LivingEntity target = targets.get(i);
            int sigilCount = Math.min(MAX_SIGILS_PER_TARGET, baseSigils + (i < extra ? 1 : 0));
            if (sigilCount <= 0) {
                sigilCount = 1;
            }

            List<Sigil> sigils = new ArrayList<>();
            Location base = target.getLocation().clone();
            Location impact = targetCenter(target);
            for (int slot = 0; slot < sigilCount; slot++) {
                sigils.add(createSigil(base, impact, right, sigilCount, slot));
            }
            plans.add(new TargetPlan(target.getUniqueId(), impact, sigilCount, sigils));
        }
        return plans;
    }

    private List<TargetPlan> createFallbackPlans(Player player) {
        List<Location> impacts = fallbackImpacts(player);
        List<TargetPlan> plans = new ArrayList<>();
        Vector right = rightFromPlayer(player);

        int targetCount = impacts.size();
        int baseCount = TOTAL_SIGILS / targetCount;
        int extra = TOTAL_SIGILS % targetCount;

        for (int i = 0; i < targetCount; i++) {
            Location impact = impacts.get(i);
            int sigilCount = Math.min(MAX_SIGILS_PER_TARGET, baseCount + (i < extra ? 1 : 0));
            if (sigilCount <= 0) {
                sigilCount = 1;
            }

            Location base = impact.clone().subtract(0.0, 1.15, 0.0);
            List<Sigil> sigils = new ArrayList<>();
            for (int slot = 0; slot < sigilCount; slot++) {
                sigils.add(createSigil(base, impact, right, sigilCount, slot));
            }
            plans.add(new TargetPlan(null, impact, sigilCount, sigils));
        }
        return plans;
    }

    private List<Location> fallbackImpacts(Player player) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int count = random.nextInt(2, 7);
        Location origin = player.getLocation().clone().add(0.0, player.getHeight() * 0.55, 0.0);
        Vector right = rightFromPlayer(player);
        Vector forward = player.getLocation().getDirection().clone().setY(0.0);
        if (forward.lengthSquared() <= 1.0E-6) {
            forward = new Vector(0.0, 0.0, 1.0);
        }
        forward.normalize();
        List<Location> impacts = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            Location picked = null;
            for (int attempt = 0; attempt < 18; attempt++) {
                double distance = random.nextDouble(1.8, TARGET_RADIUS);
                double sideRange = Math.min(2.8, 0.35 + distance * 0.42);
                Location candidate = origin.clone()
                        .add(forward.clone().multiply(distance))
                        .add(right.clone().multiply(random.nextDouble(-sideRange, sideRange)))
                        .add(0.0, random.nextDouble(-0.25, 1.05), 0.0);
                boolean separated = true;
                for (Location existing : impacts) {
                    if (existing.distanceSquared(candidate) < 1.65 * 1.65) {
                        separated = false;
                        break;
                    }
                }
                if (separated) {
                    picked = candidate;
                    break;
                }
            }
            if (picked == null) {
                double distance = 1.8 + (TARGET_RADIUS - 1.8) * ((i + 0.5) / count);
                double side = (i - (count - 1) / 2.0) * 0.75;
                picked = origin.clone()
                        .add(forward.clone().multiply(distance))
                        .add(right.clone().multiply(side))
                        .add(0.0, random.nextDouble(-0.15, 0.85), 0.0);
            }
            impacts.add(picked);
        }
        return impacts;
    }

    private Sigil createSigil(Location base, Location impact, Vector right, int sigilCount, int slot) {
        Vector offset = new Vector(0.0, 0.0, 0.0);
        Vector normal = new Vector(0.0, 1.0, 0.0);
        double groundOffset = SIGIL_GROUND_OFFSET;
        if (sigilCount >= 2) {
            if (slot == 0) {
                offset = right.clone().multiply(-SIGIL_SIDE_OFFSET);
            } else if (slot == 1) {
                offset = right.clone().multiply(SIGIL_SIDE_OFFSET);
            }
            if (slot == 0 || slot == 1) {
                Vector outward = offset.clone().normalize();
                double tilt = Math.toRadians(SIGIL_SIDE_TILT_DEGREES);
                normal = new Vector(0.0, Math.cos(tilt), 0.0)
                        .subtract(outward.multiply(Math.sin(tilt)))
                        .normalize();
                groundOffset = TILTED_SIGIL_GROUND_OFFSET;
            }
        }

        Location center = base.clone()
                .add(offset)
                .add(0.0, groundOffset, 0.0);
        Vector spearDirection = impact.toVector().subtract(center.toVector());
        if (spearDirection.lengthSquared() <= 1.0E-6) {
            spearDirection = new Vector(0.0, 1.0, 0.0);
        }
        spearDirection.normalize();
        return new Sigil(center, normal, spearDirection, slot == 0 || slot == 1);
    }

    private Vector rightFromPlayer(Player player) {
        Vector forward = player.getLocation().getDirection().setY(0.0);
        if (forward.lengthSquared() <= 1.0E-6) {
            forward = new Vector(0.0, 0.0, 1.0);
        }
        forward.normalize();
        return new Vector(-forward.getZ(), 0.0, forward.getX()).normalize();
    }

    private void drawAllSigils(PendingCast cast, int tick) {
        for (TargetPlan plan : cast.plans()) {
            for (Sigil sigil : plan.sigils()) {
                drawSigil(sigil, tick);
            }
        }
    }

    private void playSigilSound(PendingCast cast, int tick) {
        if (tick != 0 && tick % 3 != 0) {
            return;
        }

        for (TargetPlan plan : cast.plans()) {
            if (plan.sigils().isEmpty()) {
                continue;
            }

            Location loc = plan.sigils().get(0).center();
            World world = loc.getWorld();
            if (world == null) {
                continue;
            }

            if (tick == 0) {
                world.playSound(loc, Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.42f, 1.85f);
                world.playSound(loc, Sound.BLOCK_CONDUIT_ACTIVATE, SoundCategory.PLAYERS, 0.35f, 1.55f);
            } else {
                world.playSound(loc, Sound.BLOCK_BEACON_AMBIENT, SoundCategory.PLAYERS, 0.18f, 1.75f);
            }
        }
    }

    private void drawSigil(Sigil sigil, int tick) {
        World world = sigil.center().getWorld();
        if (world == null) {
            return;
        }

        Vector normal = sigil.normal().clone().normalize();
        Vector u = normal.clone().crossProduct(new Vector(0.0, 1.0, 0.0));
        if (u.lengthSquared() <= 1.0E-6) {
            u = new Vector(1.0, 0.0, 0.0);
        }
        u.normalize();
        Vector v = normal.clone().crossProduct(u).normalize();

        for (int i = 0; i < SIGIL_POINTS; i++) {
            double angle = Math.PI * 2.0 * i / SIGIL_POINTS + tick * 0.22;
            Location point = sigil.center().clone()
                    .add(u.clone().multiply(Math.cos(angle) * SIGIL_RADIUS))
                    .add(v.clone().multiply(Math.sin(angle) * SIGIL_RADIUS));
            world.spawnParticle(Particle.DUST, point, 1, 0.006, 0.006, 0.006, 0.0, SIGIL_DUST, true);
            if ((i + tick) % 6 == 0) {
                world.spawnParticle(Particle.DUST, point, 1, 0.004, 0.004, 0.004, 0.0, SIGIL_CORE_DUST, true);
            }
        }
        world.spawnParticle(Particle.GLOW, sigil.center(), 1, 0.05, 0.02, 0.05, 0.0);
    }

    private void launchSpear(SkillSystemManager manager,
            Player player,
            TargetPlan plan,
            Sigil sigil,
            ItemStack spearItem,
            boolean trident) {
        Location start = sigil.center().clone();
        Vector direction = sigil.spearDirection().clone().normalize();

        ItemDisplay display = start.getWorld().spawn(start, ItemDisplay.class, item -> {
            item.setItemStack(spearItem.clone());
            item.setPersistent(false);
            item.setInvulnerable(true);
            item.setSilent(true);
            item.setGravity(false);
            item.setGlowing(true);
            item.setInterpolationDelay(0);
            item.setInterpolationDuration(1);
            item.setTeleportDuration(1);
        });

        new BukkitRunnable() {
            int tick = 0;
            Location lastLoc = start.clone();
            Location exitStart;
            Vector exitDirection;

            @Override
            public void run() {
                if (!display.isValid()) {
                    cancel();
                    return;
                }
                if (tick > FLIGHT_TICKS + LINGER_TICKS + EXIT_FLIGHT_TICKS) {
                    display.remove();
                    cancel();
                    return;
                }

                if (tick > FLIGHT_TICKS + LINGER_TICKS) {
                    if (exitStart == null) {
                        exitStart = lastLoc.clone();
                        exitDirection = direction.clone().multiply(-1.0).add(new Vector(0.0, -EXIT_FLIGHT_DOWNWARD_BIAS, 0.0));
                        if (exitDirection.lengthSquared() <= 1.0E-6) {
                            exitDirection = new Vector(0.0, -1.0, 0.0);
                        } else {
                            exitDirection.normalize();
                        }
                        display.setGlowing(false);
                        display.getWorld().playSound(exitStart, Sound.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 0.45f,
                                0.85f);
                    }

                    int exitTick = tick - (FLIGHT_TICKS + LINGER_TICKS);
                    Location loc = exitStart.clone().add(exitDirection.clone().multiply(exitTick * EXIT_FLIGHT_SPEED));
                    GhostSpearManager.applyPrisonFlightPose(display, loc, exitDirection, trident, SPEAR_SCALE);
                    World world = display.getWorld();
                    world.spawnParticle(Particle.DUST, loc, 2, 0.025, 0.025, 0.025, 0.0, SIGIL_CORE_DUST, true);
                    Location trail = loc.clone().subtract(exitDirection.clone().multiply(0.42));
                    world.spawnParticle(Particle.DUST, trail, 1, 0.018, 0.018, 0.018, 0.0, EXIT_TRAIL_DUST, true);
                    tick++;
                    return;
                }

                double progress = Math.min(1.0, tick / (double) FLIGHT_TICKS);
                Location impact = currentImpact(plan);
                Location end = impact == null
                        ? start.clone().add(direction.clone().multiply(3.0 * stopDistanceMultiplier(trident)))
                        : stopLocation(start, impact, trident);
                Location loc = start.clone().add(end.toVector().subtract(start.toVector()).multiply(smooth(progress)));
                lastLoc = loc.clone();
                GhostSpearManager.applyPrisonFlightPose(display, loc, direction, trident, SPEAR_SCALE);

                if (tick <= FLIGHT_TICKS) {
                    World world = display.getWorld();
                    world.spawnParticle(Particle.DUST, loc, 2, 0.035, 0.035, 0.035, 0.0, SIGIL_DUST, true);
                    if (tick % 2 == 0) {
                        world.spawnParticle(Particle.END_ROD, loc, 1, 0.025, 0.025, 0.025, 0.0);
                    }
                }

                if (tick == FLIGHT_TICKS) {
                    spawnImpactFx(loc);
                }
                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    private Location stopLocation(Location start, Location impact, boolean trident) {
        double multiplier = stopDistanceMultiplier(trident);
        return start.clone().add(impact.toVector().subtract(start.toVector()).multiply(multiplier));
    }

    private double stopDistanceMultiplier(boolean trident) {
        return trident ? TRIDENT_STOP_DISTANCE_MULTIPLIER : SPEAR_STOP_DISTANCE_MULTIPLIER;
    }

    private void scheduleDamage(SkillSystemManager manager,
            Player player,
            TargetPlan plan,
            int level,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot snapshot) {
        int hits = 2 + plan.sigilCount();
        for (int i = 0; i < hits; i++) {
            int hitIndex = i;
            manager.getPlugin().getServer().getScheduler().runTaskLater(manager.getPlugin(), () -> {
                LivingEntity target = currentTarget(manager, player, plan);
                if (target == null) {
                    return;
                }
                manager.applySkillDamage(player, target, damagePercent(level), castKey, id(), snapshot);
                spawnHitFx(target, hitIndex);
            }, FLIGHT_TICKS + i * HIT_INTERVAL_TICKS);
        }
    }

    private LivingEntity currentTarget(SkillSystemManager manager, Player player, TargetPlan plan) {
        if (plan.targetId() == null) {
            return null;
        }
        Entity entity = org.bukkit.Bukkit.getEntity(plan.targetId());
        if (!(entity instanceof LivingEntity target)
                || !target.isValid()
                || target.isDead()
                || target.getHealth() <= 0.0
                || target.getWorld() != player.getWorld()
                || !manager.isValidSkillTarget(player, target)) {
            return null;
        }
        if (targetCenter(target).distanceSquared(plan.impact()) > FROZEN_HIT_RADIUS * FROZEN_HIT_RADIUS) {
            return null;
        }
        return target;
    }

    private Location currentImpact(TargetPlan plan) {
        return plan.impact().clone();
    }

    private void spawnImpactFx(Location loc) {
        World world = loc.getWorld();
        if (world == null) {
            return;
        }
        world.spawnParticle(Particle.DUST, loc, 8, 0.22, 0.18, 0.22, 0.0, IMPACT_DUST, true);
        world.spawnParticle(Particle.CRIT, loc, 6, 0.18, 0.12, 0.18, 0.02);
        world.playSound(loc, Sound.ITEM_TRIDENT_HIT, SoundCategory.PLAYERS, 0.55f, 1.1f);
    }

    private void spawnHitFx(LivingEntity target, int hitIndex) {
        Location loc = targetCenter(target);
        World world = loc.getWorld();
        if (world == null) {
            return;
        }
        world.spawnParticle(Particle.DUST, loc, 5, 0.20, 0.15, 0.20, 0.0, IMPACT_DUST, true);
        if (hitIndex % 2 == 0) {
            world.spawnParticle(Particle.GLOW, loc, 1, 0.12, 0.10, 0.12, 0.0);
        }
        world.playSound(loc, Sound.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.PLAYERS, 0.55f, 1.05f + hitIndex * 0.05f);
    }

    private ItemStack displaySpearItem(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (!isSpearLikeItem(item)) {
            return new ItemStack(Material.TRIDENT);
        }
        ItemStack copy = item.clone();
        copy.setAmount(1);
        return copy;
    }

    private boolean isSpearLikeItem(ItemStack item) {
        return item != null && !item.getType().isAir() && WeaponType.fromItem(item) == WeaponType.SPEAR;
    }

    private Location targetCenter(LivingEntity target) {
        return target.getLocation().clone().add(0.0, target.getHeight() * 0.55, 0.0);
    }

    private static String formatRange(double value) {
        if (Math.abs(value - Math.rint(value)) < 1.0E-9) {
            return Integer.toString((int) Math.rint(value));
        }
        return String.format(java.util.Locale.US, "%.1f", value)
                .replaceAll("0+$", "")
                .replaceAll("\\.$", "");
    }

    private double smooth(double t) {
        double v = Math.max(0.0, Math.min(1.0, t));
        return v * v * (3.0 - 2.0 * v);
    }

    private record Sigil(Location center, Vector normal, Vector spearDirection, boolean side) {
    }

    private record TargetPlan(UUID targetId, Location impact, int sigilCount, List<Sigil> sigils) {
    }

    private static final class PendingCast {
        private final ItemStack spearItem;
        private final List<TargetPlan> plans;
        private volatile boolean cancelled;

        private PendingCast(ItemStack spearItem, List<TargetPlan> plans) {
            this.spearItem = spearItem;
            this.plans = plans;
        }

        private ItemStack spearItem() {
            return spearItem;
        }

        private List<TargetPlan> plans() {
            return plans;
        }
    }
}
