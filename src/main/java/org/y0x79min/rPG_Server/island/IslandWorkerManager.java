package org.y0x79min.rPG_Server.island;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.ObjectContents;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.Dispenser;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.*;
import org.bukkit.event.*;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDispenseEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.world.StructureGrowEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.jetbrains.annotations.NotNull;
import org.y0x79min.rPG_Server.cash.CashPurchaseFormat;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfo;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;
import org.bukkit.util.Vector;

import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

public class IslandWorkerManager implements Listener {
    private final Map<WorkerData, Inventory> openStorageInventories = new IdentityHashMap<>();
    private static final String TAG_WORKER = "rpg_island_worker";
    private static final String TAG_TEXT = "rpg_island_worker_text";

    private static final int WORKER_CASH_PRICE = 9900;
    private static final int WORKER_POINT_PRICE = 30_000;

    private static final int RANDOM_EXP_SMALL = 100;
    private static final int RANDOM_EXP_BIG = 1000;
    private static final long RANDOM_EXP_SMALL_PRICE = 1_500L;
    private static final int RANDOM_EXP_SMALL_POINT_PRICE = 5_000;
    private static final long RANDOM_EXP_BIG_PRICE = 12_000L;
    private static final int RANDOM_EXP_BIG_POINT_PRICE = 45_000;
    private static final double LUMBERJACK_WORK_EXP_CHANCE = 0.03;
    private static final double FARMER_WORK_EXP_CHANCE = 0.003;
    private static final double BONE_MEAL_SUCCESS_CHANCE = 0.70;

    private static final long LUMBERJACK_RESULT_HOLD_MILLIS = 1000L;
    private static final long FARMER_RESULT_HOLD_MILLIS = 500L;

    private final IslandManager islandManager;
    private final IslandStore store;
    private final Plugin plugin;

    private final Map<UUID, IslandWorkerData> dataMap = new ConcurrentHashMap<>();
    private final Map<UUID, Villager> lumberjackEntities = new ConcurrentHashMap<>();
    private final Map<UUID, Villager> farmerEntities = new ConcurrentHashMap<>();
    private final Map<WorkerTaskKey, BukkitTask> workTasks = new ConcurrentHashMap<>();
    private final Set<UUID> dirtyOwners = ConcurrentHashMap.newKeySet();

    private BukkitTask careTask;
    private BukkitTask missedGrowthTask;
    private BukkitTask autoSaveTask;

    private PlayerInfoManager cachedPim;

