package org.y0x79min.rPG_Server.mobs;

import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.SulfurCube;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerBucketEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerShearEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.database.SulfurTrainingCubeRepository;
import org.y0x79min.rPG_Server.database.SulfurTrainingCubeRepository.SpawnRecord;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class SulfurTrainingCubeManager implements Listener, CommandExecutor, TabCompleter {

    public static final String TRAINING_CUBE_TAG = "sulfur_training_cube";

    private static final String MAIN_WORLD_NAME = "world";
    private static final long DAMAGE_COOLDOWN_TICKS = 20L;
    private static final long RETURN_AFTER_DAMAGE_TICKS = 60L;
    private static final double VOID_RETURN_Y = -10.0;

    private final RPG_Server plugin;
    private final SulfurTrainingCubeRepository repository;
    private final NamespacedKey cubeIdKey;
    private final Map<String, SpawnRecord> records = new LinkedHashMap<>();
    private final Map<String, SulfurCube> activeById = new HashMap<>();
    private final Map<UUID, String> idByEntity = new HashMap<>();
    private final Map<UUID, Long> lastAcceptedDamageTick = new HashMap<>();
    private final Map<UUID, ReturnState> returnStates = new HashMap<>();
    private final Set<UUID> applyingConvertedDamage = new HashSet<>();
    private final Set<String> pendingRespawns = new HashSet<>();
    private final Set<ChunkKey> chunkTickets = new HashSet<>();

    private BukkitTask startupTask;
    private BukkitTask monitorTask;
    private boolean shuttingDown;

    public SulfurTrainingCubeManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.repository = plugin.getDatabaseManager().sulfurTrainingCubes();
        this.cubeIdKey = new NamespacedKey(plugin, "sulfur_training_cube_id");
    }

    public void enable() {
        records.clear();
        for (SpawnRecord record : repository.loadAll()) {
            records.put(record.id(), record);
        }

        startupTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            startupTask = null;
            removeAllTaggedEntities();
            for (SpawnRecord record : records.values()) {
                addChunkTicket(record);
                spawn(record);
            }
            monitorTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
        }, 20L);
    }

    public void shutdown() {
        shuttingDown = true;
        if (startupTask != null) {
            startupTask.cancel();
            startupTask = null;
        }
        if (monitorTask != null) {
            monitorTask.cancel();
            monitorTask = null;
        }

        removeAllTaggedEntities();
        removeAllChunkTickets();
        activeById.clear();
        idByEntity.clear();
        lastAcceptedDamageTick.clear();
        returnStates.clear();
        applyingConvertedDamage.clear();
        pendingRespawns.clear();
    }

    public static boolean isSulfurTrainingCube(Entity entity) {
        return entity != null && entity.getScoreboardTags().contains(TRAINING_CUBE_TAG);
    }

    public boolean isApplyingConvertedDamage(Entity entity) {
        return entity != null && applyingConvertedDamage.contains(entity.getUniqueId());
    }

    public void prepareForIncomingDamage(LivingEntity target) {
        if (target instanceof SulfurCube cube && isSulfurTrainingCube(cube)) {
            cube.setAI(true);
        }
    }

    public CustomDamageResult handleCustomDamage(
            LivingEntity target,
            Player attacker,
            double customDamage,
            EntityDamageByEntityEvent sourceEvent) {
        if (!(target instanceof SulfurCube cube) || !isSulfurTrainingCube(cube)) {
            return CustomDamageResult.notHandled();
        }

        if (customDamage <= 0.0 || !cube.isValid() || cube.isDead()) {
            suppressSourceEvent(sourceEvent);
            return CustomDamageResult.ignored();
        }

        long now = Bukkit.getCurrentTick();
        long last = lastAcceptedDamageTick.getOrDefault(cube.getUniqueId(), Long.MIN_VALUE / 2);
        if (now - last < DAMAGE_COOLDOWN_TICKS) {
            suppressSourceEvent(sourceEvent);
            return CustomDamageResult.ignored();
        }

        lastAcceptedDamageTick.put(cube.getUniqueId(), now);
        double vanillaDamage = convertedVanillaDamage(customDamage);
        returnStates.put(cube.getUniqueId(), new ReturnState(now + RETURN_AFTER_DAMAGE_TICKS));
        cube.setAI(true);
        cube.setNoDamageTicks(0);

        suppressSourceEvent(sourceEvent);
        applyConvertedVanillaDamage(cube, attacker, vanillaDamage);
        if (plugin.getMonsterDamageListener() != null) {
            plugin.getMonsterDamageListener().spawnFloatingDamage(cube, vanillaDamage, false);
        }

        return CustomDamageResult.accepted(vanillaDamage);
    }

    private void applyConvertedVanillaDamage(SulfurCube cube, Player attacker, double vanillaDamage) {
        UUID entityId = cube.getUniqueId();
        applyingConvertedDamage.add(entityId);
        try {
            cube.damage(vanillaDamage, attacker);
        } finally {
            applyingConvertedDamage.remove(entityId);
        }
    }

    private void suppressSourceEvent(EntityDamageByEntityEvent sourceEvent) {
        if (sourceEvent == null)
            return;
        sourceEvent.setDamage(0.0);
        sourceEvent.setCancelled(true);
    }

    private double convertedVanillaDamage(double customDamage) {
        int bonus;
        if (customDamage >= 100_000_000.0) {
            bonus = 7;
        } else if (customDamage >= 10_000_000.0) {
            bonus = 6;
        } else if (customDamage >= 1_000_000.0) {
            bonus = 5;
        } else if (customDamage >= 100_000.0) {
            bonus = 4;
        } else if (customDamage >= 10_000.0) {
            bonus = 3;
        } else if (customDamage >= 1_000.0) {
            bonus = 2;
        } else if (customDamage >= 100.0) {
            bonus = 1;
        } else {
            bonus = 0;
        }

        double randomMultiplier = ThreadLocalRandom.current().nextDouble(0.7, 1.3);
        return (8.0 + bonus) * randomMultiplier;
    }

    private void tick() {
        long now = Bukkit.getCurrentTick();

        for (Map.Entry<String, SpawnRecord> entry : new ArrayList<>(records.entrySet())) {
            String id = entry.getKey();
            SulfurCube cube = activeById.get(id);
            if (cube == null || !cube.isValid() || cube.isDead()) {
                scheduleRespawn(id, 1L);
                continue;
            }

            maintainCubeState(cube);
            if (cube.getLocation().getY() <= VOID_RETURN_Y) {
                returnToSpawn(id, cube);
                continue;
            }

            ReturnState state = returnStates.get(cube.getUniqueId());
            if (state == null)
                continue;
            if (now >= state.returnAtTick) {
                returnToSpawn(id, cube);
            }
        }

        lastAcceptedDamageTick.entrySet().removeIf(entry -> now - entry.getValue() > DAMAGE_COOLDOWN_TICKS * 10L);
    }

    private void maintainCubeState(SulfurCube cube) {
        cube.setAI(returnStates.containsKey(cube.getUniqueId()));
        cube.setWander(false);
        cube.setAgeLock(true);
        cube.setRemoveWhenFarAway(false);
        cube.setPersistent(false);
        if (cube.getEquipment().getItem(EquipmentSlot.BODY).getType() != Material.OAK_LOG) {
            equipLog(cube);
        }
    }

    private void returnToSpawn(String id, SulfurCube cube) {
        SpawnRecord record = records.get(id);
        if (record == null)
            return;
        World world = Bukkit.getWorld(record.worldName());
        if (world == null)
            return;

        cube.setVelocity(new Vector());
        cube.setFallDistance(0.0f);
        cube.setFireTicks(0);
        cube.teleport(location(record));
        returnStates.remove(cube.getUniqueId());
        cube.setAI(false);
    }

    private void scheduleRespawn(String id, long delayTicks) {
        if (shuttingDown || !records.containsKey(id) || !pendingRespawns.add(id))
            return;

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            pendingRespawns.remove(id);
            if (shuttingDown)
                return;
            SpawnRecord record = records.get(id);
            if (record == null)
                return;

            SulfurCube current = activeById.get(id);
            if (current != null && current.isValid() && !current.isDead())
                return;
            spawn(record);
        }, delayTicks);
    }

    private SulfurCube spawn(SpawnRecord record) {
        World world = Bukkit.getWorld(record.worldName());
        if (world == null) {
            plugin.getLogger().warning("유황큐브 월드를 찾을 수 없어 소환하지 못함: " + record.id()
                    + " (" + record.worldName() + ")");
            return null;
        }

        Location spawnLocation = location(record);
        world.getChunkAt(spawnLocation).load();
        SulfurCube cube = (SulfurCube) world.spawnEntity(
                spawnLocation,
                EntityType.SULFUR_CUBE,
                CreatureSpawnEvent.SpawnReason.CUSTOM);

        cube.addScoreboardTag(TRAINING_CUBE_TAG);
        cube.getPersistentDataContainer().set(cubeIdKey, PersistentDataType.STRING, record.id());
        cube.setAdult();
        maintainCubeState(cube);
        equipLog(cube);

        plugin.getMobSpawner().setupMonster(cube, 1, false);
        maintainCubeState(cube);
        cube.teleport(spawnLocation);

        activeById.put(record.id(), cube);
        idByEntity.put(cube.getUniqueId(), record.id());
        return cube;
    }

    private void equipLog(SulfurCube cube) {
        cube.getEquipment().setItem(EquipmentSlot.BODY, new ItemStack(Material.OAK_LOG), true);
        cube.getEquipment().setDropChance(EquipmentSlot.BODY, 0.0f);
    }

    private Location location(SpawnRecord record) {
        World world = Bukkit.getWorld(record.worldName());
        return new Location(
                world,
                record.x(),
                record.y(),
                record.z(),
                record.yaw(),
                record.pitch());
    }

    private void removeAllTaggedEntities() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : new ArrayList<>(world.getEntities())) {
                if (isSulfurTrainingCube(entity)) {
                    removeRuntimeEntity(entity);
                }
            }
        }
    }

    private void removeRuntimeEntity(Entity entity) {
        UUID entityId = entity.getUniqueId();
        String id = idByEntity.remove(entityId);
        if (id == null) {
            id = entity.getPersistentDataContainer().get(cubeIdKey, PersistentDataType.STRING);
        }
        if (id != null) {
            activeById.remove(id, entity);
        }
        lastAcceptedDamageTick.remove(entityId);
        returnStates.remove(entityId);
        applyingConvertedDamage.remove(entityId);
        if (entity instanceof LivingEntity living) {
            plugin.getMonsterManager().removeInstance(living);
        }
        entity.remove();
    }

    private void addChunkTicket(SpawnRecord record) {
        World world = Bukkit.getWorld(record.worldName());
        if (world == null)
            return;
        ChunkKey key = ChunkKey.of(record);
        if (chunkTickets.add(key)) {
            world.addPluginChunkTicket(key.x(), key.z(), plugin);
        }
    }

    private void removeChunkTicket(SpawnRecord record) {
        ChunkKey key = ChunkKey.of(record);
        boolean shared = records.values().stream()
                .filter(other -> other != record)
                .anyMatch(other -> ChunkKey.of(other).equals(key));
        if (shared || !chunkTickets.remove(key))
            return;
        World world = Bukkit.getWorld(record.worldName());
        if (world != null) {
            world.removePluginChunkTicket(key.x(), key.z(), plugin);
        }
    }

    private void removeAllChunkTickets() {
        for (ChunkKey key : new ArrayList<>(chunkTickets)) {
            World world = Bukkit.getWorld(key.worldName());
            if (world != null) {
                world.removePluginChunkTicket(key.x(), key.z(), plugin);
            }
        }
        chunkTickets.clear();
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (isSulfurTrainingCube(event.getRightClicked())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBucket(PlayerBucketEntityEvent event) {
        if (isSulfurTrainingCube(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onShear(PlayerShearEntityEvent event) {
        if (isSulfurTrainingCube(event.getEntity())) {
            event.setCancelled(true);
            event.getDrops().clear();
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        if (!isSulfurTrainingCube(event.getEntity()))
            return;

        event.getDrops().clear();
        event.setDroppedExp(0);
        event.setShouldPlayDeathSound(false);

        UUID entityId = event.getEntity().getUniqueId();
        String id = idByEntity.remove(entityId);
        if (id == null) {
            id = event.getEntity().getPersistentDataContainer().get(cubeIdKey, PersistentDataType.STRING);
        }
        if (id == null)
            return;

        activeById.remove(id, event.getEntity());
        lastAcceptedDamageTick.remove(entityId);
        returnStates.remove(entityId);
        plugin.getMonsterManager().removeInstance(event.getEntity());
        scheduleRespawn(id, 1L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onEntityAdded(EntityAddToWorldEvent event) {
        Entity entity = event.getEntity();
        if (!isSulfurTrainingCube(entity))
            return;

        String id = entity.getPersistentDataContainer().get(cubeIdKey, PersistentDataType.STRING);
        Entity active = id == null ? null : activeById.get(id);
        if (shuttingDown || id == null || !records.containsKey(id)
                || active == null || !active.getUniqueId().equals(entity.getUniqueId())) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (entity.isValid()) {
                    removeRuntimeEntity(entity);
                }
            });
        }
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c플레이어만 사용할 수 있습니다.");
            return true;
        }
        if (!player.isOp() && !player.hasPermission("rpg.admin.sulfurcube")) {
            player.sendMessage("§c권한이 없습니다.");
            return true;
        }
        if (args.length != 2) {
            sendUsage(player);
            return true;
        }

        String id = args[1].trim();
        if (id.isBlank() || id.length() > 64) {
            player.sendMessage("§c아이디는 1~64자로 입력해주세요.");
            return true;
        }

        if ("소환".equalsIgnoreCase(args[0])) {
            create(player, id);
            return true;
        }
        if ("제거".equalsIgnoreCase(args[0])) {
            remove(player, id);
            return true;
        }

        sendUsage(player);
        return true;
    }

    private void create(Player player, String id) {
        if (!MAIN_WORLD_NAME.equals(player.getWorld().getName())) {
            player.sendMessage("§c유황큐브는 메인월드에서만 생성할 수 있습니다.");
            return;
        }
        if (records.containsKey(id)) {
            player.sendMessage("§c이미 존재하는 유황큐브 아이디입니다: §f" + id);
            return;
        }

        Location loc = player.getLocation();
        SpawnRecord record = new SpawnRecord(
                id,
                loc.getWorld().getName(),
                loc.getX(),
                loc.getY(),
                loc.getZ(),
                loc.getYaw(),
                loc.getPitch());
        if (!repository.insert(record)) {
            player.sendMessage("§c이미 DB에 존재하는 유황큐브 아이디입니다: §f" + id);
            return;
        }

        records.put(id, record);
        addChunkTicket(record);
        spawn(record);
        player.sendMessage("§a유황큐브를 생성했습니다. §fID: §e" + id);
    }

    private void remove(Player player, String id) {
        SpawnRecord record = records.get(id);
        if (record == null) {
            player.sendMessage("§c해당 유황큐브를 찾을 수 없습니다: §f" + id);
            return;
        }
        if (!repository.delete(id)) {
            player.sendMessage("§cDB에서 유황큐브를 제거하지 못했습니다: §f" + id);
            return;
        }

        records.remove(id);
        pendingRespawns.remove(id);
        SulfurCube cube = activeById.remove(id);
        if (cube != null) {
            removeRuntimeEntity(cube);
        }
        removeChunkTicket(record);
        player.sendMessage("§a유황큐브를 제거했습니다. §fID: §e" + id);
    }

    private void sendUsage(Player player) {
        player.sendMessage("§e/유황큐브 소환 <아이디>");
        player.sendMessage("§e/유황큐브 제거 <아이디>");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player)
                || (!player.isOp() && !player.hasPermission("rpg.admin.sulfurcube"))) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            return List.of("소환", "제거");
        }
        if (args.length == 2 && "제거".equalsIgnoreCase(args[0])) {
            return records.keySet().stream()
                    .filter(id -> id.startsWith(args[1]))
                    .toList();
        }
        return Collections.emptyList();
    }

    public record CustomDamageResult(boolean handled, boolean accepted, double vanillaDamage) {
        private static CustomDamageResult notHandled() {
            return new CustomDamageResult(false, false, 0.0);
        }

        private static CustomDamageResult ignored() {
            return new CustomDamageResult(true, false, 0.0);
        }

        private static CustomDamageResult accepted(double vanillaDamage) {
            return new CustomDamageResult(true, true, vanillaDamage);
        }
    }

    private static final class ReturnState {
        private final long returnAtTick;

        private ReturnState(long returnAtTick) {
            this.returnAtTick = returnAtTick;
        }
    }

    private record ChunkKey(String worldName, int x, int z) {
        private static ChunkKey of(SpawnRecord record) {
            return new ChunkKey(
                    record.worldName(),
                    ((int) Math.floor(record.x())) >> 4,
                    ((int) Math.floor(record.z())) >> 4);
        }
    }
}
