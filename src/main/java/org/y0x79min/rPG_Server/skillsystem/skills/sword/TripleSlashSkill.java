package org.y0x79min.rPG_Server.skillsystem.skills.sword;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.TutorialManager;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.List;

public class TripleSlashSkill implements ActiveSkill {
    private static final double BASE_DAMAGE_PERCENT = 50.0;
    private static final double DAMAGE_PER_LEVEL = 1.5;

    private static final double BASE_RANGE = 3.0;
    private static final double RANGE_GROWTH_PER_LEVEL = 0.01;

    private static final double BASE_FORWARD_DISTANCE_FIRST = 1.35;
    private static final double BASE_FORWARD_DISTANCE_SECOND = 1.45;
    private static final double BASE_FORWARD_DISTANCE_THIRD = 1.40;

    private static final double BASE_HORIZONTAL = 0.72;
    private static final double BASE_VERTICAL = 0.32;
    private static final double THIRD_VERTICAL = 0.0;

    private static final double HORIZONTAL_GROWTH_PER_LEVEL = 0.01;

    private static final int SLASH_TICKS = 3;
    private static final int PARTICLES_PER_TICK = 6;
    private static final double PARTICLE_SPREAD = 0.01;
    private static final int MAX_TARGETS_PER_HIT = 1;

    @Override
    public String id() {
        return "normal.triple_slash";
    }

