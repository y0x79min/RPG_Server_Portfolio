package org.y0x79min.rPG_Server.skillsystem.skills.mace;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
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

public class ThunderMaceSkill implements ActiveSkill {

    public static final String ID = "normal.mace.second.thunder_mace";

    private static final String REQUIRED_MACE_DOWN_SMASH_ID = "normal.mace_down_smash";
    private static final int REQUIRED_MACE_DOWN_SMASH_LEVEL = 5;
    private static final int REQUIRED_PLAYER_LEVEL = 40;

    private static final double MANA_COST = 120.0;
    private static final int CAST_DELAY_TICKS = 4;
    private static final int RECOVERY_TICKS = 8;

    private static final double MAX_RANGE = 10.0;
    private static final double THROW_SPEED = 0.85;
    private static final int IMPACT_HOLD_TICKS = 10;
    private static final double DIRECT_HIT_DAMAGE_PERCENT = 100.0;
    static final double IMPACT_RADIUS = 6.0;
    static final int MAX_TARGETS = 6;

    private static final float HEAD_SCALE_X = 0.70f;
    private static final float HEAD_SCALE_Y = 0.50f;
    private static final float HEAD_SCALE_Z = 0.50f;

    private static final float HANDLE_SCALE_X = 0.68f;
    private static final float HANDLE_SCALE_Y = 0.85f;
    private static final float HANDLE_SCALE_Z = 0.68f;

    private static final double HANDLE_LENGTH = HANDLE_SCALE_Y;
    private static final double HEAD_FRONT_OFFSET = HANDLE_LENGTH * 0.5 + 0.32;
    private static final double HANDLE_BACK_OFFSET = 0.22;

