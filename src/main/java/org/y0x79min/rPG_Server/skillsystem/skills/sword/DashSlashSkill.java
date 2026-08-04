package org.y0x79min.rPG_Server.skillsystem.skills.sword;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.HashSet;
import java.util.Set;

public class DashSlashSkill implements ActiveSkill {

    private static final int MAX_HIT_TARGETS = 5;

    // 자동등반 후 붕 뜨는 것 방지용 하강 보정
    private static final double DASH_GROUND_CHECK_DISTANCE = 1.25;
    private static final double DASH_DOWN_FORCE = -0.45;

    // 돌진 지속 시간
    // 속도가 오르면 이 시간 동안 더 멀리 이동함
    private static final int DASH_DURATION_TICKS = 6;

    // 돌진 중 매틱 주변 타격 반경
    private static final double DASH_HIT_RADIUS = 1.25;

    @Override
    public String id() {
        return "normal.dash_slash";
    }

    @Override
    public String displayName() {
        return "돌진 베기";
    }

    @Override
    public String description(int level) {
        int next = level + 1;

        return "§7전방으로 §f§l" + String.format(java.util.Locale.US, "%.2f", getDashSpeed(level)) + "§7 속도로 돌진해 주변 적 §f§l최대 "
                + MAX_HIT_TARGETS + "마리§7에게 각각 §f§l"
                + (int) Math.round(damagePercent(level)) + "%§7의 피해를 줍니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(level)) + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(level))
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7돌진 속도: §f§l" + String.format(java.util.Locale.US, "%.2f", getDashSpeed(next))
                + "\n§7쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초"
                + "\n§7MP소비: §f§l" + (int) Math.round(manaCost(next));
    }

    // 돌진 속도: 1레벨 0.85, 10레벨 2.0
    public double getDashSpeed(int level) {
        int clampedLevel = Math.max(1, Math.min(10, level));

        double minSpeed = 1.0;
        double maxSpeed = 1.8;

        return minSpeed + ((maxSpeed - minSpeed) * (clampedLevel - 1) / 9.0);
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.SWORD;
    }

    @Override
    public int requiredPlayerLevel() {
        return 15;
    }

    @Override
    public double cooldownSeconds(int level) {
        int safeLevel = Math.min(10, Math.max(1, level));
        return 9.0 - (safeLevel - 1) * (3.0 / 9.0);
    }

    @Override
    public double manaCost(int level) {
        return 50;
    }

    @Override
    public int castDelayTicks(int level) {
        return 2;
    }

