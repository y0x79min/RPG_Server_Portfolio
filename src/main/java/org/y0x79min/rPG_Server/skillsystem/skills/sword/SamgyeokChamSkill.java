package org.y0x79min.rPG_Server.skillsystem.skills.sword;

import org.bukkit.Color;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

public class SamgyeokChamSkill implements ActiveSkill {
    private static final String ID = "normal.sword.second.samgyeok_cham";
    private static final String REQUIRED_TRIPLE_SLASH_ID = "normal.triple_slash";
    private static final int REQUIRED_TRIPLE_SLASH_LEVEL = 10;
    private static final String REQUIRED_WHIRLING_BLADE_ID = "normal.sword.second.whirling_blade";
    private static final int REQUIRED_WHIRLING_BLADE_LEVEL = 5;

    private static final double SPHERE_RADIUS = 4.5;
    private static final double CONE_RADIUS = 5.0;
    private static final double CONE_HALF_ANGLE_DEG = 60.0;
    private static final double CONE_MIN_DOT = Math.cos(Math.toRadians(CONE_HALF_ANGLE_DEG));

    private static final int MAX_TARGETS = 6;
    private static final int HIT_COUNT = 2;
    private static final long SECOND_HIT_DELAY_TICKS = 3L;

    private static final int MAX_CHAIN_CASTS = 3;
    private static final double COMBO_WINDOW_SECONDS = 3.0;

    private static final int DASH_DURATION_TICKS = 5;
    private static final double DASH_SPEED = 0.50;
    private static final double DASH_GROUND_CHECK_DISTANCE = 1.25;
    private static final double DASH_DOWN_FORCE = -0.35;

    // 중심 궤도 기준 랜덤 두께감.
    private static final double SLASH_RANDOM_THICKNESS = 0.14;

    // 중심 궤도 한 점마다 몇 배로 파티클을 뿌릴지.
    private static final int SLASH_PARTICLE_MULTIPLIER = 3;

    private static final Particle.DustOptions DARK_EDGE_DUST = new Particle.DustOptions(Color.fromRGB(10, 6, 20),
            1.55f);

    private static final Particle.DustOptions DARK_CORE_DUST = new Particle.DustOptions(Color.fromRGB(70, 38, 125),
            1.10f);

