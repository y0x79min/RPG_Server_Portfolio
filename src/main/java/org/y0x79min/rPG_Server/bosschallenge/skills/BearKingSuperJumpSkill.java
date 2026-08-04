package org.y0x79min.rPG_Server.bosschallenge.skills;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.PolarBear;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;
import org.y0x79min.rPG_Server.mobs.skills.PolarBearThunderFieldSkill;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public final class BearKingSuperJumpSkill implements MonsterSkill {
    private static final long COOLDOWN_TICKS = 25L * 20L;
    private static final long CAST_TICKS = 5L * 20L;
    private static final long FINAL_JUMP_TICK = 40L;
    private static final long LAST_SMALL_JUMP_TICK = 20L;
    private static final double SMALL_JUMP_VERTICAL_SPEED = 0.92;
    private static final double FINAL_JUMP_VERTICAL_SPEED = 1.75;
    private static final double SMALL_IMPACT_RADIUS = 4.0;
    private static final double FINAL_SHOCKWAVE_RADIUS = 25.0;
    private static final double IGLOO_RADIUS = 3.0;
    private static final double IGLOO_SAFE_RADIUS = 2.25;
    // 방 반지름 20 - 벽 여유 5 - 이글루 외곽 약 3.2보다 안쪽으로 제한한다.
    private static final double IGLOO_CENTER_MAX_RADIUS = 11.5;
    private static final double IGLOO_MIN_SEPARATION = 10.0;
    private static final double IGLOO_PLAYER_CLEARANCE = 5.0;

    private final Plugin plugin;
    private final Set<UUID> members;
    private final Location roomCenter;
    private final double landingDamageMultiplier;
    private final double finalMaxHealthDamage;
    private final int iglooCount;
    private final Random random = new Random();
    private final Map<UUID, Map<Block, BlockData>> activeIglooBlocks = new HashMap<>();

    public BearKingSuperJumpSkill(Plugin plugin, Collection<UUID> members, Location roomCenter,
            double landingDamageMultiplier, double finalMaxHealthDamage, int iglooCount) {
        this.plugin = plugin;
        this.members = Set.copyOf(members);
        this.roomCenter = roomCenter.clone();
        this.landingDamageMultiplier = landingDamageMultiplier;
        this.finalMaxHealthDamage = finalMaxHealthDamage;
        this.iglooCount = Math.max(1, iglooCount);
    }

    @Override
    public String getId() {
        return "bear_king_super_jump";
    }

    @Override
    public long getCooldownTicks() {
        return COOLDOWN_TICKS;
    }

    @Override
    public long getCastTicks() {
        return CAST_TICKS;
    }

    @Override
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        if (!(inst.getEntity() instanceof PolarBear bear) || !isValidBear(bear))
            return false;
        if (PolarBearThunderFieldSkill.isAuraActive(bear.getUniqueId()))
            return false;
        return nearestMember(bear) != null && random.nextDouble() <= 0.08;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof PolarBear bear) || !isValidBear(bear))
            return;

        List<Location> igloos = chooseIglooCenters(bear.getWorld());
        Map<Block, BlockData> changedBlocks = new HashMap<>();
        for (Location center : igloos)
            buildIgloo(center, changedBlocks);
        activeIglooBlocks.put(bear.getUniqueId(), changedBlocks);

        showWarning();
        bear.getWorld().playSound(bear.getLocation(), Sound.ENTITY_POLAR_BEAR_WARNING,
                SoundCategory.HOSTILE, 1.7f, 0.65f);

        new BukkitRunnable() {
            long tick;
            long nextSmallJumpTick;
            boolean smallJumpPending;
            boolean smallJumpAirborne;
            boolean finalLaunched;
            boolean finalAirborne;

            @Override
            public void run() {
                if (!isValidBear(bear)) {
                    finishIgloos(bear.getUniqueId(), changedBlocks);
                    cancel();
                    return;
                }

                if (!finalLaunched) {
                    moveTowardCenter(bear);

                    if (smallJumpPending && !bear.isOnGround())
                        smallJumpAirborne = true;
                    if (smallJumpPending && smallJumpAirborne && bear.isOnGround()) {
                        doSmallImpact(inst, bear);
                        smallJumpPending = false;
                        smallJumpAirborne = false;
                    }

                    if (tick < LAST_SMALL_JUMP_TICK && tick >= nextSmallJumpTick && bear.isOnGround()
                            && !smallJumpPending) {
                        launchSmallJump(bear);
                        smallJumpPending = true;
                        nextSmallJumpTick = tick + 16L;
                    }

                    if (tick >= FINAL_JUMP_TICK && bear.isOnGround() && !smallJumpPending) {
                        launchFinalJump(bear);
                        finalLaunched = true;
                    }
                } else {
                    if (!bear.isOnGround())
                        finalAirborne = true;
                    if (finalAirborne && bear.isOnGround()) {
                        doFinalImpact(inst, bear, igloos);
                        Bukkit.getScheduler().runTaskLater(plugin,
                                () -> finishIgloos(bear.getUniqueId(), changedBlocks), 10L);
                        cancel();
                        return;
                    }
                }

                if (tick >= CAST_TICKS + 80L) {
                    doFinalImpact(inst, bear, igloos);
                    finishIgloos(bear.getUniqueId(), changedBlocks);
                    cancel();
                    return;
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        // 연출과 피해는 시전 중 태스크에서 처리한다.
    }

    private void showWarning() {
        for (Player player : onlineMembers(roomCenter.getWorld())) {
            player.sendTitle("§b§l베어킹이 슈퍼점프를 합니다.", "§f§l이글루로 숨으세요!", 10, 100, 15);
            player.playSound(player.getLocation(), Sound.ENTITY_ELDER_GUARDIAN_CURSE,
                    SoundCategory.HOSTILE, 0.8f, 1.15f);
        }
    }

    private void moveTowardCenter(PolarBear bear) {
        Location target = roomCenter.clone();
        target.setY(Math.max(roomCenter.getY() + 1.0, bear.getLocation().getY()));
        bear.getPathfinder().moveTo(target, 1.15);
    }

    private void launchSmallJump(PolarBear bear) {
        Vector horizontal = roomCenter.toVector().subtract(bear.getLocation().toVector()).setY(0.0);
        if (horizontal.lengthSquared() > 0.01)
            horizontal.normalize().multiply(0.28);
        horizontal.setY(SMALL_JUMP_VERTICAL_SPEED);
        bear.setVelocity(horizontal);
        bear.getWorld().playSound(bear.getLocation(), Sound.ENTITY_GOAT_LONG_JUMP,
                SoundCategory.HOSTILE, 0.8f, 1.25f);
    }

    private void launchFinalJump(PolarBear bear) {
        Vector horizontal = roomCenter.toVector().subtract(bear.getLocation().toVector()).setY(0.0);
        double distance = horizontal.length();
        if (distance > 0.01)
            horizontal.normalize().multiply(Math.min(0.65, distance * 0.07));
        horizontal.setY(FINAL_JUMP_VERTICAL_SPEED);
        bear.setVelocity(horizontal);
        bear.getWorld().playSound(bear.getLocation(), Sound.ENTITY_WIND_CHARGE_WIND_BURST,
                SoundCategory.HOSTILE, 1.6f, 0.55f);
    }

    private void doSmallImpact(MonsterInstance inst, PolarBear bear) {
        Location center = bear.getLocation();
        World world = bear.getWorld();
        world.spawnParticle(Particle.EXPLOSION, center, 2, 0.25, 0.08, 0.25, 0.0);
        world.spawnParticle(Particle.SNOWFLAKE, center, 60, 1.3, 0.18, 1.3, 0.12);
        world.spawnParticle(Particle.BLOCK, center, 45, 1.0, 0.15, 1.0, 0.25,
                Material.SNOW_BLOCK.createBlockData());
        world.playSound(center, Sound.BLOCK_SNOW_BREAK, SoundCategory.HOSTILE, 1.2f, 0.7f);

        double damage = inst.getStats().getAttack() * landingDamageMultiplier;
        for (Player player : onlineMembers(world)) {
            if (flatDistanceSquared(player.getLocation(), center) <= SMALL_IMPACT_RADIUS * SMALL_IMPACT_RADIUS)
                damagePlayer(inst, player, damage);
        }
    }

    private void doFinalImpact(MonsterInstance inst, PolarBear bear, List<Location> igloos) {
        Location center = roomCenter.clone().add(0.0, 1.0, 0.0);
        World world = bear.getWorld();
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 2.0f, 0.55f);
        world.playSound(center, Sound.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.HOSTILE, 1.2f, 0.7f);
        spawnExpandingShockwave(world, center);

        for (Player player : onlineMembers(world)) {
            if (!isInsideAnyIgloo(player, igloos))
                damagePlayerFixedMaxHealth(inst, player, finalMaxHealthDamage);
        }
    }

    private void spawnExpandingShockwave(World world, Location center) {
        new BukkitRunnable() {
            double radius = 1.0;

            @Override
            public void run() {
                if (radius > FINAL_SHOCKWAVE_RADIUS) {
                    cancel();
                    return;
                }
                int points = Math.max(24, (int) Math.ceil(radius * 8.0));
                for (int i = 0; i < points; i++) {
                    double angle = Math.PI * 2.0 * i / points;
                    Location at = center.clone().add(Math.cos(angle) * radius, 0.12,
                            Math.sin(angle) * radius);
                    world.spawnParticle(Particle.SNOWFLAKE, at, 2, 0.08, 0.06, 0.08, 0.03);
                    world.spawnParticle(Particle.CLOUD, at, 1, 0.04, 0.03, 0.04, 0.01);
                }
                radius += 2.0;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private List<Location> chooseIglooCenters(World world) {
        List<Location> result = new ArrayList<>();
        for (int attempt = 0; attempt < 300 && result.size() < iglooCount; attempt++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double distance = 3.0 + random.nextDouble() * (IGLOO_CENTER_MAX_RADIUS - 3.0);
            Location candidate = roomCenter.clone().add(Math.cos(angle) * distance, 0.0,
                    Math.sin(angle) * distance);
            candidate.setX(Math.floor(candidate.getX()) + 0.5);
            candidate.setZ(Math.floor(candidate.getZ()) + 0.5);
            if (isValidIglooCandidate(candidate, result, world))
                result.add(candidate);
        }

        if (result.size() < 2) {
            result.clear();
            for (int x = -10; x <= 10 && result.size() < 2; x += 2) {
                for (int z = -10; z <= 10 && result.size() < 2; z += 2) {
                    Location candidate = roomCenter.clone().add(x, 0.0, z);
                    if (isValidIglooCandidate(candidate, result, world))
                        result.add(candidate);
                }
            }
        }
        return result;
    }

    private boolean isValidIglooCandidate(Location candidate, List<Location> selected, World world) {
        if (flatDistanceSquared(candidate, roomCenter) > IGLOO_CENTER_MAX_RADIUS * IGLOO_CENTER_MAX_RADIUS)
            return false;
        if (selected.stream().anyMatch(other -> flatDistanceSquared(other, candidate)
                < IGLOO_MIN_SEPARATION * IGLOO_MIN_SEPARATION))
            return false;
        return onlineMembers(world).stream().noneMatch(player ->
                flatDistanceSquared(player.getLocation(), candidate)
                        < IGLOO_PLAYER_CLEARANCE * IGLOO_PLAYER_CLEARANCE);
    }

    private void buildIgloo(Location center, Map<Block, BlockData> changedBlocks) {
        World world = center.getWorld();
        if (world == null)
            return;
        int cx = center.getBlockX();
        int cy = center.getBlockY();
        int cz = center.getBlockZ();

        for (int y = 0; y <= 3; y++) {
            double outerRadius = switch (y) {
                case 0, 1 -> 3.2;
                case 2 -> 2.7;
                default -> 1.75;
            };
            for (int x = -3; x <= 3; x++) {
                for (int z = -3; z <= 3; z++) {
                    double radius = Math.hypot(x, z);
                    boolean shell = y == 3 ? radius <= outerRadius
                            : radius <= outerRadius && radius >= outerRadius - 0.9;
                    if (!shell || isEntrance(x, y, z))
                        continue;
                    Block block = world.getBlockAt(cx + x, cy + y, cz + z);
                    changedBlocks.putIfAbsent(block, block.getBlockData().clone());
                    block.setType((x + z + y) % 5 == 0 ? Material.PACKED_ICE : Material.SNOW_BLOCK, false);
                }
            }
        }
        world.spawnParticle(Particle.SNOWFLAKE, center.clone().add(0, 2, 0), 180,
                3.2, 1.7, 3.2, 0.08);
        world.playSound(center, Sound.BLOCK_POWDER_SNOW_PLACE, SoundCategory.BLOCKS, 1.4f, 0.8f);
    }

    private boolean isEntrance(int x, int y, int z) {
        if (y > 1)
            return false;
        return (Math.abs(x) <= 1 && Math.abs(z) >= 2)
                || (Math.abs(z) <= 1 && Math.abs(x) >= 2);
    }

    private boolean isInsideAnyIgloo(Player player, List<Location> igloos) {
        for (Location igloo : igloos) {
            double dy = player.getLocation().getY() - igloo.getY();
            if (dy >= -0.2 && dy <= 3.5
                    && flatDistanceSquared(player.getLocation(), igloo) <= IGLOO_SAFE_RADIUS * IGLOO_SAFE_RADIUS)
                return true;
        }
        return false;
    }

    private void finishIgloos(UUID bearId, Map<Block, BlockData> changedBlocks) {
        for (Map.Entry<Block, BlockData> entry : changedBlocks.entrySet())
            entry.getKey().setBlockData(entry.getValue(), false);
        changedBlocks.clear();
        activeIglooBlocks.remove(bearId, changedBlocks);
    }

    @Override
    public void cleanup(MonsterInstance inst) {
        Map<Block, BlockData> blocks = activeIglooBlocks.remove(inst.getEntity().getUniqueId());
        if (blocks == null)
            return;
        for (Map.Entry<Block, BlockData> entry : blocks.entrySet())
            entry.getKey().setBlockData(entry.getValue(), false);
        blocks.clear();
    }

    private Player nearestMember(PolarBear bear) {
        Player nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        for (Player player : onlineMembers(bear.getWorld())) {
            double distance = player.getLocation().distanceSquared(bear.getLocation());
            if (distance < nearestDistance) {
                nearestDistance = distance;
                nearest = player;
            }
        }
        return nearest;
    }

    private List<Player> onlineMembers(World world) {
        List<Player> players = new ArrayList<>();
        for (UUID member : members) {
            Player player = Bukkit.getPlayer(member);
            if (player != null && player.isOnline() && !player.isDead()
                    && player.getGameMode() != GameMode.SPECTATOR && player.getWorld().equals(world))
                players.add(player);
        }
        return players;
    }

    private boolean isValidBear(PolarBear bear) {
        return bear != null && bear.isValid() && !bear.isDead();
    }

    private double flatDistanceSquared(Location first, Location second) {
        double dx = first.getX() - second.getX();
        double dz = first.getZ() - second.getZ();
        return dx * dx + dz * dz;
    }
}
