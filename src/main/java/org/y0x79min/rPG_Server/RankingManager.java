package org.y0x79min.rPG_Server;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerArmorStandManipulateEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.EulerAngle;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.y0x79min.rPG_Server.mining.MiningWorldManager;

import java.io.File;
import java.io.IOException;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class RankingManager implements CommandExecutor, TabCompleter, Listener {
    private static final String ADMIN_PERMISSION = "rpg.admin.ranking";
    private static final String EXCLUDED_RANKING_PLAYER_NAME = "y0x79min";
    private static final String TAG_RANKING_PREFIX = "ranking_";
    private static final String PART_AVATAR = "dummy";
    private static final String PART_TEXT = "text";
    private static final String PART_FISH = "fish";
    public static final String TITLE_FISHING = "fishing";
    public static final String TITLE_TOWER = "tower";
    public static final String TITLE_BOSS = "boss";

    private static final DateTimeFormatter RESET_KEY_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final Pattern NUMBER_PATTERN = Pattern.compile("(\\d+)");

    private final RPG_Server plugin;
    private final File file;
    private final YamlConfiguration yml;

    private final Map<String, Map<UUID, RankingEntry>> scoreByTitle = new ConcurrentHashMap<>();
    private final Map<String, List<RankingEntry>> sortedCache = new ConcurrentHashMap<>();
    private final Map<String, Map<Integer, DisplayBundle>> activeDisplays = new ConcurrentHashMap<>();

    public RankingManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "ranking.yml");
        this.yml = YamlConfiguration.loadConfiguration(file);
    }

    public void enable() {
        loadFromYml();
        Bukkit.getPluginManager().registerEvents(this, plugin);
        syncAllDisplaysFromConfig();
        Bukkit.getScheduler().runTaskTimer(plugin, this::tickWeeklyReset, 20L * 10L, 20L * 60L);
    }

    public void disable() {
        cancelAllDisplayTasksOnly();
        activeDisplays.clear();
        sortedCache.clear();
        scoreByTitle.clear();
        saveAll();
    }

    public void addScore(UUID uuid, String title, double score) {
        addScore(uuid, title, score, null);
    }

    public void addScoreAt(UUID uuid, String title, double score, long updatedAt) {
        addScore(uuid, title, score, null, updatedAt);
    }

    public String getFishRank(UUID uuid) {
        String normalizedTitle = normalizeTitle(TITLE_FISHING);
        Map<UUID, RankingEntry> table = scoreByTitle.computeIfAbsent(normalizedTitle, k -> new ConcurrentHashMap<>());
        RankingEntry current = table.get(uuid);
        if (current == null) return "없음";

        FishingExtraData fd = (FishingExtraData) current.extraData;
        return "§f[" + FishingSystemManager.setRankColor(fd.rank()) + "§f] §c" + fd.sizeCm() + "cm";
    }

    public String getTowerRank(UUID uuid) {
        String normalizedTitle = normalizeTitle(TITLE_TOWER);
        Map<UUID, RankingEntry> table = scoreByTitle.computeIfAbsent(normalizedTitle, k -> new ConcurrentHashMap<>());
        RankingEntry current = table.get(uuid);
        if (current == null) return "없음";

        TowerExtraData fd = (TowerExtraData) current.extraData;
        return "§c§l" + fd.floor + "§f층 / 남은시간 §b" + fd.clearTimeText();
    }
    public void addScore(UUID uuid, String title, double score, RankingExtraData extraData) {
        addScore(uuid, title, score, extraData, System.currentTimeMillis());
    }

    private void addScore(UUID uuid, String title, double score, RankingExtraData extraData, long updatedAt) {
        String normalizedTitle = normalizeTitle(title);
        if (isExcludedRankingPlayer(uuid)) {
            Map<UUID, RankingEntry> table = scoreByTitle.get(normalizedTitle);
            if (table != null && table.remove(uuid) != null) {
                rebuildCache(normalizedTitle);
                saveTitle(normalizedTitle);
                respawnTitleDisplays(normalizedTitle);
            }
            return;
        }

        Map<UUID, RankingEntry> table = scoreByTitle.computeIfAbsent(normalizedTitle, k -> new ConcurrentHashMap<>());
        RankingEntry current = table.get(uuid);

        if (current == null || score > current.score()) {
            if (TITLE_TOWER.equals(normalizedTitle)) {
                Player p = Bukkit.getPlayer(uuid);
                if (p != null && extraData instanceof TowerExtraData te) {
                    p.sendTitle(
                            "§f§l" + te.floor + "§e층  §c§l Clear",
                            "§eRemain Time: §f§l" + te.clearTimeText() + "§e §4개인 주간 랭킹 갱신!",
                            5, 40, 10
                    );
                }
            }

            table.put(uuid, new RankingEntry(uuid, score, updatedAt, extraData));
            rebuildCache(normalizedTitle);
            saveTitle(normalizedTitle);
            respawnTitleDisplays(normalizedTitle);
        }
    }
    private void saveAll() {
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().warning("ranking.yml 저장 실패: " + e.getMessage());
        }
    }
    public int getPlayerRank(String title, UUID uuid) {
        return findRank(getSorted(title), uuid);
    }

    public int getPlayerTopPercent(String title, UUID uuid) {
        List<RankingEntry> sorted = getSorted(title);
        int rank = findRank(sorted, uuid);
        return calcTopPercent(rank, sorted.size());
    }

    public String getPlayerRankOrPercentText(String title, UUID uuid) {
        int rank = getPlayerRank(title, uuid);
        if (rank >= 1 && rank <= 3) return rank + "등";
        return getPercentTierText(getPlayerTopPercent(title, uuid));
    }

    private String getPercentTierText(int topPercent) {
        if (topPercent <= 9) return "상위 1~9%";
        if (topPercent <= 29) return "상위 10~29%";
        if (topPercent <= 59) return "상위 30~59%";
        if (topPercent <= 79) return "상위 60~79%";
        return "상위 80~100%";
    }

    public String getRewardDisplayText(String title, UUID uuid) {
        String normalizedTitle = normalizeTitle(title);
        int rank = getPlayerRank(normalizedTitle, uuid);
        int topPercent = getPlayerTopPercent(normalizedTitle, uuid);
        return getExpectedRewardText(normalizedTitle, rank, topPercent);
    }

    public String getAllRewardInfoText(String title) {
        String normalizedTitle = normalizeTitle(title);
        List<String> out = new ArrayList<>();

        for (int rank = 1; rank <= 3; rank++) {
            out.add(rank + "등: " + getRewardPackage(normalizedTitle, rank, calcTopPercent(rank, 100)).displayText());
        }

        out.add("상위 1~9%: " + getRewardPackage(normalizedTitle, 999, 9).displayText());
        out.add("상위 10~29%: " + getRewardPackage(normalizedTitle, 999, 29).displayText());
        out.add("상위 30~59%: " + getRewardPackage(normalizedTitle, 999, 59).displayText());
        out.add("상위 60~79%: " + getRewardPackage(normalizedTitle, 999, 79).displayText());
        out.add("상위 80~100%: " + getRewardPackage(normalizedTitle, 999, 100).displayText());

        return String.join("\n", out);
    }
    public boolean spawnDisplayAtPlayerPose(Player player, String title, int rank) {
        if (rank < 1) {
            player.sendMessage("§c순위는 1 이상이어야 합니다.");
            return false;
        }

        String normalizedTitle = normalizeTitle(title);
        Location base = player.getLocation().clone();
        saveDisplayLocation(normalizedTitle, rank, base);

        List<RankingEntry> sorted = getSorted(normalizedTitle);
        RankingEntry entry = rank <= sorted.size() ? sorted.get(rank - 1) : null;
        respawnSingleDisplay(normalizedTitle, rank, entry, base);
        saveAll();
        return true;
    }

    private void tickWeeklyReset() {
        MiningWorldManager mining = RPG_Server.getInstance().getMiningWorldManager();
        if (mining == null) return;

        ZonedDateTime currentResetAnchor = mining.getCurrentWorldTime();
        if (currentResetAnchor == null) return;

        String currentKey = RESET_KEY_FORMAT.format(currentResetAnchor.toLocalDateTime());
        String lastProcessed = yml.getString("meta.last_processed_reset", "");
        if (currentKey.equals(lastProcessed)) return;

        processWeeklyReset();
        yml.set("meta.last_processed_reset", currentKey);
        saveAll();
    }

    public void checkWeeklyResetNow() {
        tickWeeklyReset();
    }

    private void processWeeklyReset() {
        yml.set("history", null);

        boolean hadAnyEntry = false;

        for (String title : new ArrayList<>(scoreByTitle.keySet())) {
            Map<UUID, RankingEntry> table = scoreByTitle.getOrDefault(title, Map.of());

            for (Map.Entry<UUID, RankingEntry> mapEntry : table.entrySet()) {
                UUID uuid = mapEntry.getKey();
                RankingEntry e = mapEntry.getValue();

                String root = "history." + title + "." + uuid;
                yml.set(root + ".score", e.score());
                yml.set(root + ".updated_at", e.updatedAt());
                yml.set(root + ".claimed", false);
                saveExtraData(root + ".extra", e.extraData());

                hadAnyEntry = true;
            }

            scoreByTitle.put(title, new ConcurrentHashMap<>());
            sortedCache.put(title, new ArrayList<>());
            yml.set("scores." + title, null);
            respawnTitleDisplays(title);
        }

        saveAll();

        if (RPG_Server.getInstance().getBossRegionManager() != null) {
            RPG_Server.getInstance().getBossRegionManager().resetForWeeklyReset();
        }

        if (hadAnyEntry) {
            Bukkit.broadcastMessage("§6[랭킹] §f주간 기록이 초기화되었습니다.");
        } else {
            Bukkit.broadcastMessage("§6[랭킹] §f주간 기록이 초기화되었습니다.");
        }
    }

    private void syncAllDisplaysFromConfig() {
        ConfigurationSection sec = yml.getConfigurationSection("display");
        if (sec == null) return;

        for (String titleRaw : sec.getKeys(false)) {
            String title = normalizeTitle(titleRaw);
            ConfigurationSection rankSec = sec.getConfigurationSection(titleRaw + ".ranks");
            if (rankSec == null) continue;

            for (String rankRaw : rankSec.getKeys(false)) {
                int rank;
                try {
                    rank = Integer.parseInt(rankRaw);
                } catch (NumberFormatException ex) {
                    continue;
                }

                Location loc = readLocation(rankSec.getConfigurationSection(rankRaw + ".location"));
                if (loc == null) continue;

                List<RankingEntry> sorted = getSorted(title);
                RankingEntry entry = (rank >= 1 && rank <= sorted.size()) ? sorted.get(rank - 1) : null;
                respawnSingleDisplay(title, rank, entry, loc);
                Bukkit.getScheduler().runTaskLater(plugin, () -> respawnSingleDisplay(title, rank, entry, loc), 20L);
            }
        }
    }

    private void respawnTitleDisplays(String title) {
        String normalizedTitle = normalizeTitle(title);
        ConfigurationSection rankSec = yml.getConfigurationSection("display." + normalizedTitle + ".ranks");
        if (rankSec == null) return;

        List<RankingEntry> sorted = getSorted(normalizedTitle);
        for (String rankRaw : rankSec.getKeys(false)) {
            int rank;
            try {
                rank = Integer.parseInt(rankRaw);
            } catch (NumberFormatException ex) {
                continue;
            }

            Location loc = readLocation(rankSec.getConfigurationSection(rankRaw + ".location"));
            if (loc == null) continue;

            RankingEntry entry = (rank >= 1 && rank <= sorted.size()) ? sorted.get(rank - 1) : null;
            respawnSingleDisplay(normalizedTitle, rank, entry, loc);
        }
    }

    private void respawnSingleDisplay(String title, int rank, RankingEntry entry, Location loc) {
        String normalizedTitle = normalizeTitle(title);
        World world = loc.getWorld();
        if (world == null) return;

        DisplayBundle bundle = new DisplayBundle();

        ArmorStand avatar = getOrCreateAvatar(world, normalizedTitle, rank, loc);
        bundle.main = avatar.getUniqueId();

        clearStandEquipmentAndPose(avatar);
        lockArmorStand(avatar);
        applyBaseAvatarSettings(avatar);
        avatar.teleport(loc);
        avatar.setRotation(loc.getYaw(), loc.getPitch());

        if (entry == null) {
            resetAvatar(avatar);
            syncEmptyDisplay(normalizedTitle, rank, loc, avatar, bundle);
            activeDisplays.computeIfAbsent(normalizedTitle, t -> new HashMap<>()).put(rank, bundle);
            return;
        }

        applyFilledAvatar(avatar, entry, rank);
        if (TITLE_FISHING.equals(normalizedTitle)) {
            syncFishingDisplay(world, loc, avatar, entry, rank, bundle);
        } else if (TITLE_TOWER.equals(normalizedTitle)) {
            syncTowerDisplay(world, loc, avatar, entry, rank, bundle);
        } else if (TITLE_BOSS.equals(normalizedTitle)) {
            syncBossDisplay(world, loc, avatar, entry, rank, bundle);
        } else {
            syncDefaultDisplay(world, loc, avatar, entry, rank, bundle);
        }

        activeDisplays.computeIfAbsent(normalizedTitle, t -> new HashMap<>()).put(rank, bundle);
    }

    private void applyBaseAvatarSettings(ArmorStand stand) {
        stand.setGravity(false);
        stand.setArms(true);
        stand.setBasePlate(false);
        stand.setCollidable(false);
        stand.setPersistent(true);
        stand.setCanPickupItems(false);
        stand.setInvulnerable(true);
        stand.setSilent(true);
        stand.setMarker(false);
        stand.setAI(false);
    }

    private void resetAvatar(ArmorStand stand) {
        stand.setVisible(false);
        stand.setCustomNameVisible(false);
        stand.customName(Component.empty());
        clearStandEquipmentAndPose(stand);
    }

    private void applyFilledAvatar(ArmorStand stand, RankingEntry entry, int rank) {
        stand.setVisible(true);
        applyRankArmor(stand, rank);

        String name = resolvePlayerName(entry.uuid());
        stand.customName(LegacyComponentSerializer.legacySection().deserialize("§e#" + rank + " §f" + name));
        stand.setCustomNameVisible(true);
        stand.getEquipment().setHelmet(createPlayerHead(entry.uuid()));
    }

    private void syncEmptyDisplay(String title, int rank, Location loc, ArmorStand avatar, DisplayBundle bundle) {
        World world = loc.getWorld();
        if (world == null) return;

        if (TITLE_FISHING.equals(title)) {
            applyFishingRaisedPose(avatar);
            TextDisplay text = getOrCreateText(world, title, rank, loc);
            applyText(text, getTextLocation(loc), avatar, "", false);
            bundle.extra.add(text.getUniqueId());

            TropicalFish fish = getOrCreateFish(world, title, rank, loc);
            applyHiddenFish(fish, getFishLocation(loc));
            bundle.extra.add(fish.getUniqueId());
            return;
        }

        avatar.setRightArmPose(new EulerAngle(Math.toRadians(180), 0, 100));
        avatar.setLeftArmPose(new EulerAngle(Math.toRadians(0), 0, 0));

        TextDisplay text = getOrCreateText(world, title, rank, loc);
        applyText(text, getTextLocation(loc), avatar, "", false);
        bundle.extra.add(text.getUniqueId());
    }

    private void syncFishingDisplay(World world, Location loc, ArmorStand stand, RankingEntry entry, int rank, DisplayBundle bundle) {
        applyFishingRaisedPose(stand);

        String text = "";
        FishingExtraData fishData = null;
        if (entry.extraData() instanceof FishingExtraData fd) {
            fishData = fd;
            text = "§e" + rank + "등\n§f[" + FishingSystemManager.setRankColor(fd.rank()) + "§f] §c" + fd.sizeCm() + "cm";
        }

        TextDisplay textDisplay = getOrCreateText(world, TITLE_FISHING, rank, loc);
        applyText(textDisplay, getTextLocation(loc), stand, text, true);
        bundle.extra.add(textDisplay.getUniqueId());

        TropicalFish fish = getOrCreateFish(world, TITLE_FISHING, rank, loc);
        if (fishData == null) {
            applyHiddenFish(fish, getFishLocation(loc));
        } else {
            applyDisplayFish(fish, getFishLocation(loc), fishData);
        }
        bundle.extra.add(fish.getUniqueId());
    }

    private void syncTowerDisplay(World world, Location loc, ArmorStand stand, RankingEntry entry, int rank, DisplayBundle bundle) {
        stand.setRightArmPose(new EulerAngle(Math.toRadians(180), 0, 100));
        stand.setLeftArmPose(new EulerAngle(Math.toRadians(0), 0, 0));

        String text = "";
        if (entry.extraData() instanceof TowerExtraData towerData) {
            text = "§e" + rank + "등\n§c" + towerData.floor() + "§f층 / §b남은시간 " + towerData.clearTimeText();
        }

        TextDisplay infoText = getOrCreateText(world, TITLE_TOWER, rank, loc);
        applyText(infoText, getTextLocation(loc), stand, text, true);
        bundle.extra.add(infoText.getUniqueId());
    }

    private void syncBossDisplay(World world, Location loc, @NotNull ArmorStand stand, RankingEntry entry, int rank, DisplayBundle bundle) {
        stand.setRightArmPose(new EulerAngle(Math.toRadians(180), 0, 100));
        stand.setLeftArmPose(new EulerAngle(Math.toRadians(0), 0, 0));

        String bossName = scoreToBossName(entry.score());
        TextDisplay infoText = getOrCreateText(world, TITLE_BOSS, rank, loc);
        applyText(infoText, getTextLocation(loc), stand, "§e" + rank + "등\n§c" + bossName + " §f처치", true);
        bundle.extra.add(infoText.getUniqueId());
    }

    private void syncDefaultDisplay(World world, Location loc, ArmorStand stand, RankingEntry entry, int rank, DisplayBundle bundle) {
        TextDisplay infoText = getOrCreateText(world, normalizeTitle("default"), rank, loc);
        applyText(infoText, getTextLocation(loc), stand, "§e" + rank + "등\n§f" + formatScore("default", entry.score()), true);
        bundle.extra.add(infoText.getUniqueId());
    }

    private ArmorStand getOrCreateAvatar(World world, String title, int rank, Location loc) {
        Entity entity = getSingleTaggedEntity(world, title, rank, PART_AVATAR, loc);
        if (entity instanceof ArmorStand stand) {
            applyIdentityTags(stand, title, rank, PART_AVATAR);
            return stand;
        }
        if (entity != null) entity.remove();

        ArmorStand stand = world.spawn(loc, ArmorStand.class);
        applyIdentityTags(stand, title, rank, PART_AVATAR);
        return stand;
    }

    private TextDisplay getOrCreateText(World world, String title, int rank, Location baseLoc) {
        Entity entity = getSingleTaggedEntity(world, title, rank, PART_TEXT, getTextLocation(baseLoc));
        if (entity instanceof TextDisplay text) {
            applyIdentityTags(text, title, rank, PART_TEXT);
            return text;
        }
        if (entity != null) entity.remove();

        TextDisplay text = world.spawn(getTextLocation(baseLoc), TextDisplay.class);
        applyIdentityTags(text, title, rank, PART_TEXT);
        return text;
    }

    private TropicalFish getOrCreateFish(World world, String title, int rank, Location baseLoc) {
        Entity entity = getSingleTaggedEntity(world, title, rank, PART_FISH, getFishLocation(baseLoc));
        if (entity instanceof TropicalFish fish) {
            applyIdentityTags(fish, title, rank, PART_FISH);
            return fish;
        }
        if (entity != null) entity.remove();

        TropicalFish fish = world.spawn(getFishLocation(baseLoc), TropicalFish.class, spawned -> {
            spawned.setGravity(false);
            spawned.setAI(false);
            spawned.setCollidable(false);
            spawned.setSilent(true);
            spawned.setPersistent(true);
            spawned.setRemoveWhenFarAway(false);
            spawned.setVelocity(new Vector(0, 0, 0));
        });
        applyIdentityTags(fish, title, rank, PART_FISH);
        return fish;
    }

    private Entity getSingleTaggedEntity(World world, String title, int rank, String part, Location expectedLoc) {
        expectedLoc.getChunk().load(true);

        List<Entity> found = findTaggedEntities(world, title, rank, part);
        if (found.isEmpty()) return null;

        found.sort(Comparator.comparingDouble(e -> safeDistanceSquared(e.getLocation(), expectedLoc)));
        Entity keep = found.get(0);
        for (int i = 1; i < found.size(); i++) {
            found.get(i).remove();
        }
        return keep;
    }

    private List<Entity> findTaggedEntities(World world, String title, int rank, String part) {
        String tag = rankingTag(title, rank, part);
        String normalizedTitle = normalizeTitle(title);
        String legacyPart = PART_AVATAR.equals(part) ? "avatar" : normalizePart(part);
        List<Entity> found = new ArrayList<>();

        for (Entity entity : world.getEntities()) {
            Set<String> tags = entity.getScoreboardTags();
            if (tags.contains(tag)
                    || (tags.contains("ranking_dummy")
                    && tags.contains("ranking_title_" + normalizedTitle)
                    && tags.contains("ranking_rank_" + rank)
                    && tags.contains("ranking_part_" + legacyPart))) {
                found.add(entity);
            }
        }
        return found;
    }

    private double safeDistanceSquared(Location a, Location b) {
        if (a == null || b == null) return Double.MAX_VALUE;
        if (a.getWorld() == null || b.getWorld() == null) return Double.MAX_VALUE;
        if (!a.getWorld().equals(b.getWorld())) return Double.MAX_VALUE;
        return a.distanceSquared(b);
    }

    private void applyIdentityTags(Entity entity, String title, int rank, String part) {
        clearRankingTags(entity);
        entity.addScoreboardTag(rankingTag(title, rank, part));
    }

    private void clearRankingTags(Entity entity) {
        for (String tag : new HashSet<>(entity.getScoreboardTags())) {
            if (tag.equals("ranking_dummy")
                    || tag.startsWith("ranking_title_")
                    || tag.startsWith("ranking_rank_")
                    || tag.startsWith("ranking_part_")
                    || tag.startsWith(TAG_RANKING_PREFIX)) {
                entity.removeScoreboardTag(tag);
            }
        }
    }

    private boolean hasAnyRankingTag(Entity entity) {
        for (String tag : entity.getScoreboardTags()) {
            if (tag.equals("ranking_dummy")
                    || tag.startsWith("ranking_title_")
                    || tag.startsWith("ranking_rank_")
                    || tag.startsWith("ranking_part_")
                    || tag.startsWith(TAG_RANKING_PREFIX)) {
                return true;
            }
        }
        return false;
    }

    private boolean hasRankingTag(Entity entity, String title, int rank) {
        String prefix = TAG_RANKING_PREFIX + normalizeTitle(title) + "_" + rank + "_";
        for (String tag : entity.getScoreboardTags()) {
            if (tag.startsWith(prefix)) return true;
        }
        return false;
    }

    private boolean hasRankingTitleTag(Entity entity, String title) {
        String prefix = TAG_RANKING_PREFIX + normalizeTitle(title) + "_";
        for (String tag : entity.getScoreboardTags()) {
            if (tag.startsWith(prefix)) return true;
            if (tag.equals("ranking_dummy") && entity.getScoreboardTags().contains("ranking_title_" + normalizeTitle(title))) return true;
        }
        return false;
    }

    private String rankingTag(String title, int rank, String part) {
        return TAG_RANKING_PREFIX + normalizeTitle(title) + "_" + rank + "_" + normalizePart(part);
    }

    private String normalizePart(String part) {
        if (PART_AVATAR.equals(part) || "avatar".equalsIgnoreCase(part)) return PART_AVATAR;
        if (PART_FISH.equals(part)) return PART_FISH;
        return PART_TEXT;
    }

    private Location getTextLocation(Location base) {
        Location out = base.clone().add(0, 0.55, 0);
        out.add(getHorizontalForward(base).multiply(0.65));
        out.setPitch(0f);
        return out;
    }

    private Location getFishLocation(Location standLoc) {
        Location fishLoc = standLoc.clone().add(0, 2.55, 0);
        fishLoc.add(getHorizontalForward(standLoc).multiply(0.35));
        fishLoc.setPitch(0f);
        fishLoc.setYaw(standLoc.getYaw() - 90f);
        return fishLoc;
    }

    private void applyText(TextDisplay out, Location loc, ArmorStand stand, String text, boolean visible) {
        out.teleport(loc);
        out.text(LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text));
        out.setBillboard(Display.Billboard.FIXED);
        out.setPersistent(true);
        out.setInvulnerable(true);
        out.setSeeThrough(true);
        out.setShadowed(false);
        out.setDefaultBackground(false);
        out.setRotation(stand.getLocation().getYaw(), 0f);
        out.setVisibleByDefault(visible && text != null && !text.isBlank());
    }

    private void applyHiddenFish(TropicalFish fish, Location loc) {
        fish.teleport(loc);
        fish.setCollidable(false);
        fish.setGravity(false);
        fish.setAI(false);
        fish.setSilent(true);
        fish.setPersistent(true);
        fish.setRemoveWhenFarAway(false);
        fish.setInvisible(true);
        fish.customName(Component.empty());
        fish.setCustomNameVisible(false);
        var attr = fish.getAttribute(Attribute.SCALE);
        if (attr != null) attr.setBaseValue(1.0);
    }

    private void applyDisplayFish(TropicalFish fish, Location loc, FishingExtraData fishData) {
        TropicalFish.Pattern pattern;
        DyeColor bodyColor;
        DyeColor patternColor;

        try {
            pattern = TropicalFish.Pattern.valueOf(fishData.pattern());
            bodyColor = DyeColor.valueOf(fishData.bodyColor());
            patternColor = DyeColor.valueOf(fishData.patternColor());
        } catch (IllegalArgumentException ex) {
            applyHiddenFish(fish, loc);
            return;
        }

        double scaleMultiplier = 1.0 + (fishData.sizeCm() / 50.0);

        fish.teleport(loc);
        fish.setPattern(pattern);
        fish.setBodyColor(bodyColor);
        fish.setPatternColor(patternColor);
        fish.setCollidable(false);
        fish.setGravity(false);
        fish.setAI(false);
        fish.setSilent(true);
        fish.setPersistent(true);
        fish.setRemoveWhenFarAway(false);
        fish.setInvisible(false);
        fish.setBodyYaw(90);
        fish.setVelocity(new Vector(0, 0, 0));
        fish.customName(LegacyComponentSerializer.legacySection().deserialize(
                "[§b" + colorRank(fishData.rank()) + "§f]§c" + fishData.sizeCm() + "cm"
        ));
        fish.setCustomNameVisible(false);

        var attr = fish.getAttribute(Attribute.SCALE);
        if (attr != null) {
            attr.setBaseValue(scaleMultiplier);
        }
    }

    private String scoreToBossName(double score) {
        int s = (int) Math.round(score);

        if (RPG_Server.getInstance() != null
                && RPG_Server.getInstance().getBossChallengeManager() != null) {
            String configuredName = RPG_Server.getInstance()
                    .getBossChallengeManager()
                    .getBossDisplayNameByScore(s);
            if (configuredName != null && !configuredName.isBlank())
                return configuredName;
        }

        return switch (s) {
            case 10 -> "이지 좀비킹";
            case 11 -> "이지 스켈킹";
            case 12 -> "이지 베어킹";
            case 100 -> "하드 좀비킹";
            case 120 -> "하드 스켈킹";
            case 140 -> "하드 베어킹";
            default -> "난이도 " + s + " 보스";
        };
    }

    private void clearStandEquipmentAndPose(ArmorStand stand) {
        stand.setHeadPose(EulerAngle.ZERO);
        stand.setBodyPose(EulerAngle.ZERO);
        stand.setLeftLegPose(EulerAngle.ZERO);
        stand.setRightLegPose(EulerAngle.ZERO);
        stand.setRightArmPose(EulerAngle.ZERO);
        stand.setLeftArmPose(EulerAngle.ZERO);

        if (stand.getEquipment() == null) return;

        stand.getEquipment().setHelmet(new ItemStack(Material.AIR));
        stand.getEquipment().setChestplate(new ItemStack(Material.AIR));
        stand.getEquipment().setLeggings(new ItemStack(Material.AIR));
        stand.getEquipment().setBoots(new ItemStack(Material.AIR));
        stand.getEquipment().setItemInMainHand(new ItemStack(Material.AIR));
        stand.getEquipment().setItemInOffHand(new ItemStack(Material.AIR));
    }

    private void applyRankArmor(ArmorStand stand, int rank) {
        if (stand.getEquipment() == null) return;

        Material chest;
        Material legs;
        Material boots;

        if (rank == 1) {
            chest = Material.NETHERITE_CHESTPLATE;
            legs = Material.NETHERITE_LEGGINGS;
            boots = Material.NETHERITE_BOOTS;
        } else if (rank == 2) {
            chest = Material.DIAMOND_CHESTPLATE;
            legs = Material.DIAMOND_LEGGINGS;
            boots = Material.DIAMOND_BOOTS;
        } else if (rank == 3) {
            chest = Material.GOLDEN_CHESTPLATE;
            legs = Material.GOLDEN_LEGGINGS;
            boots = Material.GOLDEN_BOOTS;
        } else if (rank == 4) {
            chest = Material.IRON_CHESTPLATE;
            legs = Material.IRON_LEGGINGS;
            boots = Material.IRON_BOOTS;
        } else {
            chest = Material.LEATHER_CHESTPLATE;
            legs = Material.LEATHER_LEGGINGS;
            boots = Material.LEATHER_BOOTS;
        }

        stand.getEquipment().setChestplate(new ItemStack(chest));
        stand.getEquipment().setLeggings(new ItemStack(legs));
        stand.getEquipment().setBoots(new ItemStack(boots));
    }

    private void applyFishingRaisedPose(ArmorStand stand) {
        stand.setRightArmPose(new EulerAngle(Math.toRadians(180), 0, -1));
        stand.setLeftArmPose(new EulerAngle(Math.toRadians(180), 0, 1));
    }

    private void lockArmorStand(ArmorStand stand) {
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            try {
                stand.addEquipmentLock(slot, ArmorStand.LockType.ADDING_OR_CHANGING);
            } catch (Throwable ignored) {
            }
            try {
                stand.addEquipmentLock(slot, ArmorStand.LockType.REMOVING_OR_CHANGING);
            } catch (Throwable ignored) {
            }
        }
    }

    private Location getForwardTextLocation(Location base, double yOffset) {
        Location out = base.clone().add(0, yOffset, 0);
        Vector forward = getHorizontalForward(base).multiply(0.5);
        out.add(forward);
        return out;
    }

    private Vector getHorizontalForward(Location loc) {
        Vector dir = loc.getDirection().clone();
        dir.setY(0);
        if (dir.lengthSquared() <= 0.0001) return new Vector(0, 0, 1);
        return dir.normalize();
    }

    private TextDisplay spawnFacingText(World world, Location loc, ArmorStand stand, String text) {
        TextDisplay out = world.spawn(loc, TextDisplay.class);
        applyIdentityTags(out, normalizeTitle("legacy"), 0, PART_TEXT);
        applyText(out, loc, stand, text, true);
        return out;
    }

    private TropicalFish spawnDisplayFish(World world, Location standLoc, FishingExtraData fishData) {
        TropicalFish fish = world.spawn(getFishLocation(standLoc), TropicalFish.class);
        applyIdentityTags(fish, TITLE_FISHING, 0, PART_FISH);
        applyDisplayFish(fish, getFishLocation(standLoc), fishData);
        return fish;
    }

    private String colorRank(String rank) {
        return switch (rank.toUpperCase(Locale.ROOT)) {
            case "C" -> "§eC";
            case "B" -> "§bB";
            case "A" -> "§aA";
            case "S" -> "§dS";
            default -> "§8D";
        };
    }

    private void cancelAllDisplayTasksOnly() {
        for (Map<Integer, DisplayBundle> m : activeDisplays.values()) {
            for (DisplayBundle bundle : m.values()) {
                bundle.cancelOnly();
            }
        }
    }

    private void clearAllSpawnedDisplays() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (hasAnyRankingTag(entity)) {
                    entity.remove();
                }
            }
        }
        activeDisplays.clear();
    }

    private void clearDisplaysForTitle(String title) {
        String normalizedTitle = normalizeTitle(title);
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (hasRankingTitleTag(entity, normalizedTitle)) {
                    entity.remove();
                }
            }
        }
        activeDisplays.remove(normalizedTitle);
    }

    private void clearDisplay(String title, int rank) {
        String normalizedTitle = normalizeTitle(title);
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (hasRankingTag(entity, normalizedTitle, rank)) {
                    entity.remove();
                }
            }
        }
        Map<Integer, DisplayBundle> m = activeDisplays.get(normalizedTitle);
        if (m != null) m.remove(rank);
    }

    private void purgeOrphanDisplayEntities() {
        // 기존 버전 호환용 메소드.
        // 새 태그는 ranking_<title>_<rank>_<part> 형식이다. 예: ranking_fishing_1_text
    }

    private void saveDisplayLocation(String title, int rank, Location loc) {
        String root = "display." + title + ".ranks." + rank + ".location";
        yml.set(root + ".world", loc.getWorld() == null ? "world" : loc.getWorld().getName());
        yml.set(root + ".x", loc.getX());
        yml.set(root + ".y", loc.getY());
        yml.set(root + ".z", loc.getZ());
        yml.set(root + ".yaw", loc.getYaw());
        yml.set(root + ".pitch", loc.getPitch());
    }

    private void saveDisplayRewardBoxLocation(String title, Location loc) {
        String root = "display." + title + ".box";
        yml.set(root + ".world", loc.getWorld() == null ? "world" : loc.getWorld().getName());
        yml.set(root + ".x", loc.getBlockX());
        yml.set(root + ".y", loc.getBlockY());
        yml.set(root + ".z", loc.getBlockZ());
    }

    private Location readLocation(ConfigurationSection sec) {
        if (sec == null) return null;
        World world = Bukkit.getWorld(sec.getString("world", "world"));
        if (world == null) return null;

        return new Location(
                world,
                sec.getDouble("x"),
                sec.getDouble("y"),
                sec.getDouble("z"),
                (float) sec.getDouble("yaw"),
                (float) sec.getDouble("pitch")
        );
    }

    private Location readBlockLocation(ConfigurationSection sec) {
        if (sec == null) return null;
        World world = Bukkit.getWorld(sec.getString("world", "world"));
        if (world == null) return null;
        return new Location(world, sec.getInt("x"), sec.getInt("y"), sec.getInt("z"));
    }


    private Optional<DisplayBoxRef> getDisplayBoxRef(Location blockLoc) {
        ConfigurationSection sec = yml.getConfigurationSection("display");
        if (sec == null) return Optional.empty();

        for (String title : sec.getKeys(false)) {
            Location box = readBlockLocation(sec.getConfigurationSection(title + ".box"));
            if (box == null) continue;
            if (sameBlock(box, blockLoc)) {
                return Optional.of(new DisplayBoxRef(normalizeTitle(title), box));
            }
        }
        return Optional.empty();
    }

    private boolean sameBlock(Location a, Location b) {
        if (a == null || b == null) return false;
        if (a.getWorld() == null || b.getWorld() == null) return false;

        return a.getWorld().getName().equals(b.getWorld().getName())
                && a.getBlockX() == b.getBlockX()
                && a.getBlockY() == b.getBlockY()
                && a.getBlockZ() == b.getBlockZ();
    }

    @EventHandler(ignoreCancelled = false)
    public void onDisplayRewardBoxClick(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        if (e.getClickedBlock() == null) return;

        Location clicked = e.getClickedBlock().getLocation();
        Optional<DisplayBoxRef> refOpt = getDisplayBoxRef(clicked);
        if (refOpt.isEmpty()) return;

        e.setCancelled(true);
        openHistoryDialog(e.getPlayer(), refOpt.get().title());
    }

    private void openHistoryDialog(Player player, String title) {
        WeeklyHistory history = getLastWeekHistory(player.getUniqueId(), title);
        player.showDialog(buildHistoryDialog(player, title, history));
    }

    private Dialog buildHistoryDialog(Player player, String title, WeeklyHistory history) {
        List<DialogBody> body = new ArrayList<>();
        List<ActionButton> buttons = new ArrayList<>();
        String TitleKo = "";
        if(title.equals(TITLE_TOWER)) TitleKo = "§9§l시련의 탑§f";
        else if(title.equals(TITLE_FISHING)) TitleKo = "§a§l낚시§f";
        else if(title.equals(TITLE_BOSS)) TitleKo = "§c§l보스§f";

        String rewardInfoText = getAllRewardInfoText(title);

        if (history == null) {
            body.add(DialogBody.plainMessage(Component.text("지난주 " + TitleKo + " 참여 기록이 없습니다."), 220));

            buttons.add(ActionButton.builder(Component.text("주간 보상표"))
                    .tooltip(Component.text(rewardInfoText))
                    .action(null)
                    .width(120)
                    .build());

            buttons.add(ActionButton.builder(Component.text("확인"))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                    .width(120)
                    .build());
        } else {
            String rankText;
            body.add(DialogBody.plainMessage(Component.text("지난주 " + TitleKo + "참여 기록"), 220));

            if (history.rank() <= 3) {
                rankText = "지난주 순위: " + history.rank() + "등";
            } else {
                rankText = "지난주 순위: " + getPercentTierText(history.topPercent());
            }

            body.add(DialogBody.plainMessage(Component.text(rankText), 220));
            body.add(DialogBody.plainMessage(Component.text(buildHistoryRecordText(title, history,player.getUniqueId())), 220));

            buttons.add(ActionButton.builder(Component.text("주간 보상표"))
                    .tooltip(Component.text(rewardInfoText))
                    .action(null)
                    .width(120)
                    .build());

            if (!history.claimed()) {
                buttons.add(ActionButton.builder(Component.text("보상 받기"))
                        .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                            if (!(aud instanceof Player p)) return;
                            claimWeeklyReward(p, title, history);
                            aud.closeDialog();
                            Bukkit.getScheduler().runTask(plugin, () -> openHistoryDialog(p, title));
                        })))
                        .width(220)
                        .build());
            } else {
                buttons.add(ActionButton.builder(Component.text("이미 보상을 받았습니다."))
                        .action(null)
                        .width(220)
                        .build());
            }
        }

        ActionButton exit = ActionButton.builder(Component.text("닫기"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .width(120)
                .build();

        return Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("랭킹 보상함 - " + title))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(buttons, exit, 1)));
    }

    private String buildHistoryRecordText(String title, WeeklyHistory history, UUID uuid) {
        String normalizedTitle = normalizeTitle(title);

        switch (normalizedTitle) {
            case TITLE_FISHING -> {
                ConfigurationSection extraSec = yml.getConfigurationSection(history.path() + ".extra");
                if (extraSec != null) {
                    String rank = extraSec.getString("rank", "?");
                    int sizeCm = extraSec.getInt("size_cm", 0);
                    return "§f[§e" + rank + "§f] §c" + sizeCm + "CM";
                }
                return "§c" + formatScore(title, history.score()) + "CM";
            }
            case TITLE_TOWER -> {
                ConfigurationSection extraSec = yml.getConfigurationSection(history.path() + ".extra");
                if (extraSec != null) {
                    int floor = extraSec.getInt("floor", 0);
                    String clearTime = extraSec.getString("clear_time", "00:00");
                    return "§e" + floor + "§f층 §7/ §b남은시간 §f" + clearTime;
                }
                return "§e" + formatScore(title, history.score());
            }
            case TITLE_BOSS -> {
                return "§6최고 처치 보스 §f: §c" + scoreToBossName(history.score());
            }
        }

        return "§f" + formatScore(title, history.score());
    }

    private String formatScore(String title, double score) {
        if (TITLE_FISHING.equals(title)) {
            return String.format(Locale.US, "%.2f", score);
        }
        return String.valueOf((int) score);
    }

    private WeeklyHistory getLastWeekHistory(UUID uuid, String title) {
        String normalizedTitle = normalizeTitle(title);
        String base = "history." + normalizedTitle + "." + uuid;
        if (!yml.contains(base + ".score")) return null;

        List<RankingEntry> sorted = getHistorySorted(normalizedTitle);
        int rank = findRank(sorted, uuid);
        if (rank <= 0) return null;

        int topPercent = calcTopPercent(rank, sorted.size());
        String rewardText = getExpectedRewardText(normalizedTitle, rank, topPercent);

        return new WeeklyHistory(
                rank,
                topPercent,
                yml.getDouble(base + ".score", 0.0),
                rewardText,
                yml.getBoolean(base + ".claimed", false),
                base
        );
    }

    private void claimWeeklyReward(Player player, String title, WeeklyHistory history) {
        if (history.claimed()) {
            player.sendMessage("§e이미 보상을 받았습니다.");
            return;
        }

        RewardPackage reward = getRewardPackage(normalizeTitle(title), history.rank(), history.topPercent());
        if (reward == null) {
            player.sendMessage("§c보상 정보를 찾지 못했습니다.");
            return;
        }

        applyRewardPackage(player, reward);

        yml.set(history.path() + ".claimed", true);
        saveAll();
        player.sendMessage("§a지난주 " + title + " 랭킹 보상 " + reward.displayText() + " 수령 완료!");
    }

    private long parseMoney(String text) {
        if (text == null) return 0L;
        Matcher m = NUMBER_PATTERN.matcher(text.replace(",", ""));
        if (!m.find()) return 0L;

        try {
            return Long.parseLong(m.group(1));
        } catch (NumberFormatException ex) {
            return 0L;
        }
    }

    private ItemStack createPlayerHead(UUID uuid) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (!(head.getItemMeta() instanceof SkullMeta meta)) return head;
        meta.setOwningPlayer(Bukkit.getOfflinePlayer(uuid));
        head.setItemMeta(meta);
        return head;
    }

    private String resolvePlayerName(UUID uuid) {
        return RPG_Server.getInstance().getPlayerInfoManager().getDisplayNickname(uuid);
    }

    private String normalizeTitle(String title) {
        return title == null ? "unknown" : title.trim().toLowerCase(Locale.ROOT);
    }

    private void loadFromYml() {
        scoreByTitle.clear();

        ConfigurationSection sec = yml.getConfigurationSection("scores");
        if (sec != null) {
            for (String title : sec.getKeys(false)) {
                ConfigurationSection titleSec = sec.getConfigurationSection(title);
                if (titleSec == null) continue;

                Map<UUID, RankingEntry> map = new ConcurrentHashMap<>();
                for (String uuidRaw : titleSec.getKeys(false)) {
                    UUID uuid;
                    try {
                        uuid = UUID.fromString(uuidRaw);
                    } catch (IllegalArgumentException ex) {
                        continue;
                    }

                    double score = titleSec.getDouble(uuidRaw + ".score", 0);
                    long updatedAt = titleSec.getLong(uuidRaw + ".updated_at", 0L);
                    RankingExtraData extra = loadExtraData(titleSec.getConfigurationSection(uuidRaw + ".extra"));
                    if (isExcludedRankingPlayer(uuid)) continue;
                    map.put(uuid, new RankingEntry(uuid, score, updatedAt, extra));
                }

                scoreByTitle.put(normalizeTitle(title), map);
            }
        }

        for (String title : scoreByTitle.keySet()) rebuildCache(title);
    }

    private RankingExtraData loadExtraData(ConfigurationSection sec) {
        if (sec == null) return null;

        String type = sec.getString("type", "");
        if ("fishing".equalsIgnoreCase(type)) {
            return new FishingExtraData(
                    sec.getInt("size_cm", 0),
                    sec.getString("rank", "D"),
                    sec.getString("fish_type", "UNKNOWN"),
                    sec.getString("pattern", "KOB"),
                    sec.getString("body_color", "WHITE"),
                    sec.getString("pattern_color", "WHITE")
            );
        }
        if ("tower".equalsIgnoreCase(type)) {
            return new TowerExtraData(sec.getInt("floor", 0), sec.getString("clear_time", "00:00"));
        }
        return null;
    }

    private void saveTitle(String title) {
        yml.set("scores." + title, null);
        Map<UUID, RankingEntry> map = scoreByTitle.getOrDefault(title, Map.of());

        for (Map.Entry<UUID, RankingEntry> e : map.entrySet()) {
            if (isExcludedRankingPlayer(e.getKey())) continue;
            String root = "scores." + title + "." + e.getKey();
            yml.set(root + ".score", e.getValue().score());
            yml.set(root + ".updated_at", e.getValue().updatedAt());
            saveExtraData(root + ".extra", e.getValue().extraData());
        }

        saveAll();
    }

    private void saveExtraData(String root, RankingExtraData extraData) {
        yml.set(root, null);
        if (extraData == null) return;

        if (extraData instanceof FishingExtraData fish) {
            yml.set(root + ".type", "fishing");
            yml.set(root + ".size_cm", fish.sizeCm());
            yml.set(root + ".rank", fish.rank());
            yml.set(root + ".fish_type", fish.fishType());
            yml.set(root + ".pattern", fish.pattern());
            yml.set(root + ".body_color", fish.bodyColor());
            yml.set(root + ".pattern_color", fish.patternColor());
        } else if (extraData instanceof TowerExtraData tower) {
            yml.set(root + ".type", "tower");
            yml.set(root + ".floor", tower.floor());
            yml.set(root + ".clear_time", tower.clearTimeText());
        }
    }

    private void rebuildCache(String title) {
        List<RankingEntry> sorted = new ArrayList<>(scoreByTitle.getOrDefault(title, Map.of()).values());
        sorted.removeIf(entry -> isExcludedRankingPlayer(entry.uuid()));
        sorted.sort(Comparator.comparingDouble(RankingEntry::score).reversed().thenComparingLong(RankingEntry::updatedAt));
        sortedCache.put(title, sorted);
    }

    private List<RankingEntry> getSorted(String title) {
        String normalizedTitle = normalizeTitle(title);

        List<RankingEntry> cached = sortedCache.get(normalizedTitle);
        if (cached != null) return cached;

        List<RankingEntry> sorted = new ArrayList<>(scoreByTitle.getOrDefault(normalizedTitle, Map.of()).values());
        sorted.removeIf(entry -> isExcludedRankingPlayer(entry.uuid()));
        sorted.sort(Comparator.comparingDouble(RankingEntry::score).reversed()
                .thenComparingLong(RankingEntry::updatedAt));

        sortedCache.put(normalizedTitle, sorted);
        return sorted;
    }

    private List<RankingEntry> getHistorySorted(String title) {
        ConfigurationSection sec = yml.getConfigurationSection("history." + title);
        if (sec == null) return new ArrayList<>();

        List<RankingEntry> sorted = new ArrayList<>();
        for (String uuidRaw : sec.getKeys(false)) {
            UUID uuid;
            try {
                uuid = UUID.fromString(uuidRaw);
            } catch (IllegalArgumentException ex) {
                continue;
            }

            double score = sec.getDouble(uuidRaw + ".score", 0.0);
            long updatedAt = sec.getLong(uuidRaw + ".updated_at", 0L);
            RankingExtraData extra = loadExtraData(sec.getConfigurationSection(uuidRaw + ".extra"));
            if (isExcludedRankingPlayer(uuid)) continue;
            sorted.add(new RankingEntry(uuid, score, updatedAt, extra));
        }

        sorted.sort(Comparator.comparingDouble(RankingEntry::score).reversed()
                .thenComparingLong(RankingEntry::updatedAt));
        return sorted;
    }

    private boolean isExcludedRankingPlayer(UUID uuid) {
        if (uuid == null) return false;

        Player online = Bukkit.getPlayer(uuid);
        if (matchesExcludedRankingName(online == null ? null : online.getName())) return true;

        OfflinePlayer offline = Bukkit.getOfflinePlayer(uuid);
        if (matchesExcludedRankingName(offline.getName())) return true;

        try {
            if (plugin.getPlayerInfoManager() != null) {
                if (matchesExcludedRankingName(plugin.getPlayerInfoManager().getRealNickname(uuid))) return true;
                if (matchesExcludedRankingName(plugin.getPlayerInfoManager().getCustomNickname(uuid))) return true;
            }
        } catch (NullPointerException ignored) {
        }

        return false;
    }

    private boolean matchesExcludedRankingName(String name) {
        return name != null && name.trim().equalsIgnoreCase(EXCLUDED_RANKING_PLAYER_NAME);
    }

    private int findRank(List<RankingEntry> sorted, UUID uuid) {
        for (int i = 0; i < sorted.size(); i++) {
            if (sorted.get(i).uuid().equals(uuid)) return i + 1;
        }
        return -1;
    }

    private int calcTopPercent(int rank, int totalSize) {
        if (totalSize <= 0) return 100;
        if (rank <= 0) return 100;
        return Math.min(100, Math.max(1, (int) Math.ceil((rank * 100.0) / totalSize)));
    }

    private RewardPackage getRewardPackage(String title, int rank, int topPercent) {
        String normalizedTitle = normalizeTitle(title);

        if (TITLE_FISHING.equals(normalizedTitle) || TITLE_BOSS.equals(normalizedTitle)||TITLE_TOWER.equals(normalizedTitle)) {
            if (rank == 1) return new RewardPackage("§f30,000§e💰§f, §d네더 §f30개", 30000, items(
                    new ItemStack(Material.NETHERITE_INGOT, 30)
            ));
            if (rank == 2) return new RewardPackage("§f20,000§e💰§f, §d네더 §f25개", 20000, items(
                    new ItemStack(Material.NETHERITE_INGOT, 25)
            ));
            if (rank == 3) return new RewardPackage("§f10,000§e💰§f, §d네더 §f20개", 10000, items(
                    new ItemStack(Material.NETHERITE_INGOT, 20)
            ));

            if (topPercent <= 9) return new RewardPackage("§f5,000§e💰§f, §d네더 §f10개", 5000, items(
                    new ItemStack(Material.NETHERITE_INGOT, 10)
            ));
            if (topPercent <= 29) return new RewardPackage("§f4,000§e💰§f, §b네더 §f5개", 4000, items(
                    new ItemStack(Material.NETHERITE_INGOT, 5)
            ));
            if (topPercent <= 59) return new RewardPackage("§f3,000§e💰§f, §b다이아 §f10개", 3000, items(
                    new ItemStack(Material.DIAMOND, 10)
            ));
            if (topPercent <= 79) return new RewardPackage("§f2,000§e💰§f, §b다이아 §f5개", 2000, items(
                    new ItemStack(Material.DIAMOND, 5)
            ));
            return new RewardPackage("§f1,000§e💰§f, §b다이아 §f3개", 1000, items(
                    new ItemStack(Material.DIAMOND, 3)
            ));
        }

        return new RewardPackage("골드 0💰", 0, Collections.emptyList());
    }

    private String getExpectedRewardText(String title, int rank, int topPercent) {
        return getRewardPackage(title, rank, topPercent).displayText();
    }

    private void applyRewardPackage(Player player, RewardPackage rewardPackage) {
        if (rewardPackage.money() > 0) {
            RPG_Server.getInstance().getPlayerInfoManager().addMoney(player.getUniqueId(), rewardPackage.money());
        }

        for (ItemStack item : rewardPackage.items()) {
            giveOrDrop(player, item.clone());
        }
    }

    private List<ItemStack> items(ItemStack... items) {
        return Arrays.asList(items);
    }

    private void giveOrDrop(Player player, ItemStack item) {
        Map<Integer, ItemStack> left = player.getInventory().addItem(item);
        if (left.isEmpty()) return;

        World world = player.getWorld();
        Location loc = player.getLocation();
        for (ItemStack remain : left.values()) {
            world.dropItemNaturally(loc, remain);
        }
    }

    private record RewardPackage(String displayText, long money, List<ItemStack> items) {}

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.isOp() && !sender.hasPermission(ADMIN_PERMISSION)) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage("플레이어만 가능합니다.");
            return true;
        }

        if (args.length >= 1 && "display".equalsIgnoreCase(args[0])) {
            if (args.length < 3) {
                player.sendMessage("§c사용법: /ranking display <타이틀> <순위>");
                return true;
            }

            String title = normalizeTitle(args[1]);
            int rank;
            try {
                rank = Integer.parseInt(args[2]);
            } catch (NumberFormatException ex) {
                player.sendMessage("§c순위는 숫자로 입력하세요.");
                return true;
            }

            if (spawnDisplayAtPlayerPose(player, title, rank)) {
                player.sendMessage("§a" + title + " " + rank + "등 디스플레이를 저장/소환했습니다.");
            }
            return true;
        }

        if (args.length >= 1 && "box".equalsIgnoreCase(args[0])) {
            if (args.length < 2) {
                player.sendMessage("§c사용법: /ranking box <타이틀>");
                return true;
            }

            String title = normalizeTitle(args[1]);

            if (player.getTargetBlockExact(6) == null) {
                player.sendMessage("§c6블럭 이내 상자(또는 블럭)를 바라보고 다시 시도하세요.");
                return true;
            }

            Location boxLoc = player.getTargetBlockExact(6).getLocation();
            saveDisplayRewardBoxLocation(title, boxLoc);
            saveAll();
            player.sendMessage("§a" + title + " 보상상자 위치 저장 완료: "
                    + boxLoc.getBlockX() + ", " + boxLoc.getBlockY() + ", " + boxLoc.getBlockZ());
            return true;
        }

        player.sendMessage("§c사용법: /ranking display <타이틀> <순위> | /ranking box <타이틀>");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.isOp() && !sender.hasPermission(ADMIN_PERMISSION)) return List.of();

        if (args.length == 1) return List.of("display", "box");
        if (args.length == 2) return new ArrayList<>(scoreByTitle.keySet());
        return List.of();
    }

    public interface RankingExtraData {}

    public record FishingExtraData(
            int sizeCm,
            String rank,
            String fishType,
            String pattern,
            String bodyColor,
            String patternColor
    ) implements RankingExtraData {}

    public record TowerExtraData(int floor, String clearTimeText) implements RankingExtraData {}

    public record RankingEntry(UUID uuid, double score, long updatedAt, RankingExtraData extraData) {}

    public record RankingRewardContext(String title, int rank, int topPercent, String displayText) {}

    private record DisplayBoxRef(String title, Location location) {}

    private record WeeklyHistory(
            int rank,
            int topPercent,
            double score,
            String rewardText,
            boolean claimed,
            String path
    ) {}

    private static class DisplayBundle {
        private UUID main;
        private final List<UUID> extra = new ArrayList<>();
        private BukkitTask pinTask;

        private void cancelOnly() {
            if (pinTask != null) {
                pinTask.cancel();
                pinTask = null;
            }
        }

        private void clear() {
            cancelOnly();

            if (main != null) {
                Entity mainEntity = Bukkit.getEntity(main);
                if (mainEntity != null && mainEntity.isValid()) mainEntity.remove();
            }

            for (UUID id : extra) {
                Entity e = Bukkit.getEntity(id);
                if (e != null && e.isValid()) e.remove();
            }
            extra.clear();
        }
    }
}
