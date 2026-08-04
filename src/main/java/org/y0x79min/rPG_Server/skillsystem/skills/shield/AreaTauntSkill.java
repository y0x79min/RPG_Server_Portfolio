package org.y0x79min.rPG_Server.skillsystem.skills.shield;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.TileState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

/**
 * 방패 3차 광역 도발.
 *
 * 스킬 시스템 매니저에는 등록만 하고, 방패 연출·충격파·도발·임시 지형의
 * 생성/보호/정리는 이 클래스에서 전담한다.
 */
public final class AreaTauntSkill implements ActiveSkill, Listener {

    public static final String ID = "normal.shield.third.area_taunt";

    private static final int REQUIRED_PLAYER_LEVEL = 60;
    private static final int REQUIRED_SHIELD_CHASING_LEVEL = 10;
    private static final int MAX_TARGETS = 10;
    private static final int HIT_COUNT = 3;
    private static final int HIT_INTERVAL_TICKS = 5;
    private static final double MANA_COST = 300.0;
    private static final double FORWARD_DISTANCE = 2.0;
    private static final double NEAR_BLOCK_RAISE_CHANCE = 0.05;
    private static final double FAR_BLOCK_RAISE_CHANCE = 0.30;

    private static final Particle.DustOptions IMPACT_DUST = new Particle.DustOptions(Color.fromRGB(150, 185, 210),
            1.35f);
    private static final Particle.DustOptions DARK_DUST = new Particle.DustOptions(Color.fromRGB(75, 90, 105), 1.05f);

