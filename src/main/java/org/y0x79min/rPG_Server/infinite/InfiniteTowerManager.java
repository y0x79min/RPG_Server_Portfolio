package org.y0x79min.rPG_Server.infinite;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Door;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.AdminAccess;
import org.y0x79min.rPG_Server.AchievementManager;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.RankingManager;
import org.y0x79min.rPG_Server.cash.CashPurchaseFormat;
import org.y0x79min.rPG_Server.island.VoidChunkGenerator;
import org.y0x79min.rPG_Server.mobs.MobSpawner;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.skills.BlazeFlamePillarSkill;
import org.y0x79min.rPG_Server.mobs.skills.SkeletonTntArrowSkill;
import org.y0x79min.rPG_Server.mobs.skills.TowerGoldenAxeThrowSkill;
import org.y0x79min.rPG_Server.mobs.skills.TowerZombieRushSkill;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfo;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class InfiniteTowerManager implements Listener, CommandExecutor, TabCompleter {

    private static final long TOWER_PASS_PRICE = 6_900L;
    private final NamespacedKey TOWER_OWNER_KEY;

    private static final String MAIN_WORLD = "world";
    private static final String TOWER_WORLD = "InfiniteTowerWorld";
    private static final UUID TOWER_NPC_UUID = UUID.fromString("423022ea-ebf7-2019-9ebf-7f40e25439d4");
    private static final int MAX_ROOMS = 100;
    private static final int ROOM_SPACING = 1000;

    // 기본 제한시간 5분
    private static final int TIMER_SECONDS = 180;
    // 몹 처치시 +3초
    private static final int KILL_TIME_BONUS_SECONDS = 3;

    private static final int ROOM_RADIUS = 20;
    private static final int ROOM_HEIGHT = 20;

    private static final int FLOOR_CLEAR_FREEZE_TICKS = 60; // 1초
    private static final double ROOM_LEEWAY = 2.0;

    private final RPG_Server plugin;
    private final InfiniteTowerDataStore dataStore;
    private final MobSpawner mobSpawner;
    private final TowerGoldenAxeThrowSkill goldenAxeSkill;
    private final SkeletonTntArrowSkill towerTntArrowSkill;
    private final TowerZombieRushSkill towerZombieRushSkill;
    private final BlazeFlamePillarSkill towerBlazeFlamePillarSkill;

    private final Map<UUID, PlayerTowerData> playerData = new HashMap<>();
    private final Map<Integer, UUID> roomOccupants = new HashMap<>();
    private final Map<UUID, TowerSession> sessions = new HashMap<>();
    private final Map<UUID, Long> uiThrottle = new HashMap<>();

    private BukkitTask tickerTask;

    public InfiniteTowerManager(RPG_Server plugin, MobSpawner mobSpawner) {
        this.plugin = plugin;
        this.mobSpawner = mobSpawner;
        this.dataStore = new InfiniteTowerDataStore(plugin);
        this.goldenAxeSkill = new TowerGoldenAxeThrowSkill(plugin);
        this.towerTntArrowSkill = new SkeletonTntArrowSkill(plugin);
        this.towerZombieRushSkill = new TowerZombieRushSkill(plugin);
        this.towerBlazeFlamePillarSkill = new BlazeFlamePillarSkill(plugin);
        this.TOWER_OWNER_KEY = new NamespacedKey(plugin, "tower_owner");
        ensureTowerWorld();
        startTicker();
    }

    public boolean isChallenging(UUID uuid) {
        return sessions.containsKey(uuid);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.isOp()) {
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("플레이어만 사용할 수 있습니다.");
            return true;
        }
        if (args.length != 1) {
            sender.sendMessage("§c사용법: /시련의탑 <층수>");
            return true;
        }

        int floor;
        try {
            floor = Integer.parseInt(args[0]);
        } catch (NumberFormatException ex) {
            sender.sendMessage("§c층수는 숫자로 입력해주세요.");
            return true;
        }
        if (floor < 1) {
            sender.sendMessage("§c층수는 1 이상이어야 합니다.");
            return true;
        }

        adminStartAtFloor(player, floor);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.isOp()) {
            return List.of();
        }
        if (args.length == 1) {
            List<String> floors = List.of("1", "6", "11", "16", "21", "26");
            return floors.stream()
                    .filter(floor -> floor.startsWith(args[0]))
                    .toList();
        }
        return List.of();
    }

    public void shutdown() {
        if (tickerTask != null)
            tickerTask.cancel();
        for (UUID uuid : new ArrayList<>(sessions.keySet())) {
            endChallenge(uuid, true, "시련의 탑 입장이 취소되었습니다.");
        }
        despawnRemainingTowerMobs();
        playerData.values().forEach(dataStore::save);
        playerData.clear();
    }

    @EventHandler(ignoreCancelled = true)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (isInTowerWorld(p.getWorld())) {
            if (AdminAccess.isOwnerSpectator(p))
                return;
            RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p, exitLocation());
            // p.teleport(exitLocation());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent e) {
        Player p = e.getPlayer();

        if (!isInMainWorld(p.getWorld()))
            return;
        if (e.getCause() == PlayerPortalEvent.TeleportCause.END_PORTAL) {
            Location loc = p.getLocation();
            if (loc.getZ() > 70) {
                p.teleport(new Location(p.getWorld(), loc.getX() + 0.7, loc.getY(), loc.getZ() - 0.7, loc.getYaw(),
                        loc.getPitch()));
                Bukkit.getScheduler().runTaskLater(RPG_Server.getInstance(), () -> {
                    if (!p.isOnline())
                        return;
                    if (RPG_Server.getInstance().getBossChallengeManager() != null) {
                        RPG_Server.getInstance().getBossChallengeManager().openMainDialog(
                                p,
                                org.y0x79min.rPG_Server.bosschallenge.BossChallengeManager.ResetPolicy.DAILY);
                    }
                }, 1L);
            } else {
                p.teleport(new Location(p.getWorld(), 18.5, 108, 103.5, -180, 0));
                plugin.getPlayerStateManager().getAchievementManager().addProgress(p, "Water_pump", 1);
            }
            e.setCancelled(true);
            return;
        }
        e.setCancelled(true);
        p.teleport(new Location(p.getWorld(), p.getX() + 1, p.getY(), p.getZ(), p.getYaw(), p.getPitch()));
        Bukkit.getScheduler().runTaskLater(RPG_Server.getInstance(), () -> {
            if (!p.isOnline())
                return;
            openMainDialog(p, " ");
        }, 1L);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onNpc(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND)
            return;
        if (!(e.getRightClicked() instanceof LivingEntity npc))
            return;
        if (!npc.getUniqueId().equals(TOWER_NPC_UUID))
            return;
        if (!isInMainWorld(e.getPlayer().getWorld()))
            return;
        Player p = e.getPlayer();

        e.setCancelled(true);
        p.clearActiveItem();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline())
                return;
            p.clearActiveItem();
        });
        openMainDialog(e.getPlayer(), " ");
    }

    @EventHandler(ignoreCancelled = true)
    public void onQuit(PlayerQuitEvent e) {
        if (isChallenging(e.getPlayer().getUniqueId())) {
            endChallenge(e.getPlayer().getUniqueId(), true, null);
        }
        unloadData(e.getPlayer().getUniqueId());
    }

    @EventHandler(ignoreCancelled = true)
    public void onWorldMove(PlayerTeleportEvent e) {
        if (AdminAccess.isOwnerSpectator(e.getPlayer()))
            return;
        if (!isChallenging(e.getPlayer().getUniqueId()))
            return;
        if (e.getTo() == null || e.getTo().getWorld() == null)
            return;
        TowerSession s = sessions.get(e.getPlayer().getUniqueId());
        if (s == null || !s.playerInRoom)
            return;
        RoomSlot slot = roomSlot(s.roomIndex);
        if (!isInTowerRoom(e.getTo(), slot)) {
            endChallenge(e.getPlayer().getUniqueId(), false, "시련의 탑 바깥으로 떨어졌습니다.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onRoomDoorInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK)
            return;
        if (e.getClickedBlock() == null)
            return;
        if (!isChallenging(e.getPlayer().getUniqueId()))
            return;
        Material t = e.getClickedBlock().getType();
        if (t != Material.IRON_DOOR && t != Material.IRON_TRAPDOOR)
            return;
        e.setCancelled(true);
        openExitDialog(e.getPlayer());
    }

    @EventHandler(ignoreCancelled = true)
    public void onMoveWhileChallenging(PlayerMoveEvent e) {
        if (AdminAccess.isOwnerSpectator(e.getPlayer()))
            return;
        if (!isChallenging(e.getPlayer().getUniqueId()))
            return;
        if (e.getTo() == null)
            return;
        TowerSession s = sessions.get(e.getPlayer().getUniqueId());
        if (s == null || !s.playerInRoom)
            return;
        RoomSlot slot = roomSlot(s.roomIndex);
        if (!isInTowerRoom(e.getTo(), slot)) {
            endChallenge(e.getPlayer().getUniqueId(), false, "시련의 탑 바깥으로 떨어졌습니다.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTowerMobDeath(EntityDeathEvent e) {
        if (!(e.getEntity() instanceof LivingEntity le))
            return;

        PersistentDataContainer pdc = le.getPersistentDataContainer();
        String ownerRaw = pdc.get(TOWER_OWNER_KEY, PersistentDataType.STRING);
        if (ownerRaw == null || ownerRaw.isBlank())
            return;

        UUID ownerUuid;
        try {
            ownerUuid = UUID.fromString(ownerRaw);
        } catch (IllegalArgumentException ex) {
            return;
        }

        TowerSession s = sessions.get(ownerUuid);
        if (s == null)
            return;

        UUID deadId = le.getUniqueId();
        if (!s.spawnedMobs.remove(deadId))
            return;

        e.setDroppedExp(0);
        e.getDrops().clear();

        Player p = Bukkit.getPlayer(s.playerUuid);
        if (p != null && p.isOnline()) {
            addKillTimeBonus(s, KILL_TIME_BONUS_SECONDS);
            spawnTimeGainDisplay(le, KILL_TIME_BONUS_SECONDS);
        }

        if (s.spawnedMobs.isEmpty()) {
            if (p != null && p.isOnline()) {
                onFloorCleared(p, s);
            }
        }
    }

    public boolean isTowerMob(Entity entity) {
        if (!(entity instanceof LivingEntity le))
            return false;
        return le.getPersistentDataContainer().has(TOWER_OWNER_KEY, PersistentDataType.STRING);
    }

    private void startTicker() {
        tickerTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();

            for (UUID uuid : new ArrayList<>(sessions.keySet())) {
                Player p = Bukkit.getPlayer(uuid);
                TowerSession s = sessions.get(uuid);
                if (p == null || !p.isOnline() || s == null) {
                    endChallenge(uuid, true, null);
                    continue;
                }
                if (p.isDead()) {
                    endChallenge(uuid, false, "시련의 탑에서 사망하였습니다.");
                    p.setRespawnLocation(exitLocation(), true);
                    continue;
                }

                if (now < s.freezeUntilMillis) {
                    updateBossBar(s);
                    continue;
                }

                if (!s.floorStarted) {
                    continue;
                }

                s.leftSeconds--;
                if (s.leftSeconds <= 0) {
                    endChallenge(uuid, false, "시련의 탑 시간이 종료되었습니다.");
                    continue;
                }

                updateBossBar(s);
            }
        }, 20L, 20L);
    }

    private void updateBossBar(TowerSession s) {
        float progress = Math.max(0f, Math.min(1f, s.leftSeconds / (float) TIMER_SECONDS));
        s.bossBar.progress(progress);
        int min = s.leftSeconds / 60;
        int sec = s.leftSeconds % 60;
        s.bossBar.name(
                Component.text("§1§l시련의 탑§f[§9" + s.floor + "층§f] §1남은시간 §f§l" + String.format("%02d:%02d", min, sec)));
    }

    private void addKillTimeBonus(TowerSession s, int addSeconds) {
        s.leftSeconds = Math.min(TIMER_SECONDS, s.leftSeconds + addSeconds);
        updateBossBar(s);
    }

    private void spawnTimeGainDisplay(LivingEntity target, int seconds) {
        World world = target.getWorld();

        double height = target.getHeight();
        Location base = target.getLocation().add(0, Math.max(0.7, height * 0.5), 0);

        double jitterX = ThreadLocalRandom.current().nextDouble(-0.15, 0.15);
        double jitterZ = ThreadLocalRandom.current().nextDouble(-0.15, 0.15);
        Location spawnLoc = base.add(jitterX, 0, jitterZ);

        TextDisplay td = (TextDisplay) world.spawnEntity(spawnLoc, EntityType.TEXT_DISPLAY);

        Component text = Component.text("Time ", NamedTextColor.AQUA)
                .append(Component.text("+", NamedTextColor.WHITE))
                .append(Component.text(String.valueOf(seconds), NamedTextColor.YELLOW).decorate(TextDecoration.BOLD));

        td.text(text);
        td.setBillboard(Display.Billboard.CENTER);
        td.setShadowed(true);
        td.setSeeThrough(true);
        td.setAlignment(TextDisplay.TextAlignment.CENTER);
        td.setLineWidth(120);

        Transformation scale = new Transformation(
                new Vector3f(0, 0, 0), new Quaternionf(),
                new Vector3f(1.2f, 1.2f, 1.2f), new Quaternionf());
        td.setTransformation(scale);

        new BukkitRunnable() {
            int lived = 0;

            @Override
            public void run() {
                if (!td.isValid()) {
                    cancel();
                    return;
                }

                double up = 0.035;
                double swayX = ThreadLocalRandom.current().nextDouble(-0.01, 0.01);
                double swayZ = ThreadLocalRandom.current().nextDouble(-0.01, 0.01);

                td.teleport(td.getLocation().add(swayX, up, swayZ));

                lived++;
                if (lived >= 20) {
                    td.remove();
                    cancel();
                }
            }
        }.runTaskTimer(RPG_Server.getInstance(), 0L, 1L);
    }

    private void openMainDialog(Player p, String msg) {
        PlayerTowerData data = getData(p.getUniqueId());
        boolean passActive = data.isPassActiveNow();

        List<DialogBody> body = new ArrayList<>();
        RankingManager rankingManager = RPG_Server.getInstance().getRankingManager();
        String rankText = rankingManager.getPlayerRankOrPercentText(RankingManager.TITLE_TOWER, p.getUniqueId());
        HoverEvent<Component> weeklyRewardHover = HoverEvent.showText(Component.text(
                "주간 보상 표\n" + rankingManager.getAllRewardInfoText(RankingManager.TITLE_TOWER)));

        Component towerInfoBody = Component.empty()
                .append(Component.text("§6오늘 최고 기록 §f§l" + data.todayBestFloor() + "§6층"))
                .append(Component.text("\n\n§b주간 기록: §f" + rankingManager.getTowerRank(p.getUniqueId()))
                        .hoverEvent(weeklyRewardHover))
                .append(Component.text("\n\n§b주간 랭킹: §f" + rankText)
                        .hoverEvent(weeklyRewardHover))
                .append(Component.text("\n\n§4보상은 매일 최고 층 기준으로 매일 받으실수있습니다. §f"))
                .append(Component.text("\n\n§6주간 초기화 전 남은시간을 가득 채워서 클리어 한 마지막층 -20(패스 유저는 -5) 층부터 도전가능합니다."));

        int regularStartFloor = regularStartFloor(data, passActive);
        if (regularStartFloor >= 2) {
            towerInfoBody = towerInfoBody.append(Component.text("\n§e입장시 시작 층수: §f§l" + regularStartFloor + "층"));
        }

        body.add(DialogBody.plainMessage(towerInfoBody, 500));
        body.add(DialogBody.plainMessage(towerRewardSummary(data), 560));

        List<ActionButton> buttons = new ArrayList<>();

        if (hasAnyUnclaimedReward(data)) {
            buttons.add(claimAllRewardButton());
        }
        buttons.add(enterTowerButton());
        if (passActive) {
            String left = formatRemaining(data.getPassRemainingMillis());
            buttons.add(ActionButton.builder(Component.text("§4§l패스 적용중"))
                    .width(120)
                    .tooltip(Component.text("보상을 2배로 획득합니다.\n퍼펙트 클리어 -5층부터 재도전합니다.\n남은시간: " + left))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (aud instanceof Player pl) {
                            openMainDialog(pl, "보상을 2배로 획득합니다.\n퍼펙트 클리어 -5층부터 재도전합니다.\n남은시간: " + left);
                        }
                    })))
                    .build());
        } else {
            buttons.add(ActionButton.builder(Component.text("§9§l패스 구매"))
                    .width(120)
                    .tooltip(Component.text("30일동안 시련의 탑 보상을 2배로 획득합니다.\n퍼펙트 클리어 -5층부터 재도전합니다."))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (aud instanceof Player pl) {
                            aud.closeDialog();
                            Bukkit.getScheduler().runTask(plugin, () -> openPassDialog(pl, " "));
                        }
                    })))
                    .build());
        }

        body.add(DialogBody.plainMessage(Component.text(msg, NamedTextColor.GREEN), 500));

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("시련의 탑 입장 도우미").color(TextColor.color(0x208A72)))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(buttons, close, 3)));
        p.showDialog(dialog);
    }

    private Component towerRewardSummary(PlayerTowerData data) {
        Component body = Component.empty()
                .append(rewardSummaryLine(
                        Component.text("강화 전용 8종 자원", NamedTextColor.WHITE).decorate(TextDecoration.BOLD)
                                .append(Component.text("[", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                                .append(DedicatedEnhanceResource.resourceSpritesCommaSeparated()
                                        .decoration(TextDecoration.BOLD, false))
                                .append(Component.text("]", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                                .append(Component.text(": ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD,
                                        false))
                                .append(Component.text(formatComma(data.unclaimedDedicatedResourceAmount()) + "개",
                                        NamedTextColor.WHITE).decorate(TextDecoration.BOLD)),
                        resourceRewardHover(data)))
                .append(Component.newline())
                .append(rewardSummaryLine(
                        rewardAmountLine("골드", "💰", NamedTextColor.YELLOW, data.unclaimedMoney()),
                        "§e§l골드 보상\n§7각 층 클리어마다 §f해당 층 x10§7 골드가 저장됩니다.\n\n§7보상의 저장기한은 없으며\n§7오늘 최고 기록을 클리어 할때마다 추가로 저장됩니다."))
                .append(Component.newline())
                .append(rewardSummaryLine(
                        rewardAmountLine("경험치", "✨", NamedTextColor.YELLOW, data.unclaimedExp()),
                        "§e§l경험치 보상\n§7각 층 클리어마다 §f50EXP (5층마다 50증가)§7 경험치가 저장됩니다.\n\n§7보상의 저장기한은 없으며\n§7오늘 최고 기록을 클리어 할때마다 추가로 저장됩니다."))
                .append(Component.newline())
                .append(rewardSummaryLine(
                        rewardAmountLine("에너지", "⚡", NamedTextColor.GOLD, data.unclaimedEnergy()),
                        "§e§l에너지 보상\n§75의 배수층 클리어마다 §f1§7개가 저장됩니다.\n\n§7보상의 저장기한은 없으며\n§7오늘 최고 기록을 클리어 할때마다 추가로 저장됩니다."))
                .append(Component.newline())
                .append(rewardSummaryLine(
                        rewardAmountLine("스킬뽑기권", "📖", NamedTextColor.LIGHT_PURPLE, data.unclaimedSkillDrawTickets()),
                        "§d§l스킬뽑기권 보상\n§710의 배수층 클리어마다 §f1§7개가 저장됩니다.\n\n§7보상의 저장기한은 없으며\n§7오늘 최고 기록을 클리어 할때마다 추가로 저장됩니다."))
                .append(Component.newline())
                .append(rewardSummaryLine(
                        rewardAmountLine("펫뽑기권", "🐤", NamedTextColor.BLUE, data.unclaimedPetDrawTickets()),
                        "§b§l펫뽑기권 보상\n§710의 배수층 클리어마다 §f1§7개가 저장됩니다.\n\n§7보상의 저장기한은 없으며\n§7오늘 최고 기록을 클리어 할때마다 추가로 저장됩니다."))
                .append(Component.newline())
                .append(rewardSummaryLine(
                        rewardAmountLine("어빌리티 포인트", "🥇", NamedTextColor.DARK_AQUA, data.unclaimedAbilityPoints()),
                        "§3§l어빌리티 포인트 보상\n§75의 배수층 클리어마다 §f해당 층§7개가 저장됩니다.\n\n§7보상의 저장기한은 없으며\n§7오늘 최고 기록을 클리어 할때마다 추가로 저장됩니다."));
        return body;
    }

    private Component rewardAmountLine(String label, String icon, NamedTextColor iconColor, long amount) {
        return Component.text(label, NamedTextColor.WHITE).decorate(TextDecoration.BOLD)
                .append(rewardIcon(icon, iconColor))
                .append(Component.text(": ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                .append(Component.text(formatComma(amount), NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(rewardIcon(icon, iconColor));
    }

    private Component towerPrefix() {
        return Component.text("[", NamedTextColor.WHITE)
                .append(Component.text("시련의탑", NamedTextColor.DARK_BLUE).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false));
    }

    private Component rewardIcon(String icon, NamedTextColor color) {
        return Component.text(icon, color).decoration(TextDecoration.BOLD, false);
    }

    private Component dedicatedResourceSprite(EnhanceInfo.Res res) {
        return DedicatedEnhanceResource.sprite(res).decoration(TextDecoration.BOLD, false);
    }

    private Component towerResourceClaimMessage(EnhanceInfo.Res res, int amount, int before, int after) {
        Component sprite = dedicatedResourceSprite(res);

        return towerPrefix()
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

    private Component towerRewardClaimMessage(String label,
            Component icon,
            long amount,
            long before,
            long after,
            String unit) {
        return towerPrefix()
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

    private Component towerResourceInfoMessage() {
        return towerPrefix()
                .append(Component.text("강화 전용 자원", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text("은 ", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                .append(Component.text("통합메뉴", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .append(Component.text("에서 확인 가능합니다.", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false));
    }

    private Component rewardSummaryLine(Component line, String hoverText) {
        return line.hoverEvent(Component.text(hoverText));
    }

    private String resourceRewardHover(PlayerTowerData data) {
        StringBuilder sb = new StringBuilder();
        sb.append("§e§l강화 전용 8종 자원 보상\n");
        sb.append("§7각 층 클리어마다 §f5(10층마다 5증가)§7개씩 보상이 저장됩니다.\n\n");
        sb.append("보상의 저장기한은 없으며\n오늘 최고 기록을 클리어 할때마다 추가로 저장됩니다.");
        return sb.toString();
    }

    private boolean hasAnyUnclaimedReward(PlayerTowerData data) {
        if (data.unclaimedDedicatedResourceAmount() > 0)
            return true;
        return data.unclaimedMoney() > 0
                || data.unclaimedExp() > 0
                || data.unclaimedEnergy() > 0
                || data.unclaimedSkillDrawTickets() > 0
                || data.unclaimedPetDrawTickets() > 0
                || data.unclaimedAbilityPoints() > 0;
    }

    private ActionButton claimAllRewardButton() {
        return ActionButton.builder(Component.text("보상 전체 수령", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .width(120)
                .tooltip(Component.text("저장된 시련의 탑 보상을 모두 수령합니다."))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl) {
                        claimAllRewards(pl);
                    }
                })))
                .build();
    }

    private ActionButton enterTowerButton() {
        return ActionButton.builder(Component.text("§f[§1§l시련의 탑 입장§f]"))
                .tooltip(Component.text("입장 제한은 없고\n하루기준 최고 층을 클리어할 때마다\n보상이 추가 저장됩니다."))
                .width(120)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl) {
                        aud.closeDialog();
                        tryEnter(pl);
                    }
                })))
                .build();
    }

    private void claimAllRewards(Player p) {
        PlayerTowerData data = getData(p.getUniqueId());
        PlayerState state = plugin.getPlayerStateManager().getState(p.getUniqueId());

        if (state == null) {
            openMainDialog(p, "플레이어 정보를 불러올 수 없습니다.");
            return;
        }

        if (!hasAnyUnclaimedReward(data)) {
            openMainDialog(p, "수령할 보상이 없습니다.");
            return;
        }

        if (data.unclaimedMoney() > 0 && plugin.getPlayerInfoManager() == null) {
            openMainDialog(p, "골드 지급에 실패했습니다.");
            return;
        }

        int dedicatedAmount = data.unclaimedDedicatedResourceAmount();
        for (EnhanceInfo.Res res : DedicatedEnhanceResource.ORDER) {
            int current = DedicatedEnhanceResource.get(state, res);

            if ((long) current + dedicatedAmount > DedicatedEnhanceResource.MAX_AMOUNT) {
                openMainDialog(p, res.matKo + " 강화 전용 자원 보유 한도를 초과합니다.");
                return;
            }
        }

        List<Component> rewardMessages = new ArrayList<>();

        long moneyAmount = data.unclaimedMoney();
        Long beforeMoney = null;
        Long afterMoney = null;

        if (moneyAmount > 0) {
            beforeMoney = plugin.getPlayerInfoManager().getMoney(p);

            boolean ok = plugin.getPlayerInfoManager().addMoney(p, moneyAmount);
            if (!ok) {
                openMainDialog(p, "골드 지급에 실패했습니다.");
                return;
            }

            afterMoney = plugin.getPlayerInfoManager().getMoney(p);
            data.setUnclaimedMoney(0);
        }

        boolean claimedDedicatedResource = false;

        if (dedicatedAmount > 0) {
            for (EnhanceInfo.Res res : DedicatedEnhanceResource.ORDER) {
                int before = DedicatedEnhanceResource.get(state, res);

                DedicatedEnhanceResource.add(state, res, dedicatedAmount);

                int after = DedicatedEnhanceResource.get(state, res);
                rewardMessages.add(towerResourceClaimMessage(res, dedicatedAmount, before, after));
            }
            data.setUnclaimedDedicatedResourceAmount(0);
            claimedDedicatedResource = true;
        }

        if (moneyAmount > 0 && beforeMoney != null && afterMoney != null) {
            rewardMessages.add(towerRewardClaimMessage(
                    "골드",
                    rewardIcon("💰", NamedTextColor.YELLOW),
                    moneyAmount,
                    beforeMoney,
                    afterMoney,
                    ""));
        }

        int expAmount = data.unclaimedExp();
        if (expAmount > 0) {
            long before = state.getExp();

            plugin.getPlayerStateManager().addExp(p, expAmount);

            long after = state.getExp();
            data.setUnclaimedExp(0);

            rewardMessages.add(towerRewardClaimMessage(
                    "경험치",
                    rewardIcon("✨", NamedTextColor.YELLOW),
                    expAmount,
                    before,
                    after,
                    ""));
        }

        int energyAmount = data.unclaimedEnergy();
        if (energyAmount > 0) {
            long before = state.getEnergyPoints();

            state.addEnergyPoints(energyAmount);

            long after = state.getEnergyPoints();
            data.setUnclaimedEnergy(0);

            rewardMessages.add(towerRewardClaimMessage(
                    "에너지",
                    rewardIcon("⚡", NamedTextColor.GOLD),
                    energyAmount,
                    before,
                    after,
                    "개"));
        }

        int skillTicketAmount = data.unclaimedSkillDrawTickets();
        if (skillTicketAmount > 0) {
            long before = state.getSkillDrawTickets();

            state.addSkillDrawTickets(skillTicketAmount);

            long after = state.getSkillDrawTickets();
            data.setUnclaimedSkillDrawTickets(0);

            rewardMessages.add(towerRewardClaimMessage(
                    "스킬뽑기권",
                    rewardIcon("📖", NamedTextColor.LIGHT_PURPLE),
                    skillTicketAmount,
                    before,
                    after,
                    "개"));
        }

        int petTicketAmount = data.unclaimedPetDrawTickets();
        if (petTicketAmount > 0) {
            long before = state.getPetDrawTickets();

            state.addPetDrawTickets(petTicketAmount);

            long after = state.getPetDrawTickets();
            data.setUnclaimedPetDrawTickets(0);

            rewardMessages.add(towerRewardClaimMessage(
                    "펫뽑기권",
                    rewardIcon("🐤", NamedTextColor.BLUE),
                    petTicketAmount,
                    before,
                    after,
                    "개"));
        }

        int abilityPointAmount = data.unclaimedAbilityPoints();
        if (abilityPointAmount > 0) {
            long before = state.getAbilityPoints();

            state.addAbilityPoints(abilityPointAmount);

            long after = state.getAbilityPoints();
            data.setUnclaimedAbilityPoints(0);

            rewardMessages.add(towerRewardClaimMessage(
                    "어빌리티 포인트",
                    rewardIcon("🥇", NamedTextColor.DARK_AQUA),
                    abilityPointAmount,
                    before,
                    after,
                    "개"));
        }

        plugin.getPlayerStateManager().getYmlManager().save(p, state);
        dataStore.save(data);

        for (Component message : rewardMessages) {
            p.sendMessage(message);
        }

        if (claimedDedicatedResource) {
            p.sendMessage(towerResourceInfoMessage());
        }

        openMainDialog(p, "저장된 보상을 모두 수령했습니다.");
    }

    private ActionButton moneyClaimButton(PlayerTowerData data, boolean passActive) {
        long amount = data.unclaimedMoney();
        String label = amount <= 0
                ? "§4보상 없음"
                : "§2§l" + formatComma(amount) + "§e💰 §f받기";
        return ActionButton.builder(CashPurchaseFormat.legacy(label))
                .width(90)
                .tooltip(CashPurchaseFormat.legacy("§e§l골드 보상 수령\n§7클릭하여 저장된 골드 보상을 획득합니다."))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl)
                        claimMoneyReward(pl);
                })))
                .build();
    }

    private ActionButton expClaimButton(PlayerTowerData data, boolean passActive) {
        int amount = data.unclaimedExp();
        String label = amount <= 0
                ? "§4보상 없음"
                : "§2§l" + formatComma(amount) + "§e✨ §f받기";
        return ActionButton.builder(CashPurchaseFormat.legacy(label))
                .width(90)
                .tooltip(CashPurchaseFormat.legacy("§e§l경험치 보상 수령\n§7클릭하여 저장된 경험치 보상을 획득합니다."))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl)
                        claimExpReward(pl);
                })))
                .build();
    }

    private ActionButton energyClaimButton(PlayerTowerData data, boolean passActive) {
        int amount = data.unclaimedEnergy();
        String label = amount <= 0
                ? "§4보상 없음"
                : "§2§l" + formatComma(amount) + "§e⚡ §f받기";
        return ActionButton.builder(CashPurchaseFormat.legacy(label))
                .width(90)
                .tooltip(CashPurchaseFormat.legacy("§e§l에너지 보상 수령\n§7클릭하여 저장된 에너지 보상을 획득합니다."))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl)
                        claimEnergyReward(pl);
                })))
                .build();
    }

    private ActionButton skillTicketClaimButton(PlayerTowerData data, boolean passActive) {
        int amount = data.unclaimedSkillDrawTickets();
        String label = amount <= 0
                ? "§4보상 없음"
                : "§2§l" + formatComma(amount) + "§d📖 §f받기";
        return ActionButton.builder(CashPurchaseFormat.legacy(label))
                .width(90)
                .tooltip(CashPurchaseFormat.legacy("§d§l스킬뽑기권 보상 수령\n§7클릭하여 저장된 스킬뽑기권 보상을 획득합니다."))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl)
                        claimSkillTicketReward(pl);
                })))
                .build();
    }

    private ActionButton petTicketClaimButton(PlayerTowerData data, boolean passActive) {
        int amount = data.unclaimedPetDrawTickets();
        String label = amount <= 0
                ? "§4보상 없음"
                : "§2§l" + formatComma(amount) + "§b🐤 §f받기";
        return ActionButton.builder(CashPurchaseFormat.legacy(label))
                .width(90)
                .tooltip(CashPurchaseFormat.legacy("§b§l펫뽑기권 보상 수령\n§7클릭하여 저장된 펫뽑기권 보상을 획득합니다."))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl)
                        claimPetTicketReward(pl);
                })))
                .build();
    }

    private ActionButton spacerButton(int width) {
        return ActionButton.builder(Component.text(" "))
                .action(null)
                .tooltip(null)
                .width(width)
                .build();
    }

    private void openExitDialog(Player p) {
        List<DialogBody> body = List.of(
                DialogBody.plainMessage(Component.text("나가겠습니까?", NamedTextColor.RED), 500),
                DialogBody.plainMessage(Component.text("지금까지 기록은 반영됩니다.", NamedTextColor.YELLOW), 500));

        ActionButton exit = ActionButton.builder(Component.text("나가기", NamedTextColor.RED))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl) {
                        aud.closeDialog();
                        endChallenge(pl.getUniqueId(), false, "시련의 탑 문을 열고 나갔습니다.");
                    }
                }))).build();

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        Dialog d = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("시련의 탑", NamedTextColor.LIGHT_PURPLE))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(List.of(exit), close, 1)));
        p.showDialog(d);
    }

    private void claimReward(Player p, EnhanceInfo.Res r) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline())
                return;
            openMainDialog(p, "강화 전용 8종 자원은 보상 전체 수령으로 받을 수 있습니다.");
        }, 1L);
    }

    private void claimMoneyReward(Player p) {
        PlayerTowerData data = getData(p.getUniqueId());
        long remaining = data.unclaimedMoney();

        String resultMsg;
        if (remaining <= 0L) {
            resultMsg = "골드 미수령 보상이 없습니다.";
        } else {
            long payout = remaining;
            PlayerInfoManager pim = RPG_Server.getInstance().getPlayerInfoManager();
            boolean ok = pim != null && pim.addMoney(p, payout);
            if (!ok) {
                resultMsg = "골드 지급에 실패했습니다.";
            } else {
                data.setUnclaimedMoney(0L);
                dataStore.save(data);
                resultMsg = "골드 " + formatComma(payout) + "💰 지급 완료!";
            }
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline())
                return;
            openMainDialog(p, resultMsg);
        }, 1L);
    }

    private void claimExpReward(Player p) {
        PlayerTowerData data = getData(p.getUniqueId());
        int remaining = data.unclaimedExp();

        String resultMsg;
        if (remaining <= 0) {
            resultMsg = "경험치 미수령 보상이 없습니다.";
        } else {
            int payout = remaining;
            RPG_Server.getInstance().getPlayerStateManager().addExp(p, payout);
            data.setUnclaimedExp(0);
            dataStore.save(data);
            resultMsg = "경험치 " + formatComma(payout) + " 지급 완료!";
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline())
                return;
            openMainDialog(p, resultMsg);
        }, 1L);
    }

    private void claimEnergyReward(Player p) {
        PlayerTowerData data = getData(p.getUniqueId());
        int remaining = data.unclaimedEnergy();

        String resultMsg;
        if (remaining <= 0) {
            resultMsg = "에너지 미수령 보상이 없습니다.";
        } else {
            int payout = remaining;
            PlayerInfoManager pim = RPG_Server.getInstance().getPlayerInfoManager();
            boolean ok = pim != null && pim.addEnergyPoints(p, payout);
            if (!ok) {
                resultMsg = "에너지 지급에 실패했습니다.";
            } else {
                data.setUnclaimedEnergy(0);
                dataStore.save(data);
                resultMsg = "에너지 " + formatComma(payout) + "개 지급 완료!";
            }
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline())
                return;
            openMainDialog(p, resultMsg);
        }, 1L);
    }

    private void claimSkillTicketReward(Player p) {
        PlayerTowerData data = getData(p.getUniqueId());
        int remaining = data.unclaimedSkillDrawTickets();

        String resultMsg;
        if (remaining <= 0) {
            resultMsg = "스킬뽑기권 미수령 보상이 없습니다.";
        } else {
            PlayerInfoManager pim = RPG_Server.getInstance().getPlayerInfoManager();
            boolean ok = pim != null && pim.addSkillDrawTickets(p, remaining);
            if (!ok) {
                resultMsg = "스킬뽑기권 지급에 실패했습니다.";
            } else {
                data.setUnclaimedSkillDrawTickets(0);
                dataStore.save(data);
                resultMsg = "스킬뽑기권 " + formatComma(remaining) + "개 지급 완료!";
            }
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline())
                return;
            openMainDialog(p, resultMsg);
        }, 1L);
    }

    private void claimPetTicketReward(Player p) {
        PlayerTowerData data = getData(p.getUniqueId());
        int remaining = data.unclaimedPetDrawTickets();

        String resultMsg;
        if (remaining <= 0) {
            resultMsg = "펫뽑기권 미수령 보상이 없습니다.";
        } else {
            PlayerInfoManager pim = RPG_Server.getInstance().getPlayerInfoManager();
            boolean ok = pim != null && pim.addPetDrawTickets(p, remaining);
            if (!ok) {
                resultMsg = "펫뽑기권 지급에 실패했습니다.";
            } else {
                data.setUnclaimedPetDrawTickets(0);
                dataStore.save(data);
                resultMsg = "펫뽑기권 " + formatComma(remaining) + "개 지급 완료!";
            }
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline())
                return;
            openMainDialog(p, resultMsg);
        }, 1L);
    }

    private void openPassDialog(Player p, String messageLine) {
        PlayerInfoManager pim = RPG_Server.getInstance().getPlayerInfoManager();
        if (pim == null)
            return;

        PlayerInfo info = pim.getOrLoad(p.getUniqueId());
        if (info == null)
            return;

        long cash = info.getCash();
        long price = TOWER_PASS_PRICE;

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(
                Component.text(messageLine == null || messageLine.isBlank() ? " " : messageLine, NamedTextColor.RED)
                        .decorate(TextDecoration.BOLD),
                500));
        body.add(DialogBody.plainMessage(
                Component.text("보유중인 캐시: ", NamedTextColor.WHITE)
                        .append(Component.text("§l" + formatComma(cash) + "§a💵", NamedTextColor.GREEN)),
                500));
        body.add(DialogBody.plainMessage(Component.text("시련의 탑 패스", NamedTextColor.GOLD).decorate(TextDecoration.BOLD),
                500));
        body.add(DialogBody.plainMessage(Component.text(
                "패스 구매시 30일동안 보상이 2배로 쌓입니다.\nperfect 기록 재입장 시작층 기준이 -20층에서 -5층으로 단축됩니다.",
                NamedTextColor.WHITE), 500));

        ActionButton buy = ActionButton.builder(Component.text("💵 " + formatComma(price), NamedTextColor.GREEN))
                .width(160)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> openPassConfirmDialog(pl));
                })))
                .build();

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> openMainDialog(pl, " "));
                })))
                .build();

        Dialog d = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("시련의 탑 패스", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(List.of(buy), close, 1)));
        p.showDialog(d);
    }

    private void openPassConfirmDialog(Player p) {
        PlayerInfoManager pim = RPG_Server.getInstance().getPlayerInfoManager();
        if (pim == null)
            return;
        PlayerInfo info = pim.getOrLoad(p.getUniqueId());
        if (info == null)
            return;

        long price = TOWER_PASS_PRICE;
        long have = info.getCash();
        Component confirmBody = CashPurchaseFormat.legacy("§7상품설명:\n시련의 탑 패스\n\n"
                + "§d시련의 탑 패스 " + towerPassExpireText() + " 까지\n"
                + "§f패스 구매시 30일동안 보상이 2배로 쌓입니다.\n"
                + "§fperfect 기록 재입장 시작층 기준이 -20층에서 -5층으로 단축됩니다."
                + CashPurchaseFormat.cashInfo(have, price, "구매", "되고 시련의 탑 패스가 적용됩니다."));

        List<DialogBody> body = List.of(DialogBody.plainMessage(confirmBody, 520));

        boolean enoughCash = have >= price;
        ActionButton buy = ActionButton.builder(CashPurchaseFormat.legacy(enoughCash
                ? CashPurchaseFormat.buyLabel(price)
                : CashPurchaseFormat.notEnoughLabel(price)))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> buyPass(pl));
                })))
                .build();
        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> openPassDialog(pl, " "));
                })))
                .build();

        Dialog d = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("구매확인", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(List.of(buy, cancel), cancel, 2)));
        p.showDialog(d);
    }

    private void buyPass(Player p) {
        PlayerInfoManager pim = RPG_Server.getInstance().getPlayerInfoManager();
        if (pim == null)
            return;

        long price = TOWER_PASS_PRICE;
        if (!pim.takeCash(p, price, "시련의탑 패스")) {
            openPassDialog(p, "캐시가 부족합니다.");
            return;
        }

        PlayerTowerData data = getData(p.getUniqueId());
        data.setPassPurchaseAt(System.currentTimeMillis());
        dataStore.save(data);
        openMainDialog(p, "시련의 탑 패스를 구매했습니다.");
    }

    public boolean hasActivePass(Player player) {
        return player != null && getData(player.getUniqueId()).isPassActiveNow();
    }

    public long passPrice() {
        return TOWER_PASS_PRICE;
    }

    public String passRemainingText(Player player) {
        if (player == null)
            return "만료";
        long remaining = getData(player.getUniqueId()).getPassRemainingMillis();
        return remaining > 0L ? formatRemaining(remaining) : "만료";
    }

    public String passExpireTextForCashShop(Player player) {
        if (player == null)
            return "만료";
        long remaining = getData(player.getUniqueId()).getPassRemainingMillis();
        if (remaining <= 0L)
            return "만료";
        return DateTimeFormatter.ofPattern("yyyy년 M월 d일 H시 m분")
                .withZone(ZoneId.of("Asia/Seoul"))
                .format(Instant.ofEpochMilli(System.currentTimeMillis() + remaining));
    }

    public void openPassPurchaseFromCashShop(Player player) {
        if (player == null)
            return;
        openPassConfirmDialog(player);
    }

    private String towerPassExpireText() {
        long endAt = System.currentTimeMillis() + PlayerTowerData.PASS_DURATION_MILLIS;
        return DateTimeFormatter.ofPattern("yyyy년 M월 d일 H시 m분")
                .withZone(ZoneId.of("Asia/Seoul"))
                .format(Instant.ofEpochMilli(endAt));
    }

    private Material toMaterial(EnhanceInfo.Res r) {
        return switch (r) {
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

    private int maxAddable(Player p, Material mat) {
        int size = mat.getMaxStackSize();
        int space = 0;
        for (ItemStack item : p.getInventory().getStorageContents()) {
            if (item == null || item.getType().isAir()) {
                space += size;
            } else if (item.getType() == mat) {
                space += Math.max(0, size - item.getAmount());
            }
        }
        return space;
    }

    private void tryEnter(Player p) {
        tryEnter(p, false);
    }

    private void tryEnter(Player p, boolean bypassMainWorldCheck) {
        if (!bypassMainWorldCheck && !isInMainWorld(p.getWorld())) {
            p.sendMessage("메인 world에서만 입장할 수 있습니다.");
            return;
        }
        if (sessions.containsKey(p.getUniqueId()))
            return;

        int room = findFreeRoom();
        if (room < 1) {
            p.sendMessage("입장 인원이 가득차서 잠시후에 시도해주세요");
            return;
        }
        RoomSlot slot = roomSlot(room);
        Location center = slot.center();
        if (slot.world() == null) {
            p.sendMessage("§c시련의 탑 월드를 찾을 수 없습니다. 잠시 후 다시 시도해주세요.");
            return;
        }

        roomOccupants.put(room, p.getUniqueId());
        TowerSession s;
        {
            BossBar bb = BossBar.bossBar(Component.text("§d시련의 탑 입장 준비 중..."), 0f,
                    BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
            s = new TowerSession(p.getUniqueId(), room, bb);
            sessions.put(p.getUniqueId(), s);
        }

        p.sendMessage("§7[§d시련의 탑§7] §f잠시 후 시련의 탑에 입장합니다.");
        keepRoomChunksLoaded(s);

        if (!roomExists(slot)) {
            generateRoom(slot);
        }
        clearRoomEntities(slot);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || p.isDead() || !isInMainWorld(p.getWorld())) {
                endChallenge(p.getUniqueId(), true, null);
                p.sendMessage("시련의 탑 입장이 취소되었습니다.");
                return;
            }
            BossBar bb = BossBar.bossBar(Component.text("§1§l시련의 탑§f[§91층§f] §1남은시간 §f§l05:00"), 1f,
                    BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
            p.showBossBar(s.bossBar);
            RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p,
                    center.clone().add(0, 3, 0));
            // p.teleport(center.clone().add(0, 3, 0));
            s.playerInRoom = true;
            int startFloor = prepareRegularEntryStart(p);
            startTowerCountdown(p, s, startFloor);
            if (plugin.getGameLogManager() != null) {
                plugin.getGameLogManager().towerEnter(p, startFloor);
            }
        }, 1L);
    }

    private void adminStartAtFloor(Player p, int floor) {
        TowerSession s = sessions.get(p.getUniqueId());
        boolean alreadyChallenging = s != null;
        if (s == null) {
            int room = findFreeRoom();
            if (room < 1) {
                p.sendMessage("§c입장 인원이 가득차서 잠시후에 시도해주세요.");
                return;
            }

            BossBar bossBar = BossBar.bossBar(Component.text("§1§l시련의 탑"), 1f,
                    BossBar.Color.PURPLE, BossBar.Overlay.PROGRESS);
            s = new TowerSession(p.getUniqueId(), room, bossBar);
            sessions.put(p.getUniqueId(), s);
            roomOccupants.put(room, p.getUniqueId());
            keepRoomChunksLoaded(s);
        }

        RoomSlot slot = roomSlot(s.roomIndex);
        if (slot.world() == null) {
            p.sendMessage("§c시련의 탑 월드를 찾을 수 없습니다. 잠시 후 다시 시도해주세요.");
            endChallenge(p.getUniqueId(), true, null);
            return;
        }

        if (!roomExists(slot)) {
            generateRoom(slot);
        }

        clearCurrentFloorMobs(s);
        s.playerInRoom = true;
        s.floorStarted = true;
        s.freezeUntilMillis = 0L;
        if (s.leftSeconds <= 0) {
            s.leftSeconds = TIMER_SECONDS;
        }

        p.showBossBar(s.bossBar);
        if (!isInTowerRoom(p.getLocation(), slot)) {
            RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p,
                    slot.center().clone().add(0, 3, 0));
        }

        if (alreadyChallenging) {
            startFloor(p, s, floor);
        } else {
            s.floorStarted = false;
            startTowerCountdown(p, s, floor);
        }
        p.sendMessage("§7[§d시련의 탑§7] §f" + floor + "층부터 시작합니다.");
        if (plugin.getGameLogManager() != null) {
            plugin.getGameLogManager().towerEnter(p, floor);
        }
    }

    private int findFreeRoom() {
        for (int i = 1; i <= MAX_ROOMS; i++) {
            UUID occ = roomOccupants.get(i);
            if (occ == null)
                return i;
            Player p = Bukkit.getPlayer(occ);
            TowerSession s = sessions.get(occ);
            if (p == null || !p.isOnline() || s == null || s.roomIndex != i) {
                roomOccupants.remove(i);
                sessions.remove(occ);
                cleanupSessionResources(s);
                return i;
            }
        }
        return -1;
    }

    private int prepareRegularEntryStart(Player p) {
        PlayerTowerData data = getData(p.getUniqueId());
        boolean passActive = data.isPassActiveNow();
        int startFloor = regularStartFloor(data, passActive);
        int autoRewardTarget = startFloor - 1;
        if (autoRewardTarget > 0 && data.weekPerfectFloor() > 0) {
            grantAutoRewardsUpTo(data, autoRewardTarget, passActive);
            data.setWeekPerfectFloor(autoRewardTarget);
        }
        return startFloor;
    }

    private int regularStartFloor(PlayerTowerData data, boolean passActive) {
        if (data == null) {
            return 1;
        }
        data.applyDailyResetIfNeeded();
        int perfect = Math.max(0, data.weekPerfectFloor());
        if (perfect <= 1) {
            return 1;
        }
        int offset = passActive ? 5 : 20;
        return Math.max(1, perfect - offset);
    }

    private void grantAutoRewardsUpTo(PlayerTowerData data, int targetFloor, boolean passActive) {
        if (data == null || targetFloor <= 0) {
            return;
        }

        int beforeResource = data.unclaimedDedicatedResourceAmount();
        long beforeMoney = data.unclaimedMoney();
        int beforeExp = data.unclaimedExp();
        int beforeEnergy = data.unclaimedEnergy();
        int beforeSkillTickets = data.unclaimedSkillDrawTickets();
        int beforePetTickets = data.unclaimedPetDrawTickets();
        int beforeAbilityPoints = data.unclaimedAbilityPoints();

        data.grantDailyRewardsUpTo(targetFloor);

        if (!passActive) {
            return;
        }

        int addedResource = Math.max(0, data.unclaimedDedicatedResourceAmount() - beforeResource);
        long addedMoney = Math.max(0L, data.unclaimedMoney() - beforeMoney);
        int addedExp = Math.max(0, data.unclaimedExp() - beforeExp);
        int addedEnergy = Math.max(0, data.unclaimedEnergy() - beforeEnergy);
        int addedSkillTickets = Math.max(0, data.unclaimedSkillDrawTickets() - beforeSkillTickets);
        int addedPetTickets = Math.max(0, data.unclaimedPetDrawTickets() - beforePetTickets);
        int addedAbilityPoints = Math.max(0, data.unclaimedAbilityPoints() - beforeAbilityPoints);

        if (addedResource > 0) {
            data.addUnclaimedDedicatedResourceAmount(addedResource);
        }
        if (addedMoney > 0L) {
            data.setUnclaimedMoney(data.unclaimedMoney() + addedMoney);
        }
        if (addedExp > 0) {
            data.setUnclaimedExp(data.unclaimedExp() + addedExp);
        }
        if (addedEnergy > 0) {
            data.setUnclaimedEnergy(data.unclaimedEnergy() + addedEnergy);
        }
        if (addedSkillTickets > 0) {
            data.setUnclaimedSkillDrawTickets(data.unclaimedSkillDrawTickets() + addedSkillTickets);
        }
        if (addedPetTickets > 0) {
            data.setUnclaimedPetDrawTickets(data.unclaimedPetDrawTickets() + addedPetTickets);
        }
        if (addedAbilityPoints > 0) {
            data.setUnclaimedAbilityPoints(data.unclaimedAbilityPoints() + addedAbilityPoints);
        }
    }

    private void startTowerCountdown(Player p, TowerSession s, int startFloor) {
        new BukkitRunnable() {
            private int tick = 0;

            @Override
            public void run() {
                TowerSession current = sessions.get(s.playerUuid);
                if (current != s || !p.isOnline() || p.isDead()) {
                    cancel();
                    return;
                }
                if (s.floorStarted) {
                    cancel();
                    return;
                }

                RoomSlot slot = roomSlot(s.roomIndex);
                if (!s.playerInRoom || !isInTowerRoom(p.getLocation(), slot)) {
                    cancel();
                    endChallenge(s.playerUuid, false, "시련의 탑 입장 준비 중 오류가 발생했습니다.");
                    return;
                }

                float progress = Math.max(0f, Math.min(1f, tick / 60f));
                s.bossBar.progress(progress);
                s.bossBar.name(Component.text("§d시련의 탑 입장 준비 §f" + Math.min(100, Math.round(progress * 100f)) + "%"));

                if (tick % 20 == 0 && tick < 60) {
                    int left = 3 - (tick / 20);
                    p.sendTitle(
                            "§c" + left + "§e초 후 §6§l시련의 탑§e이",
                            "§f시작됩니다.",
                            0,
                            25,
                            0);
                }

                if (tick >= 60) {
                    cancel();
                    startFloor(p, s, startFloor);
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void startFloor(Player p, TowerSession s, int floor) {
        s.floor = floor;
        s.floorStarted = true;
        updateBossBar(s);
        p.sendTitle("§9§l시련의 탑", "§f§l" + floor + "§e층", 5, 30, 10);
        s.spawnedMobs.clear();

        if (RPG_Server.getInstance().getQuestManager() != null) {
            if (floor == 1) {
                RPG_Server.getInstance().getQuestManager().progress(
                        p,
                        org.y0x79min.rPG_Server.QuestManager.QuestAction.TOWER_FLOOR_VISIT);
            } else if (floor >= 2) {
                RPG_Server.getInstance().getQuestManager().progress(
                        p,
                        org.y0x79min.rPG_Server.QuestManager.QuestAction.TOWER_FLOOR_2_REACHED);
            }
        }

        RoomSlot slot = roomSlot(s.roomIndex);
        World w = slot.center().getWorld();
        if (w == null)
            return;

        EntityType mobType = towerMobType(floor);
        for (int i = 0; i < 10; i++) {
            Location spawn = randomSpawn(slot.center().add(0, 10, 0), ROOM_RADIUS - 3);
            LivingEntity le = (LivingEntity) w.spawnEntity(
                    spawn,
                    mobType,
                    CreatureSpawnEvent.SpawnReason.CUSTOM,
                    ent -> configureTowerMobEntity(ent, p));
            le.setPersistent(true);
            MonsterInstance inst = mobSpawner.setupMonster(le, floor, false, true);
            addTowerMobSkill(inst, le, floor);
            le.getPersistentDataContainer().set(
                    TOWER_OWNER_KEY,
                    PersistentDataType.STRING,
                    s.playerUuid.toString());
            s.spawnedMobs.add(le.getUniqueId());
        }

        if (floor % 5 == 0) {
            Location spawn = randomSpawn(slot.center().add(0, 10, 0), ROOM_RADIUS - 3);
            LivingEntity le = (LivingEntity) w.spawnEntity(
                    spawn,
                    mobType,
                    CreatureSpawnEvent.SpawnReason.CUSTOM,
                    ent -> configureTowerMobEntity(ent, p));
            le.setPersistent(true);
            MonsterInstance inst = mobSpawner.setupMonster(le, floor, false, true);
            inst.getStats().setMaxHp((inst.getStats().getMaxHp() * 5));
            inst.getStats().setCurrentHp(inst.getStats().getMaxHp());
            if (le.getAttribute(Attribute.SCALE) != null) {
                le.getAttribute(Attribute.SCALE).setBaseValue(2);
            }

            addTowerMobSkill(inst, le, floor);
            le.getPersistentDataContainer().set(
                    TOWER_OWNER_KEY,
                    PersistentDataType.STRING,
                    s.playerUuid.toString());
            s.spawnedMobs.add(le.getUniqueId());
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> verifyFloorSpawn(p, s, floor), 5L);
    }

    private EntityType towerMobType(int floor) {
        int group = ((Math.max(1, floor) - 1) / 5) % 4;
        return switch (group) {
            case 0 -> EntityType.PIGLIN_BRUTE;
            case 1 -> EntityType.SKELETON;
            case 2 -> EntityType.ZOMBIE;
            default -> EntityType.BLAZE;
        };
    }

    private void configureTowerMobEntity(Entity entity, Player target) {
        if (entity instanceof PiglinAbstract piglin) {
            piglin.setCanPickupItems(false);
            piglin.setRemoveWhenFarAway(false);
            piglin.setImmuneToZombification(true);
            piglin.setTarget(target);
            return;
        }
        if (entity instanceof Zombie zombie) {
            zombie.setCanPickupItems(false);
            zombie.setRemoveWhenFarAway(false);
            zombie.setTarget(target);
            if (zombie.getEquipment() != null) {
                zombie.getEquipment().setItemInMainHand(new ItemStack(Material.GOLDEN_SPEAR));
                zombie.getEquipment().setItemInMainHandDropChance(0f);
            }
            return;
        }
        if (entity instanceof LivingEntity living) {
            living.setCanPickupItems(false);
            living.setRemoveWhenFarAway(false);
        }
        if (entity instanceof Mob mob) {
            mob.setTarget(target);
        }
    }

    private void addTowerMobSkill(MonsterInstance inst, LivingEntity entity, int floor) {
        if (entity instanceof Skeleton) {
            inst.addSkill(towerTntArrowSkill);
            return;
        }
        if (entity instanceof Zombie) {
            inst.addSkill(towerZombieRushSkill);
            return;
        }
        if (entity instanceof Blaze) {
            inst.addSkill(towerBlazeFlamePillarSkill);
            return;
        }
        inst.addSkill(goldenAxeSkill);
    }

    private void verifyFloorSpawn(Player p, TowerSession s, int floor) {
        if (p == null || s == null)
            return;
        if (sessions.get(s.playerUuid) != s || s.floor != floor)
            return;

        RoomSlot slot = roomSlot(s.roomIndex);
        boolean valid = p.isOnline() && !s.spawnedMobs.isEmpty();
        for (UUID mobId : new HashSet<>(s.spawnedMobs)) {
            Entity entity = Bukkit.getEntity(mobId);
            if (!(entity instanceof LivingEntity le)
                    || !le.isValid()
                    || le.isDead()
                    || !isInTowerRoom(le.getLocation(), slot)) {
                valid = false;
                break;
            }

            String ownerRaw = le.getPersistentDataContainer().get(TOWER_OWNER_KEY, PersistentDataType.STRING);
            if (!s.playerUuid.toString().equals(ownerRaw)
                    || RPG_Server.getInstance().getMonsterManager().getInstance(le) == null) {
                valid = false;
                break;
            }
        }

        if (valid && hasUnexpectedTowerRoomMob(s, slot)) {
            valid = false;
        }

        if (!valid) {
            endChallenge(s.playerUuid, false, "시련의 탑 오류가 발생하여 퇴장되었습니다.");
        }
    }

    private boolean hasUnexpectedTowerRoomMob(TowerSession s, RoomSlot slot) {
        World w = slot.center().getWorld();
        if (w == null)
            return false;

        Collection<Entity> nearby = w.getNearbyEntities(
                slot.center(),
                ROOM_RADIUS + ROOM_LEEWAY + 2.0,
                ROOM_HEIGHT + 6.0,
                ROOM_RADIUS + ROOM_LEEWAY + 2.0);

        for (Entity entity : nearby) {
            if (!(entity instanceof LivingEntity living))
                continue;
            if (entity instanceof Player)
                continue;
            if (!entity.isValid() || entity.isDead())
                continue;
            if (!isInTowerRoom(entity.getLocation(), slot))
                continue;
            if (s.spawnedMobs.contains(entity.getUniqueId()))
                continue;
            if (RPG_Server.getInstance().getMonsterManager().getInstance(living) != null
                    || living.getPersistentDataContainer().has(TOWER_OWNER_KEY, PersistentDataType.STRING)) {
                return true;
            }
        }
        return false;
    }

    private Location randomSpawn(Location center, int radius) {
        Random rnd = new Random();
        double angle = rnd.nextDouble() * Math.PI * 2;
        double r = rnd.nextDouble() * (radius - 10) + 10;
        double x = center.getX() + Math.cos(angle) * r;
        double z = center.getZ() + Math.sin(angle) * r;
        return new Location(center.getWorld(), x, center.getY() + 1, z);
    }

    private void onFloorCleared(Player p, TowerSession s) {
        PlayerTowerData data = getData(p.getUniqueId());

        boolean passActive = data.isPassActiveNow();

        int beforeResource = data.unclaimedDedicatedResourceAmount();
        long beforeMoney = data.unclaimedMoney();
        int beforeExp = data.unclaimedExp();
        int beforeEnergy = data.unclaimedEnergy();
        int beforeSkillTickets = data.unclaimedSkillDrawTickets();
        int beforePetTickets = data.unclaimedPetDrawTickets();
        int beforeAbilityPoints = data.unclaimedAbilityPoints();

        data.onFloorCleared(s.floor);
        if (s.leftSeconds >= TIMER_SECONDS - 1) {
            data.recordPerfectFloor(s.floor);
        }

        if (passActive) {
            int addedResource = Math.max(0, data.unclaimedDedicatedResourceAmount() - beforeResource);
            long addedMoney = Math.max(0L, data.unclaimedMoney() - beforeMoney);
            int addedExp = Math.max(0, data.unclaimedExp() - beforeExp);
            int addedEnergy = Math.max(0, data.unclaimedEnergy() - beforeEnergy);
            int addedSkillTickets = Math.max(0, data.unclaimedSkillDrawTickets() - beforeSkillTickets);
            int addedPetTickets = Math.max(0, data.unclaimedPetDrawTickets() - beforePetTickets);
            int addedAbilityPoints = Math.max(0, data.unclaimedAbilityPoints() - beforeAbilityPoints);

            if (addedResource > 0) {
                data.addUnclaimedDedicatedResourceAmount(addedResource);
            }
            if (addedMoney > 0L) {
                data.setUnclaimedMoney(data.unclaimedMoney() + addedMoney);
            }
            if (addedExp > 0) {
                data.setUnclaimedExp(data.unclaimedExp() + addedExp);
            }
            if (addedEnergy > 0) {
                data.setUnclaimedEnergy(data.unclaimedEnergy() + addedEnergy);
            }
            if (addedSkillTickets > 0) {
                data.setUnclaimedSkillDrawTickets(data.unclaimedSkillDrawTickets() + addedSkillTickets);
            }
            if (addedPetTickets > 0) {
                data.setUnclaimedPetDrawTickets(data.unclaimedPetDrawTickets() + addedPetTickets);
            }
            if (addedAbilityPoints > 0) {
                data.setUnclaimedAbilityPoints(data.unclaimedAbilityPoints() + addedAbilityPoints);
            }
        }

        int floor = s.floor;
        if (plugin.getPlayerStateManager() != null && plugin.getPlayerStateManager().getAchievementManager() != null) {
            plugin.getPlayerStateManager().getAchievementManager().setProgressAtLeast(
                    p,
                    AchievementManager.PROGRESS_TOWER_FLOOR,
                    floor);
        }

        int remainMin = Math.max(0, s.leftSeconds / 60);
        int remainSec = Math.max(0, s.leftSeconds % 60);
        String clearText = String.format("%02d:%02d", remainMin, remainSec);
        if (plugin.getGameLogManager() != null) {
            plugin.getGameLogManager().towerFloorClear(p, floor, clearText);
        }

        p.sendTitle("§f§l" + floor + "§e층  §c§l Clear", "§eRemain Time: §f§l" + clearText + "§e", 5, 40, 10);

        double score = floor + (s.leftSeconds / 1000.0);
        RPG_Server.getInstance().getRankingManager().addScore(
                p.getUniqueId(),
                RankingManager.TITLE_TOWER,
                score,
                new RankingManager.TowerExtraData(floor, clearText));

        s.freezeUntilMillis = System.currentTimeMillis() + (FLOOR_CLEAR_FREEZE_TICKS * 50L);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            TowerSession current = sessions.get(p.getUniqueId());
            if (current == null)
                return;
            if (!p.isOnline() || p.isDead())
                return;
            if (current.floor != floor)
                return;

            startFloor(p, current, floor + 1);
        }, FLOOR_CLEAR_FREEZE_TICKS);
    }

    private void keepRoomChunksLoaded(TowerSession s) {
        if (s == null)
            return;
        RoomSlot slot = roomSlot(s.roomIndex);
        World world = slot.world();
        if (world == null)
            return;

        int margin = ROOM_RADIUS + 4;
        int minChunkX = Math.floorDiv(slot.cx() - margin, 16);
        int maxChunkX = Math.floorDiv(slot.cx() + margin, 16);
        int minChunkZ = Math.floorDiv(slot.cz() - margin, 16);
        int maxChunkZ = Math.floorDiv(slot.cz() + margin, 16);

        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                world.loadChunk(chunkX, chunkZ);
                world.addPluginChunkTicket(chunkX, chunkZ, plugin);
                s.chunkTickets.add(new RoomChunkTicket(world.getName(), chunkX, chunkZ));
            }
        }
    }

    private void releaseRoomChunks(TowerSession s) {
        if (s == null || s.chunkTickets.isEmpty())
            return;

        for (RoomChunkTicket ticket : new HashSet<>(s.chunkTickets)) {
            World world = Bukkit.getWorld(ticket.worldName());
            if (world != null) {
                world.removePluginChunkTicket(ticket.chunkX(), ticket.chunkZ(), plugin);
            }
        }
        s.chunkTickets.clear();
    }

    private void cleanupSessionResources(TowerSession s) {
        if (s == null)
            return;

        for (UUID mobId : new HashSet<>(s.spawnedMobs)) {
            Entity e = Bukkit.getEntity(mobId);
            if (e != null && e.isValid()) {
                RPG_Server.getInstance().getMonsterManager().removeInstance(e);
                e.remove();
            }
        }
        s.spawnedMobs.clear();

        clearRoomEntities(roomSlot(s.roomIndex));
        releaseRoomChunks(s);
    }

    private void saveCachedData(UUID uuid) {
        PlayerTowerData data = playerData.get(uuid);
        if (data != null) {
            dataStore.save(data);
        }
    }

    private void unloadData(UUID uuid) {
        PlayerTowerData data = playerData.remove(uuid);
        if (data != null) {
            dataStore.save(data);
        }
    }

    private void clearCurrentFloorMobs(TowerSession s) {
        if (s == null)
            return;

        for (UUID mobId : new HashSet<>(s.spawnedMobs)) {
            Entity e = Bukkit.getEntity(mobId);
            if (e != null && e.isValid()) {
                RPG_Server.getInstance().getMonsterManager().removeInstance(e);
                e.remove();
            }
        }
        s.spawnedMobs.clear();
        clearRoomEntities(roomSlot(s.roomIndex));
    }

    public void endChallenge(UUID uuid, boolean cancelled, String cancelMsg) {
        TowerSession s = sessions.remove(uuid);
        if (s == null)
            return;

        Player p = Bukkit.getPlayer(uuid);
        roomOccupants.remove(s.roomIndex);

        RoomSlot slot = roomSlot(s.roomIndex);

        if (p != null && p.isOnline()) {
            p.hideBossBar(s.bossBar);
            if (cancelMsg != null) {
                if (cancelMsg.contains("사망")) {
                    RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p,
                            exitLocation2());
                    // p.teleport(exitLocation2());
                } else {
                    RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(p,
                            exitLocation());
                    // p.teleport(exitLocation());
                }
                p.sendMessage(cancelMsg);
            }
        }

        cleanupSessionResources(s);

        for (UUID mobId : s.spawnedMobs) {
            Entity e = Bukkit.getEntity(mobId);
            if (e != null && e.isValid()) {
                RPG_Server.getInstance().getMonsterManager().removeInstance(e);
                e.remove();
            }
        }
        s.spawnedMobs.clear();

        clearRoomDrops(slot);
        saveCachedData(uuid);
    }

    private void despawnRemainingTowerMobs() {
        World world = Bukkit.getWorld(TOWER_WORLD);
        if (world == null)
            return;

        for (LivingEntity entity : world.getLivingEntities()) {
            if (entity instanceof Player)
                continue;
            if (!entity.getPersistentDataContainer().has(TOWER_OWNER_KEY, PersistentDataType.STRING))
                continue;

            RPG_Server.getInstance().getMonsterManager().removeInstance(entity);
            entity.remove();
        }
    }

    private void clearRoomEntities(RoomSlot slot) {
        World w = slot.center().getWorld();
        if (w == null)
            return;

        Collection<Entity> nearby = w.getNearbyEntities(
                slot.center(),
                ROOM_RADIUS + ROOM_LEEWAY + 2.0,
                ROOM_HEIGHT + 6.0,
                ROOM_RADIUS + ROOM_LEEWAY + 2.0);

        for (Entity entity : nearby) {
            if (entity == null || !entity.isValid())
                continue;
            if (entity instanceof Player || entity instanceof TextDisplay)
                continue;
            if (!isInTowerRoom(entity.getLocation(), slot))
                continue;

            RPG_Server.getInstance().getMonsterManager().removeInstance(entity);
            entity.remove();
        }

        clearRoomDrops(slot);
    }

    private void clearRoomDrops(RoomSlot slot) {
        World w = slot.center().getWorld();
        if (w == null)
            return;

        double radius = ROOM_RADIUS + ROOM_LEEWAY;
        double minY = slot.cy - 2;
        double maxY = slot.cy + ROOM_HEIGHT + 2;

        for (Item item : w.getEntitiesByClass(Item.class)) {
            Location loc = item.getLocation();
            if (loc.getY() < minY || loc.getY() > maxY)
                continue;

            double dx = loc.getX() - slot.cx;
            double dz = loc.getZ() - slot.cz;
            if (Math.hypot(dx, dz) <= radius) {
                item.remove();
            }
        }
    }

    private boolean roomExists(RoomSlot slot) {
        World w = slot.center().getWorld();
        if (w == null)
            return false;
        return w.getBlockAt(slot.cx, slot.cy, slot.cz + ROOM_RADIUS).getType() == Material.BEDROCK;
    }

    private void generateRoom(RoomSlot slot) {
        World w = slot.center().getWorld();
        if (w == null)
            return;

        int cx = slot.cx;
        int cy = slot.cy;
        int cz = slot.cz;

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
                        w.getBlockAt(x, y, z).setType(Material.BEDROCK, false);
                    } else if (dist < ROOM_RADIUS - 1 && y > cy && y < cy + ROOM_HEIGHT) {
                        w.getBlockAt(x, y, z).setType(Material.AIR, false);
                    }
                }
            }
        }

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

    private void placeFloorLightRing(World w, int cx, int y, int cz, int radius, int stepDeg) {
        for (int deg = 0; deg < 360; deg += stepDeg) {
            int x = cx + (int) Math.round(radius * Math.cos(Math.toRadians(deg)));
            int z = cz + (int) Math.round(radius * Math.sin(Math.toRadians(deg)));

            Block block = w.getBlockAt(x, y, z);
            block.setType(Material.SHROOMLIGHT, false);
        }
    }

    private void createDoorAndSign(World w, RoomSlot slot, Vector offset, BlockFace facing) {
        int x = slot.cx + offset.getBlockX();
        int y = slot.cy + 1;
        int z = slot.cz + offset.getBlockZ();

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

    private boolean isInTowerRoom(Location l, RoomSlot s) {
        if (l.getWorld() == null || !l.getWorld().equals(s.center().getWorld()))
            return false;
        if (l.getY() < s.cy - 2 || l.getY() > s.cy + ROOM_HEIGHT + 2)
            return false;

        double dx = l.getX() - s.cx;
        double dz = l.getZ() - s.cz;

        return Math.hypot(dx, dz) <= (ROOM_RADIUS - 0.5 + ROOM_LEEWAY);
    }

    private RoomSlot roomSlot(int idx) {
        int zero = idx - 1;
        int col = zero % 10;
        int row = zero / 10;
        int x = 1000 + (col * ROOM_SPACING);
        int z = 1000 + (row * ROOM_SPACING);
        World w = Bukkit.getWorld(TOWER_WORLD);
        return new RoomSlot(w, x, 0, z);
    }

    public Location exitLocation() {
        World w = Bukkit.getWorld(MAIN_WORLD);
        return new Location(w, -61.1, 38, 8.1);
    }

    public Location exitLocation2() {
        World w = Bukkit.getWorld(MAIN_WORLD);
        return new Location(w, -59.5, 300, 8.5);
    }

    private boolean isInMainWorld(World w) {
        return w != null && MAIN_WORLD.equals(w.getName());
    }

    private boolean isInTowerWorld(World w) {
        return w != null && TOWER_WORLD.equals(w.getName());
    }

    private void ensureTowerWorld() {
        if (Bukkit.getWorld(TOWER_WORLD) != null)
            return;
        WorldCreator creator = new WorldCreator(TOWER_WORLD);
        creator.environment(World.Environment.NORMAL);
        creator.generator(new VoidChunkGenerator());
        World world = creator.createWorld();
        if (world != null) {
            world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
            world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
            world.setTime(6000);
            world.setSpawnLocation(0, 64, 0);
        }
    }

    private PlayerTowerData getData(UUID uuid) {
        PlayerTowerData data = playerData.computeIfAbsent(uuid, dataStore::load);
        data.applyDailyResetIfNeeded();
        return data;
    }

    private String formatComma(long value) {
        return String.format(Locale.KOREA, "%,d", value).replace(",", "¸");
    }

    private String formatRemaining(long millis) {
        long totalMin = Math.max(0L, millis / 60_000L);
        long days = totalMin / (60L * 24L);
        long hours = (totalMin % (60L * 24L)) / 60L;
        long mins = totalMin % 60L;
        return days + "일" + hours + "시" + mins + "분";
    }

    private record RoomSlot(World world, int cx, int cy, int cz) {
        public Location center() {
            return new Location(world, cx + 0.5, cy, cz + 0.5);
        }
    }

    private record RoomChunkTicket(String worldName, int chunkX, int chunkZ) {
    }

    private static class TowerSession {
        private final UUID playerUuid;
        private final int roomIndex;
        private final BossBar bossBar;
        private final Set<RoomChunkTicket> chunkTickets = new HashSet<>();
        private int leftSeconds = TIMER_SECONDS;
        private int floor = 1;
        private long freezeUntilMillis = 0L;
        private boolean playerInRoom = false;
        private boolean floorStarted = false;
        private final Set<UUID> spawnedMobs = new HashSet<>();

        private TowerSession(UUID playerUuid, int roomIndex, BossBar bossBar) {
            this.playerUuid = playerUuid;
            this.roomIndex = roomIndex;
            this.bossBar = bossBar;
        }
    }
}
