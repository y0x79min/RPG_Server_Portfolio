package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class MineshaftRockfallSkill implements MonsterSkill {

    private final Plugin plugin;
    private final Random random = new Random();

    private static final long COOLDOWN_TICKS = 20L * 12L;   // 12초
    private static final long CAST_TICKS = 20L*2L;        // 3초
    private static final double TRIGGER_RANGE = 30.0;       // 30칸 내 플레이어 기준

    private static final int MARKS_PER_PLAYER = 8;          // 발밑 1 + 주변 7
    private static final int RANDOM_MARKS_PER_PLAYER = 7;   // 주변 랜덤 7개

    private static final double FALL_START_HEIGHT = 10.0;   // 기본 시작 높이
    private static final double EXTRA_START_HEIGHT_RANDOM = 5.0; // 추가 높이 0~5
    private static final double FALL_SPEED_PER_TICK = 0.55; // 기본 낙하속도
    private static final double HIT_RADIUS_XZ = 1.2;
    private static final double HIT_RADIUS_Y = 1.5;

    // 캐스팅 중 바닥 마킹 위치
    private final Map<UUID, List<Location>> markedLocations = new HashMap<>();
    private final Map<UUID, List<BlockDisplay>> activeMarks = new HashMap<>();
    private final Map<UUID, List<Entity>> activeVisuals = new HashMap<>();
    // 캐스팅 중 반복 이펙트 태스크
    private final Map<UUID, Integer> castEffectTasks = new HashMap<>();

    public MineshaftRockfallSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "mineshaft_rockfall";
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
        if( ThreadLocalRandom.current().nextDouble() > 0.10 ) return false;
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Zombie zombie)) return false;
        if (!inst.getStats().isBoss()) return false;
        if (zombie.isDead() || !zombie.isValid()) return false;

        Map<UUID, Double> damageByPlayer = inst.getDamageByPlayer();
        if (damageByPlayer == null || damageByPlayer.isEmpty()) return false;

        for (UUID uuid : damageByPlayer.keySet()) {
            Player player = Bukkit.getPlayer(uuid);
            if (!isValidTargetPlayer(zombie, player)) continue;

            if (player.getLocation().distanceSquared(zombie.getLocation()) <= TRIGGER_RANGE * TRIGGER_RANGE) {
                return true;
            }
        }

        return false;
    }
    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Zombie zombie)) return;
        if (zombie.isDead() || !zombie.isValid()) return;

        UUID casterId = zombie.getUniqueId();

        cancelCastTask(casterId);

        List<Location> marks = collectMarkLocations(zombie, inst);
        if (marks.isEmpty()) return;

        markedLocations.put(casterId, marks);
        activeMarks.put(casterId, spawnWarningMarks(zombie.getWorld(), marks));

        BukkitRunnable task = new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!zombie.isValid() || zombie.isDead()) {
                    cleanup(casterId);
                    cancel();
                    return;
                }

                World world = zombie.getWorld();

                // 캐스팅 시작 후 1초까지만 점프
                if (tick < 20 && zombie.isOnGround()) {
                    Vector v = zombie.getVelocity();
                    v.setY(0.42);
                    zombie.setVelocity(v);
                }

                // 쾅쾅쾅 경고음
                if (tick % 10 == 0) {
                    world.playSound(
                            zombie.getLocation(),
                            Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR,
                            SoundCategory.HOSTILE,
                            1.0f,
                            0.75f
                    );
                    world.playSound(
                            zombie.getLocation(),
                            Sound.ENTITY_GENERIC_EXPLODE,
                            SoundCategory.HOSTILE,
                            0.55f,
                            1.6f
                    );
                }

                // 바닥 빨간 표시
                for (Location loc : marks) {
                    spawnWarningLine(world, loc);
                    Location p = loc.clone().add(0.5, 0.1, 0.5);

                    world.spawnParticle(
                            Particle.DUST,
                            p,
                            10,
                            0.35, 0.03, 0.35,
                            0.0,
                            new Particle.DustOptions(Color.RED, 1.2f)
                    );

                    world.spawnParticle(
                            Particle.DUST,
                            p.clone().add(0, 0.05, 0),
                            5,
                            0.18, 0.01, 0.18,
                            0.0,
                            new Particle.DustOptions(Color.fromRGB(255, 80, 80), 0.9f)
                    );
                }

                tick += 2;
                if (tick >= CAST_TICKS) {
                    cancel();
                }
            }
        };

        int taskId = task.runTaskTimer(plugin, 0L, 2L).getTaskId();
        castEffectTasks.put(casterId, taskId);
    }

    @Override
    public void cast(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Zombie zombie)) return;
        if (zombie.isDead() || !zombie.isValid()) return;

        UUID casterId = zombie.getUniqueId();

        List<Location> marks = markedLocations.remove(casterId);
        List<BlockDisplay> displays = activeMarks.remove(casterId);
        cancelCastTask(casterId);

        if (marks == null || marks.isEmpty()) return;

        for (int i = 0; i < marks.size(); i++) {
            BlockDisplay mark = displays != null && i < displays.size() ? displays.get(i) : null;
            spawnFallingRock(inst, marks.get(i), mark);
        }
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (caster == null) return;

        UUID casterId = caster.getUniqueId();
        cancelCastTask(casterId);
        markedLocations.remove(casterId);
        removeMarks(casterId);
    }

    @Override
    public void cleanup(MonsterInstance inst) {
        LivingEntity caster = inst == null ? null : inst.getEntity();
        if (caster == null) return;
        cleanup(caster.getUniqueId());
    }

    private void cleanup(UUID casterId) {
        if (casterId == null) return;

        cancelCastTask(casterId);
        markedLocations.remove(casterId);
        removeMarks(casterId);
        removeActiveVisuals(casterId);
    }

    private void cancelCastTask(UUID casterId) {
        Integer oldTaskId = castEffectTasks.remove(casterId);
        if (oldTaskId != null) {
            Bukkit.getScheduler().cancelTask(oldTaskId);
        }
    }

    private List<BlockDisplay> spawnWarningMarks(World world, List<Location> marks) {
        List<BlockDisplay> result = new ArrayList<>();
        if (world == null) return result;

        for (Location ground : marks) {
            Location loc = ground.clone().add(0.5, 0.03, 0.5);
            BlockDisplay mark = (BlockDisplay) world.spawnEntity(loc, EntityType.BLOCK_DISPLAY);
            mark.setBlock(Material.RED_STAINED_GLASS.createBlockData());
            mark.setBillboard(Display.Billboard.FIXED);
            mark.setPersistent(false);
            mark.setBrightness(new Display.Brightness(15, 15));
            mark.setGlowColorOverride(Color.RED);
            mark.setGlowing(true);
            mark.setTransformation(new Transformation(
                    new Vector3f(-1.1f, 0f, -1.1f),
                    new Quaternionf(),
                    new Vector3f(2.2f, 0.035f, 2.2f),
                    new Quaternionf()
            ));
            result.add(mark);
        }

        return result;
    }

    private void spawnWarningLine(World world, Location ground) {
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(255, 35, 35), 1.05f);
        Location base = ground.clone().add(0.5, 0.2, 0.5);
        for (double y = 0.0; y <= 2.0; y += 0.18) {
            world.spawnParticle(Particle.DUST, base.clone().add(0, y, 0), 2, 0.015, 0.015, 0.015, 0.0, dust);
        }
    }

    private void removeMarks(UUID casterId) {
        List<BlockDisplay> displays = activeMarks.remove(casterId);
        if (displays == null) return;

        for (BlockDisplay display : displays) {
            if (display != null && display.isValid()) {
                display.remove();
            }
            untrackVisual(casterId, display);
        }
    }

    private void trackVisual(UUID casterId, Entity entity) {
        if (casterId == null || entity == null) return;
        activeVisuals.computeIfAbsent(casterId, k -> new ArrayList<>()).add(entity);
    }

    private void untrackVisual(UUID casterId, Entity entity) {
        if (casterId == null || entity == null) return;

        List<Entity> visuals = activeVisuals.get(casterId);
        if (visuals == null) return;

        visuals.remove(entity);
        if (visuals.isEmpty()) {
            activeVisuals.remove(casterId);
        }
    }

    private void removeActiveVisuals(UUID casterId) {
        List<Entity> visuals = activeVisuals.remove(casterId);
        if (visuals == null) return;

        for (Entity visual : visuals) {
            if (visual != null && visual.isValid()) {
                visual.remove();
            }
        }
    }

    private boolean isValidTargetPlayer(Zombie zombie, Player player) {
        if (player == null) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (player.getGameMode() == GameMode.SPECTATOR) return false;
        return player.getWorld().equals(zombie.getWorld());
    }

    private List<Location> collectMarkLocations(Zombie zombie, MonsterInstance inst) {
        List<Location> result = new ArrayList<>();
        Set<String> used = new HashSet<>();

        Map<UUID, Double> damageByPlayer = inst.getDamageByPlayer();
        if (damageByPlayer == null || damageByPlayer.isEmpty()) return result;

        for (UUID uuid : damageByPlayer.keySet()) {
            Player player = Bukkit.getPlayer(uuid);
            if (!isValidTargetPlayer(zombie, player)) continue;
            if (player.getLocation().distanceSquared(zombie.getLocation()) > TRIGGER_RANGE * TRIGGER_RANGE) continue;

            int before = result.size();

            // 1개: 무조건 플레이어 발밑 바닥
            Location playerGround = findGroundAtPlayer(player.getLocation());
            if (playerGround != null) {
                addUnique(result, used, playerGround);
            }

            // 주변 랜덤 7개
            int added = 0;
            int tries = 0;

            while (added < RANDOM_MARKS_PER_PLAYER && tries < 120) {
                tries++;

                Location nearby = findValidGroundAround(player.getLocation(), 6);
                if (nearby != null && addUnique(result, used, nearby)) {
                    added++;
                }
            }

            // 최소 개수 보정
            while (result.size() - before < MARKS_PER_PLAYER && tries < 200) {
                tries++;

                Location nearby = findValidGroundAround(player.getLocation(), 6);
                if (nearby != null) {
                    addUnique(result, used, nearby);
                }
            }
        }

        return result;
    }

    private boolean addUnique(List<Location> list, Set<String> used, Location loc) {
        String key = loc.getBlockX() + ":" + loc.getBlockY() + ":" + loc.getBlockZ();
        if (used.contains(key)) return false;

        used.add(key);
        list.add(loc);
        return true;
    }

    private Location findGroundAtPlayer(Location playerLoc) {
        World world = playerLoc.getWorld();
        if (world == null) return null;

        int x = playerLoc.getBlockX();
        int z = playerLoc.getBlockZ();
        int startY = Math.min(world.getMaxHeight() - 2, playerLoc.getBlockY() + 2);
        int minY = Math.max(world.getMinHeight() + 1, playerLoc.getBlockY() - 6);

        for (int y = startY; y >= minY; y--) {
            Block ground = world.getBlockAt(x, y - 1, z);
            Block air1 = world.getBlockAt(x, y, z);
            Block air2 = world.getBlockAt(x, y + 1, z);

            if (!ground.getType().isAir()
                    && ground.getType().isSolid()
                    && air1.getType().isAir()
                    && air2.getType().isAir()) {
                return new Location(world, x, y, z);
            }
        }

        return null;
    }

    private Location findValidGroundAround(Location center, int radius) {
        World world = center.getWorld();
        if (world == null) return null;

        int baseY = center.getBlockY();

        for (int i = 0; i < 50; i++) {
            int x = center.getBlockX() + random.nextInt(radius * 2 + 1) - radius;
            int z = center.getBlockZ() + random.nextInt(radius * 2 + 1) - radius;

            int minY = Math.max(world.getMinHeight() + 1, baseY - 8);
            int maxY = Math.min(world.getMaxHeight() - 2, baseY + 8);

            for (int y = maxY; y >= minY; y--) {
                Block ground = world.getBlockAt(x, y - 1, z);
                Block air1 = world.getBlockAt(x, y, z);
                Block air2 = world.getBlockAt(x, y + 1, z);

                if (!ground.getType().isAir()
                        && ground.getType().isSolid()
                        && air1.getType().isAir()
                        && air2.getType().isAir()) {
                    return new Location(world, x, y, z);
                }
            }
        }

        return null;
    }

    private void spawnFallingRock(MonsterInstance inst, Location groundLoc, BlockDisplay mark) {
        LivingEntity caster = inst.getEntity();
        UUID casterId = caster == null ? null : caster.getUniqueId();
        World world = groundLoc.getWorld();
        if (world == null) return;

        double startHeight = FALL_START_HEIGHT + (random.nextDouble() * EXTRA_START_HEIGHT_RANDOM);
        double fallSpeed = FALL_SPEED_PER_TICK * (0.5 + (random.nextDouble() * 0.5));

        Location start = groundLoc.clone().add(0.5, startHeight, 0.5);

        BlockDisplay rock = (BlockDisplay) world.spawnEntity(start, EntityType.BLOCK_DISPLAY);
        BlockData stone = Material.STONE.createBlockData();

        rock.setBlock(stone);
        rock.setBillboard(Display.Billboard.FIXED);
        rock.setPersistent(false);
        rock.setGlowing(true);
        rock.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                new Quaternionf(),
                new Vector3f(1.4f, 1.4f, 1.4f),
                new Quaternionf()
        ));
        trackVisual(casterId, mark);
        trackVisual(casterId, rock);

        world.playSound(
                start,
                Sound.ENTITY_ENDER_DRAGON_FLAP,
                SoundCategory.HOSTILE,
                0.45f,
                1.8f
        );

        double damage = inst.getStats().getAttack() * 5.0;

        new BukkitRunnable() {
            double y = start.getY();

            @Override
            public void run() {
                if (!rock.isValid() || caster.isDead() || !caster.isValid()) {
                    removeVisual(casterId, mark);
                    removeVisual(casterId, rock);
                    cancel();
                    return;
                }

                y -= fallSpeed;

                Location current = new Location(
                        world,
                        groundLoc.getX() + 0.5,
                        y,
                        groundLoc.getZ() + 0.5
                );

                rock.teleport(current);

                world.spawnParticle(
                        Particle.DUST,
                        current,
                        3,
                        0.12, 0.12, 0.12,
                        0.0,
                        new Particle.DustOptions(Color.fromRGB(255, 70, 70), 1.0f)
                );

                for (Entity e : world.getNearbyEntities(
                        current,
                        HIT_RADIUS_XZ, HIT_RADIUS_Y, HIT_RADIUS_XZ,
                        ent -> ent instanceof Player
                )) {
                    Player p = (Player) e;
                    if (!p.isOnline() || p.isDead()) continue;

                    damagePlayer(inst, p, damage);
                    world.playSound(current, Sound.ENTITY_PLAYER_HURT, SoundCategory.PLAYERS, 1.0f, 0.8f);
                    world.spawnParticle(Particle.BLOCK, current, 18, 0.35, 0.2, 0.35, stone);

                    removeVisual(casterId, mark);
                    removeVisual(casterId, rock);
                    cancel();
                    return;
                }

                if (y <= groundLoc.getY() + 0.9) {
                    world.playSound(current, Sound.BLOCK_STONE_BREAK, SoundCategory.HOSTILE, 1.0f, 0.7f);
                    world.playSound(current, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 0.55f, 1.7f);
                    world.spawnParticle(Particle.BLOCK, current, 24, 0.45, 0.2, 0.45, stone);

                    for (Entity e : world.getNearbyEntities(
                            current,
                            HIT_RADIUS_XZ, HIT_RADIUS_Y, HIT_RADIUS_XZ,
                            ent -> ent instanceof Player
                    )) {
                        Player p = (Player) e;
                        if (!p.isOnline() || p.isDead()) continue;
                        damagePlayer(inst, p, damage);
                    }

                    removeVisual(casterId, mark);
                    removeVisual(casterId, rock);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void removeVisual(UUID casterId, Entity entity) {
        if (entity != null && entity.isValid()) {
            entity.remove();
        }
        untrackVisual(casterId, entity);
    }
}
