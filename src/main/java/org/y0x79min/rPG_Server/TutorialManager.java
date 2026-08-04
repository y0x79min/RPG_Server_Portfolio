package org.y0x79min.rPG_Server;

import com.fren_gor.ultimateAdvancementAPI.UltimateAdvancementAPI;
import com.fren_gor.ultimateAdvancementAPI.advancement.display.AdvancementFrameType;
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
import org.bukkit.*;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.enhanced.Enchant;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfo;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoYml;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class TutorialManager implements Listener, CommandExecutor {

    private static final String TUTORIAL_WORLD_NAME = "tutorial";

    private static final int START_X = 0;
    private static final int ROOM_Y = 51;
    private static final int START_Z = 0;

    private static final int ROOM_INTERVAL = 100;
    private static final int PORTAL_OFFSET = 9;

    private static final int FIRST_ROOM_N = 0;
    private static final int LAST_ROOM_N = 500;
    private static final String TUTORIAL_HELPER_TAG = "tutorialHelper";
    private static final String TUTORIAL_VIDEO_URL = "https://youtu.be/jcKWT7WnLis?si=c6ORkP_Np76Rkx4x&t=";
    private static final int[] TUTORIAL_VIDEO_TIMES = {0, 12, 46, 94, 105};
    private static final double TUTORIAL_HELPER_CLICK_RANGE = 6.0;

    private final RPG_Server plugin;
    private final PlayerInfoYml playerInfoYml;

    private World tutorialWorld;

    /**
     * PlayerMoveEvent가 여러 번 연속 호출되는 것 방지용
     */
    private final Map<UUID, Long> portalCooldown = new HashMap<>();
    private final Map<UUID, Long> helperClickCooldown = new HashMap<>();
    private final java.util.Set<UUID> pendingReferralDialogAfterExit = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public TutorialManager(RPG_Server plugin, PlayerInfoYml playerInfoYml) {
        this.plugin = plugin;
        this.playerInfoYml = playerInfoYml;
    }

    public void init() {
        createOrLoadTutorialWorld();

        Bukkit.getPluginManager().registerEvents(this, plugin);

        if (plugin.getServer().getPluginCommand("튜토리얼") != null) {
            plugin.getServer().getPluginCommand("튜토리얼").setExecutor(this);
        } else {
            plugin.getLogger().warning("plugin.yml에 /튜토리얼 명령어가 등록되어 있지 않습니다.");
        }
    }

    private void createOrLoadTutorialWorld() {
        World world = Bukkit.getWorld(TUTORIAL_WORLD_NAME);

        if (world == null) {
            WorldCreator creator = new WorldCreator(TUTORIAL_WORLD_NAME);
            creator.environment(World.Environment.NORMAL);
            creator.type(WorldType.FLAT);
            creator.generateStructures(false);

            world = creator.createWorld();
        }

        if (world == null) {
            throw new IllegalStateException("tutorial 월드를 생성하거나 불러오지 못했습니다.");
        }

        world.setSpawnLocation(START_X, ROOM_Y, START_Z);
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        world.setTime(6000);

        this.tutorialWorld = world;
    }

    public World getTutorialWorld() {
        if (tutorialWorld == null) {
            createOrLoadTutorialWorld();
        }
        return tutorialWorld;
    }

    public boolean isTutorialWorld(World world) {
        return world != null && world.getName().equalsIgnoreCase(TUTORIAL_WORLD_NAME);
    }

    public boolean isInTutorialWorld(Player player) {
        return player != null && isTutorialWorld(player.getWorld());
    }

    /**
     * 현재 playerInfo.yml의 tutorial 단계 반환
     * 키가 없으면 0
     */
    public int getTutorialStep(UUID uuid) {
        return plugin.getPlayerInfoManager().getTutorial(uuid);
    }

    public int getTutorialStep(Player player) {
        if (player == null) return 0;
        return getTutorialStep(player.getUniqueId());
    }

    public void setTutorialStep(UUID uuid, int step) {
        plugin.getPlayerInfoManager().setTutorial(uuid, step);
    }

    public void setTutorialStep(Player player, int step) {
        if (player == null) return;
        setTutorialStep(player.getUniqueId(), step);
    }

    public boolean isTutorialCompleted(Player player) {
        return player != null && getTutorialStep(player) == -1;
    }

    public boolean isTutorialCompleted(UUID uuid) {
        return getTutorialStep(uuid) == -1;
    }

    /**
     * 다른 리스너에서 특정 퀘스트 완료 처리할 때 쓰면 됨.
     * 이미 -1인 유저는 건드리지 않음.
     */
    public void completeTutorialStep(Player player, int completedStep) {
        if (player == null) return;

        UUID uuid = player.getUniqueId();
        int current = getTutorialStep(uuid);

        if (current == -1) return;

        if (current < completedStep + 1) {
            setTutorialStep(uuid, completedStep + 1);
            String how = "";
            if(completedStep==0) how="통합 메뉴 열기";
            else if(completedStep==3){ how="완전 무장";plugin.getPlayerStateManager().setCustomLevelAndExp(player,10,0);}
            else if(completedStep==4){ how="스킬 사용";plugin.getPlayerStateManager().setCustomLevelAndExp(player,1,0);clearPlayerInventoryFully(player);}
            player.sendMessage("§f[§a튜토리얼§f]§e"+how+" 완료! 다음 단계로 넘어가주세요");
            notifyTutorialStepComplete(player);
        }
    }
    private void clearPlayerInventoryFully(Player player) {
        if (player == null) return;

        player.getInventory().clear();
        player.getInventory().setArmorContents(null);
        player.getInventory().setItemInOffHand(null);
        player.setItemOnCursor(null);
        player.updateInventory();
    }

    private void giveTutorialCompletionItems(Player player) {
        giveOrDrop(player, new ItemStack(Material.COOKED_BEEF, 50));
        giveOrDrop(player, new ItemStack(Material.LEATHER_HELMET, 1));
        giveOrDrop(player, new ItemStack(Material.LEATHER_CHESTPLATE, 1));
        giveOrDrop(player, new ItemStack(Material.LEATHER_LEGGINGS, 1));
        giveOrDrop(player, new ItemStack(Material.LEATHER_BOOTS, 1));
        giveOrDrop(player, new ItemStack(Material.IRON_SWORD, 1));
        giveOrDrop(player, new ItemStack(Material.IRON_PICKAXE, 1));
    }

    private void giveOrDrop(Player player, ItemStack item) {
        if (player == null || item == null || item.getType().isAir())
            return;

        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(item);
        for (ItemStack leftover : leftovers.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        }
    }

    public void teleportToTutorialStart(Player player) {
        if (player == null) return;
        if (plugin.getSlotMachineManager() != null && plugin.getSlotMachineManager().isInSession(player)) {
            player.sendMessage("§c슬롯머신 이용 중에는 튜토리얼 월드로 이동할 수 없습니다.");
            return;
        }
        teleportToRoom(player, FIRST_ROOM_N);
    }

    private void teleportToRoom(Player player, int n) {
        teleportToRoom(player,n,false);
    }
    private void teleportToRoom(Player player, int n,boolean back) {
        World world = getTutorialWorld();
        int yawB = 0;
        int xB = 0;
        if(back){yawB = 180;xB =8;}
        Location loc = new Location(
                world,
                n + 0.5+xB,
                ROOM_Y,
                START_Z + 0.5,
                -90f+yawB,
                0f
        );
        RPG_Server.getInstance().getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(player,loc);

        //player.teleport(loc);
    }

    private void teleportToMainWorld(Player player) {
        if (player == null) return;

        if (plugin.getMiningWorldManager() == null) {
            player.sendMessage("§c공원 이동 기능을 불러오지 못했습니다.");
            return;
        }

        boolean moved = plugin.getMiningWorldManager().teleportToMainFromMining(player);
        if (!moved)
            return;

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline())
                return;

            World parkWorld = Bukkit.getWorld(plugin.getMiningWorldManager().getMainWorldName());
            if (parkWorld == null || player.getWorld() != parkWorld)
                return;

            RPG_Server.getInstance()
                    .getPlayerInfoManager()
                    .getNameDisplayUtil()
                    .teleportWorldMove(player, parkWorld.getSpawnLocation());
        }, 2L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();

        int tutorial = getTutorialStep(p);
        if (tutorial == 100) tutorial = 1;
        if (tutorial == 200) tutorial = 2;

        if (tutorial != -1) {
            int finalTutorial = tutorial;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline()) return;

                int roomN = getRoomNByTutorialStep(finalTutorial);
                teleportToRoom(p, roomN);
                p.sendMessage("§f[§a튜토리얼§f]§e튜토리얼을 완료해주세요~");
            }, 2L);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onMove(PlayerMoveEvent e) {
        Player p = e.getPlayer();

        if (!isInTutorialWorld(p)) return;
        if (e.getTo() == null) return;

        Location from = e.getFrom();
        Location to = e.getTo();

        if (from.getBlockX() == to.getBlockX()
                && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ()) {
            return;
        }

        int x = to.getBlockX();
        int y = to.getBlockY();
        int z = to.getBlockZ();

        if (y != ROOM_Y-1 || z != START_Z) return;

        handlePortalBlock(p, x);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onTutorialHelperClick(PlayerInteractEntityEvent e) {
        if (!(e.getRightClicked() instanceof TextDisplay textDisplay)) return;
        if (!textDisplay.getScoreboardTags().contains(TUTORIAL_HELPER_TAG)) return;

        Player player = e.getPlayer();
        if (!isInTutorialWorld(player)) return;

        e.setCancelled(true);
        openTutorialHelperVideo(player);
    }

    @EventHandler(ignoreCancelled = false, priority = EventPriority.HIGHEST)
    public void onTutorialHelperLookClick(PlayerInteractEvent e) {
        Action action = e.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) return;

        Player player = e.getPlayer();
        if (!isInTutorialWorld(player)) return;
        if (!isLookingAtTutorialHelper(player)) return;

        e.setCancelled(true);
        openTutorialHelperVideo(player);
    }

    private void openTutorialHelperVideo(Player player) {
        if (isHelperClickCooldown(player)) return;

        int room = tutorialVideoRoom(player.getLocation());
        if (room < 1 || room > TUTORIAL_VIDEO_TIMES.length) {
            player.sendMessage("§f[§a튜토리얼§f]§c이 방에서는 튜토리얼 영상을 열 수 없습니다.");
            return;
        }

        String url = TUTORIAL_VIDEO_URL + TUTORIAL_VIDEO_TIMES[room - 1];
        player.showDialog(createTutorialHelperDialog(room, url));
    }

    private Dialog createTutorialHelperDialog(int room, String url) {
        Component title = Component.text("튜토리얼 영상", NamedTextColor.GOLD)
                .decorate(TextDecoration.BOLD);
        Component body = Component.text(room + "번방 튜토리얼 영상으로 이동합니다.", NamedTextColor.WHITE);

        ActionButton open = ActionButton.builder(Component.text("영상 열기", NamedTextColor.YELLOW)
                        .decorate(TextDecoration.BOLD))
                .tooltip(Component.text("유튜브 튜토리얼 영상을 엽니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.openUrl(url)))
                .width(120)
                .build();

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .tooltip(Component.text("창을 닫습니다.", NamedTextColor.GRAY))
                .width(80)
                .build();

        return Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(title)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.CLOSE)
                        .body(List.of(DialogBody.plainMessage(body, 360)))
                        .build())
                .type(DialogType.multiAction(List.of(open, close), close, 2)));
    }

    private boolean isHelperClickCooldown(Player player) {
        long now = System.currentTimeMillis();
        long last = helperClickCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - last < 500L) return true;

        helperClickCooldown.put(player.getUniqueId(), now);
        return false;
    }

    private boolean isLookingAtTutorialHelper(Player player) {
        Location eye = player.getEyeLocation();
        Vector direction = eye.getDirection().normalize();

        var rayResult = player.getWorld().rayTraceEntities(
                eye,
                direction,
                TUTORIAL_HELPER_CLICK_RANGE,
                0.8,
                entity -> entity instanceof TextDisplay
                        && entity.getScoreboardTags().contains(TUTORIAL_HELPER_TAG)
        );
        if (rayResult != null && rayResult.getHitEntity() != null) return true;

        double bestProjection = Double.MAX_VALUE;
        for (Entity entity : player.getNearbyEntities(TUTORIAL_HELPER_CLICK_RANGE, TUTORIAL_HELPER_CLICK_RANGE, TUTORIAL_HELPER_CLICK_RANGE)) {
            if (!(entity instanceof TextDisplay)) continue;
            if (!entity.getScoreboardTags().contains(TUTORIAL_HELPER_TAG)) continue;

            Vector toEntity = entity.getLocation().toVector().subtract(eye.toVector());
            double distance = toEntity.length();
            if (distance < 0.5 || distance > TUTORIAL_HELPER_CLICK_RANGE) continue;

            double projection = toEntity.dot(direction);
            if (projection <= 0.0) continue;

            double perpendicularSquared = Math.max(0.0, toEntity.lengthSquared() - projection * projection);
            if (perpendicularSquared > 1.2 * 1.2) continue;

            Vector toEntityDirection = toEntity.clone().normalize();
            if (direction.dot(toEntityDirection) < 0.92) continue;

            if (projection < bestProjection) {
                bestProjection = projection;
            }
        }

        return bestProjection != Double.MAX_VALUE;
    }

    private int tutorialVideoRoom(Location location) {
        if (location == null || !isTutorialWorld(location.getWorld())) return -1;

        int nearestRoomN = Math.round((float) (location.getX() - START_X) / ROOM_INTERVAL) * ROOM_INTERVAL;
        int room = (nearestRoomN / ROOM_INTERVAL) + 1;

        double roomCenterX = START_X + nearestRoomN + 0.5;
        if (Math.abs(location.getX() - roomCenterX) > ROOM_INTERVAL / 2.0) return -1;

        return room;
    }

    private boolean isPortalCooldown(Player p) {
        long now = System.currentTimeMillis();
        long last = portalCooldown.getOrDefault(p.getUniqueId(), 0L);

        if (now - last < 700) {
            return true;
        }

        portalCooldown.put(p.getUniqueId(), now);
        return false;
    }

    private void handlePortalBlock(Player p, int x) {
        // 뒤로 가기 포탈: n - 30
        // n은 100부터 700까지
        for (int n = FIRST_ROOM_N + ROOM_INTERVAL; n <= LAST_ROOM_N; n += ROOM_INTERVAL) {
            if (x == n - PORTAL_OFFSET+7) {
                int prevRoom = n - ROOM_INTERVAL;
                teleportToRoom(p, prevRoom,true);
                p.sendMessage("§f[§a튜토리얼§f]§e이전 튜토리얼 방으로 이동했습니다.");
                return;
            }
        }

        // 앞으로 가기 포탈: n + 30
        // n은 0부터 700까지
        for (int n = FIRST_ROOM_N; n <= LAST_ROOM_N; n += ROOM_INTERVAL) {
            if (x == n + PORTAL_OFFSET) {
                handleNextPortal(p, n);
                return;
            }
        }
    }

    private void handleNextPortal(Player p, int currentRoomN) {
        int tutorial = getTutorialStep(p);
        if(tutorial==100){
            giveStarterItems(p);
            setTutorialStep(p.getUniqueId(),2);
            tutorial = getTutorialStep(p);
        }
        if(tutorial==200){
            Enchant.giveTutorialNetheriteArmorSet(p);
            setTutorialStep(p.getUniqueId(),3);
            tutorial = getTutorialStep(p);
        }
        boolean completedUser = tutorial == -1;
        int roomIndex = currentRoomN / ROOM_INTERVAL;

        /*
         * 0번 방에서 다음 방으로 가려면 tutorial >= 1
         * 100번 방에서 다음 방으로 가려면 tutorial >= 2
         * ...
         * 700번 마지막 방에서 종료하려면 tutorial >= 8
         */
        int requiredStep = roomIndex + 1;

        if (!completedUser && tutorial < requiredStep) {
            if (isPortalCooldown(p)) return;
            p.sendMessage("§f[§a튜토리얼§f]§e§c해당 튜토리얼을 완료하고 넘어갈 수 있습니다.");
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 1f, 0.8f);
            return;
        }

        if (currentRoomN >= LAST_ROOM_N) {
            finishTutorialOrExit(p);
            return;
        }

        int nextRoom = currentRoomN + ROOM_INTERVAL;
        teleportToRoom(p, nextRoom);

        p.sendMessage("§f[§a튜토리얼§f]§e다음 튜토리얼 방으로 이동했습니다.");
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.5f);

        if(tutorial==5){

            p.sendMessage("§f[§a튜토리얼§f]§e튜토리얼을 모두 완료했습니다! 나가기 전 강해지는 방법을 한번 보고 가세요!");
            p.sendMessage("§f[§a튜토리얼§f]§e튜토리얼 완료 보상으로 §f1000§e💰, 고기 50개, 가죽 세트, 철검, 철곡괭이 획득");
            plugin.getPlayerInfoManager().addMoney(p,1000);
            giveTutorialCompletionItems(p);
            setTutorialStep(p,-1);
            notifyTutorialFinished(p);
            if (plugin.getIslandManager() != null) {
                plugin.getIslandManager().ensureOwnIslandExists(p);
            }
            if (plugin.getQuestManager() != null) {
                plugin.getQuestManager().startFirstQuestAfterTutorial(p);
            }
            pendingReferralDialogAfterExit.add(p.getUniqueId());

        }
    }

    private void notifyTutorialStepComplete(Player player) {
        if (player == null) return;
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.9f, 1.15f);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.7f, 1.45f);
        showTutorialToast(player, "튜토리얼 완료!\n다음 방으로 넘어가세요");
    }

    private void notifyTutorialFinished(Player player) {
        if (player == null) return;
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 1.0f, 1.0f);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.9f, 1.25f);
        showTutorialToast(player, "튜토리얼 완료!\n초보자 퀘스트로 넘어가세요");
    }

    private void showTutorialToast(Player player, String text) {
        try {
            if (Bukkit.getPluginManager().isPluginEnabled("UltimateAdvancementAPI")) {
                UltimateAdvancementAPI.getInstance(plugin).displayCustomToast(
                        player,
                        new ItemStack(Material.KNOWLEDGE_BOOK),
                        text,
                        AdvancementFrameType.TASK
                );
                return;
            }
        } catch (Throwable ignored) {
        }

        player.sendTitle("§6§l튜토리얼", "§f" + text.replace("\n", " "), 5, 45, 10);
    }

    private void finishTutorialOrExit(Player p) {
        int tutorial = getTutorialStep(p);

        p.sendMessage("§f[§a튜토리얼§f]§e메인 월드로 돌아갑니다.");


        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
        teleportToMainWorld(p);
        if (pendingReferralDialogAfterExit.remove(p.getUniqueId())
                && plugin.getPromotionalReferralManager() != null) {
            plugin.getPromotionalReferralManager().openAfterTutorial(p);
        }
    }

    public void giveStarterItems(Player p) {
        // 나무칼
        p.getInventory().addItem(new ItemStack(Material.WOODEN_SWORD, 1));

        // 강화재료 1개씩
        p.getInventory().addItem(new ItemStack(Material.OAK_LOG, 1));       // 나무
        p.getInventory().addItem(new ItemStack(Material.SMOOTH_STONE, 1));    // 돌
        p.getInventory().addItem(new ItemStack(Material.COPPER_INGOT, 1));    // 구리
        p.getInventory().addItem(new ItemStack(Material.IRON_INGOT, 1));      // 철
        p.getInventory().addItem(new ItemStack(Material.GOLD_INGOT, 1));      // 금
        p.getInventory().addItem(new ItemStack(Material.DIAMOND, 1));         // 다이아
        p.getInventory().addItem(new ItemStack(Material.NETHERITE_INGOT, 1)); // 네더라이트

        // 에너지 지급
        plugin.getPlayerInfoManager().addEnergyPoints(p, 1);

        p.sendMessage(ChatColor.GREEN + "나무칼, 강화재료 1개씩, 에너지 1개를 지급했습니다.");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("플레이어만 사용할 수 있습니다.");
            return true;
        }


        teleportToTutorialStart(p);
        p.sendMessage("§f[§a튜토리얼§f]§e튜토리얼 월드에 입장합니다.");

        return true;
    }
    private int getRoomNByTutorialStep(int tutorial) {
        if (tutorial <= 0) return 0;
        if (tutorial >= 8) return LAST_ROOM_N;

        return tutorial * ROOM_INTERVAL;
    }
}
