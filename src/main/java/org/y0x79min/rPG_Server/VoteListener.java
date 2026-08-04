package org.y0x79min.rPG_Server;

import com.vexsoftware.votifier.model.Vote;
import com.vexsoftware.votifier.model.VotifierEvent;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.ObjectContents;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class VoteListener implements Listener {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private static final long JACKPOT_EXTRA_ROLL_DELAY_TICKS = 5L;

    private static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    private final RPG_Server plugin;

    public VoteListener(RPG_Server plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onVote(VotifierEvent e) {
        Vote vote = e.getVote();

        String playerName = vote.getUsername();
        String serviceName = normalizeVoteServiceName(vote.getServiceName());

        if (playerName == null || playerName.isBlank()) {
            plugin.getLogger().warning("[Vote] reward failed: empty player name");
            return;
        }

        playerName = playerName.trim();

        UUID uuid = resolveVotePlayerUuid(playerName);
        if (uuid == null) {
            plugin.getLogger().warning("[Vote] reward failed: player not found / player=" + playerName);
            return;
        }

        PlayerState state = getVotePlayerState(uuid);
        if (state == null) {
            plugin.getLogger().warning("[Vote] reward failed: player state not found / player="
                    + playerName + " / uuid=" + uuid);
            return;
        }

        String serviceKey = normalizeVoteServiceKey(serviceName);
        LocalDate today = LocalDate.now(KST);
        String todayText = today.format(DATE_FORMAT);
        String nowText = OffsetDateTime.now(KST).format(TIME_FORMAT);

        PlayerState.VoteRewardRecord record = state.getVoteRewardRecord(serviceKey);
        if (record != null && todayText.equals(record.getLastRewardDate())) {
            Player online = Bukkit.getPlayer(uuid);
            if (online != null && online.isOnline()) {
                online.sendMessage("§7[ §a추천 §7] §f오늘은 이미 §e" + serviceName + "§f 추천 보상을 받았습니다.");
            }
            plugin.getLogger().info("[Vote] duplicate reward blocked: " + playerName
                    + " / site=" + serviceName + " / date=" + todayText);
            return;
        }

        state.setVoteRewardRecord(serviceKey, serviceName, todayText, nowText);
        saveVoteState(uuid, state);

        final UUID finalUuid = uuid;
        final String finalPlayerName = playerName;
        final String finalServiceName = serviceName;

        Bukkit.getScheduler().runTask(plugin,
                () -> processVoteRewardRoll(finalUuid, finalPlayerName, finalServiceName, false));

        plugin.getLogger().info("[Vote] reward queued: " + playerName + " / site=" + serviceName
                + " / rolls=1 / at=" + nowText);
    }

    private void processVoteRewardRoll(UUID uuid, String playerName, String serviceName, boolean bonusRoll) {
        VoteRoll roll = rollVoteReward();

        if (roll.jackpot()) {
            VoteReward jackpotReward = rollNormalVoteReward();
            AppliedVoteReward applied = applyVoteReward(uuid, jackpotReward);
            if (applied == null) {
                plugin.getLogger().warning("[Vote] jackpot reward failed: player=" + playerName + " / uuid=" + uuid);
                return;
            }
            progressLuckyTicketWin(uuid, applied);

            Player online = Bukkit.getPlayer(uuid);
            if (online != null && online.isOnline()) {
                online.sendMessage(voteJackpotRewardMessage(applied));
                playJackpotEffects(online);
            }

            plugin.getLogger().info("[Vote] jackpot reward paid: " + playerName
                    + " / site=" + serviceName
                    + " / reward=" + applied.kind().logName
                    + " / amount=+" + applied.amount()
                    + " / before=" + applied.before()
                    + " / after=" + applied.after()
                    + " / bonusRoll=" + bonusRoll);

            Bukkit.getScheduler().runTaskLater(plugin, () -> processVoteRewardRoll(uuid, playerName, serviceName, true),
                    JACKPOT_EXTRA_ROLL_DELAY_TICKS);
            return;
        }

        AppliedVoteReward applied = applyVoteReward(uuid, roll.reward());
        if (applied == null) {
            plugin.getLogger().warning("[Vote] reward failed during roll: player=" + playerName + " / uuid=" + uuid);
            return;
        }
        progressLuckyTicketWin(uuid, applied);

        Player online = Bukkit.getPlayer(uuid);
        if (online != null && online.isOnline()) {
            online.sendMessage(voteRewardClaimMessage(applied));
            playNormalRewardEffects(online);
        }

        plugin.getLogger().info("[Vote] reward paid: " + playerName
                + " / site=" + serviceName
                + " / reward=" + applied.kind().logName
                + " / amount=+" + applied.amount()
                + " / before=" + applied.before()
                + " / after=" + applied.after()
                + " / bonusRoll=" + bonusRoll);
    }

    private AppliedVoteReward applyVoteReward(UUID uuid, VoteReward reward) {
        if (uuid == null || reward == null || reward.amount() <= 0)
            return null;

        PlayerState state = getVotePlayerState(uuid);
        if (state == null)
            return null;

        if (reward.kind() == VoteRewardKind.EXPERIENCE_ELIXIR) {
            BuffManager buffManager = plugin.getPlayerStateManager().getBuffManager();
            if (buffManager == null || !buffManager.giveExperienceElixir(uuid, 50, 10, reward.amount()))
                return null;
            progressVoteQuest(uuid);
            return new AppliedVoteReward(reward.kind(), reward.amount(), -1L, -1L);
        }

        long before = getRewardBalance(state, reward.kind());
        addReward(state, reward);
        long after = getRewardBalance(state, reward.kind());

        saveVoteState(uuid, state);
        progressVoteQuest(uuid);

        return new AppliedVoteReward(reward.kind(), reward.amount(), before, after);
    }

    private void progressVoteQuest(UUID uuid) {
        if (uuid == null || plugin.getQuestManager() == null)
            return;

        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline())
            return;

        plugin.getQuestManager().progress(player, QuestManager.QuestAction.VOTE_REWARD);
    }

    private void progressLuckyTicketWin(UUID uuid, AppliedVoteReward applied) {
        if (uuid == null || applied == null || applied.amount() != 2)
            return;
        if (applied.kind() != VoteRewardKind.SKILL_TICKET
                && applied.kind() != VoteRewardKind.PET_TICKET)
            return;
        AchievementManager achievements = plugin.getPlayerStateManager().getAchievementManager();
        if (achievements != null) {
            achievements.addProgressByKey(uuid, AchievementManager.PROGRESS_LUCKY_TICKET_WIN, 1);
        }
    }

    private long getRewardBalance(PlayerState state, VoteRewardKind kind) {
        return switch (kind) {
            case SKILL_TICKET -> state.getSkillDrawTickets();
            case PET_TICKET -> state.getPetDrawTickets();
            case ENERGY -> state.getEnergyPoints();
            case ABILITY_POINT -> state.getAbilityPoints();
            case EXPERIENCE_ELIXIR -> -1L;
        };
    }

    private void addReward(PlayerState state, VoteReward reward) {
        switch (reward.kind()) {
            case SKILL_TICKET -> state.addSkillDrawTickets(reward.amount());
            case PET_TICKET -> state.addPetDrawTickets(reward.amount());
            case ENERGY -> state.addEnergyPoints(reward.amount());
            case ABILITY_POINT -> state.addAbilityPoints(reward.amount());
            case EXPERIENCE_ELIXIR -> {
            }
        }
    }

    private VoteRoll rollVoteReward() {
        double roll = ThreadLocalRandom.current().nextDouble(100.0);

        if (roll < 5.0)
            return VoteRoll.normal(new VoteReward(VoteRewardKind.SKILL_TICKET, 2));
        if (roll < 10.0)
            return VoteRoll.normal(new VoteReward(VoteRewardKind.PET_TICKET, 2));
        if (roll < 20.0)
            return VoteRoll.normal(new VoteReward(VoteRewardKind.SKILL_TICKET, 1));
        if (roll < 30.0)
            return VoteRoll.normal(new VoteReward(VoteRewardKind.PET_TICKET, 1));
        if (roll < 40.0)
            return VoteRoll.normal(new VoteReward(VoteRewardKind.ENERGY, 2));
        if (roll < 65.0)
            return VoteRoll.normal(new VoteReward(VoteRewardKind.ENERGY, 1));
        if (roll < 70.0)
            return VoteRoll.normal(new VoteReward(VoteRewardKind.ABILITY_POINT, 20));
        if (roll < 85.0)
            return VoteRoll.normal(new VoteReward(VoteRewardKind.ABILITY_POINT, 10));
        if (roll < 95.0)
            return VoteRoll.normal(new VoteReward(VoteRewardKind.EXPERIENCE_ELIXIR, 1));

        return VoteRoll.jackpotRoll();
    }

    private VoteReward rollNormalVoteReward() {
        double roll = ThreadLocalRandom.current().nextDouble(95.0);

        if (roll < 5.0)
            return new VoteReward(VoteRewardKind.SKILL_TICKET, 2);
        if (roll < 10.0)
            return new VoteReward(VoteRewardKind.PET_TICKET, 2);
        if (roll < 20.0)
            return new VoteReward(VoteRewardKind.SKILL_TICKET, 1);
        if (roll < 30.0)
            return new VoteReward(VoteRewardKind.PET_TICKET, 1);
        if (roll < 40.0)
            return new VoteReward(VoteRewardKind.ENERGY, 2);
        if (roll < 65.0)
            return new VoteReward(VoteRewardKind.ENERGY, 1);
        if (roll < 70.0)
            return new VoteReward(VoteRewardKind.ABILITY_POINT, 20);
        if (roll < 85.0)
            return new VoteReward(VoteRewardKind.ABILITY_POINT, 10);
        return new VoteReward(VoteRewardKind.EXPERIENCE_ELIXIR, 1);
    }

    private Component votePrefix() {
        return Component.text("[", NamedTextColor.WHITE)
                .append(Component.text("추천 이벤트", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false));
    }

    private Component rewardIcon(VoteRewardKind kind) {
        if (kind == VoteRewardKind.EXPERIENCE_ELIXIR) {
            return Component.object(ObjectContents.sprite(
                    Key.key("minecraft", "items"),
                    Key.key("minecraft", "item/experience_bottle"))).color(NamedTextColor.WHITE);
        }
        return Component.text(kind.icon, kind.iconColor).decoration(TextDecoration.BOLD, false);
    }

    private Component voteRewardClaimMessage(AppliedVoteReward reward) {
        Component icon = rewardIcon(reward.kind());

        if (reward.kind() == VoteRewardKind.EXPERIENCE_ELIXIR) {
            return votePrefix()
                    .append(icon)
                    .append(Component.text(" 경험의 비약 50% (10분) x" + reward.amount() + "개를 획득하였습니다.",
                            NamedTextColor.AQUA).decorate(TextDecoration.BOLD));
        }

        return votePrefix()
                .append(Component.text(reward.kind().label + " ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text(formatComma(reward.amount()), NamedTextColor.GREEN)
                        .decorate(TextDecoration.BOLD))
                .append(icon)
                .append(Component.text(reward.kind().unit + "를 획득하였습니다. ", NamedTextColor.WHITE)
                        .decoration(TextDecoration.BOLD, false))
                .append(Component.text("(보유량: ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(reward.before()), NamedTextColor.WHITE))
                .append(icon)
                .append(Component.text(" → ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(reward.after()), NamedTextColor.WHITE))
                .append(icon)
                .append(Component.text(")", NamedTextColor.GRAY));
    }

    private Component voteJackpotRewardMessage(AppliedVoteReward reward) {
        Component icon = rewardIcon(reward.kind());

        if (reward.kind() == VoteRewardKind.EXPERIENCE_ELIXIR) {
            return votePrefix()
                    .append(Component.text("✦ 초대박 특별 보너스!! ", NamedTextColor.RED)
                            .decorate(TextDecoration.BOLD))
                    .append(icon)
                    .append(Component.text(" 경험의 비약 50% (10분) x" + reward.amount() + "개 획득 하고! ",
                            NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                    .append(Component.text("한번 더!", NamedTextColor.GOLD).decorate(TextDecoration.BOLD));
        }

        return votePrefix()
                .append(Component.text("✦ ", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .append(Component.text("초대박 특별 보너스!! ", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .append(Component.text(reward.kind().label + " ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text(formatComma(reward.amount()), NamedTextColor.GREEN)
                        .decorate(TextDecoration.BOLD))
                .append(icon)
                .append(Component.text(reward.kind().unit + " 획득 하고! ", NamedTextColor.WHITE)
                        .decoration(TextDecoration.BOLD, false))
                .append(Component.text("한번 더! ", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .append(Component.text("(보유량: ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(reward.before()), NamedTextColor.WHITE))
                .append(icon)
                .append(Component.text(" → ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(reward.after()), NamedTextColor.WHITE))
                .append(icon)
                .append(Component.text(")", NamedTextColor.GRAY));
    }

    private void playNormalRewardEffects(Player player) {
        if (player == null || !player.isOnline())
            return;

        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.6f);
    }

    private void playJackpotEffects(Player player) {
        if (player == null || !player.isOnline())
            return;

        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.1f);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 0.8f);
        player.playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.7f, 1.4f);

        for (int i = 0; i < 4; i++) {
            long delay = i * 2L;

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline())
                    return;

                Location center = player.getLocation().add(0.0, 1.1, 0.0);
                World world = center.getWorld();
                if (world == null)
                    return;

                world.spawnParticle(Particle.FIREWORK, center, 28, 0.9, 0.7, 0.9, 0.16);
                world.spawnParticle(Particle.TOTEM_OF_UNDYING, center, 18, 0.7, 0.5, 0.7, 0.10);
                world.spawnParticle(Particle.ELECTRIC_SPARK, center, 16, 0.8, 0.6, 0.8, 0.12);
            }, delay);
        }
    }

    private PlayerState getVotePlayerState(UUID uuid) {
        if (uuid == null || plugin.getPlayerStateManager() == null)
            return null;

        PlayerState state = plugin.getPlayerStateManager().getState(uuid);
        if (state != null)
            return state;

        return plugin.getPlayerStateManager().getYmlManager().loadOrCreate(uuid);
    }

    private void saveVoteState(UUID uuid, PlayerState state) {
        if (uuid == null || state == null || plugin.getPlayerStateManager() == null)
            return;

        plugin.getPlayerStateManager().getYmlManager().save(uuid, state);
    }

    private String normalizeVoteServiceName(String serviceName) {
        if (serviceName == null || serviceName.isBlank())
            return "unknown";
        return serviceName.trim();
    }

    private String normalizeVoteServiceKey(String serviceName) {
        String normalized = normalizeVoteServiceName(serviceName)
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9가-힣_-]+", "_")
                .replaceAll("_+", "_")
                .replaceAll("^_+|_+$", "");
        return normalized.isBlank() ? "unknown" : normalized;
    }

    private UUID resolveVotePlayerUuid(String playerName) {
        Player online = Bukkit.getPlayerExact(playerName);
        if (online != null) {
            return online.getUniqueId();
        }

        if (plugin.getPlayerInfoManager() == null)
            return null;

        UUID byRealName = plugin.getPlayerInfoManager().getUuidByRealNickname(playerName);
        if (byRealName != null) {
            return byRealName;
        }

        UUID byCustomName = plugin.getPlayerInfoManager().getUuidByCustomNickname(playerName);
        if (byCustomName != null) {
            return byCustomName;
        }

        UUID byCashNick = plugin.getPlayerInfoManager().getUuidByCashNick(playerName);
        if (byCashNick != null) {
            return byCashNick;
        }

        return null;
    }

    private String formatComma(long value) {
        return String.format(Locale.KOREA, "%,d", value).replace(",", "¸");
    }

    private enum VoteRewardKind {
        SKILL_TICKET("스킬뽑기권", "📖", NamedTextColor.LIGHT_PURPLE, "개", "skill_ticket"),
        PET_TICKET("펫뽑기권", "🐤", NamedTextColor.BLUE, "개", "pet_ticket"),
        ENERGY("에너지", "⚡", NamedTextColor.GOLD, "개", "energy"),
        ABILITY_POINT("어빌리티 포인트", "🥇", NamedTextColor.DARK_AQUA, "개", "ability_point"),
        EXPERIENCE_ELIXIR("경험의 비약 50% (10분)", "", NamedTextColor.AQUA, "개", "experience_elixir_50");

        private final String label;
        private final String icon;
        private final NamedTextColor iconColor;
        private final String unit;
        private final String logName;

        VoteRewardKind(String label, String icon, NamedTextColor iconColor, String unit, String logName) {
            this.label = label;
            this.icon = icon;
            this.iconColor = iconColor;
            this.unit = unit;
            this.logName = logName;
        }
    }

    private record VoteReward(VoteRewardKind kind, int amount) {
    }

    private record AppliedVoteReward(VoteRewardKind kind, int amount, long before, long after) {
    }

    private record VoteRoll(boolean jackpot, VoteReward reward) {
        private static VoteRoll normal(VoteReward reward) {
            return new VoteRoll(false, reward);
        }

        private static VoteRoll jackpotRoll() {
            return new VoteRoll(true, null);
        }
    }
}
