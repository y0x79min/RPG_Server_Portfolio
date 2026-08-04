package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

final class NetherBossSkillUtil {
    private NetherBossSkillUtil() {
    }

    static List<Player> nearbyPlayers(LivingEntity caster, double range, int limit) {
        if (caster == null || !caster.isValid() || caster.getWorld() == null) {
            return List.of();
        }
        double rangeSq = range * range;
        List<Player> players = new ArrayList<>();
        for (Entity entity : caster.getWorld().getNearbyEntities(caster.getLocation(), range, range, range,
                e -> e instanceof Player)) {
            Player player = (Player) entity;
            if (!isValidTarget(caster, player)) {
                continue;
            }
            if (player.getLocation().distanceSquared(caster.getLocation()) > rangeSq) {
                continue;
            }
            players.add(player);
        }
        players.sort(Comparator.comparingDouble(p -> p.getLocation().distanceSquared(caster.getLocation())));
        if (players.size() > limit) {
            return new ArrayList<>(players.subList(0, limit));
        }
        return players;
    }

    static Player nearestPlayer(LivingEntity caster, double range) {
        List<Player> players = nearbyPlayers(caster, range, 1);
        return players.isEmpty() ? null : players.get(0);
    }

    static boolean isValidTarget(LivingEntity caster, Player player) {
        return player != null
                && player.isOnline()
                && !player.isDead()
                && player.getGameMode() != GameMode.SPECTATOR
                && caster.getWorld().equals(player.getWorld());
    }

    static void lock(Map<UUID, Boolean> prevAi, LivingEntity entity) {
        if (!(entity instanceof Mob mob)) {
            return;
        }
        prevAi.putIfAbsent(mob.getUniqueId(), mob.hasAI());
        mob.setAI(false);
        mob.setAware(false);
        mob.setVelocity(new Vector(0, 0, 0));
    }

    static void restore(Map<UUID, Boolean> prevAi, LivingEntity entity) {
        if (!(entity instanceof Mob mob)) {
            return;
        }
        Boolean old = prevAi.remove(mob.getUniqueId());
        mob.setAI(old == null || old);
        mob.setAware(true);
    }

    static void face(LivingEntity entity, Location target) {
        if (entity == null || target == null || !entity.isValid()) {
            return;
        }
        Location loc = entity.getLocation();
        Vector dir = target.toVector().subtract(loc.toVector());
        if (dir.lengthSquared() < 0.0001) {
            return;
        }
        loc.setDirection(dir);
        entity.teleport(loc);
    }

    static Vector flatDirection(Location from, Location to) {
        Vector dir = to.toVector().subtract(from.toVector());
        dir.setY(0);
        if (dir.lengthSquared() < 0.0001) {
            dir = from.getDirection();
            dir.setY(0);
        }
        if (dir.lengthSquared() < 0.0001) {
            dir = new Vector(0, 0, 1);
        }
        return dir.normalize();
    }

    static BlockDisplay spawnWarning(Location center, double size) {
        World world = center.getWorld();
        if (world == null) {
            return null;
        }
        Location spawn = center.clone().add(0, 0.04, 0);
        spawn.setYaw(0f);
        spawn.setPitch(0f);
        BlockDisplay mark = world.spawn(spawn, BlockDisplay.class, display -> {
            display.setBlock(Material.RED_STAINED_GLASS.createBlockData());
            display.setBillboard(Display.Billboard.FIXED);
            display.setPersistent(false);
            display.setBrightness(new Display.Brightness(15, 15));
            display.setGlowing(true);
            display.setGlowColorOverride(Color.RED);
            float half = (float) (size * 0.5);
            display.setTransformation(new Transformation(
                    new Vector3f(-half, 0f, -half),
                    new Quaternionf(),
                    new Vector3f((float) size, 0.035f, (float) size),
                    new Quaternionf()));
        });
        world.playSound(center, Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.HOSTILE, 0.55f, 0.6f);
        return mark;
    }
}
