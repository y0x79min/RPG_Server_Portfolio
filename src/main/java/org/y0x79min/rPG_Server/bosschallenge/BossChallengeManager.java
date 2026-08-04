package org.y0x79min.rPG_Server.bosschallenge;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Door;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.AchievementManager;
import org.y0x79min.rPG_Server.LuckUtil;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.RankingManager;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.bosschallenge.skills.EasySkeletonKingTntCartSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.EasySkeletonKingTripleTntArrowSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.BearKingSnowstormSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.BearKingSuperJumpSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.BigBugDripstoneSpikeSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.PoisonWitchFrogSummonSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.PoisonWitchGlowSquidHealSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.PoisonWitchMistSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.PoisonWitchScytheSlashSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.ZombieKingBedrockFallSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.ZombieKingPickaxeThrowSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.ThirdJobWitherDarkBoltSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.ThirdJobWitherSkeletonSummonSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.ThirdJobWitherSkullBarrageSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.ThirdJobWitherSoulTornadoSkill;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhancedItemGuardListener;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.y0x79min.rPG_Server.enhanced.EquipmentAbsorb;
import org.y0x79min.rPG_Server.enhanced.SpecialEnchant;
import org.y0x79min.rPG_Server.island.VoidChunkGenerator;
import org.y0x79min.rPG_Server.mining.MiningWorldManager;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterNameUtil;
import org.y0x79min.rPG_Server.mobs.MonsterStats;
import org.y0x79min.rPG_Server.mobs.skills.MineshaftPickaxeThrowSkill;
import org.y0x79min.rPG_Server.mobs.skills.PolarBearThunderFieldSkill;
import org.y0x79min.rPG_Server.mobs.skills.StrongholdSilverfishBurrowBurstSkill;
import org.y0x79min.rPG_Server.mobs.skills.StrongholdSilverfishSpineStormSkill;

import java.lang.reflect.Method;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

public class BossChallengeManager implements Listener {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private static final String MAIN_WORLD = "world";
    public static final String BOSS_WORLD = "BossWorld";
    private static final UUID BOSS_NPC_UUID = UUID.fromString("215b968a-6d94-2693-aa01-dc98260fc117");
    private static final int ROOM_SPACING = 1000;
    private static final int ROOM_RADIUS = 20;
    private static final int ROOM_HEIGHT = 20;
    private static final double ROOM_LEEWAY = 2.0;
    private static final int NORMAL_ROOM_FIRST = 1;
    private static final int NORMAL_ROOM_LAST = 100;
    private static final int THIRD_JOB_ROOM_FIRST = 101;
    private static final int THIRD_JOB_ROOM_LAST = 200;
    private static final int REWARD_SECONDS = 300;
    private static final int RAID_MAX_PLAYERS = 3;
    private static final String INPUT_ROOM_TITLE = "boss_raid_room_title";
    private static final String INPUT_MIN_LEVEL = "boss_raid_min_level";
    private static final String INPUT_BUS_MODE = "boss_raid_bus_mode";
    private static final String INPUT_CHALLENGE_MODE = "boss_raid_challenge_mode";

    private static final String BNAME_easyzombieking = "easy_zombie_king";
    private static final String BNAME_easyskeletonking = "easy_skeleton_king";
    private static final String BNAME_hardzombieking = "hard_zombie_king";
    private static final String BNAME_hardskeletonking = "hard_skeleton_king";
    private static final String BNAME_easybearking = "easy_bear_king";
    private static final String BNAME_hardbearking = "hard_bear_king";
    private static final String BNAME_easy_poison_witch = "easy_poison_witch";
    private static final String BNAME_hard_poison_witch = "hard_poison_witch";
    private static final String BNAME_easy_big_bug = "easy_big_bug";
    private static final String BNAME_hard_big_bug = "hard_big_bug";
    public static final String BNAME_THIRD_JOB_WITHER = "third_job_wither";
    private static final String BIG_BUG_SPLIT_TAG = "boss_challenge_big_bug_split";

    private final RPG_Server plugin;
    private final BossClearStore store;
    public final NamespacedKey bossOwnerKey;
    private final NamespacedKey rewardTypeKey;
    private final NamespacedKey rewardAmountKey;
    private final NamespacedKey rewardOwnerKey;

    private final List<BossDefinition> defs;
    private final Map<UUID, BossSession> sessions = new HashMap<>();
    private final Map<Integer, UUID> roomOccupants = new HashMap<>();
    private final Map<UUID, RaidLobby> raidLobbies = new HashMap<>();
    private final Map<UUID, UUID> lobbyByPlayer = new HashMap<>();
    private final Map<UUID, Location> pendingBossRespawns = new HashMap<>();
    private final Map<UUID, Long> pendingMainDialogLoads = new HashMap<>();
    private long mainDialogLoadSequence = 0L;

