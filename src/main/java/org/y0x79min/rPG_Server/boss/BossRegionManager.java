// BossRegionManager.java
package org.y0x79min.rPG_Server.boss;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.generator.structure.GeneratedStructure;
import org.bukkit.generator.structure.Structure;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.AchievementManager;
import org.y0x79min.rPG_Server.LuckUtil;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.mobs.*;
import org.y0x79min.rPG_Server.mobs.skills.*;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * ????繹????쑩?????????泳?뿀??BossRegion ????댁삩????숆강????
 */
public class BossRegionManager {

    private final Plugin plugin;
    private final MonsterManager monsterManager;
    private final MobSpawner mobSpawner;
    private final MobTags tags;
    private final File storeFile;

    private static final long RESPAWN_TICKS = 10L * 60L * 20L; // 10??
    private static final long EMPTY_RESET_TICKS = 5L * 20L; // 5??
    private static final double UNDERWATER_STRUCTURE_EXTRA_MIN_Y = 50.0;
    private static final String FIELD_BOSS_GLOW_TEAM = "field_boss_red";

    // ?????ㅼ뒧????????嚥????饔앷옇???????????꿔꺂??틝?????⑸츐?????-> ???濚밸Ŧ?김???????⑤뜪???
    // /SOUL_SCALE)

    // regionId -> Region
    private final Map<String, BossRegion> regions = new HashMap<>();
    // world -> Region ?轅붽틓??熬곥끇釉띄춯誘좊???
    private final Map<UUID, List<BossRegion>> regionsByWorld = new HashMap<>();
    private final Map<UUID, ManualFieldBoss> manualFieldBosses = new HashMap<>();
    private final Map<String, Set<TicketChunk>> activeRegionChunkTickets = new HashMap<>();
    private final Map<TicketChunk, Integer> activeChunkTicketRefCounts = new HashMap<>();
    // world -> ????筌뤾퍗???????

