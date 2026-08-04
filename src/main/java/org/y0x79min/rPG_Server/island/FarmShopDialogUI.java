// FarmShopDialogUI.java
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
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.cash.CashPurchaseFormat;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfo;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class FarmShopDialogUI {

    private static final long LEAF_CLEAR_PRICE = 1_000L;
    private static final int LEAF_CLEAR_BLOCKS_PER_TICK = 1500;
    private static final int LEAF_CLEAR_EXTRA_HEIGHT = 16;

    private final IslandManager manager;
    private final Plugin plugin;
    private final Set<UUID> leafClearRunning = ConcurrentHashMap.newKeySet();
    private PlayerInfoManager cachedPim;

    private enum Target {
        BORDER, HEIGHT
    }

    private enum Pay {
        MONEY, CASH
    }

    public FarmShopDialogUI(IslandManager manager) {
        this.manager = manager;
        this.plugin = manager.getPlugin();
    }

    public void openShop(Player p) {
        if (p == null)
            return;

        World w = p.getWorld();
        if (!manager.isIslandWorld(w)) {
            p.sendMessage("§c본인 팜에서 상점을 이용하세요");
            return;
        }

        UUID at = manager.getIslandOwnerAt(p.getLocation());
        if (at == null || !at.equals(p.getUniqueId())) {
            p.sendMessage("§c본인 팜에서 상점을 이용하세요");
            return;
        }

        Dialog d = buildShopDialog(p, " ");
        if (d != null)
            p.showDialog(d);
    }

    private Dialog buildShopDialog(Player p, String messageLine) {
        PlayerInfoManager pim = pim();
        if (pim == null) {
            p.sendMessage("§cPlayerInfoManager를 찾을 수 없습니다.");
            return null;
        }

        PlayerInfo info = pim.getOrLoad(p.getUniqueId());
        if (info == null) {
            p.sendMessage("§cPlayerInfo를 찾을 수 없습니다.");
            return null;
        }

        long money = info.getMoney();
        long cash = info.getCash();
        UUID owner = p.getUniqueId();

        // ===== border =====
        int borderStage = manager.getBorderStage(owner);
        int curSide = 10 + (borderStage - 1) * 2;
        int maxStage = manager.getMaxBorderStage();
        int maxSide = 10 + (maxStage - 1) * 2;

        boolean borderMaxed = borderStage >= maxStage;
        int nextSide = borderMaxed ? curSide : (curSide + 2);

        long borderMoneyPrice = expansionPrice(borderStage, Pay.MONEY);
        long borderCashPrice = expansionPrice(borderStage, Pay.CASH);

        // ===== height =====
        int heightStage = manager.getBuildHeightStage(owner);
        int curMaxY = manager.getBuildMaxY(owner);
        int maxHeightStage = manager.getMaxBuildHeightStage();
        int maxBuildY = manager.getMaxBuildY();
        boolean heightMaxed = heightStage >= maxHeightStage;
        int nextMaxY = heightMaxed ? curMaxY : (curMaxY + 1);

        long heightMoneyPrice = expansionPrice(heightStage, Pay.MONEY);
        long heightCashPrice = expansionPrice(heightStage, Pay.CASH);

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(
                (messageLine == null || messageLine.isBlank())
                        ? Component.text(" ", NamedTextColor.WHITE)
                        : Component.text(messageLine, NamedTextColor.RED).decorate(TextDecoration.BOLD),
                500));

        body.add(DialogBody.plainMessage(
                Component.text("보유중인 골드: ", NamedTextColor.WHITE)
                        .append(Component.text("§l" + fmt(money) + "§e💰", NamedTextColor.YELLOW)),
                500));

        body.add(DialogBody.plainMessage(
                Component.text("보유중인 캐시: ", NamedTextColor.WHITE)
                        .append(Component.text("§l" + fmt(cash) + "§a💵", NamedTextColor.GREEN)),
                500));

        DialogBase base = DialogBase.builder(
                Component.text("팜 상점", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        List<ActionButton> buttons = new ArrayList<>();

        // 1줄: 넓이 확장
        buttons.add(ActionButton.builder(Component.text("팜 넓이 확장", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .tooltip(tooltip(
                        "현재 넓이: " + curSide + "x" + curSide,
                        borderMaxed ? "최대 단계입니다." : ("확장시: " + nextSide + "x" + nextSide),
                        "최대 넓이: " + maxSide + "x" + maxSide))
                .action(null)
                .width(150)
                .build());

        // border 구매 버튼(최대면 비활성)
        if (borderMaxed) {
            buttons.add(ActionButton.builder(Component.text("최대", NamedTextColor.DARK_GRAY)).action(null).width(120)
                    .build());
            buttons.add(ActionButton.builder(Component.text("최대", NamedTextColor.DARK_GRAY)).action(null).width(120)
                    .build());
        } else {
            buttons.add(ActionButton.builder(Component.text("💰 " + fmt(borderMoneyPrice), NamedTextColor.YELLOW))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (!(aud instanceof Player pl))
                            return;
                        aud.closeDialog();
                        Bukkit.getScheduler().runTask(plugin, () -> tryOpenConfirm(pl, Target.BORDER, Pay.MONEY));
                    })))
                    .width(120)
                    .build());

            buttons.add(ActionButton.builder(Component.text("💵 " + fmt(borderCashPrice), NamedTextColor.GREEN))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (!(aud instanceof Player pl))
                            return;
                        aud.closeDialog();
                        Bukkit.getScheduler().runTask(plugin, () -> tryOpenConfirm(pl, Target.BORDER, Pay.CASH));
                    })))
                    .width(120)
                    .build());
        }

        // 2줄: 높이 확장
        buttons.add(ActionButton.builder(Component.text("팜 높이 확장", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .tooltip(tooltip(
                        "현재 높이: Y " + curMaxY,
                        heightMaxed ? "최대 높이입니다." : ("확장시: Y " + nextMaxY),
                        "최대 높이: Y " + maxBuildY))
                .action(null)
                .width(150)
                .build());

        if (heightMaxed) {
            buttons.add(ActionButton.builder(Component.text("최대", NamedTextColor.DARK_GRAY)).action(null).width(120)
                    .build());
            buttons.add(ActionButton.builder(Component.text("최대", NamedTextColor.DARK_GRAY)).action(null).width(120)
                    .build());
        } else {
            buttons.add(ActionButton.builder(Component.text("💰 " + fmt(heightMoneyPrice), NamedTextColor.YELLOW))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (!(aud instanceof Player pl))
                            return;
                        aud.closeDialog();
                        Bukkit.getScheduler().runTask(plugin, () -> tryOpenConfirm(pl, Target.HEIGHT, Pay.MONEY));
                    })))
                    .width(120)
                    .build());

            buttons.add(ActionButton.builder(Component.text("💵 " + fmt(heightCashPrice), NamedTextColor.GREEN))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (!(aud instanceof Player pl))
                            return;
                        aud.closeDialog();
                        Bukkit.getScheduler().runTask(plugin, () -> tryOpenConfirm(pl, Target.HEIGHT, Pay.CASH));
                    })))
                    .width(120)
                    .build());
        }

        // 3줄: 자연 나뭇잎 제거
        // appendLeafClearShopRow(buttons, owner);

        // 4줄: 나무꾼 고용
        appendWorkerShopRow(buttons, p, owner, IslandWorkerManager.WorkerType.LUMBERJACK);

        // 5줄: 농부 고용
        appendWorkerShopRow(buttons, p, owner, IslandWorkerManager.WorkerType.FARMER);

        ActionButton exit = ActionButton.builder(Component.text("돌아가기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player) {
                        aud.closeDialog();
                        manager.getDialogs().openManage(p);
                    }
                })))
                .width(120)
                .build();

        return Dialog.create(b -> b.empty()
                .base(base)
                .type(DialogType.multiAction(buttons, exit, 3)));
    }

    private void tryOpenConfirm(Player p, Target target, Pay pay) {
        World w = p.getWorld();
        if (!manager.isIslandWorld(w)) {
            p.sendMessage("§c본인 팜에서 상점을 이용하세요");
            return;
        }

        UUID at = manager.getIslandOwnerAt(p.getLocation());
        if (at == null || !at.equals(p.getUniqueId())) {
            p.sendMessage("§c본인 팜에서 상점을 이용하세요");
            return;
        }

        // 최대 단계 체크(넓이)
        if (target == Target.BORDER) {
            int borderStage = manager.getBorderStage(at);
            if (borderStage >= manager.getMaxBorderStage()) {
                Dialog shop = buildShopDialog(p, "이미 최대 단계입니다.");
                if (shop != null)
                    p.showDialog(shop);
                return;
            }
        } else {
            int heightStage = manager.getBuildHeightStage(at);
            if (heightStage >= manager.getMaxBuildHeightStage()) {
                Dialog shop = buildShopDialog(p, "이미 최대 높이입니다.");
                if (shop != null)
                    p.showDialog(shop);
                return;
            }
        }

        PlayerInfoManager pim = pim();
        if (pim == null)
            return;

        PlayerInfo info = pim.getOrLoad(p.getUniqueId());
        if (info == null)
            return;

        long have = (pay == Pay.MONEY) ? info.getMoney() : info.getCash();

        int borderStage = manager.getBorderStage(at);
        int heightStage = manager.getBuildHeightStage(at);

        int curSide = 10 + (borderStage - 1) * 2;
        int nextSide = curSide + 2;

        int curMaxY = manager.getBuildMaxY(at);
        int nextMaxY = curMaxY + 1;

        long price;
        if (target == Target.BORDER) {
            price = expansionPrice(borderStage, pay);
        } else {
            price = expansionPrice(heightStage, pay);
        }

        if (have < price && pay == Pay.MONEY) {
            Dialog shop = buildShopDialog(p, (pay == Pay.MONEY) ? "골드가 부족합니다." : "캐시가 부족합니다.");
            if (shop != null)
                p.showDialog(shop);
            return;
        }

        Dialog confirm = buildConfirmDialog(p, target, pay,
                curSide, nextSide, curMaxY, nextMaxY,
                price, have - price);
        if (confirm != null)
            p.showDialog(confirm);
    }

    private void appendLeafClearShopRow(List<ActionButton> buttons, UUID owner) {
        boolean running = owner != null && leafClearRunning.contains(owner);

        buttons.add(ActionButton.builder(Component.text("팜 나뭇잎 전체 제거", NamedTextColor.WHITE)
                .decorate(TextDecoration.BOLD))
                .tooltip(tooltip(
                        "본인 팜 안의 자연 나뭇잎만 제거합니다.",
                        "persistent=false 나뭇잎만 대상입니다.",
                        "나무꾼이 기억한 grownTrees.leaves도 같이 정리합니다."))
                .action(null)
                .width(150)
                .build());

        buttons.add(ActionButton.builder(Component.text(running ? "진행중" : "💰 " + fmt(LEAF_CLEAR_PRICE),
                running ? NamedTextColor.DARK_GRAY : NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                .tooltip(running
                        ? Component.text("이미 나뭇잎 제거 작업이 진행중입니다.", NamedTextColor.GRAY)
                        : tooltip("가격: " + fmt(LEAF_CLEAR_PRICE) + " 골드", "캐시가 아닌 골드 상품입니다."))
                .action(running ? null : DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> tryOpenLeafClearConfirm(pl));
                })))
                .width(120)
                .build());

        buttons.add(ActionButton.builder(Component.text("캐시X", NamedTextColor.DARK_GRAY))
                .tooltip(Component.text("이 상품은 골드로만 구매합니다.", NamedTextColor.GRAY))
                .action(null)
                .width(120)
                .build());
    }

    private void tryOpenLeafClearConfirm(Player p) {
        if (!isAtOwnIsland(p)) {
            p.sendMessage("§c본인 팜에서 상점을 이용하세요");
            return;
        }

        UUID owner = p.getUniqueId();
        if (leafClearRunning.contains(owner)) {
            Dialog shop = buildShopDialog(p, "이미 나뭇잎 제거 작업이 진행중입니다.");
            if (shop != null)
                p.showDialog(shop);
            return;
        }

        PlayerInfoManager pim = pim();
        if (pim == null)
            return;

        long have = pim.getMoney(p);
        if (have < LEAF_CLEAR_PRICE) {
            Dialog shop = buildShopDialog(p, "골드가 부족합니다.");
            if (shop != null)
                p.showDialog(shop);
            return;
        }

        p.showDialog(buildLeafClearConfirmDialog(have));
    }

    private Dialog buildLeafClearConfirmDialog(long have) {
        List<DialogBody> body = List.of(
                DialogBody.plainMessage(Component.text("팜 나뭇잎 전체 제거를", NamedTextColor.WHITE), 500),
                DialogBody.plainMessage(Component.text("골드 ", NamedTextColor.WHITE)
                        .append(Component.text(fmt(LEAF_CLEAR_PRICE) + "💰", NamedTextColor.YELLOW)
                                .decorate(TextDecoration.BOLD))
                        .append(Component.text("으로 구매 하시겠습니까?", NamedTextColor.WHITE)), 500),
                DialogBody.plainMessage(Component.text("구매 후 잔액  ", NamedTextColor.WHITE)
                        .append(Component.text(fmt(have - LEAF_CLEAR_PRICE) + "💰", NamedTextColor.YELLOW)
                                .decorate(TextDecoration.BOLD)), 500),
                DialogBody.plainMessage(Component.text("persistent=false 자연 나뭇잎만 천천히 제거됩니다.", NamedTextColor.GRAY), 500));

        DialogBase base = DialogBase.builder(Component.text("구매확인", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        ActionButton buy = ActionButton.builder(Component.text("구매", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> doLeafClearPurchase(pl));
                })))
                .width(120)
                .build();

        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        Dialog shop = buildShopDialog(pl, " ");
                        if (shop != null)
                            pl.showDialog(shop);
                    });
                })))
                .width(120)
                .build();

        return Dialog.create(b -> b.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(buy, cancel), cancel, 2)));
    }

    private void doLeafClearPurchase(Player p) {
        if (!isAtOwnIsland(p)) {
            p.sendMessage("§c본인 팜에서 상점을 이용하세요");
            return;
        }

        UUID owner = p.getUniqueId();
        if (!leafClearRunning.add(owner)) {
            Dialog shop = buildShopDialog(p, "이미 나뭇잎 제거 작업이 진행중입니다.");
            if (shop != null)
                p.showDialog(shop);
            return;
        }

        PlayerInfoManager pim = pim();
        if (pim == null) {
            leafClearRunning.remove(owner);
            return;
        }

        if (!pim.takeMoney(p, LEAF_CLEAR_PRICE)) {
            leafClearRunning.remove(owner);
            Dialog shop = buildShopDialog(p, "골드가 부족합니다.");
            if (shop != null)
                p.showDialog(shop);
            return;
        }

        p.sendMessage("§a[팜 상점] 나뭇잎 제거 작업을 시작했습니다.");
        startLeafClearTask(owner);
    }

    private void startLeafClearTask(UUID owner) {
        World world = manager.getIslandWorld();
        Player player = Bukkit.getPlayer(owner);
        if (world == null || owner == null) {
            leafClearRunning.remove(owner);
            PlayerInfoManager pim = pim();
            if (pim != null && owner != null) {
                pim.addMoney(owner, LEAF_CLEAR_PRICE);
            }
            return;
        }

        int side = 10 + (manager.getBorderStage(owner) - 1) * 2;
        int centerX = manager.getCenterX(owner);
        int centerZ = manager.getCenterZ(owner);

        int minX = centerX - (side / 2);
        int minZ = centerZ - (side / 2);
        int maxX = minX + side - 1;
        int maxZ = minZ + side - 1;

        int minY = Math.max(world.getMinHeight(), manager.getMinBuildY());
        int maxY = Math.min(world.getMaxHeight() - 1, manager.getBuildMaxY(owner) + LEAF_CLEAR_EXTRA_HEIGHT);

        int trackedRemoved = manager.getWorkers().clearTrackedLumberjackLeaves(owner);

        new BukkitRunnable() {
            private int x = minX;
            private int y = minY;
            private int z = minZ;
            private int removed = trackedRemoved;

            @Override
            public void run() {
                int checked = 0;

                while (checked < LEAF_CLEAR_BLOCKS_PER_TICK && x <= maxX) {
                    Block block = world.getBlockAt(x, y, z);
                    if (isRemovableNaturalLeaf(block)) {
                        block.setType(Material.AIR, false);
                        removed++;
                    }

                    advance();
                    checked++;
                }

                if (x > maxX) {
                    finish();
                }
            }

            private void advance() {
                y++;
                if (y <= maxY)
                    return;

                y = minY;
                z++;
                if (z <= maxZ)
                    return;

                z = minZ;
                x++;
            }

            private void finish() {
                cancel();
                leafClearRunning.remove(owner);

                Player online = Bukkit.getPlayer(owner);
                if (removed <= 0) {
                    PlayerInfoManager pim = pim();
                    if (pim != null) {
                        pim.addMoney(owner, LEAF_CLEAR_PRICE);
                    }
                    if (online != null && online.isOnline()) {
                        online.sendMessage("§e[팜 상점] 제거할 자연 나뭇잎이 없어 골드를 환불했습니다.");
                    }
                    return;
                }

                if (online != null && online.isOnline()) {
                    online.sendMessage("§a[팜 상점] 나뭇잎 " + fmt(removed) + "개를 제거했습니다.");
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);

        if (player != null && player.isOnline()) {
            Dialog shop = buildShopDialog(player, "나뭇잎 제거 작업이 시작되었습니다.");
            if (shop != null)
                player.showDialog(shop);
        }
    }

    private void appendWorkerShopRow(List<ActionButton> buttons, Player p, UUID owner,
            IslandWorkerManager.WorkerType type) {
        IslandWorkerManager workers = manager.getWorkers();

        boolean purchased = workers.isPurchased(owner, type);
        boolean summoned = workers.isSummoned(owner, type);

        buttons.add(
                ActionButton
                        .builder(Component.text(purchased ? type.displayName + " 관리" : type.displayName,
                                NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                        .tooltip(workerShopTooltip(type, purchased))
                        .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                            if (!(aud instanceof Player pl))
                                return;
                            aud.closeDialog();

                            Bukkit.getScheduler().runTask(plugin, () -> {
                                if (workers.isPurchased(pl.getUniqueId(), type)) {
                                    workers.openManageDialog(pl, type, null);
                                } else {
                                    workers.openManageDialog(pl, type, null);
                                }
                            });
                        })))
                        .width(150)
                        .build());

        // 게임돈 구매 칸 제거용. 3열 유지를 위한 빈 칸.
        if (!purchased) {
            buttons.add(ActionButton.builder(Component.empty()
                    .append(workerPointSprite(type))
                    .append(Component.text(" " + fmt(workers.workerPointPrice()), NamedTextColor.WHITE)
                            .decorate(TextDecoration.BOLD)))
                    .tooltip(Component.empty()
                            .append(Component.text(type.displayName + " 포인트 구매\n", NamedTextColor.GOLD)
                                    .decorate(TextDecoration.BOLD))
                            .append(Component.text("필요 포인트: ", NamedTextColor.GRAY))
                            .append(workerPointSprite(type))
                            .append(Component.text(" " + fmt(workers.workerPointPrice()), NamedTextColor.WHITE)))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (!(aud instanceof Player pl))
                            return;
                        aud.closeDialog();
                        Bukkit.getScheduler().runTask(plugin, () -> workers.openManageDialog(pl, type, null));
                    })))
                    .width(120)
                    .build());
        } else {
            buttons.add(ActionButton.builder(Component.text(" "))
                    .action(null)
                    .width(1)
                    .build());
        }

        if (!purchased) {
            buttons.add(ActionButton
                    .builder(Component.text("💵 " + fmt(workers.workerCashPrice()), NamedTextColor.GREEN)
                            .decorate(TextDecoration.BOLD))
                    .tooltip(workerShopTooltip(type, false))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (!(aud instanceof Player pl))
                            return;
                        aud.closeDialog();
                        Bukkit.getScheduler().runTask(plugin, () -> workers.openManageDialog(pl, type, null));
                    })))
                    .width(120)
                    .build());
        } else {
            buttons.add(
                    ActionButton
                            .builder(Component
                                    .text(summoned ? "소환해제" : "소환하기",
                                            summoned ? NamedTextColor.RED : NamedTextColor.GREEN)
                                    .decorate(TextDecoration.BOLD))
                            .tooltip(Component.text(summoned
                                    ? "소환을 해제합니다. 기억해둔 작업 대상은 초기화됩니다."
                                    : "내 팜에 " + type.displayName + "을 소환합니다.", NamedTextColor.GRAY))
                            .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                                if (!(aud instanceof Player pl))
                                    return;
                                aud.closeDialog();
                                Bukkit.getScheduler().runTask(plugin, () -> workers.toggleSummon(pl, type));
                            })))
                            .width(120)
                            .build());
        }
    }

    private Component workerShopTooltip(IslandWorkerManager.WorkerType type, boolean purchased) {
        List<Component> lines = new ArrayList<>();

        if (purchased) {
            lines.add(Component.text(type.displayName + " 관리", NamedTextColor.GOLD).decorate(TextDecoration.BOLD));
            lines.add(Component.text("창고, 능력치, 소환 상태를 관리합니다.", NamedTextColor.GRAY));
            return Component.join(JoinConfiguration.newlines(), lines);
        }

        lines.add(Component.text(type.displayName + " 구매", NamedTextColor.GOLD).decorate(TextDecoration.BOLD));
        IslandWorkerManager workers = manager.getWorkers();

        lines.add(Component.text("가격: " + fmt(workers.workerCashPrice()) + " 캐시 또는 ", NamedTextColor.GREEN)
                .append(workerPointSprite(type))
                .append(Component.text(" " + fmt(workers.workerPointPrice()), NamedTextColor.WHITE)));
        lines.add(Component.empty());

        if (type == IslandWorkerManager.WorkerType.LUMBERJACK) {
            lines.add(Component.text("소환 후 심어진 참나무 묘목과", NamedTextColor.GRAY));
            lines.add(Component.text("그 묘목에서 자란 나무만 벌목합니다.", NamedTextColor.GRAY));
            lines.add(Component.text("소환해제 시 기억한 작업 대상은 초기화되어 재소환 해도 벌목하지 않습니다.", NamedTextColor.RED));
        } else {
            lines.add(Component.text("소환 후 심어진 밀, 당근, 감자, 비트를 기억하고", NamedTextColor.GRAY));
            lines.add(Component.text("다 자라면 수확 후 같은 위치에 다시 심습니다.", NamedTextColor.GRAY));
            lines.add(Component.text("소환해제 시 기억한 작업 대상은 초기화되어 재소환 해도 수확하지 않습니다.", NamedTextColor.RED));
        }

        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private Dialog buildConfirmDialog(Player p,
            Target target,
            Pay pay,
            int curSide, int nextSide,
            int curMaxY, int nextMaxY,
            long price, long afterBalance) {

        String what = (target == Target.BORDER) ? "팜 넓이 확장" : "팜 높이 확장";
        String change = (target == Target.BORDER)
                ? (curSide + "x" + curSide + " -> " + nextSide + "x" + nextSide)
                : (curMaxY + " -> " + nextMaxY);

        String payName = (pay == Pay.MONEY) ? "골드" : "캐시";
        String payIcon = (pay == Pay.MONEY) ? "💰" : "💵";

        NamedTextColor payColor = (pay == Pay.MONEY) ? NamedTextColor.YELLOW : NamedTextColor.GREEN;

        List<DialogBody> body;
        if (pay == Pay.CASH) {
            long have = afterBalance + price;
            String detail = target == Target.BORDER
                    ? "§f섬크기 " + curSide + "x" + curSide + " -> " + nextSide + "x" + nextSide
                    : "§f섬높이 " + curMaxY + " -> " + nextMaxY;
            body = List.of(DialogBody.plainMessage(CashPurchaseFormat.legacy("§7상품설명:\n" + what + "\n\n"
                    + detail
                    + CashPurchaseFormat.cashInfo(have, price, "구매", "되고 섬이 확장됩니다.")), 520));
        } else {
            body = List.of(
                    DialogBody.plainMessage(Component.text(what + " [" + change + "]를", NamedTextColor.WHITE), 500),
                    DialogBody.plainMessage(
                            Component.text(payName + " ", NamedTextColor.WHITE)
                                    .append(Component.text(fmt(price) + payIcon, payColor)
                                            .decorate(TextDecoration.BOLD))
                                    .append(Component.text("으로 구매 하시겠습니까?", NamedTextColor.WHITE)),
                            500),
                    DialogBody.plainMessage(
                            Component.text("구매 후 잔액  ", NamedTextColor.WHITE)
                                    .append(Component.text(fmt(afterBalance) + payIcon, payColor)
                                            .decorate(TextDecoration.BOLD)),
                            500));
        }

        DialogBase base = DialogBase.builder(Component.text("구매확인", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        ActionButton buy = ActionButton.builder(pay == Pay.CASH
                ? CashPurchaseFormat.legacy(afterBalance < 0
                        ? CashPurchaseFormat.notEnoughLabel(price)
                        : CashPurchaseFormat.buyLabel(price))
                : Component.text("구매", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        doPurchase(pl, target, pay);
                        Dialog shop = buildShopDialog(pl, " ");
                        if (shop != null)
                            pl.showDialog(shop);
                    });
                })))
                .width(120)
                .build();

        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        Dialog shop = buildShopDialog(pl, " ");
                        if (shop != null)
                            pl.showDialog(shop);
                    });
                })))
                .width(120)
                .build();

        return Dialog.create(b -> b.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(buy, cancel), cancel, 2)));
    }

    private void doPurchase(Player p, Target target, Pay pay) {
        World w = p.getWorld();
        if (!manager.isIslandWorld(w)) {
            p.sendMessage("§c본인 팜에서 상점을 이용하세요");
            return;
        }

        UUID at = manager.getIslandOwnerAt(p.getLocation());
        if (at == null || !at.equals(p.getUniqueId())) {
            p.sendMessage("§c본인 팜에서 상점을 이용하세요");
            return;
        }

        PlayerInfoManager pim = pim();
        if (pim == null)
            return;

        PlayerInfo info = pim.getOrLoad(p.getUniqueId());
        if (info == null)
            return;

        int borderStage = manager.getBorderStage(at);
        int heightStage = manager.getBuildHeightStage(at);

        // 최대 단계 방지
        if (target == Target.BORDER && borderStage >= manager.getMaxBorderStage()) {
            Dialog shop = buildShopDialog(p, "이미 최대 단계입니다.");
            if (shop != null)
                p.showDialog(shop);
            return;
        }
        if (target == Target.HEIGHT && heightStage >= manager.getMaxBuildHeightStage()) {
            Dialog shop = buildShopDialog(p, "이미 최대 높이입니다.");
            if (shop != null)
                p.showDialog(shop);
            return;
        }

        long price;
        if (target == Target.BORDER) {
            price = expansionPrice(borderStage, pay);
        } else {
            price = expansionPrice(heightStage, pay);
        }

        long have = (pay == Pay.MONEY) ? info.getMoney() : info.getCash();
        if (have < price) {
            Dialog shop = buildShopDialog(p, (pay == Pay.MONEY) ? "골드가 부족합니다." : "캐시가 부족합니다.");
            if (shop != null)
                p.showDialog(shop);
            return;
        }

        if (pay == Pay.MONEY) {
            if (!pim.takeMoney(p, price)) {
                Dialog shop = buildShopDialog(p, "골드 차감에 실패했습니다.");
                if (shop != null)
                    p.showDialog(shop);
                return;
            }
        } else {
            String itemName = target == Target.BORDER ? "팜 넓이 확장" : "팜 높이 확장";
            if (!pim.takeCash(p, price, itemName)) {
                Dialog shop = buildShopDialog(p, "캐시 차감에 실패했습니다.");
                if (shop != null)
                    p.showDialog(shop);
                return;
            }
        }

        pim.getYml().save(info);

        if (target == Target.BORDER) {
            manager.setBorderStage(at, borderStage + 1);
            manager.applyIslandWorldBorder(p, at);
        } else {
            manager.setBuildHeightStage(at, heightStage + 1);
        }
    }

    private boolean isAtOwnIsland(Player p) {
        if (p == null || !manager.isIslandWorld(p.getWorld()))
            return false;

        UUID at = manager.getIslandOwnerAt(p.getLocation());
        return at != null && at.equals(p.getUniqueId());
    }

    private boolean isRemovableNaturalLeaf(Block block) {
        if (block == null || !(block.getBlockData() instanceof Leaves leaves))
            return false;
        return !leaves.isPersistent();
    }

    private static String fmt(long v) {
        return String.format("%,d", v);
    }

    private Component workerPointSprite(IslandWorkerManager.WorkerType type) {
        return type == IslandWorkerManager.WorkerType.FARMER
                ? blockSprite("block/hay_block_side")
                : blockSprite("block/oak_sapling");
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

    private static long expansionPrice(int stage, Pay pay) {
        int safeStage = Math.max(1, stage);

        long base = pay == Pay.MONEY ? 10_000L : 100L;
        long addAfter10 = pay == Pay.MONEY ? 30_000L : 300L;
        long addAfter20 = pay == Pay.MONEY ? 50_000L : 500L;
        long addAfter30 = pay == Pay.MONEY ? 100_000L : 1_000L;
        long addAfter40 = pay == Pay.MONEY ? 1_000_000L : 10_000L;

        if (safeStage <= 10) {
            return safeStage * base;
        }

        if (safeStage < 20) {
            return (10L * base) + ((long) safeStage - 10L) * addAfter10;
        }

        if (safeStage < 30) {
            long stage19Price = (10L * base) + 9L * addAfter10;
            return stage19Price + ((long) safeStage - 19L) * addAfter20;
        }

        if (safeStage < 40) {
            long stage29Price = (10L * base) + 9L * addAfter10 + 10L * addAfter20;
            return stage29Price + ((long) safeStage - 29L) * addAfter30;
        }

        long stage39Price = (10L * base) + 9L * addAfter10 + 10L * addAfter20 + 10L * addAfter30;
        return stage39Price + ((long) safeStage - 39L) * addAfter40;
    }

    public static long expansionCashPrice(int stage) {
        return expansionPrice(stage, Pay.CASH);
    }

    private static Component tooltip(String... lines) {
        Component out = Component.empty();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0)
                out = out.append(Component.newline());
            out = out.append(Component.text(lines[i], NamedTextColor.GRAY));
        }
        return out;
    }

    private PlayerInfoManager pim() {
        if (cachedPim != null)
            return cachedPim;
        if (plugin == null)
            return null;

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
}
