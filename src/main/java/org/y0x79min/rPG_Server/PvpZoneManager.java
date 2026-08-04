package org.y0x79min.rPG_Server;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.y0x79min.rPG_Server.mobs.MonsterStats;
import org.y0x79min.rPG_Server.mobs.PlayerMonsterDamageCalculator;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PvpZoneManager implements Listener {
    public static final String WORLD_NAME = "world";
    public static final double CENTER_X = 55.5;
    public static final double BASE_Y = 37.0;
    public static final double CENTER_Z = -126.5;
    public static final double RADIUS = 31.0;
    public static final double HEIGHT = 10.0;
    public static final double DAMAGE_MULTIPLIER = 0.1;
    public static final double RESPAWN_X = 55.0;
    public static final double RESPAWN_Y = 36.0;
    public static final double RESPAWN_Z = -74.0;

    private final RPG_Server plugin;
    private final Set<UUID> pvpZoneDeaths = ConcurrentHashMap.newKeySet();
    private final Set<Integer> handledDamageEvents = ConcurrentHashMap.newKeySet();

    public PvpZoneManager(RPG_Server plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onPvpDamageLate(EntityDamageByEntityEvent event) {
        if (!isPvpWorld(event.getEntity()))
            return;
        if (!(event.getEntity() instanceof Player target))
            return;
        Player attacker = playerSource(event);
        if (attacker == null || !canPvp(attacker, target))
            return;

        int eventId = System.identityHashCode(event);
        if (handledDamageEvents.contains(eventId)) {
            event.setCancelled(true);
            event.setDamage(0.0);
            return;
        }

        if (event.isCancelled() || event.getDamage() <= 0.0) {
            handlePlayerCausedDamage(event, target);
        }
    }

    public boolean isInside(Player player) {
        if (player == null || player.getWorld() == null)
            return false;
        Location loc = player.getLocation();
        if (loc.getWorld() == null || !WORLD_NAME.equalsIgnoreCase(loc.getWorld().getName()))
            return false;
        double dx = loc.getX() - CENTER_X;
        double dz = loc.getZ() - CENTER_Z;
        if (dx * dx + dz * dz > RADIUS * RADIUS)
            return false;

        BoundingBox box = player.getBoundingBox();
        double minY = BASE_Y;
        double maxY = BASE_Y + HEIGHT;
        return box.getMaxY() >= minY && box.getMinY() <= maxY;
    }

    public boolean isInside(Location loc) {
        if (loc == null || loc.getWorld() == null)
            return false;
        if (!WORLD_NAME.equalsIgnoreCase(loc.getWorld().getName()))
            return false;
        double dy = loc.getY() - BASE_Y;
        if (dy < 0.0 || dy > HEIGHT)
            return false;
        double dx = loc.getX() - CENTER_X;
        double dz = loc.getZ() - CENTER_Z;
        return dx * dx + dz * dz <= RADIUS * RADIUS;
    }

    public boolean canPvp(Player attacker, Player target) {
        if (attacker == null || target == null)
            return false;
        if (!isPvpWorld(attacker) || !isPvpWorld(target))
            return false;
        if (attacker.getUniqueId().equals(target.getUniqueId()))
            return false;
        if (!attacker.isOnline() || !target.isOnline())
            return false;
        if (attacker.isDead() || target.isDead())
            return false;
        if (plugin.getAfkManager() != null
                && plugin.getAfkManager().isRewardTarget(target)
                && attacker.getWorld().equals(target.getWorld()))
            return true;
        return isInside(attacker) && isInside(target);
    }

    public Location respawnLocation() {
        World world = Bukkit.getWorld(WORLD_NAME);
        if (world == null)
            return null;
        return new Location(world, RESPAWN_X, RESPAWN_Y, RESPAWN_Z, 0f, 0f);
    }

    public boolean shouldDeferToLeftClickSkill(EntityDamageByEntityEvent event, Player target) {
        if (event == null || target == null)
            return false;
        if (!(event.getDamager() instanceof Player attacker))
            return false;
        if (!canPvp(attacker, target))
            return false;
        return false;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onPvpDamageEarly(EntityDamageByEntityEvent event) {
        if (!isPvpWorld(event.getEntity()))
            return;
        if (!(event.getEntity() instanceof Player target))
            return;
        Player attacker = playerSource(event);
        if (attacker == null)
            return;
        if (!canPvp(attacker, target))
            return;
        if (shouldDeferToLeftClickSkill(event, target))
            return;
        handlePlayerCausedDamage(event, target);
    }

    public boolean handlePlayerCausedDamage(EntityDamageByEntityEvent event, Player target) {
        if (event == null || target == null)
            return false;

        int eventId = System.identityHashCode(event);
        if (handledDamageEvents.contains(eventId)) {
            event.setCancelled(true);
            event.setDamage(0.0);
            return true;
        }

        Player attacker = null;
        Projectile projectile = null;
        if (event.getDamager() instanceof Player player) {
            attacker = player;
        } else if (event.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player player) {
            attacker = player;
            projectile = proj;
        }

        if (attacker == null)
            return false;

        if (projectile == null && plugin.getAfkManager() != null) {
            plugin.getAfkManager().markBasicAttackHandled(attacker, target);
        }

        if (!canPvp(attacker, target)) {
            event.setCancelled(true);
            event.setDamage(0.0);
            return true;
        }
        if (plugin.getAfkManager() != null
                && !plugin.getAfkManager().canHitRewardTarget(attacker, target, true)) {
            event.setCancelled(true);
            event.setDamage(0.0);
            return true;
        }

        handledDamageEvents.add(eventId);
        Bukkit.getScheduler().runTask(plugin, () -> handledDamageEvents.remove(eventId));

        if (projectile != null) {
            applyProjectileDamage(attacker, target, projectile);
            event.setCancelled(true);
            event.setDamage(0.0);
            return true;
        }

        applyMeleeDamage(attacker, target, event);
        event.setCancelled(true);
        event.setDamage(0.0);
        return true;
    }

    private Player playerSource(EntityDamageByEntityEvent event) {
        if (event == null)
            return null;
        if (event.getDamager() instanceof Player player)
            return player;
        if (event.getDamager() instanceof Projectile projectile && projectile.getShooter() instanceof Player player)
            return player;
        return null;
    }

    public boolean applySkillDamage(Player attacker, Player target, double percent, boolean skillDamage,
            Double minOverride, Double maxOverride, Double critOverride, Double critDamageOverride,
            Double accuracyOverride, double finalMultiplier) {
        if (!canPvp(attacker, target))
            return false;
        if (plugin.getAfkManager() != null
                && !plugin.getAfkManager().canHitRewardTarget(attacker, target, true))
            return false;
        DamageResult result = calculateDamage(attacker, target, percent, skillDamage, minOverride, maxOverride,
                critOverride, critDamageOverride, accuracyOverride, Math.max(0.0, finalMultiplier), true);
        applyDamageResult(attacker, target, result, true);
        return result.damage() > 0.0;
    }

    public boolean applyAfkBasicAttack(Player attacker, Player target) {
        if (plugin.getAfkManager() == null
                || !plugin.getAfkManager().isRewardTarget(target)
                || !canPvp(attacker, target)
                || !plugin.getAfkManager().canHitRewardTarget(attacker, target, true))
            return false;

        double cooldown = 1.0;
        double finalMultiplier = cooldown;
        WeaponType weaponType = WeaponType.fromItem(attacker.getInventory().getItemInMainHand());
        if (weaponType != null) {
            finalMultiplier *= weaponType.meleeDamageMultiplier();
            finalMultiplier *= weaponMastery(attacker, weaponType);
        }

        DamageResult result = calculateDamage(attacker, target, 100.0, false,
                null, null, null, null, null, finalMultiplier, false, 0.0);
        applyDamageResult(attacker, target, result, false);
        attacker.resetCooldown();

        if (result.damage() >= 1.0 && plugin.getSkillSystemManager() != null) {
            plugin.getSkillSystemManager().tryTriggerSwordMasterBasicAttack(attacker, (float) cooldown);
            plugin.getSkillSystemManager().tryTriggerWhirlingBladeBasicAttack(attacker, (float) cooldown);
        }
        return result.damage() > 0.0;
    }

    private void applyProjectileDamage(Player attacker, Player target, Projectile projectile) {
        PersistentDataContainer dc = projectile.getPersistentDataContainer();
        Double min = dc.get(new NamespacedKey(plugin, "atk_min"), PersistentDataType.DOUBLE);
        Double max = dc.get(new NamespacedKey(plugin, "atk_max"), PersistentDataType.DOUBLE);
        Double crit = dc.get(new NamespacedKey(plugin, "crit"), PersistentDataType.DOUBLE);
        Double critDmg = dc.get(new NamespacedKey(plugin, "crit_dmg"), PersistentDataType.DOUBLE);
        Double accuracy = dc.get(new NamespacedKey(plugin, "accuracy"), PersistentDataType.DOUBLE);
        String damageStat = dc.get(new NamespacedKey(plugin, "damage_stat"), PersistentDataType.STRING);

        WeaponType projectileType = projectile instanceof Arrow ? WeaponType.BOW
                : projectile.getType().name().equals("TRIDENT") ? WeaponType.SPEAR : null;
        double finalMultiplier = weaponMastery(attacker, projectileType);
        boolean skillDamage = "skill".equalsIgnoreCase(damageStat);

        DamageResult result = calculateDamage(attacker, target, 100.0, skillDamage, min, max, crit, critDmg, accuracy,
                finalMultiplier, true);
        applyDamageResult(attacker, target, result, true);

        if (result.damage() >= 1.0
                && !skillDamage
                && plugin.getSkillSystemManager() != null
                && (projectile instanceof Arrow || projectile.getType().name().equals("TRIDENT"))) {
            double attackRatio = 1.0;
            if (projectile instanceof Arrow) {
                Double bowForce = dc.get(new NamespacedKey(plugin, "aura_master_bow_force"),
                        PersistentDataType.DOUBLE);
                attackRatio = bowForce == null || bowForce < 0.8 ? 0.0 : 1.0;
            }
            plugin.getSkillSystemManager().tryTriggerSwordMasterBasicAttack(
                    attacker,
                    attackRatio,
                    projectile.getVelocity(),
                    target.getLocation().add(0.0, target.getHeight() * 0.5, 0.0));
        }
    }

    private void applyMeleeDamage(Player attacker, Player target, EntityDamageByEntityEvent event) {
        double finalMultiplier = 1.0;
        double specialAttackPercent = 0.0;
        String damageType = getDamageTypeKey(event);
        ItemStack weapon = attacker.getInventory().getItemInMainHand();
        WeaponType weaponType = WeaponType.fromItem(weapon);

        boolean protectedAfkTarget = plugin.getAfkManager() != null
                && plugin.getAfkManager().isRewardTarget(target);
        double cooldown = protectedAfkTarget ? 1.0 : attackCooldownRatio(attacker);
        double vanillaDamage = event.getDamage();
        double baseDamage = getVanillaMainhandAttackDamage(weapon);
        double bonus = Math.max(0.0, vanillaDamage - baseDamage);

        if (isSpearDamage(damageType) || weaponType == WeaponType.SPEAR && bonus > 0.0) {
            specialAttackPercent = Math.min(100.0, bonus / 50.0 * 100.0);
            finalMultiplier *= 1.0 + (specialAttackPercent / 100.0);
        } else if (isMaceSmashDamage(damageType) || weaponType == WeaponType.MACE && bonus > 0.0) {
            specialAttackPercent = Math.min(400.0, bonus * 6.0);
            finalMultiplier *= 1.0 + (specialAttackPercent / 100.0);
        } else {
            finalMultiplier *= cooldown;
        }

        if (weaponType != null) {
            finalMultiplier *= weaponType.meleeDamageMultiplier();
            finalMultiplier *= weaponMastery(attacker, weaponType);
        }

        DamageResult result = calculateDamage(attacker, target, 100.0, false, null, null, null, null, null,
                finalMultiplier, false, specialAttackPercent);
        applyDamageResult(attacker, target, result, false);

        if (result.damage() > 0.0
                && (isMaceSmashDamage(damageType) || weaponType == WeaponType.MACE && specialAttackPercent > 0.0)) {
            spawnMaceSmashEffect(target.getLocation());
        }

        if (result.damage() >= 1.0 && plugin.getSkillSystemManager() != null
                && !(isSpearDamage(damageType) || weaponType == WeaponType.SPEAR && specialAttackPercent > 0.0)
                && !(isMaceSmashDamage(damageType) || weaponType == WeaponType.MACE && specialAttackPercent > 0.0)) {
            float cool = (float) cooldown;
            plugin.getSkillSystemManager().tryTriggerSwordMasterBasicAttack(attacker, cool);
            plugin.getSkillSystemManager().tryTriggerWhirlingBladeBasicAttack(attacker, cool);
        }
    }

    private DamageResult calculateDamage(Player attacker, Player target, double percent, boolean skillDamage,
            Double minOverride, Double maxOverride, Double critOverride, Double critDamageOverride,
            Double accuracyOverride, double finalMultiplier, boolean ignoreIFrame) {
        return calculateDamage(attacker, target, percent, skillDamage, minOverride, maxOverride, critOverride,
                critDamageOverride, accuracyOverride, finalMultiplier, ignoreIFrame, 0.0);
    }

    private DamageResult calculateDamage(Player attacker, Player target, double percent, boolean skillDamage,
            Double minOverride, Double maxOverride, Double critOverride, Double critDamageOverride,
            Double accuracyOverride, double finalMultiplier, boolean ignoreIFrame, double specialAttackPercent) {
        PlayerState attackerState = plugin.getPlayerStateManager().getState(attacker.getUniqueId());
        PlayerState targetState = plugin.getPlayerStateManager().getState(target.getUniqueId());
        if (attackerState == null || targetState == null)
            return new DamageResult(false, false, 0.0, ignoreIFrame, specialAttackPercent);

        boolean protectedAfkTarget = plugin.getAfkManager() != null
                && plugin.getAfkManager().isRewardTarget(target);
        MonsterStats targetAsMonster = new MonsterStats(
                protectedAfkTarget ? attackerState.getLevel() : targetState.getLevel(),
                targetState.getMaxHealth(),
                targetState.getCurrentHealth(),
                protectedAfkTarget ? 0.0 : targetState.getDefense(),
                0.0,
                0.0,
                0.0,
                false,
                targetState.getAccuracy(),
                protectedAfkTarget ? 0.0 : targetState.getEvasion());

        Double effectiveAccuracyOverride = accuracyOverride;
        if (protectedAfkTarget) {
            effectiveAccuracyOverride = Double.MAX_VALUE;
        }

        PlayerMonsterDamageCalculator.Result result = PlayerMonsterDamageCalculator.calculate(
                attackerState,
                targetAsMonster,
                PlayerMonsterDamageCalculator.Options
                        .builder(skillDamage
                                ? PlayerMonsterDamageCalculator.DamageStat.SKILL_ATTACK
                                : PlayerMonsterDamageCalculator.DamageStat.BASIC_ATTACK)
                        .percent(percent)
                        .statOverrides(minOverride, maxOverride, critOverride, critDamageOverride,
                                effectiveAccuracyOverride)
                        .finalMultiplier(Math.max(0.0, finalMultiplier)
                                * (protectedAfkTarget ? 1.0 : DAMAGE_MULTIPLIER))
                        .build());

        return new DamageResult(result.missed(), result.critical(), result.damage(), ignoreIFrame,
                specialAttackPercent);
    }

    private void applyDamageResult(Player attacker, Player target, DamageResult result, boolean ignoreIFrame) {
        if (result == null)
            return;
        PlayerState targetState = plugin.getPlayerStateManager().getState(target.getUniqueId());
        if (targetState == null)
            return;
        boolean protectedAfkTarget = plugin.getAfkManager() != null
                && plugin.getAfkManager().isRewardTarget(target);
        if (!ignoreIFrame && target.getNoDamageTicks() > 0)
            return;
        if (!protectedAfkTarget
                && plugin.getSkillSystemManager() != null
                && plugin.getSkillSystemManager().tryConsumeAnyParry(target))
            return;

        if (result.missed()) {
            spawnFloatingDamage(target, -10, false, 0.0);
            plugin.getPlayerStateManager().sendStatusActionBarHpDelta(target, "§3§l회피!");
            return;
        }

        double damage = result.damage();
        if (damage <= 0.0)
            return;

        forceDismountPetRideOnDamage(attacker);

        double newHp = protectedAfkTarget
                ? targetState.getCurrentHealth()
                : Math.max(0.0, targetState.getCurrentHealth() - damage);
        if (!protectedAfkTarget) {
            targetState.setCurrentHealth(newHp);
        }
        targetState.setLastDamagedAt(System.currentTimeMillis());
        if (!protectedAfkTarget) {
            syncVanillaHealth(target, targetState);
        }
        target.getWorld().playSound(target.getLocation(), Sound.ENTITY_PLAYER_HURT, SoundCategory.PLAYERS, 0.9f, 1.05f);
        target.playHurtAnimation(0f);
        if (!protectedAfkTarget) {
            applyPvpKnockback(attacker, target);
        }
        if (!ignoreIFrame) {
            target.setNoDamageTicks(6);
        }

        String damageText = damage >= 1.0 ? String.valueOf((int) Math.round(damage))
                : String.format(java.util.Locale.US, "%.1f", Math.max(0.1, Math.round(damage * 10.0) / 10.0));
        spawnFloatingDamage(target, damage, result.critical(), result.specialAttackPercent());
        plugin.getPlayerStateManager().sendStatusActionBarHpDelta(target, "§4§l-" + damageText);

        if (protectedAfkTarget) {
            plugin.getAfkManager().handleRewardHit(attacker, target, damage);
        }

        if (!protectedAfkTarget && newHp <= 0.0) {
            targetState.setCurrentHealth(0.0);
            target.setHealth(0.0);
        }
    }

    private void forceDismountPetRideOnDamage(Player attacker) {
        if (attacker == null || plugin.getPetSystemManager() == null)
            return;
        if (plugin.getPetSystemManager().isPetRiding(attacker.getUniqueId())) {
            plugin.getPetSystemManager().forceDismountPet(attacker, true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerDeath(PlayerDeathEvent event) {
        Player player = event.getEntity();
        if (isInside(player)) {
            pvpZoneDeaths.add(player.getUniqueId());
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        if (!pvpZoneDeaths.remove(player.getUniqueId()))
            return;
        Location respawn = respawnLocation();
        if (respawn != null) {
            event.setRespawnLocation(respawn);
            player.setRespawnLocation(respawn, true);
        }
    }

    private void syncVanillaHealth(Player player, PlayerState state) {
        AttributeInstance attr = player.getAttribute(Attribute.MAX_HEALTH);
        if (attr == null || player.isDead())
            return;
        attr.setBaseValue(20.0);
        double maxHp = Math.max(1.0, state.getMaxHealth());
        double ratio = Math.max(0.0, Math.min(1.0, state.getCurrentHealth() / maxHp));
        double mcHealth = Math.max(0.5, Math.min(20.0, 20.0 * ratio));
        if (mcHealth >= 19.0 && mcHealth < 20.0)
            mcHealth = 19.0;
        player.setHealth(mcHealth);
    }

    private void spawnMaceSmashEffect(Location loc) {
        if (loc == null || loc.getWorld() == null)
            return;
        Location base = loc.clone().add(0, 0.12, 0);
        loc.getWorld().spawnParticle(Particle.EXPLOSION, base, 1, 0.1, 0.05, 0.1, 0.0);
        loc.getWorld().spawnParticle(Particle.BLOCK, base, 35, 0.55, 0.08, 0.55, 0.08,
                Material.STONE.createBlockData());
        loc.getWorld().playSound(base, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.55f, 1.35f);
    }

    private void spawnFloatingDamage(Player target, double damage, boolean critical, double specialAttackPercent) {
        if (target == null || target.getWorld() == null)
            return;

        Location hit = target.getLocation().add(0, target.getHeight() * 0.8, 0);
        target.getWorld().spawnParticle(Particle.CRIT, hit, 6, 0.2, 0.2, 0.2, 0.0);
        target.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, hit, 4, 0.15, 0.1, 0.15, 0.0);
        target.getWorld().spawnParticle(Particle.SWEEP_ATTACK,
                target.getLocation().add(0, target.getHeight() * 0.7, 0),
                1, 0.0, 0.0, 0.0, 0.0);
        if (plugin.getSkillSystemManager() != null) {
            plugin.getSkillSystemManager().spawnFloatingDamage(
                    target,
                    damage,
                    critical,
                    "pvp_damage",
                    specialAttackPercent);
        }
    }

    private double weaponMastery(Player player, WeaponType type) {
        if (player == null || type == null || plugin.getSkillSystemManager() == null)
            return 1.0;
        return plugin.getSkillSystemManager().weaponMasteryBonus(player, type);
    }

    private boolean isPvpWorld(Entity entity) {
        return entity != null
                && entity.getWorld() != null
                && WORLD_NAME.equalsIgnoreCase(entity.getWorld().getName());
    }

    private float attackCooldownRatio(Player player) {
        if (player == null)
            return 1.0f;
        return Math.max(0.0f, Math.min(1.0f, player.getAttackCooldown()));
    }

    private void applyPvpKnockback(Player attacker, Player target) {
        if (attacker == null || target == null)
            return;
        org.bukkit.util.Vector dir = target.getLocation().toVector().subtract(attacker.getLocation().toVector());
        dir.setY(0.0);
        if (dir.lengthSquared() < 0.0001) {
            dir = attacker.getLocation().getDirection().clone().setY(0.0).multiply(-1.0);
        }
        if (dir.lengthSquared() < 0.0001)
            return;
        dir.normalize().multiply(0.32);
        dir.setY(0.18);
        target.setVelocity(target.getVelocity().add(dir));
    }

    private String getDamageTypeKey(EntityDamageEvent event) {
        if (event.getDamageSource() == null || event.getDamageSource().getDamageType() == null)
            return "";
        try {
            return event.getDamageSource().getDamageType().getKey().toString();
        } catch (Throwable ignored) {
            return "";
        }
    }

    private boolean isSpearDamage(String damageType) {
        return "minecraft:spear".equalsIgnoreCase(damageType);
    }

    private boolean isMaceSmashDamage(String damageType) {
        return "minecraft:mace_smash".equalsIgnoreCase(damageType);
    }

    private double getVanillaMainhandAttackDamage(ItemStack item) {
        if (item == null || item.getType().isAir())
            return 0.0;
        double base = 1.0;
        double addNumber = 0.0;
        double addScalar = 0.0;
        double multiplyScalar1 = 1.0;
        var modifiers = item.getItemMeta() != null && item.getItemMeta().hasAttributeModifiers()
                ? item.getItemMeta().getAttributeModifiers(EquipmentSlot.HAND)
                : item.getType().getDefaultAttributeModifiers(EquipmentSlot.HAND);
        if (modifiers == null || modifiers.isEmpty())
            return 0.0;
        for (var mod : modifiers.get(Attribute.ATTACK_DAMAGE)) {
            switch (mod.getOperation()) {
                case ADD_NUMBER -> addNumber += mod.getAmount();
                case ADD_SCALAR -> addScalar += mod.getAmount();
                case MULTIPLY_SCALAR_1 -> multiplyScalar1 *= 1.0 + mod.getAmount();
            }
        }
        return Math.max(0.0, (base + addNumber) * (1.0 + addScalar) * multiplyScalar1);
    }

    private record DamageResult(boolean missed, boolean critical, double damage, boolean ignoreIFrame,
            double specialAttackPercent) {
    }

}
