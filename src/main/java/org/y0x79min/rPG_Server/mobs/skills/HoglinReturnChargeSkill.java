package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Hoglin;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class HoglinReturnChargeSkill implements MonsterSkill {
    private static final long COOLDOWN_TICKS = 8L * 20L;
    private static final long CAST_TICKS = 48L;
    private static final long PREP_TICKS = 20L;
    private static final double TRIGGER_RANGE = 12.0;
    private static final double CHARGE_DISTANCE = 16.0;
    private static final double CHARGE_SPEED = 0.9;
    private static final double HIT_RADIUS = 1.55;

    private final Plugin plugin;
    private final Map<UUID, Boolean> prevAi = new HashMap<>();

    public HoglinReturnChargeSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "hoglin_return_charge";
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
        LivingEntity caster = inst.getEntity();
        return caster instanceof Hoglin
                && NetherBossSkillUtil.nearestPlayer(caster, TRIGGER_RANGE) != null;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Hoglin hoglin)) {
            return;
        }
        Player target = NetherBossSkillUtil.nearestPlayer(hoglin, TRIGGER_RANGE);
        if (target == null) {
            return;
        }
        NetherBossSkillUtil.lock(prevAi, hoglin);
        Location returnLoc = hoglin.getLocation().clone();
        Vector dir = NetherBossSkillUtil.flatDirection(returnLoc, target.getLocation());
        double damage = inst.getStats().getAttack() * 2.0;
        World world = hoglin.getWorld();

        new BukkitRunnable() {
            int tick = 0;
            double traveled = 0.0;
            boolean charged = false;
            boolean hit = false;

            @Override
            public void run() {
                if (!hoglin.isValid() || hoglin.isDead() || !inst.isCasting()) {
                    NetherBossSkillUtil.restore(prevAi, hoglin);
                    cancel();
                    return;
                }
                if (tick < PREP_TICKS) {
                    hoglin.setVelocity(new Vector(0, 0, 0));
                    NetherBossSkillUtil.face(hoglin, returnLoc.clone().add(dir));
                    Location warn = hoglin.getLocation().clone().add(0, 1.0, 0);
                    world.spawnParticle(Particle.ANGRY_VILLAGER, warn, 4, 0.5, 0.35, 0.5, 0.0);
                    world.spawnParticle(Particle.SMOKE, warn, 8, 0.45, 0.2, 0.45, 0.02);
                    if (tick % 8 == 0) {
                        world.playSound(warn, Sound.ENTITY_HOGLIN_ANGRY, SoundCategory.HOSTILE, 1.0f, 0.8f);
                    }
                } else {
                    if (!charged) {
                        charged = true;
                        world.playSound(hoglin.getLocation(), Sound.ENTITY_HOGLIN_ATTACK, SoundCategory.HOSTILE, 1.1f,
                                0.75f);
                    }
                    Location next = hoglin.getLocation().clone().add(dir.clone().multiply(CHARGE_SPEED));
                    next.setDirection(dir);
                    hoglin.teleport(next);
                    world.spawnParticle(Particle.CLOUD, next.clone().add(0, 0.4, 0), 8, 0.35, 0.12, 0.35, 0.01);

                    if (!hit) {
                        for (Player player : NetherBossSkillUtil.nearbyPlayers(hoglin, 3.0, 5)) {
                            if (player.getLocation().distanceSquared(next) <= HIT_RADIUS * HIT_RADIUS) {
                                hit = true;
                                damagePlayer(inst, player, damage);
                                Vector knock = player.getLocation().toVector().subtract(next.toVector());
                                if (knock.lengthSquared() > 0.0001) {
                                    knock.normalize().multiply(0.9).setY(0.45);
                                    player.setVelocity(knock);
                                }
                                break;
                            }
                        }
                    }

                    traveled += CHARGE_SPEED;
                    if (traveled >= CHARGE_DISTANCE) {
                        hoglin.teleport(returnLoc);
                        world.spawnParticle(Particle.SMOKE, returnLoc.clone().add(0, 1.0, 0), 18, 0.5, 0.3, 0.5,
                                0.03);
                        NetherBossSkillUtil.restore(prevAi, hoglin);
                        cancel();
                        return;
                    }
                }

                tick++;
                if (tick >= CAST_TICKS) {
                    hoglin.teleport(returnLoc);
                    NetherBossSkillUtil.restore(prevAi, hoglin);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        NetherBossSkillUtil.restore(prevAi, inst.getEntity());
    }
}