    @Override
    public String displayName() {
        return "삼단 베기";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        int rangePercent = (int) Math.round(getRangeScale(level) * 100.0);
        int nextRangePercent = (int) Math.round(getRangeScale(next) * 100.0);
        return "§7빠르게 §f§l3회§7 베어 각 타격마다 적 §f§l최대 " + MAX_TARGETS_PER_HIT + "마리§7에게 각각 §f§l"
                + (int) Math.round(damagePercent(level)) + "%§7의 피해를 줍니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(level))
                + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(level))
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7피해범위: §f§l" + nextRangePercent + "%"
                + "\n§7쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초";
    }

    @Override
    public double damagePercent(int level) {
        return BASE_DAMAGE_PERCENT + (DAMAGE_PER_LEVEL * Math.max(0, level - 1));
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.SWORD;
    }

    @Override
    public int requiredPlayerLevel() {
        return 10;
    }

    @Override
    public double cooldownSeconds(int level) {
        int safeLevel = Math.min(10, Math.max(1, level));
        return 6.0 - (safeLevel - 1) * (2.0 / 9.0);
    }

    @Override
    public double manaCost(int level) {
        return 30.0;
    }

    @Override
    public int castDelayTicks(int level) {
        return 2; // 0.1초
    }

    @Override
    public int recoveryTicks(int level) {
        return 10; // 0.5초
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
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        double percent = damagePercent(level);
        String castKey = manager.nextCastKey(player);
        double scaledRange = getScaledRange(level);

        // 1타
        player.swingMainHand();
        playSlashFx(player, SlashType.FIRST, level);
        damageFrontTargets(manager, player, scaledRange, percent, castKey);

        // 2타
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline() || player.isDead())
                    return;
                player.swingMainHand();
                playSlashFx(player, SlashType.SECOND, level);
                damageFrontTargets(manager, player, scaledRange, percent, castKey);
            }
        }.runTaskLater(manager.getPlugin(), 4L);

        // 3타
        new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline() || player.isDead())
                    return;
                player.swingMainHand();
                playSlashFx(player, SlashType.THIRD_HORIZONTAL, level);
                damageFrontTargets(manager, player, scaledRange, percent, castKey);

            }
        }.runTaskLater(manager.getPlugin(), 8L);
        // 3타
        new BukkitRunnable() {
            @Override
            public void run() {
                TutorialManager tutorialManager = RPG_Server.getInstance().getTutorialManager();
                if (tutorialManager != null
                        && tutorialManager.isInTutorialWorld(player)
                        && tutorialManager.getTutorialStep(player) == 4) {
                    tutorialManager.completeTutorialStep(player, 4);
                }
            }
        }.runTaskLater(manager.getPlugin(), 10L);

        return true;
    }

    private void damageFrontTargets(SkillSystemManager manager, Player player, double scaledRange, double percent,
            String castKey) {
        List<LivingEntity> targets = manager.findFrontMonsters(player, scaledRange, MAX_TARGETS_PER_HIT);
        for (LivingEntity target : targets) {
            manager.applySkillDamage(player, target, percent, castKey, id());
        }
    }

    private double getScaledRange(int level) {
        return BASE_RANGE * getRangeScale(level);
    }

    private double getScaledHorizontal(int level) {
        return BASE_HORIZONTAL * getHorizontalScale(level);
    }

    private double getRangeScale(int level) {
        return 1.0 + (Math.max(0, level - 1) * RANGE_GROWTH_PER_LEVEL);
    }

    private double getHorizontalScale(int level) {
        return 2.0 + (Math.max(0, level - 1) * HORIZONTAL_GROWTH_PER_LEVEL);
    }

    private void playSlashFx(Player player, SlashType slashType, int level) {
        Location eye = player.getEyeLocation();
        Vector forward = eye.getDirection().normalize();

        Vector worldUp = new Vector(0, 1, 0);
        Vector right = forward.clone().crossProduct(worldUp);
        if (right.lengthSquared() < 1.0E-6) {
            right = new Vector(1, 0, 0);
        } else {
            right.normalize();
        }

        Vector localUp = right.clone().crossProduct(forward).normalize();

        double horizontalScale = getHorizontalScale(level);
        double horizontal = getScaledHorizontal(level);

        double vertical;
        double forwardDistance;
        Location center;
        Sound sound;
        float pitch;

        switch (slashType) {
            case FIRST -> {
                vertical = BASE_VERTICAL;
                forwardDistance = BASE_FORWARD_DISTANCE_FIRST * horizontalScale * 0.5;
                center = eye.clone().add(forward.clone().multiply(forwardDistance)).add(0, 0.05, 0);
                sound = Sound.ENTITY_PLAYER_ATTACK_SWEEP;
                pitch = 1.2f;
            }
            case SECOND -> {
                vertical = BASE_VERTICAL;
                forwardDistance = BASE_FORWARD_DISTANCE_SECOND * horizontalScale * 0.5;
                center = eye.clone().add(forward.clone().multiply(forwardDistance)).add(0, -0.02, 0);
                sound = Sound.ENTITY_PLAYER_ATTACK_STRONG;
                pitch = 1.0f;
            }
            case THIRD_HORIZONTAL -> {
                vertical = THIRD_VERTICAL;
                forwardDistance = BASE_FORWARD_DISTANCE_THIRD * horizontalScale * 0.5;
                center = eye.clone().add(forward.clone().multiply(forwardDistance)).add(0, 0.01, 0);
                sound = Sound.ENTITY_PLAYER_ATTACK_SWEEP;
                pitch = 0.9f;
            }
            default -> {
                return;
            }
        }

        Vector startOffset;
        Vector endOffset;

        if (slashType == SlashType.FIRST) {
            // 기존 1타 그대로: 왼쪽 위 -> 오른쪽 아래
            startOffset = right.clone().multiply(-horizontal).add(localUp.clone().multiply(vertical));
            endOffset = right.clone().multiply(horizontal).add(localUp.clone().multiply(-vertical));
        } else if (slashType == SlashType.SECOND) {
            // 기존 2타 그대로: 오른쪽 위 -> 왼쪽 아래
            startOffset = right.clone().multiply(horizontal).add(localUp.clone().multiply(vertical));
            endOffset = right.clone().multiply(-horizontal).add(localUp.clone().multiply(-vertical));
        } else {
            // 3타: 가로 베기
            startOffset = right.clone().multiply(-horizontal);
            endOffset = right.clone().multiply(horizontal);
        }

        Location start = center.clone().add(startOffset);
        Location end = center.clone().add(endOffset);

        drawAnimatedSlash(player, start, end, level);
        player.getWorld().playSound(player.getLocation(), sound, 0.9f, pitch);
    }

    private void drawAnimatedSlash(Player player, Location start, Location end, int level) {
        World world = player.getWorld();
        Vector fullLine = end.toVector().subtract(start.toVector());
        double totalLength = fullLine.length();
        if (totalLength <= 0.0001)
            return;

        Vector direction = fullLine.clone().normalize();
        double segmentLength = totalLength / SLASH_TICKS;

        new BukkitRunnable() {
            int tickIndex = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    cancel();
                    return;
                }

                if (tickIndex >= SLASH_TICKS) {
                    cancel();
                    return;
                }

                double segStartDist = segmentLength * tickIndex;
                double segEndDist = segmentLength * (tickIndex + 1);

                Location segStart = start.clone().add(direction.clone().multiply(segStartDist));
                Location segEnd = start.clone().add(direction.clone().multiply(segEndDist));

                spawnSegment(world, segStart, segEnd, level);
                tickIndex++;
            }
        }.runTaskTimer(Bukkit.getPluginManager().getPlugin("RPG_Server"), 0L, 1L);
    }

    private void spawnSegment(World world, Location start, Location end, int level) {
        Vector segment = end.toVector().subtract(start.toVector());
        double length = segment.length();
        if (length <= 0.0001)
            return;

        int points = Math.max(2, PARTICLES_PER_TICK + level / 5);
        Vector step = segment.clone().multiply(1.0 / (points - 1));

        Location current = start.clone();
        for (int i = 0; i < points; i++) {
            world.spawnParticle(
                    Particle.CRIT,
                    current,
                    1,
                    PARTICLE_SPREAD, PARTICLE_SPREAD, PARTICLE_SPREAD,
                    0.0);
            current.add(step);
        }
    }

    private enum SlashType {
        FIRST,
        SECOND,
        THIRD_HORIZONTAL
    }
}
