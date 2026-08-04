package org.y0x79min.rPG_Server.skillsystem.skills.spear;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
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
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

public class WindPiercingStrikeSkill implements ActiveSkill {
    public static final String ID = "normal.spear.second.wind_piercing_strike";
    private static final String REQUIRED_SWEEP_THRUST_ID = "normal.spear_sweep_thrust";
    private static final int REQUIRED_SWEEP_THRUST_LEVEL = 10;

    private static final double RANGE = 8.0;
    private static final double HALF_WIDTH = 0.75;
    private static final double MAX_UP = 8.0;
    private static final double MIN_DOWN = -1.2;
    private static final int MAX_TARGETS = 5;
    private static final int SLASH_TICKS = 8;
    private static final int SLASH_LINGER_TICKS = 6;
    private static final int LAND_CHECK_TICKS = 45;
    private static final long CRACK_RESTORE_TICKS = 28L;
    private static final AtomicInteger BLOCK_DAMAGE_SOURCE_ID = new AtomicInteger(31_000_000);

    private static final float DISPLAY_SCALE = 3.2f;
    private static final double SPEAR_DISPLAY_PULL_BACK = 0.5;
    private static final double TRIDENT_Y_OFFSET = 1.45;
    private static final double TRIDENT_CENTER_FORWARD_FROM_HANDLE = 0.5;
    private static final double TRIDENT_RIGHT_OFFSET = 0.5;
    private static final double TRIDENT_EXTRA_FORWARD_OFFSET = 3.0;
    private static final double TRIDENT_EXTRA_RIGHT_OFFSET = 1.0;
    private static final int CRACK_START_TICK = 5;

    private static final Quaternionf SPEAR_LEFT_ROTATION = new Quaternionf(
            new AxisAngle4f((float) Math.toRadians(-45.0), 0f, 0f, 1f));
    private static final Quaternionf SPEAR_RIGHT_ROTATION = new Quaternionf(
            new AxisAngle4f((float) Math.toRadians(90.0), 0f, 0f, 1f));
    private static final Quaternionf TRIDENT_LEFT_ROTATION = new Quaternionf(
            new AxisAngle4f((float) Math.toRadians(90.0), 1f, 0f, 0f));
    private static final Quaternionf TRIDENT_RIGHT_ROTATION = new Quaternionf();

