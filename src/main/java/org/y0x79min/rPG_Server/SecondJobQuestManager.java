package org.y0x79min.rPG_Server;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.boss.BossRegionType;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class SecondJobQuestManager implements Listener {

    private static final UUID SECOND_JOB_NPC_UUID = UUID.fromString("4035efeb-21d7-29ca-8730-c067ffeb50f6");
    private static final String NPC_PREFIX = "§l§7[§eNPC§7]§f§l2차 전직관: §r\n";
    private static final int FINAL_REQUIRED_LEVEL = 30;
    private static final Set<BossRegionType> RETIRED_FOR_NEW_PLAYERS = EnumSet.of(
            BossRegionType.MINESHAFT_MESA,
            BossRegionType.OCEAN_RUIN);

    private final RPG_Server plugin;
    private final NamespacedKey questItemKey;
    private final NamespacedKey bottleStateKey;
    private final NamespacedKey bottleBossKey;
    private final NamespacedKey bottleSoulLevelKey;
    private final Map<UUID, TrackedSoul> trackedSouls = new ConcurrentHashMap<>();

    private final List<QuestDef> quests = List.of(
            new QuestDef(BossRegionType.MINESHAFT, 25, 50, 3000,
                    "가장 먼저 필요한 것은 메마른 광맥 아래에 고인 완고한 생명력이라네.",
                    "폐광의 매몰자 좀비의 영혼으로 이 실험의 첫 심지를 당겨 보세."),
            new QuestDef(BossRegionType.VILLAGE, 25, 50, 3000,
                    "정제된 좀비 영혼을 붙잡아 둘 단단한 그릇이 필요하네.",
                    "마을을 지키는 철골렘의 묵직한 수호 에너지를 모아 오게."),
            new QuestDef(BossRegionType.TRIAL_CHAMBERS, 26, 50, 3500,
                    "이번에는 공간 이동의 힘이 필요하다네. 공간 이동에 능한",
                    "시련의 전당에 깃든 크리킹의 집요한 추적성을 병에 담아 오게."),
            new QuestDef(BossRegionType.RUINED_PORTAL, 26, 40, 3500,
                    "공간을 접는 힘을 말하자면, 엔더맨을 빼놓을 수 없지.",
                    "황폐해진 포탈에서 공허의 엔더맨 영혼을 가져오게."),
            new QuestDef(BossRegionType.JUNGLE_PYRAMID, 27, 40, 4000,
                    "이제 영혼의 껍질을 깨울 폭발성이 필요하다네.",
                    "정글 사원의 수호자 크리퍼라면 충분히 거친 폭발력을 품고 있을 게야."),
            new QuestDef(BossRegionType.MINESHAFT_MESA, 27, 40, 4000,
                    "폭발을 직접적으로 스킬을 쓰는 좋은 영혼이 있구나.",
                    "붉은 협곡의 궁수 스켈레톤의 영혼으로 새 스킬에 폭발을 추가해 보세."),
            new QuestDef(BossRegionType.OCEAN_RUIN, 28, 30, 4500,
                    "마나는 흐르는 물과 닮았다네. 마나의 기원이 바다라는 말이 있을 정도일세.",
                    "해양 폐허 속 침수자의 물빛 영혼을 모아 오게."),
            new QuestDef(BossRegionType.MONUMENT, 28, 30, 4500,
                    "거의 끝이 보이는군. 심해의 감시자가 품은 물의 마나가 필요하네.",
                    "심해의 감시자 가디언의 영혼을 가져오게. 조금만 더 버티게나."),
            new QuestDef(BossRegionType.ANCIENT_CITY, 29, 20, 5500,
                    "마지막은 고대 도시의 주인, 워든이라네. 오버월드의 어둠이 빚은 가장 무거운 영혼이지.",
                    "그 힘은 낮은 격으로는 합쳐지지 않는다네. 반드시 §e§lLv.20§f 이상의 영혼을 병에 담아 오게."));

    public SecondJobQuestManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.questItemKey = new NamespacedKey(plugin, "QuestItem");
        this.bottleStateKey = new NamespacedKey(plugin, "second_job_bottle_state");
        this.bottleBossKey = new NamespacedKey(plugin, "second_job_bottle_boss");
        this.bottleSoulLevelKey = new NamespacedKey(plugin, "second_job_soul_level");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onNpcRightClick(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND)
            return;
        if (!SECOND_JOB_NPC_UUID.equals(event.getRightClicked().getUniqueId()))
            return;

        event.setCancelled(true);
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> openNpcDialog(player));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBottleUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND)
            return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK)
            return;

        ItemStack item = event.getItem();
        Player player = event.getPlayer();
        if (isFilledBottle(item)) {
            event.setCancelled(true);
            event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            return;
        }
        if (!isEmptyBottle(item))
            return;

        event.setCancelled(true);
        event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        BossRegionType type = bottleType(item);
        if (type == null)
            return;

        TrackedSoul soul = findCapturableSoul(player, type);
        if (soul == null) {
            player.sendMessage(captureFailMessage(player, type));
            player.playSound(player.getLocation(), Sound.BLOCK_GLASS_HIT, SoundCategory.PLAYERS, 0.8f, 0.8f);
            return;
        }
        if (type == BossRegionType.ANCIENT_CITY && soul.soulLevel() < 20) {
            player.sendMessage("§7[§d2차 전직§7] §c워든의 영혼이 §eLv.20 §c이상이 아니라 담을 수 없습니다.");
            return;
        }

        if (!trackedSouls.remove(soul.id(), soul))
            return;

        ItemStack filled = createFilledBottle(type, soul.soulLevel());
        replaceMainHand(player, filled);
        showTotemLikeEffect(player, filled);
        player.sendMessage("§7[§d2차 전직§7] §f" + bossText(type) + " §f영혼을 병에 담았습니다.");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onFilledBottleConsume(PlayerItemConsumeEvent event) {
        if (!isFilledBottle(event.getItem()))
            return;
        event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryUseFilledBottle(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player))
            return;
        if (event.getClick() != ClickType.RIGHT)
            return;
        if (!(event.getClickedInventory() instanceof PlayerInventory))
            return;
        ItemStack item = event.getCurrentItem();
        if (!isFilledBottle(item))
            return;

        event.setCancelled(true);
        openApplyFilledBottleDialog(player, item, event.getSlot());
    }

    public UUID trackSoul(Player owner, BossRegionType type, int soulLevel, String statType, String tierKo) {
        if (owner == null || type == null)
            return null;
        UUID id = UUID.randomUUID();
        trackedSouls.put(id, new TrackedSoul(id, owner.getUniqueId(), type, Math.max(0, soulLevel), statType, tierKo,
                owner.getLocation()));
        return id;
    }

    public void updateSoulLocation(UUID id, Location location) {
        if (id == null || location == null)
            return;
        TrackedSoul soul = trackedSouls.get(id);
        if (soul == null)
            return;
        soul.setLocation(location);
    }

    public boolean isSoulCaptured(UUID id) {
        return id != null && !trackedSouls.containsKey(id);
    }

    public void finishSoulTracking(UUID id) {
        if (id != null)
            trackedSouls.remove(id);
    }

    public static boolean isQuestItem(RPG_Server plugin, ItemStack item) {
        if (plugin == null || item == null || item.getType().isAir() || !item.hasItemMeta())
            return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return false;
        Byte value = meta.getPersistentDataContainer().get(new NamespacedKey(plugin, "QuestItem"),
                PersistentDataType.BYTE);
        return value != null && value == (byte) 1;
    }

    public void openQuestItemDiscardDialog(Player player, ItemStack item) {
        if (player == null || item == null)
            return;
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.item(
                item.clone(),
                DialogBody.plainMessage(legacy("§7버릴 퀘스트 아이템입니다.")),
                true,
                true,
                64,
                64));
        body.add(DialogBody.plainMessage(legacy(
                "§c§l퀘스트 아이템을 버리면 영구적으로 소멸됩니다.\n"
                        + "§f퀘스트를 받은 NPC에게 가면 아이템을 다시 수령할 수 있습니다."),
                520));

        ItemStack snapshot = item.clone();
        ActionButton delete = ActionButton.builder(legacy("§c§l버리기"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    removeOneMatchingQuestItem(p, snapshot);
                    aud.closeDialog();
                    p.sendMessage("§c퀘스트 아이템을 버렸습니다.");
                })))
                .build();
        ActionButton cancel = ActionButton.builder(legacy("§f취소"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        player.showDialog(basicDialog("퀘스트 아이템", body, List.of(delete, cancel), 2));
    }

    private void openNpcDialog(Player player) {
        if (player == null || !player.isOnline())
            return;
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;

        if (state.getLevel() < 25) {
            showMessage(player, "2차 전직", npc(
                    "나는 오랫동안 보스 영혼을 연구해 왔다네.\n"
                            + "스탯이 아닌, §d§l스킬 그 자체§f를 강하게 만드는 길 말일세.\n\n"
                            + "허나 자네의 그릇은 아직 조금 이르구나.\n"
                            + "§e§l25레벨§f을 달성하면 다시 찾아오게."));
            return;
        }

        if (state.isSecondJobCompleted()) {
            showMessage(player, "2차 전직관", npc("연구는 끝나지 않는다네. 힘을 얻은 뒤가 진짜 시작이지."));
            return;
        }

        int step = state.getSecondJobQuestStep();
        if (step <= 0) {
            openStartDialog(player, state);
            return;
        }
        if (step == 1) {
            state.setSecondJobQuestStep(2);
            save(player, state);
            showIntroGuide(player);
            return;
        }
        if (step >= finalStep()) {
            openFinalDialog(player, state);
            return;
        }

        int index = questIndexByStep(step);
        if (index < 0 || index >= quests.size()) {
            state.setSecondJobQuestStep(0);
            state.setSecondJobQuestProgress(0);
            save(player, state);
            openStartDialog(player, state);
            return;
        }

        QuestDef def = quests.get(index);
        if (isGateStep(step)) {
            openGateStep(player, state, index);
            return;
        }

        openCollectStep(player, state, def);
    }

    private void openStartDialog(Player player, PlayerState state) {
        List<DialogBody> body = List.of(DialogBody.plainMessage(legacy(npc(
                "나는 오랫동안 보스 영혼을 연구해 왔다네.\n"
                        + "스탯이 아닌, §d§l스킬 그 자체§f를 강하게 만드는 길 말일세.\n\n"
                        + "§a§l마침내 연구의 문턱을 넘었다네.\n"
                        + "자네가 그 첫 실험 대상이 되어 주겠나?")),
                560));

        ActionButton accept = ActionButton.builder(legacy("§a§l수락"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    if (!hasEmptySlot(p)) {
                        p.showDialog(messageDialog("2차 전직", npc("줄 것이 있으니 먼저 인벤토리 공간을 §e§l1칸§f 이상 비우고 와주게나.")));
                        return;
                    }
                    PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
                    if (st == null)
                        return;
                    st.setSecondJobQuestStep(1);
                    st.setSecondJobQuestProgress(0);
                    giveBottle(p, quests.get(0).type());
                    save(p, st);
                    openNpcDialog(p);
                })))
                .build();

        ActionButton decline = ActionButton.builder(legacy("§6거절"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player p) {
                        p.showDialog(messageDialog("2차 전직", npc("아쉽군. 자네가 강해질 수 있는 기회인데...\n마음이 바뀌면 다시 찾아오게나.")));
                    }
                })))
                .build();

        player.showDialog(basicDialog("2차 전직", body, List.of(accept, decline), 2));
    }

    private void showIntroGuide(Player player) {
        showMessage(player, "영혼을 담는 병", npc(
                "보스 영혼으로 스킬을 강화하려면 여러 영혼을 정제해야 한다네.\n"
                        + "레벨 높은 영혼일수록 병에 차오르는 양도 크지.\n\n"
                        + "내가 준 병을 손에 들고, 보스 영혼이 자네에게 흡수되기 전에 우클릭하게.\n"
                        + "그러면 영혼이 병에 담길 걸세.\n\n"
                        + "처음은 " + regionText(BossRegionType.MINESHAFT) + "의 "
                        + bossText(BossRegionType.MINESHAFT) + " 영혼이라네.\n"
                        + "총합 §e§l50레벨§f만큼 모아 오게.\n\n"
                        + "§l병은 하나뿐이니, 채웠다면 내게 가져오고 다시 받아 가게나.\n\n"
                        + "기다리고 있겠네."));
    }

    private void openCollectStep(Player player, PlayerState state, QuestDef def) {
        ItemStack filled = findBottle(player, def.type(), true);
        if (filled != null) {
            openGiveFilledBottleConfirm(player, def, soulLevel(filled));
            return;
        }

        if (findBottle(player, def.type(), false) == null) {
            openLostBottleDialog(player, def);
            return;
        }

        showMessage(player, "영혼 정제", npc(
                "지금은 " + regionText(def.type()) + "§7에 나오는 "
                        + bossText(def.type()) + "§7의 영혼이 필요하다네.\n\n"
                        + "현재 §e§l" + state.getSecondJobQuestProgress() + "§7/§e"
                        + def.requiredSoulLevel() + "§f 만큼 모였네.\n"
                        + "천천히 가져오게나.\n\n"
                        + collectHint(def)));
    }

    private void openGateStep(Player player, PlayerState state, int completedIndex) {
        int nextIndex = nextAvailableQuestIndex(completedIndex + 1);
        if (nextIndex >= quests.size()) {
            state.setSecondJobQuestStep(finalStep());
            state.setSecondJobQuestProgress(0);
            save(player, state);
            openFinalDialog(player, state);
            return;
        }

        QuestDef next = quests.get(nextIndex);
        if (state.getLevel() < next.requiredPlayerLevel()) {
            showMessage(player, "2차 전직", npc(
                    "아직 이전 영혼이 완전히 가라앉지 않았네.\n"
                            + "§e§l" + next.requiredPlayerLevel() + "레벨§f을 달성하고 다시 오게나."));
            return;
        }
        if (!hasEmptySlot(player)) {
            showMessage(player, "2차 전직", npc("줄 것이 있으니 먼저 인벤토리 공간을 §e§l1칸§f 이상 비우고 와주게나."));
            return;
        }

        state.setSecondJobQuestStep(collectStep(nextIndex));
        state.setSecondJobQuestProgress(0);
        giveBottle(player, next.type());
        save(player, state);

        showMessage(player, "다음 영혼", npc(
                next.intro() + "\n\n"
                        + next.detail() + "\n\n"
                        + "이번 목표는 " + regionText(next.type()) + "의 "
                        + bossText(next.type()) + " 영혼, 총합 §e§l"
                        + next.requiredSoulLevel() + "레벨§f이라네."));
    }

    private void openLostBottleDialog(Player player, QuestDef def) {
        List<DialogBody> body = List.of(DialogBody.plainMessage(legacy(npc(
                "자네, " + bossText(def.type()) + "§f의 영혼을 담는 병을 잃어버렸군.\n"
                        + "다시 주겠네. 이번에는 잃어버리지 말아 주게나.")),
                520));

        ActionButton yes = ActionButton.builder(legacy("§a§l예"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    if (!hasEmptySlot(p)) {
                        p.sendMessage("§c인벤토리 공간이 부족합니다.");
                        return;
                    }
                    giveBottle(p, def.type());
                    aud.closeDialog();
                    p.sendMessage("§7[§d2차 전직§7] §f영혼을 담는 병을 다시 받았습니다.");
                })))
                .build();
        ActionButton no = ActionButton.builder(legacy("§7아니요"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        player.showDialog(basicDialog("잃어버린 병", body, List.of(yes, no), 2));
    }

    private void openGiveFilledBottleConfirm(Player player, QuestDef def, int soulLevel) {
        String itemName = "§7[§fLv.§e" + soulLevel + "§7] " + bossText(def.type()) + "§f의 영혼이 담긴 병";
        List<DialogBody> body = List.of(DialogBody.plainMessage(legacy(npc(
                "흠, " + itemName + "§f을 가져왔구나.\n\n"
                        + "허나 이 병은 자네가 직접 마셔 힘으로 삼을 수도 있다네.\n"
                        + "정말 " + itemName + "§f을 나에게 주겠나?")),
                560));

        ActionButton give = ActionButton.builder(legacy("§a§l준다"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    aud.closeDialog();
                    PlayerState live = plugin.getPlayerStateManager().getState(p.getUniqueId());
                    if (live == null)
                        return;
                    int index = questIndexByStep(live.getSecondJobQuestStep());
                    if (index < 0 || index >= quests.size())
                        return;
                    QuestDef liveDef = quests.get(index);
                    if (liveDef.type() != def.type() || isGateStep(live.getSecondJobQuestStep()))
                        return;
                    deliverFilledBottle(p, live, liveDef);
                })))
                .build();
        ActionButton no = ActionButton.builder(legacy("§7안준다"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        player.showDialog(basicDialog("영혼이 담긴 병", body, List.of(give, no), 2));
    }

    private void deliverFilledBottle(Player player, PlayerState state, QuestDef def) {
        ItemStack filled = findBottle(player, def.type(), true);
        if (filled == null) {
            openNpcDialog(player);
            return;
        }

        int soulLevel = soulLevel(filled);
        int now = state.getSecondJobQuestProgress();
        int next = now + soulLevel;
        removeOneBottle(player, def.type(), true);

        if (next >= def.requiredSoulLevel()) {
            state.setSecondJobQuestProgress(0);
            state.setSecondJobQuestStep(nextGateStep(state.getSecondJobQuestStep()));
            giveQuestExpReward(player, state, def.expReward());
            save(player, state);
            showNextButton(player, npc(
                    "좋아. " + bossText(def.type()) + "의 영혼 정제가 끝났네.\n"
                            + "추출하고 남은 §e§l경험치 " + def.expReward() + "§f은 내게 필요 없으니 자네가 받게.\n\n"
                            + "다음 재료를 살펴보도록 하지."));
            return;
        }

        state.setSecondJobQuestProgress(next);
        giveBottle(player, def.type());
        save(player, state);
        showMessage(player, "영혼 정제", npc(
                "좋아. " + bossText(def.type()) + "의 영혼 §e§lLv." + soulLevel + "§f을 더했네.\n\n"
                        + "현재 §e§l" + next + "§7/§e" + def.requiredSoulLevel() + "§f 만큼 모였네.\n"
                        + "서두를 것 없다네, 천천히 다녀오시게.\n\n"
                        + collectHint(def)));
    }

    private void giveQuestExpReward(Player player, PlayerState state, int amount) {
        double beforePercent = plugin.getPlayerStateManager().getCurrentExpPercent(state);
        plugin.getPlayerStateManager().addExp(player, amount);

        PlayerState afterState = plugin.getPlayerStateManager().getState(player.getUniqueId());
        double afterPercent = afterState == null
                ? beforePercent
                : plugin.getPlayerStateManager().getCurrentExpPercent(afterState);

        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 1.0f, 1.3f);
        player.sendMessage("§7[§d2차 전직§7] §a경험치 " + amount + "§f을 획득했습니다."
                + "§7(" + formatPercent(beforePercent) + "% → " + formatPercent(afterPercent) + "%)");
    }

    private String formatPercent(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001)
            return String.valueOf((long) Math.rint(value));
        return String.format(java.util.Locale.US, "%.2f", value);
    }

    private void openFinalDialog(Player player, PlayerState state) {
        if (state.getLevel() < FINAL_REQUIRED_LEVEL) {
            showMessage(player, "2차 전직", npc(
                    "모든 준비가 끝났다네.\n"
                            + "허나 이런... 자네가 아직 이 힘을 받아들일 그릇은 아니군.\n"
                            + "§e§l30레벨§f을 달성하고 다시 오시게나."));
            return;
        }

        List<DialogBody> body = List.of(DialogBody.plainMessage(legacy(npc(
                "모든 영혼이 한 줄기로 엮였네.\n"
                        + "자, 이 힘을 받아들이게. 자네의 스킬은 이제 다음 문을 열 준비가 되었네.")),
                520));
        ActionButton yes = ActionButton.builder(legacy("§a§l네"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    aud.closeDialog();
                    completeSecondJob(p);
                })))
                .build();
        ActionButton no = ActionButton.builder(legacy("§7아니요"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();
        player.showDialog(basicDialog("2차 전직", body, List.of(yes, no), 2));
    }

    private void completeSecondJob(Player player) {
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null || state.isSecondJobCompleted())
            return;

        World world = player.getWorld();
        UUID id = player.getUniqueId();
        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                Player p = Bukkit.getPlayer(id);
                if (p == null || !p.isOnline()) {
                    cancel();
                    return;
                }
                Location base = p.getLocation().add(0, 1.0, 0);
                double radius = 1.2;
                for (int i = 0; i < 8; i++) {
                    double angle = (tick * 0.22) + (Math.PI * 2.0 * i / 8.0);
                    Location loc = base.clone().add(Math.cos(angle) * radius, Math.sin(tick * 0.12 + i) * 0.7,
                            Math.sin(angle) * radius);
                    world.spawnParticle(Particle.END_ROD, loc, 2, 0.02, 0.02, 0.02, 0.01);
                    world.spawnParticle(Particle.DUST, loc, 3, 0.04, 0.04, 0.04, 0.0,
                            new Particle.DustOptions(Color.fromRGB(170, 90, 255), 1.3f));
                }
                if (tick % 10 == 0) {
                    world.playSound(base, Sound.BLOCK_BEACON_AMBIENT, SoundCategory.PLAYERS, 0.7f, 1.2f);
                }
                tick++;
                if (tick >= 70) {
                    Location strike = p.getLocation();
                    world.strikeLightningEffect(strike);
                    world.spawnParticle(Particle.FIREWORK, strike.add(0, 1.2, 0), 120, 0.8, 1.0, 0.8, 0.08);
                    world.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 1.2f,
                            0.9f);

                    PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
                    if (st != null) {
                        st.setSecondJobCompleted(true);
                        st.setSecondJobQuestStep(finalStep());
                        st.setSecondJobQuestProgress(0);
                        save(p, st);
                    }
                    p.sendMessage("§d§l축하합니다! §f2차 전직을 완료했습니다.");
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void openApplyFilledBottleDialog(Player player, ItemStack item, int slot) {
        BossRegionType type = bottleType(item);
        if (type == null)
            return;
        int soulLevel = soulLevel(item);
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;

        int oldLevel = state.getBossSoulExtraAttack().getOrDefault(type.name(), 0);
        if (oldLevel >= soulLevel) {
            openNoUpgradeFilledBottleDialog(player, type, soulLevel, slot);
            return;
        }

        double oldValue = plugin.getBossRegionManager().applySoulFormula(type.getSoulStat().name(), oldLevel);
        double newValue = plugin.getBossRegionManager().applySoulFormula(type.getSoulStat().name(), soulLevel);
        String bodyText = "§7[§fLv.§e" + soulLevel + "§7] " + bossText(type) + "§f의 영혼을 스탯에 적용하겠습니까?\n\n"
                + "§f" + type.getSoulStatKo() + " 값이 §7" + formatValue(oldValue)
                + " §f에서 §a§l" + formatValue(newValue) + "§f로 높아집니다.\n\n"
                + "§c§l이 병을 사용하면 다시 빈 병으로 돌아가며,\n"
                + "§c§l전직관에게 전달할 영혼은 다시 채워야 합니다.";

        ActionButton apply = ActionButton.builder(legacy("§c§l적용하기"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    ItemStack current = p.getInventory().getItem(slot);
                    if (!isFilledBottle(current) || bottleType(current) != type || soulLevel(current) != soulLevel)
                        return;
                    applySoulDirectly(p, type, soulLevel);
                    p.getInventory().setItem(slot, createEmptyBottle(type));
                    aud.closeDialog();
                })))
                .build();
        ActionButton cancel = ActionButton.builder(legacy("§f취소"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        player.showDialog(basicDialog("영혼 적용", List.of(DialogBody.plainMessage(legacy(bodyText), 560)),
                List.of(apply, cancel), 2));
    }

    private void openNoUpgradeFilledBottleDialog(Player player, BossRegionType type, int soulLevel, int slot) {
        String bodyText = "§7[§fLv.§e" + soulLevel + "§7] " + bossText(type) + "§f의 영혼을 스탯에 적용해도\n"
                + "§f지금 가진 영혼보다 낮아 적용해도 효과가 없어.\n\n"
                + "§f그냥 2차 전직관에게 가져다 주는 편이 낫겠는데.\n"
                + "§7아니면 그냥 버릴까?";

        ActionButton abandon = ActionButton.builder(legacy("§c§l버리기"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    ItemStack current = p.getInventory().getItem(slot);
                    if (!isFilledBottle(current) || bottleType(current) != type || soulLevel(current) != soulLevel)
                        return;
                    p.getInventory().setItem(slot, createEmptyBottle(type));
                    aud.closeDialog();
                    p.sendMessage("§7[§d2차 전직§7] §f영혼을 비우고 빈 병으로 되돌렸습니다.");
                })))
                .build();
        ActionButton keep = ActionButton.builder(legacy("§f유지"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        player.showDialog(basicDialog("영혼 적용", List.of(DialogBody.plainMessage(legacy(bodyText), 560)),
                List.of(abandon, keep), 2));
    }

    private void applySoulDirectly(Player player, BossRegionType type, int soulLevel) {
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null || type == null)
            return;
        state.getBossSoulStatTypeByRegion().put(type.name(), type.getSoulStat().name());
        state.getBossSoulExtraAttack().put(type.name(),
                Math.max(state.getBossSoulExtraAttack().getOrDefault(type.name(), 0), soulLevel));
        plugin.getPlayerStateManager().recalcAll(player);
        save(player, state);
        player.sendMessage("§7[§d2차 전직§7] " + bossText(type) + " §f영혼을 스탯에 적용했습니다.");
    }

    private TrackedSoul findCapturableSoul(Player player, BossRegionType type) {
        Location playerLoc = player.getLocation();
        double maxSq = 25.0 * 25.0;
        TrackedSoul best = null;
        double bestSq = Double.MAX_VALUE;

        for (TrackedSoul soul : trackedSouls.values()) {
            if (!soul.ownerUuid().equals(player.getUniqueId()))
                continue;
            if (soul.type() != type)
                continue;
            Location loc = soul.location();
            if (loc == null || loc.getWorld() == null || !loc.getWorld().equals(playerLoc.getWorld()))
                continue;
            double distSq = loc.distanceSquared(playerLoc);
            if (distSq > maxSq || distSq >= bestSq)
                continue;
            best = soul;
            bestSq = distSq;
        }
        return best;
    }

    private String captureFailMessage(Player player, BossRegionType bottleType) {
        Location playerLoc = player.getLocation();
        double maxSq = 25.0 * 25.0;
        TrackedSoul nearest = null;
        double bestSq = Double.MAX_VALUE;

        for (TrackedSoul soul : trackedSouls.values()) {
            Location loc = soul.location();
            if (loc == null || loc.getWorld() == null || !loc.getWorld().equals(playerLoc.getWorld()))
                continue;
            double distSq = loc.distanceSquared(playerLoc);
            if (distSq > maxSq || distSq >= bestSq)
                continue;
            nearest = soul;
            bestSq = distSq;
        }

        if (nearest == null) {
            return "§7[§d2차전직§7] §f담을 영혼이 주위에 없습니다.";
        }
        if (!nearest.ownerUuid().equals(player.getUniqueId())) {
            return "§7[§d2차전직§7] §c자신에게 오는 영혼이 아니라 담을수없습니다.";
        }
        if (nearest.type() != bottleType) {
            return "§7[§d2차전직§7] §f" + bossText(bottleType) + "§f의 영혼을 담아야합니다.";
        }
        return "§7[§d2차전직§7] §f담을 영혼이 주위에 없습니다.";
    }

    private ItemStack createEmptyBottle(BossRegionType type) {
        ItemStack stack = new ItemStack(Material.GLASS_BOTTLE);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(legacy(bossText(type) + "§f의 영혼을 담는 병"));
        meta.lore(legacyLore(List.of(
                "§c퀘스트 아이템",
                "",
                regionText(type) + "§f에 나오는 " + bossText(type) + "§f 처치 후 나오는 보스 영혼에",
                "",
                "§7이 아이템을 들고 영혼에 우클릭하면 해당 보스의 영혼을 보관할 수 있습니다.",
                "§7보스 영혼이 흡수되지 않게 멀리서 사용해주세요.",
                "",
                "§c퀘스트 아이템은 남에게 주거나 보관 할 수 없습니다.")));
        meta.setEnchantmentGlintOverride(true);
        meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(questItemKey, PersistentDataType.BYTE, (byte) 1);
        pdc.set(bottleStateKey, PersistentDataType.STRING, "empty");
        pdc.set(bottleBossKey, PersistentDataType.STRING, type.name());
        stack.setItemMeta(meta);
        return stack;
    }

    private ItemStack createFilledBottle(BossRegionType type, int soulLevel) {
        ItemStack stack = new ItemStack(Material.OMINOUS_BOTTLE);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(legacy(bossText(type) + "§f의 영혼이 담긴 병"));
        meta.lore(legacyLore(List.of(
                "§c퀘스트 아이템",
                "",
                "§7[§fLv.§e" + soulLevel + "§7] " + bossText(type) + "§f의 영혼이 담긴 병입니다.",
                "§7[§eNPC§7]§f 2차 전직관에게 전달합시다.",
                "",
                "§c전직관에게 주기 아까운 영혼이라면",
                "§c인벤토리에서 우클릭해 자신에게 적용할 수 있습니다.",
                "",
                "§c퀘스트 아이템은 남에게 주거나 보관 할 수 없습니다.")));
        meta.setEnchantmentGlintOverride(true);
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(questItemKey, PersistentDataType.BYTE, (byte) 1);
        pdc.set(bottleStateKey, PersistentDataType.STRING, "filled");
        pdc.set(bottleBossKey, PersistentDataType.STRING, type.name());
        pdc.set(bottleSoulLevelKey, PersistentDataType.INTEGER, Math.max(0, soulLevel));
        stack.setItemMeta(meta);
        return stack;
    }

    private void giveBottle(Player player, BossRegionType type) {
        player.getInventory().addItem(createEmptyBottle(type));
    }

    private boolean hasEmptySlot(Player player) {
        return player.getInventory().firstEmpty() >= 0;
    }

    private ItemStack findBottle(Player player, BossRegionType type, boolean filled) {
        for (ItemStack item : player.getInventory().getContents()) {
            if (filled ? isFilledBottle(item) : isEmptyBottle(item)) {
                if (bottleType(item) == type)
                    return item;
            }
        }
        return null;
    }

    private void removeOneBottle(Player player, BossRegionType type, boolean filled) {
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if ((filled ? isFilledBottle(item) : isEmptyBottle(item)) && bottleType(item) == type) {
                item.setAmount(item.getAmount() - 1);
                if (item.getAmount() <= 0)
                    inv.setItem(i, null);
                else
                    inv.setItem(i, item);
                return;
            }
        }
    }

    private void removeOneMatchingQuestItem(Player player, ItemStack snapshot) {
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if (!isQuestItem(plugin, item) || !item.isSimilar(snapshot))
                continue;
            item.setAmount(item.getAmount() - 1);
            if (item.getAmount() <= 0)
                inv.setItem(i, null);
            else
                inv.setItem(i, item);
            return;
        }
    }

    private void replaceMainHand(Player player, ItemStack stack) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getAmount() <= 1) {
            player.getInventory().setItemInMainHand(stack);
            return;
        }
        hand.setAmount(hand.getAmount() - 1);
        player.getInventory().setItemInMainHand(hand);
        player.getInventory().addItem(stack);
    }

    private boolean isEmptyBottle(ItemStack item) {
        return isBottle(item, "empty");
    }

    private boolean isFilledBottle(ItemStack item) {
        return isBottle(item, "filled");
    }

    private boolean isBottle(ItemStack item, String state) {
        if (!isQuestItem(plugin, item) || !item.hasItemMeta())
            return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return false;
        String raw = meta.getPersistentDataContainer().get(bottleStateKey, PersistentDataType.STRING);
        return state.equals(raw);
    }

    private BossRegionType bottleType(ItemStack item) {
        if (!isQuestItem(plugin, item) || !item.hasItemMeta())
            return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return null;
        String raw = meta.getPersistentDataContainer().get(bottleBossKey, PersistentDataType.STRING);
        if (raw == null)
            return null;
        try {
            return BossRegionType.valueOf(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private int soulLevel(ItemStack item) {
        if (item == null || !item.hasItemMeta())
            return 0;
        Integer value = item.getItemMeta().getPersistentDataContainer().get(bottleSoulLevelKey,
                PersistentDataType.INTEGER);
        return value == null ? 0 : Math.max(0, value);
    }

    private String collectHint(QuestDef def) {
        return "§7* " + regionText(def.type()) + "§7에 나오는 " + bossText(def.type())
                + "§7을 처치하고 영혼이 흡수되기 전에\n"
                + "§7  " + bossText(def.type()) + "§7의 영혼을 담는 병을 들고 우클릭하면 병이 채워집니다.\n"
                + "§7  채워진 병을 가져오세요. *";
    }

    private int questIndexByStep(int step) {
        if (step < 2)
            return -1;
        return (step - 2) / 2;
    }

    private boolean isGateStep(int step) {
        return step >= 3 && step % 2 == 1;
    }

    private int collectStep(int index) {
        return 2 + index * 2;
    }

    private int nextGateStep(int currentCollectStep) {
        return currentCollectStep + 1;
    }

    private int nextAvailableQuestIndex(int startIndex) {
        for (int index = Math.max(0, startIndex); index < quests.size(); index++) {
            if (!RETIRED_FOR_NEW_PLAYERS.contains(quests.get(index).type()))
                return index;
        }
        return quests.size();
    }

    private int finalStep() {
        return 2 + quests.size() * 2;
    }

    private String npc(String text) {
        return NPC_PREFIX + text;
    }

    private String regionText(BossRegionType type) {
        return "§b§l" + type.getDisplayNameKo();
    }

    private String bossText(BossRegionType type) {
        return "§6§l" + type.getBossTitleKo();
    }

    private String formatValue(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.0001)
            return String.valueOf((long) Math.rint(value));
        return String.format("%.1f", value);
    }

    private void showMessage(Player player, String title, String message) {
        player.showDialog(messageDialog(title, message));
    }

    private Dialog messageDialog(String title, String message) {
        ActionButton close = ActionButton.builder(legacy("§f닫기"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();
        return basicDialog(title, List.of(DialogBody.plainMessage(legacy(message), 560)), List.of(close), 1);
    }

    private void showNextButton(Player player, String message) {
        ActionButton next = ActionButton.builder(legacy("§e§l다음으로"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player p) {
                        aud.closeDialog();
                        Bukkit.getScheduler().runTask(plugin, () -> openNpcDialog(p));
                    }
                })))
                .build();
        player.showDialog(
                basicDialog("영혼 정제", List.of(DialogBody.plainMessage(legacy(message), 560)), List.of(next), 1));
    }

    private Dialog basicDialog(String title, List<DialogBody> body, List<ActionButton> buttons, int columns) {
        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(legacy("§6§l" + title))
                        .canCloseWithEscape(true)
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(buttons, null, Math.max(1, columns))));
    }

    private Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }

    private List<Component> legacyLore(List<String> lines) {
        List<Component> out = new ArrayList<>();
        for (String line : lines)
            out.add(legacy(line));
        return out;
    }

    private void save(Player player, PlayerState state) {
        plugin.getPlayerStateManager().getYmlManager().save(player, state);
    }

    private void showTotemLikeEffect(Player player, ItemStack item) {
        ItemStack displayItem = item == null ? new ItemStack(Material.OMINOUS_BOTTLE) : item.clone();
        Location origin = player.getEyeLocation();
        Vector forward = origin.getDirection().normalize();
        Location displayLoc = origin.add(forward.multiply(1.15)).add(0, -0.25, 0);

        Item floating = player.getWorld().dropItem(displayLoc, displayItem);
        floating.setPickupDelay(Integer.MAX_VALUE);
        floating.setCanMobPickup(false);
        floating.setCanPlayerPickup(false);
        floating.setWillAge(false);
        floating.setGravity(false);
        floating.setGlowing(true);
        floating.setVelocity(new Vector(0, 0.035, 0));

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!floating.isValid() || tick >= 28) {
                    floating.remove();
                    cancel();
                    return;
                }
                Location loc = floating.getLocation().add(0, 0.15, 0);
                player.getWorld().spawnParticle(Particle.SOUL, loc, 12, 0.18, 0.18, 0.18, 0.02);
                player.getWorld().spawnParticle(Particle.END_ROD, loc, 3, 0.08, 0.08, 0.08, 0.01);
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);

        player.playSound(player.getLocation(), Sound.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 1.0f, 1.0f);
        player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.9f, 1.3f);
    }

    private record QuestDef(BossRegionType type, int requiredPlayerLevel, int requiredSoulLevel, int expReward,
            String intro, String detail) {
    }

    private static final class TrackedSoul {
        private final UUID id;
        private final UUID ownerUuid;
        private final BossRegionType type;
        private final int soulLevel;
        private final String statType;
        private final String tierKo;
        private volatile Location location;

        private TrackedSoul(UUID id, UUID ownerUuid, BossRegionType type, int soulLevel, String statType, String tierKo,
                Location location) {
            this.id = id;
            this.ownerUuid = ownerUuid;
            this.type = type;
            this.soulLevel = soulLevel;
            this.statType = statType;
            this.tierKo = tierKo;
            this.location = location == null ? null : location.clone();
        }

        UUID id() {
            return id;
        }

        UUID ownerUuid() {
            return ownerUuid;
        }

        BossRegionType type() {
            return type;
        }

        int soulLevel() {
            return soulLevel;
        }

        Location location() {
            return location == null ? null : location.clone();
        }

        void setLocation(Location location) {
            this.location = location == null ? null : location.clone();
        }
    }
}
