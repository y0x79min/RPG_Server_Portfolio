package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Silverfish;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class StrongholdSilverfishBurrowBurstSkill implements MonsterSkill {

    private final Plugin plugin;
    private final long cooldownTicks;
    private final String id;
    private final double warningRadius;
    private final double hitRadius;

    private static final long COOLDOWN_TICKS = 3L * 20L;   // 10초
    private static final long CAST_LOCK_TICKS = 5L * 20L;   // 다른 스킬 봉인 5초

    // 액션 세부 타이밍
    private static final long JUMP_TICKS = 10L;             // 0.5초
    private static final long BURROW_TICKS = 13L;           // 기존 10틱 -> 13틱 (약 30% 느리게)
    private static final long HIDDEN_TICKS = 20L;           // 1.0초
    private static final long WARNING_TICKS = 12L;          // 0.6초
    private static final long EMERGE_TICKS = 4L;            // 0.2초
    private static final long DEBRIS_TICKS = 10L;           // 0.5초
    private static final long ACTION_TICKS =
            JUMP_TICKS + BURROW_TICKS + HIDDEN_TICKS + WARNING_TICKS + 1L + EMERGE_TICKS + DEBRIS_TICKS;

    private static final double WARNING_RADIUS = 1.5;       // 지름 3블럭
    private static final double HIT_RADIUS = 1.5;
    private static final double DAMAGE_MULTIPLIER = 5.0;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, Boolean> prevGravity = new HashMap<>();
    private final Map<UUID, Boolean> prevInvisible = new HashMap<>();
    private final Map<UUID, Boolean> prevInvulnerable = new HashMap<>();
    private final Map<UUID, Boolean> prevGlowing = new HashMap<>();
    private final Map<UUID, Location> restoreLocations = new HashMap<>();
    private final Map<UUID, Integer> activeTasks = new HashMap<>();

    public StrongholdSilverfishBurrowBurstSkill(Plugin plugin) {
        this(plugin, COOLDOWN_TICKS, "stronghold_silverfish_burrow_burst");
    }

    public StrongholdSilverfishBurrowBurstSkill(Plugin plugin, long cooldownTicks, String id) {
        this(plugin, cooldownTicks, id, WARNING_RADIUS, HIT_RADIUS);
    }

    public StrongholdSilverfishBurrowBurstSkill(Plugin plugin,
                                                long cooldownTicks,
                                                String id,
                                                double warningRadius,
                                                double hitRadius) {
        this.plugin = plugin;
        this.cooldownTicks = Math.max(0L, cooldownTicks);
        this.id = id == null || id.isBlank() ? "stronghold_silverfish_burrow_burst" : id;
        this.warningRadius = Math.max(0.1, warningRadius);
        this.hitRadius = Math.max(0.1, hitRadius);
    }

    @Override
    public String getId() {
        return id;
    }

    @Override
    public long getCooldownTicks() {
        return cooldownTicks;
    }

    @Override
    public long getCastTicks() {
        return CAST_LOCK_TICKS;
    }

    @Override
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        if( ThreadLocalRandom.current().nextDouble() > 0.10 ) return false;
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Silverfish silverfish)) return false;
        if (silverfish.isDead() || !silverfish.isValid()) return false;

        LivingEntity target = silverfish.getTarget();
        if (!(target instanceof Player player)) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (!player.getWorld().equals(silverfish.getWorld())) return false;

        return true;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Silverfish silverfish)) return;
        if (!(silverfish instanceof Mob mob)) return;
        final UUID casterId = silverfish.getUniqueId();
        cancelActiveTask(casterId);

        LivingEntity firstTarget = silverfish.getTarget();
        if (!(firstTarget instanceof Player target)) return;
        if (!target.isOnline() || target.isDead()) return;

        rememberState(silverfish);

        mob.setAI(false);
        silverfish.setGravity(false);
        silverfish.setVelocity(new Vector(0, 0, 0));
        silverfish.setFallDistance(0f);

        final UUID lockedTargetId = target.getUniqueId();
        final Location origin = silverfish.getLocation().clone();
        final World world = silverfish.getWorld();

        final long jumpStart = 0L;
        final long jumpEnd = jumpStart + JUMP_TICKS - 1L;

        final long burrowStart = jumpEnd + 1L;
        final long burrowEnd = burrowStart + BURROW_TICKS - 1L;

        final long hiddenStart = burrowEnd + 1L;
        final long hiddenEnd = hiddenStart + HIDDEN_TICKS - 1L;

        final long warningStart = hiddenEnd + 1L;
        final long warningEnd = warningStart + WARNING_TICKS - 1L;

        final long undergroundMoveTick = warningEnd + 1L;

        final long emergeStart = undergroundMoveTick + 1L;
        final long emergeEnd = emergeStart + EMERGE_TICKS - 1L;

        BukkitTask task = new BukkitRunnable() {
            long tick = 0L;

            Location lastKnownTargetLoc = target.getLocation().clone();
            Location warningCenter = null;
            Location undergroundStart = null;
            Location hiddenParkingLoc = null;
            boolean hidden = false;

            final Set<UUID> hitPlayers = new HashSet<>();

            @Override
            public void run() {
                if (!isValidCaster(silverfish)) {
                    restoreSilverfishState(silverfish);
                    cancel();
                    return;
                }

                Player lockedTarget = Bukkit.getPlayer(lockedTargetId);
                if (lockedTarget != null
                        && lockedTarget.isOnline()
                        && !lockedTarget.isDead()
                        && lockedTarget.getWorld().equals(world)) {
                    lastKnownTargetLoc = lockedTarget.getLocation().clone();
                }

                silverfish.setVelocity(new Vector(0, 0, 0));
                silverfish.setFallDistance(0f);

                // 0.0s ~ 0.5s : 위로 1블럭 점프
                if (tick <= jumpEnd) {
                    double progress = (tick - jumpStart + 1.0) / (double) JUMP_TICKS;
                    double eased = easeOutCubic(progress);

                    Location loc = origin.clone().add(0, eased * 1.0, 0);
                    setLookToward(loc, lastKnownTargetLoc.clone().add(0, 0.6, 0), silverfish.getEyeHeight());
                    forceTeleportPose(silverfish, loc);

                    world.spawnParticle(Particle.CLOUD, loc.clone().add(0, 0.15, 0), 4, 0.18, 0.05, 0.18, 0.01);
                    world.spawnParticle(
                            Particle.BLOCK,
                            loc.clone().subtract(0, 0.8, 0),
                            10,
                            0.22,
                            0.08,
                            0.22,
                            0.04,
                            getGroundParticleData(loc)
                    );

                    if (tick == jumpStart) {
                        world.playSound(loc, Sound.ENTITY_SILVERFISH_HURT, SoundCategory.HOSTILE, 1.2f, 0.7f);
                        world.playSound(loc, Sound.ENTITY_SILVERFISH_STEP, SoundCategory.HOSTILE, 1.1f, 0.65f);
                    }
                }

                // 0.5s ~ 1.15s : 몸을 더 확실히 숙이며 천천히 잠복
                else if (tick <= burrowEnd) {
                    double progress = (tick - burrowStart + 1.0) / (double) BURROW_TICKS;
                    double eased = easeInOutCubic(progress);

                    double startY = origin.getY() + 1.0;
                    double targetY = origin.getY() - 0.95;
                    double currentY = startY + ((targetY - startY) * eased);

                    Location loc = origin.clone();
                    loc.setY(currentY);

                    float yaw = computeYawToward(loc, lastKnownTargetLoc.clone().add(0, 0.6, 0));
                    float pitch = lerp(18f, 89f, eased); // 완전히 땅쪽으로 숙임
                    loc.setYaw(yaw);
                    loc.setPitch(pitch);

                    forceTeleportPose(silverfish, loc);
                    spawnBurrowParticles(world, loc, progress);

                    if (tick == burrowStart) {
                        world.playSound(loc, Sound.BLOCK_GRAVEL_BREAK, SoundCategory.HOSTILE, 1.2f, 0.8f);
                        world.playSound(loc, Sound.BLOCK_STONE_BREAK, SoundCategory.HOSTILE, 1.0f, 0.9f);
                    }

                    if (tick == burrowEnd) {
                        spawnBurrowFinishBurst(world, loc);

                        hiddenParkingLoc = findHiddenParking(loc);
                        hiddenParkingLoc.setYaw(loc.getYaw());
                        hiddenParkingLoc.setPitch(loc.getPitch());

                        silverfish.setGlowing(false);
                        silverfish.setInvisible(true);
                        silverfish.setInvulnerable(true);
                        forceTeleportPose(silverfish, hiddenParkingLoc);
                        hidden = true;

                        world.playSound(loc, Sound.BLOCK_GRAVEL_BREAK, SoundCategory.HOSTILE, 1.35f, 0.7f);
                        world.playSound(loc, Sound.BLOCK_STONE_BREAK, SoundCategory.HOSTILE, 1.2f, 0.75f);
                        world.playSound(loc, Sound.ENTITY_SILVERFISH_DEATH, SoundCategory.HOSTILE, 0.8f, 1.45f);
                    }
                }

                // 숨은 상태 유지
                else if (tick <= hiddenEnd) {
                    if (hidden && hiddenParkingLoc != null) {
                        forceTeleportPose(silverfish, hiddenParkingLoc);
                    }
                }

                // 경고 원 0.6초 유지
                else if (tick <= warningEnd) {
                    if (warningCenter == null) {
                        warningCenter = findSurfaceCenter(lastKnownTargetLoc);
                        restoreLocations.put(silverfish.getUniqueId(), warningCenter.clone().add(0, 1.0, 0));
                    }

                    spawnWarningCircle(world, warningCenter, tick - warningStart);

                    if (tick == warningStart) {
                        world.playSound(warningCenter, Sound.BLOCK_NOTE_BLOCK_BASEDRUM, SoundCategory.HOSTILE, 1.4f, 0.65f);
                        world.playSound(warningCenter, Sound.BLOCK_FIRE_EXTINGUISH, SoundCategory.HOSTILE, 1.0f, 0.8f);
                    }
                }

                // 경고 원 끝난 뒤 아래 10칸으로 이동
                else if (tick == undergroundMoveTick) {
                    if (warningCenter == null) {
                        warningCenter = findSurfaceCenter(lastKnownTargetLoc);
                        restoreLocations.put(silverfish.getUniqueId(), warningCenter.clone().add(0, 1.0, 0));
                    }

                    double y = warningCenter.getY() - 10.0;
                    double minY = world.getMinHeight() + 2.0;
                    if (y < minY) y = minY;

                    undergroundStart = warningCenter.clone();
                    undergroundStart.setY(y);
                    undergroundStart.setYaw(computeYawToward(undergroundStart, lastKnownTargetLoc.clone().add(0, 0.6, 0)));
                    undergroundStart.setPitch(-89f); // 하늘 방향

                    forceTeleportPose(silverfish, undergroundStart);
                    hidden = false;

                    world.playSound(warningCenter, Sound.ENTITY_SILVERFISH_AMBIENT, SoundCategory.HOSTILE, 1.3f, 0.55f);
                    world.playSound(warningCenter, Sound.BLOCK_STONE_BREAK, SoundCategory.HOSTILE, 1.1f, 0.7f);
                }

                // 솟구칠 때 하늘 방향으로 고개 든 채 올라옴
                else if (tick <= emergeEnd) {
                    silverfish.setGlowing(true);
                    silverfish.setInvisible(false);
                    if (warningCenter == null || undergroundStart == null) {
                        restoreSilverfishState(silverfish);
                        cancel();
                        return;
                    }

                    double progress = (tick - emergeStart + 1.0) / (double) EMERGE_TICKS;
                    if (progress > 1.0) progress = 1.0;

                    double eased = easeOutExpo(progress);
                    double endY = warningCenter.getY() + 1.0;
                    double currentY = undergroundStart.getY() + ((endY - undergroundStart.getY()) * eased);

                    Location loc = warningCenter.clone();
                    loc.setY(currentY);

                    float yaw = computeYawToward(loc, lastKnownTargetLoc.clone().add(0, 0.6, 0));
                    float pitch = lerp(-89f, -18f, eased); // 하늘 보고 올라오다가 끝에서 정면 복귀
                    loc.setYaw(yaw);
                    loc.setPitch(pitch);

                    forceTeleportPose(silverfish, loc);

                    spawnEmergeParticles(world, loc, progress);
                    damagePlayersOnBurst(inst, silverfish, warningCenter, hitPlayers);

                    if (tick == emergeStart) {
                        world.playSound(warningCenter, Sound.BLOCK_GRAVEL_BREAK, SoundCategory.HOSTILE, 1.25f, 0.65f);
                        world.playSound(warningCenter, Sound.BLOCK_STONE_BREAK, SoundCategory.HOSTILE, 1.3f, 0.7f);
                    }

                    if (tick == emergeEnd) {
                        Location finish = warningCenter.clone().add(0, 1.0, 0);
                        finish.setYaw(yaw);
                        finish.setPitch(0f);
                        forceTeleportPose(silverfish, finish);

                        silverfish.setInvulnerable(false);
                        silverfish.setGlowing(true);
                        world.playSound(finish, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 0.85f, 1.25f);
                        world.playSound(finish, Sound.BLOCK_STONE_BREAK, SoundCategory.HOSTILE, 1.5f, 0.7f);
                        world.playSound(finish, Sound.BLOCK_GRAVEL_BREAK, SoundCategory.HOSTILE, 1.45f, 0.78f);
                    }

                    silverfish.setGlowing(true);
                }

                // 잔파편
                else if (tick < ACTION_TICKS) {
                    Location loc = silverfish.getLocation().clone();

                    world.spawnParticle(Particle.BLOCK, loc, 8, 0.25, 0.18, 0.25, 0.06, Material.DIRT.createBlockData());
                    world.spawnParticle(Particle.BLOCK, loc, 8, 0.25, 0.18, 0.25, 0.06, Material.STONE.createBlockData());
                    world.spawnParticle(Particle.CLOUD, loc, 5, 0.18, 0.08, 0.18, 0.015);
                    world.spawnParticle(Particle.SMOKE, loc, 4, 0.16, 0.06, 0.16, 0.01);
                }

                else {
                    restoreSilverfishState(silverfish);

                    Player p = Bukkit.getPlayer(lockedTargetId);
                    if (p != null && p.isOnline() && !p.isDead() && p.getWorld().equals(world)) {
                        mob.setTarget(p);
                    }

                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
        activeTasks.put(casterId, task.getTaskId());
    }

    @Override
    public void cast(MonsterInstance inst) {
        // 시간 처리형
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof Silverfish silverfish) {
            restoreSilverfishState(silverfish);
        }
        le.setGlowing(true);
    }

    @Override
    public void cleanup(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof Silverfish silverfish) {
            cancelActiveTask(silverfish.getUniqueId());
            restoreSilverfishState(silverfish);
        }
    }

    private void cancelActiveTask(UUID casterId) {
        Integer taskId = activeTasks.remove(casterId);
        if (taskId != null) {
            Bukkit.getScheduler().cancelTask(taskId);
        }
    }

    private void damagePlayersOnBurst(MonsterInstance inst,
                                      Silverfish silverfish,
                                      Location center,
                                      Set<UUID> hitPlayers) {
        World world = center.getWorld();
        if (world == null) return;

        for (Entity entity : world.getNearbyEntities(center, hitRadius, 2.5, hitRadius, e -> e instanceof Player)) {
            Player player = (Player) entity;
            if (!player.isOnline() || player.isDead()) continue;
            if (hitPlayers.contains(player.getUniqueId())) continue;

            double dx = player.getLocation().getX() - center.getX();
            double dz = player.getLocation().getZ() - center.getZ();
            double distSq = dx * dx + dz * dz;
            if (distSq > hitRadius * hitRadius) continue;

            hitPlayers.add(player.getUniqueId());

            double damage = inst.getStats().getAttack() * DAMAGE_MULTIPLIER;
            damagePlayer(inst, player, damage);

            Vector knock = player.getLocation().toVector().subtract(center.toVector());
            knock.setY(0);

            if (knock.lengthSquared() < 0.0001) {
                knock = new Vector(
                        ThreadLocalRandom.current().nextDouble(-0.25, 0.25),
                        0,
                        ThreadLocalRandom.current().nextDouble(-0.25, 0.25)
                );
            }

            knock.normalize().multiply(0.48);
            knock.setY(0.82);
            player.setVelocity(knock);
        }
    }

    private void spawnBurrowParticles(World world, Location loc, double progress) {
        BlockData ground = getGroundParticleData(loc);
        BlockData dirt = Material.DIRT.createBlockData();
        BlockData stone = Material.STONE.createBlockData();

        double spread = 0.20 + (progress * 0.35);
        int count = 10 + (int) (progress * 18);

        Location base = loc.clone().subtract(0, 0.65, 0);

        world.spawnParticle(Particle.CLOUD, base, 8 + (int) (progress * 8), spread, 0.10, spread, 0.025);
        world.spawnParticle(Particle.SMOKE, base, 5 + (int) (progress * 5), spread, 0.08, spread, 0.01);

        world.spawnParticle(Particle.BLOCK, base, count, spread, 0.18, spread, 0.08, ground);
        world.spawnParticle(Particle.BLOCK, base, count / 2, spread, 0.16, spread, 0.07, dirt);
        world.spawnParticle(Particle.BLOCK, base, count / 2, spread, 0.16, spread, 0.07, stone);

        for (int i = 0; i < 8 + (int) (progress * 10); i++) {
            double angle = ThreadLocalRandom.current().nextDouble(0, Math.PI * 2.0);
            double power = ThreadLocalRandom.current().nextDouble(0.10, 0.24 + progress * 0.18);

            double x = Math.cos(angle) * power;
            double z = Math.sin(angle) * power;

            Location particleLoc = base.clone().add(
                    ThreadLocalRandom.current().nextDouble(-0.10, 0.10),
                    ThreadLocalRandom.current().nextDouble(0.0, 0.10),
                    ThreadLocalRandom.current().nextDouble(-0.10, 0.10)
            );

            world.spawnParticle(Particle.BLOCK, particleLoc, 2, x, 0.18 + progress * 0.18, z, 0.03, ground);
        }
    }

    private void spawnBurrowFinishBurst(World world, Location loc) {
        BlockData ground = getGroundParticleData(loc);
        BlockData dirt = Material.DIRT.createBlockData();
        BlockData stone = Material.STONE.createBlockData();

        Location center = loc.clone().subtract(0, 0.75, 0);

        world.spawnParticle(Particle.EXPLOSION, center.clone().add(0, 0.12, 0), 1, 0, 0, 0, 0);
        world.spawnParticle(Particle.CLOUD, center, 24, 0.40, 0.16, 0.40, 0.05);
        world.spawnParticle(Particle.SMOKE, center, 18, 0.35, 0.14, 0.35, 0.02);

        world.spawnParticle(Particle.BLOCK, center, 30, 0.45, 0.25, 0.45, 0.10, ground);
        world.spawnParticle(Particle.BLOCK, center, 18, 0.42, 0.22, 0.42, 0.08, dirt);
        world.spawnParticle(Particle.BLOCK, center, 18, 0.42, 0.22, 0.42, 0.08, stone);
    }

    private void spawnWarningCircle(World world, Location center, long localTick) {
        Particle.DustOptions outer = new Particle.DustOptions(Color.fromRGB(255, 25, 25), 1.8f);
        Particle.DustOptions inner = new Particle.DustOptions(Color.fromRGB(255, 120, 120), 1.2f);

        double y = center.getY() + 0.08;

        for (int i = 0; i < 42; i++) {
            double angle = (Math.PI * 2.0 / 42.0) * i;
            double x = Math.cos(angle) * warningRadius;
            double z = Math.sin(angle) * warningRadius;
            world.spawnParticle(Particle.DUST, center.clone().add(x, y - center.getY(), z), 1, 0, 0, 0, 0, outer);
        }

        for (int i = 0; i < 28; i++) {
            double angle = (Math.PI * 2.0 / 28.0) * i;
            double x = Math.cos(angle) * (warningRadius * 0.62);
            double z = Math.sin(angle) * (warningRadius * 0.62);
            world.spawnParticle(Particle.DUST, center.clone().add(x, y - center.getY(), z), 1, 0, 0, 0, 0, inner);
        }

        world.spawnParticle(Particle.SMOKE, center.clone().add(0, 0.04, 0), 4, 0.12, 0.02, 0.12, 0.01);
        world.spawnParticle(Particle.CLOUD, center.clone().add(0, 0.04, 0), 2, 0.08, 0.01, 0.08, 0.005);

        if (localTick % 2L == 0L) {
            world.spawnParticle(
                    Particle.DUST,
                    center.clone().add(0, y - center.getY(), 0),
                    3,
                    0.12,
                    0.0,
                    0.12,
                    0.0,
                    new Particle.DustOptions(Color.fromRGB(255, 60, 60), 1.4f)
            );
        }
    }

    private void spawnEmergeParticles(World world, Location loc, double progress) {
        BlockData ground = getGroundParticleData(loc);
        BlockData dirt = Material.DIRT.createBlockData();
        BlockData stone = Material.STONE.createBlockData();

        double spread = 0.22 + progress * 0.30;

        world.spawnParticle(Particle.CLOUD, loc, 16, spread, 0.18, spread, 0.05);
        world.spawnParticle(Particle.SMOKE, loc, 10, spread, 0.15, spread, 0.02);
        world.spawnParticle(Particle.BLOCK, loc, 22, spread, 0.30, spread, 0.11, ground);
        world.spawnParticle(Particle.BLOCK, loc, 12, spread, 0.28, spread, 0.10, dirt);
        world.spawnParticle(Particle.BLOCK, loc, 12, spread, 0.28, spread, 0.10, stone);

        for (int i = 0; i < 16; i++) {
            double angle = ThreadLocalRandom.current().nextDouble(0, Math.PI * 2.0);
            double speed = ThreadLocalRandom.current().nextDouble(0.14, 0.34);

            double ox = Math.cos(angle) * speed;
            double oz = Math.sin(angle) * speed;
            double oy = ThreadLocalRandom.current().nextDouble(0.18, 0.55);

            Location p = loc.clone().add(
                    ThreadLocalRandom.current().nextDouble(-0.16, 0.16),
                    ThreadLocalRandom.current().nextDouble(0.0, 0.30),
                    ThreadLocalRandom.current().nextDouble(-0.16, 0.16)
            );

            world.spawnParticle(Particle.BLOCK, p, 2, ox, oy, oz, 0.03, ground);
        }
    }

    private Location findSurfaceCenter(Location targetLoc) {
        World world = targetLoc.getWorld();
        if (world == null) return targetLoc.clone();

        Block feetBlock = targetLoc.getBlock();
        int startY = feetBlock.getY();

        for (int y = startY; y >= Math.max(world.getMinHeight(), startY - 6); y--) {
            Block block = world.getBlockAt(feetBlock.getX(), y, feetBlock.getZ());
            if (block.getType().isSolid()) {
                return block.getLocation().add(0.5, 1.05, 0.5);
            }
        }

        return feetBlock.getLocation().add(0.5, 0.1, 0.5);
    }

    private Location findHiddenParking(Location base) {
        World world = base.getWorld();
        if (world == null) return base.clone();

        double y = Math.max(world.getMinHeight() + 2.0, base.getY() - 4.0);
        Location loc = base.clone();
        loc.setY(y);
        return loc;
    }

    private BlockData getGroundParticleData(Location loc) {
        Block below = loc.clone().subtract(0, 1, 0).getBlock();
        if (below.getType().isSolid()) {
            return below.getBlockData();
        }
        return Material.STONE.createBlockData();
    }

    private void rememberState(Silverfish silverfish) {
        UUID id = silverfish.getUniqueId();
        prevAi.put(id, silverfish.hasAI());
        prevGravity.put(id, silverfish.hasGravity());
        prevInvisible.put(id, silverfish.isInvisible());
        prevInvulnerable.put(id, silverfish.isInvulnerable());
        prevGlowing.put(id, silverfish.isGlowing());
        restoreLocations.put(id, silverfish.getLocation().clone());
    }

    private void restoreSilverfishState(Silverfish silverfish) {
        UUID id = silverfish.getUniqueId();

        Boolean oldAi = prevAi.remove(id);
        silverfish.setAI(oldAi == null || oldAi);

        Boolean oldGravity = prevGravity.remove(id);
        silverfish.setGravity(oldGravity == null || oldGravity);

        Boolean oldInvisible = prevInvisible.remove(id);
        silverfish.setInvisible(oldInvisible != null && oldInvisible);

        Boolean oldInvulnerable = prevInvulnerable.remove(id);
        silverfish.setInvulnerable(oldInvulnerable != null && oldInvulnerable);

        Boolean oldGlowing = prevGlowing.remove(id);
        silverfish.setGlowing(oldGlowing != null && oldGlowing);

        Location restore = restoreLocations.remove(id);
        if (restore != null) {
            double y = silverfish.getLocation().getY();
            if (y > silverfish.getWorld().getMaxHeight() + 10 || y < silverfish.getWorld().getMinHeight() - 10) {
                forceTeleportPose(silverfish, restore);
            }
        }

        silverfish.setVelocity(new Vector(0, 0, 0));
        silverfish.setFallDistance(0f);
    }

    private boolean isValidCaster(Silverfish silverfish) {
        return silverfish != null && silverfish.isValid() && !silverfish.isDead();
    }

    private void forceTeleportPose(LivingEntity entity, Location loc) {
        Location target = loc.clone();
        entity.setRotation(target.getYaw(), target.getPitch());
        entity.teleport(target);
        entity.setRotation(target.getYaw(), target.getPitch());
    }

    private void setLookToward(Location base, Location targetLoc, double eyeHeight) {
        Vector from = base.toVector().add(new Vector(0, eyeHeight, 0));
        Vector dir = targetLoc.toVector().subtract(from);

        double x = dir.getX();
        double y = dir.getY();
        double z = dir.getZ();

        double xz = Math.sqrt(x * x + z * z);
        float yaw = (float) Math.toDegrees(Math.atan2(-x, z));
        float pitch = (float) Math.toDegrees(-Math.atan2(y, xz));

        base.setYaw(yaw);
        base.setPitch(pitch);
    }

    private float computeYawToward(Location from, Location to) {
        Vector dir = to.toVector().subtract(from.toVector());
        if (dir.lengthSquared() < 0.000001) {
            return from.getYaw();
        }
        return (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ()));
    }

    private float lerp(float start, float end, double t) {
        return (float) (start + ((end - start) * t));
    }

    private double easeOutCubic(double t) {
        return 1.0 - Math.pow(1.0 - t, 3.0);
    }

    private double easeInOutCubic(double t) {
        return t < 0.5
                ? 4.0 * t * t * t
                : 1.0 - Math.pow(-2.0 * t + 2.0, 3.0) / 2.0;
    }

    private double easeOutExpo(double t) {
        if (t >= 1.0) return 1.0;
        return 1.0 - Math.pow(2.0, -10.0 * t);
    }
}