    public BossChallengeManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.store = new BossClearStore(plugin);
        this.bossOwnerKey = new NamespacedKey(plugin, "boss_owner");
        this.rewardTypeKey = new NamespacedKey(plugin, "boss_reward_type");
        this.rewardAmountKey = new NamespacedKey(plugin, "boss_reward_amount");
        this.rewardOwnerKey = new NamespacedKey(plugin, "boss_reward_owner");
        this.defs = createDefinitions();
        for (BossDefinition def : defs)
            store.setBossMode(def.id(), def.resetPolicy());
        ensureBossWorld();
        startTicker();
        startWeeklyResetSync();
    }

    public void shutdown() {
        for (RaidLobby lobby : new ArrayList<>(raidLobbies.values())) {
            closeRaidLobby(lobby, "서버가 종료되어 보스 대기방이 해제되었습니다.");
        }
        for (UUID uuid : new ArrayList<>(sessions.keySet())) {
            endSession(uuid, "보스전이 종료되었습니다.");
        }
        store.save();
    }

    @EventHandler(ignoreCancelled = true)
    public void onJoin(PlayerJoinEvent e) {
        store.loadPlayerClearsAsync(e.getPlayer().getUniqueId());
        if (isInBossWorld(e.getPlayer().getWorld())) {
            RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(e.getPlayer(),
                    exitLocation());
            // e.getPlayer().teleport(exitLocation());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onQuit(PlayerQuitEvent e) {
        UUID uuid = e.getPlayer().getUniqueId();
        if (sessions.containsKey(uuid)) {
            endSession(uuid, displayNickname(uuid) + "님이 나가셔서 보스전이 종료되었습니다.");
            store.invalidate(uuid);
            return;
        }
        if (isInMainWorld(e.getPlayer().getWorld())) {
            leaveRaidLobby(uuid, null, true);
        }
        store.invalidate(uuid);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlayerDeath(PlayerDeathEvent e) {
        UUID uuid = e.getPlayer().getUniqueId();
        BossSession session = sessions.get(uuid);
        if (session != null) {
            Location out = sessionExitLocation(session);
            pendingBossRespawns.put(uuid, out);
            e.getPlayer().setRespawnLocation(out, true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerRespawn(PlayerRespawnEvent e) {
        UUID uuid = e.getPlayer().getUniqueId();
        Location out = pendingBossRespawns.remove(uuid);
        if (out == null) {
            return;
        }
        e.setRespawnLocation(out);
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = e.getPlayer();
            if (player.isOnline()) {
                RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(player, out);
                if (out.getWorld() != null) {
                    player.setRespawnLocation(out.getWorld().getSpawnLocation(), true);
                }
            }
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onWorldChange(PlayerChangedWorldEvent e) {
        UUID uuid = e.getPlayer().getUniqueId();
        if (lobbyByPlayer.containsKey(uuid)
                && !isInMainWorld(e.getPlayer().getWorld())
                && !isInBossWorld(e.getPlayer().getWorld())
                && !isChallenging(uuid)) {
            leaveRaidLobby(uuid, "기본 월드를 벗어나 보스 대기방에서 나갔습니다.", true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onNpcClick(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND)
            return;
        if (!(e.getRightClicked() instanceof LivingEntity npc))
            return;
        if (!npc.getUniqueId().equals(BOSS_NPC_UUID))
            return;

        e.setCancelled(true);
        openMainDialog(e.getPlayer(), ResetPolicy.DAILY);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDoorClick(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getClickedBlock() == null)
            return;
        if (!sessions.containsKey(e.getPlayer().getUniqueId()))
            return;

        Material type = e.getClickedBlock().getType();
        if (type != Material.IRON_DOOR && type != Material.IRON_TRAPDOOR)
            return;

        e.setCancelled(true);
        openBossExitDialog(e.getPlayer());
    }

    private void openBossExitDialog(Player p) {
        List<DialogBody> body = List.of(
                DialogBody.plainMessage(Component.text("보스전을 나가겠습니까?", NamedTextColor.RED), 500),
                DialogBody.plainMessage(Component.text("나가면 이번 도전은 종료되며 보상 없이 퇴장합니다.", NamedTextColor.YELLOW), 500));

        ActionButton exit = ActionButton.builder(Component.text("나가기", NamedTextColor.RED))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl) {
                        aud.closeDialog();
                        endSession(pl.getUniqueId(), "보스전을 나왔습니다.");
                    }
                })))
                .build();

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        Dialog d = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("보스전", NamedTextColor.GOLD))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(List.of(exit), close, 1)));

        p.showDialog(d);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMoveWhileChallenging(PlayerMoveEvent e) {

        Player player = e.getPlayer();

        // 관전 모드는 보스방 범위를 벗어나도 퇴장시키지 않음
        if (player.getGameMode() == GameMode.SPECTATOR)
            return;

        if (!sessions.containsKey(e.getPlayer().getUniqueId()))
            return;
        if (e.getTo() == null)
            return;

        BossSession s = sessions.get(e.getPlayer().getUniqueId());
        if (s == null)
            return;

        RoomSlot slot = roomSlot(s.roomIndex);
        if (!isInBossRoom(e.getTo(), slot)) {
            endSession(e.getPlayer().getUniqueId(), "보스전 바깥으로 떨어졌습니다.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBossDeath(EntityDeathEvent e) {
        if (!(e.getEntity() instanceof LivingEntity le))
            return;
        String ownerRaw = le.getPersistentDataContainer().get(bossOwnerKey, PersistentDataType.STRING);
        if (ownerRaw == null)
            return;

        UUID owner;
        try {
            owner = UUID.fromString(ownerRaw);
        } catch (Exception ex) {
            return;
        }

        BossSession s = sessions.get(owner);
        if (s != null && isBigBug(s.def) && le.getUniqueId().equals(s.bigBugSplitId)) {
            e.setDroppedExp(0);
            e.getDrops().clear();
            RPG_Server.getInstance().getMonsterManager().removeInstance(le);
            clearBigBugSplitState(s, false);
            return;
        }
        if (s == null || s.bossId == null || !s.bossId.equals(le.getUniqueId()))
            return;

        e.setDroppedExp(0);
        e.getDrops().clear();

        if (BNAME_THIRD_JOB_WITHER.equals(s.def.id())) {
            for (UUID memberId : new ArrayList<>(s.members)) {
                Player p = Bukkit.getPlayer(memberId);
                if (p != null) {
                    p.sendTitle("§a§l3차 전직 완료", "§f지옥의 숨겨진 보스를 처치했습니다.", 5, 70, 10);
                    p.hideBossBar(s.hpBar);
                    if (plugin.getThirdJobQuestManager() != null) {
                        plugin.getThirdJobQuestManager().completeFinalChallenge(p);
                    }
                }
            }
            cleanupSession(s, null, true);
            return;
        }

        List<UUID> rankingOrder = damageOrder(s);
        boolean rankingEligible = isSoloRankingEligible(s);
        long clearRankTime = System.currentTimeMillis();
        for (int i = 0; i < rankingOrder.size(); i++) {
            UUID memberId = rankingOrder.get(i);
            store.markClear(memberId, s.def.id(), System.currentTimeMillis());
            if (s.def.resetPolicy() == ResetPolicy.WEEKLY) {
                plugin.getPlayerStateManager().getAchievementManager().addProgressByKey(
                        memberId,
                        AchievementManager.PROGRESS_WEEKLY_BOSS_KILL,
                        1);
            }
            if (rankingEligible) {
                RPG_Server.getInstance().getRankingManager().addScoreAt(memberId, RankingManager.TITLE_BOSS,
                        s.def.score(), clearRankTime + i);
            }

            Player p = Bukkit.getPlayer(memberId);
            if (p != null) {
                p.sendTitle("§a§l" + s.def.displayName() + " 처치!", "§f보상이 지급되었습니다.", 5, 60, 10);
                p.hideBossBar(s.hpBar);
            }
        }

        List<UUID> rewardMembers = new ArrayList<>(s.members);
        BossDefinition rewardDef = s.def;
        Map<UUID, List<RewardDrop>> rewards = rollAndGiveSessionRewards(s);
        cleanupSession(s, null, true);
        Bukkit.getScheduler().runTaskLater(plugin, () -> showSessionRewardDialogs(rewardMembers, rewardDef, rewards),
                2L);
    }

    private boolean isSoloRankingEligible(BossSession session) {
        return session != null && session.members.size() == 1;
    }

    @EventHandler(ignoreCancelled = true)
    public void onRewardPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p))
            return;
        Item item = e.getItem();
        ItemMeta meta = item.getItemStack().getItemMeta();
        if (meta == null)
            return;

        String ownerRaw = meta.getPersistentDataContainer().get(rewardOwnerKey, PersistentDataType.STRING);
        if (ownerRaw != null && !ownerRaw.equals(p.getUniqueId().toString())) {
            e.setCancelled(true);
            return;
        }

        String type = meta.getPersistentDataContainer().get(rewardTypeKey, PersistentDataType.STRING);
        Integer amount = meta.getPersistentDataContainer().get(rewardAmountKey, PersistentDataType.INTEGER);
        if (type == null || amount == null)
            return;

        if ("ENERGY".equals(type)) {
            RPG_Server.getInstance().getPlayerInfoManager().addEnergyPoints(p.getUniqueId(), amount);
            p.sendMessage("§e에너지 " + amount + "개 획득");
            e.setCancelled(true);
            item.remove();
        } else if ("MONEY".equals(type)) {
            RPG_Server.getInstance().getPlayerInfoManager().addMoney(p.getUniqueId(), amount);
            p.sendMessage("§e" + amount + "💰 획득");
            e.setCancelled(true);
            item.remove();
        }
    }

    public void openMainDialog(Player p, ResetPolicy selected) {
        if (p == null || !p.isOnline()) {
            return;
        }
        if (!store.hasFreshCache(p.getUniqueId())) {
            long token = ++mainDialogLoadSequence;
            pendingMainDialogLoads.put(p.getUniqueId(), token);
            store.loadPlayerClearsAsync(p.getUniqueId()).whenComplete((ignored, throwable) -> Bukkit.getScheduler()
                    .runTask(plugin, () -> {
                        if (!p.isOnline() || !Objects.equals(pendingMainDialogLoads.get(p.getUniqueId()), token)) {
                            return;
                        }
                        pendingMainDialogLoads.remove(p.getUniqueId());
                        if (throwable != null) {
                            p.sendMessage("§c보스 클리어 기록을 불러오지 못했습니다. 잠시 후 다시 시도해주세요.");
                            return;
                        }
                        openMainDialogLoaded(p, selected);
                    }));
            return;
        }
        openMainDialogLoaded(p, selected);
    }

    private void openMainDialogLoaded(Player p, ResetPolicy selected) {
        if (!isInMainWorld(p.getWorld()))
            return;
        RaidLobby currentLobby = currentLobby(p.getUniqueId());
        if (currentLobby != null) {
            openRaidLobbyDialog(p, currentLobby, null);
            return;
        }

        List<DialogBody> body = new ArrayList<>();
        List<ActionButton> buttons = new ArrayList<>();

        int rank = RPG_Server.getInstance().getRankingManager().getPlayerRank(RankingManager.TITLE_BOSS,
                p.getUniqueId());
        int topPercent = RPG_Server.getInstance().getRankingManager().getPlayerTopPercent(RankingManager.TITLE_BOSS,
                p.getUniqueId());
        String RankingTable = RPG_Server.getInstance().getRankingManager()
                .getAllRewardInfoText(RankingManager.TITLE_BOSS);

        String rankLine = (rank >= 1 && rank <= 3)
                ? ("§b주간 랭킹 순위: §c§l" + rank + "§f등 [ §e" + getTopWeeklyBossName(p.getUniqueId()) + " §f처치 ]")
                : ((rank <= 0 ? ""
                        : "§b주간 순위:§c§l" + rank + "§f등 (상위 §c§l" + topPercent + "§f%) [ §e"
                                + getTopWeeklyBossName(p.getUniqueId()) + " §f처치 ]"));

        String weeklyRewardText = RPG_Server.getInstance()
                .getRankingManager()
                .getRewardDisplayText(RankingManager.TITLE_BOSS, p.getUniqueId());

        Component rankingBody = Component.empty();

        if (rank > 0) {
            rankingBody = rankingBody
                    .append(Component.text(rankLine))
                    .append(Component.text("\n"));
        }

        rankingBody = rankingBody.append(
                Component.text("\n[ §b§l주간 보상 표 §f]")
                        .hoverEvent(HoverEvent.showText(Component.text(RankingTable))));

        rankingBody = rankingBody.append(
                Component.text("\n§c랭킹은 §f혼자입장 §c할때만 인정됩니다."));

        body.add(DialogBody.plainMessage(rankingBody, 180));

        Component dailyTab = selected == ResetPolicy.DAILY
                ? Component.text("[일간보스]", NamedTextColor.GREEN)
                : Component.text("[일간보스]", NamedTextColor.GRAY);

        Component weeklyTab = selected == ResetPolicy.WEEKLY
                ? Component.text("[주간보스]", NamedTextColor.RED)
                : Component.text("[주간보스]", NamedTextColor.GRAY);

        dailyTab = dailyTab.clickEvent(ClickEvent.callback(aud -> {
            if (aud instanceof Player pl) {
                Bukkit.getScheduler().runTask(plugin, () -> openMainDialog(pl, ResetPolicy.DAILY));
            }
        }));

        weeklyTab = weeklyTab.clickEvent(ClickEvent.callback(aud -> {
            if (aud instanceof Player pl) {
                Bukkit.getScheduler().runTask(plugin, () -> openMainDialog(pl, ResetPolicy.WEEKLY));
            }
        }));

        body.add(DialogBody
                .plainMessage(Component.empty().append(dailyTab).append(Component.text("  ")).append(weeklyTab), 220));

        String bossnameColor;
        if (selected == ResetPolicy.WEEKLY)
            bossnameColor = "§4§l";
        else {
            bossnameColor = "§e§l";
        }

        defs.stream()
                .filter(d -> d.resetPolicy() == selected)
                .sorted(Comparator.comparingInt(BossDefinition::score))
                .forEach(def -> {
                    boolean canEnter = canPrepareBoss(p, def, false);
                    String clear = store.getClearText(p.getUniqueId(), def.id());

                    Component clearTimeText = bossTooltip(def, clear);

                    buttons.add(
                            ActionButton.builder(legacy(bossnameColor + def.displayName()))
                                    .tooltip(clearTimeText)
                                    .action(null)
                                    .width(150)
                                    .build());

                    buttons.add(
                            ActionButton.builder(legacy("§f난이도 " + bossnameColor + def.score()))
                                    .tooltip(clearTimeText)
                                    .action(null)
                                    .width(90)
                                    .build());

                    buttons.add(
                            ActionButton.builder(Component.text(canEnter ? "혼자입장" : "처치완료",
                                    canEnter ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY))
                                    .tooltip(clearTimeText)
                                    .action(canEnter ? DialogAction.staticAction(ClickEvent.callback(aud -> {
                                        if (aud instanceof Player pl) {
                                            Bukkit.getScheduler().runTask(plugin, () -> withFreshClearAllowed(pl, def,
                                                    () -> startBossSession(pl, def, List.of(pl.getUniqueId()),
                                                            RaidMode.BUS, "혼자 입장", 1)));
                                        }
                                    })) : null)
                                    .width(90)
                                    .build());

                    int openCount = countOpenLobbies(def);
                    buttons.add(
                            ActionButton
                                    .builder(Component.text(canEnter ? "같이입장 §7[§9모집중 §f" + openCount + "§7]" : "처치완료",
                                            canEnter ? NamedTextColor.AQUA : NamedTextColor.DARK_GRAY))
                                    .tooltip(canEnter
                                            ? clearTimeText.append(legacy("\n§f모집중인 방: §b" + openCount))
                                            : clearTimeText)
                                    .action(canEnter ? DialogAction.staticAction(ClickEvent.callback(aud -> {
                                        if (aud instanceof Player pl) {
                                            Bukkit.getScheduler().runTask(plugin,
                                                    () -> openRaidLobbyList(pl, def, null));
                                        }
                                    })) : null)
                                    .width(110)
                                    .build());
                });

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .width(120)
                .build();

        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("보스 입장", NamedTextColor.GOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(buttons, close, 4))));
    }

    private void openEntryModeDialog(Player p, BossDefinition def) {
        int openCount = countOpenLobbies(def);
        List<DialogBody> body = List.of(
                DialogBody.plainMessage(Component.text(def.displayName(), NamedTextColor.GOLD), 300));

        ActionButton solo = ActionButton.builder(Component.text("혼자 입장", NamedTextColor.GREEN))
                .tooltip(Component.text("혼자만 있는 보스 대기방을 만들고 바로 시작합니다.", NamedTextColor.YELLOW))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl) {
                        Bukkit.getScheduler().runTask(plugin,
                                () -> withFreshClearAllowed(pl, def,
                                        () -> startBossSession(pl, def, List.of(pl.getUniqueId()), RaidMode.BUS,
                                                "혼자 입장", 1)));
                    }
                })))
                .width(130)
                .build();

        ActionButton raid = ActionButton
                .builder(Component.text("같이 입장 [모집중인 방: " + openCount + "]", NamedTextColor.AQUA))
                .tooltip(Component.text("최대 3명이 같은 보스방에 입장합니다.", NamedTextColor.YELLOW))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl) {
                        Bukkit.getScheduler().runTask(plugin, () -> openRaidLobbyList(pl, def, null));
                    }
                })))
                .width(210)
                .build();

        ActionButton back = ActionButton.builder(Component.text("뒤로", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl)
                        Bukkit.getScheduler().runTask(plugin, () -> openMainDialog(pl, def.resetPolicy()));
                })))
                .width(120)
                .build();

        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("보스 입장", NamedTextColor.GOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(List.of(solo, raid), back, 1))));
    }

    private void openRaidLobbyList(Player p, BossDefinition def, String notice) {
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text(
                "데스카운트를 공용으로 사용하여 데스카운트가 모두 소모되면 다같이 실패처리되어 나가집니다.",
                NamedTextColor.WHITE)
                .append(Component.text("\n\n버스모드: 체력이 인원수만큼 증가하고 보상은 각각 전부 받습니다.",
                        NamedTextColor.AQUA))
                .append(Component.text("\n\n챌린지 모드: 체력은 그대로이고 보상은 입힌 피해 순위로 랜덤하게 하나씩 나눠받습니다.",
                        NamedTextColor.LIGHT_PURPLE)),
                520));
        if (notice != null && !notice.isBlank()) {
            body.add(DialogBody.plainMessage(Component.text(notice, NamedTextColor.YELLOW), 520));
        }

        RaidLobby currentLobby = currentLobby(p.getUniqueId());
        if (currentLobby != null) {
            body.add(DialogBody.plainMessage(Component.text("이미 보스 대기방에 참여 중입니다.", NamedTextColor.YELLOW), 520));
            body.add(DialogBody.plainMessage(Component.text("[현재 대기방으로 돌아가기]", NamedTextColor.AQUA)
                    .hoverEvent(HoverEvent.showText(Component.text("클릭시 현재 대기방으로 돌아갑니다.", NamedTextColor.YELLOW)))
                    .clickEvent(ClickEvent.callback(aud -> {
                        if (aud instanceof Player pl) {
                            Bukkit.getScheduler().runTask(plugin, () -> openRaidLobbyDialog(pl, currentLobby, null));
                        }
                    })), 520));
        }

        body.add(DialogBody.plainMessage(roomListHeader(def), 520));

        List<RaidLobby> lobbies = openLobbies(def);
        if (lobbies.isEmpty()) {
            body.add(DialogBody.plainMessage(Component.text("현재 모집중인 방이 없습니다.", NamedTextColor.GRAY), 520));
        }

        for (RaidLobby lobby : lobbies) {
            body.add(DialogBody.plainMessage(lobbyListComponent(p, lobby)
                    .hoverEvent(HoverEvent.showText(Component.text(lobbyTooltip(lobby), NamedTextColor.YELLOW)))
                    .clickEvent(ClickEvent.callback(aud -> {
                        if (aud instanceof Player pl)
                            Bukkit.getScheduler().runTask(plugin, () -> joinRaidLobby(pl, lobby.id));
                    })), 520));
        }

        List<ActionButton> buttons = new ArrayList<>();
        ActionButton create = ActionButton.builder(Component.text("방 만들기", NamedTextColor.GREEN))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl)
                        Bukkit.getScheduler().runTask(plugin, () -> openCreateRaidLobbyDialog(pl, def, null));
                })))
                .width(160)
                .build();

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl) {
                        Bukkit.getScheduler().runTask(plugin, () -> openMainDialog(pl, def.resetPolicy()));
                    }
                })))
                .width(120)
                .build();

        if (currentLobby == null)
            buttons.add(create);
        buttons.add(close);

        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text(def.displayName() + " 같이 입장", NamedTextColor.GOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(buttons, null, 1))));
    }

    private void openCreateRaidLobbyDialog(Player p, BossDefinition def, String notice) {
        RaidLobby currentLobby = currentLobby(p.getUniqueId());
        if (currentLobby != null) {
            openRaidLobbyDialog(p, currentLobby, null);
            return;
        }

        List<DialogBody> body = new ArrayList<>();
        if (notice != null && !notice.isBlank()) {
            body.add(DialogBody.plainMessage(Component.text(notice, NamedTextColor.YELLOW), 420));
        }
        body.add(DialogBody.plainMessage(
                Component.text("버스모드는 해당 보스의 체력이 인원수만큼 배로 증가하지만\n보상도 각각 전부 받는 모드입니다.", NamedTextColor.AQUA), 520));
        body.add(DialogBody.plainMessage(Component.text("챌린지 체력은 그대로이고 보상은 입힌 피해 순위로 랜덤하게 하나씩 나눠받습니다.",
                NamedTextColor.LIGHT_PURPLE), 520));

        ActionButton create = ActionButton.builder(Component.text("방 생성", NamedTextColor.GREEN))
                .action(DialogAction.customClick((view, audience) -> {
                    if (!(audience instanceof Player pl))
                        return;
                    String title = Objects.toString(view.getText(INPUT_ROOM_TITLE), "").trim();
                    String minText = Objects.toString(view.getText(INPUT_MIN_LEVEL), "").trim();
                    boolean busMode = Boolean.TRUE.equals(view.getBoolean(INPUT_BUS_MODE));
                    boolean challengeMode = Boolean.TRUE.equals(view.getBoolean(INPUT_CHALLENGE_MODE));
                    Bukkit.getScheduler().runTask(plugin,
                            () -> createRaidLobby(pl, def, title, minText, busMode, challengeMode));
                }, ClickCallback.Options.builder().uses(1).lifetime(Duration.ofMinutes(3)).build()))
                .width(140)
                .build();

        ActionButton back = ActionButton.builder(Component.text("뒤로", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl)
                        Bukkit.getScheduler().runTask(plugin, () -> openRaidLobbyList(pl, def, null));
                })))
                .width(120)
                .build();

        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("방 만들기", NamedTextColor.GOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(body)
                        .inputs(List.of(
                                DialogInput.text(INPUT_ROOM_TITLE, Component.text("방 이름")).initial("아무나 오세요")
                                        .maxLength(10).build(),
                                DialogInput.text(INPUT_MIN_LEVEL, Component.text("레벨 제한")).initial("1").maxLength(3)
                                        .build(),
                                DialogInput.bool(INPUT_BUS_MODE, Component.text("버스모드", NamedTextColor.AQUA))
                                        .initial(false).build(),
                                DialogInput
                                        .bool(INPUT_CHALLENGE_MODE,
                                                Component.text("챌린지모드", NamedTextColor.LIGHT_PURPLE))
                                        .initial(false).build()))
                        .build())
                .type(DialogType.multiAction(List.of(create), back, 1))));
    }

    private void createRaidLobby(Player p, BossDefinition def, String title, String minText, boolean busMode,
            boolean challengeMode) {
        withFreshClearAllowed(p, def,
                () -> createRaidLobbyAfterClearCheck(p, def, title, minText, busMode, challengeMode));
    }

    private void createRaidLobbyAfterClearCheck(Player p, BossDefinition def, String title, String minText,
            boolean busMode, boolean challengeMode) {
        RaidLobby currentLobby = currentLobby(p.getUniqueId());
        if (currentLobby != null) {
            openRaidLobbyDialog(p, currentLobby, null);
            return;
        }
        if (!canPrepareBoss(p, def, true))
            return;
        if (busMode == challengeMode) {
            openCreateRaidLobbyDialog(p, def, "버스모드와 챌린지모드 중 하나만 선택해주세요.");
            return;
        }

        int minLevel = 1;
        if (minText != null && !minText.isBlank()) {
            try {
                minLevel = Integer.parseInt(minText.trim());
            } catch (NumberFormatException ignored) {
                openCreateRaidLobbyDialog(p, def, "레벨 제한은 숫자로 입력해주세요.");
                return;
            }
        }
        minLevel = Math.max(1, Math.min(200, minLevel));
        if (playerLevel(p.getUniqueId()) < minLevel) {
            openCreateRaidLobbyDialog(p, def, "방장 레벨이 레벨 제한보다 낮습니다.");
            return;
        }

        String roomTitle = (title == null || title.isBlank()) ? "아무나 오세요" : title.trim();
        if (roomTitle.length() > 10)
            roomTitle = roomTitle.substring(0, 10);

        RaidLobby lobby = new RaidLobby(UUID.randomUUID(), def, p.getUniqueId(), roomTitle, minLevel,
                busMode ? RaidMode.BUS : RaidMode.CHALLENGE);
        lobby.members.add(p.getUniqueId());
        raidLobbies.put(lobby.id, lobby);
        lobbyByPlayer.put(p.getUniqueId(), lobby.id);
        showLobbyBar(lobby);
        openRaidLobbyDialog(p, lobby, null);
    }

    private void joinRaidLobby(Player p, UUID lobbyId) {
        RaidLobby lobby = raidLobbies.get(lobbyId);
        if (lobby == null || lobby.started) {
            openRaidLobbyList(p, nullSafeDef(lobby), "이미 사라진 방입니다.");
            return;
        }
        RaidLobby currentLobby = currentLobby(p.getUniqueId());
        if (currentLobby != null) {
            openRaidLobbyDialog(p, currentLobby, null);
            return;
        }
        if (!canPrepareBossLocal(p, lobby.def, true))
            return;
        withFreshClearAllowed(p, lobby.def, () -> joinRaidLobbyAfterClearCheck(p, lobbyId));
    }

    private void joinRaidLobbyAfterClearCheck(Player p, UUID lobbyId) {
        RaidLobby lobby = raidLobbies.get(lobbyId);
        if (lobby == null || lobby.started) {
            openRaidLobbyList(p, nullSafeDef(lobby), "이미 사라진 방입니다.");
            return;
        }
        RaidLobby currentLobby = currentLobby(p.getUniqueId());
        if (currentLobby != null) {
            openRaidLobbyDialog(p, currentLobby, null);
            return;
        }
        if (!canPrepareBoss(p, lobby.def, true))
            return;
        if (playerLevel(p.getUniqueId()) < lobby.minLevel) {
            openRaidLobbyList(p, lobby.def, "레벨 제한을 만족하지 못했습니다.");
            return;
        }
        if (lobby.members.size() >= RAID_MAX_PLAYERS && !lobby.members.contains(p.getUniqueId())) {
            openRaidLobbyList(p, lobby.def, "방 인원이 가득 찼습니다.");
            return;
        }

        lobby.members.add(p.getUniqueId());
        lobbyByPlayer.put(p.getUniqueId(), lobby.id);
        refreshRaidLobby(lobby, "플레이어가 입장했습니다.");
    }

    private BossDefinition nullSafeDef(RaidLobby lobby) {
        return lobby == null ? defs.get(0) : lobby.def;
    }

    private void openRaidLobbyDialog(Player p, RaidLobby lobby, String notice) {
        if (lobby == null || !raidLobbies.containsKey(lobby.id))
            return;
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(lobbyBossTitle(lobby), 520));
        if (notice != null && !notice.isBlank())
            body.add(DialogBody.plainMessage(Component.text(notice, NamedTextColor.YELLOW), 520));

        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < RAID_MAX_PLAYERS; i++) {
            if (i < lobby.members.size()) {
                UUID member = lobby.members.get(i);
                buttons.add(ActionButton.builder(lobbyPlayerLabelComponent(lobby, member))
                        .tooltip(Component.text("클릭시 프로필 오픈", NamedTextColor.YELLOW))
                        .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                            if (aud instanceof Player viewer) {
                                Bukkit.getScheduler().runTask(plugin, () -> plugin.getPlayerStateManager().getStatBook()
                                        .openOtherPlayer(viewer, member));
                            }
                        })))
                        .width(150)
                        .build());
            } else {
                buttons.add(ActionButton.builder(Component.text("입장 대기중", NamedTextColor.DARK_GRAY))
                        .width(150)
                        .build());
            }
        }

        boolean ownerView = lobby.owner.equals(p.getUniqueId());
        for (int i = 0; i < RAID_MAX_PLAYERS; i++) {
            if (ownerView && i < lobby.members.size()) {
                UUID member = lobby.members.get(i);
                if (!member.equals(lobby.owner)) {
                    buttons.add(ActionButton.builder(Component.text("§4추방하기"))
                            .tooltip(Component.text("대기방에서 내보냅니다.", NamedTextColor.YELLOW))
                            .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                                if (aud instanceof Player pl) {
                                    Bukkit.getScheduler().runTask(plugin,
                                            () -> kickRaidLobbyMember(pl, lobby.id, member));
                                }
                            })))
                            .width(150)
                            .build());
                    continue;
                }
            }
            buttons.add(blankButton());
        }

        if (ownerView) {
            buttons.add(ActionButton.builder(Component.text("시작하기", NamedTextColor.GREEN))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (aud instanceof Player pl)
                            Bukkit.getScheduler().runTask(plugin, () -> startRaidLobby(pl, lobby.id));
                    })))
                    .width(150)
                    .build());
            buttons.add(ActionButton.builder(Component.text("나가기", NamedTextColor.RED))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        aud.closeDialog();
                        if (aud instanceof Player pl)
                            Bukkit.getScheduler().runTask(plugin,
                                    () -> leaveRaidLobbyAndOpenList(pl, lobby.def, "보스 대기방에서 나갔습니다."));
                    })))
                    .width(150)
                    .build());
            buttons.add(blankButton());
        } else {
            buttons.add(blankButton());
            buttons.add(ActionButton.builder(Component.text("나가기", NamedTextColor.RED))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        aud.closeDialog();
                        if (aud instanceof Player pl)
                            Bukkit.getScheduler().runTask(plugin,
                                    () -> leaveRaidLobbyAndOpenList(pl, lobby.def, "보스 대기방에서 나갔습니다."));
                    })))
                    .width(150)
                    .build());
            buttons.add(blankButton());
        }

        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text(lobby.title, NamedTextColor.GOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(buttons, null, 3))));
    }

    private void kickRaidLobbyMember(Player owner, UUID lobbyId, UUID target) {
        RaidLobby lobby = raidLobbies.get(lobbyId);
        if (lobby == null || !lobby.owner.equals(owner.getUniqueId()) || lobby.owner.equals(target))
            return;
        if (!lobby.members.contains(target)) {
            openRaidLobbyDialog(owner, lobby, "이미 나간 플레이어입니다.");
            return;
        }
        lobby.members.remove(target);
        lobbyByPlayer.remove(target);
        Player kicked = Bukkit.getPlayer(target);
        if (kicked != null && kicked.isOnline()) {
            kicked.hideBossBar(lobby.bar);
            kicked.sendMessage("§7[§9보스§7]§f보스 대기방에서 강퇴되었습니다.");
        }
        refreshRaidLobby(lobby, "플레이어를 강퇴했습니다.");
    }

    private void startRaidLobby(Player leader, UUID lobbyId) {
        RaidLobby lobby = raidLobbies.get(lobbyId);
        if (lobby == null || !lobby.owner.equals(leader.getUniqueId()))
            return;
        for (UUID uuid : new ArrayList<>(lobby.members)) {
            Player member = Bukkit.getPlayer(uuid);
            if (member == null || !member.isOnline() || !canPrepareBossLocal(member, lobby.def, true)
                    || playerLevel(uuid) < lobby.minLevel) {
                refreshRaidLobby(lobby, "입장 조건을 만족하지 못한 플레이어가 있습니다.");
                return;
            }
        }
        withFreshClearAllowed(lobby.members, lobby.def, () -> startRaidLobbyAfterClearCheck(leader, lobbyId),
                () -> refreshRaidLobby(lobby, "입장 조건을 만족하지 못한 플레이어가 있습니다."));
    }

    private void startRaidLobbyAfterClearCheck(Player leader, UUID lobbyId) {
        RaidLobby lobby = raidLobbies.get(lobbyId);
        if (lobby == null || !lobby.owner.equals(leader.getUniqueId()))
            return;
        for (UUID uuid : new ArrayList<>(lobby.members)) {
            Player member = Bukkit.getPlayer(uuid);
            if (member == null || !member.isOnline() || !canPrepareBoss(member, lobby.def, true)
                    || playerLevel(uuid) < lobby.minLevel) {
                refreshRaidLobby(lobby, "입장 조건을 만족하지 못한 플레이어가 있습니다.");
                return;
            }
        }
        lobby.started = true;
        for (UUID uuid : lobby.members) {
            lobbyByPlayer.remove(uuid);
            Player member = Bukkit.getPlayer(uuid);
            if (member != null)
                member.hideBossBar(lobby.bar);
        }
        raidLobbies.remove(lobby.id);
        startBossSession(leader, lobby.def, new ArrayList<>(lobby.members), lobby.mode, lobby.title, lobby.minLevel,
                true);
    }

    private void refreshRaidLobby(RaidLobby lobby, String notice) {
        updateLobbyBar(lobby);
        for (UUID uuid : new ArrayList<>(lobby.members)) {
            Player member = Bukkit.getPlayer(uuid);
            if (member != null && member.isOnline())
                openRaidLobbyDialog(member, lobby, notice);
        }
    }

    private void leaveRaidLobby(UUID uuid, String message, boolean refresh) {
        UUID lobbyId = lobbyByPlayer.remove(uuid);
        if (lobbyId == null)
            return;
        RaidLobby lobby = raidLobbies.get(lobbyId);
        Player p = Bukkit.getPlayer(uuid);
        if (p != null && lobby != null)
            p.hideBossBar(lobby.bar);
        if (p != null && message != null)
            p.sendMessage("§7[§9보스§7]§f" + message);
        if (lobby == null)
            return;

        lobby.members.remove(uuid);
        if (lobby.members.isEmpty()) {
            closeRaidLobbyAndOpenList(lobby, "방장이 나가 보스 대기방이 해제되었습니다.");
            return;
        }
        if (lobby.owner.equals(uuid)) {
            lobby.owner = lobby.members.get(0);
        }
        if (refresh)
            refreshRaidLobby(lobby, "플레이어가 나갔습니다.");
    }

    private void leaveRaidLobbyAndOpenList(Player player, BossDefinition def, String message) {
        if (player == null)
            return;
        leaveRaidLobby(player.getUniqueId(), message, true);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline() && isInMainWorld(player.getWorld())) {
                openRaidLobbyList(player, def, null);
            }
        });
    }

    private void closeRaidLobby(RaidLobby lobby, String message) {
        raidLobbies.remove(lobby.id);
        for (UUID uuid : new ArrayList<>(lobby.members)) {
            lobbyByPlayer.remove(uuid);
            Player member = Bukkit.getPlayer(uuid);
            if (member != null && member.isOnline()) {
                member.hideBossBar(lobby.bar);
                if (message != null)
                    member.sendMessage("§7[§9보스§7]§f" + message);
            }
        }
        lobby.members.clear();
    }

    private void closeRaidLobbyAndOpenList(RaidLobby lobby, String message) {
        BossDefinition def = lobby.def;
        List<UUID> members = new ArrayList<>(lobby.members);
        closeRaidLobby(lobby, message);
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (UUID uuid : members) {
                Player member = Bukkit.getPlayer(uuid);
                if (member != null && member.isOnline() && isInMainWorld(member.getWorld())) {
                    openRaidLobbyList(member, def, null);
                }
            }
        });
    }

    private void withFreshClearAllowed(Player p, BossDefinition def, Runnable allowed) {
        if (p == null || def == null || allowed == null) {
            return;
        }
        if (!canPrepareBossLocal(p, def, true)) {
            return;
        }
        store.canEnterFreshAsync(p.getUniqueId(), def).whenComplete((canEnter, throwable) -> Bukkit.getScheduler()
                .runTask(plugin, () -> {
                    if (!p.isOnline()) {
                        return;
                    }
                    if (throwable != null || !Boolean.TRUE.equals(canEnter)) {
                        p.sendMessage("§c이미 클리어했습니다. 초기화 후 다시 도전하세요.");
                        return;
                    }
                    if (!canPrepareBossLocal(p, def, true)) {
                        return;
                    }
                    allowed.run();
                }));
    }

    private void withFreshClearAllowed(Collection<UUID> memberIds, BossDefinition def, Runnable allowed,
            Runnable denied) {
        if (memberIds == null || memberIds.isEmpty() || def == null || allowed == null) {
            return;
        }
        List<UUID> members = new ArrayList<>(memberIds);
        for (UUID uuid : members) {
            Player member = Bukkit.getPlayer(uuid);
            if (member == null || !member.isOnline() || !canPrepareBossLocal(member, def, true)) {
                if (denied != null) {
                    denied.run();
                }
                return;
            }
        }

        store.canEnterAllFreshAsync(members, def).whenComplete((canEnter, throwable) -> Bukkit.getScheduler()
                .runTask(plugin, () -> {
                    if (throwable != null || !Boolean.TRUE.equals(canEnter)) {
                        for (UUID uuid : members) {
                            Player member = Bukkit.getPlayer(uuid);
                            if (member != null && member.isOnline()) {
                                member.sendMessage("§c이미 클리어한 보스가 있어 입장이 취소되었습니다.");
                            }
                        }
                        if (denied != null) {
                            denied.run();
                        }
                        return;
                    }
                    for (UUID uuid : members) {
                        Player member = Bukkit.getPlayer(uuid);
                        if (member == null || !member.isOnline() || !canPrepareBossLocal(member, def, true)) {
                            if (denied != null) {
                                denied.run();
                            }
                            return;
                        }
                    }
                    allowed.run();
                }));
    }

    private boolean canPrepareBoss(Player p, BossDefinition def, boolean message) {
        if (!canPrepareBossLocal(p, def, message)) {
            return false;
        }
        if (!store.canEnter(p.getUniqueId(), def)) {
            if (message)
                p.sendMessage("§c이미 클리어했거나 기록 확인 중입니다. 잠시 후 다시 시도하세요.");
            return false;
        }
        return true;
    }

    private boolean canPrepareBossLocal(Player p, BossDefinition def, boolean message) {
        if (p == null || !p.isOnline())
            return false;
        if (plugin.getSlotMachineManager() != null && plugin.getSlotMachineManager().isInSession(p)) {
            if (message)
                p.sendMessage("§c슬롯머신 이용 중에는 보스 대기방에 참가할 수 없습니다.");
            return false;
        }
        if (!isInMainWorld(p.getWorld())) {
            if (message)
                p.sendMessage("§c기본 월드에서만 보스전에 입장할 수 있습니다.");
            return false;
        }
        if (sessions.containsKey(p.getUniqueId())) {
            if (message)
                p.sendMessage("§c이미 보스전에 입장 중입니다.");
            return false;
        }
        if (plugin.getPartyQuestManager() != null && plugin.getPartyQuestManager().isInLobby(p.getUniqueId())) {
            if (message)
                p.sendMessage("§c파티퀘스트 모집방에 참가 중에는 보스 대기방에 참가할 수 없습니다.");
            return false;
        }
        return true;
    }

    public boolean isInRaidLobby(UUID uuid) {
        return uuid != null && currentLobby(uuid) != null;
    }

    private int countOpenLobbies(BossDefinition def) {
        return openLobbies(def).size();
    }

    private RaidLobby currentLobby(UUID uuid) {
        UUID lobbyId = lobbyByPlayer.get(uuid);
        if (lobbyId == null)
            return null;
        RaidLobby lobby = raidLobbies.get(lobbyId);
        if (lobby == null) {
            lobbyByPlayer.remove(uuid);
            return null;
        }
        return lobby;
    }

    private List<RaidLobby> openLobbies(BossDefinition def) {
        if (def == null)
            return List.of();
        List<RaidLobby> result = new ArrayList<>();
        for (RaidLobby lobby : raidLobbies.values()) {
            if (!lobby.started && lobby.def.id().equals(def.id()) && lobby.members.size() < RAID_MAX_PLAYERS) {
                result.add(lobby);
            }
        }
        result.sort(Comparator.comparing(l -> l.createdAt));
        return result;
    }

    private Component roomListHeader(BossDefinition def) {
        return Component.text("━━━━━━━━━━━━", NamedTextColor.WHITE)
                .append(Component.text(" 방 리스트 ", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .append(Component.text("━━━━━━━━", NamedTextColor.WHITE))
                .append(Component.text(" "))
                .append(Component.text("[새로고침]", NamedTextColor.GREEN).decorate(TextDecoration.BOLD)
                        .hoverEvent(HoverEvent.showText(
                                Component.text(def.displayName() + " 방 목록을 다시 불러옵니다.", NamedTextColor.YELLOW)))
                        .clickEvent(ClickEvent.callback(aud -> {
                            if (aud instanceof Player pl) {
                                Bukkit.getScheduler().runTask(plugin, () -> openRaidLobbyList(pl, def, null));
                            }
                        })));
    }

    private Component lobbyListComponent(Player viewer, RaidLobby lobby) {
        boolean levelOk = viewer != null && playerLevel(viewer.getUniqueId()) >= lobby.minLevel;
        Component prefix = levelOk
                ? modeBadge(lobby.mode)
                : Component.text("[", NamedTextColor.DARK_GRAY)
                        .append(Component.text("레벨제한 ", NamedTextColor.GRAY))
                        .append(Component.text(lobby.minLevel, NamedTextColor.RED).decorate(TextDecoration.BOLD))
                        .append(Component.text("]", NamedTextColor.DARK_GRAY));

        return prefix
                .append(Component.text("  [", NamedTextColor.DARK_GRAY))
                .append(Component.text("Lv.", NamedTextColor.YELLOW))
                .append(Component.text(playerLevel(lobby.owner), NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .append(Component.text(" "))
                .append(nicknameComponent(lobby.owner))
                .append(Component.text("", NamedTextColor.WHITE))
                .append(Component.text("] ", NamedTextColor.DARK_GRAY))
                .append(Component.text("『", NamedTextColor.GRAY))
                .append(Component.text(lobby.title, NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .append(Component.text("』 ", NamedTextColor.GRAY))
                .append(Component.text("[", NamedTextColor.DARK_GRAY))
                .append(Component.text(lobby.members.size(), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(Component.text("/", NamedTextColor.GRAY))
                .append(Component.text(RAID_MAX_PLAYERS, NamedTextColor.GREEN))
                .append(Component.text("]", NamedTextColor.DARK_GRAY));
    }

    private Component modeBadge(RaidMode mode) {
        RaidMode safe = mode == null ? RaidMode.BUS : mode;
        return Component.text("[", NamedTextColor.DARK_GRAY)
                .append(Component.text(" " + safe.label + " ", safe.color).decorate(TextDecoration.BOLD))
                .append(Component.text("]", NamedTextColor.DARK_GRAY));
    }

    private Component lobbyBossTitle(RaidLobby lobby) {
        String mode = lobby.def.resetPolicy() == ResetPolicy.WEEKLY ? "주간 보스" : "일간 보스";
        NamedTextColor modeColor = lobby.def.resetPolicy() == ResetPolicy.WEEKLY ? NamedTextColor.RED
                : NamedTextColor.YELLOW;
        return Component.text("[", NamedTextColor.DARK_GRAY)
                .append(Component.text(mode, modeColor).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.DARK_GRAY))
                .append(modeBadge(lobby.mode))
                .append(Component.text(" "))
                .append(Component.text(lobby.def.displayName(), NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .append(Component.text("  "))
                .append(Component.text("『" + lobby.title + "』", NamedTextColor.AQUA))
                .append(Component.text("  [", NamedTextColor.DARK_GRAY))
                .append(Component.text("레벨제한 ", NamedTextColor.GRAY))
                .append(Component.text(lobby.minLevel + "Lv", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .append(Component.text("]", NamedTextColor.DARK_GRAY));
    }

    private ActionButton blankButton() {
        return ActionButton.builder(Component.text(" ", NamedTextColor.DARK_GRAY))
                .width(1)
                .build();
    }

    private String lobbyTooltip(RaidLobby lobby) {
        StringBuilder sb = new StringBuilder();
        sb.append("방 이름: ").append(lobby.title).append('\n');
        sb.append("모드: ").append(lobby.mode.label).append('\n');
        sb.append("레벨 제한: ").append(lobby.minLevel).append('\n');
        sb.append("참가자\n");
        for (UUID uuid : lobby.members)
            sb.append(playerLabel(uuid)).append('\n');
        return sb.toString();
    }

    private String lobbyMembersLine(RaidLobby lobby) {
        List<String> labels = new ArrayList<>();
        for (int i = 0; i < RAID_MAX_PLAYERS; i++) {
            if (i < lobby.members.size())
                labels.add((i == 0 ? "♛" : "") + playerLabel(lobby.members.get(i)));
            else
                labels.add("입장 대기중");
        }
        return pad(labels.get(0), 24) + pad(labels.get(1), 24) + labels.get(2);
    }

    private String pad(String text, int width) {
        int len = text == null ? 0 : text.length();
        return (text == null ? "" : text) + " ".repeat(Math.max(2, width - len));
    }

    private String playerLabel(UUID uuid) {
        return "[Lv." + playerLevel(uuid) + "] " + displayNickname(uuid);
    }

    private Component playerLabelComponent(UUID uuid) {
        return Component.text("[", NamedTextColor.DARK_GRAY)
                .append(Component.text("Lv.", NamedTextColor.YELLOW))
                .append(Component.text(playerLevel(uuid), NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.DARK_GRAY))
                .append(nicknameComponent(uuid))
                .append(Component.text("", NamedTextColor.AQUA));
    }

    private Component lobbyPlayerLabelComponent(RaidLobby lobby, UUID uuid) {
        Component label = Component.empty();
        if (lobby != null && lobby.owner.equals(uuid)) {
            label = label.append(Component.text("👑", NamedTextColor.GOLD));
        }
        return label.append(playerLabelComponent(uuid));
    }

    private int playerLevel(UUID uuid) {
        PlayerState st = plugin.getPlayerStateManager().getState(uuid);
        return st == null ? 1 : Math.max(1, st.getLevel());
    }

    private String displayNickname(UUID uuid) {
        String name = plugin.getPlayerInfoManager().getDisplayNickname(uuid);
        if (name != null && !name.isBlank())
            return name;
        Player p = Bukkit.getPlayer(uuid);
        return p == null ? uuid.toString() : p.getName();
    }

    private Component nicknameComponent(UUID uuid) {
        String name = displayNickname(uuid);
        if (name.indexOf('§') >= 0) {
            return LEGACY.deserialize(name).decoration(TextDecoration.ITALIC, false);
        }
        return Component.text(name, NamedTextColor.WHITE).decoration(TextDecoration.ITALIC, false);
    }

    private int visibleLength(String text) {
        if (text == null)
            return 0;
        return text.replaceAll("(?i)§[0-9A-FK-ORX]", "").length();
    }

    private void showLobbyBar(RaidLobby lobby) {
        updateLobbyBar(lobby);
        for (UUID uuid : lobby.members) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null)
                p.showBossBar(lobby.bar);
        }
    }

    private void updateLobbyBar(RaidLobby lobby) {
        lobby.bar.progress(Math.max(0.05f, Math.min(1f, lobby.members.size() / (float) RAID_MAX_PLAYERS)));
        List<Component> labels = new ArrayList<>();
        for (int i = 0; i < RAID_MAX_PLAYERS; i++) {
            labels.add(i < lobby.members.size()
                    ? lobbyPlayerLabelComponent(lobby, lobby.members.get(i))
                    : Component.text("입장 대기중", NamedTextColor.GRAY));
        }
        Component name = Component.empty();
        for (int i = 0; i < labels.size(); i++) {
            if (i > 0)
                name = name.append(Component.text(" / ", NamedTextColor.DARK_GRAY));
            name = name.append(labels.get(i));
        }
        lobby.bar.name(name);
        for (UUID uuid : lobby.members) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null)
                p.showBossBar(lobby.bar);
        }
    }

    private void tryEnter(Player p, BossDefinition def) {
        withFreshClearAllowed(p, def,
                () -> startBossSession(p, def, List.of(p.getUniqueId()), RaidMode.BUS, "혼자 입장", 1));
    }

    public void startThirdJobChallenge(Player p) {
        if (p == null)
            return;
        if (plugin.getThirdJobQuestManager() == null || !plugin.getThirdJobQuestManager().canStartFinalChallenge(p)) {
            p.sendMessage("§c아직 3차 전직 최종 실험을 시작할 수 없습니다.");
            return;
        }
        BossDefinition def = thirdJobDefinition();
        store.setBossMode(def.id(), def.resetPolicy());
        withFreshClearAllowed(p, def,
                () -> startBossSession(p, def, List.of(p.getUniqueId()), RaidMode.BUS, "3차 전직", 1));
    }

    private void startBossSession(Player leader, BossDefinition def, List<UUID> members, RaidMode mode,
            String lobbyTitle, int minLevel) {
        startBossSession(leader, def, members, mode, lobbyTitle, minLevel, false);
    }

    private void startBossSession(Player leader, BossDefinition def, List<UUID> members, RaidMode mode,
            String lobbyTitle, int minLevel, boolean restoreLobbyAfterEnd) {
        if (leader == null || members == null || members.isEmpty())
            return;
        List<UUID> validMembers = new ArrayList<>();
        for (UUID uuid : members) {
            Player member = Bukkit.getPlayer(uuid);
            if (member == null || !member.isOnline() || !canPrepareBoss(member, def, true)) {
                for (UUID other : validMembers) {
                    Player p = Bukkit.getPlayer(other);
                    if (p != null)
                        p.sendMessage("§7[§9보스§7]§f입장 조건 확인 중 문제가 발생해 보스 입장이 취소되었습니다.");
                }
                return;
            }
            validMembers.add(uuid);
        }

        int room = findFreeRoom(def);
        if (room < 0) {
            leader.sendMessage("§c보스 방이 가득 차서 잠시 후 입장해주세요.");
            return;
        }
        RoomSlot slot = roomSlot(room);
        if (slot.world() == null) {
            leader.sendMessage("§c보스 월드를 찾을 수 없어 입장이 취소되었습니다.");
            return;
        }

        roomOccupants.put(room, leader.getUniqueId());
        for (UUID uuid : validMembers) {
            Player member = Bukkit.getPlayer(uuid);
            if (member != null)
                member.sendMessage("§7[§9보스§7]§f잠시 후 보스방에 입장합니다.");
        }

        forceLoadRoomChunks(slot, true);
        if (!roomExists(slot, def))
            generateRoom(slot, def);

        BossBar timerBar = BossBar.bossBar(
                Component.text("§c" + def.displayName() + " §f남은시간 §e" + formatSec(def.timeLimitSec())), 1f,
                BossBar.Color.RED, BossBar.Overlay.PROGRESS);
        BossBar hpBar = BossBar.bossBar(Component.text("§a[" + def.displayName() + "] HP: §f" + formatHp(def.maxHp())),
                1f, BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);
        BossSession s = new BossSession(leader.getUniqueId(), room, def, timerBar, hpBar);
        s.members.clear();
        s.members.addAll(validMembers);
        s.mode = mode == null ? RaidMode.BUS : mode;
        s.lobbyTitle = (lobbyTitle == null || lobbyTitle.isBlank()) ? "아무나 오세요" : lobbyTitle;
        s.minLevel = Math.max(1, minLevel);
        s.restoreLobbyAfterEnd = restoreLobbyAfterEnd;

        clearRoomEntities(s);

        for (UUID uuid : validMembers) {
            Player member = Bukkit.getPlayer(uuid);
            if (member == null || !member.isOnline() || !isInMainWorld(member.getWorld())) {
                cleanupSession(s, "보스 입장 전 위치가 변경되어 입장이 취소되었습니다.", false);
                return;
            }
        }

        for (UUID uuid : validMembers) {
            sessions.put(uuid, s);
            Player member = Bukkit.getPlayer(uuid);
            if (member == null)
                continue;
            member.showBossBar(timerBar);
            RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(member,
                    slot.center().add(0, 3, 0));
            if (BNAME_easyzombieking.equals(def.id()) && RPG_Server.getInstance().getQuestManager() != null) {
                RPG_Server.getInstance().getQuestManager().progress(member,
                        org.y0x79min.rPG_Server.QuestManager.QuestAction.BOSS_CHALLENGE_CLEAR_OR_VIEW);
            }
        }

        runSpawnCountdown(leader, s, def);
    }

    private void runSpawnCountdown(Player leader, BossSession s, BossDefinition def) {
        if (BNAME_THIRD_JOB_WITHER.equals(def.id())) {
            runThirdJobSpawnSequence(leader, s, def);
            return;
        }
        s.spawning = true;
        s.bar.progress(0f);
        for (UUID uuid : s.members) {
            Player member = Bukkit.getPlayer(uuid);
            if (member != null)
                member.showBossBar(s.bar);
        }

        for (int sec = 3; sec >= 1; sec--) {
            final int left = sec;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!sessions.containsValue(s) || s.bossId != null)
                    return;
                float progress = (4 - left) / 3f;
                s.bar.progress(Math.max(0f, Math.min(1f, progress)));
                s.bar.name(Component.text("§e" + left + "초 후 §c" + def.displayName() + "§f가 중앙에 생성됩니다."));
                for (UUID uuid : s.members) {
                    Player member = Bukkit.getPlayer(uuid);
                    if (member != null && member.isOnline()) {
                        member.sendTitle("§e" + left + "초 후", "§c" + def.displayName() + "§f가 중앙에 생성됩니다.", 0, 25, 0);
                    }
                }
            }, (3 - sec) * 20L);
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!sessions.containsValue(s))
                return;
            for (UUID uuid : s.members) {
                Player member = Bukkit.getPlayer(uuid);
                if (member == null || !member.isOnline()
                        || !isInBossRoom(member.getLocation(), roomSlot(s.roomIndex))) {
                    cleanupSession(s, "보스 소환 전 입장 검증에 실패했습니다.", true);
                    return;
                }
                member.showBossBar(s.hpBar);
            }
            spawnBoss(leader, s, def);
            s.spawning = false;
            if (!validateSession(s)) {
                cleanupSession(s, "보스전 오류가 발생하여 퇴장했습니다.", true);
            }
        }, 60L);
    }

    private void runThirdJobSpawnSequence(Player leader, BossSession s, BossDefinition def) {
        s.spawning = true;
        s.bar.progress(0f);
        s.hpBar.progress(0f);
        for (UUID uuid : s.members) {
            Player member = Bukkit.getPlayer(uuid);
            if (member != null) {
                member.showBossBar(s.bar);
            }
        }

        scheduleThirdJobTitle(s, 0L, "§c3차 전직관에게 §f지옥 보스들의 절규§c라는 아이템을 받았다.", "");
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!sessions.containsValue(s) || s.ending)
                return;
            for (UUID uuid : s.members) {
                Player member = Bukkit.getPlayer(uuid);
                if (member == null || !member.isOnline())
                    continue;
                member.sendTitle("§4사용하니 §4§l끔찍한 §4소리가 들린다.", "", 0, 35, 5);
                playThirdJobScream(member);
            }
        }, 60L);
        scheduleThirdJobTitle(s, 120L, "§c이 소리를 듣고 §4보스§c가 오는 소리가 들린다.", "§f전투를 준비하자.");

        for (int i = 1; i <= 3; i++) {
            final int step = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!sessions.containsValue(s) || s.ending)
                    return;
                s.hpBar.progress(step / 3f);
                for (UUID uuid : s.members) {
                    Player member = Bukkit.getPlayer(uuid);
                    if (member != null && member.isOnline()) {
                        member.showBossBar(s.hpBar);
                    }
                }
            }, 120L + (i - 1) * 20L);
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!sessions.containsValue(s) || s.ending)
                return;
            for (UUID uuid : s.members) {
                Player member = Bukkit.getPlayer(uuid);
                if (member == null || !member.isOnline()
                        || !isInBossRoom(member.getLocation(), roomSlot(s.roomIndex))) {
                    cleanupSession(s, "보스 소환 전 입장 검증에 실패했습니다.", true);
                    return;
                }
                member.showBossBar(s.hpBar);
            }
            spawnBoss(leader, s, def);
            s.spawning = false;
            if (!validateSession(s)) {
                cleanupSession(s, "보스전 오류가 발생하여 퇴장했습니다.", true);
            }
        }, 180L);
    }

    private void scheduleThirdJobTitle(BossSession s, long delay, String title, String subtitle) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!sessions.containsValue(s) || s.ending)
                return;
            for (UUID uuid : s.members) {
                Player member = Bukkit.getPlayer(uuid);
                if (member != null && member.isOnline()) {
                    member.sendTitle(title, subtitle, 0, 35, 5);
                }
            }
        }, delay);
    }

    private void playThirdJobScream(Player player) {
        Sound[] sounds = {
                Sound.ENTITY_GHAST_SCREAM,
                Sound.ENTITY_WITHER_AMBIENT,
                Sound.ENTITY_BLAZE_HURT,
                Sound.BLOCK_SOUL_SAND_BREAK
        };
        for (int i = 0; i < sounds.length; i++) {
            final int idx = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (player.isOnline()) {
                    player.playSound(player.getLocation(), sounds[idx], SoundCategory.HOSTILE, 0.9f,
                            0.55f + idx * 0.18f);
                }
            }, i * 2L);
        }
    }

    private void spawnBoss(Player p, BossSession s, BossDefinition def) {
        RoomSlot slot = roomSlot(s.roomIndex);

        Location spawn = slot.center().clone().add(0, 3, 0);

        LivingEntity le = (LivingEntity) spawn.getWorld().spawnEntity(
                spawn,
                s.def.entityType(),
                CreatureSpawnEvent.SpawnReason.CUSTOM);

        le.setPersistent(true);
        le.getPersistentDataContainer().set(bossOwnerKey, PersistentDataType.STRING, s.player.toString());
        le.getPersistentDataContainer().set(
                new NamespacedKey(plugin, "mob_is_boss"),
                PersistentDataType.BYTE,
                (byte) 1);

        if (le instanceof Zombie zombie) {
            zombie.setBaby(false);
        }
        if (le instanceof Wither wither) {
            hideVanillaBossBar(wither);
            wither.setInvulnerableTicks(0);
            Player target = firstOnlineMember(s);
            if (target != null) {
                wither.setTarget(target);
            }
        }
        if (le instanceof Mob mob) {
            Player target = firstOnlineMember(s);
            if (target != null) {
                mob.setTarget(target);
            }
        }

        int memberCount = Math.max(1, s.members.size());
        double maxHp = s.def.maxHp() * (s.mode == RaidMode.BUS ? memberCount : 1);
        double curHp = maxHp;
        double attack = s.def.attack();
        double defense = s.def.defense();

        double baseMove = 0.25;
        if (le.getAttribute(Attribute.MOVEMENT_SPEED) != null) {
            baseMove = le.getAttribute(Attribute.MOVEMENT_SPEED).getBaseValue();
        }
        double moveSpeed = s.def.moveSpeedMul() * baseMove;
        int exp = s.def.customExp();

        MonsterStats stats = new MonsterStats(
                s.def.level(),
                maxHp,
                curHp,
                defense,
                attack,
                moveSpeed,
                exp,
                true,
                s.def.accuracy(),
                s.def.evasion());

        MonsterInstance inst = RPG_Server.getInstance()
                .getMonsterManager()
                .createInstance(le, stats);
        if (le.getAttribute(Attribute.SCALE) != null) {
            le.getAttribute(Attribute.SCALE).setBaseValue(s.def.scale());
        }

        // 바닐라 체력은 껍데기만 유지
        if (le.getAttribute(Attribute.MAX_HEALTH) != null) {
            le.getAttribute(Attribute.MAX_HEALTH).setBaseValue(3.0);
            le.setHealth(3.0);
        }

        if (le.getAttribute(Attribute.MOVEMENT_SPEED) != null) {
            le.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(moveSpeed);
        }

        if (le.getAttribute(Attribute.FOLLOW_RANGE) != null) {
            le.getAttribute(Attribute.FOLLOW_RANGE).setBaseValue(50.0);
        }

        // 이지 좀비킹 스킬
        if (s.def.id().equals(BNAME_easyzombieking)) {
            inst.addSkill(new ZombieKingPickaxeThrowSkill(plugin));
            inst.addSkill(new ZombieKingBedrockFallSkill(plugin, 0.15));
        }
        // 이지 스켈킹 스킬
        else if (s.def.id().equals(BNAME_easyskeletonking)) {
            inst.addSkill(new EasySkeletonKingTripleTntArrowSkill(plugin));
            inst.addSkill(new EasySkeletonKingTntCartSkill(plugin, 0.15));
        }
        // 하드 좀비킹 스킬
        else if (s.def.id().equals(BNAME_hardzombieking)) {
            inst.addSkill(new ZombieKingPickaxeThrowSkill(plugin));
            inst.addSkill(new ZombieKingBedrockFallSkill(plugin, 0.25));
        } else if (s.def.id().equals(BNAME_hardskeletonking)) {
            inst.addSkill(new EasySkeletonKingTripleTntArrowSkill(plugin));
            inst.addSkill(new EasySkeletonKingTntCartSkill(plugin, 0.25));
        } else if (s.def.id().equals(BNAME_easybearking) || s.def.id().equals(BNAME_hardbearking)) {
            boolean hard = s.def.id().equals(BNAME_hardbearking);
            double attackMultiplier = hard ? 1.5 : 1.0;
            double finalMaxHealthDamage = hard ? 1.0 : 0.8;
            double snowstormRadiusMultiplier = hard ? 1.5 : 1.0;
            double snowstormDamageMultiplier = hard ? 3.0 : 1.0;
            int snowstormMaxTargets = hard ? 2 : Integer.MAX_VALUE;
            int iglooCount = hard ? 1 : 2;
            List<UUID> skillMembers = new ArrayList<>(s.members);
            Location skillRoomCenter = roomSlot(s.roomIndex).center().add(0.0, 1.0, 0.0);

            inst.addSkill(new PolarBearThunderFieldSkill(plugin, 40L * 20L, 5L * 20L,
                    attackMultiplier, skillMembers));
            inst.addSkill(new BearKingSuperJumpSkill(plugin, skillMembers, skillRoomCenter,
                    attackMultiplier, finalMaxHealthDamage, iglooCount));
            inst.addSkill(new BearKingSnowstormSkill(plugin, skillMembers,
                    snowstormRadiusMultiplier, snowstormDamageMultiplier, snowstormMaxTargets));
        } else if (s.def.id().equals(BNAME_easy_poison_witch) || s.def.id().equals(BNAME_hard_poison_witch)) {
            boolean hard = s.def.id().equals(BNAME_hard_poison_witch);
            List<UUID> skillMembers = new ArrayList<>(s.members);
            Location skillRoomCenter = roomSlot(s.roomIndex).center().add(0.0, 1.0, 0.0);

            inst.addSkill(new PoisonWitchMistSkill(plugin, skillMembers, hard));
            inst.addSkill(new PoisonWitchGlowSquidHealSkill(plugin, skillMembers, skillRoomCenter, hard));
            inst.addSkill(new PoisonWitchFrogSummonSkill(plugin, skillMembers, hard));
            inst.addSkill(new PoisonWitchScytheSlashSkill(plugin, skillMembers, hard));
        } else if (s.def.id().equals(BNAME_easy_big_bug) || s.def.id().equals(BNAME_hard_big_bug)) {
            boolean hard = s.def.id().equals(BNAME_hard_big_bug);
            List<UUID> skillMembers = new ArrayList<>(s.members);
            Location skillRoomCenter = roomSlot(s.roomIndex).center().add(0.0, 1.0, 0.0);

            applyBigBugGlow(le, ChatColor.RED);
            inst.addSkill(new StrongholdSilverfishBurrowBurstSkill(plugin, 5L * 20L,
                    (hard ? "hard" : "easy") + "_big_bug_burrow_burst", 3.0, 3.0));
            inst.addSkill(new StrongholdSilverfishSpineStormSkill(plugin, 15L * 20L,
                    (hard ? "hard" : "easy") + "_big_bug_spine_storm",
                    ROOM_RADIUS + 5.0, skillRoomCenter, 10L * 20L, 120L));
            inst.addSkill(new BigBugDripstoneSpikeSkill(plugin, skillMembers, hard));
        } else if (s.def.id().equals(BNAME_THIRD_JOB_WITHER)) {
            inst.addSkill(new ThirdJobWitherSoulTornadoSkill(plugin));
            inst.addSkill(new ThirdJobWitherSkullBarrageSkill(plugin));
            inst.addSkill(new ThirdJobWitherSkeletonSummonSkill(plugin));
            inst.addSkill(new ThirdJobWitherDarkBoltSkill(plugin));
        }

        applyEquipment(le, s.def);

        MonsterNameUtil.updateHpBar(le, stats);
        if (BNAME_THIRD_JOB_WITHER.equals(s.def.id()) && le instanceof Wither wither) {
            hideVanillaBossBar(wither);
        }

        s.bossId = le.getUniqueId();
        s.bossInstance = inst;
        updateHpBar(s);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (inst.getEntity().isDead()) {
                cleanupSession(s, "보스 소환에 실패했습니다.", true);
            } else {
                for (UUID uuid : s.members) {
                    Player member = Bukkit.getPlayer(uuid);
                    if (member != null)
                        member.sendMessage("§7[§9보스§7]§f보스를 제한 시간 내 처치하세요!");
                }
            }
        }, 3L);
    }

    private Player firstOnlineMember(BossSession s) {
        if (s == null)
            return null;
        for (UUID uuid : s.members) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline() && !player.isDead())
                return player;
        }
        return null;
    }

    private void applyEquipment(LivingEntity le, BossDefinition def) {
        EntityEquipment eq = le.getEquipment();
        if (eq == null)
            return;
        if (def.id().equals(BNAME_easyzombieking)) {
            ItemStack helmet = new ItemStack(Material.LEATHER_HELMET);
            ItemStack chest = new ItemStack(Material.LEATHER_CHESTPLATE);
            ItemStack legs = new ItemStack(Material.LEATHER_LEGGINGS);
            ItemStack boots = new ItemStack(Material.LEATHER_BOOTS);
            tintYellow(helmet);
            tintYellow(chest);
            tintYellow(legs);
            tintYellow(boots);
            eq.setHelmet(helmet);
            eq.setChestplate(chest);
            eq.setLeggings(legs);
            eq.setBoots(boots);
            eq.setItemInMainHand(new ItemStack(Material.STONE_PICKAXE));
        } else if (def.id().equals(BNAME_easyskeletonking)) {
            ItemStack helmet = new ItemStack(Material.LEATHER_HELMET);
            ItemStack chest = new ItemStack(Material.LEATHER_CHESTPLATE);
            ItemStack legs = new ItemStack(Material.LEATHER_LEGGINGS);
            ItemStack boots = new ItemStack(Material.LEATHER_BOOTS);
            tintRed(helmet);
            tintRed(chest);
            tintRed(legs);
            tintRed(boots);
            eq.setHelmet(helmet);
            eq.setChestplate(chest);
            eq.setLeggings(legs);
            eq.setBoots(boots);
            eq.setItemInMainHand(new ItemStack(Material.BOW));
        } else if (def.id().equals(BNAME_hardskeletonking)) {
            eq.setHelmet(new ItemStack(Material.DIAMOND_HELMET));
            eq.setChestplate(new ItemStack(Material.DIAMOND_CHESTPLATE));
            eq.setLeggings(new ItemStack(Material.DIAMOND_LEGGINGS));
            eq.setBoots(new ItemStack(Material.DIAMOND_BOOTS));
            eq.setItemInMainHand(new ItemStack(Material.BOW));
        } else if (def.id().equals(BNAME_easybearking) || def.id().equals(BNAME_hardbearking)) {
            // 북극곰은 장비를 들거나 착용하지 않는다.
        } else if (def.id().equals(BNAME_easy_poison_witch) || def.id().equals(BNAME_hard_poison_witch)) {
            // Witch boss uses its natural model.
        } else {
            eq.setHelmet(new ItemStack(Material.DIAMOND_HELMET));
            eq.setChestplate(new ItemStack(Material.DIAMOND_CHESTPLATE));
            eq.setLeggings(new ItemStack(Material.DIAMOND_LEGGINGS));
            eq.setBoots(new ItemStack(Material.DIAMOND_BOOTS));
            eq.setItemInMainHand(new ItemStack(Material.DIAMOND_PICKAXE));
        }
        eq.setHelmetDropChance(0f);
        eq.setChestplateDropChance(0f);
        eq.setLeggingsDropChance(0f);
        eq.setBootsDropChance(0f);
        eq.setItemInMainHandDropChance(0f);
    }

    private void tintYellow(ItemStack item) {
        if (!(item.getItemMeta() instanceof LeatherArmorMeta meta))
            return;
        meta.setColor(Color.YELLOW);
        item.setItemMeta(meta);
    }

    private void tintRed(ItemStack item) {
        if (!(item.getItemMeta() instanceof LeatherArmorMeta meta))
            return;
        meta.setColor(Color.RED);
        item.setItemMeta(meta);
    }

    private Map<UUID, List<RewardDrop>> rollAndGiveSessionRewards(BossSession s) {
        if (s.mode == RaidMode.CHALLENGE) {
            return rollAndGiveChallengeRewards(s);
        }

        Map<UUID, List<RewardDrop>> result = new LinkedHashMap<>();
        for (UUID uuid : new ArrayList<>(s.members)) {
            Player player = Bukkit.getPlayer(uuid);
            List<RewardDrop> rewards = rollRewards(s.def);
            result.put(uuid, rewards);
            if (player != null && player.isOnline()) {
                giveBossRewards(player, rewards);
                sendBossRewardMessages(player, rewards);
            }
        }
        return result;
    }

    private Map<UUID, List<RewardDrop>> rollAndGiveChallengeRewards(BossSession s) {
        Map<UUID, List<RewardDrop>> result = new LinkedHashMap<>();
        List<UUID> order = damageOrder(s);
        if (order.isEmpty())
            order = new ArrayList<>(s.members);
        for (UUID uuid : s.members) {
            result.put(uuid, new ArrayList<>());
        }

        List<RewardSlot> slots = challengeRewardSlots(s.def);
        Collections.shuffle(slots);

        int awardedIndex = 0;
        for (RewardSlot slot : slots) {
            UUID receiver = order.get(awardedIndex % order.size());
            PlayerState receiverState = plugin.getPlayerStateManager().getState(receiver);
            double chance = slot.chance() >= 1.0
                    ? 1.0
                    : LuckUtil.boostProbability(receiverState, slot.chance());
            if (Math.random() > chance)
                continue;
            mergeReward(result.computeIfAbsent(receiver, k -> new ArrayList<>()), slot.drop());
            awardedIndex++;
        }

        for (UUID uuid : new ArrayList<>(s.members)) {
            Player player = Bukkit.getPlayer(uuid);
            List<RewardDrop> rewards = result.getOrDefault(uuid, List.of());
            if (player != null && player.isOnline()) {
                giveBossRewards(player, rewards);
                sendBossRewardMessages(player, rewards);
            }
        }
        return result;
    }

    private List<UUID> damageOrder(BossSession s) {
        List<UUID> order = new ArrayList<>(s.members);
        Map<UUID, Double> damage = s.bossInstance == null ? Map.of() : s.bossInstance.getDamageByPlayer();
        order.sort((a, b) -> {
            int cmp = Double.compare(damage.getOrDefault(b, 0.0), damage.getOrDefault(a, 0.0));
            if (cmp != 0)
                return cmp;
            return Integer.compare(s.members.indexOf(a), s.members.indexOf(b));
        });
        return order;
    }

    private List<RewardSlot> challengeRewardSlots(BossDefinition def) {
        List<RewardSlot> slots = new ArrayList<>();
        if (def.id().equals(BNAME_easyzombieking)) {
            addSlots(slots, new RewardDrop(Material.DIAMOND, 1, null, 0, "강화전용 다이아"), 10, 1.0);
            addSlots(slots, new RewardDrop(Material.YELLOW_BUNDLE, 1, "MONEY", 1000, "1,000💰"), 3, 1.0);
            addSlots(slots, new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"), 1, 0.5);
            addSlots(slots, new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"), 1, 0.3);
            addSlots(slots, new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"), 1, 0.3);
            addSlots(slots, new RewardDrop(Material.CLOCK, 1, "ABILITY_POINT", 1, "어빌리티 포인트"), 10, 0.5);
        } else if (def.id().equals(BNAME_easyskeletonking)) {
            addSlots(slots, new RewardDrop(Material.DIAMOND, 1, null, 0, "강화전용 다이아"), 11, 1.0);
            addSlots(slots, new RewardDrop(Material.YELLOW_BUNDLE, 1, "MONEY", 1100, "1,100💰"), 3, 1.0);
            addSlots(slots, new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"), 1, 0.5);
            addSlots(slots, new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"), 1, 0.3);
            addSlots(slots, new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"), 1, 0.3);
            addSlots(slots, new RewardDrop(Material.CLOCK, 1, "ABILITY_POINT", 1, "어빌리티 포인트"), 10, 0.5);
        } else if (def.id().equals(BNAME_easybearking)) {
            addSlots(slots, new RewardDrop(Material.DIAMOND, 1, null, 0, "강화전용 다이아"), 12, 1.0);
            addSlots(slots, new RewardDrop(Material.YELLOW_BUNDLE, 1, "MONEY", 1200, "1,200💰"), 3, 1.0);
            addSlots(slots, new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"), 2, 0.5);
            addSlots(slots, new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"), 1, 0.3);
            addSlots(slots, new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"), 1, 0.3);
            addSlots(slots, new RewardDrop(Material.CLOCK, 1, "ABILITY_POINT", 1, "어빌리티 포인트"), 10, 0.5);
        } else if (def.id().equals(BNAME_hardzombieking)) {
            addSlots(slots, new RewardDrop(Material.NETHERITE_INGOT, 1, null, 0, "강화전용 네더"), 10, 1.0);
            addSlots(slots, new RewardDrop(Material.YELLOW_BUNDLE, 1, "MONEY", 1000, "1,000💰"), 10, 1.0);
            addSlots(slots, new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"), 1, 1.0);
            addSlots(slots, new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"), 2, 0.3);
            addSlots(slots, new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"), 1, 1.0);
            addSlots(slots, new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"), 1, 1.0);
            addSlots(slots, new RewardDrop(Material.CLOCK, 1, "ABILITY_POINT", 1, "어빌리티 포인트"), 50, 1.0);
        } else if (def.id().equals(BNAME_hardskeletonking)) {
            addSlots(slots, new RewardDrop(Material.NETHERITE_INGOT, 1, null, 0, "강화전용 네더"), 15, 1.0);
            addSlots(slots, new RewardDrop(Material.YELLOW_BUNDLE, 1, "MONEY", 1500, "1,500💰"), 10, 1.0);
            addSlots(slots, new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"), 2, 1.0);
            addSlots(slots, new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"), 3, 0.3);
            addSlots(slots, new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"), 1, 1.0);
            addSlots(slots, new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"), 1, 0.1);
            addSlots(slots, new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"), 1, 1.0);
            addSlots(slots, new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"), 1, 0.1);
            addSlots(slots, new RewardDrop(Material.CLOCK, 1, "ABILITY_POINT", 1, "어빌리티 포인트"), 60, 1.0);
        } else if (def.id().equals(BNAME_hardbearking)) {
            addSlots(slots, new RewardDrop(Material.NETHERITE_INGOT, 1, null, 0, "강화전용 네더"), 20, 1.0);
            addSlots(slots, new RewardDrop(Material.YELLOW_BUNDLE, 1, "MONEY", 2000, "2,000💰"), 10, 1.0);
            addSlots(slots, new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"), 3, 1.0);
            addSlots(slots, new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"), 4, 0.3);
            addSlots(slots, new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"), 1, 1.0);
            addSlots(slots, new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"), 1, 0.2);
            addSlots(slots, new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"), 1, 1.0);
            addSlots(slots, new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"), 1, 0.2);
            addSlots(slots, new RewardDrop(Material.CLOCK, 1, "ABILITY_POINT", 1, "어빌리티 포인트"), 70, 1.0);
        } else if (def.id().equals(BNAME_easy_poison_witch)) {
            addSlots(slots, new RewardDrop(Material.DIAMOND, 1, null, 0, "강화전용 다이아"), 13, 1.0);
            addSlots(slots, new RewardDrop(Material.YELLOW_BUNDLE, 1, "MONEY", 1300, "1,300💰"), 3, 1.0);
            addSlots(slots, new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"), 2, 0.5);
            addSlots(slots, new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"), 1, 0.3);
            addSlots(slots, new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"), 1, 0.3);
            addSlots(slots, new RewardDrop(Material.CLOCK, 1, "ABILITY_POINT", 1, "어빌리티 포인트"), 10, 0.5);
        } else if (def.id().equals(BNAME_hard_poison_witch)) {
            addSlots(slots, new RewardDrop(Material.NETHERITE_INGOT, 1, null, 0, "강화전용 네더"), 25, 1.0);
            addSlots(slots, new RewardDrop(Material.YELLOW_BUNDLE, 1, "MONEY", 2500, "2,500💰"), 10, 1.0);
            addSlots(slots, new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"), 3, 1.0);
            addSlots(slots, new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"), 5, 0.3);
            addSlots(slots, new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"), 1, 1.0);
            addSlots(slots, new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"), 1, 0.3);
            addSlots(slots, new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"), 1, 1.0);
            addSlots(slots, new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"), 1, 0.3);
            addSlots(slots, new RewardDrop(Material.CLOCK, 1, "ABILITY_POINT", 1, "어빌리티 포인트"), 80, 1.0);
        } else if (def.id().equals(BNAME_easy_big_bug)) {
            addSlots(slots, new RewardDrop(Material.DIAMOND, 1, null, 0, "강화전용 다이아"), 14, 1.0);
            addSlots(slots, new RewardDrop(Material.YELLOW_BUNDLE, 1, "MONEY", 1400, "1,400💰"), 3, 1.0);
            addSlots(slots, new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"), 3, 0.5);
            addSlots(slots, new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"), 1, 0.32);
            addSlots(slots, new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"), 1, 0.32);
            addSlots(slots, new RewardDrop(Material.CLOCK, 1, "ABILITY_POINT", 1, "어빌리티 포인트"), 11, 0.5);
        } else if (def.id().equals(BNAME_hard_big_bug)) {
            addSlots(slots, new RewardDrop(Material.NETHERITE_INGOT, 1, null, 0, "강화전용 네더"), 30, 1.0);
            addSlots(slots, new RewardDrop(Material.YELLOW_BUNDLE, 1, "MONEY", 2600, "2,600💰"), 10, 1.0);
            addSlots(slots, new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"), 3, 1.0);
            addSlots(slots, new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"), 5, 0.5);
            addSlots(slots, new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"), 1, 1.0);
            addSlots(slots, new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"), 1, 0.35);
            addSlots(slots, new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"), 1, 1.0);
            addSlots(slots, new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"), 1, 0.35);
            addSlots(slots, new RewardDrop(Material.CLOCK, 1, "ABILITY_POINT", 1, "어빌리티 포인트"), 85, 1.0);
            addSlots(slots, new RewardDrop(Material.ENCHANTED_BOOK, 1, "ABSORB_MATERIAL", 1, "흡수강화 전용재료"), 1, 0.5);
        } else {
            for (RewardDrop drop : def.drops()) {
                addSlots(slots, new RewardDrop(drop.material(), 1, drop.typeTag(), drop.value(), drop.label()),
                        drop.count(), 1.0);
            }
        }
        return slots;
    }

    private void addSlots(List<RewardSlot> slots, RewardDrop drop, int count, double chance) {
        for (int i = 0; i < count; i++) {
            slots.add(new RewardSlot(drop, chance));
        }
    }

    private void mergeReward(List<RewardDrop> rewards, RewardDrop add) {
        for (int i = 0; i < rewards.size(); i++) {
            RewardDrop cur = rewards.get(i);
            if (cur.material() == add.material()
                    && Objects.equals(cur.typeTag(), add.typeTag())
                    && cur.value() == add.value()
                    && Objects.equals(cur.label(), add.label())) {
                rewards.set(i, new RewardDrop(cur.material(), cur.count() + add.count(), cur.typeTag(), cur.value(),
                        cur.label()));
                return;
            }
        }
        rewards.add(add);
    }

    private List<RewardDrop> rollRewards(BossDefinition def) {
        List<RewardDrop> rewards = new ArrayList<>();
        if (def.id().equals(BNAME_easyzombieking)) {
            rewards.add(new RewardDrop(Material.DIAMOND, 10, null, 0, "강화전용 다이아"));
            rewards.add(new RewardDrop(Material.YELLOW_BUNDLE, 3, "MONEY", 1000, "1,000💰"));
            if (Math.random() < 0.5) {
                rewards.add(new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"));
            }
            if (Math.random() < 0.3) {
                rewards.add(new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"));
            }
            if (Math.random() < 0.3) {
                rewards.add(new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"));
            }
            int abilityPoints = 0;
            for (int i = 0; i < 10; i++) {
                if (Math.random() < 0.5)
                    abilityPoints++;
            }
            if (abilityPoints > 0)
                rewards.add(new RewardDrop(Material.CLOCK, abilityPoints, "ABILITY_POINT", 1, "어빌리티 포인트"));
        } else if (def.id().equals(BNAME_easyskeletonking)) {
            rewards.add(new RewardDrop(Material.DIAMOND, 11, null, 0, "강화전용 다이아"));
            rewards.add(new RewardDrop(Material.YELLOW_BUNDLE, 3, "MONEY", 1100, "1,100💰"));
            if (Math.random() < 0.5) {
                rewards.add(new RewardDrop(Material.END_CRYSTAL, 1, "ENERGY", 1, "에너지"));
            }
            if (Math.random() < 0.3) {
                rewards.add(new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"));
            }
            if (Math.random() < 0.3) {
                rewards.add(new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"));
            }
            int abilityPoints = 0;
            for (int i = 0; i < 10; i++) {
                if (Math.random() < 0.5)
                    abilityPoints++;
            }
            if (abilityPoints > 0)
                rewards.add(new RewardDrop(Material.CLOCK, abilityPoints, "ABILITY_POINT", 1, "어빌리티 포인트"));
        } else if (def.id().equals(BNAME_easybearking)) {
            rewards.add(new RewardDrop(Material.DIAMOND, 12, null, 0, "강화전용 다이아"));
            rewards.add(new RewardDrop(Material.YELLOW_BUNDLE, 3, "MONEY", 1200, "1,200💰"));
            int energy = 0;
            for (int i = 0; i < 2; i++) {
                if (Math.random() < 0.5)
                    energy++;
            }
            if (energy > 0)
                rewards.add(new RewardDrop(Material.END_CRYSTAL, energy, "ENERGY", 1, "에너지"));
            if (Math.random() < 0.3)
                rewards.add(new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"));
            if (Math.random() < 0.3)
                rewards.add(new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"));
            int abilityPoints = 0;
            for (int i = 0; i < 10; i++) {
                if (Math.random() < 0.5)
                    abilityPoints++;
            }
            if (abilityPoints > 0)
                rewards.add(new RewardDrop(Material.CLOCK, abilityPoints, "ABILITY_POINT", 1, "어빌리티 포인트"));
        } else if (def.id().equals(BNAME_hardzombieking)) {
            rewards.add(new RewardDrop(Material.NETHERITE_INGOT, 10, null, 0, "강화전용 네더"));
            rewards.add(new RewardDrop(Material.YELLOW_BUNDLE, 10, "MONEY", 1000, "1,000💰"));
            int energy = 1;
            for (int i = 0; i < 2; i++) {
                if (Math.random() < 0.3)
                    energy++;
            }
            rewards.add(new RewardDrop(Material.END_CRYSTAL, energy, "ENERGY", 1, "에너지"));
            rewards.add(new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"));
            rewards.add(new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"));
            rewards.add(new RewardDrop(Material.CLOCK, 50, "ABILITY_POINT", 1, "어빌리티 포인트"));
        } else if (def.id().equals(BNAME_hardskeletonking)) {
            rewards.add(new RewardDrop(Material.NETHERITE_INGOT, 15, null, 0, "강화전용 네더"));
            rewards.add(new RewardDrop(Material.YELLOW_BUNDLE, 10, "MONEY", 1500, "1,500💰"));
            int energy = 2;
            for (int i = 0; i < 3; i++) {
                if (Math.random() < 0.3)
                    energy++;
            }
            rewards.add(new RewardDrop(Material.END_CRYSTAL, energy, "ENERGY", 1, "에너지"));
            rewards.add(new RewardDrop(Material.PAPER, Math.random() < 0.1 ? 2 : 1, "SKILL_TICKET", 1, "스킬 뽑기권"));
            rewards.add(new RewardDrop(Material.BLUE_BUNDLE, Math.random() < 0.1 ? 2 : 1, "PET_TICKET", 1, "펫 뽑기권"));
            rewards.add(new RewardDrop(Material.CLOCK, 60, "ABILITY_POINT", 1, "어빌리티 포인트"));
        } else if (def.id().equals(BNAME_hardbearking)) {
            rewards.add(new RewardDrop(Material.NETHERITE_INGOT, 20, null, 0, "강화전용 네더"));
            rewards.add(new RewardDrop(Material.YELLOW_BUNDLE, 10, "MONEY", 2000, "2,000💰"));
            int energy = 3;
            for (int i = 0; i < 4; i++) {
                if (Math.random() < 0.3)
                    energy++;
            }
            rewards.add(new RewardDrop(Material.END_CRYSTAL, energy, "ENERGY", 1, "에너지"));
            int skillTickets = Math.random() < 0.2 ? 2 : 1;
            int petTickets = Math.random() < 0.2 ? 2 : 1;
            rewards.add(new RewardDrop(Material.PAPER, skillTickets, "SKILL_TICKET", 1, "스킬 뽑기권"));
            rewards.add(new RewardDrop(Material.BLUE_BUNDLE, petTickets, "PET_TICKET", 1, "펫 뽑기권"));
            rewards.add(new RewardDrop(Material.CLOCK, 70, "ABILITY_POINT", 1, "어빌리티 포인트"));
        } else if (def.id().equals(BNAME_easy_poison_witch)) {
            rewards.add(new RewardDrop(Material.DIAMOND, 13, null, 0, "강화전용 다이아"));
            rewards.add(new RewardDrop(Material.YELLOW_BUNDLE, 3, "MONEY", 1300, "1,300💰"));
            int energy = 0;
            for (int i = 0; i < 2; i++) {
                if (Math.random() < 0.5)
                    energy++;
            }
            if (energy > 0)
                rewards.add(new RewardDrop(Material.END_CRYSTAL, energy, "ENERGY", 1, "에너지"));
            if (Math.random() < 0.3)
                rewards.add(new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"));
            if (Math.random() < 0.3)
                rewards.add(new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"));
            int abilityPoints = 0;
            for (int i = 0; i < 10; i++) {
                if (Math.random() < 0.5)
                    abilityPoints++;
            }
            if (abilityPoints > 0)
                rewards.add(new RewardDrop(Material.CLOCK, abilityPoints, "ABILITY_POINT", 1, "어빌리티 포인트"));
        } else if (def.id().equals(BNAME_hard_poison_witch)) {
            rewards.add(new RewardDrop(Material.NETHERITE_INGOT, 25, null, 0, "강화전용 네더"));
            rewards.add(new RewardDrop(Material.YELLOW_BUNDLE, 10, "MONEY", 2500, "2,500💰"));
            int energy = 3;
            for (int i = 0; i < 5; i++) {
                if (Math.random() < 0.3)
                    energy++;
            }
            rewards.add(new RewardDrop(Material.END_CRYSTAL, energy, "ENERGY", 1, "에너지"));
            int skillTickets = Math.random() < 0.3 ? 2 : 1;
            int petTickets = Math.random() < 0.3 ? 2 : 1;
            rewards.add(new RewardDrop(Material.PAPER, skillTickets, "SKILL_TICKET", 1, "스킬 뽑기권"));
            rewards.add(new RewardDrop(Material.BLUE_BUNDLE, petTickets, "PET_TICKET", 1, "펫 뽑기권"));
            rewards.add(new RewardDrop(Material.CLOCK, 80, "ABILITY_POINT", 1, "어빌리티 포인트"));
        } else if (def.id().equals(BNAME_easy_big_bug)) {
            rewards.add(new RewardDrop(Material.DIAMOND, 14, null, 0, "강화전용 다이아"));
            rewards.add(new RewardDrop(Material.YELLOW_BUNDLE, 3, "MONEY", 1400, "1,400💰"));
            int energy = 0;
            for (int i = 0; i < 3; i++) {
                if (Math.random() < 0.5)
                    energy++;
            }
            if (energy > 0)
                rewards.add(new RewardDrop(Material.END_CRYSTAL, energy, "ENERGY", 1, "에너지"));
            if (Math.random() < 0.32)
                rewards.add(new RewardDrop(Material.PAPER, 1, "SKILL_TICKET", 1, "스킬 뽑기권"));
            if (Math.random() < 0.32)
                rewards.add(new RewardDrop(Material.BLUE_BUNDLE, 1, "PET_TICKET", 1, "펫 뽑기권"));
            int abilityPoints = 0;
            for (int i = 0; i < 11; i++) {
                if (Math.random() < 0.5)
                    abilityPoints++;
            }
            if (abilityPoints > 0)
                rewards.add(new RewardDrop(Material.CLOCK, abilityPoints, "ABILITY_POINT", 1, "어빌리티 포인트"));
        } else if (def.id().equals(BNAME_hard_big_bug)) {
            rewards.add(new RewardDrop(Material.NETHERITE_INGOT, 30, null, 0, "강화전용 네더"));
            rewards.add(new RewardDrop(Material.YELLOW_BUNDLE, 10, "MONEY", 2600, "2,600💰"));
            int hardEnergy = 3;
            for (int i = 0; i < 5; i++) {
                if (Math.random() < 0.5)
                    hardEnergy++;
            }
            rewards.add(new RewardDrop(Material.END_CRYSTAL, hardEnergy, "ENERGY", 1, "에너지"));
            rewards.add(new RewardDrop(Material.PAPER, Math.random() < 0.35 ? 2 : 1,
                    "SKILL_TICKET", 1, "스킬 뽑기권"));
            rewards.add(new RewardDrop(Material.BLUE_BUNDLE, Math.random() < 0.35 ? 2 : 1,
                    "PET_TICKET", 1, "펫 뽑기권"));
            rewards.add(new RewardDrop(Material.CLOCK, 85, "ABILITY_POINT", 1, "어빌리티 포인트"));
            if (Math.random() < 0.5)
                rewards.add(new RewardDrop(Material.ENCHANTED_BOOK, 1, "ABSORB_MATERIAL", 1, "흡수강화 전용재료"));
        } else {
            rewards.addAll(def.drops());
        }
        return rewards;
    }

    private void giveBossRewards(Player player, List<RewardDrop> rewards) {
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        boolean stateChanged = false;

        for (RewardDrop reward : rewards) {
            if ("MONEY".equals(reward.typeTag())) {
                RPG_Server.getInstance().getPlayerInfoManager().addMoney(player.getUniqueId(),
                        (long) reward.value() * reward.count());
            } else if ("ENERGY".equals(reward.typeTag())) {
                RPG_Server.getInstance().getPlayerInfoManager().addEnergyPoints(player.getUniqueId(),
                        reward.value() * reward.count());
            } else if ("SKILL_TICKET".equals(reward.typeTag())) {
                RPG_Server.getInstance().getPlayerInfoManager().addSkillDrawTickets(player.getUniqueId(),
                        reward.value() * reward.count());
            } else if ("PET_TICKET".equals(reward.typeTag())) {
                RPG_Server.getInstance().getPlayerInfoManager().addPetDrawTickets(player.getUniqueId(),
                        reward.value() * reward.count());
            } else if ("ABILITY_POINT".equals(reward.typeTag())) {
                RPG_Server.getInstance().getPlayerInfoManager().addAbilityPoints(player.getUniqueId(),
                        reward.value() * reward.count());
            } else if ("ABSORB_MATERIAL".equals(reward.typeTag())) {
                for (int i = 0; i < reward.count(); i++) {
                    giveAbsorbDedicatedMaterial(player);
                }
            } else if (isDedicatedResourceReward(reward)) {
                if (DedicatedEnhanceResource.add(state, dedicatedResource(reward), reward.count())) {
                    stateChanged = true;
                }
            } else {
                giveItem(player, new ItemStack(reward.material(), reward.count()));
            }
        }

        if (stateChanged) {
            plugin.getPlayerStateManager().getYmlManager().save(player, state);
        }
    }

    private void sendBossRewardMessages(Player player, List<RewardDrop> rewards) {
        for (RewardDrop reward : rewards) {
            player.sendMessage(bossRewardClaimMessage(player, reward));
        }
    }

    private Component bossRewardClaimMessage(Player player, RewardDrop reward) {
        String type = reward.typeTag();
        long amount = rewardAmount(reward);
        if ("MONEY".equals(type)) {
            long after = RPG_Server.getInstance().getPlayerInfoManager().getMoney(player);
            long before = Math.max(0L, after - amount);
            return bossRewardClaimMessage("골드", rewardIcon("💰", NamedTextColor.YELLOW), amount, before, after, "");
        }
        if ("ENERGY".equals(type)) {
            long after = RPG_Server.getInstance().getPlayerInfoManager().getEnergyPoints(player);
            long before = Math.max(0L, after - amount);
            return bossRewardClaimMessage("에너지", rewardIcon("⚡", NamedTextColor.GOLD), amount, before, after, "개");
        }
        if ("SKILL_TICKET".equals(type)) {
            long after = RPG_Server.getInstance().getPlayerInfoManager().getSkillDrawTickets(player);
            long before = Math.max(0L, after - amount);
            return bossRewardClaimMessage("스킬뽑기권", rewardIcon("📖", NamedTextColor.LIGHT_PURPLE), amount, before, after,
                    "개");
        }
        if ("PET_TICKET".equals(type)) {
            long after = RPG_Server.getInstance().getPlayerInfoManager().getPetDrawTickets(player);
            long before = Math.max(0L, after - amount);
            return bossRewardClaimMessage("펫뽑기권", rewardIcon("🐤", NamedTextColor.BLUE), amount, before, after, "개");
        }
        if ("ABILITY_POINT".equals(type)) {
            long after = RPG_Server.getInstance().getPlayerInfoManager().getAbilityPoints(player);
            long before = Math.max(0L, after - amount);
            return bossRewardClaimMessage("어빌리티 포인트", rewardIcon("♙", NamedTextColor.DARK_AQUA), amount, before, after,
                    "개");
        }
        if ("ABSORB_MATERIAL".equals(type)) {
            return bossPrefix()
                    .append(Component.text("흡수강화 전용재료 ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                    .append(Component.text(formatComma(amount), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                    .append(Component.text("개를 받았습니다.", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false));
        }
        if (isDedicatedResourceReward(reward)) {
            PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
            EnhanceInfo.Res res = dedicatedResource(reward);
            long after = DedicatedEnhanceResource.get(state, res);
            long before = Math.max(0L, after - amount);
            return bossResourceClaimMessage(res, (int) amount, before, after);
        }
        return bossPrefix()
                .append(Component.text(reward.label() + " ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text(formatComma(amount), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(Component.text("개를 받았습니다.", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false));
    }

    private Component bossResourceClaimMessage(EnhanceInfo.Res res, int amount, long before, long after) {
        Component sprite = dedicatedResourceSprite(res);

        return bossPrefix()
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

    private Component bossRewardClaimMessage(String label, Component icon, long amount, long before, long after,
            String unit) {
        return bossPrefix()
                .append(Component.text(label + " ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text(formatComma(amount), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(icon)
                .append(Component.text(unit + "를 받았습니다. ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                .append(Component.text("(보유량: ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(before), NamedTextColor.WHITE))
                .append(icon)
                .append(Component.text(" → ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(after), NamedTextColor.WHITE))
                .append(icon)
                .append(Component.text(")", NamedTextColor.GRAY));
    }

    private Component bossPrefix() {
        return Component.text("[", NamedTextColor.WHITE)
                .append(Component.text("보스", NamedTextColor.DARK_RED).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false));
    }

    private Component rewardIcon(String icon, NamedTextColor color) {
        return Component.text(icon, color).decoration(TextDecoration.BOLD, false);
    }

    private Component dedicatedResourceSprite(EnhanceInfo.Res res) {
        return DedicatedEnhanceResource.sprite(res).decoration(TextDecoration.BOLD, false);
    }

    private void giveItem(Player player, ItemStack stack) {
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(stack);
        if (!leftovers.isEmpty()) {
            for (ItemStack leftover : leftovers.values()) {
                player.getWorld().dropItemNaturally(player.getLocation(), leftover);
            }
        }
    }

    private void giveAbsorbDedicatedMaterial(Player player) {
        ItemStack item = createRandomAbsorbDedicatedMaterial();
        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(item);
        if (leftovers.isEmpty())
            return;

        List<ItemStack> lost = new ArrayList<>(leftovers.values());
        EnhancedItemGuardListener guard = plugin.getEnhancedItemGuardListener();
        if (guard != null) {
            guard.addLostItems(player.getUniqueId(), lost);
            player.sendMessage("§e[분실물] §f인벤토리 공간이 부족해 §a흡수강화 전용재료§f를 분실물 보관함으로 보냈습니다.");
            return;
        }

        for (ItemStack leftover : lost) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
    }

    private ItemStack createRandomAbsorbDedicatedMaterial() {
        EnumMap<EnhanceInfo.Res, Integer> resources = DedicatedEnhanceResource.newMap();
        int remaining = 100 / 5;
        for (int i = 0; i < remaining; i++) {
            EnhanceInfo.Res res = DedicatedEnhanceResource.ORDER.get(
                    (int) (Math.random() * DedicatedEnhanceResource.ORDER.size()));
            resources.put(res, resources.getOrDefault(res, 0) + 5);
        }

        int energyLevel = Math.random() < 0.8 ? 1 : 2;
        List<EquipmentAbsorb.DedicatedEnergySpec> specs = randomAbsorbEnergySpecs(energyLevel);
        return EquipmentAbsorb.createDedicatedMaterial(resources, energyLevel, specs);
    }

    private List<EquipmentAbsorb.DedicatedEnergySpec> randomAbsorbEnergySpecs(int energyLevel) {
        List<SpecialEnchant.EStat> pool = new ArrayList<>(Arrays.asList(
                SpecialEnchant.EStat.attack,
                SpecialEnchant.EStat.attackPercent,
                SpecialEnchant.EStat.critChance,
                SpecialEnchant.EStat.critDamage,
                SpecialEnchant.EStat.minDamage,
                SpecialEnchant.EStat.maxDamage,
                SpecialEnchant.EStat.moveSpeed,
                SpecialEnchant.EStat.attackSpeed,
                SpecialEnchant.EStat.maxHealth,
                SpecialEnchant.EStat.defense,
                SpecialEnchant.EStat.maxMana,
                SpecialEnchant.EStat.accuracy,
                SpecialEnchant.EStat.evasion,
                SpecialEnchant.EStat.bossMonsterDamage,
                SpecialEnchant.EStat.basicAttackDamage,
                SpecialEnchant.EStat.skillAttackDamage));
        Collections.shuffle(pool);

        List<EquipmentAbsorb.DedicatedEnergySpec> specs = new ArrayList<>();
        int count = Math.max(1, Math.min(energyLevel, pool.size()));
        for (int i = 0; i < count; i++) {
            specs.add(new EquipmentAbsorb.DedicatedEnergySpec(pool.get(i), Math.random() < 0.5));
        }
        return specs;
    }

    private void showSessionRewardDialogs(Collection<UUID> members, BossDefinition def,
            Map<UUID, List<RewardDrop>> rewards) {
        for (UUID uuid : new ArrayList<>(members)) {
            Player viewer = Bukkit.getPlayer(uuid);
            if (viewer == null || !viewer.isOnline())
                continue;
            openRewardDialog(viewer, def, rewards);
        }
    }

    private void openRewardDialog(Player viewer, BossDefinition def, Map<UUID, List<RewardDrop>> rewards) {
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text(def.displayName() + " 클리어!", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD), 760));
        body.add(DialogBody.plainMessage(Component.text("", NamedTextColor.WHITE), 760));
        body.add(DialogBody.plainMessage(Component.text("보상 목록", NamedTextColor.YELLOW)
                .decorate(TextDecoration.BOLD), 760));
        body.add(DialogBody.plainMessage(Component.text("", NamedTextColor.WHITE), 760));
        body.add(DialogBody.plainMessage(rewardHeaderLine(rewards), 760));

        int maxLines = rewards.values().stream().mapToInt(List::size).max().orElse(0);
        for (int i = 0; i < maxLines; i++) {
            body.add(DialogBody.plainMessage(rewardRowComponent(rewards, i), 760));
        }

        body.add(DialogBody.plainMessage(Component.text("", NamedTextColor.WHITE), 760));

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .width(120)
                .build();

        viewer.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text(def.displayName() + " 보상", NamedTextColor.GOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(body)
                        .build())
                .type(DialogType.notice(close))));
    }

    private Component rewardHeaderLine(Map<UUID, List<RewardDrop>> rewards) {
        Component line = Component.empty();
        for (UUID uuid : rewards.keySet()) {
            int width = 28;
            String name = displayNickname(uuid);
            int visible = visibleLength(name) + 2;
            line = line.append(Component.text("[", NamedTextColor.GRAY))
                    .append(nicknameComponent(uuid))
                    .append(Component.text("]", NamedTextColor.GRAY))
                    .append(Component.text(pad("", Math.max(2, width - visible)), NamedTextColor.GOLD));
        }
        return line;
    }

    private String plainRewardText(RewardDrop drop) {
        if ("MONEY".equals(drop.typeTag()))
            return "골드 " + formatComma(drop.value()) + " x" + drop.count();
        if ("ENERGY".equals(drop.typeTag()))
            return "에너지 " + formatComma(drop.value()) + " x" + drop.count();
        if ("SKILL_TICKET".equals(drop.typeTag()))
            return "스킬 뽑기권 " + formatComma(drop.value()) + " x" + drop.count();
        if ("PET_TICKET".equals(drop.typeTag()))
            return "펫 뽑기권 " + formatComma(drop.value()) + " x" + drop.count();
        if ("ABILITY_POINT".equals(drop.typeTag()))
            return "어빌리티 포인트 " + formatComma(drop.value()) + " x" + drop.count();
        if ("ABSORB_MATERIAL".equals(drop.typeTag()))
            return "흡수강화 전용재료 x" + drop.count();
        if (isDedicatedResourceReward(drop))
            return drop.label() + " 1 x" + formatComma(rewardAmount(drop));
        return drop.label() + " " + formatComma(rewardAmount(drop));
    }

    private Component rewardTextComponent(RewardDrop drop) {
        if ("MONEY".equals(drop.typeTag())) {
            return rewardText("골드", formatComma(drop.value()), "💰", drop.count(), NamedTextColor.YELLOW);
        }
        if ("ENERGY".equals(drop.typeTag())) {
            return rewardText("에너지", formatComma(drop.value()), "⚡", drop.count(), NamedTextColor.GOLD);
        }
        if ("SKILL_TICKET".equals(drop.typeTag())) {
            return rewardText("스킬 뽑기권", formatComma(drop.value()), "📖", drop.count(), NamedTextColor.LIGHT_PURPLE);
        }
        if ("PET_TICKET".equals(drop.typeTag())) {
            return rewardText("펫 뽑기권", formatComma(drop.value()), "🐤", drop.count(), NamedTextColor.BLUE);
        }
        if ("ABILITY_POINT".equals(drop.typeTag())) {
            return rewardText("어빌리티 포인트", formatComma(drop.value()), "🥇", drop.count(), NamedTextColor.DARK_AQUA);
        }
        if ("ABSORB_MATERIAL".equals(drop.typeTag())) {
            return Component.text("흡수강화 전용재료 ", NamedTextColor.AQUA)
                    .append(Component.text("1", NamedTextColor.WHITE))
                    .append(multiplier(drop.count()));
        }
        if (isDedicatedResourceReward(drop)) {
            return dedicatedRewardLine(dedicatedResource(drop), drop.label(), rewardAmount(drop),
                    dedicatedRewardColor(drop));
        }
        return Component.text(drop.label() + " x" + drop.count(), NamedTextColor.WHITE);
    }

    private Component rewardText(String name, String amount, String icon, int count, NamedTextColor color) {
        return Component.text(name + " ", color)
                .append(Component.text(amount, NamedTextColor.WHITE))
                .append(Component.text(icon, color))
                .append(multiplier(count));
    }

    private Component dedicatedRewardLine(EnhanceInfo.Res res, String label, long count, NamedTextColor color) {
        return Component.text(label + " ", color)
                .append(Component.text("1", NamedTextColor.WHITE))
                .append(dedicatedResourceSprite(res))
                .append(multiplier(count));
    }

    private Component multiplier(long count) {
        return Component.text(" x", NamedTextColor.GRAY).decorate(TextDecoration.BOLD)
                .append(Component.text(formatComma(count), NamedTextColor.GRAY).decorate(TextDecoration.BOLD));
    }

    private Component rewardRowComponent(Map<UUID, List<RewardDrop>> rewards, int index) {
        Component row = Component.empty();
        for (UUID uuid : rewards.keySet()) {
            List<RewardDrop> list = rewards.getOrDefault(uuid, List.of());
            if (index < list.size()) {
                RewardDrop drop = list.get(index);
                row = row.append(rewardTextComponent(drop))
                        .append(Component.text(pad("", Math.max(2, 28 - plainRewardText(drop).length())),
                                NamedTextColor.WHITE));
            } else {
                row = row.append(Component.text(pad("", 28), NamedTextColor.WHITE));
            }
        }
        return row;
    }

    private long rewardAmount(RewardDrop drop) {
        if (isDedicatedResourceReward(drop) || drop.typeTag() == null)
            return drop.count();
        return (long) drop.value() * drop.count();
    }

    private boolean isDedicatedResourceReward(RewardDrop drop) {
        return drop != null && drop.typeTag() == null && DedicatedEnhanceResource.fromMaterial(drop.material()) != null;
    }

    private EnhanceInfo.Res dedicatedResource(RewardDrop drop) {
        EnhanceInfo.Res res = DedicatedEnhanceResource.fromMaterial(drop.material());
        return res == null ? EnhanceInfo.Res.NETHER : res;
    }

    private String dedicatedRewardIcon(RewardDrop drop) {
        EnhanceInfo.Res res = dedicatedResource(drop);
        return res == EnhanceInfo.Res.DIAMOND ? "💎" : "◆";
    }

    private NamedTextColor dedicatedRewardColor(RewardDrop drop) {
        EnhanceInfo.Res res = dedicatedResource(drop);
        return res == EnhanceInfo.Res.DIAMOND ? NamedTextColor.AQUA : NamedTextColor.LIGHT_PURPLE;
    }

    private String formatComma(long value) {
        return String.format(Locale.KOREA, "%,d", value);
    }

    private Component legacy(String text) {
        return LEGACY.deserialize(text == null ? "" : text);
    }

    private Component bossTooltip(BossDefinition def, String clearText) {
        Component tooltip = Component.empty();
        if (clearText != null && !clearText.equals("미클리어")) {
            tooltip = tooltip.append(legacy("§d§o" + clearText + " 처치\n"));
        }
        return tooltip
                .append(legacy("§f보상\n"))
                .append(bossRewardTooltip(def))
                .append(legacy("\n\n§6§l몬스터 스탯\n"))
                .append(legacy("§7레벨: §f" + def.level() + "\n"))
                .append(legacy("§7공격력: §f" + formatStat(def.attack()) + "\n"))
                .append(legacy("§7체력: §f" + formatStat(def.maxHp()) + "\n"))
                .append(legacy("§7방어력: §f" + formatStat(def.defense()) + "\n"))
                .append(legacy("§7명중: §f" + formatStat(def.accuracy()) + "\n"))
                .append(legacy("§7회피: §f" + formatStat(def.evasion())));
    }

    private Component bossRewardTooltip(BossDefinition def) {
        if (def.id().equals(BNAME_easyzombieking)) {
            return dedicatedRewardTooltipLine(EnhanceInfo.Res.DIAMOND, "강화전용 다이아", 10, NamedTextColor.AQUA)
                    .append(Component.newline())
                    .append(tooltipRewardLine("골드", "1,000", "💰", 3, NamedTextColor.YELLOW))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("에너지", "1", "⚡", "50%", 1, NamedTextColor.GOLD))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("스킬 뽑기권", "1", "📖", "30%", 1, NamedTextColor.LIGHT_PURPLE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("펫 뽑기권", "1", "🐤", "30%", 1, NamedTextColor.BLUE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("어빌리티 포인트", "1", "🥇", "50%", 10, NamedTextColor.DARK_AQUA));
        }
        if (def.id().equals(BNAME_easyskeletonking)) {
            return dedicatedRewardTooltipLine(EnhanceInfo.Res.DIAMOND, "강화전용 다이아", 11, NamedTextColor.AQUA)
                    .append(Component.newline())
                    .append(tooltipRewardLine("골드", "1,100", "💰", 3, NamedTextColor.YELLOW))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("에너지", "1", "⚡", "50%", 1, NamedTextColor.GOLD))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("스킬 뽑기권", "1", "📖", "30%", 1, NamedTextColor.LIGHT_PURPLE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("펫 뽑기권", "1", "🐤", "30%", 1, NamedTextColor.BLUE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("어빌리티 포인트", "1", "🥇", "50%", 10, NamedTextColor.DARK_AQUA));
        }
        if (def.id().equals(BNAME_easybearking)) {
            return dedicatedRewardTooltipLine(EnhanceInfo.Res.DIAMOND, "강화전용 다이아", 12, NamedTextColor.AQUA)
                    .append(Component.newline())
                    .append(tooltipRewardLine("골드", "1,200", "💰", 3, NamedTextColor.YELLOW))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("에너지", "1", "⚡", "50%", 2, NamedTextColor.GOLD))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("스킬 뽑기권", "1", "📖", "30%", 1, NamedTextColor.LIGHT_PURPLE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("펫 뽑기권", "1", "🐤", "30%", 1, NamedTextColor.BLUE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("어빌리티 포인트", "1", "🥇", "50%", 10, NamedTextColor.DARK_AQUA));
        }
        if (def.id().equals(BNAME_hardzombieking)) {
            return dedicatedRewardTooltipLine(EnhanceInfo.Res.NETHER, "강화전용 네더", 10, NamedTextColor.LIGHT_PURPLE)
                    .append(Component.newline())
                    .append(tooltipRewardLine("골드", "1,000", "💰", 10, NamedTextColor.YELLOW))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("에너지", "1", "⚡", "100%", 1, NamedTextColor.GOLD))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("에너지", "1", "⚡", "30%", 2, NamedTextColor.GOLD))
                    .append(Component.newline())
                    .append(tooltipRewardLine("스킬 뽑기권", "1", "📖", 1, NamedTextColor.LIGHT_PURPLE))
                    .append(Component.newline()).append(tooltipRewardLine("펫 뽑기권", "1", "🐤", 1, NamedTextColor.BLUE))
                    .append(Component.newline())
                    .append(tooltipRewardLine("어빌리티 포인트", "1", "🥇", 50, NamedTextColor.DARK_AQUA));
        }
        if (def.id().equals(BNAME_hardskeletonking)) {
            return dedicatedRewardTooltipLine(EnhanceInfo.Res.NETHER, "강화전용 네더", 15, NamedTextColor.LIGHT_PURPLE)
                    .append(Component.newline())
                    .append(tooltipRewardLine("골드", "1,500", "💰", 10, NamedTextColor.YELLOW))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("에너지", "1", "⚡", "100%", 2, NamedTextColor.GOLD))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("에너지", "1", "⚡", "30%", 3, NamedTextColor.GOLD))
                    .append(Component.newline())
                    .append(tooltipRewardLine("스킬 뽑기권", "1", "📖", 1, NamedTextColor.LIGHT_PURPLE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("스킬 뽑기권", "1", "📖", "10%", 1, NamedTextColor.LIGHT_PURPLE))
                    .append(Component.newline()).append(tooltipRewardLine("펫 뽑기권", "1", "🐤", 1, NamedTextColor.BLUE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("펫 뽑기권", "1", "🐤", "10%", 1, NamedTextColor.BLUE))
                    .append(Component.newline())
                    .append(tooltipRewardLine("어빌리티 포인트", "1", "🥇", 60, NamedTextColor.DARK_AQUA));
        }
        if (def.id().equals(BNAME_hardbearking)) {
            return dedicatedRewardTooltipLine(EnhanceInfo.Res.NETHER, "강화전용 네더", 20, NamedTextColor.LIGHT_PURPLE)
                    .append(Component.newline())
                    .append(tooltipRewardLine("골드", "2,000", "💰", 10, NamedTextColor.YELLOW))
                    .append(Component.newline())
                    .append(tooltipRewardLine("에너지", "1", "⚡", 3, NamedTextColor.GOLD))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("에너지", "1", "⚡", "30%", 4, NamedTextColor.GOLD))
                    .append(Component.newline())
                    .append(tooltipRewardLine("스킬 뽑기권", "1", "📖", 1, NamedTextColor.LIGHT_PURPLE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("스킬 뽑기권", "1", "📖", "20%", 1, NamedTextColor.LIGHT_PURPLE))
                    .append(Component.newline())
                    .append(tooltipRewardLine("펫 뽑기권", "1", "🐤", 1, NamedTextColor.BLUE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("펫 뽑기권", "1", "🐤", "20%", 1, NamedTextColor.BLUE))
                    .append(Component.newline())
                    .append(tooltipRewardLine("어빌리티 포인트", "1", "🥇", 70, NamedTextColor.DARK_AQUA));
        }
        if (def.id().equals(BNAME_easy_poison_witch)) {
            return dedicatedRewardTooltipLine(EnhanceInfo.Res.DIAMOND, "강화전용 다이아", 13, NamedTextColor.AQUA)
                    .append(Component.newline())
                    .append(tooltipRewardLine("골드", "1,300", "💰", 3, NamedTextColor.YELLOW))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("에너지", "1", "⚡", "50%", 2, NamedTextColor.GOLD))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("스킬 뽑기권", "1", "📖", "30%", 1, NamedTextColor.LIGHT_PURPLE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("펫 뽑기권", "1", "🐤", "30%", 1, NamedTextColor.BLUE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("어빌리티 포인트", "1", "🥇", "50%", 10, NamedTextColor.DARK_AQUA));
        }
        if (def.id().equals(BNAME_hard_poison_witch)) {
            return dedicatedRewardTooltipLine(EnhanceInfo.Res.NETHER, "강화전용 네더", 25, NamedTextColor.LIGHT_PURPLE)
                    .append(Component.newline())
                    .append(tooltipRewardLine("골드", "2,500", "💰", 10, NamedTextColor.YELLOW))
                    .append(Component.newline())
                    .append(tooltipRewardLine("에너지", "1", "⚡", 3, NamedTextColor.GOLD))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("에너지", "1", "⚡", "30%", 5, NamedTextColor.GOLD))
                    .append(Component.newline())
                    .append(tooltipRewardLine("스킬 뽑기권", "1", "📖", 1, NamedTextColor.LIGHT_PURPLE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("스킬 뽑기권", "1", "📖", "30%", 1, NamedTextColor.LIGHT_PURPLE))
                    .append(Component.newline())
                    .append(tooltipRewardLine("펫 뽑기권", "1", "🐤", 1, NamedTextColor.BLUE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("펫 뽑기권", "1", "🐤", "30%", 1, NamedTextColor.BLUE))
                    .append(Component.newline())
                    .append(tooltipRewardLine("어빌리티 포인트", "1", "🥇", 80, NamedTextColor.DARK_AQUA));
        }
        if (def.id().equals(BNAME_easy_big_bug)) {
            return dedicatedRewardTooltipLine(EnhanceInfo.Res.DIAMOND, "강화전용 다이아", 14, NamedTextColor.AQUA)
                    .append(Component.newline())
                    .append(tooltipRewardLine("골드", "1,400", "💰", 3, NamedTextColor.YELLOW))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("에너지", "1", "⚡", "50%", 3, NamedTextColor.GOLD))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("스킬 뽑기권", "1", "📖", "32%", 1, NamedTextColor.LIGHT_PURPLE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("펫 뽑기권", "1", "🐤", "32%", 1, NamedTextColor.BLUE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("어빌리티 포인트", "1", "🥇", "50%", 11, NamedTextColor.DARK_AQUA));
        }
        if (def.id().equals(BNAME_hard_big_bug)) {
            return dedicatedRewardTooltipLine(EnhanceInfo.Res.NETHER, "강화전용 네더", 30, NamedTextColor.LIGHT_PURPLE)
                    .append(Component.newline())
                    .append(tooltipRewardLine("골드", "2,600", "💰", 10, NamedTextColor.YELLOW))
                    .append(Component.newline())
                    .append(tooltipRewardLine("에너지", "1", "⚡", 3, NamedTextColor.GOLD))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("에너지", "1", "⚡", "50%", 5, NamedTextColor.GOLD))
                    .append(Component.newline())
                    .append(tooltipRewardLine("스킬 뽑기권", "1", "📖", 1, NamedTextColor.LIGHT_PURPLE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("스킬 뽑기권", "1", "📖", "35%", 1, NamedTextColor.LIGHT_PURPLE))
                    .append(Component.newline())
                    .append(tooltipRewardLine("펫 뽑기권", "1", "🐤", 1, NamedTextColor.BLUE))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("펫 뽑기권", "1", "🐤", "35%", 1, NamedTextColor.BLUE))
                    .append(Component.newline())
                    .append(tooltipRewardLine("어빌리티 포인트", "1", "🥇", 85, NamedTextColor.DARK_AQUA))
                    .append(Component.newline())
                    .append(tooltipChanceRewardLine("흡수강화 전용재료", "1", "✦", "50%", 1, NamedTextColor.AQUA));
        }
        return legacy(def.tooltipReward());
    }

    private Component dedicatedRewardTooltipLine(EnhanceInfo.Res res, String label, int amount, NamedTextColor color) {
        return dedicatedRewardLine(res, label, amount, color);
    }

    private Component tooltipRewardLine(String name, String amount, String icon, int count, NamedTextColor color) {
        return Component.text(name + " ", color)
                .append(Component.text(amount, NamedTextColor.WHITE))
                .append(Component.text(icon, color))
                .append(multiplier(count));
    }

    private Component tooltipChanceRewardLine(String name, String amount, String icon, String chance, int count,
            NamedTextColor color) {
        return Component.text(name + " ", color)
                .append(Component.text(amount, NamedTextColor.WHITE))
                .append(Component.text(icon, color))
                .append(Component.text("(" + chance + ")", NamedTextColor.DARK_GRAY))
                .append(multiplier(count));
    }

    private String formatStat(double value) {
        long rounded = Math.round(value);
        if (Math.abs(value - rounded) < 0.0001) {
            return formatComma(rounded);
        }
        return String.format(Locale.KOREA, "%,.1f", value);
    }

    private void spawnRewards(Location loc, BossSession s) {
        int index = 0;
        for (UUID owner : new ArrayList<>(s.members)) {
            double angle = (Math.PI * 2.0 / Math.max(1, s.members.size())) * index++;
            Location ownerLoc = loc.clone().add(Math.cos(angle) * 0.8, 0, Math.sin(angle) * 0.8);
            spawnRewardSet(ownerLoc, s, owner);
        }
    }

    private void spawnRewardSet(Location loc, BossSession s, UUID owner) {
        World w = loc.getWorld();
        if (w == null)
            return;
        List<RewardDrop> finalDrops = new ArrayList<>(s.def.drops());

        for (RewardDrop drop : finalDrops) {
            for (int i = 0; i < drop.count(); i++) {
                ItemStack stack = new ItemStack(drop.material(), 1);
                ItemMeta meta = stack.getItemMeta();
                if (meta != null) {
                    meta.getPersistentDataContainer().set(rewardOwnerKey, PersistentDataType.STRING, owner.toString());
                    if (drop.typeTag() != null) {
                        meta.getPersistentDataContainer().set(rewardTypeKey, PersistentDataType.STRING, drop.typeTag());
                        meta.getPersistentDataContainer().set(rewardAmountKey, PersistentDataType.INTEGER,
                                drop.value());
                    }
                    stack.setItemMeta(meta);
                }
                Item item = w.dropItem(loc, stack);
                item.setPickupDelay(Integer.MAX_VALUE);
                item.setVelocity(new Vector(rand(-0.4, 0.4), rand(0.8, 1.2), rand(-0.4, 0.4)));

                TextDisplay td = w.spawn(item.getLocation().add(0, 0.5, 0), TextDisplay.class);
                td.text(Component.text(drop.label(), NamedTextColor.YELLOW));
                td.setBillboard(Display.Billboard.CENTER);

                new BukkitRunnable() {
                    int groundTicks = 0;

                    @Override
                    public void run() {
                        if (!item.isValid()) {
                            td.remove();
                            cancel();
                            return;
                        }
                        td.teleport(item.getLocation().add(0, 0.5, 0));
                        if (item.isOnGround())
                            groundTicks++;
                        if (groundTicks >= 20)
                            item.setPickupDelay(0);
                    }
                }.runTaskTimer(plugin, 0L, 1L);
            }
        }
    }

    private void startTicker() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (RaidLobby lobby : new ArrayList<>(raidLobbies.values())) {
                for (UUID uuid : new ArrayList<>(lobby.members)) {
                    Player member = Bukkit.getPlayer(uuid);
                    if (member == null || !member.isOnline()
                            || (!isInMainWorld(member.getWorld())
                                    && !isInBossWorld(member.getWorld())
                                    && !isChallenging(uuid))) {
                        leaveRaidLobby(uuid, member == null ? null : "기본 월드를 벗어나 보스 대기방에서 나갔습니다.", true);
                    }
                }
            }

            for (BossSession s : new LinkedHashSet<>(sessions.values())) {
                if (!isSessionMembersReady(s)) {
                    cleanupSession(s, "보스전 인원이 이탈하여 실패 처리되었습니다.", true);
                    continue;
                }
                if (hasDeadMember(s)) {
                    for (UUID uuid : s.members) {
                        Player p = Bukkit.getPlayer(uuid);
                        if (p != null)
                            p.setRespawnLocation(sessionExitLocation(s), true);
                    }
                    cleanupSession(s, "보스전에서 사망한 플레이어가 있어 실패 처리되었습니다.", true);
                    continue;
                }

                if (s.rewardLeftSeconds > 0) {
                    s.rewardLeftSeconds--;
                    s.bar.progress(Math.max(0f, Math.min(1f, s.rewardLeftSeconds / (float) REWARD_SECONDS)));
                    s.bar.name(Component.text("§6보상 획득 남은시간 §e" + formatSec(s.rewardLeftSeconds)));
                    if (s.rewardLeftSeconds <= 0) {
                        cleanupSession(s, "보상 시간이 종료되었습니다.", true);
                    }
                    continue;
                }

                if (s.spawning)
                    continue;

                s.leftSeconds--;
                if (s.leftSeconds <= 0) {
                    cleanupSession(s, "제한 시간이 종료되었습니다.", true);
                    continue;
                }
                s.bar.progress(Math.max(0f, Math.min(1f, s.leftSeconds / (float) s.def.timeLimitSec())));
                s.bar.name(Component.text("§c" + s.def.displayName() + " §f남은시간 §e" + formatSec(s.leftSeconds)));
            }
        }, 20L, 20L);
    }

    private void startWeeklyResetSync() {
        Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            MiningWorldManager mining = RPG_Server.getInstance().getMiningWorldManager();
            if (mining == null)
                return;
            ZonedDateTime anchor = mining.getCurrentWorldTime();
            if (anchor == null)
                return;
            String key = DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(anchor.toLocalDateTime());
            if (key.equals(store.getLastWeeklyResetKey()))
                return;
            store.clearWeeklyRecords();
            store.setLastWeeklyResetKey(key);
        }, 200L, 1200L);
    }

    private void clearRoomEntities(BossSession s) {
        RoomSlot slot = roomSlot(s.roomIndex);
        World world = slot.world();
        if (world == null)
            return;

        Collection<Entity> nearby = world.getNearbyEntities(
                slot.center(),
                ROOM_RADIUS + 3.0,
                ROOM_HEIGHT + 6.0,
                ROOM_RADIUS + 3.0);

        for (Entity entity : nearby) {
            if (entity == null || !entity.isValid())
                continue;

            // 플레이어는 제거하지 않음
            if (entity instanceof Player)
                continue;

            // 문 안내 텍스트는 유지
            if (entity instanceof TextDisplay && entity.getScoreboardTags().contains("boss_room_exit_text")) {
                continue;
            }

            // 실제 방 내부만 제거
            if (!isEntityInsideBossRoom(entity.getLocation(), slot))
                continue;

            entity.remove();
            RPG_Server.getInstance().getMonsterManager().removeInstance(entity);
        }
    }

    private boolean isEntityInsideBossRoom(Location l, RoomSlot s) {
        if (l.getWorld() == null || !l.getWorld().equals(s.center().getWorld()))
            return false;
        if (l.getY() < s.cy() - 3 || l.getY() > s.cy() + ROOM_HEIGHT + 3)
            return false;

        double dx = l.getX() - s.cx();
        double dz = l.getZ() - s.cz();
        return Math.hypot(dx, dz) <= (ROOM_RADIUS + 2.5);
    }

    private void forceLoadRoomChunks(RoomSlot slot, boolean force) {
        World world = slot.world();
        if (world == null)
            return;
        int minChunkX = (slot.cx() - ROOM_RADIUS - 8) >> 4;
        int maxChunkX = (slot.cx() + ROOM_RADIUS + 8) >> 4;
        int minChunkZ = (slot.cz() - ROOM_RADIUS - 8) >> 4;
        int maxChunkZ = (slot.cz() + ROOM_RADIUS + 8) >> 4;
        for (int cx = minChunkX; cx <= maxChunkX; cx++) {
            for (int cz = minChunkZ; cz <= maxChunkZ; cz++) {
                if (force)
                    world.loadChunk(cx, cz, true);
                world.setChunkForceLoaded(cx, cz, force);
            }
        }
    }

    private boolean isSessionMembersReady(BossSession s) {
        for (UUID uuid : s.members) {
            Player p = Bukkit.getPlayer(uuid);
            if (p == null || !p.isOnline())
                return false;
            if (!isInBossWorld(p.getWorld()))
                return false;
        }
        return true;
    }

    private boolean hasDeadMember(BossSession s) {
        for (UUID uuid : s.members) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.isDead())
                return true;
        }
        return false;
    }

    private boolean validateSession(BossSession s) {
        if (s == null || s.bossId == null || s.bossInstance == null)
            return false;
        Entity boss = Bukkit.getEntity(s.bossId);
        if (!(boss instanceof LivingEntity le) || !boss.isValid() || boss.isDead())
            return false;
        UUID owner = readBossOwner(le);
        if (!s.player.equals(owner))
            return false;
        if (sessions.get(s.player) != s)
            return false;
        MonsterInstance inst = RPG_Server.getInstance().getMonsterManager().getInstance(le);
        if (inst == null || inst != s.bossInstance || inst.getEntity() == null
                || !inst.getEntity().getUniqueId().equals(s.bossId)) {
            return false;
        }

        RoomSlot slot = roomSlot(s.roomIndex);
        Collection<Entity> nearby = slot.world().getNearbyEntities(
                slot.center(),
                ROOM_RADIUS + 3.0,
                ROOM_HEIGHT + 6.0,
                ROOM_RADIUS + 3.0);
        for (Entity entity : nearby) {
            if (!(entity instanceof LivingEntity living) || entity instanceof Player)
                continue;
            if (!isEntityInsideBossRoom(entity.getLocation(), slot))
                continue;
            if (entity.getUniqueId().equals(s.bossId))
                continue;
            if (isBigBug(s.def) && entity.getUniqueId().equals(s.bigBugSplitId)
                    && entity.getScoreboardTags().contains(BIG_BUG_SPLIT_TAG)) {
                continue;
            }
            if (BNAME_THIRD_JOB_WITHER.equals(s.def.id())
                    && entity.getScoreboardTags().contains(ThirdJobWitherSkeletonSummonSkill.SUMMON_TAG)) {
                continue;
            }
            if ((BNAME_easy_poison_witch.equals(s.def.id()) || BNAME_hard_poison_witch.equals(s.def.id()))
                    && (entity.getScoreboardTags().contains(PoisonWitchGlowSquidHealSkill.SUMMON_TAG)
                            || entity.getScoreboardTags().contains(PoisonWitchFrogSummonSkill.SUMMON_TAG))) {
                continue;
            }
            MonsterInstance other = RPG_Server.getInstance().getMonsterManager().getInstance(entity);
            UUID otherOwner = readBossOwner(living);
            if (other != null || otherOwner != null || entity.getScoreboardTags().contains("rpg_custom_mob")) {
                return false;
            }
        }
        return true;
    }

    public void endSession(UUID uuid, String message) {
        BossSession s = sessions.get(uuid);
        if (s == null)
            return;
        cleanupSession(s, message, true);
    }

    private void cleanupSession(BossSession s, String message, boolean teleportOut) {
        if (s == null || s.ending)
            return;
        s.ending = true;
        for (UUID memberId : new ArrayList<>(s.members)) {
            sessions.remove(memberId);
        }
        roomOccupants.remove(s.roomIndex);

        for (UUID memberId : new ArrayList<>(s.members)) {
            Player p = Bukkit.getPlayer(memberId);
            if (p != null && p.isOnline()) {
                p.hideBossBar(s.bar);
                p.hideBossBar(s.hpBar);
                if (teleportOut) {
                    Location out = sessionExitLocation(s);
                    if (p.isDead()) {
                        pendingBossRespawns.put(memberId, out);
                        p.setRespawnLocation(out, true);
                    } else {
                        RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p, out);
                    }
                }
                if (message != null)
                    p.sendMessage("§7[§9보스§7]§f" + message);
            }
        }

        if (s.bossId != null) {
            Entity e = Bukkit.getEntity(s.bossId);
            RPG_Server.getInstance().getMonsterManager().removeInstance(e);
            if (e != null && e.isValid())
                e.remove();
        }
        if (s.bigBugSplitId != null) {
            Entity e = Bukkit.getEntity(s.bigBugSplitId);
            RPG_Server.getInstance().getMonsterManager().removeInstance(e);
            if (e != null && e.isValid())
                e.remove();
            clearBigBugSplitState(s, false);
        }

        clearRoomEntities(s);
        forceLoadRoomChunks(roomSlot(s.roomIndex), false);
        restoreRaidLobbyAfterSession(s);
    }

    private void restoreRaidLobbyAfterSession(BossSession s) {
        if (!s.restoreLobbyAfterEnd || s.members.isEmpty())
            return;
        List<UUID> online = new ArrayList<>();
        for (UUID uuid : s.members) {
            Player p = Bukkit.getPlayer(uuid);
            if (p != null && p.isOnline())
                online.add(uuid);
        }
        if (online.isEmpty())
            return;
        UUID owner = online.contains(s.player) ? s.player : online.get(0);
        RaidLobby lobby = new RaidLobby(UUID.randomUUID(), s.def, owner, s.lobbyTitle, s.minLevel, s.mode);
        lobby.members.add(owner);
        for (UUID uuid : online) {
            if (!uuid.equals(owner))
                lobby.members.add(uuid);
        }
        raidLobbies.put(lobby.id, lobby);
        for (UUID uuid : lobby.members)
            lobbyByPlayer.put(uuid, lobby.id);
        Bukkit.getScheduler().runTaskLater(plugin, () -> showLobbyBar(lobby), 2L);
    }

    public boolean handleInvalidDamageTarget(Player player, LivingEntity target, MonsterInstance inst) {
        if (target == null || target instanceof Player)
            return false;
        if (target.getWorld() == null || !BOSS_WORLD.equals(target.getWorld().getName()))
            return false;

        UUID owner = readBossOwner(target);
        if (owner == null)
            return false;

        BossSession s = sessions.get(owner);
        if (s != null && isBigBug(s.def) && target.getUniqueId().equals(s.bigBugSplitId)
                && target.getScoreboardTags().contains(BIG_BUG_SPLIT_TAG)) {
            return false;
        }

        if (s == null || s.bossId == null || !s.bossId.equals(target.getUniqueId())) {
            if (target.isValid())
                target.remove();
            RPG_Server.getInstance().getMonsterManager().removeInstance(target);
            if (s != null)
                endSession(owner, "보스전 오류가 발생하여 퇴장했습니다.");
            return true;
        }

        if (inst == null || inst.getEntity() == null
                || !inst.getEntity().getUniqueId().equals(target.getUniqueId())) {
            endSession(owner, "보스전 오류가 발생하여 퇴장했습니다.");
            return true;
        }

        return false;
    }

    private UUID readBossOwner(LivingEntity target) {
        String ownerRaw = target.getPersistentDataContainer().get(bossOwnerKey, PersistentDataType.STRING);
        if (ownerRaw == null)
            return null;
        try {
            return UUID.fromString(ownerRaw);
        } catch (Exception ex) {
            return null;
        }
    }

    public void updateHpBarByEntity(Entity entity) {
        if (!(entity instanceof LivingEntity le))
            return;

        String ownerRaw = le.getPersistentDataContainer().get(bossOwnerKey, PersistentDataType.STRING);
        if (ownerRaw == null)
            return;

        UUID owner;
        try {
            owner = UUID.fromString(ownerRaw);
        } catch (Exception ex) {
            return;
        }

        BossSession s = sessions.get(owner);
        if (s == null)
            return;
        if (s.bossId == null || !s.bossId.equals(le.getUniqueId()))
            return;

        updateHpBar(s);
    }

    private void updateHpBar(BossSession s) {
        if (s.hpBar == null)
            return;
        if (s.bossId == null || s.bossInstance == null) {
            s.hpBar.name(Component.text("§a[" + s.def.displayName() + "] HP: §f0"));
            s.hpBar.progress(0f);
            return;
        }

        Entity entity = Bukkit.getEntity(s.bossId);
        if (!(entity instanceof LivingEntity) || !entity.isValid()) {
            s.hpBar.name(Component.text("§a[" + s.def.displayName() + "] HP: §f0"));
            s.hpBar.progress(0f);
            return;
        }

        double currentHp = Math.max(0.0, s.bossInstance.getStats().getCurrentHp());
        double maxHp = Math.max(1.0, s.bossInstance.getStats().getMaxHp());
        s.hpBar.name(Component.text("§a[" + s.def.displayName() + "] HP: §f" + formatHp(currentHp)));
        s.hpBar.progress((float) Math.max(0.0, Math.min(1.0, currentHp / maxHp)));
    }

    public void activateBigBugDamageReduction(UUID entityId, long ticks) {
        if (entityId == null || ticks <= 0L)
            return;
        long until = Bukkit.getCurrentTick() + ticks;
        for (BossSession s : sessions.values()) {
            if (!isBigBug(s.def))
                continue;
            if (entityId.equals(s.bossId)) {
                s.bigBugDamageReductionUntilTick = Math.max(s.bigBugDamageReductionUntilTick, until);
                return;
            }
        }
    }

    public double adjustBossChallengeIncomingDamage(LivingEntity target, double damage) {
        if (target == null || damage <= 0.0)
            return damage;
        UUID owner = readBossOwner(target);
        if (owner == null)
            return damage;
        BossSession s = sessions.get(owner);
        if (s == null || !isBigBug(s.def) || !target.getUniqueId().equals(s.bossId))
            return damage;
        if (Bukkit.getCurrentTick() <= s.bigBugDamageReductionUntilTick)
            return damage * 0.2;
        return damage;
    }

    private void checkBigBugSplit(BossSession s) {
        if (s == null || !isBigBug(s.def) || s.ending)
            return;
        if (s.bossInstance == null || s.bossId == null)
            return;
        double maxHp = Math.max(1.0, s.bossInstance.getStats().getMaxHp());
        double currentHp = Math.max(0.0, s.bossInstance.getStats().getCurrentHp());
        double ratio = currentHp / maxHp;
        if (s.bigBugSplitActive) {
            if (ratio <= 0.10) {
                absorbBigBugSplit(s, s.bigBugSplitId);
            }
            return;
        }
        if (s.bigBugNextSplitThreshold <= 0.0 || ratio > s.bigBugNextSplitThreshold)
            return;
        startBigBugSplit(s);
    }

    private void resetBigBugSplitThresholdFromHp(BossSession s) {
        if (s == null || s.bossInstance == null)
            return;
        double maxHp = Math.max(1.0, s.bossInstance.getStats().getMaxHp());
        double currentHp = Math.max(0.0, s.bossInstance.getStats().getCurrentHp());
        double ratio = currentHp / maxHp;
        if (ratio > 0.70) {
            s.bigBugNextSplitThreshold = 0.70;
        } else if (ratio > 0.40) {
            s.bigBugNextSplitThreshold = 0.40;
        } else {
            s.bigBugNextSplitThreshold = -1.0;
        }
    }

    private boolean isBigBug(BossDefinition def) {
        return def != null && (BNAME_easy_big_bug.equals(def.id()) || BNAME_hard_big_bug.equals(def.id()));
    }

    public void refreshGlowFor(Player viewer) {
        if (viewer == null)
            return;
        org.bukkit.scoreboard.Scoreboard board = viewer.getScoreboard();
        if (board == null)
            return;
        for (BossSession s : sessions.values()) {
            if (!isBigBug(s.def))
                continue;

            Entity boss = s.bossId == null ? null : Bukkit.getEntity(s.bossId);
            if (boss instanceof LivingEntity living && living.isValid() && !living.isDead()) {
                addBigBugGlowEntry(board, living, ChatColor.RED);
                living.setGlowing(true);
            }

            Entity split = s.bigBugSplitId == null ? null : Bukkit.getEntity(s.bigBugSplitId);
            if (split instanceof LivingEntity living && living.isValid() && !living.isDead()) {
                addBigBugGlowEntry(board, living, ChatColor.YELLOW);
                living.setGlowing(true);
            }
        }
    }

    private void applyBigBugGlow(LivingEntity entity, ChatColor color) {
        if (entity == null || !entity.isValid())
            return;
        entity.setGlowing(true);

        Set<org.bukkit.scoreboard.Scoreboard> boards = new HashSet<>();
        if (Bukkit.getScoreboardManager() != null) {
            boards.add(Bukkit.getScoreboardManager().getMainScoreboard());
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            org.bukkit.scoreboard.Scoreboard board = player.getScoreboard();
            if (board != null) {
                boards.add(board);
            }
        }
        for (org.bukkit.scoreboard.Scoreboard board : boards) {
            addBigBugGlowEntry(board, entity, color);
        }
    }

    private void addBigBugGlowEntry(org.bukkit.scoreboard.Scoreboard board, Entity entity, ChatColor color) {
        if (board == null || entity == null)
            return;
        String teamName = color == ChatColor.YELLOW ? "bc_big_bug_yellow" : "bc_big_bug_red";
        removeBigBugGlowEntry(board, entity);
        org.bukkit.scoreboard.Team team = board.getTeam(teamName);
        if (team == null) {
            team = board.registerNewTeam(teamName);
        }
        team.setColor(color);
        team.setOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY,
                org.bukkit.scoreboard.Team.OptionStatus.ALWAYS);
        team.addEntity(entity);
    }

    private void removeBigBugGlowEntry(org.bukkit.scoreboard.Scoreboard board, Entity entity) {
        if (board == null || entity == null)
            return;
        org.bukkit.scoreboard.Team red = board.getTeam("bc_big_bug_red");
        if (red != null) {
            red.removeEntity(entity);
        }
        org.bukkit.scoreboard.Team yellow = board.getTeam("bc_big_bug_yellow");
        if (yellow != null) {
            yellow.removeEntity(entity);
        }
    }

    private void startBigBugSplit(BossSession s) {
        Entity entity = Bukkit.getEntity(s.bossId);
        if (!(entity instanceof Silverfish main) || !main.isValid() || main.isDead())
            return;

        if (s.bigBugNextSplitThreshold >= 0.69) {
            s.bigBugNextSplitThreshold = 0.40;
        } else {
            s.bigBugNextSplitThreshold = -1.0;
        }
        s.bigBugSplitReady = false;
        s.bigBugSplitActive = true;
        interruptBossSkills(s.bossInstance);

        if (main instanceof Mob mob) {
            mob.setAI(false);
        }
        main.setVelocity(new Vector(0.0, 1.08, 0.0));
        main.getWorld().playSound(main.getLocation(), Sound.ENTITY_SILVERFISH_HURT, SoundCategory.HOSTILE, 1.3f, 0.45f);
        main.getWorld().spawnParticle(Particle.EXPLOSION, main.getLocation().add(0.0, 0.4, 0.0), 1);
        broadcastBigBugSplitWarning(s);

        Bukkit.getScheduler().runTaskLater(plugin, () -> spawnBigBugSplit(s, main), 10L);
    }

    private void spawnBigBugSplit(BossSession s, Silverfish main) {
        if (s.ending || !isBigBug(s.def) || !main.isValid() || main.isDead()) {
            s.bigBugSplitActive = false;
            return;
        }

        Location loc = main.getLocation().clone();
        Silverfish split = (Silverfish) loc.getWorld().spawnEntity(loc, EntityType.SILVERFISH,
                CreatureSpawnEvent.SpawnReason.CUSTOM);
        split.addScoreboardTag(BIG_BUG_SPLIT_TAG);
        split.setPersistent(true);
        split.setCustomName("분열된 빅버그");
        split.setCustomNameVisible(true);
        split.getPersistentDataContainer().set(bossOwnerKey, PersistentDataType.STRING, s.player.toString());
        split.getPersistentDataContainer().set(new NamespacedKey(plugin, "mob_is_boss"), PersistentDataType.BYTE,
                (byte) 1);

        if (split.getAttribute(Attribute.SCALE) != null) {
            split.getAttribute(Attribute.SCALE).setBaseValue(Math.max(0.1, s.def.scale() - 1.0));
        }
        applyBigBugGlow(split, ChatColor.YELLOW);
        if (split.getAttribute(Attribute.MAX_HEALTH) != null) {
            split.getAttribute(Attribute.MAX_HEALTH).setBaseValue(3.0);
            split.setHealth(3.0);
        }
        if (split.getAttribute(Attribute.MOVEMENT_SPEED) != null
                && main.getAttribute(Attribute.MOVEMENT_SPEED) != null) {
            split.getAttribute(Attribute.MOVEMENT_SPEED)
                    .setBaseValue(main.getAttribute(Attribute.MOVEMENT_SPEED).getBaseValue());
        }
        if (split.getAttribute(Attribute.FOLLOW_RANGE) != null) {
            split.getAttribute(Attribute.FOLLOW_RANGE).setBaseValue(50.0);
        }

        double maxHp = Math.max(1.0, s.bossInstance.getStats().getMaxHp() / 3.0);
        MonsterStats stats = new MonsterStats(
                Math.max(1, s.def.level() / 3),
                maxHp,
                maxHp,
                s.def.defense() / 3.0,
                s.def.attack() / 3.0,
                s.bossInstance.getStats().getMoveSpeed(),
                Math.max(0, s.def.customExp() / 3),
                true,
                s.def.accuracy() / 3.0,
                s.def.evasion() / 3.0);
        MonsterInstance splitInst = RPG_Server.getInstance().getMonsterManager().createInstance(split, stats);
        splitInst.addSkill(new StrongholdSilverfishBurrowBurstSkill(plugin, 5L * 20L,
                (s.def.id().equals(BNAME_hard_big_bug) ? "hard" : "easy") + "_big_bug_split_burrow_burst",
                3.0, 3.0));

        Player target = firstOnlineMember(s);
        if (target != null) {
            split.setTarget(target);
            main.setTarget(target);
        }
        MonsterNameUtil.updateHpBar(split, stats);

        s.bigBugSplitId = split.getUniqueId();
        s.bigBugSplitInstance = splitInst;

        Vector dir = main.getLocation().toVector().subtract(roomSlot(s.roomIndex).center().toVector()).setY(0.0);
        if (dir.lengthSquared() < 0.001) {
            double angle = Math.random() * Math.PI * 2.0;
            dir = new Vector(Math.cos(angle), 0.0, Math.sin(angle));
        }
        dir.normalize();
        main.setVelocity(dir.clone().multiply(0.85).setY(0.35));
        split.setVelocity(dir.clone().multiply(-0.85).setY(0.35));
        if (main instanceof Mob mob) {
            mob.setAI(true);
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> absorbBigBugSplit(s, split.getUniqueId()), 30L * 20L);
    }

    private void absorbBigBugSplit(BossSession s, UUID splitId) {
        if (s == null || s.ending || !isBigBug(s.def) || splitId == null || !splitId.equals(s.bigBugSplitId))
            return;
        Entity entity = Bukkit.getEntity(splitId);
        if (!(entity instanceof LivingEntity split) || !split.isValid() || split.isDead()) {
            clearBigBugSplitState(s, false);
            return;
        }

        double heal = s.bigBugSplitInstance == null ? 0.0
                : Math.max(0.0, s.bigBugSplitInstance.getStats().getCurrentHp());
        if (s.bossInstance != null) {
            MonsterStats stats = s.bossInstance.getStats();
            stats.setCurrentHp(Math.min(stats.getMaxHp(), stats.getCurrentHp() + heal));
        }

        RPG_Server.getInstance().getMonsterManager().removeInstance(split);
        split.remove();
        clearBigBugSplitState(s, false);
        resetBigBugSplitThresholdFromHp(s);
        updateHpBar(s);
        broadcastBigBugAbsorb(s, heal);
    }

    private void clearBigBugSplitState(BossSession s, boolean ready) {
        s.bigBugSplitActive = false;
        s.bigBugSplitId = null;
        s.bigBugSplitInstance = null;
        s.bigBugSplitReady = ready;
    }

    private void interruptBossSkills(MonsterInstance inst) {
        if (inst == null)
            return;
        for (org.y0x79min.rPG_Server.mobs.MonsterSkill skill : inst.getSkills()) {
            skill.cleanup(inst);
        }
        inst.setCasting(false);
        inst.setCastingSkillId(null);
        inst.setCastingEndTick(0L);
    }

    private void broadcastBigBugSplitWarning(BossSession s) {
        for (UUID uuid : s.members) {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || !player.isOnline())
                continue;
            player.sendTitle("§c§l분열된 빅버그를 30초안에 잡으세요",
                    "§f30초 후 본체가 흡수하여 분열된 빅버그의 남은 체력 만큼 회복합니다.", 5, 70, 10);
            player.sendMessage("§7[§9보스§7] §c분열된 빅버그를 30초안에 잡으세요");
            player.sendMessage("§7[§9보스§7] §f30초 후 본체가 흡수하여 분열된 빅버그의 남은 체력 만큼 회복합니다.");
        }
    }

    private void broadcastBigBugAbsorb(BossSession s, double heal) {
        for (UUID uuid : s.members) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                player.sendMessage("§7[§9보스§7] §c본체가 분열된 빅버그를 흡수해 §f" + formatHp(heal)
                        + "§c 만큼 회복했습니다.");
            }
        }
    }

    private String formatHp(double hp) {
        return String.format(Locale.KOREA, "%,.0f", hp);
    }

    public String getTopWeeklyBossName(UUID player) {
        int best = -1;
        String bestName = "없음";
        for (BossDefinition def : defs) {
            Long last = store.getLastClear(player, def.id());
            if (last == null)
                continue;
            if (def.score() > best) {
                best = def.score();
                bestName = def.displayName();
            }
        }
        return bestName;
    }

    public String getBossDisplayNameByScore(int score) {
        for (BossDefinition def : defs) {
            if (def.score() == score)
                return def.displayName();
        }
        return null;
    }

    private int findFreeRoom(BossDefinition def) {
        int first = BNAME_THIRD_JOB_WITHER.equals(def.id()) ? THIRD_JOB_ROOM_FIRST : NORMAL_ROOM_FIRST;
        int last = BNAME_THIRD_JOB_WITHER.equals(def.id()) ? THIRD_JOB_ROOM_LAST : NORMAL_ROOM_LAST;
        for (int i = first; i <= last; i++) {
            UUID occ = roomOccupants.get(i);
            if (occ == null)
                return i;
            Player p = Bukkit.getPlayer(occ);
            BossSession s = sessions.get(occ);
            if (p == null || !p.isOnline() || s == null || s.roomIndex != i || !isSessionMembersReady(s)) {
                if (s != null)
                    cleanupSession(s, null, true);
                else
                    roomOccupants.remove(i);
                return i;
            }
        }
        return -1;
    }

    private void hideVanillaBossBar(Wither wither) {
        if (wither == null)
            return;
        org.bukkit.boss.BossBar vanillaBar = wither.getBossBar();
        if (vanillaBar == null)
            return;
        vanillaBar.removeAll();
        vanillaBar.setVisible(false);
    }

    private boolean roomExists(RoomSlot slot, BossDefinition def) {
        return slot.world().getBlockAt(slot.cx(), slot.cy(), slot.cz() + ROOM_RADIUS).getType() == arenaBlock(def);
    }

    private void generateRoom(RoomSlot slot, BossDefinition def) {
        World w = slot.world();
        if (w == null)
            return;
        Material roomBlock = arenaBlock(def);

        int cx = slot.cx();
        int cy = slot.cy();
        int cz = slot.cz();

        for (int y = cy - 3; y <= cy + ROOM_HEIGHT + 3; y++) {
            for (int x = cx - ROOM_RADIUS - 3; x <= cx + ROOM_RADIUS + 3; x++) {
                for (int z = cz - ROOM_RADIUS - 3; z <= cz + ROOM_RADIUS + 3; z++) {
                    double dist = Math.hypot(x - cx, z - cz);

                    boolean wall = dist >= ROOM_RADIUS && dist <= ROOM_RADIUS + 3
                            && y >= cy && y <= cy + ROOM_HEIGHT;
                    boolean floor = y >= cy - 3 && y <= cy && dist <= ROOM_RADIUS + 3;
                    boolean ceil = y >= cy + ROOM_HEIGHT && y <= cy + ROOM_HEIGHT + 3
                            && dist <= ROOM_RADIUS + 3;

                    if (wall || floor || ceil) {
                        w.getBlockAt(x, y, z).setType(roomBlock, false);
                    } else if (dist < ROOM_RADIUS - 1 && y > cy && y < cy + ROOM_HEIGHT) {
                        w.getBlockAt(x, y, z).setType(Material.AIR, false);
                    }
                }
            }
        }

        // 인피니티 타워와 동일한 벽 조명
        for (int y = cy + 4; y <= cy + ROOM_HEIGHT - 2; y += 4) {
            for (int deg = 0; deg < 360; deg += 20) {
                int baseX = (int) Math.round(ROOM_RADIUS * Math.cos(Math.toRadians(deg)));
                int baseZ = (int) Math.round(ROOM_RADIUS * Math.sin(Math.toRadians(deg)));

                boolean diagonal = baseX != 0 || baseZ != 0;
                double radius = diagonal ? ROOM_RADIUS + 1 : ROOM_RADIUS;

                int x = cx + (int) Math.round(radius * Math.cos(Math.toRadians(deg)));
                int z = cz + (int) Math.round(radius * Math.sin(Math.toRadians(deg)));

                w.getBlockAt(x, y, z).setType(Material.SHROOMLIGHT, false);
            }
        }

        // 인피니티 타워와 동일한 바닥 조명 링
        int floorY = cy;
        placeFloorLightRing(w, cx, floorY, cz, 3, 60);
        placeFloorLightRing(w, cx, floorY, cz, 8, 30);
        placeFloorLightRing(w, cx, floorY, cz, 13, 20);
        placeFloorLightRing(w, cx, floorY, cz, 18, 15);

        createDoorAndSign(w, slot, new Vector(ROOM_RADIUS, 0, 0), BlockFace.WEST);
        createDoorAndSign(w, slot, new Vector(-ROOM_RADIUS, 0, 0), BlockFace.EAST);
        createDoorAndSign(w, slot, new Vector(0, 0, ROOM_RADIUS), BlockFace.NORTH);
        createDoorAndSign(w, slot, new Vector(0, 0, -ROOM_RADIUS), BlockFace.SOUTH);
    }

    private Material arenaBlock(BossDefinition def) {
        return def != null && BNAME_THIRD_JOB_WITHER.equals(def.id()) ? Material.NETHERRACK : Material.BEDROCK;
    }

    private void placeFloorLightRing(World w, int cx, int y, int cz, int radius, int stepDeg) {
        for (int deg = 0; deg < 360; deg += stepDeg) {
            int x = cx + (int) Math.round(radius * Math.cos(Math.toRadians(deg)));
            int z = cz + (int) Math.round(radius * Math.sin(Math.toRadians(deg)));

            Block block = w.getBlockAt(x, y, z);
            block.setType(Material.SHROOMLIGHT, false);
        }
    }

    private void createDoorAndSign(World w, RoomSlot slot, Vector offset, BlockFace facing) {
        int x = slot.cx() + offset.getBlockX();
        int y = slot.cy() + 1;
        int z = slot.cz() + offset.getBlockZ();

        Block lower = w.getBlockAt(x, y, z);
        Block upper = w.getBlockAt(x, y + 1, z);

        lower.setType(Material.IRON_DOOR, false);
        upper.setType(Material.IRON_DOOR, false);

        BlockFace doorFacing = facing.getOppositeFace();

        Door.Hinge hinge = switch (doorFacing) {
            case NORTH, EAST -> Door.Hinge.LEFT;
            case SOUTH, WEST -> Door.Hinge.RIGHT;
            default -> Door.Hinge.LEFT;
        };

        Door dl = (Door) lower.getBlockData();
        dl.setFacing(doorFacing);
        dl.setHalf(Bisected.Half.BOTTOM);
        dl.setHinge(hinge);
        lower.setBlockData(dl, false);

        Door du = (Door) upper.getBlockData();
        du.setFacing(doorFacing);
        du.setHalf(Bisected.Half.TOP);
        du.setHinge(hinge);
        upper.setBlockData(du, false);

        // 인피니티 타워와 동일하게 문 위 조명
        w.getBlockAt(x, y + 2, z).setType(Material.GLOWSTONE, false);

        Location textLoc = new Location(
                w,
                x + 0.5 + facing.getModX() * 0.6,
                y + 1.5,
                z + 0.5 + facing.getModZ() * 0.6);

        TextDisplay text = (TextDisplay) w.spawnEntity(textLoc, EntityType.TEXT_DISPLAY);
        text.text(Component.text("나가려면 우클릭", NamedTextColor.YELLOW));
        text.setBillboard(Display.Billboard.FIXED);
        text.setRotation(yawFromFacing(doorFacing), 0f);
        text.addScoreboardTag("boss_room_exit_text");
    }

    private float yawFromFacing(BlockFace face) {
        return switch (face) {
            case SOUTH -> 180f;
            case WEST -> -90f;
            case NORTH -> 0f;
            case EAST -> 90f;
            default -> 0f;
        };
    }

    @EventHandler(ignoreCancelled = true)
    public void onBossDamaged(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof LivingEntity le))
            return;
        String ownerRaw = le.getPersistentDataContainer().get(bossOwnerKey, PersistentDataType.STRING);
        if (ownerRaw == null)
            return;

        UUID owner;
        try {
            owner = UUID.fromString(ownerRaw);
        } catch (Exception ex) {
            return;
        }

        BossSession s = sessions.get(owner);
        if (s == null) {
            RPG_Server.getInstance().getMonsterManager().removeInstance(le);
            le.remove();
            return;
        }
        if (isBigBug(s.def) && le.getUniqueId().equals(s.bigBugSplitId)
                && le.getScoreboardTags().contains(BIG_BUG_SPLIT_TAG)) {
            return;
        }
        if (s.bossId == null || !s.bossId.equals(le.getUniqueId())) {
            cleanupSession(s, "보스전 오류가 발생하여 퇴장했습니다.", true);
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!validateSession(s)) {
                cleanupSession(s, "보스전 오류가 발생하여 퇴장했습니다.", true);
                return;
            }
            if (BNAME_THIRD_JOB_WITHER.equals(s.def.id()) && le instanceof Wither wither) {
                Player target = firstOnlineMember(s);
                if (target != null) {
                    wither.setTarget(target);
                }
            }
            updateHpBar(s);
            checkBigBugSplit(s);
        });
    }

    public boolean isChallenging(UUID uuid) {
        return sessions.containsKey(uuid);
    }

    public boolean hasClearedEasyZombieKing(UUID uuid) {
        return uuid != null && store.getLastClear(uuid, BNAME_easyzombieking) != null;
    }

    private boolean isInBossRoom(Location l, RoomSlot s) {
        if (l.getWorld() == null || !l.getWorld().equals(s.center().getWorld()))
            return false;
        if (l.getY() < s.cy() - 2 || l.getY() > s.cy() + ROOM_HEIGHT + 2)
            return false;

        double dx = l.getX() - s.cx();
        double dz = l.getZ() - s.cz();
        return Math.hypot(dx, dz) <= (ROOM_RADIUS - 0.5 + ROOM_LEEWAY);
    }

    private RoomSlot roomSlot(int idx) {
        int zero = idx - 1;
        int col = zero % 10;
        int row = zero / 10;
        int x = 1000 + (col * ROOM_SPACING);
        int z = 1000 + (row * ROOM_SPACING);
        return new RoomSlot(Bukkit.getWorld(BOSS_WORLD), x, 0, z);
    }

    public Location exitLocation() {
        return new Location(Bukkit.getWorld(MAIN_WORLD), -72.1, 41, 82.5);
    }

    private Location sessionExitLocation(BossSession s) {
        if (s != null && BNAME_THIRD_JOB_WITHER.equals(s.def.id())) {
            return new Location(Bukkit.getWorld(MAIN_WORLD), -6.0, 42.1, -71.8);
        }
        return exitLocation();
    }

    private boolean isInMainWorld(World w) {
        return w != null && MAIN_WORLD.equals(w.getName());
    }

    private boolean isInBossWorld(World w) {
        return w != null && BOSS_WORLD.equals(w.getName());
    }

    private void ensureBossWorld() {
        if (Bukkit.getWorld(BOSS_WORLD) != null)
            return;
        WorldCreator creator = new WorldCreator(BOSS_WORLD);
        creator.environment(World.Environment.NORMAL);
        creator.generator(new VoidChunkGenerator());
        World world = creator.createWorld();
        if (world == null)
            return;
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setTime(6000);
        world.setSpawnLocation(0, 64, 0);
    }

    private List<BossDefinition> createDefinitions() {
        // 이지 좀비킹 보상
        List<RewardDrop> easyZombieKingReword = new ArrayList<>();
        easyZombieKingReword.add(new RewardDrop(Material.DIAMOND, 10, null, 0, "강화전용 다이아"));
        easyZombieKingReword.add(new RewardDrop(Material.YELLOW_BUNDLE, 3, "MONEY", 1000, "1,000"));

        // 이지 스켈킹 보상
        List<RewardDrop> easySkeletonKingReword = new ArrayList<>();
        easySkeletonKingReword.add(new RewardDrop(Material.DIAMOND, 11, null, 0, "강화전용 다이아"));
        easySkeletonKingReword.add(new RewardDrop(Material.YELLOW_BUNDLE, 3, "MONEY", 1100, "1,100"));

        // 이지 베어킹 보상
        List<RewardDrop> easyBearKingReward = new ArrayList<>();
        easyBearKingReward.add(new RewardDrop(Material.DIAMOND, 12, null, 0, "강화전용 다이아"));
        easyBearKingReward.add(new RewardDrop(Material.YELLOW_BUNDLE, 3, "MONEY", 1200, "1,200"));

        // 하드 좀비킹 보상
        List<RewardDrop> hardZombieKingReword = new ArrayList<>();
        hardZombieKingReword.add(new RewardDrop(Material.NETHERITE_INGOT, 10, null, 0, "강화전용 네더"));
        hardZombieKingReword.add(new RewardDrop(Material.YELLOW_BUNDLE, 10, "MONEY", 1000, "1,000"));

        // 하드 스켈킹 보상
        List<RewardDrop> hardSkeletonKingReword = new ArrayList<>();
        hardSkeletonKingReword.add(new RewardDrop(Material.NETHERITE_INGOT, 15, null, 0, "강화전용 네더"));
        hardSkeletonKingReword.add(new RewardDrop(Material.YELLOW_BUNDLE, 10, "MONEY", 1500, "1,500"));

        // 하드 베어킹 보상
        List<RewardDrop> hardBearKingReward = new ArrayList<>();
        hardBearKingReward.add(new RewardDrop(Material.NETHERITE_INGOT, 20, null, 0, "강화전용 네더"));
        hardBearKingReward.add(new RewardDrop(Material.YELLOW_BUNDLE, 10, "MONEY", 2000, "2,000"));

        List<RewardDrop> easyPoisonWitchReward = new ArrayList<>();
        easyPoisonWitchReward.add(new RewardDrop(Material.DIAMOND, 13, null, 0, "강화전용 다이아"));
        easyPoisonWitchReward.add(new RewardDrop(Material.YELLOW_BUNDLE, 3, "MONEY", 1300, "1,300"));

        List<RewardDrop> hardPoisonWitchReward = new ArrayList<>();
        hardPoisonWitchReward.add(new RewardDrop(Material.NETHERITE_INGOT, 25, null, 0, "강화전용 네더"));
        hardPoisonWitchReward.add(new RewardDrop(Material.YELLOW_BUNDLE, 10, "MONEY", 2500, "2,500"));

        List<RewardDrop> easyBigBugReward = new ArrayList<>();
        easyBigBugReward.add(new RewardDrop(Material.DIAMOND, 14, null, 0, "강화전용 다이아"));
        easyBigBugReward.add(new RewardDrop(Material.YELLOW_BUNDLE, 3, "MONEY", 1400, "1,400"));

        List<RewardDrop> hardBigBugReward = new ArrayList<>();
        hardBigBugReward.add(new RewardDrop(Material.NETHERITE_INGOT, 30, null, 0, "강화전용 네더"));
        hardBigBugReward.add(new RewardDrop(Material.YELLOW_BUNDLE, 10, "MONEY", 2600, "2,600"));

        return List.of(
                new BossDefinition(
                        BNAME_easyzombieking,
                        "이지 좀비킹",
                        10,
                        ResetPolicy.DAILY,
                        600,
                        "§b§l강화전용 다이아 §f10§b💎\n§e골드 §f1,000§e💰 §7x5\n§6에너지 §f0~1§6⚡ §8(50%)\n§d스킬 뽑기권 §f0~1§d📖 §8(30%)\n§9펫 뽑기권 §f0~1§9🐤 §8(30%)\n§3어빌리티 포인트 §f0~10§3🥇 §8(각 50%)",
                        EntityType.ZOMBIE,
                        2.0,
                        100000,
                        50,
                        30,
                        10,
                        1.2,
                        50,
                        50,
                        100,
                        easyZombieKingReword),
                new BossDefinition(
                        BNAME_easyskeletonking,
                        "이지 스켈킹",
                        11,
                        ResetPolicy.DAILY,
                        600,
                        "§b§l강화전용 다이아 §f11§b💎\n§e골드 §f1,100§e💰 §7x5\n§6에너지 §f0~1§6⚡ §8(55%)\n§d스킬 뽑기권 §f0~1§d📖 §8(33%)\n§9펫 뽑기권 §f0~1§9🐤 §8(33%)\n§3어빌리티 포인트 §f0~10§3🥇 §8(각 55%)",
                        EntityType.SKELETON,
                        2.0,
                        150000,
                        80,
                        50,
                        15,
                        1.2,
                        70,
                        70,
                        120,
                        easySkeletonKingReword),
                new BossDefinition(
                        BNAME_easybearking,
                        "이지 베어킹",
                        12,
                        ResetPolicy.DAILY,
                        600,
                        "§b§l강화전용 다이아 §f12§b💎\n§e골드 §f1,200§e💰 §7x5",
                        EntityType.POLAR_BEAR,
                        2.0,
                        300_000,
                        120,
                        70,
                        20,
                        1.2,
                        100,
                        100,
                        200,
                        easyBearKingReward),
                new BossDefinition(
                        BNAME_hardzombieking,
                        "하드 좀비킹",
                        100,
                        ResetPolicy.WEEKLY,
                        1800,
                        "§d§l강화전용 네더 §f10§d◆\n§e골드 §f2,000§e💰 §7x10\n§6에너지 §f1~3§6⚡\n§d스킬 뽑기권 §f1§d📖\n§9펫 뽑기권 §f1§9🐤\n§3어빌리티 포인트 §f50§3🥇",
                        EntityType.ZOMBIE,
                        2.0,
                        1_000_000,
                        300,
                        100,
                        30,
                        1.2,
                        150,
                        150,
                        1000,
                        hardZombieKingReword),
                new BossDefinition(
                        BNAME_hardskeletonking,
                        "하드 스켈킹",
                        120,
                        ResetPolicy.WEEKLY,
                        1800,
                        "하드 스켈킹",
                        EntityType.SKELETON,
                        2.0,
                        3_000_000,
                        600,
                        200,
                        40,
                        1.2,
                        180,
                        180,
                        1200,
                        hardSkeletonKingReword),
                new BossDefinition(
                        BNAME_hardbearking,
                        "하드 베어킹",
                        140,
                        ResetPolicy.WEEKLY,
                        1800,
                        "§d§l강화전용 네더 §f20§d◆\n§e골드 §f4,000§e💰 §7x10",
                        EntityType.POLAR_BEAR,
                        2.0,
                        6_000_000,
                        1000,
                        300,
                        50,
                        1.2,
                        220,
                        220,
                        1400,
                        hardBearKingReward),
                new BossDefinition(
                        BNAME_easy_poison_witch,
                        "이지 독마녀",
                        13,
                        ResetPolicy.DAILY,
                        600,
                        "",
                        EntityType.WITCH,
                        2.0,
                        600_000,
                        150,
                        60,
                        25,
                        1.2,
                        80,
                        80,
                        250,
                        easyPoisonWitchReward),
                new BossDefinition(
                        BNAME_hard_poison_witch,
                        "하드 독마녀",
                        160,
                        ResetPolicy.WEEKLY,
                        1800,
                        "",
                        EntityType.WITCH,
                        2.0,
                        12_000_000,
                        2500,
                        500,
                        55,
                        1.2,
                        250,
                        250,
                        1600,
                        hardPoisonWitchReward),
                new BossDefinition(
                        BNAME_easy_big_bug,
                        "이지 빅버그",
                        14,
                        ResetPolicy.DAILY,
                        600,
                        "",
                        EntityType.SILVERFISH,
                        8.0,
                        1_000_000,
                        200,
                        80,
                        30,
                        1.2,
                        100,
                        100,
                        300,
                        easyBigBugReward),
                new BossDefinition(
                        BNAME_hard_big_bug,
                        "하드 빅버그",
                        180,
                        ResetPolicy.WEEKLY,
                        1800,
                        "",
                        EntityType.SILVERFISH,
                        8.0,
                        30_000_000,
                        4000,
                        700,
                        60,
                        1.2,
                        200,
                        300,
                        1800,
                        hardBigBugReward));
    }

    private BossDefinition thirdJobDefinition() {
        return new BossDefinition(
                BNAME_THIRD_JOB_WITHER,
                "지옥의 숨겨진 위더",
                0,
                ResetPolicy.DAILY,
                300,
                "",
                EntityType.WITHER,
                1.0,
                10_000_000,
                2000,
                500,
                60,
                1.0,
                100,
                100,
                0,
                List.of());
    }

    private double rand(double min, double max) {
        return min + (max - min) * Math.random();
    }

    private String formatSec(int sec) {
        return String.format("%02d:%02d", sec / 60, sec % 60);
    }

    public enum ResetPolicy {
        DAILY, WEEKLY, MONTHLY
    }

    private enum RaidMode {
        BUS("버스 모드", NamedTextColor.AQUA),
        CHALLENGE("챌린지 모드", NamedTextColor.LIGHT_PURPLE);

        private final String label;
        private final NamedTextColor color;

        RaidMode(String label, NamedTextColor color) {
            this.label = label;
            this.color = color;
        }
    }

    public record BossDefinition(
            String id,
            String displayName,
            int score,
            ResetPolicy resetPolicy,
            int timeLimitSec,
            String tooltipReward,
            EntityType entityType,
            double scale,
            double maxHp,
            double attack,
            double defense,
            int level,
            double moveSpeedMul,
            double accuracy,
            double evasion,
            int customExp,
            List<RewardDrop> drops) {
    }

    private record RewardDrop(Material material, int count, String typeTag, int value, String label) {
    }

    private record RewardSlot(RewardDrop drop, double chance) {
    }

    private record RoomSlot(World world, int cx, int cy, int cz) {
        public Location center() {
            return new Location(world, cx + 0.5, cy, cz + 0.5);
        }
    }

    private static class BossSession {
        private final UUID player;
        private final int roomIndex;
        private final BossDefinition def;
        private final BossBar bar;
        private final BossBar hpBar;
        private int leftSeconds;
        private int rewardLeftSeconds = 0;
        private UUID bossId;
        private MonsterInstance bossInstance;
        private final List<UUID> members = new ArrayList<>();
        private RaidMode mode = RaidMode.BUS;
        private String lobbyTitle = "아무나 오세요";
        private int minLevel = 1;
        private boolean restoreLobbyAfterEnd = false;
        private boolean spawning = false;
        private boolean ending = false;
        private boolean bigBugSplitReady = true;
        private boolean bigBugSplitActive = false;
        private UUID bigBugSplitId;
        private MonsterInstance bigBugSplitInstance;
        private long bigBugDamageReductionUntilTick = 0L;
        private double bigBugNextSplitThreshold = 0.70;

        private BossSession(UUID player, int roomIndex, BossDefinition def, BossBar bar, BossBar hpBar) {
            this.player = player;
            this.roomIndex = roomIndex;
            this.def = def;
            this.bar = bar;
            this.hpBar = hpBar;
            this.leftSeconds = def.timeLimitSec();
            this.members.add(player);
        }
    }

    private static class RaidLobby {
        private final UUID id;
        private final BossDefinition def;
        private UUID owner;
        private final String title;
        private final int minLevel;
        private final RaidMode mode;
        private final List<UUID> members = new ArrayList<>();
        private final BossBar bar = BossBar.bossBar(Component.text("보스 대기방"), 0f, BossBar.Color.BLUE,
                BossBar.Overlay.PROGRESS);
        private final long createdAt = System.currentTimeMillis();
        private boolean started = false;

        private RaidLobby(UUID id, BossDefinition def, UUID owner, String title, int minLevel, RaidMode mode) {
            this.id = id;
            this.def = def;
            this.owner = owner;
            this.title = title;
            this.minLevel = minLevel;
            this.mode = mode == null ? RaidMode.BUS : mode;
        }
    }
}
