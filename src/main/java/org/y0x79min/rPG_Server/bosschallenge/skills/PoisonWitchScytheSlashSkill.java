package org.y0x79min.rPG_Server.bosschallenge.skills;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Witch;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.Collection;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

public final class PoisonWitchScytheSlashSkill implements MonsterSkill {
    private static final long COOLDOWN_TICKS = 10L * 20L;
    private static final long CAST_TICKS = 20L;
    private static final int VANISH_TICKS = 5;
    private static final long POST_VANISH_DELAY_TICKS = 5L;
    private static final int SWEEP_TICKS = 5;
    private static final double RANGE = 15.0;

    private final Plugin plugin;
    private final Collection<UUID> members;
    private final boolean hard;
    private final Random random = new Random();
    private ItemDisplay activeDisplay;

    public PoisonWitchScytheSlashSkill(Plugin plugin, Collection<UUID> members, boolean hard) {
        this.plugin = plugin;
        this.members = members;
        this.hard = hard;
    }

    @Override
    public String getId() {
        return "poison_witch_scythe_slash";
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
        return inst.getEntity() instanceof Witch witch
                && witch.isValid()
                && !witch.isDead()
                && hasTarget(witch);
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof Witch witch) || !witch.isValid() || witch.isDead())
            return;
        World world = witch.getWorld();
        activeDisplay = world.spawn(witch.getLocation().add(0.0, 3.2, 0.0), ItemDisplay.class, display -> {
            display.setItemStack(new ItemStack(Material.NETHERITE_HOE));
            display.setPersistent(false);
            display.setGlowing(true);
            display.setGlowColorOverride(Color.fromRGB(70, 255, 90));
            display.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
            display.setTransformation(new Transformation(
                    new Vector3f(-0.5f, -0.5f, -0.5f),
                    new Quaternionf(),
                    new Vector3f(3.0f, 3.0f, 3.0f),
                    new Quaternionf()));
        });
        world.playSound(witch.getLocation(), Sound.ENTITY_WITCH_CELEBRATE, SoundCategory.HOSTILE, 0.9f, 0.7f);
        world.playSound(witch.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.HOSTILE, 0.8f, 0.55f);
        sendSubtitle(witch, "§a낫이 사라지면 점프!", 0, 30, 5);
        new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                if (activeDisplay == null || !activeDisplay.isValid() || !witch.isValid() || witch.isDead()
                        || tick >= CAST_TICKS) {
                    cancel();
                    return;
                }
                Location loc = witch.getLocation().add(0.0, 3.2 + Math.sin(tick * 0.35) * 0.15, 0.0);
                loc.setYaw(tick * 18.0f);
                activeDisplay.teleport(loc);
                if (tick % 4 == 0)
                    world.spawnParticle(Particle.WITCH, loc, 6, 0.35, 0.15, 0.35, 0.01);
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof Witch witch) || !witch.isValid() || witch.isDead())
            return;
        if (witch instanceof Mob mob) {
            mob.setAI(false);
            mob.setVelocity(new Vector(0.0, 0.0, 0.0));
        }
        startVanishThenAttack(inst, witch);
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
    }

    private void startVanishThenAttack(MonsterInstance inst, Witch witch) {
        World world = witch.getWorld();
        ItemDisplay display = activeDisplay;
        new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                if (!witch.isValid() || witch.isDead()) {
                    restore(witch);
                    cancel();
                    return;
                }
                if (display != null && display.isValid()) {
                    Location loc = witch.getLocation().add(0.0, 3.2 + (tick + 1) * 0.55, 0.0);
                    loc.setYaw(witch.getLocation().getYaw() + tick * 36.0f);
                    display.teleport(loc);
                    world.spawnParticle(Particle.WITCH, loc, 8, 0.28, 0.18, 0.28, 0.02);
                    world.spawnParticle(Particle.ENCHANT, loc, 10, 0.3, 0.22, 0.3, 0.03);
                }
                if (tick == 0) {
                    world.playSound(witch.getLocation(), Sound.ITEM_TRIDENT_RETURN, SoundCategory.HOSTILE, 1.0f, 0.55f);
                }
                tick++;
                if (tick >= VANISH_TICKS) {
                    if (display != null && display.isValid())
                        display.remove();
                    if (activeDisplay == display)
                        activeDisplay = null;
                    world.playSound(witch.getLocation(), Sound.ENTITY_WITHER_SHOOT, SoundCategory.HOSTILE, 0.9f, 0.9f);
                    Bukkit.getScheduler().runTaskLater(plugin, () -> startSweep(inst, witch), POST_VANISH_DELAY_TICKS);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void startSweep(MonsterInstance inst, Witch witch) {
        if (!witch.isValid() || witch.isDead()) {
            restore(witch);
            return;
        }
        float startYaw = witch.getLocation().getYaw() + 90.0f;
        Set<UUID> damaged = new HashSet<>();
        witch.getWorld().playSound(witch.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.HOSTILE, 1.2f,
                0.55f);
        witch.getWorld().playSound(witch.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_3, SoundCategory.HOSTILE, 1.0f,
                0.7f);
        new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                if (!witch.isValid() || witch.isDead()) {
                    restore(witch);
                    cancel();
                    return;
                }
                drawArcAndDamage(inst, witch, startYaw + tick * (360.0 / SWEEP_TICKS),
                        360.0 / SWEEP_TICKS, damaged);
                tick++;
                if (tick >= SWEEP_TICKS) {
                    restore(witch);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void drawArcAndDamage(MonsterInstance inst, Witch witch, double startDeg, double sweepDeg,
            Set<UUID> damaged) {
        World world = witch.getWorld();
        Location center = witch.getLocation();
        Particle.DustOptions green = new Particle.DustOptions(Color.fromRGB(60, 240, 65), 1.25f);
        Particle.DustOptions purple = new Particle.DustOptions(Color.fromRGB(175, 65, 230), 1.25f);
        for (double deg = startDeg; deg <= startDeg + sweepDeg; deg += 4.0) {
            double rad = Math.toRadians(deg);
            Vector tangent = new Vector(-Math.sin(rad), 0.02, Math.cos(rad)).multiply(0.45);
            for (double r = 1.5; r <= RANGE; r += 0.8) {
                Location at = center.clone().add(Math.cos(rad) * r, 0.5, Math.sin(rad) * r);
                world.spawnParticle(Particle.DUST, at, 1, 0.01, 0.01, 0.01, 0.0,
                        random.nextBoolean() ? green : purple);
                world.spawnParticle(Particle.WITCH, at, 0, tangent.getX(), tangent.getY(), tangent.getZ(), 0.75);
                if (r >= RANGE - 1.0) {
                    world.spawnParticle(Particle.SWEEP_ATTACK, at, 1, 0.05, 0.0, 0.05, 0.0);
                }
            }
        }
        world.playSound(center, Sound.ITEM_TRIDENT_RIPTIDE_1, SoundCategory.HOSTILE, 0.85f,
                0.75f + tickPitch(startDeg));
        world.playSound(center, Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.HOSTILE, 0.75f,
                0.65f + tickPitch(startDeg));
        for (UUID uuid : members) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || !player.isOnline() || player.isDead()
                    || player.getGameMode() == GameMode.SPECTATOR || !player.getWorld().equals(world))
                continue;
            if (damaged.contains(uuid))
                continue;
            if (!player.isOnGround())
                continue;
            Location p = player.getLocation();
            double dy = p.getY() - center.getY();
            if (dy > 1.2 || dy < -1.5)
                continue;
            double dx = p.getX() - center.getX();
            double dz = p.getZ() - center.getZ();
            if (dx * dx + dz * dz > RANGE * RANGE)
                continue;
            damaged.add(uuid);
            damagePlayer(inst, player, inst.getStats().getAttack() * (hard ? 4.0 : 2.0));
        }
    }

    private float tickPitch(double startDeg) {
        return (float) ((Math.sin(Math.toRadians(startDeg)) + 1.0) * 0.2);
    }

    private void restore(LivingEntity entity) {
        if (entity instanceof Mob mob && entity.isValid() && !entity.isDead())
            mob.setAI(true);
    }

    @Override
    public void cleanup(MonsterInstance inst) {
        if (activeDisplay != null && activeDisplay.isValid())
            activeDisplay.remove();
        activeDisplay = null;
        if (inst.getEntity() instanceof LivingEntity living)
            restore(living);
    }

    private void sendSubtitle(Witch witch, String subtitle, int fadeIn, int stay, int fadeOut) {
        for (UUID uuid : members) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline() && !player.isDead()
                    && player.getGameMode() != GameMode.SPECTATOR
                    && player.getWorld().equals(witch.getWorld())) {
                player.sendTitle("", subtitle, fadeIn, stay, fadeOut);
            }
        }
    }

    private boolean hasTarget(Witch witch) {
        for (UUID uuid : members) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline() && !player.isDead()
                    && player.getGameMode() != GameMode.SPECTATOR
                    && player.getWorld().equals(witch.getWorld())
                    && player.getLocation().distanceSquared(witch.getLocation()) <= RANGE * RANGE)
                return true;
        }
        return false;
    }
}
