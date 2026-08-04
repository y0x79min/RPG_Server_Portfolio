package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Blaze;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class BlazeFlamePillarSkill implements MonsterSkill {
    private static final long COOLDOWN_TICKS = 13L * 20L;
    private static final long CAST_TICKS = 15L;
    private static final double TRIGGER_RANGE = 15.0;
    private static final int MAX_TARGETS = 3;
    private static final double WARNING_SIZE = 1.5;

    private final Plugin plugin;
    private final Map<UUID, Boolean> prevAi = new HashMap<>();
    private final Map<UUID, List<Location>> marksByCaster = new HashMap<>();
    private final Map<UUID, List<BlockDisplay>> displaysByCaster = new HashMap<>();

    public BlazeFlamePillarSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "blaze_flame_pillar";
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
        return caster instanceof Blaze
                && NetherBossSkillUtil.nearestPlayer(caster, TRIGGER_RANGE) != null;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Blaze blaze)) {
            return;
        }
        NetherBossSkillUtil.lock(prevAi, blaze);
        UUID id = blaze.getUniqueId();
        List<Location> marks = NetherBossSkillUtil.nearbyPlayers(blaze, TRIGGER_RANGE, MAX_TARGETS).stream()
                .map(player -> player.getLocation().clone())
                .toList();
        List<BlockDisplay> warnings = new ArrayList<>();
        for (Location mark : marks) {
            warnings.add(NetherBossSkillUtil.spawnWarning(mark, WARNING_SIZE));
        }
        marksByCaster.put(id, marks);
        displaysByCaster.put(id, warnings);

        World world = blaze.getWorld();
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!blaze.isValid() || blaze.isDead() || !inst.isCasting()) {
                    cleanup(id);
                    NetherBossSkillUtil.restore(prevAi, blaze);
                    cancel();
                    return;
                }
                blaze.setVelocity(new Vector(0, 0, 0));
                Location center = blaze.getLocation().clone().add(0, 1.0, 0);
                double radius = 1.2;
                for (int i = 0; i < 18; i++) {
                    double angle = tick * 0.35 + Math.PI * 2.0 * i / 18.0;
                    Location loc = center.clone().add(Math.cos(angle) * radius, 0.05, Math.sin(angle) * radius);
                    world.spawnParticle(Particle.FLAME, loc, 1, 0.02, 0.02, 0.02, 0.01);
                    world.spawnParticle(Particle.DUST, loc, 1, 0, 0, 0, 0,
                            new Particle.DustOptions(Color.fromRGB(255, 110, 20), 1.0f));
                }
                if (tick % 5 == 0) {
                    world.playSound(center, Sound.ENTITY_BLAZE_AMBIENT, SoundCategory.HOSTILE, 0.65f, 1.25f);
                }
                tick++;
                if (tick >= CAST_TICKS) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof Blaze blaze)) {
            return;
        }
        UUID id = blaze.getUniqueId();
        List<Location> marks = marksByCaster.remove(id);
        cleanup(id);
        if (marks == null) {
            return;
        }
        double damage = inst.getStats().getAttack() * 3.0;
        for (Location mark : marks) {
            spawnPillar(inst, blaze, mark, damage);
        }
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        cleanup(inst.getEntity().getUniqueId());
        NetherBossSkillUtil.restore(prevAi, inst.getEntity());
    }

    private void spawnPillar(MonsterInstance inst, Blaze blaze, Location mark, double damage) {
        World world = blaze.getWorld();
        Location base = mark.clone().add(0, 0.2, 0);
        world.playSound(base, Sound.ITEM_FIRECHARGE_USE, SoundCategory.HOSTILE, 1.0f, 0.75f);
        spawnPillarParticles(world, base);
        for (Player player : NetherBossSkillUtil.nearbyPlayers(blaze, TRIGGER_RANGE, 10)) {
            if (Math.abs(player.getLocation().getX() - mark.getX()) <= WARNING_SIZE * 0.5
                    && Math.abs(player.getLocation().getZ() - mark.getZ()) <= WARNING_SIZE * 0.5
                    && Math.abs(player.getLocation().getY() - mark.getY()) <= 5.0) {
                damagePlayer(inst, player, damage);
            }
        }
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                tick++;
                if (!blaze.isValid() || blaze.isDead()) {
                    cancel();
                    return;
                }
                if (tick == 3 || tick == 6) {
                    spawnPillarParticles(world, base);
                }
                if (tick >= 6) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void spawnPillarParticles(World world, Location base) {
        for (double y = 0; y <= 5.0; y += 0.25) {
            world.spawnParticle(Particle.FLAME, base.clone().add(0, y, 0), 4, 0.25, 0.04, 0.25, 0.02);
            world.spawnParticle(Particle.LAVA, base.clone().add(0, y, 0), 1, 0.12, 0.02, 0.12, 0.0);
        }
    }

    private void cleanup(UUID id) {
        List<BlockDisplay> displays = displaysByCaster.remove(id);
        if (displays != null) {
            for (BlockDisplay display : displays) {
                if (display != null && display.isValid()) {
                    display.remove();
                }
            }
        }
    }
}
