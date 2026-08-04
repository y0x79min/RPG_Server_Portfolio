package org.y0x79min.rPG_Server.bosschallenge.skills;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wither;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

public class ThirdJobWitherDarkBoltSkill implements MonsterSkill {
    private static final Particle.DustOptions BLACK_DUST = new Particle.DustOptions(Color.fromRGB(5, 5, 8), 1.8f);
    private final Plugin plugin;

    public ThirdJobWitherDarkBoltSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "third_job_wither_dark_bolt";
    }

    @Override
    public long getCooldownTicks() {
        return 5L * 20L;
    }

    @Override
    public long getCastTicks() {
        return 10L;
    }

    @Override
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        return inst.getEntity() instanceof Wither wither && target(wither) != null;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof Wither wither))
            return;
        Player player = target(wither);
        if (player != null)
            wither.setTarget(player);
        World world = wither.getWorld();
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (wither.isDead() || !wither.isValid() || !inst.isCasting()) {
                    cancel();
                    return;
                }
                Location center = wither.getLocation().add(0, 1.6, 0);
                for (int i = 0; i < 18; i++) {
                    double angle = Math.PI * 2 * i / 18.0 + tick * 0.2;
                    world.spawnParticle(Particle.DUST, center.clone().add(Math.cos(angle) * 1.5, 0.2 * Math.sin(angle * 2), Math.sin(angle) * 1.5), 1, BLACK_DUST);
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof Wither wither))
            return;
        Player player = target(wither);
        if (player == null)
            return;
        wither.setTarget(player);
        Location start = wither.getEyeLocation();
        Vector dir = player.getEyeLocation().toVector().subtract(start.toVector());
        if (dir.lengthSquared() < 0.0001)
            dir = wither.getLocation().getDirection();
        dir.normalize().multiply(0.75);
        final Vector velocity = dir.clone();
        wither.getWorld().playSound(start, Sound.ENTITY_WITHER_SHOOT, SoundCategory.HOSTILE, 0.8f, 0.55f);

        new BukkitRunnable() {
            int tick = 0;
            Location loc = start.clone();

            @Override
            public void run() {
                if (wither.isDead() || !wither.isValid() || tick++ > 55) {
                    cancel();
                    return;
                }
                loc.add(velocity);
                World world = loc.getWorld();
                world.spawnParticle(Particle.DUST, loc, 12, 0.14, 0.14, 0.14, 0.0, BLACK_DUST);
                world.spawnParticle(Particle.SMOKE, loc, 4, 0.08, 0.08, 0.08, 0.0);
                for (Player p : world.getNearbyPlayers(loc, 0.9)) {
                    if (p.isDead())
                        continue;
                    damagePlayer(inst, p, inst.getStats().getAttack());
                    p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 10 * 20, 0, false, true, true));
                    world.playSound(p.getLocation(), Sound.ENTITY_WITHER_HURT, SoundCategory.HOSTILE, 0.8f, 0.5f);
                    cancel();
                    return;
                }
                if (loc.getBlock().getType().isSolid()) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private Player target(Wither wither) {
        LivingEntity target = wither.getTarget();
        if (target instanceof Player player && player.isOnline() && !player.isDead() && player.getWorld().equals(wither.getWorld()))
            return player;
        return wither.getWorld().getNearbyPlayers(wither.getLocation(), 45.0).stream().filter(p -> !p.isDead()).findFirst().orElse(null);
    }
}
