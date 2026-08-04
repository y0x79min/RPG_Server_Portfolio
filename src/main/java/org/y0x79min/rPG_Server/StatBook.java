package org.y0x79min.rPG_Server;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.y0x79min.rPG_Server.boss.BossRegionType;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.y0x79min.rPG_Server.enhanced.SpecialEnchant;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class StatBook {

    private final PlayerStateManager stateManager;
    private final AchievementManager achievementManager;

    private static final TextColor INACTIVE = NamedTextColor.GRAY;
    private static final TextColor ACTIVE_STATS = NamedTextColor.YELLOW;
    private static final TextColor ACTIVE_SOUL = TextColor.fromHexString("#8B4513");
    private static final TextColor ACTIVE_BIOME = NamedTextColor.AQUA;
    private static final TextColor ACTIVE_ACH = NamedTextColor.GREEN;
    private static final DateTimeFormatter ACH_TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .withZone(ZoneId.of("UTC"));
    private static final int ACH_PAGE_SIZE = 10;

    public StatBook(PlayerStateManager stateManager,
            AchievementManager achievementManager) {
        this.stateManager = stateManager;
        this.achievementManager = achievementManager;
    }

    private enum Tab {
        STATS, SOUL, BIOME, ACH_DONE, ACH_TODO,
        SKILL_GACHA_C, SKILL_GACHA_B, SKILL_GACHA_A, SKILL_GACHA_S,
        SKILL_SWORD_1, SKILL_SWORD_2,
        SKILL_BOW_1, SKILL_BOW_2,
        SKILL_WAND_1, SKILL_WAND_2,
        SKILL_SPEAR_1, SKILL_SPEAR_2,
        SKILL_MACE_1, SKILL_MACE_2,
        SKILL_SHIELD_1, SKILL_SHIELD_2,
        PET_C, PET_B, PET_A, PET_S, PET_SS,
        ABILITY, ITEMS
    }

    public void open(Player player) {
        open(player, Tab.STATS, 0);
    }

    public void openBossSoul(Player player) {
        open(player, Tab.SOUL, 0);
    }

    public void openAchievement(Player player) {
        open(player, Tab.ACH_DONE, 0);
    }

    public void openAchievementDone(Player player) {
        open(player, Tab.ACH_DONE, 0);
    }

    public void openAchievementTodo(Player player) {
        open(player, Tab.ACH_TODO, 0);
    }

    private void open(Player player, Tab tab, int achPage) {
        PlayerState state = stateManager.getState(player.getUniqueId());
        if (state == null)
            return;

        player.showDialog(createDialog(player, state, tab, achPage));
    }

    public void openOtherPlayer(Player viewer, Player target) {
        openOtherPlayer(viewer, target, Tab.STATS, 0);
    }

    public void openOtherPlayer(Player viewer, UUID targetUuid) {
        if (viewer == null || targetUuid == null)
            return;

        Player onlineTarget = org.bukkit.Bukkit.getPlayer(targetUuid);
        if (onlineTarget != null && onlineTarget.isOnline()) {
            openOtherPlayer(viewer, onlineTarget);
            return;
        }

        PlayerState targetState = RPG_Server.getInstance().getPlayerStateManager().getYmlManager()
                .loadOrCreate(targetUuid);
        if (targetState == null)
            return;

        viewer.showDialog(createOfflineOtherPlayerDialog(viewer, targetUuid, getShownPlayerName(targetUuid),
                targetState, Tab.STATS, 0));
    }

    private void openOtherPlayer(Player viewer, Player target, Tab tab, int achPage) {
        if (viewer == null || target == null)
            return;
        if (!viewer.isOnline() || !target.isOnline())
            return;

        PlayerState targetState = stateManager.getState(target.getUniqueId());
        if (targetState == null)
            return;

        // 상대방 정보 보기에서는 미달성 업적 탭 금지
        if (tab == Tab.ACH_TODO) {
            tab = Tab.ACH_DONE;
        }

        viewer.showDialog(createOtherPlayerDialog(viewer, target, targetState, tab, achPage));
    }

    private String getShownPlayerName(Player player) {
        if (player == null)
            return "Unknown";

        try {
            PlayerInfoManager playerInfoManager = RPG_Server.getInstance().getPlayerInfoManager();
            if (playerInfoManager != null) {
                String custom = playerInfoManager.getCustomNickname(player);
                if (custom != null && !custom.trim().isEmpty()) {
                    return custom.trim();
                }
            }
        } catch (Exception ignored) {
        }

        return player.getName();
    }

    private String getShownPlayerName(UUID uuid) {
        if (uuid == null)
            return "Unknown";

        try {
            PlayerInfoManager playerInfoManager = RPG_Server.getInstance().getPlayerInfoManager();
            if (playerInfoManager != null) {
                String custom = playerInfoManager.getCustomNickname(uuid);
                if (custom != null && !custom.trim().isEmpty())
                    return custom.trim();
                String real = playerInfoManager.getRealNickname(uuid);
                if (real != null && !real.trim().isEmpty())
                    return real.trim();
            }
        } catch (Exception ignored) {
        }

        return uuid.toString();
    }

    private Dialog createOfflineOtherPlayerDialog(Player viewer, UUID targetUuid, String targetName,
            PlayerState targetState, Tab tab, int achPage) {
        Component title = Component.text("[" + targetName + "] 정보", NamedTextColor.WHITE)
                .decorate(TextDecoration.BOLD);

        Component content = switch (tab) {
            case STATS -> buildStatsBody(targetState);
            case SOUL -> buildSoulBody(targetState);
            case BIOME -> buildBiomeBody(targetState);
            case ACH_DONE, ACH_TODO -> buildAchievementBody(targetState);
            case SKILL_GACHA_C, SKILL_GACHA_B, SKILL_GACHA_A, SKILL_GACHA_S,
                    SKILL_SWORD_1, SKILL_SWORD_2, SKILL_BOW_1, SKILL_BOW_2,
                    SKILL_WAND_1, SKILL_WAND_2, SKILL_SPEAR_1, SKILL_SPEAR_2,
                    SKILL_MACE_1, SKILL_MACE_2, SKILL_SHIELD_1, SKILL_SHIELD_2 ->
                buildOfflineSkillProfileBody(viewer, targetUuid, targetName, targetState, tab);
            case PET_C, PET_B, PET_A, PET_S, PET_SS ->
                buildOfflinePetProfileBody(viewer, targetUuid, targetName, targetState, tab);
            case ABILITY -> buildAbilityProfileBody(targetState);
            case ITEMS -> Component.text("오프라인 플레이어의 인벤토리는 확인할 수 없습니다.", NamedTextColor.GRAY);
        };

        Component body = Component.empty()
                .append(buildOfflineOtherPlayerTopTabs(viewer, targetUuid, targetName, targetState, tab))
                .append(Component.newline()).append(Component.newline())
                .append(content);

        ActionButton closeBtn = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> audience.closeDialog())))
                .width(60)
                .build();

        var base = io.papermc.paper.registry.data.dialog.DialogBase.builder(title)
                .pause(false)
                .afterAction(io.papermc.paper.registry.data.dialog.DialogBase.DialogAfterAction.NONE)
                .body(List.of(DialogBody.plainMessage(body, 500)))
                .build();

        ActionButton chatBlockBtn = offlineBlockToggleButton(viewer, targetUuid, targetName, true, targetState);
        ActionButton tradeBlockBtn = offlineBlockToggleButton(viewer, targetUuid, targetName, false, targetState);

        if (tab == Tab.ACH_DONE || tab == Tab.ACH_TODO) {
            List<ActionButton> buttons = buildOfflineOtherPlayerAchievementButtons(viewer, targetUuid, targetName,
                    targetState, achPage);
            buttons.add(chatBlockBtn);
            buttons.add(tradeBlockBtn);
            buttons.add(closeBtn);
            return Dialog.create(builder -> builder.empty()
                    .base(base)
                    .type(DialogType.multiAction(buttons, null, achievementButtonColumns(tab))));
        }

        return Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(chatBlockBtn, tradeBlockBtn, closeBtn), null, 2)));
    }

    private Component buildOfflineOtherPlayerTopTabs(Player viewer, UUID targetUuid, String targetName,
            PlayerState targetState, Tab current) {
        return Component.empty()
                .append(offlineOtherPlayerTabText(viewer, targetUuid, targetName, targetState, "스탯", Tab.STATS,
                        current))
                .append(Component.text("   "))
                .append(offlineOtherPlayerTabText(viewer, targetUuid, targetName, targetState, "보스 스탯", Tab.SOUL,
                        current))
                .append(Component.text("   "))
                .append(offlineOtherPlayerTabText(viewer, targetUuid, targetName, targetState, "바이옴", Tab.BIOME,
                        current))
                .append(Component.text("   "))
                .append(offlineOtherPlayerTabText(viewer, targetUuid, targetName, targetState, "달성 업적", Tab.ACH_DONE,
                        current))
                .append(Component.text("   "))
                .append(offlineOtherPlayerTabText(viewer, targetUuid, targetName, targetState, "스킬", Tab.SKILL_GACHA_C,
                        current))
                .append(Component.text("   "))
                .append(offlineOtherPlayerTabText(viewer, targetUuid, targetName, targetState, "펫", Tab.PET_C, current))
                .append(Component.text("   "))
                .append(offlineOtherPlayerTabText(viewer, targetUuid, targetName, targetState, "어빌리티", Tab.ABILITY,
                        current))
                .append(Component.text("   "))
                .append(offlineOtherPlayerTabText(viewer, targetUuid, targetName, targetState, "아이템", Tab.ITEMS,
                        current));
    }

    private Component offlineOtherPlayerTabText(Player viewer, UUID targetUuid, String targetName,
            PlayerState targetState, String label, Tab targetTab, Tab current) {
        TextColor color = switch (targetTab) {
            case STATS -> (current == Tab.STATS) ? ACTIVE_STATS : INACTIVE;
            case SOUL -> (current == Tab.SOUL) ? ACTIVE_SOUL : INACTIVE;
            case BIOME -> (current == Tab.BIOME) ? ACTIVE_BIOME : INACTIVE;
            case ACH_DONE, ACH_TODO -> (current == targetTab) ? ACTIVE_ACH : INACTIVE;
            case SKILL_GACHA_C, SKILL_GACHA_B, SKILL_GACHA_A, SKILL_GACHA_S,
                    SKILL_SWORD_1, SKILL_SWORD_2, SKILL_BOW_1, SKILL_BOW_2,
                    SKILL_WAND_1, SKILL_WAND_2, SKILL_SPEAR_1, SKILL_SPEAR_2,
                    SKILL_MACE_1, SKILL_MACE_2, SKILL_SHIELD_1, SKILL_SHIELD_2 ->
                isSkillTab(current) ? NamedTextColor.LIGHT_PURPLE : INACTIVE;
            case PET_C, PET_B, PET_A, PET_S, PET_SS -> isPetTab(current) ? NamedTextColor.AQUA : INACTIVE;
            case ABILITY -> (current == Tab.ABILITY) ? NamedTextColor.DARK_AQUA : INACTIVE;
            case ITEMS -> (current == Tab.ITEMS) ? NamedTextColor.GOLD : INACTIVE;
        };

        return Component.text("[ " + label + " ]", color)
                .decorate(TextDecoration.BOLD)
                .clickEvent(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        p.showDialog(
                                createOfflineOtherPlayerDialog(p, targetUuid, targetName, targetState, targetTab, 0));
                    }
                }));
    }

    private ActionButton offlineBlockToggleButton(Player viewer, UUID targetUuid, String targetName, boolean chatBlock,
            PlayerState targetState) {
        PlayerState viewerState = stateManager.getState(viewer.getUniqueId());
        boolean blocked = viewerState != null && (chatBlock
                ? viewerState.isChatBlocked(targetUuid)
                : viewerState.isTradeBlocked(targetUuid));

        String label = (chatBlock ? "채팅" : "교환") + (blocked ? " 차단 해제" : " 차단");
        NamedTextColor color = blocked ? NamedTextColor.YELLOW : NamedTextColor.RED;

        return ActionButton.builder(Component.text(label, color).decorate(TextDecoration.BOLD))
                .tooltip(hoverText(targetName + "님의 " + (chatBlock ? "채팅" : "교환") + "을 "
                        + (blocked ? "차단 해제합니다." : "차단합니다.")))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player p))
                        return;

                    PlayerState state = stateManager.getState(p.getUniqueId());
                    if (state == null)
                        return;

                    if (chatBlock) {
                        if (state.isChatBlocked(targetUuid))
                            state.removeChatBlock(targetUuid);
                        else if (state.getChatBlockedUuids().size() >= 20) {
                            p.sendMessage("§c채팅 차단은 최대 20명까지 가능합니다.");
                            return;
                        } else
                            state.addChatBlock(targetUuid);
                    } else {
                        if (state.isTradeBlocked(targetUuid))
                            state.removeTradeBlock(targetUuid);
                        else if (state.getTradeBlockedUuids().size() >= 20) {
                            p.sendMessage("§c교환 차단은 최대 20명까지 가능합니다.");
                            return;
                        } else
                            state.addTradeBlock(targetUuid);
                    }

                    RPG_Server.getInstance().getPlayerStateManager().getYmlManager().save(p, state);
                    p.showDialog(createOfflineOtherPlayerDialog(p, targetUuid, targetName, targetState, Tab.STATS, 0));
                })))
                .width(70)
                .build();
    }

    private List<ActionButton> buildOfflineOtherPlayerAchievementButtons(Player viewer, UUID targetUuid,
            String targetName, PlayerState targetState, int achPage) {
        List<ActionButton> out = new ArrayList<>();

        List<AchievementManager.AchievementDefinition> list = new ArrayList<>();
        for (String id : targetState.getAchievementIds()) {
            AchievementManager.AchievementDefinition def = achievementManager.getAchievementDefinition(id);
            if (def != null)
                list.add(def);
        }
        list.sort(Comparator
                .comparingLong(a -> targetState.getAchievementAchievedAt().getOrDefault(a.getId(), Long.MAX_VALUE)));

        int totalPages = Math.max(1, (int) Math.ceil(list.size() / (double) ACH_PAGE_SIZE));
        int maxPage = totalPages - 1;
        int page = Math.max(0, Math.min(achPage, maxPage));

        int from = Math.min(list.size(), page * ACH_PAGE_SIZE);
        int to = Math.min(list.size(), from + ACH_PAGE_SIZE);
        List<AchievementManager.AchievementDefinition> pageList = list.subList(from, to);

        out.add(infoButton("§f§l" + (page + 1) + "페이지", targetName + "님의 달성 업적 목록", 80));
        out.add(offlineOtherPlayerPageMoveButton("이전 페이지", page > 0, targetUuid, targetName, targetState, page - 1));
        out.add(offlineOtherPlayerPageMoveButton("다음 페이지", page < maxPage, targetUuid, targetName, targetState,
                page + 1));

        if (list.isEmpty()) {
            out.add(infoButton("없음", "달성 업적이 없습니다.", 180));
            out.add(spacerButton());
            out.add(spacerButton());
            return out;
        }

        for (AchievementManager.AchievementDefinition def : pageList) {
            addOtherPlayerCompletedRow(out, targetState, def);
        }

        return out;
    }

    private ActionButton offlineOtherPlayerPageMoveButton(String label, boolean enabled, UUID targetUuid,
            String targetName, PlayerState targetState, int targetPage) {
        if (!enabled) {
            return ActionButton.builder(Component.text(label, NamedTextColor.DARK_GRAY))
                    .tooltip(hoverText("이동할 페이지가 없습니다."))
                    .action(null)
                    .width(80)
                    .build();
        }

        return ActionButton.builder(Component.text(label, NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                .tooltip(hoverText(label + " 페이지로 이동"))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player viewer) {
                        viewer.showDialog(createOfflineOtherPlayerDialog(viewer, targetUuid, targetName, targetState,
                                Tab.ACH_DONE, targetPage));
                    }
                })))
                .width(60)
                .build();
    }

    private Dialog createOtherPlayerDialog(Player viewer, Player target, PlayerState targetState, Tab tab,
            int achPage) {

        Component title = Component.text("[" + getShownPlayerName(target) + "] 정보", NamedTextColor.WHITE)
                .decorate(TextDecoration.BOLD);

        Component tabs = buildOtherPlayerTopTabs(viewer, target, tab);

        Component content = switch (tab) {
            case STATS -> buildStatsBody(targetState);
            case SOUL -> buildSoulBody(targetState);
            case BIOME -> buildBiomeBody(targetState);
            case ACH_DONE, ACH_TODO -> buildAchievementBody(targetState);
            case SKILL_GACHA_C, SKILL_GACHA_B, SKILL_GACHA_A, SKILL_GACHA_S,
                    SKILL_SWORD_1, SKILL_SWORD_2, SKILL_BOW_1, SKILL_BOW_2,
                    SKILL_WAND_1, SKILL_WAND_2, SKILL_SPEAR_1, SKILL_SPEAR_2,
                    SKILL_MACE_1, SKILL_MACE_2, SKILL_SHIELD_1, SKILL_SHIELD_2 ->
                buildOtherSkillProfileBody(viewer, target, targetState, tab);
            case PET_C, PET_B, PET_A, PET_S, PET_SS -> buildOtherPetProfileBody(viewer, target, targetState, tab);
            case ABILITY -> buildAbilityProfileBody(targetState);
            case ITEMS -> Component.text("착용 장비와 강화 아이템을 확인합니다.", NamedTextColor.GRAY);
        };

        Component body = Component.empty()
                .append(tabs)
                .append(Component.newline()).append(Component.newline())
                .append(content);
        List<DialogBody> dialogBody = isItemTab(tab)
                ? buildItemProfileBodies(tabs, target)
                : List.of(DialogBody.plainMessage(body, 500));

        ActionButton closeBtn = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> audience.closeDialog())))
                .width(120)
                .build();

        var base = io.papermc.paper.registry.data.dialog.DialogBase.builder(title)
                .pause(false)
                .afterAction(io.papermc.paper.registry.data.dialog.DialogBase.DialogAfterAction.NONE)
                .body(dialogBody)
                .build();

        ActionButton tradeBtn = ActionButton
                .builder(Component.text("교환", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .tooltip(hoverText("상대에게 교환을 신청합니다."))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player p))
                        return;

                    if (!target.isOnline()) {
                        p.sendMessage("§c상대 플레이어가 접속 중이 아닙니다.");
                        return;
                    }

                    RPG_Server.getInstance().getTradeManager().requestTrade(p, target);
                })))
                .width(120)
                .build();
        ActionButton chatBlockBtn = blockToggleButton(viewer, target, true);
        ActionButton tradeBlockBtn = blockToggleButton(viewer, target, false);
        if (tab == Tab.ACH_DONE || tab == Tab.ACH_TODO) {
            List<ActionButton> achButtons = buildOtherPlayerAchievementButtons(viewer, target, targetState, achPage);

            achButtons.add(tradeBtn);
            achButtons.add(chatBlockBtn);
            achButtons.add(tradeBlockBtn);
            achButtons.add(closeBtn);

            return Dialog.create(builder -> builder.empty()
                    .base(base)
                    .type(DialogType.multiAction(achButtons, null, achievementButtonColumns(tab))));
        }

        return Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(tradeBtn, chatBlockBtn, tradeBlockBtn, closeBtn), null, 4)));
    }

    private ActionButton blockToggleButton(Player viewer, Player target, boolean chatBlock) {
        PlayerState viewerState = stateManager.getState(viewer.getUniqueId());
        boolean blocked = viewerState != null && (chatBlock
                ? viewerState.isChatBlocked(target.getUniqueId())
                : viewerState.isTradeBlocked(target.getUniqueId()));

        String label = (chatBlock ? "채팅" : "교환") + (blocked ? " 차단 해제" : " 차단");
        NamedTextColor color = blocked ? NamedTextColor.YELLOW : NamedTextColor.RED;

        return ActionButton.builder(Component.text(label, color).decorate(TextDecoration.BOLD))
                .tooltip(hoverText(getShownPlayerName(target) + "님의 " + (chatBlock ? "채팅" : "교환") + "을 "
                        + (blocked ? "차단 해제합니다." : "차단합니다.")))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player p))
                        return;
                    if (!p.getUniqueId().equals(viewer.getUniqueId()))
                        return;

                    PlayerState state = stateManager.getState(p.getUniqueId());
                    if (state == null)
                        return;

                    if (chatBlock) {
                        if (state.isChatBlocked(target.getUniqueId()))
                            state.removeChatBlock(target.getUniqueId());
                        else if (state.getChatBlockedUuids().size() >= 20) {
                            p.sendMessage("§c채팅 차단은 최대 20명까지 가능합니다.");
                            return;
                        } else
                            state.addChatBlock(target.getUniqueId());
                    } else {
                        if (state.isTradeBlocked(target.getUniqueId()))
                            state.removeTradeBlock(target.getUniqueId());
                        else if (state.getTradeBlockedUuids().size() >= 20) {
                            p.sendMessage("§c교환 차단은 최대 20명까지 가능합니다.");
                            return;
                        } else
                            state.addTradeBlock(target.getUniqueId());
                    }

                    RPG_Server.getInstance().getPlayerStateManager().getYmlManager().save(p, state);
                    PlayerState liveTargetState = stateManager.getState(target.getUniqueId());
                    if (liveTargetState != null) {
                        p.showDialog(createOtherPlayerDialog(p, target, liveTargetState, Tab.STATS, 0));
                    }
                })))
                .width(70)
                .build();
    }

    private Component buildOtherPlayerTopTabs(Player viewer, Player target, Tab current) {
        return Component.empty()
                .append(otherPlayerTabText(viewer, target, "스탯", Tab.STATS, current))
                .append(Component.text("   "))
                .append(otherPlayerTabText(viewer, target, "보스 영혼", Tab.SOUL, current))
                .append(Component.text("   "))
                .append(otherPlayerTabText(viewer, target, "바이옴", Tab.BIOME, current))
                .append(Component.text("   "))
                .append(otherPlayerTabText(viewer, target, "달성 업적", Tab.ACH_DONE, current))
                .append(Component.text("   "))
                .append(otherPlayerTabText(viewer, target, "스킬", Tab.SKILL_GACHA_C, current))
                .append(Component.text("   "))
                .append(otherPlayerTabText(viewer, target, "펫", Tab.PET_C, current))
                .append(Component.text("   "))
                .append(otherPlayerTabText(viewer, target, "어빌리티", Tab.ABILITY, current))
                .append(Component.text("   "))
                .append(otherPlayerTabText(viewer, target, "아이템", Tab.ITEMS, current));
    }

    private Component otherPlayerTabText(Player viewer, Player target, String label, Tab targetTab, Tab current) {
        TextColor color = switch (targetTab) {
            case STATS -> (current == Tab.STATS) ? ACTIVE_STATS : INACTIVE;
            case SOUL -> (current == Tab.SOUL) ? ACTIVE_SOUL : INACTIVE;
            case BIOME -> (current == Tab.BIOME) ? ACTIVE_BIOME : INACTIVE;
            case ACH_DONE, ACH_TODO -> (current == targetTab) ? ACTIVE_ACH : INACTIVE;
            case SKILL_GACHA_C, SKILL_GACHA_B, SKILL_GACHA_A, SKILL_GACHA_S,
                    SKILL_SWORD_1, SKILL_SWORD_2, SKILL_BOW_1, SKILL_BOW_2,
                    SKILL_WAND_1, SKILL_WAND_2, SKILL_SPEAR_1, SKILL_SPEAR_2,
                    SKILL_MACE_1, SKILL_MACE_2, SKILL_SHIELD_1, SKILL_SHIELD_2 ->
                isSkillTab(current) ? NamedTextColor.LIGHT_PURPLE : INACTIVE;
            case PET_C, PET_B, PET_A, PET_S, PET_SS -> isPetTab(current) ? NamedTextColor.AQUA : INACTIVE;
            case ABILITY -> (current == Tab.ABILITY) ? NamedTextColor.DARK_AQUA : INACTIVE;
            case ITEMS -> (current == Tab.ITEMS) ? NamedTextColor.GOLD : INACTIVE;
        };

        return Component.text("[ " + label + " ]", color)
                .decorate(TextDecoration.BOLD)
                .clickEvent(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player p))
                        return;
                    if (!target.isOnline()) {
                        p.sendMessage("§c상대 플레이어가 접속 중이 아닙니다.");
                        return;
                    }

                    PlayerState st = stateManager.getState(target.getUniqueId());
                    if (st == null)
                        return;

                    p.showDialog(createOtherPlayerDialog(p, target, st, targetTab, 0));
                }));
    }

    private List<ActionButton> buildOtherPlayerAchievementButtons(Player viewer, Player target, PlayerState targetState,
            int achPage) {
        List<ActionButton> out = new ArrayList<>();

        List<AchievementManager.AchievementDefinition> list = achievementManager.getCompletedAchievements(target);
        list.sort(Comparator
                .comparingLong(a -> targetState.getAchievementAchievedAt().getOrDefault(a.getId(), Long.MAX_VALUE)));

        int totalPages = Math.max(1, (int) Math.ceil(list.size() / (double) ACH_PAGE_SIZE));
        int maxPage = totalPages - 1;
        int page = Math.max(0, Math.min(achPage, maxPage));

        int from = Math.min(list.size(), page * ACH_PAGE_SIZE);
        int to = Math.min(list.size(), from + ACH_PAGE_SIZE);
        List<AchievementManager.AchievementDefinition> pageList = list.subList(from, to);

        out.add(infoButton("§f§l" + (page + 1) + "페이지", target.getName() + "님의 달성 업적 목록", 80));
        out.add(otherPlayerPageMoveButton("이전 페이지", page > 0, target, page - 1));
        out.add(otherPlayerPageMoveButton("다음 페이지", page < maxPage, target, page + 1));

        if (list.isEmpty()) {
            out.add(infoButton("없음", "달성 업적이 없습니다.", 180));
            out.add(spacerButton());
            out.add(spacerButton());
            return out;
        }

        for (AchievementManager.AchievementDefinition def : pageList) {
            addOtherPlayerCompletedRow(out, targetState, def);
        }

        return out;
    }

    private void addOtherPlayerCompletedRow(List<ActionButton> out,
            PlayerState targetState,
            AchievementManager.AchievementDefinition def) {

        String ownedEffect = achievementManager.buildOwnedEffectLore(def);
        String equipEffect = achievementManager.buildEquipEffectLore(def);
        String date = formatAchievedAt(targetState.getAchievementAchievedAt().getOrDefault(def.getId(), 0L));
        boolean equipped = def.getId().equals(targetState.getEquippedAchievementId());

        out.add(ActionButton.builder(Component.text(def.getName(), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .tooltip(completedAchievementTooltip(date,
                        "업적 이름: " + def.getName(),
                        "상태: 달성",
                        ownedEffect,
                        equipEffect))
                .action(null)
                .width(180)
                .build());

        out.add(ActionButton.builder(Component.text(def.getDescription(), NamedTextColor.WHITE))
                .tooltip(completedAchievementTooltip(date,
                        "업적 설명",
                        def.getDescription(),
                        ownedEffect,
                        equipEffect))
                .action(null)
                .width(220)
                .build());

        // 상대방 정보 보기에서는 장착하기 / 장착불가능 생략
        // 장착 중인 업적만 표시하고 클릭 이벤트 없음
        if (equipped) {
            out.add(ActionButton.builder(Component.text("장착 중", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                    .tooltip(completedAchievementTooltip(date,
                            "상대방이 현재 장착 중인 업적입니다.",
                            ownedEffect,
                            equipEffect))
                    .action(null)
                    .width(120)
                    .build());
        } else {
            out.add(ActionButton.builder(Component.text(" "))
                    .tooltip(null)
                    .action(null)
                    .width(1)
                    .build());
        }
    }

    private ActionButton otherPlayerPageMoveButton(String label, boolean enabled, Player target, int targetPage) {
        if (!enabled) {
            return ActionButton.builder(Component.text(label, NamedTextColor.DARK_GRAY))
                    .tooltip(hoverText("이동할 페이지가 없습니다."))
                    .action(null)
                    .width(80)
                    .build();
        }

        return ActionButton.builder(Component.text(label, NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                .tooltip(hoverText(label + " 페이지로 이동"))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player viewer))
                        return;

                    if (!target.isOnline()) {
                        viewer.sendMessage("§c상대 플레이어가 접속 중이 아닙니다.");
                        return;
                    }

                    PlayerState st = stateManager.getState(target.getUniqueId());
                    if (st != null) {
                        viewer.showDialog(createOtherPlayerDialog(viewer, target, st, Tab.ACH_DONE, targetPage));
                    }
                })))
                .width(120)
                .build();
    }

    private Dialog createDialog(Player player, PlayerState state, Tab tab, int achPage) {

        Component title = Component.text("[" + getShownPlayerName(player) + "] 정보", NamedTextColor.WHITE)
                .decorate(TextDecoration.BOLD);

        Component tabs = buildTopTabs(player, tab);

        Component content = switch (tab) {
            case STATS -> buildStatsBody(state);
            case SOUL -> buildSoulBody(state);
            case BIOME -> buildBiomeBody(state);
            case ACH_DONE, ACH_TODO -> buildAchievementBody(state);
            case SKILL_GACHA_C, SKILL_GACHA_B, SKILL_GACHA_A, SKILL_GACHA_S,
                    SKILL_SWORD_1, SKILL_SWORD_2, SKILL_BOW_1, SKILL_BOW_2,
                    SKILL_WAND_1, SKILL_WAND_2, SKILL_SPEAR_1, SKILL_SPEAR_2,
                    SKILL_MACE_1, SKILL_MACE_2, SKILL_SHIELD_1, SKILL_SHIELD_2 ->
                buildSkillProfileBody(player, state, tab);
            case PET_C, PET_B, PET_A, PET_S, PET_SS -> buildPetProfileBody(player, state, tab);
            case ABILITY -> buildAbilityProfileBody(state);
            case ITEMS -> Component.text("착용 장비와 강화 아이템을 확인합니다.", NamedTextColor.GRAY);
        };

        Component body = Component.empty()
                .append(tabs)
                .append(Component.newline()).append(Component.newline())
                .append(content);
        List<DialogBody> dialogBody = isItemTab(tab)
                ? buildItemProfileBodies(tabs, player)
                : List.of(DialogBody.plainMessage(body, 500));

        ActionButton closeBtn = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> audience.closeDialog())))
                .width(120)
                .build();

        var base = io.papermc.paper.registry.data.dialog.DialogBase.builder(title)
                .pause(false)
                .afterAction(io.papermc.paper.registry.data.dialog.DialogBase.DialogAfterAction.NONE)
                .body(dialogBody)
                .build();

        if (tab == Tab.ACH_DONE || tab == Tab.ACH_TODO) {
            List<ActionButton> achButtons = buildAchievementButtons(player, state, tab, achPage);
            return Dialog.create(builder -> builder.empty()
                    .base(base)
                    .type(DialogType.multiAction(achButtons, closeBtn, achievementButtonColumns(tab))));
        }

        return Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.notice(closeBtn)));
    }

    private Component buildTopTabs(Player player, Tab current) {
        return Component.empty()
                .append(tabText(player, "스탯", Tab.STATS, current))
                .append(Component.text("   "))
                .append(tabText(player, "보스 스탯", Tab.SOUL, current))
                .append(Component.text("   "))
                .append(tabText(player, "바이옴", Tab.BIOME, current))
                .append(Component.text("   "))
                .append(tabText(player, "달성 업적", Tab.ACH_DONE, current))
                .append(Component.text("   "))
                .append(tabText(player, "미달성 업적", Tab.ACH_TODO, current))
                .append(Component.text("   "))
                .append(tabText(player, "스킬", Tab.SKILL_GACHA_C, current))
                .append(Component.text("   "))
                .append(tabText(player, "펫", Tab.PET_C, current))
                .append(Component.text("   "))
                .append(tabText(player, "어빌리티", Tab.ABILITY, current))
                .append(Component.text("   "))
                .append(tabText(player, "아이템", Tab.ITEMS, current));
    }

    private Component tabText(Player player, String label, Tab target, Tab current) {
        TextColor color = switch (target) {
            case STATS -> (current == Tab.STATS) ? ACTIVE_STATS : INACTIVE;
            case SOUL -> (current == Tab.SOUL) ? ACTIVE_SOUL : INACTIVE;
            case BIOME -> (current == Tab.BIOME) ? ACTIVE_BIOME : INACTIVE;
            case ACH_DONE, ACH_TODO -> (current == target) ? ACTIVE_ACH : INACTIVE;
            case SKILL_GACHA_C, SKILL_GACHA_B, SKILL_GACHA_A, SKILL_GACHA_S,
                    SKILL_SWORD_1, SKILL_SWORD_2, SKILL_BOW_1, SKILL_BOW_2,
                    SKILL_WAND_1, SKILL_WAND_2, SKILL_SPEAR_1, SKILL_SPEAR_2,
                    SKILL_MACE_1, SKILL_MACE_2, SKILL_SHIELD_1, SKILL_SHIELD_2 ->
                isSkillTab(current) ? NamedTextColor.LIGHT_PURPLE : INACTIVE;
            case PET_C, PET_B, PET_A, PET_S, PET_SS -> isPetTab(current) ? NamedTextColor.AQUA : INACTIVE;
            case ABILITY -> (current == Tab.ABILITY) ? NamedTextColor.DARK_AQUA : INACTIVE;
            case ITEMS -> (current == Tab.ITEMS) ? NamedTextColor.GOLD : INACTIVE;
        };

        return Component.text("[ " + label + " ]", color)
                .decorate(TextDecoration.BOLD)
                .clickEvent(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        PlayerState st = stateManager.getState(p.getUniqueId());
                        if (st == null)
                            return;
                        p.showDialog(createDialog(p, st, target, 0));
                    }
                }));
    }

    private Component buildSkillProfileBody(Player viewer, PlayerState state, Tab tab) {
        return buildSkillSubTabs(targetTab -> {
            PlayerState latest = stateManager.getState(viewer.getUniqueId());
            if (latest != null)
                viewer.showDialog(createDialog(viewer, latest, targetTab, 0));
        }, tab)
                .append(Component.newline()).append(Component.newline())
                .append(skillProfileContent(state, tab));
    }

    private Component buildOtherSkillProfileBody(Player viewer, Player target, PlayerState state, Tab tab) {
        return buildSkillSubTabs(targetTab -> {
            if (!target.isOnline()) {
                viewer.sendMessage("§c상대 플레이어가 접속 중이 아닙니다.");
                return;
            }
            PlayerState latest = stateManager.getState(target.getUniqueId());
            if (latest != null)
                viewer.showDialog(createOtherPlayerDialog(viewer, target, latest, targetTab, 0));
        }, tab)
                .append(Component.newline()).append(Component.newline())
                .append(skillProfileContent(state, tab));
    }

    private Component buildOfflineSkillProfileBody(Player viewer, UUID targetUuid, String targetName, PlayerState state,
            Tab tab) {
        return buildSkillSubTabs(targetTab -> viewer
                .showDialog(createOfflineOtherPlayerDialog(viewer, targetUuid, targetName, state, targetTab, 0)), tab)
                .append(Component.newline()).append(Component.newline())
                .append(skillProfileContent(state, tab));
    }

    private Component skillProfileContent(PlayerState state, Tab tab) {
        return RPG_Server.getInstance().getSkillSystemManager()
                .buildProfileSkillBody(state, skillMainId(tab), skillSubId(tab));
    }

    private Component buildPetProfileBody(Player viewer, PlayerState state, Tab tab) {
        return buildPetSubTabs(targetTab -> {
            PlayerState latest = stateManager.getState(viewer.getUniqueId());
            if (latest != null)
                viewer.showDialog(createDialog(viewer, latest, targetTab, 0));
        }, tab)
                .append(Component.newline()).append(Component.newline())
                .append(petProfileContent(state, tab));
    }

    private Component buildOtherPetProfileBody(Player viewer, Player target, PlayerState state, Tab tab) {
        return buildPetSubTabs(targetTab -> {
            if (!target.isOnline()) {
                viewer.sendMessage("§c상대 플레이어가 접속 중이 아닙니다.");
                return;
            }
            PlayerState latest = stateManager.getState(target.getUniqueId());
            if (latest != null)
                viewer.showDialog(createOtherPlayerDialog(viewer, target, latest, targetTab, 0));
        }, tab)
                .append(Component.newline()).append(Component.newline())
                .append(petProfileContent(state, tab));
    }

    private Component buildOfflinePetProfileBody(Player viewer, UUID targetUuid, String targetName, PlayerState state,
            Tab tab) {
        return buildPetSubTabs(targetTab -> viewer
                .showDialog(createOfflineOtherPlayerDialog(viewer, targetUuid, targetName, state, targetTab, 0)), tab)
                .append(Component.newline()).append(Component.newline())
                .append(petProfileContent(state, tab));
    }

    private Component petProfileContent(PlayerState state, Tab tab) {
        return RPG_Server.getInstance().getPetSystemManager().buildProfilePetBody(state, petGradeId(tab));
    }

    private Component buildSkillSubTabs(ProfileTabOpener opener, Tab current) {
        Component top = Component.empty()
                .append(profileTopNav(ProfileViewManager.skillMainLabel("gacha"), skillTopDefault("gacha"), current,
                        opener))
                .append(Component.text("  "))
                .append(profileTopNav(ProfileViewManager.skillMainLabel("sword"), skillTopDefault("sword"), current,
                        opener))
                .append(Component.text("  "))
                .append(profileTopNav(ProfileViewManager.skillMainLabel("bow"), skillTopDefault("bow"), current,
                        opener))
                .append(Component.text("  "))
                .append(profileTopNav(ProfileViewManager.skillMainLabel("wand"), skillTopDefault("wand"), current,
                        opener))
                .append(Component.text("  "))
                .append(profileTopNav(ProfileViewManager.skillMainLabel("spear"), skillTopDefault("spear"), current,
                        opener))
                .append(Component.text("  "))
                .append(profileTopNav(ProfileViewManager.skillMainLabel("mace"), skillTopDefault("mace"), current,
                        opener))
                .append(Component.text("  "))
                .append(profileTopNav(ProfileViewManager.skillMainLabel("shield"), skillTopDefault("shield"), current,
                        opener));

        Component sub = Component.empty();
        if (isGachaSkillTab(current)) {
            sub = sub.append(profileNav(ProfileViewManager.skillGradeLabel("C"), Tab.SKILL_GACHA_C, current, opener))
                    .append(Component.text(" "))
                    .append(profileNav(ProfileViewManager.skillGradeLabel("B"), Tab.SKILL_GACHA_B, current, opener))
                    .append(Component.text(" "))
                    .append(profileNav(ProfileViewManager.skillGradeLabel("A"), Tab.SKILL_GACHA_A, current, opener))
                    .append(Component.text(" "))
                    .append(profileNav(ProfileViewManager.skillGradeLabel("S"), Tab.SKILL_GACHA_S, current, opener));
        } else {
            sub = sub
                    .append(profileNav(ProfileViewManager.skillTierLabel("first"),
                            skillTierTab(skillMainId(current), "first"), current, opener))
                    .append(Component.text(" "))
                    .append(profileNav(ProfileViewManager.skillTierLabel("second"),
                            skillTierTab(skillMainId(current), "second"), current, opener));
        }
        return top.append(Component.newline()).append(sub);
    }

    private Component buildPetSubTabs(ProfileTabOpener opener, Tab current) {
        return Component.empty()
                .append(profileNav(ProfileViewManager.petGradeLabel("C"), Tab.PET_C, current, opener))
                .append(Component.text(" "))
                .append(profileNav(ProfileViewManager.petGradeLabel("B"), Tab.PET_B, current, opener))
                .append(Component.text(" "))
                .append(profileNav(ProfileViewManager.petGradeLabel("A"), Tab.PET_A, current, opener))
                .append(Component.text(" "))
                .append(profileNav(ProfileViewManager.petGradeLabel("S"), Tab.PET_S, current, opener))
                .append(Component.text(" "))
                .append(profileNav(ProfileViewManager.petGradeLabel("SS"), Tab.PET_SS, current, opener));
    }

    private Component profileTopNav(String label, Tab target, Tab current, ProfileTabOpener opener) {
        boolean selected = isSkillTab(target) && isSkillTab(current)
                && skillMainId(target).equals(skillMainId(current));
        return Component.text("[ " + label + " ]", selected ? NamedTextColor.YELLOW : NamedTextColor.GRAY)
                .decorate(TextDecoration.BOLD)
                .clickEvent(ClickEvent.callback(audience -> opener.open(target)));
    }

    private Component profileNav(String label, Tab target, Tab current, ProfileTabOpener opener) {
        boolean selected = target == current;
        return Component.text("[ " + label + " ]", selected ? NamedTextColor.YELLOW : NamedTextColor.GRAY)
                .decorate(TextDecoration.BOLD)
                .clickEvent(ClickEvent.callback(audience -> opener.open(target)));
    }

    private boolean sameProfileGroupSelected(Tab target, Tab current) {
        if (target == current)
            return true;
        if (isSkillTab(target) && isSkillTab(current)) {
            return target == skillTopDefault(skillMainId(target))
                    && skillMainId(target).equals(skillMainId(current));
        }
        return false;
    }

    private Component buildAbilityProfileBody(PlayerState state) {
        int level = state.getAbilityLevel();
        String need = level >= 6 ? "MAX" : String.valueOf(AbilityManager.requiredExp(level));
        List<Component> lines = new ArrayList<>();
        lines.add(Component.text("어빌리티 Lv." + level + " ", NamedTextColor.DARK_AQUA)
                .decorate(TextDecoration.BOLD)
                .append(Component.text("[" + state.getAbilityExp() + "/" + need + "]", NamedTextColor.GRAY)));
        lines.add(Component.text("-------------------------", NamedTextColor.DARK_GRAY));

        List<PlayerState.AbilityLine> abilityLines = new ArrayList<>(state.getAbilityLines());
        abilityLines.removeIf(line -> line == null || line.getStatId().isBlank());
        abilityLines.sort(Comparator
                .comparing((PlayerState.AbilityLine line) -> {
                    SpecialEnchant.EStat stat = abilityStatById(line.getStatId());
                    return stat == null ? "" : stat.ko;
                })
                .thenComparing(PlayerState.AbilityLine::getValue, Comparator.reverseOrder())
                .thenComparing(PlayerState.AbilityLine::getChance, Comparator.reverseOrder()));

        if (abilityLines.isEmpty()) {
            lines.add(Component.text("아직 어빌리티가 없습니다.", NamedTextColor.GRAY));
        } else {
            for (PlayerState.AbilityLine line : abilityLines) {
                SpecialEnchant.EStat stat = abilityStatById(line.getStatId());
                String statName = stat == null ? line.getStatId() : stat.ko;
                String suffix = stat != null && stat.percent ? "%" : "";
                double displayLevel = abilityDisplayLevel(line);
                TextColor valueColor = abilityProfileColor(displayLevel, state.getAbilityLevel());
                String levelText = displayLevel % 1.0 == 0.0
                        ? String.valueOf((int) displayLevel)
                        : String.format(java.util.Locale.US, "%.1f", displayLevel);
                Component levelNumber = Component.text(levelText, valueColor);
                Component value = Component.text("+" + fmt2(line.getValue()) + suffix, valueColor);
                if (displayLevel >= state.getAbilityLevel()) {
                    levelNumber = levelNumber.decorate(TextDecoration.BOLD);
                    value = value.decorate(TextDecoration.BOLD);
                }
                Component levelPart = Component.text("[Lv ", NamedTextColor.GRAY)
                        .append(levelNumber)
                        .append(Component.text("] ", NamedTextColor.GRAY));
                Component row = levelPart
                        .append(Component.text(statName + " ", NamedTextColor.WHITE))
                        .append(value);
                if (line.isLocked()) {
                    row = row.append(Component.text(" [잠금]", NamedTextColor.GRAY));
                }
                lines.add(row);
            }
        }
        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private double abilityDisplayLevel(PlayerState.AbilityLine line) {
        if (line == null)
            return 0.0;
        return line.getLevel() + (line.getChance() >= 3 ? 0.5 : 0.0);
    }

    private TextColor abilityProfileColor(double displayLevel, int currentLevel) {
        if (displayLevel > currentLevel)
            return NamedTextColor.GREEN;
        if (displayLevel < currentLevel)
            return NamedTextColor.YELLOW;
        return NamedTextColor.WHITE;
    }

    private List<DialogBody> buildItemProfileBodies(Component tabs, Player target) {
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(tabs, 500));
        body.add(DialogBody.plainMessage(Component.text("착용 중인 보호구", NamedTextColor.GOLD).decorate(TextDecoration.BOLD),
                500));

        PlayerInventory inv = target.getInventory();
        addItemBody(body, inv.getHelmet(), "머리");
        addItemBody(body, inv.getChestplate(), "갑옷");
        addItemBody(body, inv.getLeggings(), "하의");
        addItemBody(body, inv.getBoots(), "신발");

        body.add(DialogBody.plainMessage(Component.empty(), 500));
        body.add(DialogBody
                .plainMessage(Component.text("인벤토리 강화 아이템", NamedTextColor.GOLD).decorate(TextDecoration.BOLD), 500));

        boolean found = false;
        for (ItemStack item : inv.getStorageContents()) {
            if (!isProfileEnhancedItem(item))
                continue;
            body.add(DialogBody.item(item.clone()).build());
            found = true;
        }
        if (!found) {
            body.add(DialogBody.plainMessage(Component.text("강화 태그가 붙은 아이템이 없습니다.", NamedTextColor.GRAY), 500));
        }
        return body;
    }

    private void addItemBody(List<DialogBody> body, ItemStack item, String emptyLabel) {
        if (item == null || item.getType() == Material.AIR) {
            body.add(DialogBody.plainMessage(Component.text(emptyLabel + ": 비어 있음", NamedTextColor.DARK_GRAY), 500));
            return;
        }
        body.add(DialogBody.item(item.clone()).build());
    }

    private boolean isProfileEnhancedItem(ItemStack item) {
        return item != null && item.getType() != Material.AIR && EnhanceInfo.hasEnhanceData(item);
    }

    private boolean isItemTab(Tab tab) {
        return tab == Tab.ITEMS;
    }

    private boolean isSkillTab(Tab tab) {
        return switch (tab) {
            case SKILL_GACHA_C, SKILL_GACHA_B, SKILL_GACHA_A, SKILL_GACHA_S,
                    SKILL_SWORD_1, SKILL_SWORD_2, SKILL_BOW_1, SKILL_BOW_2,
                    SKILL_WAND_1, SKILL_WAND_2, SKILL_SPEAR_1, SKILL_SPEAR_2,
                    SKILL_MACE_1, SKILL_MACE_2, SKILL_SHIELD_1, SKILL_SHIELD_2 ->
                true;
            default -> false;
        };
    }

    private boolean isGachaSkillTab(Tab tab) {
        return switch (tab) {
            case SKILL_GACHA_C, SKILL_GACHA_B, SKILL_GACHA_A, SKILL_GACHA_S -> true;
            default -> false;
        };
    }

    private boolean isPetTab(Tab tab) {
        return switch (tab) {
            case PET_C, PET_B, PET_A, PET_S, PET_SS -> true;
            default -> false;
        };
    }

    private String skillMainId(Tab tab) {
        return switch (tab) {
            case SKILL_SWORD_1, SKILL_SWORD_2 -> "sword";
            case SKILL_BOW_1, SKILL_BOW_2 -> "bow";
            case SKILL_WAND_1, SKILL_WAND_2 -> "wand";
            case SKILL_SPEAR_1, SKILL_SPEAR_2 -> "spear";
            case SKILL_MACE_1, SKILL_MACE_2 -> "mace";
            case SKILL_SHIELD_1, SKILL_SHIELD_2 -> "shield";
            default -> "gacha";
        };
    }

    private String skillSubId(Tab tab) {
        return switch (tab) {
            case SKILL_GACHA_C -> "C";
            case SKILL_GACHA_B -> "B";
            case SKILL_GACHA_A -> "A";
            case SKILL_GACHA_S -> "S";
            case SKILL_SWORD_2, SKILL_BOW_2, SKILL_WAND_2, SKILL_SPEAR_2, SKILL_MACE_2, SKILL_SHIELD_2 -> "second";
            default -> "first";
        };
    }

    private Tab skillTopDefault(String mainId) {
        return switch (mainId) {
            case "sword" -> Tab.SKILL_SWORD_1;
            case "bow" -> Tab.SKILL_BOW_1;
            case "wand" -> Tab.SKILL_WAND_1;
            case "spear" -> Tab.SKILL_SPEAR_1;
            case "mace" -> Tab.SKILL_MACE_1;
            case "shield" -> Tab.SKILL_SHIELD_1;
            default -> Tab.SKILL_GACHA_C;
        };
    }

    private Tab skillTierTab(String mainId, String tierId) {
        boolean second = "second".equals(tierId);
        return switch (mainId) {
            case "sword" -> second ? Tab.SKILL_SWORD_2 : Tab.SKILL_SWORD_1;
            case "bow" -> second ? Tab.SKILL_BOW_2 : Tab.SKILL_BOW_1;
            case "wand" -> second ? Tab.SKILL_WAND_2 : Tab.SKILL_WAND_1;
            case "spear" -> second ? Tab.SKILL_SPEAR_2 : Tab.SKILL_SPEAR_1;
            case "mace" -> second ? Tab.SKILL_MACE_2 : Tab.SKILL_MACE_1;
            case "shield" -> second ? Tab.SKILL_SHIELD_2 : Tab.SKILL_SHIELD_1;
            default -> Tab.SKILL_GACHA_C;
        };
    }

    private String petGradeId(Tab tab) {
        return switch (tab) {
            case PET_B -> "B";
            case PET_A -> "A";
            case PET_S -> "S";
            case PET_SS -> "SS";
            default -> "C";
        };
    }

    private SpecialEnchant.EStat abilityStatById(String id) {
        if (id == null)
            return null;
        for (SpecialEnchant.EStat stat : SpecialEnchant.EStat.values()) {
            if (stat.id.equals(id))
                return stat;
        }
        return null;
    }

    @FunctionalInterface
    private interface ProfileTabOpener {
        void open(Tab targetTab);
    }

    private Component buildStatsBody(PlayerState state) {
        List<Component> lines = new ArrayList<>();

        lines.add(line(
                "§b§l레벨: §f" + state.getLevel() + " §7§o("
                        + String.format(java.util.Locale.US, "%.4f", stateManager.getCurrentExpPercent(state)) + "%)",
                "level"));
        lines.add(line("§b§l경험치:§f " + state.getExp() + " / " + stateManager.getRequiredExp(state.getLevel()), "exp"));
        lines.add(Component.empty());

        double baseAtk = state.getAttack();
        double atkPercent = state.getAttackPercent();
        double minDmg = state.getFinalMinPower();
        double maxDmg = state.getFinalMaxPower();

        lines.add(lineWithHover(
                "§5§l전투력:§f " + state.getDisplayPower(),
                "데미지 범위에서 크리티컬과 각종 추가데미지를 적용한 평균 데미지 입니다."));

        int minDmgInt = (int) Math.round(minDmg);
        int maxDmgInt = (int) Math.round(maxDmg);

        lines.add(lineWithHover(
                "§5§l데미지 범위: §f" + minDmgInt + " ～ " + maxDmgInt,
                "공격력과 공격력 퍼센트를 계산하고 최소 데미지와 최대데미지를 계산한 값입니다"));

        int baseAtkInt = (int) Math.round(baseAtk);
        int atkPercentInt = (int) Math.round(atkPercent);

        int minPctInt = (int) Math.round(state.getMinDamage());
        int maxPctInt = (int) Math.round(state.getMaxDamage());
        double def = state.getDefense();
        double reducePct = (def <= 0) ? 0.0 : (def / (def + 500.0)) * 100.0;

        lines.add(Component.empty());
        lines.add(line("§a§l공격력: §f" + baseAtkInt, "공격시 기본적인 공격력 입니다."));
        lines.add(line("§a§l공격력 퍼센트: §f" + atkPercentInt + "%", "전투력 계산시 공격력에 해당값 비율만큼 처리됩니다."));

        lines.add(Component.empty());
        if (minPctInt > maxPctInt) {
            lines.add(line("§a§l최소 데미지%: §f" + maxPctInt + "(§c" + (maxPctInt - minPctInt) + "§f)%",
                    "데미지 계산에서 최소값 입니다.\n최대 데미지 상한에 의해 감소"));
        } else {
            lines.add(line("§a§l최소 데미지%: §f" + minPctInt + "%", "데미지 계산에서 최소값 입니다."));
        }
        lines.add(line("§a§l최대 데미지%:§f " + maxPctInt + "%", "데미지 계산에서 최대값 입니다."));

        lines.add(Component.empty());
        lines.add(line("§a§l크리티컬 확률: §f" + (int) Math.round(state.getCritChance()) + "%", "critChance"));
        lines.add(line("§a§l크리티컬 데미지: §f" + (int) Math.round(state.getCritDamage()) + "%", "critDamage"));

        lines.add(Component.empty());
        lines.add(line("§a§l일반 공격 데미지: §f" + (int) Math.round(state.getBasicAttackDamage()) + "%",
                "일반 공격을 했을 때 추가되는 데미지 입니다."));
        lines.add(line("§a§l스킬 공격 데미지:§f " + (int) Math.round(state.getSkillAttackDamage()) + "%",
                "스킬 공격을 했을 때 추가되는 데미지 입니다."));
        lines.add(line("§a§l일반 몬스터 데미지: §f" + (int) Math.round(state.getNormalMonsterDamage()) + "%",
                "일반 몬스터를 공격했을 때 추가되는 데미지 입니다."));
        lines.add(line("§a§l보스 몬스터 데미지:§f " + (int) Math.round(state.getBossMonsterDamage()) + "%",
                "보스 몬스터를 공격했을 때 추가되는 데미지 입니다."));
        lines.add(line("§a§l펫 공격 데미지: §f" + fmt1(state.getPetDamagePercent()) + "%",
                "펫 스킬로 계산된 최종 데미지에 적용되는 배율입니다."));

        lines.add(Component.empty());
        lines.add(line("§a§l스킬 쿨타임 감소: §f" + fmt1(state.getSkillCooldownReductionSeconds()) + "초",
                "스킬의 최종 쿨타임에서 해당 시간을 차감합니다.\n최대 10초까지 적용되며, 각 스킬은 최소 1초의 쿨타임을 보장합니다."));

        lines.add(line("§a§l펫 스킬 쿨타임 감소: §f" + fmt1(state.getPetSkillCooldownReduction()) + "%",
                "펫 스킬의 기본 쿨타임을 해당 비율만큼 감소시킵니다."));

        lines.add(Component.empty());
        double minCharge = 0.3 / 1.5 * ((state.getAttackSpeed() - 100) / 100) * 10;
        double maxCharge = 3 / 1.5 * ((state.getAttackSpeed() - 100) / 100) * 10;
        double bowSkillBonus = (state.getAttackSpeed() - 100.0) / 3.0;
        lines.add(line(
                "§a§l공격 속도: §f" + fmt0(state.getAttackSpeed()) + "%",
                "각 무기의 공격 쿨타임을 더 빨리 채웁니다."
                        + "\n활과 쇠뇌는 화살속도에 100%반영됩니다."
                        + "\n활은 차징에 따라 입히는 데미지가 §f§l" + fmt2(minCharge) + "%§f~§f§l" + fmt2(maxCharge) + "%§f배로 적용됩니다."
                        + "\n§7활/쇠뇌 스킬에는 §f§l" + fmt2(bowSkillBonus) + "%§7의 추가데미지"));
        lines.add(
                line("§a§l이동 속도: §f" + (int) Math.round(state.getMoveSpeed()) + "%", "이동속도 입니다.\n최대 200%를 넘을 수 없습니다."));

        lines.add(Component.empty());
        lines.add(line("§a§l회피:§f " + (int) Math.round(state.getEvasion()),
                "몬스터의 명중 보다 높을때 차이값x1% 확률로 공격을 회피합니다.\n 몬스터의 명중보다 낮을때 차이값 만큼 자신의 방어력이 무시됩니다."));
        lines.add(line("§a§l명중: §f" + (int) Math.round(state.getAccuracy()),
                "몬스터의 회피 보다 낮을때 차이값x1% 확률로 몬스터가 회피합니다.\n 몬스터의 회피율보다 높을때 차이값 만큼 몬스터 방어력을 무시합니다. "));
        lines.add(line(
                "§a§l방어력:§f " + fmt1(def),
                "현재 적용되는 받는 데미지 감소율: " + String.format(java.util.Locale.US, "%.1f", reducePct) + "% 감소"));

        lines.add(Component.empty());
        lines.add(line("§a§l최대 체력: §f" + (int) Math.round(state.getMaxHealth()), "최대 체력 값 입니다."));
        lines.add(line("§a§l체력 재생: §f" + (int) Math.round(state.getHpRegen()), "배부름으로 회복되는 체력의 양 입니다."));
        lines.add(line("§a§l최대 마나:§f " + (int) Math.round(state.getMaxMana()), "최대 마나 값 입니다."));
        lines.add(line("§a§l마나 재생: §f" + (int) Math.round(state.getManaRegen()), "배부름으로 회복되는 마나의 양 입니다."));

        lines.add(Component.empty());
        lines.add(line("§a§l경험치 획득량: §f" + (int) Math.round(state.getExpGain()) + "%", "몬스터 처치시 획득하는 경험치 양 입니다."));
        lines.add(line("§a§l골드 획득량: §f" + fmt1(state.getGoldGain()) + "%",
                "모든 골드 수급에 적용됩니다.\n계산된 최종골드의 소수점은 무시됩니다.\n최대 200%를 넘을 수 없습니다."));

        lines.add(Component.empty());
        lines.add(line("§a§l행운: §f" + fmt1(state.getLuck()),
                "행운 1당 아래 보상의 당첨 확률이 0.3%씩 상대 증가합니다."
                        + "\n행운은 최대 100이며, 최대치에서 기존 확률이 30% 증가합니다."
                        + "\n\n§f적용 대상"
                        + "\n§7- 보스 챌린지의 확정 보상이 아닌 보상"
                        + "\n§7- 필드 보스의 의뢰서, 펫 뽑기권, 스킬 뽑기권 및 에너지 드랍"
                        + "\n§7- 필드 보스 영혼의 상급 및 완전체 등급"
                        + "\n§7- 잠수 타격 이벤트의 펫 뽑기권, 스킬 뽑기권 및 에너지"
                        + "\n§7- 몬스터 처치 시 일반 및 고급 보물상자 드랍"
                        + "\n§7- 일반 보물상자의 에너지 및 경험의 비약"
                        + "\n§7- 고급 보물상자의 펫 뽑기권, 스킬 뽑기권, 에너지 및 경험의 비약"
                        + "\n§7- 보물거미의 유니크 등급 등장"
                        + "\n§7- 바이옴 몬스터의 영혼 및 장착 장비 드랍"
                        + "\n§7- 자원 폭죽의 최초 발생"));

        lines.add(Component.empty());
        lines.add(line("§a§l추가 광물 확률: §f" + (int) Math.round(state.getExtraOreChance()) + "%",
                "광물 채광시 §f" + (int) Math.round(state.getExtraOreChance()) + "%§7확률로 광물 §f1~"
                        + (int) Math.round(state.getExtraOreAmountRange())
                        + "§8(반올림 적용)§7개 추가 획득\n적용대상: 석탄, 철, 구리, 금, 다이아, 에메랄드(강화전용), 네더 금, 고대잔해(실제 드랍)"));
        lines.add(line(
                "§a§l추가 광물 개수: §f" + fmt2(state.getExtraOreAmountRange()),
                "광물 채광시 §f" + fmt1(state.getExtraOreChance()) + "%§7확률로 광물 §f1~"
                        + fmt2(state.getExtraOreAmountRange())
                        + "§8(반올림 적용)§7개 추가 획득\n적용대상: 석탄, 철, 구리, 금, 다이아, 에메랄드(강화전용), 네더 금, 고대잔해(실제 드랍)"));

        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private Component line(String text, String hoverVarName) {
        return Component.text(text, NamedTextColor.WHITE)
                .hoverEvent(HoverEvent.showText(Component.text(hoverVarName, NamedTextColor.GRAY)));
    }

    private Component lineWithHover(String text, String hoverText) {
        return Component.text(text, NamedTextColor.WHITE)
                .hoverEvent(HoverEvent.showText(Component.text(hoverText, NamedTextColor.GRAY)));
    }

    private Component buildBiomeBody(PlayerState state) {
        return RPG_Server.getInstance().getBiomeSoulManager().buildProfileBody(state);
    }

    private Component buildSoulBody(PlayerState state) {
        List<Component> lines = new ArrayList<>();

        lines.add(Component.empty());

        Map<String, Integer> values = state.getBossSoulExtraAttack();
        Map<String, String> types = state.getBossSoulStatTypeByRegion();

        boolean netherSectionStarted = false;
        for (BossRegionType t : orderedBossSoulTypes()) {
            if (!netherSectionStarted && isNetherBossSoulType(t)) {
                lines.add(Component.empty());
                netherSectionStarted = true;
            }
            String soulKey = t.name();
            String bossName = t.getBossTitleKo();

            String typeRaw = types.getOrDefault(soulKey, t.getSoulStat().name());
            String typeKo = toSoulStatKo(typeRaw);

            int applied = values.getOrDefault(soulKey, 0);
            double realValue = RPG_Server.getInstance().getBossRegionManager().applySoulFormula(typeRaw, applied);

            String valueText = "§f§l" + String.format("%.1f", realValue);
            if (realValue == 0)
                valueText = "§8" + String.format("%.1f", realValue);

            Component line = Component.empty()
                    .append(Component.text("§8§l『§2§lLv." + applied + "§a§l " + t.getDisplayNameKo() + "§8§l』 ",
                            NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                    .append(Component.text(bossName, isNetherBossSoulType(t) ? NamedTextColor.RED : NamedTextColor.AQUA)
                            .decorate(TextDecoration.BOLD))
                    .append(Component.text(" [", NamedTextColor.DARK_GRAY))
                    .append(Component.text(typeKo, NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                    .append(Component.text("] : ", NamedTextColor.DARK_GRAY))
                    .append(Component.text(valueText, NamedTextColor.WHITE))
                    .hoverEvent(HoverEvent.showText(Component.text(t.getDisplayNameKo(), NamedTextColor.GRAY)));

            lines.add(line);

            if ("공격 속도".equals(typeKo))
                lines.add(Component.empty());
            if ("이동 속도".equals(typeKo))
                lines.add(Component.empty());
        }

        return Component.join(JoinConfiguration.newlines(), lines);
    }

    private String toSoulStatKo(String raw) {
        if (raw == null || raw.isEmpty())
            return "공격력";

        try {
            return BossRegionType.SoulStat.valueOf(raw).ko();
        } catch (IllegalArgumentException ignored) {
        }

        return raw;
    }

    private boolean isNetherBossSoulType(BossRegionType type) {
        return type == BossRegionType.NETHER_FORTRESS
                || type == BossRegionType.BASTION_REMNANT
                || type == BossRegionType.NETHER_FOSSIL
                || type == BossRegionType.RUINED_PORTAL_NETHER;
    }

    private List<BossRegionType> orderedBossSoulTypes() {
        List<BossRegionType> normal = new ArrayList<>();
        List<BossRegionType> nether = new ArrayList<>();
        for (BossRegionType type : BossRegionType.values()) {
            if (isNetherBossSoulType(type)) {
                nether.add(type);
            } else {
                normal.add(type);
            }
        }
        normal.addAll(nether);
        return normal;
    }

    private Component buildAchievementBody(PlayerState state) {
        return Component.text("업적은 아래 버튼 표에서 확인하세요.", NamedTextColor.GRAY);
    }

    private List<ActionButton> buildAchievementButtons(Player player, PlayerState state, Tab tab, int achPage) {
        List<ActionButton> out = new ArrayList<>();

        boolean completedMode = (tab == Tab.ACH_DONE);
        List<AchievementManager.AchievementDefinition> list;
        if (completedMode) {
            list = achievementManager.getCompletedAchievements(player);
            list.sort(Comparator
                    .comparingLong(a -> state.getAchievementAchievedAt().getOrDefault(a.getId(), Long.MAX_VALUE)));
        } else {
            list = achievementManager.getVisibleUncompletedAchievements(player);
        }

        int totalPages = Math.max(1, (int) Math.ceil(list.size() / (double) ACH_PAGE_SIZE));
        int maxPage = totalPages - 1;
        int page = Math.max(0, Math.min(achPage, maxPage));

        int from = Math.min(list.size(), page * ACH_PAGE_SIZE);
        int to = Math.min(list.size(), from + ACH_PAGE_SIZE);
        List<AchievementManager.AchievementDefinition> pageList = list.subList(from, to);

        out.add(infoButton("§f§l" + (page + 1) + "페이지", (completedMode ? "달성 업적" : "미달성 업적") + " 목록 페이지", 80));
        if (!completedMode) {
            out.add(spacerButton());
        }
        out.add(pageMoveButton("이전 페이지", page > 0, tab, page - 1));
        out.add(pageMoveButton("다음 페이지", page < maxPage, tab, page + 1));

        if (list.isEmpty()) {
            out.add(infoButton("없음", completedMode ? "달성 업적이 없습니다." : "표시 가능한 미달성 업적이 없습니다.", 180));
            out.add(spacerButton());
            out.add(spacerButton());
            if (!completedMode) {
                out.add(spacerButton());
            }
        } else {
            for (AchievementManager.AchievementDefinition def : pageList) {
                if (completedMode) {
                    addCompletedRow(out, player, state, def, page, tab);
                } else {
                    addUncompletedRow(out, player, state, def);
                }
            }
        }

        return out;
    }

    private void addCompletedRow(List<ActionButton> out,
            Player player,
            PlayerState state,
            AchievementManager.AchievementDefinition def,
            int achPage,
            Tab tab) {

        String ownedEffect = achievementManager.buildOwnedEffectLore(def);
        String equipEffect = achievementManager.buildEquipEffectLore(def);
        String date = formatAchievedAt(state.getAchievementAchievedAt().getOrDefault(def.getId(), 0L));
        boolean equipped = def.getId().equals(state.getEquippedAchievementId());

        out.add(ActionButton.builder(Component.text(def.getName(), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .tooltip(completedAchievementTooltip(date,
                        "업적 이름: " + def.getName(),
                        "상태: 달성",
                        ownedEffect,
                        equipEffect))
                .action(null)
                .width(180)
                .build());

        out.add(ActionButton.builder(Component.text(def.getDescription(), NamedTextColor.WHITE))
                .tooltip(completedAchievementTooltip(date,
                        "업적 설명",
                        def.getDescription(),
                        ownedEffect,
                        equipEffect))
                .action(null)
                .width(220)
                .build());

        Component fourthButtonName;
        Component fourthTooltip;
        int width = 120;
        if (def.isEquipable()) {
            fourthButtonName = equipped
                    ? Component.text("장착 중", NamedTextColor.GOLD).decorate(TextDecoration.BOLD)
                    : Component.text("장착 하기", NamedTextColor.GRAY);

            fourthTooltip = completedAchievementTooltip(date,
                    equipped ? "클릭 시 장착 해제" : "클릭 시 장착",
                    ownedEffect,
                    equipEffect);
        } else {
            fourthButtonName = Component.text("", NamedTextColor.RED).decorate(TextDecoration.BOLD);

            fourthTooltip = completedAchievementTooltip(date,
                    "장착 불가능한 업적입니다.",
                    ownedEffect);
            width = 1;
        }

        ActionButton.Builder fourthBuilder = ActionButton.builder(fourthButtonName)
                .tooltip(fourthTooltip)
                .width(width);

        if (def.isEquipable()) {
            fourthBuilder.action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                if (!(audience instanceof Player p))
                    return;

                PlayerState latest = stateManager.getState(p.getUniqueId());
                boolean nowEquipped = latest != null && def.getId().equals(latest.getEquippedAchievementId());

                if (nowEquipped) {
                    achievementManager.setEquippedAchievement(p, null);
                    p.sendMessage("§e[업적] §f" + def.getName() + " §e장착 해제!");
                } else {
                    achievementManager.setEquippedAchievement(p, def.getId());
                    p.sendMessage("§a[업적] §f" + def.getName() + " §a장착!");

                    if (achievementManager.plugin.getTutorialManager().getTutorialStep(p) == 1) {
                        achievementManager.plugin.getTutorialManager().setTutorialStep(p, 100);
                        p.sendMessage("§f[§a튜토리얼§f]§e업적 장착 튜토리얼을 완료했습니다. 다음방으로 넘어가 주세요");
                    }
                }

                PlayerState st = stateManager.getState(p.getUniqueId());
                if (st != null)
                    p.showDialog(createDialog(p, st, tab, achPage));
            })));
        } else {
            fourthBuilder.action(null);
        }

        out.add(fourthBuilder.build());
    }

    private void addUncompletedRow(List<ActionButton> out,
            Player player,
            PlayerState state,
            AchievementManager.AchievementDefinition def) {
        int current = achievementManager.getCurrentProgress(player, def.getId());
        int target = def.getTargetValue();
        String progressText = current + " / " + target + " " + def.getProgressLabel();

        String ownedEffect = achievementManager.buildOwnedEffectLore(def);
        String equipEffect = achievementManager.buildEquipEffectLore(def);

        out.add(ActionButton.builder(Component.text(def.getName(), NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .tooltip(hoverText(
                        "업적 이름: " + def.getName(),
                        "상태: 미달성",
                        ownedEffect,
                        equipEffect))
                .action(null)
                .width(180)
                .build());

        out.add(ActionButton.builder(Component.text(def.getDescription(), NamedTextColor.WHITE))
                .tooltip(hoverText(
                        "업적 설명",
                        def.getDescription(),
                        ownedEffect,
                        equipEffect))
                .action(null)
                .width(220)
                .build());

        out.add(ActionButton.builder(Component.text(progressText, NamedTextColor.YELLOW))
                .tooltip(hoverText(
                        "현재 진행도",
                        progressText,
                        ownedEffect,
                        equipEffect))
                .action(null)
                .width(140)
                .build());

        Component fourthText = def.isEquipable()
                ? Component.text("장착가능", NamedTextColor.GREEN).decorate(TextDecoration.BOLD)
                : Component.text("장착불가능", NamedTextColor.RED).decorate(TextDecoration.BOLD);

        out.add(ActionButton.builder(fourthText)
                .tooltip(hoverText(
                        def.isEquipable() ? "장착 가능한 업적입니다." : "장착 불가능한 업적입니다.",
                        "업적 달성 후 확인할 수 있습니다.",
                        ownedEffect,
                        equipEffect))
                .action(null)
                .width(120)
                .build());
    }

    private ActionButton infoButton(String text, String lore, int width) {
        return ActionButton.builder(Component.text(text, NamedTextColor.GRAY))
                .tooltip(hoverText(text, lore))
                .action(null)
                .width(80)
                .build();
    }

    private ActionButton spacerButton() {
        return ActionButton.builder(Component.text(" "))
                .action(null)
                .tooltip(null)
                .width(1)
                .build();
    }

    private ActionButton pageMoveButton(String label, boolean enabled, Tab tab, int targetPage) {
        if (!enabled) {
            return ActionButton.builder(Component.text(label, NamedTextColor.DARK_GRAY))
                    .tooltip(hoverText("이동할 페이지가 없습니다."))
                    .action(null)
                    .width(80)
                    .build();
        }

        return ActionButton.builder(Component.text(label, NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                .tooltip(hoverText(label + " 페이지로 이동"))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player p))
                        return;
                    PlayerState st = stateManager.getState(p.getUniqueId());
                    if (st != null)
                        p.showDialog(createDialog(p, st, tab, targetPage));
                })))
                .width(80)
                .build();
    }

    private Component hoverText(String... lines) {
        Component c = Component.empty();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0)
                c = c.append(Component.newline());
            c = c.append(Component.text(lines[i], NamedTextColor.GRAY));
        }
        return c;
    }

    private Component completedAchievementTooltip(String achievedAt, String... lines) {
        String[] tooltipLines = new String[lines.length + 1];
        System.arraycopy(lines, 0, tooltipLines, 0, lines.length);
        tooltipLines[lines.length] = "업적달성일: " + achievedAt;
        return hoverText(tooltipLines);
    }

    private int achievementButtonColumns(Tab tab) {
        return tab == Tab.ACH_DONE ? 3 : 4;
    }

    private String fmt0(double value) {
        return String.valueOf((int) Math.round(value));
    }

    private String fmt1(double value) {
        return String.format(java.util.Locale.US, "%.1f", value);
    }

    private String fmt2(double value) {
        return String.format(java.util.Locale.US, "%.2f", value);
    }

    private String formatAchievedAt(long epochMs) {
        if (epochMs <= 0)
            return "기록 없음";
        return ACH_TIME_FMT.format(Instant.ofEpochMilli(epochMs));
    }
}