    private static final Particle.DustOptions THUNDER_DUST = new Particle.DustOptions(Color.fromRGB(255, 225, 45),
            1.25f);
    private static final Particle.DustOptions THUNDER_CORE_DUST = new Particle.DustOptions(Color.fromRGB(255, 255, 120),
            1.6f);

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "썬더 메이스";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        return "§7시선 방향으로 번개를 머금은 철퇴를 §f§l"
                + String.format(Locale.US, "%.1f", MAX_RANGE) + "칸§7까지 던집니다."
                + "\n§7직격 피해량: §f§l" + (int) DIRECT_HIT_DAMAGE_PERCENT + "%"
                + "\n§7반경 §f§l" + String.format(Locale.US, "%.1f", IMPACT_RADIUS) + "칸§7 내 적 최대 §f§l"
                + MAX_TARGETS + "마리§7를 공격합니다."
                + "\n§7폭발 피해량: §f§l" + formatPercent(damagePercent(level))
                + "%§7, 총 §f§l2회"
                + "\n§e쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(level))
                + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(level))
                + "\n§c다음레벨:"
                + "\n§7폭발 피해량: §f§l" + formatPercent(damagePercent(next))
                + "%§7, 총 §f§l2회"
                + "\n§e쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(next)) + "초";
    }

    private String formatPercent(double value) {
        return value == Math.rint(value)
                ? Integer.toString((int) Math.round(value))
                : String.format(Locale.US, "%.1f", value);
    }

    @Override
    public Map<String, Integer> requiredNormalSkillLevels() {
        return Map.of(REQUIRED_MACE_DOWN_SMASH_ID, REQUIRED_MACE_DOWN_SMASH_LEVEL);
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
        return REQUIRED_PLAYER_LEVEL;
    }

    @Override
    public double cooldownSeconds(int level) {
        int lv = Math.max(1, level);
        if (lv >= 10) {
            return 12.0;
        }
        double progress = (lv - 1) / 9.0;
        return 15.0 - (3.0 * progress);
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
        return 225.0 + Math.max(0, level - 1) * 3.5;
    }

    private double splitImpactDamagePercent(int level) {
        return damagePercent(level);
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (player == null || !player.isOnline() || player.isDead()) {
            return false;
        }
        if (!isHoldingMace(player)) {
            player.sendMessage("§c철퇴를 들고 있어야 사용할 수 있습니다.");
            player.getWorld().playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f,
                    0.7f);
            return false;
        }
        return true;
    }

    @Override
    public void onCastStart(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (player == null || !player.isOnline()) {
            return;
        }

        player.swingMainHand();
        player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 0.45f,
                1.75f);

        final int particleStopTick = Math.max(0, CAST_DELAY_TICKS - 3);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || tick >= CAST_DELAY_TICKS) {
                    cancel();
                    return;
                }

                // 마지막 3틱은 손 파티클 생성 안 함
                if (tick < particleStopTick) {
                    Location hand = handChargeLocation(player);
                    World world = hand.getWorld();

                    if (world != null) {
                        // 기존 DUST 6개 -> 2개로 감소
                        world.spawnParticle(
                                Particle.DUST,
                                hand,
                                2,
                                0.08,
                                0.08,
                                0.08,
                                0.0,
                                THUNDER_DUST,
                                true);

                        // 기존 ELECTRIC_SPARK 4개 -> 1개로 감소
                        world.spawnParticle(
                                Particle.ELECTRIC_SPARK,
                                hand,
                                1,
                                0.10,
                                0.10,
                                0.10,
                                0.012);
                    }
                }

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (player == null || !player.isOnline() || player.isDead() || !isHoldingMace(player)) {
            return false;
        }

        World world = player.getWorld();
        Vector rawDirection = player.getEyeLocation().getDirection();
        final Vector direction = (rawDirection.lengthSquared() < 0.0001
                ? player.getLocation().getDirection()
                : rawDirection).normalize();

        Vector right = new Vector(-direction.getZ(), 0.0, direction.getX());
        if (right.lengthSquared() < 0.0001) {
            double yawRad = Math.toRadians(player.getLocation().getYaw());
            right = new Vector(-Math.cos(yawRad), 0.0, -Math.sin(yawRad));
        }
        right.normalize();

        Location start = player.getEyeLocation().clone()
                .add(direction.clone().multiply(0.72))
                .add(right.clone().multiply(0.48))
                .add(0.0, -0.34, 0.0);

        String castKey = manager.nextCastKey(player);
        ThrownMaceDisplay mace = spawnThrownMace(start, direction);

        player.swingMainHand();
        world.playSound(start, Sound.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 0.75f, 0.8f);
        world.playSound(start, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.PLAYERS, 0.25f, 1.85f);

        new BukkitRunnable() {
            int ticks = 0;
            double traveled = 0.0;
            Location current = start.clone();
            boolean finished = false;

            @Override
            public void run() {
                if (finished) {
                    cancel();
                    return;
                }
                if (!player.isOnline() || player.isDead() || !mace.isValid()) {
                    mace.remove();
                    cancel();
                    return;
                }

                ticks++;
                current.add(direction.clone().multiply(THROW_SPEED));
                traveled += THROW_SPEED;
                mace.update(current, direction);
                spawnFlyingThunderTrail(world, current);

                LivingEntity directHit = findDirectHit(manager, player, current);
                if (directHit != null) {
                    manager.applySkillDamage(player, directHit, DIRECT_HIT_DAMAGE_PERCENT, castKey, id());

                    Location impactPoint = current.clone();

                    impact(
                            manager,
                            player,
                            level,
                            castKey,
                            mace,
                            impactPoint,
                            direction);

                    finished = true;
                    cancel();
                    return;
                }

                if (traveled >= MAX_RANGE || !isPassable(current)) {
                    impact(manager, player, level, castKey, mace, current.clone(), direction);
                    finished = true;
                    cancel();
                }
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);

        return true;
    }

    private boolean isHoldingMace(Player player) {
        return player != null && player.getInventory().getItemInMainHand().getType() == Material.MACE;
    }

    private Location handChargeLocation(Player player) {
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        Vector right = new Vector(-dir.getZ(), 0.0, dir.getX());
        if (right.lengthSquared() > 0.0001) {
            right.normalize();
        }
        return eye.clone().add(dir.multiply(0.75)).add(right.multiply(0.28)).add(0.0, -0.36, 0.0);
    }

    private ThrownMaceDisplay spawnThrownMace(Location loc, Vector direction) {
        World world = loc.getWorld();

        BlockData lodestone = Bukkit.createBlockData(Material.LODESTONE);
        BlockData endRod = Bukkit.createBlockData(Material.END_ROD);
        if (endRod instanceof Directional directional) {
            directional.setFacing(BlockFace.DOWN);
            endRod = directional;
        }

        BlockDisplay head = (BlockDisplay) world.spawnEntity(loc, EntityType.BLOCK_DISPLAY);
        head.setBlock(lodestone);
        head.setPersistent(false);
        head.setInterpolationDuration(1);
        head.setInterpolationDelay(0);
        head.setBrightness(new Display.Brightness(15, 15));

        BlockDisplay handle = (BlockDisplay) world.spawnEntity(loc, EntityType.BLOCK_DISPLAY);
        handle.setBlock(endRod);
        handle.setPersistent(false);
        handle.setInterpolationDuration(1);
        handle.setInterpolationDelay(0);
        handle.setBrightness(new Display.Brightness(15, 15));

        ThrownMaceDisplay mace = new ThrownMaceDisplay(head, handle);
        mace.update(loc, direction);
        return mace;
    }

    private void spawnFlyingThunderTrail(World world, Location loc) {
        Location p = loc.clone().add(0.0, 0.08, 0.0);

        // 매틱마다 너무 많이 생기지 않게 확률로 줄임
        if (Math.random() < 0.45) {
            world.spawnParticle(
                    Particle.ELECTRIC_SPARK,
                    p,
                    1,
                    0.025,
                    0.025,
                    0.025,
                    0.015);
        }

        // 노란 더스트도 약하게만 남김
        if (Math.random() < 0.30) {
            world.spawnParticle(
                    Particle.DUST,
                    p,
                    1,
                    0.015,
                    0.015,
                    0.015,
                    0.0,
                    THUNDER_DUST,
                    true);
        }
    }

    private LivingEntity findDirectHit(SkillSystemManager manager, Player player, Location loc) {
        List<LivingEntity> targets = manager.findSkillTargets(player, loc, 1.0);
        targets.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(loc)));

        Vector point = loc.toVector();
        for (LivingEntity target : targets) {
            if (target.getBoundingBox().expand(0.35, 0.35, 0.35).contains(point)) {
                return target;
            }
        }
        return targets.isEmpty() ? null : targets.get(0);
    }

    private void impact(SkillSystemManager manager, Player player, int level, String castKey,
            ThrownMaceDisplay mace, Location impact, Vector direction) {
        World world = impact.getWorld();
        if (world == null) {
            mace.remove();
            return;
        }

        mace.update(impact, direction);
        world.strikeLightningEffect(impact);
        // world.playSound(impact, Sound.ENTITY_LIGHTNING_BOLT_IMPACT,
        // SoundCategory.PLAYERS, 0.9f, 1.25f);
        world.playSound(impact, Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 0.65f, 1.55f);
        spawnThunderImpactFx(world, impact);

        List<LivingEntity> targets = manager.findSkillTargets(player, impact, IMPACT_RADIUS);
        targets.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(impact)));
        double splitDamage = splitImpactDamagePercent(level);
        for (int i = 0; i < Math.min(targets.size(), MAX_TARGETS); i++) {
            LivingEntity target = targets.get(i);
            manager.applySkillDamage(player, target, splitDamage, castKey + ".impact." + i, id());
            manager.applySkillDamage(player, target, splitDamage, castKey + ".lightning." + i, id());
        }

        Bukkit.getScheduler().runTaskLater(manager.getPlugin(), () -> {
            ActiveSkill enhancementRaw = manager.getActiveSkill(ThunderMaceElectricEnhancementSkill.ID);
            if (enhancementRaw instanceof ThunderMaceElectricEnhancementSkill enhancement
                    && enhancement.retainAtRemovalTime(manager, player, mace, impact, castKey)) {
                return;
            }
            mace.remove();
        }, IMPACT_HOLD_TICKS);
    }

    private void spawnThunderImpactFx(World world, Location center) {
        Location core = center.clone().add(0.0, 0.65, 0.0);

        world.spawnParticle(Particle.ELECTRIC_SPARK, core, 18, 0.18, 0.18, 0.18, 0.10);
        world.spawnParticle(Particle.DUST, core, 18, 0.14, 0.14, 0.14, 0.0, THUNDER_CORE_DUST, true);

        int sparks = 10;
        double goldenAngle = Math.PI * (3.0 - Math.sqrt(5.0));
        for (int i = 0; i < sparks; i++) {
            double y = 1.0 - (2.0 * (i + 0.5) / sparks);
            double horizontal = Math.sqrt(Math.max(0.0, 1.0 - y * y));
            double angle = i * goldenAngle;

            Vector direction = new Vector(
                    Math.cos(angle) * horizontal,
                    y,
                    Math.sin(angle) * horizontal).normalize();

            double length = IMPACT_RADIUS * (0.68 + (i % 3) * 0.11);
            drawYellowSparkLine(world, core, direction, length);

            Location tip = core.clone().add(direction.clone().multiply(length));
            world.spawnParticle(Particle.ELECTRIC_SPARK, tip, 0,
                    direction.getX() * 0.45,
                    direction.getY() * 0.45,
                    direction.getZ() * 0.45,
                    1.0);
        }
    }

    private void drawYellowSparkLine(World world, Location from, Vector direction, double length) {
        Vector normalized = direction.clone().normalize();
        int steps = Math.max(4, (int) Math.ceil(length / 0.32));

        for (int i = 0; i <= steps; i++) {
            double progress = i / (double) steps;
            Location point = from.clone().add(normalized.clone().multiply(length * progress));

            world.spawnParticle(Particle.DUST, point, 1, 0.018, 0.018, 0.018, 0.0, THUNDER_DUST, true);
            if (i % 2 == 0) {
                world.spawnParticle(Particle.ELECTRIC_SPARK, point, 0,
                        normalized.getX() * 0.22,
                        normalized.getY() * 0.22,
                        normalized.getZ() * 0.22,
                        0.8);
            }
        }
    }

    private boolean isPassable(Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return false;
        }

        Block block = loc.getBlock();
        Material type = block.getType();
        if (type == Material.AIR || type == Material.CAVE_AIR || type == Material.VOID_AIR) {
            return true;
        }
        if (type == Material.WATER || type == Material.LAVA || type == Material.LIGHT) {
            return true;
        }

        BlockData data = block.getBlockData();
        if (data instanceof Waterlogged waterlogged && waterlogged.isWaterlogged()) {
            return true;
        }
        if (block.isPassable()) {
            return true;
        }
        return block.getCollisionShape().getBoundingBoxes().isEmpty();
    }

    private static float yawFromDirection(Vector dir) {
        if (dir == null || dir.lengthSquared() < 0.0001) {
            return 0.0f;
        }
        Vector n = dir.clone().normalize();
        return (float) Math.toDegrees(Math.atan2(-n.getX(), n.getZ()));
    }

    private static float pitchFromDirection(Vector dir) {
        if (dir == null || dir.lengthSquared() < 0.0001) {
            return 0.0f;
        }
        Vector n = dir.clone().normalize();
        return (float) Math.toDegrees(-Math.asin(n.getY()));
    }

    private static Vector3f centeredTranslation(float scaleX, float scaleY, float scaleZ, Quaternionf rotation) {
        Vector3f half = new Vector3f(
                scaleX * 0.5f,
                scaleY * 0.5f,
                scaleZ * 0.5f);

        new Quaternionf(rotation).transform(half);
        half.negate();

        return half;
    }

    static final class ThrownMaceDisplay {
        private final BlockDisplay head;
        private final BlockDisplay handle;

        private ThrownMaceDisplay(BlockDisplay head, BlockDisplay handle) {
            this.head = head;
            this.handle = handle;
        }

        boolean isValid() {
            return head != null && head.isValid()
                    && handle != null && handle.isValid();
        }

        private void update(Location center, Vector direction) {
            Vector dir = direction == null || direction.lengthSquared() < 0.0001
                    ? new Vector(0.0, 0.0, 1.0)
                    : direction.clone().normalize();

            Location handleCenter = center.clone().subtract(dir.clone().multiply(HANDLE_BACK_OFFSET));
            Location headCenter = center.clone().add(dir.clone().multiply(HEAD_FRONT_OFFSET));
            float yaw = yawFromDirection(dir);
            float pitch = pitchFromDirection(dir);
            handleCenter.setYaw(yaw);
            handleCenter.setPitch(pitch);
            headCenter.setYaw(yaw);
            headCenter.setPitch(pitch);

            Quaternionf flatRotation = new Quaternionf().rotateX((float) Math.toRadians(90.0));

            if (handle != null && handle.isValid()) {
                handle.teleport(handleCenter);
                Quaternionf handleRotation = new Quaternionf(flatRotation);
                handle.setTransformation(new Transformation(
                        centeredTranslation(HANDLE_SCALE_X, HANDLE_SCALE_Y, HANDLE_SCALE_Z, handleRotation),
                        handleRotation,
                        new Vector3f(HANDLE_SCALE_X, HANDLE_SCALE_Y, HANDLE_SCALE_Z),
                        new Quaternionf()));
            }

            if (head != null && head.isValid()) {
                head.teleport(headCenter);
                Quaternionf headRotation = new Quaternionf(flatRotation);
                head.setTransformation(new Transformation(
                        centeredTranslation(HEAD_SCALE_X, HEAD_SCALE_Y, HEAD_SCALE_Z, headRotation),
                        headRotation,
                        new Vector3f(HEAD_SCALE_X, HEAD_SCALE_Y, HEAD_SCALE_Z),
                        new Quaternionf()));
            }
        }

        void setElectricGlow() {
            if (head != null && head.isValid()) {
                head.setGlowing(true);
                head.setGlowColorOverride(Color.YELLOW);
            }
            if (handle != null && handle.isValid()) {
                handle.setGlowing(true);
                handle.setGlowColorOverride(Color.YELLOW);
            }
        }

        void remove() {
            if (head != null && head.isValid()) {
                head.remove();
            }
            if (handle != null && handle.isValid()) {
                handle.remove();
            }
        }
    }
}
