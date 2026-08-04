package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Lightable;
import org.bukkit.entity.Creaking;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterNameUtil;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class CreakingShadowEncirclementSkill implements MonsterSkill, Listener {

    private final Plugin plugin;
    private static final Map<UUID, ReturnPoint> ACTIVE_PLAYER_RETURN_LOCATIONS = new HashMap<>();

    private static final long COOLDOWN_TICKS = 20L * 10L;
    private static final long CAST_TICKS = 20L * 5L;

    private static final double TRIGGER_RANGE = 30.0;
    private static final long REVEAL_WINDOW_TICKS = 20L * 3L;
    private static final long ENRAGE_TICKS = 20L * 3L;

    private static final int DUMMY_COUNT_MAX = 9;
    private static final int DUMMY_COUNT_MIN = 5;

    // arena 중심 기준 5~9칸 범위에 진짜몹 1마리 + 분신 최대 9마리 랜덤 소환
    private static final double MIN_RING_RADIUS = 5.0;
    private static final double MAX_RING_RADIUS = 9.0;

    private static final long HIDE_DELAY_TICKS = 0L;
    private static final long TELEPORT_AFTER_HIDE_TICKS = 6L;
    private static final long MATERIALIZE_AFTER_TELEPORT_TICKS = 6L;

    private static final double FORCED_LOOK_RADIUS = 15.0;
    private static final float FORCED_LOOK_PITCH = 90.0f;

    // 원기둥 arena 설정
    private static final int ARENA_RADIUS = 10;
    private static final int ARENA_HEIGHT = 6;
    private static final double ARENA_RETURN_PLAYER_RADIUS = 11.0;

    // 스킬 끝난 뒤 arena 유지 시간
    private static final long ARENA_KEEP_AFTER_END_TICKS = 40L;

    // 원기둥 벽/바닥 랜덤 재료
    // WAXED_COPPER_BULB는 createRandomArenaBlockData()에서 켜진 상태로 따로 처리함
    private static final Material[] ARENA_BLOCK_MATERIALS = new Material[]{
            Material.WAXED_COPPER_BLOCK,
            Material.WAXED_OXIDIZED_COPPER,
            Material.TUFF_BRICKS,
            Material.WAXED_COPPER_BULB
    };

    private static final int Y_SEARCH_UP = 6;
    private static final int Y_SEARCH_DOWN = 1;

    // 강화 상태에서 플레이어 뒤통수 쫓기
    private static final double BEHIND_CHASE_DISTANCE = 1.7;
    private static final double BEHIND_CHASE_STOP_DISTANCE = 1.15;
    private static final double BEHIND_REPATH_MIN_DISTANCE = 0.45;
    private static final long BEHIND_CHASE_PERIOD = 2L;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, Integer> castTasks = new HashMap<>();
    private final Map<UUID, ShadowSequence> activeByCaster = new HashMap<>();
    private final Map<UUID, ShadowSequence> activeByReal = new HashMap<>();
    private final Set<UUID> dummyIds = new HashSet<>();

    // 스킬 arena로 바뀐 블록 좌표 보호용
    private final Set<BlockKey> activeArenaBlockKeys = new HashSet<>();

    // 스킬에 휘말린 플레이어는 스킬 끝날 때까지 블록 설치/파괴 금지
    private final Set<UUID> activeRestrictedPlayers = new HashSet<>();

    public CreakingShadowEncirclementSkill(Plugin plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void unregister() {
        HandlerList.unregisterAll(this);
        ACTIVE_PLAYER_RETURN_LOCATIONS.clear();
    }

    public static Location getActiveReturnLocation(UUID playerId) {
        if (playerId == null) return null;

        ReturnPoint point = ACTIVE_PLAYER_RETURN_LOCATIONS.get(playerId);
        if (point == null || point.location == null) return null;

        return point.location.clone();
    }

    @Override
    public String getId() {
        return "creaking_shadow_encirclement";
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
        if (ThreadLocalRandom.current().nextDouble() > 0.10) return false;

        LivingEntity le = inst.getEntity();
        if (!(le instanceof Creaking creaking)) return false;
        if (!isCasterValid(creaking)) return false;

        LivingEntity target = getCurrentTarget(creaking);
        if (!(target instanceof Player player)) return false;
        if (!isValidPlayer(creaking, player)) return false;

        return creaking.getLocation().distanceSquared(player.getLocation()) <= TRIGGER_RANGE * TRIGGER_RANGE;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Creaking creaking)) return;
        if (!isCasterValid(creaking)) return;

        LivingEntity t = getCurrentTarget(creaking);
        if (!(t instanceof Player target)) return;

        cancelCastTask(creaking.getUniqueId());
        cleanupSequence(creaking.getUniqueId(), true);

        lockCaster(creaking);
        faceTargetFlat(creaking, target.getLocation().clone().add(0, 1.0, 0));

        World world = creaking.getWorld();
        world.spawnParticle(Particle.LARGE_SMOKE, creaking.getLocation().clone().add(0, 1.0, 0),
                26, 0.35, 0.55, 0.35, 0.03);
        world.spawnParticle(Particle.SMOKE, creaking.getLocation().clone().add(0, 1.0, 0),
                18, 0.25, 0.45, 0.25, 0.02);
        world.playSound(creaking.getLocation(), Sound.BLOCK_TRIAL_SPAWNER_SPAWN_MOB, SoundCategory.HOSTILE, 1.0f, 0.7f);
        world.playSound(creaking.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 0.85f, 0.65f);

        ShadowSequence seq = new ShadowSequence(inst, creaking, target);
        activeByCaster.put(creaking.getUniqueId(), seq);
        activeByReal.put(creaking.getUniqueId(), seq);
        seq.start();
    }

    @Override
    public void cast(MonsterInstance inst) {
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le == null) return;

        cancelCastTask(le.getUniqueId());
        cleanupSequence(le.getUniqueId(), true);

        if (le instanceof Creaking creaking) {
            restoreCaster(creaking);
        }
    }

    @EventHandler
    public void onDummyDamage(EntityDamageEvent event) {
        Entity victim = event.getEntity();

        if (dummyIds.contains(victim.getUniqueId())) {
            event.setCancelled(true);
            return;
        }

        ShadowSequence seq = activeByReal.get(victim.getUniqueId());
        if (seq == null) return;
        if (!seq.revealActive) return;

        seq.onRealHit();
    }

    @EventHandler(ignoreCancelled = true)
    public void onProtectedArenaBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();

        // 스킬에 휘말린 플레이어는 스킬 중 블록 파괴 금지
        if (activeRestrictedPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
            player.sendMessage("§c스킬이 끝날 때까지 블록을 파괴할 수 없습니다.");
            return;
        }

        // 스킬로 생성/변경된 arena 블록은 다른 플레이어도 파괴 금지
        if (activeArenaBlockKeys.contains(BlockKey.of(event.getBlock()))) {
            event.setCancelled(true);
            player.sendMessage("§c이 블록은 현재 스킬로 생성된 임시 구조물입니다.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onProtectedArenaPlace(BlockPlaceEvent event) {
        Player player = event.getPlayer();

        // 스킬에 휘말린 플레이어는 스킬 중 블록 설치 금지
        if (activeRestrictedPlayers.contains(player.getUniqueId())) {
            event.setCancelled(true);
            player.sendMessage("§c스킬이 끝날 때까지 블록을 설치할 수 없습니다.");
            return;
        }

        // 스킬 arena로 보호 중인 좌표에는 다른 플레이어도 설치 금지
        if (activeArenaBlockKeys.contains(BlockKey.of(event.getBlockPlaced()))) {
            event.setCancelled(true);
            player.sendMessage("§c이 위치는 현재 스킬로 보호 중인 임시 공간입니다.");
        }
    }

    private void cleanupSequence(UUID casterId, boolean removeMapping) {
        ShadowSequence seq = activeByCaster.remove(casterId);
        if (seq == null) return;

        if (removeMapping) {
            activeByReal.remove(seq.real.getUniqueId());
        }

        seq.cleanup(true);
    }

    private final class ShadowSequence {
        private final UUID sequenceId = UUID.randomUUID();
        private final MonsterInstance inst;
        private final Creaking real;
        private final Player target;
        private final World world;

        private final List<Creaking> dummies = new ArrayList<>();
        private final List<Location> ringPositions = new ArrayList<>();

        // 임시 arena로 바꾼 블록 원본 저장
        private final Map<BlockPos, BlockSnapshot> arenaBlocks = new HashMap<>();

        // 스킬 시작 시 arena 중심 11칸 안에 있던 플레이어 원래 위치 저장
        private final Map<UUID, Location> returnLocations = new HashMap<>();

        private BukkitTask hideTask;
        private BukkitTask teleportTask;
        private BukkitTask materializeTask;
        private BukkitTask timeoutTask;
        private BukkitTask enrageEndTask;
        private BukkitTask arenaRestoreTask;
        private BukkitTask forcedLookTask;
        private BukkitTask behindChaseTask;

        private boolean cleaned = false;
        private boolean revealActive = false;
        private boolean enraged = false;
        private boolean arenaRestoreScheduled = false;

        private double originalAttackStat = 0.0;
        private double originalMoveSpeedStat = 0.0;
        private Double originalMoveAttribute = null;
        private Location lastBehindGoal = null;

        // 이번 요청: arena 중심은 무조건 타겟 플레이어 기준
        private Location arenaCenter = null;
        private int arenaBaseY = 0;

        // 스킬 시작 전 보스 원래 위치
        private Location originalRealLocation = null;

        private ShadowSequence(MonsterInstance inst, Creaking real, Player target) {
            this.inst = inst;
            this.real = real;
            this.target = target;
            this.world = real.getWorld();
        }

        private void start() {
            originalRealLocation = real.getLocation().clone();

            startForcedLookDown();
            applyRoot(target);

            hideTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (cleaned) return;

                if (!isCasterValid(real)) {
                    stopForcedLookDown();
                    cleanup(true);
                    return;
                }

                if (!target.isOnline() || target.isDead() || !target.getWorld().equals(world)) {
                    stopForcedLookDown();
                    cleanup(true);
                    return;
                }

                prepareArena();
                prepareRandomRingPositions();

                int usablePositionCount = Math.min(ringPositions.size(), DUMMY_COUNT_MAX + 1);
                if (usablePositionCount < DUMMY_COUNT_MIN + 1) {
                    stopForcedLookDown();
                    scheduleArenaRestore();
                    cleanup(true);
                    return;
                }

                hideRealBeforeTeleport();

                teleportTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (cleaned) return;

                    if (!isCasterValid(real)) {
                        stopForcedLookDown();
                        scheduleArenaRestore();
                        cleanup(true);
                        return;
                    }

                    if (!target.isOnline() || target.isDead() || !target.getWorld().equals(world)) {
                        stopForcedLookDown();
                        scheduleArenaRestore();
                        cleanup(true);
                        return;
                    }

                    int actualPositionCount = Math.min(ringPositions.size(), DUMMY_COUNT_MAX + 1);
                    if (actualPositionCount < DUMMY_COUNT_MIN + 1) {
                        stopForcedLookDown();
                        scheduleArenaRestore();
                        cleanup(true);
                        return;
                    }

                    int realIndex = ThreadLocalRandom.current().nextInt(actualPositionCount);
                    Location realLoc = ringPositions.get(realIndex);
                    teleportReal(realLoc);

                    stopForcedLookDown();

                    materializeTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                        if (cleaned) return;

                        if (!isCasterValid(real)) {
                            scheduleArenaRestore();
                            cleanup(true);
                            return;
                        }

                        if (!target.isOnline() || target.isDead() || !target.getWorld().equals(world)) {
                            scheduleArenaRestore();
                            cleanup(true);
                            return;
                        }

                        showRealAfterTeleport();

                        int spawnLimit = Math.min(ringPositions.size(), DUMMY_COUNT_MAX + 1);
                        for (int i = 0; i < spawnLimit; i++) {
                            if (i == realIndex) continue;
                            spawnDummy(ringPositions.get(i));
                        }

                        revealActive = true;

                        timeoutTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                            if (cleaned) return;
                            if (!revealActive) return;

                            revealActive = false;
                            removeDummies();
                            restoreCaster(real);
                            scheduleArenaRestore();
                            applyEnrage();
                        }, REVEAL_WINDOW_TICKS);

                    }, MATERIALIZE_AFTER_TELEPORT_TICKS);

                }, TELEPORT_AFTER_HIDE_TICKS);

            }, HIDE_DELAY_TICKS);
        }

        private void startForcedLookDown() {
            stopForcedLookDown();

            forcedLookTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (cleaned) {
                    stopForcedLookDown();
                    return;
                }

                if (!isCasterValid(real)) {
                    stopForcedLookDown();
                    return;
                }

                if (!target.isOnline() || target.isDead() || !target.getWorld().equals(world)) {
                    stopForcedLookDown();
                    return;
                }

                Location center = target.getLocation();
                double maxDistSq = FORCED_LOOK_RADIUS * FORCED_LOOK_RADIUS;

                for (Player p : world.getPlayers()) {
                    if (!isValidPlayer(real, p)) continue;
                    if (p.getLocation().distanceSquared(center) > maxDistSq) continue;
                    forceLookDown(p);
                }
            }, 0L, 1L);
        }

        private void stopForcedLookDown() {
            if (forcedLookTask != null) {
                forcedLookTask.cancel();
                forcedLookTask = null;
            }
        }

        private void forceLookDown(Player player) {
            try {
                player.setRotation(player.getLocation().getYaw(), FORCED_LOOK_PITCH);
            } catch (Throwable ignored) {
                try {
                    Location loc = player.getLocation().clone();
                    loc.setPitch(FORCED_LOOK_PITCH);
                    player.teleport(loc);
                } catch (Throwable ignored2) {
                }
            }
        }

        private void applyRoot(Player player) {
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, (int) REVEAL_WINDOW_TICKS, 10, false, false, true));
            player.addPotionEffect(new PotionEffect(PotionEffectType.JUMP_BOOST, (int) REVEAL_WINDOW_TICKS, 250, false, false, true));
            player.setFreezeTicks((int) REVEAL_WINDOW_TICKS + 20);

            new BukkitRunnable() {
                long t = 0;

                @Override
                public void run() {
                    if (!player.isOnline() || player.isDead()) {
                        cancel();
                        return;
                    }

                    player.setVelocity(new Vector(0, Math.min(player.getVelocity().getY(), 0), 0));

                    t++;
                    if (t >= REVEAL_WINDOW_TICKS) {
                        cancel();
                    }
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }

        // arena 중심은 무조건 스킬 타겟 플레이어 기준
        private Location chooseArenaCenter() {
            return target.getLocation().clone();
        }

        private void prepareArena() {
            arenaCenter = chooseArenaCenter();
            arenaBaseY = arenaCenter.getBlockY() - 1;

            rememberPlayersForReturn();

            int centerX = arenaCenter.getBlockX();
            int centerZ = arenaCenter.getBlockZ();

            int radiusSq = ARENA_RADIUS * ARENA_RADIUS;
            int innerRadius = ARENA_RADIUS - 1;
            int innerRadiusSq = innerRadius * innerRadius;

            int minWorldY = world.getMinHeight();
            int maxWorldY = world.getMaxHeight() - 1;

            int yMin = Math.max(minWorldY, arenaBaseY);
            int yMax = Math.min(maxWorldY, arenaBaseY + ARENA_HEIGHT);

            for (int dx = -ARENA_RADIUS; dx <= ARENA_RADIUS; dx++) {
                for (int dz = -ARENA_RADIUS; dz <= ARENA_RADIUS; dz++) {
                    int distSq = (dx * dx) + (dz * dz);
                    if (distSq > radiusSq) continue;

                    int x = centerX + dx;
                    int z = centerZ + dz;

                    boolean wall = distSq >= innerRadiusSq;

                    for (int y = yMin; y <= yMax; y++) {
                        Block block = world.getBlockAt(x, y, z);

                        if (y == arenaBaseY) {
                            // 원기둥 바닥 전체를 랜덤 블록으로 채움
                            setArenaBlockData(block, createRandomArenaBlockData());
                            continue;
                        }

                        if (wall) {
                            // 원기둥 외곽 벽
                            setArenaBlockData(block, createRandomArenaBlockData());
                        } else {
                            // 내부 공간은 공기로 비움
                            setArenaBlockData(block, Bukkit.createBlockData(Material.AIR));
                        }
                    }
                }
            }

            world.spawnParticle(Particle.SMOKE, arenaCenter.clone().add(0, 1.0, 0),
                    70, ARENA_RADIUS * 0.45, 1.2, ARENA_RADIUS * 0.45, 0.02);
            world.playSound(arenaCenter, Sound.BLOCK_TRIAL_SPAWNER_AMBIENT_OMINOUS, SoundCategory.HOSTILE, 1.0f, 0.65f);
        }

        private void setArenaBlockData(Block block, BlockData newData) {
            BlockData oldData = block.getBlockData();

            if (oldData.matches(newData)) return;

            BlockPos pos = new BlockPos(block.getX(), block.getY(), block.getZ());
            arenaBlocks.putIfAbsent(pos, new BlockSnapshot(block.getType(), oldData.clone()));

            // 이 좌표는 스킬 임시 구조물/공간으로 보호
            activeArenaBlockKeys.add(BlockKey.of(block));

            block.setBlockData(newData, false);
        }

        private BlockData createRandomArenaBlockData() {
            Material mat = ARENA_BLOCK_MATERIALS[ThreadLocalRandom.current().nextInt(ARENA_BLOCK_MATERIALS.length)];

            BlockData data = Bukkit.createBlockData(mat);

            // 밀랍칠한 구리 전구는 반드시 켜진 상태로 생성
            if (mat == Material.WAXED_COPPER_BULB && data instanceof Lightable lightable) {
                lightable.setLit(true);
            }

            return data;
        }

        private void rememberPlayersForReturn() {
            if (arenaCenter == null) return;

            double maxDistSq = ARENA_RETURN_PLAYER_RADIUS * ARENA_RETURN_PLAYER_RADIUS;

            for (Player p : world.getPlayers()) {
                if (!isValidPlayer(real, p)) continue;

                if (p.getLocation().distanceSquared(arenaCenter) <= maxDistSq) {
                    Location original = p.getLocation().clone();
                    returnLocations.putIfAbsent(p.getUniqueId(), original);
                    ACTIVE_PLAYER_RETURN_LOCATIONS.put(p.getUniqueId(), new ReturnPoint(sequenceId, original));

                    // 이 스킬에 휘말린 플레이어는 끝날 때까지 설치/파괴 금지
                    activeRestrictedPlayers.add(p.getUniqueId());
                }
            }
        }

        private void prepareRandomRingPositions() {
            ringPositions.clear();

            if (arenaCenter == null) return;

            ringPositions.addAll(generateRandomPositionsAroundArenaCenter(DUMMY_COUNT_MAX + 1));
        }

        private List<Location> generateRandomPositionsAroundArenaCenter(int count) {
            List<Location> results = new ArrayList<>();

            if (arenaCenter == null) return results;

            ThreadLocalRandom random = ThreadLocalRandom.current();

            int maxAttempts = count * 60;

            for (int attempt = 0; attempt < maxAttempts && results.size() < count; attempt++) {
                double angle = random.nextDouble(0.0, Math.PI * 2.0);
                double radius = random.nextDouble(MIN_RING_RADIUS, MAX_RING_RADIUS);

                double x = arenaCenter.getX() + Math.cos(angle) * radius;
                double z = arenaCenter.getZ() + Math.sin(angle) * radius;

                Location candidate = findPreferredSpawn(world, x, arenaBaseY + 1, z);
                if (candidate == null) continue;

                if (!isInsideArena(candidate, ARENA_RADIUS - 1.0)) continue;

                boolean tooClose = false;
                for (Location old : results) {
                    if (old.distanceSquared(candidate) < 1.6 * 1.6) {
                        tooClose = true;
                        break;
                    }
                }
                if (tooClose) continue;

                candidate.setYaw(computeYawTowards(candidate, target.getLocation()));
                candidate.setPitch(0.0f);
                results.add(candidate);
            }

            return results;
        }

        private boolean isInsideArena(Location loc, double radius) {
            if (arenaCenter == null) return false;
            if (!loc.getWorld().equals(arenaCenter.getWorld())) return false;

            double dx = loc.getX() - arenaCenter.getX();
            double dz = loc.getZ() - arenaCenter.getZ();

            return (dx * dx) + (dz * dz) <= radius * radius;
        }

        private void scheduleArenaRestore() {
            if (arenaRestoreScheduled) return;

            arenaRestoreScheduled = true;
            arenaRestoreTask = Bukkit.getScheduler().runTaskLater(plugin, this::restoreArenaAndReturnEntities, ARENA_KEEP_AFTER_END_TICKS);
        }

        private void restoreArenaAndReturnEntities() {
            restoreArenaBlocks();
            teleportRealBack();
            teleportRememberedPlayersBack();
        }

        private void restoreArenaBlocks() {
            if (arenaBlocks.isEmpty()) return;

            for (Map.Entry<BlockPos, BlockSnapshot> entry : arenaBlocks.entrySet()) {
                BlockPos pos = entry.getKey();
                BlockSnapshot snapshot = entry.getValue();

                Block block = world.getBlockAt(pos.x, pos.y, pos.z);

                Material now = block.getType();

                // 우리가 만든 공기 공간/벽/바닥일 때만 원복
                // 중간에 다른 시스템이 다른 블록으로 바꿨으면 덮어쓰지 않음
                if (now == Material.AIR || isArenaMaterial(now)) {
                    block.setBlockData(snapshot.data.clone(), false);
                }
            }

            // 이 arena가 저장한 좌표만 보호 해제
            for (BlockPos pos : arenaBlocks.keySet()) {
                activeArenaBlockKeys.remove(new BlockKey(world.getUID(), pos.x, pos.y, pos.z));
            }

            arenaBlocks.clear();
        }

        private boolean isArenaMaterial(Material mat) {
            for (Material arenaMat : ARENA_BLOCK_MATERIALS) {
                if (arenaMat == mat) return true;
            }
            return false;
        }

        private void teleportRealBack() {
            if (originalRealLocation == null) return;
            if (!isCasterValid(real)) return;
            if (originalRealLocation.getWorld() == null) return;
            if (!real.getWorld().equals(originalRealLocation.getWorld())) return;

            Location safe = findSafeReturnLocation(originalRealLocation);

            spawnSmokeBurst(real.getLocation().clone().add(0, 1.0, 0));

            real.teleport(safe);
            real.setVelocity(new Vector(0, 0, 0));

            if (target.isOnline() && !target.isDead() && target.getWorld().equals(real.getWorld())) {
                faceTargetFlat(real, target.getLocation().clone().add(0, 1.0, 0));
            }

            spawnSmokeBurst(real.getLocation().clone().add(0, 1.0, 0));
            world.playSound(real.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 0.75f, 0.65f);
        }

        private void teleportRememberedPlayersBack() {
            if (returnLocations.isEmpty()) return;

            for (Map.Entry<UUID, Location> entry : returnLocations.entrySet()) {
                Player p = Bukkit.getPlayer(entry.getKey());
                if (p == null || !p.isOnline() || p.isDead()) continue;

                Location original = entry.getValue();
                if (original == null || original.getWorld() == null) continue;
                if (!p.getWorld().equals(original.getWorld())) continue;

                Location safe = findSafeReturnLocation(original);
                p.teleport(safe);
                p.setVelocity(new Vector(0, 0, 0));
            }

            // 스킬에 휘말린 플레이어 설치/파괴 제한 해제
            for (UUID uuid : returnLocations.keySet()) {
                activeRestrictedPlayers.remove(uuid);
                clearActiveReturnLocation(uuid);
            }

            returnLocations.clear();
        }

        private void clearActiveReturnLocation(UUID playerId) {
            ReturnPoint point = ACTIVE_PLAYER_RETURN_LOCATIONS.get(playerId);
            if (point != null && sequenceId.equals(point.sequenceId)) {
                ACTIVE_PLAYER_RETURN_LOCATIONS.remove(playerId);
            }
        }

        private Location findSafeReturnLocation(Location original) {
            World w = original.getWorld();
            if (w == null) return original;

            int bx = original.getBlockX();
            int bz = original.getBlockZ();
            int baseY = original.getBlockY();

            int minY = w.getMinHeight() + 1;
            int maxY = w.getMaxHeight() - 2;

            // 원래 위치부터 위아래로 안전한 발 위치 탐색
            for (int dy = 0; dy <= 10; dy++) {
                int upY = baseY + dy;
                if (upY >= minY && upY <= maxY && canStandAt(w, bx, upY, bz)) {
                    Location loc = original.clone();
                    loc.setX(bx + 0.5);
                    loc.setY(upY);
                    loc.setZ(bz + 0.5);
                    return loc;
                }

                int downY = baseY - dy;
                if (downY >= minY && downY <= maxY && canStandAt(w, bx, downY, bz)) {
                    Location loc = original.clone();
                    loc.setX(bx + 0.5);
                    loc.setY(downY);
                    loc.setZ(bz + 0.5);
                    return loc;
                }
            }

            // 그래도 못 찾으면 최고 지형 위로 보냄
            int highestY = w.getHighestBlockYAt(bx, bz) + 1;
            Location fallback = original.clone();
            fallback.setX(bx + 0.5);
            fallback.setY(Math.min(Math.max(highestY, minY), maxY));
            fallback.setZ(bz + 0.5);
            return fallback;
        }

        private boolean canStandAt(World w, int bx, int y, int bz) {
            Material feet = w.getBlockAt(bx, y, bz).getType();
            Material head = w.getBlockAt(bx, y + 1, bz).getType();
            Material ground = w.getBlockAt(bx, y - 1, bz).getType();

            return feet.isAir() && head.isAir() && ground.isSolid();
        }

        private void hideRealBeforeTeleport() {
            try {
                real.setGlowing(false);
            } catch (Throwable ignored) {
            }

            try {
                real.setInvisible(true);
            } catch (Throwable ignored) {
            }
        }

        private void showRealAfterTeleport() {
            try {
                real.setInvisible(false);
            } catch (Throwable ignored) {
            }

            try {
                real.setGlowing(true);
            } catch (Throwable ignored) {
            }
        }

        private void teleportReal(Location loc) {
            spawnSmokeBurst(real.getLocation().clone().add(0, 1.0, 0));

            Location tp = loc.clone();
            tp.setYaw(computeYawTowards(tp, target.getLocation()));
            tp.setPitch(0.0f);

            real.teleport(tp);
            real.setVelocity(new Vector(0, 0, 0));
            faceTargetFlat(real, target.getLocation().clone().add(0, 1.0, 0));

            spawnSmokeBurst(real.getLocation().clone().add(0, 1.0, 0));
            world.playSound(real.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 0.9f, 0.55f);
        }

        private void spawnDummy(Location loc) {
            Creaking dummy = world.spawn(loc, Creaking.class, spawned -> {
                FieldBossSummonUtil.mark(plugin, spawned);
                spawned.setPersistent(false);
                spawned.setRemoveWhenFarAway(true);
                spawned.setInvulnerable(true);
                spawned.setSilent(true);
                spawned.setCollidable(false);
                spawned.setGlowing(true);

                try {
                    spawned.addPotionEffect(new PotionEffect(
                            PotionEffectType.GLOWING,
                            20 * 10,
                            0,
                            false,
                            false,
                            true
                    ));
                } catch (Throwable ignored) {
                }

                if (spawned instanceof Mob mob) {
                    mob.setAI(false);
                    mob.setAware(false);
                    mob.setTarget(target);

                    mob.getPersistentDataContainer().set(
                            new NamespacedKey(plugin, "mob_is_boss"),
                            PersistentDataType.BYTE,
                            (byte) 1
                    );
                }

                Location lookLoc = spawned.getLocation().clone();
                lookLoc.setYaw(computeYawTowards(lookLoc, target.getLocation()));
                lookLoc.setPitch(0.0f);
                spawned.teleport(lookLoc);
            });

            dummyIds.add(dummy.getUniqueId());
            dummies.add(dummy);

            spawnSmokeBurst(dummy.getLocation().clone().add(0, 1.0, 0));
            Bukkit.getScheduler().runTaskLater(plugin, () -> syncDummyHealth(dummy), 3L);
        }

        private void syncDummyHealth(Creaking dummy) {
            if (dummy == null || !dummy.isValid() || dummy.isDead()) return;
            if (!isCasterValid(real)) return;

            try {
                MonsterNameUtil.updateHpBar(dummy, inst.getStats());
            } catch (Throwable ignored) {
            }
        }

        private void onRealHit() {
            if (cleaned) return;
            if (!revealActive) return;

            revealActive = false;
            removeDummies();
            restoreCaster(real);
            scheduleArenaRestore();

            world.spawnParticle(Particle.CRIT, real.getLocation().clone().add(0, 1.0, 0),
                    14, 0.25, 0.4, 0.25, 0.02);
            world.playSound(real.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, SoundCategory.HOSTILE, 1.0f, 0.85f);
            world.playSound(real.getLocation(), Sound.BLOCK_TRIAL_SPAWNER_BREAK, SoundCategory.HOSTILE, 0.85f, 1.25f);

            cleanup(false);
        }

        private void applyEnrage() {
            if (!isCasterValid(real)) {
                cleanup(true);
                return;
            }

            enraged = true;

            try {
                originalAttackStat = inst.getStats().getAttack();
                originalMoveSpeedStat = inst.getStats().getMoveSpeed();

                inst.getStats().setAttack(originalAttackStat * 5.0);
                inst.getStats().setMoveSpeed(originalMoveSpeedStat * 5.0);
            } catch (Throwable ignored) {
            }

            try {
                AttributeInstance move = real.getAttribute(Attribute.MOVEMENT_SPEED);
                if (move != null) {
                    originalMoveAttribute = move.getBaseValue();
                    move.setBaseValue(originalMoveAttribute * 5.0);
                }
            } catch (Throwable ignored) {
            }

            if (real instanceof Mob mob) {
                mob.setAware(true);
                mob.setTarget(target);
            }

            world.spawnParticle(Particle.TRIAL_OMEN, real.getLocation().clone().add(0, 1.0, 0),
                    20, 0.35, 0.55, 0.35, 0.01);
            world.spawnParticle(Particle.SMOKE, real.getLocation().clone().add(0, 1.0, 0),
                    18, 0.28, 0.45, 0.28, 0.02);
            world.playSound(real.getLocation(), Sound.ENTITY_WARDEN_ATTACK_IMPACT, SoundCategory.HOSTILE, 0.9f, 1.35f);
            world.playSound(real.getLocation(), Sound.BLOCK_TRIAL_SPAWNER_AMBIENT_OMINOUS, SoundCategory.HOSTILE, 1.0f, 0.8f);

            startBehindChase();

            enrageEndTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
                removeEnrage();
                cleanup(false);
            }, ENRAGE_TICKS);
        }

        private void startBehindChase() {
            stopBehindChase();

            behindChaseTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
                if (cleaned || !enraged) {
                    stopBehindChase();
                    return;
                }

                if (!isCasterValid(real)) {
                    stopBehindChase();
                    return;
                }

                if (!target.isOnline() || target.isDead() || !target.getWorld().equals(world)) {
                    stopBehindChase();
                    return;
                }

                updateBehindChase();
            }, 0L, BEHIND_CHASE_PERIOD);
        }

        private void stopBehindChase() {
            if (behindChaseTask != null) {
                behindChaseTask.cancel();
                behindChaseTask = null;
            }
            lastBehindGoal = null;
        }

        private void updateBehindChase() {
            if (!(real instanceof Mob mob)) return;

            Location playerLoc = target.getLocation();
            Location goal = computeBehindGoal(playerLoc);

            Location realLoc = real.getLocation();
            double distSq = realLoc.distanceSquared(goal);

            faceTargetFlat(real, playerLoc.clone().add(0, 1.0, 0));

            if (distSq <= BEHIND_CHASE_STOP_DISTANCE * BEHIND_CHASE_STOP_DISTANCE) {
                Vector push = goal.toVector().subtract(realLoc.toVector());
                push.setY(0);

                if (push.lengthSquared() > 0.0001) {
                    push.normalize().multiply(0.18);
                    Vector merged = real.getVelocity().clone();
                    merged.setX(push.getX());
                    merged.setZ(push.getZ());
                    real.setVelocity(merged);
                }
                return;
            }

            if (lastBehindGoal == null || lastBehindGoal.distanceSquared(goal) >= BEHIND_REPATH_MIN_DISTANCE * BEHIND_REPATH_MIN_DISTANCE) {
                lastBehindGoal = goal.clone();
                try {
                    mob.getPathfinder().moveTo(goal, 1.0);
                } catch (Throwable ignored) {
                    Vector dir = goal.toVector().subtract(realLoc.toVector());
                    dir.setY(0);

                    if (dir.lengthSquared() > 0.0001) {
                        dir.normalize().multiply(0.28);
                        Vector merged = real.getVelocity().clone();
                        merged.setX(dir.getX());
                        merged.setZ(dir.getZ());
                        real.setVelocity(merged);
                    }
                }
            }
        }

        private Location computeBehindGoal(Location playerLoc) {
            Vector backward = playerLoc.getDirection().clone();
            backward.setY(0);

            if (backward.lengthSquared() < 0.0001) {
                backward = real.getLocation().toVector().subtract(playerLoc.toVector());
                backward.setY(0);
            }

            if (backward.lengthSquared() < 0.0001) {
                backward = new Vector(0, 0, 1);
            }

            backward.normalize().multiply(-BEHIND_CHASE_DISTANCE);

            double gx = playerLoc.getX() + backward.getX();
            double gz = playerLoc.getZ() + backward.getZ();

            Location spawn = findPreferredSpawn(world, gx, playerLoc.getY(), gz);
            if (spawn != null) {
                spawn.setYaw(computeYawTowards(spawn, playerLoc));
                spawn.setPitch(0.0f);
                return spawn;
            }

            Location fallback = playerLoc.clone().add(backward);
            fallback.setYaw(computeYawTowards(fallback, playerLoc));
            fallback.setPitch(0.0f);
            return fallback;
        }

        private void removeEnrage() {
            if (!enraged) return;
            enraged = false;

            stopBehindChase();

            try {
                inst.getStats().setAttack(originalAttackStat);
                inst.getStats().setMoveSpeed(originalMoveSpeedStat);
            } catch (Throwable ignored) {
            }

            try {
                AttributeInstance move = real.getAttribute(Attribute.MOVEMENT_SPEED);
                if (move != null && originalMoveAttribute != null) {
                    move.setBaseValue(originalMoveAttribute);
                }
            } catch (Throwable ignored) {
            }
        }

        private void removeDummies() {
            for (Creaking dummy : dummies) {
                if (dummy != null && dummy.isValid() && !dummy.isDead()) {
                    spawnSmokeBurst(dummy.getLocation().clone().add(0, 1.0, 0));
                    dummy.remove();
                }

                if (dummy != null) {
                    dummyIds.remove(dummy.getUniqueId());
                }
            }

            dummies.clear();
        }

        private void cleanup(boolean restoreReal) {
            if (cleaned) return;
            cleaned = true;

            if (hideTask != null) hideTask.cancel();
            if (teleportTask != null) teleportTask.cancel();
            if (materializeTask != null) materializeTask.cancel();
            if (timeoutTask != null) timeoutTask.cancel();
            if (enrageEndTask != null) enrageEndTask.cancel();
            if (arenaRestoreTask != null && !arenaRestoreScheduled) arenaRestoreTask.cancel();

            stopForcedLookDown();
            stopBehindChase();

            revealActive = false;

            removeDummies();
            removeEnrage();

            try {
                real.setInvisible(false);
            } catch (Throwable ignored) {
            }

            try {
                real.setGlowing(true);
            } catch (Throwable ignored) {
            }

            // arena 복구 예약이 안 되어있으면 즉시 복구
            // 이미 scheduleArenaRestore()가 걸려 있으면 40틱 후 복구되게 둠
            if (!arenaBlocks.isEmpty() && !arenaRestoreScheduled) {
                restoreArenaAndReturnEntities();
            }

            if (restoreReal && isCasterValid(real)) {
                restoreCaster(real);
            }

            activeByCaster.remove(real.getUniqueId());
            activeByReal.remove(real.getUniqueId());
        }
    }

    private Location findPreferredSpawn(World world, double x, double preferredY, double z) {
        int bx = (int) Math.floor(x);
        int bz = (int) Math.floor(z);
        int baseY = (int) Math.floor(preferredY);

        int minWorldY = world.getMinHeight() + 1;
        int maxWorldY = world.getMaxHeight() - 3;

        Location same = trySpawnAt(world, bx, baseY, bz);
        if (same != null) return same;

        for (int dy = 1; dy <= Y_SEARCH_UP; dy++) {
            int y = baseY + dy;
            if (y < minWorldY || y > maxWorldY) continue;

            Location loc = trySpawnAt(world, bx, y, bz);
            if (loc != null) return loc;
        }

        for (int dy = 1; dy <= Y_SEARCH_DOWN; dy++) {
            int y = baseY - dy;
            if (y < minWorldY || y > maxWorldY) continue;

            Location loc = trySpawnAt(world, bx, y, bz);
            if (loc != null) return loc;
        }

        return null;
    }

    private Location trySpawnAt(World world, int bx, int y, int bz) {
        Material feet = world.getBlockAt(bx, y, bz).getType();
        Material head = world.getBlockAt(bx, y + 1, bz).getType();
        Material ground = world.getBlockAt(bx, y - 1, bz).getType();

        boolean hasGround = ground.isSolid();
        if (!hasGround) return null;
        if (!feet.isAir()) return null;
        if (!head.isAir()) return null;

        return new Location(world, bx + 0.5, y, bz + 0.5);
    }

    private void lockCaster(Creaking creaking) {
        UUID id = creaking.getUniqueId();

        if (creaking instanceof Mob mob) {
            prevAi.put(id, mob.hasAI());
            mob.setAI(false);
            mob.setAware(false);
        }

        creaking.setVelocity(new Vector(0, 0, 0));
    }

    private void restoreCaster(Creaking creaking) {
        if (!(creaking instanceof Mob mob)) return;

        UUID id = creaking.getUniqueId();
        Boolean oldAi = prevAi.remove(id);

        mob.setAI(oldAi != null ? oldAi : true);
        mob.setAware(true);
        creaking.setVelocity(new Vector(0, 0, 0));
    }

    private void spawnSmokeBurst(Location loc) {
        World world = loc.getWorld();
        if (world == null) return;

        world.spawnParticle(Particle.LARGE_SMOKE, loc, 22, 0.32, 0.5, 0.32, 0.03);
        world.spawnParticle(Particle.SMOKE, loc, 16, 0.24, 0.4, 0.24, 0.02);
        world.spawnParticle(Particle.CLOUD, loc, 8, 0.18, 0.28, 0.18, 0.01);
    }

    private LivingEntity getCurrentTarget(Creaking creaking) {
        if (creaking instanceof Mob mob) {
            return mob.getTarget();
        }
        return null;
    }

    private boolean isValidPlayer(Creaking creaking, Player player) {
        if (player == null) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (player.getGameMode() == GameMode.SPECTATOR) return false;
        return player.getWorld().equals(creaking.getWorld());
    }

    private boolean isCasterValid(Creaking creaking) {
        return creaking != null && creaking.isValid() && !creaking.isDead();
    }

    private void cancelCastTask(UUID casterId) {
        Integer oldTaskId = castTasks.remove(casterId);
        if (oldTaskId != null) {
            Bukkit.getScheduler().cancelTask(oldTaskId);
        }
    }

    private void faceTargetFlat(LivingEntity caster, Location target) {
        Location loc = caster.getLocation().clone();
        loc.setYaw(computeYawTowards(loc, target));
        loc.setPitch(0.0f);
        caster.teleport(loc);
    }

    private float computeYawTowards(Location from, Location to) {
        double dx = to.getX() - from.getX();
        double dz = to.getZ() - from.getZ();
        return (float) Math.toDegrees(Math.atan2(-dx, dz));
    }

    private static final class BlockPos {
        private final int x;
        private final int y;
        private final int z;

        private BlockPos(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof BlockPos other)) return false;
            return x == other.x && y == other.y && z == other.z;
        }

        @Override
        public int hashCode() {
            return Objects.hash(x, y, z);
        }
    }

    private static final class BlockKey {
        private final UUID worldId;
        private final int x;
        private final int y;
        private final int z;

        private BlockKey(UUID worldId, int x, int y, int z) {
            this.worldId = worldId;
            this.x = x;
            this.y = y;
            this.z = z;
        }

        private static BlockKey of(Block block) {
            return new BlockKey(
                    block.getWorld().getUID(),
                    block.getX(),
                    block.getY(),
                    block.getZ()
            );
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) return true;
            if (!(obj instanceof BlockKey other)) return false;
            return x == other.x
                    && y == other.y
                    && z == other.z
                    && Objects.equals(worldId, other.worldId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(worldId, x, y, z);
        }
    }

    private static final class ReturnPoint {
        private final UUID sequenceId;
        private final Location location;

        private ReturnPoint(UUID sequenceId, Location location) {
            this.sequenceId = sequenceId;
            this.location = location == null ? null : location.clone();
        }
    }

    private static final class BlockSnapshot {
        private final Material type;
        private final BlockData data;

        private BlockSnapshot(Material type, BlockData data) {
            this.type = type;
            this.data = data;
        }
    }
}
