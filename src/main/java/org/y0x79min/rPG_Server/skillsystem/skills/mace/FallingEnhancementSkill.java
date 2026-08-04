package org.y0x79min.rPG_Server.skillsystem.skills.mace;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager.SkillDamageSnapshot;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public final class FallingEnhancementSkill implements ActiveSkill {

    public static final String ID = "normal.mace.second.falling_enhancement";
    private static final int REQUIRED_PLAYER_LEVEL = 50;
    private static final int REQUIRED_THUNDER_MACE_LEVEL = 5;
    private static final double DAMAGE_BASE_PERCENT = 200.0;
    private static final double DAMAGE_PER_LEVEL = 5.0;
    private static final double DAMAGE_RADIUS = 4.5;
    private static final int DAMAGE_HITS = 3;
    private static final int DAMAGE_INTERVAL_TICKS = 2;
    private static final int MAX_TARGETS = 6;
    private static final double BONUS_DAMAGE_SHARE = 1.0 / 3.0;
    private static final double RISING_THUNDER_INNER_RADIUS = 3.0;
    private static final double RISING_THUNDER_START_RADIUS = 1.5;
    private static final float GROUND_CRACK_PROGRESS = 0.99f;
    private static final long GROUND_CRACK_RESTORE_TICKS = 30L;
    private static final AtomicInteger BLOCK_DAMAGE_SOURCE_ID = new AtomicInteger(30_000_000);

    private static final Particle.DustOptions GOLD_DUST = new Particle.DustOptions(Color.fromRGB(255, 210, 70), 1.35f);
    private static final Particle.DustOptions WHITE_DUST = new Particle.DustOptions(Color.fromRGB(245, 245, 255),
            1.15f);
    private static final Particle.DustOptions BLUE_DUST = new Particle.DustOptions(Color.fromRGB(90, 190, 255), 1.10f);
    private static final Particle.DustOptions DARK_DUST = new Particle.DustOptions(Color.fromRGB(45, 45, 55), 1.45f);

    private final Map<UUID, Long> cooldownUntil = new ConcurrentHashMap<>();

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "낙하 강화";
    }

    @Override
    public String description(int level) {
        int safeLevel = Math.max(1, level);
        int next = safeLevel + 1;
        return "§7활성화하면 철퇴의 낙하 보너스 공격 지점에 폭발을 일으킵니다."
                + "\n§7반경 §f§l" + (int) DAMAGE_RADIUS + "블럭§7의 적 최대 §f§l" + MAX_TARGETS
                + "마리§7를 공격합니다."
                + "\n§7피해량: §f§l" + (int) damagePercent(safeLevel)
                + "%§7, 총 §f§l" + DAMAGE_HITS + "회"
                + "\n§e발동 쿨타임: §f§l"
                + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(safeLevel)) + "초"
                + "\n\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) damagePercent(next)
                + "%§7, 총 §f§l" + DAMAGE_HITS + "회"
                + "\n§7발동 쿨타임: §f§l"
                + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.MACE;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.SECOND;
    }

    @Override
    public boolean toggleSkill() {
        return true;
    }

    @Override
    public Map<String, Integer> requiredNormalSkillLevels() {
        return Map.of(ThunderMaceSkill.ID, REQUIRED_THUNDER_MACE_LEVEL);
    }

    @Override
    public int requiredPlayerLevel() {
        return REQUIRED_PLAYER_LEVEL;
    }

    @Override
    public double cooldownSeconds(int level) {
        int safeLevel = Math.min(10, Math.max(1, level));
        return 10.0 - (safeLevel - 1) * (3.0 / 9.0);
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
        return DAMAGE_BASE_PERCENT + Math.max(0, level - 1) * DAMAGE_PER_LEVEL;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    public void tryTrigger(SkillSystemManager manager, Player player, LivingEntity primaryTarget,
            double maceBonusPercent) {
        if (manager == null || player == null || primaryTarget == null || maceBonusPercent <= 0.0)
            return;
        if (!player.isOnline() || player.isDead()
                || player.getInventory().getItemInMainHand().getType() != Material.MACE)
            return;

        PlayerState state = manager.getPlugin().getPlayerStateManager().getState(player.getUniqueId());
        if (state == null || !state.isSecondJobCompleted() || !state.isNormalSkillEnabled(ID))
            return;
        if (state.getLevel() < REQUIRED_PLAYER_LEVEL
                || state.getNormalSkillLevels().getOrDefault(ThunderMaceSkill.ID, 1) < REQUIRED_THUNDER_MACE_LEVEL)
            return;

        long now = System.currentTimeMillis();
        if (cooldownUntil.getOrDefault(player.getUniqueId(), 0L) > now)
            return;
        int level = Math.max(1, state.getNormalSkillLevels().getOrDefault(ID, 1));
        cooldownUntil.put(player.getUniqueId(), now
                + Math.round(manager.effectiveSkillCooldownSeconds(player, state, this, level) * 1000.0));
        Location center = impactCenter(primaryTarget.getLocation());
        String castKey = manager.nextCastKey(player);
        SkillDamageSnapshot snapshot = manager.createSkillDamageSnapshot(player);
        double inheritedBonusPercent = Math.max(0.0, maceBonusPercent) * BONUS_DAMAGE_SHARE;
        double hitPercent = damagePercent(level) * (1.0 + inheritedBonusPercent / 100.0);
        List<UUID> targetIds = selectTargets(manager, player, primaryTarget, center);

        playImpactEffects(manager, center, level);
        for (int hit = 0; hit < DAMAGE_HITS; hit++) {
            int hitIndex = hit;
            Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> {
                if (!player.isOnline() || player.isDead())
                    return;
                for (UUID targetId : targetIds) {
                    Entity raw = Bukkit.getEntity(targetId);
                    if (!(raw instanceof LivingEntity target) || !target.isValid() || target.isDead()
                            || target.getHealth() <= 0.0)
                        continue;
                    manager.applySkillDamage(player, target, hitPercent, castKey, ID, snapshot);
                }
                spawnHitPulse(center, hitIndex);
            }, (long) hit * DAMAGE_INTERVAL_TICKS);
        }
    }

    private List<UUID> selectTargets(SkillSystemManager manager, Player player, LivingEntity primary,
            Location center) {
        List<LivingEntity> candidates = new ArrayList<>(manager.findSkillTargets(player, center, DAMAGE_RADIUS));
        candidates.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(center)));

        Set<UUID> selected = new LinkedHashSet<>();
        if (manager.isValidSkillTarget(player, primary)
                && primary.getLocation().distanceSquared(center) <= DAMAGE_RADIUS * DAMAGE_RADIUS) {
            selected.add(primary.getUniqueId());
        }
        for (LivingEntity target : candidates) {
            if (selected.size() >= MAX_TARGETS)
                break;
            if (target == null || !target.isValid() || target.isDead())
                continue;
            selected.add(target.getUniqueId());
        }
        return List.copyOf(selected);
    }

    private void playImpactEffects(SkillSystemManager manager, Location center, int level) {
        World world = center.getWorld();
        if (world == null)
            return;

        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 1.25f, 0.55f);
        world.playSound(center, Sound.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 1.25f, 0.45f);
        world.playSound(center, Sound.ENTITY_IRON_GOLEM_ATTACK, SoundCategory.PLAYERS, 0.9f, 0.65f);
        world.playSound(center, Sound.ITEM_TRIDENT_THUNDER, SoundCategory.PLAYERS, 0.75f, 1.35f);
        world.playSound(center, Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE, SoundCategory.PLAYERS, 0.65f, 0.75f);

        Location core = center.clone().add(0.0, 0.45, 0.0);
        world.spawnParticle(Particle.EXPLOSION, core, 2, 0.85, 0.25, 0.85, 0.03);
        world.spawnParticle(Particle.FLASH, core.clone().add(0.0, 0.15, 0.0), 1,
                0.0, 0.0, 0.0, 0.0, Color.fromRGB(245, 235, 210), true);
        world.spawnParticle(Particle.DUST, core, 14, 1.15, 0.35, 1.15, 0.0, GOLD_DUST, true);
        world.spawnParticle(Particle.DUST, core, 9, 1.05, 0.35, 1.05, 0.0, WHITE_DUST, true);

        BlockData groundData = impactBlockData(center);
        int pillarCount = Math.min(560, 340 + Math.max(0, level - 1) * 8);
        world.spawnParticle(Particle.DUST_PILLAR, center.clone().add(0.0, 0.8, 0.0), pillarCount,
                2.75, 1.45, 2.75, 0.22, groundData);
        world.spawnParticle(Particle.BLOCK, center.clone().add(0.0, 0.35, 0.0), 210,
                2.45, 0.55, 2.45, 0.24, groundData);
        world.spawnParticle(Particle.CLOUD, center.clone().add(0.0, 0.25, 0.0), 44,
                2.55, 0.24, 2.55, 0.20);
        world.spawnParticle(Particle.SMOKE, center.clone().add(0.0, 0.45, 0.0), 25,
                2.15, 0.45, 2.15, 0.10);

        spawnShockLines(world, center);
        spawnGroundRisingThunderLines(world, center);
        Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> spawnGroundRisingThunderLines(world, center),
                5L);
        Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> spawnGroundRisingThunderLines(world, center),
                10L);
        spawnOuterPillars(world, center, groundData);

        showCrackedGroundBlocks(manager, center);
        startGroundWave(manager, center, groundData);
    }

    private void spawnShockLines(World world, Location center) {
        for (int line = 0; line < 12; line++) {
            double angle = Math.PI * 2.0 * line / 12.0;
            double dx = Math.cos(angle);
            double dz = Math.sin(angle);

            for (int step = 1; step <= 18; step++) {
                double dist = step * (DAMAGE_RADIUS / 18.0);
                Location p = center.clone().add(dx * dist, 0.18 + step * 0.012, dz * dist);

                if (dist >= RISING_THUNDER_INNER_RADIUS && step % 2 == 0) {
                    world.spawnParticle(Particle.ELECTRIC_SPARK, p, 2, 0.03, 0.03, 0.03, 0.03);
                }
                if (step % 3 == 0) {
                    world.spawnParticle(Particle.DUST, p, 1, step % 2 == 0 ? GOLD_DUST : BLUE_DUST);
                }
                if (step % 10 == 0) {
                    world.spawnParticle(Particle.CRIT, p, 1, 0.025, 0.025, 0.025, 0.01);
                }
            }
        }
    }

    private void spawnGroundRisingThunderLines(World world, Location center) {
        spawnGroundRisingThunderLines(world, center, 0.0, 10, 1.0, 0);
    }

    private void spawnGroundRisingThunderLines(World world, Location center, double angleOffset, int lines,
            double spreadScale, int seedOffset) {
        for (int line = 0; line < lines; line++) {
            double baseAngle = Math.PI * 2.0 * line / lines + angleOffset;
            double startRadius = RISING_THUNDER_START_RADIUS + (line % 4) * 0.04;
            double spread = (4.55 + (line % 3) * 0.38) * spreadScale;
            double height = (3.80 + (line % 5) * 0.48) * Math.min(1.18, spreadScale);
            double bendDirection = line % 2 == 0 ? 1.0 : -1.0;
            double firstBend = bendDirection * (0.10 + (line % 3) * 0.018);
            double secondBend = -firstBend * 0.70;

            Location start = thunderPoint(center, baseAngle, startRadius, 0.05);
            Location first = thunderPoint(center, baseAngle + firstBend, startRadius + spread * (5.0 / 12.0),
                    0.05 + height * (5.0 / 12.0));
            Location second = thunderPoint(center, baseAngle + secondBend, startRadius + spread * (8.0 / 12.0),
                    0.05 + height * (8.0 / 12.0));
            Location end = thunderPoint(center, baseAngle, startRadius + spread, 0.05 + height);

            drawGroundRisingThunderLine(world, start, first, seedOffset + line + 1);
            drawGroundRisingThunderLine(world, first, second, seedOffset + line + 2);
            drawGroundRisingThunderLine(world, second, end, seedOffset + line + 3);
        }
    }

    private Location thunderPoint(Location center, double angle, double radius, double yOffset) {
        return center.clone().add(Math.cos(angle) * radius, yOffset, Math.sin(angle) * radius);
    }

    private void drawGroundRisingThunderLine(World world, Location from, Location to, int seed) {
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (length <= 0.0001)
            return;

        Vector direction = delta.clone().normalize();
        Vector side = new Vector(-direction.getZ(), 0.0, direction.getX());
        if (side.lengthSquared() <= 0.0001) {
            side = new Vector(1.0, 0.0, 0.0);
        } else {
            side.normalize();
        }

        int steps = Math.max(4, (int) Math.ceil(length / 0.18));
        for (int step = 0; step <= steps; step++) {
            double progress = step / (double) steps;
            Location point = from.clone().add(delta.clone().multiply(progress));
            if (step > 0 && step < steps) {
                double jag = Math.sin((step + seed) * 1.55) * 0.018;
                point.add(side.clone().multiply(jag));
                point.add(0.0, Math.sin((step * 1.2) + seed) * 0.018, 0.0);
            }

            world.spawnParticle(Particle.DUST, point, 1, 0.012, 0.012, 0.012, 0.0,
                    seed % 3 == 0 ? WHITE_DUST : GOLD_DUST, true);
            if (step % 2 == 0) {
                world.spawnParticle(Particle.ELECTRIC_SPARK, point, 0,
                        direction.getX() * 0.24,
                        Math.max(0.10, direction.getY() * 0.24),
                        direction.getZ() * 0.24,
                        0.85);
            }
        }
    }

    private void spawnOuterPillars(World world, Location center, BlockData groundData) {
        for (int i = 0; i < 14; i++) {
            double angle = Math.PI * 2.0 * i / 14.0;
            double radius = RISING_THUNDER_INNER_RADIUS + 0.2 + (i % 3) * 0.34;
            Location pillar = center.clone().add(Math.cos(angle) * radius, 0.45, Math.sin(angle) * radius);

            world.spawnParticle(Particle.DUST_PILLAR, pillar, 42, 0.36, 0.85, 0.36, 0.16, groundData);
            world.spawnParticle(Particle.ELECTRIC_SPARK, pillar.clone().add(0.0, 0.45, 0.0), 8,
                    0.22, 0.35, 0.22, 0.08);
            world.spawnParticle(Particle.DUST, pillar.clone().add(0.0, 0.35, 0.0), 1,
                    0.18, 0.24, 0.18, 0.0, DARK_DUST, true);
        }
    }

    private void spawnHitPulse(Location center, int hitIndex) {
        World world = center.getWorld();
        if (world == null)
            return;

        double radius = 1.45 + hitIndex * 1.05;
        int points = 20 + hitIndex * 4;

        world.playSound(center, Sound.BLOCK_AMETHYST_BLOCK_RESONATE, SoundCategory.PLAYERS, 0.35f,
                1.45f + hitIndex * 0.12f);

        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / points;
            Location point = center.clone().add(Math.cos(angle) * radius, 0.14,
                    Math.sin(angle) * radius);

            world.spawnParticle(Particle.CRIT, point, 1, 0.025, 0.025, 0.025, 0.0);

            if (i % 2 == 0) {
                world.spawnParticle(Particle.ELECTRIC_SPARK, point.clone().add(0.0, 0.08, 0.0), 1,
                        0.02, 0.02, 0.02, 0.025);
            }
            if (i % 3 == 0) {
                world.spawnParticle(Particle.DUST, point, 1, hitIndex % 2 == 0 ? GOLD_DUST : BLUE_DUST);
            }
            if (i % 4 == 0) {
                world.spawnParticle(Particle.CLOUD, point, 1, 0.03, 0.02, 0.03, 0.015);
            }
        }

        world.spawnParticle(Particle.SWEEP_ATTACK, center.clone().add(0.0, 0.25 + hitIndex * 0.08, 0.0),
                1, radius * 0.28, 0.08, radius * 0.28, 0.02);
    }

    private void showCrackedGroundBlocks(SkillSystemManager manager, Location center) {
        World world = center.getWorld();
        if (world == null)
            return;

        List<CrackedBlock> cracked = new ArrayList<>();
        int radius = (int) Math.ceil(DAMAGE_RADIUS);
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (x * x + z * z > DAMAGE_RADIUS * DAMAGE_RADIUS)
                    continue;
                Block ground = findSurfaceGroundBlock(center.clone().add(x, 0.0, z));
                if (ground == null || !ground.getType().isSolid())
                    continue;
                cracked.add(new CrackedBlock(ground, BLOCK_DAMAGE_SOURCE_ID.incrementAndGet()));
            }
        }

        for (Player viewer : world.getPlayers()) {
            if (viewer.getLocation().distanceSquared(center) > 64.0 * 64.0)
                continue;
            for (CrackedBlock state : cracked)
                viewer.sendBlockDamage(state.block().getLocation(), GROUND_CRACK_PROGRESS, state.sourceId());
        }

        Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> {
            for (Player viewer : world.getPlayers()) {
                if (viewer.getLocation().distanceSquared(center) > 64.0 * 64.0)
                    continue;
                for (CrackedBlock state : cracked)
                    viewer.sendBlockDamage(state.block().getLocation(), 0.0f, state.sourceId());
            }
        }, GROUND_CRACK_RESTORE_TICKS);
    }

    private void startGroundWave(SkillSystemManager manager, Location center, BlockData groundData) {
        new org.bukkit.scheduler.BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                if (tick >= 9) {
                    cancel();
                    return;
                }
                World world = center.getWorld();
                if (world == null) {
                    cancel();
                    return;
                }

                double radius = DAMAGE_RADIUS * (tick + 1) / 9.0;
                int points = Math.max(28, (int) Math.ceil(radius * 28.0));

                for (int i = 0; i < points; i++) {
                    double angle = Math.PI * 2.0 * i / points;
                    Location point = center.clone().add(Math.cos(angle) * radius, 0.08,
                            Math.sin(angle) * radius);

                    world.spawnParticle(Particle.BLOCK, point, 1, 0.03, 0.02, 0.03, 0.04, groundData);

                    if (i % 3 == 0) {
                        world.spawnParticle(Particle.ELECTRIC_SPARK, point.clone().add(0.0, 0.08, 0.0), 1,
                                0.02, 0.02, 0.02, 0.025);
                    }
                    if (i % 17 == 0) {
                        world.spawnParticle(Particle.DUST, point.clone().add(0.0, 0.05, 0.0), 1,
                                tick % 2 == 0 ? GOLD_DUST : WHITE_DUST);
                    }
                }

                if (tick % 2 == 0) {
                    world.spawnParticle(Particle.CLOUD, center.clone().add(0.0, 0.14, 0.0), 5,
                            radius * 0.25, 0.05, radius * 0.25, 0.035);
                }

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    private Location impactCenter(Location source) {
        Location center = source.clone();
        Block ground = findSurfaceGroundBlock(center);
        if (ground != null)
            center.setY(ground.getY() + 1.0);
        return center;
    }

    private Block findSurfaceGroundBlock(Location base) {
        World world = base.getWorld();
        if (world == null)
            return null;
        for (int dy = 2; dy >= -6; dy--) {
            Block block = world.getBlockAt(base.getBlockX(), base.getBlockY() + dy, base.getBlockZ());
            if (!block.getType().isAir() && block.getType().isSolid())
                return block;
        }
        return null;
    }

    private BlockData impactBlockData(Location center) {
        Block ground = findSurfaceGroundBlock(center);
        return ground == null ? Material.STONE.createBlockData() : ground.getBlockData();
    }

    private record CrackedBlock(Block block, int sourceId) {
    }
}
