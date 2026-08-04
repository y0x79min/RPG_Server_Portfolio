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
import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class TrashBinManager implements Listener, CommandExecutor {

    private static final int SIZE = 54;
    private static final String TITLE = "§8쓰레기통";

    private final RPG_Server plugin;
    private final Map<UUID, PendingTrash> pending = new ConcurrentHashMap<>();

    public TrashBinManager(RPG_Server plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("플레이어만 사용할 수 있습니다.");
            return true;
        }

        if (pending.containsKey(player.getUniqueId())) {
            player.sendMessage("§c먼저 쓰레기통 삭제 또는 취소를 선택해주세요.");
            return true;
        }

        Inventory inv = Bukkit.createInventory(new TrashHolder(player.getUniqueId()), SIZE, TITLE);
        player.openInventory(inv);
        return true;
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onTrashDrag(InventoryDragEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        InventoryView view = event.getView();
        Inventory top = view.getTopInventory();
        if (!(top.getHolder() instanceof TrashHolder)) {
            return;
        }

        boolean touchesTop = false;
        for (int rawSlot : event.getRawSlots()) {
            if (rawSlot < top.getSize()) {
                touchesTop = true;
                break;
            }
        }

        if (touchesTop && isTrashBlocked(event.getOldCursor())) {
            event.setCancelled(true);
            player.sendMessage("§c강화된 아이템은 쓰레기통에 넣을 수 없습니다.");
            playBlockFeedback(player);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onTrashClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }

        InventoryView view = event.getView();
        Inventory top = view.getTopInventory();
        if (!(top.getHolder() instanceof TrashHolder)) {
            return;
        }

        Inventory clicked = event.getClickedInventory();
        boolean clickedTop = clicked != null && clicked.equals(top);

        if (event.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY
                && clicked != null
                && !clickedTop
                && isTrashBlocked(event.getCurrentItem())) {
            event.setCancelled(true);
            player.sendMessage("§c강화된 아이템은 쓰레기통에 넣을 수 없습니다.");
            playBlockFeedback(player);
            return;
        }

        if (clickedTop
                && placesItemFromCursorToInventory(event.getAction())
                && isTrashBlocked(event.getCursor())) {
            event.setCancelled(true);
            player.sendMessage("§c강화된 아이템은 쓰레기통에 넣을 수 없습니다.");
            playBlockFeedback(player);
            return;
        }

        if (clickedTop && event.getClick() == ClickType.NUMBER_KEY) {
            int hotbar = event.getHotbarButton();
            if (hotbar >= 0 && hotbar < 9 && isTrashBlocked(player.getInventory().getItem(hotbar))) {
                event.setCancelled(true);
                player.sendMessage("§c강화된 아이템은 쓰레기통에 넣을 수 없습니다.");
                playBlockFeedback(player);
            }
            return;
        }

        if (clickedTop && event.getClick() == ClickType.SWAP_OFFHAND
                && isTrashBlocked(player.getInventory().getItemInOffHand())) {
            event.setCancelled(true);
            player.sendMessage("§c강화된 아이템은 쓰레기통에 넣을 수 없습니다.");
            playBlockFeedback(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onTrashClose(InventoryCloseEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        if (!(event.getInventory().getHolder() instanceof TrashHolder holder)) {
            return;
        }

        List<ItemStack> items = collectItems(event.getInventory());
        if (items.isEmpty()) {
            return;
        }

        pending.put(holder.ownerUuid(), new PendingTrash(items));
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) {
                dropPendingItems(player);
                return;
            }
            openConfirmDialog(player);
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        dropPendingItems(event.getPlayer());
    }

    public void dropAllPendingItems() {
        for (UUID uuid : new ArrayList<>(pending.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                dropPendingItems(player);
            }
        }
    }

    private void openConfirmDialog(Player player) {
        PendingTrash session = pending.get(player.getUniqueId());
        if (session == null) {
            return;
        }

        Component text = Component.text("쓰레기통에 올려둔 아이템\n\n");
        for (ItemStack item : session.items()) {
            text = text.append(Component.text("- "))
                    .append(itemName(item))
                    .append(Component.text(" x" + item.getAmount() + "\n"));
        }
        text = text.append(Component.text("\n삭제하시겠습니까?\n복구가 불가능합니다"));
        Component confirmText = text;

        ActionButton delete = ActionButton.builder(
                        Component.text("삭제", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .width(120)
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    pending.remove(p.getUniqueId());
                    audience.closeDialog();
                    p.sendMessage("§a쓰레기통에 넣은 아이템을 삭제했습니다.");
                })))
                .build();

        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .width(120)
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player p)) {
                        return;
                    }
                    audience.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> returnPendingItems(p));
                })))
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("쓰레기통", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .canCloseWithEscape(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(confirmText, 520)))
                        .build())
                .type(DialogType.confirmation(delete, cancel)));

        player.showDialog(dialog);
    }

    private void returnPendingItems(Player player) {
        PendingTrash session = pending.remove(player.getUniqueId());
        if (session == null) {
            return;
        }

        List<ItemStack> leftovers = new ArrayList<>();
        for (ItemStack item : session.items()) {
            Map<Integer, ItemStack> failed = player.getInventory().addItem(item.clone());
            leftovers.addAll(failed.values());
        }

        if (!leftovers.isEmpty()) {
            dropItemsAtPlayer(player, leftovers);
            for (ItemStack item : leftovers) {
                player.sendMessage(Component.text("인벤토리가 가득차서 ", NamedTextColor.YELLOW)
                        .append(itemName(item))
                        .append(Component.text("은 바닥에 드랍되었습니다.", NamedTextColor.YELLOW)));
            }
        }
    }

    private void dropPendingItems(Player player) {
        if (player == null) {
            return;
        }

        PendingTrash session = pending.remove(player.getUniqueId());
        if (session == null) {
            return;
        }
        dropItemsAtPlayer(player, session.items());
    }

    private void dropItemsAtPlayer(Player player, List<ItemStack> items) {
        if (player == null || player.getWorld() == null || items == null) {
            return;
        }

        for (ItemStack item : items) {
            if (!isEmpty(item)) {
                player.getWorld().dropItemNaturally(player.getLocation(), item.clone());
            }
        }
    }

    private List<ItemStack> collectItems(Inventory inventory) {
        List<ItemStack> items = new ArrayList<>();
        for (ItemStack item : inventory.getContents()) {
            if (!isEmpty(item)) {
                items.add(item.clone());
            }
        }
        return items;
    }

    private boolean isTrashBlocked(ItemStack item) {
        return hasPositiveResourceEnhancement(item) || hasEnergyEnhancement(item);
    }

    private boolean hasPositiveResourceEnhancement(ItemStack item) {
        if (isEmpty(item) || !item.hasItemMeta()) {
            return false;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }

        boolean hasEnhanceTag = false;
        for (NamespacedKey key : meta.getPersistentDataContainer().getKeys()) {
            if (key.getKey().toLowerCase(Locale.ROOT).startsWith("enh_")) {
                hasEnhanceTag = true;
                break;
            }
        }

        if (!hasEnhanceTag) {
            return false;
        }

        EnhanceInfo.Profile profile = EnhanceInfo.match(item);
        if (profile == null) {
            return true;
        }
        return EnhanceInfo.totalResourceLevel(item, profile) > 0;
    }

    private boolean hasEnergyEnhancement(ItemStack item) {
        if (isEmpty(item) || !item.hasItemMeta()) {
            return false;
        }

        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return false;
        }

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        for (NamespacedKey key : pdc.getKeys()) {
            String rawKey = key.getKey().toLowerCase(Locale.ROOT);
            if (!rawKey.startsWith("energy_")
                    || rawKey.equals("energy_level")
                    || rawKey.equals("energy_exp")
                    || rawKey.endsWith("_c")) {
                continue;
            }

            Double value = pdc.get(key, PersistentDataType.DOUBLE);
            if (value != null && value != 0.0D) {
                return true;
            }
        }
        return false;
    }

    private boolean placesItemFromCursorToInventory(InventoryAction action) {
        return action == InventoryAction.PLACE_ALL
                || action == InventoryAction.PLACE_ONE
                || action == InventoryAction.PLACE_SOME
                || action == InventoryAction.SWAP_WITH_CURSOR;
    }

    private boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir() || item.getAmount() <= 0;
    }

    private Component itemName(ItemStack item) {
        if (isEmpty(item)) {
            return Component.text("알 수 없는 아이템");
        }

        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName() && meta.displayName() != null) {
            return meta.displayName();
        }

        return Component.translatable(item.getType().translationKey()).color(NamedTextColor.WHITE);
    }

    private void playBlockFeedback(Player player) {
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f, 0.7f);
    }

    private record PendingTrash(List<ItemStack> items) {
    }

    private record TrashHolder(UUID ownerUuid) implements InventoryHolder {
        @Override
        public Inventory getInventory() {
            return null;
        }
    }
}
