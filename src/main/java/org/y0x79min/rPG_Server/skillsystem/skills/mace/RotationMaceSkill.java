package org.y0x79min.rPG_Server.skillsystem.skills.mace;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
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

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class RotationMaceSkill implements ActiveSkill {

    private static final String ID = "normal.mace_rotation";
    private static final String DISPLAY_NAME = "로테이션 메이스";

    private static final int REQUIRED_LEVEL = 22;
    private static final double MANA_COST = 100.0;

    private static final int DURATION_TICKS = 20 * 2; // 5초
    private static final int DAMAGE_INTERVAL_TICKS = 5; // 0.5초마다
    private static final double DAMAGE_RADIUS = 4.0;
    private static final int MAX_TARGETS = 5;
    private static final int TOTAL_DAMAGE_PULSES = DURATION_TICKS / DAMAGE_INTERVAL_TICKS;
    private static final double ELECTRIC_RADIUS_MULTIPLIER = 1.30;
    private static final double ELECTRIC_TARGET_RADIUS_MULTIPLIER = 1.58;
    private static final int ELECTRIC_PULSE_INTERVAL = 2;
    private static final double ELECTRIC_VERTICAL_LIMIT = 2.0;
    private static final int ELECTRIC_INNER_MAX_TARGETS = 5;
    private static final int ELECTRIC_OUTER_MAX_TARGETS = 5;
    private static final double ELECTRIC_PULL_TARGET_RADIUS_RATIO = 0.70;

    private static final double ORBIT_RADIUS = 2.0;
    private static final double ORBIT_HEIGHT = 0.8;
    private static final double ROTATION_DEGREES_PER_TICK = 18.0; // 1초에 한 바퀴

    // dropMaceSkill의 철퇴를 절반 크기 느낌으로 줄이고, 손잡이는 길게 유지
    private static final float HEAD_SCALE_X = 0.70f;
    private static final float HEAD_SCALE_Y = 0.50f;
    private static final float HEAD_SCALE_Z = 0.50f;

    private static final float HANDLE_SCALE_X = 0.68f;
    private static final float HANDLE_SCALE_Y = 0.85f;
    private static final float HANDLE_SCALE_Z = 0.68f;

    private static final double HANDLE_LENGTH = HANDLE_SCALE_Y;
    private static final double HEAD_FRONT_OFFSET = HANDLE_LENGTH * 0.5 + 0.32;
    private static final double HANDLE_BACK_OFFSET = 0.22;

    private static final Particle.DustOptions RING_DUST = new Particle.DustOptions(Color.fromRGB(210, 210, 210), 1.05f);
    private static final Particle.DustOptions ELECTRIC_DUST = new Particle.DustOptions(Color.fromRGB(255, 220, 65),
            1.05f);
    private static final Particle.DustOptions ELECTRIC_CORE_DUST = new Particle.DustOptions(
            Color.fromRGB(255, 250, 145), 1.25f);

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return DISPLAY_NAME;
    }

    @Override
    public String description(int level) {
        int next = level + 1;

        return "§7철퇴 §f§l4개§7를 몸 주변에 눕혀 소환하고 §f§l" + DURATION_TICKS / 20 + "초§7 동안 빠르게 공전시킵니다."
                + "\n§7주변 적 최대 §f§l" + MAX_TARGETS + "마리§7를 공격합니다."
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(level))
                + "%§7, 총 §f§l" + TOTAL_DAMAGE_PULSES + "회"
                + "\n§7로테이션 메이스: 전기 부여 활성화 중에는 범위가 넓어지고 번개가 추가됩니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(level))
                + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(level))
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next))
                + "%§7, 총 §f§l" + TOTAL_DAMAGE_PULSES + "회"
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.MACE;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.FIRST;
    }

    @Override
    public int requiredPlayerLevel() {
        return REQUIRED_LEVEL;
    }

    @Override
    public double cooldownSeconds(int level) {
        int safeLevel = Math.min(10, Math.max(1, level));
        return 15.0 - (safeLevel - 1) * (3.0 / 9.0);
    }

    @Override
    public double manaCost(int level) {
        return MANA_COST;
    }

    @Override
    public int castDelayTicks(int level) {
        return 0;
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
    public boolean lockSkillUseDuringCast() {
        return true;
    }

    @Override
    public boolean lockSkillUseDuringRecovery() {
        return false;
    }

    @Override
    public double damagePercent(int level) {
        return 100.0 + Math.max(0, level - 1) * 5.0;
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return player != null && player.isOnline() && !player.isDead() && isHoldingMace(player);
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (player == null || !player.isOnline() || player.isDead() || !isHoldingMace(player)) {
            return false;
        }

        World world = player.getWorld();
        String castKey = manager.nextCastKey(player);
        int electricLevel = manager.getEnabledMaceElectricLevel(player);
        List<FakeOrbitMaceDisplay> maces = spawnOrbitMaces(player, electricLevel);

        player.swingMainHand();
        world.playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.55f, 1.65f);
        world.playSound(player.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.75f, 0.85f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || !isHoldingMace(player)
                        || maces.stream().anyMatch(mace -> !mace.isValid())) {
                    removeAll(maces);
                    cancel();
                    return;
                }

                if (tick >= DURATION_TICKS) {
                    removeAll(maces);
                    player.getWorld().playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE,
                            SoundCategory.PLAYERS, 0.35f, 1.85f);
                    cancel();
                    return;
                }

                updateOrbitDisplays(player, maces, tick, electricLevel);

                if (tick % DAMAGE_INTERVAL_TICKS == 0) {
                    damagePulse(manager, player, level, castKey + "." + tick, electricLevel,
                            tick / DAMAGE_INTERVAL_TICKS, castKey + ".rotation_electric");
                }

                spawnOrbitTrail(player, tick, electricLevel);

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);

        return true;
    }

    private boolean isHoldingMace(Player player) {
        return player != null
                && player.getInventory().getItemInMainHand().getType() == Material.MACE;
    }

    private List<FakeOrbitMaceDisplay> spawnOrbitMaces(Player player, int electricLevel) {
        List<FakeOrbitMaceDisplay> list = new ArrayList<>(4);
        Location base = orbitCenter(player);

        for (int i = 0; i < 4; i++) {
            list.add(spawnFakeMace(base, electricLevel > 0));
        }

        updateOrbitDisplays(player, list, 0, electricLevel);
        return list;
    }

    private FakeOrbitMaceDisplay spawnFakeMace(Location loc, boolean electric) {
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
        if (electric) {
            head.setGlowing(true);
            head.setGlowColorOverride(Color.YELLOW);
        }

        BlockDisplay handle = (BlockDisplay) world.spawnEntity(loc, EntityType.BLOCK_DISPLAY);
        handle.setBlock(endRod);
        handle.setPersistent(false);
        handle.setInterpolationDuration(1);
        handle.setInterpolationDelay(0);
        handle.setBrightness(new Display.Brightness(15, 15));
        if (electric) {
            handle.setGlowing(true);
            handle.setGlowColorOverride(Color.YELLOW);
        }

        return new FakeOrbitMaceDisplay(head, handle);
    }

    private void updateOrbitDisplays(Player player, List<FakeOrbitMaceDisplay> maces, int tick, int electricLevel) {
        Location center = orbitCenter(player);
        double currentOrbitRadius = orbitRadius(electricLevel);

        double baseAngle = Math.toRadians(tick * ROTATION_DEGREES_PER_TICK);

        for (int i = 0; i < maces.size(); i++) {
            double angle = baseAngle + (Math.PI * 0.5 * i);

            Vector radial = new Vector(Math.cos(angle), 0.0, Math.sin(angle));
            Vector tangent = new Vector(-Math.sin(angle), 0.0, Math.cos(angle)).normalize();

            Location orbitPoint = center.clone().add(radial.clone().multiply(currentOrbitRadius));
            float yaw = yawFromDirection(tangent);

            Location handleCenter = orbitPoint.clone().subtract(tangent.clone().multiply(HANDLE_BACK_OFFSET));
            Location headCenter = orbitPoint.clone().add(tangent.clone().multiply(HEAD_FRONT_OFFSET));

            handleCenter.setYaw(yaw);
            handleCenter.setPitch(0.0f);
            headCenter.setYaw(yaw);
            headCenter.setPitch(0.0f);

            // X축 90도 회전 = 세워진 end_rod/망치를 눕혀서 훌라후프 평면으로 돌림.
            Quaternionf flatRotation = new Quaternionf().rotateX((float) Math.toRadians(90.0));

            maces.get(i).update(handleCenter, headCenter, flatRotation);
        }
    }

    private Location orbitCenter(Player player) {
        Location loc = player.getLocation().clone();
        loc.add(0.0, ORBIT_HEIGHT, 0.0);
        loc.setPitch(0.0f);
        return loc;
    }

    private float yawFromDirection(Vector dir) {
        if (dir == null || dir.lengthSquared() < 0.0001) {
            return 0.0f;
        }

        Vector n = dir.clone().normalize();
        return (float) Math.toDegrees(Math.atan2(-n.getX(), n.getZ()));
    }

    private void damagePulse(SkillSystemManager manager, Player player, int level, String castKey, int electricLevel,
            int pulseIndex, String electricExpCastKey) {
        Location center = orbitCenter(player);
        World world = center.getWorld();
        if (world == null) {
            return;
        }

        double currentDamageRadius = damageRadius(electricLevel);
        List<LivingEntity> targets = manager.findSkillTargets(player, center, currentDamageRadius);
        targets.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(center)));

        int hit = 0;
        for (LivingEntity target : targets) {
            if (target == null || !target.isValid() || target.isDead()) {
                continue;
            }

            manager.applySkillDamage(player, target, damagePercent(level), castKey, id());
            hit++;

            Location hitLoc = target.getLocation().clone().add(0.0, target.getHeight() * 0.6, 0.0);
            world.spawnParticle(Particle.CRIT, hitLoc, 8, 0.18, 0.18, 0.18, 0.05);

            if (hit >= MAX_TARGETS) {
                break;
            }
        }

        if (hit > 0) {
            world.playSound(center, Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.55f, 1.25f);
        }

        if (electricLevel > 0 && pulseIndex % ELECTRIC_PULSE_INTERVAL == 0) {
            damageElectricPulse(manager, player, center, level, electricExpCastKey, currentDamageRadius,
                    orbitRadius(electricLevel));
        }
    }

    private void damageElectricPulse(SkillSystemManager manager, Player player, Location center, int level,
            String castKey, double currentDamageRadius, double currentOrbitRadius) {
        World world = center.getWorld();
        if (world == null)
            return;

        double outerRadius = currentDamageRadius * ELECTRIC_TARGET_RADIUS_MULTIPLIER;
        List<LivingEntity> candidates = new ArrayList<>(manager.findSkillTargets(player, center, outerRadius));
        candidates.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(center)));

        List<LivingEntity> selected = new ArrayList<>(ELECTRIC_INNER_MAX_TARGETS + ELECTRIC_OUTER_MAX_TARGETS);
        Set<UUID> seen = new HashSet<>();
        int inner = 0;
        int outer = 0;
        double innerRadiusSq = currentDamageRadius * currentDamageRadius;

        for (LivingEntity target : candidates) {
            if (target == null || !target.isValid() || target.isDead())
                continue;
            if (Math.abs(target.getLocation().getY() - center.getY()) > ELECTRIC_VERTICAL_LIMIT)
                continue;
            if (!seen.add(target.getUniqueId()))
                continue;

            double distSq = target.getLocation().distanceSquared(center);
            if (distSq <= innerRadiusSq) {
                if (inner >= ELECTRIC_INNER_MAX_TARGETS)
                    continue;
                inner++;
            } else {
                if (outer >= ELECTRIC_OUTER_MAX_TARGETS)
                    continue;
                outer++;
            }
            selected.add(target);
        }

        if (selected.isEmpty())
            return;

        world.playSound(center, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, SoundCategory.PLAYERS, 0.32f, 1.65f);
        world.playSound(center, Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.PLAYERS, 0.36f, 1.85f);

        int index = 0;
        for (LivingEntity target : selected) {
            Location body = target.getLocation().add(0.0, Math.max(0.55, target.getHeight() * 0.55), 0.0);
            Location source = electricSourcePoint(center, target.getLocation(), index, currentOrbitRadius);
            drawAngularElectricLine(world, source, body, index);
            spawnElectricBodyFx(target);

            manager.applySkillDamage(player, target, MaceElectricSkill.rotationLightningDamagePercent(level),
                    castKey,
                    MaceElectricSkill.ID);
            pullTowardOrbitEdge(target, center, currentDamageRadius);
            index++;
        }
    }

    private Location electricSourcePoint(Location center, Location target, int index, double currentOrbitRadius) {
        Vector outward = target.toVector().subtract(center.toVector()).setY(0.0);
        if (outward.lengthSquared() <= 0.0001) {
            double angle = Math.PI * 2.0 * index / 4.0;
            outward = new Vector(Math.cos(angle), 0.0, Math.sin(angle));
        } else {
            outward.normalize();
        }

        Vector tangent = new Vector(-outward.getZ(), 0.0, outward.getX()).normalize();
        double side = index % 2 == 0 ? 0.25 : -0.25;
        return center.clone()
                .add(outward.multiply(currentOrbitRadius))
                .add(tangent.multiply(side))
                .add(0.0, 0.16, 0.0);
    }

    private void drawAngularElectricLine(World world, Location from, Location to, int seed) {
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (length <= 0.0001)
            return;

        Vector flat = delta.clone().setY(0.0);
        Vector side = flat.lengthSquared() <= 0.0001
                ? new Vector(1.0, 0.0, 0.0)
                : new Vector(-flat.getZ(), 0.0, flat.getX()).normalize();
        double bend = (seed % 2 == 0 ? 1.0 : -1.0) * Math.min(0.75, 0.18 + length * 0.08);

        Location p1 = from.clone();
        Location p2 = from.clone().add(delta.clone().multiply(0.45)).add(side.clone().multiply(bend));
        Location p3 = from.clone().add(delta.clone().multiply(0.72)).add(side.clone().multiply(-bend * 0.55));
        Location p4 = to.clone();

        drawElectricSegment(world, p1, p2, seed + 1);
        drawElectricSegment(world, p2, p3, seed + 2);
        drawElectricSegment(world, p3, p4, seed + 3);
    }

    private void drawElectricSegment(World world, Location from, Location to, int seed) {
        Vector delta = to.toVector().subtract(from.toVector());
        double length = delta.length();
        if (length <= 0.0001)
            return;

        Vector direction = delta.clone().normalize();
        int steps = Math.max(2, (int) Math.ceil(length / 0.24));
        for (int i = 0; i <= steps; i++) {
            Location point = from.clone().add(delta.clone().multiply(i / (double) steps));
            world.spawnParticle(Particle.DUST, point, 1, 0.012, 0.012, 0.012, 0.0,
                    seed % 3 == 0 ? ELECTRIC_CORE_DUST : ELECTRIC_DUST, true);
            if (i % 2 == 0) {
                world.spawnParticle(Particle.ELECTRIC_SPARK, point, 0,
                        direction.getX() * 0.20,
                        Math.max(0.06, direction.getY() * 0.20),
                        direction.getZ() * 0.20,
                        0.70);
            }
        }
    }

    private void spawnElectricBodyFx(LivingEntity target) {
        Location body = target.getLocation().add(0.0, Math.max(0.55, target.getHeight() * 0.55), 0.0);
        target.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, body, 4, 0.15, 0.22, 0.15, 0.035);
        target.getWorld().spawnParticle(Particle.DUST, body, 2, 0.10, 0.16, 0.10, 0.0, ELECTRIC_CORE_DUST, true);
    }

    private void pullTowardOrbitEdge(LivingEntity target, Location center, double currentDamageRadius) {
        Vector fromCenter = target.getLocation().toVector().subtract(center.toVector()).setY(0.0);
        if (fromCenter.lengthSquared() <= 0.0001)
            return;

        double currentDistance = fromCenter.length();
        Vector outward = fromCenter.clone().normalize();
        double desiredDistance = currentDamageRadius * ELECTRIC_PULL_TARGET_RADIUS_RATIO;
        if (currentDistance <= desiredDistance) {
            return;
        }

        Location desired = center.clone().add(outward.multiply(desiredDistance));
        Vector pull = desired.toVector().subtract(target.getLocation().toVector()).setY(0.0);
        double distance = pull.length();
        if (distance <= 0.05)
            return;

        double strength = Math.min(0.95, Math.max(0.18, distance * 0.22));
        Vector velocity = pull.normalize().multiply(strength);
        velocity.setY(0.08);
        target.setVelocity(target.getVelocity().multiply(0.55).add(velocity));
    }

    private void spawnOrbitTrail(Player player, int tick, int electricLevel) {
        World world = player.getWorld();
        Location center = orbitCenter(player);
        double currentOrbitRadius = orbitRadius(electricLevel);

        if (tick % 2 != 0) {
            return;
        }

        for (int i = 0; i < 4; i++) {
            double angle = Math.toRadians(tick * ROTATION_DEGREES_PER_TICK) + (Math.PI * 0.5 * i);
            double x = Math.cos(angle) * currentOrbitRadius;
            double z = Math.sin(angle) * currentOrbitRadius;

            Location loc = center.clone().add(x, 0.0, z);
            world.spawnParticle(Particle.DUST, loc, 2, 0.04, 0.04, 0.04, 0.0, RING_DUST);
            if (electricLevel > 0) {
                world.spawnParticle(Particle.DUST, loc.clone().add(0.0, 0.04, 0.0), 1,
                        0.025, 0.025, 0.025, 0.0, ELECTRIC_CORE_DUST, true);
                if (tick % 6 == 0) {
                    world.spawnParticle(Particle.ELECTRIC_SPARK, loc, 1, 0.02, 0.02, 0.02, 0.01);
                }
            }

            if (tick % 6 == 0) {
                world.spawnParticle(Particle.SWEEP_ATTACK, loc, 1, 0.0, 0.0, 0.0, 0.0);
            }
        }
    }

    private double damageRadius(int electricLevel) {
        return DAMAGE_RADIUS * (electricLevel > 0 ? ELECTRIC_RADIUS_MULTIPLIER : 1.0);
    }

    private double orbitRadius(int electricLevel) {
        return ORBIT_RADIUS * (electricLevel > 0 ? ELECTRIC_RADIUS_MULTIPLIER : 1.0);
    }

    private void removeAll(List<FakeOrbitMaceDisplay> maces) {
        for (FakeOrbitMaceDisplay mace : maces) {
            mace.remove();
        }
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

    private static final class FakeOrbitMaceDisplay {
        private final BlockDisplay head;
        private final BlockDisplay handle;

        private FakeOrbitMaceDisplay(BlockDisplay head, BlockDisplay handle) {
            this.head = head;
            this.handle = handle;
        }

        private boolean isValid() {
            return head != null && head.isValid()
                    && handle != null && handle.isValid();
        }

        private void update(Location handleCenter, Location headCenter, Quaternionf flatRotation) {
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

        private void remove() {
            if (head != null && head.isValid()) {
                head.remove();
            }
            if (handle != null && handle.isValid()) {
                handle.remove();
            }
        }
    }
}