    @Override
    public int recoveryTicks(int level) {
        return 10;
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
    public double damagePercent(int level) {
        return 300 + (9 * Math.max(0, level - 1));
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        JavaPlugin plugin = manager.getPlugin();
        String castKey = manager.nextCastKey(player);
        double percent = damagePercent(level);

        Vector dir = player.getLocation().getDirection().setY(0);
        if (dir.lengthSquared() <= 0.0001) {
            dir = new Vector(0, 0, 1);
        } else {
            dir.normalize();
        }

        Vector finalDir = dir.clone();
        World world = player.getWorld();
        Location startLoc = player.getLocation();

        double dashSpeed = getDashSpeed(level);

        world.playSound(startLoc, Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, 1.0f, 1.0f);
        world.spawnParticle(Particle.CLOUD, startLoc.clone().add(0, 0.2, 0), 18, 0.25, 0.05, 0.25, 0.02);

        new BukkitRunnable() {
            int tick = 0;
            final Set<Integer> hit = new HashSet<>();

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    cancel();
                    return;
                }

                if (tick >= DASH_DURATION_TICKS) {
                    stopHorizontalVelocity(player);
                    cancel();
                    return;
                }

                tick++;

                DashMoveResult moveResult = checkDashMove(player.getLocation(), finalDir, dashSpeed);

                Vector velocity = finalDir.clone().multiply(dashSpeed);

                // 실제로 앞쪽 바닥이 더 높은 경우에만 자동등반
                // 반블럭/흙길 위에서 평지 대시할 때는 여기 안 걸림
                if (moveResult == DashMoveResult.STEP_UP) {
                    velocity.setY(0.62);
                } else {
                    if (player.isOnGround()) {
                        velocity.setY(0.0);
                    } else if (shouldForceDownAfterDash(player, finalDir)) {
                        // 앞쪽은 막혀있지 않고, 바로 아래에 바닥이 있으면
                        // 반블럭/1블럭 등반 후 위로 날아가는 것 방지
                        velocity.setY(DASH_DOWN_FORCE);
                    } else {
                        velocity.setY(player.getVelocity().getY());
                    }
                }

                player.setVelocity(velocity);

                Location current = player.getLocation();
                World currentWorld = player.getWorld();

                Location playerFx = current.clone().add(0, 1.0, 0);
                Location frontFx = current.clone()
                        .add(finalDir.clone().multiply(2.0))
                        .add(0, 1.0, 0);

                float pitch = (float) (0.45f + (Math.random() * 0.45f));

                currentWorld.playSound(current, Sound.ITEM_TRIDENT_THROW, 1.2f, pitch);

                currentWorld.spawnParticle(Particle.SWEEP_ATTACK, playerFx, 2, 0.2, 0.15, 0.2, 0.0);
                currentWorld.spawnParticle(Particle.CRIT, playerFx, 5, 0.25, 0.25, 0.25, 0.02);

                currentWorld.spawnParticle(Particle.SWEEP_ATTACK, frontFx, 2, 0.2, 0.15, 0.2, 0.0);
                currentWorld.spawnParticle(Particle.CRIT, frontFx, 5, 0.25, 0.25, 0.25, 0.02);

                player.swingMainHand();

                damageAroundPlayer(manager, player, percent, castKey, hit);
            }
        }.runTaskTimer(plugin, 0L, 1L);