    private final Map<TemporaryBlockKey, TemporaryBlock> temporaryBlocks = new HashMap<>();
    private final Set<ItemDisplay> activeDisplays = new HashSet<>();
    private final Set<BukkitTask> activeTasks = new HashSet<>();
    private long blockGeneration;

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "광역 도발";
    }

    @Override
    public String description(int level) {
        int safeLevel = Math.max(1, level);
        int nextLevel = safeLevel + 1;
        return "§7방패로 바닥을 세 번 내려쳐 충격파를 일으킵니다."
                + "\n§7반경 §f§l" + format(radius(safeLevel)) + "칸§7의 몬스터 최대 §f§l"
                + MAX_TARGETS + "마리§7를 공격하고 자신을 바라보게 합니다."
                + "\n§7피해량: §f§l" + format(damagePercent(safeLevel)) + "%§7, 총 §f§l"
                + HIT_COUNT + "회"
                + "\n§e쿨타임(개별): §f§l" + format(cooldownSeconds(safeLevel))
                + "초 §7/ §bMP소비: §f§l" + (int) MANA_COST
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + format(damagePercent(nextLevel)) + "%"
                + "\n§7피해범위: §f§l" + format(radius(nextLevel)) + "칸"
                + "\n§7쿨타임(개별): §f§l" + format(cooldownSeconds(nextLevel)) + "초";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.SHIELD;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.THIRD;
    }

    @Override
    public boolean usesSharedShortcutCooldown() {
        return false;
    }

    @Override
    public Map<String, Integer> requiredNormalSkillLevels() {
        return Map.of(ShieldChasingSkill.ID, REQUIRED_SHIELD_CHASING_LEVEL);
    }

    @Override
    public int requiredPlayerLevel() {
        return REQUIRED_PLAYER_LEVEL;
    }

    @Override
    public double cooldownSeconds(int level) {
        int safeLevel = Math.min(10, Math.max(1, level));
        return 60.0 - (safeLevel - 1) * (15.0 / 9.0);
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
        return HIT_COUNT * HIT_INTERVAL_TICKS + 2;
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
        return 100.0 + Math.max(0, level - 1) * 3.0;
    }

    public double radius(int level) {
        int safeLevel = Math.min(20, Math.max(1, level));
        return 10.0 + (safeLevel - 1) * (10.0 / 19.0);
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return player != null && player.isOnline() && !player.isDead();
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (manager == null || player == null || !player.isOnline() || player.isDead()) {
            return false;
        }

        Location center = findImpactCenter(player);
        if (center == null || center.getWorld() == null) {
            return false;
        }

        World world = center.getWorld();
        ItemDisplay display = spawnShieldDisplay(player, center);
        activeDisplays.add(display);

        String castKey = manager.nextCastKey(player);
        SkillSystemManager.SkillDamageSnapshot snapshot = manager.createSkillDamageSnapshot(player);
        long generation = ++blockGeneration;
        Set<TemporaryBlockKey> raisedByCast = new HashSet<>();
        Location raised = center.clone().add(0.0, 1.65, 0.0);
        Location impact = center.clone().add(0.0, 0.18, 0.0);

        world.playSound(player.getLocation(), Sound.ITEM_ARMOR_EQUIP_IRON, SoundCategory.PLAYERS,
                0.8f, 0.65f);

        BukkitRunnable animation = new BukkitRunnable() {
            private int animationTick;
            private int hits;
            private boolean cleaned;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || !display.isValid()
                        || !display.getWorld().equals(world)) {
                    finish();
                    return;
                }

                if (hits < HIT_COUNT && animationTick % HIT_INTERVAL_TICKS == 0) {
                    display.teleport(impact);
                    applyImpact(manager, player, center, level, castKey, snapshot);
                    raiseTerrain(center, radius(level), generation, raisedByCast);
                    hits++;
                } else if (hits < HIT_COUNT) {
                    display.teleport(raised);
                }

                animationTick++;
                if (hits >= HIT_COUNT && animationTick > (HIT_COUNT - 1) * HIT_INTERVAL_TICKS + 1) {
                    finish();
                }
            }

            private void finish() {
                if (cleaned) {
                    return;
                }
                cleaned = true;
                cancel();
                activeDisplays.remove(display);
                if (display.isValid()) {
                    display.remove();
                }
                Bukkit.getScheduler().runTaskLater(
                        manager.getPlugin(),
                        () -> restoreGeneration(generation, raisedByCast),
                        20L);
                activeTasks.removeIf(BukkitTask::isCancelled);
            }
        };

        BukkitTask task = animation.runTaskTimer(manager.getPlugin(), 1L, 1L);
        activeTasks.add(task);
        return true;
    }

    private ItemDisplay spawnShieldDisplay(Player player, Location center) {
        ItemStack shield = shieldItem(player);
        Location spawn = center.clone().add(0.0, 1.65, 0.0);
        spawn.setYaw(player.getLocation().getYaw());
        return center.getWorld().spawn(spawn, ItemDisplay.class, display -> {
            display.setItemStack(shield);
            display.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.THIRDPERSON_RIGHTHAND);
            display.setInterpolationDuration(1);
            display.setTeleportDuration(1);
            display.setShadowRadius(0.0f);
            display.setShadowStrength(0.0f);
            display.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf().rotationZ((float) Math.toRadians(90.0)),
                    new Vector3f(1.75f, 1.75f, 1.75f),
                    new Quaternionf()));
        });
    }

    private ItemStack shieldItem(Player player) {
        ItemStack main = player.getInventory().getItemInMainHand();
        if (main.getType() == Material.SHIELD) {
            return main.clone();
        }
        ItemStack off = player.getInventory().getItemInOffHand();
        if (off.getType() == Material.SHIELD) {
            return off.clone();
        }
        return new ItemStack(Material.SHIELD);
    }

    private void applyImpact(SkillSystemManager manager,
            Player player,
            Location center,
            int level,
            String castKey,
            SkillSystemManager.SkillDamageSnapshot snapshot) {
        World world = center.getWorld();
        spawnShockwave(world, center, radius(level));
        world.playSound(center, Sound.ITEM_SHIELD_BLOCK, SoundCategory.PLAYERS, 1.2f, 0.55f);
        world.playSound(center, Sound.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 0.75f, 0.70f);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.45f, 1.45f);

        List<LivingEntity> targets = new ArrayList<>(manager.findSkillTargets(player, center, radius(level)));
        targets.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(center)));
        if (targets.size() > MAX_TARGETS) {
            targets = new ArrayList<>(targets.subList(0, MAX_TARGETS));
        }

        for (LivingEntity target : targets) {
            if (target == null || !target.isValid() || target.isDead()) {
                continue;
            }
            manager.applySkillDamage(player, target, damagePercent(level), castKey, ID, snapshot);
            if (target instanceof Mob mob && mob.isValid() && !mob.isDead()) {
                mob.setTarget(player);
            }
        }
    }

    private void spawnShockwave(World world, Location center, double radius) {
        world.spawnParticle(Particle.EXPLOSION, center.clone().add(0.0, 0.15, 0.0),
                3, 0.5, 0.12, 0.5, 0.0);
        world.spawnParticle(Particle.DUST, center.clone().add(0.0, 0.18, 0.0),
                24, 0.75, 0.15, 0.75, 0.02, IMPACT_DUST, true);

        int points = Math.max(36, (int) Math.ceil(radius * 8.0));
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / points;
            double ringRadius = radius * (0.35 + 0.65 * ((i % 3) / 2.0));
            Location point = center.clone().add(
                    Math.cos(angle) * ringRadius,
                    0.12 + ThreadLocalRandom.current().nextDouble(0.18),
                    Math.sin(angle) * ringRadius);
            world.spawnParticle(Particle.DUST, point, 1, 0.10, 0.04, 0.10, 0.0,
                    i % 2 == 0 ? IMPACT_DUST : DARK_DUST, true);
        }
    }

    private void raiseTerrain(Location center,
            double radius,
            long generation,
            Set<TemporaryBlockKey> raisedByCast) {
        World world = center.getWorld();
        int minX = (int) Math.floor(center.getX() - radius);
        int maxX = (int) Math.ceil(center.getX() + radius);
        int minZ = (int) Math.floor(center.getZ() - radius);
        int maxZ = (int) Math.ceil(center.getZ() + radius);
        double radiusSquared = radius * radius;

        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                double dx = x + 0.5 - center.getX();
                double dz = z + 0.5 - center.getZ();
                double distanceSquared = dx * dx + dz * dz;
                if (distanceSquared > radiusSquared) {
                    continue;
                }

                double distanceRatio = Math.min(1.0, Math.sqrt(distanceSquared) / radius);
                double chance = NEAR_BLOCK_RAISE_CHANCE
                        + (FAR_BLOCK_RAISE_CHANCE - NEAR_BLOCK_RAISE_CHANCE) * distanceRatio;
                if (ThreadLocalRandom.current().nextDouble() >= chance) {
                    continue;
                }

                Block source = findTopFullBlock(world, x, z, center.getBlockY());
                if (source == null) {
                    continue;
                }

                Block raised = source.getRelative(0, 1, 0);
                if (!raised.getType().isAir()) {
                    continue;
                }

                TemporaryBlockKey key = TemporaryBlockKey.of(raised);
                BlockData placedData = source.getBlockData().clone();
                BlockData originalData = raised.getBlockData().clone();
                raised.setBlockData(placedData.clone(), false);
                temporaryBlocks.put(key, new TemporaryBlock(generation, originalData, placedData));
                raisedByCast.add(key);

                Location particle = raised.getLocation().add(0.5, 0.55, 0.5);
                world.spawnParticle(Particle.BLOCK, particle, 4,
                        0.26, 0.28, 0.26, 0.02, placedData);
            }
        }
    }

    private Block findTopFullBlock(World world, int x, int z, int centerY) {
        for (int y = centerY + HIT_COUNT + 3; y >= centerY - 10; y--) {
            Block block = world.getBlockAt(x, y, z);
            if (!isOrdinaryFullBlock(block)) {
                continue;
            }
            if (!block.getRelative(0, 1, 0).getType().isAir()) {
                return null;
            }
            return block;
        }
        return null;
    }

    private boolean isOrdinaryFullBlock(Block block) {
        Material type = block.getType();
        if (!type.isBlock() || !type.isSolid() || !type.isOccluding()
                || block.getState() instanceof TileState) {
            return false;
        }
        BoundingBox box = block.getBoundingBox();
        return box.getWidthX() >= 0.999
                && box.getHeight() >= 0.999
                && box.getWidthZ() >= 0.999;
    }

    private Location findImpactCenter(Player player) {
        World world = player.getWorld();
        Vector forward = horizontalDirection(player);
        Location projected = player.getLocation().clone().add(forward.multiply(FORWARD_DISTANCE));
        int x = projected.getBlockX();
        int z = projected.getBlockZ();
        int startY = player.getLocation().getBlockY() + 3;

        for (int y = startY; y >= startY - 13; y--) {
            Block block = world.getBlockAt(x, y, z);
            if (block.getType().isSolid()) {
                return new Location(world, x + 0.5, y + 1.01, z + 0.5,
                        player.getLocation().getYaw(), 0.0f);
            }
        }
        return projected.clone().add(0.0, 0.1, 0.0);
    }

    private Vector horizontalDirection(Player player) {
        Vector direction = player.getLocation().getDirection().setY(0.0);
        if (direction.lengthSquared() < 0.0001) {
            direction = new Vector(0.0, 0.0, 1.0);
        }
        return direction.normalize();
    }

    private void restoreGeneration(long generation, Set<TemporaryBlockKey> keys) {
        List<TemporaryBlockKey> ordered = new ArrayList<>(keys);
        ordered.sort(Comparator.comparingInt(TemporaryBlockKey::y).reversed());
        for (TemporaryBlockKey key : ordered) {
            TemporaryBlock temporary = temporaryBlocks.get(key);
            if (temporary == null || temporary.generation() != generation) {
                continue;
            }

            Block block = key.resolve();
            if (block != null && block.getBlockData().equals(temporary.placedData())) {
                block.setBlockData(temporary.originalData().clone(), false);
            }
            temporaryBlocks.remove(key);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onTemporaryBlockBreak(BlockBreakEvent event) {
        if (temporaryBlocks.containsKey(TemporaryBlockKey.of(event.getBlock()))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onTemporaryBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(block -> temporaryBlocks.containsKey(TemporaryBlockKey.of(block)));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onTemporaryEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> temporaryBlocks.containsKey(TemporaryBlockKey.of(block)));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onTemporaryBlockPush(BlockPistonExtendEvent event) {
        if (event.getBlocks().stream()
                .anyMatch(block -> temporaryBlocks.containsKey(TemporaryBlockKey.of(block)))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onTemporaryBlockPull(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream()
                .anyMatch(block -> temporaryBlocks.containsKey(TemporaryBlockKey.of(block)))) {
            event.setCancelled(true);
        }
    }

    public void shutdown() {
        for (BukkitTask task : new ArrayList<>(activeTasks)) {
            task.cancel();
        }
        activeTasks.clear();

        for (ItemDisplay display : new ArrayList<>(activeDisplays)) {
            if (display != null && display.isValid()) {
                display.remove();
            }
        }
        activeDisplays.clear();

        List<Map.Entry<TemporaryBlockKey, TemporaryBlock>> entries = new ArrayList<>(temporaryBlocks.entrySet());
        entries.sort(Map.Entry.<TemporaryBlockKey, TemporaryBlock>comparingByKey(
                Comparator.comparingInt(TemporaryBlockKey::y).reversed()));
        for (Map.Entry<TemporaryBlockKey, TemporaryBlock> entry : entries) {
            Block block = entry.getKey().resolve();
            TemporaryBlock temporary = entry.getValue();
            if (block != null && block.getBlockData().equals(temporary.placedData())) {
                block.setBlockData(temporary.originalData().clone(), false);
            }
        }
        temporaryBlocks.clear();
    }

    private static String format(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001) {
            return String.format(Locale.US, "%.0f", value);
        }
        return String.format(Locale.US, "%.1f", value);
    }

    private record TemporaryBlock(long generation, BlockData originalData, BlockData placedData) {
    }

    private record TemporaryBlockKey(UUID worldId, int x, int y, int z) {
        private static TemporaryBlockKey of(Block block) {
            return new TemporaryBlockKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }

        private Block resolve() {
            World world = Bukkit.getWorld(worldId);
            return world == null ? null : world.getBlockAt(x, y, z);
        }
    }
}
