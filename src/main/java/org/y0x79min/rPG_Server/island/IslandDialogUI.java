// IslandDialogUI.java
package org.y0x79min.rPG_Server.island;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.ObjectContents;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.y0x79min.rPG_Server.island.IslandPermissionListener.*;

public class IslandDialogUI {
    private PlayerInfoManager cachedPim;

    // 다른 유저 팜 목록용 역방향 캐시
    // publicIslandOwners: 모두에게 공개한 팜 주인
    // whitelistIslandOwnersByViewer: 특정 유저를 화이트리스트에 넣은 팜 주인들
    // blacklistIslandOwnersByViewer: 특정 유저를 블랙리스트에 넣은 팜 주인들
    private final Set<UUID> publicIslandOwners = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Set<UUID>> whitelistIslandOwnersByViewer = new ConcurrentHashMap<>();
    private final Map<UUID, Set<UUID>> blacklistIslandOwnersByViewer = new ConcurrentHashMap<>();
    private final Map<UUID, String> displayNameCache = new ConcurrentHashMap<>();
    private final AtomicBoolean islandListCacheBuilding = new AtomicBoolean(false);
    private volatile boolean islandListCacheReady = false;

    private static final int VIS_PRIVATE = 0;
    private static final int VIS_WL_ALWAYS = 2;
    private static final int VIS_PUBLIC_ALWAYS = 4;
    private static final long PUBLIC_ISLAND_INACTIVE_PRIVATE_MS = 7L * 24L * 60L * 60L * 1000L;
    private static final String INPUT_NAME_KEY = "add_name";

    private static final String MSG_NO_USER = "없는 유저입니다";
    private static final String MSG_ALREADY_IN_WHITELIST = "이미 화이트리스트에 추가된 유저입니다.";
    private static final String MSG_ALREADY_IN_BLACKLIST = "이미 블랙리스트에 추가된 유저입니다.";
    private static final String MSG_ADDED_TO_WHITELIST = "화이트리스트에 추가된 유저입니다.";
    private static final String MSG_ADDED_TO_BLACKLIST = "블랙리스트에 추가된 유저입니다.";

    private static final TextColor INACTIVE = TextColor.fromHexString("#707070");
    private static final TextColor ACTIVE_GREEN = TextColor.fromHexString("#55FF55");
    private static final TextColor ACTIVE_AQUA = TextColor.fromHexString("#55FFFF");
    private static final TextColor ACTIVE_RED = TextColor.fromHexString("#FF5555");
    private static final TextColor ACTIVE_GOLD = TextColor.fromHexString("#FFAA00");

    private static final TextColor ACTIVE_BROWN = TextColor.fromHexString("#574224FF");

    private enum ManageTab {
        ONLINE_USERS,
        WHITELIST,
        BLACKLIST,
        WORKERS,
        BLOCK_CHAT,
        BLOCK_TRADE
    }

    private final IslandManager manager;
    private final IslandStore store;

    public IslandDialogUI(IslandManager manager) {
        this.manager = manager;
        this.store = manager.getStore();

        // 리로드 직후 접속자가 바로 목록을 열어도 전체 스캔을 맞지 않게 미리 비동기 구축.
        rebuildOtherIslandListCacheAsync();
    }

    public void openManage(Player owner) {
        if (owner == null)
            return;
        owner.showDialog(buildManageDialog(owner, ManageTab.ONLINE_USERS, null));
    }

    public void openOnlineUsers(Player owner) {
        if (owner == null)
            return;
        owner.showDialog(buildManageDialog(owner, ManageTab.ONLINE_USERS, null));
    }

    public void openWhitelist(Player owner) {
        if (owner == null)
            return;
        owner.showDialog(buildManageDialog(owner, ManageTab.WHITELIST, null));
    }

    public void openBlacklist(Player owner) {
        if (owner == null)
            return;
        owner.showDialog(buildManageDialog(owner, ManageTab.BLACKLIST, null));
    }

    public void openBlockManage(Player owner) {
        if (owner == null)
            return;
        owner.showDialog(buildBlockManageDialog(owner, ManageTab.BLOCK_CHAT, null));
    }

