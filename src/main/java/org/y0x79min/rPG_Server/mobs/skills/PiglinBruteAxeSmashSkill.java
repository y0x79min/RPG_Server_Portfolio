package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.PiglinBrute;
import org.bukkit.entity.Player;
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
import java.util.Map;
import java.util.UUID;

public class PiglinBruteAxeSmashSkill implements MonsterSkill {
    private static final long COOLDOWN_TICKS = 7L * 20L;
    private static final long CAST_TICKS = 30L;
    private static final int PREP_TICKS = 10;
    private static final int SWING_TICKS = 8;
    private static final double TRIGGER_RANGE = 12.0;
    private static final double RANGE = 10.0;
    private static final double DAMAGE_RANGE = 4.0;
    private static final double HALF_ANGLE_COS = Math.cos(Math.toRadians(45.0));

    private final Plugin plugin;
    private final Map<UUID, Boolean> prevAi = new HashMap<>();

    public PiglinBruteAxeSmashSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "piglin_brute_axe_smash";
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
        return caster instanceof PiglinBrute
                && NetherBossSkillUtil.nearestPlayer(caster, TRIGGER_RANGE) != null;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof PiglinBrute piglin)) {
            return;
        }
        Player target = NetherBossSkillUtil.nearestPlayer(piglin, TRIGGER_RANGE);
        if (target == null) {
            return;
        }
        NetherBossSkillUtil.lock(prevAi, piglin);
        NetherBossSkillUtil.face(piglin, target.getLocation());
        Vector forward = NetherBossSkillUtil.flatDirection(piglin.getLocation(), target.getLocation());
        Vector right = new Vector(-forward.getZ(), 0, forward.getX()).normalize();
        World world = piglin.getWorld();
        Location origin = piglin.getLocation().clone();
        double damage = inst.getStats().getAttack() * 2.2;

        ItemDisplay axe = (ItemDisplay) world.spawnEntity(origin.clone().add(0, 2.0, 0), EntityType.ITEM_DISPLAY);
        axe.setItemStack(new ItemStack(Material.GOLDEN_AXE));
        axe.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.THIRDPERSON_RIGHTHAND);
        axe.setPersistent(false);
        axe.setGlowing(true);
        axe.setGlowColorOverride(Color.YELLOW);
        axe.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));

        new BukkitRunnable() {
            int tick = 0;
            boolean damaged = false;

            @Override
            public void run() {
                if (!piglin.isValid() || piglin.isDead() || !inst.isCasting()) {
                    axe.remove();
                    NetherBossSkillUtil.restore(prevAi, piglin);
                    cancel();
                    return;
                }
                piglin.setVelocity(new Vector(0, 0, 0));
                if (tick < PREP_TICKS) {
                    Location warn = piglin.getLocation().clone().add(0, 1.2, 0);
                    world.spawnParticle(Particle.DUST, warn, 14, 0.65, 0.35, 0.65, 0,
                            new Particle.DustOptions(Color.fromRGB(255, 210, 60), 1.35f));
                    world.spawnParticle(Particle.CRIT, warn, 10, 0.55, 0.3, 0.55, 0.02);
                    if (tick == 0 || tick == 5) {
                        world.playSound(warn, Sound.ENTITY_PIGLIN_BRUTE_ANGRY, SoundCategory.HOSTILE, 0.9f, 0.75f);
                        world.playSound(warn, Sound.BLOCK_ANVIL_USE, SoundCategory.HOSTILE, 0.55f, 1.45f);
                    }
                    Location holdLoc = origin.clone()
                            .add(forward.clone().multiply(0.8))
                            .add(right.clone().multiply(0.45))
                            .add(0, 2.1, 0);
                    axe.teleport(holdLoc);
                    axe.setTransformation(axeTransform(forward, -115.0));
                    tick++;
                    return;
                }

                double progress = Math.min(1.0, (tick - PREP_TICKS) / (double) SWING_TICKS);
                Location displayLoc = origin.clone()
                        .add(forward.clone().multiply(1.2 + progress * 2.1))
                        .add(right.clone().multiply(0.45))
                        .add(0, 2.0 - progress * 1.7, 0);
                axe.teleport(displayLoc);
                axe.setTransformation(axeTransform(forward, -120.0 + progress * 150.0));

                if (tick < 10) {
                    world.spawnParticle(Particle.DUST, displayLoc, 4, 0.12, 0.12, 0.12, 0,
                            new Particle.DustOptions(Color.fromRGB(255, 230, 120), 1.1f));
                }
                if (!damaged && tick >= PREP_TICKS + SWING_TICKS) {
                    damaged = true;
                    strikeLine(inst, piglin, origin, forward, right, damage);
                }

                tick++;
                if (tick >= CAST_TICKS) {
                    axe.remove();
                    NetherBossSkillUtil.restore(prevAi, piglin);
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

    private Transformation axeTransform(Vector forward, double swingDegrees) {
        float yaw = (float) Math.atan2(-forward.getX(), forward.getZ());
        Quaternionf rotation = new Quaternionf()
                .rotateY(yaw)
                .rotateZ((float) Math.toRadians(90.0))
                .rotateX((float) Math.toRadians(swingDegrees));
        return new Transformation(
                new Vector3f(0f, 0f, 0f),
                rotation,
                new Vector3f(3.2f, 3.2f, 3.2f),
                new Quaternionf());
    }

    private void strikeLine(MonsterInstance inst, PiglinBrute piglin, Location origin, Vector forward, Vector right,
            double damage) {
        World world = piglin.getWorld();
        world.playSound(origin, Sound.ENTITY_PLAYER_ATTACK_STRONG, SoundCategory.HOSTILE, 1.0f, 0.65f);
        world.playSound(origin, Sound.BLOCK_ANVIL_LAND, SoundCategory.HOSTILE, 0.7f, 1.25f);
        int groundY = origin.getBlockY() - 1;
        for (double d = 1.0; d <= RANGE; d += 0.5) {
            Location loc = origin.clone().add(forward.clone().multiply(d)).add(0, 0.15, 0);
            Block block = world.getBlockAt(loc.getBlockX(), groundY, loc.getBlockZ());
            Location ground = block.getLocation().add(0.5, 0.1, 0.5);
            world.spawnParticle(Particle.CLOUD, ground, 3, 0.12, 0.08, 0.12, 0.01);
            world.spawnParticle(Particle.BLOCK, ground, 5, 0.25, 0.08, 0.25, block.getBlockData());
        }

        Location center = origin.clone().add(0, 1.0, 0);
        for (LivingEntity entity : world.getNearbyLivingEntities(center, DAMAGE_RANGE, 3.0, DAMAGE_RANGE)) {
            if (!(entity instanceof Player player) || !NetherBossSkillUtil.isValidTarget(piglin, player)) {
                continue;
            }
            Vector rel = player.getLocation().toVector().subtract(origin.toVector());
            rel.setY(0);
            double distance = rel.length();
            if (distance <= 0.01 || distance > DAMAGE_RANGE) {
                continue;
            }
            Vector dir = rel.normalize();
            if (dir.dot(forward) >= HALF_ANGLE_COS) {
                damagePlayer(inst, player, damage);
            }
        }
    }
}
