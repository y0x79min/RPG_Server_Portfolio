package org.y0x79min.rPG_Server.skillsystem.skills.spear;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.skillsystem.PlayerRideDisplayManager;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public final class GhostSpearManager implements Listener {

    private static final String DISPLAY_GROUP = "ghost_spear";
    private static final double RETARGET_RANGE = 12.0;
    private static final double PROJECTILE_SPEED = 0.55;
    private static final int PROJECTILE_MAX_TICKS = 30;
    private static final float DISPLAY_SCALE = 1.1f;

    // passenger 엔티티 기준 높이를 실제 플레이어 위치 기준 발사 시작점으로 환산할 때 사용한다.
    private static final double PLAYER_PASSENGER_BASE_HEIGHT = 1.88;

    // 일반 창 머리 위 상대 위치/각도 조절값
    private static final float SPEAR_HEAD_RIGHT_OFFSET = 0.0f;
    private static final float SPEAR_HEAD_HEIGHT = 0.02f;
    private static final float SPEAR_HEAD_FORWARD_OFFSET = -0.95f;
    private static final float SPEAR_SLOT_SIDE_SPACING = 0.62f;
    private static final float SPEAR_CENTER_EXTRA_HEIGHT = 0.30f;
    private static final float SPEAR_HEAD_DOWN_PITCH_DEGREES = 110.0f;

    // 삼지창 머리 위 상대 위치/각도 조절값
    private static final float TRIDENT_HEAD_RIGHT_OFFSET = -0.58f;
    private static final float TRIDENT_HEAD_HEIGHT = 1.52f;
    private static final float TRIDENT_HEAD_FORWARD_OFFSET = 0.9f;
    private static final float TRIDENT_SLOT_SIDE_SPACING = 0.62f;
    private static final float TRIDENT_CENTER_EXTRA_HEIGHT = 0.00f;
    private static final float TRIDENT_HEAD_DOWN_PITCH_DEGREES = 10.0f;

    private static final Quaternionf SPEAR_LEFT_ROTATION = new Quaternionf(
            new AxisAngle4f((float) Math.toRadians(-45.0), 0f, 0f, 1f));
    private static final Quaternionf SPEAR_RIGHT_ROTATION = new Quaternionf(
            new AxisAngle4f((float) Math.toRadians(90.0), 0f, 0f, 1f));
    private static final Quaternionf TRIDENT_LEFT_ROTATION = new Quaternionf(
            new AxisAngle4f((float) Math.toRadians(90.0), 1f, 0f, 0f));
    private static final Quaternionf TRIDENT_RIGHT_ROTATION = new Quaternionf();

    private final RPG_Server plugin;
    private final SkillSystemManager skillSystem;
    private final GhostSpearSkill skill;
    private final PlayerRideDisplayManager rideDisplays;
    private final Map<UUID, EnumMap<GhostSpearSlot, Long>> cooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, String> lastAttackTokens = new ConcurrentHashMap<>();
    private final Set<ItemDisplay> flyingDisplays = ConcurrentHashMap.newKeySet();
    private final BukkitTask syncTask;

    public GhostSpearManager(SkillSystemManager skillSystem, GhostSpearSkill skill) {
        this.skillSystem = skillSystem;
        this.plugin = skillSystem.getPlugin();
        this.skill = skill;
        this.rideDisplays = plugin.getPlayerRideDisplayManager();

        Bukkit.getPluginManager().registerEvents(this, plugin);
        this.syncTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickCooldownsAndDisplays, 1L, 20L);
    }

    public void syncPlayer(Player player) {
        if (player == null)
            return;

        UUID playerId = player.getUniqueId();
        ItemStack held = player.getInventory().getItemInMainHand();
        if (!canDisplay(player, held)) {
            rideDisplays.removeGroup(playerId, DISPLAY_GROUP);
            return;
        }

        long now = System.currentTimeMillis();
        EnumMap<GhostSpearSlot, Long> playerCooldowns = cooldowns.get(playerId);

        for (GhostSpearSlot slot : GhostSpearSlot.values()) {
            long endAt = playerCooldowns == null ? 0L : playerCooldowns.getOrDefault(slot, 0L);
            if (endAt > now) {
                rideDisplays.remove(playerId, DISPLAY_GROUP, slot.name());
                continue;
            }
            if (playerCooldowns != null)
                playerCooldowns.remove(slot);
            ensureMountedDisplay(player, slot, held);
        }

        if (playerCooldowns != null && playerCooldowns.isEmpty())
            cooldowns.remove(playerId);
    }

    public void tryTrigger(Player attacker, LivingEntity damagedTarget, String sourceAttackId, String sourceSkillId) {
        if (attacker == null || !attacker.isOnline() || attacker.isDead())
            return;
        if (GhostSpearSkill.ID.equals(sourceSkillId))
            return;

        ItemStack held = attacker.getInventory().getItemInMainHand();
        if (!canDisplay(attacker, held))
            return;

        String attackToken = attackToken(sourceAttackId);
        if (attackToken.equals(lastAttackTokens.get(attacker.getUniqueId())))
            return;

        LivingEntity target = validTarget(attacker, damagedTarget)
                ? damagedTarget
                : findNearestTarget(attacker, null);
        if (target == null)
            return;

        GhostSpearSlot slot = firstReadyDisplayedSlot(attacker);
        if (slot == null)
            return;

        lastAttackTokens.put(attacker.getUniqueId(), attackToken);
        int level = skillLevel(attacker);
        startSlotCooldown(attacker.getUniqueId(), slot, level);

        Location start = mountedSlotLocation(attacker, slot, held.getType() == Material.TRIDENT);
        rideDisplays.remove(attacker.getUniqueId(), DISPLAY_GROUP, slot.name());

        SkillSystemManager.SkillDamageSnapshot snapshot = skillSystem.createSkillDamageSnapshot(attacker);
        launchGhostSpear(attacker, target, held.clone(), start, level, snapshot);

        if (plugin.getQuestManager() != null)
            plugin.getQuestManager().onNormalSkillUsed(attacker, skill.requiredPlayerLevel());
    }

    public void shutdown() {
        if (syncTask != null)
            syncTask.cancel();
        rideDisplays.removeAll();
        for (ItemDisplay display : new ArrayList<>(flyingDisplays)) {
            if (display != null && display.isValid())
                display.remove();
        }
        flyingDisplays.clear();
        cooldowns.clear();
        lastAttackTokens.clear();
    }

    private void tickCooldownsAndDisplays() {
        long now = System.currentTimeMillis();
        for (Map.Entry<UUID, EnumMap<GhostSpearSlot, Long>> entry : cooldowns.entrySet()) {
            entry.getValue().entrySet().removeIf(cooldown -> cooldown.getValue() <= now);
            if (entry.getValue().isEmpty())
                cooldowns.remove(entry.getKey(), entry.getValue());
        }

        for (Player player : Bukkit.getOnlinePlayers())
            syncPlayer(player);
    }

    private boolean canDisplay(Player player, ItemStack held) {
        if (player == null || !player.isOnline() || player.isDead())
            return false;
        if (player.getGameMode() == GameMode.SPECTATOR)
            return false;
        if (!isSpearLike(held))
            return false;

        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null || !state.isSecondJobCompleted())
            return false;
        if (state.getLevel() < GhostSpearSkill.REQUIRED_LEVEL)
            return false;
        if (state.getNormalSkillLevels().getOrDefault(GhostSpearSkill.REQUIRED_SKILL_ID,
                1) < GhostSpearSkill.REQUIRED_SKILL_LEVEL)
            return false;
        return state.isNormalSkillEnabled(GhostSpearSkill.ID);
    }

    private int skillLevel(Player player) {
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return 1;
        return Math.max(1, state.getNormalSkillLevels().getOrDefault(GhostSpearSkill.ID, 1));
    }

    private void ensureMountedDisplay(Player player, GhostSpearSlot slot, ItemStack held) {
        Entity current = rideDisplays.get(player.getUniqueId(), DISPLAY_GROUP, slot.name());
        ItemDisplay display;
        if (current instanceof ItemDisplay itemDisplay) {
            display = itemDisplay;
            display.setItemStack(held.clone());
            rideDisplays.ensurePassenger(player, display);
        } else {
            display = rideDisplays.spawn(player, DISPLAY_GROUP, slot.name(), ItemDisplay.class, item -> {
                item.setItemStack(held.clone());
                item.setInvulnerable(true);
                item.setSilent(true);
                item.setGravity(false);
                item.setGlowing(true);
                item.setInterpolationDelay(0);
                item.setInterpolationDuration(1);
            });
        }
        applyMountedPose(display, player, slot, held.getType() == Material.TRIDENT);
    }

    private void applyMountedPose(ItemDisplay display, Player player, GhostSpearSlot slot, boolean trident) {
        if (display == null || !display.isValid())
            return;

        Quaternionf leftRotation = trident
                ? new Quaternionf(TRIDENT_LEFT_ROTATION)
                : new Quaternionf(SPEAR_LEFT_ROTATION);
        Quaternionf rightRotation = trident
                ? new Quaternionf(TRIDENT_RIGHT_ROTATION)
                : new Quaternionf(SPEAR_RIGHT_ROTATION);

        float baseRightOffset = trident ? TRIDENT_HEAD_RIGHT_OFFSET : SPEAR_HEAD_RIGHT_OFFSET;
        float baseHeight = trident ? TRIDENT_HEAD_HEIGHT : SPEAR_HEAD_HEIGHT;
        float baseForwardOffset = trident ? TRIDENT_HEAD_FORWARD_OFFSET : SPEAR_HEAD_FORWARD_OFFSET;
        float sideSpacing = trident ? TRIDENT_SLOT_SIDE_SPACING : SPEAR_SLOT_SIDE_SPACING;
        float centerExtraHeight = trident ? TRIDENT_CENTER_EXTRA_HEIGHT : SPEAR_CENTER_EXTRA_HEIGHT;
        float pitch = trident ? TRIDENT_HEAD_DOWN_PITCH_DEGREES : SPEAR_HEAD_DOWN_PITCH_DEGREES;

        float rightOffset = baseRightOffset + slot.sideMultiplier * sideSpacing;
        float height = baseHeight + (slot.center ? centerExtraHeight : 0.0f);

        display.setRotation(player.getYaw(), pitch);
        display.setTransformation(new Transformation(
                new Vector3f(rightOffset, height, baseForwardOffset),
                leftRotation,
                new Vector3f(DISPLAY_SCALE, DISPLAY_SCALE, DISPLAY_SCALE),
                rightRotation));
    }

    private GhostSpearSlot firstReadyDisplayedSlot(Player player) {
        UUID playerId = player.getUniqueId();
        long now = System.currentTimeMillis();
        EnumMap<GhostSpearSlot, Long> playerCooldowns = cooldowns.get(playerId);

        for (GhostSpearSlot slot : GhostSpearSlot.values()) {
            long endAt = playerCooldowns == null ? 0L : playerCooldowns.getOrDefault(slot, 0L);
            if (endAt > now)
                continue;
            if (rideDisplays.has(playerId, DISPLAY_GROUP, slot.name()))
                return slot;
        }
        return null;
    }

    private void startSlotCooldown(UUID playerId, GhostSpearSlot slot, int level) {
        PlayerState state = plugin.getPlayerStateManager().getState(playerId);
        double reductionSeconds = state == null ? 0.0
                : Math.max(0.0, Math.min(10.0, state.getSkillCooldownReductionSeconds()));
        long cooldownMillis = Math.round(Math.max(1.0, skill.cooldownSeconds(level) - reductionSeconds) * 1000.0);
        cooldowns.computeIfAbsent(playerId, ignored -> new EnumMap<>(GhostSpearSlot.class))
                .put(slot, System.currentTimeMillis() + cooldownMillis);
    }

    private void launchGhostSpear(Player attacker, LivingEntity initialTarget, ItemStack spearItem, Location start,
            int level, SkillSystemManager.SkillDamageSnapshot snapshot) {
        World world = start.getWorld();
        if (world == null)
            return;

        boolean trident = spearItem.getType() == Material.TRIDENT;
        ItemDisplay projectile = world.spawn(start, ItemDisplay.class, item -> {
            item.setItemStack(spearItem);
            item.setPersistent(false);
            item.setInvulnerable(true);
            item.setSilent(true);
            item.setGravity(false);
            item.setGlowing(true);
            item.setInterpolationDelay(0);
            item.setInterpolationDuration(1);
        });
        flyingDisplays.add(projectile);

        world.playSound(start, Sound.ITEM_TRIDENT_THROW, SoundCategory.PLAYERS, 0.75f, 1.55f);
        String castKey = skillSystem.nextCastKey(attacker) + ".ghost_spear";

        new BukkitRunnable() {
            int ticks;
            LivingEntity target = initialTarget;

            @Override
            public void run() {
                if (!attacker.isOnline() || !projectile.isValid() || projectile.isDead()) {
                    finishProjectile(projectile);
                    cancel();
                    return;
                }

                if (!validTarget(attacker, target))
                    target = findNearestTarget(attacker, null);
                if (target == null || target.getWorld() != projectile.getWorld()) {
                    finishProjectile(projectile);
                    cancel();
                    return;
                }

                Location targetLocation = target.getLocation().add(0.0, target.getHeight() * 0.55, 0.0);
                Vector delta = targetLocation.toVector().subtract(projectile.getLocation().toVector());
                double distance = delta.length();
                if (distance <= PROJECTILE_SPEED + 0.65) {
                    projectile.teleport(targetLocation);
                    skillSystem.applySkillDamage(attacker, target, skill.damagePercent(level), castKey,
                            GhostSpearSkill.ID, snapshot);
                    target.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, targetLocation, 14,
                            0.20, 0.20, 0.20, 0.025);
                    target.getWorld().spawnParticle(Particle.ENCHANTED_HIT, targetLocation, 10,
                            0.20, 0.20, 0.20, 0.06);
                    target.getWorld().playSound(targetLocation, Sound.ITEM_TRIDENT_HIT, SoundCategory.PLAYERS,
                            0.8f, 1.45f);
                    finishProjectile(projectile);
                    cancel();
                    return;
                }

                Vector direction = delta.normalize();
                Location next = projectile.getLocation().add(direction.clone().multiply(PROJECTILE_SPEED));
                applyFlightPose(projectile, next, direction, trident);
                world.spawnParticle(Particle.SOUL_FIRE_FLAME, next, 2, 0.04, 0.04, 0.04, 0.005);

                if (++ticks >= PROJECTILE_MAX_TICKS) {
                    finishProjectile(projectile);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    public static void applyFlightPose(ItemDisplay display, Location location, Vector direction, boolean trident) {
        applyFlightPoseInternal(display, location, direction, trident, 1.0f, false);
    }

    public static void applyFlightPose(ItemDisplay display, Location location, Vector direction, boolean trident,
            float scaleMultiplier) {
        applyFlightPoseInternal(display, location, direction, trident, scaleMultiplier, false);
    }

    public static void applyPrisonFlightPose(ItemDisplay display, Location location, Vector direction,
            boolean trident, float scaleMultiplier) {
        applyFlightPoseInternal(display, location, direction, trident, scaleMultiplier, true);
    }

    private static void applyFlightPoseInternal(ItemDisplay display, Location location, Vector direction,
            boolean trident, float scaleMultiplier, boolean normalizeSpearPitch) {
        if (display == null || !display.isValid() || location == null || direction == null
                || direction.lengthSquared() < 0.0001)
            return;
        Vector normalized = direction.clone().normalize();
        Location next = location.clone();
        float yaw = yawFromDirection(normalized);
        float pitch = pitchFromDirection(normalized);
        if (!trident) {
            pitch += 90f;
            if (normalizeSpearPitch && pitch > 90f) {
                pitch = 180f - pitch;
                yaw += 180f;
            } else if (normalizeSpearPitch && pitch < -90f) {
                pitch = -180f - pitch;
                yaw += 180f;
            }
        }
        next.setYaw(yaw);
        next.setPitch(pitch);
        display.teleport(next);
        Vector3f translation = trident && normalizeSpearPitch
                ? new Vector3f(-0.80f, 0.5f, 0.80f)
                : new Vector3f();
        display.setTransformation(new Transformation(
                translation,
                trident ? new Quaternionf(TRIDENT_LEFT_ROTATION) : new Quaternionf(SPEAR_LEFT_ROTATION),
                new Vector3f(DISPLAY_SCALE, DISPLAY_SCALE, DISPLAY_SCALE).mul(scaleMultiplier),
                trident ? new Quaternionf(TRIDENT_RIGHT_ROTATION) : new Quaternionf(SPEAR_RIGHT_ROTATION)));
    }

    private void finishProjectile(ItemDisplay projectile) {
        flyingDisplays.remove(projectile);
        if (projectile != null && projectile.isValid())
            projectile.remove();
    }

    private boolean validTarget(Player attacker, LivingEntity target) {
        return target != null
                && target.isValid()
                && !target.isDead()
                && target.getHealth() > 0.0
                && target.getWorld() == attacker.getWorld()
                && skillSystem.isValidSkillTarget(attacker, target);
    }

    private LivingEntity findNearestTarget(Player attacker, UUID excluded) {
        LivingEntity nearest = null;
        double nearestDistance = Double.MAX_VALUE;
        Location origin = attacker.getLocation();

        for (LivingEntity candidate : attacker.getWorld().getNearbyLivingEntities(origin, RETARGET_RANGE)) {
            if (excluded != null && excluded.equals(candidate.getUniqueId()))
                continue;
            if (!validTarget(attacker, candidate))
                continue;
            double distance = candidate.getLocation().distanceSquared(origin);
            if (distance < nearestDistance) {
                nearest = candidate;
                nearestDistance = distance;
            }
        }
        return nearest;
    }

    private Location mountedSlotLocation(Player player, GhostSpearSlot slot, boolean trident) {
        Vector forward = player.getLocation().getDirection().clone().setY(0.0);
        if (forward.lengthSquared() < 0.0001)
            forward = new Vector(0.0, 0.0, 1.0);
        forward.normalize();
        Vector right = new Vector(-forward.getZ(), 0.0, forward.getX()).normalize();

        double baseRightOffset = trident ? TRIDENT_HEAD_RIGHT_OFFSET : SPEAR_HEAD_RIGHT_OFFSET;
        double baseHeight = trident ? TRIDENT_HEAD_HEIGHT : SPEAR_HEAD_HEIGHT;
        double baseForwardOffset = trident ? TRIDENT_HEAD_FORWARD_OFFSET : SPEAR_HEAD_FORWARD_OFFSET;
        double sideSpacing = trident ? TRIDENT_SLOT_SIDE_SPACING : SPEAR_SLOT_SIDE_SPACING;
        double centerExtraHeight = trident ? TRIDENT_CENTER_EXTRA_HEIGHT : SPEAR_CENTER_EXTRA_HEIGHT;

        double rightOffset = baseRightOffset + slot.sideMultiplier * sideSpacing;
        double height = PLAYER_PASSENGER_BASE_HEIGHT + baseHeight + (slot.center ? centerExtraHeight : 0.0);

        return player.getLocation().add(0.0, height, 0.0)
                .add(right.multiply(rightOffset))
                .add(forward.multiply(baseForwardOffset));
    }

    private String attackToken(String sourceAttackId) {
        if (sourceAttackId == null || sourceAttackId.isBlank())
            return "tick:" + Bukkit.getCurrentTick();
        int suffix = sourceAttackId.indexOf('.');
        return suffix > 0 ? sourceAttackId.substring(0, suffix) : sourceAttackId;
    }

    private boolean isSpearLike(ItemStack item) {
        return WeaponType.fromItem(item) == WeaponType.SPEAR;
    }

    private static float yawFromDirection(Vector direction) {
        return (float) Math.toDegrees(Math.atan2(-direction.getX(), direction.getZ()));
    }

    private static float pitchFromDirection(Vector direction) {
        double horizontal = Math.sqrt(direction.getX() * direction.getX() + direction.getZ() * direction.getZ());
        return (float) Math.toDegrees(Math.atan2(-direction.getY(), horizontal));
    }

    private void syncNextTick(Player player) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline())
                syncPlayer(player);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBasicDamage(EntityDamageByEntityEvent event) {
        if (plugin.getSulfurTrainingCubeManager() != null
                && plugin.getSulfurTrainingCubeManager().isApplyingConvertedDamage(event.getEntity())) {
            return;
        }
        if (!(event.getDamager() instanceof Player attacker))
            return;
        if (!(event.getEntity() instanceof LivingEntity target))
            return;
        if (event.getDamage() <= 0.0)
            return;
        tryTrigger(attacker, target, null, null);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeldItemChange(PlayerItemHeldEvent event) {
        syncNextTick(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSwapHands(PlayerSwapHandItemsEvent event) {
        syncNextTick(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player)
            syncNextTick(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInventoryDrag(InventoryDragEvent event) {
        if (event.getWhoClicked() instanceof Player player)
            syncNextTick(player);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDropItem(PlayerDropItemEvent event) {
        syncNextTick(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerMove(PlayerMoveEvent event) {
        if (event.getTo() == null || event.getFrom().getYaw() == event.getTo().getYaw())
            return;
        UUID playerId = event.getPlayer().getUniqueId();
        ItemStack held = event.getPlayer().getInventory().getItemInMainHand();
        boolean trident = held.getType() == Material.TRIDENT;
        for (GhostSpearSlot slot : GhostSpearSlot.values()) {
            Entity display = rideDisplays.get(playerId, DISPLAY_GROUP, slot.name());
            if (display instanceof ItemDisplay itemDisplay)
                applyMountedPose(itemDisplay, event.getPlayer(), slot, trident);
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        rideDisplays.removeGroup(event.getPlayer().getUniqueId(), DISPLAY_GROUP);
        lastAttackTokens.remove(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        rideDisplays.removeGroup(event.getPlayer().getUniqueId(), DISPLAY_GROUP);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> syncPlayer(event.getPlayer()), 2L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onChangedWorld(PlayerChangedWorldEvent event) {
        rideDisplays.removeGroup(event.getPlayer().getUniqueId(), DISPLAY_GROUP);
        Bukkit.getScheduler().runTaskLater(plugin, () -> syncPlayer(event.getPlayer()), 2L);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        rideDisplays.removeGroup(event.getPlayer().getUniqueId(), DISPLAY_GROUP);
        Bukkit.getScheduler().runTaskLater(plugin, () -> syncPlayer(event.getPlayer()), 2L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDisplayDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof ItemDisplay display) || !rideDisplays.isManaged(display))
            return;
        if (event.getDismounted() instanceof Player player)
            syncNextTick(player);
    }

    public enum GhostSpearSlot {
        LEFT(-1.0f, false),
        RIGHT(1.0f, false),
        CENTER(0.0f, true);

        private final float sideMultiplier;
        private final boolean center;

        GhostSpearSlot(float sideMultiplier, boolean center) {
            this.sideMultiplier = sideMultiplier;
            this.center = center;
        }
    }
}
