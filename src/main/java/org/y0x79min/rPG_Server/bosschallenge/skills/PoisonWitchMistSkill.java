package org.y0x79min.rPG_Server.bosschallenge.skills;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Witch;
import org.bukkit.plugin.Plugin;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.Collection;
import java.util.Comparator;
import java.util.Map;
import java.util.UUID;

public final class PoisonWitchMistSkill implements MonsterSkill {
    private static final long COOLDOWN_TICKS = 8L * 20L;
    private static final double SEARCH_RANGE = 50.0;

    private final Plugin plugin;
    private final Collection<UUID> members;
    private final boolean hard;

    public PoisonWitchMistSkill(Plugin plugin, Collection<UUID> members, boolean hard) {
        this.plugin = plugin;
        this.members = members;
        this.hard = hard;
    }

    @Override
    public String getId() {
        return "poison_witch_mist";
    }

    @Override
    public long getCooldownTicks() {
        return COOLDOWN_TICKS;
    }

    @Override
    public long getCastTicks() {
        return 0L;
    }

    @Override
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        return inst.getEntity() instanceof Witch witch
                && witch.isValid()
                && !witch.isDead()
                && selectTarget(inst, witch) != null;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
    }

    @Override
    public void cast(MonsterInstance inst) {
        if (!(inst.getEntity() instanceof Witch witch) || !witch.isValid() || witch.isDead())
            return;
        Player target = selectTarget(inst, witch);
        if (target == null)
            return;
        if (witch instanceof Mob mob)
            mob.setTarget(target);
        double percent = hard ? 0.40 : 0.20;
        PoisonWitchMistUtil.castMist(plugin, inst, witch, target.getLocation(), 8, 7, 5, percent, members, true);
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
    }

    private Player selectTarget(MonsterInstance inst, Witch witch) {
        Player topDamage = inst.getDamageByPlayer().entrySet().stream()
                .filter(e -> e.getValue() > 0.0)
                .sorted(Map.Entry.<UUID, Double>comparingByValue(Comparator.reverseOrder()))
                .map(e -> Bukkit.getPlayer(e.getKey()))
                .filter(p -> isValidTarget(witch, p, Double.MAX_VALUE))
                .findFirst()
                .orElse(null);
        if (topDamage != null)
            return topDamage;

        Player nearest = null;
        double best = SEARCH_RANGE * SEARCH_RANGE;
        Location origin = witch.getLocation();
        for (UUID uuid : members) {
            Player player = Bukkit.getPlayer(uuid);
            if (!isValidTarget(witch, player, best))
                continue;
            double dist = player.getLocation().distanceSquared(origin);
            if (dist < best) {
                best = dist;
                nearest = player;
            }
        }
        return nearest;
    }

    private boolean isValidTarget(Witch witch, Player player, double maxDistanceSquared) {
        return player != null
                && player.isOnline()
                && !player.isDead()
                && player.getGameMode() != GameMode.SPECTATOR
                && player.getWorld().equals(witch.getWorld())
                && player.getLocation().distanceSquared(witch.getLocation()) <= maxDistanceSquared;
    }
}
