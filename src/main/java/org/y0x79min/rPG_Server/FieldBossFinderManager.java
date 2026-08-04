package org.y0x79min.rPG_Server;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.generator.structure.Structure;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.boss.BossRegion;
import org.y0x79min.rPG_Server.boss.BossRegionType;
import org.y0x79min.rPG_Server.cash.CashPurchaseFormat;
import org.y0x79min.rPG_Server.database.FieldBossFinderRepository;
import org.y0x79min.rPG_Server.database.FieldBossFinderRepository.RegionSave;
import org.y0x79min.rPG_Server.database.FieldBossFinderRepository.SaveResult;
import org.y0x79min.rPG_Server.database.FieldBossFinderRepository.SavedRegion;
import org.y0x79min.rPG_Server.mining.MiningWorldManager;
import org.y0x79min.rPG_Server.worldgen.SeedStructureSearchEngine;
import org.y0x79min.rPG_Server.worldgen.SeedStructureSearchEngine.FoundStructure;
import org.y0x79min.rPG_Server.worldgen.SeedStructureSearchEngine.SearchCancelledException;
import org.y0x79min.rPG_Server.worldgen.SeedStructureSearchEngine.SearchResult;

import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

public class FieldBossFinderManager {

    private static final long SCAN_COOLDOWN_MS = 15L * 60L * 1000L;
    private static final long TELEPORT_COOLDOWN_MS = 15L * 60L * 1000L;
    private static final long PASS_DURATION_MS = 30L * 24L * 60L * 60L * 1000L;
    private static final long PASS_PRICE = 6_900L;
    private static final long SEARCH_LOCK_MS = 5L * 60L * 1000L;
    private static final int SEARCH_RADIUS = 500;
    private static final int DB_SAVE_RETRY_ATTEMPTS = 3;
    private static final long DB_SAVE_RETRY_BASE_DELAY_MS = 50L;
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter PASS_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(KST);

    private final RPG_Server plugin;
    private final FieldBossFinderRepository repository;
    private final SeedStructureSearchEngine structureSearchEngine;
    private final Map<UUID, Long> cooldownUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> teleportCooldownUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> searchLockedUntil = new ConcurrentHashMap<>();

