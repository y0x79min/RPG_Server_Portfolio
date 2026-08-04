package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.entity.Creaking;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class CreakingReactiveStepSkill implements MonsterSkill, Listener {

    private final Plugin plugin;

    // 패시브라 캐스팅 개념은 거의 없고 내부쿨만 씀
    private static final double PROC_CHANCE = 0.7; // 100%, 줄이고 싶으면 0.5 같은 식으로
    private static final double STEP_DISTANCE = 2.4;

    private static final int Y_SEARCH_UP = 6;
    private static final int Y_SEARCH_DOWN = 1;

    // 이 스킬이 붙은 몹만 반응시키기 위한 추적용
    private final Set<UUID> skillOwners = new HashSet<>();

    public CreakingReactiveStepSkill(Plugin plugin) {
        this.plugin = plugin;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }


    @Override
    public String getId() {
        return "creaking_reactive_step";
    }

    @Override
    public long getCooldownTicks() {
        return 0L;
    }

    @Override
    public long getCastTicks() {
        return 0L;
    }

    // 패시브라서 자동 캐스팅 안 함
    @Override
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        LivingEntity le = inst.getEntity();
        if (le != null && le.isValid() && !le.isDead()) {
            skillOwners.add(le.getUniqueId());
        }
        return false;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
    }

    @Override
    public void cast(MonsterInstance inst) {
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamaged(EntityDamageByEntityEvent e) {
        if (!(e.getEntity() instanceof Creaking creaking)) return;
        if (!isValidCaster(creaking)) return;
        if (!skillOwners.contains(creaking.getUniqueId())) return;
        Player attacker = getAttacker(e.getDamager());
        if (attacker == null) return;
        if (!isValidPlayer(creaking, attacker)) return;

        if (ThreadLocalRandom.current().nextDouble() > PROC_CHANCE) return;
        Location chosen = pickStepLocation(creaking, attacker);
        if (chosen == null) return;
        spawnSmokeBurst(creaking.getLocation().clone().add(0, 1.0, 0));

        creaking.teleport(chosen);
        creaking.setVelocity(new Vector(0, 0, 0));
        faceTargetFlat(creaking, attacker.getLocation().clone().add(0, 1.0, 0));

        spawnSmokeBurst(creaking.getLocation().clone().add(0, 1.0, 0));
        creaking.getWorld().playSound(creaking.getLocation(),
                Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.HOSTILE, 0.85f, 0.9f);

    }

    private Location pickStepLocation(Creaking creaking, Player attacker) {
        Location playerLoc = attacker.getLocation();

        Vector forward = playerLoc.getDirection().clone();
        forward.setY(0);

        if (forward.lengthSquared() < 0.0001) {
            Vector fallback = creaking.getLocation().toVector().subtract(playerLoc.toVector());
            fallback.setY(0);
            if (fallback.lengthSquared() < 0.0001) {
                fallback = new Vector(0, 0, 1);
            }
            forward = fallback.normalize();
        } else {
            forward.normalize();
        }

        // 플레이어 기준 뒤쪽
        Vector back = forward.clone().multiply(-1).normalize();

        // 정뒤 / 뒤왼45 / 뒤오45
        List<Vector> dirs = new ArrayList<>();
        dirs.add(back.clone());
        dirs.add(rotateY(back.clone(), 45.0));
        dirs.add(rotateY(back.clone(), -45.0));

        Collections.shuffle(dirs);

        for (Vector dir : dirs) {
            Location found = findTeleportLocationAroundPlayer(creaking, attacker, dir, STEP_DISTANCE);
            if (found != null) {
                found.setYaw(computeYawTowards(found, playerLoc));
                found.setPitch(0.0f);
                return found;
            }
        }

        return null;
    }

    private Location findTeleportLocationAroundPlayer(Creaking creaking, Player attacker, Vector dir, double distance) {
        Location base = attacker.getLocation();

        double x = base.getX() + dir.getX() * distance;
        double z = base.getZ() + dir.getZ() * distance;

        return findPreferredSpawn(creaking.getWorld(), x, base.getY(), z);
    }

    private Player getAttacker(Entity damager) {
        if (damager instanceof Player p) {
            return p;
        }

        if (damager instanceof Projectile projectile) {
            Object shooter = projectile.getShooter();
            if (shooter instanceof Player p) {
                return p;
            }
        }

        return null;
    }

    private boolean isValidCaster(Creaking creaking) {
        return creaking != null && creaking.isValid() && !creaking.isDead();
    }

    private boolean isValidPlayer(Creaking creaking, Player player) {
        if (player == null) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (player.getGameMode() == GameMode.SPECTATOR) return false;
        return player.getWorld().equals(creaking.getWorld());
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

    private Vector rotateY(Vector v, double degrees) {
        double rad = Math.toRadians(degrees);
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);

        double x = v.getX() * cos - v.getZ() * sin;
        double z = v.getX() * sin + v.getZ() * cos;

        v.setX(x);
        v.setZ(z);
        return v;
    }

    private void spawnSmokeBurst(Location loc) {
        World world = loc.getWorld();
        if (world == null) return;

        world.spawnParticle(Particle.LARGE_SMOKE, loc, 22, 0.32, 0.5, 0.32, 0.03);
        world.spawnParticle(Particle.SMOKE, loc, 16, 0.24, 0.4, 0.24, 0.02);
        world.spawnParticle(Particle.CLOUD, loc, 8, 0.18, 0.28, 0.18, 0.01);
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

        if (!ground.isSolid()) return null;
        if (!feet.isAir()) return null;
        if (!head.isAir()) return null;

        return new Location(world, bx + 0.5, y, bz + 0.5);
    }
}