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
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.y0x79min.rPG_Server.boss.BossRegionType;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class DailyQuestManager implements Listener {

    private static final UUID DAILY_QUEST_NPC_UUID = UUID.fromString("a22e17f1-6287-2ea1-a4c9-10847e747f31");
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final int DAILY_LIMIT = 2;
    private static final int OFFER_COUNT = 8;

    private final RPG_Server plugin;
    private final NamespacedKey questPaperKey;
    private final NamespacedKey cashItemKey;

    public DailyQuestManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.questPaperKey = new NamespacedKey(plugin, "daily_quest_paper");
        this.cashItemKey = new NamespacedKey(plugin, "cash_item");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onNpcRightClick(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND)
            return;

        Entity clicked = e.getRightClicked();
        if (!DAILY_QUEST_NPC_UUID.equals(clicked.getUniqueId()))
            return;

        e.setCancelled(true);

        Player player = e.getPlayer();
        player.clearActiveItem();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline())
                return;
            player.clearActiveItem();
            open(player);
        });
    }

    public void open(Player player) {
        if (player == null || !player.isOnline())
            return;

        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null) {
            player.sendMessage("§7[§6모험가 길드§7] §f신분증을 조회할 수 없어요. 재접속 후 다시 말 걸어주세요.");
            return;
        }

        resetIfNewDay(player, state, true);

        if (!hasCompletedBeginnerQuest(state)) {
            player.sendMessage("§7[§6모험가 길드§7] §f초보자 의뢰를 완료하고 오세요.");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.7f, 0.8f);
            return;
        }

        if (hasActiveQuest(state)) {
            if (state.isDailyQuestReadyToClaim()) {
                player.showDialog(createClaimDialog(player));
            } else {
                player.showDialog(createActiveDialog(player));
            }
            return;
        }

        if (remainingCount(state) <= 0) {
            player.showDialog(createExhaustedDialog(player));
            return;
        }

        ensureOffers(player, state);
        if (state.getDailyQuestOffers().isEmpty()) {
            player.showDialog(createNoOfferDialog(player));
            return;
        }

        player.showDialog(createOfferDialog(player));
    }

    public void handleBossSoulGain(Player player, BossRegionType type, int bossLevel) {
        if (player == null || type == null || bossLevel <= 0)
            return;

        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;

        resetIfNewDay(player, state, true);
        if (!hasActiveQuest(state) || state.isDailyQuestReadyToClaim())
            return;
        if (!type.name().equals(state.getDailyQuestActiveBossKey()))
            return;
        if (bossLevel < state.getDailyQuestActiveLevel())
            return;

        state.setDailyQuestReadyToClaim(true);
        saveAndUpdate(player, state);

        player.sendMessage("§7[§6모험가 길드§7] §a오늘의 의뢰 조건을 달성했습니다. §f모험가 길드 직원을 찾아가 보상을 받아주세요!");
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.9f, 1.25f);
    }

    @EventHandler(ignoreCancelled = false, priority = EventPriority.HIGHEST)
    public void onUseQuestPaper(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player player))
            return;
        if (e.getClickedInventory() == null || e.getClickedInventory() != player.getInventory())
            return;
        if (e.getClick() != ClickType.RIGHT && e.getClick() != ClickType.SHIFT_RIGHT)
            return;

        ItemStack item = e.getCurrentItem();
        if (!isQuestPaperItem(item))
            return;
        e.setCancelled(true);

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline())
                return;
            player.showDialog(createQuestPaperConfirmDialog());
        });
    }

    private Dialog createQuestPaperConfirmDialog() {
        Component body = legacy("§f§l누군가 잃어버린 의뢰서\n\n"
                + "§7누군가 잃어버린 의뢰서이다.\n\n"
                + "§f인벤토리에서 우클릭하면 오늘 가능 의뢰 횟수와\n"
                + "§f추가적인 의뢰 목록이 하나 더 생긴다.\n\n"
                + "§c*주의 자정이 지나면 의뢰 가능 횟수와 목록이 초기화되니 사용에 주의하세요\n\n"
                + "§e자정이 지나면 추가된 의뢰 가능 횟수와 목록은 사라집니다.\n"
                + "§f오늘 안에 의뢰를 완료할 시간적 여유가 있을 때 사용하는 것을 권장합니다.\n\n"
                + "§c§l하루에 한 번만 사용할 수 있습니다.");

        ActionButton use = ActionButton.builder(legacy("§a§l사용한다"))
                .width(100)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    aud.closeDialog();
                    if (aud instanceof Player pl)
                        confirmUseQuestPaper(pl);
                })))
                .build();

        ActionButton cancel = ActionButton.builder(legacy("§7취소한다"))
                .width(100)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        return basicDialog("누군가 잃어버린 의뢰서", body, List.of(use, cancel), 2);
    }

    private void confirmUseQuestPaper(Player player) {
        if (player == null || !player.isOnline())
            return;

        ItemStack paper = findQuestPaperItem(player);
        if (paper == null) {
            player.sendMessage("§7[§6모험가 길드§7] §c사용할 의뢰서를 찾을 수 없습니다.");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.7f, 0.8f);
            return;
        }

        if (!addExtraDailyQuest(player))
            return;

        consumeOne(paper);
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.9f, 1.55f);
        player.sendMessage("§7[§6모험가 길드§7] §f누군가 잃어버린 의뢰서를 펼쳤습니다. §a오늘 가능 의뢰 횟수 +1§f, §b의뢰 목록 +1§f!");
    }

    public ItemStack createQuestPaperItem() {
        ItemStack item = new ItemStack(Material.FLOWER_BANNER_PATTERN, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return item;

        meta.displayName(legacy("§f§l누군가 잃어버린 의뢰서").decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                legacy("§7누군가 잃어버린 의뢰서이다.").decoration(TextDecoration.ITALIC, false),
                Component.empty(),
                legacy("§f인벤토리에서 우클릭하면 오늘 가능 의뢰 횟수와").decoration(TextDecoration.ITALIC, false),
                legacy("§f추가적인 의뢰 목록이 하나 더 생긴다.").decoration(TextDecoration.ITALIC, false),
                Component.empty(),
                legacy("§c*주의 자정이 지나면 의뢰 가능 횟수와 목록이 초기화되니 사용에 주의하세요").decoration(TextDecoration.ITALIC, false),
                Component.empty(),
                legacy("§c§l하루에 한 번만 사용할 수 있습니다.").decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(questPaperKey, PersistentDataType.BYTE, (byte) 1);
        meta.getPersistentDataContainer().set(cashItemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    public boolean isQuestPaperItem(ItemStack item) {
        if (item == null || item.getType() != Material.FLOWER_BANNER_PATTERN)
            return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return false;
        Byte value = meta.getPersistentDataContainer().get(questPaperKey, PersistentDataType.BYTE);
        return value != null && value == (byte) 1;
    }

    public boolean addExtraDailyQuest(Player player) {
        if (player == null || !player.isOnline())
            return false;

        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return false;

        resetIfNewDay(player, state, true);

        if (!hasCompletedBeginnerQuest(state)) {
            player.sendMessage("§7[§6모험가 길드§7] §f초보자 퀘스트를 완료하고 오세요.");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.7f, 0.8f);
            return false;
        }

        if (state.getDailyQuestAvailableCount() >= DAILY_LIMIT + 1) {
            player.sendMessage("§7[§6모험가 길드§7] §c누군가 잃어버린 의뢰서는 하루에 한 번만 사용할 수 있습니다.");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.7f, 0.8f);
            return false;
        }

        ensureOffers(player, state);
        PlayerState.DailyQuestOffer extraOffer = createOneOffer(player, state);
        if (extraOffer == null) {
            player.sendMessage("§7[§6모험가 길드§7] §c오늘 더 추가할 수 있는 보스 의뢰 목록이 없습니다.");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.7f, 0.8f);
            return false;
        }

        state.addDailyQuestAvailableCount(1);
        state.getDailyQuestOffers().add(extraOffer);
        state.getDailyQuestOffers().sort(Comparator.comparingInt(PlayerState.DailyQuestOffer::getLevel));
        saveAndUpdate(player, state);
        return true;
    }

    public List<String> getScoreboardLines(Player player, PlayerState state) {
        if (player == null || state == null)
            return List.of();
        resetIfNewDay(player, state, false);
        if (!hasActiveQuest(state))
            return List.of();

        BossRegionType type = bossType(state.getDailyQuestActiveBossKey());
        if (type == null)
            return List.of();

        int number = state.getDailyQuestCompletedCount() + 1;
        List<String> lines = new ArrayList<>();
        lines.add("§6§l오늘의 모험가 의뢰§6 #" + number);
        lines.add("§fLv." + state.getDailyQuestActiveLevel() + " §7이상의 §f§l" + type.getBossTitleKo() + " §f처치하기");
        lines.add("§7가능 횟수: §f" + remainingCount(state) + "§7/§f" + Math.max(0, state.getDailyQuestAvailableCount()));
        if (state.isDailyQuestReadyToClaim()) {
            lines.add("§a모험가 길드 직원을 찾아가 완료하세요");
        } else {
            lines.add("§7진행도: §f0/1");
        }
        return lines;
    }

    private Dialog createOfferDialog(Player player) {
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        Component body = offerHeader(player, state).append(Component.text("\n\n"));

        for (PlayerState.DailyQuestOffer offer : sortedOffers(state)) {
            BossRegionType type = bossType(offer.getBossKey());
            if (type == null)
                continue;

            body = body.append(questLine(offer, type, false))
                    .append(Component.text("  "))
                    .append(clickText("§7[§b의뢰 받기§7]", pl -> acceptQuest(pl, offer.getBossKey(), offer.getLevel())))
                    .append(Component.text("\n"));
        }

        return basicDialog("오늘의 의뢰", body, List.of(closeButton()), 1);
    }

    private Dialog createActiveDialog(Player player) {
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        BossRegionType activeType = bossType(state.getDailyQuestActiveBossKey());

        Component body = legacy("§f안녕하세요! " + nickname(player) + "§f님! 의뢰 수행은 잘 되시나요?\n\n"
                + "§e보스를 처치하고 영혼을 획득해야 완료로 인정됩니다!\n\n");

        if (activeType != null) {
            PlayerState.DailyQuestOffer active = new PlayerState.DailyQuestOffer(activeType.name(),
                    state.getDailyQuestActiveLevel());
            body = body.append(legacy("§7[§a수행 중§7]"))
                    .append(questLine(active, activeType, false))
                    .append(Component.text("  "))
                    .append(Component.text("  "))
                    .append(clickText("§7[§4§l포기하기§7]", this::openAbandonConfirm))
                    .append(Component.text("\n\n"));
        }

        for (PlayerState.DailyQuestOffer offer : sortedOffers(state)) {
            if (offer.getBossKey().equals(state.getDailyQuestActiveBossKey()))
                continue;
            BossRegionType type = bossType(offer.getBossKey());
            if (type == null)
                continue;
            body = body.append(questLine(offer, type, true)).append(Component.text("\n"));
        }
        body = body.append(Component.text("\n오늘의 남은 완료 가능 횟수: §a§l" + remainingCount(state)));
        return basicDialog("오늘의 의뢰 수행 중", body, List.of(closeButton()), 1);
    }

    private void openAbandonConfirm(Player player) {
        if (player == null || !player.isOnline())
            return;
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null || !hasActiveQuest(state)) {
            open(player);
            return;
        }

        BossRegionType activeType = bossType(state.getDailyQuestActiveBossKey());
        Component body = Component.empty();

        if (activeType != null) {
            PlayerState.DailyQuestOffer active = new PlayerState.DailyQuestOffer(activeType.name(),
                    state.getDailyQuestActiveLevel());
            body = body.append(questLine(active, activeType, false))
                    .append(legacy(" §f의뢰를\n"
                            + "§c포기하시면 이 의뢰가 제외된 아래의 리스트\n\n"));
        }

        for (PlayerState.DailyQuestOffer offer : sortedOffers(state)) {
            if (offer.getBossKey().equals(state.getDailyQuestActiveBossKey()))
                continue;
            BossRegionType type = bossType(offer.getBossKey());
            if (type == null)
                continue;
            body = body.append(questLine(offer, type, false)).append(Component.text("\n"));
        }

        body = body.append(legacy("\n§c이 중에서 다시 선택해야 합니다.\n\n §f§l의뢰 완료 횟수는 줄지 않습니다."));

        ActionButton abandon = ActionButton.builder(legacy("§4§l포기하기"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl)
                        abandonQuest(pl);
                })))
                .build();

        ActionButton cancel = ActionButton.builder(legacy("§7취소"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl)
                        pl.showDialog(createActiveDialog(pl));
                })))
                .build();

        Component confirmBody = body;
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("의뢰 포기", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(confirmBody, 560)))
                        .build())
                .type(DialogType.confirmation(abandon, cancel))));
    }

    private Dialog createClaimDialog(Player player) {
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        int rewardExp = state == null ? 0 : dailyQuestExpReward(state.getDailyQuestActiveLevel());
        Component body = legacy("§f안녕하세요! " + nickname(player) + "§f님! 의뢰를 완료했군요? 보상 받아가세요!\n\n"
                + rewardText(rewardExp) + "\n");

        ActionButton claim = ActionButton.builder(legacy("§a§l보상받기"))
                .width(120)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl)
                        claimReward(pl);
                })))
                .build();

        return basicDialog("의뢰 완료", body, List.of(claim), 1);
    }

    private Dialog createExhaustedDialog(Player player) {
        Component body = legacy("§f안녕하세요! " + nickname(player) + "§f님!\n 하루에 한명당 의뢰서를 2개만 발급받기에" +
                "\n오늘은 더이상 의뢰를 받을 수가 없어요. \n\n §7§o하지만 누군가 잃어버린 의뢰서를 얻는다면 가능하실지도..?");
        return basicDialog("오늘의 의뢰", body, List.of(closeButton()), 1);
    }

    private Dialog createNoOfferDialog(Player player) {
        Component body = legacy("§f안녕하세요! " + nickname(player) + "§f님! 오늘 선택 가능한 의뢰가 더이상 없어요.");
        return basicDialog("오늘의 의뢰", body, List.of(closeButton()), 1);
    }

    private void acceptQuest(Player player, String bossKey, int level) {
        if (player == null || !player.isOnline())
            return;
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;

        resetIfNewDay(player, state, true);
        if (hasActiveQuest(state) || remainingCount(state) <= 0) {
            open(player);
            return;
        }

        PlayerState.DailyQuestOffer selected = findOffer(state, bossKey, level);
        if (selected == null || state.getDailyQuestExcludedBossKeys().contains(bossKey)) {
            open(player);
            return;
        }

        state.setDailyQuestActiveBossKey(bossKey);
        state.setDailyQuestActiveLevel(level);
        state.setDailyQuestReadyToClaim(false);
        saveAndUpdate(player, state);

        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.8f, 1.3f);
        player.showDialog(createActiveDialog(player));
    }

    private void abandonQuest(Player player) {
        if (player == null || !player.isOnline())
            return;
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null || !hasActiveQuest(state)) {
            open(player);
            return;
        }

        String bossKey = state.getDailyQuestActiveBossKey();
        int level = state.getDailyQuestActiveLevel();

        state.getDailyQuestExcludedBossKeys().add(bossKey);
        removeOffer(state, bossKey, level);
        clearActive(state);
        saveAndUpdate(player, state);

        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.7f, 0.9f);
        open(player);
    }

    private void claimReward(Player player) {
        if (player == null || !player.isOnline())
            return;
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;

        resetIfNewDay(player, state, true);
        if (!hasActiveQuest(state) || !state.isDailyQuestReadyToClaim()) {
            open(player);
            return;
        }

        String bossKey = state.getDailyQuestActiveBossKey();
        int level = state.getDailyQuestActiveLevel();
        int rewardExp = dailyQuestExpReward(level);

        plugin.getPlayerInfoManager().addEnergyPoints(player, 2);
        plugin.getPlayerInfoManager().addSkillDrawTickets(player, 1);
        plugin.getPlayerInfoManager().addPetDrawTickets(player, 1);
        plugin.getPlayerStateManager().addExp(player, rewardExp);

        state.setDailyQuestCompletedCount(state.getDailyQuestCompletedCount() + 1);
        state.getDailyQuestExcludedBossKeys().add(bossKey);
        removeOffer(state, bossKey, level);
        clearActive(state);
        saveAndUpdate(player, state);

        player.sendMessage("§7[§6모험가 길드§7] §f오늘의 의뢰 보상 지급: " + rewardText(rewardExp));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.9f, 1.45f);

        if (remainingCount(state) <= 0) {
            player.showDialog(createExhaustedDialog(player));
        } else {
            open(player);
        }
    }

    private Component offerHeader(Player player, PlayerState state) {
        int remain = remainingCount(state);
        return legacy("§f안녕하세요! " + nickname(player) + "§f님! 오늘의 의뢰 목록입니다.\n\n"
                + "§f오늘 완료 가능한 횟수는 §a§l" + remain + "§f회 입니다. \n\n"
                + "§f보상은 완료할때마다 " + rewardText() + " §f입니다!\n\n"
                + "§c보스를 처치하고 영혼을 획득해야 완료로 인정됩니다!");
    }

    private Component questLine(PlayerState.DailyQuestOffer offer, BossRegionType type, boolean gray) {
        if (gray) {
            return legacy("§7Lv." + offer.getLevel() + " 이상의 " + type.getBossTitleKo() + " 처치");
        }
        return legacy("§eLv.§6" + offer.getLevel() + " §7이상의 §f§l" + type.getBossTitleKo() + " §f처치");
    }

    private Component clickText(String text, java.util.function.Consumer<Player> action) {
        return legacy(text).clickEvent(ClickEvent.callback(aud -> {
            if (!(aud instanceof Player player))
                return;
            Bukkit.getScheduler().runTask(plugin, () -> action.accept(player));
        }));
    }

    private Dialog basicDialog(String title, Component body, List<ActionButton> buttons, int columns) {
        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(title, NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(body, 580)))
                        .build())
                .type(DialogType.multiAction(buttons, null, Math.max(1, columns))));
    }

    private ActionButton closeButton() {
        return ActionButton.builder(legacy("§7닫기"))
                .width(80)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();
    }

    private void ensureOffers(Player player, PlayerState state) {
        if (!state.getDailyQuestOffers().isEmpty())
            return;

        List<BossRegionType> bosses = availableBosses(state);
        int count = Math.min(OFFER_COUNT, bosses.size());
        if (count <= 0) {
            saveAndUpdate(player, state);
            return;
        }

        List<Integer> levels = randomUnusedLevels(player, state, count);

        state.getDailyQuestOffers().clear();
        for (int i = 0; i < count; i++) {
            state.getDailyQuestOffers().add(new PlayerState.DailyQuestOffer(bosses.get(i).name(), levels.get(i)));
        }
        state.getDailyQuestOffers().sort(Comparator.comparingInt(PlayerState.DailyQuestOffer::getLevel));
        saveAndUpdate(player, state);
    }

    private void resetIfNewDay(Player player, PlayerState state, boolean updateScoreboard) {
        String today = LocalDate.now(KST).toString();
        if (today.equals(state.getDailyQuestDate()))
            return;

        state.setDailyQuestDate(today);
        state.clearDailyQuestProgress();
        plugin.getPlayerStateManager().getYmlManager().save(player, state);
        if (updateScoreboard) {
            plugin.getPlayerStateManager().getScoreboardManager().updateQuestLines(player, state);
        }
    }

    private boolean hasCompletedBeginnerQuest(PlayerState state) {
        return state != null && state.getQuestNumber() >= 100;
    }

    private boolean hasActiveQuest(PlayerState state) {
        return state != null
                && !state.getDailyQuestActiveBossKey().isBlank()
                && state.getDailyQuestActiveLevel() > 0;
    }

    private int remainingCount(PlayerState state) {
        if (state == null)
            return 0;
        int available = state.getDailyQuestAvailableCount();
        if (available <= 0)
            available = DAILY_LIMIT;
        return Math.max(0, available - state.getDailyQuestCompletedCount());
    }

    private PlayerState.DailyQuestOffer createOneOffer(Player player, PlayerState state) {
        List<BossRegionType> bosses = availableBosses(state);
        if (bosses.isEmpty())
            return null;

        List<Integer> levels = randomUnusedLevels(player, state, 1);
        if (levels.isEmpty())
            return null;

        return new PlayerState.DailyQuestOffer(bosses.get(0).name(), levels.get(0));
    }

    private List<BossRegionType> availableBosses(PlayerState state) {
        Set<String> excluded = new HashSet<>(state.getDailyQuestExcludedBossKeys());
        if (hasActiveQuest(state)) {
            excluded.add(state.getDailyQuestActiveBossKey());
        }
        for (PlayerState.DailyQuestOffer offer : state.getDailyQuestOffers()) {
            excluded.add(offer.getBossKey());
        }

        List<BossRegionType> bosses = new ArrayList<>();
        for (BossRegionType type : BossRegionType.values()) {
            if (!excluded.contains(type.name())) {
                bosses.add(type);
            }
        }
        Collections.shuffle(bosses);
        return bosses;
    }

    private List<Integer> randomUnusedLevels(Player player, PlayerState state, int count) {
        int playerLevel = 1;
        PlayerState current = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (current != null)
            playerLevel = current.getLevel();

        Set<Integer> used = new HashSet<>();
        for (PlayerState.DailyQuestOffer offer : state.getDailyQuestOffers()) {
            used.add(offer.getLevel());
        }
        if (hasActiveQuest(state)) {
            used.add(state.getDailyQuestActiveLevel());
        }

        int min = Math.max(1, playerLevel - 10);
        int max = Math.max(min, playerLevel + 3);

        List<Integer> levels;
        do {
            levels = new ArrayList<>();
            for (int lv = min; lv <= max; lv++) {
                if (!used.contains(lv)) {
                    levels.add(lv);
                }
            }
            if (levels.size() >= count)
                break;
            max++;
        } while (max < playerLevel + 30 + count);

        Collections.shuffle(levels);
        levels = new ArrayList<>(levels.subList(0, Math.min(count, levels.size())));
        Collections.sort(levels);
        return levels;
    }

    private PlayerState.DailyQuestOffer findOffer(PlayerState state, String bossKey, int level) {
        if (state == null || bossKey == null)
            return null;
        for (PlayerState.DailyQuestOffer offer : state.getDailyQuestOffers()) {
            if (bossKey.equals(offer.getBossKey()) && level == offer.getLevel()) {
                return offer;
            }
        }
        return null;
    }

    private void removeOffer(PlayerState state, String bossKey, int level) {
        if (state == null || bossKey == null)
            return;
        state.getDailyQuestOffers()
                .removeIf(offer -> bossKey.equals(offer.getBossKey()) && (level <= 0 || level == offer.getLevel()));
    }

    private List<PlayerState.DailyQuestOffer> sortedOffers(PlayerState state) {
        if (state == null)
            return List.of();
        List<PlayerState.DailyQuestOffer> copy = new ArrayList<>(state.getDailyQuestOffers());
        copy.sort(Comparator.comparingInt(PlayerState.DailyQuestOffer::getLevel));
        return copy;
    }

    private void clearActive(PlayerState state) {
        state.setDailyQuestActiveBossKey("");
        state.setDailyQuestActiveLevel(0);
        state.setDailyQuestReadyToClaim(false);
    }

    private ItemStack findQuestPaperItem(Player player) {
        if (player == null)
            return null;

        ItemStack mainHand = player.getInventory().getItemInMainHand();
        if (isQuestPaperItem(mainHand))
            return mainHand;

        ItemStack offHand = player.getInventory().getItemInOffHand();
        if (isQuestPaperItem(offHand))
            return offHand;

        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (isQuestPaperItem(item))
                return item;
        }
        return null;
    }

    private void consumeOne(ItemStack item) {
        if (item == null)
            return;
        int amount = item.getAmount();
        if (amount <= 1) {
            item.setAmount(0);
        } else {
            item.setAmount(amount - 1);
        }
    }

    private BossRegionType bossType(String bossKey) {
        if (bossKey == null || bossKey.isBlank())
            return null;
        try {
            return BossRegionType.valueOf(bossKey);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private String nickname(Player player) {
        String nickname = plugin.getPlayerInfoManager().getCustomNickname(player);
        if (nickname == null || nickname.isBlank()) {
            nickname = player.getName();
        }
        return "§f§l" + nickname.trim();
    }

    private String rewardText() {
        return "§e에너지 §f§l2§e⚡§f, §d스킬 뽑기권 §f§l1§d📖§f, §b펫 뽑기권 §f§l1§b🐤§f, §a경험치 §f§l보스 레벨 x50";
    }

    private String rewardText(int exp) {
        return "§e에너지 §f§l2§e⚡§f, §d스킬 뽑기권 §f§l1§d📖§f, §b펫 뽑기권 §f§l1§b🐤§f, §a경험치 §f§l" + exp;
    }

    private int dailyQuestExpReward(int bossLevel) {
        return Math.max(0, bossLevel) * 50;
    }

    private void saveAndUpdate(Player player, PlayerState state) {
        if (player == null || state == null)
            return;
        plugin.getPlayerStateManager().getYmlManager().save(player, state);
        plugin.getPlayerStateManager().getScoreboardManager().updateQuestLines(player, state);
    }

    private Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }
}