    public FieldBossFinderManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.repository = plugin.getDatabaseManager().fieldBossFinder();
        this.structureSearchEngine = new SeedStructureSearchEngine();
    }

    public void openMainDialog(Player player) {
        if (player == null)
            return;

        UUID uuid = player.getUniqueId();
        runAsync(() -> {
            long passUntil = loadPassUntilSafely(uuid);
            runMain(() -> showMainDialog(player, passUntil));
        });
    }

    private void showMainDialog(Player player, long passUntil) {
        if (player == null || !player.isOnline())
            return;

        List<DialogBody> body = List.of(DialogBody.plainMessage(buildMainBody(player, passUntil), 560));

        List<ActionButton> buttons = new ArrayList<>();
        for (BossRegionType type : orderedBossRegionTypes()) {
            boolean accessible = canAccessTypeInCurrentWorld(player, type);
            String buttonColor = isNetherBossType(type) ? "§c" : "§a";
            buttons.add(ActionButton.builder(legacy((accessible ? buttonColor : "§8") + type.getDisplayNameKo()))
                    .tooltip(legacy(accessible
                            ? "§7저장된 " + type.getDisplayNameKo() + " 필드보스 지역을 확인합니다."
                            : "§7현재 마이닝 월드 종류에서는 확인할 수 없습니다."))
                    .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                        if (!(audience instanceof Player p))
                            return;
                        if (!canAccessTypeInCurrentWorld(p, type)) {
                            p.sendMessage("§c현재 마이닝 월드 종류에서는 이 구조물 목록을 열 수 없습니다.");
                            return;
                        }
                        audience.closeDialog();
                        openDetailDialog(p, type, null);
                    })))
                    .width(180)
                    .build());
        }

        buttons.add(scanPassButton(player, passUntil));

        ActionButton close = ActionButton.builder(legacy("§f닫기"))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> audience.closeDialog())))
                .width(180)
                .build();
        buttons.add(close);

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(legacy("§6§l구조물 기록"))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(buttons, close, 2))));
    }

    private void openDetailDialog(Player player, BossRegionType type, String statusMessage) {
        openDetailDialog(player, type, statusMessage, null);
    }

    private void openDetailDialog(
            Player player,
            BossRegionType type,
            String statusMessage,
            HighlightedRegion highlightedRegion) {
        if (player == null || type == null)
            return;

        if (!canAccessTypeInCurrentWorld(player, type)) {
            player.sendMessage("§c현재 마이닝 월드 종류에서는 이 구조물 목록을 확인할 수 없습니다.");
            openMainDialog(player);
            return;
        }

        UUID uuid = player.getUniqueId();
        String worldName = currentMiningWorldNameForType(player, type);

        if (worldName == null || worldName.isBlank()) {
            player.sendMessage("§c현재 마이닝 월드를 확인할 수 없습니다.");
            openMainDialog(player);
            return;
        }

        runAsync(() -> {
            long passUntil = loadPassUntilSafely(uuid);
            List<SavedRegion> regions = loadRegionsSafely(uuid, type, worldName);

            runMain(() -> showDetailDialog(
                    player,
                    type,
                    statusMessage,
                    collapseSavedRegions(type, regions),
                    passUntil,
                    highlightedRegion,
                    worldName));
        });
    }

    private boolean isHighlightedRegion(
            SavedRegion region,
            HighlightedRegion highlightedRegion) {
        if (region == null || highlightedRegion == null)
            return false;

        return region.worldName().equals(highlightedRegion.worldName())
                && region.x() == highlightedRegion.x()
                && region.y() == highlightedRegion.y()
                && region.z() == highlightedRegion.z();
    }

    private void showDetailDialog(
            Player player,
            BossRegionType type,
            String statusMessage,
            List<SavedRegion> regions,
            long passUntil,
            HighlightedRegion highlightedRegion,
            String loadedWorldName) {
        if (player == null || !player.isOnline() || type == null)
            return;

        if (!canAccessTypeInCurrentWorld(player, type)
                || loadedWorldName == null
                || player.getWorld() == null
                || !loadedWorldName.equals(player.getWorld().getName())) {
            player.sendMessage("§c월드가 변경되어 현재 월드의 구조물 기록을 다시 불러옵니다.");
            openMainDialog(player);
            return;
        }

        boolean hasPass = passUntil > System.currentTimeMillis();
        Component text = Component.empty();

        if (statusMessage != null && !statusMessage.isBlank()) {
            text = text.append(legacy(statusMessage + "\n\n"));
        }

        text = text.append(legacy("§f저장된 필드보스 지역 목록입니다.\n"));

        if (regions.isEmpty()) {
            text = text.append(legacy("§7아직 발견한 필드보스 지역이 없습니다.\n"));
        } else {
            for (SavedRegion region : regions) {
                boolean newlyFound = isHighlightedRegion(region, highlightedRegion);

                text = text.append(
                        formatSavedRegionLine(type, region, hasPass, newlyFound)).append(Component.text("\n"));
            }
        }

        List<ActionButton> buttons = new ArrayList<>();

        if (hasPass) {
            ActionButton search = ActionButton.builder(legacy("§b§l구조물 스캔"))
                    .tooltip(legacy("§7현재 월드 기준 반경 500청크 안에서 탐색합니다.\n§7쿨타임: 15분"))
                    .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                        if (!(audience instanceof Player p))
                            return;

                        audience.closeDialog();
                        Bukkit.getScheduler().runTask(plugin, () -> searchStructure(p, type));
                    })))
                    .width(180)
                    .build();

            buttons.add(search);
        }

        ActionButton back = ActionButton.builder(legacy("§f목록으로"))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        audience.closeDialog();
                        openMainDialog(p);
                    }
                })))
                .width(180)
                .build();

        ActionButton close = ActionButton.builder(legacy("§f닫기"))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> audience.closeDialog())))
                .width(180)
                .build();

        buttons.add(back);
        buttons.add(close);

        Component dialogText = text;

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(legacy("§6§l" + type.getDisplayNameKo()))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(dialogText, 620)))
                        .build())
                .type(DialogType.multiAction(buttons, close, 2))));
    }

    private void searchStructure(Player player, BossRegionType type) {
        if (player == null || type == null)
            return;

        UUID uuid = player.getUniqueId();
        runAsync(() -> {
            long passUntil = loadPassUntilSafely(uuid);
            runMain(() -> searchStructureAfterPassCheck(player, type, passUntil));
        });
    }

    private void searchStructureAfterPassCheck(Player player, BossRegionType type, long passUntil) {
        if (player == null || !player.isOnline() || type == null)
            return;

        if (passUntil <= System.currentTimeMillis()) {
            openDetailDialog(player, type, "§c필드보스 스캔 패스가 필요합니다.");
            return;
        }
        if (!canAccessTypeInCurrentWorld(player, type)) {
            openDetailDialog(player, type, "§c현재 마이닝 월드 종류에서는 이 구조물을 스캔할 수 없습니다.");
            return;
        }

        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();

        long searchLock = searchLockedUntil.getOrDefault(uuid, 0L);
        if (searchLock > now) {
            openDetailDialog(player, type, "§c이미 구조물을 찾는 중입니다.");
            return;
        }

        if (!isCooldownExempt(player)) {
            long cooldown = cooldownUntil.getOrDefault(uuid, 0L);
            if (cooldown > now) {
                openDetailDialog(player, type, "§c아직 구조물을 찾을 수 없습니다.\n§7남은 시간: §f"
                        + formatDuration(cooldown - now));
                return;
            }
        }

        World world = player.getWorld();
        if (!isAllowedSearchWorld(world, type)) {
            openDetailDialog(player, type, "§c이 월드에서는 필드보스 구조물을 찾을 수 없습니다.");
            return;
        }

        searchLockedUntil.put(uuid, now + SEARCH_LOCK_MS);
        Location origin = player.getLocation().clone();
        player.sendMessage(type.getDisplayNameKo() + " 위치를 계산하고 있습니다...");

        String worldName = searchedWorldName(world);
        runAsync(() -> {
            List<SavedRegion> savedRegions = loadRegionsSafely(uuid, type, worldName);
            Set<Long> excludedChunks = savedRegions.stream()
                    .map(region -> SeedStructureSearchEngine.chunkKey(
                            Math.floorDiv(region.x(), 16),
                            Math.floorDiv(region.z(), 16)))
                    .collect(java.util.stream.Collectors.toUnmodifiableSet());
            runMain(() -> startSeedSearch(player, type, uuid, now, world, origin, excludedChunks));
        });
    }

    private void startSeedSearch(
            Player player,
            BossRegionType type,
            UUID uuid,
            long searchStartedAt,
            World searchedWorld,
            Location origin,
            Set<Long> excludedChunks) {
        if (player == null || !player.isOnline()) {
            searchLockedUntil.remove(uuid);
            return;
        }
        if (player.getWorld() != searchedWorld || !isAllowedSearchWorld(searchedWorld, type)) {
            searchLockedUntil.remove(uuid);
            openDetailDialog(player, type, "§e검색 준비 중 월드가 변경되어 결과를 취소했습니다.");
            return;
        }

        structureSearchEngine.findNearestAsync(
                searchedWorld,
                type,
                origin.getBlockX(),
                origin.getBlockZ(),
                SEARCH_RADIUS * 16,
                excludedChunks)
                .whenComplete((result, error) -> runMain(
                        () -> handleSeedSearchResult(
                                player, type, uuid, searchStartedAt, searchedWorld, result, error)));
    }

    private void handleSeedSearchResult(
            Player player,
            BossRegionType type,
            UUID uuid,
            long searchStartedAt,
            World searchedWorld,
            SearchResult result,
            Throwable error) {
        searchLockedUntil.remove(uuid);

        if (error != null) {
            Throwable root = rootCause(error);
            if (root instanceof SearchCancelledException) {
                if (player != null && player.isOnline()) {
                    openDetailDialog(player, type, "§e마이닝 월드 초기화로 진행 중인 스캔이 취소되었습니다.");
                }
                return;
            }
            plugin.getLogger().warning("[FieldBossFinder] 구조물 계산 실패: " + rootMessage(error));
            if (player != null && player.isOnline()) {
                openDetailDialog(player, type, "§c구조물 계산에 실패했습니다. 잠시 후 다시 시도해주세요.");
            }
            return;
        }

        if (player == null || !player.isOnline()) {
            return;
        }
        if (player.getWorld() != searchedWorld || !isAllowedSearchWorld(searchedWorld, type)) {
            openDetailDialog(player, type, "§e검색 중 월드가 변경되어 결과를 취소했습니다.");
            return;
        }

        FoundStructure found = result == null ? null : result.found();
        if (found == null) {
            if (!isCooldownExempt(player)) {
                cooldownUntil.put(uuid, searchStartedAt + SCAN_COOLDOWN_MS);
            }
            String details = result == null
                    ? ""
                    : "\n§7생성 후보 " + result.checkedCandidates() + "개 검사 · " + result.elapsedMillis() + "ms";
            openDetailDialog(player, type,
                    "§c반경 " + SEARCH_RADIUS + "청크 안에서 구조물을 찾지 못했습니다. §7(쿨타임 15분)"
                            + details);
            return;
        }

        Location predicted = new Location(
                searchedWorld,
                found.x() + 0.5,
                found.y(),
                found.z() + 0.5);
        int level = plugin.getBossRegionManager().calcLocationLevel(predicted);
        RegionSave save = createRegionSave(
                uuid,
                type,
                found.structure(),
                predicted,
                level);
        String foundRegionLine = formatRegionLine(
                level,
                type.getDisplayNameKo(),
                type,
                predicted.getBlockX(),
                predicted.getBlockY(),
                predicted.getBlockZ());

        HighlightedRegion highlightedRegion = new HighlightedRegion(
                searchedWorld.getName(),
                predicted.getBlockX(),
                predicted.getBlockY(),
                predicted.getBlockZ());

        saveRegionAsync(save,
                saveResult -> handleSearchSaveResult(
                        player,
                        type,
                        uuid,
                        searchStartedAt,
                        saveResult,
                        foundRegionLine,
                        highlightedRegion));
    }

    private void handleSearchSaveResult(
            Player player,
            BossRegionType type,
            UUID uuid,
            long now,
            SaveResult result,
            String foundRegionLine,
            HighlightedRegion highlightedRegion) {
        if (!isCooldownExempt(player)) {
            cooldownUntil.put(uuid, now + SCAN_COOLDOWN_MS);
        }

        String message;
        HighlightedRegion highlight = null;

        if (result == SaveResult.EXISTING) {
            message = "§e여기서 가장 가까운 구조물은 이미 발견된 구조물입니다.\n"
                    + foundRegionLine
                    + "\n\n§7(쿨타임 15분 적용)";

        } else if (result == SaveResult.ADDED) {
            message = "§a새로운 구조물을 찾았습니다! §7(쿨타임 15분)";
            highlight = highlightedRegion;

        } else {
            message = "§c구조물 정보를 저장하지 못했습니다. §7(쿨타임 15분)";
        }

        openDetailDialog(player, type, message, highlight);
    }

    private BossRegion findNearestCachedRegion(Location origin, BossRegionType type) {
        if (origin == null || origin.getWorld() == null || type == null)
            return null;

        if (plugin.getBossRegionManager() == null)
            return null;

        double maxDistance = SEARCH_RADIUS * 16.0;
        double maxDistanceSq = maxDistance * maxDistance;

        BossRegion best = null;
        double bestDistanceSq = Double.MAX_VALUE;

        for (BossRegion region : plugin.getBossRegionManager().getAllRegions()) {
            if (region == null || region.getWorld() == null)
                continue;

            if (region.getType() != type)
                continue;

            if (!region.getWorld().equals(origin.getWorld()))
                continue;

            Vector center = region.getCenter();
            if (center == null)
                continue;

            Location regionLoc = new Location(
                    region.getWorld(),
                    center.getX(),
                    center.getY(),
                    center.getZ());

            double distanceSq = regionLoc.distanceSquared(origin);
            if (distanceSq > maxDistanceSq)
                continue;

            if (distanceSq < bestDistanceSq) {
                bestDistanceSq = distanceSq;
                best = region;
            }
        }

        return best;
    }

    public void saveRegionDiscovery(Player player, BossRegion region) {
        if (player == null || region == null)
            return;

        RegionSave save = createRegionSave(player.getUniqueId(), region);
        saveRegionAsync(save, result -> {
        });
    }

    private RegionSave createRegionSave(UUID playerUuid, BossRegion region) {
        if (playerUuid == null || region == null)
            return null;

        Location loc = stableRegionLocation(region);
        if (loc == null)
            return null;

        return createRegionSave(
                playerUuid,
                region.getType(),
                primaryStructure(region.getType()),
                loc,
                region.getBossLevel() > 0
                        ? region.getBossLevel()
                        : plugin.getBossRegionManager().calcRegionLevel(region));
    }

    private RegionSave createRegionSave(UUID playerUuid, BossRegionType type, Structure structure, Location location,
            int level) {
        if (playerUuid == null || type == null || structure == null || location == null || location.getWorld() == null)
            return null;

        return RegionSave.of(
                playerUuid,
                type,
                structure,
                location.getWorld().getName(),
                location.getBlockX(),
                location.getBlockY(),
                location.getBlockZ(),
                level);
    }

    private Component formatSavedRegionLine(
            BossRegionType type,
            SavedRegion region,
            boolean hasPass,
            boolean newlyFound) {
        String prefix = newlyFound ? "§a§l+ " : "";

        Component line = legacy(prefix + formatRegionLine(
                region.regionLevel(),
                region.regionName(),
                type,
                region.x(),
                region.y(),
                region.z()));

        if (newlyFound) {
            line = line.decorate(TextDecoration.BOLD);
        }

        if (!hasPass) {
            return line;
        }

        return line.append(Component.text(" [TP]", NamedTextColor.AQUA)
                .decorate(TextDecoration.BOLD)
                .hoverEvent(legacy("§b클릭 시 해당 좌표로 이동합니다.\n§7쿨타임: 15분"))
                .clickEvent(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player p))
                        return;

                    Bukkit.getScheduler().runTask(
                            plugin,
                            () -> teleportToSavedRegion(p, type, region));
                })));
    }

    private String formatBossRegionLine(BossRegion region) {
        if (region == null)
            return "";

        Location displayLoc = stableRegionLocation(region);
        if (displayLoc == null)
            return "";
        int level = region.getBossLevel() > 0
                ? region.getBossLevel()
                : plugin.getBossRegionManager().calcRegionLevel(region);

        return formatRegionLine(
                level,
                region.getType().getDisplayNameKo(),
                region.getType(),
                displayLoc.getBlockX(),
                displayLoc.getBlockY(),
                displayLoc.getBlockZ());
    }

    private Location stableRegionLocation(BossRegion region) {
        if (region == null || region.getWorld() == null || region.getCenter() == null)
            return null;

        Vector center = region.getCenter();
        return new Location(region.getWorld(), center.getX(), center.getY(), center.getZ());
    }

    private String formatRegionLine(int level, String regionName, BossRegionType type, int x, int y, int z) {
        return "§e[Lv." + Math.max(1, level) + "] "
                + (isNetherBossType(type) ? "§c" : "§f") + regionName + " "
                + "§7[" + x + ", " + y + ", " + z + "]";
    }

    private List<BossRegionType> orderedBossRegionTypes() {
        List<BossRegionType> normal = new ArrayList<>();
        List<BossRegionType> nether = new ArrayList<>();
        for (BossRegionType type : BossRegionType.values()) {
            if (isNetherBossType(type)) {
                nether.add(type);
            } else {
                normal.add(type);
            }
        }
        normal.addAll(nether);
        return normal;
    }

    private boolean isNetherBossType(BossRegionType type) {
        return type == BossRegionType.NETHER_FORTRESS
                || type == BossRegionType.BASTION_REMNANT
                || type == BossRegionType.NETHER_FOSSIL
                || type == BossRegionType.RUINED_PORTAL_NETHER;
    }

    private boolean isAllowedSearchWorld(World world, BossRegionType type) {
        if (world == null)
            return false;

        return canAccessTypeInWorld(world, type);
    }

    private boolean canAccessTypeInCurrentWorld(Player player, BossRegionType type) {
        return player != null && canAccessTypeInWorld(player.getWorld(), type);
    }

    private boolean canAccessTypeInWorld(World world, BossRegionType type) {
        if (world == null || type == null)
            return false;

        MiningWorldManager mining = plugin.getMiningWorldManager();
        if (mining == null)
            return false;
        if (!mining.isCurrentMiningWorld(world))
            return false;

        if (isNetherBossType(type)) {
            return mining.isMiningNetherWorld(world);
        }

        return mining.isMiningOverWorld(world);
    }

    private boolean isCurrentMiningWorldNameForType(String worldName, BossRegionType type) {
        if (worldName == null || worldName.isBlank() || type == null)
            return false;

        MiningWorldManager mining = plugin.getMiningWorldManager();
        if (mining == null)
            return false;

        if (isNetherBossType(type)) {
            return worldName.equals(mining.getCurrentNetherWorldName());
        }

        return worldName.equals(mining.getCurrentOverWorldName())
                || worldName.equals(mining.getCurrentOverWorld2Name())
                || worldName.equals(mining.getCurrentOverWorld3Name());
    }

    private Component buildMainBody(Player player, long passUntil) {
        Component body = Component.empty();

        if (passUntil > System.currentTimeMillis()) {
            body = body.append(legacy("§d스캔 패스 적용중 §7(만료: §f" + passExpireText(passUntil) + "§7)\n"));
            body = body.append(legacy("§7스캔 쿨타임: §e" + cooldownText(player) + "§7 / TP 쿨타임: §e"
                    + teleportCooldownText(player) + "\n"));
        } else {
            body = body.append(legacy("§7스캔 패스를 구매하면 구조물 스캔과 저장 좌표 TP를 사용할 수 있습니다.\n"));
        }

        body = body.append(legacy("§7마이닝 오버월드에서는 오버월드 구조물만, 마이닝 네더에서는 네더 구조물만 확인할 수 있습니다."));
        return body;
    }

    private ActionButton scanPassButton(Player player, long passUntil) {
        if (passUntil > System.currentTimeMillis()) {
            return ActionButton.builder(legacy("§d스캔 패스 적용중"))
                    .tooltip(legacy("§7만료: §f" + passExpireText(passUntil)))
                    .width(180)
                    .build();
        }

        return ActionButton.builder(legacy("§d스캔 패스 구매"))
                .tooltip(legacy("§71달 동안 필드보스 구조물 스캔과 저장 좌표 TP를 사용할 수 있습니다.\n§7가격: §a"
                        + CashPurchaseFormat.formatCash(PASS_PRICE) + CashPurchaseFormat.CASH_ICON))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player p))
                        return;
                    openPassPurchaseDialog(p);
                })))
                .width(180)
                .build();
    }

    public long scanPassPrice() {
        return PASS_PRICE;
    }

    public long scanPassUntil(UUID playerUuid) {
        if (playerUuid == null)
            return 0L;
        return loadPassUntilSafely(playerUuid);
    }

    public boolean hasActiveScanPass(UUID playerUuid) {
        return scanPassUntil(playerUuid) > System.currentTimeMillis();
    }

    public String scanPassExpireText(UUID playerUuid) {
        return passExpireText(scanPassUntil(playerUuid));
    }

    public void openScanPassPurchaseFromCashShop(Player player) {
        openPassPurchaseDialog(player);
    }

    private void openPassPurchaseDialog(Player player) {
        if (player == null)
            return;

        UUID uuid = player.getUniqueId();
        runAsync(() -> {
            long passUntil = loadPassUntilSafely(uuid);
            runMain(() -> showPassPurchaseDialog(player, passUntil));
        });
    }

    private void showPassPurchaseDialog(Player player, long passUntil) {
        if (player == null || !player.isOnline())
            return;

        if (passUntil > System.currentTimeMillis()) {
            openMainDialog(player);
            return;
        }

        long have = plugin.getPlayerInfoManager().getCash(player);
        boolean enoughCash = have >= PASS_PRICE;
        Component confirmBody = CashPurchaseFormat.legacy("§7상품설명:\n필드보스 스캔 패스\n\n"
                + "§d구매 시점부터 30일 동안 적용\n"
                + "§b구조물 세부 목록에서 [구조물 스캔] 사용 가능\n"
                + "§b저장된 좌표 끝의 [TP] 클릭 이동 가능\n"
                + "§7스캔 쿨타임: §e15분\n"
                + "§7TP 쿨타임: §e15분\n"
                + CashPurchaseFormat.cashInfo(have, PASS_PRICE, "구매", "되고 스캔 패스가 적용됩니다."));

        ActionButton buy = ActionButton.builder(CashPurchaseFormat.legacy(enoughCash
                ? CashPurchaseFormat.buyLabel(PASS_PRICE)
                : CashPurchaseFormat.notEnoughLabel(PASS_PRICE)))
                .width(130)
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        buyScanPass(p);
                    }
                })))
                .build();

        ActionButton previous = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        openMainDialog(p);
                    }
                })))
                .build();

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("필드보스 스캔 패스 구매", NamedTextColor.GOLD)
                        .decorate(TextDecoration.BOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(confirmBody, 520)))
                        .build())
                .type(DialogType.multiAction(List.of(buy, previous), previous, 2))));
    }

    private void buyScanPass(Player player) {
        if (player == null)
            return;

        UUID uuid = player.getUniqueId();
        runAsync(() -> {
            long passUntil = loadPassUntilSafely(uuid);
            runMain(() -> completeScanPassPurchase(player, passUntil));
        });
    }

    private void completeScanPassPurchase(Player player, long passUntil) {
        if (player == null || !player.isOnline())
            return;

        if (passUntil > System.currentTimeMillis()) {
            openMainDialog(player);
            return;
        }

        if (!plugin.getPlayerInfoManager().takeCash(player, PASS_PRICE, "필드보스 스캔 패스")) {
            player.sendMessage("§c캐시가 부족합니다.");
            openPassPurchaseDialog(player);
            return;
        }

        UUID uuid = player.getUniqueId();
        long newPassUntil = System.currentTimeMillis() + PASS_DURATION_MS;
        runAsync(() -> {
            boolean saved = savePassUntilSafely(uuid, newPassUntil);
            runMain(() -> {
                if (saved) {
                    if (player.isOnline()) {
                        player.sendMessage("§d필드보스 스캔 패스를 구매했습니다.");
                        openMainDialog(player);
                    }
                } else {
                    plugin.getPlayerInfoManager().addCash(uuid, PASS_PRICE);
                    if (player.isOnline()) {
                        player.sendMessage("§c패스 저장에 실패해서 캐시를 환불했습니다. 다시 시도해주세요.");
                        openMainDialog(player);
                    }
                }
            });
        });
    }

    private String passExpireText(long until) {
        if (until <= System.currentTimeMillis())
            return "만료";
        return PASS_TIME_FORMAT.format(Instant.ofEpochMilli(until));
    }

    private void teleportToSavedRegion(Player player, BossRegionType type, SavedRegion region) {
        if (player == null || type == null || region == null)
            return;

        UUID uuid = player.getUniqueId();
        runAsync(() -> {
            long passUntil = loadPassUntilSafely(uuid);
            runMain(() -> teleportToSavedRegionAfterPassCheck(player, type, region, passUntil));
        });
    }

    private void teleportToSavedRegionAfterPassCheck(Player player, BossRegionType type, SavedRegion region,
            long passUntil) {
        if (player == null || !player.isOnline() || type == null || region == null)
            return;

        if (passUntil <= System.currentTimeMillis()) {
            player.sendMessage("§c필드보스 스캔 패스가 필요합니다.");
            return;
        }
        if (!canAccessTypeInCurrentWorld(player, type)) {
            player.sendMessage("§c현재 마이닝 월드 종류에서는 이 좌표로 이동할 수 없습니다.");
            return;
        }
        if (player.getWorld() == null || !player.getWorld().getName().equals(region.worldName())) {
            player.sendMessage("§c이 구조물 기록은 현재 위치한 마이닝 월드의 기록이 아닙니다.");
            return;
        }

        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        if (!isCooldownExempt(player)) {
            long cooldown = teleportCooldownUntil.getOrDefault(uuid, 0L);
            if (cooldown > now) {
                player.sendMessage("§c아직 필드보스 좌표 TP를 사용할 수 없습니다. §7남은 시간: §f"
                        + formatDuration(cooldown - now));
                return;
            }
        }

        World targetWorld = Bukkit.getWorld(region.worldName());
        if (targetWorld == null || !canAccessTypeInWorld(targetWorld, type)) {
            player.sendMessage("§c이 좌표의 월드를 찾을 수 없거나 현재 구조물 종류와 맞지 않습니다.");
            return;
        }

        Location anchor = new Location(targetWorld, region.x() + 0.5, region.y(), region.z() + 0.5);
        Runnable teleport = () -> {
            if (!player.isOnline())
                return;

            targetWorld.loadChunk(anchor.getBlockX() >> 4, anchor.getBlockZ() >> 4);
            if (plugin.getBossRegionManager() != null) {
                plugin.getBossRegionManager().scanRegionsForChunk(anchor);
            }

            Location teleportTarget = resolveTeleportTarget(type, anchor);
            if (teleportTarget == null) {
                teleportTarget = anchor;
            }
            player.teleport(teleportTarget, PlayerTeleportEvent.TeleportCause.PLUGIN);
            player.sendMessage("§a필드보스 저장 좌표로 이동했습니다.");
        };

        if (!isCooldownExempt(player)) {
            teleportCooldownUntil.put(uuid, now + TELEPORT_COOLDOWN_MS);
        }

        if (plugin.getTeleportDelayManager() != null) {
            plugin.getTeleportDelayManager().start(player, "필드보스 좌표", teleport);
        } else {
            teleport.run();
        }
    }

    private Location resolveTeleportTarget(BossRegionType type, Location anchor) {
        if (type == null || anchor == null || anchor.getWorld() == null || plugin.getBossRegionManager() == null)
            return anchor;

        BossRegion region = plugin.getBossRegionManager().getRegionByLocation(anchor);
        if (region == null || region.getType() != type) {
            region = findNearestCachedRegion(anchor, type);
        }

        if (region != null && region.getType() == type) {
            Location safe = plugin.getBossRegionManager().findBossSpawnLocation(region);
            if (safe != null)
                return safe;
        }

        Location safe = plugin.getBossRegionManager().findBossSpawnLocationNear(anchor);
        return safe != null ? safe : anchor;
    }

    private List<SavedRegion> collapseSavedRegions(BossRegionType type, List<SavedRegion> regions) {
        if (regions == null || regions.isEmpty())
            return List.of();

        Map<String, SavedRegion> collapsed = new LinkedHashMap<>();
        for (SavedRegion region : regions) {
            if (region == null)
                continue;

            BossRegion cached = findCachedRegionForSavedRegion(type, region);
            if (cached != null) {
                collapsed.putIfAbsent(cached.getId(), savedRegionFromCachedRegion(type, cached, region));
                continue;
            }

            collapsed.putIfAbsent(rawSavedRegionKey(region), region);
        }

        return new ArrayList<>(collapsed.values());
    }

    private BossRegion findCachedRegionForSavedRegion(BossRegionType type, SavedRegion region) {
        if (type == null || region == null || plugin.getBossRegionManager() == null)
            return null;

        World world = Bukkit.getWorld(region.worldName());
        if (world == null)
            return null;

        Location anchor = new Location(world, region.x() + 0.5, region.y(), region.z() + 0.5);
        BossRegion cached = plugin.getBossRegionManager().getRegionByLocation(anchor);
        if (cached != null && cached.getType() == type)
            return cached;

        cached = findNearestCachedRegion(anchor, type);
        return cached != null && cached.getType() == type && cached.contains(anchor) ? cached : null;
    }

    private String searchedWorldName(World world) {
        return world == null ? "" : world.getName();
    }

    private SavedRegion savedRegionFromCachedRegion(BossRegionType type, BossRegion region, SavedRegion fallback) {
        Location stable = stableRegionLocation(region);
        if (stable == null || stable.getWorld() == null)
            return fallback;

        int level = region.getBossLevel() > 0
                ? region.getBossLevel()
                : plugin.getBossRegionManager().calcRegionLevel(region);

        return new SavedRegion(
                Math.max(1, level),
                type.getDisplayNameKo(),
                type.getBossTitleKo(),
                stable.getWorld().getName(),
                stable.getBlockX(),
                stable.getBlockY(),
                stable.getBlockZ());
    }

    private String rawSavedRegionKey(SavedRegion region) {
        return "raw|" + region.worldName() + "|" + region.x() + "|" + region.y() + "|" + region.z();
    }

    private boolean isCooldownExempt(Player player) {
        return player != null && "y0x79min".equals(player.getName());
    }

    private String cooldownText(Player player) {
        if (isCooldownExempt(player))
            return "사용 가능";

        long remaining = cooldownUntil.getOrDefault(player.getUniqueId(), 0L) - System.currentTimeMillis();

        return remaining <= 0 ? "사용 가능" : formatDuration(remaining);
    }

    private String teleportCooldownText(Player player) {
        if (isCooldownExempt(player))
            return "사용 가능";

        long remaining = teleportCooldownUntil.getOrDefault(player.getUniqueId(), 0L) - System.currentTimeMillis();

        return remaining <= 0 ? "사용 가능" : formatDuration(remaining);
    }

    private String formatDuration(long millis) {
        long seconds = Math.max(0L, (millis + 999L) / 1000L);
        long minutes = seconds / 60L;
        long remainSeconds = seconds % 60L;

        if (minutes > 0) {
            return minutes + "분 " + remainSeconds + "초";
        }

        return remainSeconds + "초";
    }

    private void saveRegionAsync(RegionSave save, Consumer<SaveResult> callback) {
        if (save == null) {
            runMain(() -> callback.accept(SaveResult.FAILED));
            return;
        }

        runAsync(() -> {
            SaveResult result;
            try {
                result = saveRegionWithRetry(save);
            } catch (RuntimeException ex) {
                plugin.getLogger().warning("[FieldBossFinder] DB 지역 저장 실패: " + rootMessage(ex));
                result = SaveResult.FAILED;
            }
            SaveResult finalResult = result;
            runMain(() -> callback.accept(finalResult));
        });
    }

    private SaveResult saveRegionWithRetry(RegionSave save) {
        RuntimeException last = null;
        for (int attempt = 1; attempt <= DB_SAVE_RETRY_ATTEMPTS; attempt++) {
            try {
                return repository.saveRegion(save);
            } catch (RuntimeException ex) {
                last = ex;
                if (!isTransientDbConflict(ex) || attempt >= DB_SAVE_RETRY_ATTEMPTS) {
                    throw ex;
                }
                if (!sleepBeforeSaveRetry(attempt)) {
                    throw ex;
                }
            }
        }
        throw last == null ? new RuntimeException("Failed to save field boss region.") : last;
    }

    private boolean sleepBeforeSaveRetry(int attempt) {
        try {
            Thread.sleep(DB_SAVE_RETRY_BASE_DELAY_MS * attempt);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    private boolean isTransientDbConflict(Throwable throwable) {
        Throwable cur = throwable;
        while (cur != null) {
            if (cur instanceof SQLException sql) {
                String state = sql.getSQLState();
                int code = sql.getErrorCode();
                if ("40001".equals(state) || code == 1213 || code == 1205) {
                    return true;
                }
            }
            cur = cur.getCause();
        }
        return false;
    }

    private List<SavedRegion> loadRegionsSafely(UUID playerUuid, BossRegionType type, String worldName) {
        try {
            return repository.loadRegions(playerUuid, type, worldName);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("[FieldBossFinder] DB 지역 조회 실패: " + rootMessage(ex));
            return List.of();
        }
    }

    private long loadPassUntilSafely(UUID playerUuid) {
        try {
            return repository.getPassUntil(playerUuid);
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("[FieldBossFinder] DB 스캔 패스 조회 실패: " + rootMessage(ex));
            return 0L;
        }
    }

    private boolean savePassUntilSafely(UUID playerUuid, long passUntil) {
        try {
            repository.setPassUntil(playerUuid, passUntil);
            return true;
        } catch (RuntimeException ex) {
            plugin.getLogger().warning("[FieldBossFinder] DB 스캔 패스 저장 실패: " + rootMessage(ex));
            return false;
        }
    }

    private String currentMiningWorldNameForType(Player player, BossRegionType type) {
        MiningWorldManager mining = plugin.getMiningWorldManager();
        if (mining == null || player == null || player.getWorld() == null || type == null)
            return null;
        World world = player.getWorld();
        if (!canAccessTypeInWorld(world, type))
            return null;
        return world.getName();
    }

    private void runAsync(Runnable runnable) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, runnable);
    }

    private void runMain(Runnable runnable) {
        Bukkit.getScheduler().runTask(plugin, runnable);
    }

    private String rootMessage(Throwable throwable) {
        Throwable cur = rootCause(throwable);
        String message = cur.getMessage();
        return message == null || message.isBlank() ? cur.getClass().getSimpleName() : message;
    }

    private Throwable rootCause(Throwable throwable) {
        Throwable cur = throwable;
        while (cur.getCause() != null) {
            cur = cur.getCause();
        }
        return cur;
    }

    public void invalidateStructureSearches() {
        structureSearchEngine.invalidate();
        searchLockedUntil.clear();
    }

    public void shutdown() {
        structureSearchEngine.close();
        searchLockedUntil.clear();
    }

    private Structure primaryStructure(BossRegionType type) {
        Structure[] structures = type.getStructures();
        return structures.length == 0 ? Structure.MINESHAFT : structures[0];
    }

    private Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }

    private record HighlightedRegion(
            String worldName,
            int x,
            int y,
            int z) {
    }

}
