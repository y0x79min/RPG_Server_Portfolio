package org.y0x79min.rPG_Server;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hoglin;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zoglin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.y0x79min.rPG_Server.cash.CashPurchaseFormat;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterManager;
import org.y0x79min.rPG_Server.mobs.MonsterStats;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class TreasureEventManager implements Listener {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    private static final DateTimeFormatter PASS_FMT = DateTimeFormatter.ofPattern("yyyy년 M월 d일 H시 m분")
            .withZone(KST);

    private static final double DAMAGE_THRESHOLD = 0.20;
    private static final long REWARD_PROTECT_MILLIS = 60_000L;
    private static final long PASS_PRICE = 3_900L;
    private static final long PASS_DURATION_MILLIS = 30L * 24L * 60L * 60L * 1000L;
    private static final int NORMAL_DAILY_LIMIT = 30;
    private static final int ADVANCED_DAILY_LIMIT = 5;
    private static final int ADVANCED_WEEKEND_DAILY_LIMIT = 10;
    private static final double WEEKEND_LIMIT_MULTIPLIER = 1.5;
    private static final double PASS_LIMIT_MULTIPLIER = 2.0;
    private static final double NORMAL_DROP_CHANCE = 5.0;
    private static final double ADVANCED_DROP_CHANCE = 1.0;
    private static final double DEDICATED_RESOURCE_DROP_CHANCE = 3.0;
    private static final double ABILITY_POINT_DROP_CHANCE = 1.0;
    private static final double PASS_DROP_CHANCE_MULTIPLIER = 2.0;
    private static final TextColor INDIGO = TextColor.color(0x4B0082);
    private static final int[] NORMAL_RESOURCE_AMOUNTS = { 1, 2, 3, 4, 5 };
    private static final int[] ADVANCED_RESOURCE_AMOUNTS = { 10, 15, 20 };

    private static final List<EnhanceInfo.Res> NORMAL_RESOURCES = List.of(
            EnhanceInfo.Res.LEATHER,
            EnhanceInfo.Res.WOOD,
            EnhanceInfo.Res.STONE,
            EnhanceInfo.Res.COPPER,
            EnhanceInfo.Res.IRON,
            EnhanceInfo.Res.GOLD,
            EnhanceInfo.Res.DIAMOND,
            EnhanceInfo.Res.NETHER);

    private final RPG_Server plugin;
    private final MonsterManager monsterManager;
    private final NamespacedKey mobRewardKey;
    private final NamespacedKey mobRewardUuidKey;
    private final NamespacedKey mobRewardDropTimeKey;
    private final NamespacedKey permanentOwnerRewardKey;
    private final NamespacedKey treasureTypeKey;
    private final NamespacedKey treasureOwnerUuidKey;
    private final NamespacedKey treasureDropTimeKey;
    private final NamespacedKey treasureDropIdKey;
    private final NamespacedKey dedicatedRewardKindKey;
    private final NamespacedKey dedicatedRewardResourceKey;
    private final NamespacedKey dedicatedRewardAmountKey;
    private final List<RewardEntry> normalRewards;
    private final List<RewardEntry> advancedRewards;
    private final Map<String, Long> limitWarnCooldown = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> chestOpenAnimationSessions = new ConcurrentHashMap<>();
    private final OwnedDropUtil ownedDropUtil;

    public TreasureEventManager(RPG_Server plugin, MonsterManager monsterManager) {
        this.plugin = plugin;
        this.monsterManager = monsterManager;
        this.mobRewardKey = new NamespacedKey(plugin, "mobKillReward");
        this.mobRewardUuidKey = new NamespacedKey(plugin, "mobKillRewardUuids");
        this.mobRewardDropTimeKey = new NamespacedKey(plugin, "mobKillRewardDropTime");
        this.permanentOwnerRewardKey = new NamespacedKey(plugin, "permanentOwnerReward");
        this.treasureTypeKey = new NamespacedKey(plugin, "treasureEventChestType");
        this.treasureOwnerUuidKey = new NamespacedKey(plugin, "treasureEventOwnerUuid");
        this.treasureDropTimeKey = new NamespacedKey(plugin, "treasureEventDropTime");
        this.treasureDropIdKey = new NamespacedKey(plugin, "treasureEventDropId");
        this.dedicatedRewardKindKey = new NamespacedKey(plugin, "dedicatedRewardKind");
        this.dedicatedRewardResourceKey = new NamespacedKey(plugin, "dedicatedRewardResource");
        this.dedicatedRewardAmountKey = new NamespacedKey(plugin, "dedicatedRewardAmount");
        this.ownedDropUtil = new OwnedDropUtil(plugin);
        this.normalRewards = buildNormalRewards();
        this.advancedRewards = buildAdvancedRewards();
    }

    public ActionButton createOpenButton() {
        return ActionButton.builder(Component.text("보물상자 이벤트", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .tooltip(Component.text("보유 보물상자와 보상을 확인합니다.", NamedTextColor.GRAY))
                .width(100)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player player) {
                        open(player, null);
                    }
                })))
                .build();
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onMonsterDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (plugin.getMonsterInvasionManager() != null && plugin.getMonsterInvasionManager().isInvasionMob(entity))
            return;
        if (plugin.getMiningWorldManager() == null || !plugin.getMiningWorldManager().isMiningWorld(entity.getWorld()))
            return;

        Location dropLocation = entity.getLocation();
        World world = dropLocation.getWorld();
        if (world == null)
            return;

        // 마이닝월드 아니면 특수보상 드랍 안 함
        if (plugin.getMiningWorldManager() == null
                || !plugin.getMiningWorldManager().isMiningWorld(world)) {
            return;
        }

        MonsterInstance inst = monsterManager.getInstance(entity);
        if (inst == null)
            return;

        MonsterStats stats = inst.getStats();
        if (stats == null)
            return;
        if (!isFullExpHostileMonster(entity, stats))
            return;
        if (stats.getMaxHp() <= 0)
            return;

        UUID ownerUuid = findRewardOwner(inst, stats);
        if (ownerUuid == null)
            return;

        Player owner = Bukkit.getPlayer(ownerUuid);
        if (owner == null || !owner.isOnline())
            return;

        boolean canNormal = canReceiveChest(owner, ChestType.NORMAL);
        boolean canAdvanced = canReceiveChest(owner, ChestType.ADVANCED);

        ThreadLocalRandom random = ThreadLocalRandom.current();
        double dropMultiplier = hasPass(ownerUuid) ? PASS_DROP_CHANCE_MULTIPLIER : 1.0;
        PlayerState ownerState = state(owner);

        // 일반몹 처리시
        if (canNormal && LuckUtil.rollPercent(ownerState, NORMAL_DROP_CHANCE * dropMultiplier)) {
            dropChest(dropLocation, ownerUuid, ChestType.NORMAL);
        }

        if (canAdvanced && LuckUtil.rollPercent(ownerState, ADVANCED_DROP_CHANCE * dropMultiplier)) {
            dropChest(dropLocation, ownerUuid, ChestType.ADVANCED);
        }

        if (random.nextDouble(100.0) < DEDICATED_RESOURCE_DROP_CHANCE) {
            EnhanceInfo.Res resource = plugin.getRewardManager() == null
                    ? EnhanceInfo.Res.LEATHER
                    : plugin.getRewardManager().pickRewardResource();
            int amount = Math.max(1, (stats.getLevel() + 9) / 10);
            dropDedicatedReward(dropLocation, ownerUuid, resource, amount);
        }

        if (random.nextDouble(100.0) < ABILITY_POINT_DROP_CHANCE) {
            dropAbilityPointReward(dropLocation, ownerUuid, rollAbilityPointDropAmount(random));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTreasurePickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player))
            return;

        if (isTreasureChestItem(event.getItem().getItemStack())) {
            event.setCancelled(true);
            tryStorePickedChest(player, event.getItem());
            return;
        }

        if (isDedicatedRewardItem(event.getItem().getItemStack())) {
            event.setCancelled(true);
            tryPickupDedicatedReward(player, event.getItem());
        }
    }

    public boolean isTreasureChestItem(ItemStack stack) {
        return chestType(stack) != null;
    }

    public void grantFirstDiscoveryChest(Player player, boolean advanced) {
        PlayerState state = state(player);
        if (state == null)
            return;
        ChestType type = advanced ? ChestType.ADVANCED : ChestType.NORMAL;
        type.addStored(state, 1);
        save(player, state);
        playPickupSound(player, type);
    }

    public boolean isDedicatedRewardItem(ItemStack stack) {
        if (stack == null || stack.getType().isAir())
            return false;
        ItemMeta meta = stack.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(dedicatedRewardKindKey, PersistentDataType.STRING);
    }

    public boolean canPickupDedicatedReward(Player player, Item itemEntity) {
        if (player == null || itemEntity == null || !itemEntity.isValid() || itemEntity.isDead())
            return false;
        if (!isDedicatedRewardItem(itemEntity.getItemStack()))
            return false;

        return ownedDropUtil.canPickup(player, itemEntity, false);
    }

    public boolean tryPickupDedicatedReward(Player player, Item itemEntity) {
        if (player == null || itemEntity == null || !itemEntity.isValid() || itemEntity.isDead())
            return false;

        ItemStack stack = itemEntity.getItemStack();
        ItemMeta meta = stack.getItemMeta();
        if (meta == null || !isDedicatedRewardItem(stack))
            return false;

        if (!ownedDropUtil.canPickup(player, itemEntity, false)) {
            return true;
        }

        PersistentDataContainer pdc = meta.getPersistentDataContainer();

        String kind = pdc.get(dedicatedRewardKindKey, PersistentDataType.STRING);
        Integer amountRaw = pdc.get(dedicatedRewardAmountKey, PersistentDataType.INTEGER);
        int amount = Math.max(0, amountRaw == null ? 0 : amountRaw);
        if (amount <= 0)
            return true;

        if ("RESOURCE".equals(kind)) {
            String resName = pdc.get(dedicatedRewardResourceKey, PersistentDataType.STRING);
            EnhanceInfo.Res res = parseResource(resName);
            if (res == null)
                return true;

            if (!plugin.getPlayerInfoManager().addDedicatedEnhanceResource(player, res, amount)) {
                player.sendMessage("§c강화 전용 자원 보유 한도를 초과하여 획득하지 못했습니다.");
                return true;
            }

            player.sendMessage(legacy("§b강화전용 ")
                    .append(DedicatedEnhanceResource.sprite(res))
                    .append(legacy("§f" + DedicatedEnhanceResource.displayName(res) + " §e" + formatComma(amount)
                            + "개§f 획득하였습니다")));
        } else if ("ABILITY_POINT".equals(kind)) {
            if (!plugin.getPlayerInfoManager().addAbilityPoints(player, amount)) {
                player.sendMessage("§c어빌리티 포인트를 획득하지 못했습니다.");
                return true;
            }

            player.sendMessage(legacy("§3어빌리티 포인트 ")
                    .append(DedicatedEnhanceResource.netherStarSprite())
                    .append(legacy("§e" + formatComma(amount) + "개§f 획득하였습니다")));
        } else {
            return true;
        }

        ownedDropUtil.clearOwnerTags(itemEntity);
        itemEntity.remove();

        playPickupSound(player, ChestType.NORMAL);
        return true;
    }

    private ChestType chestType(ItemStack stack) {
        if (stack == null || stack.getType().isAir())
            return null;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return null;
        return ChestType.fromId(meta.getPersistentDataContainer().get(treasureTypeKey, PersistentDataType.STRING));
    }

    public boolean canStorePickedChest(Player player, Item itemEntity) {
        if (player == null || itemEntity == null || !itemEntity.isValid() || itemEntity.isDead())
            return false;

        ItemMeta meta = itemEntity.getItemStack().getItemMeta();
        if (meta == null)
            return false;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        ChestType type = ChestType.fromId(pdc.get(treasureTypeKey, PersistentDataType.STRING));
        if (type == null)
            return false;

        if (!ownedDropUtil.canPickup(player, itemEntity, false))
            return false;

        PlayerState state = state(player);
        if (state == null)
            return false;

        if (resetDailyIfNeeded(state)) {
            save(player, state);
        }

        if (remainingToday(state, type) > 0)
            return true;

        warnChestLimit(player, type);
        return false;
    }

    public boolean tryStorePickedChest(Player player, Item itemEntity) {
        if (player == null || itemEntity == null || !itemEntity.isValid() || itemEntity.isDead())
            return false;

        ItemStack stack = itemEntity.getItemStack();
        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return false;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String typeText = pdc.get(treasureTypeKey, PersistentDataType.STRING);
        ChestType type = ChestType.fromId(typeText);
        if (type == null)
            return false;

        if (!ownedDropUtil.canPickup(player, itemEntity, false)) {
            return true;
        }

        PlayerState state = state(player);
        if (state == null) {
            player.sendMessage("§c플레이어 정보를 불러올 수 없습니다.");
            return true;
        }

        boolean changed = resetDailyIfNeeded(state);
        int remaining = remainingToday(state, type);

        if (remaining <= 0) {
            if (changed)
                save(player, state);
            warnChestLimit(player, type);
            return true;
        }

        int requested = hasPass(state) ? 2 : 1;
        int added = Math.min(requested, remaining);

        type.addStored(state, added);
        type.setDailyAcquired(state, type.dailyAcquired(state) + added);
        save(player, state);

        ownedDropUtil.clearOwnerTags(itemEntity);
        itemEntity.remove();

        playPickupSound(player, type);

        String passText = requested > added ? " §7(한도까지만 적용)" : "";
        player.sendMessage(type.pickupMessagePrefix + type.displayName + " §f+" + added + "개 획득!" + passText);

        return true;
    }

    public void open(Player player, String message) {
        PlayerState state = state(player);
        if (state == null) {
            player.sendMessage("§c플레이어 정보를 불러올 수 없습니다.");
            return;
        }

        if (resetDailyIfNeeded(state)) {
            save(player, state);
        }

        List<DialogBody> body = new ArrayList<>();
        if (message != null && !message.isBlank()) {
            body.add(DialogBody.plainMessage(legacy("§4§l" + message), 500));
        }

        body.add(DialogBody.plainMessage(treasureEventInfo(state), 520));
        body.add(DialogBody.plainMessage(
                chestStatusLine(state, ChestType.NORMAL)
                        .append(Component.newline())
                        .append(chestStatusLine(state, ChestType.ADVANCED)),
                520));

        if (hasPass(state)) {
            body.add(DialogBody.plainMessage(legacy("§a§l보물상자 패스 적용중\n"
                    + "§f상자 한도 증가 / 상자 획득시 2배 / 드랍률 2배 / 보물거미 한도 2배\n"
                    + "§7만료: §e" + passExpireText(state.getTreasurePassExpireAt())), 520));
        } else {
            body.add(DialogBody.plainMessage(legacy("§7보물상자 패스: §f미보유"), 520));
        }

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(openChestButton("일반 보물상자 오픈", ChestType.NORMAL, 1, 1));
        buttons.add(openChestButton("일반 보물상자 5배 오픈", ChestType.NORMAL, 5, 5));
        buttons.add(openChestButton("고급 보물상자 오픈", ChestType.ADVANCED, 1, 1));
        buttons.add(openChestButton("고급 보물상자 5배 오픈", ChestType.ADVANCED, 5, 5));
        buttons.add(spacerButton());
        buttons.add(spacerButton());
        buttons.add(spacerButton());
        buttons.add(passButton(player));
        buttons.add(spacerButton());
        buttons.add(spacerButton());
        buttons.add(spacerButton());
        buttons.add(treasureSpiderRecordButton(player));

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("보물상자 이벤트", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(buttons, close, 2)));

        player.showDialog(dialog);
    }

    private ActionButton openChestButton(String label, ChestType type, int consume, int rewardMultiplier) {
        return ActionButton.builder(Component.text(label, type.buttonColor).decorate(TextDecoration.BOLD))
                .tooltip(type == ChestType.NORMAL
                        ? normalTooltip(consume, rewardMultiplier)
                        : advancedTooltip(consume, rewardMultiplier))
                .width(150)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player player))
                        return;
                    Bukkit.getScheduler().runTask(plugin, () -> openChest(player, type, consume, rewardMultiplier));
                })))
                .build();
    }

    private void openChest(Player player, ChestType type, int consume, int rewardMultiplier) {
        PlayerState state = state(player);
        if (state == null) {
            open(player, "플레이어 정보를 불러올 수 없습니다.");
            return;
        }

        if (resetDailyIfNeeded(state)) {
            save(player, state);
        }

        int have = type.stored(state);
        if (have < consume) {
            open(player, type.displayName + "가 부족합니다. 필요: " + consume + "개 / 보유: " + have + "개");
            return;
        }

        if (!type.takeStored(state, consume)) {
            open(player, type.displayName + "가 부족합니다.");
            return;
        }

        RewardEntry reward = roll(type == ChestType.NORMAL ? normalRewards : advancedRewards, state, type);
        AppliedTreasureReward appliedReward = applyReward(player, type, reward, rewardMultiplier);
        AchievementManager achievements = plugin.getPlayerStateManager().getAchievementManager();
        if (achievements != null) {
            int treasureScore = consume * (type == ChestType.NORMAL ? 1 : 3);
            achievements.addProgressByKey(player, AchievementManager.PROGRESS_TREASURE_SCORE, treasureScore);
            if (type == ChestType.ADVANCED && appliedReward.success()
                    && (reward.kind == RewardKind.SKILL_TICKET || reward.kind == RewardKind.PET_TICKET)) {
                // 5배 개봉이나 보상 개수와 관계없이 한 번의 당첨으로 계산한다.
                achievements.addProgressByKey(player, AchievementManager.PROGRESS_LUCKY_TICKET_WIN, 1);
            }
        }
        if (type == ChestType.NORMAL && plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(player, QuestManager.QuestAction.NORMAL_TREASURE_OPEN);
        }
        if (plugin.getGameLogManager() != null) {
            plugin.getGameLogManager().treasure(
                    player,
                    type.id,
                    consume,
                    rewardMultiplier,
                    reward.kind.name(),
                    rewardName(reward, rewardMultiplier),
                    hasPass(state),
                    isWeekendToday());
        }
        save(player, state);

        showChestOpenAnimation(player, new TreasureOpenResult(type, reward, rewardMultiplier, appliedReward));
    }

    private boolean hasEmptyStorageSlot(Player player) {
        if (player == null)
            return false;

        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType().isAir() || item.getAmount() <= 0) {
                return true;
            }
        }

        return false;
    }

    private void showChestOpenAnimation(Player player, TreasureOpenResult result) {
        int sessionId = chestOpenAnimationSessions.merge(player.getUniqueId(), 1, Integer::sum);
        showChestOpenDialogFrame(player, result, sessionId);
        player.playSound(player.getLocation(), result.type().revealSound, 1f, 1f);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline())
                return;
            if (chestOpenAnimationSessions.getOrDefault(player.getUniqueId(), -1) != sessionId)
                return;

            showChestOpenResultDialogFrame(player, result);
        }, 18L);
    }

    private void showChestOpenDialogFrame(Player player, TreasureOpenResult result, int sessionId) {
        if (!player.isOnline())
            return;
        if (chestOpenAnimationSessions.getOrDefault(player.getUniqueId(), -1) != sessionId)
            return;

        List<DialogBody> body = List.of(DialogBody.plainMessage(obfuscatedResultMessage(result), 500));
        ActionButton wait = ActionButton.builder(Component.empty())
                .width(1)
                .action(null)
                .build();

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("보물상자 오픈", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .canCloseWithEscape(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(List.of(wait), null, 1)));

        player.showDialog(dialog);
    }

    private void showChestOpenResultDialogFrame(Player player, TreasureOpenResult result) {
        if (!player.isOnline())
            return;

        chestOpenAnimationSessions.merge(player.getUniqueId(), 1, Integer::sum);

        List<DialogBody> body = List.of(DialogBody.plainMessage(resultMessage(result), 500));

        ActionButton close = ActionButton.builder(
                Component.text("닫기", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    Bukkit.getScheduler().runTask(plugin, () -> open(p, null));
                })))
                .width(180)
                .build();

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase
                        .builder(Component.text("보물상자 오픈 결과", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(List.of(close), null, 1)));

        player.showDialog(dialog);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.5f);
    }

    private Component obfuscatedResultMessage(TreasureOpenResult result) {
        return Component.text("????????????????", rewardColor(result.reward()))
                .decorate(TextDecoration.BOLD)
                .decorate(TextDecoration.OBFUSCATED);
    }

    private Component resultMessage(TreasureOpenResult result) {
        RewardEntry reward = result.reward();
        AppliedTreasureReward applied = result.appliedReward();
        if (applied == null || !applied.success()) {
            return Component.text("보상을 획득하지 못했습니다.", NamedTextColor.RED);
        }

        Component firstLine = switch (reward.kind) {
            case MONEY -> Component.text(formatComma(applied.amount()), NamedTextColor.YELLOW)
                    .decorate(TextDecoration.BOLD)
                    .append(Component.text("💰", NamedTextColor.YELLOW))
                    .append(Component.text(" 획득!", NamedTextColor.GREEN).decorate(TextDecoration.BOLD));
            case RESOURCE -> Component.text("강화전용 ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD)
                    .append(DedicatedEnhanceResource.sprite(reward.resource).decoration(TextDecoration.BOLD, false))
                    .append(Component.text(" x" + formatComma(applied.amount()), NamedTextColor.GREEN)
                            .decorate(TextDecoration.BOLD))
                    .append(Component.text(" 획득!", NamedTextColor.GREEN).decorate(TextDecoration.BOLD));
            case ENERGY -> standardRewardLine("에너지", applied.amount(), Component.text("⚡", NamedTextColor.GOLD));
            case ABILITY_POINT -> standardRewardLine("어빌리티포인트", applied.amount(),
                    Component.text("🥇", NamedTextColor.DARK_AQUA));
            case SKILL_TICKET -> standardRewardLine("스킬뽑기권", applied.amount(),
                    Component.text("📖", NamedTextColor.LIGHT_PURPLE));
            case PET_TICKET -> standardRewardLine("펫뽑기권", applied.amount(), Component.text("🐤", NamedTextColor.BLUE));
            case EXPERIENCE_ELIXIR -> Component.text("경험의 비약 " + reward.amount + "% ("
                    + reward.durationMinutes + "분) ", NamedTextColor.AQUA).decorate(TextDecoration.BOLD)
                    .append(itemSprite("item/experience_bottle"))
                    .append(Component.text(" x" + formatComma(applied.amount()), NamedTextColor.GREEN)
                            .decorate(TextDecoration.BOLD))
                    .append(Component.text(" 획득!", NamedTextColor.GREEN).decorate(TextDecoration.BOLD));
            case BLOCK -> Component.text(blockName(reward.material) + " x" + formatComma(applied.amount()),
                    NamedTextColor.WHITE).decorate(TextDecoration.BOLD)
                    .append(Component.text(" 획득!", NamedTextColor.GREEN).decorate(TextDecoration.BOLD));
        };

        Component balanceLine = balanceLine(result);
        return balanceLine == null ? firstLine : firstLine.append(Component.newline()).append(balanceLine);
    }

    private Component standardRewardLine(String label, long amount, Component icon) {
        return Component.text(label + " ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD)
                .append(Component.text("x" + formatComma(amount), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(icon)
                .append(Component.text(" 획득!", NamedTextColor.GREEN).decorate(TextDecoration.BOLD));
    }

    private Component balanceLine(TreasureOpenResult result) {
        AppliedTreasureReward applied = result.appliedReward();
        if (applied == null || applied.before() < 0L || applied.after() < 0L) {
            return null;
        }

        Component icon = balanceIcon(result.reward());
        return Component.text("보유량: ", NamedTextColor.GRAY)
                .append(Component.text(formatComma(applied.before()), NamedTextColor.WHITE))
                .append(icon)
                .append(Component.text(" -> ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(applied.after()), NamedTextColor.WHITE))
                .append(icon);
    }

    private Component balanceIcon(RewardEntry reward) {
        return switch (reward.kind) {
            case MONEY -> Component.text("💰", NamedTextColor.YELLOW);
            case RESOURCE -> DedicatedEnhanceResource.sprite(reward.resource).decoration(TextDecoration.BOLD, false);
            case ENERGY -> Component.text("⚡", NamedTextColor.GOLD);
            case ABILITY_POINT -> Component.text("🥇", NamedTextColor.DARK_AQUA);
            case SKILL_TICKET -> Component.text("📖", NamedTextColor.LIGHT_PURPLE);
            case PET_TICKET -> Component.text("🐤", NamedTextColor.BLUE);
            case EXPERIENCE_ELIXIR -> itemSprite("item/experience_bottle");
            case BLOCK -> Component.empty();
        };
    }

    private TextColor rewardColor(RewardEntry reward) {
        return switch (reward.kind) {
            case MONEY -> NamedTextColor.YELLOW;
            case RESOURCE, BLOCK -> NamedTextColor.WHITE;
            case ENERGY -> NamedTextColor.GOLD;
            case ABILITY_POINT -> NamedTextColor.DARK_AQUA;
            case SKILL_TICKET -> NamedTextColor.LIGHT_PURPLE;
            case PET_TICKET -> NamedTextColor.BLUE;
            case EXPERIENCE_ELIXIR -> NamedTextColor.AQUA;
        };
    }

    private ActionButton passButton(Player player) {
        PlayerState state = state(player);
        boolean active = state != null && hasPass(state);

        if (active) {
            return ActionButton
                    .builder(Component.text("보물상자 패스 적용중", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                    .tooltip(legacy(
                            "§a보물상자 패스 적용중\n§f상자 한도 2배 증가 / 상자 획득 2배 / 드랍률 2배\n§b보물거미 지역별 일일 발동 2배\n§7만료: §e"
                                    + passExpireText(state.getTreasurePassExpireAt())))
                    .width(150)
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (aud instanceof Player p)
                            open(p, "이미 보물상자 패스가 적용중입니다.");
                    })))
                    .build();
        }

        return ActionButton.builder(Component.text("보물상자 패스 구매", INDIGO).decorate(TextDecoration.BOLD))
                .tooltip(
                        legacy("§730일 동안 §f상자 한도 2배 증가 / 상자 획득 2배 / 상자 드랍률 2배\n§b보물거미 지역별 일일 발동 한도 2배\n§7가격: §a§l"
                                + formatComma(PASS_PRICE)
                                + CashPurchaseFormat.CASH_ICON))
                .width(150)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    Bukkit.getScheduler().runTask(plugin, () -> openPassConfirm(p));
                })))
                .build();
    }

    public boolean hasActivePass(Player player) {
        PlayerState state = state(player);
        return state != null && hasPass(state);
    }

    public long passPrice() {
        return PASS_PRICE;
    }

    public long passExpireAt(Player player) {
        PlayerState state = state(player);
        return state == null ? 0L : state.getTreasurePassExpireAt();
    }

    public String passExpireTextForCashShop(Player player) {
        return passExpireText(passExpireAt(player));
    }

    public void openPassPurchaseFromCashShop(Player player) {
        openPassConfirm(player);
    }

    private ActionButton treasureSpiderRecordButton(Player player) {
        return ActionButton.builder(Component.text("오늘의 보물 거미 기록", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .tooltip(Component.text("오늘 지역 종류별 보물 거미 발동 기록을 확인합니다.", NamedTextColor.GRAY))
                .width(150)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    Bukkit.getScheduler().runTask(plugin, () -> openTreasureSpiderRecords(p));
                })))
                .build();
    }

    private void openTreasureSpiderRecords(Player player) {
        Component records = treasureSpiderRecordBody(player);

        ActionButton back = ActionButton.builder(Component.text("돌아가기", NamedTextColor.GRAY))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player p)
                        open(p, null);
                })))
                .build();

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase
                        .builder(Component.text("오늘의 보물 거미 기록", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .body(List.of(DialogBody.plainMessage(records, 520)))
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(List.of(passButton(player), back), back, 2)));

        player.showDialog(dialog);
    }

    private Component treasureSpiderRecordBody(Player player) {
        Component body = Component.text("보물거미 이벤트 기록 ", NamedTextColor.GOLD).decorate(TextDecoration.BOLD)
                .append(treasureSpiderRewardInfo());
        if (plugin.getVanillaTreasureSpiderManager() == null) {
            return body.append(Component.newline())
                    .append(Component.text("기록을 불러올 수 없습니다.", NamedTextColor.RED));
        }

        for (VanillaTreasureSpiderManager.TreasureSpiderRecord record : plugin.getVanillaTreasureSpiderManager()
                .todayRecords(player)) {
            body = body.append(Component.newline())
                    .append(Component.text(record.displayName() + " ", NamedTextColor.WHITE));
            if (record.claimed() >= record.limit()) {
                body = body.append(Component.text("Get!!", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD));
            } else {
                NamedTextColor countColor = record.claimed() <= 0 ? NamedTextColor.DARK_GRAY : NamedTextColor.GRAY;
                body = body.append(Component.text("(" + record.claimed() + "/" + record.limit() + ")", countColor));
            }
        }
        return body;
    }

    private Component treasureSpiderRewardInfo() {
        Component info = legacy("""
                §6§l보물거미 보상정보

                §4누군가 열어본 상자에선 거미가 나오지 않습니다.

                §f노말 거미 §7- §f80% §7(지도 보물: §f0%§7)
                §b레어 거미 §7- §b19.5% §7(지도 보물: §b70%§7)
                §c유니크 거미 §7- §c0.5% §7(지도 보물: §c30%§7)

                §7§l[§f§l노말 거미§7§l]
                §e골드 §f50§7(10골드 x5) §7(33.3%)
                §e골드 §f100§7(10골드 x10) §7(33.3%)
                §e골드 §f500§7(50골드 x10) §7(33.3%)

                §7§l[§b§l레어 거미§7§l]
                §e골드 §f1,500§7(150골드 x10) §7(47%)
                §b강화전용 자원 §f3개 x3§7(16.7%) §fx6§7(16.7%) §fx10§7(16.7%)
                """)
                .append(itemSprite("item/experience_bottle"))
                .append(legacy("""
                 §b경험의 비약 30% (10분)§7(3%)

                §7§l[§c§l유니크 거미§7§l]
                §3AP §f3x5§7(8.3%), §f4x7§7(8.3%), §f5x10§7(8.3%)
                §d스킬뽑기권 §fx1§7(12.5%) §fx2§7(10%) §fx3§7(1.5%)
                §9펫뽑기권 §fx1§7(12.5%) §fx2§7(10%) §fx3§7(1.5%)
                §6에너지 §fx2§7(12.5%) §fx3§7(10%) §fx5§7(2.5%)
                """))
                .append(itemSprite("item/experience_bottle"))
                .append(legacy("""
                 §b경험의 비약 100% (10분)§7(2%)

                §7확률은 소수점 한 자리까지 표기
                """));
        return Component.text("[보상정보]", NamedTextColor.AQUA).decorate(TextDecoration.BOLD)
                .hoverEvent(HoverEvent.showText(info));
    }

    private void openPassConfirm(Player player) {
        PlayerState state = state(player);
        if (state == null) {
            open(player, "플레이어 정보를 불러올 수 없습니다.");
            return;
        }

        if (hasPass(state)) {
            open(player, "이미 보물상자 패스가 적용중입니다.");
            return;
        }

        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        if (pim == null) {
            open(player, "플레이어 정보를 불러올 수 없습니다.");
            return;
        }

        long have = pim.getCash(player);
        long expireAt = System.currentTimeMillis() + PASS_DURATION_MILLIS;
        Component confirmBody = CashPurchaseFormat.legacy("§7상품설명:\n보물상자 패스\n\n"
                + "§d보물상자 패스 " + passExpireText(expireAt) + " 까지\n"
                + "§e평일 한도: 일반 " + limitPreview(ChestType.NORMAL, false, false) + "개 -> "
                + limitPreview(ChestType.NORMAL, false, true)
                + "개 / 고급 " + limitPreview(ChestType.ADVANCED, false, false) + "개 -> "
                + limitPreview(ChestType.ADVANCED, false, true) + "개\n"
                + "§e주말 한도: 일반 " + limitPreview(ChestType.NORMAL, true, false) + "개 -> "
                + limitPreview(ChestType.NORMAL, true, true)
                + "개 / 고급 " + limitPreview(ChestType.ADVANCED, true, false) + "개 -> "
                + limitPreview(ChestType.ADVANCED, true, true) + "개\n"
                + "§b상자 획득시 2배로 획득\n"
                + "§b보물거미 지역별 일일 발동 한도 2배\n"
                + "§b드랍률 2배 적용: 일반 " + formatChance(NORMAL_DROP_CHANCE) + "% -> "
                + formatChance(NORMAL_DROP_CHANCE * PASS_DROP_CHANCE_MULTIPLIER)
                + "% / 고급 " + formatChance(ADVANCED_DROP_CHANCE) + "% -> "
                + formatChance(ADVANCED_DROP_CHANCE * PASS_DROP_CHANCE_MULTIPLIER) + "%\n"
                + CashPurchaseFormat.cashInfo(have, PASS_PRICE, "구매", "되고 보물상자 패스가 적용됩니다."));

        ActionButton buy = ActionButton.builder(CashPurchaseFormat.legacy(have >= PASS_PRICE
                ? CashPurchaseFormat.buyLabel(PASS_PRICE)
                : CashPurchaseFormat.notEnoughLabel(PASS_PRICE)))
                .width(150)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    Bukkit.getScheduler().runTask(plugin, () -> buyPass(p));
                })))
                .build();

        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player p)
                        open(p, null);
                })))
                .build();

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase
                        .builder(Component.text("보물상자 패스 구매", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .body(List.of(DialogBody.plainMessage(confirmBody, 520)))
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(List.of(buy, cancel), cancel, 2)));

        player.showDialog(dialog);
    }

    private void buyPass(Player player) {
        PlayerState state = state(player);
        if (state == null) {
            open(player, "플레이어 정보를 불러올 수 없습니다.");
            return;
        }

        if (hasPass(state)) {
            open(player, "이미 보물상자 패스가 적용중입니다.");
            return;
        }

        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        if (pim == null || !pim.takeCash(player, PASS_PRICE, "보물상자 패스")) {
            open(player, "캐시가 부족합니다.");
            return;
        }

        state.setTreasurePassExpireAt(System.currentTimeMillis() + PASS_DURATION_MILLIS);
        save(player, state);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.9f, 1.2f);
        open(player, "보물상자 패스를 구매했습니다.");
    }

    private Component treasureEventInfo(PlayerState state) {
        String passLine = hasPass(state)
                ? "§a현재 패스 적용중: 일반 " + formatChance(NORMAL_DROP_CHANCE * PASS_DROP_CHANCE_MULTIPLIER)
                        + "% / 고급 " + formatChance(ADVANCED_DROP_CHANCE * PASS_DROP_CHANCE_MULTIPLIER) + "%"
                : "§b패스 구매시 드랍률 2배: 일반 " + formatChance(NORMAL_DROP_CHANCE * PASS_DROP_CHANCE_MULTIPLIER)
                        + "% / 고급 " + formatChance(ADVANCED_DROP_CHANCE * PASS_DROP_CHANCE_MULTIPLIER) + "%";
        return legacy("§6§l보물상자 이벤트\n"
                + "§7레벨 범위 적대적 몬스터 처치 시 일정 확률로 보물상자 드랍")
                .hoverEvent(HoverEvent.showText(legacy("§f드랍 확률\n"
                        + "§7일반 보물상자: §a" + formatChance(NORMAL_DROP_CHANCE) + "%\n"
                        + "§7고급 보물상자: §d" + formatChance(ADVANCED_DROP_CHANCE) + "%\n"
                        + "§8각각 독립적으로 계산됩니다.\n"
                        + passLine)));
    }

    private Component chestStatusLine(PlayerState state, ChestType type) {
        int stored = type.stored(state);
        int acquired = type.dailyAcquired(state);
        int limit = limit(state, type);
        return legacy(type.statusColor + type.displayName + ": §f§l" + formatComma(stored) + "개"
                + " §7[ 일일 한도: §e§l" + acquired + " §7/ §f" + limit + " §7]"
                + limitBonusText(state, type));
    }

    private String limitBonusText(PlayerState state, ChestType type) {
        boolean weekend = isWeekendToday();
        boolean pass = hasPass(state);
        if (!weekend && !pass)
            return "";

        int baseLimit = calculateLimit(type, false, false);
        int weekendLimit = calculateLimit(type, weekend, false);
        int finalLimit = calculateLimit(type, weekend, pass);

        List<String> parts = new ArrayList<>();
        int weekendBonus = weekendLimit - baseLimit;
        if (weekend && weekendBonus > 0) {
            parts.add("주말 +" + weekendBonus + "개");
        }

        int passBonus = finalLimit - weekendLimit;
        if (pass && passBonus > 0) {
            parts.add("패스 +" + passBonus + "개");
        }

        if (parts.isEmpty())
            return "";
        return " §8(" + String.join("/", parts) + " 적용중)";
    }

    private boolean canReceiveChest(Player player, ChestType type) {
        PlayerState state = state(player);
        if (state == null)
            return false;
        boolean changed = resetDailyIfNeeded(state);
        boolean can = remainingToday(state, type) > 0;
        if (changed)
            save(player, state);
        return can;
    }

    private UUID findRewardOwner(MonsterInstance inst, MonsterStats stats) {
        double threshold = stats.getMaxHp() * DAMAGE_THRESHOLD;
        UUID topOwner = null;
        double topDamage = -1.0;

        for (Map.Entry<UUID, Double> entry : inst.getDamageByPlayer().entrySet()) {
            UUID uuid = entry.getKey();
            PlayerState state = plugin.getPlayerStateManager().getState(uuid);
            if (state == null)
                continue;
            if (!MonsterLevelRange.isWithin(state, stats))
                continue;

            double damage = entry.getValue() == null ? 0.0 : entry.getValue();
            if (damage < threshold)
                continue;

            if (damage > topDamage) {
                topDamage = damage;
                topOwner = uuid;
            }
        }

        return topOwner;
    }

    private boolean isFullExpHostileMonster(Entity entity, MonsterStats stats) {
        if (stats != null && stats.isBoss())
            return true;
        if (entity instanceof Monster || entity instanceof IronGolem)
            return true;
        return entity instanceof Hoglin || entity instanceof Zoglin;
    }

    private void dropChest(Location location, UUID ownerUuid, ChestType type) {
        if (location == null || ownerUuid == null || type == null)
            return;

        World world = location.getWorld();
        if (world == null)
            return;

        ItemStack stack = new ItemStack(type.material, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(treasureTypeKey, PersistentDataType.STRING, type.id);
        pdc.set(treasureDropIdKey, PersistentDataType.STRING, UUID.randomUUID().toString());

        meta.displayName(legacy(type.itemName));
        stack.setItemMeta(meta);

        Item itemEntity = world.dropItemNaturally(location, stack);
        itemEntity.setPickupDelay(10);
        itemEntity.setGlowing(true);

        // 0 = 영구 소유권
        ownedDropUtil.applyOwner(itemEntity, ownerUuid, 0);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (itemEntity.isValid() && !itemEntity.isDead()) {
                ownedDropUtil.removeOwnerText(itemEntity);
                itemEntity.remove();
            }
        }, REWARD_PROTECT_MILLIS / 50L);
    }

    private void dropDedicatedReward(Location location, UUID ownerUuid, EnhanceInfo.Res resource, int amount) {
        if (location == null || ownerUuid == null || resource == null || amount <= 0)
            return;

        ItemStack stack = new ItemStack(DedicatedEnhanceResource.material(resource), 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(dedicatedRewardKindKey, PersistentDataType.STRING, "RESOURCE");
        pdc.set(dedicatedRewardResourceKey, PersistentDataType.STRING, resource.name());
        pdc.set(dedicatedRewardAmountKey, PersistentDataType.INTEGER, amount);

        meta.displayName(legacy("§b강화 전용 " + resource.matKo + " §fx" + formatComma(amount)));
        stack.setItemMeta(meta);

        dropOwnedRewardItem(location, ownerUuid, stack);
    }

    private void dropAbilityPointReward(Location location, UUID ownerUuid, int amount) {
        if (location == null || ownerUuid == null || amount <= 0)
            return;

        ItemStack stack = new ItemStack(Material.NETHER_STAR, 1);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(dedicatedRewardKindKey, PersistentDataType.STRING, "ABILITY_POINT");
        pdc.set(dedicatedRewardAmountKey, PersistentDataType.INTEGER, amount);

        meta.displayName(legacy("§3어빌리티 포인트 §fx" + formatComma(amount)));
        stack.setItemMeta(meta);

        dropOwnedRewardItem(location, ownerUuid, stack);
    }

    private int rollAbilityPointDropAmount(ThreadLocalRandom random) {
        double roll = random.nextDouble(100.0);
        if (roll < 50.0)
            return 1;
        if (roll < 85.0)
            return 2;
        if (roll < 97.0)
            return 3;
        if (roll < 99.0)
            return 4;
        return 5;
    }

    private void dropOwnedRewardItem(Location location, UUID ownerUuid, ItemStack stack) {
        if (location == null || ownerUuid == null || stack == null)
            return;

        World world = location.getWorld();
        if (world == null)
            return;

        Item itemEntity = world.dropItemNaturally(location, stack);
        itemEntity.setPickupDelay(10);
        itemEntity.setGlowing(true);

        // 0 = 영구 소유권
        ownedDropUtil.applyOwner(itemEntity, ownerUuid, 0);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (itemEntity.isValid() && !itemEntity.isDead()) {
                ownedDropUtil.removeOwnerText(itemEntity);
                itemEntity.remove();
            }
        }, REWARD_PROTECT_MILLIS / 50L);
    }

    private EnhanceInfo.Res parseResource(String name) {
        if (name == null || name.isBlank())
            return null;
        try {
            return EnhanceInfo.Res.valueOf(name);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private boolean resetDailyIfNeeded(PlayerState state) {
        String today = LocalDate.now(KST).format(DATE_FMT);
        if (today.equals(state.getTreasureDailyDate()))
            return false;

        state.setTreasureDailyDate(today);
        state.setTreasureNormalDailyAcquired(0);
        state.setTreasureAdvancedDailyAcquired(0);
        return true;
    }

    private int remainingToday(PlayerState state, ChestType type) {
        return Math.max(0, limit(state, type) - type.dailyAcquired(state));
    }

    private int limit(PlayerState state, ChestType type) {
        return calculateLimit(type, isWeekendToday(), hasPass(state));
    }

    private boolean hasPass(PlayerState state) {
        return state != null && state.getTreasurePassExpireAt() > System.currentTimeMillis();
    }

    private boolean hasPass(UUID uuid) {
        if (uuid == null || plugin.getPlayerStateManager() == null)
            return false;
        return hasPass(plugin.getPlayerStateManager().getState(uuid));
    }

    private int limitPreview(ChestType type, boolean weekend, boolean pass) {
        return calculateLimit(type, weekend, pass);
    }

    private int calculateLimit(ChestType type, boolean weekend, boolean pass) {
        double limit = weekend && type == ChestType.ADVANCED
                ? ADVANCED_WEEKEND_DAILY_LIMIT
                : baseDailyLimit(type);
        if (weekend && type != ChestType.ADVANCED)
            limit *= WEEKEND_LIMIT_MULTIPLIER;
        if (pass)
            limit *= PASS_LIMIT_MULTIPLIER;
        return Math.max(0, (int) Math.ceil(limit));
    }

    private int baseDailyLimit(ChestType type) {
        return type == ChestType.NORMAL ? NORMAL_DAILY_LIMIT : ADVANCED_DAILY_LIMIT;
    }

    private boolean isWeekendToday() {
        int day = LocalDate.now(KST).getDayOfWeek().getValue();
        return day >= 6;
    }

    private void playPickupSound(Player player, ChestType type) {
        if (type == ChestType.ADVANCED) {
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.7f, 1.2f);
            player.playSound(player.getLocation(), Sound.BLOCK_ENDER_CHEST_OPEN, 0.7f, 1.5f);
            return;
        }

        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.8f, 1.4f);
        player.playSound(player.getLocation(), Sound.BLOCK_CHEST_OPEN, 0.45f, 1.6f);
    }

    private void warnChestLimit(Player player, ChestType type) {
        if (player == null || type == null)
            return;

        String key = player.getUniqueId() + ":" + type.id;
        long now = System.currentTimeMillis();
        long last = limitWarnCooldown.getOrDefault(key, 0L);
        if (now - last < 3_000L)
            return;

        limitWarnCooldown.put(key, now);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.8f);
        player.sendMessage("§c오늘 " + type.displayName + " 획득 한도가 가득 찼습니다.");
    }

    private AppliedTreasureReward applyReward(Player player, ChestType type, RewardEntry reward, int multiplier) {
        int amount = reward.amount * multiplier;
        PlayerInfoManager pim = plugin.getPlayerInfoManager();

        return switch (reward.kind) {
            case MONEY -> {
                long rewardAmount = reward.money * multiplier;
                long before = pim == null ? 0L : pim.getMoney(player);
                boolean success = pim != null && pim.addMoney(player, rewardAmount);
                long after = pim == null ? before : pim.getMoney(player);
                yield new AppliedTreasureReward(success, rewardAmount, before, after);
            }
            case RESOURCE -> giveDedicatedResource(player, reward.resource, amount);
            case BLOCK -> {
                giveItem(player, reward.material, amount);
                yield new AppliedTreasureReward(true, amount, -1L, -1L);
            }
            case ENERGY -> {
                long before = pim == null ? 0L : pim.getEnergyPoints(player);
                boolean success = pim != null && pim.addEnergyPoints(player, amount);
                long after = pim == null ? before : pim.getEnergyPoints(player);
                yield new AppliedTreasureReward(success, amount, before, after);
            }
            case SKILL_TICKET -> {
                long before = pim == null ? 0L : pim.getSkillDrawTickets(player);
                boolean success = pim != null && pim.addSkillDrawTickets(player, amount);
                long after = pim == null ? before : pim.getSkillDrawTickets(player);
                yield new AppliedTreasureReward(success, amount, before, after);
            }
            case PET_TICKET -> {
                long before = pim == null ? 0L : pim.getPetDrawTickets(player);
                boolean success = pim != null && pim.addPetDrawTickets(player, amount);
                long after = pim == null ? before : pim.getPetDrawTickets(player);
                yield new AppliedTreasureReward(success, amount, before, after);
            }
            case ABILITY_POINT -> {
                long before = pim == null ? 0L : pim.getAbilityPoints(player);
                boolean success = pim != null && pim.addAbilityPoints(player, amount);
                long after = pim == null ? before : pim.getAbilityPoints(player);
                yield new AppliedTreasureReward(success, amount, before, after);
            }
            case EXPERIENCE_ELIXIR -> {
                BuffManager buffManager = plugin.getPlayerStateManager() == null
                        ? null
                        : plugin.getPlayerStateManager().getBuffManager();
                boolean success = buffManager != null && buffManager.giveExperienceElixir(
                        player.getUniqueId(), reward.amount, reward.durationMinutes, multiplier);
                yield new AppliedTreasureReward(success, multiplier, -1L, -1L);
            }
        };
    }

    private AppliedTreasureReward giveDedicatedResource(Player player, EnhanceInfo.Res resource, int amount) {
        if (player == null || resource == null || amount <= 0)
            return new AppliedTreasureReward(false, amount, 0L, 0L);

        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        PlayerState state = state(player);
        if (pim == null || state == null)
            return new AppliedTreasureReward(false, amount, 0L, 0L);

        int before = DedicatedEnhanceResource.get(state, resource);
        if (!pim.addDedicatedEnhanceResource(player, resource, amount)) {
            player.sendMessage("§c강화 전용 자원 보유 한도를 초과하여 획득하지 못했습니다.");
            return new AppliedTreasureReward(false, amount, before, before);
        }

        int after = DedicatedEnhanceResource.get(state, resource);
        return new AppliedTreasureReward(true, amount, before, after);
    }

    private Component treasureResourceMessage(ChestType type, EnhanceInfo.Res res, int amount, int before, int after) {
        Component sprite = DedicatedEnhanceResource.sprite(res).decoration(TextDecoration.BOLD, false);
        return treasurePrefix(type)
                .append(Component.text("강화 전용 자원 ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text("(", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                .append(sprite)
                .append(Component.text(") ", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                .append(Component.text(formatComma(amount), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(Component.text("개를 받았습니다. ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                .append(Component.text("(보유량: ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(before), NamedTextColor.WHITE))
                .append(sprite)
                .append(Component.text(" → ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(after), NamedTextColor.WHITE))
                .append(sprite)
                .append(Component.text(")", NamedTextColor.GRAY));
    }

    private Component treasurePrefix(ChestType type) {
        return Component.text("[", NamedTextColor.WHITE)
                .append(Component.text(type.displayName, type.buttonColor).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false));
    }

    private void giveItem(Player player, Material material, int amount) {
        if (player == null || material == null || amount <= 0)
            return;

        int max = Math.max(1, material.getMaxStackSize());
        int remaining = amount;
        while (remaining > 0) {
            int give = Math.min(max, remaining);
            ItemStack stack = new ItemStack(material, give);
            HashMap<Integer, ItemStack> leftovers = player.getInventory().addItem(stack);
            for (ItemStack leftover : leftovers.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
            remaining -= give;
        }
    }

    private RewardEntry roll(List<RewardEntry> rewards, PlayerState state, ChestType chestType) {
        double total = 0.0;
        double boostedEligibleTotal = 0.0;
        for (RewardEntry reward : rewards) {
            total += reward.chance;
            if (isLuckEligible(reward, chestType)) {
                boostedEligibleTotal += reward.chance * LuckUtil.multiplier(state);
            }
        }

        double value = ThreadLocalRandom.current().nextDouble(total);
        double cursor = 0.0;
        for (RewardEntry reward : rewards) {
            if (!isLuckEligible(reward, chestType))
                continue;
            cursor += reward.chance * LuckUtil.multiplier(state);
            if (value < cursor)
                return reward;
        }

        // 행운 대상 보상 미당첨 시 대상 보상을 제외한 기존 비율대로 다시 추첨한다.
        double fallbackTotal = total - rewards.stream()
                .filter(reward -> isLuckEligible(reward, chestType))
                .mapToDouble(reward -> reward.chance)
                .sum();
        if (fallbackTotal <= 0.0 || boostedEligibleTotal >= total)
            return rewards.get(rewards.size() - 1);
        double fallbackValue = ThreadLocalRandom.current().nextDouble(fallbackTotal);
        cursor = 0.0;
        for (RewardEntry reward : rewards) {
            if (isLuckEligible(reward, chestType))
                continue;
            cursor += reward.chance;
            if (fallbackValue < cursor)
                return reward;
        }
        return rewards.stream()
                .filter(reward -> !isLuckEligible(reward, chestType))
                .reduce((first, second) -> second)
                .orElse(rewards.get(rewards.size() - 1));
    }

    private boolean isLuckEligible(RewardEntry reward, ChestType chestType) {
        if (reward == null || chestType == null)
            return false;
        if (chestType == ChestType.NORMAL) {
            return reward.kind == RewardKind.ENERGY || reward.kind == RewardKind.EXPERIENCE_ELIXIR;
        }
        return reward.kind == RewardKind.ENERGY
                || reward.kind == RewardKind.SKILL_TICKET
                || reward.kind == RewardKind.PET_TICKET
                || reward.kind == RewardKind.EXPERIENCE_ELIXIR;
    }

    private List<RewardEntry> buildNormalRewards() {
        List<RewardEntry> rewards = new ArrayList<>();
        rewards.add(RewardEntry.money(100, 15.0));
        rewards.add(RewardEntry.money(150, 9.0));
        rewards.add(RewardEntry.money(300, 5.1));
        rewards.add(RewardEntry.abilityPoint(1, 0.3));
        rewards.add(RewardEntry.abilityPoint(2, 0.3));
        rewards.add(RewardEntry.abilityPoint(3, 0.3));

        for (EnhanceInfo.Res resource : NORMAL_RESOURCES) {
            for (int amount : NORMAL_RESOURCE_AMOUNTS) {
                rewards.add(RewardEntry.resource(resource, amount, 2.0));
            }
        }

        rewards.add(RewardEntry.energy(1, 1.0));
        rewards.add(RewardEntry.experienceElixir(30, 10, 1.0));
        return rewards;
    }

    private List<RewardEntry> buildAdvancedRewards() {
        List<RewardEntry> rewards = new ArrayList<>();
        rewards.add(RewardEntry.money(500, 20.0));
        rewards.add(RewardEntry.money(1000, 10.0));
        rewards.add(RewardEntry.money(2000, 4.0));

        addAdvancedResourceRewards(rewards, EnhanceInfo.Res.COPPER, 40.0 * 0.35 / 3.0);
        addAdvancedResourceRewards(rewards, EnhanceInfo.Res.IRON, 40.0 * 0.25 / 3.0);
        addAdvancedResourceRewards(rewards, EnhanceInfo.Res.GOLD, 40.0 * 0.25 / 3.0);
        addAdvancedResourceRewards(rewards, EnhanceInfo.Res.DIAMOND, 40.0 * 0.10 / 3.0);
        addAdvancedResourceRewards(rewards, EnhanceInfo.Res.NETHER, 40.0 * 0.05 / 3.0);

        rewards.add(RewardEntry.energy(1, 4.0));
        rewards.add(RewardEntry.energy(2, 3.0));
        rewards.add(RewardEntry.energy(3, 2.0));
        rewards.add(RewardEntry.energy(5, 1.0));
        rewards.add(RewardEntry.abilityPoint(10, 5.0));

        rewards.add(RewardEntry.skillTicket(1, 2.5));
        rewards.add(RewardEntry.skillTicket(2, 1.5));
        rewards.add(RewardEntry.skillTicket(3, 0.5));

        rewards.add(RewardEntry.petTicket(1, 2.5));
        rewards.add(RewardEntry.petTicket(2, 1.5));
        rewards.add(RewardEntry.petTicket(3, 0.5));
        rewards.add(RewardEntry.experienceElixir(50, 10, 1.5));
        rewards.add(RewardEntry.experienceElixir(100, 10, 0.5));
        return rewards;
    }

    private void addAdvancedResourceRewards(List<RewardEntry> rewards, EnhanceInfo.Res resource, double chanceEach) {
        for (int amount : ADVANCED_RESOURCE_AMOUNTS) {
            rewards.add(RewardEntry.resource(resource, amount, chanceEach));
        }
    }

    private Component normalTooltip(int consume, int multiplier) {
        Component tooltip = legacy("§e일반 보물상자 " + consume + "개 소모\n\n§f보상 (아래 중 1):\n")
                .append(legacy("§6" + (100L * multiplier) + "💰§7(15%), §6"
                        + (150L * multiplier) + "💰§7(9%), §6"
                        + (300L * multiplier) + "💰§7(5.1%)\n"))
                .append(legacy("§3" + (1L * multiplier) + "🥇§7(0.3%), §3"
                        + (2L * multiplier) + "🥇§7(0.3%), §3"
                        + (3L * multiplier) + "🥇§7(0.3%)"));
        tooltip = tooltip.append(Component.text("\n§f§l자원:§7(각 개수 별 2%):"));
        for (EnhanceInfo.Res resource : NORMAL_RESOURCES) {
            tooltip = tooltip
                    // .append(Component.text(resource.ko + "§7(개수 별 2%):",
                    // resource.color).decorate(TextDecoration.BOLD))
                    .append(Component.newline())
                    .append(spriteQuantityOptionsWithoutChance(
                            resSprite(resource),
                            resource.color,
                            multiplier,
                            NORMAL_RESOURCE_AMOUNTS));
        }

        return tooltip.append(Component.newline())
                .append(legacy("§6에너지⚡ x" + multiplier + "§7(1%)\n"))
                .append(itemSprite("item/experience_bottle"))
                .append(legacy("§b 경험의 비약 30% (10분) x" + multiplier + "§7(1%)"));
    }

    private Component advancedTooltip(int consume, int multiplier) {
        Component tooltip = legacy("§d고급 보물상자 " + consume + "개 소모\n\n§f보상(아래 중 1):\n")
                .append(legacy("§6" + (500L * multiplier) + "💰§7(20%), §6"
                        + (1000L * multiplier) + "💰§7(10%), §6"
                        + (2000L * multiplier) + "💰§7(4%)"));

        tooltip = tooltip.append(Component.newline())
                .append(resourceTooltipLine(EnhanceInfo.Res.COPPER, multiplier, 40.0 * 0.35 / 3.0))
                .append(Component.newline())
                .append(resourceTooltipLine(EnhanceInfo.Res.IRON, multiplier, 40.0 * 0.25 / 3.0))
                .append(Component.newline())
                .append(resourceTooltipLine(EnhanceInfo.Res.GOLD, multiplier, 40.0 * 0.25 / 3.0))
                .append(Component.newline())
                .append(resourceTooltipLine(EnhanceInfo.Res.DIAMOND, multiplier, 40.0 * 0.10 / 3.0))
                .append(Component.newline())
                .append(resourceTooltipLine(EnhanceInfo.Res.NETHER, multiplier,
                        40.0 * 0.05 / 3.0));

        return tooltip.append(Component.newline())
                .append(legacy("§6에너지⚡ x" + (1 * multiplier) + "§7(4%), §6"
                        + "x" + (2 * multiplier) + "§7(3%), §6"
                        + "x" + (3 * multiplier) + "§7(2%), §6"
                        + "x" + (5 * multiplier) + "§7(1%)\n"))
                .append(legacy("§3어빌리티 포인트🥇 x" + (10 * multiplier) + "§7(5%)\n"))
                .append(legacy("§d스킬 뽑기권📖 x" + (1 * multiplier) + "§7(2.5%), §d"
                        + "x" + (2 * multiplier) + "§7(1.5%), §d"
                        + "x" + (3 * multiplier) + "§7(0.5%)\n"))
                .append(legacy("§9펫 뽑기권🐤 x" + (1 * multiplier) + "§7(2.5%), §9"
                        + "x" + (2 * multiplier) + "§7(1.5%), §9"
                        + "x" + (3 * multiplier) + "§7(0.5%)\n"))
                .append(itemSprite("item/experience_bottle"))
                .append(legacy("§b 경험의 비약 50% (10분) x" + multiplier + "§7(1.5%), "))
                .append(itemSprite("item/experience_bottle"))
                .append(legacy("§b 100% (10분) x" + multiplier + "§7(0.5%)"));
    }

    private Component blockTooltipLine(Material material, NamedTextColor color, int multiplier, double chance) {
        return spriteQuantityOptions(
                Component.empty(),
                materialSprite(material),
                color,
                multiplier,
                new int[] { 1, 2, 3 },
                chance);
    }

    private Component resourceTooltipLine(EnhanceInfo.Res resource, int multiplier, double chance) {
        return spriteQuantityOptions(
                Component.empty(),
                resSprite(resource),
                resource.color,
                multiplier,
                ADVANCED_RESOURCE_AMOUNTS,
                chance);
    }

    private Component spriteQuantityOptions(Component prefix, Component sprite, TextColor color, int multiplier,
            int[] amounts, double chance) {
        Component line = prefix;
        for (int i = 0; i < amounts.length; i++) {
            if (i > 0) {
                line = line.append(Component.text(", ", NamedTextColor.WHITE));
            }
            line = line.append(sprite)
                    .append(Component.text("x" + ((long) amounts[i] * multiplier), color).decorate(TextDecoration.BOLD))
                    .append(Component.text("(" + formatChance(chance) + "%)", NamedTextColor.GRAY));
        }
        return line;
    }

    private Component spriteQuantityOptionsWithoutChance(Component sprite, TextColor color, int multiplier,
            int[] amounts) {
        Component line = Component.empty();
        for (int i = 0; i < amounts.length; i++) {
            if (i > 0) {
                line = line.append(Component.text(", ", NamedTextColor.WHITE));
            }
            line = line.append(sprite)
                    .append(Component.text("x" + ((long) amounts[i] * multiplier), color)
                            .decorate(TextDecoration.BOLD));
        }
        return line;
    }

    private Component atlasSprite(String atlas, String spritePath) {
        return Component.object(ObjectContents.sprite(
                Key.key("minecraft", atlas),
                Key.key("minecraft", spritePath))).color(NamedTextColor.WHITE);
    }

    private Component blockSprite(String spritePath) {
        return atlasSprite("blocks", spritePath);
    }

    private Component itemSprite(String spritePath) {
        return atlasSprite("items", spritePath);
    }

    private Component resSprite(EnhanceInfo.Res resource) {
        return switch (resource) {
            case WOOD -> blockSprite("block/oak_log");
            case STONE -> blockSprite("block/smooth_stone");
            case COPPER -> itemSprite("item/copper_ingot");
            case IRON -> itemSprite("item/iron_ingot");
            case GOLD -> itemSprite("item/gold_ingot");
            case DIAMOND -> itemSprite("item/diamond");
            case NETHER -> itemSprite("item/netherite_ingot");
            case LEATHER -> itemSprite("item/leather");
        };
    }

    private Component materialSprite(Material material) {
        return switch (material) {
            case COPPER_BLOCK -> blockSprite("block/copper_block");
            case IRON_BLOCK -> blockSprite("block/iron_block");
            case GOLD_BLOCK -> blockSprite("block/gold_block");
            case DIAMOND_BLOCK -> blockSprite("block/diamond_block");
            case NETHERITE_BLOCK -> blockSprite("block/netherite_block");
            default -> itemSprite("item/" + material.name().toLowerCase(Locale.ROOT));
        };
    }

    private String rewardName(RewardEntry reward, int multiplier) {
        return switch (reward.kind) {
            case MONEY -> formatComma(reward.money * multiplier) + "💰";
            case RESOURCE -> "강화전용 " + reward.resource.matKo + " x" + formatComma((long) reward.amount * multiplier);
            case BLOCK -> blockName(reward.material) + " x" + formatComma((long) reward.amount * multiplier);
            case ENERGY -> "에너지⚡ x" + formatComma((long) reward.amount * multiplier);
            case SKILL_TICKET -> "스킬 뽑기권📖 x" + formatComma((long) reward.amount * multiplier);
            case PET_TICKET -> "펫 뽑기권🐤 x" + formatComma((long) reward.amount * multiplier);
            case ABILITY_POINT -> "어빌리티 포인트🥇 x" + formatComma((long) reward.amount * multiplier);
            case EXPERIENCE_ELIXIR -> "경험의 비약 " + reward.amount + "% (" + reward.durationMinutes
                    + "분) x" + formatComma(multiplier);
        };
    }

    private String blockName(Material material) {
        return switch (material) {
            case COPPER_BLOCK -> "구리 블록";
            case IRON_BLOCK -> "철 블록";
            case GOLD_BLOCK -> "금 블록";
            case DIAMOND_BLOCK -> "다이아 블록";
            case NETHERITE_BLOCK -> "네더라이트 블록";
            default -> material.name();
        };
    }

    private Material materialOf(EnhanceInfo.Res resource) {
        return switch (resource) {
            case LEATHER -> Material.LEATHER;
            case WOOD -> Material.OAK_LOG;
            case STONE -> Material.SMOOTH_STONE;
            case COPPER -> Material.COPPER_INGOT;
            case IRON -> Material.IRON_INGOT;
            case GOLD -> Material.GOLD_INGOT;
            case DIAMOND -> Material.DIAMOND;
            case NETHER -> Material.NETHERITE_INGOT;
        };
    }

    private ActionButton spacerButton() {
        return ActionButton.builder(Component.text(" "))
                .width(1)
                .build();
    }

    private PlayerState state(Player player) {
        if (player == null || plugin.getPlayerStateManager() == null)
            return null;
        return plugin.getPlayerStateManager().getState(player.getUniqueId());
    }

    private void save(Player player, PlayerState state) {
        if (player == null || state == null || plugin.getPlayerStateManager() == null)
            return;
        plugin.getPlayerStateManager().getYmlManager().save(player, state);
    }

    private String passExpireText(long expireAt) {
        return PASS_FMT.format(Instant.ofEpochMilli(expireAt));
    }

    private Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }

    private String formatComma(long value) {
        return String.format(Locale.KOREA, "%,d", value);
    }

    private String formatChance(double chance) {
        if (Math.abs(chance - Math.rint(chance)) < 0.0001) {
            return String.format(Locale.US, "%.0f", chance);
        }
        if (Math.abs(chance * 10.0 - Math.rint(chance * 10.0)) < 0.0001) {
            return String.format(Locale.US, "%.1f", chance);
        }
        return String.format(Locale.US, "%.2f", chance);
    }

    private enum ChestType {
        NORMAL(
                "normal",
                "일반 보물상자",
                "§6§l일반 보물상자",
                Material.CHEST,
                NamedTextColor.GOLD,
                "§e",
                "§6[보물상자] §f",
                "§6",
                Sound.BLOCK_CHEST_OPEN),
        ADVANCED(
                "advanced",
                "고급 보물상자",
                "§d§l고급 보물상자",
                Material.ENDER_CHEST,
                NamedTextColor.LIGHT_PURPLE,
                "§d",
                "§d§l[고급 보물상자] §f",
                "§d",
                Sound.BLOCK_ENDER_CHEST_OPEN);

        private final String id;
        private final String displayName;
        private final String itemName;
        private final Material material;
        private final NamedTextColor buttonColor;
        private final String statusColor;
        private final String pickupMessagePrefix;
        private final String revealColorCode;
        private final Sound revealSound;

        ChestType(String id, String displayName, String itemName, Material material,
                NamedTextColor buttonColor, String statusColor, String pickupMessagePrefix,
                String revealColorCode, Sound revealSound) {
            this.id = id;
            this.displayName = displayName;
            this.itemName = itemName;
            this.material = material;
            this.buttonColor = buttonColor;
            this.statusColor = statusColor;
            this.pickupMessagePrefix = pickupMessagePrefix;
            this.revealColorCode = revealColorCode;
            this.revealSound = revealSound;
        }

        private static ChestType fromId(String id) {
            for (ChestType type : values()) {
                if (type.id.equals(id))
                    return type;
            }
            return null;
        }

        private int stored(PlayerState state) {
            return this == NORMAL ? state.getTreasureNormalChests() : state.getTreasureAdvancedChests();
        }

        private void addStored(PlayerState state, int amount) {
            if (this == NORMAL) {
                state.addTreasureNormalChests(amount);
            } else {
                state.addTreasureAdvancedChests(amount);
            }
        }

        private boolean takeStored(PlayerState state, int amount) {
            return this == NORMAL ? state.takeTreasureNormalChests(amount) : state.takeTreasureAdvancedChests(amount);
        }

        private int dailyAcquired(PlayerState state) {
            return this == NORMAL ? state.getTreasureNormalDailyAcquired() : state.getTreasureAdvancedDailyAcquired();
        }

        private void setDailyAcquired(PlayerState state, int amount) {
            if (this == NORMAL) {
                state.setTreasureNormalDailyAcquired(amount);
            } else {
                state.setTreasureAdvancedDailyAcquired(amount);
            }
        }
    }

    private enum RewardKind {
        MONEY,
        RESOURCE,
        BLOCK,
        ENERGY,
        SKILL_TICKET,
        PET_TICKET,
        ABILITY_POINT,
        EXPERIENCE_ELIXIR
    }

    private record TreasureOpenResult(ChestType type, RewardEntry reward, int multiplier,
            AppliedTreasureReward appliedReward) {
    }

    private record AppliedTreasureReward(boolean success, long amount, long before, long after) {
    }

    private static final class RewardEntry {
        private final RewardKind kind;
        private final double chance;
        private final long money;
        private final EnhanceInfo.Res resource;
        private final Material material;
        private final int amount;
        private final int durationMinutes;

        private RewardEntry(RewardKind kind, double chance, long money, EnhanceInfo.Res resource, Material material,
                int amount, int durationMinutes) {
            this.kind = kind;
            this.chance = chance;
            this.money = money;
            this.resource = resource;
            this.material = material;
            this.amount = amount;
            this.durationMinutes = durationMinutes;
        }

        private static RewardEntry money(long amount, double chance) {
            return new RewardEntry(RewardKind.MONEY, chance, amount, null, null, 0, 0);
        }

        private static RewardEntry resource(EnhanceInfo.Res resource, int amount, double chance) {
            return new RewardEntry(RewardKind.RESOURCE, chance, 0L, resource, null, amount, 0);
        }

        private static RewardEntry block(Material material, int amount, double chance) {
            return new RewardEntry(RewardKind.BLOCK, chance, 0L, null, material, amount, 0);
        }

        private static RewardEntry energy(int amount, double chance) {
            return new RewardEntry(RewardKind.ENERGY, chance, 0L, null, null, amount, 0);
        }

        private static RewardEntry skillTicket(int amount, double chance) {
            return new RewardEntry(RewardKind.SKILL_TICKET, chance, 0L, null, null, amount, 0);
        }

        private static RewardEntry petTicket(int amount, double chance) {
            return new RewardEntry(RewardKind.PET_TICKET, chance, 0L, null, null, amount, 0);
        }

        private static RewardEntry abilityPoint(int amount, double chance) {
            return new RewardEntry(RewardKind.ABILITY_POINT, chance, 0L, null, null, amount, 0);
        }

        private static RewardEntry experienceElixir(int percent, int minutes, double chance) {
            return new RewardEntry(RewardKind.EXPERIENCE_ELIXIR, chance, 0L, null, null, percent, minutes);
        }
    }
}
