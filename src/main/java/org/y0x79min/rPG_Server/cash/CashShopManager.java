package org.y0x79min.rPG_Server.cash;

import static org.y0x79min.rPG_Server.playerinfo.NicknameDialog.*;

import java.io.File;
import java.io.IOException;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.WeekFields;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.regex.Pattern;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.ExperiencePassManager;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.y0x79min.rPG_Server.enhanced.EnhancementPass;
import org.y0x79min.rPG_Server.enhanced.SmithingTemplateEnhancementManager;
import org.y0x79min.rPG_Server.enhanced.SpecialEnchant;
import org.y0x79min.rPG_Server.island.FarmShopDialogUI;
import org.y0x79min.rPG_Server.island.IslandManager;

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
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

public class CashShopManager {

    private enum Tab {
        GENERAL, WEEKLY, MONTHLY, EVENT, PASS
    }

    @FunctionalInterface
    private interface PurchaseExecutor {
        boolean execute(Player player);
    }

    private record RewardPreviewSpec(String label, int addAmount, String... getterNames) {
    }

    private record ProductPair(ActionButton nameButton, ActionButton priceButton) {
    }

    private record ProductView(String priceLine, boolean done, String extra) {
    }

    private record FarmPackageDetail(int buyCount, long originalPrice, long salePrice) {
    }

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final String INPUT_NICK = "premium_nick";
    private static final String INPUT_NORMAL_NICK = "normal_nick";

    private static final long PRICE_NORMAL_NICK = 4_900L;
    private static final long PRICE_PREMIUM_NICK = 8_900L;

    private static final Pattern COLOR_CODE = Pattern.compile("&[0-9a-fA-F]");
    private static final Pattern OLD_SECTION_COLOR_CODE = Pattern.compile("§[0-9a-fA-F]");
    private static final Pattern CONSECUTIVE_COLOR_CODE = Pattern.compile("(?i)(?:&[0-9a-f]){2,}");

    private static final String EVENT_BEGINNER_ARMOR = "event.beginner_armor";
    private static final String EVENT_LEVEL15_POTION = "event.level15_potion";
    private static final String EVENT_FARM_SIZE_PACKAGE = "event.farm_size_package";
    private static final String EVENT_MOVEMENT_SKILL_SET = "event.movement_skill_set";
    private static final String EVENT_TRIPLE_JUMP_PACKAGE = "event.triple_jump_package";

    private static final String CASH_ICON = "§a💵";
    private static final String ENERGY_ICON = "§e⚡";
    private static final String SKILL_ICON = "§d📖";
    private static final String PET_ICON = "§1🐤";
    private static final String ABILITY_ICON = "§3🥇";

    private static final DecimalFormat CASH_FORMAT;

