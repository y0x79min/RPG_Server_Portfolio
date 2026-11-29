package org.y0x79min.rPG_Server.cash;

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
import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.RPG_Server;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

public class CashChargeDialog {

    private final RPG_Server plugin;
    private final WrongDepositCashFinder wrongDepositCashFinder;

    private static final String OPEN_CHAT_URL = "https://open.kakao.com/o/sgIVE2ui";

    private static final String INPUT_DEPOSIT_TIME = "deposit_time";
    private static final String INPUT_DEPOSITOR_NAME = "depositor_name";
    private static final String INPUT_AMOUNT = "deposit_amount";
    private static final String INPUT_AGREE_TERMS = "agree_terms";

    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");
    private static final LocalDateTime BANK_MAINTENANCE_START = LocalDateTime.of(2026, 7, 12, 0, 0);
    private static final LocalDateTime BANK_MAINTENANCE_END = LocalDateTime.of(2026, 7, 12, 10, 0);

    public CashChargeDialog(RPG_Server plugin) {
        this.plugin = plugin;
        this.wrongDepositCashFinder = new WrongDepositCashFinder(plugin);
    }

    /**
     * 외부에서 캐시충전 버튼 누르면 바로 충전창이 아니라 약관창부터 열림.
     */
    public void open(Player player) {
        if (isBankMaintenanceBlocked(player)) {
            return;
        }
        openTermsDialog(player, null, false);
    }

    /**
     * 캐시샵 등 다른 다이얼로그에서 캐시부족으로 넘어올 때 사용.
     *
     * 예시:
     * plugin.getCashChargeDialog().open(player, () -> openCashShopDialog(player));
     *
     * 이렇게 열면 닫기/뒤로가기 버튼을 눌렀을 때 이전 다이얼로그를 다시 열 수 있음.
     */
    public void open(Player player, Runnable returnAction) {
        if (isBankMaintenanceBlocked(player)) {
            return;
        }
        openTermsDialog(player, returnAction, false);
    }

    private boolean isBankMaintenanceBlocked(Player player) {
        LocalDateTime now = LocalDateTime.now(KOREA_ZONE);
        boolean blocked = !now.isBefore(BANK_MAINTENANCE_START) && now.isBefore(BANK_MAINTENANCE_END);
        if (blocked && player != null) {
            player.sendMessage("§c은행 점검으로 인해 캐시충전이 제한됩니다 양해부탁드립니다.");
        }
        return blocked;
    }

