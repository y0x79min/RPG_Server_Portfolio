package org.y0x79min.rPG_Server.skillsystem.skills.sword;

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
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public class WhirlingBladeSkill implements ActiveSkill {
    private static final String ID = "normal.sword.second.whirling_blade";
    private static final int[] SWEEP_COUNTS = { 3, 5, 10, 5, 3 };
    private static final double[] DARK_PARTICLE_SCALES = { 0.25, 0.25, 0.50, 0.50, 0.75 };
    private static final double BOX_HALF = 2.5;
    private static final double BOX_FORWARD = 2.5;
    private static final int MAX_TARGETS = 5;
    private static final Particle.DustOptions EDGE_DUST = new Particle.DustOptions(Color.fromRGB(10, 6, 20), 1.35f);
    private static final Particle.DustOptions CORE_DUST = new Particle.DustOptions(Color.fromRGB(70, 38, 125), 1.0f);
    private static final Particle.DustOptions INNER_DUST = new Particle.DustOptions(Color.fromRGB(125, 75, 190), 0.72f);

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "휘몰아치는 칼날";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        return "§7충전된 검 일반공격으로 전방에 휘몰아치는 검기를 일으킵니다."
                + "\n§7가까운 적부터 최대 §f§l" + MAX_TARGETS + "마리§7를 공격합니다."
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(level))
                + "%§7, 총 §f§l3회"
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(level)) + "초"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next))
                + "%§7, 총 §f§l3회"
                + "\n§7쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초";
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
    public boolean toggleSkill() {
        return true;
    }

    @Override
    public Map<String, Integer> requiredNormalSkillLevels() {
        return Map.of("normal.triple_slash", 10);
    }

    @Override
    public int requiredPlayerLevel() {
        return 30;
    }

    @Override
    public double cooldownSeconds(int level) {
        double value = 6.0 - (Math.max(1, level) - 1) * (3.0 / 9.0);
        return Math.max(3.0, value);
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
    public double damagePercent(int level) {
        return 100.0 + Math.max(0, level - 1) * 5.0;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (manager == null || player == null || !player.isOnline() || player.isDead())
            return false;

        String castKey = manager.nextCastKey(player);
        World world = player.getWorld();
        Location center = boxCenter(player);
        world.playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 1.0f, 0.62f);
        world.playSound(player.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, SoundCategory.PLAYERS, 0.75f, 1.18f);
        world.playSound(center, Sound.ENTITY_ILLUSIONER_CAST_SPELL, SoundCategory.PLAYERS, 0.45f, 1.55f);
        world.playSound(center, Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 0.45f, 1.85f);
        spawnOpeningPulse(center);

        for (int i = 0; i < SWEEP_COUNTS.length; i++) {
            int index = i;
            Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> {
                if (!player.isOnline() || player.isDead())
                    return;
                spawnSweepBurst(player, SWEEP_COUNTS[index], darkParticleScale(index));
            }, index * 2L);
        }

        scheduleDamage(manager, player, level, castKey, 0L);
        scheduleDamage(manager, player, level, castKey, 5L);
        scheduleDamage(manager, player, level, castKey, 10L);
        return true;
    }

    private void scheduleDamage(SkillSystemManager manager, Player player, int level, String castKey, long delay) {
        Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> {
            if (!player.isOnline() || player.isDead())
                return;
            int hitCount = 0;
            for (LivingEntity target : findBoxTargets(manager, player)) {
                manager.applySkillDamage(player, target, damagePercent(level), castKey, id());
                hitCount++;
            }
            if (hitCount > 0) {
                playHitPulse(player, hitCount);
            }
        }, delay);
    }

    private Set<LivingEntity> findBoxTargets(SkillSystemManager manager, Player player) {
        Set<LivingEntity> targets = new LinkedHashSet<>();
        Location center = boxCenter(player);
        if (center.getWorld() == null)
            return targets;

        for (Entity entity : center.getWorld().getNearbyEntities(center, BOX_HALF, BOX_HALF, BOX_HALF)) {
            if (!(entity instanceof LivingEntity living))
                continue;
            if (!manager.isValidSkillTarget(player, living))
                continue;

            Location body = living.getLocation().clone().add(0, living.getHeight() * 0.5, 0);
            if (Math.abs(body.getX() - center.getX()) > BOX_HALF)
                continue;
            if (Math.abs(body.getY() - center.getY()) > BOX_HALF)
                continue;
            if (Math.abs(body.getZ() - center.getZ()) > BOX_HALF)
                continue;

            targets.add(living);
        }
        List<LivingEntity> sorted = new ArrayList<>(targets);
        sorted.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(center)));
        if (sorted.size() > MAX_TARGETS) {
            sorted = sorted.subList(0, MAX_TARGETS);
        }
        return new LinkedHashSet<>(sorted);
    }

    private void spawnSweepBurst(Player player, int wavePower, double darkScale) {
        Location center = boxCenter(player);
        World world = center.getWorld();
        if (world == null)
            return;

        // 콘솔 명령어:
        // particle minecraft:sweep_attack ^ ^ ^2 3 1.5 3 3 20
        // 이 느낌을 플러그인으로 그대로 낸 값
        int sweepCount = Math.max(8, wavePower * 2);
        double spreadX = 3.0;
        double spreadY = 1.5;
        double spreadZ = 3.0;
        double speed = 3.0;

        world.spawnParticle(
                Particle.SWEEP_ATTACK,
                center,
                sweepCount,
                spreadX,
                spreadY,
                spreadZ,
                speed);

        spawnDarkBladeVortex(world, center, player, wavePower, darkScale);

        world.spawnParticle(Particle.DUST, center, scaledCount(Math.max(18, wavePower * 4), darkScale), 1.65, 0.52,
                1.65, 0.0, CORE_DUST, true);
        world.spawnParticle(Particle.DUST, center.clone().add(0.0, 0.35, 0.0),
                scaledCount(Math.max(10, wavePower * 2), darkScale), 0.85, 0.38, 0.85, 0.0, INNER_DUST, true);

        if (wavePower >= 10) {
            world.spawnParticle(Particle.WITCH, center, scaledCount(30, darkScale), 1.25, 0.52, 1.25, 0.02);
            world.playSound(center, Sound.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.PLAYERS, 0.55f, 0.82f);
        } else {
            world.spawnParticle(Particle.WITCH, center, scaledCount(Math.max(8, wavePower * 2), darkScale), 0.95,
                    0.36, 0.95, 0.01);
            world.playSound(center, Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.35f, 1.15f);
        }
    }

    private void spawnDarkBladeVortex(World world, Location center, Player player, int wavePower, double darkScale) {
        Vector forward = player.getEyeLocation().getDirection().clone().setY(0.0);
        if (forward.lengthSquared() < 0.0001) {
            forward = new Vector(0.0, 0.0, 1.0);
        }
        forward.normalize();
        Vector right = new Vector(-forward.getZ(), 0.0, forward.getX()).normalize();
        ThreadLocalRandom random = ThreadLocalRandom.current();

        int points = scaledCount(18 + wavePower * 3, darkScale);
        double spinOffset = wavePower * 0.37;
        for (int i = 0; i < points; i++) {
            double progress = i / (double) points;
            double angle = progress * Math.PI * 2.0 + spinOffset;
            double radius = 0.45 + progress * 2.35 + random.nextDouble(-0.10, 0.16);
            double height = 0.12 + Math.sin(angle * 1.7) * 0.28 + random.nextDouble(0.0, 1.25);

            Location point = center.clone()
                    .add(right.clone().multiply(Math.cos(angle) * radius))
                    .add(forward.clone().multiply(Math.sin(angle) * radius))
                    .add(0.0, height, 0.0);

            Particle.DustOptions dust = i % 5 == 0 ? INNER_DUST : i % 2 == 0 ? EDGE_DUST : CORE_DUST;
            world.spawnParticle(Particle.DUST, point, 1, 0.045, 0.045, 0.045, 0.0, dust, true);
            if (i % 3 == 0) {
                world.spawnParticle(Particle.WITCH, point, 1, 0.035, 0.035, 0.035, 0.0);
            }
        }
    }

    private double darkParticleScale(int sweepIndex) {
        if (sweepIndex < 0 || sweepIndex >= DARK_PARTICLE_SCALES.length) {
            return 0.75;
        }
        return DARK_PARTICLE_SCALES[sweepIndex];
    }

    private int scaledCount(int baseCount, double scale) {
        return Math.max(1, (int) Math.round(baseCount * scale));
    }

    private void spawnOpeningPulse(Location center) {
        World world = center.getWorld();
        if (world == null)
            return;

        world.spawnParticle(Particle.DUST, center, 18, 1.45, 0.58, 1.45, 0.0, EDGE_DUST, true);
        world.spawnParticle(Particle.DUST, center, 12, 0.82, 0.42, 0.82, 0.0, CORE_DUST, true);
        world.spawnParticle(Particle.WITCH, center, 6, 1.05, 0.42, 1.05, 0.012);
    }

    private void playHitPulse(Player player, int hitCount) {
        Location center = boxCenter(player);
        World world = center.getWorld();
        if (world == null)
            return;

        int dustCount = Math.min(18, 7 + hitCount * 2);
        world.spawnParticle(Particle.DUST, center, dustCount, 1.15, 0.48, 1.15, 0.0, CORE_DUST, true);
        world.spawnParticle(Particle.DUST, center.clone().add(0.0, 0.25, 0.0), Math.max(4, hitCount), 0.72,
                0.30, 0.72, 0.0, EDGE_DUST, true);
        world.spawnParticle(Particle.WITCH, center, Math.min(8, 3 + hitCount), 0.85, 0.35, 0.85, 0.015);
        world.playSound(center, Sound.ITEM_TRIDENT_HIT, SoundCategory.PLAYERS, 0.42f, 1.45f);
    }

    private Location boxCenter(Player player) {
        Vector forward = player.getEyeLocation().getDirection().normalize();
        return player.getEyeLocation().clone().add(forward.multiply(BOX_FORWARD));
    }
}
