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
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.enhanced.EnhancedItemGuardListener;
import org.y0x79min.rPG_Server.skillsystem.PlayerRideDisplayManager;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class BuffManager implements Listener, TabExecutor {

    public static final String EXPERIENCE_ELIXIR_ID = "experience_elixir";
    private static final String HUD_GROUP = "buff_hud";
    private static final String HUD_DISPLAY_SOLID = "active_buffs_solid";
    private static final String HUD_DISPLAY_SEE_THROUGH = "active_buffs_see_through";

    // 버프 HUD 위치/크기 설정값 (플레이어 시야 기준: X 좌우, Y 상하, Z 앞뒤)
    public static final float HUD_POSITION_X = -5f;
    public static final float HUD_POSITION_Y = 2.9f;
    public static final float HUD_POSITION_Z = -3.0f;
    public static final float HUD_SCALE = 0.5f;

    private final RPG_Server plugin;
    private final PlayerStateManager stateManager;
    private final PlayerYMLManager ymlManager;
    private final NamespacedKey itemTypeKey;
    private final NamespacedKey percentKey;
    private final NamespacedKey minutesKey;
    private final Map<String, ActiveBuff.EffectType> effectTypeById = new LinkedHashMap<>();
    private BukkitTask ticker;

    public BuffManager(RPG_Server plugin, PlayerStateManager stateManager, PlayerYMLManager ymlManager) {
        this.plugin = plugin;
        this.stateManager = stateManager;
        this.ymlManager = ymlManager;
        this.itemTypeKey = new NamespacedKey(plugin, "buff_item_type");
        this.percentKey = new NamespacedKey(plugin, "buff_exp_percent");
        this.minutesKey = new NamespacedKey(plugin, "buff_duration_minutes");

        registerEffectType("ATK_10", ActiveBuff.EffectType.ATTACK);
        registerEffectType("MOVE_10", ActiveBuff.EffectType.MOVE_SPEED);
        registerEffectType(EXPERIENCE_ELIXIR_ID, ActiveBuff.EffectType.EXP_GAIN);
        ticker = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 10L, 10L);
    }

    private void registerEffectType(String buffId, ActiveBuff.EffectType effectType) {
        ActiveBuff.EffectType old = effectTypeById.putIfAbsent(buffId, effectType);
        if (old != null && old != effectType) {
            throw new IllegalArgumentException("같은 버프 ID에는 같은 효과 종류만 사용할 수 있습니다: " + buffId);
        }
    }

    public ActiveBuff applyBuff(Player player, String buffId, ActiveBuff.EffectType effectType,
            double value, String displayText, long durationSeconds) {
        if (player == null || !player.isOnline() || buffId == null || buffId.isBlank()
                || effectType == null || durationSeconds <= 0L)
            return null;
        registerEffectType(buffId, effectType);

        PlayerState state = stateManager.getState(player.getUniqueId());
        if (state == null)
            return null;

        long now = System.currentTimeMillis();
        long durationMillis;
        try {
            durationMillis = Math.multiplyExact(durationSeconds, 1000L);
        } catch (ArithmeticException ignored) {
            return null;
        }
        long expireAt;
        try {
            expireAt = Math.addExact(now, durationMillis);
        } catch (ArithmeticException ignored) {
            return null;
        }
        ActiveBuff active = new ActiveBuff(buffId, effectType, value, displayText,
                durationSeconds, expireAt);
        ActiveBuff previous = state.getActiveBuffs().put(buffId, active);
        try {
            ymlManager.save(player, state);
        } catch (RuntimeException ex) {
            if (previous == null)
                state.getActiveBuffs().remove(buffId);
            else
                state.getActiveBuffs().put(buffId, previous);
            plugin.getLogger().warning("버프 저장 실패 (" + buffId + "): " + ex.getMessage());
            return null;
        }
        stateManager.recalcAll(player);
        syncHud(player);
        return active;
    }

    public ActiveBuff getActiveBuff(Player player, String buffId) {
        if (player == null || buffId == null)
            return null;
        PlayerState state = stateManager.getState(player.getUniqueId());
        if (state == null)
            return null;
        ActiveBuff active = state.getActiveBuffs().get(buffId);
        if (active != null && active.isExpired(System.currentTimeMillis())) {
            state.getActiveBuffs().remove(buffId, active);
            ymlManager.save(player, state);
            stateManager.recalcAll(player);
            syncHud(player);
            return null;
        }
        return active;
    }

    public BasicStats getTotalBuffEffect(Player player) {
        BasicStats total = new BasicStats();
        if (player == null)
            return total;
        PlayerState state = stateManager.getState(player.getUniqueId());
        if (state == null)
            return total;

        long now = System.currentTimeMillis();
        boolean changed = false;
        Iterator<Map.Entry<String, ActiveBuff>> iterator = state.getActiveBuffs().entrySet().iterator();
        while (iterator.hasNext()) {
            ActiveBuff active = iterator.next().getValue();
            if (active == null || active.isExpired(now)) {
                iterator.remove();
                changed = true;
                continue;
            }
            ActiveBuff.EffectType expected = effectTypeById.putIfAbsent(active.getId(), active.getEffectType());
            if (expected != null && expected != active.getEffectType()) {
                plugin.getLogger().warning("효과 종류가 다른 동일 ID 버프를 제거했습니다: " + active.getId());
                iterator.remove();
                changed = true;
                continue;
            }
            active.apply(total);
        }
        if (changed)
            ymlManager.save(player, state);
        return total;
    }

    public void syncHud(Player player) {
        if (player == null || !player.isOnline())
            return;
        PlayerRideDisplayManager rideDisplays = plugin.getPlayerRideDisplayManager();
        if (rideDisplays == null)
            return;

        PlayerState state = stateManager.getState(player.getUniqueId());
        if (state == null)
            return;
        List<ActiveBuff> active = state.getActiveBuffs().values().stream()
                .filter(buff -> buff != null && !buff.isExpired(System.currentTimeMillis()))
                .sorted(Comparator.comparing(ActiveBuff::getId))
                .toList();
        if (active.isEmpty()) {
            rideDisplays.removeGroup(player.getUniqueId(), HUD_GROUP);
            return;
        }

        TextDisplay solid = getOrCreateHudDisplay(player, rideDisplays, HUD_DISPLAY_SOLID, false);
        TextDisplay seeThrough = getOrCreateHudDisplay(
                player, rideDisplays, HUD_DISPLAY_SEE_THROUGH, true);
        Component hudText = buildHudText(active);
        updateHudDisplay(player, rideDisplays, solid, hudText);
        updateHudDisplay(player, rideDisplays, seeThrough, hudText);
    }

    private TextDisplay getOrCreateHudDisplay(Player player, PlayerRideDisplayManager rideDisplays,
            String displayId, boolean seeThrough) {
        Entity current = rideDisplays.get(player.getUniqueId(), HUD_GROUP, displayId);
        if (current instanceof TextDisplay text)
            return text;

        return rideDisplays.spawn(player, HUD_GROUP, displayId, TextDisplay.class, text -> {
            text.setPersistent(false);
            text.setInvulnerable(true);
            text.setSilent(true);
            text.setGravity(false);
            text.setShadowed(true);
            text.setSeeThrough(seeThrough);
            text.setDefaultBackground(false);
            // 두 디스플레이가 겹치므로 배경은 solid 쪽에서만 한 번 그린다.
            text.setBackgroundColor(seeThrough
                    ? Color.fromARGB(0, 0, 0, 0)
                    : Color.fromARGB(80, 0, 0, 0));
            text.setBillboard(TextDisplay.Billboard.CENTER);
            text.setAlignment(TextDisplay.TextAlignment.LEFT);
            text.setLineWidth(220);
            text.setVisibleByDefault(false);
            player.showEntity(plugin, text);
            text.setTransformation(new Transformation(
                    new Vector3f(HUD_POSITION_X, HUD_POSITION_Y, HUD_POSITION_Z),
                    new AxisAngle4f(0.0f, 0.0f, 0.0f, 1.0f),
                    new Vector3f(HUD_SCALE, HUD_SCALE, HUD_SCALE),
                    new AxisAngle4f(0.0f, 0.0f, 0.0f, 1.0f)));
        });
    }

    private void updateHudDisplay(Player player, PlayerRideDisplayManager rideDisplays,
            TextDisplay display, Component hudText) {
        if (display == null)
            return;
        display.setRotation(player.getYaw(), player.getPitch());
        display.text(hudText);
        rideDisplays.ensurePassenger(player, display);
    }

    private Component buildHudText(List<ActiveBuff> active) {
        long now = System.currentTimeMillis();
        StringBuilder text = new StringBuilder();
        for (ActiveBuff buff : active) {
            if (!text.isEmpty())
                text.append('\n');
            text.append("§b").append(buff.getDisplayText()).append(" §f")
                    .append(formatClock(buff.getRemainingMillis(now)));
        }
        return legacy(text.toString());
    }

    private void tick() {
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            PlayerState state = stateManager.getState(player.getUniqueId());
            if (state == null)
                continue;
            boolean expired = state.getActiveBuffs().values().removeIf(
                    buff -> buff == null || buff.isExpired(now));
            if (expired) {
                ymlManager.save(player, state);
                stateManager.recalcAll(player);
            }
            syncHud(player);
        }
    }

    public void onPlayerQuit(Player player) {
        if (player == null)
            return;
        PlayerRideDisplayManager rideDisplays = plugin.getPlayerRideDisplayManager();
        if (rideDisplays != null)
            rideDisplays.removeGroup(player.getUniqueId(), HUD_GROUP);
    }

    public void shutdown() {
        if (ticker != null) {
            ticker.cancel();
            ticker = null;
        }
        PlayerRideDisplayManager rideDisplays = plugin.getPlayerRideDisplayManager();
        if (rideDisplays != null) {
            for (Player player : Bukkit.getOnlinePlayers())
                rideDisplays.removeGroup(player.getUniqueId(), HUD_GROUP);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onInventoryDoubleClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || event.getClick() != ClickType.DOUBLE_CLICK)
            return;
        if (event.getClickedInventory() != player.getInventory())
            return;

        ItemStack clicked = isExperienceElixir(event.getCurrentItem())
                ? event.getCurrentItem()
                : event.getCursor();
        ElixirSpec spec = readElixir(clicked);
        if (spec == null)
            return;
        event.setCancelled(true);

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline())
                return;
            ActiveBuff old = getActiveBuff(player, EXPERIENCE_ELIXIR_ID);
            if (old == null) {
                useElixir(player, spec);
            } else {
                showReplaceDialog(player, spec, old);
            }
        });
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onExperienceElixirRightClick(PlayerInteractEvent event) {
        Action action = event.getAction();
        if (action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK)
            return;
        if (!isExperienceElixir(event.getItem()))
            return;

        // 사용은 인벤토리 더블클릭으로만 허용하고 경험치 병 투척은 막는다.
        event.setCancelled(true);
    }

    private void showReplaceDialog(Player player, ElixirSpec spec, ActiveBuff old) {
        long oldMinutes = Math.max(1L, (old.getDurationSeconds() + 59L) / 60L);
        long remainingMinutes = Math.max(1L, (old.getRemainingMillis(System.currentTimeMillis()) + 59_999L) / 60_000L);
        String bodyText = "§f경험의 비약 " + spec.percent() + "% (" + spec.minutes() + "분)을 사용하면\n"
                + "§e기존 경험의 비약 " + formatNumber(old.getValue()) + "% (" + oldMinutes + "분)"
                + " §7(" + remainingMinutes + "분 남음) §f효과가 사라집니다.\n\n"
                + "§f사용하시겠습니까?";

        ActionButton use = ActionButton.builder(Component.text("사용", NamedTextColor.GREEN))
                .width(100)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    aud.closeDialog();
                    if (aud instanceof Player p)
                        useElixir(p, spec);
                })))
                .build();
        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .width(100)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("경험의 비약", NamedTextColor.AQUA))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(legacy(bodyText), 520)))
                        .build())
                .type(DialogType.confirmation(use, cancel))));
    }

    private void useElixir(Player player, ElixirSpec spec) {
        if (!removeOneElixir(player, spec)) {
            player.sendMessage("§c사용할 경험의 비약을 인벤토리에서 찾을 수 없습니다.");
            return;
        }
        long durationSeconds;
        try {
            durationSeconds = Math.multiplyExact((long) spec.minutes(), 60L);
        } catch (ArithmeticException ignored) {
            player.sendMessage("§c지속시간이 너무 큽니다.");
            return;
        }
        ActiveBuff applied = applyBuff(player, EXPERIENCE_ELIXIR_ID, ActiveBuff.EffectType.EXP_GAIN,
                spec.percent(), "경험의 비약", durationSeconds);
        if (applied == null) {
            player.getInventory().addItem(createExperienceElixir(spec.percent(), spec.minutes()));
            player.sendMessage("§c버프 적용에 실패해 경험의 비약을 돌려드렸습니다.");
            return;
        }
        player.sendMessage("§b경험의 비약을 사용했습니다. §f" + spec.minutes()
                + "분 동안 경험치 획득량이 " + spec.percent() + "% 증가합니다.");
    }

    private boolean removeOneElixir(Player player, ElixirSpec target) {
        ItemStack cursor = player.getItemOnCursor();
        if (target.equals(readElixir(cursor))) {
            if (cursor.getAmount() <= 1) {
                player.setItemOnCursor(null);
            } else {
                cursor.setAmount(cursor.getAmount() - 1);
                player.setItemOnCursor(cursor);
            }
            return true;
        }
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (!target.equals(readElixir(item)))
                continue;
            if (item.getAmount() <= 1) {
                player.getInventory().setItem(slot, null);
            } else {
                item.setAmount(item.getAmount() - 1);
                player.getInventory().setItem(slot, item);
            }
            return true;
        }
        return false;
    }

    private boolean isExperienceElixir(ItemStack item) {
        return readElixir(item) != null;
    }

    private ElixirSpec readElixir(ItemStack item) {
        if (item == null || item.getType() != Material.EXPERIENCE_BOTTLE || !item.hasItemMeta())
            return null;
        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        String type = pdc.get(itemTypeKey, PersistentDataType.STRING);
        Integer percent = pdc.get(percentKey, PersistentDataType.INTEGER);
        Integer minutes = pdc.get(minutesKey, PersistentDataType.INTEGER);
        if (!EXPERIENCE_ELIXIR_ID.equals(type) || percent == null || minutes == null
                || percent <= 0 || minutes <= 0)
            return null;
        return new ElixirSpec(percent, minutes);
    }

    public ItemStack createExperienceElixir(int percent, int minutes) {
        ItemStack item = new ItemStack(Material.EXPERIENCE_BOTTLE);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(legacy("§b§l경험의 비약 " + percent + "% §7(" + minutes + "분)"));
        meta.lore(List.of(
                legacy("§f해당 아이템을 인벤토리에서 더블클릭하면"),
                legacy("§f" + minutes + "분 동안 경험치 획득량 퍼센트가 §b" + percent + "§f증가합니다.")));
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(itemTypeKey, PersistentDataType.STRING, EXPERIENCE_ELIXIR_ID);
        pdc.set(percentKey, PersistentDataType.INTEGER, percent);
        pdc.set(minutesKey, PersistentDataType.INTEGER, minutes);
        item.setItemMeta(meta);
        return item;
    }

    public boolean giveExperienceElixir(UUID ownerUuid, int percent, int minutes, int amount) {
        if (ownerUuid == null || percent <= 0 || minutes <= 0 || amount <= 0)
            return false;

        ItemStack item = createExperienceElixir(percent, minutes);
        item.setAmount(amount);

        Player player = Bukkit.getPlayer(ownerUuid);
        Map<Integer, ItemStack> leftovers = player != null && player.isOnline()
                ? player.getInventory().addItem(item)
                : Map.of(0, item);
        if (leftovers.isEmpty())
            return true;

        EnhancedItemGuardListener lostItems = plugin.getEnhancedItemGuardListener();
        if (lostItems == null) {
            plugin.getLogger().warning("경험의 비약 분실물 보관함 지급 실패: " + ownerUuid);
            return false;
        }

        List<ItemStack> stored = new ArrayList<>(leftovers.values());
        lostItems.addLostItems(ownerUuid, stored);
        if (player != null && player.isOnline()) {
            int storedAmount = stored.stream().mapToInt(ItemStack::getAmount).sum();
            player.sendMessage("§e[분실물] §f인벤토리 공간이 부족해 §b경험의 비약 §fx"
                    + storedAmount + "개를 분실물 보관함으로 보냈습니다.");
        }
        return true;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("경쿠"))
            return false;
        if (!(sender instanceof Player player)) {
            sender.sendMessage("플레이어만 사용할 수 있습니다.");
            return true;
        }
        if (!player.isOp()) {
            player.sendMessage("§cOP만 사용할 수 있는 명령어입니다.");
            return true;
        }
        if (args.length != 2) {
            player.sendMessage("§c사용법: /경쿠 <몇퍼> <몇분>");
            return true;
        }

        int percent;
        int minutes;
        try {
            percent = Integer.parseInt(args[0]);
            minutes = Integer.parseInt(args[1]);
        } catch (NumberFormatException ignored) {
            player.sendMessage("§c퍼센트와 시간은 양의 정수로 입력해주세요.");
            return true;
        }
        if (percent <= 0 || minutes <= 0 || percent > 1_000_000 || minutes > 1_000_000) {
            player.sendMessage("§c퍼센트와 시간은 1~1,000,000 범위로 입력해주세요.");
            return true;
        }

        Map<Integer, ItemStack> leftovers = player.getInventory().addItem(createExperienceElixir(percent, minutes));
        for (ItemStack leftover : leftovers.values())
            player.getWorld().dropItemNaturally(player.getLocation(), leftover);
        player.sendMessage("§b경험의 비약 " + percent + "% (" + minutes + "분)§f을 지급했습니다.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.isOp())
            return List.of();
        if (args.length == 1)
            return complete(args[0], List.of("10", "30", "60", "100"));
        if (args.length == 2)
            return complete(args[1], List.of("5", "10", "30", "60"));
        return List.of();
    }

    private List<String> complete(String current, List<String> candidates) {
        String prefix = current == null ? "" : current.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String candidate : candidates) {
            if (candidate.startsWith(prefix))
                out.add(candidate);
        }
        return out;
    }

    private String formatClock(long millis) {
        long seconds = Math.max(0L, (millis + 999L) / 1000L);
        long hours = seconds / 3600L;
        long minutes = (seconds % 3600L) / 60L;
        long remainSeconds = seconds % 60L;
        return hours > 0L
                ? String.format(Locale.KOREA, "%d:%02d:%02d", hours, minutes, remainSeconds)
                : String.format(Locale.KOREA, "%02d:%02d", minutes, remainSeconds);
    }

    private String formatNumber(double value) {
        return value == Math.rint(value) ? Long.toString(Math.round(value)) : Double.toString(value);
    }

    private Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }

    private record ElixirSpec(int percent, int minutes) {
    }
}
