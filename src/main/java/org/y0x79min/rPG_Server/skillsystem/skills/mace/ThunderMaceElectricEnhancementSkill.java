package org.y0x79min.rPG_Server.skillsystem.skills.mace;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

/**
 * 썬더 메이스 종료 뒤 남는 전기 철퇴의 연출과 공격을 전담한다.
 */
public final class ThunderMaceElectricEnhancementSkill implements ActiveSkill {

    public static final String ID = "normal.mace.third.thunder_mace_electric_enhancement";
    public static final int REQUIRED_PLAYER_LEVEL = 70;
    public static final int REQUIRED_MACE_ELECTRIC_LEVEL = 10;

    private static final int DAMAGE_PULSES = 5;
    private static final long FIRST_PULSE_DELAY_TICKS = 20L;
    private static final long PULSE_INTERVAL_TICKS = 20L;
    private static final long REMOVE_DELAY_AFTER_LAST_PULSE_TICKS = 10L;
    private static final double EFFECT_RADIUS = 8.0;

    private static final Particle.DustOptions ELECTRIC_DUST =
            new Particle.DustOptions(Color.fromRGB(255, 220, 45), 1.05f);
    private static final Particle.DustOptions ELECTRIC_CORE_DUST =
            new Particle.DustOptions(Color.fromRGB(255, 250, 135), 1.25f);

