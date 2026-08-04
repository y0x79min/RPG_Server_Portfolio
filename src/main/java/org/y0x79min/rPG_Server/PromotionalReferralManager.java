package org.y0x79min.rPG_Server;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.event.player.AsyncChatEvent;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.y0x79min.rPG_Server.database.ReferralRepository;
import org.y0x79min.rPG_Server.database.ReferralRepository.ReferralRecord;

import java.text.NumberFormat;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class PromotionalReferralManager implements Listener {

    private static final String INPUT_KEY = "promoter";
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int DAILY_WELCOME_LIMIT = 10;
    private static final long WELCOME_TIMEOUT_MS = 60_000L;

    private final RPG_Server plugin;
    private final ReferralRepository repository;
    private final LegacyComponentSerializer legacy = LegacyComponentSerializer.legacySection();
    private final PlainTextComponentSerializer plain = PlainTextComponentSerializer.plainText();
    private final Map<UUID, WelcomeCounter> welcomeCounters = new ConcurrentHashMap<>();
    private final Map<UUID, List<WelcomeOpportunity>> welcomeOpportunities = new ConcurrentHashMap<>();

    public PromotionalReferralManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.repository = plugin.getDatabaseManager().referrals();
    }

    public void openDialog(Player player) {
        openDialog(player, null, "");
    }

    public void openDialog(Player player, Component notice, String initial) {
        if (player == null || !player.isOnline()) {
            return;
        }

        Optional<ReferralRecord> myReferral = repository.findByReferrer(player.getUniqueId());
        if (myReferral.isPresent()) {
            player.showDialog(createReferredListDialog(player, notice));
            return;
        }

        player.showDialog(createSubmitDialog(player, notice, initial));
    }

    public void openAfterTutorial(Player player) {
        if (player == null) {
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                openDialog(player);
            }
        }, 10L);
    }

    public void announceNewCustomNickname(Player newcomer, String nickname) {
        if (newcomer == null || nickname == null || nickname.isBlank()) {
            return;
        }

        for (Player target : Bukkit.getOnlinePlayers()) {
            if (target.getUniqueId().equals(newcomer.getUniqueId())) {
                continue;
            }

            int remaining = remainingWelcomeCount(target.getUniqueId());
            target.sendMessage("§a새로운 유저의 이름은 §f" + nickname + "§a입니다. 환영해주세요~");
            if (remaining > 0) {
                target.sendMessage("§f안녕하세요§a가 포함된 채팅을 입력하면 §e1000골드§a를 받습니다.§7(오늘남은 횟수 "
                        + remaining + ")");
                addWelcomeOpportunity(target.getUniqueId(), newcomer.getUniqueId());
            }
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onChat(AsyncChatEvent event) {
        String message = plain.serialize(event.message());
        if (message == null || !message.contains("안녕하세")) {
            return;
        }

        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> claimWelcomeReward(player));
    }

    public void onBeginnerQuestCompleted(UUID referrerUuid) {
        Optional<UUID> promoterUuid = repository.markBeginnerBonusPaid(referrerUuid);
        promoterUuid.ifPresent(uuid -> {
            giveReward(uuid, RewardKind.SKILL_TICKET, 1, "추천한 유저의 초보자퀘스트 완료 보상");
            giveReward(uuid, RewardKind.PET_TICKET, 1, "추천한 유저의 초보자퀘스트 완료 보상");
        });
    }

    private Dialog createSubmitDialog(Player player, Component notice, String initial) {
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(legacy.deserialize("""
                §e§l추천 보상
                §f추천하면 즉시 §b펫뽑기권 §f1개, §d스킬뽑기권 §f1개,
                §6에너지 §f3개, §e3000골드§f를 받습니다.

                §8지금 추천하지 않더라도 나중에 가능합니다.
                §f추천 받고 온 게 아니라면 §a자신을 잘 도와주는 유저§f를 추천해주세요.
                """), 520));
        if (notice != null) {
            body.add(DialogBody.plainMessage(notice, 520));
        }

        DialogBase base = DialogBase.builder(Component.text("추천인(홍보) 이벤트", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD))
                .canCloseWithEscape(true)
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .body(body)
                .inputs(List.of(DialogInput.text(INPUT_KEY, Component.text("추천할 유저의 닉네임을 입력하세요"))
                        .maxLength(16)
                        .width(300)
                        .initial(initial == null ? "" : initial)
                        .labelVisible(true)
                        .build()))
                .build();

        ActionButton submit = ActionButton.create(
                Component.text("추천", NamedTextColor.GREEN).decorate(TextDecoration.BOLD),
                null,
                160,
                DialogAction.customClick(
                        (view, audience) -> handleReferralSubmit(player.getUniqueId(), view.getText(INPUT_KEY),
                                audience),
                        ClickCallback.Options.builder()
                                .lifetime(Duration.ofMinutes(3))
                                .uses(1)
                                .build()));

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.RED))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> audience.closeDialog())))
                .width(160)
                .build();

        return Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(submit), close, 1)));
    }

    private Dialog createReferredListDialog(Player player, Component notice) {
        List<DialogBody> body = new ArrayList<>();
        if (notice != null) {
            body.add(DialogBody.plainMessage(notice, 520));
        }

        body.add(DialogBody.plainMessage(legacy.deserialize("""
                §a§l추천 보상\n
                §7추천한 유저가 초보자퀘스트 완료 전
                §e3000골드§f, §6에너지 §f3개\n
                §7추천한 유저가 초보자퀘스트 완료 상태이거나 추천 이후 퀘스트 완료시
                §b펫뽑기권 §f2개§7, §d스킬뽑기권 §f2개
                """), 520));

        body.add(DialogBody.plainMessage(Component.text("┌────────── 나를 추천한 유저 목록 ──────────┐ ", NamedTextColor.AQUA)
                .decorate(TextDecoration.BOLD), 520));

        List<ReferralRecord> records = repository.findByPromoter(player.getUniqueId());
        if (records.isEmpty()) {
            body.add(DialogBody.plainMessage(Component.text("아직 나를 추천한 유저가 없습니다.", NamedTextColor.GRAY), 520));
        } else {
            StringBuilder lines = new StringBuilder();
            for (ReferralRecord record : records) {
                if (!lines.isEmpty()) {
                    lines.append('\n');
                }
                lines.append(formatReferralLine(record));
            }
            body.add(DialogBody.plainMessage(Component.text(lines.toString(), NamedTextColor.WHITE), 520));
        }

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.RED))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> audience.closeDialog())))
                .width(120)
                .build();

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("추천인(홍보) 이벤트", NamedTextColor.GOLD)
                        .decorate(TextDecoration.BOLD))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .build())
                .type(DialogType.notice(close)));
    }

    private void handleReferralSubmit(UUID referrerUuid, String input, Audience audience) {
        if (!(audience instanceof Player player)) {
            return;
        }
        if (!player.getUniqueId().equals(referrerUuid)) {
            return;
        }

        String value = input == null ? "" : input.trim();
        if (value.isBlank()) {
            openDialog(player, Component.text("추천할 유저 닉네임을 입력해주세요.", NamedTextColor.RED), value);
            return;
        }
        if (repository.findByReferrer(referrerUuid).isPresent()) {
            openDialog(player, Component.text("이미 추천을 완료했습니다.", NamedTextColor.RED), value);
            return;
        }

        UUID promoterUuid = resolvePlayerUuid(value);
        if (promoterUuid == null) {
            openDialog(player, Component.text("해당 닉네임의 유저를 찾을 수 없습니다.", NamedTextColor.RED), value);
            return;
        }
        if (promoterUuid.equals(referrerUuid)) {
            openDialog(player, Component.text("자기 자신은 추천할 수 없습니다.", NamedTextColor.RED), value);
            return;
        }

        boolean completed = isBeginnerQuestCompleted(referrerUuid);
        if (!repository.createReferral(referrerUuid, promoterUuid, completed)) {
            openDialog(player, Component.text("이미 추천을 완료했습니다.", NamedTextColor.RED), value);
            return;
        }

        giveReward(referrerUuid, RewardKind.PET_TICKET, 1, "추천 입력 보상");
        giveReward(referrerUuid, RewardKind.SKILL_TICKET, 1, "추천 입력 보상");
        giveReward(referrerUuid, RewardKind.ENERGY, 3, "추천 입력 보상");
        giveReward(referrerUuid, RewardKind.GOLD, 3000, "추천 입력 보상");

        if (completed) {
            giveReward(promoterUuid, RewardKind.PET_TICKET, 2, "추천받은 보상");
            giveReward(promoterUuid, RewardKind.SKILL_TICKET, 2, "추천받은 보상");
        } else {
            giveReward(promoterUuid, RewardKind.GOLD, 3000, "추천받은 보상");
            giveReward(promoterUuid, RewardKind.ENERGY, 3, "추천받은 보상");
        }

        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(player, QuestManager.QuestAction.VOTE_REWARD);
        }

        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
        openDialog(player, Component.text("추천이 완료되었습니다.", NamedTextColor.GREEN), "");
    }

    private UUID resolvePlayerUuid(String nickname) {
        String cleaned = stripLegacyColors(nickname);
        UUID uuid = plugin.getPlayerInfoManager().getUuidByCustomNickname(cleaned);
        if (uuid != null) {
            return uuid;
        }
        uuid = plugin.getPlayerInfoManager().getUuidByRealNickname(cleaned);
        if (uuid != null) {
            return uuid;
        }

        String target = normalizeNickname(cleaned);
        if (target.isBlank()) {
            return null;
        }

        Set<UUID> all = plugin.getPlayerInfoManager().getYml().getAllUuids();
        for (UUID candidate : all) {
            if (normalizeNickname(plugin.getPlayerInfoManager().getCustomNickname(candidate)).equals(target)) {
                return candidate;
            }
            if (normalizeNickname(plugin.getPlayerInfoManager().getRealNickname(candidate)).equals(target)) {
                return candidate;
            }
        }
        return null;
    }

    private String normalizeNickname(String text) {
        String stripped = stripLegacyColors(text);
        return stripped == null ? "" : stripped.trim().toLowerCase(Locale.ROOT);
    }

    private String stripLegacyColors(String text) {
        if (text == null) {
            return "";
        }

        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c == '§' || c == '짠' || c == '&') && i + 1 < text.length()) {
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

    public boolean isBeginnerQuestCompleted(UUID uuid) {
        if (uuid == null || plugin.getPlayerStateManager() == null) {
            return false;
        }

        PlayerState state = plugin.getPlayerStateManager().getState(uuid);
        if (state == null) {
            state = plugin.getPlayerStateManager().getYmlManager().loadOrCreate(uuid);
        }
        return state != null && state.getTutorial() == -1 && state.getQuestNumber() >= 100;
    }

    private String formatReferralLine(ReferralRecord record) {
        UUID referrerUuid = record.referrerUuid();
        PlayerState state = plugin.getPlayerStateManager().getState(referrerUuid);
        if (state == null) {
            state = plugin.getPlayerStateManager().getYmlManager().loadOrCreate(referrerUuid);
        }
        int level = state == null ? 1 : Math.max(1, state.getLevel());
        String name = plugin.getPlayerInfoManager().getDisplayNickname(referrerUuid);
        if (name == null || name.isBlank()) {
            name = plugin.getPlayerInfoManager().getRealNickname(referrerUuid);
        }
        if (name == null || name.isBlank()) {
            name = referrerUuid.toString();
        }
        return "[Lv." + level + "] " + name + " / 초보자퀘스트 추가보상 "
                + (record.beginnerBonusPaid() ? "지급완료" : "미지급");
    }

    private void claimWelcomeReward(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }

        UUID uuid = player.getUniqueId();
        pruneWelcomeOpportunities(uuid);
        List<WelcomeOpportunity> list = welcomeOpportunities.get(uuid);
        if (list == null || list.isEmpty()) {
            return;
        }

        WelcomeCounter counter = counter(uuid);
        if (!counter.canClaim()) {
            return;
        }

        list.remove(0);
        counter.claimed++;
        giveReward(uuid, RewardKind.GOLD, 1000, "신규 유저 환영 보상");
        if (list.isEmpty()) {
            welcomeOpportunities.remove(uuid);
        }
    }

    private int remainingWelcomeCount(UUID uuid) {
        WelcomeCounter counter = counter(uuid);
        return Math.max(0, DAILY_WELCOME_LIMIT - counter.claimed);
    }

    private WelcomeCounter counter(UUID uuid) {
        LocalDate today = LocalDate.now(KST);
        WelcomeCounter counter = welcomeCounters.computeIfAbsent(uuid, ignored -> new WelcomeCounter(today, 0));
        if (!today.equals(counter.date)) {
            counter.date = today;
            counter.claimed = 0;
        }
        return counter;
    }

    private void addWelcomeOpportunity(UUID playerUuid, UUID newcomerUuid) {
        if (remainingWelcomeCount(playerUuid) <= 0) {
            return;
        }
        pruneWelcomeOpportunities(playerUuid);
        welcomeOpportunities.computeIfAbsent(playerUuid, ignored -> new ArrayList<>())
                .add(new WelcomeOpportunity(newcomerUuid, System.currentTimeMillis() + WELCOME_TIMEOUT_MS));
    }

    private void pruneWelcomeOpportunities(UUID playerUuid) {
        List<WelcomeOpportunity> list = welcomeOpportunities.get(playerUuid);
        if (list == null) {
            return;
        }

        long now = System.currentTimeMillis();
        for (Iterator<WelcomeOpportunity> it = list.iterator(); it.hasNext();) {
            if (it.next().expiresAt < now) {
                it.remove();
            }
        }
        if (list.isEmpty()) {
            welcomeOpportunities.remove(playerUuid);
        }
    }

    private void giveReward(UUID uuid, RewardKind kind, long amount, String reason) {
        if (uuid == null || kind == null || amount <= 0) {
            return;
        }

        long before = balance(uuid, kind);
        boolean ok = switch (kind) {
            case GOLD -> plugin.getPlayerInfoManager().addMoney(uuid, amount);
            case ENERGY -> plugin.getPlayerInfoManager().addEnergyPoints(uuid, safeInt(amount));
            case SKILL_TICKET -> plugin.getPlayerInfoManager().addSkillDrawTickets(uuid, safeInt(amount));
            case PET_TICKET -> plugin.getPlayerInfoManager().addPetDrawTickets(uuid, safeInt(amount));
        };
        if (!ok) {
            return;
        }

        long after = balance(uuid, kind);
        Player online = Bukkit.getPlayer(uuid);
        if (online != null && online.isOnline()) {
            online.sendMessage(rewardMessage(kind, amount, before, after, reason));
        }
    }

    private long balance(UUID uuid, RewardKind kind) {
        return switch (kind) {
            case GOLD -> plugin.getPlayerInfoManager().getMoney(uuid);
            case ENERGY -> plugin.getPlayerInfoManager().getEnergyPoints(uuid);
            case SKILL_TICKET -> plugin.getPlayerInfoManager().getSkillDrawTickets(uuid);
            case PET_TICKET -> plugin.getPlayerInfoManager().getPetDrawTickets(uuid);
        };
    }

    private Component rewardMessage(RewardKind kind, long amount, long before, long after, String reason) {
        return Component.text("[추천인 이벤트] ", NamedTextColor.GREEN).decorate(TextDecoration.BOLD)
                .append(Component.text(reason + " - ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                .append(Component.text(kind.label + " ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text(formatComma(amount), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(Component.text(kind.icon, kind.color))
                .append(Component.text(kind.unit + " 지급 ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                .append(Component.text("(보유량: ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(before), NamedTextColor.WHITE))
                .append(Component.text(" -> ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(after), NamedTextColor.WHITE))
                .append(Component.text(")", NamedTextColor.GRAY));
    }

    private int safeInt(long amount) {
        return amount > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) amount;
    }

    private String formatComma(long value) {
        return NumberFormat.getIntegerInstance(Locale.KOREA).format(value);
    }

    private enum RewardKind {
        GOLD("골드", "💰", "", NamedTextColor.YELLOW),
        ENERGY("에너지", "⚡", "개", NamedTextColor.GOLD),
        SKILL_TICKET("스킬뽑기권", "📖", "개", NamedTextColor.LIGHT_PURPLE),
        PET_TICKET("펫뽑기권", "🐤", "개", NamedTextColor.BLUE);

        private final String label;
        private final String icon;
        private final String unit;
        private final NamedTextColor color;

        RewardKind(String label, String icon, String unit, NamedTextColor color) {
            this.label = label;
            this.icon = icon;
            this.unit = unit;
            this.color = color;
        }
    }

    private static final class WelcomeCounter {
        private LocalDate date;
        private int claimed;

        private WelcomeCounter(LocalDate date, int claimed) {
            this.date = date;
            this.claimed = claimed;
        }

        private boolean canClaim() {
            return claimed < DAILY_WELCOME_LIMIT;
        }
    }

    private record WelcomeOpportunity(UUID newcomerUuid, long expiresAt) {
    }
}