    /**
     * 이용약관 동의창
     */
    private void openTermsDialog(Player player, Runnable returnAction, boolean showAgreeWarning) {
        Component title = Component.text("캐시 충전 이용약관", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD);

        Component body = Component.empty()
                .append(Component.text("캐시 충전 전 아래 내용을 확인해주세요.\n\n", NamedTextColor.WHITE))
                .append(Component.text("사용한 캐시는 절대 환불 불가능 합니다.\n\n", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .append(Component.text(
                        "입금자명 오입력시 24시간 내에서만 다시 찾을 수 있습니다.\n" +
                                "입금화면에서 \"입금자명 실수\" 버튼을 통해 찾을 수 있습니다.\n" +
                                "24시간 경과시 그 아래 문의버튼으로 찾아주세요.\n",
                        NamedTextColor.RED
                ).decorate(TextDecoration.BOLD));

        Component warningLine = showAgreeWarning
                ? Component.text("캐시충전을 진행하려면 이용약관에 동의해야 합니다.", NamedTextColor.RED)
                .decorate(TextDecoration.BOLD)
                : Component.text("");

        ActionButton nextButton = ActionButton.builder(
                        Component.text("다음", NamedTextColor.GREEN)
                                .decorate(TextDecoration.BOLD)
                )
                .tooltip(Component.text("이용약관에 동의하면 캐시충전 안내창으로 이동합니다.", NamedTextColor.GRAY))
                .action(DialogAction.customClick(
                        (view, audience) -> {
                            if (!(audience instanceof Player p)) return;

                            Boolean agreed = view.getBoolean(INPUT_AGREE_TERMS);

                            if (agreed == null || !agreed) {
                                openTermsDialog(p, returnAction, true);
                                return;
                            }

                            openChargeDialog(p, returnAction);
                        },
                        ClickCallback.Options.builder()
                                .uses(1)
                                .lifetime(ClickCallback.DEFAULT_LIFETIME)
                                .build()
                ))
                .width(140)
                .build();

        ActionButton closeButton = ActionButton.builder(
                        Component.text(returnAction == null ? "닫기" : "뒤로가기", NamedTextColor.GRAY)
                )
                .tooltip(Component.text(
                        returnAction == null ? "캐시충전을 취소합니다." : "이전 화면으로 돌아갑니다.",
                        NamedTextColor.GRAY
                ))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (!(audience instanceof Player p)) return;

                            p.closeDialog();

                            if (returnAction != null) {
                                Bukkit.getScheduler().runTask(plugin, returnAction);
                            }
                        })
                ))
                .width(120)
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .pause(false)

                        // 캐시샵에서 넘어온 경우 ESC로 닫으면 이전 다이얼로그가 날아가니까 막음.
                        // 대신 아래 "뒤로가기" 버튼으로 이전 다이얼로그를 다시 열게 함.
                        .canCloseWithEscape(returnAction == null)

                        // 닫기 버튼 눌렀을 때 안 닫히던 문제 방지.
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)

                        .body(List.of(
                                DialogBody.plainMessage(body, 520),
                                DialogBody.plainMessage(warningLine, 520)
                        ))
                        .inputs(List.of(
                                DialogInput.bool(
                                        INPUT_AGREE_TERMS,
                                        Component.text("동의합니다", NamedTextColor.YELLOW)
                                ).initial(false).build()
                        ))
                        .build()
                )

                // 핵심:
                // confirmation 쓰면 다음/닫기가 같은 줄에 붙음.
                // multiAction + columns 1 이라서 체크박스 바로 아래에 다음, 그 아래에 닫기.
                .type(DialogType.multiAction(
                        List.of(
                                nextButton,
                                closeButton
                        ),
                        null,
                        1
                ))
        );

        player.showDialog(dialog);
    }

    /**
     * 기존 캐시충전 안내창
     */
    private void openChargeDialog(Player player, Runnable returnAction) {
        String accountDisplay = plugin.getConfig().getString("cash.deposit-account-display", "").strip();
        if (accountDisplay.isEmpty()) {
            player.sendMessage("§c캐시 충전 계좌 안내가 설정되지 않았습니다.");
            return;
        }

        String cashNick = plugin.getPlayerInfoManager().getCashNick(player);

        if (cashNick == null || cashNick.isBlank()) {
            player.sendMessage("§c캐시 충전 코드를 불러오지 못했습니다. 다시 접속 후 시도해주세요.");
            return;
        }

        Component title = Component.text("캐시 충전", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD);

        Component body = Component.empty()
                .append(Component.text("원하는 캐시만큼 아래 계좌에 입금해주세요.\n\n", NamedTextColor.WHITE))
                .append(Component.text(accountDisplay, NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .append(Component.text("\n§e§l입금자 명§f: "))
                .append(Component.text(cashNick, NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .append(Component.text("\n\n§4§l※§f§l입금자 명을 꼭 지켜주세요§4§l※\n\n"))
                .append(Component.text("입금자명을 ", NamedTextColor.WHITE))
                .append(Component.text(cashNick, NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .append(Component.text(" 으로 하지 않으면 캐시충전에 실패합니다.\n", NamedTextColor.WHITE))
                .append(Component.text("\n입금자명은 [영어 대문자 3글자]+[숫자 2글자] 순서로 이루어져있습니다.\n", NamedTextColor.GRAY))
                .append(Component.text("사용한 캐시는 환불받을 수 없습니다.\n", NamedTextColor.GRAY))
                .append(Component.text("입금 후 캐시충전에 최대 3분이상 소요될 수 있습니다.\n", NamedTextColor.GRAY));

        ActionButton wrongDepositorButton = ActionButton.builder(
                        Component.text("입금자명 실수", NamedTextColor.RED)
                                .decorate(TextDecoration.BOLD)
                )
                .tooltip(Component.text("입금자명을 잘못 입력했을 때 직접 기록을 찾아 캐시를 받습니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (!(audience instanceof Player p)) return;
                            openWrongDepositorDialog(p, returnAction);
                        })
                ))
                .width(260)
                .build();

        ActionButton chargeNotWorkingButton = ActionButton.builder(
                        Component.text("캐시 충전이 안될 때", NamedTextColor.RED)
                                .decorate(TextDecoration.BOLD)
                )
                .tooltip(Component.text("오픈채팅 상담 링크를 채팅으로 받습니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (!(audience instanceof Player p)) return;

                            p.closeDialog();
                            p.sendMessage("§c§l[캐시충전 문의]");
                            p.sendMessage("§f캐시충전이 안 될 때 아래 오픈채팅으로 문의해주세요.");
                            p.sendMessage("§b" + OPEN_CHAT_URL);
                        })
                ))
                .width(260)
                .build();

        ActionButton backButton = ActionButton.builder(
                        Component.text(returnAction == null ? "닫기" : "뒤로가기", NamedTextColor.GRAY)
                )
                .tooltip(Component.text(
                        returnAction == null ? "캐시충전 창을 닫습니다." : "이전 화면으로 돌아갑니다.",
                        NamedTextColor.GRAY
                ))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (!(audience instanceof Player p)) return;

                            p.closeDialog();

                            if (returnAction != null) {
                                plugin.getServer().getScheduler().runTask(plugin, returnAction);
                            }
                        })
                ))
                .width(260)
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .pause(false)
                        .canCloseWithEscape(returnAction == null)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .body(List.of(
                                DialogBody.plainMessage(body, 520)
                        ))
                        .build()
                )
                .type(DialogType.multiAction(
                        returnAction == null
                                ? List.of(
                                wrongDepositorButton,
                                chargeNotWorkingButton
                        )
                                : List.of(
                                wrongDepositorButton,
                                chargeNotWorkingButton,
                                backButton
                        ),
                        null,
                        1
                ))
        );

        player.showDialog(dialog);
    }

    /**
     * 입금자명 실수 찾기 입력창
     */
    private void openWrongDepositorDialog(Player player, Runnable returnAction) {
        Component title = Component.text("입금자명 실수 캐시찾기", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD);

        Component body = Component.empty()
                .append(Component.text("입금 기록을 보고 아래 3가지를 정확히 입력해주세요.\n", NamedTextColor.WHITE))
                .append(Component.text("입력값이 실패 처리된 입금 기록과 일치하면 캐시가 지급됩니다.\n\n", NamedTextColor.GRAY))
                .append(Component.text("시간 예시: 05/18/16/30\n", NamedTextColor.YELLOW))
                .append(Component.text("금액 예시: 9900 또는 9,900\n", NamedTextColor.YELLOW));

        ActionButton findButton = ActionButton.builder(
                        Component.text("기록 찾아서 캐시 받기", NamedTextColor.GREEN)
                                .decorate(TextDecoration.BOLD)
                )
                .tooltip(Component.text("실패 처리된 입금 기록에서 일치하는 기록을 찾습니다.", NamedTextColor.GRAY))
                .action(DialogAction.customClick(
                        (view, audience) -> {
                            if (!(audience instanceof Player p)) return;

                            String depositTime = safeString(view.getText(INPUT_DEPOSIT_TIME));
                            String depositorName = safeString(view.getText(INPUT_DEPOSITOR_NAME));
                            String amountText = safeString(view.getText(INPUT_AMOUNT));

                            TimeCheckResult timeCheck = checkDepositTimeWithin24Hours(depositTime);

                            if (timeCheck == TimeCheckResult.INVALID) {
                                p.sendMessage("§c§l[오입력 캐시찾기] §f입금 시간이 올바르지 않습니다.");
                                p.sendMessage("§7월/일/시/분 형태로 입력해주세요. 예: 05/18/16/30");
                                openWrongDepositorDialog(p, returnAction);
                                return;
                            }

                            if (timeCheck == TimeCheckResult.EXPIRED) {
                                p.sendMessage("§c§l[오입력 캐시찾기] §f24시간이 지난 캐시는 찾을 수 없습니다.");
                                p.sendMessage("§7입금자명 실수나 장기 미처리는 오픈채팅으로 문의해주세요.");
                                openWrongDepositorDialog(p, returnAction);
                                return;
                            }

                            Cashweb.WrongDepositFindResult result =
                                    plugin.getCashweb().findWrongDepositAndGive(p, depositTime, depositorName, amountText);

                            p.closeDialog();

                            switch (result.status()) {
                                case SUCCESS -> {
                                    p.sendMessage("§6§l[오입력 캐시찾기] §f실패 처리된 입금 기록을 찾았습니다.");
                                    p.sendMessage("§6§l[오입력 캐시찾기] §a캐시 §e" + result.amount() + "§a원이 지급되었습니다.");
                                }

                                case INVALID_INPUT -> {
                                    p.sendMessage("§c§l[오입력 캐시찾기] §f입력값이 올바르지 않습니다.");
                                    p.sendMessage("§7시간은 월/일/시/분 형태, 금액은 숫자로 입력해주세요.");
                                    openWrongDepositorDialog(p, returnAction);
                                }

                                case NOT_FOUND -> {
                                    p.sendMessage("§c§l[오입력 캐시찾기] §f입력값과 일치하는 실패 입금 기록을 찾지 못했습니다.");
                                    p.sendMessage("§7입금 시간, 입금자명, 금액을 다시 확인해주세요.");
                                    openWrongDepositorDialog(p, returnAction);
                                }

                                case PAY_FAILED -> {
                                    p.sendMessage("§c§l[오입력 캐시찾기] §f기록은 찾았지만 캐시 지급에 실패했습니다.");
                                    p.sendMessage("§7관리자에게 문의해주세요.");
                                }
                            }
                        },
                        ClickCallback.Options.builder()
                                .uses(1)
                                .lifetime(ClickCallback.DEFAULT_LIFETIME)
                                .build()
                ))
                .width(260)
                .build();

        ActionButton backButton = ActionButton.builder(
                        Component.text("뒤로가기", NamedTextColor.GRAY)
                )
                .tooltip(Component.text("캐시충전 안내창으로 돌아갑니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (audience instanceof Player p) {
                                openChargeDialog(p, returnAction);
                            }
                        })
                ))
                .width(120)
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .pause(false)
                        .canCloseWithEscape(returnAction == null)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .body(List.of(
                                DialogBody.plainMessage(body, 520)
                        ))
                        .inputs(List.of(
                                DialogInput.text(
                                                INPUT_DEPOSIT_TIME,
                                                Component.text("입금 기록을 보고 입금한 시간을 월/일/시/분 형태로 입력해주세요", NamedTextColor.YELLOW)
                                        )
                                        .initial("")
                                        .width(420)
                                        .maxLength(20)
                                        .build(),

                                DialogInput.text(
                                                INPUT_DEPOSITOR_NAME,
                                                Component.text("입금 기록을 보고 입금자명이 어떻게 돼 있는지 입력해주세요", NamedTextColor.YELLOW)
                                        )
                                        .initial("")
                                        .width(420)
                                        .maxLength(50)
                                        .build(),

                                DialogInput.text(
                                                INPUT_AMOUNT,
                                                Component.text("입금 기록을 보고 얼마를 입금했는지 입력해주세요", NamedTextColor.YELLOW)
                                        )
                                        .initial("")
                                        .width(420)
                                        .maxLength(20)
                                        .build()
                        ))
                        .build()
                )
                .type(DialogType.multiAction(
                        List.of(
                                findButton,
                                backButton
                        ),
                        null,
                        1
                ))
        );

        player.showDialog(dialog);
    }

    public ActionButton createOpenButton() {
        return ActionButton.builder(
                        Component.text("캐시충전", NamedTextColor.AQUA)
                                .decorate(TextDecoration.BOLD)
                )
                .tooltip(Component.text("캐시 충전 방법과 내 입금자명을 확인합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(
                        ClickEvent.callback(audience -> {
                            if (audience instanceof Player player) {
                                open(player);
                            }
                        })
                ))
                .width(100)
                .build();
    }

    private String safeString(String s) {
        return s == null ? "" : s.trim();
    }

    private TimeCheckResult checkDepositTimeWithin24Hours(String inputTime) {
        if (inputTime == null || inputTime.isBlank()) {
            return TimeCheckResult.INVALID;
        }

        String[] split = inputTime.trim().split("[/\\-:.\\s]+");

        if (split.length != 4) {
            return TimeCheckResult.INVALID;
        }

        try {
            int month = Integer.parseInt(split[0]);
            int day = Integer.parseInt(split[1]);
            int hour = Integer.parseInt(split[2]);
            int minute = Integer.parseInt(split[3]);

            if (month < 1 || month > 12) return TimeCheckResult.INVALID;
            if (day < 1 || day > 31) return TimeCheckResult.INVALID;
            if (hour < 0 || hour > 23) return TimeCheckResult.INVALID;
            if (minute < 0 || minute > 59) return TimeCheckResult.INVALID;

            LocalDateTime now = LocalDateTime.now(KOREA_ZONE);

            LocalDateTime inputDateTime = LocalDateTime.of(
                    now.getYear(),
                    month,
                    day,
                    hour,
                    minute
            );

            // 연말/연초 보정
            // 현재가 1월 1일인데 입력이 12/31이면 작년 기록으로 본다.
            if (inputDateTime.isAfter(now.plusMinutes(1))) {
                inputDateTime = inputDateTime.minusYears(1);
            }

            Duration diff = Duration.between(inputDateTime, now);

            if (diff.isNegative()) {
                return TimeCheckResult.INVALID;
            }

            if (diff.toHours() >= 24) {
                return TimeCheckResult.EXPIRED;
            }

            return TimeCheckResult.OK;
        } catch (Exception e) {
            return TimeCheckResult.INVALID;
        }
    }

    private enum TimeCheckResult {
        OK,
        INVALID,
        EXPIRED
    }
}
