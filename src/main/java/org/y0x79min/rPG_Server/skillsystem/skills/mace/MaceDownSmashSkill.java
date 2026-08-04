package org.y0x79min.rPG_Server.skillsystem.skills.mace;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class MaceDownSmashSkill implements ActiveSkill {

    public static final String ID = "normal.mace_down_smash";

    private static final int REQUIRED_LEVEL = 30;
    private static final String REQUIRED_DROP_MACE_ID = "normal.mace_whirl";
    private static final int REQUIRED_DROP_MACE_LEVEL = 10;

    // 테스트용 쿨타임
    private static final double TEST_COOLDOWN_SECONDS = 1.0;

    // 실제 적용용 쿨타임 후보:
    // 1레벨 8초 -> 10레벨 5초 -> 이후 5초 고정
    private static final double REAL_COOLDOWN_START = 8.0;
    private static final double REAL_COOLDOWN_MIN = 5.0;

    private static final double MANA_COST = 100.0;

    private static final int CAST_DELAY_TICKS = 0;
    private static final int RECOVERY_TICKS = 10;

    private static final double SHOCKWAVE_RADIUS = 3.0;
    private static final int MAX_TARGETS = 7;

    // 내려찍기 애니메이션
    private static final int SWING_TICKS = 13;
    private static final int HOLD_TICKS = 30;
    private static final double SWING_DEGREES = 90.0;

    // 기존 dropMaceSkill 기준:
    // 블럭 머리: X축만 더 길게
    private static final float HEAD_SCALE_X = 1.2f;
    private static final float HEAD_SCALE_Y = 1.2f;
    private static final float HEAD_SCALE_Z = 2.4f;

    private static final float HANDLE_SCALE_X = 1.6f;
    private static final float HANDLE_SCALE_Y = 2.8f;
    private static final float HANDLE_SCALE_Z = 1.6f;

    private static final double HANDLE_LENGTH = HANDLE_SCALE_Y;
    private static final double HEAD_LENGTH_ALONG_HANDLE = HEAD_SCALE_Y;

    private static final Color IMPACT_DUST_COLOR = Color.fromRGB(145, 145, 145);
    private static final Color IMPACT_LIGHT_COLOR = Color.fromRGB(230, 230, 230);
    private static final Color IMPACT_DARK_COLOR = Color.fromRGB(70, 70, 70);
    private static final AtomicInteger BLOCK_DAMAGE_SOURCE_ID = new AtomicInteger(20_000_000);

    private static final float GROUND_CRACK_PROGRESS = 0.99f;
    private static final long GROUND_CRACK_RESTORE_TICKS = 30L; // 1초

    private static final double SWING_VISUAL_LIFT_START_PROGRESS = 0.25; // 25% 회전 이후부터 위로 보정
    private static final double SWING_VISUAL_LIFT_MAX = -1.05;
    private static final double IMPACT_CENTER_BACK_SHIFT = -0.35;
    // 몸쪽으로 당기기, 내려찍기 진행도 몇 % 이후부터 당길지
    private static final double MACE_VISUAL_BACK_SHIFT_START_PROGRESS = 0.15;
    private static final double MACE_VISUAL_BACK_SHIFT = 0.55;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "메이스 다운 슬래시";
    }

    @Override
    public String description(int level) {
        int next = level + 1;

        return "§7거대한 철퇴를 전방으로 내려찍고, 충격 지점 반경 §f§l"
                + String.format(java.util.Locale.US, "%.1f", shockwaveRadius(level))
                + "블럭§7 내 적 §f§l최대 " + maxTargets(level)
                + "마리§7에게 §f§l" + (int) Math.round(damagePercent(level)) + "%§7의 피해를 줍니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(level))
                + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(level))
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초";
    }

    @Override
    public Map<String, Integer> requiredNormalSkillLevels() {
        return Map.of(REQUIRED_DROP_MACE_ID, REQUIRED_DROP_MACE_LEVEL);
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
    public int requiredPlayerLevel() {
        return REQUIRED_LEVEL;
    }

    @Override
    public double cooldownSeconds(int level) {
        return realCooldownSeconds(level);
    }

    private double realCooldownSeconds(int level) {
        int lv = Math.max(1, level);

        if (lv >= 10) {
            return REAL_COOLDOWN_MIN;
        }

        double progress = (lv - 1) / 9.0;
        return REAL_COOLDOWN_START - ((REAL_COOLDOWN_START - REAL_COOLDOWN_MIN) * progress);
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
        return true;
    }

    @Override
    public boolean lockMovementDuringRecovery() {
        return true;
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
        return 430.0 + Math.max(0, level - 1) * 20.0;
    }

    private double shockwaveRadius(int level) {
        return SHOCKWAVE_RADIUS;
    }

    private int maxTargets(int level) {
        return MAX_TARGETS;
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (player == null || !player.isOnline() || player.isDead())
            return false;

        if (state == null)
            return false;

        if (state.getLevel() < REQUIRED_LEVEL)
            return false;

        int dropMaceLevel = state.getNormalSkillLevels().getOrDefault(REQUIRED_DROP_MACE_ID, 1);
        return dropMaceLevel >= REQUIRED_DROP_MACE_LEVEL;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (!player.isOnline() || player.isDead())
            return false;

        String castKey = manager.nextCastKey(player);
        int swingTicks = SWING_TICKS;
        int holdTicks = HOLD_TICKS;

        Location pivot = getPivotLocation(player);
        Vector forward = getFlatForward(player);
        float yaw = player.getLocation().getYaw();

        FakeSmashMaceDisplay mace = spawnFakeMace(pivot, yaw);

        player.swingMainHand();

        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.PLAYERS,
                0.9f, 0.55f);
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.45f,
                1.7f);

        new BukkitRunnable() {
            int tick = 0;
            boolean impactDone = false;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || !mace.isValid()) {
                    mace.remove();
                    cancel();
                    return;
                }

                if (tick <= swingTicks) {
                    double rawProgress = tick / (double) swingTicks;

                    // 초반 느리고 후반 빠르게. 가속 내려찍기 느낌.
                    double progress = easeInCubic(rawProgress);

                    double angleRad = Math.toRadians(SWING_DEGREES) * progress;

                    MacePose pose = buildPose(pivot, forward, yaw, angleRad);
                    mace.update(pose);

                    spawnSwingTrail(player.getWorld(), pose, tick, progress);

                    if (tick == swingTicks && !impactDone) {
                        impactDone = true;

                        Location visualHitCenter = findImpactCenter(pose.headCenter());

                        // 충격파/데미지/금간 블럭/충격파 파티클만 플레이어 쪽으로 2칸 당김.
                        // 철퇴 디스플레이 자체는 그대로 둠.
                        Location shiftedImpactProbe = visualHitCenter.clone()
                                .subtract(forward.clone().normalize().multiply(IMPACT_CENTER_BACK_SHIFT));

                        Location impactCenter = findImpactCenter(shiftedImpactProbe);

                        doImpact(manager, player, impactCenter, level, castKey);
                    }

                    tick++;
                    return;
                }

                if (tick <= swingTicks + holdTicks) {
                    MacePose pose = buildPose(
                            pivot,
                            forward,
                            yaw,
                            Math.toRadians(SWING_DEGREES));
                    mace.update(pose);

                    if ((tick - swingTicks) % 3 == 0) {
                        player.getWorld().spawnParticle(
                                Particle.CRIT,
                                pose.headCenter().clone().add(0.0, 0.25, 0.0),
                                10,
                                0.25,
                                0.18,
                                0.25,
                                0.04);
                    }

                    tick++;
                    return;
                }

                mace.remove();
                cancel();
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);

        return true;
    }

    private Location getPivotLocation(Player player) {
        Location loc = player.getLocation().clone();
        loc.add(0.0, 2.25, 0.0);
        loc.setYaw(player.getLocation().getYaw());
        loc.setPitch(0.0f);
        return loc;
    }

    private Vector getFlatForward(Player player) {
        Vector forward = player.getLocation().getDirection().clone().setY(0.0);

        if (forward.lengthSquared() < 0.0001) {
            forward = new Vector(0.0, 0.0, 1.0);
        }

        return forward.normalize();
    }

    private MacePose buildPose(Location pivot, Vector forward, float yaw, double angleRad) {
        Vector up = new Vector(0.0, 1.0, 0.0);

        // 0도: 머리 위 수직
        // 110도: 전방 아래로 내려찍힘
        Vector shaftDir = up.clone().multiply(Math.cos(angleRad))
                .add(forward.clone().multiply(Math.sin(angleRad)));

        if (shaftDir.lengthSquared() < 0.0001) {
            shaftDir = up;
        } else {
            shaftDir.normalize();
        }

        Location handleCenter = pivot.clone()
                .add(shaftDir.clone().multiply(HANDLE_LENGTH * 0.5));

        Location headCenter = pivot.clone()
                .add(shaftDir.clone().multiply(HANDLE_LENGTH + (HEAD_LENGTH_ALONG_HANDLE * 0.5)));

        // 회전 각도는 유지하고, 내려찍는 진행도에 따라 철퇴 전체를 살짝 위로 보정.
        // 큰 철퇴가 110도 회전하면서 바닥 아래로 너무 깊게 들어가는 문제 방지.
        double yLift = swingVisualLift(angleRad);
        handleCenter.add(0.0, yLift, 0.0);
        headCenter.add(0.0, yLift, 0.0);

        double backShift = maceVisualBackShift(angleRad);
        Vector backOffset = forward.clone().normalize().multiply(-backShift);

        handleCenter.add(backOffset);
        headCenter.add(backOffset);

        handleCenter.setYaw(yaw);
        handleCenter.setPitch(0.0f);

        headCenter.setYaw(yaw);
        headCenter.setPitch(0.0f);

        // 엔티티 yaw가 먼저 적용된 뒤, 로컬 X축 기준으로 앞으로 기울임.
        Quaternionf rotation = new Quaternionf().rotateX((float) angleRad);

        return new MacePose(handleCenter, headCenter, yaw, rotation, shaftDir);
    }

    private double swingVisualLift(double angleRad) {
        double maxAngle = Math.toRadians(SWING_DEGREES);
        if (maxAngle <= 0.0001)
            return 0.0;

        double progress = Math.max(0.0, Math.min(1.0, angleRad / maxAngle));

        if (progress <= SWING_VISUAL_LIFT_START_PROGRESS) {
            return 0.0;
        }

        double t = (progress - SWING_VISUAL_LIFT_START_PROGRESS)
                / (1.0 - SWING_VISUAL_LIFT_START_PROGRESS);

        // 부드럽게 올라가게
        double eased = easeOut(t);

        return SWING_VISUAL_LIFT_MAX * eased;
    }

    private double maceVisualBackShift(double angleRad) {
        double maxAngle = Math.toRadians(SWING_DEGREES);
        if (maxAngle <= 0.0001)
            return 0.0;

        double progress = Math.max(0.0, Math.min(1.0, angleRad / maxAngle));

        if (progress <= MACE_VISUAL_BACK_SHIFT_START_PROGRESS) {
            return 0.0;
        }

        double t = (progress - MACE_VISUAL_BACK_SHIFT_START_PROGRESS)
                / (1.0 - MACE_VISUAL_BACK_SHIFT_START_PROGRESS);

        return MACE_VISUAL_BACK_SHIFT * easeOut(t);
    }

    private static Vector3f centeredTranslation(float scaleX, float scaleY, float scaleZ, Quaternionf rotation) {
        Vector3f half = new Vector3f(
                scaleX * 0.5f,
                scaleY * 0.5f,
                scaleZ * 0.5f);

        // 회전된 블럭 중심을 원점으로 맞추기 위해
        // half 벡터를 현재 회전값으로 돌린 뒤 음수로 보정
        new Quaternionf(rotation).transform(half);
        half.negate();

        return half;
    }

    private FakeSmashMaceDisplay spawnFakeMace(Location pivot, float yaw) {
        BlockData lodestone = Bukkit.createBlockData(Material.LODESTONE);

        BlockData endRod = Bukkit.createBlockData(Material.END_ROD);
        if (endRod instanceof Directional directional) {
            // 기존 충격 타격 코드처럼 엔드막대 방향을 뒤집어둠.
            directional.setFacing(BlockFace.DOWN);
            endRod = directional;
        }

        World world = pivot.getWorld();

        BlockDisplay head = (BlockDisplay) world.spawnEntity(pivot, EntityType.BLOCK_DISPLAY);
        head.setBlock(lodestone);
        head.setPersistent(false);
        head.setInterpolationDuration(1);
        head.setInterpolationDelay(0);
        head.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));

        BlockDisplay handle = (BlockDisplay) world.spawnEntity(pivot, EntityType.BLOCK_DISPLAY);
        handle.setBlock(endRod);
        handle.setPersistent(false);
        handle.setInterpolationDuration(1);
        handle.setInterpolationDelay(0);
        handle.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));

        FakeSmashMaceDisplay display = new FakeSmashMaceDisplay(head, handle);
        display.update(buildPose(pivot, yawToForward(yaw), yaw, 0.0));
        return display;
    }

    private Vector yawToForward(float yaw) {
        double rad = Math.toRadians(yaw);
        double x = -Math.sin(rad);
        double z = Math.cos(rad);

        Vector forward = new Vector(x, 0.0, z);

        if (forward.lengthSquared() < 0.0001) {
            return new Vector(0.0, 0.0, 1.0);
        }

        return forward.normalize();
    }

    private void spawnSwingTrail(World world, MacePose pose, int tick, double progress) {
        Location head = pose.headCenter();

        if (tick % 2 == 0) {
            world.spawnParticle(
                    Particle.CRIT,
                    head,
                    14,
                    0.22,
                    0.16,
                    0.22,
                    0.05);
        }

        world.spawnParticle(
                Particle.DUST,
                head.clone().subtract(pose.shaftDir().clone().multiply(0.55)),
                6,
                0.18,
                0.12,
                0.18,
                0.0,
                new Particle.DustOptions(IMPACT_LIGHT_COLOR, 1.15f + (float) progress * 0.55f));

        if (progress > 0.55) {
            world.spawnParticle(
                    Particle.CLOUD,
                    head,
                    8,
                    0.20,
                    0.12,
                    0.20,
                    0.04);
        }
    }

    private Location findImpactCenter(Location headCenter) {
        Location loc = headCenter.clone();
        World world = loc.getWorld();

        if (world == null)
            return loc;

        Location check = loc.clone().add(0.0, 1.5, 0.0);

        for (int i = 0; i < 3; i++) {
            Location below = check.clone().subtract(0.0, 1.0, 0.0);

            if (!below.getBlock().getType().isAir()) {
                Location ground = below.getBlock().getLocation().add(0.5, 1.0, 0.5);
                ground.setYaw(loc.getYaw());
                ground.setPitch(0.0f);
                return ground;
            }

            check.subtract(0.0, 1.0, 0.0);
        }

        loc.setY(Math.floor(loc.getY()));
        return loc;
    }

    private void doImpact(SkillSystemManager manager,
            Player player,
            Location center,
            int level,
            String castKey) {
        World world = center.getWorld();
        if (world == null)
            return;

        double radius = shockwaveRadius(level);

        world.playSound(center, Sound.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 1.2f, 0.55f);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.9f, 0.75f);
        world.playSound(center, Sound.ENTITY_IRON_GOLEM_ATTACK, SoundCategory.PLAYERS, 0.8f, 0.65f);

        world.spawnParticle(
                Particle.FLASH,
                center.clone().add(0.0, 0.35, 0.0),
                1,
                0.0,
                0.0,
                0.0,
                0.0,
                Color.fromRGB(230, 230, 230),
                true);

        spawnImpactDustPillar(center, level);
        spawnImpactBurst(center);

        // 바닥 블럭 금 가는 연출
        showCrackedGroundBlocks(manager, center, radius);

        startShockwaveAnimation(manager, world, center, radius);
        damageShockwaveTargets(manager, player, center, level, castKey, radius);
    }

    private void showCrackedGroundBlocks(SkillSystemManager manager, Location center, double radius) {
        World world = center.getWorld();
        if (world == null)
            return;

        List<CrackedBlockState> crackedBlocks = new ArrayList<>();

        int r = (int) Math.ceil(radius);

        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                double distSq = x * x + z * z;
                if (distSq > radius * radius)
                    continue;

                Location base = center.clone().add(x, 0.0, z);
                Block ground = findSurfaceGroundBlock(base);
                if (ground == null)
                    continue;
                if (ground.getType().isAir())
                    continue;
                if (!ground.getType().isSolid())
                    continue;

                // 중요:
                // 같은 sourceId로 여러 블럭에 sendBlockDamage를 보내면
                // 클라이언트에서 하나만 보이는 것처럼 덮일 수 있음.
                int sourceId = BLOCK_DAMAGE_SOURCE_ID.incrementAndGet();

                crackedBlocks.add(new CrackedBlockState(ground, sourceId));
            }
        }

        if (crackedBlocks.isEmpty())
            return;

        for (Player viewer : world.getPlayers()) {
            if (viewer.getLocation().distanceSquared(center) > 64 * 64)
                continue;

            for (CrackedBlockState state : crackedBlocks) {
                viewer.sendBlockDamage(
                        state.block().getLocation(),
                        GROUND_CRACK_PROGRESS,
                        state.sourceId());
            }
        }

        Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> {
            for (Player viewer : world.getPlayers()) {
                if (viewer.getLocation().distanceSquared(center) > 64 * 64)
                    continue;

                for (CrackedBlockState state : crackedBlocks) {
                    viewer.sendBlockDamage(
                            state.block().getLocation(),
                            0.0f,
                            state.sourceId());
                }
            }
        }, GROUND_CRACK_RESTORE_TICKS);
    }

    private Block findSurfaceGroundBlock(Location base) {
        World world = base.getWorld();
        if (world == null)
            return null;

        int x = base.getBlockX();
        int z = base.getBlockZ();
        int startY = base.getBlockY();

        // 충격 중심 근처 y 기준으로 위 2칸부터 아래 6칸까지 바닥 찾기
        for (int dy = 2; dy >= -6; dy--) {
            Block block = world.getBlockAt(x, startY + dy, z);

            if (!block.getType().isAir() && block.getType().isSolid()) {
                return block;
            }
        }

        return null;
    }

    private List<LivingEntity> damageShockwaveTargets(SkillSystemManager manager,
            Player player,
            Location center,
            int level,
            String castKey,
            double radius) {

        List<LivingEntity> targets = new ArrayList<>(manager.findSkillTargets(player, center, radius));
        targets.sort(Comparator
                .comparingDouble(le -> le.getLocation().add(0.0, le.getHeight() * 0.5, 0.0).distanceSquared(center)));

        int damaged = 0;
        List<LivingEntity> damagedTargets = new ArrayList<>();

        for (LivingEntity target : targets) {
            if (target == null || !target.isValid() || target.isDead())
                continue;
            if (damaged >= maxTargets(level))
                break;

            Location body = target.getLocation().add(0.0, target.getHeight() * 0.5, 0.0);
            if (body.distanceSquared(center) > radius * radius)
                continue;

            manager.applySkillDamage(
                    player,
                    target,
                    damagePercent(level),
                    castKey,
                    id());

            damaged++;
            damagedTargets.add(target);
        }

        return damagedTargets;
    }

    private void spawnImpactDustPillar(Location center, int level) {
        if (center.getWorld() == null)
            return;

        BlockData blockData = getImpactBlockData(center);
        int count = Math.min(360, 170 + Math.max(0, level - 1) * 4);

        center.getWorld().spawnParticle(
                Particle.DUST_PILLAR,
                center.clone().add(0.0, 0.8, 0.0),
                count,
                1.6,
                0.75,
                1.6,
                0.12,
                blockData);
    }

    private void spawnImpactBurst(Location center) {
        World world = center.getWorld();
        if (world == null)
            return;

        world.spawnParticle(
                Particle.CLOUD,
                center.clone().add(0.0, 0.12, 0.0),
                120,
                1.7,
                0.10,
                1.7,
                0.16);

        world.spawnParticle(
                Particle.CRIT,
                center.clone().add(0.0, 0.25, 0.0),
                70,
                1.35,
                0.20,
                1.35,
                0.06);

        world.spawnParticle(
                Particle.DUST,
                center.clone().add(0.0, 0.18, 0.0),
                55,
                1.15,
                0.08,
                1.15,
                0.0,
                new Particle.DustOptions(IMPACT_DARK_COLOR, 1.45f));
    }

    private void startShockwaveAnimation(SkillSystemManager manager,
            World world,
            Location center,
            double radius) {
        new BukkitRunnable() {
            int tick = 0;
            final int maxTick = 8;

            @Override
            public void run() {
                if (tick > maxTick) {
                    cancel();
                    return;
                }

                double progress = tick / (double) maxTick;
                double currentRadius = radius * easeOut(progress);

                drawGroundShockCircle(world, center, currentRadius, tick);

                if (tick == 2 || tick == 5) {
                    world.playSound(center, Sound.BLOCK_DRIPSTONE_BLOCK_BREAK, SoundCategory.PLAYERS, 0.65f, 0.75f);
                }

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    private void drawGroundShockCircle(World world, Location center, double radius, int tick) {
        if (radius <= 0.05)
            return;

        int points = Math.max(24, (int) Math.ceil(radius * 18.0));

        for (int i = 0; i < points; i++) {
            if ((i + tick) % 2 != 0)
                continue;

            double a = Math.PI * 2.0 * i / points;
            double x = Math.cos(a) * radius;
            double z = Math.sin(a) * radius;

            Location loc = center.clone().add(x, 0.07, z);

            world.spawnParticle(
                    Particle.CLOUD,
                    loc,
                    2,
                    0.035,
                    0.015,
                    0.035,
                    0.018);

            world.spawnParticle(
                    Particle.DUST,
                    loc,
                    1,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    new Particle.DustOptions(IMPACT_DUST_COLOR, 1.35f));

            if (i % 5 == 0) {
                world.spawnParticle(
                        Particle.CRIT,
                        loc.clone().add(0.0, 0.05, 0.0),
                        1,
                        0.02,
                        0.02,
                        0.02,
                        0.0);
            }
        }

        // 안쪽 균열 느낌
        for (double r = 0.7; r < radius; r += 0.75) {
            int innerPoints = Math.max(10, (int) Math.ceil(r * 8.0));

            for (int i = 0; i < innerPoints; i += 3) {
                double a = Math.PI * 2.0 * i / innerPoints + tick * 0.05;
                double x = Math.cos(a) * r;
                double z = Math.sin(a) * r;

                world.spawnParticle(
                        Particle.DUST,
                        center.clone().add(x, 0.055, z),
                        1,
                        0.0,
                        0.0,
                        0.0,
                        0.0,
                        new Particle.DustOptions(IMPACT_DARK_COLOR, 1.1f));
            }
        }
    }

    private BlockData getImpactBlockData(Location center) {
        Location check = center.clone().subtract(0.0, 0.25, 0.0);

        for (int i = 0; i < 7; i++) {
            Material type = check.getBlock().getType();

            if (!type.isAir()) {
                return check.getBlock().getBlockData();
            }

            check.subtract(0.0, 1.0, 0.0);
        }

        return Material.STONE.createBlockData();
    }

    private double easeInCubic(double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        return t * t * t;
    }

    private double easeOut(double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        return 1.0 - Math.pow(1.0 - t, 2.0);
    }

    private record MacePose(
            Location handleCenter,
            Location headCenter,
            float yaw,
            Quaternionf rotation,
            Vector shaftDir) {
    }

    private static final class FakeSmashMaceDisplay {
        private final BlockDisplay head;
        private final BlockDisplay handle;

        private FakeSmashMaceDisplay(BlockDisplay head, BlockDisplay handle) {
            this.head = head;
            this.handle = handle;
        }

        private boolean isValid() {
            return head != null && head.isValid()
                    && handle != null && handle.isValid();
        }

        private void update(MacePose pose) {
            if (pose == null)
                return;

            if (handle != null && handle.isValid()) {
                Location loc = pose.handleCenter().clone();
                loc.setYaw(pose.yaw());
                loc.setPitch(0.0f);

                handle.teleport(loc);

                Quaternionf handleRotation = new Quaternionf(pose.rotation());

                handle.setTransformation(new Transformation(
                        centeredTranslation(HANDLE_SCALE_X, HANDLE_SCALE_Y, HANDLE_SCALE_Z, handleRotation),
                        handleRotation,
                        new Vector3f(
                                HANDLE_SCALE_X,
                                HANDLE_SCALE_Y,
                                HANDLE_SCALE_Z),
                        new Quaternionf()));
            }

            if (head != null && head.isValid()) {
                Location loc = pose.headCenter().clone();
                loc.setYaw(pose.yaw());
                loc.setPitch(0.0f);

                head.teleport(loc);

                Quaternionf headRotation = new Quaternionf(pose.rotation());

                head.setTransformation(new Transformation(
                        centeredTranslation(HEAD_SCALE_X, HEAD_SCALE_Y, HEAD_SCALE_Z, headRotation),
                        headRotation,
                        new Vector3f(
                                HEAD_SCALE_X,
                                HEAD_SCALE_Y,
                                HEAD_SCALE_Z),
                        new Quaternionf()));
            }
        }

        private void remove() {
            if (head != null && head.isValid()) {
                head.remove();
            }

            if (handle != null && handle.isValid()) {
                handle.remove();
            }
        }
    }

    private record CrackedBlockState(
            Block block,
            int sourceId) {
    }
}
