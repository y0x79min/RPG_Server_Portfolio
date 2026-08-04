package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.entity.Evoker;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class EvokerBlueFlamePillarSkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 10L * 20L; // 10초
    private static final long CAST_TICKS = 3L * 20L;      // 3초

    private static final long PREP_TICKS = 60L;           // 2.5초
    private static final long ACTION_TICKS = 20L;         // 0.5초 발동모션

    private static final double TRIGGER_RANGE = 10.0;
    private static final double TARGET_RANGE = 20.0;
    private static final double MARK_RADIUS = 1.0;        // 지름 2블럭
    private static final double DAMAGE_RADIUS = 1.2;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();

    public EvokerBlueFlamePillarSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "evoker_blue_flame_pillar";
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
        if (!(le instanceof Evoker evoker)) return false;
        if (evoker.isDead() || !evoker.isValid()) return false;

        LivingEntity target = evoker.getTarget();
        if (!(target instanceof Player player)) return false;
        if (!isValidTargetPlayer(evoker, player)) return false;

        for (Player p : evoker.getWorld().getPlayers()) {
            if (!isValidTargetPlayer(evoker, p)) continue;
            if (p.getLocation().distanceSquared(evoker.getLocation()) <= TRIGGER_RANGE * TRIGGER_RANGE) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Evoker evoker)) return;
        if (evoker.isDead() || !evoker.isValid()) return;

        lockCaster(evoker);

        World world = evoker.getWorld();
        world.playSound(
                evoker.getLocation(),
                Sound.ENTITY_EVOKER_PREPARE_SUMMON,
                SoundCategory.HOSTILE,
                1.0f,
                0.85f
        );
        world.playSound(
                evoker.getLocation(),
                Sound.BLOCK_AMETHYST_BLOCK_CHIME,
                SoundCategory.HOSTILE,
                0.7f,
                0.6f
        );

        Map<UUID, Location> marked = new HashMap<>();

        new BukkitRunnable() {
            long tick = 0;

            @Override
            public void run() {
                if (!isCasterValid(evoker) || !inst.isCasting()) {
                    restoreCaster(evoker);
                    cancel();
                    return;
                }

                evoker.setVelocity(new Vector(0, 0, 0));

                if (tick < PREP_TICKS) {
                    LivingEntity currentTarget = evoker.getTarget();
                    if (currentTarget instanceof Player p && isValidTargetPlayer(evoker, p)) {
                        faceTargetFlat(evoker, p.getLocation().clone().add(0, 1.0, 0));
                    }

                    spawnPrepEffect(evoker, tick);

                    if (tick % 10L == 0L) {
                        world.playSound(
                                evoker.getLocation(),
                                Sound.BLOCK_BEACON_AMBIENT,
                                SoundCategory.HOSTILE,
                                0.45f,
                                1.4f
                        );
                    }
                } else {
                    if (tick == PREP_TICKS) {
                        world.playSound(
                                evoker.getLocation(),
                                Sound.ENTITY_EVOKER_CAST_SPELL,
                                SoundCategory.HOSTILE,
                                1.0f,
                                0.75f
                        );
                    }

                    liftHandsPose(evoker);
                    spawnHandRiseEffect(evoker, tick - PREP_TICKS);

                    List<Player> targets = getDamagedPlayersInRange(evoker, inst);
                    for (Player p : targets) {
                        Location markLoc = getGroundCenter(p.getLocation());
                        marked.put(p.getUniqueId(), markLoc);
                        spawnRedMark(markLoc);
                    }

                    if (tick == CAST_TICKS - 1) {
                        world.playSound(
                                evoker.getLocation(),
                                Sound.ENTITY_BLAZE_SHOOT,
                                SoundCategory.HOSTILE,
                                1.1f,
                                0.55f
                        );
                        world.playSound(
                                evoker.getLocation(),
                                Sound.ITEM_FIRECHARGE_USE,
                                SoundCategory.HOSTILE,
                                1.0f,
                                0.6f
                        );
                        triggerPillars(inst, evoker, marked);
                    }
                }

                if (tick >= CAST_TICKS - 1) {
                    restoreCaster(evoker);
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        // 실제 동작은 onCastStart 내부 타이머에서 처리
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof Evoker evoker) {
            restoreCaster(evoker);
        }
    }

    private void spawnPrepEffect(Evoker evoker, long tick) {
        World world = evoker.getWorld();
        Location center = evoker.getLocation().clone().add(0, 1.0, 0);

        Particle.DustOptions blueMain = new Particle.DustOptions(Color.fromRGB(70, 150, 255), 1.4f);
        Particle.DustOptions blueSub = new Particle.DustOptions(Color.fromRGB(150, 230, 255), 1.0f);

        for (int i = 0; i < 10; i++) {
            double angle = (tick * 0.15) + (Math.PI * 2 * i / 10.0);
            double radius = 0.55 + 0.15 * Math.sin((tick + i) * 0.25);
            double x = Math.cos(angle) * radius;
            double z = Math.sin(angle) * radius;
            double y = 0.2 + (i % 3) * 0.18;

            Location p = center.clone().add(x, y, z);
            world.spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, blueMain);
            world.spawnParticle(Particle.SOUL, p, 1, 0.02, 0.02, 0.02, 0.0);
        }

        world.spawnParticle(Particle.DUST, center, 2, 0.12, 0.25, 0.12, 0.0, blueSub);
    }

    private void spawnHandRiseEffect(Evoker evoker, long actionTick) {
        World world = evoker.getWorld();
        Location left = getHandLocation(evoker, true);
        Location right = getHandLocation(evoker, false);

        Particle.DustOptions blueMain = new Particle.DustOptions(Color.fromRGB(60, 170, 255), 1.5f);

        for (int i = 0; i < 4; i++) {
            double y = i * 0.18 + (actionTick * 0.03);

            Location l = left.clone().add(0, y, 0);
            Location r = right.clone().add(0, y, 0);

            world.spawnParticle(Particle.SOUL_FIRE_FLAME, l, 2, 0.04, 0.03, 0.04, 0.003);
            world.spawnParticle(Particle.SOUL_FIRE_FLAME, r, 2, 0.04, 0.03, 0.04, 0.003);

            world.spawnParticle(Particle.DUST, l, 1, 0.02, 0.02, 0.02, 0.0, blueMain);
            world.spawnParticle(Particle.DUST, r, 1, 0.02, 0.02, 0.02, 0.0, blueMain);
        }
    }

    private void spawnRedMark(Location center) {
        World world = center.getWorld();
        if (world == null) return;

        Particle.DustOptions red = new Particle.DustOptions(Color.fromRGB(255, 50, 50), 1.4f);

        for (int i = 0; i < 24; i++) {
            double angle = Math.PI * 2 * i / 24.0;
            double x = Math.cos(angle) * MARK_RADIUS;
            double z = Math.sin(angle) * MARK_RADIUS;

            Location p = center.clone().add(x, 0.05, z);
            world.spawnParticle(Particle.DUST, p, 1, 0, 0, 0, 0, red);
        }

        world.spawnParticle(Particle.DUST, center.clone().add(0, 0.05, 0), 3, 0.2, 0, 0.2, 0.0, red);
    }

    private void triggerPillars(MonsterInstance inst, Evoker evoker, Map<UUID, Location> marked) {
        World world = evoker.getWorld();
        double dmg = inst.getStats().getAttack() * 2.0;

        Particle.DustOptions blueMain = new Particle.DustOptions(Color.fromRGB(70, 170, 255), 1.8f);
        Particle.DustOptions blueSub = new Particle.DustOptions(Color.fromRGB(160, 240, 255), 1.2f);

        for (Location base : marked.values()) {
            for (int i = 0; i < 14; i++) {
                Location p = base.clone().add(0, i * 0.22, 0);

                world.spawnParticle(Particle.SOUL_FIRE_FLAME, p, 8, 0.22, 0.04, 0.22, 0.01);
                world.spawnParticle(Particle.DUST, p, 3, 0.12, 0.04, 0.12, 0.0, blueMain);
                world.spawnParticle(Particle.DUST, p, 2, 0.08, 0.03, 0.08, 0.0, blueSub);
            }

            world.spawnParticle(Particle.SOUL, base.clone().add(0, 1.0, 0), 12, 0.4, 0.8, 0.4, 0.02);

            for (Player p : world.getPlayers()) {
                if (!isValidTargetPlayer(evoker, p)) continue;
                if (p.getLocation().distanceSquared(base) <= DAMAGE_RADIUS * DAMAGE_RADIUS) {
                    damagePlayer(inst, p, dmg);
                }
            }
        }
    }

    private List<Player> getDamagedPlayersInRange(Evoker evoker, MonsterInstance inst) {
        List<Player> result = new ArrayList<>();

        Map<UUID, Double> damageByPlayer = inst.getDamageByPlayer();
        if (damageByPlayer == null || damageByPlayer.isEmpty()) return result;

        for (UUID uuid : damageByPlayer.keySet()) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null) continue;
            if (!isValidTargetPlayer(evoker, p)) continue;
            if (p.getLocation().distanceSquared(evoker.getLocation()) > TARGET_RANGE * TARGET_RANGE) continue;
            result.add(p);
        }

        return result;
    }

    private Location getGroundCenter(Location loc) {
        World world = loc.getWorld();
        if (world == null) return loc;

        int x = loc.getBlockX();
        int z = loc.getBlockZ();
        int y = loc.getBlockY();

        while (y > world.getMinHeight() && world.getBlockAt(x, y - 1, z).isEmpty()) {
            y--;
        }

        return new Location(world, x + 0.5, y + 0.05, z + 0.5);
    }

    private Location getHandLocation(Evoker evoker, boolean left) {
        Location eye = evoker.getEyeLocation();
        Vector forward = eye.getDirection().setY(0).normalize();
        if (forward.lengthSquared() < 0.0001) forward = new Vector(0, 0, 1);

        Vector right = new Vector(-forward.getZ(), 0, forward.getX()).normalize();
        if (left) right.multiply(-1);

        return eye.clone()
                .add(forward.clone().multiply(0.35))
                .add(right.clone().multiply(0.35))
                .add(0, -0.35, 0);
    }

    private void liftHandsPose(Evoker evoker) {
        Location loc = evoker.getLocation();
        loc.setYaw(loc.getYaw() + 2.0f);
        evoker.teleport(loc);
    }

    private void faceTargetFlat(LivingEntity caster, Location target) {
        Location loc = caster.getLocation();
        Vector dir = target.toVector().subtract(loc.toVector());
        dir.setY(0);
        if (dir.lengthSquared() < 0.0001) return;

        loc.setYaw((float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ())));
        caster.teleport(loc);
    }

    private boolean isValidTargetPlayer(Evoker evoker, Player player) {
        if (player == null) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (player.getGameMode() == GameMode.SPECTATOR) return false;
        return player.getWorld().equals(evoker.getWorld());
    }

    private void lockCaster(Evoker evoker) {
        if (evoker instanceof Mob mob) {
            prevAi.put(evoker.getUniqueId(), mob.hasAI());
            mob.setAI(false);
        }
        evoker.setVelocity(new Vector(0, 0, 0));
    }

    private void restoreCaster(Evoker evoker) {
        if (!(evoker instanceof Mob mob)) return;

        Boolean old = prevAi.remove(evoker.getUniqueId());
        if (old != null) mob.setAI(old);
        else mob.setAI(true);
    }

    private boolean isCasterValid(Evoker evoker) {
        return evoker != null && evoker.isValid() && !evoker.isDead();
    }
}
