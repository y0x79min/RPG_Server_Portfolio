package org.y0x79min.rPG_Server.trade;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.ItemTransferGuard;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;
import org.bukkit.inventory.meta.BundleMeta;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.text.DecimalFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public final class TradeManager implements Listener {

    private static final String MAIN_WORLD = "world";
    private static final String ISLAND_WORLD = "island";
    private static final String TITLE = "교환창";
    private static final long REQUEST_TIMEOUT_TICKS = 20L * 30L;
    private static final long MAX_OFFER_MONEY = 100_000_000L;
    private static final long MAX_OFFER_CASH = 100_000_000L;
    private static final int MAX_LOST_ITEMS = 54;
    private static final String INPUT_AMOUNT = "trade_amount";
    private static final DecimalFormat MONEY_FORMAT = new DecimalFormat("#,###");

    private static final int SELF_HEAD = 1;
    private static final int SELF_MONEY = 2;
    private static final int SELF_CASH = 3;
    private static final int OTHER_HEAD = 5;
    private static final int OTHER_MONEY = 6;
    private static final int OTHER_CASH = 7;

    private static final int SELF_READY = 47;
    private static final int OTHER_READY = 51;


    private static final int[] SELF_ITEM_SLOTS = {19, 20, 21, 28, 29, 30, 37, 38, 39};
    private static final int[] OTHER_ITEM_SLOTS = {23, 24, 25, 32, 33, 34, 41, 42, 43};
    private static final Set<Integer> SELF_ITEM_SET = toSet(SELF_ITEM_SLOTS);
    private static final Set<Integer> OTHER_ITEM_SET = toSet(OTHER_ITEM_SLOTS);

    private final RPG_Server plugin;
    private final Map<UUID, TradeSession> sessionsByPlayer = new ConcurrentHashMap<>();
    private final Map<UUID, TradeSession> sessionsById = new ConcurrentHashMap<>();
    private final Set<UUID> suppressCloseCancel = ConcurrentHashMap.newKeySet();

    private final File lostFile;
    private YamlConfiguration lostConfig;

    private static final double REQUEST_TEXT_DISTANCE = 3.20;
    private static final double REQUEST_TEXT_Y_OFFSET = -0.35;

    private static final double REQUEST_BUTTON_X_OFFSET = 0.65;
    private static final double REQUEST_BUTTON_Y_OFFSET = -0.15;

    private static final float REQUEST_BUTTON_WIDTH = 1.15f;
    private static final float REQUEST_BUTTON_HEIGHT = 0.75f;

    public TradeManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.lostFile = new File(plugin.getDataFolder(), "lost_items.yml");
        reloadLostConfig();
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public boolean isTrading(Player player) {
        return player != null && sessionsByPlayer.containsKey(player.getUniqueId());
    }

    public void requestTrade(Player requester, Player receiver) {
        if (requester == null || receiver == null) return;
        if (!requester.isOnline() || !receiver.isOnline()) return;
        if (requester.getUniqueId().equals(receiver.getUniqueId())) {
            requester.sendMessage("§c자신에게는 교환를 요청할 수 없습니다.");
            return;
        }
        if (isTradeBlocked(receiver.getUniqueId(), requester.getUniqueId())) {
            requester.sendMessage("§c교환 차단 상태입니다.");
            return;
        }
        if (!isInTradeAllowedWorld(requester) || !isInTradeAllowedWorld(receiver)) {
            requester.sendMessage("§c교환은 양쪽 모두 마을 또는 마인팜 안에 있어야 이용할 수 있습니다.");
            return;
        }
        if (isTrading(requester) || isTrading(receiver)) {
            requester.sendMessage("§c이미 교환 중이거나 교환 신청 대기 중입니다.");
            return;
        }

        TradeSession session = new TradeSession(requester.getUniqueId(), receiver.getUniqueId());
        sessionsById.put(session.id, session);
        sessionsByPlayer.put(requester.getUniqueId(), session);
        sessionsByPlayer.put(receiver.getUniqueId(), session);

        requester.sendMessage("§a" + displayName(receiver) + "§f님에게 교환을 신청했습니다.");
        receiver.sendMessage("§e" + displayName(requester) + "§f님에게서 교환 신청이 왔습니다.");
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(
                    requester,
                    org.y0x79min.rPG_Server.QuestManager.QuestAction.TRADE_REQUEST
            );
        }

        openTradeInventory(requester, session);
        spawnRequestText(session);

        session.timeoutTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            TradeSession live = sessionsById.get(session.id);
            if (live == null || live.stage != TradeStage.REQUEST_WAITING) return;

            Player a = live.requester();
            Player b = live.receiver();

            if (a != null) a.sendMessage("§c교환 요청이 자동 거절되었습니다.");
            if (b != null) b.sendMessage("§c교환 요청 시간이 만료되었습니다.");

            cancelSession(live, false, "§c교환이 취소되었습니다.");
        }, REQUEST_TIMEOUT_TICKS);
    }

    private void acceptRequest(TradeSession session, Player receiver) {
        if (session == null || receiver == null) return;
        if (session.stage != TradeStage.REQUEST_WAITING) return;
        if (!receiver.getUniqueId().equals(session.receiverUuid)) return;

        Player requester = session.requester();
        if (requester == null || !requester.isOnline()) {
            receiver.sendMessage("§c상대 플레이어가 접속 중이 아닙니다.");
            cancelSession(session, false, "§c교환이 취소되었습니다.");
            return;
        }
        if (!isInTradeAllowedWorld(requester) || !isInTradeAllowedWorld(receiver)) {
            receiver.sendMessage("§c양쪽 플레이어가 모두 마을 또는 마인팜 안에 있어야 교환을 진행할 수 있습니다.");
            requester.sendMessage("§c양쪽 플레이어가 모두 마을 또는 마인팜 안에 있어야 교환을 진행할 수 있습니다.");
            cancelSession(session, false, "§c교환이 취소되었습니다.");
            return;
        }

        session.stage = TradeStage.TRADING;
        cleanupRequestEntities(session);
        cancelTask(session.timeoutTask);
        session.timeoutTask = null;

        requester.sendMessage("§a상대가 교환 신청을 수락했습니다.");
        receiver.sendMessage("§a교환 신청을 수락했습니다.");

        openTradeInventory(requester, session);
        openTradeInventory(receiver, session);
    }

    private void denyRequest(TradeSession session, Player receiver) {
        if (session == null || receiver == null) return;
        if (session.stage != TradeStage.REQUEST_WAITING) return;
        Player requester = session.requester();
        if (requester != null) requester.sendMessage("§c상대가 교환 신청을 거절했습니다.");
        receiver.sendMessage("§c교환 신청을 거절했습니다.");
        cancelSession(session, false, "§c교환이 취소되었습니다.");
    }

    private boolean isTradeBlocked(UUID blocker, UUID blocked) {
        if (blocker == null || blocked == null) return false;
        if (plugin.getPlayerStateManager() == null) return false;

        org.y0x79min.rPG_Server.PlayerState state = plugin.getPlayerStateManager().getState(blocker);
        return state != null && state.isTradeBlocked(blocked);
    }

    private void openTradeInventory(Player viewer, TradeSession session) {
        if (viewer == null || session == null) return;

        TradeHolder holder = new TradeHolder(session.id);
        Inventory inv = Bukkit.createInventory(holder, 54, TITLE);

        fillBase(inv, viewer, session);
        session.openInventories.put(viewer.getUniqueId(), inv);

        suppressCloseCancel.add(viewer.getUniqueId());
        viewer.openInventory(inv);
        Bukkit.getScheduler().runTask(plugin, () -> suppressCloseCancel.remove(viewer.getUniqueId()));
    }

    private void refreshInventories(TradeSession session) {
        if (session == null) return;

        for (UUID uuid : List.of(session.requesterUuid, session.receiverUuid)) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null || !p.isOnline()) continue;

            Inventory current = p.getOpenInventory().getTopInventory();
            if (!(current.getHolder() instanceof TradeHolder holder) || !holder.sessionId.equals(session.id)) {
                continue;
            }

            fillBase(current, p, session);
        }
    }

    private void fillBase(Inventory inv, Player viewer, TradeSession session) {
        inv.clear();

        UUID viewerUuid = viewer.getUniqueId();
        UUID otherUuid = session.other(viewerUuid);

        TradeSide self = session.side(viewerUuid);
        TradeSide other = session.side(otherUuid);

        boolean waiting = session.stage == TradeStage.REQUEST_WAITING;

        // 수락 전: 검은 배경
        // 수락 후: 흰 배경
        Material basePaneMaterial = waiting
                ? Material.BLACK_STAINED_GLASS_PANE
                : Material.WHITE_STAINED_GLASS_PANE;

        ItemStack basePane = pane(basePaneMaterial,
                waiting ? "§8교환 수락 대기중" : "§f",
                waiting ? List.of("§7교환 수락 대기중") : null);

        for (int i = 0; i < 54; i++) {
            inv.setItem(i, basePane);
        }

        inv.setItem(SELF_HEAD, head(viewerUuid, "§f" + displayName(viewerUuid), null));

        inv.setItem(OTHER_HEAD, waiting
                ? item(Material.SKELETON_SKULL, "§f" + displayName(otherUuid), List.of("§e수락 대기 중"))
                : head(otherUuid, "§f" + displayName(otherUuid), null));

        // 돈 = 노란 꾸러미
        inv.setItem(SELF_MONEY, bag(
                Material.YELLOW_BUNDLE,
                "§f내가 올린 돈§e💰",
                "§f" + MONEY_FORMAT.format(self.money) + "§e💰",
                self.money,
                MAX_OFFER_MONEY
        ));

        // 캐시 = 초록 꾸러미
        inv.setItem(SELF_CASH, bag(
                Material.GREEN_BUNDLE,
                "§f내가 올린 캐시§a💵",
                "§f" + MONEY_FORMAT.format(self.cash) + "§a💵",
                self.cash,
                MAX_OFFER_CASH
        ));

        inv.setItem(OTHER_MONEY, bag(
                Material.YELLOW_BUNDLE,
                "§f상대가 올린 돈§e💰",
                "§f" + MONEY_FORMAT.format(other.money) + "§e💰",
                other.money,
                MAX_OFFER_MONEY
        ));

        inv.setItem(OTHER_CASH, bag(
                Material.GREEN_BUNDLE,
                "§f상대가 올린 캐시§a💵",
                "§f" + MONEY_FORMAT.format(other.cash)+"§a💵",
                other.cash,
                MAX_OFFER_CASH
        ));

        // 수락 후 기본 테두리는 흰색
        // 준비완료 쪽만 하늘색
        Material selfFrame = self.ready
                ? Material.LIGHT_BLUE_STAINED_GLASS_PANE
                : Material.WHITE_STAINED_GLASS_PANE;

        Material otherFrame = other.ready
                ? Material.LIGHT_BLUE_STAINED_GLASS_PANE
                : Material.WHITE_STAINED_GLASS_PANE;

        if (waiting) {
            selfFrame = Material.BLACK_STAINED_GLASS_PANE;
            otherFrame = Material.BLACK_STAINED_GLASS_PANE;
        }

        paintSideFrame(inv, true, selfFrame);
        paintSideFrame(inv, false, otherFrame);

        if (waiting) {
            ItemStack waitPane = pane(
                    Material.WHITE_STAINED_GLASS_PANE,
                    "§e교환 수락 대기중",
                    List.of("§7교환 수락 대기중")
            );

            for (int slot : SELF_ITEM_SLOTS) {
                inv.setItem(slot, waitPane);
            }

            for (int slot : OTHER_ITEM_SLOTS) {
                inv.setItem(slot, waitPane);
            }
        } else {
            // 수락 후에는 3x3 빈칸을 완전히 비워둠
            setOfferSlots(inv, SELF_ITEM_SLOTS, self.items);
            setOfferSlots(inv, OTHER_ITEM_SLOTS, other.items);
        }

        inv.setItem(SELF_READY, readyButton(self.ready));
        inv.setItem(OTHER_READY, otherReadyButton(other.ready));
    }

    private void paintSideFrame(Inventory inv, boolean left, Material material) {
        int[] frame = left
                ? new int[]{9,10,11,12,18,22,27,31,36,40,45,46,48,49}
                : new int[]{14,15,16,17,23 - 1,26,32 - 1,35,41 - 1,44,50,52,53};
        ItemStack pane = pane(material, "§8", null);
        for (int slot : frame) {
            if (slot >= 0 && slot < inv.getSize()) inv.setItem(slot, pane);
        }
    }

    private void setOfferSlots(Inventory inv, int[] slots, List<ItemStack> items) {
        for (int i = 0; i < slots.length; i++) {
            ItemStack item = i < items.size() ? items.get(i) : null;
            inv.setItem(slots[i], isEmpty(item) ? null : item.clone());
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onTradeInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p)) return;

        Inventory top = e.getView().getTopInventory();
        if (!(top.getHolder() instanceof TradeHolder holder)) return;

        TradeSession session = sessionsById.get(holder.sessionId);
        if (session == null) {
            e.setCancelled(true);
            p.closeInventory();
            return;
        }

        e.setCancelled(true);

        if (session.stage == TradeStage.REQUEST_WAITING) {
            p.sendMessage("§e교환 수락 대기중입니다.");
            return;
        }

        UUID uuid = p.getUniqueId();
        TradeSide self = session.side(uuid);

        int raw = e.getRawSlot();

        if (raw == SELF_READY) {
            handleReadyClick(p, session);
            return;
        }

        if (raw == SELF_MONEY) {
            openAmountDialog(p, session, AmountType.MONEY, null);
            return;
        }

        if (raw == SELF_CASH) {
            openAmountDialog(p, session, AmountType.CASH, null);
            return;
        }

        if (raw >= 0 && raw < top.getSize()) {
            if (SELF_ITEM_SET.contains(raw) || OTHER_ITEM_SET.contains(raw)) {
                p.sendMessage("§c등록된 아이템은 교환 중 직접 회수할 수 없습니다.");
            }
            return;
        }

        if (self.ready) {
            p.sendMessage("§c교환 준비 완료 상태에서는 추가할 수 없습니다.");
            return;
        }

        if (e.getClickedInventory() == null || !e.getClickedInventory().equals(p.getInventory())) return;

        ClickType click = e.getClick();
        if (click != ClickType.LEFT && click != ClickType.RIGHT) return;

        ItemStack clicked = e.getCurrentItem();
        if (isEmpty(clicked)) return;

        if (ItemTransferGuard.isRestrictedTransferItem(plugin, clicked)) {
            p.sendMessage("§c귀속상태 아이템은 교환할수없습니다.");
            playBlockFeedback(p);
            return;
        }

        int amount = click == ClickType.RIGHT ? 1 : clicked.getAmount();

        if (!canAcceptMore(self.items, clicked, amount)) {
            p.sendMessage("§c교환 칸이 가득찼습니다.");
            playBlockFeedback(p);
            return;
        }

        ItemStack moving = clicked.clone();
        moving.setAmount(amount);

        addToOffer(self.items, moving);

        clicked.setAmount(clicked.getAmount() - amount);
        if (clicked.getAmount() <= 0) {
            e.getClickedInventory().setItem(e.getSlot(), null);
        } else {
            e.getClickedInventory().setItem(e.getSlot(), clicked);
        }

        self.ready = false;
        session.side(session.other(uuid)).ready = false;

        refreshInventories(session);
    }

    private void handleReadyClick(Player p, TradeSession session) {
        TradeSide self = session.side(p.getUniqueId());
        TradeSide other = session.side(session.other(p.getUniqueId()));

        if (!self.ready) {
            self.ready = true;
            p.sendMessage("§b교환 준비완료 상태가 되었습니다.");
            Player op = Bukkit.getPlayer(session.other(p.getUniqueId()));
            if (op != null) op.sendMessage("§b상대가 교환 준비완료 상태가 되었습니다.");
            refreshInventories(session);
        }

        if (self.ready && other.ready) {
            completeTrade(session);
        }
    }

    private void openAmountDialog(Player p, TradeSession session, AmountType type, String error) {
        TradeSide self = session.side(p.getUniqueId());

        if (self.ready) {
            p.sendMessage("§c교환 준비 완료 상태에서는 추가할 수 없습니다.");
            return;
        }

        long already = type == AmountType.MONEY ? self.money : self.cash;
        long balance = type == AmountType.MONEY ? getMoney(p) : getCash(p.getUniqueId());
        long limit = type == AmountType.MONEY ? MAX_OFFER_MONEY : MAX_OFFER_CASH;
        long canAdd = Math.max(0L, Math.min(limit - already, balance - already));

        List<DialogBody> bodies = new ArrayList<>();
        bodies.add(DialogBody.plainMessage(Component.text("올릴수 있는 " + type.ko + ": " + MONEY_FORMAT.format(canAdd), NamedTextColor.WHITE), 500));
        bodies.add(DialogBody.plainMessage(Component.text("이미 올린 " + type.ko + ": " + MONEY_FORMAT.format(already), NamedTextColor.WHITE), 500));
        if (error != null && !error.isBlank()) {
            bodies.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED), 500));
        }

        DialogBase base = DialogBase.builder(Component.text(type.ko + " 올리기", type.color).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(bodies)
                .inputs(List.of(DialogInput.text(
                        INPUT_AMOUNT,
                        220,
                        Component.text("추가할 " + type.ko + "을 입력하세요.", NamedTextColor.WHITE),
                        true,
                        "",
                        12,
                        null
                )))
                .build();

        ActionButton add = ActionButton.builder(Component.text(type.ko + " 올리기", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .width(140)
                .action(DialogAction.customClick((response, audience) -> {
                    if (!(audience instanceof Player pl)) return;

                    TradeSession live = sessionsById.get(session.id);
                    if (live == null || live.stage != TradeStage.TRADING) {
                        pl.closeDialog();
                        return;
                    }

                    String raw = readInputString(response, INPUT_AMOUNT);
                    long amount;

                    if (raw == null || !raw.matches("\\d+")) {
                        pl.showDialog(buildAmountDialog(pl, live, type, "숫자만 입력하세요."));
                        return;
                    }

                    try {
                        amount = Long.parseLong(raw);
                    } catch (NumberFormatException ex) {
                        pl.showDialog(buildAmountDialog(pl, live, type, "숫자가 너무 큽니다."));
                        return;
                    }

                    TradeSide liveSelf = live.side(pl.getUniqueId());
                    long liveAlready = type == AmountType.MONEY ? liveSelf.money : liveSelf.cash;
                    long liveBalance = type == AmountType.MONEY ? getMoney(pl) : getCash(pl.getUniqueId());
                    long liveLimit = type == AmountType.MONEY ? MAX_OFFER_MONEY : MAX_OFFER_CASH;
                    long liveCanAdd = Math.max(0L, Math.min(liveLimit - liveAlready, liveBalance - liveAlready));

                    if (amount <= 0) {
                        pl.showDialog(buildAmountDialog(pl, live, type, "1 이상 입력하세요."));
                        return;
                    }
                    if (amount > liveCanAdd) {
                        pl.showDialog(buildAmountDialog(pl, live, type, "올릴수 있는 " + type.ko + "을 넘었습니다."));
                        return;
                    }

                    if (type == AmountType.MONEY) liveSelf.money += amount;
                    else liveSelf.cash += amount;

                    liveSelf.ready = false;
                    live.side(live.other(pl.getUniqueId())).ready = false;

                    pl.sendMessage("§a내가 " + type.ko + "을 추가했습니다.");
                    pl.sendMessage("§f현재 내가 올린 " + type.ko + ": §a" + MONEY_FORMAT.format(type == AmountType.MONEY ? liveSelf.money : liveSelf.cash));

                    Player otherPlayer = Bukkit.getPlayer(live.other(pl.getUniqueId()));
                    if (otherPlayer != null) {
                        otherPlayer.sendMessage("§e상대가 " + type.ko + "을 추가했습니다.");
                        otherPlayer.sendMessage("§f현재 상대가 올린 " + type.ko + ": §e" + MONEY_FORMAT.format(type == AmountType.MONEY ? liveSelf.money : liveSelf.cash));
                    }

                    audience.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (pl.isOnline() && sessionsById.containsKey(live.id)) {
                            openTradeInventory(pl, live);
                            refreshInventories(live);
                        }
                    });
                }, ClickCallback.Options.builder().build()))
                .build();

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl)) return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        TradeSession live = sessionsById.get(session.id);
                        if (live != null && pl.isOnline()) openTradeInventory(pl, live);
                    });
                })))
                .build();

        suppressCloseCancel.add(p.getUniqueId());
        p.closeInventory();
        Bukkit.getScheduler().runTaskLater(plugin, () -> suppressCloseCancel.remove(p.getUniqueId()), 2L);

        p.showDialog(Dialog.create(b -> b.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(add), close, 1))
        ));
    }

    private Dialog buildAmountDialog(Player p, TradeSession session, AmountType type, String error) {
        TradeSide self = session.side(p.getUniqueId());
        long already = type == AmountType.MONEY ? self.money : self.cash;
        long balance = type == AmountType.MONEY ? getMoney(p) : getCash(p.getUniqueId());
        long limit = type == AmountType.MONEY ? MAX_OFFER_MONEY : MAX_OFFER_CASH;
        long canAdd = Math.max(0L, Math.min(limit - already, balance - already));

        List<DialogBody> bodies = new ArrayList<>();
        bodies.add(DialogBody.plainMessage(Component.text("올릴수 있는 " + type.ko + ": " + MONEY_FORMAT.format(canAdd), NamedTextColor.WHITE), 500));
        bodies.add(DialogBody.plainMessage(Component.text("이미 올린 " + type.ko + ": " + MONEY_FORMAT.format(already), NamedTextColor.WHITE), 500));
        if (error != null && !error.isBlank()) {
            bodies.add(DialogBody.plainMessage(Component.text(error, NamedTextColor.RED), 500));
        }

        DialogBase base = DialogBase.builder(Component.text(type.ko + " 올리기", type.color).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(bodies)
                .inputs(List.of(DialogInput.text(INPUT_AMOUNT, 220, Component.text("추가할 " + type.ko + "을 입력하세요.", NamedTextColor.WHITE), true, "", 12, null)))
                .build();

        ActionButton add = ActionButton.builder(Component.text(type.ko + " 올리기", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .width(140)
                .action(DialogAction.customClick((response, audience) -> {
                    if (!(audience instanceof Player pl)) return;
                    String raw = readInputString(response, INPUT_AMOUNT);
                    TradeSession live = sessionsById.get(session.id);
                    if (live == null) return;

                    long amount;
                    if (raw == null || !raw.matches("\\d+")) {
                        pl.showDialog(buildAmountDialog(pl, live, type, "숫자만 입력하세요."));
                        return;
                    }
                    try {
                        amount = Long.parseLong(raw);
                    } catch (NumberFormatException ex) {
                        pl.showDialog(buildAmountDialog(pl, live, type, "숫자가 너무 큽니다."));
                        return;
                    }

                    TradeSide liveSelf = live.side(pl.getUniqueId());
                    long liveAlready = type == AmountType.MONEY ? liveSelf.money : liveSelf.cash;
                    long liveBalance = type == AmountType.MONEY ? getMoney(pl) : getCash(pl.getUniqueId());
                    long liveLimit = type == AmountType.MONEY ? MAX_OFFER_MONEY : MAX_OFFER_CASH;
                    long liveCanAdd = Math.max(0L, Math.min(liveLimit - liveAlready, liveBalance - liveAlready));

                    if (amount <= 0) {
                        pl.showDialog(buildAmountDialog(pl, live, type, "1 이상 입력하세요."));
                        return;
                    }
                    if (amount > liveCanAdd) {
                        pl.showDialog(buildAmountDialog(pl, live, type, "올릴수 있는 " + type.ko + "을 넘었습니다."));
                        return;
                    }

                    if (type == AmountType.MONEY) liveSelf.money += amount;
                    else liveSelf.cash += amount;

                    liveSelf.ready = false;
                    live.side(live.other(pl.getUniqueId())).ready = false;

                    pl.sendMessage("§a내가 " + type.ko + "을 추가했습니다.");
                    pl.sendMessage("§f현재 내가 올린 " + type.ko + ": §a" + MONEY_FORMAT.format(type == AmountType.MONEY ? liveSelf.money : liveSelf.cash));

                    Player otherPlayer = Bukkit.getPlayer(live.other(pl.getUniqueId()));
                    if (otherPlayer != null) {
                        otherPlayer.sendMessage("§e상대가 " + type.ko + "을 추가했습니다.");
                        otherPlayer.sendMessage("§f현재 상대가 올린 " + type.ko + ": §e" + MONEY_FORMAT.format(type == AmountType.MONEY ? liveSelf.money : liveSelf.cash));
                    }

                    audience.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (pl.isOnline() && sessionsById.containsKey(live.id)) {
                            openTradeInventory(pl, live);
                            refreshInventories(live);
                        }
                    });
                }, ClickCallback.Options.builder().build()))
                .build();

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl)) return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        TradeSession live = sessionsById.get(session.id);
                        if (live != null && pl.isOnline()) openTradeInventory(pl, live);
                    });
                })))
                .build();

        return Dialog.create(b -> b.empty().base(base).type(DialogType.multiAction(List.of(add), close, 1)));
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onTradeInventoryClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player p)) return;
        if (!(e.getInventory().getHolder() instanceof TradeHolder holder)) return;
        if (suppressCloseCancel.remove(p.getUniqueId())) return;

        TradeSession session = sessionsById.get(holder.sessionId);
        if (session == null) return;

        if (session.completing) return;

        cancelSession(session, true, "§c교환이 취소되었습니다.");
    }

    private void completeTrade(TradeSession session) {
        if (session == null || session.completing) return;
        session.completing = true;

        Player a = session.requester();
        Player b = session.receiver();

        if (a == null || b == null || !a.isOnline() || !b.isOnline()) {
            cancelSession(session, true, "§c상대 플레이어가 접속 중이 아니어서 교환이 취소되었습니다.");
            return;
        }

        if (!isInTradeAllowedWorld(a) || !isInTradeAllowedWorld(b)) {
            cancelSession(session, true, "§c교환은 양쪽 모두 마을 또는 마인팜 안에 있어야 합니다. 교환이 취소되었습니다.");
            return;
        }

        if (getMoney(a) < session.requesterSide.money || getMoney(b) < session.receiverSide.money
                || getCash(a.getUniqueId()) < session.requesterSide.cash || getCash(b.getUniqueId()) < session.receiverSide.cash) {
            cancelSession(session, true, "§c돈 또는 캐시가 부족해 교환이 취소되었습니다.");
            return;
        }

        boolean moneyOk =
                takeMoney(a, session.requesterSide.money)
                        && takeMoney(b, session.receiverSide.money)
                        && takeCash(a.getUniqueId(), session.requesterSide.cash, "유저 거래")
                        && takeCash(b.getUniqueId(), session.receiverSide.cash, "유저 거래");

        if (!moneyOk) {
            refundTakenMoney(a, session.requesterSide.money, session.requesterSide.cash);
            refundTakenMoney(b, session.receiverSide.money, session.receiverSide.cash);
            cancelSession(session, true, "§c돈 또는 캐시 처리 중 오류가 발생해 교환이 취소되었습니다.");
            return;
        }

        addMoney(a.getUniqueId(), session.receiverSide.money);
        addMoney(b.getUniqueId(), session.requesterSide.money);
        addCash(a.getUniqueId(), session.receiverSide.cash);
        addCash(b.getUniqueId(), session.requesterSide.cash);

        giveOrLost(a, session.receiverSide.items);
        giveOrLost(b, session.requesterSide.items);

        cleanupSessionOnly(session);

        suppressCloseCancel.add(a.getUniqueId());
        suppressCloseCancel.add(b.getUniqueId());
        a.closeInventory();
        b.closeInventory();
        suppressCloseCancel.remove(a.getUniqueId());
        suppressCloseCancel.remove(b.getUniqueId());

        a.sendMessage("§a교환이 완료되었습니다.");
        b.sendMessage("§a교환이 완료되었습니다.");
        a.playSound(a.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.8f, 1.4f);
        b.playSound(b.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.8f, 1.4f);
    }

    private void cancelSession(TradeSession session, boolean refundItems, String message) {
        if (session == null) return;

        if (refundItems) {
            Player a = session.requester();
            Player b = session.receiver();
            if (a != null) giveOrLost(a, session.requesterSide.items);
            else saveLostItems(session.requesterUuid, session.requesterSide.items);

            if (b != null) giveOrLost(b, session.receiverSide.items);
            else saveLostItems(session.receiverUuid, session.receiverSide.items);
        }

        Player a = session.requester();
        Player b = session.receiver();
        cleanupSessionOnly(session);

        if (a != null && a.isOnline()) {
            suppressCloseCancel.add(a.getUniqueId());
            a.closeInventory();
            suppressCloseCancel.remove(a.getUniqueId());
            if (message != null) a.sendMessage(message);
        }
        if (b != null && b.isOnline()) {
            suppressCloseCancel.add(b.getUniqueId());
            b.closeInventory();
            suppressCloseCancel.remove(b.getUniqueId());
            if (message != null) b.sendMessage(message);
        }
    }

    private void cleanupSessionOnly(TradeSession session) {
        cleanupRequestEntities(session);
        cancelTask(session.timeoutTask);
        sessionsById.remove(session.id);
        sessionsByPlayer.remove(session.requesterUuid);
        sessionsByPlayer.remove(session.receiverUuid);
        session.openInventories.clear();
    }

    private void giveOrLost(Player owner, List<ItemStack> items) {
        if (owner == null || items == null || items.isEmpty()) return;

        List<ItemStack> remain = new ArrayList<>();
        for (ItemStack item : items) {
            if (isEmpty(item)) continue;
            Map<Integer, ItemStack> leftover = owner.getInventory().addItem(item.clone());
            remain.addAll(leftover.values());
        }

        if (!remain.isEmpty()) {
            saveLostItems(owner.getUniqueId(), remain);
            owner.sendMessage("§e인벤토리 공간이 부족해 지급못한템은 분실물 보관소로 보냈습니다.");
        }
    }

    private void saveLostItems(UUID ownerUuid, List<ItemStack> items) {
        if (ownerUuid == null || items == null || items.isEmpty()) return;

        synchronized (this) {
            reloadLostConfig();

            String path = "players." + ownerUuid + ".items";
            List<ItemStack> saved = new ArrayList<>();

            List<?> raw = lostConfig.getList(path, new ArrayList<>());
            if (raw != null) {
                for (Object o : raw) {
                    if (o instanceof ItemStack stack && !isEmpty(stack)) saved.add(stack.clone());
                }
            }

            for (ItemStack item : items) {
                if (!isEmpty(item)) saved.add(item.clone());
            }
            trimOldLostItems(saved);

            lostConfig.set(path, saved);
            saveLostConfig();
        }
    }

    private void trimOldLostItems(List<ItemStack> items) {
        while (items.size() > MAX_LOST_ITEMS) {
            items.remove(0);
        }
    }

    private void spawnRequestText(TradeSession session) {
        Player receiver = session.receiver();
        Player requester = session.requester();
        if (receiver == null || requester == null) return;

        World world = receiver.getWorld();
        Location base = requestDisplayLocation(receiver, receiver.getEyeLocation().getDirection());

        TextDisplay text = world.spawn(base, TextDisplay.class, td -> {
            td.text(Component.text(displayName(requester) + "에게서\n교환 신청이 왔습니다\n웅크린 상태로 아래 버튼을 우클릭 해주세요\n", NamedTextColor.WHITE)
                    .append(Component.text("[수락]", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                    .append(Component.text("   "))
                    .append(Component.text("[거절]", NamedTextColor.RED).decorate(TextDecoration.BOLD)));
            td.setBillboard(Display.Billboard.CENTER);
            td.setSeeThrough(true);
            td.setShadowed(true);
            td.setPersistent(false);
            td.setTransformation(new org.bukkit.util.Transformation(
                    new org.joml.Vector3f(0, 0, 0),
                    new org.joml.Quaternionf(),
                    new org.joml.Vector3f(1.0f, 1.0f, 1.0f),
                    new org.joml.Quaternionf()
            ));
            td.addScoreboardTag("trade_request_text");
            td.addScoreboardTag("trade_session:" + session.id);
        });
        showOnlyToReceiver(receiver, text);
        Interaction accept = spawnButtonInteraction(world, base, session, true);
        Interaction deny = spawnButtonInteraction(world, base, session, false);

        showOnlyToReceiver(receiver, accept);
        showOnlyToReceiver(receiver, deny);

        session.requestText = text.getUniqueId();
        session.acceptInteraction = accept.getUniqueId();
        session.denyInteraction = deny.getUniqueId();

        session.followTask = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            Vector frozenDir = null;
            boolean wasSneaking = false;

            @Override
            public void run() {
                TradeSession live = sessionsById.get(session.id);
                Player target = session.receiver();

                if (live == null || target == null || !target.isOnline() || live.stage != TradeStage.REQUEST_WAITING) {
                    cleanupRequestEntities(session);
                    cancelTask(session.followTask);
                    return;
                }

                Vector dir;
                if (target.isSneaking()) {
                    if (!wasSneaking || frozenDir == null) {
                        frozenDir = target.getEyeLocation().getDirection().normalize();
                    }
                    dir = frozenDir.clone();
                    wasSneaking = true;
                } else {
                    dir = target.getEyeLocation().getDirection().normalize();
                    wasSneaking = false;
                    frozenDir = null;
                }

                Location loc = requestDisplayLocation(target, dir);

                Entity t = Bukkit.getEntity(session.requestText);
                Entity ac = Bukkit.getEntity(session.acceptInteraction);
                Entity de = Bukkit.getEntity(session.denyInteraction);

                if (t != null) t.teleport(loc);

                Vector right = rightVector(dir);
                Location acceptLoc = loc.clone()
                        .add(right.clone().multiply(-REQUEST_BUTTON_X_OFFSET))
                        .add(0, REQUEST_BUTTON_Y_OFFSET, 0);

                Location denyLoc = loc.clone()
                        .add(right.clone().multiply(REQUEST_BUTTON_X_OFFSET))
                        .add(0, REQUEST_BUTTON_Y_OFFSET, 0);

                if (ac != null) ac.teleport(acceptLoc);
                if (de != null) de.teleport(denyLoc);


                showOnlyToReceiver(receiver, text);
                showOnlyToReceiver(receiver, accept);
                showOnlyToReceiver(receiver, deny);

            }

        }, 1L, 1L);
    }

    private Interaction spawnButtonInteraction(World world, Location base, TradeSession session, boolean accept) {
        return world.spawn(base, Interaction.class, it -> {
            it.setInteractionWidth(REQUEST_BUTTON_WIDTH);
            it.setInteractionHeight(REQUEST_BUTTON_HEIGHT);
            it.setResponsive(true);
            it.setPersistent(false);
            it.addScoreboardTag(accept ? "trade_accept" : "trade_deny");
            it.addScoreboardTag("trade_session:" + session.id);
        });
    }

    @EventHandler(ignoreCancelled = false, priority = EventPriority.HIGHEST)
    public void onRequestTextClick(PlayerInteractEntityEvent e) {
        if (!(e.getRightClicked() instanceof Interaction interaction)) return;

        UUID sessionId = readSessionTag(interaction);
        if (sessionId == null) return;

        TradeSession session = sessionsById.get(sessionId);
        if (session == null) return;

        Player p = e.getPlayer();
        if (!p.getUniqueId().equals(session.receiverUuid)) return;

        e.setCancelled(true);

        if (!p.isSneaking()) {
            p.sendMessage("§e웅크린 상태로 우클릭해주세요.");
            return;
        }

        if (hasTag(interaction, "trade_accept")) {
            acceptRequest(session, p);
        } else if (hasTag(interaction, "trade_deny")) {
            denyRequest(session, p);
        }
    }
    @EventHandler(ignoreCancelled = false, priority = EventPriority.HIGHEST)
    public void onRequestTextFallbackClick(PlayerInteractEvent e) {
        Action action = e.getAction();

        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        Player p = e.getPlayer();

        if (!p.isSneaking()) return;

        TradeSession session = sessionsByPlayer.get(p.getUniqueId());
        if (session == null) return;
        if (session.stage != TradeStage.REQUEST_WAITING) return;
        if (!p.getUniqueId().equals(session.receiverUuid)) return;

        Entity textEntity = Bukkit.getEntity(session.requestText);
        if (textEntity == null) return;

        Location eye = p.getEyeLocation();
        Vector look = eye.getDirection().normalize();

        Location textLoc = textEntity.getLocation();
        Vector toText = textLoc.toVector().subtract(eye.toVector());

        double distance = toText.length();
        if (distance < 1.0 || distance > 4.0) return;

        Vector toTextDir = toText.clone().normalize();

        // 대충 교환 텍스트 쪽을 보고 있을 때만 처리
        if (look.dot(toTextDir) < 0.90) return;

        Vector forward = toTextDir;
        Vector right = rightVector(forward);

        // 플레이어 시선이 텍스트 평면에서 왼쪽/오른쪽 어디를 보고 있는지 계산
        Location hitPoint = eye.clone().add(look.multiply(distance));
        Vector local = hitPoint.toVector().subtract(textLoc.toVector());

        double x = local.dot(right);
        double y = local.getY();

        // 버튼 줄 높이 근처가 아니면 무시
        if (y > 0.15 || y < -1.25) return;

        e.setCancelled(true);

        if (x < 0) {
            acceptRequest(session, p);
        } else {
            denyRequest(session, p);
        }
    }
    private Location requestDisplayLocation(Player player, Vector direction) {
        Location eye = player.getEyeLocation();
        Vector forward = direction.clone().normalize();

        return eye.clone()
                .add(forward.multiply(REQUEST_TEXT_DISTANCE))
                .add(0, REQUEST_TEXT_Y_OFFSET, 0);
    }

    private Vector rightVector(Vector forward) {
        Vector worldUp = new Vector(0, 1, 0);
        Vector right = forward.clone().crossProduct(worldUp);
        if (right.lengthSquared() < 1.0e-6) return new Vector(1, 0, 0);
        return right.normalize();
    }
    private void showOnlyToReceiver(Player receiver, Entity entity) {
        if (receiver == null || entity == null) return;

        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getUniqueId().equals(receiver.getUniqueId())) {
                online.showEntity(plugin, entity);
            } else {
                online.hideEntity(plugin, entity);
            }
        }
    }
    private void cleanupRequestEntities(TradeSession session) {
        if (session == null) return;
        removeEntity(session.requestText);
        removeEntity(session.acceptInteraction);
        removeEntity(session.denyInteraction);
        session.requestText = null;
        session.acceptInteraction = null;
        session.denyInteraction = null;
        cancelTask(session.followTask);
        session.followTask = null;
    }

    private void removeEntity(UUID uuid) {
        if (uuid == null) return;
        Entity e = Bukkit.getEntity(uuid);
        if (e != null) e.remove();
    }

    private UUID readSessionTag(Entity entity) {
        for (String tag : entity.getScoreboardTags()) {
            if (!tag.startsWith("trade_session:")) continue;
            try {
                return UUID.fromString(tag.substring("trade_session:".length()));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return null;
    }

    private boolean hasTag(Entity entity, String tag) {
        return entity != null && entity.getScoreboardTags().contains(tag);
    }

    private boolean canAcceptMore(List<ItemStack> list, ItemStack item, int amount) {
        if (isEmpty(item) || amount <= 0) return false;

        int remaining = amount;

        for (ItemStack existing : list) {
            if (isEmpty(existing)) continue;
            if (!existing.isSimilar(item)) continue;

            int space = existing.getMaxStackSize() - existing.getAmount();
            if (space > 0) remaining -= space;
            if (remaining <= 0) return true;
        }

        int empty = 9 - list.size();
        return empty > 0;
    }

    private void addToOffer(List<ItemStack> list, ItemStack incoming) {
        if (isEmpty(incoming)) return;

        int remaining = incoming.getAmount();

        for (ItemStack existing : list) {
            if (remaining <= 0) break;
            if (isEmpty(existing)) continue;
            if (!existing.isSimilar(incoming)) continue;

            int space = existing.getMaxStackSize() - existing.getAmount();
            if (space <= 0) continue;

            int add = Math.min(space, remaining);
            existing.setAmount(existing.getAmount() + add);
            remaining -= add;
        }

        while (remaining > 0 && list.size() < 9) {
            ItemStack part = incoming.clone();
            int add = Math.min(part.getMaxStackSize(), remaining);
            part.setAmount(add);
            list.add(part);
            remaining -= add;
        }
    }

    private ItemStack readyButton(boolean ready) {
        if (ready) {
            return pane(Material.LIGHT_BLUE_STAINED_GLASS_PANE, "§b§l교환 준비완료", List.of(
                    "§7상대도 교환 준비가 되면",
                    "§7교환이 완료됩니다."
            ));
        }

        return pane(Material.LIME_STAINED_GLASS_PANE, "§a§l교환 하기", List.of(
                "§f교환 버튼을 누르면 아이템,돈,캐시를 추가할수 없으며",
                "§f상대가 교환 준비가 된 상태면 바로 교환되고",
                "§f아니라면 상대도 이버튼을 누를 때 교환이 이루어집니다."
        ));
    }

    private ItemStack otherReadyButton(boolean ready) {
        return pane(ready ? Material.LIGHT_BLUE_STAINED_GLASS_PANE : Material.LIME_STAINED_GLASS_PANE,
                ready ? "§b상대 준비완료" : "§7상대 교환 대기중",
                null);
    }

    private ItemStack bag(Material material, String name, String lore, long value, long max) {
        ItemStack stack = item(material, name, List.of(lore));

        int filled = 0;
        if (value > 0 && max > 0) {
            filled = (int) Math.ceil((value / (double) max) * 64.0);
            filled = Math.max(1, Math.min(64, filled));
        }

        ItemMeta rawMeta = stack.getItemMeta();

        if (rawMeta instanceof BundleMeta meta) {
            if (filled > 0) {
                // 번들 채움 게이지 표시용 더미 아이템
                ItemStack filler = new ItemStack(Material.PAPER, filled);
                ItemMeta fillerMeta = filler.getItemMeta();
                if (fillerMeta != null) {
                    fillerMeta.displayName(Component.text(" "));
                    filler.setItemMeta(fillerMeta);
                }

                meta.setItems(List.of(filler));
            } else {
                meta.setItems(List.of());
            }

            stack.setItemMeta(meta);
        }

        // 번들 자체 개수는 1개로 유지.
        // 게이지는 BundleMeta 안의 PAPER 개수로 표시됨.
        stack.setAmount(1);

        return stack;
    }

    private ItemStack pane(Material material, String name, List<String> lore) {
        return item(material, name, lore);
    }

    private ItemStack item(Material material, String name, List<String> lore) {
        ItemStack stack = new ItemStack(material);
        ItemMeta meta = stack.getItemMeta();
        if (meta != null) {
            meta.displayName(Component.text(name));
            if (lore != null) {
                List<Component> lines = new ArrayList<>();
                for (String line : lore) lines.add(Component.text(line));
                meta.lore(lines);
            }
            stack.setItemMeta(meta);
        }
        return stack;
    }

    private ItemStack head(UUID uuid, String name, List<String> lore) {
        ItemStack head = new ItemStack(Material.PLAYER_HEAD);
        if (head.getItemMeta() instanceof SkullMeta meta) {
            OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
            meta.setOwningPlayer(op);
            meta.displayName(Component.text(name));
            if (lore != null) {
                List<Component> lines = new ArrayList<>();
                for (String line : lore) lines.add(Component.text(line));
                meta.lore(lines);
            }
            head.setItemMeta(meta);
        }
        return head;
    }

    private boolean isInTradeAllowedWorld(Player p) {
        if (p == null || p.getWorld() == null)
            return false;
        String worldName = p.getWorld().getName();
        return MAIN_WORLD.equals(worldName) || ISLAND_WORLD.equals(worldName);
    }

    private void playBlockFeedback(Player p) {
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f, 0.7f);
    }

    private String displayName(Player player) {
        if (player == null) return "Unknown";
        return displayName(player.getUniqueId());
    }

    private String displayName(UUID uuid) {
        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        if (pim != null) {
            try {
                String dn = pim.getDisplayNickname(uuid);
                if (dn != null && !dn.isBlank()) return dn;
            } catch (Throwable ignored) {
            }

            Player online = Bukkit.getPlayer(uuid);
            if (online != null) {
                try {
                    String dn = pim.getCustomNickname(online);
                    if (dn != null && !dn.isBlank()) return dn;
                } catch (Throwable ignored) {
                }
            }
        }

        OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
        return op.getName() != null ? op.getName() : uuid.toString();
    }

    private long getMoney(Player player) {
        if (player == null) return 0L;
        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        if (pim == null) return 0L;
        try {
            return pim.getMoney(player);
        } catch (Throwable ignored) {
            Object r = invoke(pim, "getMoney", new Class[]{UUID.class}, new Object[]{player.getUniqueId()});
            return asLong(r);
        }
    }

    private boolean takeMoney(Player player, long amount) {
        if (amount <= 0) return true;
        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        if (pim == null) return false;
        try {
            return pim.takeMoney(player, amount);
        } catch (Throwable ignored) {
        }
        Object r = invoke(pim, "takeMoney", new Class[]{UUID.class, long.class}, new Object[]{player.getUniqueId(), amount});
        if (r instanceof Boolean b) return b;
        r = invoke(pim, "removeMoney", new Class[]{UUID.class, long.class}, new Object[]{player.getUniqueId(), amount});
        if (r instanceof Boolean b) return b;
        return false;
    }

    private boolean addMoney(UUID uuid, long amount) {
        if (amount <= 0) return true;
        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        if (pim == null) return false;
        try {
            return pim.addMoney(uuid, amount);
        } catch (Throwable ignored) {
        }
        Object r = invoke(pim, "addMoney", new Class[]{UUID.class, long.class}, new Object[]{uuid, amount});
        return r instanceof Boolean b ? b : r == null;
    }

    private long getCash(UUID uuid) {
        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        if (pim == null) return 0L;
        try {
            return pim.getCash(uuid);
        } catch (Throwable ignored) {
        }
        Object r = invoke(pim, "getCash", new Class[]{UUID.class}, new Object[]{uuid});
        return asLong(r);
    }

    private boolean addCash(UUID uuid, long amount) {
        if (amount <= 0) return true;
        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        if (pim == null) return false;
        try {
            return pim.addCash(uuid, amount);
        } catch (Throwable ignored) {
        }
        Object r = invoke(pim, "addCash", new Class[]{UUID.class, long.class}, new Object[]{uuid, amount});
        return r instanceof Boolean b ? b : r == null;
    }

    private boolean takeCash(UUID uuid, long amount, String itemName) {
        if (amount <= 0) return true;
        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        if (pim == null) return false;

        Object r = invoke(pim, "takeCash", new Class[]{UUID.class, long.class, String.class}, new Object[]{uuid, amount, itemName});
        if (r instanceof Boolean b) return b;

        r = invoke(pim, "takeCash", new Class[]{UUID.class, long.class}, new Object[]{uuid, amount});
        if (r instanceof Boolean b) return b;

        r = invoke(pim, "removeCash", new Class[]{UUID.class, long.class}, new Object[]{uuid, amount});
        if (r instanceof Boolean b) return b;

        // 네 PlayerInfoManager가 addCash(UUID, long)만 있으면 음수 지급 방식으로 차감 시도.
        r = invoke(pim, "addCash", new Class[]{UUID.class, long.class}, new Object[]{uuid, -amount});
        return r instanceof Boolean b ? b : r == null;
    }

    private void refundTakenMoney(Player p, long money, long cash) {
        if (p == null) return;
        addMoney(p.getUniqueId(), money);
        addCash(p.getUniqueId(), cash);
    }

    private Object invoke(Object target, String method, Class<?>[] sig, Object[] args) {
        try {
            Method m = target.getClass().getMethod(method, sig);
            return m.invoke(target, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private long asLong(Object obj) {
        if (obj instanceof Number n) return n.longValue();
        return 0L;
    }

    private String readInputString(Object responseView, String key) {
        if (responseView == null || key == null) return null;

        Object v = invoke(responseView, "string", new Class[]{String.class}, new Object[]{key});
        if (v == null) v = invoke(responseView, "getString", new Class[]{String.class}, new Object[]{key});
        if (v == null) v = invoke(responseView, "text", new Class[]{String.class}, new Object[]{key});
        if (v == null) v = invoke(responseView, "getText", new Class[]{String.class}, new Object[]{key});

        if (v == null) return null;
        if (v instanceof String s) return s;

        if (v instanceof Optional<?> opt) {
            Object ov = opt.orElse(null);
            if (ov instanceof String s) return s;
            if (ov != null) {
                Object vv = invoke(ov, "value", new Class[]{}, new Object[]{});
                if (vv instanceof String s2) return s2;
            }
            return null;
        }

        Object vv = invoke(v, "value", new Class[]{}, new Object[]{});
        if (vv instanceof String s) return s;

        return null;
    }

    private void reloadLostConfig() {
        if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
        lostConfig = YamlConfiguration.loadConfiguration(lostFile);
    }

    private void saveLostConfig() {
        try {
            lostConfig.save(lostFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("분실물 보관함 저장 실패: " + ex.getMessage());
        }
    }

    private static boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() <= 0;
    }

    private static Set<Integer> toSet(int[] arr) {
        Set<Integer> set = new HashSet<>();
        for (int i : arr) set.add(i);
        return Collections.unmodifiableSet(set);
    }

    private void cancelTask(BukkitTask task) {
        if (task != null) task.cancel();
    }

    private enum TradeStage {
        REQUEST_WAITING,
        TRADING
    }

    private enum AmountType {
        MONEY("돈", NamedTextColor.GOLD),
        CASH("캐시", NamedTextColor.GREEN);

        final String ko;
        final NamedTextColor color;

        AmountType(String ko, NamedTextColor color) {
            this.ko = ko;
            this.color = color;
        }
    }

    private static final class TradeHolder implements InventoryHolder {
        private final UUID sessionId;

        private TradeHolder(UUID sessionId) {
            this.sessionId = sessionId;
        }

        @Override
        public Inventory getInventory() {
            return null;
        }
    }

    private final class TradeSession {
        private final UUID id = UUID.randomUUID();
        private final UUID requesterUuid;
        private final UUID receiverUuid;

        private final TradeSide requesterSide = new TradeSide();
        private final TradeSide receiverSide = new TradeSide();

        private final Map<UUID, Inventory> openInventories = new ConcurrentHashMap<>();

        private TradeStage stage = TradeStage.REQUEST_WAITING;
        private BukkitTask timeoutTask;
        private BukkitTask followTask;
        private UUID requestText;
        private UUID acceptInteraction;
        private UUID denyInteraction;
        private boolean completing;

        private TradeSession(UUID requesterUuid, UUID receiverUuid) {
            this.requesterUuid = requesterUuid;
            this.receiverUuid = receiverUuid;
        }

        private Player requester() {
            return Bukkit.getPlayer(requesterUuid);
        }

        private Player receiver() {
            return Bukkit.getPlayer(receiverUuid);
        }

        private UUID other(UUID uuid) {
            return uuid.equals(requesterUuid) ? receiverUuid : requesterUuid;
        }

        private TradeSide side(UUID uuid) {
            return uuid.equals(requesterUuid) ? requesterSide : receiverSide;
        }
    }

    private static final class TradeSide {
        private final List<ItemStack> items = new ArrayList<>();
        private long money;
        private long cash;
        private boolean ready;
    }
}