    public BossRegionManager(Plugin plugin, MonsterManager monsterManager, MobSpawner mobSpawner) {
        this.plugin = plugin;
        this.monsterManager = monsterManager;
        this.mobSpawner = mobSpawner;
        this.tags = new MobTags(plugin);
        this.storeFile = new File(plugin.getDataFolder(), "boss_regions.yml");

        loadRegionsFromFile();
        restoreLoadedPersistedBosses();
        restoreEmptyResetTimers();

        // 1?逆???筌?????ㅼ뒧??????怨뚰뀯????숆강???녿펾筌??????釉먮빱?????ル봿????
        new BukkitRunnable() {
            @Override
            public void run() {
                tick();
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    // ========== Region ???곗뒭????==========

    private void registerRegion(BossRegion region) {
        if (region == null || regions.containsKey(region.getId()))
            return;
        regions.put(region.getId(), region);
        regionsByWorld.computeIfAbsent(region.getWorld().getUID(), k -> new ArrayList<>()).add(region);
    }

    private void loadRegionsFromFile() {
        if (!storeFile.exists())
            return;

        FileConfiguration cfg = YamlConfiguration.loadConfiguration(storeFile);

        ConfigurationSection root = cfg.getConfigurationSection("regions");
        if (root == null)
            return;

        for (String key : root.getKeys(false)) {
            ConfigurationSection sec = root.getConfigurationSection(key);
            if (sec == null)
                continue;

            try {
                String id = sec.getString("id");
                String typeName = sec.getString("type");
                if (id == null || typeName == null)
                    continue;

                BossRegionType type = BossRegionType.valueOf(typeName);
                World world = loadWorld(sec.getConfigurationSection("world"));
                if (world == null)
                    continue;
                type = normalizeLoadedRegionType(id, type, world);

                ConfigurationSection boxSec = sec.getConfigurationSection("box");
                ConfigurationSection centerSec = sec.getConfigurationSection("center");
                if (boxSec == null || centerSec == null)
                    continue;

                BoundingBox box = new BoundingBox(
                        boxSec.getDouble("min_x"),
                        boxSec.getDouble("min_y"),
                        boxSec.getDouble("min_z"),
                        boxSec.getDouble("max_x"),
                        boxSec.getDouble("max_y"),
                        boxSec.getDouble("max_z"));
                box = adjustRecognitionBox(type, box);
                Vector center = new Vector(
                        centerSec.getDouble("x"),
                        centerSec.getDouble("y"),
                        centerSec.getDouble("z"));

                BossRegion region = new BossRegion(id, type, world, box, center);
                String firstDiscovererRaw = sec.getString("first_discoverer_uuid");
                if (firstDiscovererRaw != null && !firstDiscovererRaw.isBlank()) {
                    try {
                        region.setFirstDiscovererUuid(UUID.fromString(firstDiscovererRaw));
                    } catch (IllegalArgumentException ignored) {
                    }
                }
                ConfigurationSection bossSec = sec.getConfigurationSection("boss");
                if (bossSec != null) {
                    region.setBossLevel(bossSec.getInt("level", 0));
                    region.setPersistedBossAlive(bossSec.getBoolean("alive", false));
                    region.setPersistedBossCurrentHp(bossSec.getDouble("current_hp", -1.0));
                    region.setPersistedBossMaxHp(bossSec.getDouble("max_hp", -1.0));
                    long lastDeathMillis = bossSec.getLong("last_death_ms", -1L);
                    region.setLastDeathMillis(lastDeathMillis);
                    region.setLastDeathTick(tickFromSavedMillis(lastDeathMillis));
                    region.setEmptyResetDeadlineMillis(bossSec.getLong("empty_reset_deadline_ms", -1L));
                }

                registerRegion(region);
            } catch (Exception ex) {
                plugin.getLogger().warning(
                        "[BossRegion] ????녾낮?녕댆?귦맪????숆강?????黎??筌??醫됲뀭??????怨뚯댅: " + key + " - " + ex.getMessage());
            }
        }
    }

    private World loadWorld(ConfigurationSection sec) {
        if (sec == null)
            return null;

        String uuidRaw = sec.getString("uuid");
        if (uuidRaw != null && !uuidRaw.isBlank()) {
            try {
                World world = Bukkit.getWorld(UUID.fromString(uuidRaw));
                if (world != null)
                    return world;
            } catch (IllegalArgumentException ignored) {
            }
        }

        String name = sec.getString("name");
        return name == null ? null : Bukkit.getWorld(name);
    }

    private BossRegionType normalizeLoadedRegionType(String id, BossRegionType type, World world) {
        if (type != BossRegionType.RUINED_PORTAL)
            return type;
        if (id != null && id.toLowerCase(Locale.ROOT).contains("ruined_portal_nether"))
            return BossRegionType.RUINED_PORTAL_NETHER;
        if (world != null && world.getEnvironment() == World.Environment.NETHER)
            return BossRegionType.RUINED_PORTAL_NETHER;
        return type;
    }

    private long tickFromSavedMillis(long millis) {
        if (millis <= 0)
            return -1L;
        long elapsedTicks = Math.max(0L, (System.currentTimeMillis() - millis) / 50L);
        return Bukkit.getCurrentTick() - elapsedTicks;
    }

    private void saveRegionsToFile() {
        if (storeFile.getParentFile() != null) {
            storeFile.getParentFile().mkdirs();
        }

        FileConfiguration cfg = new YamlConfiguration();

        int index = 0;
        for (BossRegion region : regions.values()) {
            snapshotBossState(region);

            String path = "regions." + index++;
            cfg.set(path + ".id", region.getId());
            cfg.set(path + ".type", region.getType().name());
            cfg.set(path + ".world.uuid", region.getWorld().getUID().toString());
            cfg.set(path + ".world.name", region.getWorld().getName());

            BoundingBox box = region.getBox();
            cfg.set(path + ".box.min_x", box.getMinX());
            cfg.set(path + ".box.min_y", box.getMinY());
            cfg.set(path + ".box.min_z", box.getMinZ());
            cfg.set(path + ".box.max_x", box.getMaxX());
            cfg.set(path + ".box.max_y", box.getMaxY());
            cfg.set(path + ".box.max_z", box.getMaxZ());

            Vector center = region.getCenter();
            cfg.set(path + ".center.x", center.getX());
            cfg.set(path + ".center.y", center.getY());
            cfg.set(path + ".center.z", center.getZ());
            UUID firstDiscovererUuid = region.getFirstDiscovererUuid();
            cfg.set(path + ".first_discoverer_uuid",
                    firstDiscovererUuid == null ? null : firstDiscovererUuid.toString());

            cfg.set(path + ".boss.alive", region.isPersistedBossAlive());
            cfg.set(path + ".boss.level", region.getBossLevel());
            cfg.set(path + ".boss.current_hp", region.getPersistedBossCurrentHp());
            cfg.set(path + ".boss.max_hp", region.getPersistedBossMaxHp());
            cfg.set(path + ".boss.last_death_ms", region.getLastDeathMillis());
            cfg.set(path + ".boss.empty_reset_deadline_ms", region.getEmptyResetDeadlineMillis());
        }

        try {
            cfg.save(storeFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("[BossRegion] boss_regions.yml ?????????怨뚯댅: " + ex.getMessage());
        }
    }

    private void snapshotBossState(BossRegion region) {
        LivingEntity boss = region.getBossEntity();
        if (boss == null || !boss.isValid() || boss.isDead()) {
            if (region.getLastDeathMillis() > 0) {
                region.setPersistedBossAlive(false);
            }
            return;
        }

        MonsterInstance inst = monsterManager.getInstance(boss);
        if (inst != null && inst.getStats() != null) {
            MonsterStats stats = inst.getStats();
            region.setBossLevel(stats.getLevel());
            region.setPersistedBossCurrentHp(stats.getCurrentHp());
            region.setPersistedBossMaxHp(stats.getMaxHp());
            tags.setCurHp(boss, stats.getCurrentHp());
            tags.setMaxHp(boss, stats.getMaxHp());
            tags.setLevel(boss, stats.getLevel());
        } else {
            region.setPersistedBossCurrentHp(tags.getCurHp(boss));
            region.setPersistedBossMaxHp(tags.getMaxHp(boss));
            region.setBossLevel(tags.getLevel(boss));
        }
        region.setPersistedBossAlive(true);
        region.setLastDeathMillis(-1L);
        region.setLastDeathTick(-1L);
    }

    private void restoreLoadedPersistedBosses() {
        for (BossRegion region : regions.values()) {
            if (region.isPersistedBossAlive()) {
                restorePersistedBoss(region);
            }
        }
    }

    private boolean restorePersistedBoss(BossRegion region) {
        LivingEntity current = region.getBossEntity();
        if (current != null && current.isValid() && monsterManager.getInstance(current) != null) {
            return true;
        }

        LivingEntity boss = findTaggedBossInRegion(region);
        if (boss == null || !boss.isValid() || boss.isDead())
            return false;

        int level = region.getBossLevel() > 0 ? region.getBossLevel() : calcRegionLevel(region);
        MonsterInstance inst = monsterManager.getInstance(boss);
        if (inst == null) {
            inst = mobSpawner.setupMonster(boss, level, true);
        }
        if (inst == null)
            return false;

        configureBossPersistence(boss);
        configureBossByRegion(region, boss, inst);
        applySavedBossHp(region, boss, inst);
        region.setBossUuid(boss.getUniqueId());
        region.setBossLevel(inst.getStats().getLevel());
        region.setPersistedBossAlive(true);
        region.setLastDeathTick(-1L);
        region.setLastDeathMillis(-1L);
        updateBossHpBar(region, inst);
        return true;
    }

    private void spawnBossFromSavedState(BossRegion region) {
        double savedCurrentHp = region.getPersistedBossCurrentHp();
        double savedMaxHp = region.getPersistedBossMaxHp();
        int savedLevel = region.getBossLevel();

        spawnBoss(region);

        LivingEntity boss = region.getBossEntity();
        MonsterInstance inst = boss == null ? null : monsterManager.getInstance(boss);
        if (boss == null || inst == null)
            return;

        if (savedLevel > 0) {
            region.setBossLevel(savedLevel);
            inst.getStats().setLevel(savedLevel);
            tags.setLevel(boss, savedLevel);
        }
        region.setPersistedBossCurrentHp(savedCurrentHp);
        region.setPersistedBossMaxHp(savedMaxHp);
        applySavedBossHp(region, boss, inst);
        updateBossHpBar(region, inst);
        saveRegionsToFile();
    }

    private LivingEntity findTaggedBossInRegion(BossRegion region) {
        World world = region.getWorld();
        Vector center = region.getCenter();
        BoundingBox box = region.getBox();
        Location centerLoc = new Location(world, center.getX(), center.getY(), center.getZ());

        double rx = Math.max(32.0, (box.getMaxX() - box.getMinX()) / 2.0 + 16.0);
        double ry = Math.max(32.0, (box.getMaxY() - box.getMinY()) / 2.0 + 16.0);
        double rz = Math.max(32.0, (box.getMaxZ() - box.getMinZ()) / 2.0 + 16.0);

        LivingEntity best = null;
        double bestDistSq = Double.MAX_VALUE;
        for (Entity entity : world.getNearbyEntities(centerLoc, rx, ry, rz)) {
            if (!(entity instanceof LivingEntity le))
                continue;
            if (!tags.isBoss(le))
                continue;
            if (le.getType() != region.getType().getDefaultBossType())
                continue;
            if (!region.contains(le.getLocation()))
                continue;

            double distSq = le.getLocation().distanceSquared(centerLoc);
            if (distSq < bestDistSq) {
                bestDistSq = distSq;
                best = le;
            }
        }
        return best;
    }

    private void applySavedBossHp(BossRegion region, LivingEntity boss, MonsterInstance inst) {
        MonsterStats stats = inst.getStats();
        double maxHp = region.getPersistedBossMaxHp() > 0 ? region.getPersistedBossMaxHp() : stats.getMaxHp();
        double currentHp = region.getPersistedBossCurrentHp() > 0 ? region.getPersistedBossCurrentHp() : maxHp;
        currentHp = Math.max(1.0, Math.min(currentHp, maxHp));

        stats.setMaxHp(maxHp);
        stats.setCurrentHp(currentHp);
        tags.setMaxHp(boss, maxHp);
        tags.setCurHp(boss, currentHp);
        tags.setLevel(boss, stats.getLevel());
        MonsterNameUtil.updateHpBar(boss, stats);

        try {
            if (boss.getHealth() <= 0.0 || boss.getHealth() > 3.0) {
                boss.setHealth(3.0);
            }
        } catch (IllegalArgumentException ignored) {
        }
    }

    private void removeTaggedBossInRegion(BossRegion region) {
        LivingEntity stale = findTaggedBossInRegion(region);
        if (stale == null)
            return;

        MonsterInstance inst = monsterManager.getInstance(stale);
        cleanupMonsterSkills(inst);
        monsterManager.removeInstance(stale);
        stale.remove();
    }

    private void clearBossStateAfterDespawn(BossRegion region) {
        region.setBossUuid(null);
        region.setBossLevel(0);
        region.setLastDeathTick(-1L);
        region.setLastDeathMillis(-1L);
        region.setPersistedBossAlive(false);
        region.setPersistedBossCurrentHp(-1.0);
        region.setPersistedBossMaxHp(-1.0);
        region.setEmptyResetDeadlineMillis(-1L);
        releaseActiveRegionChunks(region);
    }

    private void restoreEmptyResetTimers() {
        long now = System.currentTimeMillis();
        for (BossRegion region : regions.values()) {
            long deadline = region.getEmptyResetDeadlineMillis();
            if (deadline <= 0)
                continue;

            if (hasOnlinePlayerInside(region)) {
                region.setEmptyResetDeadlineMillis(-1L);
                continue;
            }

            long delayTicks = Math.max(1L, (deadline - now + 49L) / 50L);
            scheduleEmptyReset(region, delayTicks, deadline);
        }
    }

    private boolean hasOnlinePlayerInside(BossRegion region) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (region.contains(player.getLocation()))
                return true;
        }
        return false;
    }

    public BossRegion getRegionByLocation(Location loc) {
        if (loc == null || loc.getWorld() == null)
            return null;
        World world = loc.getWorld();
        UUID worldId = world.getUID();

        List<BossRegion> list = regionsByWorld.get(worldId);
        if (list == null)
            return null;

        for (BossRegion region : list) {
            if (region.contains(loc)) {
                return region;
            }
        }
        return null;
    }

    public BossRegion getRegionByEntity(Entity e) {
        if (e == null)
            return null;
        return getRegionByLocation(e.getLocation());
    }

    // ?????ㅼ뒧????UUID??Region ?轅붽틓?????븐넂??ル젗?(?????밸븶?????筌먲퐣苑?)
    public BossRegion getRegionByBossUuid(UUID bossId) {
        if (bossId == null)
            return null;
        for (BossRegion region : regions.values()) {
            if (bossId.equals(region.getBossUuid())) {
                return region;
            }
        }
        return null;
    }

    public Collection<BossRegion> getAllRegions() {
        return Collections.unmodifiableCollection(regions.values());
    }

    // ==========
    // BossRegionListener???????꿔꺂???????棺堉?댆洹ⓦ럹????嶺?筌???轅붽틓??影?뽧걤??==========

    public void handlePlayerEnterRegion(Player p, BossRegion region) {
        region.addPlayer(p);
        retainActiveRegionChunks(region);

        int level = calcRegionLevel(region);
        if (plugin instanceof RPG_Server server && server.getFieldBossFinderManager() != null) {
            server.getFieldBossFinderManager().saveRegionDiscovery(p, region);
        }
        String title = ChatColor.GOLD + "(Lv." + level + " " + region.getType().getDisplayNameKo() + ")";
        String sub = ChatColor.AQUA + "입장";
        if (region.getFirstDiscovererUuid() == null) {
            boolean advancedDiscoveryReward = ThreadLocalRandom.current().nextDouble(100.0) < 5.0;
            region.setFirstDiscovererUuid(p.getUniqueId());
            if (plugin instanceof RPG_Server server && server.getTreasureEventManager() != null) {
                server.getTreasureEventManager().grantFirstDiscoveryChest(p, advancedDiscoveryReward);
            }
            sub += " " + ChatColor.RED + "최초 발견 보상! "
                    + (advancedDiscoveryReward ? "§c§l고급§c" : "§6§l일반§6")
                    + " 보물상자 §f1 지급";
            saveRegionsToFile();
        }
        p.sendTitle(title, sub, 10, 50, 10);

        // ???ㅼ뒧??????怨뚰뀯??μ떝?띄몭?吏녶젆?빧??
        BossBar bar = region.getBossBar();
        if (bar == null) {
            bar = Bukkit.createBossBar(
                    noBossTitle(region),
                    BarColor.WHITE,
                    BarStyle.SOLID);
            region.setBossBar(bar);
        }
        if (!bar.getPlayers().contains(p)) {
            bar.addPlayer(p);
        }
        bar.setVisible(true);

        // 5?????숆강?????????μ쪚????????
        cancelEmptyReset(region);

        // ???ㅼ뒧????????釉먮빱?????ㅼ뒧?????轅붽틓??影?뽧걤??
        LivingEntity boss = region.getBossEntity();
        long now = Bukkit.getCurrentTick();

        if (boss != null && boss.isValid()) {
            MonsterInstance inst = monsterManager.getInstance(boss);
            if (inst == null && region.isPersistedBossAlive() && restorePersistedBoss(region)) {
                LivingEntity restoredBoss = region.getBossEntity();
                inst = restoredBoss == null ? null : monsterManager.getInstance(restoredBoss);
            }
            if (inst != null) {
                updateBossHpBar(region, inst);
            }
        } else {
            if (region.isPersistedBossAlive() && restorePersistedBoss(region)) {
                LivingEntity restoredBoss = region.getBossEntity();
                MonsterInstance inst = restoredBoss == null ? null : monsterManager.getInstance(restoredBoss);
                if (inst != null)
                    updateBossHpBar(region, inst);
            } else if (region.isPersistedBossAlive()) {
                spawnBossFromSavedState(region);
            } else if (region.getLastDeathTick() < 0 ||
                    respawnElapsedTicks(region, now) >= RESPAWN_TICKS) {
                removeTaggedBossInRegion(region);
                spawnBoss(region);
            } else {
                updateRespawnBar(region);
            }
        }
    }

    public void handlePlayerLeaveRegion(Player p, BossRegion region) {
        region.removePlayer(p);

        int level = calcRegionLevel(region);
        LivingEntity boss = region.getBossEntity();

        String title = ChatColor.GOLD + "(Lv." + level + " " + region.getType().getDisplayNameKo() + ")";
        String sub;
        if (boss != null && boss.isValid()) {
            sub = ChatColor.RED + "퇴장\n" + ChatColor.YELLOW + "[5초 뒤 보스가 돌아가서 회복합니다]";
        } else {
            sub = ChatColor.RED + "퇴장";
        }
        p.sendTitle(title, sub, 10, 40, 10);

        BossBar bar = region.getBossBar();
        if (bar != null) {
            bar.removePlayer(p);
        }

        // ???????????욱룑????ル봿?? ?????쇈궘??????泳?뿀?? ???ㅼ뒧??????怨??
        // ?????욱룕????濚밸Ŧ援???????5????despawn
        if (region.isEmpty()) {
            LivingEntity aliveBoss = region.getBossEntity();
            if (aliveBoss != null && aliveBoss.isValid()) {
                scheduleEmptyReset(region);
            } else {
                releaseActiveRegionChunks(region);
            }
        }
    }

    // ========== ????繹????쑩??????筌뤾퍗??==========

    public void scanRegionsForChunk(Location loc) {
        if (loc == null || loc.getWorld() == null)
            return;
        World world = loc.getWorld();
        ensureRegionsForChunk(world, world.getUID(), loc.getBlockX() >> 4, loc.getBlockZ() >> 4);
    }

    private void ensureRegionsForChunk(World world, UUID worldId, int cx, int cz) {

        Collection<GeneratedStructure> gens = world.getStructures(cx, cz);
        if (gens.isEmpty())
            return;

        for (GeneratedStructure gs : gens) {
            Structure s = gs.getStructure();
            BossRegionType type = BossRegionType.fromStructure(s);
            if (type == null)
                continue;

            BoundingBox rawBox = gs.getBoundingBox();
            if (rawBox == null)
                continue;

            String id = buildRegionId(worldId, s, rawBox);
            if (regions.containsKey(id))
                continue;

            BoundingBox box = adjustRecognitionBox(type, rawBox);
            Vector center = rawBox.getCenter();
            BossRegion region = new BossRegion(id, type, world, box, center);

            registerRegion(region);
            saveRegionsToFile();

            // plugin.getLogger().info("[BossRegion] ??μ떜媛?걫??곸돥?? "
            // +type.getDisplayNameKo() + " / " + s.getKey().asString() +" / id=" + id);
        }
    }

    private String buildRegionId(UUID worldId, Structure s, BoundingBox box) {
        int minX = (int) Math.floor(box.getMinX());
        int minY = (int) Math.floor(box.getMinY());
        int minZ = (int) Math.floor(box.getMinZ());
        return worldId + "|" + s.getKey().asString() + "|" + minX + ":" + minY + ":" + minZ;
    }

    private BoundingBox adjustRecognitionBox(BossRegionType type, BoundingBox box) {
        if (box == null)
            return null;

        if (type == BossRegionType.OCEAN_RUIN || type == BossRegionType.SHIPWRECK) {
            return new BoundingBox(
                    box.getMinX(),
                    box.getMinY() - UNDERWATER_STRUCTURE_EXTRA_MIN_Y,
                    box.getMinZ(),
                    box.getMaxX(),
                    box.getMaxY(),
                    box.getMaxZ());
        }

        return box;
    }

    // ========== ????筌???/ ???숆강?????????==========

    public int calcRegionLevel(BossRegion region) {
        Location centerLoc = new Location(region.getWorld(),
                region.getCenter().getX(),
                region.getCenter().getY(),
                region.getCenter().getZ());
        return mobSpawner.getLocationToLevel(centerLoc);
    }

    public int calcLocationLevel(Location loc) {
        if (loc == null || loc.getWorld() == null)
            return 1;
        return mobSpawner.getLocationToLevel(loc);
    }

    private void scheduleEmptyReset(BossRegion region) {
        scheduleEmptyReset(region, EMPTY_RESET_TICKS, System.currentTimeMillis() + (EMPTY_RESET_TICKS * 50L));
    }

    private void scheduleEmptyReset(BossRegion region, long delayTicks, long deadlineMillis) {
        if (region.getEmptyResetTaskId() != -1)
            return;

        retainActiveRegionChunks(region);

        int taskId = Bukkit.getScheduler().scheduleSyncDelayedTask(plugin, () -> {
            region.setEmptyResetTaskId(-1);

            if (!region.isEmpty())
                return;

            LivingEntity boss = region.getBossEntity();
            if ((boss == null || !boss.isValid()) && region.isPersistedBossAlive()) {
                restorePersistedBoss(region);
                boss = region.getBossEntity();
            }
            if (boss == null || !boss.isValid()) {
                clearBossStateAfterDespawn(region);
                saveRegionsToFile();
                return;
            }

            MonsterInstance inst = monsterManager.getInstance(boss);
            cleanupMonsterSkills(inst);
            monsterManager.removeInstance(boss);
            boss.remove();

            clearBossStateAfterDespawn(region);

            BossBar bar = region.getBossBar();
            if (bar != null) {
                bar.setTitle(noBossTitle(region));
                bar.setColor(BarColor.WHITE);
                bar.setStyle(BarStyle.SOLID);
                bar.setProgress(0.0);
                bar.setVisible(false);
            }
            saveRegionsToFile();
        }, delayTicks);

        region.setEmptyResetTaskId(taskId);
        region.setEmptyResetDeadlineMillis(deadlineMillis);
        saveRegionsToFile();
    }

    private void retainActiveRegionChunks(BossRegion region) {
        if (region == null || activeRegionChunkTickets.containsKey(region.getId()))
            return;

        Set<TicketChunk> chunks = computeRegionTicketChunks(region);
        if (chunks.isEmpty())
            return;

        activeRegionChunkTickets.put(region.getId(), chunks);
        for (TicketChunk chunk : chunks) {
            int refs = activeChunkTicketRefCounts.getOrDefault(chunk, 0);
            if (refs == 0) {
                World world = Bukkit.getWorld(chunk.worldId());
                if (world != null) {
                    world.addPluginChunkTicket(chunk.x(), chunk.z(), plugin);
                }
            }
            activeChunkTicketRefCounts.put(chunk, refs + 1);
        }
    }

    private void releaseActiveRegionChunks(BossRegion region) {
        if (region == null)
            return;

        Set<TicketChunk> chunks = activeRegionChunkTickets.remove(region.getId());
        if (chunks == null || chunks.isEmpty())
            return;

        for (TicketChunk chunk : chunks) {
            int refs = activeChunkTicketRefCounts.getOrDefault(chunk, 0) - 1;
            if (refs > 0) {
                activeChunkTicketRefCounts.put(chunk, refs);
                continue;
            }

            activeChunkTicketRefCounts.remove(chunk);
            World world = Bukkit.getWorld(chunk.worldId());
            if (world != null) {
                world.removePluginChunkTicket(chunk.x(), chunk.z(), plugin);
            }
        }
    }

    private void releaseAllActiveRegionChunks() {
        for (String regionId : new ArrayList<>(activeRegionChunkTickets.keySet())) {
            BossRegion region = regions.get(regionId);
            if (region != null) {
                releaseActiveRegionChunks(region);
            }
        }
        activeRegionChunkTickets.clear();
        activeChunkTicketRefCounts.clear();
    }

    private Set<TicketChunk> computeRegionTicketChunks(BossRegion region) {
        Set<TicketChunk> chunks = new HashSet<>();
        World world = region.getWorld();
        if (world == null)
            return chunks;

        UUID worldId = world.getUID();
        BoundingBox box = region.getBox();
        double padding = 32.0;

        int minChunkX = blockToChunk((int) Math.floor(box.getMinX() - padding));
        int maxChunkX = blockToChunk((int) Math.floor(box.getMaxX() + padding));
        int minChunkZ = blockToChunk((int) Math.floor(box.getMinZ() - padding));
        int maxChunkZ = blockToChunk((int) Math.floor(box.getMaxZ() + padding));

        for (int x = minChunkX; x <= maxChunkX; x++) {
            for (int z = minChunkZ; z <= maxChunkZ; z++) {
                chunks.add(new TicketChunk(worldId, x, z));
            }
        }

        LivingEntity boss = region.getBossEntity();
        if (boss != null && boss.isValid()) {
            Location loc = boss.getLocation();
            chunks.add(new TicketChunk(worldId, loc.getBlockX() >> 4, loc.getBlockZ() >> 4));
        }

        return chunks;
    }

    private int blockToChunk(int block) {
        return block >> 4;
    }

    private record TicketChunk(UUID worldId, int x, int z) {
    }

    private record ManualFieldBoss(BossRegionType type) {
    }

    private void configureBossPersistence(LivingEntity boss) {
        if (boss == null)
            return;

        boss.setPersistent(true);
        boss.setRemoveWhenFarAway(false);
    }

    public void refreshGlowFor(Player viewer) {
        if (viewer == null)
            return;
        Scoreboard scoreboard = viewer.getScoreboard();
        if (scoreboard == null)
            return;
        for (BossRegion region : regions.values()) {
            LivingEntity boss = region.getBossEntity();
            if (boss == null || !boss.isValid() || boss.isDead())
                continue;
            addFieldBossGlowEntry(scoreboard, boss);
            boss.setGlowing(true);
        }
    }

    private void addFieldBossGlowToAllBoards(LivingEntity boss) {
        if (boss == null)
            return;
        if (Bukkit.getScoreboardManager() != null) {
            addFieldBossGlowEntry(Bukkit.getScoreboardManager().getMainScoreboard(), boss);
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            addFieldBossGlowEntry(player.getScoreboard(), boss);
        }
    }

    private void addFieldBossGlowEntry(Scoreboard scoreboard, Entity entity) {
        if (scoreboard == null || entity == null)
            return;
        Team team = scoreboard.getTeam(FIELD_BOSS_GLOW_TEAM);
        if (team == null) {
            team = scoreboard.registerNewTeam(FIELD_BOSS_GLOW_TEAM);
        }
        team.setColor(ChatColor.RED);
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
        team.addEntity(entity);
    }

    private void cleanupMonsterSkills(MonsterInstance inst) {
        if (inst == null || inst.getSkills() == null)
            return;

        for (MonsterSkill skill : inst.getSkills()) {
            if (skill == null)
                continue;
            try {
                skill.cleanup(inst);
            } catch (Exception ex) {
                plugin.getLogger().warning(
                        "[BossRegion] ????ш낄援????꿔꺂??????큿??????怨뚯댅: " + skill.getId() + " - " + ex.getMessage());
            }
        }
        inst.setCasting(false);
        inst.setCastingEndTick(0L);
        inst.setCastingSkillId(null);
    }

    private void cancelEmptyReset(BossRegion region) {
        int id = region.getEmptyResetTaskId();
        if (id != -1) {
            Bukkit.getScheduler().cancelTask(id);
            region.setEmptyResetTaskId(-1);
        }
        if (region.getEmptyResetDeadlineMillis() > 0) {
            region.setEmptyResetDeadlineMillis(-1L);
            saveRegionsToFile();
        }
    }

    // ========== ???ㅼ뒧??????怨뚰뀯?==========

    private void updateRespawnBar(BossRegion region) {
        BossBar bar = region.getBossBar();
        if (bar == null)
            return;

        long last = region.getLastDeathTick();
        if (last < 0)
            return;

        long now = Bukkit.getCurrentTick();
        long passed = respawnElapsedTicks(region, now);
        if (passed >= RESPAWN_TICKS) {
            bar.setProgress(1.0);
            return;
        }
        long remain = RESPAWN_TICKS - passed;
        double progress = 1.0 - (double) remain / (double) RESPAWN_TICKS;
        long sec = remain / 20L;

        String title = regionTitle(region, respawnBarLevel(region))
                + ChatColor.DARK_PURPLE + " 보스 재소환 대기"
                + ChatColor.WHITE + " (" + sec + "초)";

        bar.setTitle(title);
        bar.setColor(BarColor.PURPLE);
        bar.setStyle(BarStyle.SOLID);
        bar.setProgress(progress);
        bar.setVisible(true);
    }

    private long respawnElapsedTicks(BossRegion region, long nowTick) {
        long lastDeathMillis = region.getLastDeathMillis();
        if (lastDeathMillis > 0) {
            return Math.max(0L, (System.currentTimeMillis() - lastDeathMillis) / 50L);
        }
        return nowTick - region.getLastDeathTick();
    }

    private String noBossTitle(BossRegion region) {
        return regionTitle(region, idleBarLevel(region)) + ChatColor.GRAY + " 보스 없음";
    }

    private String regionTitle(BossRegion region, int level) {
        return ChatColor.GRAY + "[Lv." + Math.max(1, level) + "] "
                + ChatColor.GOLD + region.getType().getDisplayNameKo();
    }

    private int idleBarLevel(BossRegion region) {
        int level = region.getBossLevel();
        return level > 0 ? level : calcRegionLevel(region);
    }

    private int respawnBarLevel(BossRegion region) {
        int level = region.getBossLevel();
        return level > 0 ? level : calcRegionLevel(region);
    }

    // 1?逆???筌??????釉먮빱?????ル봿????
    private void tick() {
        long now = Bukkit.getCurrentTick();

        for (BossRegion region : regions.values()) {
            BossBar bar = region.getBossBar();
            if (bar == null)
                continue;

            LivingEntity boss = region.getBossEntity();
            if (boss != null && boss.isValid()) {
                MonsterInstance inst = monsterManager.getInstance(boss);
                if (inst == null && region.isPersistedBossAlive() && restorePersistedBoss(region)) {
                    LivingEntity restoredBoss = region.getBossEntity();
                    inst = restoredBoss == null ? null : monsterManager.getInstance(restoredBoss);
                }
                if (inst != null) {
                    updateBossHpBar(region, inst);
                }
            } else if (region.getLastDeathTick() > 0 && !region.getPlayersInside().isEmpty()) {
                if (respawnElapsedTicks(region, now) >= RESPAWN_TICKS) {
                    spawnBoss(region);
                } else {
                    updateRespawnBar(region);
                }
            }
        }
    }

    // ========== ???ㅼ뒧?????????轅붽틓??影?뽧걤??(DeathListener???????꿔꺂????? ==========

    public void handleBossDeath(LivingEntity boss, MonsterInstance inst) {
        BossRegion region = getRegionByBossUuid(boss.getUniqueId());
        if (region == null) {
            ManualFieldBoss manual = manualFieldBosses.remove(boss.getUniqueId());
            if (manual != null) {
                giveSoulReward(manual.type(), inst, boss);
            }
            return;
        }

        long now = Bukkit.getCurrentTick();
        region.setLastDeathTick(now);
        region.setLastDeathMillis(System.currentTimeMillis());
        region.setBossUuid(null);
        region.setPersistedBossAlive(false);
        region.setPersistedBossCurrentHp(-1.0);
        region.setPersistedBossMaxHp(-1.0);
        region.setEmptyResetDeadlineMillis(-1L);
        if (region.isEmpty()) {
            releaseActiveRegionChunks(region);
        }
        saveRegionsToFile();

        giveSoulReward(region.getType(), inst, boss);
    }

    // ========== ???ㅼ뒧????????嚥????ㅼ뒧???縕ョ낼?(???????壤굿?????????살깙嶺????? ==========

    private static class SoulReward {
        final String tierKo;
        final int rawRoll; // ?????????꿔꺂??틝???
        final int appliedScaled; // ?????⑤뜪??브퀣?쒎ㅇ????????꿔꺂??틝???
        final String statType; // ?? "ATTACK", "MOVE_SPEED"

        SoulReward(String tierKo, int rawRoll, int appliedScaled, String statType) {
            this.tierKo = tierKo;
            this.rawRoll = rawRoll;
            this.appliedScaled = appliedScaled;
            this.statType = statType;
        }
    }

    public record SoulLevelRoll(String tier, int level) {
    }

    public SoulLevelRoll rollSoulLevel(int level) {
        return rollSoulLevel(level, null);
    }

    public SoulLevelRoll rollSoulLevel(int level, PlayerState playerState) {
        Random rnd = new Random();
        double base = level;

        String tier;
        double bonus;
        double multiplier = LuckUtil.multiplier(playerState);
        double topChance = 10.0 * multiplier;
        double highChance = 20.0 * multiplier;
        double luckyRoll = rnd.nextDouble() * 100.0;
        if (luckyRoll < topChance) {
            tier = "TOP";
            bonus = base; // 100%
        } else if (luckyRoll < topChance + highChance) {
            tier = "HIGH";
            bonus = base * (80 + rnd.nextInt(11)) / 100.0; // 80~90%
        } else if (rnd.nextInt(70) < 40) {
            // 상급/완전체 미당첨 시 기존 하급:중급 비율(40:30)을 유지한다.
            tier = "LOW";
            bonus = base * (30 + rnd.nextInt(21)) / 100.0; // 30~50%
        } else {
            tier = "MID";
            bonus = base * (60 + rnd.nextInt(11)) / 100.0; // 60~70%
        }

        int rawRoll = (int) Math.round(bonus); // ????β뼯援???????????꿔꺂??틝???
        return new SoulLevelRoll(tier, rawRoll);
    }

    private SoulReward rollSoulReward(int level, String statType, PlayerState playerState) {
        SoulLevelRoll levelRoll = rollSoulLevel(level, playerState);
        return new SoulReward(levelRoll.tier(), levelRoll.level(), levelRoll.level(), statType);
    }

    // ??????ш낄援ο쭛????????沅걔??????⑤뜪???(?????癲ル슢캉???????
    public double applySoulFormula(String type, int raw) {
        return applySoulFormula(type, (double) raw);
    }

    public double applySoulFormula(String type, double raw) {
        return switch (type) {
            case "ATTACK" -> raw * 2.5;
            case "MOVE_SPEED" -> raw / 5.0;

            case "ATTACK_PERCENT" -> raw * 10.0;
            case "CRIT_CHANCE" -> raw * 0.5;
            case "CRIT_DAMAGE" -> raw * 1.0;
            case "MIN_DAMAGE" -> raw * 1.5;
            case "MAX_DAMAGE" -> raw * 1.5;
            case "ATTACK_SPEED" -> raw / 2.0;

            case "MAX_HEALTH" -> raw * 5.0;
            case "DEFENSE" -> raw / 2.0;

            case "HP_REGEN" -> raw / 2.0;
            case "MAX_MANA" -> raw * 10.0;
            case "MANA_REGEN" -> raw / 2.5;

            case "EXP_GAIN" -> raw / 3.0;
            case "EXTRA_ORE_CHANCE" -> raw / 4.0;
            case "EXTRA_ORE_AMOUNT_RANGE" -> raw / 30.0;
            case "BASIC_ATTACK_DAMAGE", "NORMAL_MONSTER_DAMAGE", "SKILL_ATTACK_DAMAGE", "BOSS_MONSTER_DAMAGE" ->
                raw * 1;

            case "ACCURACY" -> raw;
            case "EVASION" -> raw / 10.0;

            default -> raw; // ???????轅붽틓??熬곥끇釉?? ????????癲?
        };
    }

    private void giveSoulReward(BossRegionType type, MonsterInstance inst, LivingEntity boss) {
        if (type == null || inst == null || boss == null)
            return;
        Map<UUID, Double> dmgMap = inst.getDamageByPlayer();
        if (dmgMap.isEmpty())
            return;

        Location deathLoc = boss.getLocation();
        World deathWorld = deathLoc.getWorld();
        if (deathWorld == null)
            return;

        double maxDistance = 100.0;
        double maxDistanceSq = maxDistance * maxDistance;

        /*
         *
         */
        Player winner = null;
        PlayerState ps = null;
        UUID winnerId = null;

        List<Map.Entry<UUID, Double>> sortedDamageList = new ArrayList<>(dmgMap.entrySet());
        sortedDamageList.sort((a, b) -> Double.compare(
                b.getValue() == null ? 0.0 : b.getValue(),
                a.getValue() == null ? 0.0 : a.getValue()));

        for (Map.Entry<UUID, Double> e : sortedDamageList) {
            UUID uuid = e.getKey();

            Player candidate = Bukkit.getPlayer(uuid);
            if (candidate == null || !candidate.isOnline())
                continue;

            if (!candidate.getWorld().equals(deathWorld))
                continue;

            if (candidate.getLocation().distanceSquared(deathLoc) > maxDistanceSq)
                continue;

            PlayerState candidateState = RPG_Server.getInstance()
                    .getPlayerStateManager()
                    .getState(uuid);
            if (candidateState == null)
                continue;

            winner = candidate;
            ps = candidateState;
            winnerId = uuid;
            break;
        }

        // ???곗뒭????鸚??轅붽틓??????? ?????쇨덧?筌먦렜逾????ㅼ뒧???????嚥??轅붽틓??????????쇨덧??
        if (winner == null || ps == null || winnerId == null)
            return;

        String statType = type.getSoulStat().name();
        int level = inst.getStats().getLevel();
        SoulReward reward = rollSoulReward(level, statType, ps);

        Player finalWinner = winner;
        UUID finalWinnerId = winnerId;
        UUID soulTrackId = null;
        if (RPG_Server.getInstance().getSecondJobQuestManager() != null) {
            soulTrackId = RPG_Server.getInstance().getSecondJobQuestManager()
                    .trackSoul(finalWinner, type, reward.appliedScaled, statType, reward.tierKo);
            updateTrackedSoulLocation(soulTrackId, boss.getLocation());
        }
        UUID thirdSoulTrackId = null;
        if (RPG_Server.getInstance().getThirdJobQuestManager() != null) {
            thirdSoulTrackId = RPG_Server.getInstance().getThirdJobQuestManager()
                    .trackSoul(finalWinner, type, reward.appliedScaled, statType, reward.tierKo);
            updateThirdTrackedSoulLocation(thirdSoulTrackId, boss.getLocation());
        }
        UUID finalSoulTrackId = soulTrackId;
        UUID finalThirdSoulTrackId = thirdSoulTrackId;

        if (RPG_Server.getInstance().getBossRewardDropManager() != null) {
            RPG_Server.getInstance().getBossRewardDropManager().rollFieldBossDrops(finalWinner, boss.getLocation(),
                    level, type.getBossTitleKo());
        }

        spawnSoulParticles(deathWorld, boss.getLocation(), winner, reward.tierKo, finalSoulTrackId,
                finalThirdSoulTrackId,
                () -> applyBossSoulReward(finalWinnerId, type, reward.appliedScaled, statType, reward.tierKo, level,
                        true));
    }

    public void applyBossSoulReward(UUID ownerUuid, BossRegionType type, int newScaled, String statType, String tierKo,
            int bossLevel, boolean notify) {
        if (ownerUuid == null || type == null || statType == null)
            return;

        Player online = Bukkit.getPlayer(ownerUuid);
        PlayerState state = online != null && online.isOnline()
                ? RPG_Server.getInstance().getPlayerStateManager().getState(ownerUuid)
                : RPG_Server.getInstance().getPlayerStateManager().getYmlManager().loadOrCreate(ownerUuid);
        if (state == null)
            return;

        state.getBossSoulStatTypeByRegion().put(type.name(), statType);
        int oldScaled = state.getBossSoulExtraAttack().getOrDefault(type.name(), 0);
        int appliedScaled = Math.max(oldScaled, newScaled);
        state.getBossSoulExtraAttack().put(type.name(), appliedScaled);

        if (online != null && online.isOnline()) {
            RPG_Server.getInstance().getPlayerStateManager().recalcAll(online);
            RPG_Server.getInstance().getPlayerStateManager().getYmlManager().save(online, state);

            if (notify) {
                online.sendMessage(buildSoulRewardMessage(type, statType, tierKo, newScaled, oldScaled));
                online.playSound(online.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 1.0f,
                        1.2f);
            }
            if (RPG_Server.getInstance().getQuestManager() != null) {
                RPG_Server.getInstance().getQuestManager().progress(
                        online,
                        org.y0x79min.rPG_Server.QuestManager.QuestAction.BOSS_SOUL_GAIN);
            }
            if (RPG_Server.getInstance().getDailyQuestManager() != null) {
                RPG_Server.getInstance().getDailyQuestManager().handleBossSoulGain(online, type, bossLevel);
            }
            if ("TOP".equals(tierKo)
                    && RPG_Server.getInstance().getPlayerStateManager().getAchievementManager() != null) {
                RPG_Server.getInstance().getPlayerStateManager().getAchievementManager().addProgressByKey(
                        online,
                        AchievementManager.PROGRESS_COMPLETE_SOUL,
                        1);
            }
            return;
        }

        RPG_Server.getInstance().getPlayerStateManager().getYmlManager().save(ownerUuid, state);
    }

    private String buildSoulRewardMessage(BossRegionType type, String statType, String tierKo, int newScaled,
            int oldScaled) {
        String tierColored = switch (tierKo) {
            case "MID" -> "\u00a7b\u00a7l\uc911\uae09";
            case "HIGH" -> "\u00a7a\u00a7l\uc0c1\uae09";
            case "TOP" -> "\u00a7e\u00a7l\ucd5c\uc0c1\uae09";
            default -> "\u00a7f\u00a7l\ud558\uae09";
        };

        if (oldScaled >= newScaled) {
            return "[Lv." + newScaled + "] " + tierColored + " \uc601\ud63c" + ChatColor.RESET
                    + "\uc744 \ud68d\ub4dd \ud588\uc9c0\ub9cc \uae30\uc874 \uc601\ud63c\ubcf4\ub2e4 \ub808\ubca8\uc774 \ub0ae\uc544 \ubb34\uc2dc \ub418\uc5c8\uc2b5\ub2c8\ub2e4. \n"
                    + type.getBossTitleKo() + " \u300e" + type.getSoulStat().ko() + "\u300f "
                    + String.format("%.1f", applySoulFormula(statType, oldScaled)) + " \uc720\uc9c0.";
        }

        return "[Lv." + newScaled + "] " + tierColored + " \uc601\ud63c" + ChatColor.RESET
                + "\uc744 \ud761\uc218\ud574\uc11c "
                + type.getBossTitleKo() + " \u300e" + type.getSoulStat().ko() + "\u300f \uac12\uc774 "
                + String.format("%.1f", applySoulFormula(statType, newScaled))
                + " \uc774(\uac00) \ub418\uc5c8\uc2b5\ub2c8\ub2e4.";
    }

    // ========== ????嚥??????살퓢???(?逆??ш퀕裕뼘??????밸븶?ⓥ뮧????鶯ㅺ동??????
    // ?????밸븶?⑥궡異???雅?퍔瑗?땟??쨨??????붺몭?⑸쨨???議????癲???????怨쀫탾?? ==========

    private void spawnSoulParticles(World w, Location from, Player to, String tierKo, UUID soulTrackId,
            UUID thirdSoulTrackId,
            Runnable onArrive) {
        Location base = from.getBlock().getLocation().add(0.5, 0.0, 0.5);
        Location current = base.clone();

        double targetUpY = base.getY() + 2.0;

        int riseTicks = 20; // 1??
        int waitTicks = 20; // 1??
        int chaseTicks = 40; // 2??

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (isSoulCaptured(soulTrackId) || isThirdSoulCaptured(thirdSoulTrackId)) {
                    cancel();
                    return;
                }
                if (!to.isOnline() || to.isDead() || !w.equals(to.getWorld())) {
                    finishTrackedSoul(soulTrackId);
                    finishThirdTrackedSoul(thirdSoulTrackId);
                    if (onArrive != null)
                        onArrive.run();
                    cancel();
                    return;
                }

                Location head = to.getLocation().add(0, 1.0, 0);

                if (tick < riseTicks) {
                    double t = (double) tick / (double) riseTicks;
                    double newY = base.getY() + (targetUpY - base.getY()) * t;
                    current.setX(base.getX());
                    current.setZ(base.getZ());
                    current.setY(newY);

                } else if (tick < riseTicks + waitTicks) {
                    current.setX(base.getX());
                    current.setZ(base.getZ());
                    current.setY(targetUpY);

                } else {
                    int phaseTick = tick - (riseTicks + waitTicks);

                    if (phaseTick > chaseTicks) {
                        spawnSoulCluster(w, head, tierKo);
                        finishTrackedSoul(soulTrackId);
                        finishThirdTrackedSoul(thirdSoulTrackId);
                        if (onArrive != null)
                            onArrive.run();
                        cancel();
                        return;
                    }

                    Vector dir = head.toVector().subtract(current.toVector());
                    double len = dir.length();

                    if (len < 0.25) {
                        spawnSoulCluster(w, head, tierKo);
                        finishTrackedSoul(soulTrackId);
                        finishThirdTrackedSoul(thirdSoulTrackId);
                        if (onArrive != null)
                            onArrive.run();
                        cancel();
                        return;
                    }

                    if (len > 0.0001) {
                        dir.normalize();
                        double remainingSteps = (double) (chaseTicks - phaseTick);
                        double stepLen = Math.max(0.1, len / remainingSteps);
                        current.add(dir.multiply(stepLen));
                    }
                }

                updateTrackedSoulLocation(soulTrackId, current);
                updateThirdTrackedSoulLocation(thirdSoulTrackId, current);
                spawnSoulCluster(w, current, tierKo);
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private boolean isSoulCaptured(UUID soulTrackId) {
        return soulTrackId != null
                && RPG_Server.getInstance().getSecondJobQuestManager() != null
                && RPG_Server.getInstance().getSecondJobQuestManager().isSoulCaptured(soulTrackId);
    }

    private boolean isThirdSoulCaptured(UUID soulTrackId) {
        return soulTrackId != null
                && RPG_Server.getInstance().getThirdJobQuestManager() != null
                && RPG_Server.getInstance().getThirdJobQuestManager().isSoulCaptured(soulTrackId);
    }

    private void updateTrackedSoulLocation(UUID soulTrackId, Location location) {
        if (soulTrackId == null || RPG_Server.getInstance().getSecondJobQuestManager() == null)
            return;
        RPG_Server.getInstance().getSecondJobQuestManager().updateSoulLocation(soulTrackId, location);
    }

    private void updateThirdTrackedSoulLocation(UUID soulTrackId, Location location) {
        if (soulTrackId == null || RPG_Server.getInstance().getThirdJobQuestManager() == null)
            return;
        RPG_Server.getInstance().getThirdJobQuestManager().updateSoulLocation(soulTrackId, location);
    }

    private void finishTrackedSoul(UUID soulTrackId) {
        if (soulTrackId == null || RPG_Server.getInstance().getSecondJobQuestManager() == null)
            return;
        RPG_Server.getInstance().getSecondJobQuestManager().finishSoulTracking(soulTrackId);
    }

    private void finishThirdTrackedSoul(UUID soulTrackId) {
        if (soulTrackId == null || RPG_Server.getInstance().getThirdJobQuestManager() == null)
            return;
        RPG_Server.getInstance().getThirdJobQuestManager().finishSoulTracking(soulTrackId);
    }

    private void spawnSoulCluster(World w, Location loc, String tierKo) {
        int whiteCount, aquaCount, orangeCount, redCount, GreenCount;

        switch (tierKo) {
            case "MID" -> {
                whiteCount = 5;
                aquaCount = 15;
                GreenCount = 0;
                orangeCount = 0;
                redCount = 0;
            }
            case "HIGH" -> {
                whiteCount = 3;
                aquaCount = 10;
                GreenCount = 20;
                orangeCount = 3;
                redCount = 0;
            }
            case "TOP" -> {
                whiteCount = 3;
                aquaCount = 5;
                GreenCount = 5;
                orangeCount = 15;
                redCount = 25;
            }
            default -> {
                whiteCount = 10;
                aquaCount = 0;
                GreenCount = 0;
                orangeCount = 0;
                redCount = 0;
            }
        }

        double spread = 0.25;

        if (whiteCount > 0)
            spawnColoredDust(w, loc, whiteCount, Color.fromRGB(255, 255, 255), spread);
        if (aquaCount > 0)
            spawnColoredDust(w, loc, aquaCount, Color.fromRGB(120, 220, 255), spread);
        if (orangeCount > 0)
            spawnColoredDust(w, loc, orangeCount, Color.fromRGB(255, 140, 0), spread);
        if (redCount > 0)
            spawnColoredDust(w, loc, redCount, Color.fromRGB(255, 0, 0), spread);
        if (GreenCount > 0)
            spawnColoredDust(w, loc, GreenCount, Color.fromRGB(20, 255, 20), spread);
    }

    private void spawnColoredDust(World w, Location loc, int count, Color color, double spread) {
        Particle.DustOptions dust = new Particle.DustOptions(color, 1.2f);
        w.spawnParticle(
                Particle.DUST,
                loc.getX(), loc.getY(), loc.getZ(),
                count,
                spread, spread, spread,
                0.0,
                dust,
                true);
    }

    public void updateBossHpBar(BossRegion region, MonsterInstance inst) {
        BossBar bar = region.getBossBar();
        if (bar == null)
            return;
        MonsterStats stats = inst.getStats();

        double ratio = stats.getCurrentHp() / stats.getMaxHp();
        if (ratio < 0)
            ratio = 0;
        if (ratio > 1)
            ratio = 1;

        String title = ChatColor.DARK_RED + "" + ChatColor.BOLD + "\uD83D\uDC51 "
                + regionTitle(region, stats.getLevel())
                + ChatColor.DARK_RED + " - "
                + ChatColor.GOLD + region.getType().getBossTitleKo();

        bar.setTitle(title);
        bar.setColor(BarColor.RED);
        bar.setStyle(BarStyle.SEGMENTED_10);
        bar.setProgress(ratio);
        bar.setVisible(true);
    }

    public Location findBossSpawnLocation(BossRegion region) {
        if (region == null || region.getWorld() == null || region.getCenter() == null)
            return null;

        Vector center = region.getCenter();
        return findNearbySafeBossSpawn(new Location(region.getWorld(), center.getX(), center.getY(), center.getZ()));
    }

    public Location findBossSpawnLocationNear(Location origin) {
        if (origin == null)
            return null;
        return findNearbySafeBossSpawn(origin);
    }

    private Location findNearbySafeBossSpawn(Location origin) {
        World world = origin.getWorld();
        if (world == null)
            return origin;

        int baseX = origin.getBlockX();
        int baseY = origin.getBlockY();
        int baseZ = origin.getBlockZ();

        Location best = null;
        double bestDistSq = Double.MAX_VALUE;

        for (int dy = -BOSS_SPAWN_SEARCH_Y; dy <= BOSS_SPAWN_SEARCH_Y; dy++) {
            for (int dx = -BOSS_SPAWN_SEARCH_RADIUS; dx <= BOSS_SPAWN_SEARCH_RADIUS; dx++) {
                for (int dz = -BOSS_SPAWN_SEARCH_RADIUS; dz <= BOSS_SPAWN_SEARCH_RADIUS; dz++) {
                    int x = baseX + dx;
                    int y = baseY + dy;
                    int z = baseZ + dz;

                    Location candidate = new Location(world, x + 0.5, y, z + 0.5);

                    if (!hasAirCube3x3x3(candidate))
                        continue;
                    if (!hasSolidFloor(candidate))
                        continue;

                    double distSq = candidate.distanceSquared(origin);
                    if (distSq < bestDistSq) {
                        bestDistSq = distSq;
                        best = candidate;
                    }
                }
            }
        }

        return best != null ? best : origin;
    }

    private boolean hasAirCube3x3x3(Location loc) {
        World world = loc.getWorld();
        if (world == null)
            return false;

        int baseX = loc.getBlockX();
        int baseY = loc.getBlockY();
        int baseZ = loc.getBlockZ();

        // ???????밸븶?????????????????3x3x3 ???????轅붽틓??????⒟?
        for (int ox = -1; ox <= 1; ox++) {
            for (int oy = 0; oy <= 2; oy++) {
                for (int oz = -1; oz <= 1; oz++) {
                    if (!world.getBlockAt(baseX + ox, baseY + oy, baseZ + oz).getType().isAir()) {
                        return false;
                    }
                }
            }
        }

        return true;
    }

    private boolean hasSolidFloor(Location loc) {
        World world = loc.getWorld();
        if (world == null)
            return false;

        int baseX = loc.getBlockX();
        int baseY = loc.getBlockY();
        int baseZ = loc.getBlockZ();

        // ?轅붽틓????彛????μ떝?띄몭??袁㏉떋???????밸븶?????????곗졋??????嚥?
        return world.getBlockAt(baseX, baseY - 1, baseZ).getType().isSolid();
    }

    // ========== ???ㅼ뒧????????????뚭퐶 / HP??==========
    private static final int BOSS_SPAWN_SEARCH_RADIUS = 20; // x,z ???????ш끽維뽳쭩???リ뎔嶺?
    private static final int BOSS_SPAWN_SEARCH_Y = 10; // ?????밸븶??????????ш끽維뽳쭩???リ뎔嶺?

    private void configureBossByRegion(BossRegion region, LivingEntity boss, MonsterInstance inst) {
        if (region == null)
            return;
        configureBossByType(region.getType(), boss, inst, true);
    }

    private void configureBossByType(BossRegionType type, LivingEntity boss, MonsterInstance inst,
            boolean includeRegionOnlySkills) {
        if (type == null || boss == null || inst == null)
            return;

        boss.setGlowing(true);
        addFieldBossGlowToAllBoards(boss);
        if (includeRegionOnlySkills) {
            inst.addSkill(new PathFailBlinkHealSkill(plugin));
        }

        if (type == BossRegionType.JUNGLE_PYRAMID && boss instanceof Creeper) {
            inst.addSkill(new MiniCreeperSummonSkill(plugin));
            inst.addSkill(new VineSpreadSkill(plugin));
        }

        if (type == BossRegionType.MINESHAFT && boss instanceof Zombie zombie) {
            EntityEquipment eq = zombie.getEquipment();

            inst.addSkill(new MineshaftPickaxeThrowSkill(plugin));
            inst.addSkill(new MineshaftRockfallSkill(plugin));

            if (eq != null) {
                ItemStack helmet = new ItemStack(Material.LEATHER_HELMET);
                LeatherArmorMeta meta = (LeatherArmorMeta) helmet.getItemMeta();
                if (meta != null) {
                    meta.setColor(Color.YELLOW);
                    helmet.setItemMeta(meta);
                }

                eq.setHelmet(helmet);
                eq.setItemInMainHand(new ItemStack(Material.IRON_PICKAXE));
                eq.setHelmetDropChance(0.0f);
                eq.setItemInMainHandDropChance(0.0f);
            }
        }

        if (type == BossRegionType.SWAMP_HUT && boss instanceof Witch) {
            inst.addSkill(new WitchGlowSquidSummonSkill(plugin));
            inst.addSkill(new WitchGlowSquidHealSkill(plugin));
            inst.addSkill(new WitchFrogSummonSkill(plugin));
        }

        if (type == BossRegionType.RUINED_PORTAL && boss instanceof Enderman) {
            inst.addSkill(new EndermanLaserBeamSkill(plugin));
            inst.addSkill(new EndermanEndermiteTrapSkill(plugin));
        }

        if (type == BossRegionType.PILLAGER_OUTPOST && boss instanceof Vindicator) {
            inst.addSkill(new VindicatorRavagerChargeSkill(plugin));
            inst.addSkill(new VindicatorCrossbowVolleySkill(plugin));
        }

        if (type == BossRegionType.MANSION && boss instanceof Evoker) {
            inst.addSkill(new EvokerBlueFlameSpinSkill(plugin));
            inst.addSkill(new EvokerBlueFlamePillarSkill(plugin));
        }

        if (type == BossRegionType.MINESHAFT_MESA && boss instanceof Skeleton skeleton) {
            equipYellowLeatherHelmet(skeleton);
            inst.addSkill(new SkeletonTntArrowSkill(plugin));
            inst.addSkill(new SkeletonBombDeliverySkill(plugin));
        }

        if (type == BossRegionType.IGLOO && boss instanceof PolarBear) {
            inst.addSkill(new PolarBearThunderFieldSkill(plugin));
            inst.addSkill(new PolarBearGlacialPounceSkill(plugin));
        }

        if (type == BossRegionType.MONUMENT && boss instanceof Guardian) {
            inst.addSkill(new GuardianPrismBeamSkill(plugin));
            inst.addSkill(new GuardianPufferVolleySkill(plugin));
        }

        if ((type == BossRegionType.OCEAN_RUIN || type == BossRegionType.SHIPWRECK)
                && boss instanceof Drowned drowned) {
            EntityEquipment eq = drowned.getEquipment();

            inst.addSkill(new DrownedTriTridentVolleySkill(plugin));
            inst.addSkill(new DrownedWaterTornadoSkill(plugin));

            if (eq != null) {
                ItemStack tridentMain = new ItemStack(Material.TRIDENT);
                ItemStack tridentOff = new ItemStack(Material.TRIDENT);

                eq.setItemInMainHand(tridentMain);
                eq.setItemInOffHand(tridentOff);
                eq.setItemInMainHandDropChance(0.0f);
                eq.setItemInOffHandDropChance(0.0f);
            }
        }

        if (type == BossRegionType.VILLAGE && boss instanceof IronGolem) {
            inst.addSkill(new IronGolemMeteorIngotSkill(plugin));
            inst.addSkill(new IronGolemBurrowShockwaveSkill(plugin));
        }

        if (type == BossRegionType.DESERT_PYRAMID && boss instanceof Husk) {
            inst.addSkill(new HuskSandstormSkill(plugin));
            inst.addSkill(new HuskChainBindSkill(plugin));
        }

        if (type == BossRegionType.STRONGHOLD && boss instanceof Silverfish silverfish) {
            inst.addSkill(new StrongholdSilverfishBurrowBurstSkill(plugin));
            inst.addSkill(new StrongholdSilverfishSpineStormSkill(plugin));

            if (silverfish.getAttribute(Attribute.SCALE) != null) {
                silverfish.getAttribute(Attribute.SCALE).setBaseValue(1.5);
            }
        }

        if (type == BossRegionType.TRAIL_RUINS && boss instanceof SkeletonHorse horse) {
            inst.addSkill(new TrailRuinsRushSkill(plugin));
            inst.addSkill(new TrailRuinsDustHoovesSkill(plugin));
            inst.addSkill(new TrailRuinsPhantomCavalrySkill(plugin));

            horse.setTamed(false);
            horse.setDomestication(0);
            horse.setJumpStrength(0.7);
        }

        if (type == BossRegionType.TRIAL_CHAMBERS && boss instanceof Creaking) {
            inst.addSkill(new CreakingShadowEncirclementSkill(plugin));
            inst.addSkill(new CreakingReactiveStepSkill(plugin));
            inst.addSkill(new CreakingEyeblossomSnareSkill(plugin));
        }

        configureNetherBossByType(type, boss, inst);
    }

    private void equipYellowLeatherHelmet(LivingEntity living) {
        EntityEquipment eq = living.getEquipment();
        if (eq == null) {
            return;
        }
        ItemStack helmet = new ItemStack(Material.LEATHER_HELMET);
        LeatherArmorMeta meta = (LeatherArmorMeta) helmet.getItemMeta();
        if (meta != null) {
            meta.setColor(Color.YELLOW);
            helmet.setItemMeta(meta);
        }
        eq.setHelmet(helmet);
        eq.setHelmetDropChance(0.0f);
    }

    private void configureNetherBossByRegion(BossRegion region, LivingEntity boss, MonsterInstance inst) {
        if (region == null) {
            return;
        }
        configureNetherBossByType(region.getType(), boss, inst);
    }

    private void configureNetherBossByType(BossRegionType type, LivingEntity boss, MonsterInstance inst) {
        if (type == null || boss == null || inst == null) {
            return;
        }

        if (type == BossRegionType.NETHER_FOSSIL && boss instanceof WitherSkeleton skeleton) {
            inst.addSkill(new WitherSkeletonSoulBarrageSkill(plugin));
            inst.addSkill(new WitherSkeletonSpinSlashSkill(plugin));
            EntityEquipment eq = skeleton.getEquipment();
            if (eq != null) {
                eq.setItemInMainHand(new ItemStack(Material.STONE_SWORD));
                eq.setItemInMainHandDropChance(0.0f);
            }
            return;
        }

        if (type == BossRegionType.BASTION_REMNANT && boss instanceof PiglinBrute piglin) {
            inst.addSkill(new PiglinBruteGoldRainSkill(plugin));
            inst.addSkill(new PiglinBruteAxeSmashSkill(plugin));
            EntityEquipment eq = piglin.getEquipment();
            if (eq != null) {
                eq.setItemInMainHand(new ItemStack(Material.GOLDEN_AXE));
                eq.setItemInMainHandDropChance(0.0f);
            }
            return;
        }

        if (type == BossRegionType.NETHER_FORTRESS && boss instanceof Blaze) {
            inst.addSkill(new BlazeFlamePillarSkill(plugin));
            return;
        }

        if (type == BossRegionType.RUINED_PORTAL_NETHER && boss instanceof Hoglin) {
            inst.addSkill(new HoglinReturnChargeSkill(plugin));
        }
    }

    public void spawnBoss(BossRegion region) {
        World w = region.getWorld();
        Vector c = region.getCenter();

        if (!region.isEmpty()) {
            retainActiveRegionChunks(region);
        }

        Location baseLoc = new Location(w, c.getX(), c.getY(), c.getZ());
        Location spawnLoc = findNearbySafeBossSpawn(baseLoc);

        int level = calcRegionLevel(region);

        LivingEntity boss = (LivingEntity) w.spawnEntity(
                spawnLoc,
                region.getType().getDefaultBossType(),
                CreatureSpawnEvent.SpawnReason.CUSTOM,
                e -> {
                    if (e instanceof LivingEntity le) {
                        le.getPersistentDataContainer().set(
                                new NamespacedKey(plugin, "mob_is_boss"),
                                PersistentDataType.BYTE,
                                (byte) 1);
                    }
                });

        configureBossPersistence(boss);
        MonsterInstance inst = monsterManager.getInstance(boss);
        if (inst == null)
            return;
        MonsterStats stats = inst.getStats();
        boss.setGlowing(true);
        addFieldBossGlowToAllBoards(boss);

        inst.addSkill(new PathFailBlinkHealSkill(plugin));

        // ???????
        if (region.getType() == BossRegionType.JUNGLE_PYRAMID && boss instanceof Creeper creeper) {
            inst.addSkill(new MiniCreeperSummonSkill(plugin));
            inst.addSkill(new VineSpreadSkill(plugin));
        }

        // ????????堉?????????ㅼ뒧????????
        if (region.getType() == BossRegionType.MINESHAFT && boss instanceof Zombie zombie) {
            EntityEquipment eq = zombie.getEquipment();

            inst.addSkill(new MineshaftPickaxeThrowSkill(plugin));
            inst.addSkill(new MineshaftRockfallSkill(plugin));

            if (eq != null) {
                ItemStack helmet = new ItemStack(Material.LEATHER_HELMET);
                LeatherArmorMeta meta = (LeatherArmorMeta) helmet.getItemMeta();
                if (meta != null) {
                    meta.setColor(Color.YELLOW);
                    helmet.setItemMeta(meta);
                }

                eq.setHelmet(helmet);
                eq.setItemInMainHand(new ItemStack(Material.IRON_PICKAXE));

                eq.setHelmetDropChance(0.0f);
                eq.setItemInMainHandDropChance(0.0f);
            }
        }

        // ?轅붽틓????
        if (region.getType() == BossRegionType.SWAMP_HUT && boss instanceof Witch witch) {
            inst.addSkill(new WitchGlowSquidSummonSkill(plugin));
            inst.addSkill(new WitchGlowSquidHealSkill(plugin));
            inst.addSkill(new WitchFrogSummonSkill(plugin));
        }
        // ????거?????
        if (region.getType() == BossRegionType.RUINED_PORTAL && boss instanceof Enderman enderman) {
            inst.addSkill(new EndermanLaserBeamSkill(plugin));
            inst.addSkill(new EndermanEndermiteTrapSkill(plugin));
        }

        // ??????
        if (region.getType() == BossRegionType.PILLAGER_OUTPOST && boss instanceof Vindicator vindicator) {
            inst.addSkill(new VindicatorRavagerChargeSkill(plugin));
            inst.addSkill(new VindicatorCrossbowVolleySkill(plugin));
        }

        // ??????
        if (region.getType() == BossRegionType.MANSION && boss instanceof Evoker evoker) {
            inst.addSkill(new EvokerBlueFlameSpinSkill(plugin));
            inst.addSkill(new EvokerBlueFlamePillarSkill(plugin));
        }

        // ????筌뤾쑴二?????용∥彛?
        if (region.getType() == BossRegionType.MINESHAFT_MESA && boss instanceof Skeleton skeleton) {
            equipYellowLeatherHelmet(skeleton);
            inst.addSkill(new SkeletonTntArrowSkill(plugin));
            inst.addSkill(new SkeletonBombDeliverySkill(plugin));
        }

        // ????筌뤾쑴二?????용∥彛?
        if (region.getType() == BossRegionType.IGLOO && boss instanceof PolarBear polarBear) {
            inst.addSkill(new PolarBearThunderFieldSkill(plugin));
            inst.addSkill(new PolarBearGlacialPounceSkill(plugin));
        }

        // ???ル봿??????거???
        if (region.getType() == BossRegionType.MONUMENT && boss instanceof Guardian guardian) {
            inst.addSkill(new GuardianPrismBeamSkill(plugin));
            inst.addSkill(new GuardianPufferVolleySkill(plugin));
        }
        // ??癲ル슢캉???????
        if (region.getType() == BossRegionType.OCEAN_RUIN && boss instanceof Drowned drowned) {
            EntityEquipment eq = drowned.getEquipment();

            inst.addSkill(new DrownedTriTridentVolleySkill(plugin));
            inst.addSkill(new DrownedWaterTornadoSkill(plugin));

            if (eq != null) {
                ItemStack tridentMain = new ItemStack(Material.TRIDENT);
                ItemStack tridentOff = new ItemStack(Material.TRIDENT);

                eq.setItemInMainHand(tridentMain);
                eq.setItemInOffHand(tridentOff);

                eq.setItemInMainHandDropChance(0.0f);
                eq.setItemInOffHandDropChance(0.0f);
            }
        }

        // ??癲ル슢캉???????
        if (region.getType() == BossRegionType.SHIPWRECK && boss instanceof Drowned drowned) {
            EntityEquipment eq = drowned.getEquipment();

            inst.addSkill(new DrownedTriTridentVolleySkill(plugin));
            inst.addSkill(new DrownedWaterTornadoSkill(plugin));

            if (eq != null) {
                ItemStack tridentMain = new ItemStack(Material.TRIDENT);
                ItemStack tridentOff = new ItemStack(Material.TRIDENT);

                eq.setItemInMainHand(tridentMain);
                eq.setItemInOffHand(tridentOff);

                eq.setItemInMainHandDropChance(0.0f);
                eq.setItemInOffHandDropChance(0.0f);
            }
        }

        // ?轅붽틓??影袁る젺???
        if (region.getType() == BossRegionType.VILLAGE && boss instanceof IronGolem ironGolem) {
            inst.addSkill(new IronGolemMeteorIngotSkill(plugin));
            inst.addSkill(new IronGolemBurrowShockwaveSkill(plugin));
        }

        // 허스크
        if (region.getType() == BossRegionType.DESERT_PYRAMID && boss instanceof Husk ironGolem) {
            inst.addSkill(new HuskSandstormSkill(plugin));
            inst.addSkill(new HuskChainBindSkill(plugin));
        }
        // ??????깅렰?黎????????ㅼ뒧????????????ш낄援??
        if (region.getType() == BossRegionType.STRONGHOLD && boss instanceof Silverfish silverfish) {
            inst.addSkill(new StrongholdSilverfishBurrowBurstSkill(plugin));
            inst.addSkill(new StrongholdSilverfishSpineStormSkill(plugin));

            // ?????⑤９???嚥싲갭큔?댁빢彛?5??????
            if (silverfish.getAttribute(Attribute.SCALE) != null) {
                silverfish.getAttribute(Attribute.SCALE).setBaseValue(2.5);
            }
        }

        // ????거????????댟?????ㅼ뒧????
        if (region.getType() == BossRegionType.TRAIL_RUINS && boss instanceof SkeletonHorse horse) {
            inst.addSkill(new TrailRuinsRushSkill(plugin));
            inst.addSkill(new TrailRuinsDustHoovesSkill(plugin));
            inst.addSkill(new TrailRuinsPhantomCavalrySkill(plugin));

            horse.setTamed(false);
            horse.setDomestication(0);
            horse.setJumpStrength(0.7);
        }

        // ?????
        if (region.getType() == BossRegionType.TRIAL_CHAMBERS && boss instanceof Creaking creaking) {
            inst.addSkill(new CreakingShadowEncirclementSkill(plugin));
            inst.addSkill(new CreakingReactiveStepSkill(plugin));
            inst.addSkill(new CreakingEyeblossomSnareSkill(plugin));
        }

        configureNetherBossByRegion(region, boss, inst);
        MonsterNameUtil.updateHpBar(boss, stats);

        region.setBossUuid(boss.getUniqueId());
        region.setBossLevel(level);
        region.setLastDeathTick(-1L);
        region.setLastDeathMillis(-1L);
        region.setPersistedBossAlive(true);
        region.setPersistedBossCurrentHp(stats.getCurrentHp());
        region.setPersistedBossMaxHp(stats.getMaxHp());
        region.setEmptyResetDeadlineMillis(-1L);

        updateBossHpBar(region, inst);
        saveRegionsToFile();
    }

    public LivingEntity spawnManualFieldBoss(Location origin, BossRegionType type, int level) {
        if (origin == null || origin.getWorld() == null || type == null)
            return null;

        int fixedLevel = Math.max(1, level);
        World world = origin.getWorld();
        Location spawnLoc = findNearbySafeBossSpawn(origin);

        LivingEntity boss = (LivingEntity) world.spawnEntity(
                spawnLoc,
                type.getDefaultBossType(),
                CreatureSpawnEvent.SpawnReason.CUSTOM,
                e -> {
                    if (e instanceof LivingEntity le) {
                        le.getPersistentDataContainer().set(
                                new NamespacedKey(plugin, "mob_is_boss"),
                                PersistentDataType.BYTE,
                                (byte) 1);
                    }
                });

        configureBossPersistence(boss);

        MonsterInstance oldInst = monsterManager.getInstance(boss);
        if (oldInst != null) {
            monsterManager.removeInstance(boss);
        }

        MonsterInstance inst = mobSpawner.setupMonster(boss, fixedLevel, true);
        if (inst == null) {
            boss.remove();
            return null;
        }

        configureBossByType(type, boss, inst, false);
        MonsterNameUtil.updateHpBar(boss, inst.getStats());
        manualFieldBosses.put(boss.getUniqueId(), new ManualFieldBoss(type));
        return boss;
    }

    public void shutdown() {
        cleanupManualFieldBosses();
        saveRegionsToFile();

        for (BossRegion region : regions.values()) {
            int taskId = region.getEmptyResetTaskId();
            if (taskId != -1) {
                Bukkit.getScheduler().cancelTask(taskId);
                region.setEmptyResetTaskId(-1);
            }

            LivingEntity boss = region.getBossEntity();
            if (boss != null && boss.isValid()) {
                MonsterInstance inst = monsterManager.getInstance(boss);
                cleanupMonsterSkills(inst);
                monsterManager.removeInstance(boss);
            }

            BossBar bar = region.getBossBar();
            if (bar != null) {
                bar.removeAll();
                bar.setVisible(false);
            }
        }
        releaseAllActiveRegionChunks();
    }

    public void resetForWeeklyReset() {
        cleanupManualFieldBosses();
        for (BossRegion region : regions.values()) {
            int taskId = region.getEmptyResetTaskId();
            if (taskId != -1) {
                Bukkit.getScheduler().cancelTask(taskId);
                region.setEmptyResetTaskId(-1);
            }

            LivingEntity boss = region.getBossEntity();
            if (boss != null && boss.isValid()) {
                MonsterInstance inst = monsterManager.getInstance(boss);
                cleanupMonsterSkills(inst);
                monsterManager.removeInstance(boss);
                boss.remove();
            }

            BossBar bar = region.getBossBar();
            if (bar != null) {
                bar.removeAll();
                bar.setVisible(false);
            }
        }

        releaseAllActiveRegionChunks();
        regions.clear();
        regionsByWorld.clear();
        saveEmptyStore();
    }

    private void cleanupManualFieldBosses() {
        for (UUID bossId : new ArrayList<>(manualFieldBosses.keySet())) {
            Entity entity = Bukkit.getEntity(bossId);
            if (entity instanceof LivingEntity boss) {
                MonsterInstance inst = monsterManager.getInstance(boss);
                cleanupMonsterSkills(inst);
                monsterManager.removeInstance(boss);
                boss.remove();
            }
            manualFieldBosses.remove(bossId);
        }
    }

    private void saveEmptyStore() {
        if (storeFile.getParentFile() != null) {
            storeFile.getParentFile().mkdirs();
        }

        FileConfiguration cfg = new YamlConfiguration();
        try {
            cfg.save(storeFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("[BossRegion] boss_regions.yml ?逆???⑸걦????????怨뚯댅: " + ex.getMessage());
        }
    }

    public Set<BossRegion> getRegionsByLocation(Location loc) {
        Set<BossRegion> result = new HashSet<>();

        if (loc == null || loc.getWorld() == null)
            return result;

        World world = loc.getWorld();
        UUID worldId = world.getUID();

        List<BossRegion> list = regionsByWorld.get(worldId);
        if (list == null)
            return result;

        for (BossRegion region : list) {
            if (region.contains(loc)) {
                result.add(region);
            }
        }

        return result;
    }

}
