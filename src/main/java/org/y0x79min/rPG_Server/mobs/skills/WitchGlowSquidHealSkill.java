package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class WitchGlowSquidHealSkill implements MonsterSkill {

    private final Plugin plugin;
    private final Random random = new Random();

    private static final long COOLDOWN_TICKS = 20L * 5L; // 5초
    private static final long CAST_TICKS = 6L;           // 0.3초
    private static final double TRIGGER_RANGE = 30.0;
    private static final double GLOW_SQUID_SEARCH_RANGE = 30.0;
    private static final double HEAL_PER_SQUID = 0.05;   // 5%

    public WitchGlowSquidHealSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "witch_glow_squid_heal";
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
        if (!(caster instanceof Witch witch)) return false;
        if (witch.isDead() || !witch.isValid()) return false;

        LivingEntity target = getCurrentTarget(witch);
        if (!(target instanceof Player player)) return false;
        if (!isValidPlayer(player)) return false;
        if (player.getLocation().distanceSquared(witch.getLocation()) > TRIGGER_RANGE * TRIGGER_RANGE) return false;

        return !getNearbyGlowSquids(witch, GLOW_SQUID_SEARCH_RANGE).isEmpty();
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Witch witch)) return;
        if (witch.isDead() || !witch.isValid()) return;

        if (witch instanceof Mob mob) {
            mob.setAI(false);
            mob.setVelocity(new Vector(0, 0, 0));
        }

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!witch.isValid() || witch.isDead()) {
                    cancel();
                    return;
                }

                spawnHealCastingParticles(witch);

                if (tick % 2 == 0) {
                    witch.getWorld().playSound(
                            witch.getLocation(),
                            Sound.BLOCK_BEACON_POWER_SELECT,
                            SoundCategory.HOSTILE,
                            0.5f,
                            1.6f
                    );
                }

                tick++;
                if (tick >= CAST_TICKS) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Witch witch)) return;
        if (witch.isDead() || !witch.isValid()) return;

        List<GlowSquid> squids = getNearbyGlowSquids(witch, GLOW_SQUID_SEARCH_RANGE);
        if (squids.isEmpty()) return;

        for (GlowSquid squid : squids) {
            startAbsorbLine(squid, witch);
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!witch.isValid() || witch.isDead()) return;

            double healPercent = squids.size() * HEAL_PER_SQUID;
            healByPercent(witch, healPercent);

            witch.getWorld().playSound(
                    witch.getLocation(),
                    Sound.ENTITY_WITCH_DRINK,
                    SoundCategory.HOSTILE,
                    1.0f,
                    0.8f
            );
            witch.getWorld().playSound(
                    witch.getLocation(),
                    Sound.ENTITY_EXPERIENCE_ORB_PICKUP,
                    SoundCategory.HOSTILE,
                    0.8f,
                    0.6f
            );

        }, 8L); // 빨려들어오는 연출 뒤 회복
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (caster instanceof Mob mob && caster.isValid() && !caster.isDead()) {
            mob.setAI(true);
        }
    }

    private void spawnHealCastingParticles(Witch witch) {
        World w = witch.getWorld();
        Location center = witch.getLocation().clone().add(0, 1.0, 0);

        Particle.DustOptions green = new Particle.DustOptions(Color.fromRGB(80, 255, 120), 1.4f);

        for (int i = 0; i < 8; i++) {
            double angle = random.nextDouble() * Math.PI * 2.0;
            double radius = 0.7 + (random.nextDouble() * 0.6);

            Location p = center.clone().add(
                    Math.cos(angle) * radius,
                    -0.25 + random.nextDouble() * 1.0,
                    Math.sin(angle) * radius
            );

            w.spawnParticle(Particle.HAPPY_VILLAGER, p, 1, 0.02, 0.02, 0.02, 0.0);
            w.spawnParticle(Particle.DUST, p, 1, 0.02, 0.02, 0.02, 0.0, green);
        }
    }

    private void startAbsorbLine(GlowSquid squid, Witch witch) {
        new BukkitRunnable() {
            int step = 0;

            @Override
            public void run() {
                if (!squid.isValid() || squid.isDead() || !witch.isValid() || witch.isDead()) {
                    cancel();
                    return;
                }

                Location from = squid.getLocation().clone().add(0, 0.6, 0);
                Location to = witch.getLocation().clone().add(0, 1.0, 0);

                Vector dir = to.toVector().subtract(from.toVector());
                double len = dir.length();
                if (len < 0.1) {
                    cancel();
                    return;
                }
                dir.normalize();

                double progress = Math.min(1.0, step / 8.0);
                Location point = from.clone().add(dir.clone().multiply(len * progress));

                squid.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, point, 3, 0.08, 0.08, 0.08, 0.0);
                squid.getWorld().spawnParticle(Particle.GLOW, point, 2, 0.05, 0.05, 0.05, 0.0);

                if (step == 0) {
                    squid.getWorld().playSound(
                            squid.getLocation(),
                            Sound.BLOCK_AMETHYST_BLOCK_CHIME,
                            SoundCategory.HOSTILE,
                            0.7f,
                            1.5f
                    );
                }

                step++;
                if (step > 8) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void healByPercent(Witch witch, double percent) {
        double max = witch.getAttribute(Attribute.MAX_HEALTH) != null
                ? witch.getAttribute(Attribute.MAX_HEALTH).getValue()
                : witch.getHealth();

        double heal = max * percent;
        double newHealth = Math.min(max, witch.getHealth() + heal);
        witch.setHealth(newHealth);

        witch.getWorld().spawnParticle(
                Particle.HEART,
                witch.getLocation().clone().add(0, 1.1, 0),
                4 + Math.max(1, (int) Math.round(percent * 20)),
                0.35, 0.45, 0.35,
                0.0
        );
    }

    private List<GlowSquid> getNearbyGlowSquids(Witch witch, double radius) {
        List<GlowSquid> result = new ArrayList<>();

        for (Entity e : witch.getWorld().getNearbyEntities(
                witch.getLocation(),
                radius, radius, radius,
                ent -> ent instanceof GlowSquid
        )) {
            if (e instanceof GlowSquid squid && squid.isValid() && !squid.isDead()) {
                result.add(squid);
            }
        }

        return result;
    }

    private LivingEntity getCurrentTarget(Witch witch) {
        if (!(witch instanceof Mob mob)) return null;
        return mob.getTarget();
    }

    private boolean isValidPlayer(Player p) {
        return p != null
                && p.isOnline()
                && !p.isDead()
                && p.getGameMode() != GameMode.SPECTATOR;
    }
}