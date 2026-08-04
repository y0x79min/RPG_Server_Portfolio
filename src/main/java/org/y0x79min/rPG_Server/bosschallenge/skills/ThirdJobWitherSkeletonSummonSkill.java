package org.y0x79min.rPG_Server.bosschallenge.skills;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wither;
import org.bukkit.entity.WitherSkeleton;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;
import org.y0x79min.rPG_Server.mobs.MonsterStats;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

public class ThirdJobWitherSkeletonSummonSkill implements MonsterSkill {
    public static final String SUMMON_TAG = "third_job_wither_skeleton_summon";
    private final Plugin plugin;
    private final List<BlockDisplay> activeDisplays = new ArrayList<>();

    public ThirdJobWitherSkeletonSummonSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "third_job_wither_skeleton_summon";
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
        if (target != null)
            wither.setTarget(target);
        int count = ThreadLocalRandom.current().nextInt(3, 6);
        World world = wither.getWorld();
        for (int i = 0; i < count; i++) {
            Location loc = wither.getLocation().add(0, 2.6, 0);
            BlockDisplay head = world.spawn(loc, BlockDisplay.class, display -> {
                display.setBlock(Material.WITHER_SKELETON_SKULL.createBlockData());
                display.setPersistent(false);
                display.setGlowing(true);
                display.setBrightness(new Display.Brightness(15, 15));
                display.setTransformation(new Transformation(
                        new Vector3f(-0.35f, -0.35f, -0.35f),
                        new Quaternionf(),
                        new Vector3f(0.7f, 0.7f, 0.7f),
                        new Quaternionf()));
            });
            activeDisplays.add(head);
        }
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (wither.isDead() || !wither.isValid() || !inst.isCasting()) {
                    cancel();
                    return;
                }
                for (int i = 0; i < activeDisplays.size(); i++) {
                    BlockDisplay head = activeDisplays.get(i);
                    if (!head.isValid())
                        continue;
                    double angle = tick * 0.35 + Math.PI * 2 * i / Math.max(1, activeDisplays.size());
                    head.teleport(wither.getLocation().add(Math.cos(angle) * 2.0, 2.4 + Math.sin(tick * 0.2) * 0.25, Math.sin(angle) * 2.0));
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
        world.playSound(wither.getLocation(), Sound.ENTITY_WITHER_SKELETON_AMBIENT, SoundCategory.HOSTILE, 1.0f, 0.6f);
    }

    @Override
    public void cast(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof Wither wither))
            return;
        Player player = target(wither);
        if (player == null)
            return;
        List<Location> targets = pickTargets(player, activeDisplays.size());
        for (int i = 0; i < activeDisplays.size(); i++) {
            BlockDisplay head = activeDisplays.get(i);
            if (!head.isValid() || i >= targets.size())
                continue;
            Location dest = targets.get(i);
            Location start = head.getLocation();
            new BukkitRunnable() {
                int tick = 0;

                @Override
                public void run() {
                    if (!head.isValid()) {
                        cancel();
                        return;
                    }
                    double t = Math.min(1.0, tick / 10.0);
                    Location next = start.clone().add(dest.toVector().subtract(start.toVector()).multiply(t));
                    head.teleport(next);
                    head.getWorld().spawnParticle(Particle.SOUL, next, 4, 0.08, 0.08, 0.08, 0.01);
                    if (tick++ >= 10) {
                        spawnSkeleton(dest, player);
                        head.remove();
                        cancel();
                    }
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }
        activeDisplays.clear();
    }

    @Override
    public void cleanup(MonsterInstance inst) {
        for (BlockDisplay display : activeDisplays) {
            if (display.isValid())
                display.remove();
        }
        activeDisplays.clear();
    }

    private void spawnSkeleton(Location loc, Player target) {
        WitherSkeleton skeleton = (WitherSkeleton) loc.getWorld().spawnEntity(loc, org.bukkit.entity.EntityType.WITHER_SKELETON, CreatureSpawnEvent.SpawnReason.CUSTOM);
        skeleton.addScoreboardTag(SUMMON_TAG);
        skeleton.setPersistent(false);
        skeleton.getEquipment().setItemInMainHand(new ItemStack(Material.STONE_SWORD));
        skeleton.setTarget(target);
        MonsterStats stats = new MonsterStats(60, 5_000_000, 5_000_000, 500, 1000, 0.25, 0, false, 200, 200);
        RPG_Server.getInstance().getMonsterManager().createInstance(skeleton, stats);
        loc.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, loc.add(0, 1, 0), 35, 0.4, 0.8, 0.4, 0.04);
        loc.getWorld().playSound(loc, Sound.ENTITY_WITHER_SKELETON_HURT, SoundCategory.HOSTILE, 1.0f, 0.7f);
    }

    private List<Location> pickTargets(Player player, int count) {
        List<Location> out = new ArrayList<>();
        Location base = player.getLocation();
        for (int tries = 0; tries < 80 && out.size() < count; tries++) {
            double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2);
            double radius = ThreadLocalRandom.current().nextDouble(3.0, 8.0);
            Location loc = base.clone().add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
            loc.setY(base.getY());
            boolean overlap = false;
            for (Location other : out) {
                if (other.distanceSquared(loc) < 4.0) {
                    overlap = true;
                    break;
                }
            }
            if (!overlap)
                out.add(loc);
        }
        return out;
    }

    private Player target(Wither wither) {
        LivingEntity target = wither.getTarget();
        if (target instanceof Player player && player.isOnline() && !player.isDead() && player.getWorld().equals(wither.getWorld()))
            return player;
        return wither.getWorld().getNearbyPlayers(wither.getLocation(), 45.0).stream().filter(p -> !p.isDead()).findFirst().orElse(null);
    }
}
