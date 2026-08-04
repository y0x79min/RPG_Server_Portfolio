package org.y0x79min.rPG_Server.bosschallenge.skills;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wither;
import org.bukkit.entity.WitherSkull;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.UUID;

public class ThirdJobWitherSkullBarrageSkill implements MonsterSkill {
    private final Plugin plugin;

    public ThirdJobWitherSkullBarrageSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "third_job_wither_skull_barrage";
    }

    @Override
    public long getCooldownTicks() {
        return 10L * 20L;
    }

    @Override
    public long getCastTicks() {
        return 20L;
    }

    @Override
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        return inst.getEntity() instanceof Wither wither && target(wither) != null;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof Wither wither))
            return;
        Player target = target(wither);
        if (target == null)
            return;
        wither.setTarget(target);
        if (wither instanceof Mob mob) {
            mob.setAI(false);
            mob.setAware(false);
        }
        wither.setVelocity(new Vector(0, 0, 0));
        World world = wither.getWorld();
        UUID id = wither.getUniqueId();
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            LivingEntity live = (LivingEntity) Bukkit.getEntity(id);
            if (!(live instanceof Wither w) || w.isDead() || !w.isValid() || !inst.isCasting()) {
                task.cancel();
                return;
            }
            Location center = w.getLocation().add(0, 1.7, 0);
            for (int i = 0; i < 12; i++) {
                double angle = (Bukkit.getCurrentTick() * 0.25) + Math.PI * 2 * i / 12.0;
                Location p = center.clone().add(Math.cos(angle) * 1.8, Math.sin(angle * 1.7) * 0.25, Math.sin(angle) * 1.8);
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, p, 2, 0.03, 0.03, 0.03, 0.0);
                world.spawnParticle(Particle.SOUL, p, 1, 0.02, 0.02, 0.02, 0.0);
            }
        }, 0L, 1L);
        world.playSound(wither.getLocation(), Sound.ENTITY_WITHER_AMBIENT, SoundCategory.HOSTILE, 1.0f, 0.65f);
    }

    @Override
    public void cast(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof Wither wither))
            return;
        Player player = target(wither);
        if (player == null)
            return;
        wither.setTarget(player);
        Deque<Location> history = new ArrayDeque<>();
        final int[] historyTicks = {0};
        Bukkit.getScheduler().runTaskTimer(plugin, task -> {
            if (!player.isOnline() || historyTicks[0]++ > 60) {
                task.cancel();
                return;
            }
            history.addLast(player.getEyeLocation().clone());
            while (history.size() > 6) {
                history.removeFirst();
            }
        }, 0L, 1L);

        for (int i = 0; i < 10; i++) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (wither.isDead() || !wither.isValid() || !player.isOnline())
                    return;
                Location targetLoc = history.peekFirst();
                if (targetLoc == null)
                    targetLoc = player.getEyeLocation();
                Location start = wither.getEyeLocation().add(wither.getLocation().getDirection().normalize().multiply(0.8));
                Vector dir = targetLoc.toVector().subtract(start.toVector());
                if (dir.lengthSquared() < 0.0001)
                    dir = wither.getLocation().getDirection();
                dir.normalize();
                final Vector shotDir = dir.clone();
                WitherSkull skull = wither.getWorld().spawn(start, WitherSkull.class, s -> {
                    s.setShooter(wither);
                    s.setCharged(false);
                    s.setDirection(shotDir);
                    s.setVelocity(shotDir.clone().multiply(1.2));
                });
                skull.getWorld().playSound(start, Sound.ENTITY_WITHER_SHOOT, SoundCategory.HOSTILE, 0.8f, 1.15f);
            }, i * 5L);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (wither.isValid() && !wither.isDead()) {
                wither.setAI(true);
                wither.setAware(true);
            }
        }, 55L);
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
    }

    private Player target(Wither wither) {
        LivingEntity target = wither.getTarget();
        if (target instanceof Player player && player.isOnline() && !player.isDead() && player.getWorld().equals(wither.getWorld()))
            return player;
        return wither.getWorld().getNearbyPlayers(wither.getLocation(), 45.0).stream()
                .filter(p -> !p.isDead())
                .findFirst()
                .orElse(null);
    }
}
