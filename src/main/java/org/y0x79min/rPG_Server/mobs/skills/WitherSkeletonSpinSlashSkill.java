package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public class WitherSkeletonSpinSlashSkill implements MonsterSkill {
    private static final long COOLDOWN_TICKS = 8L * 20L;
    private static final long CAST_TICKS = 29L;
    private static final int PREP_TICKS = 15;
    private static final double TRIGGER_RANGE = 5.0;
    private static final double HIT_RANGE = 5.0;

    private final Plugin plugin;
    private final Map<UUID, Boolean> prevAi = new HashMap<>();

    public WitherSkeletonSpinSlashSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "wither_skeleton_spin_slash";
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
        return caster instanceof WitherSkeleton
                && NetherBossSkillUtil.nearestPlayer(caster, TRIGGER_RANGE) != null;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof WitherSkeleton skeleton)) {
            return;
        }
        NetherBossSkillUtil.lock(prevAi, skeleton);
        World world = skeleton.getWorld();
        Location center = skeleton.getLocation().clone().add(0, 1.35, 0);
        double damage = inst.getStats().getAttack() * 3.0;

        ItemDisplay sword = (ItemDisplay) world.spawnEntity(center, EntityType.ITEM_DISPLAY);
        sword.setItemStack(new ItemStack(Material.STONE_SWORD));
        sword.setPersistent(false);
        sword.setGlowing(true);
        sword.setGlowColorOverride(Color.WHITE);

        Set<UUID> hit = new HashSet<>();
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!skeleton.isValid() || skeleton.isDead() || !inst.isCasting()) {
                    sword.remove();
                    NetherBossSkillUtil.restore(prevAi, skeleton);
                    cancel();
                    return;
                }
                skeleton.setVelocity(new Vector(0, 0, 0));
                Location base = skeleton.getLocation().clone().add(0, 1.35, 0);

                if (tick < PREP_TICKS) {
                    world.spawnParticle(Particle.CLOUD, base, 10, 0.55, 0.45, 0.55, 0.01);
                    world.spawnParticle(Particle.END_ROD, base, 4, 0.35, 0.35, 0.35, 0.01);
                    if (tick == 0) {
                        world.playSound(base, Sound.BLOCK_BEACON_POWER_SELECT, SoundCategory.HOSTILE, 0.8f, 1.6f);
                    }
                } else {
                    int spinTick = tick - PREP_TICKS;
                    double angle = spinTick * Math.toRadians(36.0);
                    Vector offset = new Vector(Math.cos(angle) * 1.7, 0.25, Math.sin(angle) * 1.7);
                    Location swordLoc = base.clone().add(offset);
                    sword.teleport(swordLoc);
                    sword.setTransformation(new Transformation(
                            new Vector3f(0f, 0f, 0f),
                            new Quaternionf()
                                    .rotateX((float) Math.toRadians(90.0))
                                    .rotateY((float) angle),
                            new Vector3f(3f, 3f, 3f),
                            new Quaternionf()));

                    Location mobLoc = skeleton.getLocation();
                    mobLoc.setYaw(mobLoc.getYaw() + 36f);
                    skeleton.teleport(mobLoc);

                    world.spawnParticle(Particle.SWEEP_ATTACK, swordLoc, 2, 0.18, 0.05, 0.18, 0.0);
                    world.spawnParticle(Particle.CRIT, swordLoc, 6, 0.3, 0.2, 0.3, 0.02);
                    if (spinTick % 3 == 0) {
                        world.playSound(base, Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.HOSTILE, 0.8f, 0.75f);
                    }
                    for (Player player : NetherBossSkillUtil.nearbyPlayers(skeleton, HIT_RANGE, 10)) {
                        if (hit.add(player.getUniqueId())) {
                            damagePlayer(inst, player, damage);
                        }
                    }
                }

                tick++;
                if (tick >= CAST_TICKS) {
                    sword.remove();
                    NetherBossSkillUtil.restore(prevAi, skeleton);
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