    static {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.KOREA);
        symbols.setGroupingSeparator('¸');
        CASH_FORMAT = new DecimalFormat("#,###", symbols);
    }

    private final RPG_Server plugin;
    private final File file;
    private FileConfiguration yml;
    private BukkitTask periodTask;

    public record PeriodResetResult(boolean weeklyReset, boolean monthlyReset) {
    }

    public CashShopManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "cashshop.yml");
        load();
        resetPeriodIfNeeded(false);
        startPeriodTask();
    }

    public void open(Player player) {
        resetPeriodIfNeeded(false);
        player.showDialog(buildShop(player, Tab.GENERAL, 0));
    }

    public void openPassTab(Player player) {
        if (player == null || !player.isOnline())
            return;
        resetPeriodIfNeeded(false);
        player.showDialog(buildShop(player, Tab.PASS, 0));
    }

    private Dialog buildShop(Player player, Tab tab, int page) {
        long cash = plugin.getPlayerInfoManager().getCash(player);
        int totalPages = totalPages(tab);
        int safePage = Math.max(0, Math.min(totalPages - 1, page));

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(buildShopHeader(player, cash, tab, safePage, totalPages), 520));

        String resetInfo = switch (tab) {
            case WEEKLY -> "§7주간 상점 초기화: 마이닝 월드 리셋 시";
            case MONTHLY -> "§7월간 상점 초기화: 매월 1일 00:00";
            default -> "";
        };

        if (!resetInfo.isBlank()) {
            body.add(DialogBody.plainMessage(legacy(resetInfo), 520));
        }

        List<ActionButton> buttons = new ArrayList<>();

        if (tab == Tab.GENERAL && safePage == 0)
            addGeneralPage1(buttons, player);
        if (tab == Tab.GENERAL && safePage == 1)
            addGeneralPage2(buttons, player);
        if (tab == Tab.WEEKLY)
            addWeekly(buttons, player);
        if (tab == Tab.MONTHLY)
            addMonthly(buttons, player);
        if (tab == Tab.EVENT)
            addEvent(buttons, player);
        if (tab == Tab.PASS)
            addPass(buttons, player);

        return Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("캐시샵", NamedTextColor.GOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(buttons, null, 3)));
    }

    private Component buildShopHeader(Player player, long cash, Tab tab, int page, int totalPages) {
        Component header = Component.empty()
                .append(legacy(CASH_ICON + formatCash(cash) + "     "))
                .append(buildChargeText(tab, page))
                .append(Component.text("\n\n"))
                .append(buildShopTab("일반상점", tab == Tab.GENERAL, p -> p.showDialog(buildShop(p, Tab.GENERAL, 0))))
                .append(Component.text(" "))
                .append(buildShopTab("주간상점", tab == Tab.WEEKLY, p -> p.showDialog(buildShop(p, Tab.WEEKLY, 0))))
                .append(Component.text(" "))
                .append(buildShopTab("월간상점", tab == Tab.MONTHLY, p -> p.showDialog(buildShop(p, Tab.MONTHLY, 0))))
                .append(Component.text(" "))
                .append(buildShopTab("이벤트", tab == Tab.EVENT, p -> p.showDialog(buildShop(p, Tab.EVENT, 0))))
                .append(Component.text(" "))
                .append(buildShopTab("패스", tab == Tab.PASS, p -> p.showDialog(buildShop(p, Tab.PASS, 0))));

        if (totalPages > 1) {
            header = header.append(Component.text("\n\n"))
                    .append(buildPageText(" < ", page > 0, p -> p.showDialog(buildShop(p, tab, page - 1))))
                    .append(legacy(" §f{" + (page + 1) + "/" + totalPages + "} "))
                    .append(buildPageText(" > ", page < totalPages - 1,
                            p -> p.showDialog(buildShop(p, tab, page + 1))));
        }

        return header;
    }

    private Component buildChargeText(Tab tab, int page) {
        return legacy("§f§l§n[ §2§l§n캐시충전 §f§l§n]")
                .hoverEvent(legacy("§a클릭 시 캐시충전 페이지로 이동합니다."))
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;

                    Bukkit.getScheduler().runTask(plugin,
                            () -> plugin.getCashChargeDialog().open(pl, () -> pl.showDialog(buildShop(pl, tab, page))));
                }));
    }

    private Component buildShopTab(String text, boolean selected, java.util.function.Consumer<Player> onClick) {
        Component component = selected
                ? legacy("§7§l[§f§l" + text + "§7§l]")
                : legacy("§8§l[" + text + "]");

        return component.clickEvent(ClickEvent.callback(aud -> {
            if (!(aud instanceof Player pl))
                return;
            Bukkit.getScheduler().runTask(plugin, () -> onClick.accept(pl));
        }));
    }

    private Component buildPageText(String text, boolean enabled, java.util.function.Consumer<Player> onClick) {
        Component component = enabled
                ? legacy("§f§l[" + text + "]")
                : legacy("§8[" + text + "]");

        if (!enabled)
            return component;

        return component.clickEvent(ClickEvent.callback(aud -> {
            if (!(aud instanceof Player pl))
                return;
            Bukkit.getScheduler().runTask(plugin, () -> onClick.accept(pl));
        }));
    }

    private void addGeneralPage1(List<ActionButton> out, Player p) {
        addProductRow(out,
                productPair(p, Tab.GENERAL, 0, itemLabel("에너지", 1, ENERGY_ICON), 300,
                        "§7구성품§f:\n에너지 1" + ENERGY_ICON, false,
                        "general.energy_1", pl -> plugin.getPlayerInfoManager().addEnergyPoints(pl, 1),
                        energyPreview(1)),
                productPair(p, Tab.GENERAL, 0, itemLabel("에너지", 11, ENERGY_ICON), 2900,
                        "§7구성품§f:\n에너지 11" + ENERGY_ICON, false,
                        "general.energy_11", pl -> plugin.getPlayerInfoManager().addEnergyPoints(pl, 11),
                        energyPreview(11)),
                productPair(p, Tab.GENERAL, 0, itemLabel("에너지", 35, ENERGY_ICON), 8900,
                        "§7구성품§f:\n에너지 35" + ENERGY_ICON, false,
                        "general.energy_35", pl -> plugin.getPlayerInfoManager().addEnergyPoints(pl, 35),
                        energyPreview(35)));

        addSpacerRow(out);

        addProductRow(out,
                productPair(p, Tab.GENERAL, 0, itemLabel("스킬 뽑기권", 1, SKILL_ICON), 500,
                        "§7구성품§f:\n스킬 뽑기권 1" + SKILL_ICON, false,
                        "general.skill_1", pl -> plugin.getPlayerInfoManager().addSkillDrawTickets(pl, 1),
                        skillTicketPreview(1)),
                productPair(p, Tab.GENERAL, 0, itemLabel("스킬 뽑기권", 11, SKILL_ICON), 4900,
                        "§7구성품§f:\n스킬 뽑기권 11" + SKILL_ICON, false,
                        "general.skill_11", pl -> plugin.getPlayerInfoManager().addSkillDrawTickets(pl, 11),
                        skillTicketPreview(11)),
                productPair(p, Tab.GENERAL, 0, itemLabel("스킬 뽑기권", 35, SKILL_ICON), 14900,
                        "§7구성품§f:\n스킬 뽑기권 35" + SKILL_ICON, false,
                        "general.skill_35", pl -> plugin.getPlayerInfoManager().addSkillDrawTickets(pl, 35),
                        skillTicketPreview(35)));

        addSpacerRow(out);

        addProductRow(out,
                productPair(p, Tab.GENERAL, 0, itemLabel("펫 뽑기권", 1, PET_ICON), 500,
                        "§7구성품§f:\n펫 뽑기권 1" + PET_ICON, false,
                        "general.pet_1", pl -> plugin.getPlayerInfoManager().addPetDrawTickets(pl, 1),
                        petTicketPreview(1)),
                productPair(p, Tab.GENERAL, 0, itemLabel("펫 뽑기권", 11, PET_ICON), 4900,
                        "§7구성품§f:\n펫 뽑기권 11" + PET_ICON, false,
                        "general.pet_11", pl -> plugin.getPlayerInfoManager().addPetDrawTickets(pl, 11),
                        petTicketPreview(11)),
                productPair(p, Tab.GENERAL, 0, itemLabel("펫 뽑기권", 35, PET_ICON), 14900,
                        "§7구성품§f:\n펫 뽑기권 35" + PET_ICON, false,
                        "general.pet_35", pl -> plugin.getPlayerInfoManager().addPetDrawTickets(pl, 35),
                        petTicketPreview(35)));
    }

    private void addGeneralPage2(List<ActionButton> out, Player p) {
        addProductRow(out,
                productPair(p, Tab.GENERAL, 1, itemLabel("어빌리티 포인트", 100, ABILITY_ICON), 1000,
                        "§7구성품§f:\n어빌리티 포인트 100" + ABILITY_ICON, false,
                        "general.ability_100", pl -> plugin.getPlayerInfoManager().addAbilityPoints(pl, 100),
                        abilityPointPreview(100)),
                productPair(p, Tab.GENERAL, 1, itemLabel("어빌리티 포인트", 500, ABILITY_ICON), 4500,
                        "§7구성품§f:\n어빌리티 포인트 500" + ABILITY_ICON, false,
                        "general.ability_500", pl -> plugin.getPlayerInfoManager().addAbilityPoints(pl, 500),
                        abilityPointPreview(500)),
                productPair(p, Tab.GENERAL, 1, itemLabel("어빌리티 포인트", 5000, ABILITY_ICON), 40000,
                        "§7구성품§f:\n어빌리티 포인트 5000" + ABILITY_ICON, false,
                        "general.ability_5000", pl -> plugin.getPlayerInfoManager().addAbilityPoints(pl, 5000),
                        abilityPointPreview(5000)));

        addSpacerRow(out);

        addProductRow(out,
                productPair(p, Tab.GENERAL, 1, "일반 닉네임 변경권", PRICE_NORMAL_NICK,
                        "닉네임을 새롭게 변경합니다.\n색 없는 2~8글자로 변경 가능합니다.", false,
                        "general.normal_nick", pl -> {
                            openNormalNickDialog(pl);
                            return false;
                        }),

                productPair(p, Tab.GENERAL, 1, "프리미엄 닉네임 변경권", PRICE_PREMIUM_NICK,
                        "닉네임을 새롭게 변경합니다.\n한글자 닉네임도 가능합니다.\n§a§l색 있는 §f§l1§f~8글자로 변경 가능합니다.", false,
                        "general.premium_nick", pl -> {
                            openPremiumNickDialog(pl);
                            return false;
                        }),

                productPair(p, Tab.GENERAL, 1, "누군가 잃어버린 의뢰서", 500,
                        "§7구성품§f:\n누군가 잃어버린 의뢰서 1개\n\n"
                                + "§f우클릭하면 오늘 가능 의뢰 횟수와\n"
                                + "§f추가적인 의뢰 목록이 하나 더 생깁니다.\n\n"
                                + "§c*자정이 지나면 의뢰 가능 횟수와 목록이 초기화됩니다.\n\n§c*하루에 한번만 사용 가능합니다.",
                        false, "general.daily_quest_paper", pl -> {
                            if (countEmptySlots(pl) < 1) {
                                pl.sendMessage("§c인벤토리 빈칸 1칸이 필요합니다.");
                                return false;
                            }
                            if (plugin.getDailyQuestManager() == null) {
                                pl.sendMessage("§c오늘의 의뢰 시스템을 불러올 수 없습니다.");
                                return false;
                            }
                            pl.getInventory().addItem(plugin.getDailyQuestManager().createQuestPaperItem());
                            return true;
                        }));
    }

    private void addWeekly(List<ActionButton> out, Player p) {
        addProductRow(out,
                productPair(p, Tab.WEEKLY, 0,
                        "에너지" + ENERGY_ICON + "§f¸스킬" + SKILL_ICON + "§f¸펫" + PET_ICON + " §f30개 세트", 9900,
                        "§7구성품§f:\n에너지 30" + ENERGY_ICON + " §f\n" +
                                "스킬 뽑기권 30" + SKILL_ICON + " §f\n" +
                                "펫 뽑기권 30" + PET_ICON + " §f",
                        true, "weekly.bundle_10",
                        pl -> plugin.getPlayerInfoManager().addEnergyPoints(pl, 30)
                                && plugin.getPlayerInfoManager().addSkillDrawTickets(pl, 30)
                                && plugin.getPlayerInfoManager().addPetDrawTickets(pl, 30),
                        energyPreview(30), skillTicketPreview(30), petTicketPreview(30)),
                productPair(p, Tab.WEEKLY, 0,
                        "형판,골드 세트", 9900,
                        "§7구성품§f:\n형판 10개\n"
                                + "골드 100,000§e💰\n\n"
                                + "§7형판 무늬는 모든 무늬가 동일 확률로 랜덤 지급됩니다.\n"
                                + "§7형판 레벨: Lv.1 70%, Lv.2 29%, Lv.3 1%",
                        true, "weekly.template_gold_set",
                        pl -> buyTemplateGoldSet(pl)),
                productPair(p, Tab.WEEKLY, 0,
                        "경험의 비약 100% (10분) 10개", 7900,
                        "§7구성품§f:\n경험의 비약 100% (10분) 10개\n\n"
                                + "§f인벤토리에서 더블클릭하면\n"
                                + "§f10분 동안 경험치 획득량 퍼센트가 §b100§f 증가합니다.",
                        true, "weekly.experience_elixir_100_10_10",
                        pl -> buyWeeklyExperienceElixirs(pl)));
    }

    private void addMonthly(List<ActionButton> out, Player p) {
        addProductRow(out,
                productPair(p, Tab.MONTHLY, 0,
                        "에너지" + ENERGY_ICON + "§f¸스킬" + SKILL_ICON + "§f¸펫" + PET_ICON + " §f100개 세트", 39000,
                        "§7구성품§f:\n에너지 100" + ENERGY_ICON + " §f\n" +
                                "스킬 뽑기권 100" + SKILL_ICON + " §f\n" +
                                "펫 뽑기권 100" + PET_ICON + " §f",
                        true, "monthly.bundle_50",
                        pl -> plugin.getPlayerInfoManager().addEnergyPoints(pl, 100)
                                && plugin.getPlayerInfoManager().addSkillDrawTickets(pl, 100)
                                && plugin.getPlayerInfoManager().addPetDrawTickets(pl, 100),
                        energyPreview(100), skillTicketPreview(100), petTicketPreview(100)));
    }

    private void addEvent(List<ActionButton> out, Player p) {
        int needExp = 0;
        for (int lv = 1; lv < 15; lv++) {
            needExp += plugin.getPlayerStateManager().getRequiredExp(lv);
        }

        final int finalNeedExp = needExp;

        long farmSizePackagePrice = farmSizePackagePrice(p);

        addProductRow(out,
                productPair(p, Tab.EVENT, 0, "초보자 방어구 세트 §c[계정당 1회]", 3900,
                        "§f네더 모자, 조끼, 바지, 장화의 \n모든 자원 강화가 §e§l20강\n§f에너지 §e§l2레벨§f 공격력 옵션 부여\n", true,
                        EVENT_BEGINNER_ARMOR, pl -> {
                            if (countEmptySlots(pl) < 4) {
                                pl.sendMessage("§c인벤토리 빈칸(장비칸 제외) 4칸이 필요합니다.");
                                return false;
                            }

                            pl.getInventory().addItem(createBeginnerArmorPiece(pl, Material.NETHERITE_HELMET));
                            pl.getInventory().addItem(createBeginnerArmorPiece(pl, Material.NETHERITE_CHESTPLATE));
                            pl.getInventory().addItem(createBeginnerArmorPiece(pl, Material.NETHERITE_LEGGINGS));
                            pl.getInventory().addItem(createBeginnerArmorPiece(pl, Material.NETHERITE_BOOTS));
                            pl.sendMessage("§a초보자 방어구 세트를 지급했습니다. (모든 자원 20강, 에너지 Lv.2 공격력)");
                            return true;
                        }),

                productPair(p, Tab.EVENT, 0, "15레벨 물약 §c[계정당 1회]", 3500,
                        "§f1레벨에서 15레벨까지 도달할 수 있는 §e§l" + formatCash(finalNeedExp) + "§f 경험치를 즉시 획득합니다.", true,
                        EVENT_LEVEL15_POTION, pl -> {
                            plugin.getPlayerStateManager().addExp(pl, finalNeedExp);
                            return true;
                        }),

                productPair(p, Tab.EVENT, 0, "팜 크기 패키지", farmSizePackagePrice,
                        farmSizePackageDescription(p),
                        false, EVENT_FARM_SIZE_PACKAGE, pl -> buyFarmSizePackage(pl)));

        addSpacerRow(out);

        int doubleJumpExp = plugin.getSkillSystemManager().doubleJumpExpNeededFromLevelOneToFive();

        addProductRow(out,
                productPair(p, Tab.EVENT, 0, "이동 스킬 세트 스킬 §c[계정당 1회]", 1900,
                        "§fB급 뽑기스킬인 텔레포트와\n"
                                + "§fA급 뽑기스킬인 더블점프를 획득합니다\n"
                                + "§f각 스킬을 이미 보유중이면 스킬경험치 1을 얻습니다.",
                        true, EVENT_MOVEMENT_SKILL_SET,
                        pl -> plugin.getSkillSystemManager().grantMovementSkillSet(pl)),

                productPair(p, Tab.EVENT, 0, "트리플점프 §c[계정당 1회]", 6900,
                        "§fA급 뽑기스킬인\n"
                                + "§f더블점프 스킬과§7(보유 시 더블점프 경험치 +1)\n\n"
                                + "§f더블점프 5레벨까지 필요한 더블점프 경험치인\n"
                                + "§f더블점프 경험치 §e§l" + formatCash(doubleJumpExp) + "§f를 획득합니다.\n\n"
                                + "§f더블점프는 5레벨 달성시 트리플 점프가 가능합니다.",
                        true, EVENT_TRIPLE_JUMP_PACKAGE,
                        pl -> plugin.getSkillSystemManager().grantTripleJumpPackage(pl)));
    }

    private void addPass(List<ActionButton> out, Player p) {
        UUID uuid = p.getUniqueId();

        var attendance = plugin.getAttendanceManager();
        var treasure = plugin.getTreasureEventManager();
        var fieldBoss = plugin.getFieldBossFinderManager();
        var tower = plugin.getInfiniteTowerManager();
        var experience = plugin.getExperiencePassManager();

        boolean attendanceActive = attendance != null && attendance.hasActivePass(p);
        boolean treasureActive = treasure != null && treasure.hasActivePass(p);
        boolean fieldBossActive = fieldBoss != null && fieldBoss.hasActiveScanPass(uuid);
        boolean towerActive = tower != null && tower.hasActivePass(p);
        boolean normalResourceActive = EnhancementPass.hasNormalResourcePass(uuid);
        boolean premiumResourceActive = EnhancementPass.hasPremiumResourcePass(uuid);
        boolean experienceActive = experience != null && experience.hasActivePass(uuid);

        String attendanceExpire = attendance == null ? "확인 불가" : attendance.currentPassExpireText();
        String treasureExpire = treasure == null ? "확인 불가" : treasure.passExpireTextForCashShop(p);
        String fieldBossExpire = fieldBoss == null ? "확인 불가" : fieldBoss.scanPassExpireText(uuid);
        String towerRemain = tower == null ? "확인 불가" : tower.passRemainingText(p);
        String experienceExpire = experience == null ? "확인 불가" : experience.expireText(uuid);

        addProductRow(out,
                passPair(p,
                        "출석패스",
                        attendance == null ? 0L : attendance.currentPassPrice(p),
                        "§d이번 달 동안 적용되는 시간제 패스입니다.\n"
                                + "§e매일 출석 보상 2배\n"
                                + "§b밀린 출석 추가구매 무료\n"
                                + "§a출석 퀘스트 면제\n"
                                + "§d이미 받은 보상도 [패스 추가보상]으로 기본 보상을 1회 더 받을 수 있습니다.\n"
                                + "§7만료: §f" + attendanceExpire,
                        attendanceActive,
                        "§a구매완료 §7(만료: §f" + attendanceExpire + "§7)",
                        pl -> {
                            if (plugin.getAttendanceManager() != null)
                                plugin.getAttendanceManager().openPassPurchaseFromCashShop(pl);
                        }),
                passPair(p,
                        "보물상자 패스",
                        treasure == null ? 0L : treasure.passPrice(),
                        "§d구매 시점부터 30일 동안 적용되는 시간제 패스입니다.\n"
                                + "§e일반/고급 보물상자 일일 한도 2배\n"
                                + "§b상자 획득 수량 2배\n"
                                + "§b보물거미 지역별 일일 발동 한도 2배\n"
                                + "§b보물상자 드랍률 2배",
                        treasureActive,
                        "§a구매완료 §7(만료: §f" + treasureExpire + "§7)",
                        pl -> {
                            if (plugin.getTreasureEventManager() != null)
                                plugin.getTreasureEventManager().openPassPurchaseFromCashShop(pl);
                        }),
                passPair(p,
                        "필드보스 스캔 패스",
                        fieldBoss == null ? 0L : fieldBoss.scanPassPrice(),
                        "§d구매 시점부터 30일 동안 적용되는 시간제 패스입니다.\n"
                                + "§b필드보스 구조물 세부 목록에서 [구조물 스캔] 사용 가능\n"
                                + "§b저장된 좌표 끝의 [TP] 클릭 이동 가능\n"
                                + "§7스캔 쿨타임: §e15분\n"
                                + "§7TP 쿨타임: §e15분",
                        fieldBossActive,
                        "§a구매완료 §7(만료: §f" + fieldBossExpire + "§7)",
                        pl -> {
                            if (plugin.getFieldBossFinderManager() != null)
                                plugin.getFieldBossFinderManager().openScanPassPurchaseFromCashShop(pl);
                        }));

        addSpacerRow(out);

        addProductRow(out,
                passPair(p,
                        "시련의 탑 패스",
                        tower == null ? 0L : tower.passPrice(),
                        "§d구매 시점부터 30일 동안 적용되는 시간제 패스입니다.\n"
                                + "§f-시련의 탑 보상이 2배로 쌓입니다.\n\n"
                                + "§f-퍼펙트 기록 재입장 시작층 기준이 -20층에서 -5층으로 단축됩니다.",
                        towerActive,
                        "§a구매완료 §7(남은 시간: §f" + towerRemain + "§7)",
                        pl -> {
                            if (plugin.getInfiniteTowerManager() != null)
                                plugin.getInfiniteTowerManager().openPassPurchaseFromCashShop(pl);
                        }),
                passPair(p,
                        "노말 자원 패스",
                        EnhancementPass.normalResourcePassPrice(),
                        "§d영구 적용되는 자원 환급 패스입니다.\n"
                                + "§f강화에 사용한 자원 환급률: §e§l"
                                + EnhancementPass.currentRefundPercent(uuid) + "% §f-> §a§l"
                                + EnhancementPass.refundPercentAfterNormalPass(uuid) + "%\n"
                                + "§b이전에 사용한 자원도 환급 대상에 포함됩니다.",
                        normalResourceActive,
                        "§a구매완료 §7(영구 적용)",
                        EnhancementPass::openNormalPassPurchaseFromCashShop),
                passPair(p,
                        "프리미엄 자원 패스",
                        EnhancementPass.premiumResourcePassPrice(),
                        "§d영구 적용되는 자원 환급 패스입니다.\n"
                                + "§f강화에 사용한 자원 환급률: §e§l"
                                + EnhancementPass.currentRefundPercent(uuid) + "% §f-> §a§l"
                                + EnhancementPass.refundPercentAfterPremiumPass(uuid) + "%\n"
                                + "§b이전에 사용한 자원도 환급 대상에 포함됩니다.",
                        premiumResourceActive,
                        "§a구매완료 §7(영구 적용)",
                        EnhancementPass::openPremiumPassPurchaseFromCashShop));

        addSpacerRow(out);

        addProductRow(out,
                passPair(p,
                        "경험치 패스",
                        ExperiencePassManager.PRICE,
                        "§d구매 시점부터 30일 동안 적용되는 시간제 패스입니다.\n"
                                + "§e경험치 획득량 퍼센트가 30 증가합니다.",
                        experienceActive,
                        "§a구매완료 §7(만료: §f" + experienceExpire + "§7)",
                        pl -> {
                            if (plugin.getExperiencePassManager() != null)
                                plugin.getExperiencePassManager().openPurchaseFromCashShop(pl);
                        }));
    }

    private void addProduct(List<ActionButton> out, Player p, Tab tab, int page, String name, long price, String desc,
            boolean oneTime,
            String productKey, PurchaseExecutor reward, RewardPreviewSpec... previews) {
        ProductPair pair = productPair(p, tab, page, name, price, desc, oneTime, productKey, reward, previews);

        out.add(pair.nameButton());
        out.add(spacer());
        out.add(spacer());

        out.add(pair.priceButton());
        out.add(spacer());
        out.add(spacer());
    }

    private void addProductRow(List<ActionButton> out, ProductPair... pairs) {
        for (int i = 0; i < 3; i++) {
            out.add(i < pairs.length && pairs[i] != null ? pairs[i].nameButton() : spacer());
        }

        for (int i = 0; i < 3; i++) {
            out.add(i < pairs.length && pairs[i] != null ? pairs[i].priceButton() : spacer());
        }
    }

    private ProductPair productPair(Player p, Tab tab, int page, String name, long price, String desc, boolean oneTime,
            String productKey, PurchaseExecutor reward, RewardPreviewSpec... previews) {
        ProductView view = productView(p, productKey, oneTime, price);

        Component tooltip = legacy(name
                + "\n\n" + desc
                + (view.extra().isBlank() ? "" : "\n" + view.extra())
                + "\n\n§f§l가격: §a§l" + formatCash(price) + " 캐시");

        DialogAction clickAction = DialogAction.staticAction(ClickEvent.callback(a -> {
            if (!(a instanceof Player pl) || view.done())
                return;

            if ("general.normal_nick".equals(productKey)) {
                openNormalNickDialog(pl);
                return;
            }

            if ("general.premium_nick".equals(productKey)) {
                openPremiumNickDialog(pl);
                return;
            }

            openConfirm(pl, tab, page, name, price, desc, oneTime, purchaseKey(pl, productKey), reward, previews);
        }));

        ActionButton nameButton = ActionButton.builder(legacy(name))
                .tooltip(tooltip)
                .action(clickAction)
                .build();

        ActionButton priceButton = ActionButton.builder(legacy(view.priceLine()))
                .tooltip(tooltip)
                .action(clickAction)
                .build();

        return new ProductPair(nameButton, priceButton);
    }

    private ProductPair passPair(Player p, String name, long price, String desc, boolean active, String activeStatus,
            java.util.function.Consumer<Player> onPurchase) {
        String priceLine = active
                ? "§7구매 완료"
                : price > 0L ? "§f" + formatCash(price) + CASH_ICON : "§a무료";

        Component tooltip = legacy(name
                + "\n\n" + desc
                + "\n\n§f§l가격: " + (price > 0L ? "§a§l" + formatCash(price) + " 캐시" : "§a§l무료")
                + "\n§f§l상태: " + (active ? activeStatus : "§e구매 가능"));

        DialogAction clickAction = DialogAction.staticAction(ClickEvent.callback(a -> {
            if (!(a instanceof Player pl) || active || onPurchase == null)
                return;

            Bukkit.getScheduler().runTask(plugin, () -> onPurchase.accept(pl));
        }));

        ActionButton nameButton = ActionButton.builder(legacy(name))
                .tooltip(tooltip)
                .action(active ? null : clickAction)
                .build();

        ActionButton priceButton = ActionButton.builder(legacy(priceLine))
                .tooltip(tooltip)
                .action(active ? null : clickAction)
                .build();

        return new ProductPair(nameButton, priceButton);
    }

    private void openNormalNickDialog(Player p) {
        openNormalNickDialog(p, "");
    }

    private void openNormalNickDialog(Player p, String notice) {
        List<DialogBody> body = new ArrayList<>();

        body.add(DialogBody.plainMessage(legacy("§9닉네임 설정규칙: §f§l2§9~8자 한글,영어,숫자 가능 / 색코드, 특수문자, 공백 불가능\n"
                + "이외에도 운영자 사칭, 비속어, 성드립이 들어간 닉네임은 제재 대상입니다.\n\n"
                + "§7중복 체크는 색코드 제거 후 검사됩니다.\n"), 520));

        if (notice != null && !notice.isBlank()) {
            body.add(DialogBody.plainMessage(legacy(notice), 520));
        }

        ActionButton check = ActionButton.builder(Component.text("중복체크"))
                .action(DialogAction.customClick((view, a) -> {
                    if (!(a instanceof Player pl))
                        return;

                    String raw = Objects.toString(view.getText(INPUT_NORMAL_NICK), "").trim();

                    if (!isValidNormalNickname(raw)) {
                        openNormalNickDialog(pl, "§c닉네임 형식이 올바르지 않습니다. §7(2~8글자, 한글/영문/숫자만 가능)");
                        return;
                    }

                    String blockedWord = findImpersonationWord(raw);
                    if (blockedWord != null) {
                        openNormalNickDialog(pl, "§c금지단어: " + blockedWord);
                        return;
                    }

                    if (isPremiumNicknameTaken(raw, pl.getUniqueId())) {
                        openNormalNickDialog(pl, "§c이미 사용 중인 닉네임입니다: §f" + raw);
                        return;
                    }

                    openNormalConfirm(pl, raw);
                }, ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(3)).build()))
                .build();

        ActionButton back = ActionButton.builder(Component.text("이전"))
                .action(DialogAction.staticAction(ClickEvent.callback(a -> {
                    if (a instanceof Player pl) {
                        pl.showDialog(buildShop(pl, Tab.GENERAL, 1));
                    }
                })))
                .build();

        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("일반 닉네임 변경권"))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .inputs(List
                                .of(DialogInput.text(INPUT_NORMAL_NICK, Component.text("닉네임")).maxLength(8).build()))
                        .build())
                .type(DialogType.multiAction(List.of(check, back), null, 1))));
    }

    private void openNormalConfirm(Player p, String nick) {
        long have = plugin.getPlayerInfoManager().getCash(p);
        boolean enoughCash = have >= PRICE_NORMAL_NICK;

        ActionButton ok = enoughCash
                ? ActionButton
                        .builder(legacy("§f§l닉네임 변경하기 [ §a§l-" + formatCash(PRICE_NORMAL_NICK) + CASH_ICON + " §f§l]"))
                        .action(DialogAction.staticAction(ClickEvent.callback(a -> {
                            if (!(a instanceof Player pl))
                                return;

                            if (!plugin.getPlayerInfoManager().takeCash(pl.getUniqueId(), PRICE_NORMAL_NICK,
                                    "일반 닉네임 변경권")) {
                                openNormalConfirm(pl, nick);
                                return;
                            }

                            String beforeNick = plugin.getPlayerInfoManager().getDisplayNickname(pl.getUniqueId());
                            plugin.getPlayerInfoManager().setCustomNickname(pl.getUniqueId(), nick);
                            long afterCash = plugin.getPlayerInfoManager().getCash(pl);
                            if (plugin.getGameLogManager() != null) {
                                plugin.getGameLogManager().nickname(pl, "normal", beforeNick, nick, PRICE_NORMAL_NICK,
                                        afterCash);
                            }
                            pl.sendMessage("§7[ §2캐시상점 §7]§f 일반 닉네임 변경권 §f구매 완료!");
                            pl.sendMessage(legacy("§7변경된 닉네임: §f" + nick));
                            pl.showDialog(buildShop(pl, Tab.GENERAL, 1));
                        })))
                        .build()
                : cashChargeButton(pl -> openNormalConfirm(pl, nick));

        ActionButton cancel = ActionButton.builder(Component.text("취소"))
                .action(DialogAction.staticAction(ClickEvent.callback(a -> {
                    if (a instanceof Player pl) {
                        openNormalNickDialog(pl);
                    }
                })))
                .build();

        Component body = legacy("닉네임을\n\n§f" + nick + "\n\n§f으로 변경하시겠습니까?"
                + buildConfirmCashInfo(have, PRICE_NORMAL_NICK, "변경"));

        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("닉네임 확인"))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(body, 520)))
                        .build())
                .type(DialogType.confirmation(ok, cancel))));
    }

    private boolean isValidNormalNickname(String raw) {
        if (raw == null)
            return false;

        String value = raw.trim();

        if (value.length() < 2 || value.length() > 8)
            return false;
        if (!value.matches("^[A-Za-z0-9가-힣]+$"))
            return false;

        for (int i = 0; i < value.length(); i++) {
            if (!isPremiumNicknameChar(value.charAt(i))) {
                return false;
            }
        }

        return true;
    }

    private ProductView productView(Player p, String productKey, boolean oneTime, long price) {
        if (productKey.startsWith("event.")) {
            ensureEventMeta(p, productKey);
        }

        String key = purchaseKey(p, productKey);
        boolean done = oneTime && isPurchased(p, key);

        boolean eventExpired = isEventExpired(p, productKey);
        if (eventExpired) {
            done = true;
        }
        if (price <= 0L) {
            done = true;
        }

        String priceLine = done ? "§7구매 완료" : "§f" + formatCash(price) + CASH_ICON;
        if (eventExpired) {
            priceLine = "§7판매 종료";
        } else if (price <= 0L) {
            priceLine = "§7구매 불가";
        }

        return new ProductView(priceLine, done, eventRemainingText(p, productKey));
    }

    private long farmSizePackagePrice(Player player) {
        IslandManager islandManager = plugin.getIslandManager();
        if (player == null || islandManager == null)
            return 0L;
        return farmPackageAxisDetail(islandManager.getBorderStage(player.getUniqueId())).salePrice()
                + farmPackageAxisDetail(islandManager.getBuildHeightStage(player.getUniqueId())).salePrice();
    }

    private String farmSizePackageDescription(Player player) {
        IslandManager islandManager = plugin.getIslandManager();
        if (player == null || islandManager == null) {
            return "§f팜 넓이, 높이를 10번 확장 구매 비용을 §e10% 할인§f해서 판매합니다.";
        }

        FarmPackageDetail border = farmPackageAxisDetail(islandManager.getBorderStage(player.getUniqueId()));
        FarmPackageDetail height = farmPackageAxisDetail(islandManager.getBuildHeightStage(player.getUniqueId()));
        long originalTotal = border.originalPrice() + height.originalPrice();
        long saleTotal = border.salePrice() + height.salePrice();

        return "§f팜 넓이, 높이를 10번 확장 구매 비용을 §e10% 할인§f해서 판매합니다.\n"
                + "§f이미 확장한 비용만큼 차감된 가격으로 판매됩니다.\n\n"
                + "§7넓이 구매 횟수: §e" + border.buyCount() + "회"
                + " §8| §7원가: §f" + formatCash(border.originalPrice()) + CASH_ICON
                + " §8| §7할인가: §a" + formatCash(border.salePrice()) + CASH_ICON + "\n"
                + "§7높이 구매 횟수: §e" + height.buyCount() + "회"
                + " §8| §7원가: §f" + formatCash(height.originalPrice()) + CASH_ICON
                + " §8| §7할인가: §a" + formatCash(height.salePrice()) + CASH_ICON + "\n"
                + "§7총 원가: §f" + formatCash(originalTotal) + CASH_ICON
                + " §8| §7총 할인가: §a" + formatCash(saleTotal) + CASH_ICON + "\n\n"
                + "§f넓이랑 높이 둘 다 10번 이상 확장했으면 구매가 불가능합니다.";
    }

    private FarmPackageDetail farmPackageAxisDetail(int currentStage) {
        int bought = Math.max(0, Math.min(10, currentStage - 1));
        int buyCount = Math.max(0, 10 - bought);
        if (buyCount <= 0)
            return new FarmPackageDetail(0, 0L, 0L);

        long originalRemaining = 0L;
        for (int stage = bought + 1; stage <= 10; stage++) {
            originalRemaining += FarmShopDialogUI.expansionCashPrice(stage);
        }

        long discountedFull = 0L;
        for (int stage = 1; stage <= 10; stage++) {
            discountedFull += discountedExpansionCashPrice(stage);
        }
        long axisPackageBase = roundUpTo(discountedFull, 1000L);

        long alreadyDiscounted = 0L;
        for (int stage = 1; stage <= bought; stage++) {
            alreadyDiscounted += discountedExpansionCashPrice(stage);
        }
        return new FarmPackageDetail(buyCount, originalRemaining, Math.max(0L, axisPackageBase - alreadyDiscounted));
    }

    private long discountedExpansionCashPrice(int stage) {
        return Math.round(FarmShopDialogUI.expansionCashPrice(stage) * 0.9);
    }

    private long roundUpTo(long value, long unit) {
        if (value <= 0L || unit <= 1L)
            return value;
        return ((value + unit - 1L) / unit) * unit;
    }

    private boolean buyFarmSizePackage(Player player) {
        IslandManager islandManager = plugin.getIslandManager();
        if (player == null || islandManager == null)
            return false;
        UUID owner = player.getUniqueId();
        boolean changed = false;
        int targetStage = 11;
        if (islandManager.getBorderStage(owner) < targetStage) {
            islandManager.setBorderStage(owner, targetStage);
            changed = true;
        }
        if (islandManager.getBuildHeightStage(owner) < targetStage) {
            islandManager.setBuildHeightStage(owner, targetStage);
            changed = true;
        }
        if (!changed) {
            player.sendMessage("§c이미 팜 넓이와 높이를 10번 이상 확장했습니다.");
            return false;
        }
        player.sendMessage("§a팜 크기 패키지를 적용했습니다. §7(넓이/높이 10회 확장 기준)");
        return true;
    }

    private boolean buyTemplateGoldSet(Player player) {
        if (player == null)
            return false;
        if (countEmptySlots(player) < 10) {
            player.sendMessage("§c인벤토리 빈칸(장비칸/왼손칸 제외) 10칸이 필요합니다.");
            return false;
        }

        List<ItemStack> templates = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            templates.add(SmithingTemplateEnhancementManager.createRandomTrailRuinsRuleTemplateItem());
        }

        long beforeGold = plugin.getPlayerInfoManager().getMoney(player);
        if (!plugin.getPlayerInfoManager().addMoney(player, 100_000L)) {
            player.sendMessage("§c골드 지급에 실패했습니다.");
            return false;
        }
        long afterGold = plugin.getPlayerInfoManager().getMoney(player);
        player.getInventory().addItem(templates.toArray(ItemStack[]::new));
        player.sendMessage(legacy("§7[§6캐시상점§7] §f§l형판 §a§l10개§f를 받았습니다."));
        player.sendMessage(legacy("§7[§6캐시상점§7] §f§l골드 §a§l" + formatCash(100_000L)
                + "§e💰§f를 받았습니다. §7(보유량: §f" + formatCash(beforeGold)
                + "§e💰 §7→ §f" + formatCash(afterGold) + "§e💰§7)"));
        return true;
    }

    private boolean buyWeeklyExperienceElixirs(Player player) {
        if (player == null || plugin.getPlayerStateManager() == null)
            return false;
        if (countEmptySlots(player) < 1) {
            player.sendMessage("§c인벤토리 빈칸 1칸이 필요합니다.");
            return false;
        }

        ItemStack elixirs = plugin.getPlayerStateManager().getBuffManager()
                .createExperienceElixir(100, 10);
        elixirs.setAmount(10);
        if (!player.getInventory().addItem(elixirs).isEmpty()) {
            player.sendMessage("§c경험의 비약을 지급할 인벤토리 공간이 부족합니다.");
            return false;
        }
        player.sendMessage(legacy("§7[§6캐시상점§7] §b경험의 비약 100% (10분) §f10개를 받았습니다."));
        return true;
    }

    private void openConfirm(Player p, Tab tab, int page, String name, long price, String desc,
            boolean oneTime, String key, PurchaseExecutor reward, RewardPreviewSpec... previews) {
        long have = plugin.getPlayerInfoManager().getCash(p);
        boolean enoughCash = have >= price;
        String ownedPreview = buildOwnedPreviewLine(p, previews);

        Component body = legacy(desc
                + (ownedPreview.isBlank() ? "" : "\n\n" + ownedPreview)
                + buildConfirmCashInfo(have, price, "구매"));

        ActionButton buy = enoughCash
                ? ActionButton.builder(legacy("§f§l구매 [ §a§l-" + formatCash(price) + CASH_ICON + " §f§l]"))
                        .action(DialogAction.staticAction(ClickEvent.callback(a -> {
                            if (!(a instanceof Player pl))
                                return;

                            if (!plugin.getPlayerInfoManager().takeCash(pl.getUniqueId(), price, name)) {
                                openConfirm(pl, tab, page, name, price, desc, oneTime, key, reward, previews);
                                return;
                            }

                            boolean ok = reward.execute(pl);
                            if (!ok) {
                                plugin.getPlayerInfoManager().addCash(pl.getUniqueId(), price);
                                pl.showDialog(buildShop(pl, tab, page));
                                return;
                            }

                            if (oneTime) {
                                markPurchased(pl, key);
                            }

                            String prefix = "purchases." + pl.getUniqueId() + ".";
                            if (key.startsWith(prefix)) {
                                ensureEventMeta(pl, key.substring(prefix.length()));
                            }

                            pl.sendMessage("§7[ §2캐시상점 §7]§f " + name + " §f구매 완료! \n§7             잔여 캐시: "
                                    + formatCash(plugin.getPlayerInfoManager().getCash(pl)) + CASH_ICON);

                            pl.showDialog(buildShop(pl, tab, page));
                        })))
                        .build()
                : cashChargeButton(pl -> openConfirm(pl, tab, page, name, price, desc, oneTime, key, reward, previews));

        ActionButton cancel = ActionButton.builder(Component.text("취소"))
                .action(DialogAction.staticAction(ClickEvent.callback(a -> {
                    if (a instanceof Player pl) {
                        pl.showDialog(buildShop(pl, tab, page));
                    }
                })))
                .build();

        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text(name))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(body, 520)))
                        .build())
                .type(DialogType.confirmation(buy, cancel))));
    }

    private String afterCashColor(long afterCash) {
        return afterCash < 0 ? "§c§l" : "§2§l";
    }

    private String buildConfirmCashInfo(long have, long price, String actionWord) {
        long after = have - price;

        return "\n\n§f§l가격: §a§l" + formatCash(price) + CASH_ICON
                + "\n§7현재 보유 캐시: §a" + formatCash(have) + CASH_ICON
                + "\n§7구매시 보유 캐시: " + afterCashColor(after) + formatCash(after) + CASH_ICON
                + (after < 0
                        ? "\n\n§c캐시가 모자랍니다."
                        : "\n\n§7※" + actionWord + " 버튼을 누르면 캐시가 차감되고 아이템이 지급됩니다.");
    }

    private ActionButton cashChargeButton(java.util.function.Consumer<Player> afterCharge) {
        return ActionButton.builder(legacy("§a§l캐시충전"))
                .action(DialogAction.staticAction(ClickEvent.callback(a -> {
                    if (!(a instanceof Player pl))
                        return;

                    Bukkit.getScheduler().runTask(plugin,
                            () -> plugin.getCashChargeDialog().open(pl, () -> afterCharge.accept(pl)));
                })))
                .build();
    }

    private RewardPreviewSpec energyPreview(int amount) {
        return new RewardPreviewSpec("에너지", amount, "getEnergyPoints", "getEnergyPoint", "getEnergy");
    }

    private RewardPreviewSpec skillTicketPreview(int amount) {
        return new RewardPreviewSpec("스킬뽑기권", amount, "getSkillDrawTickets", "getSkillDrawTicket");
    }

    private RewardPreviewSpec petTicketPreview(int amount) {
        return new RewardPreviewSpec("펫뽑기권", amount, "getPetDrawTickets", "getPetDrawTicket");
    }

    private RewardPreviewSpec abilityPointPreview(int amount) {
        return new RewardPreviewSpec("어빌리티 포인트", amount, "getAbilityPoints", "getAbilityPoint");
    }

    private String buildOwnedPreviewLine(Player p, RewardPreviewSpec... previews) {
        if (previews == null || previews.length == 0)
            return "";

        List<String> parts = new ArrayList<>();

        for (RewardPreviewSpec preview : previews) {
            if (preview == null)
                continue;

            int before = readPlayerInfoInt(p, preview.getterNames());
            int after = before + preview.addAmount();

            parts.add("§f" + preview.label() + " §7" + formatCash(before) + " §7→ §6§l" + formatCash(after));
        }

        if (parts.isEmpty())
            return "";

        return "§6구매 시\n" + String.join("\n ", parts);
    }

    private int readPlayerInfoInt(Player p, String... methodNames) {
        Object manager = plugin.getPlayerInfoManager();
        if (manager == null || methodNames == null)
            return 0;

        for (String methodName : methodNames) {
            if (methodName == null || methodName.isBlank())
                continue;

            Integer byPlayer = invokeIntGetter(manager, methodName, Player.class, p);
            if (byPlayer != null)
                return byPlayer;

            Integer byUuid = invokeIntGetter(manager, methodName, UUID.class, p.getUniqueId());
            if (byUuid != null)
                return byUuid;
        }

        return 0;
    }

    private Integer invokeIntGetter(Object target, String methodName, Class<?> paramType, Object arg) {
        try {
            Object value = target.getClass().getMethod(methodName, paramType).invoke(target, arg);

            if (value instanceof Number n) {
                return n.intValue();
            }

            if (value instanceof String s) {
                try {
                    return Integer.parseInt(s);
                } catch (NumberFormatException ignored) {
                    return null;
                }
            }
        } catch (ReflectiveOperationException | SecurityException ignored) {
            return null;
        }

        return null;
    }

    private void openPremiumNickDialog(Player p) {
        openPremiumNickDialog(p, "");
    }

    private void openPremiumNickDialog(Player p, String notice) {
        List<DialogBody> body = new ArrayList<>();

        body.add(DialogBody.plainMessage(legacy("§9닉네임 설정규칙: §f§l1§9~8자 한글,영어,숫자 가능 / 특수문자, 공백 불가능\n"
                + "이외에도 운영자 사칭, 비속어, 성드립이 들어간 닉네임은 제재 대상입니다.\n\n"
                + "§f색코드 사용법: §e&0~&9, &a~&f\n"
                + "§7예시:\n"
                + "§f&0test → §0test§f\n"
                + "&1test → §1test§f\n"
                + "&2test → §2test§f\n"
                + "&3test → §3test§f\n"
                + "&4test → §4test§f\n"
                + "&5test → §5test§f\n"
                + "&6test → §6test§f\n"
                + "&7test → §7test§f\n"
                + "&8test → §8test§f\n"
                + "&9test → §9test§f\n"
                + "&atest → §atest§f\n"
                + "&btest → §btest§f\n"
                + "&ctest → §ctest§f\n"
                + "&dtest → §dtest§f\n"
                + "&etest → §etest§f\n"
                + "&ftest → §ftest§f\n\n"
                + "§7중복 체크는 색코드 제거 후 검사됩니다.\n"
                + "§7색코드는 여러 번 사용 가능하지만 연속 사용은 불가능합니다.\n"
                + "§f&0t&1e&2s&3t §a§lO     §f&0&1&2&3test §4§lX"), 520));

        if (notice != null && !notice.isBlank()) {
            body.add(DialogBody.plainMessage(legacy(notice), 520));
        }

        ActionButton check = ActionButton.builder(Component.text("중복체크"))
                .action(DialogAction.customClick((view, a) -> {
                    if (!(a instanceof Player pl))
                        return;

                    String raw = Objects.toString(view.getText(INPUT_NICK), "").trim();
                    String stripped = stripColor(raw);

                    if (!isValidPremium(raw, stripped)) {
                        openPremiumNickDialog(pl,
                                "§c닉네임 형식이 올바르지 않습니다. §7(& 색코드 제외 1~8글자, 한글/영문/숫자만 가능, 색코드 연속 사용 불가)");
                        return;
                    }

                    if (containsImpersonationWord(stripped)) {
                        openPremiumNickDialog(pl, "§c운영자 사칭으로 오해될 수 있는 닉네임은 사용할 수 없습니다.");
                        return;
                    }

                    if (isPremiumNicknameTaken(stripped, pl.getUniqueId())) {
                        openPremiumNickDialog(pl, "§c이미 사용 중인 닉네임입니다: §f" + stripped);
                        return;
                    }

                    openPremiumConfirm(pl, raw);
                }, ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(3)).build()))
                .build();

        ActionButton back = ActionButton.builder(Component.text("이전"))
                .action(DialogAction.staticAction(ClickEvent.callback(a -> {
                    if (a instanceof Player pl) {
                        pl.showDialog(buildShop(pl, Tab.GENERAL, 1));
                    }
                })))
                .build();

        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("프리미엄 닉네임 변경권"))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .inputs(List.of(DialogInput.text(INPUT_NICK, Component.text("닉네임")).maxLength(25).build()))
                        .build())
                .type(DialogType.multiAction(List.of(check, back), null, 1))));
    }

    private boolean containsImpersonationWord(String nickname) {
        if (nickname == null)
            return false;

        String normalized = nickname
                .toLowerCase(Locale.ROOT)
                .replace(" ", "")
                .replace("_", "")
                .replace("-", "");

        for (String word : BLOCKED_IMPERSONATION_WORDS) {
            String blocked = word
                    .toLowerCase(Locale.ROOT)
                    .replace(" ", "")
                    .replace("_", "")
                    .replace("-", "");

            if (normalized.contains(blocked)) {
                return true;
            }
        }

        return false;
    }

    private void openPremiumConfirm(Player p, String nick) {
        long have = plugin.getPlayerInfoManager().getCash(p);
        boolean enoughCash = have >= PRICE_PREMIUM_NICK;

        String cleanedNick = removeTrailingColorCodes(nick);
        String coloredNick = applyPremiumColorCodes(cleanedNick);
        String strippedNick = stripColor(cleanedNick);

        ActionButton ok = enoughCash
                ? ActionButton
                        .builder(legacy("§f§l닉네임 변경하기 [ §a§l-" + formatCash(PRICE_PREMIUM_NICK) + CASH_ICON + " §f§l]"))
                        .action(DialogAction.staticAction(ClickEvent.callback(a -> {
                            if (!(a instanceof Player pl))
                                return;

                            if (!plugin.getPlayerInfoManager().takeCash(pl.getUniqueId(), PRICE_PREMIUM_NICK,
                                    "프리미엄 닉네임 변경권")) {
                                openPremiumConfirm(pl, nick);
                                return;
                            }

                            String beforeNick = plugin.getPlayerInfoManager().getDisplayNickname(pl.getUniqueId());
                            plugin.getPlayerInfoManager().setCustomNickname(pl.getUniqueId(), coloredNick);
                            long afterCash = plugin.getPlayerInfoManager().getCash(pl);
                            if (plugin.getGameLogManager() != null) {
                                plugin.getGameLogManager().nickname(pl, "premium", beforeNick, coloredNick,
                                        PRICE_PREMIUM_NICK, afterCash);
                            }
                            pl.sendMessage("§7[ §2캐시상점 §7]§f 프리미엄 닉네임 변경권 §f구매 완료!");
                            pl.sendMessage(legacy("§7변경된 닉네임: §f" + coloredNick));
                            pl.showDialog(buildShop(pl, Tab.GENERAL, 1));
                        })))
                        .build()
                : cashChargeButton(pl -> openPremiumConfirm(pl, nick));

        ActionButton cancel = ActionButton.builder(Component.text("취소"))
                .action(DialogAction.staticAction(ClickEvent.callback(a -> {
                    if (a instanceof Player pl) {
                        openPremiumNickDialog(pl);
                    }
                })))
                .build();

        Component body = legacy("닉네임을\n\n§f" + coloredNick + "\n\n§f으로 변경하시겠습니까?\n\n"
                + "§7색코드 제외 닉네임: §f" + strippedNick
                + buildConfirmCashInfo(have, PRICE_PREMIUM_NICK, "변경"));

        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("닉네임 확인"))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(body, 520)))
                        .build())
                .type(DialogType.confirmation(ok, cancel))));
    }

    private ActionButton spacer() {
        return ActionButton.builder(Component.text(" ")).width(1).build();
    }

    private void addSpacerRow(List<ActionButton> out) {
        out.add(spacer());
        out.add(spacer());
        out.add(spacer());
    }

    private Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }

    private String formatCash(long value) {
        return CASH_FORMAT.format(value);
    }

    private String itemLabel(String base, int amount, String icon) {
        return "§f" + base + " " + formatCash(amount) + icon;
    }

    private boolean isPremiumNicknameTaken(String strippedCandidate, UUID excludeUuid) {
        String target = strippedCandidate == null ? "" : strippedCandidate.trim().toLowerCase(Locale.ROOT);
        if (target.isBlank())
            return true;

        for (UUID uuid : plugin.getPlayerInfoManager().getYml().getAllUuids()) {
            if (excludeUuid != null && excludeUuid.equals(uuid))
                continue;

            String custom = plugin.getPlayerInfoManager().getYml().getCustomNickname(uuid);
            if (custom == null || custom.isBlank())
                continue;

            String strippedExisting = stripColor(custom).trim().toLowerCase(Locale.ROOT);
            if (strippedExisting.equals(target))
                return true;
        }

        return false;
    }

    private String findImpersonationWord(String nickname) {
        if (nickname == null)
            return null;

        String normalized = nickname
                .toLowerCase(Locale.ROOT)
                .replace(" ", "")
                .replace("_", "")
                .replace("-", "");

        for (String word : BLOCKED_IMPERSONATION_WORDS) {
            String blocked = word
                    .toLowerCase(Locale.ROOT)
                    .replace(" ", "")
                    .replace("_", "")
                    .replace("-", "");

            if (normalized.contains(blocked)) {
                return word; // 원래 등록해둔 금지단어 그대로 표시
            }
        }

        return null;
    }

    private String stripColor(String in) {
        String value = in == null ? "" : in;

        // 새 방식: &a, &1 등 제거
        value = COLOR_CODE.matcher(value).replaceAll("");

        // 예전 방식으로 이미 저장된 §a 닉네임도 중복검사용으로 제거
        value = OLD_SECTION_COLOR_CODE.matcher(value).replaceAll("");

        return value;
    }

    private String removeTrailingColorCodes(String in) {
        if (in == null)
            return "";

        String value = in.trim();

        while (value.length() >= 2) {
            int len = value.length();
            char c = value.charAt(len - 2);
            char n = Character.toLowerCase(value.charAt(len - 1));

            if (c == '&' && ((n >= '0' && n <= '9') || (n >= 'a' && n <= 'f'))) {
                value = value.substring(0, len - 2).trim();
                continue;
            }

            break;
        }

        return value;
    }

    private String applyPremiumColorCodes(String in) {
        if (in == null)
            return "";

        StringBuilder out = new StringBuilder();

        for (int i = 0; i < in.length(); i++) {
            char c = in.charAt(i);

            if (c == '&' && i + 1 < in.length()) {
                char n = Character.toLowerCase(in.charAt(i + 1));

                if ((n >= '0' && n <= '9') || (n >= 'a' && n <= 'f')) {
                    out.append('§').append(n);
                    i++;
                    continue;
                }
            }

            out.append(c);
        }

        return out.toString();
    }

    private boolean isValidPremium(String raw, String stripped) {
        if (raw == null)
            return false;
        if (raw.isBlank())
            return false;

        // 기존 § 직접 입력 금지
        if (raw.indexOf('§') >= 0)
            return false;

        // &a&b닉네임 같은 연속 색코드 금지
        if (CONSECUTIVE_COLOR_CODE.matcher(raw).find())
            return false;

        // 색코드 제외 실제 닉네임 길이 1~8
        if (stripped.length() < 1 || stripped.length() > 8)
            return false;

        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);

            if (c == '&') {
                if (i + 1 >= raw.length())
                    return false;

                char n = Character.toLowerCase(raw.charAt(i + 1));

                if (!((n >= '0' && n <= '9') || (n >= 'a' && n <= 'f'))) {
                    return false;
                }

                i++;
                continue;
            }

            if (!isPremiumNicknameChar(c)) {
                return false;
            }
        }

        return stripped.matches("^[A-Za-z0-9가-힣]+$");
    }

    private boolean isPremiumNicknameChar(char c) {
        return (c >= 'A' && c <= 'Z')
                || (c >= 'a' && c <= 'z')
                || (c >= '0' && c <= '9')
                || (c >= '가' && c <= '힣');
    }

    private int countEmptySlots(Player p) {
        int empty = 0;
        ItemStack[] c = p.getInventory().getStorageContents();

        for (ItemStack i : c) {
            if (i == null || i.getType().isAir()) {
                empty++;
            }
        }

        return empty;
    }

    private ItemStack createBeginnerArmorPiece(Player player, Material material) {
        ItemStack item = new ItemStack(material, 1);
        EnhanceInfo.Profile profile = EnhanceInfo.match(item);
        if (profile == null)
            return item;

        EnhanceInfo.ensure(item, profile);
        EnhanceInfo.bindOwner(player, item);

        for (EnhanceInfo.Res res : profile.resources) {
            int level = Math.min(20, profile.maxLevel);
            int value = profile.valueForLevel(res, level);

            EnhanceInfo.setLevelAndValue(item, profile, res, level, value);
            profile.applyUpgrade(item, res);
        }

        // 에너지 레벨만 2로 설정하고, 스탯 옵션은 부여하지 않음
        SpecialEnchant.setEnergyLevelDirect(item, 2);
        forceGoodAttackEnergyLines(item);

        EnhanceInfo.recomputeTotalAndLore(item, profile);

        return item;
    }

    private void forceGoodAttackEnergyLines(ItemStack item) {
        if (item == null)
            return;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer dc = meta.getPersistentDataContainer();
        double attackValue = SpecialEnchant.level2GoodAttackValue();

        dc.set(new NamespacedKey(plugin, "energy_attack_1"), PersistentDataType.DOUBLE, attackValue);
        dc.set(new NamespacedKey(plugin, "energy_attack_1_c"), PersistentDataType.INTEGER, 3);
        dc.set(new NamespacedKey(plugin, "energy_attack_2"), PersistentDataType.DOUBLE, attackValue);
        dc.set(new NamespacedKey(plugin, "energy_attack_2_c"), PersistentDataType.INTEGER, 3);
        dc.remove(new NamespacedKey(plugin, "energy_pending"));

        item.setItemMeta(meta);
    }

    private String purchaseKey(Player p, String productKey) {
        return "purchases." + p.getUniqueId() + "." + productKey;
    }

    private String scopedPurchaseKey(Player p, String baseKey) {
        if (baseKey.startsWith("purchases." + p.getUniqueId() + ".weekly.")) {
            return baseKey + "." + yml.getString("period.week", "none");
        }

        if (baseKey.startsWith("purchases." + p.getUniqueId() + ".monthly.")) {
            return baseKey + "." + yml.getString("period.month", "none");
        }

        return baseKey;
    }

    private boolean isPurchased(Player p, String baseKey) {
        String scopedKey = scopedPurchaseKey(p, baseKey);

        if (yml.getBoolean(scopedKey + ".bought", false))
            return true;

        if (yml.isBoolean(scopedKey) && yml.getBoolean(scopedKey, false))
            return true;

        return yml.isSet(scopedKey + ".time");
    }

    private void markPurchased(Player p, String baseKey) {
        String scopedKey = scopedPurchaseKey(p, baseKey);

        yml.set(scopedKey + ".bought", true);
        yml.set(scopedKey + ".time", System.currentTimeMillis());

        save();
    }

    private int totalPages(Tab tab) {
        if (tab == Tab.GENERAL)
            return 2;
        return 1;
    }

    private void ensureEventMeta(Player p, String productKey) {
        if (!productKey.startsWith("event."))
            return;

        String root = "events." + p.getUniqueId() + "." + productKey;

        if (!yml.isSet(root + ".type")) {
            yml.set(root + ".type", "ONCE_PER_PLAYER");
        }

        if (yml.isSet(root + ".duration_hours")) {
            yml.set(root + ".duration_hours", null);
        }

        if (yml.isSet(root + ".start_at")) {
            yml.set(root + ".start_at", null);
        }

        save();
    }

    private boolean isEventExpired(Player p, String productKey) {
        if (!productKey.startsWith("event."))
            return false;

        String root = "events." + p.getUniqueId() + "." + productKey;
        String type = yml.getString(root + ".type", "ONCE_PER_PLAYER");

        if (!"LIMIT_24H".equalsIgnoreCase(type))
            return false;

        long start = yml.getLong(root + ".start_at", 0L);
        int hours = yml.getInt(root + ".duration_hours", 24);

        if (start <= 0) {
            yml.set(root + ".start_at", Instant.now().toEpochMilli());
            yml.set(root + ".duration_hours", hours);
            save();
            return false;
        }

        return Instant.now().toEpochMilli() > start + (hours * 3600_000L);
    }

    private String eventRemainingText(Player p, String productKey) {
        if (!productKey.startsWith("event."))
            return "";

        String root = "events." + p.getUniqueId() + "." + productKey;
        String type = yml.getString(root + ".type", "ONCE_PER_PLAYER");

        if (!"LIMIT_24H".equalsIgnoreCase(type))
            return "";

        long start = yml.getLong(root + ".start_at", 0L);
        int hours = yml.getInt(root + ".duration_hours", 24);

        if (start <= 0)
            return "§7판매 남은 시간: 계산 중";

        long end = start + hours * 3600_000L;
        long remainMs = Math.max(0L, end - Instant.now().toEpochMilli());
        long remainMin = remainMs / 60000L;
        long h = remainMin / 60L;
        long m = remainMin % 60L;

        return "§7판매 남은 시간: " + h + "시간 " + m + "분";
    }

    public PeriodResetResult resetPeriodIfNeeded(boolean announce) {
        LocalDate now = LocalDate.now(KST);
        String weekKey = resolveWeeklyKey(now);
        String monthKey = String.format(Locale.KOREA, "%d-%02d", now.getYear(), now.getMonthValue());
        boolean weeklyReset = false;
        boolean monthlyReset = false;

        if (!weekKey.equals(yml.getString("period.week", ""))) {
            yml.set("period.week", weekKey);
            yml.set("weekly", null);
            weeklyReset = true;
        }

        if (!monthKey.equals(yml.getString("period.month", ""))) {
            yml.set("period.month", monthKey);
            yml.set("monthly", null);
            monthlyReset = true;
        }

        save();
        if (announce)
            announcePeriodReset(weeklyReset, monthlyReset);
        return new PeriodResetResult(weeklyReset, monthlyReset);
    }

    private void startPeriodTask() {
        if (periodTask != null)
            periodTask.cancel();
        periodTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> resetPeriodIfNeeded(true), 20L * 30L, 20L * 60L);
    }

    public void shutdown() {
        if (periodTask != null) {
            periodTask.cancel();
            periodTask = null;
        }
    }

    private void announcePeriodReset(boolean weeklyReset, boolean monthlyReset) {
        if (weeklyReset) {
            Bukkit.broadcastMessage("§7[§a상점§7] §e주간 상점 구매 제한이 초기화되었습니다.");
        }
        if (monthlyReset) {
            Bukkit.broadcastMessage("§7[§a상점§7] §e월간 상점 구매 제한이 초기화되었습니다. §7(매월 1일 00:00)");
        }
    }

    private String resolveWeeklyKey(LocalDate now) {
        if (plugin.getMiningWorldManager() != null && plugin.getMiningWorldManager().getCurrentWorldTime() != null) {
            LocalDate d = plugin.getMiningWorldManager().getCurrentWorldTime().toLocalDate();
            return "mining-" + d;
        }

        int week = now.get(WeekFields.of(Locale.KOREA).weekOfWeekBasedYear());
        return now.getYear() + "-W" + week;
    }

    private void load() {
        if (!file.exists()) {
            try {
                file.getParentFile().mkdirs();
                file.createNewFile();
            } catch (IOException ignored) {
            }
        }

        yml = YamlConfiguration.loadConfiguration(file);
    }

    private void save() {
        try {
            yml.save(file);
        } catch (IOException ignored) {
        }
    }
}