    private Dialog buildBlockManageDialog(Player owner, ManageTab tab, String messageOverride) {
        UUID o = owner.getUniqueId();
        ManageTab current = tab == ManageTab.BLOCK_TRADE ? ManageTab.BLOCK_TRADE : ManageTab.BLOCK_CHAT;

        Component title = Component.text("차단 관리", NamedTextColor.RED)
                .decorate(TextDecoration.BOLD);

        List<Component> lines = new ArrayList<>();
        appendBlockSection(lines, owner, current);

        if (messageOverride != null && !messageOverride.isBlank()) {
            lines.add(Component.text(" "));
            boolean error = messageOverride.equals(MSG_NO_USER)
                    || messageOverride.contains("최대")
                    || messageOverride.contains("이미");
            lines.add(Component.text(messageOverride, error ? ACTIVE_RED : ACTIVE_GREEN));
        }

        DialogBase.Builder baseBuilder = DialogBase.builder(title)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(List.of(DialogBody.plainMessage(Component.join(JoinConfiguration.newlines(), lines), 500)))
                .inputs(List.of(
                        DialogInput.text(
                                INPUT_NAME_KEY,
                                200,
                                Component.text("차단할 유저 닉네임 입력", NamedTextColor.WHITE),
                                true,
                                "",
                                16,
                                null)));

        ActionButton addBtn = ActionButton
                .builder(Component.text("유저 추가", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .action(DialogAction.customClick((response, audience) -> {
                    if (!(audience instanceof Player p))
                        return;

                    String name = readInputString(response, INPUT_NAME_KEY);
                    UUID target = resolveUuidByName(name);
                    if (target == null || target.equals(o)) {
                        p.showDialog(buildBlockManageDialog(p, current, MSG_NO_USER));
                        return;
                    }

                    PlayerState state = RPG_Server.getInstance().getPlayerStateManager().getState(o);
                    if (state == null)
                        return;

                    Set<UUID> list = current == ManageTab.BLOCK_CHAT
                            ? state.getChatBlockedUuids()
                            : state.getTradeBlockedUuids();

                    if (list.contains(target)) {
                        p.showDialog(buildBlockManageDialog(p, current, "이미 차단한 유저입니다."));
                        return;
                    }
                    if (list.size() >= 20) {
                        p.showDialog(buildBlockManageDialog(p, current, "차단 목록은 최대 20명까지 가능합니다."));
                        return;
                    }

                    if (current == ManageTab.BLOCK_CHAT)
                        state.addChatBlock(target);
                    else
                        state.addTradeBlock(target);

                    RPG_Server.getInstance().getPlayerStateManager().getYmlManager().save(p, state);
                    p.showDialog(buildBlockManageDialog(p, current, "차단 목록에 추가했습니다."));
                }, ClickCallback.Options.builder().build()))
                .width(140)
                .build();

        ActionButton closeBtn = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .width(120)
                .build();

        return Dialog.create(b -> b.empty()
                .base(baseBuilder.build())
                .type(DialogType.multiAction(List.of(addBtn), closeBtn, 1)));
    }

    private Dialog buildManageDialog(Player owner, ManageTab tab, String messageOverride) {
        UUID o = owner.getUniqueId();

        Component title = Component.text(displayName(owner) + "의 팜 관리", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD);

        List<DialogBody> bodies = new ArrayList<>();
        bodies.add(DialogBody.plainMessage(buildManageBody(owner, tab, messageOverride), 500));

        DialogBase.Builder baseBuilder = DialogBase.builder(title)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(bodies);

        if (tab == ManageTab.WHITELIST || tab == ManageTab.BLOCK_CHAT || tab == ManageTab.BLOCK_TRADE) {
            baseBuilder.inputs(List.of(
                    DialogInput.text(
                            INPUT_NAME_KEY,
                            200,
                            Component.text(tab == ManageTab.WHITELIST ? "화이트리스트에 추가할 유저 닉네임 입력" : "차단할 유저 닉네임 입력",
                                    NamedTextColor.WHITE),
                            true,
                            "",
                            16,
                            null)));
        }

        if (tab == ManageTab.BLACKLIST) {
            baseBuilder.inputs(List.of(
                    DialogInput.text(
                            INPUT_NAME_KEY,
                            200,
                            Component.text("블랙리스트에 추가할 유저 닉네임 입력", NamedTextColor.WHITE),
                            true,
                            "",
                            16,
                            null)));
        }

        ActionButton closeBtn = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .width(120)
                .build();

        if (tab == ManageTab.WHITELIST) {
            ActionButton addBtn = ActionButton
                    .builder(Component.text("유저 추가", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                    .action(DialogAction.customClick((response, audience) -> {
                        if (!(audience instanceof Player p))
                            return;

                        String name = readInputString(response, INPUT_NAME_KEY);
                        UUID target = resolveUuidByName(name);

                        if (target == null || target.equals(o)) {
                            p.showDialog(buildManageDialog(p, ManageTab.WHITELIST, MSG_NO_USER));
                            return;
                        }

                        if (store.isBlacklisted(o, target)) {
                            p.showDialog(buildManageDialog(p, ManageTab.WHITELIST, MSG_ALREADY_IN_BLACKLIST));
                            return;
                        }

                        if (store.isWhitelisted(o, target)) {
                            p.showDialog(buildManageDialog(p, ManageTab.WHITELIST, MSG_ALREADY_IN_WHITELIST));
                            return;
                        }

                        store.setWhitelistPerm(o, target, Math.max(0, store.getWhitelistPerm(o, target)));
                        cacheWhitelistAdd(o, target);
                        p.showDialog(buildManageDialog(p, ManageTab.WHITELIST, MSG_ADDED_TO_WHITELIST));
                    }, ClickCallback.Options.builder().build()))
                    .width(140)
                    .build();

            return Dialog.create(b -> b.empty()
                    .base(baseBuilder.build())
                    .type(DialogType.multiAction(List.of(addBtn), closeBtn, 1)));
        }

        if (tab == ManageTab.BLACKLIST) {
            ActionButton addBtn = ActionButton
                    .builder(Component.text("유저 추가", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                    .action(DialogAction.customClick((response, audience) -> {
                        if (!(audience instanceof Player p))
                            return;

                        String name = readInputString(response, INPUT_NAME_KEY);
                        UUID target = resolveUuidByName(name);

                        if (target == null || target.equals(o)) {
                            p.showDialog(buildManageDialog(p, ManageTab.BLACKLIST, MSG_NO_USER));
                            return;
                        }

                        if (store.isWhitelisted(o, target)) {
                            p.showDialog(buildManageDialog(p, ManageTab.BLACKLIST, MSG_ALREADY_IN_WHITELIST));
                            return;
                        }

                        if (store.isBlacklisted(o, target)) {
                            p.showDialog(buildManageDialog(p, ManageTab.BLACKLIST, MSG_ALREADY_IN_BLACKLIST));
                            return;
                        }

                        store.addBlacklist(o, target);
                        cacheBlacklistAdd(o, target);
                        kickToOwnIsland(o, target, p);

                        p.showDialog(buildManageDialog(p, ManageTab.BLACKLIST, MSG_ADDED_TO_BLACKLIST));
                    }, ClickCallback.Options.builder().build()))
                    .width(140)
                    .build();

            return Dialog.create(b -> b.empty()
                    .base(baseBuilder.build())
                    .type(DialogType.multiAction(List.of(addBtn), closeBtn, 1)));
        }

        if (tab == ManageTab.BLOCK_CHAT || tab == ManageTab.BLOCK_TRADE) {
            ActionButton addBtn = ActionButton
                    .builder(Component.text("유저 추가", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                    .action(DialogAction.customClick((response, audience) -> {
                        if (!(audience instanceof Player p))
                            return;

                        String name = readInputString(response, INPUT_NAME_KEY);
                        UUID target = resolveUuidByName(name);
                        ManageTab targetTab = tab;

                        if (target == null || target.equals(o)) {
                            p.showDialog(buildManageDialog(p, targetTab, MSG_NO_USER));
                            return;
                        }

                        PlayerState state = RPG_Server.getInstance().getPlayerStateManager().getState(o);
                        if (state == null)
                            return;

                        Set<UUID> list = targetTab == ManageTab.BLOCK_CHAT
                                ? state.getChatBlockedUuids()
                                : state.getTradeBlockedUuids();

                        if (list.contains(target)) {
                            p.showDialog(buildManageDialog(p, targetTab, "이미 차단한 유저입니다."));
                            return;
                        }
                        if (list.size() >= 20) {
                            p.showDialog(buildManageDialog(p, targetTab, "차단 목록은 최대 20명까지 가능합니다."));
                            return;
                        }

                        if (targetTab == ManageTab.BLOCK_CHAT)
                            state.addChatBlock(target);
                        else
                            state.addTradeBlock(target);

                        RPG_Server.getInstance().getPlayerStateManager().getYmlManager().save(p, state);
                        p.showDialog(buildManageDialog(p, targetTab, "차단 목록에 추가했습니다."));
                    }, ClickCallback.Options.builder().build()))
                    .width(140)
                    .build();

            return Dialog.create(b -> b.empty()
                    .base(baseBuilder.build())
                    .type(DialogType.multiAction(List.of(addBtn), closeBtn, 1)));
        }

        if (tab == ManageTab.WORKERS) {
            List<ActionButton> buttons = workerManageButtons(owner);

            return Dialog.create(b -> b.empty()
                    .base(baseBuilder.build())
                    .type(DialogType.multiAction(buttons, closeBtn, 2)));
        }

        return Dialog.create(b -> b.empty()
                .base(baseBuilder.build())
                .type(DialogType.notice(closeBtn)));
    }

    private void kickInvalidVisitorsFromIsland(UUID islandOwner, Player kicker) {
        if (islandOwner == null || kicker == null)
            return;
        if (!kicker.isOnline())
            return;
        if (!kicker.getUniqueId().equals(islandOwner))
            return;

        for (Player visitor : getOnlinePlayersInOwnerIsland(islandOwner)) {
            if (visitor.getUniqueId().equals(islandOwner))
                continue;

            if (!manager.canEnterIsland(islandOwner, visitor.getUniqueId())) {
                kickToOwnIsland(islandOwner, visitor.getUniqueId(), kicker);
            }
        }
    }

    private Component buildManageBody(Player owner, ManageTab tab, String messageOverride) {
        UUID o = owner.getUniqueId();
        int mode = normalizeVisibility(store.getVisibility(o));

        List<Component> lines = new ArrayList<>();
        appendIslandPointHeader(lines, owner);
        lines.add(Component.text(" "));

        lines.add(Component.text("§8§7『 §f§l팜 공개 범위 설정§7 』§8"));
        lines.add(Component.empty()
                .append(visibilityText(owner, tab, mode, VIS_PRIVATE, "비공개"))
                .append(Component.text("  "))
                .append(visibilityText(owner, tab, mode, VIS_WL_ALWAYS, "화이트리스트 유저에게 공개"))
                .append(Component.text("  "))
                .append(visibilityText(owner, tab, mode, VIS_PUBLIC_ALWAYS, "모든 유저에게 공개")));

        lines.add(Component.text(" "));

        lines.add(Component.text("§8§7『 §f§l팜 메뉴§7 』§8", NamedTextColor.WHITE).decorate(TextDecoration.BOLD));
        lines.add(Component.empty()
                .append(mainTabText(owner, tab, ManageTab.ONLINE_USERS, "내 팜에 있는 유저", ACTIVE_GREEN))
                .append(Component.text("  "))
                .append(mainTabText(owner, tab, ManageTab.WHITELIST, "화이트리스트 관리", ACTIVE_GREEN))
                .append(Component.text("  "))
                .append(mainTabText(owner, tab, ManageTab.BLACKLIST, "블랙리스트 관리", ACTIVE_GREEN))
                .append(Component.text("  "))
                .append(workerTabText(owner, tab))
                .append(Component.text("  "))
                .append(farmSpawnText(owner))
                .append(Component.text("  "))
                .append(storeTabText(owner)));

        lines.add(Component.text(" "));

        switch (tab) {
            case ONLINE_USERS -> appendOnlineUsersSection(lines, owner);
            case WHITELIST -> appendWhitelistSection(lines, owner);
            case BLACKLIST -> appendBlacklistSection(lines, owner);
            case WORKERS -> appendWorkerSection(lines, owner);
            case BLOCK_CHAT, BLOCK_TRADE -> appendBlockSection(lines, owner, tab);
        }

        if (messageOverride != null && !messageOverride.isBlank()) {
            lines.add(Component.text(" "));

            boolean error = messageOverride.equals(MSG_NO_USER)
                    || messageOverride.equals(MSG_ALREADY_IN_WHITELIST)
                    || messageOverride.equals(MSG_ALREADY_IN_BLACKLIST);

            lines.add(Component.text(messageOverride, error ? ACTIVE_RED : ACTIVE_GREEN));
        }

        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private Component workerTabText(Player owner, ManageTab tab) {
        if (owner == null)
            return null;
        if (manager.getWorkers() == null)
            return null;

        if (!hasAnyWorker(owner.getUniqueId()))
            return Component.empty();

        boolean active = tab == ManageTab.WORKERS;

        return bracketText("고용인 관리", active ? ACTIVE_GREEN : INACTIVE, active)
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    p.showDialog(buildManageDialog(p, ManageTab.WORKERS, null));
                }));
    }

    private void appendIslandPointHeader(List<Component> lines, Player owner) {
        if (lines == null || owner == null) return;

        PlayerState state = RPG_Server.getInstance().getPlayerStateManager().getState(owner.getUniqueId());
        int farming = state == null ? 0 : state.getFarmingPoints();
        int lumber = state == null ? 0 : state.getLumberPoints();

        Component farmingTooltip = Component.text("농사 포인트", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD)
                .append(Component.newline())
                .append(Component.text("내 팜에서 완전히 자란 밀, 당근, 감자, 비트를 직접 수확하면 얻습니다.", NamedTextColor.GRAY))
                .append(Component.newline())
                .append(Component.text("농부 고용과 농부 경험치 구매에 사용할 수 있습니다.", NamedTextColor.GRAY));

        Component lumberTooltip = Component.text("벌목 포인트", NamedTextColor.GREEN).decorate(TextDecoration.BOLD)
                .append(Component.newline())
                .append(Component.text("내 팜에서 참나무 묘목이 자라 생긴 원목을 직접 베면 얻습니다.", NamedTextColor.GRAY))
                .append(Component.newline())
                .append(Component.text("나무꾼 고용과 나무꾼 경험치 구매에 사용할 수 있습니다.", NamedTextColor.GRAY));

        lines.add(Component.empty()
                .append(Component.text("§7『§f§l보유 포인트§7』 "))
                .append(blockSprite("block/hay_block_side"))
                .append(Component.text(" " + fmt(farming), NamedTextColor.WHITE).decorate(TextDecoration.BOLD)
                        .hoverEvent(farmingTooltip))
                .append(Component.text("   "))
                .append(blockSprite("block/oak_sapling"))
                .append(Component.text(" " + fmt(lumber), NamedTextColor.WHITE).decorate(TextDecoration.BOLD)
                        .hoverEvent(lumberTooltip)));
    }

    private static String fmt(long value) {
        return String.format("%,d", value);
    }

    private static Component atlasSprite(String atlas, String spritePath) {
        return Component.object(ObjectContents.sprite(
                Key.key("minecraft", atlas),
                Key.key("minecraft", spritePath)
        )).color(NamedTextColor.WHITE);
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

    private Component blockManageTabText(Player owner, ManageTab tab) {
        boolean active = tab == ManageTab.BLOCK_CHAT || tab == ManageTab.BLOCK_TRADE;
        return bracketText("차단 관리", active ? ACTIVE_GREEN : INACTIVE, active)
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    p.showDialog(buildManageDialog(p, ManageTab.BLOCK_CHAT, null));
                }));
    }

    private boolean hasAnyWorker(UUID owner) {
        if (owner == null || manager.getWorkers() == null)
            return false;

        IslandWorkerManager workers = manager.getWorkers();
        return workers.isPurchased(owner, IslandWorkerManager.WorkerType.LUMBERJACK)
                || workers.isPurchased(owner, IslandWorkerManager.WorkerType.FARMER);
    }

    private void appendWorkerSection(List<Component> lines, Player owner) {
        UUID o = owner.getUniqueId();
        IslandWorkerManager workers = manager.getWorkers();

        lines.add(Component.text("§7『§f§l고용인 관리§7』", NamedTextColor.WHITE).decorate(TextDecoration.BOLD));
        lines.add(Component.text(" "));

        if (workers == null || !hasAnyWorker(o)) {
            lines.add(Component.text("보유중인 고용인이 없습니다.", INACTIVE));
            return;
        }

        lines.add(Component.text("아래 버튼으로 고용인을 소환하거나 관리할 수 있습니다.", NamedTextColor.GRAY));
    }

    private List<ActionButton> workerManageButtons(Player owner) {
        List<ActionButton> buttons = new ArrayList<>();
        UUID o = owner.getUniqueId();
        IslandWorkerManager workers = manager.getWorkers();

        if (workers != null && workers.isPurchased(o, IslandWorkerManager.WorkerType.LUMBERJACK)) {
            buttons.add(workerToggleButton(owner, IslandWorkerManager.WorkerType.LUMBERJACK));
            buttons.add(workerManageButton(IslandWorkerManager.WorkerType.LUMBERJACK));
        }

        if (workers != null && workers.isPurchased(o, IslandWorkerManager.WorkerType.FARMER)) {
            buttons.add(workerToggleButton(owner, IslandWorkerManager.WorkerType.FARMER));
            buttons.add(workerManageButton(IslandWorkerManager.WorkerType.FARMER));
        }

        if (buttons.isEmpty()) {
            buttons.add(blank());
            buttons.add(blank());
        }

        return buttons;
    }

    private ActionButton workerToggleButton(Player owner, IslandWorkerManager.WorkerType type) {
        IslandWorkerManager workers = manager.getWorkers();
        boolean summoned = workers != null && workers.isSummoned(owner.getUniqueId(), type);

        return ActionButton.builder(Component.text(type.displayName + (summoned ? " 소환해제" : " 소환"),
                summoned ? NamedTextColor.RED : NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .width(150)
                .tooltip(Component.text(summoned
                        ? type.displayName + " 소환을 해제합니다."
                        : type.displayName + "을 내 팜에 소환합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;

                    Bukkit.getScheduler().runTask(manager.getPlugin(), () -> {
                        boolean ok = manager.getWorkers().toggleSummonOnly(p, type);
                        if (!ok)
                            return;

                        p.showDialog(buildManageDialog(p, ManageTab.WORKERS, null));
                    });
                })))
                .build();
    }

    private ActionButton workerManageButton(IslandWorkerManager.WorkerType type) {
        return ActionButton
                .builder(Component.text(type.displayName + " 관리", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .width(150)
                .tooltip(Component.text(type.displayName + " 관리창을 엽니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(manager.getPlugin(),
                            () -> manager.getWorkers().openManageDialog(p, type, null));
                })))
                .build();
    }

    private void appendOnlineUsersSection(List<Component> lines, Player owner) {
        UUID o = owner.getUniqueId();

        List<Player> insideAll = getOnlinePlayersInOwnerIsland(o);
        insideAll.removeIf(pl -> pl.getUniqueId().equals(o));

        List<Player> insideWhitelist = new ArrayList<>();
        List<Player> insideNormal = new ArrayList<>();

        for (Player pl : insideAll) {
            if (store.isWhitelisted(o, pl.getUniqueId()))
                insideWhitelist.add(pl);
            else
                insideNormal.add(pl);
        }

        lines.add(Component.text("§7『§f§l내 팜에 있는 유저§7』"));
        lines.add(Component.text(""));

        if (insideWhitelist.isEmpty() && insideNormal.isEmpty()) {
            lines.add(Component.text("내 섬에 접속중인 유저가 없습니다.", INACTIVE));
        } else {
            if (!insideWhitelist.isEmpty()) {
                for (Player target : insideWhitelist) {
                    UUID tu = target.getUniqueId();
                    lines.add(Component.empty()
                            .append(playerNameText(displayName(target)))
                            .append(Component.text("  "))
                            .append(actionText("추방", ACTIVE_GOLD, p -> {
                                kickToOwnIsland(o, tu, p);
                                p.showDialog(buildManageDialog(p, ManageTab.ONLINE_USERS, null));
                            }))
                            .append(Component.text("  "))
                            .append(actionText("화이트리스트에서 제거", ACTIVE_RED, p -> {
                                store.removeWhitelist(o, tu);
                                cacheWhitelistRemove(o, tu);

                                if (!manager.canEnterIsland(o, tu)) {
                                    kickToOwnIsland(o, tu, p);
                                }

                                p.showDialog(buildManageDialog(p, ManageTab.ONLINE_USERS, null));
                            }))
                            .append(Component.text("  "))
                            .append(actionText("블랙리스트에 추가", ACTIVE_RED, p -> {
                                store.removeWhitelist(o, tu);
                                cacheWhitelistRemove(o, tu);
                                store.addBlacklist(o, tu);
                                cacheBlacklistAdd(o, tu);
                                kickToOwnIsland(o, tu, p);

                                p.showDialog(buildManageDialog(p, ManageTab.ONLINE_USERS, null));
                            })));
                }
            }

            if (!insideNormal.isEmpty()) {
                for (Player target : insideNormal) {
                    UUID tu = target.getUniqueId();
                    lines.add(Component.empty()
                            .append(playerNameText(displayName(target)))
                            .append(Component.text("  "))
                            .append(actionText("추방", ACTIVE_GOLD, p -> {
                                kickToOwnIsland(o, tu, p);
                                p.showDialog(buildManageDialog(p, ManageTab.ONLINE_USERS, null));
                            }))
                            .append(Component.text("  "))
                            .append(actionText("화이트리스트에 추가", ACTIVE_AQUA, p -> {
                                store.setWhitelistPerm(o, tu, 0);
                                cacheWhitelistAdd(o, tu);
                                p.showDialog(buildManageDialog(p, ManageTab.ONLINE_USERS, null));
                            }))
                            .append(Component.text("  "))
                            .append(actionText("블랙리스트에 추가", ACTIVE_RED, p -> {
                                store.addBlacklist(o, tu);
                                cacheBlacklistAdd(o, tu);
                                kickToOwnIsland(o, tu, p);

                                p.showDialog(buildManageDialog(p, ManageTab.ONLINE_USERS, null));
                            })));
                }
            }
        }
    }

    private void appendWhitelistSection(List<Component> lines, Player owner) {
        UUID o = owner.getUniqueId();
        Map<UUID, Integer> wl = new LinkedHashMap<>(store.getWhitelistAll(o));

        lines.add(Component.text("§7『§f§l화이트리스트 유저 관리§7』", NamedTextColor.WHITE).decorate(TextDecoration.BOLD));
        lines.add(Component.text(" "));

        if (wl.isEmpty()) {
            lines.add(Component.text("등록된 화이트리스트 유저가 없습니다.", INACTIVE));
            return;
        }

        for (Map.Entry<UUID, Integer> ent : wl.entrySet()) {
            UUID u = ent.getKey();
            int perm = ent.getValue();

            lines.add(Component.empty()
                    .append(playerNameText(displayName(u)))
                    .append(Component.text("  "))
                    .append(togglePermText(owner, u, perm, PERM_PLACE, "설치:허용", "설치:거부"))
                    .append(Component.text("  "))
                    .append(togglePermText(owner, u, perm, PERM_BREAK, "블록파괴:허용", "블록파괴:거부"))
                    .append(Component.text("  "))
                    .append(toggleChestText(owner, u, perm))
                    .append(Component.text("  "))
                    .append(actionText("X", ACTIVE_RED, p -> {
                        store.removeWhitelist(o, u);
                        cacheWhitelistRemove(o, u);
                        int mode = normalizeVisibility(store.getVisibility(o));
                        if (mode == VIS_WL_ALWAYS)
                            kickToOwnIsland(o, u, p);
                        p.showDialog(buildManageDialog(p, ManageTab.WHITELIST, null));
                    })));
        }
        lines.add(Component.text(" "));
    }

    private void appendBlacklistSection(List<Component> lines, Player owner) {
        UUID o = owner.getUniqueId();
        Set<UUID> bl = new LinkedHashSet<>(store.getBlacklistAll(o));

        lines.add(Component.text("§7『§f§l블랙리스트 유저 관리§7』", NamedTextColor.WHITE).decorate(TextDecoration.BOLD));
        lines.add(Component.text(" "));

        if (bl.isEmpty()) {
            lines.add(Component.text("등록된 블랙리스트 유저가 없습니다.", INACTIVE));
            return;
        }

        for (UUID u : bl) {
            lines.add(Component.empty()
                    .append(playerNameText(displayName(u)))
                    .append(Component.text("  "))
                    .append(actionText("X", ACTIVE_RED, p -> {
                        store.removeBlacklist(o, u);
                        cacheBlacklistRemove(o, u);
                        p.showDialog(buildManageDialog(p, ManageTab.BLACKLIST, null));
                    })));
        }

        lines.add(Component.text(" "));
    }

    private void appendBlockSection(List<Component> lines, Player owner, ManageTab tab) {
        PlayerState state = RPG_Server.getInstance().getPlayerStateManager().getState(owner.getUniqueId());
        if (state == null)
            return;

        boolean chat = tab == ManageTab.BLOCK_CHAT;
        Set<UUID> blocks = new LinkedHashSet<>(chat ? state.getChatBlockedUuids() : state.getTradeBlockedUuids());

        lines.add(Component.empty()
                .append(blockSubTabText(owner, ManageTab.BLOCK_CHAT, tab, "채팅 차단"))
                .append(Component.text("  "))
                .append(blockSubTabText(owner, ManageTab.BLOCK_TRADE, tab, "교환 차단")));
        lines.add(Component.text(" "));
        lines.add(Component.text("차단 목록 " + blocks.size() + "/20", NamedTextColor.WHITE).decorate(TextDecoration.BOLD));
        lines.add(Component.text(" "));

        if (blocks.isEmpty()) {
            lines.add(Component.text("차단한 유저가 없습니다.", INACTIVE));
            return;
        }

        for (UUID uuid : blocks) {
            lines.add(Component.empty()
                    .append(playerNameText(displayName(uuid)))
                    .append(Component.text("  "))
                    .append(actionText("차단 해제", ACTIVE_RED, p -> {
                        PlayerState live = RPG_Server.getInstance().getPlayerStateManager().getState(p.getUniqueId());
                        if (live == null)
                            return;
                        if (chat)
                            live.removeChatBlock(uuid);
                        else
                            live.removeTradeBlock(uuid);
                        RPG_Server.getInstance().getPlayerStateManager().getYmlManager().save(p, live);
                        p.showDialog(buildBlockManageDialog(p, tab, null));
                    })));
        }

        lines.add(Component.text(" "));
    }

    private Component blockSubTabText(Player owner, ManageTab target, ManageTab current, String label) {
        boolean active = target == current;
        return bracketText(label, active ? ACTIVE_AQUA : INACTIVE, active)
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    p.showDialog(buildBlockManageDialog(p, target, null));
                }));
    }

