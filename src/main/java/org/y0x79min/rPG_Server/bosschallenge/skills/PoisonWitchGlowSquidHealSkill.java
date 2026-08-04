package org.y0x79min.rPG_Server.bosschallenge.skills;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.GlowSquid;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Witch;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterNameUtil;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;
import org.y0x79min.rPG_Server.mobs.MonsterStats;
import org.y0x79min.rPG_Server.mobs.skills.FieldBossSummonUtil;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.UUID;

public final class PoisonWitchGlowSquidHealSkill implements MonsterSkill {
    public static final String SUMMON_TAG = "poison_witch_glow_squid";

    private static final long COOLDOWN_TICKS = 30L * 20L;
    private static final long CAST_TICKS = 5L;
    private static final long ABSORB_TICKS = 15L * 20L;
    private static final int SUMMON_COUNT = 3;
    private static final double HEAL_PERCENT_PER_SQUID = 0.10;

    private final Plugin plugin;
    private final Collection<UUID> members;
    private final Location roomCenter;
    private final boolean hard;
    private final Random random = new Random();

    public PoisonWitchGlowSquidHealSkill(Plugin plugin, Collection<UUID> members, Location roomCenter, boolean hard) {
        this.plugin = plugin;
        this.members = members;
        this.roomCenter = roomCenter.clone();
        this.hard = hard;
    }