    public IslandWorkerManager(IslandManager islandManager) {
        this.islandManager = islandManager;
        this.store = islandManager.getStore();
        this.plugin = islandManager.getPlugin();

        Bukkit.getPluginManager().registerEvents(this, plugin);

        removeAllWorkerTexts();
        removeAllWorkerEntities();

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            respawnSummonedWorkers();
            refreshAllForceLoadedChunks();
        }, 20L);

        startTasks();
    }

    public static boolean isIslandWorker(Entity entity) {
        if (entity == null)
            return false;
        if (entity.getScoreboardTags().contains(TAG_WORKER))
            return true;
        for (String tag : entity.getScoreboardTags()) {
            if (tag.startsWith("rpg_worker_owner_") || tag.startsWith("rpg_worker_type_"))
                return true;
        }
        return false;
    }

    public void shutdown() {
        cancelAllWorkTasks();
        if (careTask != null)
            careTask.cancel();
        if (missedGrowthTask != null)
            missedGrowthTask.cancel();
        if (autoSaveTask != null)
            autoSaveTask.cancel();

        saveDirty();

        removeAllWorkerTexts();
        removeAllWorkerEntities();

        clearAllForceLoadedChunks();
    }

    public boolean isPurchased(UUID owner, WorkerType type) {
        IslandWorkerData d = getData(owner);
        WorkerData w = d.get(type);
        return w.purchased;
    }

    public boolean isSummoned(UUID owner, WorkerType type) {
        IslandWorkerData d = getData(owner);
        WorkerData w = d.get(type);
        return w.purchased && w.summoned;
    }

    public int clearTrackedLumberjackLeaves(UUID owner) {
        if (owner == null)
            return 0;

        IslandWorkerData d = getData(owner);
        WorkerData w = d.lumberjack;
        if (!w.purchased)
            return 0;

        int removed = 0;
        boolean changed = false;

        for (GrownTreeData tree : w.grownTrees.values()) {
            if (tree == null || tree.leaves.isEmpty())
                continue;

            Iterator<BlockPos> it = tree.leaves.iterator();
            while (it.hasNext()) {
                BlockPos pos = it.next();
                boolean removeFromList = false;

                try {
                    Block block = pos.block();
                    if (!isTrackedLeafInsideOwnerFarm(owner, pos, block)) {
                        removeFromList = true;
                    } else if (isNaturalLeaf(block)) {
                        block.setType(Material.AIR, false);
                        removed++;
                        removeFromList = true;
                    } else if (isLeaves(block.getType())) {
                        removeFromList = true;
                    } else if (!isLeaves(block.getType())) {
                        removeFromList = true;
                    }
                } catch (Throwable ignored) {
                    removeFromList = true;
                }

                if (removeFromList) {
                    it.remove();
                    changed = true;
                }
            }
        }

        if (changed) {
            if (w.workMode == WorkMode.LEAVES) {
                w.workMode = WorkMode.NONE;
            }
            markDirty(owner);
        }

        return removed;
    }

    public void buyWorker(Player p, WorkerType type) {
        if (p == null || type == null)
            return;
        UUID owner = p.getUniqueId();

        if (!isPlayerAtOwnIsland(p)) {
            p.sendMessage("§c본인 팜에서만 구매할 수 있습니다.");
            return;
        }

        IslandWorkerData d = getData(owner);
        WorkerData w = d.get(type);

        if (w.purchased) {
            openManageDialog(p, type, "이미 구매한 고용인입니다.");
            return;
        }

        PlayerInfoManager pim = pim();
        if (pim == null) {
            p.sendMessage("§cPlayerInfoManager를 찾을 수 없습니다.");
            return;
        }

        PlayerInfo info = pim.getOrLoad(owner);
        if (info == null) {
            p.sendMessage("§cPlayerInfo를 찾을 수 없습니다.");
            return;
        }

        if (info.getCash() < WORKER_CASH_PRICE) {
            p.sendMessage("§c캐시가 부족합니다.");
            return;
        }

        if (!pim.takeCash(p, WORKER_CASH_PRICE, type.displayName + " 고용")) {
            p.sendMessage("§c캐시 차감에 실패했습니다.");
            return;
        }

        w.purchased = true;
        w.summoned = false;

        markDirty(owner);

        openManageDialog(p, type, "구매 완료!");
    }

    public void buyWorkerWithPoints(Player p, WorkerType type) {
        if (p == null || type == null)
            return;
        UUID owner = p.getUniqueId();

        if (!isPlayerAtOwnIsland(p)) {
            p.sendMessage("§c본인 섬에서만 구매할 수 있습니다.");
            return;
        }

        IslandWorkerData d = getData(owner);
        WorkerData w = d.get(type);
        if (w.purchased) {
            openManageDialog(p, type, "이미 구매한 고용인입니다.");
            return;
        }

        PlayerState state = playerState(p);
        if (state == null) {
            p.sendMessage("§c플레이어 데이터를 찾을 수 없습니다.");
            return;
        }

        boolean paid = type == WorkerType.FARMER
                ? state.takeFarmingPoints(WORKER_POINT_PRICE)
                : state.takeLumberPoints(WORKER_POINT_PRICE);
        if (!paid) {
            openManageDialog(p, type, type == WorkerType.FARMER
                    ? "농사 포인트가 부족합니다."
                    : "벌목 포인트가 부족합니다.");
            return;
        }

        w.purchased = true;
        w.summoned = false;
        savePlayerState(p, state);
        markDirty(owner);

        openManageDialog(p, type, "포인트 구매 완료!");
    }

    public void toggleSummon(Player p, WorkerType type) {
        if (p == null || type == null)
            return;

        boolean ok = toggleSummonOnly(p, type);
        if (!ok)
            return;

        openManageDialog(p, type, null);
    }

    public boolean toggleSummonOnly(Player p, WorkerType type) {
        if (p == null || type == null)
            return false;
        UUID owner = p.getUniqueId();

        if (!isPlayerAtOwnIsland(p)) {
            p.sendMessage("§c본인 팜에서만 사용할 수 있습니다.");
            return false;
        }

        IslandWorkerData d = getData(owner);
        WorkerData w = d.get(type);

        if (!w.purchased) {
            p.sendMessage("§c먼저 고용인을 구매해야 합니다.");
            return false;
        }

        if (w.summoned) {
            unsummon(owner, type, false);
            p.sendMessage("§e" + type.displayName + " 소환을 해제했습니다.");
        } else {
            summon(owner, type, p);
            p.sendMessage("§a" + type.displayName + "을 소환했습니다.");
        }

        refreshForceLoadedChunks(owner);
        markDirty(owner);

        return true;
    }

    public void openManageDialog(Player p, WorkerType type, String message) {
        openManageDialog(p, type, message, null);
    }

    private ActionButton workerLevelStatsButton(WorkerType type) {
        return ActionButton
                .builder(Component.text("레벨별 능력치 확인", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .tooltip(Component.text(type.displayName + "의 레벨별 능력치를 확인합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;

                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> openWorkerLevelStatsDialog(pl, type));
                })))
                .width(160)
                .build();
    }

    private void openWorkerLevelStatsDialog(Player p, WorkerType type) {
        if (p == null || type == null)
            return;

        List<Component> lines = new ArrayList<>();

        lines.add(Component.text("§7『 §f§l" + type.displayName + " 레벨별 능력치 §7』"));
        lines.add(Component.empty());

        lines.add(Component.text("§e§l수확속도"));
        for (int lv = 1; lv <= 10; lv++) {
            lines.add(Component.text("§fLv." + lv + " §7| §f"
                    + formatSeconds(harvestMillis(type, lv)) + "초"));
        }

        lines.add(Component.empty());

        lines.add(Component.text("§e§l창고크기"));
        for (int lv = 1; lv <= 9; lv++) {
            lines.add(Component.text("§fLv." + lv + " §7| §f"
                    + storageSlots(lv) + "칸"));
        }

        lines.add(Component.empty());

        lines.add(Component.text(type == WorkerType.LUMBERJACK
                ? "§e§l묘목관리"
                : "§e§l작물관리"));

        for (int lv = 1; lv <= 10; lv++) {
            if (type == WorkerType.LUMBERJACK) {
                lines.add(Component.text("§fLv." + lv + " §7| §f"
                        + careIntervalSeconds(lv) + "초마다 §7/ §f최대 "
                        + lumberjackCareTargets(lv) + "개 묘목"));
            } else {
                lines.add(Component.text("§fLv." + lv + " §7| §f"
                        + careIntervalSeconds(lv) + "초마다 §7/ §f최대 "
                        + farmerCareTargets(lv) + "개 작물"));
            }
        }

        lines.add(Component.empty());

        lines.add(Component.text("§e§l수확효율"));
        for (int lv = 1; lv <= 10; lv++) {
            lines.add(Component.text("§fLv." + lv + " §7| §f"
                    + efficiencyChancePercent(lv) + "% 확률 §7/ §f최대 +"
                    + efficiencyMaxExtra(lv) + "개"));
        }

        lines.add(Component.empty());
        lines.add(Component.text("§8※ 실제 다음 작업 시작은 결과 표시 시간 때문에 약간 늦어질 수 있습니다."));
        lines.add(Component.text(type == WorkerType.LUMBERJACK
                ? "§8나무꾼은 작업 후 약 1초 표시 시간이 있습니다."
                : "§8농부는 작업 후 약 0.5초 표시 시간이 있습니다."));

        Component body = Component.join(JoinConfiguration.newlines(), lines);

        DialogBase base = DialogBase
                .builder(Component.text(type.displayName + " 레벨별 능력치", NamedTextColor.GOLD)
                        .decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(body, 620)))
                .build();

        ActionButton back = ActionButton.builder(Component.text("돌아가기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;

                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> openManageDialog(pl, type, null));
                })))
                .width(120)
                .build();

        p.showDialog(Dialog.create(b -> b.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(back), back, 1))));
    }

    public void openManageDialog(Player p, WorkerType type, String message, Map<String, Integer> addedExp) {
        if (p == null || type == null)
            return;

        UUID owner = p.getUniqueId();
        IslandWorkerData d = getData(owner);
        WorkerData w = d.get(type);

        List<Component> lines = new ArrayList<>();

        lines.add(Component.text("§7『 §f§l" + type.displayName + " 관리 §7』"));
        lines.add(Component.empty());

        if (message != null && !message.isBlank()) {
            lines.add(Component.text(message, NamedTextColor.GREEN).decorate(TextDecoration.BOLD));
            lines.add(Component.empty());
        }

        if (!w.purchased) {
            lines.add(Component.text("§c아직 구매하지 않은 고용인입니다."));
            lines.add(Component.empty()
                    .append(Component.text("§f가격: §a§l" + fmt(WORKER_CASH_PRICE) + " 캐시 §7/ "))
                    .append(workerPointSprite(type))
                    .append(Component.text(" §f§l" + fmt(WORKER_POINT_PRICE))));
            lines.add(Component.empty());
            appendWorkerGuide(lines, type);
        } else {
            lines.add(Component.text("§f상태: " + (w.summoned ? "§a소환중" : "§7소환해제")));
            lines.add(Component.empty());

            lines.add(statLine(
                    "수확속도",
                    w.stats.harvestSpeed,
                    workerStatTooltip(type, "harvestSpeed", w.stats.harvestSpeed),
                    addedExpValue(addedExp, "harvestSpeed")));

            lines.add(statLine(
                    "창고크기",
                    w.stats.storageSize,
                    workerStatTooltip(type, "storageSize", w.stats.storageSize),
                    addedExpValue(addedExp, "storageSize")));

            lines.add(statLine(
                    type == WorkerType.LUMBERJACK ? "묘목관리" : "작물관리",
                    w.stats.care,
                    workerStatTooltip(type, "care", w.stats.care),
                    addedExpValue(addedExp, "care")));

            lines.add(statLine(
                    "수확효율",
                    w.stats.efficiency,
                    workerStatTooltip(type, "efficiency", w.stats.efficiency),
                    addedExpValue(addedExp, "efficiency")));

            lines.add(Component.empty());
            lines.add(Component
                    .text("§7창고 사용 칸: §f" + usedSlots(w.storage) + " / " + storageSlots(w.stats.storageSize.level)));
            lines.add(Component.empty());

            appendWorkerGuide(lines, type);
        }

        Component body = Component.join(JoinConfiguration.newlines(), lines);

        DialogBase base = DialogBase
                .builder(Component.text(type.displayName + " 관리", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(body, 560)))
                .build();

        List<ActionButton> buttons = new ArrayList<>();

        if (!w.purchased) {
            buttons.add(ActionButton.builder(Component.text("캐시 구매 [ -" + fmt(WORKER_CASH_PRICE) + "💵 ]", NamedTextColor.GREEN)
                    .decorate(TextDecoration.BOLD))
                    .tooltip(workerBuyTooltip(type))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (!(aud instanceof Player pl))
                            return;
                        aud.closeDialog();
                        Bukkit.getScheduler().runTask(plugin, () -> openWorkerBuyConfirm(pl, type));
                    })))
                    .width(160)
                    .build());

            buttons.add(ActionButton.builder(Component.text("포인트구매 [ -" + fmt(WORKER_POINT_PRICE) + " ", NamedTextColor.WHITE)
                    .decorate(TextDecoration.BOLD)
                    .append(workerPointSprite(type))
                    .append(Component.text(" ]", NamedTextColor.WHITE).decorate(TextDecoration.BOLD)))
                    .tooltip(Component.empty()
                            .append(Component.text("필요 포인트: ", NamedTextColor.GRAY))
                            .append(workerPointSprite(type))
                            .append(Component.text(" " + fmt(WORKER_POINT_PRICE), NamedTextColor.WHITE)))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (!(aud instanceof Player pl))
                            return;
                        aud.closeDialog();
                        Bukkit.getScheduler().runTask(plugin, () -> openWorkerPointBuyConfirm(pl, type));
                    })))
                    .width(160)
                    .build());

            buttons.add(workerLevelStatsButton(type));

            ActionButton back = ActionButton.builder(Component.text("돌아가기", NamedTextColor.GRAY))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (!(aud instanceof Player pl))
                            return;
                        aud.closeDialog();

                        Bukkit.getScheduler().runTask(plugin, () -> {
                            islandManager.getDialogs().openManage(pl);
                        });
                    })))
                    .width(120)
                    .build();

            p.showDialog(Dialog.create(b -> b.empty()
                    .base(base)
                    .type(DialogType.multiAction(buttons, back, 2))));
            return;
        }

        // 버튼 배치:
        // [랜덤 경험치 100] [랜덤 경험치 1000] - 모든 스킬 만렙이면 숨김
        // [창고 열기] [소환/소환해제]
        if (!isAllStatsMaxed(w)) {
            buttons.add(ActionButton
                    .builder(Component.text("랜덤 경험치 100EXP 구매", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                    .tooltip(Component.text("캐시 §a" + fmt(RANDOM_EXP_SMALL_PRICE)
                            + "💵§7으로 랜덤 경험치 100EXP을 구매합니다. \n경험치 100EXP가 랜덤으로 분배되어 각 스킬에 적용됩니다.\n최대레벨에도 분배됩니다. 주의하세요.",
                            NamedTextColor.GRAY))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (!(aud instanceof Player pl))
                            return;
                        aud.closeDialog();
                        Bukkit.getScheduler().runTask(plugin, () -> openRandomExpPaySelect(pl, type, RANDOM_EXP_SMALL));
                    })))
                    .width(160)
                    .build());

            buttons.add(ActionButton
                    .builder(Component.text("랜덤 경험치 1000EXP 구매", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                    .tooltip(Component.text("캐시 §a" + fmt(RANDOM_EXP_BIG_PRICE)
                            + "💵§7으로 랜덤 경험치 1000EXP을 구매합니다. \n경험치 1000EXP가 랜덤으로 분배되어 각 스킬에 적용됩니다.\n최대레벨에도 분배됩니다. 주의하세요.",
                            NamedTextColor.GRAY))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (!(aud instanceof Player pl))
                            return;
                        aud.closeDialog();
                        Bukkit.getScheduler().runTask(plugin, () -> openRandomExpPaySelect(pl, type, RANDOM_EXP_BIG));
                    })))
                    .width(160)
                    .build());
        }

        buttons.add(ActionButton.builder(Component.text("창고 열기", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .tooltip(Component.text(type.displayName + "이 모은 아이템 창고를 엽니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> openStorage(pl, type));
                })))
                .width(160)
                .build());

        buttons.add(
                ActionButton
                        .builder(Component
                                .text(w.summoned ? "소환해제" : "소환하기",
                                        w.summoned ? NamedTextColor.RED : NamedTextColor.GREEN)
                                .decorate(TextDecoration.BOLD))
                        .tooltip(Component.text(w.summoned
                                ? "소환을 해제합니다. 기억해둔 작업 대상은 초기화됩니다."
                                : "내 팜에 " + type.displayName + "을 소환합니다.", NamedTextColor.GRAY))
                        .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                            if (!(aud instanceof Player pl))
                                return;
                            aud.closeDialog();
                            Bukkit.getScheduler().runTask(plugin, () -> toggleSummon(pl, type));
                        })))
                        .width(160)
                        .build());
        buttons.add(workerLevelStatsButton(type));

        ActionButton back = ActionButton.builder(Component.text("돌아가기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();

                    Bukkit.getScheduler().runTask(plugin, () -> {
                        islandManager.getDialogs().openManage(pl);
                    });
                })))
                .width(120)
                .build();

        p.showDialog(Dialog.create(b -> b.empty()
                .base(base)
                .type(DialogType.multiAction(buttons, back, 2))));
    }

    public void openWorkerBuyConfirm(Player p, WorkerType type) {
        if (p == null || type == null)
            return;

        UUID owner = p.getUniqueId();

        if (!isPlayerAtOwnIsland(p)) {
            p.sendMessage("§c본인 팜에서만 구매할 수 있습니다.");
            return;
        }

        IslandWorkerData d = getData(owner);
        WorkerData w = d.get(type);

        if (w.purchased) {
            openManageDialog(p, type, "이미 구매한 고용인입니다.");
            return;
        }

        PlayerInfoManager pim = pim();
        if (pim == null) {
            p.sendMessage("§cPlayerInfoManager를 찾을 수 없습니다.");
            return;
        }

        PlayerInfo info = pim.getOrLoad(owner);
        if (info == null) {
            p.sendMessage("§cPlayerInfo를 찾을 수 없습니다.");
            return;
        }

        long haveCash = info.getCash();
        long afterCash = haveCash - WORKER_CASH_PRICE;

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(CashPurchaseFormat.legacy("§7상품설명:\n" + type.displayName + " 고용인\n\n"
                + workerBuyGuideText(type)
                + CashPurchaseFormat.cashInfo(haveCash, WORKER_CASH_PRICE, "구매", "되고 고용인이 지급됩니다.")), 540));

        DialogBase base = DialogBase.builder(Component.text("구매 확인", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        ActionButton buy;

        if (afterCash < 0) {
            buy = ActionButton.builder(CashPurchaseFormat.legacy(CashPurchaseFormat.notEnoughLabel(WORKER_CASH_PRICE)))
                    .action(null)
                    .width(120)
                    .build();
        } else {
            buy = ActionButton.builder(CashPurchaseFormat.legacy(CashPurchaseFormat.buyLabel(WORKER_CASH_PRICE)))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (!(aud instanceof Player pl))
                            return;
                        aud.closeDialog();

                        Bukkit.getScheduler().runTask(plugin, () -> buyWorker(pl, type));
                    })))
                    .width(120)
                    .build();
        }

        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();

                    Bukkit.getScheduler().runTask(plugin, () -> openManageDialog(pl, type, null));
                })))
                .width(120)
                .build();

        p.showDialog(Dialog.create(b -> b.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(buy, cancel), cancel, 2))));
    }

    public void openWorkerPointBuyConfirm(Player p, WorkerType type) {
        if (p == null || type == null)
            return;
        UUID owner = p.getUniqueId();

        if (!isPlayerAtOwnIsland(p)) {
            p.sendMessage("§c본인 섬에서만 구매할 수 있습니다.");
            return;
        }

        WorkerData w = getData(owner).get(type);
        if (w.purchased) {
            openManageDialog(p, type, "이미 구매한 고용인입니다.");
            return;
        }

        PlayerState state = playerState(p);
        if (state == null)
            return;

        int have = workerPointBalance(state, type);
        Component point = workerPointSprite(type)
                .append(Component.text(" " + fmt(have) + " / " + fmt(WORKER_POINT_PRICE), NamedTextColor.WHITE));

        List<DialogBody> body = List.of(DialogBody.plainMessage(Component.empty()
                .append(Component.text(type.displayName + " 고용인을 포인트로 구매하시겠습니까?\n\n", NamedTextColor.WHITE))
                .append(Component.text("필요 포인트: ", NamedTextColor.GRAY))
                .append(workerPointSprite(type))
                .append(Component.text(" " + fmt(WORKER_POINT_PRICE), NamedTextColor.WHITE)
                        .decorate(TextDecoration.BOLD))
                .append(Component.text("\n보유 포인트: ", NamedTextColor.GRAY))
                .append(point), 520));

        ActionButton buy = ActionButton.builder(have < WORKER_POINT_PRICE
                ? Component.text("포인트 부족", NamedTextColor.DARK_GRAY).decorate(TextDecoration.BOLD)
                : Component.text("구매하기", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .action(have < WORKER_POINT_PRICE ? null : DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> buyWorkerWithPoints(pl, type));
                })))
                .width(120)
                .build();

        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> openManageDialog(pl, type, null));
                })))
                .width(120)
                .build();

        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("포인트 구매", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(List.of(buy, cancel), cancel, 2))));
    }

    private Component statLine(String name, WorkerStat stat, Component tooltip, int added) {
        Component line = Component.text("§f" + name + " §7Lv.§e" + stat.level + " §8| ");

        if (stat.level >= stat.maxLevel) {
            line = line.append(Component.text("최대 레벨", NamedTextColor.GOLD).decorate(TextDecoration.BOLD));
        } else {
            int need = stat.level * 100;
            line = line.append(Component.text("EXP ", NamedTextColor.GRAY))
                    .append(Component.text(stat.exp + " / " + need, NamedTextColor.WHITE));
        }

        if (added > 0) {
            line = line.append(Component.text("  +", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                    .append(Component.text(added, NamedTextColor.GREEN).decorate(TextDecoration.BOLD));
        }

        return line.hoverEvent(tooltip);
    }

    private int addedExpValue(Map<String, Integer> addedExp, String key) {
        if (addedExp == null || key == null)
            return 0;
        return Math.max(0, addedExp.getOrDefault(key, 0));
    }

    private void tryGainWorkExp(WorkerData worker, double chance) {
        if (worker == null || worker.stats == null)
            return;
        if (chance <= 0.0)
            return;
        if (ThreadLocalRandom.current().nextDouble() >= chance)
            return;

        worker.stats.addOneRandomAvailableExp();
    }

    private boolean isAllStatsMaxed(WorkerData worker) {
        if (worker == null || worker.stats == null)
            return false;

        return isMaxed(worker.stats.harvestSpeed)
                && isMaxed(worker.stats.storageSize)
                && isMaxed(worker.stats.care)
                && isMaxed(worker.stats.efficiency);
    }

    private boolean isMaxed(WorkerStat stat) {
        return stat != null && stat.level >= stat.maxLevel;
    }

    private Component workerStatTooltip(WorkerType type, String statKey, WorkerStat stat) {
        List<Component> lines = new ArrayList<>();

        boolean max = stat.level >= stat.maxLevel;

        switch (statKey) {
            case "harvestSpeed" -> {
                if (type == WorkerType.LUMBERJACK) {
                    lines.add(Component.text("나무 원목 하나와 나뭇잎 전체를 캐는 속도입니다.", NamedTextColor.WHITE));
                } else {
                    lines.add(Component.text("다 자란 농작물 하나를 수확하고 다시 심는 속도입니다.", NamedTextColor.WHITE));
                }

                lines.add(Component.empty());
                lines.add(Component.text("현재 레벨: ", NamedTextColor.GRAY)
                        .append(Component.text(formatSeconds(harvestMillis(type, stat.level)), NamedTextColor.YELLOW))
                        .append(Component.text("초", NamedTextColor.GRAY)));

                if (!max) {
                    lines.add(Component.text("다음 레벨: ", NamedTextColor.GRAY)
                            .append(Component.text(formatSeconds(harvestMillis(type, stat.level + 1)),
                                    NamedTextColor.GREEN))
                            .append(Component.text("초", NamedTextColor.GRAY)));
                }
            }

            case "storageSize" -> {
                if (type == WorkerType.LUMBERJACK) {
                    lines.add(Component.text("벌목한 나무 원목과 나뭇잎에서 나온 나뭇가지, 사과를 저장하는 창고 크기입니다.", NamedTextColor.WHITE));
                    lines.add(Component.text("창고의 원목을 클릭해 꺼내면 강화 전용 원목으로 적립됩니다.", NamedTextColor.GRAY));
                } else {
                    lines.add(Component.text("수확한 밀, 당근, 감자, 비트와 씨앗을 저장하는 창고 크기입니다.", NamedTextColor.WHITE));
                }

                lines.add(Component.empty());
                lines.add(Component.text("현재 레벨: ", NamedTextColor.GRAY)
                        .append(Component.text(storageSlots(stat.level) + "칸", NamedTextColor.YELLOW)));

                if (!max) {
                    lines.add(Component.text("다음 레벨: ", NamedTextColor.GRAY)
                            .append(Component.text(storageSlots(stat.level + 1) + "칸", NamedTextColor.GREEN)));
                }
            }

            case "care" -> {
                if (type == WorkerType.LUMBERJACK) {
                    lines.add(Component.text("등록된 참나무 묘목에 일정 주기마다 뼈가루 효과를 부여합니다.", NamedTextColor.WHITE));
                    lines.add(Component.text("묘목이 실제로 없으면 관리 대상에서 제거됩니다.", NamedTextColor.GRAY));
                    lines.add(Component.text("관리 대상 중 랜덤으로 선택하며, 대상이 부족하면 중복 적용될 수 있습니다.", NamedTextColor.GRAY));
                } else {
                    lines.add(Component.text("등록된 덜 자란 농작물에 일정 주기마다 뼈가루 효과를 부여합니다.", NamedTextColor.WHITE));
                    lines.add(Component.text("작물이 실제로 없으면 관리 대상에서 제거됩니다.", NamedTextColor.GRAY));
                    lines.add(Component.text("작물이 다 자라면 수확 대상으로 이동합니다.", NamedTextColor.GRAY));
                    lines.add(Component.text("미성장 작물 중 랜덤으로 선택하며, 대상이 부족하면 중복 적용될 수 있습니다.", NamedTextColor.GRAY));
                }

                lines.add(Component.empty());

                if (type == WorkerType.LUMBERJACK) {
                    lines.add(Component.text("현재 레벨: ", NamedTextColor.GRAY)
                            .append(Component.text(careIntervalSeconds(stat.level) + "초마다", NamedTextColor.YELLOW))
                            .append(Component.text(" / ", NamedTextColor.DARK_GRAY))
                            .append(Component.text("최대 " + lumberjackCareTargets(stat.level) + "개 묘목",
                                    NamedTextColor.YELLOW)));

                    if (!max) {
                        lines.add(Component.text("다음 레벨: ", NamedTextColor.GRAY)
                                .append(Component.text(careIntervalSeconds(stat.level + 1) + "초마다",
                                        NamedTextColor.GREEN))
                                .append(Component.text(" / ", NamedTextColor.DARK_GRAY))
                                .append(Component.text("최대 " + lumberjackCareTargets(stat.level + 1) + "개 묘목",
                                        NamedTextColor.GREEN)));
                    }
                } else {
                    lines.add(Component.text("현재 레벨: ", NamedTextColor.GRAY)
                            .append(Component.text(careIntervalSeconds(stat.level) + "초마다", NamedTextColor.YELLOW))
                            .append(Component.text(" / ", NamedTextColor.DARK_GRAY))
                            .append(Component.text("최대 " + farmerCareTargets(stat.level) + "개 작물",
                                    NamedTextColor.YELLOW)));

                    if (!max) {
                        lines.add(Component.text("다음 레벨: ", NamedTextColor.GRAY)
                                .append(Component.text(careIntervalSeconds(stat.level + 1) + "초마다",
                                        NamedTextColor.GREEN))
                                .append(Component.text(" / ", NamedTextColor.DARK_GRAY))
                                .append(Component.text("최대 " + farmerCareTargets(stat.level + 1) + "개 작물",
                                        NamedTextColor.GREEN)));
                    }
                }
            }

            case "efficiency" -> {
                if (type == WorkerType.LUMBERJACK) {
                    lines.add(Component.text("원목을 캘 때 추가 원목을 획득할 확률입니다.", NamedTextColor.WHITE));
                } else {
                    lines.add(Component.text("농작물을 수확할 때 추가 수확물을 획득할 확률입니다.", NamedTextColor.WHITE));
                }

                lines.add(Component.text("성공 시 1개부터 최대 추가 개수까지 랜덤으로 더 획득합니다.", NamedTextColor.GRAY));

                lines.add(Component.empty());
                lines.add(Component.text("현재 레벨: ", NamedTextColor.GRAY)
                        .append(Component.text(efficiencyChancePercent(stat.level) + "% 확률", NamedTextColor.YELLOW))
                        .append(Component.text(" / ", NamedTextColor.DARK_GRAY))
                        .append(Component.text("최대 +" + efficiencyMaxExtra(stat.level) + "개", NamedTextColor.YELLOW)));

                if (!max) {
                    lines.add(Component.text("다음 레벨: ", NamedTextColor.GRAY)
                            .append(Component.text(efficiencyChancePercent(stat.level + 1) + "% 확률",
                                    NamedTextColor.GREEN))
                            .append(Component.text(" / ", NamedTextColor.DARK_GRAY))
                            .append(Component.text("최대 +" + efficiencyMaxExtra(stat.level + 1) + "개",
                                    NamedTextColor.GREEN)));
                }
            }

            default -> lines.add(Component.text("능력치 정보가 없습니다.", NamedTextColor.GRAY));
        }

        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private int lumberjackCareTargets(int level) {
        level = clamp(level, 1, 10);
        return (int) Math.ceil(level / 3.0);
    }

    private int farmerCareTargets(int level) {
        return clamp(level, 1, 10) * 2;
    }

    private void appendWorkerGuide(List<Component> lines, WorkerType type) {
        lines.add(Component.text("§7『 §f§l설명서 §7』"));

        if (type == WorkerType.LUMBERJACK) {
            lines.add(Component.text("§f나무꾼은 소환된 뒤에 심어진 §a참나무 묘목§f과,"));
            lines.add(Component.text("§f그 묘목에서 자란 나무만 기억하고 벌목합니다."));
            lines.add(Component.text("§f창고의 원목은 클릭해 꺼낼 때 §a강화 전용 원목§f으로 적립됩니다."));
            lines.add(Component.empty());
            lines.add(Component.text("§e주의: §f소환 후 등록된 묘목에서 자란 나무는"));
            lines.add(Component.text("§f나무꾼이 작업 대상으로 인식하면 자동으로 벌목합니다."));
            lines.add(Component.empty());
            lines.add(Component.text("§7소환해제를 하면 기억해둔 묘목과 자란 나무 정보를 잊습니다."));
            lines.add(Component.text("§7다시 소환한 뒤에는 캐게 만들 위치에 묘목을 다시 심어야 합니다."));
        } else {
            lines.add(Component.text("§f농부는 소환된 뒤에 심어진 §a밀, 당근, 감자, 비트§f를"));
            lines.add(Component.text("§f기억하고, 다 자라면 수확한 뒤 같은 위치에 다시 심습니다."));
            lines.add(Component.empty());
            lines.add(Component.text("§e주의: §f소환 후 등록된 작물은 다 자라는 순간"));
            lines.add(Component.text("§f농부가 작업 대상으로 인식하면 자동으로 수확합니다."));
            lines.add(Component.empty());
            lines.add(Component.text("§7소환해제를 하면 기억해둔 작물과 다 자란 작물 정보를 잊습니다."));
            lines.add(Component.text("§7다시 소환한 뒤에는 관리할 위치에 작물을 다시 심어야 합니다."));
        }
    }

    private Component workerBuyTooltip(WorkerType type) {
        List<Component> lines = new ArrayList<>();

        lines.add(Component.text(type.displayName + " 구매", NamedTextColor.GOLD).decorate(TextDecoration.BOLD));
        lines.add(Component.text("가격: " + fmt(WORKER_CASH_PRICE) + " 캐시 또는 ", NamedTextColor.GREEN)
                .append(workerPointSprite(type))
                .append(Component.text(" " + fmt(WORKER_POINT_PRICE), NamedTextColor.WHITE)));
        lines.add(Component.empty());

        if (type == WorkerType.LUMBERJACK) {
            lines.add(Component.text("소환 후 심어진 참나무 묘목과", NamedTextColor.GRAY));
            lines.add(Component.text("그 묘목에서 자란 나무만 벌목합니다.", NamedTextColor.GRAY));
            lines.add(Component.text("소환해제 시 기억한 작업 대상은 초기화되어 재소환 해도 벌목하지 않습니다.", NamedTextColor.RED));
        } else {
            lines.add(Component.text("소환 후 심어진 밀, 당근, 감자, 비트를", NamedTextColor.GRAY));
            lines.add(Component.text("기억하고 다 자라면 수확 후 다시 심습니다.", NamedTextColor.GRAY));
            lines.add(Component.text("소환해제 시 기억한 작업 대상은 초기화되어 재소환 해도 수확하지 않습니다.", NamedTextColor.RED));
        }

        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private Component workerBuyGuideBody(WorkerType type) {
        List<Component> lines = new ArrayList<>();

        if (type == WorkerType.LUMBERJACK) {
            lines.add(Component.text("나무꾼은 소환된 뒤에 심어진 참나무 묘목과", NamedTextColor.WHITE));
            lines.add(Component.text("그 묘목에서 자란 나무만 벌목합니다.", NamedTextColor.WHITE));
            lines.add(Component.text("창고의 원목은 클릭해 꺼내면 강화 전용 원목으로 적립됩니다.", NamedTextColor.WHITE));
            lines.add(Component.empty());
            lines.add(Component.text("소환 후 등록된 묘목에서 자란 나무는 자동 벌목 대상이 되니 주의하세요.", NamedTextColor.YELLOW));
            lines.add(Component.text("소환해제 시 기억해둔 묘목과 자란 나무 정보는 초기화되어 재소환 해도 벌목하지 않습니다.", NamedTextColor.GRAY));
        } else {
            lines.add(Component.text("농부는 소환된 뒤에 심어진 밀, 당근, 감자, 비트를 기억합니다.", NamedTextColor.WHITE));
            lines.add(Component.text("작물이 다 자라면 수확하고 같은 위치에 다시 심습니다.", NamedTextColor.WHITE));
            lines.add(Component.empty());
            lines.add(Component.text("소환 후 등록된 작물은 자동 수확 대상이 되니 주의하세요.", NamedTextColor.YELLOW));
            lines.add(Component.text("소환해제 시 기억해둔 작물 정보는 초기화되어 재소환 해도 수확하지 않습니다.", NamedTextColor.GRAY));
        }

        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private String workerBuyGuideText(WorkerType type) {
        if (type == WorkerType.LUMBERJACK) {
            return "§f나무꾼은 소환된 뒤에 심어진 참나무 묘목과\n"
                    + "§f그 묘목에서 자란 나무만 벌목합니다.\n\n"
                    + "§f창고의 원목은 클릭해 꺼내면 강화 전용 원목으로 적립됩니다.\n\n"
                    + "§e소환 후 등록된 묘목에서 자란 나무는 자동 벌목 대상이 되니 주의하세요.\n"
                    + "§7소환해제 시 기억해둔 묘목과 자란 나무 정보는 초기화되어 재소환 해도 벌목하지 않습니다.";
        }

        return "§f농부는 소환된 뒤에 심어진 밀, 당근, 감자, 비트를 기억합니다.\n"
                + "§f작물이 다 자라면 수확하고 같은 위치에 다시 심습니다.\n\n"
                + "§e소환 후 등록된 작물은 자동 수확 대상이 되니 주의하세요.\n"
                + "§7소환해제 시 기억해둔 작물 정보는 초기화되어 재소환 해도 수확하지 않습니다.";
    }

    private String formatSeconds(long millis) {
        return String.format("%.1f", millis / 1000.0);
    }

    private int careIntervalSeconds(int level) {
        level = clamp(level, 1, 10);
        return 120 - level * 6;
    }

    private int efficiencyChancePercent(int level) {
        level = clamp(level, 1, 10);
        return level * 3;
    }

    private int efficiencyMaxExtra(int level) {
        level = clamp(level, 1, 10);
        return (int) Math.ceil(level / 3.0);
    }

    public void openRandomExpPaySelect(Player p, WorkerType type, int amount) {
        if (p == null || type == null)
            return;

        WorkerData w = getData(p.getUniqueId()).get(type);
        if (!w.purchased) {
            p.sendMessage("§c먼저 고용인을 구매해야 합니다.");
            return;
        }

        long cashPrice = amount == RANDOM_EXP_BIG ? RANDOM_EXP_BIG_PRICE : RANDOM_EXP_SMALL_PRICE;
        int pointPrice = amount == RANDOM_EXP_BIG ? RANDOM_EXP_BIG_POINT_PRICE : RANDOM_EXP_SMALL_POINT_PRICE;
        PlayerState state = playerState(p);
        int pointBalance = state == null ? 0 : workerPointBalance(state, type);

        List<DialogBody> body = List.of(DialogBody.plainMessage(Component.empty()
                .append(Component.text(type.displayName + " 랜덤 경험치 " + amount + "EXP\n\n", NamedTextColor.WHITE)
                        .decorate(TextDecoration.BOLD))
                .append(Component.text("캐시 또는 고용인 포인트로 구매할 수 있습니다.\n", NamedTextColor.GRAY))
                .append(Component.text("포인트 구매는 바로 적용됩니다.\n\n", NamedTextColor.GRAY))
                .append(Component.text("보유 포인트: ", NamedTextColor.WHITE))
                .append(workerPointSprite(type))
                .append(Component.text(" " + fmt(pointBalance), NamedTextColor.WHITE)), 520));

        ActionButton point = ActionButton.builder(Component.empty()
                .append(workerPointSprite(type))
                .append(Component.text(" " + fmt(pointPrice), pointBalance >= pointPrice
                        ? NamedTextColor.GREEN
                        : NamedTextColor.DARK_GRAY).decorate(TextDecoration.BOLD)))
                .action(pointBalance < pointPrice ? null : DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> buyRandomExpWithPoints(pl, type, amount, pointPrice));
                })))
                .width(150)
                .build();

        ActionButton cash = ActionButton.builder(Component.text("캐시 " + fmt(cashPrice) + "💵", NamedTextColor.GREEN)
                .decorate(TextDecoration.BOLD))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> openRandomExpConfirm(pl, type, amount, cashPrice));
                })))
                .width(150)
                .build();

        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> openManageDialog(pl, type, null));
                })))
                .width(120)
                .build();

        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("결제 수단 선택", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(List.of(point, cash, cancel), cancel, 3))));
    }

    public void openRandomExpConfirm(Player p, WorkerType type, int amount, long price) {
        if (p == null || type == null)
            return;

        UUID owner = p.getUniqueId();

        IslandWorkerData d = getData(owner);
        WorkerData w = d.get(type);

        if (!w.purchased) {
            p.sendMessage("§c먼저 고용인을 구매해야 합니다.");
            return;
        }

        PlayerInfoManager pim = pim();
        if (pim == null) {
            p.sendMessage("§cPlayerInfoManager를 찾을 수 없습니다.");
            return;
        }

        PlayerInfo info = pim.getOrLoad(owner);
        if (info == null) {
            p.sendMessage("§cPlayerInfo를 찾을 수 없습니다.");
            return;
        }

        long haveCash = info.getCash();
        long afterCash = haveCash - price;

        List<DialogBody> body = new ArrayList<>();
        body.add(
                DialogBody
                        .plainMessage(
                                CashPurchaseFormat.legacy("§7상품설명:\n" + type.displayName + " 랜덤 경험치 " + amount + "\n\n"
                                        + "§f랜덤 경험치 +" + amount + "EXP\n"
                                        + "§7수확속도 / 창고크기 / 관리 / 수확효율 중 랜덤으로 분배됩니다.\n"
                                        + "§7최대 레벨인 스킬에도 경험치가 분배될 수 있습니다."
                                        + CashPurchaseFormat.cashInfo(haveCash, price, "구매", "되고 랜덤 경험치가 지급됩니다.")),
                                520));

        DialogBase base = DialogBase.builder(Component.text("구매 확인", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        ActionButton buy;

        if (afterCash < 0) {
            buy = ActionButton.builder(CashPurchaseFormat.legacy(CashPurchaseFormat.notEnoughLabel(price)))
                    .action(null)
                    .width(120)
                    .build();
        } else {
            buy = ActionButton.builder(CashPurchaseFormat.legacy(CashPurchaseFormat.buyLabel(price)))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (!(aud instanceof Player pl))
                            return;
                        aud.closeDialog();

                        Bukkit.getScheduler().runTask(plugin, () -> buyRandomExp(pl, type, amount, price));
                    })))
                    .width(120)
                    .build();
        }

        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();

                    Bukkit.getScheduler().runTask(plugin, () -> openManageDialog(pl, type, null));
                })))
                .width(120)
                .build();

        p.showDialog(Dialog.create(b -> b.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(buy, cancel), cancel, 2))));
    }

    public void buyRandomExp(Player p, WorkerType type, int amount, long price) {
        if (p == null || type == null)
            return;
        UUID owner = p.getUniqueId();

        IslandWorkerData d = getData(owner);
        WorkerData w = d.get(type);

        if (!w.purchased) {
            p.sendMessage("§c먼저 고용인을 구매해야 합니다.");
            return;
        }

        PlayerInfoManager pim = pim();
        if (pim == null) {
            p.sendMessage("§cPlayerInfoManager를 찾을 수 없습니다.");
            return;
        }

        PlayerInfo info = pim.getOrLoad(owner);
        if (info == null) {
            p.sendMessage("§cPlayerInfo를 찾을 수 없습니다.");
            return;
        }

        if (info.getCash() < price) {
            openManageDialog(p, type, "캐시가 부족합니다.");
            return;
        }

        if (!pim.takeCash(p, price, type.displayName + " 랜덤 경험치 " + amount)) {
            openManageDialog(p, type, "캐시 차감에 실패했습니다.");
            return;
        }

        Map<String, Integer> addedExp = w.stats.addRandomExp(amount);

        resizeStorage(w);
        markDirty(owner);

        openManageDialog(p, type, "랜덤 경험치 " + amount + " 지급 완료!", addedExp);
    }

    public void buyRandomExpWithPoints(Player p, WorkerType type, int amount, int pointPrice) {
        if (p == null || type == null)
            return;
        UUID owner = p.getUniqueId();

        WorkerData w = getData(owner).get(type);
        if (!w.purchased) {
            p.sendMessage("§c먼저 고용인을 구매해야 합니다.");
            return;
        }

        PlayerState state = playerState(p);
        if (state == null) {
            p.sendMessage("§c플레이어 데이터를 찾을 수 없습니다.");
            return;
        }

        boolean paid = type == WorkerType.FARMER
                ? state.takeFarmingPoints(pointPrice)
                : state.takeLumberPoints(pointPrice);
        if (!paid) {
            openManageDialog(p, type, type == WorkerType.FARMER
                    ? "농사 포인트가 부족합니다."
                    : "벌목 포인트가 부족합니다.");
            return;
        }

        Map<String, Integer> addedExp = w.stats.addRandomExp(amount);

        resizeStorage(w);
        savePlayerState(p, state);
        markDirty(owner);

        openManageDialog(p, type, "포인트로 랜덤 경험치 " + amount + " 지급 완료!", addedExp);
    }

    public void openStorage(Player p, WorkerType type) {
        if (p == null || type == null)
            return;

        // 고용인 창고는 본인 팜에 있을 때만 열 수 있음
        if (!isPlayerAtOwnIsland(p)) {
            p.sendMessage("§c본인 팜에서만 고용인 창고를 열 수 있습니다.");
            return;
        }

        UUID owner = p.getUniqueId();

        IslandWorkerData d = getData(owner);
        WorkerData w = d.get(type);

        if (!w.purchased) {
            p.sendMessage("§c먼저 고용인을 구매해야 합니다.");
            return;
        }

        int usableSize = storageSlots(w.stats.storageSize.level);
        int uiSize = roundUpInventorySize(usableSize);

        Inventory inv = Bukkit.createInventory(
                new WorkerStorageHolder(owner, type),
                uiSize,
                type.displayName + " 창고");

        for (int i = 0; i < Math.min(usableSize, w.storage.length); i++) {
            ItemStack item = w.storage[i];
            inv.setItem(i, item == null ? null : item.clone());
        }

        ItemStack locked = lockedSlotItem();
        for (int i = usableSize; i < uiSize; i++) {
            inv.setItem(i, locked);
        }

        openStorageInventories.put(w, inv);
        p.openInventory(inv);
    }

    @EventHandler
    public void onStorageClose(InventoryCloseEvent e) {
        if (!(e.getInventory().getHolder() instanceof WorkerStorageHolder holder))
            return;

        IslandWorkerData d = getData(holder.owner);
        WorkerData w = d.get(holder.type);

        // 닫는 순간의 창고 내용을 원본 저장소에 반영
        syncStorageFromInventory(w, e.getInventory());

        Inventory opened = openStorageInventories.get(w);
        if (opened == e.getInventory()) {
            openStorageInventories.remove(w);
        }

        markDirty(holder.owner);
        refreshForceLoadedChunks(holder.owner);

        if (w.summoned) {
            requestWork(holder.owner, holder.type);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onWorkerStorageClick(InventoryClickEvent e) {
        if (!(e.getInventory().getHolder() instanceof WorkerStorageHolder holder))
            return;

        IslandWorkerData d = getData(holder.owner);
        WorkerData w = d.get(holder.type);

        int usableSize = storageSlots(w.stats.storageSize.level);
        int topSize = e.getInventory().getSize();
        int rawSlot = e.getRawSlot();

        boolean clickedTop = rawSlot >= 0 && rawSlot < topSize;

        if (!clickedTop && isLumberjackLogCollectAttempt(holder.type, e)) {
            e.setCancelled(true);
            return;
        }

        // 잠긴 칸은 무조건 막음
        if (clickedTop && rawSlot >= usableSize) {
            e.setCancelled(true);
            return;
        }

        // 플레이어 인벤에서 쉬프트 클릭하면 고용인 창고로 들어갈 수 있으니 막음
        if (!clickedTop && e.isShiftClick()) {
            e.setCancelled(true);
            return;
        }

        // 숫자키 / 오프핸드 교체는 고용인 창고에 아이템을 넣는 우회가 가능해서 막음
        switch (e.getClick()) {
            case NUMBER_KEY, SWAP_OFFHAND -> {
                if (clickedTop) {
                    e.setCancelled(true);
                    return;
                }
            }
            default -> {
            }
        }

        if (clickedTop) {
            ItemStack clicked = e.getCurrentItem();
            ItemStack cursor = e.getCursor();

            if (isLockedSlotItem(clicked)) {
                e.setCancelled(true);
                return;
            }

            // 커서에 아이템을 든 상태로 고용인 창고를 클릭하면 넣기/교체 가능성이 있으니 막음
            if (cursor != null && !cursor.getType().isAir()) {
                e.setCancelled(true);
                return;
            }

            if (tryWithdrawLumberjackLogAsDedicatedResource(e, holder, w, rawSlot, clicked)) {
                return;
            }

            InventoryAction action = e.getAction();

            // 고용인 창고에 넣거나 바꾸는 액션 차단
            switch (action) {
                case PLACE_ALL,
                        PLACE_ONE,
                        PLACE_SOME,
                        SWAP_WITH_CURSOR,
                        HOTBAR_SWAP,
                        HOTBAR_MOVE_AND_READD,
                        COLLECT_TO_CURSOR -> {
                    e.setCancelled(true);
                    return;
                }
                default -> {
                }
            }
        }

        // 여기까지 통과한 건 대부분 창고에서 꺼내기 동작
        // 클릭 처리 후 1틱 뒤에 열린 창고 상태를 w.storage에 반영
        Bukkit.getScheduler().runTask(plugin, () -> {
            syncStorageFromInventory(w, e.getInventory());
        });
    }

    private boolean isLumberjackLogCollectAttempt(WorkerType type, InventoryClickEvent e) {
        if (type != WorkerType.LUMBERJACK || e == null)
            return false;

        ItemStack current = e.getCurrentItem();
        ItemStack cursor = e.getCursor();

        if (e.isShiftClick() && isLogItem(current))
            return true;

        return e.getAction() == InventoryAction.COLLECT_TO_CURSOR
                && (isLogItem(current) || isLogItem(cursor));
    }

    private boolean tryWithdrawLumberjackLogAsDedicatedResource(
            InventoryClickEvent e,
            WorkerStorageHolder holder,
            WorkerData worker,
            int rawSlot,
            ItemStack clicked) {
        if (holder.type != WorkerType.LUMBERJACK || !isLogItem(clicked))
            return false;

        e.setCancelled(true);

        if (!(e.getWhoClicked() instanceof Player player))
            return true;

        int amount = lumberjackLogWithdrawAmount(e, clicked.getAmount());
        if (amount <= 0)
            return true;

        PlayerState state = playerState(player);
        if (state == null) {
            player.sendMessage("§c플레이어 데이터를 찾을 수 없습니다.");
            return true;
        }

        int before = DedicatedEnhanceResource.get(state, EnhanceInfo.Res.WOOD);

        if ((long) before + amount > DedicatedEnhanceResource.MAX_AMOUNT) {
            player.sendMessage("§c강화 전용 원목 보유 한도를 초과하여 꺼낼 수 없습니다.");
            return true;
        }

        DedicatedEnhanceResource.add(state, EnhanceInfo.Res.WOOD, amount);

        int after = DedicatedEnhanceResource.get(state, EnhanceInfo.Res.WOOD);

        int left = clicked.getAmount() - amount;
        if (left <= 0) {
            e.getInventory().setItem(rawSlot, null);
        } else {
            ItemStack remain = clicked.clone();
            remain.setAmount(left);
            e.getInventory().setItem(rawSlot, remain);
        }

        syncStorageFromInventory(worker, e.getInventory());
        savePlayerState(player, state);
        markDirty(holder.owner);

        Component sprite = DedicatedEnhanceResource.sprite(EnhanceInfo.Res.WOOD)
                .decoration(TextDecoration.BOLD, false);

        player.sendMessage(Component.empty()
                .append(Component.text("[", NamedTextColor.WHITE))
                .append(Component.text("나무꾼", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                .append(Component.text("강화전용 원목 ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(sprite)
                .append(Component.text(" ", NamedTextColor.WHITE))
                .append(Component.text(fmt(amount), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(Component.text("개 획득 ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                .append(Component.text("(보유량: ", NamedTextColor.GRAY))
                .append(Component.text(fmt(before), NamedTextColor.WHITE))
                .append(sprite)
                .append(Component.text(" → ", NamedTextColor.GRAY))
                .append(Component.text(fmt(after), NamedTextColor.WHITE))
                .append(sprite)
                .append(Component.text(")", NamedTextColor.GRAY)));

        return true;
    }

    private int lumberjackLogWithdrawAmount(InventoryClickEvent e, int stackAmount) {
        if (e == null || stackAmount <= 0)
            return 0;

        return switch (e.getClick()) {
            case RIGHT -> Math.max(1, (stackAmount + 1) / 2);
            default -> stackAmount;
        };
    }

    private boolean isLogItem(ItemStack item) {
        return item != null && !item.getType().isAir() && isLog(item.getType());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onWorkerStorageDrag(InventoryDragEvent e) {
        if (!(e.getInventory().getHolder() instanceof WorkerStorageHolder holder))
            return;

        IslandWorkerData d = getData(holder.owner);
        WorkerData w = d.get(holder.type);

        int topSize = e.getInventory().getSize();

        for (int rawSlot : e.getRawSlots()) {
            // 고용인 창고 영역에 드래그가 들어가면 전부 막음
            if (rawSlot >= 0 && rawSlot < topSize) {
                e.setCancelled(true);
                return;
            }
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            syncStorageFromInventory(w, e.getInventory());
        });
    }

    private void syncStorageFromOpenInventory(WorkerData w) {
        Inventory inv = openStorageInventories.get(w);
        if (inv == null)
            return;

        syncStorageFromInventory(w, inv);
    }

    private void syncStorageFromInventory(WorkerData w, Inventory inv) {
        if (w == null || inv == null)
            return;

        int usableSize = storageSlots(w.stats.storageSize.level);
        ItemStack[] next = new ItemStack[54];

        for (int i = 0; i < Math.min(usableSize, inv.getSize()); i++) {
            ItemStack item = inv.getItem(i);

            if (isLockedSlotItem(item)) {
                next[i] = null;
            } else {
                next[i] = item == null ? null : item.clone();
            }
        }

        w.storage = next;
    }

    private void refreshOpenStorageInventory(WorkerData w) {
        Inventory inv = openStorageInventories.get(w);
        if (inv == null)
            return;

        int usableSize = storageSlots(w.stats.storageSize.level);
        int uiSize = inv.getSize();

        for (int i = 0; i < Math.min(usableSize, uiSize); i++) {
            ItemStack item = w.storage[i];
            inv.setItem(i, item == null ? null : item.clone());
        }

        ItemStack locked = lockedSlotItem();
        for (int i = usableSize; i < uiSize; i++) {
            inv.setItem(i, locked);
        }
    }

    private int roundUpInventorySize(int usableSize) {
        if (usableSize <= 9)
            return 9;
        if (usableSize <= 18)
            return 18;
        if (usableSize <= 27)
            return 27;
        if (usableSize <= 36)
            return 36;
        if (usableSize <= 45)
            return 45;
        return 54;
    }

    private ItemStack lockedSlotItem() {
        ItemStack item = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = item.getItemMeta();

        if (meta != null) {
            meta.displayName(Component.text("잠긴 창고 칸", NamedTextColor.DARK_GRAY)
                    .decorate(TextDecoration.BOLD));
            meta.lore(List.of(
                    Component.text("창고크기 레벨을 올리면 열립니다.", NamedTextColor.GRAY)));
            item.setItemMeta(meta);
        }

        return item;
    }

    private boolean isLockedSlotItem(ItemStack item) {
        if (item == null || item.getType() != Material.GRAY_STAINED_GLASS_PANE)
            return false;
        if (!item.hasItemMeta())
            return false;

        ItemMeta meta = item.getItemMeta();
        if (meta == null || !meta.hasDisplayName())
            return false;

        Component name = meta.displayName();
        return name != null && name.equals(Component.text("잠긴 창고 칸", NamedTextColor.DARK_GRAY)
                .decorate(TextDecoration.BOLD));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlockPlaced();

        if (!islandManager.isIslandWorld(b.getWorld()))
            return;

        UUID owner = islandManager.getIslandOwnerAt(b.getLocation());
        if (owner == null)
            return;
        if (!owner.equals(p.getUniqueId()))
            return;

        IslandWorkerData d = getData(owner);

        if (d.lumberjack.purchased && d.lumberjack.summoned && isSapling(b.getType())) {
            d.lumberjack.saplings.add(BlockPos.of(b));
            markDirty(owner);
        }

        if (d.farmer.purchased && d.farmer.summoned && isCrop(b.getType())) {
            BlockDataCrop crop = new BlockDataCrop(b.getType());
            d.farmer.growingCrops.add(BlockPos.of(b));
            d.farmer.cropTypes.put(BlockPos.of(b), crop.material);
            markDirty(owner);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTreeGrow(StructureGrowEvent e) {
        Location loc = e.getLocation();
        if (loc == null || loc.getWorld() == null)
            return;
        if (!islandManager.isIslandWorld(loc.getWorld()))
            return;

        UUID owner = islandManager.getIslandOwnerAt(loc);
        if (owner == null)
            return;

        List<BlockPos> grownOakLogPositions = new ArrayList<>();
        for (BlockState state : e.getBlocks()) {
            if (state != null && state.getType() == Material.OAK_LOG) {
                grownOakLogPositions.add(BlockPos.of(state.getLocation()));
            }
        }
        if (!grownOakLogPositions.isEmpty()) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                for (BlockPos pos : grownOakLogPositions) {
                    Block block = pos.block();
                    if (block.getType() == Material.OAK_LOG) {
                        markGrownOakLog(block);
                    }
                }
            });
        }

        IslandWorkerData d = getData(owner);
        WorkerData w = d.lumberjack;

        if (!w.purchased || !w.summoned)
            return;

        BlockPos saplingKey = findTrackedSaplingNear(w, loc);
        if (saplingKey == null)
            return;

        Material saplingType = Material.OAK_SAPLING;

        GrownTreeData tree = new GrownTreeData();
        tree.saplingType = saplingType;

        for (BlockState state : e.getBlocks()) {
            Material type = state.getType();
            if (isLog(type)) {
                tree.logs.add(BlockPos.of(state.getLocation()));
            } else if (isLeaves(type)) {
                tree.leaves.add(BlockPos.of(state.getLocation()));
            }
        }

        if (tree.logs.isEmpty() && tree.leaves.isEmpty())
            return;

        sortLogs(tree.logs, owner);

        w.saplings.remove(saplingKey);
        w.grownTrees.put(saplingKey, tree);
        markDirty(owner);

        Bukkit.getScheduler().runTask(plugin, () -> requestWork(owner, WorkerType.LUMBERJACK));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onIslandPointBlockBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        if (p == null || b == null || !islandManager.isIslandWorld(b.getWorld()))
            return;

        UUID owner = islandManager.getIslandOwnerAt(b.getLocation());
        if (!canAwardIslandPoint(owner, p))
            return;

        Material type = b.getType();
        BlockPos pos = BlockPos.of(b);
        IslandWorkerData d = getData(owner);

        if (isCrop(type)) {
            boolean grown = isFullyGrownCropBlock(b);
            d.farmer.growingCrops.remove(pos);
            d.farmer.grownCrops.remove(pos);
            d.farmer.cropTypes.remove(pos);
            markDirty(owner);
            if (grown) {
                addIslandPoint(owner, WorkerType.FARMER, 1, b.getLocation().add(0.5, 0.5, 0.5));
            }
            return;
        }

        if (type == Material.OAK_LOG) {
            removeTrackedTreeLog(d.lumberjack, pos);
            markDirty(owner);
            if (consumeGrownOakLog(b)) {
                addIslandPoint(owner, WorkerType.LUMBERJACK, 10, b.getLocation().add(0.5, 0.5, 0.5));
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCropGrow(BlockGrowEvent e) {
        BlockState newState = e.getNewState();
        if (newState == null)
            return;

        Location loc = newState.getLocation();
        if (loc == null || loc.getWorld() == null)
            return;
        if (!islandManager.isIslandWorld(loc.getWorld()))
            return;

        if (!(newState.getBlockData() instanceof Ageable ageable))
            return;
        if (ageable.getAge() < ageable.getMaximumAge())
            return;

        Material type = newState.getType();
        if (!isCrop(type))
            return;

        UUID owner = islandManager.getIslandOwnerAt(loc);
        if (owner == null)
            return;

        IslandWorkerData d = getData(owner);
        WorkerData w = d.farmer;

        if (!w.purchased || !w.summoned)
            return;

        BlockPos pos = BlockPos.of(loc);
        if (!w.growingCrops.contains(pos))
            return;

        w.growingCrops.remove(pos);
        w.grownCrops.put(pos, new CropData(type));
        w.cropTypes.put(pos, type);
        markDirty(owner);

        Bukkit.getScheduler().runTask(plugin, () -> requestWork(owner, WorkerType.FARMER));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onWorkerRightClick(PlayerInteractEntityEvent e) {
        Entity ent = e.getRightClicked();
        if (!(ent instanceof Villager))
            return;
        if (!ent.getScoreboardTags().contains(TAG_WORKER))
            return;

        e.setCancelled(true);

        UUID owner = readOwner(ent);
        WorkerType type = readWorkerType(ent);

        if (owner == null || type == null)
            return;

        Player p = e.getPlayer();

        if (!owner.equals(p.getUniqueId())) {
            p.sendMessage("§c본인 팜의 고용인만 관리할 수 있습니다.");
            return;
        }

        openManageDialog(p, type, null);
    }

    private void startTasks() {
        careTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID owner : new ArrayList<>(dataMap.keySet())) {
                tickLumberjackCare(owner);
                tickFarmerCare(owner);
            }
        }, 100L, 100L);

        missedGrowthTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (UUID owner : new ArrayList<>(dataMap.keySet())) {
                scanMissedTreeGrowth(owner);
                scanMissedCropGrowth(owner);
            }
        }, 200L, 200L);

        autoSaveTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> saveDirty(), 20L * 60L * 10L, 20L * 60L * 10L);
    }

    private void tickFarmerCare(UUID owner) {
        IslandWorkerData d = getData(owner);
        WorkerData w = d.farmer;

        if (!w.purchased || !w.summoned)
            return;
        if (w.growingCrops.isEmpty())
            return;

        long now = System.currentTimeMillis();
        long interval = careIntervalSeconds(w.stats.care.level) * 1000L;

        if (now - w.lastCareMillis < interval)
            return;
        w.lastCareMillis = now;
        markDirty(owner);

        List<BlockPos> validGrowingCrops = new ArrayList<>();

        for (BlockPos pos : new ArrayList<>(w.growingCrops)) {
            Block b;

            try {
                b = pos.block();
            } catch (Throwable ignored) {
                w.growingCrops.remove(pos);
                w.cropTypes.remove(pos);
                continue;
            }

            if (!isCrop(b.getType())) {
                w.growingCrops.remove(pos);
                w.cropTypes.remove(pos);
                continue;
            }

            if (isFullyGrownCropBlock(b)) {
                w.growingCrops.remove(pos);
                w.grownCrops.put(pos, new CropData(b.getType()));
                w.cropTypes.put(pos, b.getType());
                continue;
            }

            validGrowingCrops.add(pos);
        }

        if (validGrowingCrops.isEmpty())
            return;

        int tries = Math.max(1, w.stats.care.level * 5);
        List<BlockPos> targets = pickRandomTargets(validGrowingCrops, tries);

        for (BlockPos pos : targets) {
            Block b;

            try {
                b = pos.block();
            } catch (Throwable ignored) {
                w.growingCrops.remove(pos);
                w.cropTypes.remove(pos);
                continue;
            }

            if (!isCrop(b.getType())) {
                w.growingCrops.remove(pos);
                w.cropTypes.remove(pos);
                continue;
            }

            if (isFullyGrownCropBlock(b)) {
                w.growingCrops.remove(pos);
                w.grownCrops.put(pos, new CropData(b.getType()));
                w.cropTypes.put(pos, b.getType());
                continue;
            }

            try {
                b.applyBoneMeal(BlockFace.UP);
            } catch (Throwable ignored) {
                // 버전 차이 대비
            }

            b.getWorld().spawnParticle(
                    Particle.HAPPY_VILLAGER,
                    b.getLocation().add(0.5, 0.5, 0.5),
                    3,
                    0.2,
                    0.2,
                    0.2,
                    0.01);

            // 뼈가루 후 바로 다 자랐으면 수확 대상으로 이동
            if (isFullyGrownCropBlock(b)) {
                w.growingCrops.remove(pos);
                w.grownCrops.put(pos, new CropData(b.getType()));
                w.cropTypes.put(pos, b.getType());
            }
        }
    }

    private void requestWork(UUID owner, WorkerType type) {
        if (type == WorkerType.LUMBERJACK) {
            tickLumberjack(owner);
        } else {
            tickFarmer(owner);
        }

        markDirty(owner);
        scheduleNextWorkIfNeeded(owner, type);
    }

    private void scheduleNextWorkIfNeeded(UUID owner, WorkerType type) {
        IslandWorkerData d = getData(owner);
        WorkerData w = d.get(type);

        if (!w.purchased || !w.summoned) {
            cancelWork(owner, type);
            return;
        }

        if (isStorageFull(w)) {
            cancelWork(owner, type);
            refreshForceLoadedChunks(owner);
            return;
        }

        long now = System.currentTimeMillis();

        if (now < w.displayHoldUntilMillis) {
            scheduleWork(owner, type, millisToTicks(w.displayHoldUntilMillis - now));
            return;
        }

        if (now < w.workUntilMillis) {
            scheduleWork(owner, type, Math.min(20L, millisToTicks(w.workUntilMillis - now)));
            return;
        }

        if (hasPendingWork(w, type)) {
            scheduleWork(owner, type, 20L);
        } else {
            cancelWork(owner, type);
        }
    }

    private boolean hasPendingWork(WorkerData w, WorkerType type) {
        return type == WorkerType.LUMBERJACK ? !w.grownTrees.isEmpty() : !w.grownCrops.isEmpty();
    }

    private void scheduleWork(UUID owner, WorkerType type, long delayTicks) {
        if (owner == null || type == null)
            return;

        WorkerTaskKey key = new WorkerTaskKey(owner, type);
        BukkitTask old = workTasks.remove(key);
        if (old != null)
            old.cancel();

        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            workTasks.remove(key);
            requestWork(owner, type);
        }, Math.max(1L, delayTicks));

        workTasks.put(key, task);
    }

    private void cancelWork(UUID owner, WorkerType type) {
        BukkitTask task = workTasks.remove(new WorkerTaskKey(owner, type));
        if (task != null)
            task.cancel();
    }

    private void cancelAllWorkTasks() {
        for (BukkitTask task : workTasks.values()) {
            task.cancel();
        }
        workTasks.clear();
    }

    private long millisToTicks(long millis) {
        return Math.max(1L, (millis + 49L) / 50L);
    }

    private List<BlockPos> pickRandomTargets(List<BlockPos> source, int count) {
        List<BlockPos> result = new ArrayList<>();

        if (source == null || source.isEmpty() || count <= 0) {
            return result;
        }

        ThreadLocalRandom random = ThreadLocalRandom.current();

        // 줄 수 있는 뼈가루 개수보다 대상이 더 적으면 중복 허용
        if (source.size() < count) {
            for (int i = 0; i < count; i++) {
                result.add(source.get(random.nextInt(source.size())));
            }
            return result;
        }

        // 대상이 충분하면 중복 없이 랜덤 선택
        List<BlockPos> shuffled = new ArrayList<>(source);
        Collections.shuffle(shuffled, random);

        for (int i = 0; i < count; i++) {
            result.add(shuffled.get(i));
        }

        return result;
    }

    private void tickLumberjack(UUID owner) {
        IslandWorkerData d = getData(owner);
        WorkerData w = d.lumberjack;

        if (!w.purchased || !w.summoned)
            return;

        Villager villager = getOrRespawn(owner, WorkerType.LUMBERJACK);
        if (villager == null || villager.isDead())
            return;

        long now = System.currentTimeMillis();

        if (now < w.displayHoldUntilMillis) {
            return;
        }

        if (isStorageFull(w)) {
            villager.customName(Component.text("§e창고가 가득참"));
            return;
        }
        // 플레이어가 중간에 수확했거나 작물이 없어졌으면 다 자란 작물 맵에서 제거
        w.grownCrops.entrySet().removeIf(entry -> {
            try {
                return !isFullyGrownCropBlock(entry.getKey().block());
            } catch (Throwable ignored) {
                return true;
            }
        });
        if (w.grownTrees.isEmpty()) {
            villager.customName(Component.text("§7쉬는중"));
            w.currentKey = null;
            w.workMode = WorkMode.NONE;
            return;
        }

        if (w.currentKey == null || !w.grownTrees.containsKey(w.currentKey)) {
            w.currentKey = w.grownTrees.keySet().iterator().next();
            w.workMode = WorkMode.NONE;
            teleportWorkerNear(villager, w.currentKey, owner);
        }

        GrownTreeData tree = w.grownTrees.get(w.currentKey);
        if (tree == null) {
            w.currentKey = null;
            return;
        }

        // 작업 시작 전 정리
        tree.logs.removeIf(pos -> {
            try {
                return !isLog(pos.block().getType());
            } catch (Throwable ignored) {
                return true;
            }
        });

        if (!tree.logs.isEmpty()) {
            if (w.workMode != WorkMode.LOG) {
                w.workMode = WorkMode.LOG;
                w.workUntilMillis = System.currentTimeMillis()
                        + harvestMillis(WorkerType.LUMBERJACK, w.stats.harvestSpeed.level);
            }

            long total = harvestMillis(WorkerType.LUMBERJACK, w.stats.harvestSpeed.level);
            long passed = Math.min(total, Math.max(0, total - (w.workUntilMillis - now)));

            villager.customName(Component.empty()
                    .append(axeSprite(w.stats.harvestSpeed.level))
                    .append(Component.text(" 벌목중 "
                            + String.format("%.1f", passed / 1000.0)
                            + "/"
                            + String.format("%.1f", total / 1000.0)
                            + "초", NamedTextColor.YELLOW)));

            if (now < w.workUntilMillis)
                return;

            // 작업 완료 순간 최종 검사. 이건 지우면 안 됨.
            BlockPos target = tree.logs.get(0);
            Block block = target.block();
            Material mat = block.getType();

            if (!isLog(mat)) {
                removeGrownOakLog(block);
                tree.logs.remove(0);
                w.workMode = WorkMode.NONE;
                return;
            }

            int amount = 1 + extraHarvestAmount(w.stats.efficiency.level);
            ItemStack drop = new ItemStack(mat, amount);

            if (!canFit(w, drop)) {
                villager.customName(Component.text("§e창고가 가득참"));
                return;
            }

            removeGrownOakLog(block);
            block.setType(Material.AIR, false);
            tree.logs.remove(0);
            addToStorage(w, drop);
            tryGainWorkExp(w, LUMBERJACK_WORK_EXP_CHANCE);

            villager.customName(Component.empty()
                    .append(itemOrBlockSprite(mat))
                    .append(Component.text(" x" + amount, NamedTextColor.GREEN)));

            w.displayHoldUntilMillis = System.currentTimeMillis() + LUMBERJACK_RESULT_HOLD_MILLIS;
            w.workMode = WorkMode.NONE;
            return;
        }

        if (!tree.leaves.isEmpty()) {
            if (w.workMode != WorkMode.LEAVES) {
                w.workMode = WorkMode.LEAVES;
                w.workUntilMillis = System.currentTimeMillis()
                        + harvestMillis(WorkerType.LUMBERJACK, w.stats.harvestSpeed.level);
            }

            long total = harvestMillis(WorkerType.LUMBERJACK, w.stats.harvestSpeed.level);
            long passed = Math.min(total, Math.max(0, total - (w.workUntilMillis - now)));

            villager.customName(Component.empty()
                    .append(axeSprite(w.stats.harvestSpeed.level))
                    .append(Component.text(" 나뭇잎 제거중 " + String.format("%.1f", passed / 1000.0) + "/"
                            + String.format("%.1f", total / 1000.0) + "초", NamedTextColor.GREEN)));

            if (now < w.workUntilMillis)
                return;

            if (isStorageFull(w)) {
                villager.customName(Component.text("§e창고가 가득참"));
                return;
            }

            List<BlockPos> realLeaves = new ArrayList<>();

            for (BlockPos leaf : tree.leaves) {
                try {
                    Block b = leaf.block();
                    if (isLeaves(b.getType())) {
                        realLeaves.add(leaf);
                    }
                } catch (Throwable ignored) {
                }
            }

            int sticks = 0;
            int apples = 0;

            for (BlockPos leaf : realLeaves) {
                Block b = leaf.block();

                // 여기서도 다시 검사. 사이에 플레이어가 캘 수도 있음.
                if (!isLeaves(b.getType()))
                    continue;

                b.setType(Material.AIR, false);

                double r = ThreadLocalRandom.current().nextDouble();

                if (r < 0.005) {
                    apples++;
                } else if (r < 0.015) {
                    sticks += 2;
                } else if (r < 0.025) {
                    sticks += 1;
                }
            }

            tree.leaves.clear();

            tree.leaves.clear();
            tryGainWorkExp(w, LUMBERJACK_WORK_EXP_CHANCE);

            if (sticks > 0) {
                ItemStack stickItem = new ItemStack(Material.STICK, sticks);
                if (canFit(w, stickItem))
                    addToStorage(w, stickItem);
            }

            if (apples > 0) {
                ItemStack appleItem = new ItemStack(Material.APPLE, apples);
                if (canFit(w, appleItem))
                    addToStorage(w, appleItem);
            }

            if (sticks > 0 || apples > 0) {
                Component c = Component.empty();

                if (sticks > 0) {
                    c = c.append(itemSprite("item/stick"))
                            .append(Component.text(" x" + sticks, NamedTextColor.GREEN));
                }

                if (sticks > 0 && apples > 0) {
                    c = c.append(Component.text(" / ", NamedTextColor.GRAY));
                }

                if (apples > 0) {
                    c = c.append(itemSprite("item/apple"))
                            .append(Component.text(" x" + apples, NamedTextColor.RED));
                }

                villager.customName(c);
            } else {
                villager.customName(Component.text("나뭇잎 정리 완료", NamedTextColor.GREEN));
            }

            w.displayHoldUntilMillis = System.currentTimeMillis() + LUMBERJACK_RESULT_HOLD_MILLIS;

            finishLumberjackTree(w, w.currentKey);

            return;
        }

        finishLumberjackTree(w, w.currentKey);
    }

    private void finishLumberjackTree(WorkerData w, BlockPos saplingPos) {
        if (w == null) {
            return;
        }

        if (saplingPos != null) {
            try {
                Block saplingBlock = saplingPos.block();
                if (saplingBlock.getType() == Material.AIR || isLeaves(saplingBlock.getType())
                        || isLog(saplingBlock.getType())) {
                    saplingBlock.setType(Material.OAK_SAPLING, false);
                    w.saplings.add(saplingPos);
                }
            } catch (Throwable ignored) {
            }

            w.grownTrees.remove(saplingPos);
        }

        w.currentKey = null;
        w.workMode = WorkMode.NONE;
    }

    private void tickFarmer(UUID owner) {
        IslandWorkerData d = getData(owner);
        WorkerData w = d.farmer;
        long now = System.currentTimeMillis();

        if (now < w.displayHoldUntilMillis) {
            return;
        }
        if (!w.purchased || !w.summoned)
            return;

        Villager villager = getOrRespawn(owner, WorkerType.FARMER);
        if (villager == null || villager.isDead())
            return;

        if (isStorageFull(w)) {
            villager.customName(Component.text("§e창고가 가득참"));
            return;
        }

        if (w.grownCrops.isEmpty()) {
            villager.customName(Component.text("§7쉬는중"));
            w.currentKey = null;
            w.workMode = WorkMode.NONE;
            return;
        }

        if (w.currentKey == null || !w.grownCrops.containsKey(w.currentKey)) {
            w.currentKey = w.grownCrops.keySet().iterator().next();
            w.workMode = WorkMode.NONE;
            teleportWorkerNear(villager, w.currentKey, owner);
        }

        CropData crop = w.grownCrops.get(w.currentKey);
        if (crop == null) {
            w.currentKey = null;
            return;
        }

        if (w.workMode != WorkMode.CROP) {
            w.workMode = WorkMode.CROP;
            w.workUntilMillis = System.currentTimeMillis()
                    + harvestMillis(WorkerType.FARMER, w.stats.harvestSpeed.level);
        }

        long total = harvestMillis(WorkerType.FARMER, w.stats.harvestSpeed.level);
        long passed = Math.min(total, Math.max(0, total - (w.workUntilMillis - now)));

        villager.customName(Component.empty()
                .append(hoeSprite(w.stats.harvestSpeed.level))
                .append(Component.text(" 수확중 " + String.format("%.1f", passed / 1000.0) + "/"
                        + String.format("%.1f", total / 1000.0) + "초", NamedTextColor.YELLOW)));

        if (now < w.workUntilMillis)
            return;

        Block b = w.currentKey.block();
        Material mat = b.getType();

        if (!isFullyGrownCropBlock(b)) {
            w.grownCrops.remove(w.currentKey);
            w.cropTypes.remove(w.currentKey);
            w.currentKey = null;
            w.workMode = WorkMode.NONE;
            return;
        }

        List<ItemStack> drops = cropDrops(mat, w.stats.efficiency.level);

        for (ItemStack item : drops) {
            if (!canFit(w, item)) {
                villager.customName(Component.text("§e창고가 가득참"));
                return;
            }
        }

        int totalMain = 0;
        Material mainItem = cropMainItem(mat);

        for (ItemStack item : drops) {
            addToStorage(w, item);
            if (item.getType() == mainItem)
                totalMain += item.getAmount();
        }

        resetCropBlock(b, mat);
        tryGainWorkExp(w, FARMER_WORK_EXP_CHANCE);

        w.growingCrops.add(w.currentKey);
        w.cropTypes.put(w.currentKey, mat);
        w.grownCrops.remove(w.currentKey);

        villager.customName(Component.empty()
                .append(itemSprite(itemSpritePath(mainItem)))
                .append(Component.text(" x" + totalMain, NamedTextColor.GREEN)));

        w.displayHoldUntilMillis = System.currentTimeMillis() + FARMER_RESULT_HOLD_MILLIS;

        w.currentKey = null;
        w.workMode = WorkMode.NONE;
    }

    private boolean isFullyGrownCropBlock(Block b) {
        if (b == null)
            return false;
        if (!isCrop(b.getType()))
            return false;
        if (!(b.getBlockData() instanceof Ageable ageable))
            return false;

        return ageable.getAge() >= ageable.getMaximumAge();
    }

    private void tickLumberjackCare(UUID owner) {
        IslandWorkerData d = getData(owner);
        WorkerData w = d.lumberjack;

        if (!w.purchased || !w.summoned)
            return;
        if (w.saplings.isEmpty())
            return;

        long now = System.currentTimeMillis();
        long interval = careIntervalSeconds(w.stats.care.level) * 1000L;

        if (now - w.lastCareMillis < interval)
            return;
        w.lastCareMillis = now;
        markDirty(owner);

        List<BlockPos> validSaplings = new ArrayList<>();

        for (BlockPos pos : new ArrayList<>(w.saplings)) {
            Block b;

            try {
                b = pos.block();
            } catch (Throwable ignored) {
                w.saplings.remove(pos);
                continue;
            }

            if (!isSapling(b.getType())) {
                w.saplings.remove(pos);
                continue;
            }

            validSaplings.add(pos);
        }

        if (validSaplings.isEmpty())
            return;

        int tries = Math.max(1, w.stats.care.level);
        List<BlockPos> targets = pickRandomTargets(validSaplings, tries);

        for (BlockPos pos : targets) {
            Block b;

            try {
                b = pos.block();
            } catch (Throwable ignored) {
                w.saplings.remove(pos);
                continue;
            }

            if (!isSapling(b.getType())) {
                w.saplings.remove(pos);
                continue;
            }

            try {
                b.applyBoneMeal(BlockFace.UP);
            } catch (Throwable ignored) {
                // 버전 차이 대비
            }

            b.getWorld().spawnParticle(
                    Particle.HAPPY_VILLAGER,
                    b.getLocation().add(0.5, 0.5, 0.5),
                    4,
                    0.25,
                    0.25,
                    0.25,
                    0.01);
        }
    }

    private void scanMissedTreeGrowth(UUID owner) {
        IslandWorkerData d = getData(owner);
        WorkerData w = d.lumberjack;

        if (!w.purchased || !w.summoned)
            return;

        boolean foundWork = false;

        for (BlockPos sapling : new ArrayList<>(w.saplings)) {
            Block b = sapling.block();

            if (isSapling(b.getType()))
                continue;

            List<BlockPos> logs = new ArrayList<>();
            List<BlockPos> leaves = new ArrayList<>();

            int r = 5;
            for (int dx = -r; dx <= r; dx++) {
                for (int dy = 0; dy <= 12; dy++) {
                    for (int dz = -r; dz <= r; dz++) {
                        Block near = b.getWorld().getBlockAt(b.getX() + dx, b.getY() + dy, b.getZ() + dz);
                        if (isLog(near.getType()))
                            logs.add(BlockPos.of(near));
                        else if (isLeaves(near.getType()))
                            leaves.add(BlockPos.of(near));
                    }
                }
            }

            if (logs.isEmpty())
                continue;

            GrownTreeData tree = new GrownTreeData();
            tree.saplingType = Material.OAK_SAPLING;
            tree.logs.addAll(logs);
            tree.leaves.addAll(leaves);

            sortLogs(tree.logs, owner);

            w.saplings.remove(sapling);
            w.grownTrees.put(sapling, tree);
            foundWork = true;
        }

        if (foundWork) {
            markDirty(owner);
            scheduleWork(owner, WorkerType.LUMBERJACK, 1L);
        }
    }

    private void scanMissedCropGrowth(UUID owner) {
        IslandWorkerData d = getData(owner);
        WorkerData w = d.farmer;

        if (!w.purchased || !w.summoned)
            return;

        boolean foundWork = false;
        boolean changed = false;

        for (BlockPos pos : new ArrayList<>(w.growingCrops)) {
            Block b = pos.block();
            if (!isCrop(b.getType())) {
                w.growingCrops.remove(pos);
                w.cropTypes.remove(pos);
                changed = true;
                continue;
            }

            if (!(b.getBlockData() instanceof Ageable ageable))
                continue;
            if (ageable.getAge() < ageable.getMaximumAge())
                continue;

            w.growingCrops.remove(pos);
            w.grownCrops.put(pos, new CropData(b.getType()));
            w.cropTypes.put(pos, b.getType());
            foundWork = true;
            changed = true;
        }

        if (changed) {
            markDirty(owner);
        }
        if (foundWork) {
            scheduleWork(owner, WorkerType.FARMER, 1L);
        }
    }

    private Villager getOrRespawn(UUID owner, WorkerType type) {
        Map<UUID, Villager> map = type == WorkerType.LUMBERJACK ? lumberjackEntities : farmerEntities;
        Villager v = map.get(owner);

        if (v != null && !v.isDead() && v.isValid())
            return v;

        summon(owner, type);
        return map.get(owner);
    }

    private void summon(UUID owner, WorkerType type) {
        summon(owner, type, null);
    }

    private void summon(UUID owner, WorkerType type, Player summoner) {
        IslandWorkerData d = getData(owner);
        WorkerData w = d.get(type);

        if (!w.purchased)
            return;

        unsummon(owner, type, true);

        World world = islandManager.getIslandWorld();
        if (world == null)
            return;

        Location spawn;

        if (summoner != null
                && summoner.isOnline()
                && summoner.getWorld() != null
                && islandManager.isIslandWorld(summoner.getWorld())
                && owner.equals(islandManager.getIslandOwnerAt(summoner.getLocation()))) {

            Location eye = summoner.getEyeLocation();
            Vector dir = eye.getDirection().clone();
            dir.setY(0);

            if (dir.lengthSquared() < 0.0001) {
                dir = summoner.getLocation().getDirection().clone();
                dir.setY(0);
            }

            if (dir.lengthSquared() < 0.0001) {
                dir = new Vector(0, 0, 1);
            }

            dir.normalize();

            spawn = summoner.getLocation().clone().add(dir.multiply(0.1));
            spawn.setY(summoner.getLocation().getY());
            spawn.setYaw(summoner.getLocation().getYaw() + 180f);
            spawn.setPitch(0f);

        } else {
            spawn = islandManager.getIslandSpawn(owner);
        }

        if (spawn == null || spawn.getWorld() == null)
            return;

        Villager villager = spawn.getWorld().spawn(spawn, Villager.class, v -> {
            v.customName(Component.text(type.displayName,
                    type == WorkerType.LUMBERJACK ? NamedTextColor.GREEN : NamedTextColor.AQUA));
            v.setCustomNameVisible(true);

            // 고용 주민은 항상 AI 꺼둠
            v.setAI(false);
            v.setGravity(true); // 중력 받음

            v.setInvulnerable(true);
            v.setSilent(true);
            v.setCollidable(false);
            v.setProfession(type == WorkerType.LUMBERJACK ? Villager.Profession.FLETCHER : Villager.Profession.FARMER);
            v.setVillagerType(Villager.Type.PLAINS);
            v.addScoreboardTag(TAG_WORKER);
            v.addScoreboardTag(ownerTag(owner));
            v.addScoreboardTag(typeTag(type));
            v.getPersistentDataContainer().set(key("worker_owner"), PersistentDataType.STRING, owner.toString());
            v.getPersistentDataContainer().set(key("worker_type"), PersistentDataType.STRING, type.name());
        });

        if (type == WorkerType.LUMBERJACK) {
            lumberjackEntities.put(owner, villager);
        } else {
            farmerEntities.put(owner, villager);
        }

        w.summoned = true;
        markDirty(owner);
        refreshForceLoadedChunks(owner);
        scheduleWork(owner, type, 1L);
    }

    private void unsummon(UUID owner, WorkerType type, boolean keepTracking) {
        cancelWork(owner, type);

        Map<UUID, Villager> map = type == WorkerType.LUMBERJACK ? lumberjackEntities : farmerEntities;
        Villager v = map.remove(owner);
        if (v != null && !v.isDead())
            v.remove();

        IslandWorkerData d = getData(owner);
        WorkerData w = d.get(type);

        w.summoned = false;
        w.currentKey = null;
        w.workMode = WorkMode.NONE;
        w.workUntilMillis = 0L;

        if (!keepTracking) {
            w.saplings.clear();
            w.grownTrees.clear();
            w.growingCrops.clear();
            w.grownCrops.clear();
            w.cropTypes.clear();
        }

        removeTexts(owner, type);
        refreshForceLoadedChunks(owner);
        markDirty(owner);
    }

    private void respawnSummonedWorkers() {
        for (UUID owner : dataMap.keySet()) {
            respawnSummonedWorkers(owner);
        }
    }

    public void preloadOwners(Collection<UUID> owners) {
        if (owners == null || owners.isEmpty())
            return;

        for (UUID owner : new LinkedHashSet<>(owners)) {
            if (owner == null)
                continue;
            getData(owner);
            respawnSummonedWorkers(owner);
            refreshForceLoadedChunks(owner);
        }
    }

    private void respawnSummonedWorkers(UUID owner) {
        IslandWorkerData d = getData(owner);

        if (d.lumberjack.purchased && d.lumberjack.summoned) {
            d.lumberjack.summoned = false;
            summon(owner, WorkerType.LUMBERJACK);
        }

        if (d.farmer.purchased && d.farmer.summoned) {
            d.farmer.summoned = false;
            summon(owner, WorkerType.FARMER);
        }

        scheduleNextWorkIfNeeded(owner, WorkerType.LUMBERJACK);
        scheduleNextWorkIfNeeded(owner, WorkerType.FARMER);
    }

    private void teleportWorkerNear(Villager villager, BlockPos target, UUID owner) {
        if (villager == null || target == null)
            return;

        Location safe = findSafeNear(target, owner);
        if (safe != null)
            villager.teleport(safe);
    }

    private Location findSafeNear(BlockPos target, UUID owner) {
        World w = Bukkit.getWorld(target.world);
        if (w == null)
            return null;

        int[][] dirs = {
                { 1, 0 }, { -1, 0 }, { 0, 1 }, { 0, -1 },
                { 1, 1 }, { 1, -1 }, { -1, 1 }, { -1, -1 },
                { 2, 0 }, { -2, 0 }, { 0, 2 }, { 0, -2 }
        };

        for (int[] d : dirs) {
            int x = target.x + d[0];
            int z = target.z + d[1];

            if (!islandManager.isInsideCurrentBorder(owner, x, z))
                continue;

            for (int y = target.y; y <= target.y + 4; y++) {
                Block feet = w.getBlockAt(x, y, z);
                Block head = w.getBlockAt(x, y + 1, z);
                Block floor = w.getBlockAt(x, y - 1, z);

                if (feet.isPassable() && head.isPassable() && floor.getType().isSolid()) {
                    return new Location(w, x + 0.5, y, z + 0.5);
                }
            }
        }

        return new Location(w, target.x + 0.5, target.y + 1, target.z + 0.5);
    }

    private void refreshAllForceLoadedChunks() {
        for (UUID owner : dataMap.keySet()) {
            refreshForceLoadedChunks(owner);
        }
    }

    private void refreshForceLoadedChunks(UUID owner) {
        World w = islandManager.getIslandWorld();
        if (w == null || owner == null)
            return;

        IslandWorkerData d = getData(owner);

        clearForceLoadedChunks(owner);

        boolean lumberjackKeepsChunkLoaded = d.lumberjack.summoned && !isStorageFull(d.lumberjack);
        boolean farmerKeepsChunkLoaded = d.farmer.summoned && !isStorageFull(d.farmer);
        if (!lumberjackKeepsChunkLoaded && !farmerKeepsChunkLoaded)
            return;

        int side = 10 + (islandManager.getBorderStage(owner) - 1) * 2;
        int cx = islandManager.getCenterX(owner);
        int cz = islandManager.getCenterZ(owner);

        int minX = cx - side / 2;
        int minZ = cz - side / 2;
        int maxX = minX + side - 1;
        int maxZ = minZ + side - 1;

        int minChunkX = Math.floorDiv(minX, 16);
        int maxChunkX = Math.floorDiv(maxX, 16);
        int minChunkZ = Math.floorDiv(minZ, 16);
        int maxChunkZ = Math.floorDiv(maxZ, 16);

        for (int chX = minChunkX; chX <= maxChunkX; chX++) {
            for (int chZ = minChunkZ; chZ <= maxChunkZ; chZ++) {
                w.setChunkForceLoaded(chX, chZ, true);
                d.forceLoadedChunks.add(chX + "," + chZ);
            }
        }
    }

    private void clearForceLoadedChunks(UUID owner) {
        World w = islandManager.getIslandWorld();
        if (w == null || owner == null)
            return;

        IslandWorkerData d = getData(owner);

        for (String s : new HashSet<>(d.forceLoadedChunks)) {
            String[] sp = s.split(",");
            if (sp.length != 2)
                continue;

            try {
                int x = Integer.parseInt(sp[0]);
                int z = Integer.parseInt(sp[1]);
                w.setChunkForceLoaded(x, z, false);
            } catch (Exception ignored) {
            }
        }

        d.forceLoadedChunks.clear();
    }

    private void clearAllForceLoadedChunks() {
        for (UUID owner : dataMap.keySet()) {
            clearForceLoadedChunks(owner);
        }
    }

    private void removeTexts(UUID owner, WorkerType type) {
        World w = islandManager.getIslandWorld();
        if (w == null)
            return;

        for (Entity e : w.getEntities()) {
            if (!e.getScoreboardTags().contains(TAG_TEXT))
                continue;
            if (owner != null && !e.getScoreboardTags().contains(ownerTag(owner)))
                continue;
            if (type != null && !e.getScoreboardTags().contains(typeTag(type)))
                continue;
            e.remove();
        }
    }

    private void removeAllWorkerTexts() {
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e.getScoreboardTags().contains(TAG_TEXT))
                    e.remove();
            }
        }
    }

    private void removeAllWorkerEntities() {
        for (World w : Bukkit.getWorlds()) {
            for (Entity e : w.getEntities()) {
                if (e.getScoreboardTags().contains(TAG_WORKER))
                    e.remove();
            }
        }
        lumberjackEntities.clear();
        farmerEntities.clear();
    }

    private boolean addToStorage(WorkerData w, ItemStack item) {
        if (item == null || item.getType().isAir() || item.getAmount() <= 0)
            return true;

        // 창고가 열려있으면, 플레이어가 이미 꺼낸 상태를 먼저 w.storage에 반영
        syncStorageFromOpenInventory(w);

        int maxSlots = storageSlots(w.stats.storageSize.level);
        ItemStack remaining = item.clone();

        // 기존 같은 아이템 스택에 먼저 합치기
        for (int i = 0; i < maxSlots; i++) {
            ItemStack cur = w.storage[i];
            if (cur == null || cur.getType().isAir())
                continue;
            if (!cur.isSimilar(remaining))
                continue;

            int max = cur.getMaxStackSize();
            int can = max - cur.getAmount();
            if (can <= 0)
                continue;

            int move = Math.min(can, remaining.getAmount());
            cur.setAmount(cur.getAmount() + move);
            remaining.setAmount(remaining.getAmount() - move);

            if (remaining.getAmount() <= 0) {
                refreshOpenStorageInventory(w);
                return true;
            }
        }

        // 빈 칸에 넣기
        for (int i = 0; i < maxSlots; i++) {
            ItemStack cur = w.storage[i];
            if (cur != null && !cur.getType().isAir())
                continue;

            int move = Math.min(remaining.getAmount(), remaining.getMaxStackSize());
            ItemStack put = remaining.clone();
            put.setAmount(move);

            w.storage[i] = put;

            remaining.setAmount(remaining.getAmount() - move);

            if (remaining.getAmount() <= 0) {
                refreshOpenStorageInventory(w);
                return true;
            }
        }

        refreshOpenStorageInventory(w);
        return false;
    }

    private boolean canFit(WorkerData w, ItemStack item) {
        if (item == null || item.getType().isAir())
            return true;

        // 창고가 열려있으면, 현재 열린 창고 상태 기준으로 공간 계산
        syncStorageFromOpenInventory(w);

        int maxSlots = storageSlots(w.stats.storageSize.level);
        int need = item.getAmount();

        for (int i = 0; i < maxSlots; i++) {
            ItemStack cur = w.storage[i];

            if (cur == null || cur.getType().isAir()) {
                need -= item.getMaxStackSize();
            } else if (cur.isSimilar(item)) {
                need -= Math.max(0, cur.getMaxStackSize() - cur.getAmount());
            }

            if (need <= 0)
                return true;
        }

        return false;
    }

    private boolean isStorageFull(WorkerData w) {
        int maxSlots = storageSlots(w.stats.storageSize.level);

        for (int i = 0; i < maxSlots; i++) {
            ItemStack cur = w.storage[i];
            if (cur == null || cur.getType().isAir())
                return false;
            if (cur.getAmount() < cur.getMaxStackSize())
                return false;
        }

        return true;
    }

    private int usedSlots(ItemStack[] storage) {
        int used = 0;
        for (ItemStack item : storage) {
            if (item != null && !item.getType().isAir())
                used++;
        }
        return used;
    }

    private void resizeStorage(WorkerData w) {
        if (w.storage == null || w.storage.length != 54) {
            ItemStack[] next = new ItemStack[54];
            if (w.storage != null) {
                System.arraycopy(w.storage, 0, next, 0, Math.min(w.storage.length, next.length));
            }
            w.storage = next;
        }
    }

    private int extraHarvestAmount(int level) {
        level = clamp(level, 1, 10);

        double chance = level * 0.03;
        if (ThreadLocalRandom.current().nextDouble() >= chance)
            return 0;

        int max = (int) Math.ceil(level / 3.0);
        return ThreadLocalRandom.current().nextInt(1, max + 1);
    }

    private long harvestMillis(WorkerType type, int level) {
        level = clamp(level, 1, 10);

        if (type == WorkerType.LUMBERJACK) {
            // 나무꾼 작업시간
            // Lv.1 = 100초, Lv.10 = 35초
            double sec = 80.0 - ((level - 1) * (50.0 / 9.0));
            return Math.round(sec * 1000.0);
        }

        // 농부 작업시간
        // Lv.1 = 60초, Lv.10 = 20초
        double sec = 60.0 - ((level - 1) * (40.0 / 9.0));
        return Math.round(sec * 1000.0);
    }

    private int storageSlots(int level) {
        level = clamp(level, 1, 9);
        return level * 6;
    }

    private void resetCropBlock(Block b, Material cropType) {
        b.setType(cropType, false);

        if (b.getBlockData() instanceof Ageable ageable) {
            ageable.setAge(0);
            b.setBlockData(ageable, false);
        }
    }

    private List<ItemStack> cropDrops(Material cropType, int efficiencyLevel) {
        int extra = extraHarvestAmount(efficiencyLevel);

        List<ItemStack> out = new ArrayList<>();

        switch (cropType) {
            case WHEAT -> {
                out.add(new ItemStack(Material.WHEAT, 1 + extra));
                out.add(new ItemStack(Material.WHEAT_SEEDS, ThreadLocalRandom.current().nextInt(1, 4)));
            }
            case CARROTS -> out.add(new ItemStack(Material.CARROT, 2 + extra));
            case POTATOES -> out.add(new ItemStack(Material.POTATO, 2 + extra));
            case BEETROOTS -> {
                out.add(new ItemStack(Material.BEETROOT, 1 + extra));
                out.add(new ItemStack(Material.BEETROOT_SEEDS, ThreadLocalRandom.current().nextInt(1, 3)));
            }
            default -> {
            }
        }

        return out;
    }

    private Material cropMainItem(Material cropType) {
        return switch (cropType) {
            case WHEAT -> Material.WHEAT;
            case CARROTS -> Material.CARROT;
            case POTATOES -> Material.POTATO;
            case BEETROOTS -> Material.BEETROOT;
            default -> cropType;
        };
    }

    private BlockPos findTrackedSaplingNear(WorkerData w, Location loc) {
        BlockPos exact = BlockPos.of(loc);
        if (w.saplings.contains(exact))
            return exact;

        for (BlockPos pos : w.saplings) {
            if (!Objects.equals(pos.world, loc.getWorld().getName()))
                continue;
            if (Math.abs(pos.x - loc.getBlockX()) <= 2
                    && Math.abs(pos.y - loc.getBlockY()) <= 1
                    && Math.abs(pos.z - loc.getBlockZ()) <= 2) {
                return pos;
            }
        }

        return null;
    }

    private void sortLogs(List<BlockPos> logs, UUID owner) {
        int cx = islandManager.getCenterX(owner);
        int cz = islandManager.getCenterZ(owner);

        logs.sort(
                Comparator.comparingInt((BlockPos p) -> p.y)
                        .thenComparingDouble(p -> {
                            double dx = p.x - cx;
                            double dz = p.z - cz;
                            return -(dx * dx + dz * dz);
                        }));
    }

    private boolean isPlayerAtOwnIsland(Player p) {
        if (p == null || !islandManager.isIslandWorld(p.getWorld()))
            return false;
        UUID at = islandManager.getIslandOwnerAt(p.getLocation());
        return at != null && at.equals(p.getUniqueId());
    }

    private boolean isSapling(Material m) {
        return m == Material.OAK_SAPLING;
    }

    private boolean isLog(Material m) {
        if (m == null)
            return false;
        return m.name().endsWith("_LOG") || m.name().endsWith("_STEM") || m.name().endsWith("_HYPHAE");
    }

    private boolean isLeaves(Material m) {
        return m != null && (m.name().endsWith("_LEAVES") || m == Material.MANGROVE_ROOTS);
    }

    private boolean isNaturalLeaf(Block block) {
        if (block == null || !isLeaves(block.getType()))
            return false;
        if (!(block.getBlockData() instanceof Leaves leaves))
            return false;
        return !leaves.isPersistent();
    }

    private boolean isTrackedLeafInsideOwnerFarm(UUID owner, BlockPos pos, Block block) {
        if (owner == null || pos == null || block == null)
            return false;
        if (!islandManager.isIslandWorld(block.getWorld()))
            return false;
        return islandManager.isInsideCurrentBorder(owner, pos.x(), pos.z());
    }

    private boolean isCrop(Material m) {
        return m == Material.WHEAT
                || m == Material.CARROTS
                || m == Material.POTATOES
                || m == Material.BEETROOTS;
    }

    private Component axeSprite(int level) {
        Material m;

        if (level >= 10) {
            m = Material.NETHERITE_AXE;
        } else if (level >= 9) {
            m = Material.DIAMOND_AXE;
        } else if (level >= 8) {
            m = Material.GOLDEN_AXE;
        } else if (level >= 7) {
            m = Material.IRON_AXE;
        } else if (level >= 5) {
            m = Material.COPPER_AXE;
        } else if (level >= 3) {
            m = Material.STONE_AXE;
        } else {
            m = Material.WOODEN_AXE;
        }

        return itemSprite(itemSpritePath(m));
    }

    private Component hoeSprite(int level) {
        Material m;

        if (level >= 10) {
            m = Material.NETHERITE_HOE;
        } else if (level >= 9) {
            m = Material.DIAMOND_HOE;
        } else if (level >= 8) {
            m = Material.GOLDEN_HOE;
        } else if (level >= 7) {
            m = Material.IRON_HOE;
        } else if (level >= 5) {
            m = Material.COPPER_HOE;
        } else if (level >= 3) {
            m = Material.STONE_HOE;
        } else {
            m = Material.WOODEN_HOE;
        }

        return itemSprite(itemSpritePath(m));
    }

    private Component itemOrBlockSprite(Material mat) {
        String path = itemSpritePath(mat);
        if (path.startsWith("block/"))
            return blockSprite(path);
        return itemSprite(path);
    }

    public Component workerPointSprite(WorkerType type) {
        return type == WorkerType.FARMER
                ? blockSprite("block/hay_block_side")
                : blockSprite("block/oak_sapling");
    }

    public int workerPointPrice() {
        return WORKER_POINT_PRICE;
    }

    public int workerCashPrice() {
        return WORKER_CASH_PRICE;
    }

    private int workerPointBalance(PlayerState state, WorkerType type) {
        if (state == null || type == null)
            return 0;
        return type == WorkerType.FARMER ? state.getFarmingPoints() : state.getLumberPoints();
    }

    private PlayerState playerState(Player player) {
        if (player == null)
            return null;
        return playerState(player.getUniqueId());
    }

    private PlayerState playerState(UUID uuid) {
        if (uuid == null)
            return null;
        RPG_Server rpg = RPG_Server.getInstance();
        if (rpg == null || rpg.getPlayerStateManager() == null)
            return null;
        PlayerState state = rpg.getPlayerStateManager().getState(uuid);
        if (state != null)
            return state;
        return rpg.getPlayerStateManager().getYmlManager().loadOrCreate(uuid);
    }

    private void savePlayerState(Player player, PlayerState state) {
        if (player == null || state == null)
            return;
        savePlayerState(player.getUniqueId(), state);
    }

    private void savePlayerState(UUID uuid, PlayerState state) {
        if (uuid == null || state == null)
            return;
        RPG_Server rpg = RPG_Server.getInstance();
        if (rpg == null || rpg.getPlayerStateManager() == null)
            return;
        rpg.getPlayerStateManager().getYmlManager().save(uuid, state);
    }

    private boolean canAwardIslandPoint(UUID owner, Player player) {
        if (owner == null || player == null)
            return false;
        UUID playerId = player.getUniqueId();
        if (owner.equals(playerId))
            return true;
        int perm = store == null ? -1 : store.getWhitelistPerm(owner, playerId);
        return perm >= 0 && (perm & IslandPermissionListener.PERM_BREAK) != 0;
    }

    private void addIslandPoint(UUID owner, WorkerType type, int amount, Location loc) {
        if (owner == null || type == null || amount <= 0)
            return;
        PlayerState state = playerState(owner);
        if (state == null)
            return;

        if (type == WorkerType.FARMER) {
            state.addFarmingPoints(amount);
        } else {
            state.addLumberPoints(amount);
        }
        savePlayerState(owner, state);
        spawnPointPopup(loc, type, amount);
    }

    private void spawnPointPopup(Location loc, WorkerType type, int amount) {
        if (loc == null || loc.getWorld() == null || amount <= 0)
            return;

        Component text = Component.empty()
                .append(workerPointSprite(type))
                .append(Component.text(" +" + amount, type == WorkerType.FARMER
                        ? NamedTextColor.YELLOW
                        : NamedTextColor.GREEN).decorate(TextDecoration.BOLD));

        TextDisplay display = loc.getWorld().spawn(loc, TextDisplay.class, td -> {
            td.text(text);
            td.setBillboard(Display.Billboard.CENTER);
            td.setSeeThrough(true);
            td.setShadowed(true);
            td.setAlignment(TextDisplay.TextAlignment.CENTER);
        });

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!display.isValid() || tick >= 26) {
                    display.remove();
                    cancel();
                    return;
                }
                display.teleport(display.getLocation().add(0.0, 0.035, 0.0));
                tick++;
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void markGrownOakLog(Block block) {
        if (block == null || block.getType() != Material.OAK_LOG)
            return;
        Set<String> set = grownOakLogSet(block.getChunk());
        set.add(blockPosString(block));
        saveGrownOakLogSet(block.getChunk(), set);
    }

    private boolean consumeGrownOakLog(Block block) {
        if (block == null)
            return false;
        Set<String> set = grownOakLogSet(block.getChunk());
        boolean removed = set.remove(blockPosString(block));
        if (removed) {
            saveGrownOakLogSet(block.getChunk(), set);
        }
        return removed;
    }

    private void removeGrownOakLog(Block block) {
        consumeGrownOakLog(block);
    }

    private Set<String> grownOakLogSet(Chunk chunk) {
        Set<String> out = new LinkedHashSet<>();
        if (chunk == null)
            return out;
        String raw = chunk.getPersistentDataContainer().get(key("island_grown_oak_logs"), PersistentDataType.STRING);
        if (raw == null || raw.isBlank())
            return out;
        for (String one : raw.split(";")) {
            if (one != null && !one.isBlank())
                out.add(one);
        }
        return out;
    }

    private void saveGrownOakLogSet(Chunk chunk, Set<String> set) {
        if (chunk == null)
            return;
        if (set == null || set.isEmpty()) {
            chunk.getPersistentDataContainer().remove(key("island_grown_oak_logs"));
            return;
        }
        chunk.getPersistentDataContainer().set(key("island_grown_oak_logs"), PersistentDataType.STRING,
                String.join(";", set));
    }

    private String blockPosString(Block block) {
        return block.getX() + "," + block.getY() + "," + block.getZ();
    }

    private void removeTrackedTreeLog(WorkerData worker, BlockPos pos) {
        if (worker == null || pos == null)
            return;
        for (GrownTreeData tree : worker.grownTrees.values()) {
            if (tree == null)
                continue;
            tree.logs.remove(pos);
            tree.leaves.remove(pos);
        }
    }

    private static Component atlasSprite(String atlas, String spritePath) {
        return Component.object(ObjectContents.sprite(
                Key.key("minecraft", atlas),
                Key.key("minecraft", spritePath))).color(NamedTextColor.WHITE);
    }

    private static Component blockSprite(String spritePath) {
        return atlasSprite("blocks", spritePath);
    }

    private static Component itemSprite(String spritePath) {
        return atlasSprite("items", spritePath);
    }

    private static Component itemSprite(Material material) {
        String path = material == null ? "item/barrier" : "item/" + material.name().toLowerCase(Locale.ROOT);
        return itemSprite(path);
    }

    private String itemSpritePath(Material mat) {
        return switch (mat) {
            case OAK_LOG -> "block/oak_log";

            case WHEAT -> "item/wheat";
            case WHEAT_SEEDS -> "item/wheat_seeds";
            case CARROT -> "item/carrot";
            case POTATO -> "item/potato";
            case BEETROOT -> "item/beetroot";
            case BEETROOT_SEEDS -> "item/beetroot_seeds";
            case STICK -> "item/stick";
            case APPLE -> "item/apple";

            case WOODEN_AXE -> "item/wooden_axe";
            case STONE_AXE -> "item/stone_axe";
            case IRON_AXE -> "item/iron_axe";
            case GOLDEN_AXE -> "item/golden_axe";
            case DIAMOND_AXE -> "item/diamond_axe";
            case NETHERITE_AXE -> "item/netherite_axe";

            case WOODEN_HOE -> "item/wooden_hoe";
            case STONE_HOE -> "item/stone_hoe";
            case IRON_HOE -> "item/iron_hoe";
            case GOLDEN_HOE -> "item/golden_hoe";
            case DIAMOND_HOE -> "item/diamond_hoe";
            case NETHERITE_HOE -> "item/netherite_hoe";

            case COPPER_AXE -> "item/copper_axe";
            case COPPER_HOE -> "item/copper_hoe";

            default -> {
                String n = mat.name().toLowerCase(Locale.ROOT);
                yield "item/" + n;
            }
        };
    }

    private NamespacedKey key(String name) {
        return new NamespacedKey(plugin, name);
    }

    private String ownerTag(UUID owner) {
        return "rpg_worker_owner_" + owner;
    }

    private String typeTag(WorkerType type) {
        return "rpg_worker_type_" + type.name().toLowerCase(Locale.ROOT);
    }

    private UUID readOwner(Entity e) {
        String s = e.getPersistentDataContainer().get(key("worker_owner"), PersistentDataType.STRING);
        if (s != null) {
            try {
                return UUID.fromString(s);
            } catch (Exception ignored) {
            }
        }

        for (String tag : e.getScoreboardTags()) {
            if (!tag.startsWith("rpg_worker_owner_"))
                continue;
            try {
                return UUID.fromString(tag.substring("rpg_worker_owner_".length()));
            } catch (Exception ignored) {
            }
        }

        return null;
    }

    private WorkerType readWorkerType(Entity e) {
        String s = e.getPersistentDataContainer().get(key("worker_type"), PersistentDataType.STRING);
        if (s != null) {
            try {
                return WorkerType.valueOf(s);
            } catch (Exception ignored) {
            }
        }

        for (String tag : e.getScoreboardTags()) {
            if (tag.equals(typeTag(WorkerType.LUMBERJACK)))
                return WorkerType.LUMBERJACK;
            if (tag.equals(typeTag(WorkerType.FARMER)))
                return WorkerType.FARMER;
        }

        return null;
    }

    private IslandWorkerData getData(UUID owner) {
        return dataMap.computeIfAbsent(owner, this::loadData);
    }

    private IslandWorkerData loadData(UUID owner) {
        IslandWorkerData d = new IslandWorkerData();
        if (store != null && owner != null) {
            loadWorker(owner, WorkerType.LUMBERJACK, d.lumberjack);
            loadWorker(owner, WorkerType.FARMER, d.farmer);
        }
        return d;
    }

    private void loadWorker(UUID owner, WorkerType type, WorkerData w) {
        YamlConfiguration cfg = store.loadWorker(owner, type);

        w.purchased = cfg.getBoolean("purchased", false);
        w.summoned = cfg.getBoolean("summoned", false);

        loadStat(cfg, "stats.harvestSpeed", w.stats.harvestSpeed);
        loadStat(cfg, "stats.storageSize", w.stats.storageSize);
        loadStat(cfg, "stats.care", w.stats.care);
        loadStat(cfg, "stats.efficiency", w.stats.efficiency);

        List<String> saplings = cfg.getStringList("saplings");
        for (String s : saplings) {
            BlockPos pos = parseWorkerPos(s);
            if (pos != null)
                w.saplings.add(pos);
        }

        List<String> growingCrops = cfg.getStringList("growingCrops");
        for (String s : growingCrops) {
            String[] sp = s.split("\\|");
            BlockPos pos = parseWorkerPos(sp[0]);
            if (pos == null)
                continue;

            w.growingCrops.add(pos);
            if (sp.length >= 2) {
                try {
                    w.cropTypes.put(pos, Material.valueOf(sp[1]));
                } catch (Exception ignored) {
                }
            }
        }

        ConfigurationSection grownTrees = cfg.getConfigurationSection("grownTrees");
        if (grownTrees != null) {
            List<String> keys = new ArrayList<>(grownTrees.getKeys(false));
            keys.sort(Comparator.comparingInt(Integer::parseInt));

            for (String idx : keys) {
                String path = "grownTrees." + idx;

                BlockPos key = parseWorkerPos(cfg.getString(path + ".key", ""));
                if (key == null)
                    continue;

                GrownTreeData tree = new GrownTreeData();

                String sap = cfg.getString(path + ".saplingType", "OAK_SAPLING");
                try {
                    tree.saplingType = Material.valueOf(sap);
                } catch (Exception ignored) {
                    tree.saplingType = Material.OAK_SAPLING;
                }

                for (String s : cfg.getStringList(path + ".logs")) {
                    BlockPos pos = parseWorkerPos(s);
                    if (pos != null)
                        tree.logs.add(pos);
                }

                for (String s : cfg.getStringList(path + ".leaves")) {
                    BlockPos pos = parseWorkerPos(s);
                    if (pos != null)
                        tree.leaves.add(pos);
                }

                w.grownTrees.put(key, tree);
            }
        }

        ConfigurationSection grownCrops = cfg.getConfigurationSection("grownCrops");
        if (grownCrops != null) {
            List<String> keys = new ArrayList<>(grownCrops.getKeys(false));
            keys.sort(Comparator.comparingInt(Integer::parseInt));

            for (String idx : keys) {
                String path = "grownCrops." + idx;
                BlockPos key = parseWorkerPos(cfg.getString(path + ".key", ""));
                if (key == null)
                    continue;

                Material mat;
                try {
                    mat = Material.valueOf(cfg.getString(path + ".type", "WHEAT"));
                } catch (Exception ignored) {
                    mat = Material.WHEAT;
                }

                w.grownCrops.put(key, new CropData(mat));
                w.cropTypes.put(key, mat);
            }
        }

        w.storage = loadStorage(cfg);

        resizeStorage(w);
    }

    private BlockPos parseWorkerPos(String value) {
        if (value == null || value.isBlank())
            return null;

        String[] sp = value.split(",");

        if (sp.length != 3)
            return null;

        try {
            return new BlockPos(islandWorldName(), Integer.parseInt(sp[0]), Integer.parseInt(sp[1]),
                    Integer.parseInt(sp[2]));
        } catch (Exception ignored) {
            return null;
        }
    }

    private String workerPosString(BlockPos pos) {
        return pos.x() + "," + pos.y() + "," + pos.z();
    }

    private String islandWorldName() {
        World world = islandManager.getIslandWorld();
        return world == null ? "island" : world.getName();
    }

    private ItemStack[] loadStorage(YamlConfiguration cfg) {
        ItemStack[] arr = new ItemStack[54];
        ConfigurationSection compressed = cfg.getConfigurationSection("storageItems");

        if (compressed == null)
            return arr;

        int slot = 0;
        List<String> keys = new ArrayList<>(compressed.getKeys(false));
        keys.sort(String::compareToIgnoreCase);

        for (String key : keys) {
            Material mat = Material.matchMaterial(key);
            if (mat == null || mat.isAir() || !mat.isItem())
                continue;

            long amount = Math.max(0L, compressed.getLong(key, 0L));
            int maxStack = new ItemStack(mat).getMaxStackSize();

            while (amount > 0 && slot < arr.length) {
                int move = (int) Math.min(amount, maxStack);
                arr[slot++] = new ItemStack(mat, move);
                amount -= move;
            }

            if (slot >= arr.length)
                break;
        }

        return arr;
    }

    private void loadStat(YamlConfiguration cfg, String path, WorkerStat stat) {
        stat.level = clamp(cfg.getInt(path + ".level", 1), 1, stat.maxLevel);
        stat.exp = Math.max(0, cfg.getInt(path + ".exp", 0));
    }

    public void saveAll() {
        saveDirty();
    }

    public void saveDirty() {
        if (store == null)
            return;

        Set<UUID> targets = new LinkedHashSet<>(dirtyOwners);
        dirtyOwners.removeAll(targets);

        for (UUID owner : targets) {
            IslandWorkerData d = dataMap.get(owner);
            if (d == null)
                continue;
            saveWorker(owner, WorkerType.LUMBERJACK, d.lumberjack);
            saveWorker(owner, WorkerType.FARMER, d.farmer);
        }
    }

    public void saveDirty(UUID owner) {
        if (owner == null)
            return;
        if (!dirtyOwners.remove(owner))
            return;
        if (store == null)
            return;
        IslandWorkerData d = dataMap.get(owner);
        if (d == null)
            return;
        saveWorker(owner, WorkerType.LUMBERJACK, d.lumberjack);
        saveWorker(owner, WorkerType.FARMER, d.farmer);
    }

    private void markDirty(UUID owner) {
        if (owner != null)
            dirtyOwners.add(owner);
    }

    private void saveWorker(UUID owner, WorkerType type, WorkerData w) {
        YamlConfiguration cfg = new YamlConfiguration();

        cfg.set("purchased", w.purchased);
        cfg.set("summoned", w.summoned);

        saveStat(cfg, "stats.harvestSpeed", w.stats.harvestSpeed);
        saveStat(cfg, "stats.storageSize", w.stats.storageSize);
        saveStat(cfg, "stats.care", w.stats.care);
        saveStat(cfg, "stats.efficiency", w.stats.efficiency);

        List<String> saplings = new ArrayList<>();
        for (BlockPos pos : w.saplings)
            saplings.add(workerPosString(pos));
        cfg.set("saplings", saplings);

        List<String> growingCrops = new ArrayList<>();
        for (BlockPos pos : w.growingCrops) {
            Material mat = w.cropTypes.getOrDefault(pos, Material.WHEAT);
            growingCrops.add(workerPosString(pos) + "|" + mat.name());
        }
        cfg.set("growingCrops", growingCrops);

        int i = 0;
        for (Map.Entry<BlockPos, GrownTreeData> e : w.grownTrees.entrySet()) {
            String path = "grownTrees." + i++;

            cfg.set(path + ".key", workerPosString(e.getKey()));
            cfg.set(path + ".saplingType",
                    e.getValue().saplingType == null ? Material.OAK_SAPLING.name() : e.getValue().saplingType.name());

            List<String> logs = new ArrayList<>();
            for (BlockPos pos : e.getValue().logs)
                logs.add(workerPosString(pos));
            cfg.set(path + ".logs", logs);

            List<String> leaves = new ArrayList<>();
            for (BlockPos pos : e.getValue().leaves)
                leaves.add(workerPosString(pos));
            cfg.set(path + ".leaves", leaves);
        }

        i = 0;
        for (Map.Entry<BlockPos, CropData> e : w.grownCrops.entrySet()) {
            String path = "grownCrops." + i++;

            cfg.set(path + ".key", workerPosString(e.getKey()));
            cfg.set(path + ".type", e.getValue().type.name());
        }

        saveStorage(cfg, w);
        store.saveWorker(owner, type, cfg);
    }

    private void saveStorage(YamlConfiguration cfg, WorkerData w) {
        Map<Material, Long> totals = new TreeMap<>(Comparator.comparing(Enum::name));

        if (w.storage != null) {
            for (ItemStack item : w.storage) {
                if (item == null || item.getType().isAir() || item.getAmount() <= 0)
                    continue;
                totals.merge(item.getType(), (long) item.getAmount(), Long::sum);
            }
        }

        for (Map.Entry<Material, Long> entry : totals.entrySet()) {
            cfg.set("storageItems." + entry.getKey().name(), entry.getValue());
        }
    }

    private void saveStat(YamlConfiguration cfg, String path, WorkerStat stat) {
        cfg.set(path + ".level", stat.level);
        cfg.set(path + ".exp", stat.exp);
    }

    private PlayerInfoManager pim() {
        if (cachedPim != null)
            return cachedPim;

        try {
            Method m = plugin.getClass().getMethod("getPlayerInfoManager");
            Object r = m.invoke(plugin);
            if (r instanceof PlayerInfoManager p) {
                cachedPim = p;
                return p;
            }
        } catch (Throwable ignored) {
        }

        return null;
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static String fmt(long v) {
        return String.format("%,d", v);
    }

    private record WorkerTaskKey(UUID owner, WorkerType type) {
    }

    public enum WorkerType {
        LUMBERJACK("나무꾼"),
        FARMER("농부");

        public final String displayName;

        WorkerType(String displayName) {
            this.displayName = displayName;
        }
    }

    private enum WorkMode {
        NONE,
        LOG,
        LEAVES,
        CROP
    }

    public static class IslandWorkerData {
        public final WorkerData lumberjack = new WorkerData();
        public final WorkerData farmer = new WorkerData();

        // 이 섬에서 현재 강제 로딩 중인 청크 목록
        // 나무꾼/농부 중 하나라도 소환돼 있으면 섬 전체 청크를 로딩하므로 섬 단위로 관리해야 함
        public final Set<String> forceLoadedChunks = new HashSet<>();

        public WorkerData get(WorkerType type) {
            return type == WorkerType.LUMBERJACK ? lumberjack : farmer;
        }
    }

    public static class WorkerData {
        public boolean purchased = false;
        public boolean summoned = false;

        public WorkerStats stats = new WorkerStats();
        public ItemStack[] storage = new ItemStack[54];

        public Set<BlockPos> saplings = new LinkedHashSet<>();
        public LinkedHashMap<BlockPos, GrownTreeData> grownTrees = new LinkedHashMap<>();

        public Set<BlockPos> growingCrops = new LinkedHashSet<>();
        public LinkedHashMap<BlockPos, CropData> grownCrops = new LinkedHashMap<>();
        public Map<BlockPos, Material> cropTypes = new HashMap<>();

        public BlockPos currentKey;
        public WorkMode workMode = WorkMode.NONE;
        public long workUntilMillis = 0L;
        public long lastCareMillis = 0L;
        public long displayHoldUntilMillis = 0L;
    }

    public static class WorkerStats {
        public WorkerStat harvestSpeed = new WorkerStat(10);
        public WorkerStat storageSize = new WorkerStat(9);
        public WorkerStat care = new WorkerStat(10);
        public WorkerStat efficiency = new WorkerStat(10);

        private void addOneExpByKey(String key) {
            switch (key) {
                case "harvestSpeed" -> harvestSpeed.addExp(1);
                case "storageSize" -> storageSize.addExp(1);
                case "care" -> care.addExp(1);
                case "efficiency" -> efficiency.addExp(1);
            }
        }

        private void addOneRandomAvailableExp() {
            List<String> keys = new ArrayList<>();

            if (harvestSpeed.level < harvestSpeed.maxLevel)
                keys.add("harvestSpeed");
            if (storageSize.level < storageSize.maxLevel)
                keys.add("storageSize");
            if (care.level < care.maxLevel)
                keys.add("care");
            if (efficiency.level < efficiency.maxLevel)
                keys.add("efficiency");

            if (keys.isEmpty())
                return;

            addOneExpByKey(keys.get(ThreadLocalRandom.current().nextInt(keys.size())));
        }

        private double[] randomBiasedWeightsNoZero(int size) {
            ThreadLocalRandom random = ThreadLocalRandom.current();

            double[] weights = new double[size];

            /*
             * 편파 강도.
             * 0.6 근처면 비교적 고르게,
             * 4.5 근처면 한두 개가 강하게 튐.
             */
            double biasPower = random.nextDouble(0.6, 4.5);

            for (int i = 0; i < size; i++) {
                /*
                 * 최소 가중치 0.08을 깔아둠.
                 * 그래서 편파가 강해도 완전 0%가 되지 않음.
                 */
                double base = random.nextDouble(0.08, 1.0);

                /*
                 * pow 방식:
                 * base가 1에 가까운 스탯은 살아남고,
                 * base가 낮은 스탯은 작아짐.
                 *
                 * 예:
                 * base=0.9, power=4 => 0.6561
                 * base=0.2, power=4 => 0.0016
                 */
                weights[i] = Math.pow(base, biasPower);
            }

            /*
             * 가끔 매우 강한 편파를 줌.
             * 그래도 다른 스탯 가중치를 0으로 만들지는 않음.
             */
            if (random.nextDouble() < 0.20) {
                int jackpot = random.nextInt(size);

                for (int i = 0; i < size; i++) {
                    if (i == jackpot) {
                        weights[i] *= random.nextDouble(3.0, 8.0);
                    } else {
                        weights[i] *= random.nextDouble(0.25, 1.0);
                    }
                }
            }

            return weights;
        }

        private int weightedRandomIndex(double[] weights) {
            double total = 0.0;

            for (double w : weights) {
                total += Math.max(0.0, w);
            }

            if (total <= 0.0) {
                return ThreadLocalRandom.current().nextInt(weights.length);
            }

            double r = ThreadLocalRandom.current().nextDouble(total);
            double acc = 0.0;

            for (int i = 0; i < weights.length; i++) {
                acc += Math.max(0.0, weights[i]);

                if (r <= acc) {
                    return i;
                }
            }

            return weights.length - 1;
        }

        public Map<String, Integer> addRandomExp(int amount) {
            Map<String, Integer> added = new LinkedHashMap<>();

            added.put("harvestSpeed", 0);
            added.put("storageSize", 0);
            added.put("care", 0);
            added.put("efficiency", 0);

            if (amount <= 0)
                return added;

            List<String> keys = List.of(
                    "harvestSpeed",
                    "storageSize",
                    "care",
                    "efficiency");

            /*
             * 0 방지용 최소 보장.
             * 100 구매면 각 스탯 최소 +5
             * 1000 구매면 각 스탯 최소 +50
             */
            int minEach = Math.max(1, (int) Math.floor(amount * 0.05));
            int guaranteedTotal = minEach * keys.size();

            // amount가 너무 작을 때 방어
            if (guaranteedTotal > amount) {
                minEach = 1;
                guaranteedTotal = Math.min(amount, keys.size());
            }

            for (int i = 0; i < guaranteedTotal; i++) {
                String key = keys.get(i % keys.size());
                addOneExpByKey(key);
                added.put(key, added.get(key) + 1);
            }

            int remain = amount - guaranteedTotal;
            if (remain <= 0)
                return added;

            /*
             * 구매 1회마다 가중치를 새로 뽑음.
             * 각 스탯의 가중치는 0이 될 수 없음.
             *
             * biasPower가 클수록 편파가 강해짐.
             * 단, 최소 보장치가 이미 있어서 최종 결과 0은 안 나옴.
             */
            double[] weights = randomBiasedWeightsNoZero(keys.size());

            for (int i = 0; i < remain; i++) {
                String selected = keys.get(weightedRandomIndex(weights));
                addOneExpByKey(selected);
                added.put(selected, added.get(selected) + 1);
            }

            return added;
        }

    }

    public static class WorkerStat {
        public int level = 1;
        public int exp = 0;
        public final int maxLevel;

        public WorkerStat(int maxLevel) {
            this.maxLevel = maxLevel;
        }

        public void addExp(int amount) {
            if (level >= maxLevel) {
                exp = 0;
                return;
            }

            exp += Math.max(0, amount);

            while (level < maxLevel) {
                int need = level * 100;
                if (exp < need)
                    break;

                exp -= need;
                level++;
            }

            if (level >= maxLevel) {
                level = maxLevel;
                exp = 0;
            }
        }
    }

    public static class GrownTreeData {
        public Material saplingType = Material.OAK_SAPLING;
        public List<BlockPos> logs = new ArrayList<>();
        public List<BlockPos> leaves = new ArrayList<>();
    }

    public static class CropData {
        public Material type;

        public CropData(Material type) {
            this.type = type;
        }
    }

    public static class BlockDataCrop {
        public Material material;

        public BlockDataCrop(Material material) {
            this.material = material;
        }
    }

    public record BlockPos(String world, int x, int y, int z) {
        public static BlockPos of(Block b) {
            return new BlockPos(b.getWorld().getName(), b.getX(), b.getY(), b.getZ());
        }

        public static BlockPos of(Location loc) {
            return new BlockPos(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        }

        public String serialize() {
            return world + "," + x + "," + y + "," + z;
        }

        public Block block() {
            World w = Bukkit.getWorld(world);
            if (w == null)
                throw new IllegalStateException("월드를 찾을 수 없음: " + world);
            return w.getBlockAt(x, y, z);
        }

        public static BlockPos parse(String s) {
            if (s == null || s.isBlank())
                return null;

            String[] sp = s.split(",");
            if (sp.length != 4)
                return null;

            try {
                return new BlockPos(
                        sp[0],
                        Integer.parseInt(sp[1]),
                        Integer.parseInt(sp[2]),
                        Integer.parseInt(sp[3]));
            } catch (Exception ignored) {
                return null;
            }
        }
    }

    public record WorkerStorageHolder(UUID owner, WorkerType type) implements InventoryHolder {
        @Override
        public @NotNull Inventory getInventory() {
            return Bukkit.createInventory(null, 9);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerUseBoneMealOnCrop(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK)
            return;

        if (e.getClickedBlock() == null)
            return;

        // 양손 이벤트 중복 방지.
        // 오프핸드 뼈가루까지 허용하고 싶으면 이 부분은 아래 설명 참고.
        if (e.getHand() == null)
            return;

        Player p = e.getPlayer();
        Block b = e.getClickedBlock();

        // 팜 월드 작물에만 적용
        if (!islandManager.isIslandWorld(b.getWorld()))
            return;

        // 작물만 적용
        if (!isCrop(b.getType()))
            return;

        ItemStack item = e.getItem();
        if (item == null || item.getType() != Material.BONE_MEAL)
            return;

        // 이미 다 자란 작물은 제외
        if (isFullyGrownCropBlock(b))
            return;

        // 30% 선실패
        if (!boneMealSucceeds()) {
            e.setCancelled(true);

            // 실패해도 뼈가루를 소모시키고 싶으면 이 줄 주석 해제
            consumeOneBoneMeal(p, e.getHand());

            p.spawnParticle(
                    Particle.SMOKE,
                    b.getLocation().add(0.5, 0.7, 0.5),
                    4,
                    0.15,
                    0.15,
                    0.15,
                    0.01);

            p.playSound(
                    b.getLocation(),
                    Sound.BLOCK_COMPOSTER_FILL,
                    SoundCategory.BLOCKS,
                    0.6f,
                    0.7f);
        }

        // 성공이면 cancel 안 함 → 이후 바닐라 뼈가루 로직 그대로 진행
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDispenserUseBoneMealOnCrop(BlockDispenseEvent e) {
        if (e.getBlock().getType() != Material.DISPENSER || e.getItem().getType() != Material.BONE_MEAL)
            return;
        if (!islandManager.isIslandWorld(e.getBlock().getWorld()))
            return;
        if (!(e.getBlock().getBlockData() instanceof Directional directional))
            return;

        Block crop = e.getBlock().getRelative(directional.getFacing());
        if (!isCrop(crop.getType()) || isFullyGrownCropBlock(crop))
            return;
        if (boneMealSucceeds())
            return;

        e.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> consumeOneBoneMeal(e.getBlock()));

        crop.getWorld().spawnParticle(
                Particle.SMOKE,
                crop.getLocation().add(0.5, 0.7, 0.5),
                4,
                0.15,
                0.15,
                0.15,
                0.01);
        crop.getWorld().playSound(
                crop.getLocation(),
                Sound.BLOCK_COMPOSTER_FILL,
                SoundCategory.BLOCKS,
                0.6f,
                0.7f);
    }

    private boolean boneMealSucceeds() {
        return ThreadLocalRandom.current().nextDouble() < BONE_MEAL_SUCCESS_CHANCE;
    }

    private void consumeOneBoneMeal(Player p, EquipmentSlot hand) {
        if (p == null || hand == null)
            return;

        ItemStack item = hand == EquipmentSlot.OFF_HAND
                ? p.getInventory().getItemInOffHand()
                : p.getInventory().getItemInMainHand();

        if (item == null || item.getType() != Material.BONE_MEAL)
            return;

        if (p.getGameMode() == GameMode.CREATIVE)
            return;

        int amount = item.getAmount();

        if (amount <= 1) {
            if (hand == EquipmentSlot.OFF_HAND) {
                p.getInventory().setItemInOffHand(null);
            } else {
                p.getInventory().setItemInMainHand(null);
            }
        } else {
            item.setAmount(amount - 1);
        }
    }

    private void consumeOneBoneMeal(Block dispenserBlock) {
        if (dispenserBlock == null || !(dispenserBlock.getState() instanceof Dispenser dispenser))
            return;

        Inventory inventory = dispenser.getInventory();
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack item = inventory.getItem(slot);
            if (item == null || item.getType() != Material.BONE_MEAL)
                continue;

            if (item.getAmount() <= 1) {
                inventory.setItem(slot, null);
            } else {
                item.setAmount(item.getAmount() - 1);
                inventory.setItem(slot, item);
            }
            return;
        }
    }

}