    private final Set<ThunderMaceSkill.ThrownMaceDisplay> activeMaces = new HashSet<>();
    private final Set<BukkitTask> activeTasks = new HashSet<>();

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "썬더 메이스: 전기 강화";
    }

    @Override
    public String description(int level) {
        int safeLevel = Math.max(1, level);
        int nextLevel = safeLevel + 1;
        return "§7활성화하면 썬더 메이스의 철퇴가 폭발 후 남아 1초 뒤부터 1초마다 전기를 방출합니다."
                + "\n§7반경 §f§l" + format(EFFECT_RADIUS) + "칸§7의 적 최대 §f§l"
                + ThunderMaceSkill.MAX_TARGETS
                + "마리§7를 공격하고 철퇴 쪽으로 끌어당깁니다."
                + "\n§7피해량: §f§l" + format(damagePercent(safeLevel))
                + "%§7, 총 §f§l" + DAMAGE_PULSES + "회"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + format(damagePercent(nextLevel)) + "%";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.MACE;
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
        return Map.of(MaceElectricSkill.ID, REQUIRED_MACE_ELECTRIC_LEVEL);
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
        return 160.0 + Math.max(0, level - 1) * 4.0;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    public boolean isEnabled(PlayerState state) {
        return state != null
                && state.isThirdJobCompleted()
                && state.getLevel() >= REQUIRED_PLAYER_LEVEL
                && state.getNormalSkillLevels().getOrDefault(MaceElectricSkill.ID, 1)
                        >= REQUIRED_MACE_ELECTRIC_LEVEL
                && state.isNormalSkillEnabled(ID);
    }

    boolean retainAtRemovalTime(SkillSystemManager manager,
            Player player,
            ThunderMaceSkill.ThrownMaceDisplay mace,
            Location impact,
            String thunderMaceCastKey) {
        if (manager == null || player == null || mace == null || impact == null || impact.getWorld() == null
                || !player.isOnline() || player.isDead() || !mace.isValid()) {
            return false;
        }

        PlayerState state = manager.getPlugin().getPlayerStateManager().getState(player.getUniqueId());
        if (!isEnabled(state)) {
            return false;
        }

        int level = Math.max(1, state.getNormalSkillLevels().getOrDefault(ID, 1));
        Location center = impact.clone();
        String castKey = (thunderMaceCastKey == null || thunderMaceCastKey.isBlank()
                ? manager.nextCastKey(player)
                : thunderMaceCastKey) + ".thunder_electric";

        mace.setElectricGlow();
        activeMaces.add(mace);
        spawnChargeFx(center);

        BukkitRunnable pulseTask = new BukkitRunnable() {
            private int pulseIndex;
            private boolean finished;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || !mace.isValid()
                        || center.getWorld() == null || !player.getWorld().equals(center.getWorld())) {
                    finish(false);
                    return;
                }

                pulse(manager, player, center, level, castKey, pulseIndex);
                pulseIndex++;
                if (pulseIndex >= DAMAGE_PULSES) {
                    finish(true);
                }
            }

            private void finish(boolean delayMaceRemoval) {
                if (finished) {
                    return;
                }
                finished = true;
                cancel();
                activeTasks.removeIf(BukkitTask::isCancelled);

                if (!delayMaceRemoval) {
                    activeMaces.remove(mace);
                    mace.remove();
                    return;
                }

                BukkitTask removalTask = Bukkit.getScheduler().runTaskLater(
                        manager.getPlugin(),
                        () -> {
                            activeMaces.remove(mace);
                            mace.remove();
                            activeTasks.removeIf(BukkitTask::isCancelled);
                        },
                        REMOVE_DELAY_AFTER_LAST_PULSE_TICKS);
                activeTasks.add(removalTask);
            }
        };

        BukkitTask task = pulseTask.runTaskTimer(
                manager.getPlugin(),
                FIRST_PULSE_DELAY_TICKS,
                PULSE_INTERVAL_TICKS);
        activeTasks.add(task);
        return true;
    }

    private void pulse(SkillSystemManager manager,
            Player player,
            Location center,
            int level,
            String castKey,
            int pulseIndex) {
        World world = center.getWorld();
        if (world == null) {
            return;
        }

        Location core = center.clone().add(0.0, 0.24, 0.0);
        world.spawnParticle(Particle.ELECTRIC_SPARK, core, 10, 0.22, 0.16, 0.22, 0.055);
        world.spawnParticle(Particle.DUST, core, 12, 0.18, 0.12, 0.18, 0.0, ELECTRIC_CORE_DUST, true);
        playElectricSound(world, center, pulseIndex);

        List<LivingEntity> targets =
                new ArrayList<>(manager.findSkillTargets(player, center, EFFECT_RADIUS));
        targets.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(center)));
        if (targets.size() > ThunderMaceSkill.MAX_TARGETS) {
            targets = new ArrayList<>(targets.subList(0, ThunderMaceSkill.MAX_TARGETS));
        }

        if (targets.isEmpty()) {
            spawnRandomDustArcs(world, core, pulseIndex);
            return;
        }

        int index = 0;
        for (LivingEntity target : targets) {
            if (target == null || !target.isValid() || target.isDead()) {
                continue;
            }

            Location body = target.getLocation().add(0.0, Math.max(0.55, target.getHeight() * 0.55), 0.0);
            drawTargetElectricLine(world, core, body, pulseIndex * 11 + index);
            spawnTargetElectricFx(target);
            manager.applySkillDamage(player, target, damagePercent(level), castKey, ID);
            pullTowardMace(target, center);
            index++;
        }
    }

    private void playElectricSound(World world, Location center, int pulseIndex) {
        world.playSound(center, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.PLAYERS,
                0.50f, 1.65f + pulseIndex * 0.06f);
        world.playSound(center, Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS,
                0.38f, 1.90f);
    }

    private void drawTargetElectricLine(World world, Location from, Location to, int seed) {
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (length <= 0.0001) {
            return;
        }

        Vector flat = delta.clone().setY(0.0);
        Vector side = flat.lengthSquared() <= 0.0001
                ? new Vector(1.0, 0.0, 0.0)
                : new Vector(-flat.getZ(), 0.0, flat.getX()).normalize();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int bends = 1 + random.nextInt(2);
        List<Location> points = new ArrayList<>(bends + 2);
        points.add(from.clone());

        for (int bendIndex = 1; bendIndex <= bends; bendIndex++) {
            double progress = bendIndex / (double) (bends + 1);
            double sideOffset = (random.nextBoolean() ? 1.0 : -1.0)
                    * Math.min(0.75, 0.20 + length * random.nextDouble(0.06, 0.12));
            Location bend = from.clone()
                    .add(delta.clone().multiply(progress))
                    .add(side.clone().multiply(sideOffset))
                    .add(0.0, random.nextDouble(-0.20, 0.32), 0.0);
            points.add(bend);
        }
        points.add(to.clone());

        for (int i = 0; i < points.size() - 1; i++) {
            drawElectricSegment(world, points.get(i), points.get(i + 1), seed + i);
        }
    }

    private void spawnRandomDustArcs(World world, Location core, int pulseIndex) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int arcs = 6;
        for (int arc = 0; arc < arcs; arc++) {
            double angle = random.nextDouble(Math.PI * 2.0);
            double length = EFFECT_RADIUS * random.nextDouble(0.42, 0.88);
            Location end = core.clone().add(
                    Math.cos(angle) * length,
                    random.nextDouble(0.35, 2.20),
                    Math.sin(angle) * length);
            drawTargetElectricLine(world, core, end, pulseIndex * 17 + arc);
        }
    }

    private void drawElectricSegment(World world, Location from, Location to, int seed) {
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (length <= 0.0001) {
            return;
        }

        Vector direction = delta.clone().normalize();
        int steps = Math.max(2, (int) Math.ceil(length / 0.24));
        for (int step = 0; step <= steps; step++) {
            Location point = from.clone().add(delta.clone().multiply(step / (double) steps));
            world.spawnParticle(Particle.DUST, point, 1, 0.012, 0.012, 0.012, 0.0,
                    seed % 3 == 0 ? ELECTRIC_CORE_DUST : ELECTRIC_DUST, true);
            if (step % 3 == 0) {
                world.spawnParticle(Particle.ELECTRIC_SPARK, point, 0,
                        direction.getX() * 0.16,
                        direction.getY() * 0.16,
                        direction.getZ() * 0.16,
                        0.65);
            }
        }
    }

    private void spawnTargetElectricFx(LivingEntity target) {
        Location body = target.getLocation().add(0.0, Math.max(0.55, target.getHeight() * 0.55), 0.0);
        target.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, body, 4,
                0.15, 0.22, 0.15, 0.035);
        target.getWorld().spawnParticle(Particle.DUST, body, 3,
                0.10, 0.16, 0.10, 0.0, ELECTRIC_CORE_DUST, true);
    }

    private void pullTowardMace(LivingEntity target, Location center) {
        Vector pull = center.toVector().subtract(target.getLocation().toVector()).setY(0.0);
        double distance = pull.length();
        if (distance <= 0.05) {
            return;
        }

        double strength = Math.min(0.95, Math.max(0.18, distance * 0.22));
        Vector velocity = pull.normalize().multiply(strength);
        velocity.setY(0.08);
        target.setVelocity(target.getVelocity().multiply(0.55).add(velocity));
    }

    private void spawnChargeFx(Location center) {
        World world = center.getWorld();
        if (world == null) {
            return;
        }
        Location core = center.clone().add(0.0, 0.24, 0.0);
        world.spawnParticle(Particle.DUST, core, 14, 0.18, 0.14, 0.18, 0.0, ELECTRIC_CORE_DUST, true);
        world.spawnParticle(Particle.ELECTRIC_SPARK, core, 6, 0.16, 0.12, 0.16, 0.035);
        world.playSound(center, Sound.BLOCK_RESPAWN_ANCHOR_CHARGE, SoundCategory.PLAYERS, 0.42f, 1.75f);
    }

    public void shutdown() {
        for (BukkitTask task : new ArrayList<>(activeTasks)) {
            task.cancel();
        }
        activeTasks.clear();
        for (ThunderMaceSkill.ThrownMaceDisplay mace : new ArrayList<>(activeMaces)) {
            mace.remove();
        }
        activeMaces.clear();
    }

    private static String format(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001) {
            return String.format(Locale.US, "%.0f", value);
        }
        return String.format(Locale.US, "%.1f", value);
    }
}