        return true;
    }

    private boolean shouldForceDownAfterDash(Player player, Vector dir) {
        Location loc = player.getLocation();
        World world = loc.getWorld();
        if (world == null) return false;

        // 이미 땅이면 아래로 누를 필요 없음
        if (player.isOnGround()) return false;

        // 앞쪽 1.25칸 위치
        Location front = loc.clone().add(dir.clone().multiply(DASH_GROUND_CHECK_DISTANCE));

        // 앞쪽 발/머리 공간이 막혀있으면 아래로 누르지 않음
        // 벽에 붙었을 때 아래로 처박히는 느낌 방지
        Block frontFeet = world.getBlockAt(front);
        Block frontHead = world.getBlockAt(front.clone().add(0, 1, 0));

        if (!frontFeet.isPassable() || !frontHead.isPassable()) {
            return false;
        }

        // 내 발밑 1칸 안에 바닥이 있는지 확인
        // 반블럭, 흙길, 일반블럭 collision shape 기준으로 잡음
        return hasGroundWithin(player.getLocation(), 2.0);
    }

    private boolean hasGroundWithin(Location loc, double distanceDown) {
        World world = loc.getWorld();
        if (world == null) return false;

        int x = loc.getBlockX();
        int z = loc.getBlockZ();

        double footY = loc.getY();
        double minY = footY - distanceDown;

        int startY = loc.getBlockY();
        int endY = (int) Math.floor(minY) - 1;

        for (int y = startY; y >= endY; y--) {
            Block block = world.getBlockAt(x, y, z);

            for (org.bukkit.util.BoundingBox box : block.getCollisionShape().getBoundingBoxes()) {
                double topY = y + box.getMaxY();

                if (topY <= footY && topY >= minY) {
                    return true;
                }
            }
        }

        return false;
    }
    private void damageAroundPlayer(SkillSystemManager manager,
                                    Player player,
                                    double percent,
                                    String castKey,
                                    Set<Integer> hit) {

        if (hit.size() >= MAX_HIT_TARGETS) return;

        Location center = player.getLocation().add(0, 1.0, 0);

        for (LivingEntity le : manager.findSkillTargets(player, center, DASH_HIT_RADIUS)) {
            if (hit.size() >= MAX_HIT_TARGETS) return;
            if (hit.contains(le.getEntityId())) continue;

            hit.add(le.getEntityId());

            manager.applySkillDamage(player, le, percent, castKey, id());

            le.getWorld().spawnParticle(
                    Particle.CRIT,
                    le.getLocation().add(0, 1.0, 0),
                    7,
                    0.2,
                    0.2,
                    0.2,
                    0.0
            );

            le.getWorld().playSound(
                    le.getLocation(),
                    Sound.ENTITY_PLAYER_ATTACK_STRONG,
                    0.7f,
                    1.15f
            );
        }
    }

    /**
     * 자동등반 판정.
     *
     * 기존처럼 단순히 "앞 발 위치가 막혔냐"만 보면
     * 반블럭/흙길 위에서 평지 대시할 때도 STEP_UP으로 오판할 수 있음.
     *
     * 그래서 현재 바닥 높이와 앞쪽 바닥 높이를 비교해서
     * 앞쪽 바닥이 실제로 더 높은 경우에만 STEP_UP 처리함.
     */
    private DashMoveResult checkDashMove(Location from, Vector dir, double dashSpeed) {
        World world = from.getWorld();
        if (world == null) return DashMoveResult.BLOCKED;

        double checkDistance = Math.max(0.55, Math.min(1.0, dashSpeed));
        Location check = from.clone().add(dir.clone().multiply(checkDistance));

        double currentFloorY = getFloorY(from);
        double targetFloorY = getFloorY(check);

        double heightDiff = targetFloorY - currentFloorY;

        // 앞쪽 바닥이 실제로 높을 때만 자동등반.
        // 0.10 이하는 흙길/반블럭/오차 때문에 생기는 미세 차이 무시.
        // 1.15 이하는 흙길 위에서 일반 블럭 올라가는 상황까지 허용.
        if (heightDiff > 0.10 && heightDiff <= 1.15 && hasHeadRoom(world, check, targetFloorY)) {
            return DashMoveResult.STEP_UP;
        }

        return DashMoveResult.PASS;
    }

    /**
     * 해당 위치의 실제 바닥 높이 계산.
     * 일반 블럭은 y + 1.0
     * 반블럭은 y + 0.5
     * 흙길은 y + 0.9375처럼 계산됨.
     */
    private double getFloorY(Location loc) {
        World world = loc.getWorld();
        if (world == null) return loc.getY();

        int x = loc.getBlockX();
        int z = loc.getBlockZ();

        double best = Double.NEGATIVE_INFINITY;

        int baseY = loc.getBlockY();

        // 현재 위치 주변의 충돌 박스 top 중에서
        // 플레이어 발 위치보다 너무 위에 있지 않은 가장 높은 바닥을 찾음
        for (int y = baseY + 1; y >= baseY - 2; y--) {
            Block block = world.getBlockAt(x, y, z);

            for (BoundingBox box : block.getCollisionShape().getBoundingBoxes()) {
                double topY = y + box.getMaxY();

                if (topY <= loc.getY() + 1.20 && topY > best) {
                    best = topY;
                }
            }
        }

        if (best == Double.NEGATIVE_INFINITY) {
            return Math.floor(loc.getY());
        }

        return best;
    }

    /**
     * 자동등반 후 머리 공간 확인.
     */
    private boolean hasHeadRoom(World world, Location check, double targetFloorY) {
        Location feetLoc = check.clone();
        feetLoc.setY(targetFloorY + 0.05);

        Location headLoc = check.clone();
        headLoc.setY(targetFloorY + 1.05);

        Block feetBlock = world.getBlockAt(feetLoc);
        Block headBlock = world.getBlockAt(headLoc);

        return feetBlock.isPassable() && headBlock.isPassable();
    }

    private void stopHorizontalVelocity(Player player) {
        Vector v = player.getVelocity();
        player.setVelocity(new Vector(0, v.getY(), 0));
    }

    private enum DashMoveResult {
        PASS,
        STEP_UP,
        BLOCKED
    }
}