    private static final Particle.DustOptions DARK_INNER_DUST = new Particle.DustOptions(Color.fromRGB(125, 75, 190),
            0.75f);

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "삼격참";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        return "§7검은 궤도로 전방  범위를 베고, 입력 방향으로 짧게 이동합니다."
                + "\n§7같은 스킬을 §f§l3초§7 안에 다시 사용해 최대 §f§l3회§7까지 연계할 수 있습니다."
                + "\n§7각 타격은 최대 §f§l" + MAX_TARGETS + "마리§7에게 §f§l"
                + (int) Math.round(damagePercent(level)) + "%§7 피해를 §f§l" + HIT_COUNT + "회§7 줍니다."
                + "\n§7이동 방향: §f현재 키 입력 기준 8방향"
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(level))
                + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(level))
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next))
                + "%§7, 총 §f§l" + HIT_COUNT + "회"
                + "\n§7쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초"
                + "\n§7MP소비: §f§l" + (int) Math.round(manaCost(next));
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
        return Map.of(
                REQUIRED_TRIPLE_SLASH_ID, REQUIRED_TRIPLE_SLASH_LEVEL,
                REQUIRED_WHIRLING_BLADE_ID, REQUIRED_WHIRLING_BLADE_LEVEL);
    }

    @Override
    public List<String> comboTriggerSkillIds() {
        return List.of(ID);
    }

    @Override
    public double comboWindowSeconds(int level) {
        return COMBO_WINDOW_SECONDS;
    }

    @Override
    public int maxComboCasts(int level) {
        return MAX_CHAIN_CASTS;
    }

    @Override
    public int requiredPlayerLevel() {
        return 40;
    }

    @Override
    public double cooldownSeconds(int level) {
        int safe = Math.max(1, level);
        double value = 15.0 - (Math.min(safe, 10) - 1) * (5.0 / 9.0);

        return Math.max(10.0, value);
    }

    @Override
    public double manaCost(int level) {
        return 40.0;
    }

    @Override
    public int recoveryTicks(int level) {
        return 4;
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
    public int castDelayTicks(int level) {
        return 2;
    }

    @Override
    public boolean lockMovementDuringRecovery() {
        return false;
    }

    @Override
    public double damagePercent(int level) {
        return 110.0 + Math.max(0, level - 1) * 2.0;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (manager == null || player == null || !player.isOnline() || player.isDead()) {
            return false;
        }

        String castKey = manager.nextCastKey(player);

        Location originFeet = player.getLocation().clone();
        Location originEye = player.getEyeLocation().clone();

        Vector viewDir = originEye.getDirection();
        if (viewDir.lengthSquared() <= 1.0E-6) {
            viewDir = new Vector(0, 0, 1);
        }
        viewDir.normalize();

        int chainIndex = Math.max(1, Math.min(MAX_CHAIN_CASTS, manager.getCurrentComboCastIndex(player)));

        List<LivingEntity> targets = findConeTargets(manager, player, originEye, viewDir);

        player.swingMainHand();
        playCastSound(originFeet, chainIndex);
        drawSphereSurfaceSlash(manager, player, originEye, viewDir, chainIndex);
        damageTargetsTwice(manager, player, level, castKey, targets);
        startInputDash(manager, player, originFeet);

        return true;
    }

    private void playCastSound(Location loc, int chainIndex) {
        World world = loc.getWorld();
        if (world == null) {
            return;
        }

        float pitch = switch (chainIndex) {
            case 1 -> 0.75f;
            case 2 -> 0.9f;
            default -> 1.05f;
        };

        world.playSound(loc, Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.95f, pitch);
        world.playSound(loc, Sound.ENTITY_WITHER_SHOOT, SoundCategory.PLAYERS, 0.45f, 1.45f);
        world.playSound(loc, Sound.ITEM_TRIDENT_RIPTIDE_1, SoundCategory.PLAYERS, 0.35f, 1.75f);
    }

    private void damageTargetsTwice(SkillSystemManager manager,
            Player player,
            int level,
            String castKey,
            List<LivingEntity> targets) {
        applyDamageToTargets(manager, player, level, castKey, targets);

        manager.getPlugin().getServer().getScheduler().runTaskLater(manager.getPlugin(), () -> {
            if (!player.isOnline() || player.isDead()) {
                return;
            }
            applyDamageToTargets(manager, player, level, castKey, targets);
        }, SECOND_HIT_DELAY_TICKS);
    }

    private void applyDamageToTargets(SkillSystemManager manager,
            Player player,
            int level,
            String castKey,
            List<LivingEntity> targets) {
        if (targets == null || targets.isEmpty()) {
            return;
        }

        double percent = damagePercent(level);

        for (LivingEntity target : targets) {
            if (target == null || !target.isValid() || target.isDead()) {
                continue;
            }

            manager.applySkillDamage(player, target, percent, castKey, id());
            spawnHitFx(target);
        }
    }

    private List<LivingEntity> findConeTargets(SkillSystemManager manager,
            Player player,
            Location originEye,
            Vector viewDir) {
        List<LivingEntity> out = new ArrayList<>();
        World world = originEye.getWorld();
        if (world == null) {
            return out;
        }

        double radiusSq = CONE_RADIUS * CONE_RADIUS;

        for (Entity entity : world.getNearbyEntities(originEye, CONE_RADIUS, CONE_RADIUS, CONE_RADIUS)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }

            if (!manager.isValidSkillTarget(player, living)) {
                continue;
            }

            Location body = living.getLocation().clone().add(0.0, living.getHeight() * 0.5, 0.0);
            Vector to = body.toVector().subtract(originEye.toVector());

            double distSq = to.lengthSquared();
            if (distSq <= 0.0001 || distSq > radiusSq) {
                continue;
            }

            double dot = to.clone().normalize().dot(viewDir);
            if (dot < CONE_MIN_DOT) {
                continue;
            }

            out.add(living);
        }

        out.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(originEye)));

        if (out.size() > MAX_TARGETS) {
            return new ArrayList<>(out.subList(0, MAX_TARGETS));
        }

        return out;
    }

    private void drawSphereSurfaceSlash(SkillSystemManager manager,
            Player player,
            Location originEye,
            Vector viewDir,
            int chainIndex) {
        World world = originEye.getWorld();
        if (world == null) {
            return;
        }

        final Vector forward = viewDir.clone().normalize();

        Vector worldUp = new Vector(0, 1, 0);
        Vector rightCandidate = forward.clone().crossProduct(worldUp);

        final Vector right;
        if (rightCandidate.lengthSquared() <= 1.0E-6) {
            right = new Vector(1, 0, 0);
        } else {
            rightCandidate.normalize();
            right = rightCandidate;
        }

        final Vector up = right.clone().crossProduct(forward).normalize();
        final Location fixedOriginEye = originEye.clone();

        final SlashScreenPoint start;
        final SlashScreenPoint end;

        switch (chainIndex) {
            case 1 -> {
                // 1타: 왼쪽 위 -> 오른쪽 아래, 더 수평에 가깝게
                start = new SlashScreenPoint(-1.35, 0.45);
                end = new SlashScreenPoint(1.35, -0.45);
            }
            case 2 -> {
                // 2타: 오른쪽 위 -> 왼쪽 아래, 더 수평에 가깝게
                start = new SlashScreenPoint(1.35, 0.45);
                end = new SlashScreenPoint(-1.35, -0.45);
            }
            default -> {
                // 3타: 중앙 수평 베기.
                start = new SlashScreenPoint(-1.75, 0.0);
                end = new SlashScreenPoint(1.75, 0.0);
            }
        }

        final int totalTicks = 3;
        final int pointsPerTick = 24;

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    cancel();
                    return;
                }

                if (tick >= totalTicks) {
                    cancel();
                    return;
                }

                double from = tick / (double) totalTicks;
                double to = (tick + 1) / (double) totalTicks;

                spawnArcSegment(
                        world,
                        fixedOriginEye,
                        forward,
                        right,
                        up,
                        start,
                        end,
                        from,
                        to,
                        pointsPerTick);

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    private void spawnArcSegment(World world,
            Location originEye,
            Vector forward,
            Vector right,
            Vector up,
            SlashScreenPoint start,
            SlashScreenPoint end,
            double from,
            double to,
            int points) {
        for (int i = 0; i < points; i++) {
            double t = from + (to - from) * (i / Math.max(1.0, points - 1.0));
            double smooth = smoothStep(t);

            double x = lerp(start.x(), end.x(), smooth);
            double y = lerp(start.y(), end.y(), smooth);

            // 보조선 여러 겹이 아니라,
            // 중심 궤도 한 줄 주변에 랜덤 범위로 파티클을 3배 뿌려 두께감 생성.
            for (int j = 0; j < SLASH_PARTICLE_MULTIPLIER; j++) {
                spawnSlashParticlePoint(world, originEye, forward, right, up, x, y);
            }
        }
    }

    private void spawnSlashParticlePoint(World world,
            Location originEye,
            Vector forward,
            Vector right,
            Vector up,
            double x,
            double y) {
        double angle = Math.random() * Math.PI * 2.0;
        double randomRadius = Math.sqrt(Math.random()) * SLASH_RANDOM_THICKNESS;

        double sx = x + Math.cos(angle) * randomRadius;
        double sy = y + Math.sin(angle) * randomRadius;

        Vector sphereDir = forward.clone()
                .add(right.clone().multiply(sx))
                .add(up.clone().multiply(sy));

        if (sphereDir.lengthSquared() <= 1.0E-6) {
            return;
        }

        sphereDir.normalize();

        Location loc = originEye.clone().add(sphereDir.multiply(SPHERE_RADIUS));

        world.spawnParticle(
                Particle.DUST,
                loc,
                1,
                0.012, 0.012, 0.012,
                0.0,
                DARK_EDGE_DUST,
                true);

        world.spawnParticle(
                Particle.DUST,
                loc,
                1,
                0.018, 0.018, 0.018,
                0.0,
                DARK_CORE_DUST,
                true);

        if (Math.random() < 0.45) {
            world.spawnParticle(
                    Particle.DUST,
                    loc,
                    1,
                    0.006, 0.006, 0.006,
                    0.0,
                    DARK_INNER_DUST,
                    true);
        }

        if (Math.random() < 0.22) {
            world.spawnParticle(
                    Particle.WITCH,
                    loc,
                    1,
                    0.025, 0.025, 0.025,
                    0.0);
        }
    }

    private void spawnHitFx(LivingEntity target) {
        Location loc = target.getLocation().clone().add(0.0, target.getHeight() * 0.55, 0.0);
        World world = loc.getWorld();
        if (world == null) {
            return;
        }

        world.spawnParticle(
                Particle.DUST,
                loc,
                8,
                0.25, 0.25, 0.25,
                0.0,
                DARK_EDGE_DUST,
                true);

        world.spawnParticle(
                Particle.WITCH,
                loc,
                5,
                0.20, 0.20, 0.20,
                0.02);

        world.playSound(
                loc,
                Sound.ENTITY_PLAYER_ATTACK_STRONG,
                SoundCategory.PLAYERS,
                0.7f,
                0.78f);
    }

    private double smoothStep(double t) {
        double v = Math.max(0.0, Math.min(1.0, t));
        return v * v * (3.0 - 2.0 * v);
    }

    private double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }

    private void startInputDash(SkillSystemManager manager, Player player, Location castStart) {
        Vector dir = inputDirection(player);
        if (dir == null || dir.lengthSquared() <= 1.0E-6) {
            return;
        }

        dir.normalize();

        World world = player.getWorld();
        world.playSound(castStart, Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 0.35f, 1.65f);
        world.playSound(castStart, Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK, SoundCategory.PLAYERS, 0.55f, 1.25f);

        Vector finalDir = dir.clone();

        new BukkitRunnable() {
            int tick = 0;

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

                DashMoveResult moveResult = checkDashMove(player.getLocation(), finalDir, DASH_SPEED);
                Vector velocity = finalDir.clone().multiply(DASH_SPEED);

                if (moveResult == DashMoveResult.STEP_UP) {
                    velocity.setY(0.62);
                } else {
                    if (player.isOnGround()) {
                        velocity.setY(0.0);
                    } else if (shouldForceDownAfterDash(player, finalDir)) {
                        velocity.setY(DASH_DOWN_FORCE);
                    } else {
                        velocity.setY(player.getVelocity().getY());
                    }
                }

                player.setVelocity(velocity);

                Location fx = player.getLocation().clone().add(0.0, 0.35, 0.0);
                player.getWorld().spawnParticle(
                        Particle.DUST,
                        fx,
                        4,
                        0.22, 0.07, 0.22,
                        0.0,
                        DARK_CORE_DUST,
                        true);
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    private Vector inputDirection(Player player) {
        Input input = player.getCurrentInput();
        if (input == null) {
            return null;
        }

        int forwardAxis = 0;
        if (input.isForward() != input.isBackward()) {
            forwardAxis = input.isForward() ? 1 : -1;
        }

        int sideAxis = 0;
        if (input.isRight() != input.isLeft()) {
            sideAxis = input.isRight() ? 1 : -1;
        }

        if (forwardAxis == 0 && sideAxis == 0) {
            return null;
        }

        Vector forward = player.getLocation().getDirection();
        forward.setY(0.0);

        if (forward.lengthSquared() <= 1.0E-6) {
            forward = new Vector(0, 0, 1);
        } else {
            forward.normalize();
        }

        Vector right = new Vector(-forward.getZ(), 0.0, forward.getX()).normalize();

        Vector result = new Vector(0, 0, 0);

        if (forwardAxis != 0) {
            result.add(forward.clone().multiply(forwardAxis));
        }

        if (sideAxis != 0) {
            result.add(right.clone().multiply(sideAxis));
        }

        if (result.lengthSquared() <= 1.0E-6) {
            return null;
        }

        return result.normalize();
    }

    private boolean shouldForceDownAfterDash(Player player, Vector dir) {
        Location loc = player.getLocation();
        World world = loc.getWorld();

        if (world == null) {
            return false;
        }

        if (player.isOnGround()) {
            return false;
        }

        Location front = loc.clone().add(dir.clone().multiply(DASH_GROUND_CHECK_DISTANCE));
        Block frontFeet = world.getBlockAt(front);
        Block frontHead = world.getBlockAt(front.clone().add(0, 1, 0));

        if (!frontFeet.isPassable() || !frontHead.isPassable()) {
            return false;
        }

        return hasGroundWithin(player.getLocation(), 2.0);
    }

    private boolean hasGroundWithin(Location loc, double distanceDown) {
        World world = loc.getWorld();
        if (world == null) {
            return false;
        }

        int x = loc.getBlockX();
        int z = loc.getBlockZ();
        double footY = loc.getY();
        double minY = footY - distanceDown;
        int startY = loc.getBlockY();
        int endY = (int) Math.floor(minY) - 1;

        for (int y = startY; y >= endY; y--) {
            Block block = world.getBlockAt(x, y, z);

            for (BoundingBox box : block.getCollisionShape().getBoundingBoxes()) {
                double topY = y + box.getMaxY();

                if (topY <= footY && topY >= minY) {
                    return true;
                }
            }
        }

        return false;
    }

    private DashMoveResult checkDashMove(Location from, Vector dir, double dashSpeed) {
        World world = from.getWorld();
        if (world == null) {
            return DashMoveResult.BLOCKED;
        }

        double checkDistance = Math.max(0.55, Math.min(1.0, dashSpeed));
        Location check = from.clone().add(dir.clone().multiply(checkDistance));

        double currentFloorY = getFloorY(from);
        double targetFloorY = getFloorY(check);
        double heightDiff = targetFloorY - currentFloorY;

        if (heightDiff > 0.10 && heightDiff <= 1.15 && hasHeadRoom(world, check, targetFloorY)) {
            return DashMoveResult.STEP_UP;
        }

        return DashMoveResult.PASS;
    }

    private double getFloorY(Location loc) {
        World world = loc.getWorld();
        if (world == null) {
            return loc.getY();
        }

        int x = loc.getBlockX();
        int z = loc.getBlockZ();

        double best = Double.NEGATIVE_INFINITY;
        int baseY = loc.getBlockY();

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

    private record SlashScreenPoint(double x, double y) {
    }

    private enum DashMoveResult {
        PASS,
        STEP_UP,
        BLOCKED
    }
}