    @Override
    public String getId() {
        return "poison_witch_glow_squid_heal";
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
                && !onlineMembers(witch.getWorld()).isEmpty();
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof Witch witch) || !witch.isValid() || witch.isDead())
            return;
        witch.getWorld().playSound(witch.getLocation(), Sound.ENTITY_GLOW_SQUID_AMBIENT, SoundCategory.HOSTILE, 1.0f, 0.65f);
        new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                if (!witch.isValid() || witch.isDead() || tick >= CAST_TICKS) {
                    cancel();
                    return;
                }
                Location center = witch.getLocation().add(0.0, 1.2, 0.0);
                for (int i = 0; i < 10; i++) {
                    double angle = random.nextDouble() * Math.PI * 2.0;
                    double radius = 0.45 + random.nextDouble() * 1.0;
                    Location at = center.clone().add(Math.cos(angle) * radius, random.nextDouble(), Math.sin(angle) * radius);
                    witch.getWorld().spawnParticle(Particle.GLOW, at, 2, 0.04, 0.04, 0.04, 0.01);
                    witch.getWorld().spawnParticle(Particle.WITCH, at, 1, 0.03, 0.03, 0.03, 0.0);
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof Witch witch) || !witch.isValid() || witch.isDead())
            return;
        List<GlowSquid> squids = new ArrayList<>();
        for (int i = 0; i < SUMMON_COUNT; i++) {
            Location loc = findRoomSpawnLocation();
            if (loc == null)
                loc = witch.getLocation();
            GlowSquid squid = spawnSquid(inst, loc, witch);
            if (squid != null)
                squids.add(squid);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> resolveSquids(inst, witch, squids), ABSORB_TICKS);
        Bukkit.getScheduler().runTaskLater(plugin, () -> warnSquids(squids), ABSORB_TICKS - 20L);
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        if (inst.getEntity() instanceof Mob mob && mob.isValid() && !mob.isDead())
            mob.setAI(true);
    }

    private GlowSquid spawnSquid(MonsterInstance bossInst, Location loc, Witch owner) {
        World world = loc.getWorld();
        if (world == null)
            return null;
        GlowSquid squid = (GlowSquid) world.spawnEntity(loc, org.bukkit.entity.EntityType.GLOW_SQUID,
                CreatureSpawnEvent.SpawnReason.CUSTOM);
        FieldBossSummonUtil.mark(plugin, squid);
        squid.addScoreboardTag(SUMMON_TAG);
        squid.setPersistent(false);
        squid.setRemoveWhenFarAway(false);
        squid.setSilent(true);
        squid.setAI(false);
        squid.setCanPickupItems(false);
        squid.addPotionEffect(new PotionEffect(PotionEffectType.GLOWING, 20 * 20, 0, false, false, true));

        double hpValue = hard ? 1_000_000.0 / 3.0 : 50_000.0 / 3.0;
        AttributeInstance hp = squid.getAttribute(Attribute.MAX_HEALTH);
        if (hp != null)
            hp.setBaseValue(Math.min(hpValue, 1024.0));
        squid.setHealth(Math.min(squid.getAttribute(Attribute.MAX_HEALTH) == null ? 20.0
                : squid.getAttribute(Attribute.MAX_HEALTH).getBaseValue(), 1024.0));
        if (squid.getAttribute(Attribute.FOLLOW_RANGE) != null)
            squid.getAttribute(Attribute.FOLLOW_RANGE).setBaseValue(50.0);

        MonsterStats stats = new MonsterStats(bossInst.getStats().getLevel(), hpValue, hpValue,
                bossInst.getStats().getDefense(), 0.0, 0.0, 0.0, false,
                bossInst.getStats().getAccuracy(), bossInst.getStats().getEvasion());
        RPG_Server.getInstance().getMonsterManager().createInstance(squid, stats);
        world.spawnParticle(Particle.GLOW, loc.clone().add(0.0, 0.8, 0.0), 40, 0.35, 0.45, 0.35, 0.03);
        world.playSound(loc, Sound.ENTITY_GLOW_SQUID_SQUIRT, SoundCategory.HOSTILE, 0.8f, 0.8f);

        new BukkitRunnable() {
            @Override
            public void run() {
                if (!squid.isValid() || squid.isDead()) {
                    cancel();
                    return;
                }
                if (!owner.isValid() || owner.isDead()) {
                    squid.remove();
                    cancel();
                    return;
                }
                squid.setRemainingAir(squid.getMaximumAir());
                squid.setVelocity(new Vector(0.0, 0.0, 0.0));
            }
        }.runTaskTimer(plugin, 1L, 10L);
        return squid;
    }

    private void warnSquids(List<GlowSquid> squids) {
        for (GlowSquid squid : squids) {
            if (squid.isValid() && !squid.isDead()) {
                squid.getWorld().spawnParticle(Particle.GLOW, squid.getLocation().add(0.0, 0.8, 0.0),
                        50, 0.6, 0.7, 0.6, 0.04);
                squid.getWorld().playSound(squid.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT,
                        SoundCategory.HOSTILE, 0.7f, 1.8f);
            }
        }
    }

    private void resolveSquids(MonsterInstance inst, Witch witch, List<GlowSquid> squids) {
        if (!witch.isValid() || witch.isDead())
            return;
        for (GlowSquid squid : squids) {
            if (!squid.isValid() || squid.isDead())
                continue;
            Location loc = squid.getLocation().clone();
            healBoss(inst, witch, HEAL_PERCENT_PER_SQUID);
            startAbsorbLine(loc, witch);
            PoisonWitchMistUtil.castMist(plugin, inst, witch, loc, 4, 4, 3, hard ? 0.40 : 0.20, members, false);
            RPG_Server.getInstance().getMonsterManager().removeInstance(squid);
            squid.remove();
        }
    }

    private void healBoss(MonsterInstance inst, Witch witch, double percent) {
        MonsterStats stats = inst.getStats();
        double max = stats.getMaxHp();
        stats.setCurrentHp(Math.min(max, stats.getCurrentHp() + max * percent));
        MonsterNameUtil.updateHpBar(witch, stats);
    }

    private void startAbsorbLine(Location from, Witch witch) {
        new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                if (!witch.isValid() || witch.isDead() || tick >= 20) {
                    cancel();
                    return;
                }
                Location to = witch.getLocation().add(0.0, 1.7 + tick * 0.04, 0.0);
                Vector diff = to.toVector().subtract(from.toVector());
                double len = diff.length();
                if (len > 0.01) {
                    diff.normalize();
                    for (double d = 0.0; d <= len; d += 0.45) {
                        Location at = from.clone().add(diff.clone().multiply(d)).add(0.0, tick * 0.04, 0.0);
                        from.getWorld().spawnParticle(Particle.GLOW, at, 1, 0.03, 0.03, 0.03, 0.0);
                    }
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private Location findRoomSpawnLocation() {
        World world = roomCenter.getWorld();
        if (world == null)
            return null;
        int radius = 18;
        for (int tries = 0; tries < 80; tries++) {
            int x = roomCenter.getBlockX() + random.nextInt(radius * 2 + 1) - radius;
            int z = roomCenter.getBlockZ() + random.nextInt(radius * 2 + 1) - radius;
            int minY = Math.max(world.getMinHeight() + 1, roomCenter.getBlockY() - 8);
            int maxY = Math.min(world.getMaxHeight() - 2, roomCenter.getBlockY() + 8);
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

    private List<Player> onlineMembers(World world) {
        List<Player> players = new ArrayList<>();
        for (UUID uuid : members) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline() && !player.isDead()
                    && player.getGameMode() != GameMode.SPECTATOR && player.getWorld().equals(world))
                players.add(player);
        }
        return players;
    }
}
