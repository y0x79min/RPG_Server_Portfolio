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
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterStats;
import org.y0x79min.rPG_Server.cash.CashPurchaseFormat;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfo;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoYml;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public class AttendanceManager implements org.bukkit.event.Listener {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter YM_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    private static final int MAX_DAY = 28;
    private static final int REQUIRED_KILLS = 30;
    private static final long EXTRA_CLAIM_PRICE = 300L;
    private static final long PASS_PRICE = 4_900L;
    private static final int LEGACY_PASS_REWARD_MULTIPLIER = 3;
    private static final int NEW_PASS_REWARD_MULTIPLIER = 2;
    private static final YearMonth DRAW_TICKET_REWARD_CHANGE_MONTH = YearMonth.of(2026, 7);

    private final RPG_Server plugin;
    private final PlayerInfoYml playerInfoYml;

    public AttendanceManager(RPG_Server plugin, PlayerInfoYml playerInfoYml) {
        this.plugin = plugin;
        this.playerInfoYml = playerInfoYml;
    }

    public void init() {
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void handleMonsterDeathForAttendance(Player killer, MonsterInstance mi) {
        if (killer == null || mi == null) return;
        if (!killer.isOnline()) return;

        MonsterStats ms = mi.getStats();
        if (ms == null) return;

        UUID uuid = killer.getUniqueId();

        ensureAttendanceDefaults(killer);
        resetIfNewMonth(uuid);

        // 출석패스 보유자는 출석 퀘스트 면제
        if (hasPass(uuid)) return;

        PlayerState ps = plugin.getPlayerStateManager().getState(uuid);
        if (ps == null) return;

        // 레벨범위 몬스터만 인정
        if (!MonsterLevelRange.isWithin(ps, ms)) return;

        String todayText = today().format(DATE_FMT);
        String lastClaimDate = getLastClaimDate(uuid);

        // 오늘 이미 기본 출석 보상을 받았으면 내일치 선충전 방지
        if (todayText.equals(lastClaimDate)) return;

        if (getRewardDay(uuid) >= todayLimit()) return;

        int current = getKillCount(uuid);
        if (current >= REQUIRED_KILLS) return;

        int after = current + 1;
        setKillCount(uuid, after);

        if (after == REQUIRED_KILLS) {
            killer.sendMessage("§a몬스터 출석 조건 완료! §f통합메뉴에서 출석체크를 하세요.");
            killer.playSound(killer.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
        }
    }

    public void open(Player player, String message) {
        ensureAttendanceDefaults(player);

        UUID uuid = player.getUniqueId();
        resetIfNewMonth(uuid);

        LocalDate today = today();
        int claimedDay = getRewardDay(uuid);
        int killCount = getKillCount(uuid);
        boolean pass = hasPass(uuid);

        List<DialogBody> body = new ArrayList<>();

        if (message != null && !message.isBlank()) {
            body.add(DialogBody.plainMessage(
                    Component.text(message, NamedTextColor.GREEN).decorate(TextDecoration.BOLD),
                    500
            ));
        }

        body.add(DialogBody.plainMessage(
                Component.text("오늘 날짜: ", NamedTextColor.WHITE)
                        .append(Component.text(today.format(DateTimeFormatter.ofPattern("yyyy년 M월 d일")), NamedTextColor.YELLOW)
                                .decorate(TextDecoration.BOLD)),
                500
        ));

        body.add(DialogBody.plainMessage(
                Component.text("출석일자: ", NamedTextColor.WHITE)
                        .append(Component.text(claimedDay + "일", NamedTextColor.GREEN).decorate(TextDecoration.BOLD)),
                500
        ));

        body.add(DialogBody.plainMessage(
                Component.text("미 출석 일자: ", NamedTextColor.WHITE)
                        .append(Component.text(getPurchasableMissedDays(uuid) + "일", NamedTextColor.RED).decorate(TextDecoration.BOLD)),
                500
        ));

        if (!pass) {
            body.add(DialogBody.plainMessage(
                    Component.text("§7[§e출석 퀘스트§7] §f몬스터 처치: ")
                            .append(Component.text(killCount + " / " + REQUIRED_KILLS, killCount >= REQUIRED_KILLS ? NamedTextColor.GREEN : NamedTextColor.YELLOW)
                                    .decorate(TextDecoration.BOLD)),
                    500
            ));

            int extraCount = getExtraClaimCount(uuid);
            long passPrice = getDiscountedPassPrice(uuid);

            body.add(DialogBody.plainMessage(
                    Component.text("이번 달 추가구매: ", NamedTextColor.WHITE)
                            .append(Component.text(extraCount + "회", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                            .append(Component.text(" / 패스 할인 후 가격: ", NamedTextColor.WHITE))
                            .append(Component.text(formatComma(passPrice) + "💵", passPrice <= 0 ? NamedTextColor.GREEN : NamedTextColor.YELLOW).decorate(TextDecoration.BOLD)),
                    500
            ));
        } else {
            int passMultiplier = getPassRewardMultiplier(uuid);
            body.add(DialogBody.plainMessage(
                    Component.text("§7[§e출석 퀘스트§7] §f면제"),
                    500
            ));

            body.add(DialogBody.plainMessage(
                    Component.text("출석패스 적용중: 이번 달 보상 " + passMultiplier + "배 / 추가구매 무료 / 출석 퀘스트 면제", NamedTextColor.LIGHT_PURPLE)
                            .decorate(TextDecoration.BOLD),
                    500
            ));

            int remainBonus = getRemainPassBonusCount(uuid);
            body.add(DialogBody.plainMessage(
                    Component.text("패스 추가보상 가능: ", NamedTextColor.WHITE)
                            .append(Component.text(remainBonus + "일", remainBonus > 0 ? NamedTextColor.YELLOW : NamedTextColor.GRAY)
                                    .decorate(TextDecoration.BOLD)),
                    500
            ));
        }

        List<ActionButton> buttons = new ArrayList<>();

        for (int day = 1; day <= MAX_DAY; day++) {
            buttons.add(dayButton(player, day));
        }

        // 한 줄 공백 7칸
        for (int i = 0; i < 7; i++) {
            buttons.add(spacerButton(1));
        }

        // 마지막 줄 오른쪽 끝에 출석패스 버튼
        for (int i = 0; i < 6; i++) {
            buttons.add(spacerButton(1));
        }
        buttons.add(attendancePassButton(player));

        ActionButton previous = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .width(80)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("출석체크", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(buttons, previous, 7)));

        player.showDialog(dialog);
    }

    private ActionButton dayButton(Player player, int day) {
        UUID uuid = player.getUniqueId();
        resetIfNewMonth(uuid);

        int claimedDay = getRewardDay(uuid);
        int nextDay = claimedDay + 1;
        int todayLimit = todayLimit();

        boolean weekend = isWeekendRewardDay(day);
        Component tooltip = rewardTooltip(day);

        if (day <= claimedDay) {
            if (hasPass(uuid) && !isPassBonusClaimedDay(uuid, day)) {
                int bonusMultiplier = getPassBonusMultiplier(uuid);
                return ActionButton.builder(buttonText(day + "일 [패스 추가보상]", NamedTextColor.LIGHT_PURPLE, true))
                        .width(90)
                        .tooltip(tooltip.append(Component.newline())
                                .append(Component.text(passBonusTooltipText(bonusMultiplier), NamedTextColor.YELLOW)))
                        .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                            if (!(aud instanceof Player p)) return;
                            claimPassBonus(p, day);
                        })))
                        .build();
            }

            return ActionButton.builder(buttonText(day + "일 [지급완료]", NamedTextColor.GREEN, weekend))
                    .width(90)
                    .tooltip(tooltip)
                    .action(null)
                    .build();
        }

        if (day == nextDay && day <= todayLimit) {
            if (canNormalClaim(uuid)) {
                return ActionButton.builder(buttonText(day + "일 [보상받기]", NamedTextColor.YELLOW, weekend))
                        .width(90)
                        .tooltip(tooltip)
                        .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                            if (!(aud instanceof Player p)) return;
                            claimNormal(p);
                        })))
                        .build();
            }

            if (canExtraClaim(uuid)) {
                return ActionButton.builder(buttonText(day + "일 [추가구매]", NamedTextColor.AQUA, weekend))
                        .width(90)
                        .tooltip(tooltip)
                        .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                            if (!(aud instanceof Player p)) return;
                            openExtraClaimConfirm(p);
                        })))
                        .build();
            }
        }

        return ActionButton.builder(buttonText(day + "일", NamedTextColor.GRAY, weekend))
                .width(90)
                .tooltip(tooltip)
                .action(null)
                .build();
    }

    private Component buttonText(String text, NamedTextColor color, boolean bold) {
        Component c = Component.text(text, color);
        return bold ? c.decorate(TextDecoration.BOLD) : c;
    }

    private void claimNormal(Player player) {
        UUID uuid = player.getUniqueId();

        ensureAttendanceDefaults(player);
        resetIfNewMonth(uuid);

        if (!canNormalClaim(uuid)) {
            open(player, "오늘 받을 수 있는 기본 출석 보상이 없습니다.");
            return;
        }

        boolean pass = hasPass(uuid);

        if (!pass) {
            int killCount = getKillCount(uuid);
            if (killCount < REQUIRED_KILLS) {
                open(player, "몬스터를 " + REQUIRED_KILLS + "마리 잡고 받을 수 있습니다. 현재 " + killCount + " / " + REQUIRED_KILLS + "마리");
                return;
            }
        }

        int rewardDay = getRewardDay(uuid) + 1;
        int multiplier = pass ? getPassRewardMultiplier(uuid) : 1;

        if (!hasEnoughSpaceForReward(player, rewardDay, multiplier)) {
            open(player, "§c인벤토리 공간이 부족합니다. 인벤토리를 비우고 다시 받아주세요.");
            return;
        }

        giveReward(player, rewardDay, multiplier);
        if (plugin.getGameLogManager() != null) {
            plugin.getGameLogManager().attendance(player, "normal", rewardDay, multiplier, attendanceRewardText(rewardDay, multiplier), false);
        }

        if (pass) {
            setPassBonusClaimedDay(uuid, rewardDay, true);
        }

        setRewardDay(uuid, rewardDay);
        progressPerfectAttendance(player, rewardDay);
        setLastClaimDate(uuid, today().format(DATE_FMT));
        setKillCount(uuid, 0);
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(player, QuestManager.QuestAction.ATTENDANCE_CLAIM);
        }

        open(player, rewardDay + "일차 출석 보상을 받았습니다.");
    }

    private void openExtraClaimConfirm(Player player) {
        UUID uuid = player.getUniqueId();

        ensureAttendanceDefaults(player);
        resetIfNewMonth(uuid);

        if (!canExtraClaim(uuid)) {
            open(player, "추가구매 가능한 출석 보상이 없습니다.");
            return;
        }

        if (hasPass(uuid)) {
            claimExtra(player, true);
            return;
        }

        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        if (pim == null) {
            open(player, "플레이어 정보를 불러올 수 없습니다.");
            return;
        }

        PlayerInfo info = pim.getOrLoad(uuid);
        if (info == null) {
            open(player, "플레이어 정보를 불러올 수 없습니다.");
            return;
        }

        long have = info.getCash();

        Component confirmBody = CashPurchaseFormat.legacy("§7상품설명:\n밀린 출석체크 추가구매\n\n"
                + "§e추가구매 1회당 출석패스 가격이 300" + CashPurchaseFormat.CASH_ICON + "§e 할인됩니다."
                + CashPurchaseFormat.cashInfo(have, EXTRA_CLAIM_PRICE, "구매", "되고 출석 보상이 지급됩니다."));

        List<DialogBody> body = List.of(DialogBody.plainMessage(confirmBody, 520));

        boolean enoughCash = have >= EXTRA_CLAIM_PRICE;
        ActionButton buy = ActionButton.builder(CashPurchaseFormat.legacy(enoughCash
                        ? CashPurchaseFormat.buyLabel(EXTRA_CLAIM_PRICE)
                        : CashPurchaseFormat.notEnoughLabel(EXTRA_CLAIM_PRICE)))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p)) return;
                    claimExtra(p, false);
                })))
                .build();

        ActionButton previous = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p)) return;
                    open(p, null);
                })))
                .build();

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("출석 추가구매", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(List.of(buy, previous), previous, 2)));

        player.showDialog(dialog);
    }

    private void claimExtra(Player player, boolean free) {
        UUID uuid = player.getUniqueId();

        ensureAttendanceDefaults(player);
        resetIfNewMonth(uuid);

        if (!canExtraClaim(uuid)) {
            open(player, "추가구매 가능한 출석 보상이 없습니다.");
            return;
        }

        boolean pass = hasPass(uuid);

        int rewardDay = getRewardDay(uuid) + 1;
        int multiplier = pass ? getPassRewardMultiplier(uuid) : 1;

        if (!hasEnoughSpaceForReward(player, rewardDay, multiplier)) {
            open(player, "§c인벤토리 공간이 부족합니다. 인벤토리를 비우고 다시 받아주세요.");
            return;
        }

        if (!free && !pass) {
            PlayerInfoManager pim = plugin.getPlayerInfoManager();
            if (pim == null) {
                open(player, "플레이어 정보를 불러올 수 없습니다.");
                return;
            }

            if (!pim.takeCash(player, EXTRA_CLAIM_PRICE, "밀린 출석 추가구매")) {
                open(player, "캐시가 부족합니다.");
                return;
            }

            addExtraClaimCount(uuid, 1);
        }

        giveReward(player, rewardDay, multiplier);
        if (plugin.getGameLogManager() != null) {
            plugin.getGameLogManager().attendance(player, free || pass ? "extra_free" : "extra_cash", rewardDay, multiplier, attendanceRewardText(rewardDay, multiplier), !free && !pass);
        }

        if (pass) {
            setPassBonusClaimedDay(uuid, rewardDay, true);
        }

        setRewardDay(uuid, rewardDay);
        progressPerfectAttendance(player, rewardDay);
        setLastClaimDate(uuid, today().format(DATE_FMT));
        setKillCount(uuid, 0);
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(player, QuestManager.QuestAction.ATTENDANCE_CLAIM);
        }

        open(player, rewardDay + "일차 밀린 출석 보상을 받았습니다.");
    }

    private void claimPassBonus(Player player, int day) {
        UUID uuid = player.getUniqueId();

        ensureAttendanceDefaults(player);
        resetIfNewMonth(uuid);

        if (!hasPass(uuid)) {
            open(player, "출석패스가 적용중이 아닙니다.");
            return;
        }

        int claimedDay = getRewardDay(uuid);
        if (day <= 0 || day > claimedDay) {
            open(player, "이미 받은 출석 보상에 대해서만 패스 추가보상을 받을 수 있습니다.");
            return;
        }

        if (isPassBonusClaimedDay(uuid, day)) {
            open(player, "이미 받은 패스 추가보상입니다.");
            return;
        }

        int bonusMultiplier = getPassBonusMultiplier(uuid);

        if (!hasEnoughSpaceForReward(player, day, bonusMultiplier)) {
            open(player, "§c인벤토리 공간이 부족합니다. 인벤토리를 비우고 다시 받아주세요.");
            return;
        }

        giveReward(player, day, bonusMultiplier);
        setPassBonusClaimedDay(uuid, day, true);
        if (plugin.getGameLogManager() != null) {
            plugin.getGameLogManager().attendance(player, "pass_bonus", day, bonusMultiplier, attendanceRewardText(day, bonusMultiplier), false);
        }

        open(player, day + "일차 패스 추가보상을 받았습니다.");
    }

    private ActionButton attendancePassButton(Player player) {
        UUID uuid = player.getUniqueId();

        if (hasPass(uuid)) {
            int passMultiplier = getPassRewardMultiplier(uuid);
            return ActionButton.builder(Component.text("출석패스 적용중", NamedTextColor.LIGHT_PURPLE).decorate(TextDecoration.BOLD))
                    .width(90)
                    .tooltip(Component.text("이번 달 보상 " + passMultiplier + "배 / 추가구매 무료 / 출석 퀘스트 면제"))
                    .action(null)
                    .build();
        }

        long discountedPrice = getDiscountedPassPrice(uuid);

        return ActionButton.builder(Component.text("출석패스", NamedTextColor.LIGHT_PURPLE).decorate(TextDecoration.BOLD))
                .width(90)
                .tooltip(Component.text(formatComma(discountedPrice) + "캐시로 이번 달 출석패스를 구매합니다."))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p)) return;
                    openPassConfirm(p);
                })))
                .build();
    }

    public boolean hasActivePass(Player player) {
        return player != null && hasPass(player.getUniqueId());
    }

    public long currentPassPrice(Player player) {
        if (player == null)
            return PASS_PRICE;
        ensureAttendanceDefaults(player);
        resetIfNewMonth(player.getUniqueId());
        return getDiscountedPassPrice(player.getUniqueId());
    }

    public String currentPassExpireText() {
        return passExpireText();
    }

    public int currentPassRewardMultiplier(Player player) {
        if (player == null)
            return NEW_PASS_REWARD_MULTIPLIER;
        return getPassRewardMultiplier(player.getUniqueId());
    }

    public void openPassPurchaseFromCashShop(Player player) {
        openPassConfirm(player);
    }

    private void openPassConfirm(Player player) {
        UUID uuid = player.getUniqueId();

        ensureAttendanceDefaults(player);
        resetIfNewMonth(uuid);

        if (hasPass(uuid)) {
            open(player, "이미 이번 달 출석패스를 보유중입니다.");
            return;
        }

        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        if (pim == null) {
            open(player, "플레이어 정보를 불러올 수 없습니다.");
            return;
        }

        PlayerInfo info = pim.getOrLoad(uuid);
        if (info == null) {
            open(player, "플레이어 정보를 불러올 수 없습니다.");
            return;
        }

        long have = info.getCash();
        int extraCount = getExtraClaimCount(uuid);
        long discount = Math.min(PASS_PRICE, extraCount * EXTRA_CLAIM_PRICE);
        long price = getDiscountedPassPrice(uuid);

        Component confirmBody = CashPurchaseFormat.legacy("§7상품설명:\n출석패스\n\n"
                + "§d출석패스 " + passExpireText() + " 까지\n"
                + "§e매일 보상 2배\n"
                + "§b추가구매 무료\n"
                + "§a출석 퀘스트 면제\n"
                + "§d이미 받은 보상도 [패스 추가보상]으로 기본 보상을 1회 더 받을 수 있습니다.\n\n"
                + "§7기본 가격: §a§l" + formatComma(PASS_PRICE) + CashPurchaseFormat.CASH_ICON + "\n"
                + "§7이번 달 추가구매: §b§l" + extraCount + "회 §7/ 할인: §e§l" + formatComma(discount) + CashPurchaseFormat.CASH_ICON
                + CashPurchaseFormat.cashInfo(have, price, "구매", "되고 출석패스가 적용됩니다."));

        List<DialogBody> body = List.of(DialogBody.plainMessage(confirmBody, 520));

        boolean enoughCash = have >= price;
        ActionButton buy = ActionButton.builder(CashPurchaseFormat.legacy(enoughCash
                        ? CashPurchaseFormat.buyLabel(price)
                        : CashPurchaseFormat.notEnoughLabel(price)))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p)) return;
                    buyAttendancePass(p);
                })))
                .build();

        ActionButton previous = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p)) return;
                    open(p, null);
                })))
                .build();

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("출석패스 구매", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(List.of(buy, previous), previous, 2)));

        player.showDialog(dialog);
    }

    private void buyAttendancePass(Player player) {
        UUID uuid = player.getUniqueId();

        ensureAttendanceDefaults(player);
        resetIfNewMonth(uuid);

        if (hasPass(uuid)) {
            open(player, "이미 이번 달 출석패스를 보유중입니다.");
            return;
        }

        PlayerInfoManager pim = infoManager();
        if (pim == null) {
            open(player, "플레이어 정보를 불러올 수 없습니다.");
            return;
        }

        long price = getDiscountedPassPrice(uuid);

        if (price > 0 && !pim.takeCash(player, price, "출석패스")) {
            open(player, "캐시가 부족합니다.");
            return;
        }

        setPassRewardMultiplier(uuid, NEW_PASS_REWARD_MULTIPLIER);
        setPassMonth(uuid, currentMonthText());

        open(player, "출석패스를 구매했습니다. 이미 받은 보상은 [패스 추가보상]으로 받을 수 있습니다.");
    }

    private void giveReward(Player player, int rewardDay, int multiplier) {
        boolean weekend = isWeekendRewardDay(rewardDay);

        int beef = 20 * multiplier;
        long money = (weekend ? 3000L : 1000L) * multiplier;
        int energy = (weekend ? 3 : 1) * multiplier;
        int skillTickets = getBaseSkillDrawTicketReward(rewardDay) * multiplier;
        int petTickets = getBasePetDrawTicketReward(rewardDay) * multiplier;

        giveItem(player, Material.COOKED_BEEF, beef);
        sendAttendanceSimpleRewardMessage(player, attendanceMaterialName(Material.COOKED_BEEF), beef);
        addMoneyEnergyAndTickets(player, money, energy, skillTickets, petTickets);

        for (ItemStack item : buildExtraRewardItems(rewardDay, multiplier)) {
            giveItem(player, item.getType(), item.getAmount());
            sendAttendanceSimpleRewardMessage(player, attendanceMaterialName(item.getType()), item.getAmount());
        }

        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.4f);
        player.sendMessage("§a" + rewardDay + "일차 출석 보상 지급 완료!");
    }

    private String attendanceRewardText(int rewardDay, int multiplier) {
        boolean weekend = isWeekendRewardDay(rewardDay);
        int beef = 20 * multiplier;
        long money = (weekend ? 3000L : 1000L) * multiplier;
        int energy = (weekend ? 3 : 1) * multiplier;
        int skillTickets = getBaseSkillDrawTicketReward(rewardDay) * multiplier;
        int petTickets = getBasePetDrawTicketReward(rewardDay) * multiplier;
        return "day=" + rewardDay
                + ",beef=" + beef
                + ",money=" + money
                + ",energy=" + energy
                + ",skillTicket=" + skillTickets
                + ",petTicket=" + petTickets
                + ",extraItems=" + buildExtraRewardItems(rewardDay, multiplier).size();
    }

    private void addMoneyEnergyAndTickets(Player player, long money, int energy, int skillTicket, int petTicket) {
        PlayerInfoManager pim = infoManager();

        if (pim == null) {
            player.sendMessage("§c플레이어 정보를 불러올 수 없어 일부 보상을 지급하지 못했습니다.");
            return;
        }

        long beforeMoney = pim.getMoney(player);
        long beforeEnergy = pim.getEnergyPoints(player);
        long beforePetTickets = pim.getPetDrawTickets(player);

        boolean moneyAdded = money <= 0 || pim.addMoney(player, money);
        boolean energyAdded = energy <= 0 || pim.addEnergyPoints(player, energy);
        boolean skillTicketAdded = skillTicket <= 0 || pim.addSkillDrawTickets(player, skillTicket);
        boolean petTicketAdded = petTicket <= 0 || pim.addPetDrawTickets(player, petTicket);

        if (money > 0 && moneyAdded) {
            sendAttendanceBalanceRewardMessage(player, "골드", "💰", NamedTextColor.YELLOW, money,
                    beforeMoney, pim.getMoney(player), "");
        }
        if (energy > 0 && energyAdded) {
            sendAttendanceBalanceRewardMessage(player, "에너지", "⚡", NamedTextColor.GOLD, energy,
                    beforeEnergy, pim.getEnergyPoints(player), "개");
        }
        if (skillTicket > 0 && skillTicketAdded) {
            sendAttendanceSimpleRewardMessage(player, "스킬뽑기권", "📖", NamedTextColor.LIGHT_PURPLE,
                    skillTicket, "개");
        }
        if (petTicket > 0 && petTicketAdded) {
            sendAttendanceBalanceRewardMessage(player, "펫뽑기권", "🐤", NamedTextColor.BLUE, petTicket,
                    beforePetTickets, pim.getPetDrawTickets(player), "개");
        }

        if (!moneyAdded || !energyAdded || !skillTicketAdded || !petTicketAdded) {
            player.sendMessage("§c플레이어 정보를 불러올 수 없어 일부 보상을 지급하지 못했습니다.");
        }
    }

    private Component attendancePrefix() {
        return Component.text("[", NamedTextColor.WHITE)
                .append(Component.text("출석체크", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false));
    }

    private Component attendanceRewardIcon(String icon, NamedTextColor color) {
        return Component.text(icon, color).decoration(TextDecoration.BOLD, false);
    }

    private void sendAttendanceBalanceRewardMessage(Player player, String label, String iconText,
            NamedTextColor iconColor, long amount, long before, long after, String unit) {
        Component icon = attendanceRewardIcon(iconText, iconColor);
        player.sendMessage(attendancePrefix()
                .append(Component.text(label + " ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text(formatComma(amount), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(icon)
                .append(Component.text(unit + "를 받았습니다. ", NamedTextColor.WHITE)
                        .decoration(TextDecoration.BOLD, false))
                .append(Component.text("(보유량: ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(before), NamedTextColor.WHITE))
                .append(icon)
                .append(Component.text(" → ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(after), NamedTextColor.WHITE))
                .append(icon)
                .append(Component.text(")", NamedTextColor.GRAY)));
    }

    private void sendAttendanceSimpleRewardMessage(Player player, String label, int amount) {
        sendAttendanceSimpleRewardMessage(player, label, "", NamedTextColor.WHITE, amount, "개");
    }

    private void sendAttendanceSimpleRewardMessage(Player player, String label, String iconText,
            NamedTextColor iconColor, long amount, String unit) {
        Component message = attendancePrefix()
                .append(Component.text(label + " ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text(formatComma(amount), NamedTextColor.GREEN).decorate(TextDecoration.BOLD));
        if (iconText != null && !iconText.isBlank()) {
            message = message.append(attendanceRewardIcon(iconText, iconColor));
        }
        player.sendMessage(message.append(Component.text(unit + "를 받았습니다.", NamedTextColor.WHITE)
                .decoration(TextDecoration.BOLD, false)));
    }

    private String attendanceMaterialName(Material material) {
        return switch (material) {
            case COOKED_BEEF -> "구운 소고기";
            case OAK_LOG -> "참나무 원목";
            case SMOOTH_STONE -> "매끄러운 돌";
            case LEATHER -> "가죽";
            case COPPER_INGOT -> "구리 주괴";
            case IRON_INGOT -> "철괴";
            case GOLD_INGOT -> "금괴";
            case DIAMOND -> "다이아";
            case NETHERITE_INGOT -> "네더라이트";
            default -> material.name();
        };
    }

    private Component rewardTooltip(int day) {
        LocalDate date = rewardDate(day);
        boolean weekend = isWeekendRewardDay(day);
        int skillTickets = getBaseSkillDrawTicketReward(day);
        int petTickets = getBasePetDrawTicketReward(day);

        Component c = Component.text(day + "일차 보상", NamedTextColor.GOLD).decorate(TextDecoration.BOLD)
                .append(Component.newline())
                .append(Component.text(date.getMonthValue() + "월 " + day + "일 " + cycleDayName(day), NamedTextColor.YELLOW))
                .append(Component.newline())
                .append(Component.text("구운 소고기 20개", NamedTextColor.WHITE))
                .append(Component.newline())
                .append(Component.text("골드 " + formatComma(weekend ? 3000 : 1000) + "💰", NamedTextColor.GREEN))
                .append(Component.newline())
                .append(Component.text("에너지 " + (weekend ? 3 : 1) + "개", NamedTextColor.AQUA));

        if (skillTickets > 0) {
            c = c.append(Component.newline())
                    .append(Component.text("스킬뽑기권 " + skillTickets + "개", NamedTextColor.LIGHT_PURPLE));
        }
        if (petTickets > 0) {
            c = c.append(Component.newline())
                    .append(Component.text("펫뽑기권 " + petTickets + "개", NamedTextColor.LIGHT_PURPLE));
        }

        for (Component extra : buildExtraRewardTooltipLines(day)) {
            c = c.append(Component.newline()).append(extra);
        }

        return c;
    }

    private List<ItemStack> buildRewardItems(int rewardDay, int multiplier) {
        List<ItemStack> items = new ArrayList<>();
        items.add(new ItemStack(Material.COOKED_BEEF, 20 * multiplier));
        items.addAll(buildExtraRewardItems(rewardDay, multiplier));
        return items;
    }

    private List<ItemStack> buildExtraRewardItems(int rewardDay, int multiplier) {
        int remain = rewardDay % 7;
        List<ItemStack> items = new ArrayList<>();

        switch (remain) {
            case 1 -> {
                items.add(new ItemStack(Material.OAK_LOG, 20 * multiplier));
                items.add(new ItemStack(Material.SMOOTH_STONE, 20 * multiplier));
            }
            case 2 -> items.add(new ItemStack(Material.LEATHER, 20 * multiplier));
            case 3 -> items.add(new ItemStack(Material.COPPER_INGOT, 20 * multiplier));
            case 4 -> items.add(new ItemStack(Material.IRON_INGOT, 10 * multiplier));
            case 5 -> items.add(new ItemStack(Material.GOLD_INGOT, 10 * multiplier));
            case 6 -> items.add(new ItemStack(Material.DIAMOND, 10 * multiplier));
            case 0 -> items.add(new ItemStack(Material.NETHERITE_INGOT, 10 * multiplier));
        }

        return items;
    }

    private List<Component> buildExtraRewardTooltipLines(int rewardDay) {
        int remain = rewardDay % 7;
        List<Component> lines = new ArrayList<>();

        switch (remain) {
            case 1 -> {
                lines.add(Component.text("참나무 원목 20개", NamedTextColor.WHITE));
                lines.add(Component.text("매끄러운 돌 20개", NamedTextColor.WHITE));
            }
            case 2 -> lines.add(Component.text("가죽 20개", NamedTextColor.WHITE));
            case 3 -> lines.add(Component.text("구리 주괴 20개", TextColor.fromHexString("#B87333")));
            case 4 -> lines.add(Component.text("철괴 10개", NamedTextColor.WHITE));
            case 5 -> lines.add(Component.text("금괴 10개", NamedTextColor.GOLD));
            case 6 -> lines.add(Component.text("다이아 10개", NamedTextColor.AQUA));
            case 0 -> lines.add(Component.text("네더라이트 10개", NamedTextColor.DARK_PURPLE));
        }

        return lines;
    }

    private boolean isWeekendRewardDay(int rewardDay) {
        int remain = rewardDay % 7;
        return remain == 6 || remain == 0;
    }

    private int getBaseSkillDrawTicketReward(int rewardDay) {
        if (YearMonth.from(today()).isBefore(DRAW_TICKET_REWARD_CHANGE_MONTH)) {
            return isWeekendRewardDay(rewardDay) ? 3 : 1;
        }

        return switch (rewardDay % 7) {
            case 1, 3, 5 -> 1;
            case 6, 0 -> 2;
            default -> 0;
        };
    }

    private int getBasePetDrawTicketReward(int rewardDay) {
        if (YearMonth.from(today()).isBefore(DRAW_TICKET_REWARD_CHANGE_MONTH)) {
            return isWeekendRewardDay(rewardDay) ? 3 : 1;
        }

        return switch (rewardDay % 7) {
            case 2, 4, 5 -> 1;
            case 6, 0 -> 2;
            default -> 0;
        };
    }

    private String cycleDayName(int rewardDay) {
        return switch (rewardDay % 7) {
            case 1 -> "월요일";
            case 2 -> "화요일";
            case 3 -> "수요일";
            case 4 -> "목요일";
            case 5 -> "금요일";
            case 6 -> "토요일";
            case 0 -> "일요일";
            default -> "";
        };
    }

    private boolean canNormalClaim(UUID uuid) {
        resetIfNewMonth(uuid);

        int claimedDay = getRewardDay(uuid);
        int nextDay = claimedDay + 1;

        if (nextDay > MAX_DAY) return false;
        if (nextDay > todayLimit()) return false;

        String lastClaimDate = getLastClaimDate(uuid);
        return !today().format(DATE_FMT).equals(lastClaimDate);
    }

    private boolean canExtraClaim(UUID uuid) {
        resetIfNewMonth(uuid);

        int claimedDay = getRewardDay(uuid);
        int nextDay = claimedDay + 1;

        if (nextDay > MAX_DAY) return false;
        if (nextDay > todayLimit()) return false;

        String lastClaimDate = getLastClaimDate(uuid);
        return today().format(DATE_FMT).equals(lastClaimDate);
    }

    private int getPurchasableMissedDays(UUID uuid) {
        resetIfNewMonth(uuid);

        int claimedDay = getRewardDay(uuid);
        int todayLimit = todayLimit();

        if (claimedDay >= todayLimit) return 0;

        boolean claimedToday = today().format(DATE_FMT).equals(getLastClaimDate(uuid));

        if (claimedToday) {
            return Math.max(0, todayLimit - claimedDay);
        }

        return Math.max(0, todayLimit - claimedDay - 1);
    }

    private int getRemainPassBonusCount(UUID uuid) {
        int claimedDay = getRewardDay(uuid);
        int count = 0;

        for (int day = 1; day <= claimedDay; day++) {
            if (!isPassBonusClaimedDay(uuid, day)) {
                count++;
            }
        }

        return count;
    }

    private long getDiscountedPassPrice(UUID uuid) {
        int extraCount = getExtraClaimCount(uuid);
        long discount = extraCount * EXTRA_CLAIM_PRICE;
        return Math.max(0L, PASS_PRICE - discount);
    }

    private void resetIfNewMonth(UUID uuid) {
        String currentMonth = currentMonthText();
        String storedMonth = getAttendanceMonth(uuid);

        // 새 필드 도입 시 기존 유저 보호: lastClaimDate가 이번 달이면 기존 진행도 유지
        if (storedMonth == null || storedMonth.isBlank()) {
            String last = getLastClaimDate(uuid);
            if (isDateInCurrentMonth(last)) {
                setAttendanceMonth(uuid, currentMonth);
                if (!currentMonth.equals(getPassMonth(uuid))) {
                    setPassMonth(uuid, "");
                }
                return;
            }

            resetMonthlyProgress(uuid);
            return;
        }

        if (!currentMonth.equals(storedMonth)) {
            resetMonthlyProgress(uuid);
            return;
        }

        String last = getLastClaimDate(uuid);
        if (last != null && !last.isBlank() && !isDateInCurrentMonth(last)) {
            resetMonthlyProgress(uuid);
        }
    }

    private boolean isDateInCurrentMonth(String dateText) {
        if (dateText == null || dateText.isBlank()) return false;

        try {
            LocalDate date = LocalDate.parse(dateText, DATE_FMT);
            return YearMonth.from(date).equals(YearMonth.from(today()));
        } catch (Exception ignored) {
            return false;
        }
    }

    private void resetMonthlyProgress(UUID uuid) {
        setAttendanceMonth(uuid, currentMonthText());
        setLastClaimDate(uuid, "");
        setRewardDay(uuid, 0);
        setKillCount(uuid, 0);
        setPassMonth(uuid, "");
        setPassRewardMultiplier(uuid, 0);
        setExtraClaimCount(uuid, 0);
        clearPassBonusClaimedDays(uuid);
    }

    private void ensureAttendanceDefaults(Player player) {
        playerInfoYml.ensureDefaults(player.getUniqueId(), player.getName());
    }

    private LocalDate today() {
        return LocalDate.now(KST);
    }

    private int todayLimit() {
        return Math.min(MAX_DAY, today().getDayOfMonth());
    }

    private LocalDate rewardDate(int day) {
        YearMonth ym = YearMonth.from(today());
        return ym.atDay(Math.max(1, Math.min(MAX_DAY, day)));
    }

    private String currentMonthText() {
        return today().format(YM_FMT);
    }

    private String passExpireText() {
        LocalDate lastDay = YearMonth.from(today()).atEndOfMonth();
        return lastDay.format(DateTimeFormatter.ofPattern("yyyy년 M월 d일")) + " 23시 59분";
    }

    private void giveItem(Player player, Material material, int amount) {
        if (amount <= 0) return;

        int left = amount;
        int maxStack = material.getMaxStackSize();

        while (left > 0) {
            int give = Math.min(maxStack, left);
            ItemStack item = new ItemStack(material, give);

            var leftovers = player.getInventory().addItem(item);
            if (!leftovers.isEmpty()) {
                player.sendMessage("§c인벤토리 공간이 부족해 일부 아이템을 지급하지 못했습니다.");
                return;
            }

            left -= give;
        }
    }

    private ActionButton spacerButton(int width) {
        return ActionButton.builder(Component.text(" "))
                .width(width)
                .tooltip(null)
                .action(null)
                .build();
    }

    private String formatComma(long value) {
        return String.format(Locale.KOREA, "%,d", value);
    }

    private boolean hasEnoughSpaceForReward(Player player, int rewardDay, int multiplier) {
        ItemStack[] original = player.getInventory().getStorageContents();
        ItemStack[] copy = new ItemStack[original.length];

        for (int i = 0; i < original.length; i++) {
            copy[i] = original[i] == null ? null : original[i].clone();
        }

        org.bukkit.inventory.Inventory fake = Bukkit.createInventory(null, 36);
        fake.setStorageContents(copy);

        for (ItemStack item : buildRewardItems(rewardDay, multiplier)) {
            var leftover = fake.addItem(item.clone());
            if (!leftover.isEmpty()) {
                return false;
            }
        }

        return true;
    }

    private PlayerInfoManager infoManager() {
        return plugin.getPlayerInfoManager();
    }

    private String getLastClaimDate(UUID uuid) {
        return infoManager().getAttendanceLastClaimDate(uuid);
    }

    private void setLastClaimDate(UUID uuid, String date) {
        infoManager().setAttendanceLastClaimDate(uuid, date);
    }

    private int getRewardDay(UUID uuid) {
        return infoManager().getAttendanceRewardDay(uuid);
    }

    private void setRewardDay(UUID uuid, int day) {
        infoManager().setAttendanceRewardDay(uuid, day);
    }

    private void progressPerfectAttendance(Player player, int rewardDay) {
        if (player == null || rewardDay != MAX_DAY || plugin.getPlayerStateManager() == null)
            return;
        AchievementManager achievements = plugin.getPlayerStateManager().getAchievementManager();
        if (achievements != null) {
            achievements.setProgressAtLeast(player, AchievementManager.PROGRESS_ATTENDANCE_COMPLETE, 1);
        }
    }

    private int getKillCount(UUID uuid) {
        return infoManager().getAttendanceKillCount(uuid);
    }

    private void setKillCount(UUID uuid, int count) {
        infoManager().setAttendanceKillCount(uuid, count);
    }

    private boolean hasPass(UUID uuid) {
        return currentMonthText().equals(getPassMonth(uuid));
    }

    private String getAttendanceMonth(UUID uuid) {
        return infoManager().getAttendanceMonth(uuid);
    }

    private void setAttendanceMonth(UUID uuid, String month) {
        infoManager().setAttendanceMonth(uuid, month);
    }

    private String getPassMonth(UUID uuid) {
        return infoManager().getAttendancePassMonth(uuid);
    }

    private void setPassMonth(UUID uuid, String month) {
        infoManager().setAttendancePassMonth(uuid, month);
    }

    private int getPassRewardMultiplier(UUID uuid) {
        if (!hasPass(uuid)) return 1;

        int stored = infoManager().getAttendancePassRewardMultiplier(uuid);
        if (stored == NEW_PASS_REWARD_MULTIPLIER || stored == LEGACY_PASS_REWARD_MULTIPLIER) {
            return stored;
        }

        // 새 키가 없는 기존 구매자는 종전 혜택(3배)을 유지한다.
        return LEGACY_PASS_REWARD_MULTIPLIER;
    }

    private int getPassBonusMultiplier(UUID uuid) {
        return Math.max(1, getPassRewardMultiplier(uuid) - 1);
    }

    private void setPassRewardMultiplier(UUID uuid, int multiplier) {
        infoManager().setAttendancePassRewardMultiplier(uuid, multiplier);
    }

    private String passBonusTooltipText(int bonusMultiplier) {
        return "이미 받은 기본 보상을 " + bonusMultiplier + "회 더 받습니다.";
    }

    private int getExtraClaimCount(UUID uuid) {
        return infoManager().getAttendanceExtraClaimCount(uuid);
    }

    private void setExtraClaimCount(UUID uuid, int count) {
        infoManager().setAttendanceExtraClaimCount(uuid, count);
    }

    private void addExtraClaimCount(UUID uuid, int add) {
        setExtraClaimCount(uuid, Math.max(0, getExtraClaimCount(uuid) + add));
    }

    private boolean isPassBonusClaimedDay(UUID uuid, int day) {
        return infoManager().isAttendancePassBonusClaimedDay(uuid, day);
    }

    private void setPassBonusClaimedDay(UUID uuid, int day, boolean value) {
        infoManager().setAttendancePassBonusClaimedDay(uuid, day, value);
    }

    private void clearPassBonusClaimedDays(UUID uuid) {
        infoManager().clearAttendancePassBonusClaimedDays(uuid);
    }
}