    private Component visibilityText(Player owner, ManageTab tab, int curMode, int targetMode, String label) {
        boolean active = curMode == targetMode;

        return bracketText(label, active ? ACTIVE_GREEN : INACTIVE, active)
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;

                    UUID o = owner.getUniqueId();

                    store.setVisibility(o, targetMode);
                    cacheVisibilityChanged(o, targetMode);
                    if (targetMode == VIS_PUBLIC_ALWAYS
                            && RPG_Server.getInstance().getQuestManager() != null) {
                        RPG_Server.getInstance().getQuestManager().progress(
                                p,
                                org.y0x79min.rPG_Server.QuestManager.QuestAction.FARM_PUBLIC);
                    }

                    // 공개 범위 변경 후 현재 팜 안에 있는 유저 중 입장 조건 불만족자는 내 팜으로 추방
                    kickInvalidVisitorsFromIsland(o, p);

                    p.showDialog(buildManageDialog(p, tab, null));
                }));
    }

    private Component mainTabText(Player owner, ManageTab current, ManageTab target, String label,
            TextColor activeColor) {
        boolean active = current == target;
        return bracketText(label, active ? activeColor : INACTIVE, active)
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    p.showDialog(buildManageDialog(p, target, null));
                }));
    }

    private Component storeTabText(Player owner) {
        return bracketText("팜 상점", ACTIVE_AQUA, true)
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    aud.closeDialog();
                    manager.getShop().openShop(p);
                }));
    }

    private Component farmSpawnText(Player owner) {
        return bracketText("팜 스폰설정", NamedTextColor.YELLOW, true)
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    boolean ok = manager.setIslandSpawn(p);
                    p.showDialog(buildManageDialog(p, ManageTab.ONLINE_USERS,
                            ok ? "팜 스폰이 현재 위치로 설정되었습니다."
                                    : "본인 팜의 현재 넓이와 높이 안에서만 스폰을 설정할 수 있습니다."));
                }));
    }

    private Component playerNameText(String name) {
        return Component.text("§7『§f§l" + name + "§7』");
    }

    private Component actionText(String text, TextColor color, java.util.function.Consumer<Player> action) {
        return bracketText(text, color, true)
                .clickEvent(ClickEvent.callback(aud -> {
                    if (aud instanceof Player p)
                        action.accept(p);
                }));
    }

    private Component togglePermText(Player owner, UUID target, int curPerm, int bit, String onText, String offText) {
        boolean on = (curPerm & bit) != 0;
        String label = on ? onText : offText;
        return bracketText(label, on ? ACTIVE_GREEN : INACTIVE, on)
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    UUID o = owner.getUniqueId();
                    int permNow = store.getWhitelistPerm(o, target);
                    if (permNow < 0)
                        return;
                    int next = (permNow & bit) != 0 ? (permNow & ~bit) : (permNow | bit);
                    store.setWhitelistPerm(o, target, next);
                    p.showDialog(buildManageDialog(p, ManageTab.WHITELIST, null));
                }));
    }

    private Component toggleChestText(Player owner, UUID target, int curPerm) {
        boolean all = (curPerm & PERM_CHEST_ALL) != 0;
        String label = all ? "모든상자" : "본인상자만";
        return bracketText(label, all ? ACTIVE_GREEN : INACTIVE, all)
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    UUID o = owner.getUniqueId();
                    int permNow = store.getWhitelistPerm(o, target);
                    if (permNow < 0)
                        return;
                    int next = (permNow & PERM_CHEST_ALL) != 0 ? (permNow & ~PERM_CHEST_ALL)
                            : (permNow | PERM_CHEST_ALL);
                    store.setWhitelistPerm(o, target, next);
                    p.showDialog(buildManageDialog(p, ManageTab.WHITELIST, null));
                }));
    }

    private Component bracketText(String text, TextColor color, boolean bold) {
        Component c = Component.text("[" + text + "]", color);
        return bold ? c.decorate(TextDecoration.BOLD) : c.decoration(TextDecoration.BOLD, false);
    }

    private int normalizeVisibility(int raw) {
        if (raw == 1)
            return VIS_WL_ALWAYS;
        if (raw == 3)
            return VIS_PUBLIC_ALWAYS;
        if (raw == 2)
            return VIS_WL_ALWAYS;
        if (raw == 4)
            return VIS_PUBLIC_ALWAYS;
        return VIS_PRIVATE;
    }

    private void kickToOwnIsland(UUID islandOwner, UUID target, Player kicker) {
        Player t = Bukkit.getPlayer(target);
        if (t == null)
            return;

        if (kicker == null || !kicker.isOnline())
            return;
        if (!kicker.getUniqueId().equals(islandOwner))
            return;

        if (t.getWorld() == null || !manager.isIslandWorld(t.getWorld()))
            return;

        UUID targetIslandOwner = manager.getIslandOwnerAt(t.getLocation());
        if (!islandOwner.equals(targetIslandOwner))
            return;

        UUID targetOwnIsland = t.getUniqueId();

        // 내 섬 생성/플랫폼 보장은 teleportToIsland 내부에서 처리됨
        boolean ok = manager.teleportToIsland(t, targetOwnIsland);

        if (!ok) {
            manager.teleportToMainWorld(t);
            t.sendMessage("§c섬에서 추방되었습니다. §7내 팜 이동에 실패하여 메인월드로 이동했습니다.");
            return;
        }

        t.sendMessage("§c섬에서 추방되었습니다. §7내 팜으로 이동되었습니다.");
    }

    public void openOtherIslands(Player viewer) {
        viewer.showDialog(buildOtherIslandsDialog(viewer));
    }

    private Dialog buildOtherIslandsDialog(Player viewer) {
        UUID me = viewer.getUniqueId();

        ensureOtherIslandListCacheReady();

        Component title = Component.text("다른 유저 섬 목록", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD);

        if (!islandListCacheReady) {
            List<Component> loadingLines = new ArrayList<>();
            loadingLines.add(Component.text("§e팜 목록 캐시를 준비 중입니다."));
            loadingLines.add(Component.text("§7잠시 후 다시 열어주세요."));

            ActionButton closeBtn = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                    .width(120)
                    .build();

            return Dialog.create(b -> b.empty()
                    .base(DialogBase.builder(title)
                            .pause(false)
                            .afterAction(DialogBase.DialogAfterAction.NONE)
                            .canCloseWithEscape(true)
                            .body(List.of(DialogBody
                                    .plainMessage(Component.join(JoinConfiguration.newlines(), loadingLines), 300)))
                            .build())
                    .type(DialogType.notice(closeBtn)));
        }

        Set<UUID> blockedByOwners = blacklistIslandOwnersByViewer.getOrDefault(me, Collections.emptySet());

        List<UUID> whitelistOwners = new ArrayList<>(
                whitelistIslandOwnersByViewer.getOrDefault(me, Collections.emptySet()));
        whitelistOwners.removeIf(owner -> owner == null || owner.equals(me) || blockedByOwners.contains(owner));
        Collections.shuffle(whitelistOwners, ThreadLocalRandom.current());

        List<UUID> publicOwners = new ArrayList<>(publicIslandOwners);
        publicOwners.removeIf(owner -> owner == null || owner.equals(me) || blockedByOwners.contains(owner));
        Collections.shuffle(publicOwners, ThreadLocalRandom.current());

        List<Component> lines = new ArrayList<>();

        lines.add(Component.text("§b§l[ 나를 화이트리스트에 등록한 팜 ]"));
        lines.add(Component.empty());

        if (whitelistOwners.isEmpty()) {
            lines.add(Component.text("§8표시할 팜이 없습니다."));
        } else {
            for (UUID owner : whitelistOwners) {
                String ownerName = displayName(owner);
                lines.add(Component.empty()
                        .append(Component.text("§f" + ownerName + "의 팜  "))
                        .append(visitText(viewer, owner, true)));
            }
        }

        lines.add(Component.empty());
        lines.add(Component.empty());
        lines.add(Component.text("§a§l[ 모두에게 공개한 팜 목록 ]"));
        lines.add(Component.empty());

        if (publicOwners.isEmpty()) {
            lines.add(Component.text("§8표시할 팜이 없습니다."));
        } else {
            for (UUID owner : publicOwners) {
                String ownerName = displayName(owner);
                lines.add(Component.empty()
                        .append(Component.text("§f" + ownerName + "의 섬  "))
                        .append(visitText(viewer, owner, true)));
            }
        }

        Component body = Component.join(JoinConfiguration.newlines(), lines);

        ActionButton closeBtn = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .width(120)
                .build();

        return Dialog.create(b -> b.empty()
                .base(DialogBase.builder(title)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(body, 300)))
                        .build())
                .type(DialogType.notice(closeBtn)));
    }

    private void ensureOtherIslandListCacheReady() {
        if (islandListCacheReady) {
            return;
        }

        rebuildOtherIslandListCacheAsync();
    }

    public void rebuildOtherIslandListCache() {
        rebuildOtherIslandListCacheAsync();
    }

    public void rebuildOtherIslandListCacheAsync() {
        Plugin plugin = manager.getPlugin();
        if (plugin == null) {
            return;
        }

        if (!islandListCacheBuilding.compareAndSet(false, true)) {
            return;
        }

        makeInactivePublicIslandsPrivate();

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            Set<UUID> nextPublicIslandOwners = ConcurrentHashMap.newKeySet();
            Map<UUID, Set<UUID>> nextWhitelistIslandOwnersByViewer = new ConcurrentHashMap<>();
            Map<UUID, Set<UUID>> nextBlacklistIslandOwnersByViewer = new ConcurrentHashMap<>();

            try {
                for (UUID owner : store.getAllOwners()) {
                    if (owner == null) {
                        continue;
                    }

                    int mode = normalizeVisibility(store.getVisibility(owner));
                    if (mode == VIS_PUBLIC_ALWAYS) {
                        nextPublicIslandOwners.add(owner);
                    } else if (mode == VIS_WL_ALWAYS) {
                        Map<UUID, Integer> whitelist = store.getWhitelistAll(owner);
                        if (whitelist != null) {
                            for (UUID target : whitelist.keySet()) {
                                addOwnerToIndex(nextWhitelistIslandOwnersByViewer, target, owner);
                            }
                        }
                    }

                    Set<UUID> blacklist = store.getBlacklistAll(owner);
                    if (blacklist != null) {
                        for (UUID target : blacklist) {
                            addOwnerToIndex(nextBlacklistIslandOwnersByViewer, target, owner);
                        }
                    }
                }

                publicIslandOwners.clear();
                publicIslandOwners.addAll(nextPublicIslandOwners);

                whitelistIslandOwnersByViewer.clear();
                whitelistIslandOwnersByViewer.putAll(nextWhitelistIslandOwnersByViewer);

                blacklistIslandOwnersByViewer.clear();
                blacklistIslandOwnersByViewer.putAll(nextBlacklistIslandOwnersByViewer);

                islandListCacheReady = true;
            } catch (Throwable t) {
                islandListCacheReady = false;

                plugin.getLogger().warning("[IslandDialogUI] 다른 유저 팜 목록 캐시 비동기 구축 실패: " + t.getMessage());
            } finally {
                islandListCacheBuilding.set(false);
            }
        });
    }

    private void makeInactivePublicIslandsPrivate() {
        long now = System.currentTimeMillis();
        int changed = 0;

        for (UUID owner : store.getAllOwners()) {
            if (owner == null) {
                continue;
            }

            if (normalizeVisibility(store.getVisibility(owner)) != VIS_PUBLIC_ALWAYS) {
                continue;
            }

            Player online = Bukkit.getPlayer(owner);
            if (online != null && online.isOnline()) {
                continue;
            }

            OfflinePlayer offline = Bukkit.getOfflinePlayer(owner);
            long lastPlayed = offline.getLastPlayed();
            if (lastPlayed <= 0L) {
                continue;
            }

            if (now - lastPlayed >= PUBLIC_ISLAND_INACTIVE_PRIVATE_MS) {
                store.setVisibility(owner, VIS_PRIVATE);
                changed++;
            }
        }

        if (changed > 0) {
            publicIslandOwners.clear();
            islandListCacheReady = false;
            manager.getPlugin().getLogger().info("[IslandDialogUI] 7일 이상 미접속 공개 팜 " + changed + "개를 비공개로 전환했습니다.");
        }
    }

    private void cacheVisibilityChanged(UUID owner, int rawMode) {
        if (owner == null) {
            return;
        }

        ensureOtherIslandListCacheReady();

        int mode = normalizeVisibility(rawMode);

        publicIslandOwners.remove(owner);
        removeOwnerFromIndex(whitelistIslandOwnersByViewer, owner);

        if (mode == VIS_PUBLIC_ALWAYS) {
            publicIslandOwners.add(owner);
            return;
        }

        if (mode == VIS_WL_ALWAYS) {
            Map<UUID, Integer> whitelist = store.getWhitelistAll(owner);
            if (whitelist == null) {
                return;
            }

            for (UUID target : whitelist.keySet()) {
                addOwnerToIndex(whitelistIslandOwnersByViewer, target, owner);
            }
        }
    }

    private void cacheWhitelistAdd(UUID owner, UUID target) {
        if (owner == null || target == null) {
            return;
        }

        ensureOtherIslandListCacheReady();

        if (normalizeVisibility(store.getVisibility(owner)) == VIS_WL_ALWAYS) {
            addOwnerToIndex(whitelistIslandOwnersByViewer, target, owner);
        }
    }

    private void cacheWhitelistRemove(UUID owner, UUID target) {
        if (owner == null || target == null) {
            return;
        }

        ensureOtherIslandListCacheReady();
        removeOwnerFromViewerIndex(whitelistIslandOwnersByViewer, target, owner);
    }

    private void cacheBlacklistAdd(UUID owner, UUID target) {
        if (owner == null || target == null) {
            return;
        }

        ensureOtherIslandListCacheReady();
        addOwnerToIndex(blacklistIslandOwnersByViewer, target, owner);
    }

    private void cacheBlacklistRemove(UUID owner, UUID target) {
        if (owner == null || target == null) {
            return;
        }

        ensureOtherIslandListCacheReady();
        removeOwnerFromViewerIndex(blacklistIslandOwnersByViewer, target, owner);
    }

    private void addOwnerToIndex(Map<UUID, Set<UUID>> index, UUID viewer, UUID owner) {
        if (index == null || viewer == null || owner == null) {
            return;
        }

        index.computeIfAbsent(viewer, ignored -> ConcurrentHashMap.newKeySet()).add(owner);
    }

    private void removeOwnerFromViewerIndex(Map<UUID, Set<UUID>> index, UUID viewer, UUID owner) {
        if (index == null || viewer == null || owner == null) {
            return;
        }

        Set<UUID> owners = index.get(viewer);
        if (owners == null) {
            return;
        }

        owners.remove(owner);
        if (owners.isEmpty()) {
            index.remove(viewer);
        }
    }

    private void removeOwnerFromIndex(Map<UUID, Set<UUID>> index, UUID owner) {
        if (index == null || owner == null) {
            return;
        }

        index.entrySet().removeIf(entry -> {
            Set<UUID> owners = entry.getValue();
            if (owners == null) {
                return true;
            }

            owners.remove(owner);
            return owners.isEmpty();
        });
    }

    private Component visitText(Player viewer, UUID owner, boolean enabled) {
        if (!enabled) {
            return Component.text("§8[입장 불가]");
        }

        return Component.text("§e§l[입장]")
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    aud.closeDialog();
                    teleportToIslandWithMiningExitDelay(p, owner);
                }));
    }

    private ActionButton visitBtn(Player viewer, UUID owner, boolean enabled) {
        if (!enabled) {
            return ActionButton.builder(Component.text("입장 불가", NamedTextColor.DARK_GRAY))
                    .action(null).width(120).build();
        }

        return ActionButton.builder(Component.text("입장", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    aud.closeDialog();
                    teleportToIslandWithMiningExitDelay(p, owner);
                })))
                .width(120)
                .build();
    }

    private void teleportToIslandWithMiningExitDelay(Player player, UUID owner) {
        if (player == null || owner == null)
            return;

        if (RPG_Server.getInstance().getMiningWorldManager() != null
                && RPG_Server.getInstance().getMiningWorldManager().isMiningWorld(player.getWorld())
                && RPG_Server.getInstance().getTeleportDelayManager() != null) {
            RPG_Server.getInstance().getTeleportDelayManager().start(
                    player,
                    "팜",
                    () -> manager.teleportToIsland(player, owner));
            return;
        }

        manager.teleportToIsland(player, owner);
    }

    private ActionButton blank() {
        return ActionButton.builder(Component.text(" "))
                .action(null)
                .width(1)
                .build();
    }

    private UUID resolveUuidByName(String rawName) {
        if (rawName == null)
            return null;
        String name = rawName.trim();
        if (name.isEmpty())
            return null;

        PlayerInfoManager p = pim();
        if (p == null)
            return null;

        UUID direct = p.getUuidByCustomNickname(name);
        if (direct != null)
            return direct;

        String target = normalizeNickname(name);
        for (UUID uuid : p.getYml().getAllUuids()) {
            String custom = p.getCustomNickname(uuid);
            if (normalizeNickname(custom).equals(target))
                return uuid;
        }
        for (Player online : Bukkit.getOnlinePlayers()) {
            String custom = p.getCustomNickname(online);
            if (normalizeNickname(custom).equals(target))
                return online.getUniqueId();
        }

        return null;
    }

    private String normalizeNickname(String text) {
        String stripped = stripLegacyColors(text);
        return stripped == null ? "" : stripped.trim().toLowerCase(Locale.ROOT);
    }

    private String stripLegacyColors(String text) {
        if (text == null)
            return null;

        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c == '§' || c == '&') && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(i + 1));
                if ((code >= '0' && code <= '9') || (code >= 'a' && code <= 'f') || code == 'k' || code == 'l'
                        || code == 'm' || code == 'n' || code == 'o' || code == 'r') {
                    i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    private String readInputString(Object responseView, String key) {
        if (responseView == null || key == null)
            return null;

        Object v = tryInvoke(responseView, "string", new Class[] { String.class }, new Object[] { key });
        if (v == null)
            v = tryInvoke(responseView, "getString", new Class[] { String.class }, new Object[] { key });
        if (v == null)
            v = tryInvoke(responseView, "text", new Class[] { String.class }, new Object[] { key });
        if (v == null)
            v = tryInvoke(responseView, "getText", new Class[] { String.class }, new Object[] { key });

        if (v == null)
            return null;
        if (v instanceof String s)
            return s;

        if (v instanceof Optional<?> opt) {
            Object ov = opt.orElse(null);
            if (ov instanceof String s)
                return s;
            if (ov != null) {
                Object vv = tryInvoke(ov, "value", new Class[] {}, new Object[] {});
                if (vv instanceof String s2)
                    return s2;
            }
            return null;
        }

        Object vv = tryInvoke(v, "value", new Class[] {}, new Object[] {});
        if (vv instanceof String s)
            return s;

        return null;
    }

    private Object tryInvoke(Object target, String method, Class<?>[] sig, Object[] args) {
        try {
            Method m = target.getClass().getMethod(method, sig);
            return m.invoke(target, args);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private List<Player> getOnlinePlayersInOwnerIsland(UUID owner) {
        List<Player> list = new ArrayList<>();
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (p == null || p.getWorld() == null)
                continue;
            if (!manager.isIslandWorld(p.getWorld()))
                continue;

            UUID at = manager.getIslandOwnerAt(p.getLocation());
            if (owner.equals(at))
                list.add(p);
        }
        return list;
    }

    private PlayerInfoManager pim() {
        if (cachedPim != null)
            return cachedPim;

        Plugin pl = manager.getPlugin();
        if (pl == null)
            return null;

        try {
            Method m = pl.getClass().getMethod("getPlayerInfoManager");
            Object r = m.invoke(pl);
            if (r instanceof PlayerInfoManager p) {
                cachedPim = p;
                return p;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public void updateDisplayNameCache(UUID uuid, String displayName) {
        if (uuid == null) {
            return;
        }

        if (displayName == null || displayName.isBlank()) {
            refreshDisplayNameCache(uuid);
            return;
        }

        displayNameCache.put(uuid, displayName);
    }

    public void refreshDisplayNameCache(UUID uuid) {
        if (uuid == null) {
            return;
        }

        displayNameCache.put(uuid, loadDisplayName(uuid));
    }

    public void invalidateDisplayNameCache(UUID uuid) {
        if (uuid == null) {
            return;
        }

        displayNameCache.remove(uuid);
    }

    private String displayName(UUID uuid) {
        if (uuid == null) {
            return "Unknown";
        }

        String cached = displayNameCache.get(uuid);
        if (cached != null) {
            return cached;
        }

        String name = loadDisplayName(uuid);
        displayNameCache.put(uuid, name);
        return name;
    }

    private String displayName(Player player) {
        if (player == null) {
            return "Unknown";
        }

        String name = loadDisplayName(player);
        displayNameCache.put(player.getUniqueId(), name);
        return name;
    }

    private String loadDisplayName(UUID uuid) {
        if (uuid == null) {
            return "Unknown";
        }

        String name = null;

        PlayerInfoManager p = pim();
        if (p != null) {
            String dn = p.getDisplayNickname(uuid);
            if (dn != null && !dn.isBlank()) {
                name = dn;
            }
        }

        if (name == null || name.isBlank()) {
            OfflinePlayer op = Bukkit.getOfflinePlayer(uuid);
            name = op.getName() != null ? op.getName() : uuid.toString();
        }

        return name;
    }

    private String loadDisplayName(Player player) {
        if (player == null) {
            return "Unknown";
        }

        String name = null;

        PlayerInfoManager p = pim();
        if (p != null) {
            String dn = p.getDisplayNickname(player);
            if (dn != null && !dn.isBlank()) {
                name = dn;
            }
        }

        if (name == null || name.isBlank()) {
            name = player.getName();
        }

        return name;
    }

}
