// NicknameDialog.java
package org.y0x79min.rPG_Server.playerinfo;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

public class NicknameDialog {

    private static final String INPUT_KEY = "nickname";
    private static final Pattern RULE = Pattern.compile("^[A-Za-z0-9가-힣]{2,8}$");

    public static final Set<String> BLOCKED_IMPERSONATION_WORDS = Set.of(
        // 운영자 사칭
        "gm",
        "운영자",
        "관리자",
        "게임마스터",
        "어드민",
        "관리진",
        "서버장",
        "admin",
        "administrator",
        "operator",
        "gamemaster",

        // 기본 욕설
        "시발",
        "씨발",
        "시팔",
        "씨팔",
        "병신",
        "븅신",
        "빙신",
        "존나",
        "좆",
        "개새끼",
        "개색기",
        "개색끼",
        "새끼",
        "썅",
        "니미",
        "염병",
        "지랄",
        "꺼져",
        "닥쳐",

        // 패드립
        "느금",
        "애미",
        "애비",
        "니엄",

        // 성적 비속어
        "섹스",
        "야스",
        "보지",
        "자지",
        "꼬추",
        "딸딸이",
        "후장",

        // 영어 욕설
        "fuck",
        "sex",
        "fucking",
        "shit",
        "bitch",
        "asshole",
        "dick",
        "pussy"
);

    private final Plugin plugin;
    private final PlayerInfoManager manager;

    public NicknameDialog(Plugin plugin, PlayerInfoManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    // yml에 커스텀 닉네임 있으면 캔슬
    public boolean showIfNeeded(Player p) {
        String cn = manager.getCustomNickname(p.getUniqueId());
        if (cn != null && !cn.trim().isEmpty()) return false;

        show(p, null, "");
        return true;
    }

    public void show(Player p) {
        showIfNeeded(p);
    }

    private void show(Player p, Component secondLine, String initial) {
        // 혹시 이미 설정됐으면 캔슬
        String cn = manager.getCustomNickname(p.getUniqueId());
        if (cn != null && !cn.trim().isEmpty()) return;

        Component title = Component.text("닉네임 설정", NamedTextColor.WHITE);
        Component line1 = Component.text("원하는 닉네임 생성", NamedTextColor.WHITE);

        Component defaultRule = Component.text("닉네임 설정규칙: 2~8자 한글,영어,숫자 가능 / 특수문자, 공백 불가능\n이외에도 운영자 사칭, 비속어, 성드립이 들어간 닉네임은 제재 대상입니다.", NamedTextColor.GRAY);
        Component line2 = (secondLine == null) ? defaultRule : secondLine;

        DialogBase base = DialogBase.builder(title)
                .canCloseWithEscape(false)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.CLOSE)
                .body(List.of(
                        DialogBody.plainMessage(line1),
                        DialogBody.plainMessage(line2)
                ))
                .inputs(List.of(
                        DialogInput.text(INPUT_KEY, Component.text("닉네임", NamedTextColor.WHITE))
                                .maxLength(8)
                                .width(300)
                                .initial(initial == null ? "" : initial)
                                .labelVisible(true)
                                .build()
                ))
                .build();

        ActionButton setButton = ActionButton.create(
                Component.text("이름 설정", NamedTextColor.WHITE),
                null,
                200,
                DialogAction.customClick(
                        (view, audience) -> handleSubmit(p.getUniqueId(), view.getText(INPUT_KEY), audience),
                        ClickCallback.Options.builder()
                                .lifetime(Duration.ofMinutes(2))
                                .uses(1)
                                .build()
                )
        );

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.notice(setButton))
        );

        p.showDialog(dialog);
    }

    private void handleSubmit(UUID uuid, String input, Audience audience) {
        if (!(audience instanceof Player p)) return;
        if (!p.getUniqueId().equals(uuid)) return; // 안전장치

        String value = (input == null) ? "" : input.trim();

        // 이미 설정됐으면 캔슬
        String existing = manager.getCustomNickname(uuid);
        if (existing != null && !existing.trim().isEmpty()) return;

        // 규칙 체크
        if (!RULE.matcher(value).matches()) {
            Component err = Component.text("닉네임 설정규칙: 2~8자 한글,영어,숫자 가능 특수문자 불가능", NamedTextColor.RED)
                    .decorate(TextDecoration.BOLD);
            Bukkit.getScheduler().runTask(plugin, () -> show(p, err, value));
            return;
        }

        // 운영자 사칭 닉네임 체크
        if (containsImpersonationWord(value)) {
            Component err = Component.text("운영자 사칭으로 오해될 수 있는 닉네임은 사용할 수 없습니다.", NamedTextColor.RED)
                    .decorate(TextDecoration.BOLD);
            Bukkit.getScheduler().runTask(plugin, () -> show(p, err, value));
            return;
        }

        // 중복 체크 (본인 uuid는 제외)
        if (manager.isCustomNicknameTaken(value, uuid)) {
            Component dup = Component.text("이미 존재하는 닉네임입니다", NamedTextColor.RED)
                    .decorate(TextDecoration.BOLD);
            Bukkit.getScheduler().runTask(plugin, () -> show(p, dup, value));
            return;
        }

        // 저장 전에는 커스텀 닉네임이 없었으므로 새로운 유저로 취급
        String beforeNick = manager.getDisplayNickname(uuid);
        if (manager.getCustomNickname(p) == null) {
            if (plugin instanceof org.y0x79min.rPG_Server.RPG_Server rpg
                    && rpg.getPromotionalReferralManager() != null) {
                rpg.getPromotionalReferralManager().announceNewCustomNickname(p, value);
            }
        }

        manager.setCustomNickname(uuid, value);
        if (plugin instanceof org.y0x79min.rPG_Server.RPG_Server rpg && rpg.getGameLogManager() != null) {
            rpg.getGameLogManager().nickname(p, "initial", beforeNick, value, 0L, rpg.getPlayerInfoManager().getCash(p));
        }
    }

    private boolean containsImpersonationWord(String nickname) {
        if (nickname == null) return false;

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
}
