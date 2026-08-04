package org.y0x79min.rPG_Server.bosschallenge.skills;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Frog;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Witch;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;
import org.y0x79min.rPG_Server.mobs.MonsterStats;
import org.y0x79min.rPG_Server.mobs.skills.FieldBossSummonUtil;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.UUID;

public final class PoisonWitchFrogSummonSkill implements MonsterSkill {
    public static final String SUMMON_TAG = "poison_witch_frog";

    private static final long COOLDOWN_TICKS = 10L * 20L;
    private static final long CAST_TICKS = 20L;
    private static final double SEARCH_RANGE = 50.0;
    private static final int FROGS_PER_TARGET = 2;
    private static final int SOLO_TARGET_FROGS = 3;
    private static final int MAX_ACTIVE_FROGS = 8;
    private static final int FROG_MAX_AGE_TICKS = 20 * 20;
    private static final int PATH_RECALC_INTERVAL_TICKS = 20;

    private final Plugin plugin;
    private final Collection<UUID> members;
    private final boolean hard;
    private final Random random = new Random();

    public PoisonWitchFrogSummonSkill(Plugin plugin, Collection<UUID> members, boolean hard) {
        this.plugin = plugin;
        this.members = members;
        this.hard = hard;
    }

    @Override
    public String getId() {
        return "poison_witch_frog_summon";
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
                && !onlineMembers(witch).isEmpty();
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof Witch witch) || !witch.isValid() || witch.isDead())
            return;
        if (witch instanceof Mob mob) {
            mob.setAI(false);
            mob.setVelocity(new Vector(0.0, 0.0, 0.0));
        }
        new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                if (!witch.isValid() || witch.isDead() || tick >= CAST_TICKS) {
                    cancel();
                    return;
                }
                Location center = witch.getLocation().add(0.0, 1.1, 0.0);
                for (int i = 0; i < 5; i++) {
                    double angle = random.nextDouble() * Math.PI * 2.0;
                    double radius = 0.5 + random.nextDouble();
                    Location at = center.clone().add(Math.cos(angle) * radius, random.nextDouble() * 0.8, Math.sin(angle) * radius);
                    witch.getWorld().spawnParticle(Particle.ITEM_SLIME, at, 1, 0.03, 0.03, 0.03, 0.0);
                    witch.getWorld().spawnParticle(Particle.WITCH, at, 1, 0.02, 0.02, 0.02, 0.0);
                }
                if (tick % 5 == 0)
                    witch.getWorld().playSound(witch.getLocation(), Sound.ENTITY_FROG_AMBIENT,
                            SoundCategory.HOSTILE, 0.8f, 0.8f);
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof Witch witch) || !witch.isValid() || witch.isDead())
            return;
        List<Player> targets = onlineMembers(witch);
        if (targets.isEmpty())
            return;
        int spawnBudget = MAX_ACTIVE_FROGS - countActiveFrogs(witch);
        if (spawnBudget <= 0)
            return;
        if (targets.size() >= 2) {
            for (Player target : targets) {
                for (int i = 0; i < FROGS_PER_TARGET && spawnBudget > 0; i++) {
                    spawnFrog(inst, witch, target);
                    spawnBudget--;
                }
                if (spawnBudget <= 0)
                    break;
            }
        } else {
            Player target = targets.getFirst();
            for (int i = 0; i < SOLO_TARGET_FROGS && spawnBudget > 0; i++) {
                spawnFrog(inst, witch, target);
                spawnBudget--;
            }
        }
        witch.getWorld().playSound(witch.getLocation(), Sound.ENTITY_FROG_LONG_JUMP,
                SoundCategory.HOSTILE, 1.0f, 0.75f);
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        if (inst.getEntity() instanceof Mob mob && mob.isValid() && !mob.isDead())
            mob.setAI(true);
    }

    private void spawnFrog(MonsterInstance bossInst, Witch witch, Player target) {
        Location loc = findSpawnAround(witch.getLocation(), 5);
        if (loc == null)
            loc = witch.getLocation().clone().add(0.0, 0.2, 0.0);
        World world = loc.getWorld();
        if (world == null)
            return;
        Frog frog = (Frog) world.spawnEntity(loc, org.bukkit.entity.EntityType.FROG,
                CreatureSpawnEvent.SpawnReason.CUSTOM);
        FieldBossSummonUtil.mark(plugin, frog);
        frog.addScoreboardTag(SUMMON_TAG);
        frog.setPersistent(false);
        frog.setRemoveWhenFarAway(false);
        frog.setCanPickupItems(false);
        frog.setVariant(Frog.Variant.values()[random.nextInt(Frog.Variant.values().length)]);
        frog.setTarget(target);
        try {
            frog.setTongueTarget(target);
        } catch (Throwable ignored) {
        }
        if (frog.getAttribute(Attribute.FOLLOW_RANGE) != null)
            frog.getAttribute(Attribute.FOLLOW_RANGE).setBaseValue(50.0);
        if (frog.getAttribute(Attribute.MOVEMENT_SPEED) != null)
            frog.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(0.45);

        double hpValue = hard ? 1_000_000.0 : 50_000.0;
        if (frog.getAttribute(Attribute.MAX_HEALTH) != null) {
            frog.getAttribute(Attribute.MAX_HEALTH).setBaseValue(Math.min(hpValue, 1024.0));
            frog.setHealth(frog.getAttribute(Attribute.MAX_HEALTH).getBaseValue());
        }
        MonsterStats stats = new MonsterStats(bossInst.getStats().getLevel(), hpValue, hpValue,
                bossInst.getStats().getDefense(), bossInst.getStats().getAttack(), 0.45, 0.0, false,
                bossInst.getStats().getAccuracy(), bossInst.getStats().getEvasion());
        RPG_Server.getInstance().getMonsterManager().createInstance(frog, stats);
        world.spawnParticle(Particle.ITEM_SLIME, frog.getLocation().add(0.0, 0.3, 0.0),
                18, 0.3, 0.18, 0.3, 0.0);
        startFrogLoop(bossInst, frog, witch, target);
    }

    private void startFrogLoop(MonsterInstance bossInst, Frog frog, Witch witch, Player target) {
        new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                if (!frog.isValid() || frog.isDead()) {
                    cancel();
                    return;
                }
                if (tick >= FROG_MAX_AGE_TICKS) {
                    RPG_Server.getInstance().getMonsterManager().removeInstance(frog);
                    frog.remove();
                    cancel();
                    return;
                }
                if (!witch.isValid() || witch.isDead() || !target.isOnline() || target.isDead()
                        || !target.getWorld().equals(frog.getWorld())) {
                    RPG_Server.getInstance().getMonsterManager().removeInstance(frog);
                    frog.remove();
                    cancel();
                    return;
                }
                frog.setTarget(target);
                double distSq = frog.getLocation().distanceSquared(target.getLocation());
                if (distSq > 2.25) {
                    if (tick == 0 || tick % PATH_RECALC_INTERVAL_TICKS == 0)
                        frog.getPathfinder().moveTo(target, 1.25);
                    if (frog.isOnGround() && tick % 12 == 0) {
                        Vector dir = target.getLocation().toVector().subtract(frog.getLocation().toVector()).setY(0.0);
                        if (dir.lengthSquared() > 0.0001) {
                            dir.normalize().multiply(0.35).setY(0.35);
                            frog.setVelocity(dir);
                        }
                    }
                }
                if (distSq <= 6.25 && tick % 20 == 0) {
                    damagePlayer(bossInst, target, bossInst.getStats().getAttack());
                    frog.getWorld().spawnParticle(Particle.ITEM_SLIME, target.getLocation().add(0.0, 1.0, 0.0),
                            12, 0.25, 0.25, 0.25, 0.0);
                    frog.getWorld().playSound(frog.getLocation(), Sound.ENTITY_FROG_TONGUE,
                            SoundCategory.HOSTILE, 0.9f, 1.0f);
                }
                if (frog.getLocation().distanceSquared(witch.getLocation()) > 70.0 * 70.0) {
                    RPG_Server.getInstance().getMonsterManager().removeInstance(frog);
                    frog.remove();
                    cancel();
                    return;
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private int countActiveFrogs(Witch witch) {
        int count = 0;
        for (Entity entity : witch.getNearbyEntities(SEARCH_RANGE, SEARCH_RANGE, SEARCH_RANGE)) {
            if (entity.getScoreboardTags().contains(SUMMON_TAG))
                count++;
        }
        return count;
    }

    private Location findSpawnAround(Location center, int radius) {
        World world = center.getWorld();
        if (world == null)
            return null;
        int baseY = center.getBlockY();
        for (int tries = 0; tries < 50; tries++) {
            int x = center.getBlockX() + random.nextInt(radius * 2 + 1) - radius;
            int z = center.getBlockZ() + random.nextInt(radius * 2 + 1) - radius;
            int minY = Math.max(world.getMinHeight() + 1, baseY - 7);
            int maxY = Math.min(world.getMaxHeight() - 2, baseY + 7);
            for (int y = maxY; y >= minY; y--) {
                if (world.getBlockAt(x, y - 1, z).getType().isSolid()
                        && world.getBlockAt(x, y, z).isPassable()
                        && world.getBlockAt(x, y + 1, z).isPassable()) {
                    return new Location(world, x + 0.5, y, z + 0.5);
                }
            }
        }
        return null;
    }

    private List<Player> onlineMembers(Witch witch) {
        List<Player> players = new ArrayList<>();
        for (UUID uuid : members) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline() && !player.isDead()
                    && player.getGameMode() != GameMode.SPECTATOR
                    && player.getWorld().equals(witch.getWorld())
                    && player.getLocation().distanceSquared(witch.getLocation()) <= SEARCH_RANGE * SEARCH_RANGE) {
                players.add(player);
            }
        }
        return players;
    }
}
