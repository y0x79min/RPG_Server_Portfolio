package org.y0x79min.rPG_Server.slotmachine;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.block.data.type.Switch;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.AchievementManager;
import org.y0x79min.rPG_Server.database.SlotMachineRepository;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class SlotMachineManager implements Listener, TabExecutor {

    private static final String DISPLAY_TAG = "rpg_slot_machine_display";
    private static final String SESSION_DISPLAY_TAG = "rpg_slot_machine_session_display";
    private static final String BOARD_DISPLAY_TAG = "rpg_slot_machine_board_display";
    private static final String SEAT_TAG = "rpg_slot_machine_seat";
    private static final String DROP_TAG = "rpg_slot_machine_reward_drop";
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private static final NumberFormat NUMBER = NumberFormat.getIntegerInstance(Locale.KOREA);
    private static final long SEAT_REENTER_COOLDOWN_MILLIS = 10_000L;

    // 슬롯머신 표시 위치/크기 튜닝값
    private static final double TOP_BASE_REWARD_Y = 2.55;
    private static final double TOP_REWARD_STRIP_Y = 2.18;
    private static final float TOP_BASE_REWARD_SCALE = 1.05f;
    private static final float TOP_REWARD_STRIP_SCALE = 0.62f;

    private static final double BOARD_TOP_Y = 1.48;
    private static final double BOARD_ROW_GAP = 0.50;
    private static final double BOARD_COL_GAP = 0.45;
    private static final double BOARD_FRONT_OFFSET = -0.57;
    private static final double BOARD_SIDE_OFFSET = -0.01;
    private static final float BOARD_SYMBOL_SCALE = 1.70f;
    private static final double CONTROL_TEXT_Y = 0.55;

    private final RPG_Server plugin;
    private final SlotMachineRepository repository;
    private final Map<Integer, Machine> machines = new HashMap<>();
    private final Map<BlockKey, Machine> bySeat = new HashMap<>();
    private final Map<BlockKey, Machine> byLever = new HashMap<>();
    private final Map<UUID, MachineSession> sessionsByPlayer = new HashMap<>();
    private final Map<Integer, MachineSession> sessionsByMachine = new HashMap<>();
    private final Map<UUID, Long> lastLeftSeatAtMillis = new HashMap<>();

    private BukkitTask statusTask;

    public SlotMachineManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.repository = plugin.getDatabaseManager().slotMachines();
    }

    public void enable() {
        for (SlotMachineRepository.MachineRecord record : repository.loadMachines()) {
            Machine machine = new Machine(record.id(), record.name(), record.type(), record.base(), record.facing(),
                    SlotMachineLogic.decodeBoard(record.type(), record.lastBoard()));
            machines.put(machine.id, machine);
            indexMachine(machine);
            cleanupDisplayEntities(machine, true);
            spawnDisplays(machine);
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            refreshSessionDisplayVisibility(player);
        }
        statusTask = Bukkit.getScheduler().runTaskTimer(plugin, this::tickStatusDisplays, 20L, 20L);
    }

    public void shutdown() {
        if (statusTask != null) {
            statusTask.cancel();
            statusTask = null;
        }
        for (MachineSession session : new ArrayList<>(sessionsByPlayer.values())) {
            endSession(session.playerId, true, false, "서버가 종료되어 슬롯머신 이용을 종료했습니다.");
        }
        machines.values().forEach(this::removeRuntimeEntities);
        machines.clear();
        bySeat.clear();
        byLever.clear();
    }

    public boolean isInSession(UUID playerId) {
        return playerId != null && sessionsByPlayer.containsKey(playerId);
    }

    public boolean isInSession(Player player) {
        return player != null && isInSession(player.getUniqueId());
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c플레이어만 사용할 수 있습니다.");
            return true;
        }
        if (!player.isOp() && !player.hasPermission("rpg.admin.slotmachine")) {
            player.sendMessage("§c권한이 없습니다.");
            return true;
        }
        if (args.length < 2) {
            player.sendMessage("§e/슬롯머신 생성 <자원|골드> <이름>");
            player.sendMessage("§e/슬롯머신 제거 <아이디>");
            return true;
        }

        if ("생성".equalsIgnoreCase(args[0])) {
            SlotMachineLogic.MachineType type = SlotMachineLogic.MachineType.RESOURCE;
            String name;
            if (args.length >= 3 && isMachineType(args[1])) {
                type = SlotMachineLogic.MachineType.parse(args[1]);
                name = args[2].trim();
            } else {
                name = args[1].trim();
            }
            if (name.isBlank()) {
                player.sendMessage("§c이름을 입력해주세요.");
                return true;
            }
            createMachine(player, type, name);
            return true;
        }

        if ("제거".equalsIgnoreCase(args[0])) {
            int id;
            try {
                id = Integer.parseInt(args[1]);
            } catch (NumberFormatException ex) {
                player.sendMessage("§c아이디는 숫자로 입력해주세요.");
                return true;
            }
            removeMachine(player, id);
            return true;
        }

        player.sendMessage("§e/슬롯머신 생성 <자원|골드> <이름>");
        player.sendMessage("§e/슬롯머신 제거 <아이디>");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!(sender instanceof Player player) || (!player.isOp() && !player.hasPermission("rpg.admin.slotmachine"))) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            return List.of("생성", "제거");
        }
        if (args.length == 2 && "제거".equalsIgnoreCase(args[0])) {
            return machines.keySet().stream().map(String::valueOf).toList();
        }
        if (args.length == 2 && "생성".equalsIgnoreCase(args[0])) {
            return List.of("자원", "골드");
        }
        return Collections.emptyList();
    }

    private boolean isMachineType(String raw) {
        return "자원".equalsIgnoreCase(raw) || "resource".equalsIgnoreCase(raw)
                || "골드".equalsIgnoreCase(raw) || "gold".equalsIgnoreCase(raw)
                || "돈".equalsIgnoreCase(raw) || "money".equalsIgnoreCase(raw);
    }

    private void createMachine(Player player, SlotMachineLogic.MachineType type, String name) {
        BlockFace facing = cardinal(player.getLocation().getYaw());
        Location base = player.getLocation().getBlock().getLocation();
        SlotMachineLogic.Symbol[] board = SlotMachineLogic.decodeBoard(type, null);
        placeMachineBlocks(base, facing, type);
        int id = repository.insertMachine(name, type, base, facing, SlotMachineLogic.encodeBoard(board));
        Machine machine = new Machine(id, name, type, base, facing, board);
        machines.put(id, machine);
        indexMachine(machine);
        spawnDisplays(machine);
        player.sendMessage("§a슬롯머신을 생성했습니다. §fID: §e" + id + " §7(" + type.korean() + "/" + name + ")");
    }

    private void removeMachine(Player player, int id) {
        Machine machine = machines.remove(id);
        if (machine == null) {
            player.sendMessage("§c해당 슬롯머신을 찾을 수 없습니다.");
            return;
        }
        MachineSession session = sessionsByMachine.get(id);
        if (session != null) {
            endSession(session.playerId, true, false, "슬롯머신이 제거되어 이용을 종료했습니다.");
        }
        unindexMachine(machine);
        removeRuntimeEntities(machine);
        cleanupDisplayEntities(machine, true);
        repository.deleteMachine(id);
        player.sendMessage("§a슬롯머신 표시물과 인식을 제거했습니다. §fID: §e" + id);
    }

    private void placeMachineBlocks(Location base, BlockFace facing, SlotMachineLogic.MachineType type) {
        World world = Objects.requireNonNull(base.getWorld());
        Vector front = vector(facing);
        Vector right = vector(rightOf(facing));
        Location seat = base.clone().subtract(front);
        Location control = base.clone().add(front);
        Location monitor = base.clone().add(front.clone().multiply(2));
        boolean gold = type == SlotMachineLogic.MachineType.GOLD;

        Block stairBlock = world.getBlockAt(seat);
        stairBlock.setType(gold ? Material.ACACIA_STAIRS : Material.CHERRY_STAIRS, false);
        Stairs stairs = (Stairs) stairBlock.getBlockData();
        stairs.setFacing(facing.getOppositeFace());
        stairs.setHalf(Bisected.Half.BOTTOM);
        stairBlock.setBlockData(stairs, false);

        Block leverBlock = world.getBlockAt(control);
        leverBlock.setType(Material.LEVER, false);
        Switch lever = (Switch) leverBlock.getBlockData();
        lever.setFace(Switch.Face.FLOOR);
        lever.setFacing(facing);
        lever.setPowered(true);
        leverBlock.setBlockData(lever, false);

        for (int col = -1; col <= 1; col++) {
            Location column = monitor.clone().add(right.clone().multiply(col));
            for (int y = 0; y < 2; y++) {
                world.getBlockAt(column.clone().add(0, y, 0)).setType(gold ? Material.ACACIA_LOG : Material.CHERRY_LOG,
                        false);
            }
            Block slabBlock = world.getBlockAt(column.clone().add(0, 2, 0));
            slabBlock.setType(gold ? Material.ACACIA_SHELF : Material.CHERRY_SHELF, false);
            if (slabBlock.getBlockData() instanceof Directional shelf) {
                shelf.setFacing(facing.getOppositeFace());
                slabBlock.setBlockData(shelf, false);
            }
        }
    }

    private void indexMachine(Machine machine) {
        bySeat.put(BlockKey.of(machine.seatBlock()), machine);
        byLever.put(BlockKey.of(machine.leverLocation()), machine);
    }

    private void unindexMachine(Machine machine) {
        bySeat.remove(BlockKey.of(machine.seatBlock()));
        byLever.remove(BlockKey.of(machine.leverLocation()));
    }

    private void cleanupDisplayEntities(Machine machine, boolean removeSeats) {
        World world = machine.base.getWorld();
        if (world == null) {
            return;
        }
        String tag = machineTag(machine.id);
        Location center = machine.base.clone().add(vector(machine.facing).multiply(2)).add(0.5, 1.2, 0.5);
        for (Entity entity : world.getNearbyEntities(center, 8.0, 5.0, 8.0)) {
            boolean machineEntity = entity.getScoreboardTags().contains(tag);
            if (machineEntity && entity.getScoreboardTags().contains(DISPLAY_TAG)) {
                entity.remove();
                continue;
            }
            if (machineEntity && entity.getScoreboardTags().contains(SEAT_TAG)
                    && (removeSeats || !isActiveSeat(machine, entity))) {
                entity.remove();
            }
        }
    }

    private void spawnDisplays(Machine machine) {
        machine.boardDisplays.clear();
        machine.sessionDisplays.clear();
        World world = machine.base.getWorld();
        if (world == null) {
            return;
        }
        spawnBoardDisplays(machine, world);
        machine.baseRewardDisplay = spawnText(machine, machine.topTextLocation(0.72, TOP_BASE_REWARD_Y),
                baseRewardText(machine.type, SlotMachineLogic.baseRewardForLevel(machine.type, 1)),
                TOP_BASE_REWARD_SCALE, false);
        machine.rewardStripDisplay = spawnText(machine, machine.topTextLocation(0.72, TOP_REWARD_STRIP_Y),
                rewardStrip(machine.type, DedicatedEnhanceResource.newMap(), 0L), TOP_REWARD_STRIP_SCALE, false);
        machine.spinTextDisplay = spawnText(machine, machine.controlTextLocation(), startText(10L), 0.72f, false);
        machine.spinTextDisplay.setBillboard(Display.Billboard.CENTER);
        machine.statusDisplay = spawnFloorText(machine, machine.statusLocation(), statusComponent(1, 10L, "정지"), 0.62f);
        machine.sessionDisplays.add(machine.baseRewardDisplay);
        machine.sessionDisplays.add(machine.rewardStripDisplay);
        machine.sessionDisplays.add(machine.spinTextDisplay);
        machine.sessionDisplays.add(machine.statusDisplay);
        for (Player player : Bukkit.getOnlinePlayers()) {
            refreshSessionDisplayVisibility(player);
        }
        updateBoard(machine, machine.board, false);
    }

    private void respawnDisplays(Machine machine) {
        if (!displayChunksLoaded(machine)) {
            return;
        }
        removeRuntimeEntities(machine);
        cleanupDisplayEntities(machine, false);
        spawnDisplays(machine);
        MachineSession session = sessionsByMachine.get(machine.id);
        if (session != null) {
            updateSessionDisplays(session);
        }
        refreshSessionDisplayVisibility(machine);
    }

    private void spawnBoardDisplays(Machine machine, World world) {
        for (int row = 0; row < SlotMachineLogic.ROWS; row++) {
            for (int col = 0; col < SlotMachineLogic.COLS; col++) {
                int index = SlotMachineLogic.idx(row, col);
                Location loc = machine.boardLocation(row, col);
                TextDisplay display = spawnText(machine, loc, machine.board[index].sprite(), BOARD_SYMBOL_SCALE, true);
                display.addScoreboardTag(BOARD_DISPLAY_TAG);
                display.setBackgroundColor(Color.fromARGB(120, 255, 255, 255));
                machine.boardDisplays.add(display);
            }
        }
    }

    private TextDisplay spawnText(Machine machine, Location loc, Component text, float scale, boolean board) {
        TextDisplay display = (TextDisplay) loc.getWorld().spawnEntity(loc, EntityType.TEXT_DISPLAY);
        display.text(text);
        display.setBillboard(Display.Billboard.FIXED);
        display.setRotation(yawFromFace(machine.facing), 0f);
        display.setAlignment(TextDisplay.TextAlignment.CENTER);
        display.setSeeThrough(false);
        display.setTextOpacity((byte) 255);
        display.setPersistent(false);
        display.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f(scale, scale, scale), new AxisAngle4f()));
        display.addScoreboardTag(DISPLAY_TAG);
        display.addScoreboardTag(machineTag(machine.id));
        if (!board) {
            display.addScoreboardTag(SESSION_DISPLAY_TAG);
        }
        return display;
    }

    private TextDisplay spawnFloorText(Machine machine, Location loc, Component text, float scale) {
        TextDisplay display = spawnText(machine, loc, text, scale, false);
        display.setRotation(yawFromFace(machine.facing), -90f);
        display.setBackgroundColor(Color.fromARGB(96, 0, 0, 0));
        return display;
    }

    private void removeRuntimeEntities(Machine machine) {
        for (TextDisplay display : machine.allDisplays()) {
            if (isAlive(display)) {
                display.remove();
            }
        }
        machine.boardDisplays.clear();
        machine.sessionDisplays.clear();
    }

    private void refreshSessionDisplayVisibility(Player player) {
        for (Machine machine : machines.values()) {
            refreshSessionDisplayVisibility(player, machine);
        }
    }

    private void refreshSessionDisplayVisibility(Machine machine) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            refreshSessionDisplayVisibility(player, machine);
        }
    }

    private void refreshSessionDisplayVisibility(Player player, Machine machine) {
        MachineSession active = sessionsByMachine.get(machine.id);
        boolean occupied = active != null;
        boolean owner = occupied && active.playerId.equals(player.getUniqueId());

        for (TextDisplay display : machine.sessionDisplays) {
            if (!isAlive(display)) {
                continue;
            }
            boolean visible = display == machine.spinTextDisplay ? owner : occupied;
            if (visible) {
                player.showEntity(plugin, display);
            } else {
                player.hideEntity(plugin, display);
            }
        }
    }

    private void tickStatusDisplays() {
        long now = System.currentTimeMillis();
        for (MachineSession session : sessionsByPlayer.values()) {
            SlotMachineLogic.normalizeLevel(session.playerState, now);
            if (!session.resolving) {
                updateSessionDisplays(session);
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onInteract(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND || event.getClickedBlock() == null) {
            return;
        }
        BlockKey key = BlockKey.of(event.getClickedBlock());
        Machine machine = bySeat.get(key);
        if (machine != null) {
            event.setCancelled(true);
            enterSession(event.getPlayer(), machine);
            return;
        }
        machine = byLever.get(key);
        if (machine != null) {
            event.setCancelled(true);
            pullLever(event.getPlayer(), machine);
            return;
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onMove(PlayerMoveEvent event) {
        Player player = event.getPlayer();
        MachineSession session = sessionsByPlayer.get(player.getUniqueId());
        if (session == null || event.getTo() == null) {
            return;
        }
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from.getBlockX() == to.getBlockX() && from.getBlockY() == to.getBlockY()
                && from.getBlockZ() == to.getBlockZ()) {
            return;
        }
        if (session.spinning || session.resolving) {
            if (player.getVehicle() == session.seat) {
                event.setTo(from);
            } else {
                Bukkit.getScheduler().runTask(plugin,
                        () -> completeSessionImmediatelyAndEnd(session, "슬롯머신 이용을 종료했습니다."));
            }
            return;
        }
        endSession(player.getUniqueId(), true, false, "슬롯머신 이용을 종료했습니다.");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onDismount(EntityDismountEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        MachineSession session = sessionsByPlayer.get(player.getUniqueId());
        if (session == null) {
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (session.spinning || session.resolving) {
                completeSessionImmediatelyAndEnd(session, "슬롯머신 이용을 종료했습니다.");
            } else {
                endSession(player.getUniqueId(), true, false, "슬롯머신 이용을 종료했습니다.");
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        MachineSession session = sessionsByPlayer.get(event.getPlayer().getUniqueId());
        if (session != null && (session.spinning || session.resolving)) {
            completeSessionImmediatelyAndEnd(session, null);
            return;
        }
        endSession(event.getPlayer().getUniqueId(), true, false, null);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> refreshSessionDisplayVisibility(event.getPlayer()), 5L);
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (Machine machine : machines.values()) {
                if (machineTouchesChunk(machine, event.getChunk())) {
                    if (isMachineBusy(machine)) {
                        ensureDisplaysReady(machine);
                        MachineSession session = sessionsByMachine.get(machine.id);
                        if (session != null) {
                            updateSessionDisplays(session);
                        }
                        refreshSessionDisplayVisibility(machine);
                    } else {
                        respawnDisplays(machine);
                    }
                }
            }
        }, 2L);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getItem().getScoreboardTags().contains(DROP_TAG)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryPickup(InventoryPickupItemEvent event) {
        if (event.getItem().getScoreboardTags().contains(DROP_TAG)) {
            event.setCancelled(true);
        }
    }

    private void enterSession(Player player, Machine machine) {
        MachineSession occupied = sessionsByMachine.get(machine.id);
        if (occupied != null && !occupied.playerId.equals(player.getUniqueId())) {
            player.sendMessage("§c게임에 참여할 수 없습니다.");
            return;
        }
        if (sessionsByPlayer.containsKey(player.getUniqueId())) {
            return;
        }

        long now = System.currentTimeMillis();
        long lastLeftAt = lastLeftSeatAtMillis.getOrDefault(player.getUniqueId(), 0L);
        long waitMillis = SEAT_REENTER_COOLDOWN_MILLIS - (now - lastLeftAt);
        if (waitMillis > 0L) {
            long waitSeconds = Math.max(1L, (waitMillis + 999L) / 1000L);
            player.sendMessage("§c[슬롯머신] 도박 중독 예방을 위해 §e" + waitSeconds + "초§c 뒤에 다시 앉아주세요.");
            return;
        }

        SlotMachineLogic.PlayerSlotState state = repository.loadPlayerState(player.getUniqueId(), machine.type);
        SlotMachineLogic.normalizeLevel(state, now);
        repository.savePlayerState(player.getUniqueId(), machine.type, state);

        ArmorStand seat = spawnSeat(player, machine);
        MachineSession session = new MachineSession(machine, player.getUniqueId(), state, seat);
        sessionsByPlayer.put(player.getUniqueId(), session);
        sessionsByMachine.put(machine.id, session);
        refreshSessionDisplayVisibility(machine);
        updateSessionDisplays(session);
        player.playSound(player.getLocation(), Sound.ENTITY_HORSE_SADDLE, 0.7f, 1.25f);
    }

    private ArmorStand spawnSeat(Player player, Machine machine) {
        Location loc = machine.seatLocation();
        ArmorStand stand = (ArmorStand) loc.getWorld().spawnEntity(loc, EntityType.ARMOR_STAND);
        stand.addScoreboardTag(SEAT_TAG);
        stand.addScoreboardTag(machineTag(machine.id));
        stand.setInvisible(true);
        stand.setInvulnerable(true);
        stand.setGravity(false);
        stand.setSmall(true);
        stand.setSilent(true);
        stand.setPersistent(false);
        stand.getPersistentDataContainer().set(pluginKey("slot_seat"), PersistentDataType.INTEGER, machine.id);
        player.teleport(loc);
        stand.addPassenger(player);
        return stand;
    }

    private void pullLever(Player player, Machine machine) {
        MachineSession session = sessionsByMachine.get(machine.id);
        if (session == null || !session.playerId.equals(player.getUniqueId())) {
            player.sendMessage("§c슬롯머신 의자에 앉아야 이용할 수 있습니다.");
            return;
        }
        if (!ensureDisplaysReady(machine)) {
            player.sendMessage("§c슬롯머신 표시물을 준비 중입니다. 잠시 후 다시 시도해주세요.");
            return;
        }
        if (session.spinning) {
            if (session.nextStopColumn < SlotMachineLogic.COLS) {
                animateLever(machine);
                queueColumnStop(session, true);
            }
            return;
        }
        if (session.resolving) {
            return;
        }

        long now = System.currentTimeMillis();
        SlotMachineLogic.normalizeLevel(session.playerState, now);
        long cost = SlotMachineLogic.costForLevel(session.machine.type, session.playerState.level());
        long money = plugin.getPlayerInfoManager().getMoney(player);
        if (money < cost) {
            player.sendMessage("§c골드가 부족합니다. §7필요 골드: §e" + NUMBER.format(cost) + "💰");
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.9f, 0.7f);
            updateSessionDisplays(session);
            return;
        }
        if (!plugin.getPlayerInfoManager().takeMoney(player, cost)) {
            player.sendMessage("§c골드 차감에 실패했습니다.");
            return;
        }
        AchievementManager achievements = plugin.getPlayerStateManager().getAchievementManager();
        if (achievements != null) {
            achievements.addProgressByKey(player, AchievementManager.PROGRESS_SLOT_GOLD_SPENT,
                    cost > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) cost);
        }

        animateLever(machine);
        startSpin(session);
    }

    private void animateLever(Machine machine) {
        Block block = machine.leverBlock();
        if (block.getBlockData() instanceof Switch lever) {
            lever.setPowered(false);
            block.setBlockData(lever, false);
            block.getWorld().playSound(block.getLocation().add(0.5, 0.5, 0.5), Sound.BLOCK_LEVER_CLICK, 0.8f, 0.65f);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (block.getBlockData() instanceof Switch up) {
                    up.setPowered(true);
                    block.setBlockData(up, false);
                    block.getWorld().playSound(block.getLocation().add(0.5, 0.5, 0.5), Sound.BLOCK_LEVER_CLICK, 0.55f,
                            1.35f);
                }
            }, 2L);
        }
    }

    private void startSpin(MachineSession session) {
        Machine machine = session.machine;
        if (!ensureDisplaysReady(machine)) {
            Player player = Bukkit.getPlayer(session.playerId);
            if (player != null) {
                player.sendMessage("§c슬롯머신 표시물을 준비 중입니다. 잠시 후 다시 시도해주세요.");
            }
            return;
        }
        session.spinning = true;
        session.resolving = false;
        session.settledColumns = 0;
        session.nextStopColumn = 0;
        session.generated = SlotMachineLogic.generateBoard(machine.type);
        session.result = SlotMachineLogic.calculateRewards(machine.type, session.generated.board(),
                session.playerState.level());
        session.baseReward = SlotMachineLogic.baseRewardForLevel(machine.type, session.playerState.level());
        session.displayRewards.clear();
        session.displayRewards.putAll(DedicatedEnhanceResource.newMap());
        session.displayGoldReward = 0L;
        session.payoutCommitted = false;
        cancelResolveTasks(session);
        session.reelTasks.clear();
        session.stoppingColumns.clear();
        if (machine.spinTextDisplay != null) {
            machine.spinTextDisplay.text(stopText());
        }
        if (machine.baseRewardDisplay != null) {
            machine.baseRewardDisplay.text(baseRewardText(machine.type, session.baseReward));
        }
        if (machine.rewardStripDisplay != null) {
            machine.rewardStripDisplay
                    .text(rewardStrip(machine.type, session.displayRewards, session.displayGoldReward));
        }

        for (int col = 0; col < SlotMachineLogic.COLS; col++) {
            final int reelCol = col;
            BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> shiftColumnRandom(machine, reelCol), 0L,
                    2L);
            session.reelTasks.put(reelCol, task);
        }
        startSpinSound(session);
        for (TextDisplay display : machine.boardDisplays) {
            display.setBackgroundColor(Color.fromARGB(255, 0, 0, 0));
        }
        scheduleAutoStop(session);
    }

    private void startSpinSound(MachineSession session) {
        if (session.spinSoundTask != null) {
            session.spinSoundTask.cancel();
            session.spinSoundTask = null;
        }

        session.spinSoundTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!session.spinning || !sessionsByPlayer.containsKey(session.playerId)) {
                if (session.spinSoundTask != null) {
                    session.spinSoundTask.cancel();
                    session.spinSoundTask = null;
                }
                return;
            }

            // slowStopColumn에서 틱틱틱 소리가 나는 동안은
            // 빠른 회전 경험치 소리를 완전히 멈춘다.
            if (!session.stoppingColumns.isEmpty()) {
                return;
            }

            // 마지막 열이 정지하기 시작한 뒤에는 다시 재생하지 않는다.
            if (session.nextStopColumn >= SlotMachineLogic.COLS) {
                return;
            }

            Player player = Bukkit.getPlayer(session.playerId);
            if (player != null) {
                player.playSound(
                        player.getLocation(),
                        Sound.ENTITY_EXPERIENCE_ORB_PICKUP,
                        0.35f,
                        1.25f);
            }
        }, 0L, 2L);
    }

    private void shiftColumnRandom(Machine machine, int col) {
        for (int row = SlotMachineLogic.ROWS - 1; row >= 0; row--) {
            int index = SlotMachineLogic.idx(row, col);
            SlotMachineLogic.Symbol symbol = row == 0
                    ? randomSymbol(machine.type)
                    : machine.visualBoard[SlotMachineLogic.idx(row - 1, col)];
            machine.visualBoard[index] = symbol;
            TextDisplay display = boardDisplay(machine, index);
            if (display != null) {
                display.text(symbol.sprite());
            }
        }
    }

    private SlotMachineLogic.Symbol randomSymbol(SlotMachineLogic.MachineType type) {
        SlotMachineLogic.Symbol[] symbols = SlotMachineLogic.symbolsFor(type);
        return symbols[ThreadLocalRandom.current().nextInt(symbols.length)];
    }

    private void scheduleAutoStop(MachineSession session) {
        if (session.autoStopTask != null) {
            session.autoStopTask.cancel();
        }
        session.autoStopTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            while (session.spinning && session.nextStopColumn < SlotMachineLogic.COLS) {
                queueColumnStop(session, false);
            }
        }, 20L * 30L);
    }

    private void queueColumnStop(MachineSession session, boolean resetTimer) {
        if (!session.spinning || session.nextStopColumn >= SlotMachineLogic.COLS) {
            return;
        }
        if (resetTimer) {
            finishPendingStoppingColumns(session);
        }
        int col = session.nextStopColumn++;
        if (resetTimer && session.nextStopColumn < SlotMachineLogic.COLS) {
            scheduleAutoStop(session);
        }
        if (session.nextStopColumn >= SlotMachineLogic.COLS && session.autoStopTask != null) {
            session.autoStopTask.cancel();
            session.autoStopTask = null;
        }
        BukkitTask reel = session.reelTasks.remove(col);
        if (reel != null) {
            reel.cancel();
        }
        int extraDrops = 3 + ThreadLocalRandom.current().nextInt(6);
        session.stoppingColumns.add(col);
        slowStopColumn(session, col, extraDrops, 2L);
    }

    private void slowStopColumn(MachineSession session, int col, int remainingDrops, long delayTicks) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!session.spinning || !sessionsByPlayer.containsKey(session.playerId)
                    || !session.stoppingColumns.contains(col)) {
                return;
            }
            if (remainingDrops > 0) {
                if (remainingDrops <= SlotMachineLogic.ROWS) {
                    int finalRowEnteringFromTop = remainingDrops - 1;
                    shiftColumnWithTop(session.machine, col,
                            session.generated.board()[SlotMachineLogic.idx(finalRowEnteringFromTop, col)]);
                } else {
                    shiftColumnRandom(session.machine, col);
                }
                Player player = Bukkit.getPlayer(session.playerId);
                if (player != null) {
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.42f,
                            1.05f + (col * 0.06f));
                }
                slowStopColumn(session, col, remainingDrops - 1, Math.min(delayTicks + 1L, 7L));
                return;
            }
            settleColumn(session, col);
        }, delayTicks);
    }

    private void finishPendingStoppingColumns(MachineSession session) {
        for (int col : new ArrayList<>(session.stoppingColumns)) {
            if (session.spinning && sessionsByPlayer.containsKey(session.playerId)) {
                settleColumn(session, col);
            }
        }
    }

    private void shiftColumnWithTop(Machine machine, int col, SlotMachineLogic.Symbol topSymbol) {
        for (int row = SlotMachineLogic.ROWS - 1; row >= 0; row--) {
            int index = SlotMachineLogic.idx(row, col);
            SlotMachineLogic.Symbol symbol = row == 0
                    ? topSymbol
                    : machine.visualBoard[SlotMachineLogic.idx(row - 1, col)];
            machine.visualBoard[index] = symbol;
            TextDisplay display = boardDisplay(machine, index);
            if (display != null) {
                display.text(symbol.sprite());
            }
        }
    }

    private void settleColumn(MachineSession session, int col) {
        if (!session.stoppingColumns.remove(col)) {
            return;
        }
        for (int row = 0; row < SlotMachineLogic.ROWS; row++) {
            int index = SlotMachineLogic.idx(row, col);
            SlotMachineLogic.Symbol symbol = session.generated.board()[index];
            session.machine.visualBoard[index] = symbol;
            TextDisplay display = boardDisplay(session.machine, index);
            if (display != null) {
                display.text(symbol.sprite());
                display.setBackgroundColor(Color.fromARGB(120, 255, 255, 255));
            }
        }
        session.settledColumns++;
        if (session.settledColumns >= SlotMachineLogic.COLS) {
            finishSpin(session);
        }
    }

    private void finishSpin(MachineSession session) {
        if (!session.spinning) {
            return;
        }
        session.spinning = false;
        cancelSpinTasks(session);
        session.stoppingColumns.clear();
        session.resolving = true;
        commitSpinResult(session);
        playResolveAnimation(session);
    }

    private void commitSpinResult(MachineSession session) {
        Machine machine = session.machine;
        machine.board = session.generated.board().clone();
        machine.visualBoard = machine.board.clone();
        updateBoard(machine, machine.board, false);
        repository.saveLastBoard(machine.id, SlotMachineLogic.encodeBoard(machine.board));
        SlotMachineLogic.increaseLevelAfterReward(session.playerState, System.currentTimeMillis());
        repository.savePlayerState(session.playerId, machine.type, session.playerState);
    }

    private void completeSessionImmediatelyAndEnd(MachineSession session, String message) {
        if (sessionsByPlayer.get(session.playerId) != session) {
            return;
        }

        cancelResolveTasks(session);
        if (session.spinning) {
            session.spinning = false;
            cancelSpinTasks(session);
            session.stoppingColumns.clear();
            session.resolving = true;
            commitSpinResult(session);
        }

        if (session.resolving) {
            settleResultImmediately(session);
        }
        endSession(session.playerId, true, true, message);
    }

    private void settleResultImmediately(MachineSession session) {
        SlotMachineLogic.RewardResult result = session.result;
        Player player = Bukkit.getPlayer(session.playerId);

        if (result == null || session.payoutCommitted) {
            session.resolving = false;
            session.result = null;
            return;
        }

        if (result.hasTnt()) {
            session.payoutCommitted = true;
            if (player != null) {
                player.sendMessage("§c[슬롯머신] TNT 당첨 라인으로 전체 보상이 소멸했습니다.");
                player.playSound(player.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 0.9f);
            }
        } else if (session.machine.type == SlotMachineLogic.MachineType.GOLD) {
            long amount = result.goldReward();
            if (amount > 0L) {
                finalizeGoldPayout(session, amount);
            } else {
                session.payoutCommitted = true;
                if (player != null) {
                    player.sendMessage("§7[슬롯머신] 꽝!");
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.8f);
                }
            }
        } else if (hasAnyResourceReward(result.rewards())) {
            finalizeResourcePayout(session, result.rewards());
        } else {
            session.payoutCommitted = true;
            if (player != null) {
                player.sendMessage("§7[슬롯머신] 꽝!");
                player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.8f);
            }
        }

        session.resolving = false;
        session.result = null;
        session.displayRewards.clear();
        session.displayRewards.putAll(DedicatedEnhanceResource.newMap());
        session.displayGoldReward = 0L;
    }

    private boolean hasAnyResourceReward(EnumMap<EnhanceInfo.Res, Integer> rewards) {
        for (EnhanceInfo.Res res : DedicatedEnhanceResource.ORDER) {
            if (rewards.getOrDefault(res, 0) > 0) {
                return true;
            }
        }
        return false;
    }

    private void cancelSpinTasks(MachineSession session) {
        session.reelTasks.values().forEach(BukkitTask::cancel);
        session.reelTasks.clear();
        if (session.spinSoundTask != null) {
            session.spinSoundTask.cancel();
            session.spinSoundTask = null;
        }
        if (session.autoStopTask != null) {
            session.autoStopTask.cancel();
            session.autoStopTask = null;
        }
    }

    private void cancelResolveTasks(MachineSession session) {
        for (BukkitTask task : new ArrayList<>(session.resolveTasks)) {
            task.cancel();
        }
        session.resolveTasks.clear();
        for (Item item : new ArrayList<>(session.rewardItems)) {
            if (item != null && !item.isDead()) {
                item.remove();
            }
        }
        session.rewardItems.clear();
    }

    private void playResolveAnimation(MachineSession session) {
        List<Runnable> steps = new ArrayList<>();
        Machine machine = session.machine;
        Player player = Bukkit.getPlayer(session.playerId);

        steps.add(() -> {
            if (machine.baseRewardDisplay != null) {
                machine.baseRewardDisplay.text(Component.text("정산중...", NamedTextColor.RED)
                        .decorate(TextDecoration.BOLD));
            }
        });

        if (session.result.hasTnt()) {
            for (SlotMachineLogic.WinLine win : session.result.wins()) {
                if (win.symbol() != SlotMachineLogic.Symbol.TNT) {
                    continue;
                }
                steps.add(() -> {
                    highlightWin(session, win, true, Color.fromARGB(190, 255, 30, 30));
                    if (machine.baseRewardDisplay != null) {
                        machine.baseRewardDisplay.text(Component.text("TNT " + win.length() + "연속 - 전체 보상 x0",
                                NamedTextColor.RED).decorate(TextDecoration.BOLD));
                    }
                    if (player != null) {
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.7f);
                    }
                });
                steps.add(() -> highlightWin(session, win, false, null));
            }
            steps.add(() -> {
                if (player != null) {
                    player.playSound(player.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 0.9f);
                    player.sendMessage("§c[슬롯머신] TNT 당첨 라인으로 전체 보상이 소멸했습니다.");
                }
                session.displayRewards.clear();
                session.displayRewards.putAll(DedicatedEnhanceResource.newMap());
                session.displayGoldReward = 0L;
                finishResolveWithoutPayout(session,
                        "기본 보상: " + NUMBER.format(SlotMachineLogic.baseRewardForLevel(session.machine.type,
                                session.playerState.level())));
            });
            runResolveSteps(session, steps, 14L, 0);
            return;
        }

        if (machine.type == SlotMachineLogic.MachineType.GOLD) {
            playGoldResolveAnimation(session, steps, player);
            return;
        }

        boolean hasReward = false;
        for (EnhanceInfo.Res res : DedicatedEnhanceResource.ORDER) {
            SlotMachineLogic.Symbol symbol = symbolForResource(res);
            List<SlotMachineLogic.WinLine> wins = session.result.wins().stream()
                    .filter(win -> win.symbol().resource() == res)
                    .toList();
            if (wins.isEmpty()) {
                continue;
            }
            hasReward = true;
            long[] current = { session.baseReward };
            for (SlotMachineLogic.WinLine win : wins) {
                int factor = winFactor(win.length());
                steps.add(() -> {
                    highlightWin(session, win, true, Color.fromARGB(170, 255, 40, 40));
                    if (machine.baseRewardDisplay != null) {
                        machine.baseRewardDisplay.text(symbol.sprite()
                                .append(Component.text(" " + NUMBER.format(current[0]) + " x" + factor,
                                        NamedTextColor.RED).decorate(TextDecoration.BOLD)));
                    }
                    if (player != null) {
                        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.55f, 1.25f);
                    }
                });
                steps.add(() -> {
                    highlightWin(session, win, false, null);
                    current[0] *= factor;
                    if (machine.baseRewardDisplay != null) {
                        machine.baseRewardDisplay.text(symbol.sprite()
                                .append(Component.text(" " + NUMBER.format(current[0]),
                                        NamedTextColor.YELLOW).decorate(TextDecoration.BOLD)));
                    }
                });
            }
            steps.add(() -> {
                int amount = (int) Math.min(SlotMachineLogic.MAX_REWARD_PER_RESOURCE, current[0]);
                session.displayRewards.put(res, amount);
                if (machine.rewardStripDisplay != null) {
                    machine.rewardStripDisplay.text(rewardStrip(machine.type, session.displayRewards,
                            session.displayGoldReward));
                }
            });
        }

        if (!hasReward) {
            steps.add(() -> {
                if (player != null) {
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.8f);
                    player.sendMessage("§7[슬롯머신] 꽝!");
                }
                finishResolveWithoutPayout(session, "꽝!");
            });
            runResolveSteps(session, steps, 14L, 0);
            return;
        }

        steps.add(() -> {
            if (machine.baseRewardDisplay != null) {
                machine.baseRewardDisplay.text(Component.text("보상 지급중...", NamedTextColor.GOLD)
                        .decorate(TextDecoration.BOLD));
            }
            if (machine.type == SlotMachineLogic.MachineType.GOLD) {
                payoutGoldReward(session, session.result.goldReward());
            } else {
                payoutRewards(session, session.result.rewards());
            }
        });
        runResolveSteps(session, steps, 14L, 0);
    }

    private void playGoldResolveAnimation(MachineSession session, List<Runnable> steps, Player player) {
        Machine machine = session.machine;
        List<SlotMachineLogic.WinLine> wins = session.result.wins().stream()
                .filter(win -> win.symbol().isGoldCoin())
                .sorted((a, b) -> Integer.compare(a.length(), b.length()))
                .toList();
        if (wins.isEmpty()) {
            steps.add(() -> {
                if (player != null) {
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.7f, 0.8f);
                    player.sendMessage("§7[슬롯머신] 꽝!");
                }
                finishResolveWithoutPayout(session, "꽝!");
            });
            runResolveSteps(session, steps, 14L, 0);
            return;
        }

        long[] totalMultiplier = { 0L };
        long[] current = { 0L };
        long cap = safeMultiply(session.baseReward, SlotMachineLogic.MAX_GOLD_REWARD_MULTIPLIER);
        long runningMultiplier = 0L;
        for (SlotMachineLogic.WinLine win : wins) {
            int factor = winFactor(win.length());
            long previousMultiplier = runningMultiplier;
            runningMultiplier = Math.min(SlotMachineLogic.MAX_GOLD_REWARD_MULTIPLIER, runningMultiplier + factor);
            long nextMultiplier = runningMultiplier;
            long previewReward = Math.min(cap, safeMultiply(session.baseReward, nextMultiplier));
            int addedFactor = previousMultiplier > 0L ? factor : 0;
            steps.add(() -> {
                highlightWin(session, win, true, Color.fromARGB(170, 255, 40, 40));
                if (machine.baseRewardDisplay != null) {
                    machine.baseRewardDisplay.text(goldRewardProgressText(session.baseReward,
                            nextMultiplier, addedFactor));
                }
                if (player != null) {
                    player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.55f, 1.25f);
                }
            });
            steps.add(() -> {
                highlightWin(session, win, false, null);
                totalMultiplier[0] = nextMultiplier;
                current[0] = previewReward;
                if (machine.baseRewardDisplay != null) {
                    machine.baseRewardDisplay.text(goldRewardText(current[0], NamedTextColor.YELLOW));
                }
            });
        }
        steps.add(() -> {
            session.displayGoldReward = session.result.goldReward();
            if (machine.rewardStripDisplay != null) {
                machine.rewardStripDisplay.text(rewardStrip(machine.type, session.displayRewards,
                        session.displayGoldReward));
            }
        });
        steps.add(() -> {
            if (machine.baseRewardDisplay != null) {
                machine.baseRewardDisplay.text(Component.text("보상 지급중...", NamedTextColor.GOLD)
                        .decorate(TextDecoration.BOLD));
            }
            payoutGoldReward(session, session.result.goldReward());
        });
        runResolveSteps(session, steps, 14L, 0);
    }

    private void runResolveSteps(MachineSession session, List<Runnable> steps, long intervalTicks, int index) {
        if (sessionsByPlayer.get(session.playerId) != session || !session.resolving || index >= steps.size()) {
            return;
        }
        scheduleResolveTask(session, () -> {
            steps.get(index).run();
            runResolveSteps(session, steps, intervalTicks, index + 1);
        }, index == 0 ? 0L : intervalTicks);
    }

    private void scheduleResolveTask(MachineSession session, Runnable action, long delayTicks) {
        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (sessionsByPlayer.get(session.playerId) != session || !session.resolving) {
                return;
            }
            action.run();
        }, delayTicks);
        session.resolveTasks.add(task);
    }

    private void finishResolveWithoutPayout(MachineSession session, String text) {
        session.payoutCommitted = true;
        session.resolving = false;
        session.result = null;
        session.displayGoldReward = 0L;
        if (session.machine.baseRewardDisplay != null) {
            session.machine.baseRewardDisplay
                    .text(Component.text(text, NamedTextColor.WHITE).decorate(TextDecoration.BOLD));
        }
        updateSessionDisplays(session);
    }

    private void highlightWin(MachineSession session, SlotMachineLogic.WinLine win, boolean active, Color color) {
        for (int cell : win.cells()) {
            if (cell < 0 || cell >= session.machine.boardDisplays.size()) {
                continue;
            }
            session.machine.boardDisplays.get(cell).setBackgroundColor(active && color != null
                    ? color
                    : Color.fromARGB(120, 255, 255, 255));
        }
    }

    private SlotMachineLogic.Symbol symbolForResource(EnhanceInfo.Res res) {
        for (SlotMachineLogic.Symbol symbol : SlotMachineLogic.Symbol.values()) {
            if (symbol.resource() == res) {
                return symbol;
            }
        }
        return SlotMachineLogic.Symbol.LEATHER;
    }

    private int winFactor(int length) {
        return switch (length) {
            case 3 -> 2;
            case 4 -> 3;
            case 5 -> 4;
            case 6 -> 5;
            default -> 1;
        };
    }

    private void payoutRewards(MachineSession session, EnumMap<EnhanceInfo.Res, Integer> rewards) {
        Machine machine = session.machine;
        Location emitter = machine.rewardEmitterLocation();
        session.rewardItems.clear();
        List<Item> spawned = session.rewardItems;

        long delay = 0L;
        for (EnhanceInfo.Res res : DedicatedEnhanceResource.ORDER) {
            int amount = rewards.getOrDefault(res, 0);
            if (amount <= 0) {
                continue;
            }
            PayoutPlan plan = payoutPlan(amount);
            List<Integer> units = splitIntoUnits(amount, plan.bundle);
            while (!units.isEmpty()) {
                List<Integer> burst = new ArrayList<>();
                for (int i = 0; i < plan.perBurst && !units.isEmpty(); i++) {
                    burst.add(units.remove(0));
                }
                scheduleResolveTask(session, () -> {
                    for (int unit : burst) {
                        spawned.add(spawnRewardItem(emitter, session.playerId, res, unit, plan.force));
                    }
                    playRewardBurstEffects(emitter, payoutTier(amount));
                }, delay);
                delay += plan.intervalTicks;
            }
        }

        scheduleResolveTask(session, () -> startRewardFly(session, spawned, rewards), delay + 20L);
    }

    private void payoutGoldReward(MachineSession session, long amount) {
        if (amount <= 0L) {
            finishResolveWithoutPayout(session, "꽝!");
            return;
        }
        Machine machine = session.machine;
        Location emitter = machine.rewardEmitterLocation();
        session.rewardItems.clear();
        List<Item> spawned = session.rewardItems;

        GoldPayoutVisualPlan plan = goldPayoutVisualPlan(amount);
        long delay = 0L;
        for (int burstIndex = 0; burstIndex < plan.bursts; burstIndex++) {
            scheduleResolveTask(session, () -> {
                for (int i = 0; i < plan.bagsPerBurst; i++) {
                    spawned.add(spawnGoldRewardItem(emitter, session.playerId, plan.force));
                }
                playRewardBurstEffects(emitter, plan.particleTier);
            }, delay);
            delay += plan.intervalTicks;
        }

        scheduleResolveTask(session, () -> startGoldRewardFly(session, spawned, amount), delay + 20L);
    }

    private Item spawnRewardItem(Location emitter, UUID targetId, EnhanceInfo.Res res, int amount, double force) {
        ItemStack stack = new ItemStack(DedicatedEnhanceResource.material(res), Math.max(1, Math.min(64, amount)));
        Location loc = emitter.clone().add((ThreadLocalRandom.current().nextDouble() - 0.5) * 0.4, 0.0,
                (ThreadLocalRandom.current().nextDouble() - 0.5) * 0.4);
        Item item = emitter.getWorld().dropItem(loc, stack);
        item.setPickupDelay(Integer.MAX_VALUE);
        item.setCanMobPickup(false);
        item.setCanPlayerPickup(false);
        item.setPersistent(false);
        item.addScoreboardTag(DROP_TAG);
        item.getPersistentDataContainer().set(pluginKey("slot_drop"), PersistentDataType.INTEGER, 1);
        Vector velocity = biasTowardPlayer(randomHorizontalBurstVelocity(0.08, 0.18, force), emitter, targetId);
        velocity.setY((0.32 + ThreadLocalRandom.current().nextDouble() * 0.22) * force * 1.5);
        item.setVelocity(velocity);
        emitter.getWorld().playSound(emitter, Sound.ENTITY_ITEM_PICKUP, 0.35f, 1.55f);
        return item;
    }

    private Item spawnGoldRewardItem(Location emitter, UUID targetId, double force) {
        ItemStack stack = new ItemStack(Material.YELLOW_BUNDLE, 1);
        Location loc = emitter.clone().add((ThreadLocalRandom.current().nextDouble() - 0.5) * 0.4, 0.0,
                (ThreadLocalRandom.current().nextDouble() - 0.5) * 0.4);
        Item item = emitter.getWorld().dropItem(loc, stack);
        item.setPickupDelay(Integer.MAX_VALUE);
        item.setCanMobPickup(false);
        item.setCanPlayerPickup(false);
        item.setPersistent(false);
        item.addScoreboardTag(DROP_TAG);
        item.getPersistentDataContainer().set(pluginKey("slot_drop"), PersistentDataType.INTEGER, 1);
        Vector velocity = biasTowardPlayer(randomHorizontalBurstVelocity(0.08, 0.18, force), emitter, targetId);
        velocity.setY((0.32 + ThreadLocalRandom.current().nextDouble() * 0.22) * force * 1.5);
        item.setVelocity(velocity);
        emitter.getWorld().playSound(emitter, Sound.ENTITY_ITEM_PICKUP, 0.35f, 1.55f);
        return item;
    }

    private Vector randomHorizontalBurstVelocity(double min, double max, double force) {
        double angle = ThreadLocalRandom.current().nextDouble(Math.PI * 2.0);
        double speed = (min + ThreadLocalRandom.current().nextDouble() * (max - min)) * force;
        return new Vector(Math.cos(angle) * speed, 0.0, Math.sin(angle) * speed);
    }

    private Vector biasTowardPlayer(Vector velocity, Location origin, UUID targetId) {
        Player target = Bukkit.getPlayer(targetId);
        if (target == null || !sameWorld(target.getWorld(), origin.getWorld())) {
            return velocity;
        }
        Vector toward = target.getLocation().toVector().subtract(origin.toVector());
        toward.setY(0.0);
        if (toward.lengthSquared() <= 0.0001) {
            return velocity;
        }
        toward.normalize();
        Vector horizontal = velocity.clone().setY(0.0);
        double horizontalSpeed = horizontal.length();
        if (horizontalSpeed <= 0.0001) {
            return velocity;
        }
        Vector side = new Vector(-toward.getZ(), 0.0, toward.getX());
        double sideComponent = horizontal.dot(side);
        double towardComponent = Math.max(Math.abs(horizontal.dot(toward)), horizontalSpeed * 0.35);
        Vector adjusted = toward.clone().multiply(towardComponent).add(side.multiply(sideComponent));
        adjusted.setY(velocity.getY());
        return adjusted;
    }

    private void playRewardBurstEffects(Location emitter, int tier) {
        World world = emitter.getWorld();
        if (world == null) {
            return;
        }
        int safeTier = Math.max(1, Math.min(5, tier));
        Location flash = emitter.clone().add(0.0, 0.45, 0.0);
        world.spawnParticle(Particle.FLASH, flash, 1, 0.45, 0.25, 0.45, 0.0,
                Color.fromRGB(255, 235, 70), true);
        world.spawnParticle(Particle.FIREWORK, flash, 8 + safeTier * 7, 0.16 + safeTier * 0.06,
                0.12 + safeTier * 0.04, 0.16 + safeTier * 0.06, 0.04 + safeTier * 0.01);

        Particle.DustOptions gold = new Particle.DustOptions(Color.fromRGB(255, 214, 65),
                0.75f + safeTier * 0.12f);
        Particle.DustOptions white = new Particle.DustOptions(Color.fromRGB(255, 255, 235),
                0.65f + safeTier * 0.10f);
        world.spawnParticle(Particle.DUST, flash, 10 + safeTier * 8, 0.22 + safeTier * 0.07,
                0.16 + safeTier * 0.04, 0.22 + safeTier * 0.07, 0.02, gold);
        if (safeTier >= 2) {
            world.spawnParticle(Particle.HAPPY_VILLAGER, flash, 4 + safeTier * 3, 0.18 + safeTier * 0.06,
                    0.12 + safeTier * 0.04, 0.18 + safeTier * 0.06, 0.02);
        }
        if (safeTier >= 3) {
            world.spawnParticle(Particle.END_ROD, flash, 5 + safeTier * 4, 0.20 + safeTier * 0.05,
                    0.16 + safeTier * 0.04, 0.20 + safeTier * 0.05, 0.035);
            world.spawnParticle(Particle.DUST, flash, 8 + safeTier * 6, 0.24 + safeTier * 0.07,
                    0.14 + safeTier * 0.04, 0.24 + safeTier * 0.07, 0.02, white);
        }
        if (safeTier >= 4) {
            world.spawnParticle(Particle.CRIT, flash, 10 + safeTier * 4, 0.28 + safeTier * 0.06,
                    0.20 + safeTier * 0.05, 0.28 + safeTier * 0.06, 0.08);
        }
        if (safeTier >= 5) {
            world.spawnParticle(Particle.EXPLOSION, flash, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    private void startRewardFly(MachineSession session, List<Item> items, EnumMap<EnhanceInfo.Res, Integer> rewards) {
        UUID uuid = session.playerId;
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !sameWorld(player.getWorld(), session.machine.base.getWorld())) {
            items.forEach(Entity::remove);
            items.clear();
        } else {
            BukkitTask flyTask = new BukkitRunnable() {
                int ticks;

                @Override
                public void run() {
                    if (sessionsByPlayer.get(uuid) != session || !session.resolving) {
                        items.forEach(Entity::remove);
                        items.clear();
                        cancel();
                        return;
                    }
                    Player target = Bukkit.getPlayer(uuid);
                    if (target == null || !sameWorld(target.getWorld(), session.machine.base.getWorld())) {
                        items.forEach(Entity::remove);
                        items.clear();
                        cancel();
                        return;
                    }
                    Location dest = target.getLocation().add(0, 0.85, 0);
                    for (Item item : new ArrayList<>(items)) {
                        if (item.isDead()) {
                            items.remove(item);
                            continue;
                        }
                        Location itemLoc = item.getLocation();
                        Vector dir = dest.toVector().subtract(itemLoc.toVector());
                        if (dir.lengthSquared() <= 1.0) {
                            item.remove();
                            items.remove(item);
                            continue;
                        }
                        item.setVelocity(dir.normalize().multiply(2.0));
                    }
                    ticks++;
                    if (ticks >= 40 || items.isEmpty()) {
                        items.forEach(Entity::remove);
                        items.clear();
                        cancel();
                    }
                }
            }.runTaskTimer(plugin, 0L, 1L);
            session.resolveTasks.add(flyTask);
        }

        scheduleResolveTask(session, () -> finalizeResourcePayout(session, rewards), 20L);
        scheduleResolveTask(session, () -> {
            items.forEach(Entity::remove);
            items.clear();
            MachineSession live = sessionsByPlayer.get(uuid);
            if (live == session) {
                live.resolving = false;
                live.result = null;
                live.displayRewards.clear();
                live.displayRewards.putAll(DedicatedEnhanceResource.newMap());
                updateSessionDisplays(live);
            }
        }, 40L);
    }

    private void startGoldRewardFly(MachineSession session, List<Item> items, long amount) {
        UUID uuid = session.playerId;
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !sameWorld(player.getWorld(), session.machine.base.getWorld())) {
            items.forEach(Entity::remove);
            items.clear();
        } else {
            BukkitTask flyTask = new BukkitRunnable() {
                int ticks;

                @Override
                public void run() {
                    if (sessionsByPlayer.get(uuid) != session || !session.resolving) {
                        items.forEach(Entity::remove);
                        items.clear();
                        cancel();
                        return;
                    }
                    Player target = Bukkit.getPlayer(uuid);
                    if (target == null || !sameWorld(target.getWorld(), session.machine.base.getWorld())) {
                        items.forEach(Entity::remove);
                        items.clear();
                        cancel();
                        return;
                    }
                    Location dest = target.getLocation().add(0, 0.85, 0);
                    for (Item item : new ArrayList<>(items)) {
                        if (item.isDead()) {
                            items.remove(item);
                            continue;
                        }
                        Location itemLoc = item.getLocation();
                        Vector dir = dest.toVector().subtract(itemLoc.toVector());
                        if (dir.lengthSquared() <= 1.0) {
                            item.remove();
                            items.remove(item);
                            continue;
                        }
                        item.setVelocity(dir.normalize().multiply(2.0));
                    }
                    ticks++;
                    if (ticks >= 40 || items.isEmpty()) {
                        items.forEach(Entity::remove);
                        items.clear();
                        cancel();
                    }
                }
            }.runTaskTimer(plugin, 0L, 1L);
            session.resolveTasks.add(flyTask);
        }

        scheduleResolveTask(session, () -> finalizeGoldPayout(session, amount), 20L);
        scheduleResolveTask(session, () -> {
            items.forEach(Entity::remove);
            items.clear();
            MachineSession live = sessionsByPlayer.get(uuid);
            if (live == session) {
                live.resolving = false;
                live.result = null;
                live.displayGoldReward = 0L;
                updateSessionDisplays(live);
            }
        }, 40L);
    }

    private void finalizeResourcePayout(MachineSession session, EnumMap<EnhanceInfo.Res, Integer> rewards) {
        if (session.payoutCommitted) {
            return;
        }
        session.payoutCommitted = true;
        awardAndMessage(session.playerId, rewards);
    }

    private void finalizeGoldPayout(MachineSession session, long amount) {
        if (session.payoutCommitted || amount <= 0L) {
            return;
        }
        session.payoutCommitted = true;
        awardGoldAndMessage(session.playerId, amount);
    }

    private void awardAndMessage(UUID uuid, EnumMap<EnhanceInfo.Res, Integer> rewards) {
        Player player = Bukkit.getPlayer(uuid);
        for (EnhanceInfo.Res res : DedicatedEnhanceResource.ORDER) {
            int amount = rewards.getOrDefault(res, 0);
            if (amount <= 0) {
                continue;
            }
            int before = plugin.getPlayerInfoManager().getDedicatedEnhanceResource(uuid, res);
            plugin.getPlayerInfoManager().addDedicatedEnhanceResource(uuid, res, amount);
            int after = plugin.getPlayerInfoManager().getDedicatedEnhanceResource(uuid, res);
            if (player != null) {
                player.sendMessage(slotResourceMessage(res, amount, before, after));
                player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.45f, 1.65f);
            }
        }
    }

    private Component slotResourceMessage(EnhanceInfo.Res res, int amount, int before, int after) {
        Component sprite = DedicatedEnhanceResource.sprite(res).decoration(TextDecoration.BOLD, false);
        return Component.text("[", NamedTextColor.WHITE)
                .append(Component.text("슬롯머신", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .append(Component.text("]", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                .append(Component.text("강화 전용 자원 ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(sprite)
                .append(Component.text(" X" + NUMBER.format(amount) + " 개를 획득하였습니다 ", NamedTextColor.GREEN)
                        .decorate(TextDecoration.BOLD))
                .append(Component.text("(보유량 ", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                .append(Component.text(NUMBER.format(before), NamedTextColor.WHITE))
                .append(Component.text("→", NamedTextColor.GRAY))
                .append(Component.text(NUMBER.format(after), NamedTextColor.WHITE))
                .append(Component.text(")", NamedTextColor.GRAY));
    }

    private void awardGoldAndMessage(UUID uuid, long amount) {
        if (amount <= 0L) {
            return;
        }
        long before = plugin.getPlayerInfoManager().getMoney(uuid);
        plugin.getPlayerInfoManager().addMoney(uuid, amount);
        long after = plugin.getPlayerInfoManager().getMoney(uuid);
        Player player = Bukkit.getPlayer(uuid);
        if (player != null) {
            player.sendMessage(slotGoldMessage(amount, before, after));
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.45f, 1.65f);
        }
    }

    private Component slotGoldMessage(long amount, long before, long after) {
        return Component.text("[", NamedTextColor.WHITE)
                .append(Component.text("슬롯머신", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .append(Component.text("]", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                .append(Component.text("골드 ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text(NUMBER.format(amount), NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                .append(Component.text("💰", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, false))
                .append(Component.text("를 획득하였습니다 ", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(Component.text("(보유량 ", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                .append(Component.text(NUMBER.format(before), NamedTextColor.WHITE))
                .append(Component.text("→", NamedTextColor.GRAY))
                .append(Component.text(NUMBER.format(after), NamedTextColor.WHITE))
                .append(Component.text(")", NamedTextColor.GRAY));
    }

    private void endSession(UUID uuid, boolean removeSeat, boolean keepReward, String message) {
        MachineSession session = sessionsByPlayer.remove(uuid);
        if (session == null) {
            return;
        }
        Machine machine = session.machine;
        lastLeftSeatAtMillis.put(uuid, System.currentTimeMillis());
        sessionsByMachine.remove(machine.id);

        if (session.spinning && !keepReward) {
            updateBoard(machine, machine.board, false);
        }
        session.spinning = false;
        session.resolving = false;
        cancelSpinTasks(session);
        cancelResolveTasks(session);
        repository.savePlayerState(uuid, machine.type, session.playerState);

        Player player = Bukkit.getPlayer(uuid);
        if (player != null) {
            if (message != null) {
                player.sendMessage("§7[슬롯머신] " + message);
            }
            if (removeSeat && session.seat != null && !session.seat.isDead()) {
                session.seat.removePassenger(player);
            }
        }
        if (removeSeat && isAlive(session.seat)) {
            session.seat.remove();
        }
        refreshSessionDisplayVisibility(machine);
    }

    private void updateSessionDisplays(MachineSession session) {
        int level = session.playerState.level();
        long cost = SlotMachineLogic.costForLevel(session.machine.type, level);
        long baseReward = SlotMachineLogic.baseRewardForLevel(session.machine.type, level);
        if (session.machine.baseRewardDisplay != null) {
            session.machine.baseRewardDisplay.text(baseRewardText(session.machine.type, baseReward));
        }
        if (session.machine.spinTextDisplay != null) {
            session.machine.spinTextDisplay.text(session.spinning ? stopText() : startText(cost));
        }
        if (session.machine.statusDisplay != null) {
            session.machine.statusDisplay.text(statusComponent(level, cost,
                    SlotMachineLogic.resetTimeText(session.playerState.nextDecayAtMillis(), level)));
        }
        if (session.machine.rewardStripDisplay != null) {
            session.machine.rewardStripDisplay.text(rewardStrip(session.machine.type, session.displayRewards,
                    session.displayGoldReward));
        }
    }

    private Component startText(long cost) {
        return Component.text("START: ", NamedTextColor.GOLD).decorate(TextDecoration.BOLD)
                .append(Component.text("-" + NUMBER.format(cost), NamedTextColor.WHITE).decoration(TextDecoration.BOLD,
                        false))
                .append(Component.text("💰", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, false));
    }

    private Component stopText() {
        return Component.text("STOP", NamedTextColor.RED).decorate(TextDecoration.BOLD);
    }

    private Component baseRewardText(SlotMachineLogic.MachineType type, long baseReward) {
        if (type == SlotMachineLogic.MachineType.GOLD) {
            return Component.text("기본 보상: ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD)
                    .append(Component.text(NUMBER.format(baseReward), NamedTextColor.YELLOW)
                            .decorate(TextDecoration.BOLD))
                    .append(Component.text("💰", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, false));
        }
        return Component.text("기본 보상: " + NUMBER.format(baseReward), NamedTextColor.WHITE)
                .decorate(TextDecoration.BOLD);
    }

    private Component goldRewardText(long amount, NamedTextColor color) {
        return Component.text(NUMBER.format(amount), color).decorate(TextDecoration.BOLD)
                .append(Component.text("💰", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, false));
    }

    private Component goldRewardProgressText(long baseReward, long totalMultiplier, int addedFactor) {
        Component text = Component.text("보상: ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD)
                .append(Component.text(NUMBER.format(baseReward), NamedTextColor.YELLOW)
                        .decorate(TextDecoration.BOLD))
                .append(Component.text("💰", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, false))
                .append(Component.text(" x" + NUMBER.format(totalMultiplier), NamedTextColor.RED)
                        .decorate(TextDecoration.BOLD));
        if (addedFactor > 0) {
            text = text.append(Component.text("(+" + NUMBER.format(addedFactor) + ")", NamedTextColor.GREEN)
                    .decorate(TextDecoration.BOLD));
        }
        return text;
    }

    private Component rewardStrip(SlotMachineLogic.MachineType type, EnumMap<EnhanceInfo.Res, Integer> rewards,
            long goldReward) {
        if (type == SlotMachineLogic.MachineType.GOLD) {
            return Component.text("골드 보상 ", NamedTextColor.GOLD).decorate(TextDecoration.BOLD)
                    .append(goldRewardText(goldReward, NamedTextColor.YELLOW));
        }
        Component result = Component.empty();
        for (EnhanceInfo.Res res : DedicatedEnhanceResource.ORDER) {
            result = result.append(DedicatedEnhanceResource.sprite(res).decoration(TextDecoration.BOLD, false))
                    .append(Component.text(NUMBER.format(rewards.getOrDefault(res, 0)) + " ", NamedTextColor.WHITE));
        }
        return result;
    }

    private Component statusComponent(int level, long cost, String resetText) {
        return Component.text("보상 배율: ", NamedTextColor.AQUA)
                .append(Component.text("X" + NUMBER.format(level), NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                .append(Component.text("   필요 골드: ", NamedTextColor.GOLD).decoration(TextDecoration.BOLD, false))
                .append(Component.text(NUMBER.format(cost) + "💰", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                .append(Component.text("\n배율 감소 시간: ", NamedTextColor.LIGHT_PURPLE).decoration(TextDecoration.BOLD,
                        false))
                .append(Component.text(resetText, NamedTextColor.WHITE));
    }

    private void updateBoard(Machine machine, SlotMachineLogic.Symbol[] board, boolean spinning) {
        machine.visualBoard = board.clone();
        for (int i = 0; i < Math.min(board.length, machine.boardDisplays.size()); i++) {
            TextDisplay display = boardDisplay(machine, i);
            if (display != null) {
                display.text(board[i].sprite());
                display.setBackgroundColor(spinning ? Color.fromARGB(255, 0, 0, 0) : Color.fromARGB(120, 255, 255, 255));
            }
        }
    }

    private boolean ensureDisplaysReady(Machine machine) {
        if (displaysReady(machine)) {
            return true;
        }
        respawnDisplays(machine);
        return displaysReady(machine);
    }

    private boolean displaysReady(Machine machine) {
        if (!displayChunksLoaded(machine) || machine.boardDisplays.size() != SlotMachineLogic.CELLS) {
            return false;
        }
        for (int i = 0; i < SlotMachineLogic.CELLS; i++) {
            if (!isAlive(machine.boardDisplays.get(i))) {
                return false;
            }
        }
        return isAlive(machine.baseRewardDisplay)
                && isAlive(machine.rewardStripDisplay)
                && isAlive(machine.spinTextDisplay)
                && isAlive(machine.statusDisplay);
    }

    private TextDisplay boardDisplay(Machine machine, int index) {
        if (index < 0 || index >= machine.boardDisplays.size()) {
            return null;
        }
        TextDisplay display = machine.boardDisplays.get(index);
        return isAlive(display) ? display : null;
    }

    private boolean isAlive(Entity entity) {
        return entity != null && entity.isValid() && !entity.isDead();
    }

    private boolean isActiveSeat(Machine machine, Entity entity) {
        MachineSession session = sessionsByMachine.get(machine.id);
        return session != null && session.seat != null && session.seat.getUniqueId().equals(entity.getUniqueId());
    }

    private boolean isMachineBusy(Machine machine) {
        MachineSession session = sessionsByMachine.get(machine.id);
        return session != null && (session.spinning || session.resolving);
    }

    private boolean displayChunksLoaded(Machine machine) {
        World world = machine.base.getWorld();
        if (world == null) {
            return false;
        }
        for (Location loc : machine.runtimeDisplayLocations()) {
            if (loc.getWorld() == null || !world.getUID().equals(loc.getWorld().getUID())
                    || !world.isChunkLoaded(loc.getBlockX() >> 4, loc.getBlockZ() >> 4)) {
                return false;
            }
        }
        return true;
    }

    private boolean machineTouchesChunk(Machine machine, Chunk chunk) {
        World world = machine.base.getWorld();
        if (world == null || !world.getUID().equals(chunk.getWorld().getUID())) {
            return false;
        }
        for (Location loc : machine.runtimeDisplayLocations()) {
            if ((loc.getBlockX() >> 4) == chunk.getX() && (loc.getBlockZ() >> 4) == chunk.getZ()) {
                return true;
            }
        }
        return false;
    }

    private PayoutPlan payoutPlan(int amount) {
        if (amount <= 20)
            return new PayoutPlan(1, 5, 10L, 1.0);
        if (amount <= 40)
            return new PayoutPlan(1, 10, 10L, 1.3);
        if (amount <= 100)
            return new PayoutPlan(1, 30, 10L, 1.69);
        if (amount <= 1000)
            return new PayoutPlan(10, 10, 4L, 2.197);
        return new PayoutPlan(100, 10, 4L, 2.856);
    }

    private int payoutTier(int amount) {
        if (amount <= 20)
            return 1;
        if (amount <= 40)
            return 2;
        if (amount <= 100)
            return 3;
        if (amount <= 1000)
            return 4;
        return 5;
    }

    private GoldPayoutVisualPlan goldPayoutVisualPlan(long amount) {
        if (amount <= 10_000L) {
            int bursts;
            if (amount == 10_000L) {
                bursts = 5;
            } else if (amount <= 3_333L) {
                bursts = 1;
            } else if (amount <= 6_666L) {
                bursts = 2;
            } else {
                bursts = 3;
            }
            return new GoldPayoutVisualPlan(3, bursts, 4L, 1.25, 1);
        }
        if (amount <= 100_000L) {
            int bursts;
            if (amount <= 40_000L) {
                bursts = 4;
            } else if (amount <= 70_000L) {
                bursts = 5;
            } else {
                bursts = 6;
            }
            return new GoldPayoutVisualPlan(5, bursts, 4L, 1.45, 2);
        }
        if (amount <= 500_000L) {
            int bursts = amount <= 300_000L ? 7 : 8;
            return new GoldPayoutVisualPlan(10, bursts, 4L, 1.75, 3);
        }
        return new GoldPayoutVisualPlan(20, 10, 4L, 2.0, 4);
    }

    private List<Integer> splitIntoUnits(int amount, int bundle) {
        List<Integer> units = new ArrayList<>();
        int remaining = amount;
        while (remaining > 0) {
            int unit = Math.min(bundle, remaining);
            units.add(unit);
            remaining -= unit;
        }
        return units;
    }

    private boolean sameWorld(World a, World b) {
        return a != null && b != null && a.getUID().equals(b.getUID());
    }

    private org.bukkit.NamespacedKey pluginKey(String key) {
        return new org.bukkit.NamespacedKey(plugin, key);
    }

    private String machineTag(int id) {
        return "rpg_slot_machine_" + id;
    }

    private BlockFace cardinal(float yaw) {
        float normalized = (yaw % 360 + 360) % 360;
        if (normalized >= 45 && normalized < 135)
            return BlockFace.WEST;
        if (normalized >= 135 && normalized < 225)
            return BlockFace.NORTH;
        if (normalized >= 225 && normalized < 315)
            return BlockFace.EAST;
        return BlockFace.SOUTH;
    }

    private BlockFace rightOf(BlockFace face) {
        return switch (face) {
            case NORTH -> BlockFace.EAST;
            case EAST -> BlockFace.SOUTH;
            case SOUTH -> BlockFace.WEST;
            case WEST -> BlockFace.NORTH;
            default -> BlockFace.EAST;
        };
    }

    private Vector vector(BlockFace face) {
        return new Vector(face.getModX(), face.getModY(), face.getModZ());
    }

    private float yawFromFace(BlockFace face) {
        return switch (face) {
            case SOUTH -> 180f;
            case WEST -> -90f;
            case EAST -> 90f;
            default -> 0f;
        };
    }

    private record PayoutPlan(int bundle, int perBurst, long intervalTicks, double force) {
    }

    private record GoldPayoutVisualPlan(int bagsPerBurst, int bursts, long intervalTicks, double force,
            int particleTier) {
    }

    private long safeMultiply(long value, long factor) {
        if (value <= 0L || factor <= 0L) {
            return 0L;
        }
        if (value > Long.MAX_VALUE / factor) {
            return Long.MAX_VALUE;
        }
        return value * factor;
    }

    private record BlockKey(UUID worldId, int x, int y, int z) {
        static BlockKey of(Block block) {
            return new BlockKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
        }

        static BlockKey of(Location loc) {
            return new BlockKey(loc.getWorld().getUID(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        }
    }

    private final class Machine {
        private final int id;
        private final String name;
        private final SlotMachineLogic.MachineType type;
        private final Location base;
        private final BlockFace facing;
        private SlotMachineLogic.Symbol[] board;
        private SlotMachineLogic.Symbol[] visualBoard;
        private final List<TextDisplay> boardDisplays = new ArrayList<>();
        private final List<TextDisplay> sessionDisplays = new ArrayList<>();
        private TextDisplay baseRewardDisplay;
        private TextDisplay rewardStripDisplay;
        private TextDisplay spinTextDisplay;
        private TextDisplay statusDisplay;

        private Machine(int id, String name, SlotMachineLogic.MachineType type, Location base, BlockFace facing,
                SlotMachineLogic.Symbol[] board) {
            this.id = id;
            this.name = name;
            this.type = type == null ? SlotMachineLogic.MachineType.RESOURCE : type;
            this.base = base.clone();
            this.facing = facing;
            this.board = board.clone();
            this.visualBoard = board.clone();
        }

        private Location seatBlock() {
            return base.clone().subtract(vector(facing));
        }

        private Location leverLocation() {
            return base.clone().add(vector(facing));
        }

        private Block leverBlock() {
            return leverLocation().getBlock();
        }

        private Location seatLocation() {
            Location loc = seatBlock().add(0.5, -0.38, 0.5)
                    .add(vector(facing).multiply(0.20));
            loc.setYaw(yawFromFace(facing.getOppositeFace()));
            loc.setPitch(0f);
            return loc;
        }

        private Location boardLocation(int row, int col) {
            Vector front = vector(facing);
            Vector right = vector(rightOf(facing));
            Location monitor = base.clone().add(front.clone().multiply(2)).add(0.5, 0.0, 0.5);
            return monitor.add(front.clone().multiply(BOARD_FRONT_OFFSET))
                    .add(right.clone().multiply(BOARD_SIDE_OFFSET + (col - 2.5) * BOARD_COL_GAP))
                    .add(0.0, BOARD_TOP_Y - row * BOARD_ROW_GAP, 0.0);
        }

        private Location topTextLocation(double frontOffset, double y) {
            Vector front = vector(facing);
            return base.clone().add(front.clone().multiply(2)).add(0.5, y, 0.5)
                    .add(front.clone().multiply(-frontOffset));
        }

        private Location controlTextLocation() {
            Vector front = vector(facing);
            return base.clone().add(front).add(0.5, CONTROL_TEXT_Y, 0.5)
                    .add(front.clone().multiply(-0.18));
        }

        private Location statusLocation() {
            return base.clone().add(0.5, 0.06, 0.5);
        }

        private Location rewardEmitterLocation() {
            return base.clone().add(vector(facing).multiply(2)).add(0.5, 3.55, 0.5);
        }

        private List<Location> runtimeDisplayLocations() {
            List<Location> locations = new ArrayList<>();
            for (int row = 0; row < SlotMachineLogic.ROWS; row++) {
                for (int col = 0; col < SlotMachineLogic.COLS; col++) {
                    locations.add(boardLocation(row, col));
                }
            }
            locations.add(topTextLocation(0.72, TOP_BASE_REWARD_Y));
            locations.add(topTextLocation(0.72, TOP_REWARD_STRIP_Y));
            locations.add(controlTextLocation());
            locations.add(statusLocation());
            return locations;
        }

        private List<TextDisplay> allDisplays() {
            List<TextDisplay> all = new ArrayList<>(boardDisplays);
            all.addAll(sessionDisplays);
            return all;
        }
    }

    private static final class MachineSession {
        private final Machine machine;
        private final UUID playerId;
        private final SlotMachineLogic.PlayerSlotState playerState;
        private final ArmorStand seat;
        private boolean spinning;
        private boolean resolving;
        private boolean payoutCommitted;
        private SlotMachineLogic.GeneratedBoard generated;
        private SlotMachineLogic.RewardResult result;
        private final EnumMap<EnhanceInfo.Res, Integer> displayRewards = DedicatedEnhanceResource.newMap();
        private long baseReward;
        private long displayGoldReward;
        private int nextStopColumn;
        private int settledColumns;
        private BukkitTask autoStopTask;
        private BukkitTask spinSoundTask;
        private final Map<Integer, BukkitTask> reelTasks = new HashMap<>();
        private final Set<Integer> stoppingColumns = new HashSet<>();
        private final List<BukkitTask> resolveTasks = new ArrayList<>();
        private final List<Item> rewardItems = new ArrayList<>();

        private MachineSession(Machine machine, UUID playerId, SlotMachineLogic.PlayerSlotState playerState,
                ArmorStand seat) {
            this.machine = machine;
            this.playerId = playerId;
            this.playerState = playerState;
            this.seat = seat;
        }
    }
}
