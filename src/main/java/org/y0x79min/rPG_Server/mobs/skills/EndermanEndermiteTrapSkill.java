package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.entity.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class EndermanEndermiteTrapSkill implements MonsterSkill {

    private final Plugin plugin;
    private final Random random = new Random();

    private static final long COOLDOWN_TICKS = 5L * 20L;   // 5초
    private static final long CAST_TICKS = 25L;            // 1초
    private static final long PREP_TICKS = 22L;            // 0.8초
    private static final long RELEASE_TICK = 22L;          // 0.8초 시점 살포
    private static final long DESPAWN_TICKS = 7L * 20L;    // 5초 유지

    private static final double TARGET_RANGE = 15.0;
    private static final int MITES_PER_PLAYER = 10;

    // 플레이어 주변 넓게 뿌리기
    private static final double SPAWN_RADIUS_MIN = 2.5;
    private static final double SPAWN_RADIUS_MAX = 8.0;

    // 플레이어 바로 밑/근처 금지
    private static final double FORBIDDEN_CENTER_RADIUS = 2.75;

    // 엔더마이트끼리 너무 붙지 않게
    private static final double MIN_DISTANCE_BETWEEN_MITES = 3.8;

    // 밟기 판정
    private static final double TRIGGER_RADIUS_XZ = 0.7;
    private static final double TRIGGER_RADIUS_Y = 1.1;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Set<UUID> triggeredMites = new HashSet<>();

    public EndermanEndermiteTrapSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "enderman_endermite_trap";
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
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Enderman enderman)) return false;
        if (le.isDead() || !le.isValid()) return false;

        LivingEntity target = enderman.getTarget();
        if (!(target instanceof Player player)) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (player.getGameMode() == GameMode.SPECTATOR) return false;
        if (!player.getWorld().equals(le.getWorld())) return false;

        return le.getLocation().distanceSquared(player.getLocation()) <= TARGET_RANGE * TARGET_RANGE;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Enderman caster)) return;
        if (caster.isDead() || !caster.isValid()) return;

        if (caster instanceof Mob mob) {
            prevAi.put(caster.getUniqueId(), mob.hasAI());
            mob.setAI(false);
        }
        caster.setVelocity(new Vector(0, 0, 0));

        World w = caster.getWorld();
        w.playSound(
                caster.getLocation(),
                Sound.ENTITY_WARDEN_SONIC_CHARGE,
                SoundCategory.HOSTILE,
                0.9f,
                1.7f
        );

        new BukkitRunnable() {
            long tick = 0;
            boolean released = false;

            @Override
            public void run() {
                if (caster.isDead() || !caster.isValid()) {
                    restoreAI(caster);
                    cancel();
                    return;
                }

                if (!inst.isCasting()) {
                    restoreAI(caster);
                    cancel();
                    return;
                }

                caster.setVelocity(new Vector(0, 0, 0));

                if (tick < PREP_TICKS) {
                    spawnCastingRing(caster, tick);

                        w.playSound(
                                caster.getLocation(),
                                Sound.ITEM_BOOK_PAGE_TURN,
                                SoundCategory.HOSTILE,
                                0.7f,
                                0.75f + (float) tick / 20.0f
                        );

                }

                if (!released && tick >= RELEASE_TICK) {
                    released = true;
                    spawnEndermites(inst, caster);

                    w.playSound(
                            caster.getLocation(),
                            Sound.ENTITY_ENDERMAN_TELEPORT,
                            SoundCategory.HOSTILE,
                            0.9f,
                            1.45f
                    );
                    w.playSound(
                            caster.getLocation(),
                            Sound.ENTITY_ENDERMITE_AMBIENT,
                            SoundCategory.HOSTILE,
                            1.2f,
                            0.9f
                    );
                }

                if (tick >= CAST_TICKS - 1) {
                    restoreAI(caster);
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        // 실제 발동은 onCastStart 내부 타이머에서 처리
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof Enderman caster) {
            restoreAI(caster);
        }
    }

    private void spawnCastingRing(Enderman caster, long tick) {
        World world = caster.getWorld();
        Location center = caster.getLocation().clone().add(0, 1.0, 0);

        for (int i = 0; i < 6; i++) {
            double angle = (tick * 0.28) + (Math.PI * 2 * i / 6.0);
            double radius = 0.9 + (0.15 * Math.sin((tick + i) * 0.35));
            double x = Math.cos(angle) * radius;
            double z = Math.sin(angle) * radius;
            double y = 0.15 + (0.35 * Math.sin((tick + i * 2) * 0.22));

            Location p = center.clone().add(x, y, z);
            world.spawnParticle(Particle.ENCHANT, p, 3, 0.04, 0.04, 0.04, 0.0);
            world.spawnParticle(Particle.WITCH, p, 1, 0.02, 0.02, 0.02, 0.0);
        }
    }

    private void spawnEndermites(MonsterInstance inst, Enderman caster) {
        List<Player> targets = getNearbyPlayers(caster, TARGET_RANGE);
        if (targets.isEmpty()) return;

        for (Player target : targets) {
            List<Location> spawnLocs = findSpawnLocationsAroundPlayer(target, MITES_PER_PLAYER);

            for (Location spawnLoc : spawnLocs) {
                Endermite mite = spawnTrapMite(spawnLoc);
                if (mite == null) continue;

                spawnReleaseEffect(spawnLoc);
                startTrapWatcher(inst, caster, mite);

                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (mite.isValid() && !mite.isDead()) {
                        mite.remove();
                    }
                    triggeredMites.remove(mite.getUniqueId());
                }, DESPAWN_TICKS);
            }
        }
    }

    private void startTrapWatcher(MonsterInstance inst, Enderman caster, Endermite mite) {
        new BukkitRunnable() {
            long lived = 0;

            @Override
            public void run() {
                if (!caster.isValid() || caster.isDead() || !mite.isValid() || mite.isDead()) {
                    if (mite.isValid() && !mite.isDead()) mite.remove();
                    triggeredMites.remove(mite.getUniqueId());
                    cancel();
                    return;
                }

                if (lived >= DESPAWN_TICKS) {
                    if (mite.isValid() && !mite.isDead()) mite.remove();
                    triggeredMites.remove(mite.getUniqueId());
                    cancel();
                    return;
                }

                Location loc = mite.getLocation().clone().add(0, 0.15, 0);
                World w = loc.getWorld();
                if (w == null) {
                    cancel();
                    return;
                }

                w.spawnParticle(
                        Particle.PORTAL,
                        loc,
                        1,
                        0.05, 0.03, 0.05,
                        0.01
                );

                Collection<Entity> nearby = w.getNearbyEntities(
                        mite.getLocation(),
                        TRIGGER_RADIUS_XZ,
                        TRIGGER_RADIUS_Y,
                        TRIGGER_RADIUS_XZ,
                        e -> e instanceof Player
                );

                for (Entity e : nearby) {
                    Player hit = (Player) e;
                    if (!hit.isOnline() || hit.isDead()) continue;
                    if (hit.getGameMode() == GameMode.SPECTATOR) continue;

                    if (triggeredMites.add(mite.getUniqueId())) {
                        triggerTrap(inst, caster, mite, hit);
                        if (mite.isValid() && !mite.isDead()) mite.remove();
                        cancel();
                        return;
                    }
                }

                lived++;
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void triggerTrap(MonsterInstance inst, Enderman caster, Endermite mite, Player hit) {
        World w = hit.getWorld();
        Location burst = hit.getLocation().clone().add(0, 0.6, 0);

        Particle.DustOptions purpleBig = new Particle.DustOptions(Color.fromRGB(185, 70, 255), 1.8f);
        Particle.DustOptions pinkSub = new Particle.DustOptions(Color.fromRGB(240, 120, 255), 1.2f);

        w.spawnParticle(Particle.DUST, burst, 24, 0.35, 0.35, 0.35, 0.0, purpleBig);
        w.spawnParticle(Particle.DUST, burst, 18, 0.25, 0.25, 0.25, 0.0, pinkSub);
        w.spawnParticle(Particle.PORTAL, burst, 30, 0.35, 0.35, 0.35, 0.2);
        w.spawnParticle(Particle.REVERSE_PORTAL, burst, 12, 0.2, 0.2, 0.2, 0.05);

        w.playSound(
                burst,
                Sound.BLOCK_RESPAWN_ANCHOR_DEPLETE,
                SoundCategory.HOSTILE,
                0.95f,
                1.35f
        );
        w.playSound(
                burst,
                Sound.ENTITY_ENDERMITE_DEATH,
                SoundCategory.HOSTILE,
                0.8f,
                1.2f
        );

        // 1초간 거의 못 움직이게
        hit.addPotionEffect(new PotionEffect(
                PotionEffectType.SLOWNESS,
                40,
                10,
                false,
                true,
                true
        ));

        damagePlayer(inst, hit, inst.getStats().getAttack());
    }

    private void spawnReleaseEffect(Location loc) {
        World w = loc.getWorld();
        if (w == null) return;

        Particle.DustOptions purple = new Particle.DustOptions(Color.fromRGB(165, 60, 255), 1.3f);

        w.spawnParticle(Particle.DUST, loc.clone().add(0, 0.2, 0), 12, 0.2, 0.15, 0.2, 0.0, purple);
        w.spawnParticle(Particle.PORTAL, loc.clone().add(0, 0.2, 0), 10, 0.25, 0.15, 0.25, 0.08);

        w.playSound(
                loc,
                Sound.ENTITY_ENDERMITE_STEP,
                SoundCategory.HOSTILE,
                0.7f,
                0.9f + random.nextFloat() * 0.4f
        );
    }

    private Endermite spawnTrapMite(Location loc) {
        World w = loc.getWorld();
        if (w == null) return null;

        return w.spawn(loc, Endermite.class, m -> {
            FieldBossSummonUtil.mark(plugin, m);
            m.setPersistent(false);
            m.setRemoveWhenFarAway(true);
            m.setSilent(true);
            m.setGlowing(true);
            m.setCustomNameVisible(false);
            m.setInvulnerable(true);
            m.setAI(false);
            m.setGravity(false);
            m.setVelocity(new Vector(0, 0, 0));
        });
    }

    private List<Location> findSpawnLocationsAroundPlayer(Player target, int amount) {
        List<Location> result = new ArrayList<>();
        Set<String> used = new HashSet<>();

        Location center = target.getLocation();
        World world = center.getWorld();
        if (world == null) return result;

        int tries = 0;
        while (result.size() < amount && tries < 250) {
            tries++;

            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = SPAWN_RADIUS_MIN + random.nextDouble() * (SPAWN_RADIUS_MAX - SPAWN_RADIUS_MIN);

            double dx = Math.cos(angle) * radius;
            double dz = Math.sin(angle) * radius;

            // 플레이어 바로 밑/근처 금지
            if ((dx * dx) + (dz * dz) < (FORBIDDEN_CENTER_RADIUS * FORBIDDEN_CENTER_RADIUS)) {
                continue;
            }

            int x = (int) Math.floor(center.getX() + dx);
            int z = (int) Math.floor(center.getZ() + dz);

            Location ground = findValidGroundAtXZ(world, x, z, center.getBlockY());
            if (ground == null) continue;

            Location groundCenter = ground.clone().add(0.5, 0, 0.5);

            // 플레이어와 너무 가까우면 제외
            if (groundCenter.distanceSquared(target.getLocation()) < (FORBIDDEN_CENTER_RADIUS * FORBIDDEN_CENTER_RADIUS)) {
                continue;
            }

            // 이미 뽑힌 엔더마이트와 너무 가까우면 제외
            boolean tooClose = false;
            for (Location other : result) {
                if (other.distanceSquared(ground) < (MIN_DISTANCE_BETWEEN_MITES * MIN_DISTANCE_BETWEEN_MITES)) {
                    tooClose = true;
                    break;
                }
            }
            if (tooClose) continue;

            String key = ground.getBlockX() + ":" + ground.getBlockY() + ":" + ground.getBlockZ();
            if (used.contains(key)) continue;

            used.add(key);
            result.add(ground.clone().add(0.5, 0.15, 0.5));
        }

        // 부족하면 완화해서라도 최대한 채움
        while (result.size() < amount && tries < 400) {
            tries++;

            int x = center.getBlockX() + random.nextInt(13) - 6;
            int z = center.getBlockZ() + random.nextInt(13) - 6;

            if (center.distanceSquared(new Location(world, x, center.getY(), z)) < (FORBIDDEN_CENTER_RADIUS * FORBIDDEN_CENTER_RADIUS)) {
                continue;
            }

            Location ground = findValidGroundAtXZ(world, x, z, center.getBlockY());
            if (ground == null) continue;

            String key = ground.getBlockX() + ":" + ground.getBlockY() + ":" + ground.getBlockZ();
            if (used.contains(key)) continue;

            used.add(key);
            result.add(ground.clone().add(0.5, 0.15, 0.5));
        }

        return result;
    }

    private Location findValidGroundAtXZ(World world, int x, int z, int baseY) {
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

        return null;
    }

    private List<Player> getNearbyPlayers(LivingEntity caster, double radius) {
        List<Player> result = new ArrayList<>();
        for (Player p : caster.getWorld().getPlayers()) {
            if (!p.isOnline() || p.isDead()) continue;
            if (p.getGameMode() == GameMode.SPECTATOR) continue;
            if (p.getLocation().distanceSquared(caster.getLocation()) <= radius * radius) {
                result.add(p);
            }
        }
        return result;
    }

    private void restoreAI(Enderman caster) {
        if (!(caster instanceof Mob mob)) return;

        Boolean old = prevAi.remove(caster.getUniqueId());
        if (old != null) mob.setAI(old);
        else mob.setAI(true);
    }
}