    private static final Particle.DustOptions WIND_DUST = new Particle.DustOptions(Color.fromRGB(165, 230, 255), 1.15f);
    private static final Particle.DustOptions IMPACT_DUST = new Particle.DustOptions(Color.fromRGB(120, 150, 170),
            1.25f);

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "풍침격";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        return "§7전방으로 창을 내려찍어 바람과 함께 공격합니다."
                + "\n§7§f§l돌격 찌르기§7가 비활성화 상태면 일반 평타에 발동합니다."
                + "\n§7§f§l돌격 찌르기§7가 활성화 상태면 기존처럼 돌격 찌르기 적중 후 잠시 뒤 자동으로 발동합니다."
                + "\n§7전방 §f§l8칸§7 일직선 범위의 최대 §f§l" + MAX_TARGETS + "마리§7에게 §f§l"
                + (int) Math.round(damagePercent(level)) + "%§7의 피해를 줍니다."
                + "\n§7공중에 떠있는 적은 땅으로 내려찍히며 착지 시 추가로 §f§l"
                + (int) Math.round(groundSlamDamagePercent(level)) + "%§7의 피해를 입습니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(level)) + "초"
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7착지 추가피해: §f§l" + (int) Math.round(groundSlamDamagePercent(next)) + "%";
    }

    @Override
    public Map<String, Integer> requiredNormalSkillLevels() {
        return Map.of(REQUIRED_SWEEP_THRUST_ID, REQUIRED_SWEEP_THRUST_LEVEL);
    }

    @Override
    public boolean toggleSkill() {
        return true;
    }

    @Override
    public List<String> comboTriggerSkillIds() {
        return List.of();
    }

    @Override
    public double comboWindowSeconds(int level) {
        return 0.0;
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.SPEAR;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.SECOND;
    }

    @Override
    public int requiredPlayerLevel() {
        return 30;
    }

    @Override
    public double cooldownSeconds(int level) {
        return 3.0;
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
        return 320.0 + Math.max(0, level - 1) * 8.0;
    }

    private double groundSlamDamagePercent(int level) {
        return 100.0 + Math.max(0, level - 1) * 2.0;
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        ItemStack held = heldSpearItem(manager, player);
        if (!isSpearLikeItem(held)) {
            player.sendMessage("§c창 또는 삼지창 종류 아이템을 들고 있어야 사용할 수 있습니다.");
            player.getWorld().playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f,
                    0.7f);
            return false;
        }
        return true;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (player == null || !player.isOnline() || player.isDead())
            return false;

        ItemStack held = heldSpearItem(manager, player);
        if (!isSpearLikeItem(held))
            return false;
        held = held.clone();

        String castKey = manager.nextCastKey(player);
        Vector forward = flatForward(player);
        Vector right = rightVector(forward);

        player.swingMainHand();
        World world = player.getWorld();
        Location origin = player.getLocation().clone();
        world.playSound(origin, Sound.ITEM_TRIDENT_RIPTIDE_1, SoundCategory.PLAYERS, 0.75f, 1.35f);
        world.playSound(origin, Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.8f, 0.9f);

        startSpearSlashAnimation(manager, player, held, forward, right);
        drawWindPath(world, origin, forward, right);
        manager.getPlugin().getServer().getScheduler().runTaskLater(manager.getPlugin(),
                () -> showLineCracks(manager, player, origin, forward, right), CRACK_START_TICK);
        damageTargets(manager, player, level, castKey, origin, forward, right);
        return true;
    }

    private void damageTargets(SkillSystemManager manager, Player player, int level, String castKey,
            Location origin, Vector forward, Vector right) {
        List<LivingEntity> targets = findLineTargets(manager, player, origin, forward, right);

        for (LivingEntity target : targets) {
            boolean airborne = !target.isOnGround();
            manager.applySkillDamage(player, target, damagePercent(level), castKey, id());
            spawnHitEffect(target);

            if (airborne && target.isValid() && !target.isDead()) {
                slamAirborneTarget(manager, player, target, level, castKey);
            }
        }
    }

    private List<LivingEntity> findLineTargets(SkillSystemManager manager, Player player, Location origin,
            Vector forward, Vector right) {
        Location center = origin.clone().add(forward.clone().multiply(RANGE * 0.5)).add(0.0, 2.5, 0.0);
        List<LivingEntity> out = new ArrayList<>();

        for (LivingEntity target : center.getWorld().getNearbyLivingEntities(center, RANGE * 0.65, MAX_UP,
                RANGE * 0.65)) {
            if (!manager.isValidSkillTarget(player, target))
                continue;

            Location body = target.getLocation().add(0.0, target.getHeight() * 0.5, 0.0);
            Vector rel = body.toVector().subtract(origin.toVector());
            double forwardDist = rel.dot(forward);
            if (forwardDist < 0.2 || forwardDist > RANGE)
                continue;

            double side = Math.abs(rel.dot(right));
            if (side > HALF_WIDTH + Math.max(0.0, target.getWidth() * 0.35))
                continue;

            double dy = body.getY() - (origin.getY() + 0.8);
            if (dy < MIN_DOWN || dy > MAX_UP)
                continue;

            out.add(target);
        }

        out.sort(Comparator.comparingDouble(target -> {
            Location body = target.getLocation().add(0.0, target.getHeight() * 0.5, 0.0);
            return body.toVector().subtract(origin.toVector()).dot(forward);
        }));

        if (out.size() > MAX_TARGETS) {
            return new ArrayList<>(out.subList(0, MAX_TARGETS));
        }
        return out;
    }

    private void slamAirborneTarget(SkillSystemManager manager, Player player, LivingEntity target, int level,
            String castKey) {
        target.setVelocity(new Vector(0.0, -1.45, 0.0));
        target.setFallDistance(0.0f);

        new BukkitRunnable() {
            int lived = 0;
            boolean damaged = false;

            @Override
            public void run() {
                if (!player.isOnline() || !target.isValid() || target.isDead()) {
                    cancel();
                    return;
                }

                if (!target.isOnGround() && lived < LAND_CHECK_TICKS) {
                    if (lived % 5 == 0) {
                        target.getWorld().spawnParticle(Particle.CLOUD, target.getLocation().add(0.0, 0.2, 0.0),
                                4, 0.18, 0.08, 0.18, 0.02);
                    }
                    lived++;
                    return;
                }

                if (!damaged) {
                    damaged = true;
                    Location impact = target.getLocation().clone();
                    spawnGroundSlamEffect(impact);
                    manager.applySkillDamage(player, target, groundSlamDamagePercent(level), castKey, id());
                }
                cancel();
            }
        }.runTaskTimer(manager.getPlugin(), 1L, 1L);
    }

    private void startSpearSlashAnimation(SkillSystemManager manager, Player player, ItemStack held,
            Vector forward, Vector right) {
        World world = player.getWorld();
        boolean trident = isTridentItem(held);
        Location animationOrigin = player.getLocation().clone();
        ItemDisplay display = world.spawn(animationOrigin.clone().add(0.0, 2.4, 0.0), ItemDisplay.class, item -> {
            item.setItemStack(held);
            item.setPersistent(false);
            item.setInvulnerable(true);
            item.setGlowing(true);
            item.setInterpolationDelay(0);
            item.setInterpolationDuration(1);
        });

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!display.isValid() || !player.isOnline() || player.isDead()) {
                    if (display.isValid())
                        display.remove();
                    cancel();
                    return;
                }

                if (tick > SLASH_TICKS + SLASH_LINGER_TICKS) {
                    display.remove();
                    cancel();
                    return;
                }

                double progress = Math.min(1.0, tick / (double) Math.max(1, SLASH_TICKS - 2));
                double eased = easeOut(progress);
                double angle = Math.toRadians(100.0 * eased);
                Vector dir = new Vector(0.0, 1.0, 0.0).multiply(Math.cos(angle))
                        .add(forward.clone().multiply(Math.sin(angle)));
                if (dir.lengthSquared() < 0.0001) {
                    dir = forward.clone();
                }
                dir.normalize();

                Location pivot = animationOrigin.clone().add(0.0, 2.35, 0.0);
                Location loc = pivot.clone()
                        .add(forward.clone().multiply(0.35 + RANGE * 0.42 * eased))
                        .add(0.0, -1.55 * eased, 0.0)
                        .add(dir.clone().multiply(0.85));

                applyWeaponDisplayPose(display, loc, dir, trident, right);
                if (tick <= SLASH_TICKS) {
                    spawnSlashTrail(world, loc, dir, progress);
                }

                if (tick == 3) {
                    world.playSound(animationOrigin, Sound.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 0.8f, 0.75f);
                }
                if (tick == Math.max(1, SLASH_TICKS - 2)) {
                    world.playSound(loc, Sound.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 0.7f, 0.65f);
                    world.playSound(loc, Sound.BLOCK_STONE_BREAK, SoundCategory.PLAYERS, 0.55f, 0.8f);
                }
                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    private void drawWindPath(World world, Location origin, Vector forward, Vector right) {
        Location base = origin.clone().add(0.0, 0.25, 0.0);
        for (double d = 0.6; d <= RANGE; d += 0.45) {
            Location center = base.clone().add(forward.clone().multiply(d));
            double wave = Math.sin(d * 1.7) * 0.45;
            Location wind = center.clone().add(right.clone().multiply(wave)).add(0.0, 0.35 + d * 0.08, 0.0);
            world.spawnParticle(Particle.DUST, wind, 2, 0.035, 0.035, 0.035, 0.0, WIND_DUST, true);
            if (((int) (d * 10)) % 9 == 0) {
                world.spawnParticle(Particle.SWEEP_ATTACK, center.clone().add(0.0, 0.5, 0.0), 1, 0, 0, 0, 0);
            }
        }
    }

    private void showLineCracks(SkillSystemManager manager, Player player, Location origin, Vector forward,
            Vector right) {
        World world = origin.getWorld();
        if (world == null)
            return;

        List<CrackBlock> blocks = new ArrayList<>();
        Set<String> seen = new HashSet<>();

        for (double d = 0.8; d <= RANGE; d += 0.75) {
            for (double side = -0.45; side <= 0.45; side += 0.45) {
                Location probe = origin.clone()
                        .add(forward.clone().multiply(d))
                        .add(right.clone().multiply(side));
                Block ground = findSurfaceGroundBlock(probe);
                if (ground == null || ground.getType().isAir() || !ground.getType().isSolid())
                    continue;

                String key = ground.getWorld().getUID() + ":" + ground.getX() + ":" + ground.getY() + ":"
                        + ground.getZ();
                if (!seen.add(key))
                    continue;

                blocks.add(new CrackBlock(ground, BLOCK_DAMAGE_SOURCE_ID.incrementAndGet()));
            }
        }

        for (Player viewer : world.getPlayers()) {
            if (viewer.getLocation().distanceSquared(origin) > 64 * 64)
                continue;
            for (CrackBlock block : blocks) {
                viewer.sendBlockDamage(block.block().getLocation(), 0.96f, block.sourceId());
            }
        }

        manager.getPlugin().getServer().getScheduler().runTaskLater(manager.getPlugin(), () -> {
            for (Player viewer : world.getPlayers()) {
                if (viewer.getLocation().distanceSquared(origin) > 64 * 64)
                    continue;
                for (CrackBlock block : blocks) {
                    viewer.sendBlockDamage(block.block().getLocation(), 0.0f, block.sourceId());
                }
            }
        }, CRACK_RESTORE_TICKS);
    }

    private Block findSurfaceGroundBlock(Location base) {
        World world = base.getWorld();
        if (world == null)
            return null;

        int x = base.getBlockX();
        int z = base.getBlockZ();
        int startY = base.getBlockY();

        for (int dy = 3; dy >= -5; dy--) {
            Block block = world.getBlockAt(x, startY + dy, z);
            if (!block.getType().isAir() && block.getType().isSolid()) {
                return block;
            }
        }
        return null;
    }

    private void spawnHitEffect(LivingEntity target) {
        Location hit = target.getLocation().add(0.0, target.getHeight() * 0.55, 0.0);
        World world = target.getWorld();
        world.spawnParticle(Particle.SWEEP_ATTACK, hit, 2, 0.25, 0.18, 0.25, 0.0);
        world.spawnParticle(Particle.CRIT, hit, 16, 0.22, 0.25, 0.22, 0.08);
        world.spawnParticle(Particle.DUST, hit, 8, 0.18, 0.18, 0.18, 0.0, WIND_DUST, true);
    }

    private void spawnGroundSlamEffect(Location impact) {
        World world = impact.getWorld();
        if (world == null)
            return;

        BlockData blockData = getImpactBlockData(impact);
        Location center = impact.clone().add(0.0, 0.18, 0.0);
        world.playSound(center, Sound.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 0.75f, 0.85f);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.45f, 1.25f);
        world.spawnParticle(Particle.BLOCK, center, 70, 0.7, 0.15, 0.7, 0.18, blockData);
        world.spawnParticle(Particle.CLOUD, center, 35, 0.85, 0.10, 0.85, 0.08);
        world.spawnParticle(Particle.DUST, center, 30, 0.75, 0.10, 0.75, 0.0, IMPACT_DUST, true);
    }

    private BlockData getImpactBlockData(Location center) {
        Location check = center.clone().subtract(0.0, 0.2, 0.0);
        for (int i = 0; i < 5; i++) {
            if (!check.getBlock().getType().isAir()) {
                return check.getBlock().getBlockData();
            }
            check.subtract(0.0, 1.0, 0.0);
        }
        return Material.STONE.createBlockData();
    }

    private void spawnSlashTrail(World world, Location loc, Vector dir, double progress) {
        world.spawnParticle(Particle.DUST, loc, 3, 0.045, 0.045, 0.045, 0.0, WIND_DUST, true);
        if (progress > 0.35) {
            Location tail = loc.clone().subtract(dir.clone().multiply(0.75));
            world.spawnParticle(Particle.CRIT, tail, 4, 0.10, 0.08, 0.10, 0.03);
        }
    }

    private void applyWeaponDisplayPose(ItemDisplay display, Location loc, Vector direction, boolean trident,
            Vector right) {
        if (display == null || !display.isValid() || direction == null || direction.lengthSquared() < 0.0001)
            return;
        if (trident) {
            applyTridentDisplayPose(display, loc, direction, right);
        } else {
            applySpearDisplayPose(display, loc, direction);
        }
    }

    private void applySpearDisplayPose(ItemDisplay display, Location loc, Vector direction) {
        Vector dir = direction.clone().normalize();
        Location tp = loc.clone().subtract(dir.clone().multiply(SPEAR_DISPLAY_PULL_BACK));
        tp.setYaw(yawFromDirection(dir));
        tp.setPitch(correctSpearPitch(pitchFromDirection(dir)));
        display.teleport(tp);
        display.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                new Quaternionf(SPEAR_LEFT_ROTATION),
                new Vector3f(DISPLAY_SCALE, DISPLAY_SCALE, DISPLAY_SCALE),
                new Quaternionf(SPEAR_RIGHT_ROTATION)));
    }

    private void applyTridentDisplayPose(ItemDisplay display, Location loc, Vector direction, Vector right) {
        Vector dir = direction.clone().normalize();
        Location tp = loc.clone()
                .add(0.0, TRIDENT_Y_OFFSET, 0.0)
                .add(dir.clone().multiply(TRIDENT_CENTER_FORWARD_FROM_HANDLE + TRIDENT_EXTRA_FORWARD_OFFSET));
        if (right != null && right.lengthSquared() > 0.0001) {
            tp.add(right.clone().normalize().multiply(TRIDENT_RIGHT_OFFSET + TRIDENT_EXTRA_RIGHT_OFFSET));
        }
        tp.setYaw(yawFromDirection(dir));
        tp.setPitch(pitchFromDirection(dir));
        display.teleport(tp);
        display.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                new Quaternionf(TRIDENT_LEFT_ROTATION),
                new Vector3f(DISPLAY_SCALE, DISPLAY_SCALE, DISPLAY_SCALE),
                new Quaternionf(TRIDENT_RIGHT_ROTATION)));
    }

    private Vector flatForward(Player player) {
        Vector forward = player.getLocation().getDirection().clone().setY(0.0);
        if (forward.lengthSquared() < 0.0001) {
            forward = new Vector(0.0, 0.0, 1.0);
        }
        return forward.normalize();
    }

    private Vector rightVector(Vector forward) {
        Vector f = forward.clone().setY(0);
        if (f.lengthSquared() < 0.0001) {
            f = new Vector(0, 0, 1);
        }
        f.normalize();
        return new Vector(-f.getZ(), 0, f.getX()).normalize();
    }

    private float correctSpearPitch(float pitch) {
        return pitch + 90f;
    }

    private float yawFromDirection(Vector dir) {
        Vector d = dir.clone();
        if (d.lengthSquared() < 0.0001) {
            return 0f;
        }
        d.normalize();
        return (float) Math.toDegrees(Math.atan2(-d.getX(), d.getZ()));
    }

    private float pitchFromDirection(Vector dir) {
        Vector d = dir.clone();
        if (d.lengthSquared() < 0.0001) {
            return 0f;
        }
        d.normalize();
        double horizontal = Math.sqrt(d.getX() * d.getX() + d.getZ() * d.getZ());
        return (float) Math.toDegrees(Math.atan2(-d.getY(), horizontal));
    }

    private double easeOut(double t) {
        t = Math.max(0.0, Math.min(1.0, t));
        return 1.0 - Math.pow(1.0 - t, 2.0);
    }

    private boolean isSpearLikeItem(ItemStack item) {
        return WeaponType.fromItem(item) == WeaponType.SPEAR || isSpearItem(item) || isTridentItem(item);
    }

    private ItemStack heldSpearItem(SkillSystemManager manager, Player player) {
        ItemStack trigger = manager.getActiveSkillTriggerItem(player);
        if (isSpearLikeItem(trigger))
            return trigger;
        return player.getInventory().getItemInMainHand();
    }

    private boolean isSpearItem(ItemStack item) {
        if (item == null || item.getType().isAir())
            return false;
        String name = item.getType().name();
        return name.endsWith("_SPEAR") || name.equals("SPEAR");
    }

    private boolean isTridentItem(ItemStack item) {
        return item != null && !item.getType().isAir() && item.getType().name().equals("TRIDENT");
    }

    private record CrackBlock(Block block, int sourceId) {
    }
}
