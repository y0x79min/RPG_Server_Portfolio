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
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class ThirdJobQuestManager implements Listener {

    private static final UUID THIRD_JOB_NPC_UUID = UUID.fromString("1f56aab8-5178-2f66-9a6c-e37d2ad8102c");
    private static final String NPC_PREFIX = "§l§7[§eNPC§7]§8§l3차 전직관: §r\n";
    private static final int START_LEVEL = 55;
    private static final int FINAL_LEVEL = 59;
    private static final int REQUIRED_SOUL_LEVEL = 50;
    private static final int[] EXP_REWARDS = { 10_000, 20_000, 3_000, 40_000, 50_000 };

    private final RPG_Server plugin;
    private final NamespacedKey questItemKey;
    private final NamespacedKey bottleStateKey;
    private final NamespacedKey bottleBossKey;
    private final NamespacedKey bottleSoulLevelKey;
    private final Map<UUID, TrackedSoul> trackedSouls = new ConcurrentHashMap<>();

    private final List<QuestDef> quests = List.of(
            new QuestDef(BossRegionType.NETHER_FORTRESS, 55,
                    "처음엔 지옥의 요새 깊은 곳에서 불타는 영혼이 울부짖고 있지.",
                    "먼저 지옥의 요새 수호 화염광의 영혼을 가져와라."),
            new QuestDef(BossRegionType.BASTION_REMNANT, 56,
                    "이번엔 금에 미쳐 지옥의 힘까지 물어뜯은 놈이 있다.",
                    "이번에는 지옥의 금괴 미치광이 영혼이다."),
            new QuestDef(BossRegionType.NETHER_FOSSIL, 57,
                    "이번엔 뼈만 남아도 전쟁을 잊지 못한 지옥의 망령이지.",
                    "지옥의 해골 용사 영혼을 병에 담아 와라."),
            new QuestDef(BossRegionType.RUINED_PORTAL_NETHER, 58,
                    "이번엔 문을 지키는 짐승의 영혼이 마지막 열쇠다.",
                    "지옥의 수문장 호글린 영혼까지 가져오면 조합이 끝난다."));

    public ThirdJobQuestManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.questItemKey = new NamespacedKey(plugin, "QuestItem");
        this.bottleStateKey = new NamespacedKey(plugin, "third_job_bottle_state");
        this.bottleBossKey = new NamespacedKey(plugin, "third_job_bottle_boss");
        this.bottleSoulLevelKey = new NamespacedKey(plugin, "third_job_soul_level");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onNpcRightClick(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND)
            return;
        if (!THIRD_JOB_NPC_UUID.equals(event.getRightClicked().getUniqueId()))
            return;

        event.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> openNpcDialog(event.getPlayer()));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBottleUse(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND)
            return;
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK)
            return;

        ItemStack item = event.getItem();
        if (isFilledBottle(item)) {
            event.setCancelled(true);
            event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            return;
        }
        if (!isEmptyBottle(item))
            return;

        event.setCancelled(true);
        event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        Player player = event.getPlayer();
        BossRegionType type = bottleType(item);
        if (type == null)
            return;

        TrackedSoul soul = findCapturableSoul(player, type);
        if (soul == null) {
            player.sendMessage("§7[§83차 전직§7] §f주위에 병에 담을 수 있는 해당 지옥 보스 영혼이 없다.");
            player.playSound(player.getLocation(), Sound.BLOCK_GLASS_HIT, SoundCategory.PLAYERS, 0.8f, 0.7f);
            return;
        }
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null || !state.isSecondJobCompleted()) {
            player.sendMessage("§7[§83차 전직§7] §c2차 전직을 완료해야 3차 영혼을 담을 수 있다.");
            return;
        }
        if (soul.soulLevel() < REQUIRED_SOUL_LEVEL) {
            player.sendMessage("§7[§83차 전직§7] §c그 영혼은 너무 흐리다. §eLv.50 이상§c의 보스 영혼만 담을 수 있다.");
            return;
        }
        if (!trackedSouls.remove(soul.id(), soul))
            return;

        ItemStack filled = createFilledBottle(type, soul.soulLevel());
        replaceMainHand(player, filled);
        showBottleEffect(player, filled);
        player.sendMessage("§7[§83차 전직§7] §f" + bossText(type) + "§f의 영혼을 병에 가두었다.");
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
        player.sendMessage("§7[§83차 전직§7] §f그 영혼은 네가 마실 것이 아니다. 전직관에게 가져와라.");
    }

    public UUID trackSoul(Player owner, BossRegionType type, int soulLevel, String statType, String tierKo) {
        if (owner == null || type == null || !isThirdJobSoulType(type))
            return null;
        UUID id = UUID.randomUUID();
        trackedSouls.put(id,
                new TrackedSoul(id, owner.getUniqueId(), type, Math.max(0, soulLevel), owner.getLocation()));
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

    public void completeFinalChallenge(Player player) {
        if (player == null)
            return;
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null || state.isThirdJobCompleted())
            return;
        state.setThirdJobCompleted(true);
        state.setThirdJobQuestStep(finalStep());
        state.setThirdJobQuestProgress(0);
        save(player, state);
        giveExpReward(player, quests.size());
        player.sendMessage("§7[§83차 전직§7] §a지옥의 숨겨진 힘을 완전히 굴복시켰다.");
    }

    public boolean canStartFinalChallenge(Player player) {
        if (player == null)
            return false;
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        return state != null
                && state.isSecondJobCompleted()
                && !state.isThirdJobCompleted()
                && state.getLevel() >= FINAL_LEVEL
                && state.getThirdJobQuestStep() >= finalStep();
    }

    private void openNpcDialog(Player player) {
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;

        if (!state.isSecondJobCompleted()) {
            showMessage(player, "3차 전직관", npc(
                    "지옥의 힘만 추출하는 방법을 드디어 찾았다.. 후후..\n"
                            + "하지만 2차 전직도 끝내지 못한 실험체에겐 이 힘을 줄 수 없지.\n"
                            + "먼저 2차 전직부터 마치고 다시 와라."));
            return;
        }
        if (state.getLevel() < START_LEVEL) {
            showMessage(player, "3차 전직관", npc(
                    "지옥의 힘만 추출하는 방법을 드디어 찾았다.. 후후..\n"
                            + "하지만 너는 너무 약하군. §e55레벨§f이 되면 다시 와라."));
            return;
        }
        if (state.isThirdJobCompleted()) {
            showMessage(player, "3차 전직관", npc("후후.. 새로운 힘은 어떤가? 제법 쓸 만한 실험체였어."));
            return;
        }

        int step = state.getThirdJobQuestStep();
        if (step <= 0) {
            openStartDialog(player);
            return;
        }
        if (step >= finalStep()) {
            openFinalDialog(player, state);
            return;
        }
        if (isGateStep(step)) {
            openGateStep(player, state, questIndexByGateStep(step));
            return;
        }
        int index = questIndexByCollectStep(step);
        if (index < 0 || index >= quests.size()) {
            state.setThirdJobQuestStep(0);
            state.setThirdJobQuestProgress(0);
            save(player, state);
            openStartDialog(player);
            return;
        }
        openCollectStep(player, state, quests.get(index));
    }

    private void openStartDialog(Player player) {
        List<DialogBody> body = List.of(DialogBody.plainMessage(legacy(npc(
                "지옥의 힘만 추출하는 방법을 드디어 찾았다.. 후후..\n"
                        + "네가 내 실험체가 되어라.\n\n"
                        + "지옥에 숨겨진 최종 보스가 있다는 건 아느냐?\n"
                        + "그 보스는 지옥에 있는 보스 영혼들을 특별하게 합치면 불러낼 수 있지.\n\n"
                        + "너의 임무는 지옥에 있는 §eLv.50 이상§f 보스 영혼을 모두 가져오는 것이다.\n"
                        + "먼저 §6지옥의 요새 수호 화염광§f부터 하지.")),
                560));

        ActionButton accept = ActionButton.builder(legacy("§a§l수락"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    if (!hasEmptySlot(p)) {
                        p.showDialog(messageDialog("3차 전직관", npc("인벤토리 한 칸은 비워 두어라. 멍청하게 병도 못 받으면 실험이 안 되잖아.")));
                        return;
                    }
                    PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
                    if (st == null)
                        return;
                    if (!st.isSecondJobCompleted()) {
                        p.showDialog(
                                messageDialog("3차 전직관", npc("2차 전직도 끝내지 못한 실험체에겐 이 힘을 줄 수 없지. 먼저 2차 전직부터 마치고 와라.")));
                        return;
                    }
                    st.setThirdJobQuestStep(collectStep(0));
                    st.setThirdJobQuestProgress(0);
                    giveBottle(p, quests.get(0).type());
                    save(p, st);
                    aud.closeDialog();
                    openNpcDialog(p);
                })))
                .build();
        ActionButton decline = ActionButton.builder(legacy("§6거절"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player p)
                        p.showDialog(messageDialog("3차 전직관", npc("겁을 먹었나? 좋아. 떨리는 놈이 더 재미있지.")));
                })))
                .build();

        player.showDialog(basicDialog("3차 전직관", body, List.of(accept, decline), 2));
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

        showMessage(player, "3차 영혼 수집", npc(
                "아직 " + bossText(def.type()) + "§f의 영혼이 담긴 병을 가져오지 않았군.\n"
                        + "§eLv.50 이상§f 보스 영혼만 담을 수 있다.\n\n"
                        + def.detail()));
    }

    private void openGateStep(Player player, PlayerState state, int completedIndex) {
        int nextIndex = completedIndex + 1;
        if (nextIndex >= quests.size()) {
            state.setThirdJobQuestStep(finalStep());
            state.setThirdJobQuestProgress(0);
            save(player, state);
            openFinalDialog(player, state);
            return;
        }

        QuestDef next = quests.get(nextIndex);
        if (state.getLevel() < next.requiredPlayerLevel()) {
            showMessage(player, "3차 전직관", npc(
                    "마지막 임무를 위해선 더 강해져서 와야 돼.\n"
                            + "§e" + next.requiredPlayerLevel() + "레벨§f이 되면 다음 병을 주지."));
            return;
        }
        if (!hasEmptySlot(player)) {
            showMessage(player, "3차 전직관", npc("인벤토리 한 칸을 비워라. 병 하나 들 자리도 없나?"));
            return;
        }

        state.setThirdJobQuestStep(collectStep(nextIndex));
        state.setThirdJobQuestProgress(0);
        giveBottle(player, next.type());
        save(player, state);
        showMessage(player, "다음 지옥 영혼", npc(next.intro() + "\n\n" + next.detail()));
    }

    private void openGiveFilledBottleConfirm(Player player, QuestDef def, int soulLevel) {
        List<DialogBody> body = List.of(DialogBody.plainMessage(legacy(npc(
                bossText(def.type()) + "§f의 영혼을 가져왔군.\n"
                        + "좋아. 이건 내 조합식에 넣겠다.\n\n"
                        + "§7병 영혼 레벨: §e" + soulLevel)),
                520));
        ActionButton give = ActionButton.builder(legacy("§a§l전달"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    PlayerState live = plugin.getPlayerStateManager().getState(p.getUniqueId());
                    if (live == null)
                        return;
                    int index = questIndexByCollectStep(live.getThirdJobQuestStep());
                    if (index < 0 || index >= quests.size() || quests.get(index).type() != def.type())
                        return;
                    if (findBottle(p, def.type(), true) == null)
                        return;
                    removeOneBottle(p, def.type(), true);
                    live.setThirdJobQuestStep(nextGateStep(live.getThirdJobQuestStep()));
                    live.setThirdJobQuestProgress(0);
                    save(p, live);
                    giveExpReward(p, index);
                    aud.closeDialog();
                    openNpcDialog(p);
                })))
                .build();
        ActionButton cancel = ActionButton.builder(legacy("§f취소"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();
        player.showDialog(basicDialog("영혼 전달", body, List.of(give, cancel), 2));
    }

    private void openLostBottleDialog(Player player, QuestDef def) {
        List<DialogBody> body = List.of(DialogBody.plainMessage(legacy(npc(
                "병을 잃어버렸군. 실험체 관리가 엉망이야.\n"
                        + "다시 줄 테니 이번엔 잃어버리지 마라.\n\n"
                        + "목표: " + bossText(def.type()) + " §eLv.50 이상§f 영혼")),
                520));
        ActionButton receive = ActionButton.builder(legacy("§a§l다시 받기"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    if (!hasEmptySlot(p)) {
                        p.showDialog(messageDialog("3차 전직관", npc("인벤토리 한 칸을 비워라.")));
                        return;
                    }
                    giveBottle(p, def.type());
                    aud.closeDialog();
                    openNpcDialog(p);
                })))
                .build();
        ActionButton cancel = ActionButton.builder(legacy("§f닫기"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();
        player.showDialog(basicDialog("병 분실", body, List.of(receive, cancel), 2));
    }

    private void openFinalDialog(Player player, PlayerState state) {
        if (state.getLevel() < FINAL_LEVEL) {
            showMessage(player, "3차 전직관", npc(
                    "모든 지옥 보스 영혼의 조합은 마쳤다.\n"
                            + "하지만 마지막 실험을 버틸 몸은 아직 아니군.\n"
                            + "§e59레벨§f이 되면 다시 와라."));
            return;
        }

        List<DialogBody> body = List.of(DialogBody.plainMessage(legacy(npc(
                "자, 모든 지옥 보스 영혼의 조합이 마쳤다.\n"
                        + "이 아이템을 지옥의 숨겨진 장소에서 사용하면 최종 보스를 부를 수 있을 거야.\n\n"
                        + "원한다면 지금 당장 보스를 소환할 장소로 이동시켜주지.")),
                560));

        ActionButton move = ActionButton.builder(legacy("§c§l이동하기"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin,
                            () -> plugin.getBossChallengeManager().startThirdJobChallenge(p));
                })))
                .build();
        ActionButton cancel = ActionButton.builder(legacy("§f취소하기"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();
        player.showDialog(basicDialog("지옥의 최종 실험", body, List.of(move, cancel), 2));
    }

    private ItemStack createEmptyBottle(BossRegionType type) {
        ItemStack stack = new ItemStack(Material.GLASS_BOTTLE);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(legacy(bossText(type) + "§f의 영혼을 담는 병"));
        meta.lore(legacyLore(List.of(
                "§c퀘스트 아이템",
                "",
                "§7" + bossText(type) + "§7 처치 후 떠오른 영혼을 이 병에 담으세요.",
                "§7§eLv.50 이상§7 영혼만 담을 수 있습니다.",
                "",
                "§c퀘스트 아이템은 타인에게 주거나 보관할 수 없습니다.")));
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
                "§7[§fLv.§e" + soulLevel + "§7] " + bossText(type) + "§f의 영혼이 갇혀 있습니다.",
                "§7[§eNPC§7]§f 3차 전직관에게 전달하세요.",
                "",
                "§c퀘스트 아이템은 타인에게 주거나 보관할 수 없습니다.")));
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

    private boolean isEmptyBottle(ItemStack item) {
        return isBottle(item, "empty");
    }

    private boolean isFilledBottle(ItemStack item) {
        return isBottle(item, "filled");
    }

    private boolean isBottle(ItemStack item, String state) {
        if (!SecondJobQuestManager.isQuestItem(plugin, item) || !item.hasItemMeta())
            return false;
        String raw = item.getItemMeta().getPersistentDataContainer().get(bottleStateKey, PersistentDataType.STRING);
        return state.equals(raw);
    }

    private BossRegionType bottleType(ItemStack item) {
        if (!SecondJobQuestManager.isQuestItem(plugin, item) || !item.hasItemMeta())
            return null;
        String raw = item.getItemMeta().getPersistentDataContainer().get(bottleBossKey, PersistentDataType.STRING);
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

    private ItemStack findBottle(Player player, BossRegionType type, boolean filled) {
        for (ItemStack item : player.getInventory().getContents()) {
            if ((filled ? isFilledBottle(item) : isEmptyBottle(item)) && bottleType(item) == type)
                return item;
        }
        return null;
    }

    private void removeOneBottle(Player player, BossRegionType type, boolean filled) {
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack item = inv.getItem(i);
            if ((filled ? isFilledBottle(item) : isEmptyBottle(item)) && bottleType(item) == type) {
                item.setAmount(item.getAmount() - 1);
                inv.setItem(i, item.getAmount() <= 0 ? null : item);
                return;
            }
        }
    }

    private TrackedSoul findCapturableSoul(Player player, BossRegionType type) {
        Location playerLoc = player.getLocation();
        double maxSq = 25.0 * 25.0;
        TrackedSoul best = null;
        double bestSq = Double.MAX_VALUE;
        for (TrackedSoul soul : trackedSouls.values()) {
            if (!soul.ownerUuid().equals(player.getUniqueId()) || soul.type() != type)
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

    private boolean hasEmptySlot(Player player) {
        return player.getInventory().firstEmpty() >= 0;
    }

    private boolean isThirdJobSoulType(BossRegionType type) {
        return type == BossRegionType.NETHER_FORTRESS
                || type == BossRegionType.BASTION_REMNANT
                || type == BossRegionType.NETHER_FOSSIL
                || type == BossRegionType.RUINED_PORTAL_NETHER;
    }

    private int collectStep(int index) {
        return 1 + index * 2;
    }

    private int nextGateStep(int collectStep) {
        return collectStep + 1;
    }

    private boolean isGateStep(int step) {
        return step > 0 && step % 2 == 0;
    }

    private int questIndexByCollectStep(int step) {
        if (step < 1 || step % 2 == 0)
            return -1;
        return (step - 1) / 2;
    }

    private int questIndexByGateStep(int step) {
        if (!isGateStep(step))
            return -1;
        return (step - 2) / 2;
    }

    private int finalStep() {
        return quests.size() * 2 + 1;
    }

    private String npc(String text) {
        return NPC_PREFIX + text;
    }

    private String bossText(BossRegionType type) {
        return "§6§l" + type.getBossTitleKo();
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

    private void giveExpReward(Player player, int rewardIndex) {
        if (player == null || rewardIndex < 0 || rewardIndex >= EXP_REWARDS.length)
            return;
        int exp = EXP_REWARDS[rewardIndex];
        if (exp <= 0)
            return;
        plugin.getPlayerStateManager().addExp(player, exp);
        player.sendMessage("§7[§83차 전직§7] §a퀘스트 보상 경험치 §f+" + String.format("%,d", exp) + "§a 지급.");
    }

    private void showBottleEffect(Player player, ItemStack item) {
        Item display = player.getWorld().dropItem(player.getEyeLocation().add(player.getLocation().getDirection()),
                item.clone());
        display.setPickupDelay(Integer.MAX_VALUE);
        display.setCanMobPickup(false);
        display.setCanPlayerPickup(false);
        display.setWillAge(false);
        display.setGravity(false);
        display.setGlowing(true);
        display.setVelocity(new Vector(0, 0.03, 0));

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!display.isValid() || tick >= 28) {
                    display.remove();
                    cancel();
                    return;
                }
                player.getWorld().spawnParticle(Particle.SOUL, display.getLocation().add(0, 0.2, 0), 14, 0.18, 0.18,
                        0.18, 0.02);
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
        player.playSound(player.getLocation(), Sound.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 0.9f, 0.75f);
    }

    private record QuestDef(BossRegionType type, int requiredPlayerLevel, String intro, String detail) {
    }

    private static final class TrackedSoul {
        private final UUID id;
        private final UUID ownerUuid;
        private final BossRegionType type;
        private final int soulLevel;
        private volatile Location location;

        private TrackedSoul(UUID id, UUID ownerUuid, BossRegionType type, int soulLevel, Location location) {
            this.id = id;
            this.ownerUuid = ownerUuid;
            this.type = type;
            this.soulLevel = soulLevel;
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
