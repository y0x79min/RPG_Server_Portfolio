package org.y0x79min.rPG_Server;

import com.fren_gor.ultimateAdvancementAPI.UltimateAdvancementAPI;
import com.fren_gor.ultimateAdvancementAPI.advancement.display.AdvancementFrameType;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.ObjectContents;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.y0x79min.rPG_Server.mining.MiningWorldManager;
import org.y0x79min.rPG_Server.mining.MiningWorldManager.MiningWorldType;
import org.y0x79min.rPG_Server.worldtravel.WorldTravelStore;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class AllMenu implements Listener {

    private static final String DISCORD_URL = "https://discord.gg/JMryWd9xhw";
    private static final long MINING_RANDOM_TELEPORT_COOLDOWN_MS = 5L * 60L * 1000L;
    private static final int MINING_RANDOM_TELEPORT_LEVEL_DIFF = 3;
    private static final int MINING_RANDOM_TELEPORT_ATTEMPTS = 160;

    private final RPG_Server plugin;
    private final Map<UUID, Long> miningRandomTeleportUsedAt = new ConcurrentHashMap<>();
    public int buttonSize = 100;
    public int headerbuttonSize = 130;

    public AllMenu(RPG_Server plugin) {
        this.plugin = plugin;
    }

    /**
     * 통합 메뉴 다이얼로그 열기
     */
    public void openMenu(Player player) {
        player.showDialog(createMenuDialog(player));
        plugin.getTutorialManager().completeTutorialStep(player, 0);
    }

    /**
     * 통합 메뉴 다이얼로그 생성
     */
    private Dialog createMenuDialog(Player player) {
        Component title = Component.text("통합 메뉴", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD);

        long money = plugin.getPlayerInfoManager().getMoney(player);
        long cash = plugin.getPlayerInfoManager().getCash(player);
        int energy = plugin.getPlayerInfoManager().getEnergyPoints(player);
        int skillDrawTickets = plugin.getPlayerInfoManager().getSkillDrawTickets(player);
        int combatPower = (int) plugin.getPlayerStateManager().getState(player.getUniqueId()).getDisplayPower();
        int petDrawTickets = plugin.getPlayerInfoManager().getPetDrawTickets(player);
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());

        Component line1 = Component.empty()
                .append(Component.text("§c🗡" + formatComma(combatPower))
                        .hoverEvent(Component.text(
                                "§c§l전투력\n" +
                                        "§7현재 장비, 스탯, 버프 등을 반영한\n" +
                                        "§7캐릭터의 종합 전투 수치입니다.\n" +
                                        "§f현재 전투력: §c" + formatComma(combatPower))));

        Component line2 = Component.empty()
                .append(Component.text("§e💰" + formatComma(money))
                        .hoverEvent(Component.text(
                                "§e§l골드\n" +
                                        "§7게임 플레이로 얻는 기본 재화입니다.\n" +
                                        "§7강화, 거래, 각종 콘텐츠에 사용됩니다.\n" +
                                        "§f보유 골드: §e" + formatComma(money))))
                .append(Component.text(" §f/ "))
                .append(Component.text("§a💵" + formatComma(cash))
                        .hoverEvent(Component.text(
                                "§a§l캐시\n" +
                                        "§7특수 상품이나 편의 기능에 사용하는 재화입니다.\n" +
                                        "§f보유 캐시: §a" + formatComma(cash))));

        Component line3 = Component.empty()
                .append(Component.text("§6⚡" + formatComma(energy))
                        .hoverEvent(Component.text(
                                "§6§l에너지\n" +
                                        "§7장비 특수 강화에 사용하는 재화입니다.\n" +
                                        "§7에너지를 사용해 장비에 추가 능력치를 부여할 수 있습니다.\n" +
                                        "§f보유 에너지: §6" + formatComma(energy))))
                .append(Component.text(" §f/ "))
                .append(Component.text("§d📖" + formatComma(skillDrawTickets))
                        .hoverEvent(Component.text(
                                "§d§l스킬뽑기권\n" +
                                        "§7스킬을 뽑을 때 사용하는 티켓입니다.\n" +
                                        "§7마을에서 뽑기를 진행할 수 있습니다.\n" +
                                        "§f보유 스킬뽑기권: §d" + formatComma(skillDrawTickets))))
                .append(Component.text(" §f/ "))
                .append(Component.text("§9🐤" + formatComma(petDrawTickets))
                        .hoverEvent(Component.text(
                                "§9§l펫뽑기권\n" +
                                        "§7펫을 뽑을 때 사용하는 티켓입니다.\n" +
                                        "§7추후 펫 뽑기 콘텐츠에서 사용할 수 있습니다.\n" +
                                        "§f보유 펫뽑기권: §e" + formatComma(petDrawTickets))));

        Component line4 = dedicatedResourceHeaderLine(state);

        List<ActionButton> buttons = new ArrayList<>();

        buttons.add(createEnhanceStorageButton());
        buttons.add(createHiddenButton());
        buttons.add(createDiscordButton());
        buttons.add(createCashShopButton());

        buttons.add(createHeaderButton("§l[ 스탯 ]"));
        buttons.add(createHeaderButton("§l[ 이동 ]"));
        buttons.add(createHeaderButton("§l[ 관리 ]"));
        buttons.add(createHeaderButton("§l[ 이벤트 ]"));

        buttons.add(createStatsButton("기본 스탯", "스탯북 1페이지 (기본 스탯)"));
        buttons.add(Teleport_MainWorldButton("공원 이동"));
        buttons.add(plugin.getSkillSystemManager().createSkillManageButton());
        buttons.add(Attendance_UI("출석체크"));

        buttons.add(createStatsButton("보스 스탯", "스탯북 2페이지 (보스 스탯)"));
        buttons.add(Teleport_MiningWorldButton("야생 이동"));
        buttons.add(plugin.getPetSystemManager().createPetManageButton());
        buttons.add(plugin.getTreasureEventManager().createOpenButton());

        buttons.add(createStatsButton("달성 업적", "스탯북 업적 탭 (달성 업적)"));
        buttons.add(Teleport_MyIsland("내 팜으로 이동"));
        buttons.add(Island_Manage_UI("내 팜 관리"));
        buttons.add(createVoteEventButton());

        buttons.add(createStatsButton("미달성 업적", "스탯북 업적 탭 (미달성 업적)"));
        buttons.add(Island_LIST_UI("다른 유저 팜 이동"));
        buttons.add(createAbilityManageButton());
        buttons.add(createPromotionalReferralButton());

        buttons.add(createBiomeSoulCatalogButton());
        buttons.add(Tutoworld("튜토리얼 월드 이동"));
        buttons.add(Block_Manage_UI("차단 관리"));
        buttons.add(createHiddenButton());

        buttons.add(createHeaderButton(""));
        buttons.add(createHeaderButton(""));
        buttons.add(createHeaderButton(""));
        buttons.add(createHeaderButton(""));

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(
                                DialogBody.plainMessage(
                                        Component.empty()
                                                .append(line1)
                                                .append(Component.text("\n\n"))
                                                .append(line2)
                                                .append(Component.text("\n\n"))
                                                .append(line3)
                                                .append(Component.text("\n\n"))
                                                .append(line4),
                                        500)))
                        .build())
                .type(DialogType.multiAction(buttons, null, 4)));
    }

    private Component dedicatedResourceHeaderLine(PlayerState state) {
        Component line = Component.empty();
        for (int i = 0; i < DedicatedEnhanceResource.ORDER.size(); i++) {
            EnhanceInfo.Res res = DedicatedEnhanceResource.ORDER.get(i);
            if (i > 0) {
                line = line.append(Component.text(" "));
            }
            line = line.append(DedicatedEnhanceResource.sprite(res))
                    .append(Component.text(formatComma(DedicatedEnhanceResource.get(state, res)),
                            NamedTextColor.WHITE));
        }
        return line.hoverEvent(Component.text(
                "강화 전용 자원으로 교환이나 인벤토리에서 사용 할 수 없고\n자원강화시 우선적으로 사용합니다."));
    }

    private ActionButton createAbilityManageButton() {
        return ActionButton.builder(Component.text("어빌리티 관리", NamedTextColor.DARK_PURPLE))
                .tooltip(Component.text("어빌리티를 확인하고 재설정합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (audience instanceof Player player) {
                                plugin.getAbilityManager().open(player);
                            }
                        })))
                .width(buttonSize)
                .build();
    }

    private ActionButton createBiomeSoulCatalogButton() {
        return ActionButton.builder(Component.text("바이옴 도감", NamedTextColor.YELLOW))
                .tooltip(Component.text("수집한 바이옴 도감과을 확인합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player player) {
                        plugin.getBiomeSoulManager().openCatalog(player);
                    }
                })))
                .width(buttonSize)
                .build();
    }

    private ActionButton createVoteEventButton() {
        return ActionButton.builder(Component.text("추천 이벤트", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .tooltip(Component.text("서버 추천 이벤트를 확인합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (audience instanceof Player player) {
                                player.showDialog(createVoteEventDialog());
                            }
                        })))
                .width(buttonSize)
                .build();
    }

    private Dialog createVoteEventDialog() {
        Component title = Component.text("추천 이벤트", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD);

        Component voteLink = Component.text("[마인 리스트]", NamedTextColor.AQUA)
                .decorate(TextDecoration.BOLD)
                .clickEvent(ClickEvent.openUrl(
                        "https://minelist.kr/servers/17202-%EB%8B%AC%EC%88%B2.%EB%A9%94%EC%9D%B8.%ED%95%9C%EA%B5%AD/votes/new"))
                .hoverEvent(Component.text("클릭하면 추천 사이트가 열립니다.", NamedTextColor.YELLOW));
        Component voteLink2 = Component.text(" [마인 보드]", NamedTextColor.AQUA)
                .decorate(TextDecoration.BOLD)
                .clickEvent(ClickEvent
                        .openUrl("https://www.mineboard.kr/ko/servers/xn-bk1br30a-xn-h32bi4v-xn-3e0b707e/vote"))
                .hoverEvent(Component.text("클릭하면 추천 사이트가 열립니다.", NamedTextColor.YELLOW));
        Component voteLink3 = Component.text(" [마인 스퀘어]", NamedTextColor.AQUA)
                .decorate(TextDecoration.BOLD)
                .clickEvent(ClickEvent
                        .openUrl("https://minesquare.kr/server/eaad30a2-7269-47e1-b715-83dc74dbf46b"))
                .hoverEvent(Component.text("클릭하면 추천 사이트가 열립니다.", NamedTextColor.YELLOW));

        Component body = Component.empty()
                .append(voteLink)
                .append(voteLink2)
                .append(voteLink3)
                .append(Component.text(" §f를 클릭해서 사이트에서\n"))
                .append(Component.text("자신의 §a§l진짜 마인크래프트 닉네임§f을 입력하세요\n\n"))
                .append(Component.text("※ ", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .append(Component.text("이 서버에서 사용하는 커스텀 닉네임이 아닙니다", NamedTextColor.YELLOW)
                        .decorate(TextDecoration.BOLD))
                .append(Component.text(" ※", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .append(Component.text(" \n\n"))
                .append(Component.text("§f각 사이트마다 매일 1회 참여 가능합니다."))
                .append(Component.text(" \n\n"))
                .append(Component.text("§f여러 추천 사이트에 각각 참여할 수 있습니다."))
                .append(Component.text(" \n\n\n"))
                .append(Component.text("§f§l! §e§l보상리스트 §f§l! §7[사이트별 1회 추첨]\n"))
                .append(Component.text("§d스킬뽑기권📖 x2 §7- §f5%\n"))
                .append(Component.text("§9펫뽑기권🐤 x2 §7- §f5%\n"))
                .append(Component.text("§d스킬뽑기권📖 x1 §7- §f10%\n"))
                .append(Component.text("§9펫뽑기권🐤 x1 §7- §f10%\n"))
                .append(Component.text("§6에너지⚡ x2 §7- §f10%\n"))
                .append(Component.text("§6에너지⚡ x1 §7- §f25%\n"))
                .append(Component.text("§3어빌리티 포인트🥇 x20 §7- §f5%\n"))
                .append(Component.text("§3어빌리티 포인트🥇 x10 §7- §f15%\n"))
                .append(experienceBottleSprite())
                .append(Component.text(" §b경험의 비약 50% (10분) x1 §7- §f10%\n"))
                .append(Component.text("§c§l특별 보너스 §7- §f5%\n"))
                .append(Component.text("§7└ 위 보상표 기준으로 보상 1개 지급 후 한번 더 추첨"));

        ActionButton back = ActionButton.builder(Component.text("이전", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (audience instanceof Player player) {
                                player.showDialog(createMenuDialog(player));
                            }
                        })))
                .width(buttonSize)
                .build();

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.RED))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> audience.closeDialog())))
                .width(buttonSize)
                .build();

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(body, 520)))
                        .build())
                .type(DialogType.multiAction(List.of(back, close), null, 2)));
    }

    private ActionButton createPromotionalReferralButton() {
        return ActionButton.builder(Component.text("추천인(홍보) 이벤트", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .tooltip(Component.text("추천인 홍보 이벤트를 확인합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (audience instanceof Player player) {
                                plugin.getPromotionalReferralManager().openDialog(player);
                            }
                        })))
                .width(buttonSize)
                .build();
    }

    private Component experienceBottleSprite() {
        return Component.object(ObjectContents.sprite(
                Key.key("minecraft", "items"),
                Key.key("minecraft", "item/experience_bottle"))).color(NamedTextColor.WHITE);
    }

    private ActionButton Attendance_UI(String label) {
        return ActionButton.builder(Component.text(label, NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .tooltip(Component.text("출석 보상을 확인하고 받을 수 있습니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (audience instanceof Player player) {
                                if (plugin.getAttendanceManager() == null) {
                                    player.sendMessage("§c출석체크 기능을 불러올 수 없습니다.");
                                    return;
                                }

                                plugin.getAttendanceManager().open(player, null);
                            }
                        })))
                .width(buttonSize)
                .build();
    }

    private ActionButton createStatsButton(String label, String tooltip) {
        return ActionButton.builder(Component.text(label, NamedTextColor.YELLOW))
                .tooltip(Component.text(tooltip, NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (audience instanceof Player player) {
                                if (label.contains("기본"))
                                    plugin.getPlayerStateManager().getStatBook().open(player);
                                if (label.contains("보스"))
                                    plugin.getPlayerStateManager().getStatBook().openBossSoul(player);
                                if (label.contains("달성 업적"))
                                    plugin.getPlayerStateManager().getStatBook().openAchievementDone(player);
                                if (label.contains("미달성 업적"))
                                    plugin.getPlayerStateManager().getStatBook().openAchievementTodo(player);
                            }
                        })))
                .width(buttonSize)
                .build();
    }

    private ActionButton Teleport_MyIsland(String label) {
        return ActionButton.builder(Component.text(label, NamedTextColor.GREEN))
                .tooltip(Component.text("나만의 땅에서 상자나 화로 등 안전하게 이용", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (audience instanceof Player player) {
                                if (blockChallengeTravel(player)) {
                                    return;
                                }
                                if (plugin.getTutorialManager().getTutorialStep(player) != -1) {
                                    player.sendMessage("§f[§a튜토리얼§f]§e튜토리얼 완료하지 않으면 나갈 수 없습니다.");
                                    return;
                                }

                                runWithMiningExitDelay(player, "내 팜",
                                        () -> plugin.getIslandManager().teleportToIsland(player));
                            }
                        })))
                .width(buttonSize)
                .build();
    }

    private ActionButton Island_Manage_UI(String label) {
        return ActionButton.builder(Component.text(label, NamedTextColor.DARK_PURPLE))
                .tooltip(Component.text("내 팜을 관리합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (audience instanceof Player player) {
                                if (plugin.getTutorialManager().getTutorialStep(player) != -1) {
                                    player.sendMessage("§f[§a튜토리얼§f]§e튜토리얼 완료하지 이용할 수 없습니다.");
                                    return;
                                }

                                plugin.getIslandManager().getDialogs().openManage(player);
                            }
                        })))
                .width(buttonSize)
                .build();
    }

    private ActionButton Block_Manage_UI(String label) {
        return ActionButton.builder(Component.text(label, NamedTextColor.RED))
                .tooltip(Component.text("채팅/교환 차단 목록을 관리합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (audience instanceof Player player) {
                                if (plugin.getTutorialManager().getTutorialStep(player) != -1) {
                                    player.sendMessage("§f[§a튜토리얼§f]§e튜토리얼 완료하지 않으면 이용할 수 없습니다.");
                                    return;
                                }

                                plugin.getIslandManager().getDialogs().openBlockManage(player);
                            }
                        })))
                .width(buttonSize)
                .build();
    }

    private ActionButton Island_LIST_UI(String label) {
        return ActionButton.builder(Component.text(label, NamedTextColor.GREEN))
                .tooltip(Component.text("다른 유저들의 팜 목록을 보고 이동합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            audience.closeDialog();

                            if (audience instanceof Player player) {
                                if (blockChallengeTravel(player)) {
                                    return;
                                }
                                if (plugin.getTutorialManager().getTutorialStep(player) != -1) {
                                    player.sendMessage("§f[§a튜토리얼§f]§e튜토리얼 완료하지 않으면 나갈 수 없습니다.");
                                    return;
                                }

                                plugin.getIslandManager().getDialogs().openOtherIslands(player);
                            }
                        })))
                .width(buttonSize)
                .build();
    }

    private ActionButton Tutoworld(String label) {
        return ActionButton.builder(Component.text(label, NamedTextColor.GREEN))
                .tooltip(Component.text("튜토리얼 월드로 이동합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            audience.closeDialog();

                            if (audience instanceof Player player) {
                                if (blockChallengeTravel(player)) {
                                    return;
                                }
                                if (plugin.getTutorialManager().getTutorialStep(player) != -1) {
                                    player.sendMessage("§f[§a튜토리얼§f]§e튜토리얼 완료하지 않으면 나갈 수 없습니다.");
                                    return;
                                }

                                runWithMiningExitDelay(player, "튜토리얼 월드", () -> {
                                    plugin.getTutorialManager().teleportToTutorialStart(player);
                                    player.sendMessage("§f[§a튜토리얼§f]§e튜토리얼 월드에 입장합니다.");
                                });
                            }
                        })))
                .width(buttonSize)
                .build();
    }

    private ActionButton Teleport_MainWorldButton(String label) {
        return ActionButton.builder(Component.text(label, NamedTextColor.GREEN))
                .tooltip(Component.text("편의거리와 다른 유저들과 만남을 할 수 있는 공원.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            audience.closeDialog();

                            if (audience instanceof Player player) {
                                if (blockChallengeTravel(player)) {
                                    return;
                                }
                                if (plugin.getTutorialManager().getTutorialStep(player) != -1) {
                                    player.sendMessage("§f[§a튜토리얼§f]§e튜토리얼 완료하지 않으면 나갈 수 없습니다.");
                                    return;
                                }

                                runWithMiningExitDelay(player, "공원", () -> RPG_Server.getInstance()
                                        .getMiningWorldManager().teleportToMainFromMining(player));
                            }
                        })))
                .width(buttonSize)
                .build();
    }

    private void runWithMiningExitDelay(Player player, String label, Runnable action) {
        if (player == null || action == null)
            return;

        MiningWorldManager mining = plugin.getMiningWorldManager();
        if (mining != null && mining.isMiningWorld(player.getWorld())) {
            plugin.getTeleportDelayManager().start(player, label, action);
            return;
        }

        action.run();
    }

    private boolean blockChallengeTravel(Player player) {
        if (player == null) {
            return true;
        }
        if (plugin.getSlotMachineManager() != null
                && plugin.getSlotMachineManager().isInSession(player)) {
            player.sendMessage("§c슬롯머신 이용 중에는 이동할 수 없습니다.");
            return true;
        }
        if (plugin.getBossChallengeManager() != null
                && plugin.getBossChallengeManager().isChallenging(player.getUniqueId())) {
            player.sendMessage("§c보스전 중에는 통합메뉴 이동을 사용할 수 없습니다.");
            return true;
        }
        if (plugin.getPartyQuestManager() != null
                && plugin.getPartyQuestManager().isInPartyQuest(player)) {
            player.sendMessage("§c파티퀘스트 중에는 통합메뉴 이동을 사용할 수 없습니다.");
            return true;
        }
        return false;
    }

    private ActionButton Teleport_MiningWorldButton(String label) {
        return ActionButton.builder(Component.text(label, NamedTextColor.GREEN))
                .tooltip(Component.text("자원을 캐고 사냥과 보스를 잡을 수 월드", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (audience instanceof Player player) {
                                if (blockChallengeTravel(player)) {
                                    return;
                                }
                                if (plugin.getTutorialManager().getTutorialStep(player) != -1) {
                                    player.sendMessage("§f[§a튜토리얼§f]§e튜토리얼 완료하지 않으면 나갈 수 없습니다.");
                                    return;
                                }

                                audience.closeDialog();
                                player.showDialog(createMiningWorldDialog(player));
                            }
                        })))
                .width(buttonSize)
                .build();
    }

    private Dialog createMiningWorldDialog(Player player) {
        Component title = Component.text("야생 이동", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD);

        List<ActionButton> buttons = new ArrayList<>();

        buttons.add(miningWorldChoiceButton(MiningWorldType.OVERWORLD_1));
        buttons.add(miningWorldChoiceButton(MiningWorldType.OVERWORLD_2));
        buttons.add(miningWorldChoiceButton(MiningWorldType.OVERWORLD_3));
        buttons.add(miningWorldChoiceButton(MiningWorldType.NETHER));
        buttons.add(miningWorldChoiceButton(MiningWorldType.END));

        buttons.add(miningRandomWorldButton(player, MiningWorldType.OVERWORLD_1));
        buttons.add(miningRandomWorldButton(player, MiningWorldType.OVERWORLD_2));
        buttons.add(miningRandomWorldButton(player, MiningWorldType.OVERWORLD_3));
        buttons.add(miningRandomWorldButton(player, MiningWorldType.NETHER));
        buttons.add(createHiddenButton());

        buttons.add(createHiddenButton());
        buttons.add(createHiddenButton());
        buttons.add(createHiddenButton());
        buttons.add(createHiddenButton());
        buttons.add(createHiddenButton());

        buttons.add(fieldBossFinderButton());
        buttons.add(miningDeathLocationButton(player));

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(buttons, null, 5)));
    }

    private ActionButton fieldBossFinderButton() {
        return ActionButton.builder(Component.text("구조물 기록", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .tooltip(Component.text("현재 월드 근처의 필드보스 구조물을 찾습니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    audience.closeDialog();
                    if (audience instanceof Player player && plugin.getFieldBossFinderManager() != null) {
                        plugin.getFieldBossFinderManager().openMainDialog(player);
                    }
                })))
                .width(buttonSize)
                .build();
    }

    private ActionButton miningWorldChoiceButton(MiningWorldType type) {
        return ActionButton.builder(Component.text(type.displayName(), NamedTextColor.GREEN))
                .tooltip(Component.text("선택한 마이닝 월드로 이동합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            audience.closeDialog();

                            if (audience instanceof Player player) {
                                if (blockChallengeTravel(player)) {
                                    return;
                                }
                                MiningWorldManager mining = RPG_Server.getInstance().getMiningWorldManager();
                                if (mining != null && mining.isInCurrentMiningWorld(player, type)) {
                                    player.showDialog(createMiningSpawnConfirmDialog(type));
                                    return;
                                }

                                if (mining != null) {
                                    plugin.getTeleportDelayManager().start(
                                            player,
                                            type.displayName(),
                                            () -> mining.teleportToMining(player, type));
                                }
                            }
                        })))
                .width(buttonSize)
                .build();
    }

    private Dialog createMiningSpawnConfirmDialog(MiningWorldType type) {
        String worldLabel = type.displayName();
        Component title = Component.text(worldLabel + " 스폰 이동", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD);
        Component body = Component.empty()
                .append(Component.text(worldLabel + "의 스폰으로 이동하시겠습니까?\n\n", NamedTextColor.WHITE))
                .append(Component.text("따로 /sh을 하지 않으셨으면 돌아가실수 없습니다.", NamedTextColor.RED));

        ActionButton move = ActionButton.builder(Component.text("스폰으로 이동", NamedTextColor.GREEN)
                .decorate(TextDecoration.BOLD))
                .tooltip(Component.text(worldLabel + " 스폰으로 이동합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            audience.closeDialog();
                            if (audience instanceof Player player && plugin.getMiningWorldManager() != null) {
                                plugin.getTeleportDelayManager().start(
                                        player,
                                        worldLabel + " 스폰",
                                        () -> plugin.getMiningWorldManager().teleportToMiningSpawn(player,
                                                type));
                            }
                        })))
                .width(buttonSize)
                .build();

        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.RED))
                .tooltip(Component.text("이동하지 않습니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> audience.closeDialog())))
                .width(buttonSize)
                .build();

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(body, 520)))
                        .build())
                .type(DialogType.multiAction(List.of(move, cancel), cancel, 2)));
    }

    private ActionButton miningDeathLocationButton(Player viewer) {
        WorldTravelStore store = plugin.getWorldTravelStore();
        MiningWorldManager mining = plugin.getMiningWorldManager();

        Location deathLocation = null;

        if (store != null && mining != null && viewer != null) {
            deathLocation = store.loadMiningDeathLocation(
                    viewer.getUniqueId(),
                    mining.getCurrentOverWorldName(),
                    mining.getCurrentOverWorld2Name(),
                    mining.getCurrentOverWorld3Name(),
                    mining.getCurrentNetherWorldName(),
                    mining.getCurrentEndWorldName());
        }

        if (deathLocation == null) {
            return ActionButton.builder(Component.text("죽은 위치 없음", NamedTextColor.DARK_GRAY))
                    .tooltip(Component.text("저장된 마이닝월드 사망 위치가 없습니다.", NamedTextColor.GRAY))
                    .action(null)
                    .width(buttonSize)
                    .build();
        }

        String worldName = deathLocation.getWorld() == null ? "알 수 없음" : deathLocation.getWorld().getName();
        int x = deathLocation.getBlockX();
        int y = deathLocation.getBlockY();
        int z = deathLocation.getBlockZ();

        return ActionButton.builder(Component.text("죽은 위치로 가기", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .tooltip(Component.text(
                        "최근 마이닝월드 사망 위치로 이동합니다.\n" +
                                "§7월드: §f" + worldName + "\n" +
                                "§7좌표: §f" + x + ", " + y + ", " + z + "\n\n" +
                                "§c이동 후 죽은 위치 기록은 삭제됩니다."))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            audience.closeDialog();

                            if (!(audience instanceof Player player))
                                return;

                            plugin.getTeleportDelayManager().start(player, "죽은 위치", () -> {
                                WorldTravelStore currentStore = plugin.getWorldTravelStore();
                                MiningWorldManager currentMining = plugin.getMiningWorldManager();

                                if (currentStore == null || currentMining == null) {
                                    player.sendMessage("§c마이닝 사망 위치 기능을 불러올 수 없습니다.");
                                    return;
                                }

                                Location target = currentStore.loadMiningDeathLocation(
                                        player.getUniqueId(),
                                        currentMining.getCurrentOverWorldName(),
                                        currentMining.getCurrentOverWorld2Name(),
                                        currentMining.getCurrentOverWorld3Name(),
                                        currentMining.getCurrentNetherWorldName(),
                                        currentMining.getCurrentEndWorldName());

                                if (target == null || target.getWorld() == null) {
                                    player.sendMessage("§c저장된 마이닝월드 사망 위치가 없습니다.");
                                    currentStore.clearMiningDeathLocation(player.getUniqueId());
                                    return;
                                }

                                if (!target.getWorld().isChunkLoaded(target.getBlockX() >> 4,
                                        target.getBlockZ() >> 4)) {
                                    target.getWorld().loadChunk(target.getBlockX() >> 4, target.getBlockZ() >> 4);
                                }

                                RPG_Server.getInstance()
                                        .getPlayerInfoManager()
                                        .getNameDisplayUtil()
                                        .teleportWorldMove(player, target);

                                currentStore.clearMiningDeathLocation(player.getUniqueId());
                                player.sendMessage("§c최근 마이닝월드 사망 위치로 이동했습니다.");
                            });
                        })))
                .width(buttonSize)
                .build();
    }

    private ActionButton miningRandomWorldButton(Player viewer, MiningWorldType type) {
        String label = type.displayName() + " 랜덤이동";
        long remaining = getMiningRandomTeleportRemainingMs(viewer);
        if (remaining > 0) {
            return ActionButton.builder(Component.text(label, NamedTextColor.DARK_GRAY))
                    .tooltip(Component.text("남은 시간: " + formatDuration(remaining), NamedTextColor.GRAY))
                    .action(null)
                    .width(buttonSize)
                    .build();
        }

        return ActionButton.builder(Component.text(label, NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .tooltip(Component.text("자신의 레벨 차이가 3 이하인 지역으로 랜덤 이동됩니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            audience.closeDialog();
                            if (!(audience instanceof Player player))
                                return;

                            player.showDialog(createMiningRandomConfirmDialog(type));
                        })))
                .width(buttonSize)
                .build();
    }

    private Dialog createMiningRandomConfirmDialog(MiningWorldType type) {
        String label = type.displayName();
        Component title = Component.text(label + " 랜덤이동", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD);
        Component body = Component.empty()
                .append(Component.text(label + "의 랜덤 위치로 이동하시겠습니까?\n\n", NamedTextColor.WHITE))
                .append(Component.text("따로 /sh을 하지 않으셨으면 돌아가실수 없습니다.", NamedTextColor.RED));

        ActionButton move = ActionButton.builder(Component.text("랜덤이동", NamedTextColor.GREEN)
                .decorate(TextDecoration.BOLD))
                .tooltip(Component.text("자신의 레벨 차이가 3 이하의 지역으로 랜덤 이동 됩니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            audience.closeDialog();
                            if (audience instanceof Player player) {
                                plugin.getTeleportDelayManager().start(
                                        player,
                                        label + " 랜덤이동",
                                        () -> executeMiningRandomTeleport(player, type));
                            }
                        })))
                .width(buttonSize)
                .build();

        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.RED))
                .tooltip(Component.text("이동하지 않습니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> audience.closeDialog())))
                .width(buttonSize)
                .build();

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(body, 520)))
                        .build())
                .type(DialogType.multiAction(List.of(move, cancel), cancel, 2)));
    }

    private long getMiningRandomTeleportRemainingMs(Player player) {
        if (player == null)
            return 0L;

        long lastUsedAt = miningRandomTeleportUsedAt.getOrDefault(player.getUniqueId(), 0L);
        long elapsed = System.currentTimeMillis() - lastUsedAt;
        return Math.max(0L, MINING_RANDOM_TELEPORT_COOLDOWN_MS - elapsed);
    }

    private void executeMiningRandomTeleport(Player player, MiningWorldType type) {
        String label = type.displayName();
        long remaining = getMiningRandomTeleportRemainingMs(player);
        if (remaining > 0) {
            player.sendMessage("§c아직 " + label + " 랜덤이동을 사용할 수 없습니다. §7남은 시간: §f"
                    + formatDuration(remaining));
            player.showDialog(createMiningWorldDialog(player));
            return;
        }

        MiningWorldManager mining = plugin.getMiningWorldManager();
        if (mining == null) {
            player.sendMessage("§c마이닝 월드 기능을 불러올 수 없습니다.");
            return;
        }

        String worldName = mining.getCurrentMiningWorldName(type);
        World world = worldName == null ? null : Bukkit.getWorld(worldName);
        if (world == null) {
            player.sendMessage("§c현재 " + label + " 마이닝 월드를 찾을 수 없습니다.");
            return;
        }

        Location target = findMiningRandomLocation(player, world);
        if (target == null) {
            player.sendMessage("§c이동 가능한 랜덤 위치를 찾지 못했습니다. 잠시 후 다시 시도해주세요.");
            return;
        }

        miningRandomTeleportUsedAt.put(player.getUniqueId(), System.currentTimeMillis());
        RPG_Server.getInstance()
                .getPlayerInfoManager()
                .getNameDisplayUtil()
                .teleportWorldMove(player, target);
        player.sendMessage("§a" + label + " 랜덤 위치로 이동했습니다.");
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(player, QuestManager.QuestAction.MINING_WORLD_MOVE);
        }
    }

    private Location findMiningRandomLocation(Player player, World world) {
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        int playerLevel = state == null ? 1 : Math.max(1, state.getLevel());
        int minLevel = Math.max(1, playerLevel - MINING_RANDOM_TELEPORT_LEVEL_DIFF);
        int maxLevel = Math.max(minLevel, playerLevel + MINING_RANDOM_TELEPORT_LEVEL_DIFF);

        Location spawn = world.getSpawnLocation();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double levelSize = Math.max(1.0, plugin.getMobSpawner().mobspawnLevel);
        int worldLevelOffset = Math.max(0, plugin.getMobSpawner().getLocationToLevel(spawn) - 1);

        for (int attempt = 0; attempt < MINING_RANDOM_TELEPORT_ATTEMPTS; attempt++) {
            int targetLevel = random.nextInt(minLevel, maxLevel + 1);
            int targetBaseLevel = Math.max(1, targetLevel - worldLevelOffset);
            double minRadius = Math.max(0.0, (targetBaseLevel - 1) * levelSize);
            double maxRadius = Math.max(minRadius + 1.0, targetBaseLevel * levelSize - 0.01);
            double radius = random.nextDouble(minRadius, maxRadius);
            double angle = random.nextDouble(0.0, Math.PI * 2.0);

            int x = spawn.getBlockX() + (int) Math.round(Math.cos(angle) * radius);
            int z = spawn.getBlockZ() + (int) Math.round(Math.sin(angle) * radius);
            Location safe = findSafeRandomTeleportLocation(world, x, z);
            if (safe == null)
                continue;

            int locationLevel = plugin.getMobSpawner().getLocationToLevel(safe);
            if (Math.abs(locationLevel - playerLevel) <= MINING_RANDOM_TELEPORT_LEVEL_DIFF) {
                return safe;
            }
        }

        return null;
    }

    private Location findSafeRandomTeleportLocation(World world, int x, int z) {
        int chunkX = x >> 4;
        int chunkZ = z >> 4;
        if (!world.isChunkLoaded(chunkX, chunkZ)) {
            world.loadChunk(chunkX, chunkZ);
        }

        if (world.getEnvironment() == World.Environment.NORMAL) {
            int groundY = world.getHighestBlockYAt(x, z);
            return safeStandingLocation(world, x, groundY + 1, z);
        }

        for (int feetY = world.getMaxHeight() - 2; feetY > world.getMinHeight(); feetY--) {
            Location safe = safeStandingLocation(world, x, feetY, z);
            if (safe != null) {
                return safe;
            }
        }

        return null;
    }

    private Location safeStandingLocation(World world, int x, int feetY, int z) {
        Block ground = world.getBlockAt(x, feetY - 1, z);
        Material groundType = ground.getType();
        if (!groundType.isSolid() || groundType == Material.BEDROCK
                || groundType == Material.MAGMA_BLOCK) {
            return null;
        }

        Block feet = world.getBlockAt(x, feetY, z);
        Block head = world.getBlockAt(x, feetY + 1, z);
        if (!feet.isPassable() || !head.isPassable()
                || feet.isLiquid() || head.isLiquid()
                || feet.getType() == Material.FIRE || feet.getType() == Material.SOUL_FIRE) {
            return null;
        }

        return new Location(world, x + 0.5, feetY, z + 0.5);
    }

    private String formatDuration(long millis) {
        long totalSeconds = Math.max(0L, (millis + 999L) / 1000L);
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        if (minutes <= 0L)
            return seconds + "초";
        return minutes + "분 " + seconds + "초";
    }

    private ActionButton createDisabledButton(String label) {
        return ActionButton.builder(Component.text(label, NamedTextColor.DARK_GRAY))
                .tooltip(Component.text("아직 준비 중입니다.", NamedTextColor.GRAY))
                .action(null)
                .width(buttonSize)
                .build();
    }

    private ActionButton createHiddenButton() {
        return ActionButton.builder(Component.text(" "))
                .tooltip(null)
                .width(1)
                .action(null)
                .build();
    }

    private ActionButton createHeaderButton(String label) {
        return ActionButton.builder(Component.text(label, NamedTextColor.WHITE))
                .tooltip(null)
                .width(headerbuttonSize)
                .build();
    }

    private ActionButton createDiscordButton() {
        return ActionButton.builder(Component.text("Discord", NamedTextColor.BLUE).decorate(TextDecoration.BOLD))
                .tooltip(Component.text("디스코드 서버 링크를 엽니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.openUrl(DISCORD_URL)))
                .width(90)
                .build();
    }

    private ActionButton createCashShopButton() {
        return ActionButton.builder(Component.text("캐시샵", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .tooltip(Component.text("캐시샵을 엽니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (audience instanceof Player player) {
                                plugin.getCashShopManager().open(player);
                            }
                        })))
                .width(90)
                .build();
    }

    private ActionButton createEnhanceStorageButton() {
        return ActionButton.builder(Component.text("강화 창고", NamedTextColor.LIGHT_PURPLE).decorate(TextDecoration.BOLD))
                .tooltip(Component.text("강화아이템을 보관할수있습니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            audience.closeDialog();

                            if (audience instanceof Player player) {
                                if (plugin.getEnhancedItemStorageManager() == null) {
                                    player.sendMessage("§c강화 창고 기능을 불러올 수 없습니다.");
                                    return;
                                }

                                Bukkit.getScheduler().runTask(plugin,
                                        () -> plugin.getEnhancedItemStorageManager().open(player));
                            }
                        })))
                .width(90)
                .build();
    }

    private String formatComma(long value) {
        return String.format("%,d", value).replace(",", "¸");
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent e) {
        if (e.getPlayer().isSneaking()) {
            e.setCancelled(true);
            openMenu(e.getPlayer());
        }
    }
}
