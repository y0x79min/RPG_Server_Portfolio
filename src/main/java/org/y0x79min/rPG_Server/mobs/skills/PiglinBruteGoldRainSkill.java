package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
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
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class PiglinBruteGoldRainSkill implements MonsterSkill {
    private static final long COOLDOWN_TICKS = 6L * 20L;
    private static final long CAST_TICKS = 67L;
    private static final int PREP_TICKS = 10;
    private static final int FALL_START_TICK = 20;
    private static final int FALL_END_TICK = 60;
    private static final double TRIGGER_RANGE = 15.0;
    private static final int MAX_TARGETS = 3;
    private static final Material[] GOLD_ITEMS = {
            Material.GOLD_INGOT,
            Material.GOLDEN_SWORD,
            Material.GOLDEN_PICKAXE,
            Material.GOLDEN_SHOVEL
    };

    private final Plugin plugin;
    private final Map<UUID, Boolean> prevAi = new HashMap<>();

    public PiglinBruteGoldRainSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "piglin_brute_gold_rain";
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
        NetherBossSkillUtil.lock(prevAi, piglin);
        World world = piglin.getWorld();
        List<Location> marks = NetherBossSkillUtil.nearbyPlayers(piglin, TRIGGER_RANGE, MAX_TARGETS).stream()
                .map(player -> player.getLocation().clone())
                .toList();
        List<BlockDisplay> warnings = new ArrayList<>();
        for (Location mark : marks) {
            warnings.add(NetherBossSkillUtil.spawnWarning(mark, 2.0));
        }
        double damage = inst.getStats().getAttack() * 0.5;

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!piglin.isValid() || piglin.isDead() || !inst.isCasting()) {
                    cleanup(warnings);
                    NetherBossSkillUtil.restore(prevAi, piglin);
                    cancel();
                    return;
                }
                piglin.setVelocity(new Vector(0, 0, 0));

                if (tick < PREP_TICKS) {
                    Location loc = piglin.getLocation().clone().add(0, 1.4, 0);
                    world.spawnParticle(Particle.CRIT, loc, 12, 0.55, 0.35, 0.55, 0.03);
                    world.spawnParticle(Particle.DUST, loc, 8, 0.45, 0.35, 0.45, 0,
                            new Particle.DustOptions(Color.fromRGB(255, 200, 45), 1.2f));
                    if (tick == 0 || tick == 5) {
                        world.playSound(loc, Sound.ENTITY_PIGLIN_BRUTE_ANGRY, SoundCategory.HOSTILE, 0.9f, 0.8f);
                        world.playSound(loc, Sound.BLOCK_CHAIN_PLACE, SoundCategory.HOSTILE, 0.75f, 0.85f);
                    }
                }

                if (tick >= FALL_START_TICK && tick < FALL_END_TICK) {
                    for (Location mark : marks) {
                        spawnFallingGold(world, mark);
                    }
                    if (tick % 4 == 0) {
                        damageInside(inst, piglin, marks, damage);
                    }
                }

                tick++;
                if (tick >= CAST_TICKS) {
                    cleanup(warnings);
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

    private void spawnFallingGold(World world, Location center) {
        Material material = GOLD_ITEMS[ThreadLocalRandom.current().nextInt(GOLD_ITEMS.length)];
        Location start = center.clone().add(
                ThreadLocalRandom.current().nextDouble(-1.0, 1.0),
                8.0 + ThreadLocalRandom.current().nextDouble(0.0, 1.0),
                ThreadLocalRandom.current().nextDouble(-1.0, 1.0));
        ItemDisplay display = (ItemDisplay) world.spawnEntity(start, EntityType.ITEM_DISPLAY);
        display.setItemStack(new ItemStack(material));
        display.setPersistent(false);
        display.setGlowing(true);
        display.setGlowColorOverride(Color.YELLOW);
        display.setTransformation(randomItemTransform());
        world.playSound(start, Sound.BLOCK_CHAIN_PLACE, SoundCategory.HOSTILE, 0.55f,
                (float) ThreadLocalRandom.current().nextDouble(1.35, 1.8));
        new BukkitRunnable() {
            int lived = 0;

            @Override
            public void run() {
                if (!display.isValid() || lived++ > 18) {
                    if (display.isValid()) {
                        display.remove();
                    }
                    cancel();
                    return;
                }
                display.teleport(display.getLocation().add(0, -0.55, 0));
                world.spawnParticle(Particle.CRIT, display.getLocation(), 2, 0.05, 0.05, 0.05, 0.01);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private Transformation randomItemTransform() {
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        Quaternionf rotation = new Quaternionf()
                .rotateXYZ(
                        (float) rnd.nextDouble(0, Math.PI * 2.0),
                        (float) rnd.nextDouble(0, Math.PI * 2.0),
                        (float) rnd.nextDouble(0, Math.PI * 2.0));
        return new Transformation(
                new Vector3f(),
                rotation,
                new Vector3f(1f, 1f, 1f),
                new Quaternionf());
    }

    private void damageInside(MonsterInstance inst, PiglinBrute piglin, List<Location> marks, double damage) {
        for (Location mark : marks) {
            for (Player player : NetherBossSkillUtil.nearbyPlayers(piglin, TRIGGER_RANGE, 10)) {
                Location loc = player.getLocation();
                if (Math.abs(loc.getX() - mark.getX()) <= 1.0
                        && Math.abs(loc.getZ() - mark.getZ()) <= 1.0
                        && loc.getY() >= mark.getY() - 0.5
                        && loc.getY() <= mark.getY() + 8.0) {
                    damagePlayer(inst, player, damage);
                }
            }
        }
    }

    private void cleanup(List<BlockDisplay> warnings) {
        for (BlockDisplay warning : warnings) {
            if (warning != null && warning.isValid()) {
                warning.remove();
            }
        }
    }
}
