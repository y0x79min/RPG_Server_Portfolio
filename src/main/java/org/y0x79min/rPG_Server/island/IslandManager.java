// IslandManager.java
package org.y0x79min.rPG_Server.island;

import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.y0x79min.rPG_Server.AdminAccess;
import org.y0x79min.rPG_Server.RPG_Server;

import java.io.File;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class IslandManager {

    public static final String ISLAND_WORLD_NAME = "island";

    private static final int ISLANDS_PER_COLUMN = 10;

    // 플레이어 1명당 15x15 청크 = 240x240 블록
    private static final int CELL_CHUNKS = 15;
    private static final int CELL_BLOCKS = CELL_CHUNKS * 16; // 240
    private static final int CELL_HALF = CELL_BLOCKS / 2; // 120

    // 바닥 높이
    private static final int BASE_Y = 100;

    // 초기 섬 크기 / 최대 크기
    private static final int BASE_SIDE = 10;
    private static final int MAX_SIDE = 128;

    // 높이 스테이지
    private static final int BASE_BUILD_HEIGHT = 10;
    private static final int MAX_BUILD_Y = 130;

    // 배치(섬 중심 기준)
    private static final int TREE_OX = 0;
    private static final int TREE_OZ = 0;
    private static final int CHEST_OX = 1;
    private static final int CHEST_OZ = 0;

    public static final int PERM_PLACE = 1;
    public static final int PERM_BREAK = 2;
    public static final int PERM_ALL_CHEST = 4;

    private final Plugin plugin;
    private final IslandStore store;

    private final IslandDialogUI dialogs;
    private final FarmShopDialogUI shop;

    public final IslandAccessListener islandAccessListener;
    private final Set<UUID> creating = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Set<IslandChunkTicket>> onlineIslandChunkTickets = new ConcurrentHashMap<>();
    private final BukkitTask storeAutoSaveTask;

    public IslandManager(Plugin plugin) {
        this(plugin, null, null);
    }

    private final IslandWorkerManager workers;

    public IslandManager(Plugin plugin, IslandStore islandStore, Object ignored) {
        this.plugin = plugin;
        this.store = islandStore;
        this.shop = new FarmShopDialogUI(this);
        this.dialogs = new IslandDialogUI(this);
        this.workers = new IslandWorkerManager(this);

        ensureIslandWorldLoaded();
        islandAccessListener = new IslandAccessListener(this);
        Bukkit.getPluginManager().registerEvents(islandAccessListener, plugin);
        Bukkit.getPluginManager().registerEvents(new IslandPermissionListener(this), plugin);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            preloadOnlinePlayersAfterReload();
        }, 40L);

        storeAutoSaveTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (store != null) {
                store.save();
            }
        }, 20L * 60L * 10L, 20L * 60L * 10L);
    }

    public Plugin getPlugin() {
        return plugin;
    }

    public IslandStore getStore() {
        return store;
    }

    public IslandDialogUI getDialogs() {
        return dialogs;
    }

    public FarmShopDialogUI getShop() {
        return shop;
    }

    // ✅ 요청 반영용
    public int getBaseY() {
        return BASE_Y;
    }

    public int getMinBuildY() {
        return BASE_Y + 1;
    } // 배드락 아래 설치 금지(최소 설치 Y)

    // ===== world =====

    public boolean isIslandWorld(World w) {
        return w != null && ISLAND_WORLD_NAME.equalsIgnoreCase(w.getName());
    }

    public World getIslandWorld() {
        return Bukkit.getWorld(ISLAND_WORLD_NAME);
    }

    public void ensureIslandWorldLoaded() {
        World w = Bukkit.getWorld(ISLAND_WORLD_NAME);
        if (w != null) {
            keepIslandWeatherClear(w);
            return;
        }

        File folder = new File(Bukkit.getWorldContainer(), ISLAND_WORLD_NAME);
        WorldCreator wc = new WorldCreator(ISLAND_WORLD_NAME)
                .environment(World.Environment.NORMAL)
                .generateStructures(false)
                .generator(new VoidChunkGenerator());

        if (!folder.exists())
            wc.seed(new Random().nextLong());

        w = Bukkit.createWorld(wc);
        if (w != null) {
            w.setSpawnLocation(0, BASE_Y + 6, 0);
            keepIslandWeatherClear(w);
        }
    }

    private void keepIslandWeatherClear(World world) {
        if (world == null)
            return;
        world.setStorm(false);
        world.setThundering(false);
        world.setWeatherDuration(Integer.MAX_VALUE);
        world.setThunderDuration(0);
    }

    // ===== index -> center =====

    private static int calcCol(int index) {
        return index / ISLANDS_PER_COLUMN;
    }

    private static int calcRow(int index) {
        return index % ISLANDS_PER_COLUMN;
    }

    public int getIslandIndex(UUID owner) {
        if (store == null)
            return -1;
        return store.getIndex(owner);
    }

    public int getCenterX(UUID owner) {
        int idx = getIslandIndex(owner);
        if (idx < 0)
            return 0;
        return calcCol(idx) * CELL_BLOCKS;
    }

    public int getCenterZ(UUID owner) {
        int idx = getIslandIndex(owner);
        if (idx < 0)
            return 0;
        return calcRow(idx) * CELL_BLOCKS;
    }

    public UUID getIslandOwnerAt(Location loc) {
        Long cellKey = getIslandCellKeyAt(loc);
        return cellKey == null ? null : getIslandOwnerAtCellKey(cellKey);
    }

    public Long getIslandCellKeyAt(Location loc) {
        if (loc == null)
            return null;
        World w = loc.getWorld();
        if (!isIslandWorld(w))
            return null;

        int col = Math.floorDiv(loc.getBlockX() + CELL_HALF, CELL_BLOCKS);
        int row = Math.floorDiv(loc.getBlockZ() + CELL_HALF, CELL_BLOCKS);

        if (col < 0 || row < 0)
            return null;

        return packIslandCellKey(col, row);
    }

    public UUID getIslandOwnerAtCellKey(long cellKey) {
        if (store == null)
            return null;

        int col = unpackIslandCellCol(cellKey);
        int row = unpackIslandCellRow(cellKey);
        if (col < 0 || row < 0)
            return null;

        int idx = col * ISLANDS_PER_COLUMN + row;
        return store.getOwnerByIndex(idx);
    }

    private static long packIslandCellKey(int col, int row) {
        return ((long) col << 32) ^ (row & 0xffffffffL);
    }

    private static int unpackIslandCellCol(long cellKey) {
        return (int) (cellKey >> 32);
    }

    private static int unpackIslandCellRow(long cellKey) {
        return (int) cellKey;
    }

    // ===== stages =====

    public int getMaxBorderStage() {
        return ((MAX_SIDE - BASE_SIDE) / 2) + 1;
    }

    public int getMaxBuildY() {
        return MAX_BUILD_Y;
    }

    public int getMaxBuildHeightStage() {
        return Math.max(1, MAX_BUILD_Y - BASE_Y - BASE_BUILD_HEIGHT + 1);
    }

    private int stageToSide(int stage) {
        int st = Math.max(1, stage);
        int side = BASE_SIDE + (st - 1) * 2;
        return Math.min(MAX_SIDE, side);
    }

    public int getBorderStage(UUID owner) {
        return (store == null) ? 1 : store.getBorderStage(owner);
    }

    public void setBorderStage(UUID owner, int stage) {
        if (store == null)
            return;

        int st = Math.max(1, stage);
        int max = getMaxBorderStage();
        if (st > max)
            st = max;

        store.setBorderStage(owner, st);

        World w = getIslandWorld();
        if (w != null)
            expandBedrockToStage(w, owner, st);

        refreshOnlineIslandChunks(owner);
    }

    public int getBuildHeightStage(UUID owner) {
        return (store == null) ? 1 : store.getBuildHeightStage(owner);
    }

    public void setBuildHeightStage(UUID owner, int stage) {
        if (store == null)
            return;

        int st = Math.max(1, stage);
        int max = getMaxBuildHeightStage();
        if (st > max)
            st = max;

        store.setBuildHeightStage(owner, st);
    }

    public int getBuildMaxY(UUID owner) {
        int st = Math.min(getBuildHeightStage(owner), getMaxBuildHeightStage());
        int limit = BASE_BUILD_HEIGHT + (st - 1);
        return Math.min(MAX_BUILD_Y, BASE_Y + limit);
    }

    public boolean isOverBuildHeight(UUID owner, int y) {
        return y > getBuildMaxY(owner);
    }

    // ===== bounds =====

    public boolean isInsideCurrentBorder(UUID owner, int x, int z) {
        if (owner == null)
            return false;
        int side = stageToSide(getBorderStage(owner));

        int cx = getCenterX(owner);
        int cz = getCenterZ(owner);

        int minX = cx - (side / 2);
        int minZ = cz - (side / 2);

        int maxX = minX + side - 1;
        int maxZ = minZ + side - 1;

        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    public boolean isInsideCell(UUID owner, int x, int z) {
        if (owner == null)
            return false;

        int cx = getCenterX(owner);
        int cz = getCenterZ(owner);

        int minX = cx - CELL_HALF;
        int minZ = cz - CELL_HALF;
        int maxX = cx + CELL_HALF - 1;
        int maxZ = cz + CELL_HALF - 1;

        return x >= minX && x <= maxX && z >= minZ && z <= maxZ;
    }

    // ===== entry permission =====

    public boolean canEnterIsland(UUID owner, UUID visitor) {
        if (owner == null || visitor == null)
            return false;
        if (owner.equals(visitor))
            return true;
        if (store == null)
            return false;

        if (store.isBlacklisted(owner, visitor))
            return false;

        int mode = store.getVisibility(owner);
        boolean ownerOnline = (Bukkit.getPlayer(owner) != null);
        boolean whitelisted = store.isWhitelisted(owner, visitor);

        if (mode == 0)
            return false;
        if (mode == 1)
            return ownerOnline && whitelisted;
        if (mode == 2)
            return whitelisted;
        if (mode == 3)
            return ownerOnline;
        if (mode == 4)
            return true;
        return false;
    }

    // ===== join =====
    public void ensureIslandOnJoin(Player p) {
        ensureIslandOnJoin(p, true);
    }

    private void ensureIslandOnJoin(Player p, boolean preload) {
        if (p == null)
            return;

        ensureIslandWorldLoaded();
        if (store == null)
            return;

        UUID playerId = p.getUniqueId();

        // 내 섬 기본값/생성 보장
        if (preload) {
            store.preloadForPlayer(playerId);
        }

        if (!isTutorialCompleted(playerId)) {
            return;
        }

        ensureOwnIslandExists(p);

        // 섬 월드가 아니면 여기서는 처리 끝
        if (!isIslandWorld(p.getWorld())) {
            return;
        }

        UUID currentIslandOwner = getIslandOwnerAt(p.getLocation());

        // 1. 현재 위치가 어떤 섬에도 속하지 않으면 내 섬으로 보냄
        if (currentIslandOwner == null) {
            teleportToOwnIslandAndApplyBorder(p, playerId);
            return;
        }

        // 2. 내 섬이면 내 섬 스폰으로 보내고 내 섬 월드보더 적용
        if (currentIslandOwner.equals(playerId)) {
            Location spawn = getIslandSpawn(playerId);

            if (spawn != null) {
                RPG_Server.getInstance()
                        .getPlayerInfoManager()
                        .getNameDisplayUtil()
                        .teleportWorldMove(p, spawn);

                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (p.isOnline() && isIslandWorld(p.getWorld())) {
                        applyIslandWorldBorder(p, playerId);
                    }
                }, 1L);
            }

            return;
        }

        // 3. 다른 유저 섬에 있는데 입장 조건 만족하면 안 쫓아내고 그 섬 기준 월드보더 적용
        if (canEnterIsland(currentIslandOwner, playerId)) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline())
                    return;
                if (!isIslandWorld(p.getWorld()))
                    return;

                UUID stillAt = getIslandOwnerAt(p.getLocation());

                // 1틱 뒤에도 같은 섬에 있으면 그 섬 보더 적용
                if (currentIslandOwner.equals(stillAt)) {
                    applyIslandWorldBorder(p, currentIslandOwner);
                }
            }, 1L);

            return;
        }

        // 4. 다른 유저 섬인데 입장 조건 불만족이면 내 섬으로 보내고 내 섬 보더 적용
        teleportToOwnIslandAndApplyBorder(p, playerId);
    }

    public void ensureOwnIslandExists(Player p) {
        if (p == null || store == null)
            return;

        UUID playerId = p.getUniqueId();
        store.ensureDefaults(playerId);
        if (!store.hasIsland(playerId)) {
            createIsland(playerId, p.getName());
        } else {
            ensurePlatform(playerId);
        }
    }

    private void preloadOnlinePlayersAfterReload() {
        if (store == null)
            return;

        List<UUID> onlinePlayerIds = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player != null && player.isOnline()) {
                onlinePlayerIds.add(player.getUniqueId());
            }
        }
        store.preloadForPlayers(onlinePlayerIds);
        processOnlinePlayersAfterReload(onlinePlayerIds, 0);
    }

    private void processOnlinePlayersAfterReload(List<UUID> onlinePlayerIds, int startIndex) {
        if (onlinePlayerIds == null || onlinePlayerIds.isEmpty()) {
            return;
        }

        int endIndex = Math.min(onlinePlayerIds.size(), startIndex + 3);
        Set<UUID> workerOwners = new LinkedHashSet<>();

        for (int i = startIndex; i < endIndex; i++) {
            UUID playerId = onlinePlayerIds.get(i);
            Player player = playerId == null ? null : Bukkit.getPlayer(playerId);
            if (player == null || !player.isOnline())
                continue;
            ensureIslandOnJoin(player, false);
            workerOwners.add(playerId);
        }

        if (workers != null && !workerOwners.isEmpty()) {
            workers.preloadOwners(workerOwners);
        }

        if (endIndex < onlinePlayerIds.size()) {
            Bukkit.getScheduler().runTaskLater(plugin,
                    () -> processOnlinePlayersAfterReload(onlinePlayerIds, endIndex),
                    1L);
            return;
        }

        refreshOnlineIslandChunksForOnlinePlayers();
        islandAccessListener.refreshLocationCacheForOnlinePlayers();
    }

    public void refreshOnlineIslandChunks(UUID owner) {
        if (owner == null)
            return;

        Player player = Bukkit.getPlayer(owner);
        if (player == null || !player.isOnline()) {
            releaseOnlineIslandChunks(owner);
            return;
        }

        ensureIslandWorldLoaded();
        if (store == null)
            return;

        if (!isTutorialCompleted(owner)) {
            releaseOnlineIslandChunks(owner);
            return;
        }

        if (!store.hasIsland(owner)) {
            createIsland(owner, player.getName());
        } else {
            ensurePlatform(owner);
        }

        World world = getIslandWorld();
        if (world == null)
            return;

        Set<IslandChunkTicket> next = computeCurrentBorderChunks(world.getUID(), owner);
        Set<IslandChunkTicket> prev = onlineIslandChunkTickets.getOrDefault(owner, Collections.emptySet());

        for (IslandChunkTicket ticket : prev) {
            if (!next.contains(ticket)) {
                World ticketWorld = Bukkit.getWorld(ticket.worldId());
                if (ticketWorld != null) {
                    ticketWorld.removePluginChunkTicket(ticket.x(), ticket.z(), plugin);
                }
            }
        }

        for (IslandChunkTicket ticket : next) {
            if (!prev.contains(ticket)) {
                World ticketWorld = Bukkit.getWorld(ticket.worldId());
                if (ticketWorld != null) {
                    ticketWorld.addPluginChunkTicket(ticket.x(), ticket.z(), plugin);
                }
            }
        }

        if (next.isEmpty()) {
            onlineIslandChunkTickets.remove(owner);
        } else {
            onlineIslandChunkTickets.put(owner, next);
        }
    }

    public void releaseOnlineIslandChunks(UUID owner) {
        if (owner == null)
            return;

        Set<IslandChunkTicket> chunks = onlineIslandChunkTickets.remove(owner);
        if (chunks == null || chunks.isEmpty())
            return;

        for (IslandChunkTicket ticket : chunks) {
            World world = Bukkit.getWorld(ticket.worldId());
            if (world != null) {
                world.removePluginChunkTicket(ticket.x(), ticket.z(), plugin);
            }
        }
    }

    public void refreshOnlineIslandChunksForOnlinePlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            refreshOnlineIslandChunks(player.getUniqueId());
        }
    }

    public void releaseAllOnlineIslandChunks() {
        for (UUID owner : new ArrayList<>(onlineIslandChunkTickets.keySet())) {
            releaseOnlineIslandChunks(owner);
        }
        onlineIslandChunkTickets.clear();
    }

    private Set<IslandChunkTicket> computeCurrentBorderChunks(UUID worldId, UUID owner) {
        Set<IslandChunkTicket> chunks = new HashSet<>();
        if (worldId == null || owner == null)
            return chunks;

        int side = stageToSide(getBorderStage(owner));
        int cx = getCenterX(owner);
        int cz = getCenterZ(owner);

        int minX = cx - (side / 2);
        int minZ = cz - (side / 2);
        int maxX = minX + side - 1;
        int maxZ = minZ + side - 1;

        int minChunkX = Math.floorDiv(minX, 16);
        int maxChunkX = Math.floorDiv(maxX, 16);
        int minChunkZ = Math.floorDiv(minZ, 16);
        int maxChunkZ = Math.floorDiv(maxZ, 16);

        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                chunks.add(new IslandChunkTicket(worldId, chunkX, chunkZ));
            }
        }

        return chunks;
    }

    private void teleportToOwnIslandAndApplyBorder(Player p, UUID owner) {
        if (p == null || owner == null)
            return;

        Location spawn = getIslandSpawn(owner);

        if (spawn == null) {
            teleportToMainWorld(p);
            return;
        }

        RPG_Server.getInstance()
                .getPlayerInfoManager()
                .getNameDisplayUtil()
                .teleportWorldMove(p, spawn);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (p.isOnline() && isIslandWorld(p.getWorld())) {
                applyIslandWorldBorder(p, owner);
            }
        }, 1L);
    }

    private void createIsland(UUID owner, String ownerName) {
        if (store == null)
            return;
        if (creating.contains(owner))
            return;

        creating.add(owner);
        try {
            store.allocateIndexIfAbsent(owner, ownerName);

            World w = getIslandWorld();
            if (w == null)
                return;

            store.ensureDefaults(owner);

            installPlatform(w, owner);
            installTree(w, owner);
            installChestWithItems(w, owner);

            expandBedrockToStage(w, owner, getBorderStage(owner));
        } finally {
            creating.remove(owner);
        }
    }

    private void ensurePlatform(UUID owner) {
        World w = getIslandWorld();
        if (w == null)
            return;

        if (!isPlatformInstalled(w, owner)) {
            installPlatform(w, owner);
            installTree(w, owner);
            installChestWithItems(w, owner);
        }

        expandBedrockToStage(w, owner, getBorderStage(owner));
    }

    // ===== teleport =====

    public boolean teleportToIsland(Player p) {
        if (p == null)
            return false;
        if (RPG_Server.getInstance().getSlotMachineManager() != null
                && RPG_Server.getInstance().getSlotMachineManager().isInSession(p)) {
            p.sendMessage("§c슬롯머신 이용 중에는 팜으로 이동할 수 없습니다.");
            return false;
        }
        if (RPG_Server.getInstance().getInfiniteTowerManager().isChallenging(p.getUniqueId())) {
            p.sendMessage("§c시련의 탑 도전중에는 이용할 수 없습니다. 철 문을 우클릭해 나가주세요");
            return false;
        }
        return teleportToIsland(p, p.getUniqueId());
    }

    public boolean teleportToIsland(Player visitor, UUID owner) {
        if (visitor == null || owner == null)
            return false;
        if (RPG_Server.getInstance().getSlotMachineManager() != null
                && RPG_Server.getInstance().getSlotMachineManager().isInSession(visitor)) {
            visitor.sendMessage("§c슬롯머신 이용 중에는 팜으로 이동할 수 없습니다.");
            return false;
        }

        if (!AdminAccess.isOwnerSpectator(visitor)
                && RPG_Server.getInstance().getInfiniteTowerManager().isChallenging(visitor.getUniqueId())) {
            visitor.sendMessage("§c시련의 탑 도전중에는 이용할 수 없습니다. 철 문을 우클릭해 나가주세요");
            return false;
        }

        ensureIslandWorldLoaded();
        if (store == null)
            return false;

        if (!store.hasIsland(owner)) {
            if (owner.equals(visitor.getUniqueId()) && isTutorialCompleted(owner)) {
                createIsland(owner, visitor.getName());
            } else {
                visitor.sendMessage(ChatColor.RED + "팜을 찾을 수 없습니다.");
                return false;
            }
        } else {
            ensurePlatform(owner);
        }

        if (!owner.equals(visitor.getUniqueId()) && !AdminAccess.isOwnerSpectator(visitor)) {
            if (!canEnterIsland(owner, visitor.getUniqueId())) {
                visitor.sendMessage("§c입장 권한이 없습니다.");
                return false;
            }
        }

        if (creating.contains(owner)) {
            visitor.sendMessage("§e섬을 만드는 중입니다. 잠시 후 다시 시도해주세요.");
            return false;
        }

        Location sp = getIslandSpawn(owner);
        if (sp == null) {
            visitor.sendMessage("§c섬 위치를 찾지 못했습니다.");
            return false;
        }
        RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(visitor, sp);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (visitor.isOnline() && isIslandWorld(visitor.getWorld())) {
                applyIslandWorldBorder(visitor, owner);
            }
        }, 1L);
        if (!owner.equals(visitor.getUniqueId()) && RPG_Server.getInstance().getQuestManager() != null) {
            RPG_Server.getInstance().getQuestManager().progress(
                    visitor,
                    org.y0x79min.rPG_Server.QuestManager.QuestAction.VISIT_OTHER_FARM);
        }
        // visitor.teleport(sp);
        return true;
    }

    public void teleportToMainWorld(Player p) {
        if (p == null)
            return;
        World main = Bukkit.getWorld("world");
        if (main == null)
            main = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        if (main == null)
            return;

        RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p,
                main.getSpawnLocation());
        // p.teleport(main.getSpawnLocation());
    }

    public Location getIslandSpawn(UUID owner) {
        World w = getIslandWorld();
        if (w == null)
            return null;

        int cx = getCenterX(owner);
        int cz = getCenterZ(owner);

        Location customSpawn = store == null ? null : store.getSpawn(owner, w);
        if (customSpawn != null) {
            return resolveBlockedIslandSpawn(customSpawn);
        }

        int spawnX = cx + (TREE_OX - 1);
        int spawnZ = cz + (TREE_OZ + 1);

        // 해당 섬의 최대 건설 가능 높이 + 2칸
        // 누군가 스폰 위치를 막아도 위에서 안전하게 떨어지게 함
        int spawnY = Math.max(BASE_Y + 3, w.getHighestBlockYAt(spawnX, spawnZ) + 1);

        return new Location(w, spawnX + 0.5, spawnY, spawnZ + 0.5, 180f, 0f);
    }

    private Location resolveBlockedIslandSpawn(Location spawn) {
        if (spawn == null || spawn.getWorld() == null)
            return spawn;
        World world = spawn.getWorld();
        if (hasTwoBlockSpace(world, spawn.getBlockX(), spawn.getBlockY(), spawn.getBlockZ()))
            return spawn;

        int x = spawn.getBlockX();
        int z = spawn.getBlockZ();
        int startY = Math.max(world.getMinHeight(), world.getHighestBlockYAt(x, z) + 1);
        int maxY = world.getMaxHeight() - 2;
        for (int y = startY; y <= maxY; y++) {
            if (hasTwoBlockSpace(world, x, y, z)) {
                return new Location(world, spawn.getX(), y, spawn.getZ(), spawn.getYaw(), spawn.getPitch());
            }
        }
        return spawn;
    }

    private boolean hasTwoBlockSpace(World world, int x, int y, int z) {
        if (world == null || y < world.getMinHeight() || y + 1 >= world.getMaxHeight())
            return false;
        Block feet = world.getBlockAt(x, y, z);
        Block head = world.getBlockAt(x, y + 1, z);
        return isSpawnSpace(feet) && isSpawnSpace(head);
    }

    private boolean isSpawnSpace(Block block) {
        return block != null && block.isPassable() && !block.isLiquid();
    }

    public boolean setIslandSpawn(Player player) {
        if (player == null || store == null || !isIslandWorld(player.getWorld())) {
            return false;
        }
        UUID owner = getIslandOwnerAt(player.getLocation());
        if (owner == null || !owner.equals(player.getUniqueId())) {
            return false;
        }
        Location loc = player.getLocation();
        if (!isInsideCurrentBorder(owner, loc.getBlockX(), loc.getBlockZ()) || isOverBuildHeight(owner, loc.getBlockY())) {
            return false;
        }
        store.setSpawn(owner, loc);
        return true;
    }

    // ===== platform install =====

    private boolean isPlatformInstalled(World w, UUID owner) {
        if (w == null || owner == null)
            return false;
        int cx = getCenterX(owner);
        int cz = getCenterZ(owner);

        int minX = cx - 5;
        int minZ = cz - 5;

        return w.getBlockAt(minX, BASE_Y, minZ).getType() == Material.BEDROCK;
    }

    private void installPlatform(World w, UUID owner) {
        int cx = getCenterX(owner);
        int cz = getCenterZ(owner);

        int minX = cx - 5;
        int maxX = cx + 4;
        int minZ = cz - 5;
        int maxZ = cz + 4;

        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                // ✅ 요청: 배드락 1칸
                w.getBlockAt(x, BASE_Y, z).setType(Material.BEDROCK, false);

                // ✅ 잔디 2칸
                w.getBlockAt(x, BASE_Y + 1, z).setType(Material.GRASS_BLOCK, false);
                w.getBlockAt(x, BASE_Y + 2, z).setType(Material.GRASS_BLOCK, false);
            }
        }
    }

    private void expandBedrockToStage(World w, UUID owner, int stage) {
        if (w == null || owner == null)
            return;

        int side = stageToSide(stage);
        int cx = getCenterX(owner);
        int cz = getCenterZ(owner);

        int minX = cx - (side / 2);
        int minZ = cz - (side / 2);
        int maxX = minX + side - 1;
        int maxZ = minZ + side - 1;

        int cellMinX = cx - CELL_HALF;
        int cellMinZ = cz - CELL_HALF;
        int cellMaxX = cx + CELL_HALF - 1;
        int cellMaxZ = cz + CELL_HALF - 1;

        if (minX < cellMinX)
            minX = cellMinX;
        if (minZ < cellMinZ)
            minZ = cellMinZ;
        if (maxX > cellMaxX)
            maxX = cellMaxX;
        if (maxZ > cellMaxZ)
            maxZ = cellMaxZ;

        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                // ✅ 요청: 확장도 배드락 1칸만
                w.getBlockAt(x, BASE_Y, z).setType(Material.BEDROCK, false);
            }
        }
    }

    private void installTree(World w, UUID owner) {
        int cx = getCenterX(owner);
        int cz = getCenterZ(owner);

        // ✅ 최상단 잔디 = BASE_Y+2
        int groundTopY = BASE_Y + 2;

        int tx = cx + TREE_OX;
        int tz = cz + TREE_OZ;

        for (int y = 1; y <= 4; y++) {
            w.getBlockAt(tx, groundTopY + y, tz).setType(Material.OAK_LOG, false);
        }

        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                for (int dy = 3; dy <= 5; dy++) {
                    if (Math.abs(dx) + Math.abs(dz) <= 3) {
                        w.getBlockAt(tx + dx, groundTopY + dy, tz + dz).setType(Material.OAK_LEAVES, false);
                    }
                }
            }
        }
    }

    private void installChestWithItems(World w, UUID owner) {
        int cx = getCenterX(owner);
        int cz = getCenterZ(owner);

        // ✅ 최상단 잔디 = BASE_Y+2
        int groundTopY = BASE_Y + 2;

        int x = cx + CHEST_OX;
        int z = cz + CHEST_OZ;

        Block b = w.getBlockAt(x, groundTopY + 1, z);
        b.setType(Material.CHEST, false);

        if (b.getState() instanceof Chest chest) {
            chest.getBlockInventory().clear();
            chest.getBlockInventory().addItem(new ItemStack(Material.WATER_BUCKET, 1));
            chest.getBlockInventory().addItem(new ItemStack(Material.LAVA_BUCKET, 1));
            chest.update(true, false);
        }
    }

    public void applyIslandWorldBorder(Player p, UUID owner) {
        if (p == null)
            return;
        p.setWorldBorder(null);
    }

    public void clearIslandWorldBorder(Player p) {
        if (p == null)
            return;
        p.setWorldBorder(null);
    }

    public IslandWorkerManager getWorkers() {
        return workers;
    }

    public void shutdown() {
        if (storeAutoSaveTask != null) {
            storeAutoSaveTask.cancel();
        }
        if (store != null) {
            store.save();
        }
        if (islandAccessListener != null) {
            islandAccessListener.shutdown();
        }
        releaseAllOnlineIslandChunks();
        shutdownWorkers();
    }

    public void shutdownWorkers() {
        if (workers != null) {
            workers.shutdown();
        }
    }

    public void flushIslandOwner(UUID owner) {
        if (store != null) {
            store.flushOwner(owner);
        }
        if (workers != null) {
            workers.saveDirty(owner);
        }
    }

    private boolean isTutorialCompleted(UUID playerId) {
        if (!(plugin instanceof RPG_Server rpg) || rpg.getTutorialManager() == null) {
            return true;
        }
        return rpg.getTutorialManager().isTutorialCompleted(playerId);
    }

    private record IslandChunkTicket(UUID worldId, int x, int z) {
    }
}
