package org.y0x79min.rPG_Server.enhanced;

import org.bukkit.Bukkit;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.y0x79min.rPG_Server.RPG_Server;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class EnhancedItemStorageManager implements Listener {

    private static final String TITLE = "§8강화 창고";

    // 3줄 = 27칸
    private static final int INVENTORY_SIZE = 27;

    private final RPG_Server plugin;
    private final File storageFolder;

    public EnhancedItemStorageManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.storageFolder = new File(plugin.getDataFolder(), "enhanced_item_storage");

        if (!storageFolder.exists()) {
            storageFolder.mkdirs();
        }
    }

    public void open(Player player) {
        if (player == null)
            return;

        Inventory inv = Bukkit.createInventory(
                new EnhanceStorageHolder(player.getUniqueId()),
                INVENTORY_SIZE,
                TITLE);

        List<ItemStack> items = loadItems(player.getUniqueId());

        for (int i = 0; i < Math.min(INVENTORY_SIZE, items.size()); i++) {
            inv.setItem(i, items.get(i));
        }

        player.openInventory(inv);
    }

    public static boolean isEnhanceStorageInventory(Inventory inventory) {
        return inventory != null && inventory.getHolder() instanceof EnhanceStorageHolder;
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onStorageDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player p))
            return;

        InventoryView view = e.getView();
        Inventory top = view.getTopInventory();

        if (!isEnhanceStorageInventory(top))
            return;

        int topSize = top.getSize();
        boolean touchesTop = false;

        for (int rawSlot : e.getRawSlots()) {
            if (rawSlot < topSize) {
                touchesTop = true;
                break;
            }
        }

        if (!touchesTop)
            return;

        ItemStack dragged = e.getOldCursor();

        if (!isEnhancedProtectedItem(dragged)) {
            e.setCancelled(true);
            p.sendMessage("§c강화 창고에는 강화 아이템만 보관할 수 있습니다.");
            playBlockFeedback(p);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onStorageClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p))
            return;

        InventoryView view = e.getView();
        Inventory top = view.getTopInventory();

        if (!isEnhanceStorageInventory(top))
            return;

        Inventory clickedInv = e.getClickedInventory();
        ItemStack cursor = e.getCursor();
        ItemStack current = e.getCurrentItem();

        boolean clickedTop = clickedInv != null && clickedInv.equals(top);

        // 플레이어 인벤에서 강화 창고로 쉬프트 이동
        if (e.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY
                && clickedInv != null
                && !clickedInv.equals(top)) {

            if (!isEnhancedProtectedItem(current)) {
                e.setCancelled(true);
                p.sendMessage("§c강화 창고에는 강화 아이템만 보관할 수 있습니다.");
                playBlockFeedback(p);
            }

            return;
        }

        // 커서에 든 아이템을 강화 창고에 넣기
        if (clickedTop
                && placesItemFromCursorToInventory(e.getAction())
                && !isEmpty(cursor)
                && !isEnhancedProtectedItem(cursor)) {

            e.setCancelled(true);
            p.sendMessage("§c강화 창고에는 강화 아이템만 보관할 수 있습니다.");
            playBlockFeedback(p);
            return;
        }

        // 숫자키로 핫바 아이템을 강화 창고에 넣는 경우
        if (clickedTop && e.getClick() == ClickType.NUMBER_KEY) {
            int hotbar = e.getHotbarButton();

            if (hotbar >= 0 && hotbar < 9) {
                ItemStack hotbarItem = p.getInventory().getItem(hotbar);

                if (!isEmpty(hotbarItem) && !isEnhancedProtectedItem(hotbarItem)) {
                    e.setCancelled(true);
                    p.sendMessage("§c강화 창고에는 강화 아이템만 보관할 수 있습니다.");
                    playBlockFeedback(p);
                }
            }

            return;
        }

        // F키로 왼손 아이템을 강화 창고에 넣는 경우
        if (clickedTop && e.getClick() == ClickType.SWAP_OFFHAND) {
            ItemStack offhand = p.getInventory().getItemInOffHand();

            if (!isEmpty(offhand) && !isEnhancedProtectedItem(offhand)) {
                e.setCancelled(true);
                p.sendMessage("§c강화 창고에는 강화 아이템만 보관할 수 있습니다.");
                playBlockFeedback(p);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onStorageClose(InventoryCloseEvent e) {
        Inventory inv = e.getInventory();

        if (!(inv.getHolder() instanceof EnhanceStorageHolder holder))
            return;

        saveItems(holder.ownerUuid(), inv);
    }

    private void saveItems(UUID ownerUuid, Inventory inv) {
        if (ownerUuid == null || inv == null)
            return;

        YamlConfiguration config = new YamlConfiguration();
        List<ItemStack> items = new ArrayList<>();

        for (int i = 0; i < INVENTORY_SIZE; i++) {
            ItemStack item = inv.getItem(i);

            if (!isEmpty(item)) {
                items.add(item.clone());
            }
        }

        config.set("items", items);

        File file = getPlayerStorageFile(ownerUuid);

        try {
            config.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("강화 창고 저장 실패: " + ownerUuid + " / " + ex.getMessage());
        }
    }

    private List<ItemStack> loadItems(UUID ownerUuid) {
        List<ItemStack> items = new ArrayList<>();
        if (ownerUuid == null)
            return items;

        File file = getPlayerStorageFile(ownerUuid);
        if (!file.exists())
            return items;

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        List<?> raw = config.getList("items", new ArrayList<>());

        if (raw == null)
            return items;

        for (Object obj : raw) {
            if (obj instanceof ItemStack item && !isEmpty(item)) {
                items.add(item.clone());
            }
        }

        return items;
    }

    private File getPlayerStorageFile(UUID ownerUuid) {
        if (!storageFolder.exists()) {
            storageFolder.mkdirs();
        }

        return new File(storageFolder, ownerUuid + ".yml");
    }

    private boolean placesItemFromCursorToInventory(InventoryAction action) {
        return action == InventoryAction.PLACE_ALL
                || action == InventoryAction.PLACE_ONE
                || action == InventoryAction.PLACE_SOME
                || action == InventoryAction.SWAP_WITH_CURSOR;
    }

    private void playBlockFeedback(Player p) {
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f, 0.7f);
    }

    private boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir();
    }

    private boolean isEnhancedProtectedItem(ItemStack item) {
        if (item == null || item.getType().isAir())
            return false;
        if (!item.hasItemMeta())
            return false;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return false;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (pdc.isEmpty())
            return false;

        for (NamespacedKey key : pdc.getKeys()) {
            String k = key.getKey().toLowerCase();

            if (k.startsWith("enh_")) {
                return true;
            }
        }

        return false;
    }

    public static final class EnhanceStorageHolder implements InventoryHolder {
        private final UUID ownerUuid;

        private EnhanceStorageHolder(UUID ownerUuid) {
            this.ownerUuid = ownerUuid;
        }

        private UUID ownerUuid() {
            return ownerUuid;
        }

        @Override
        public Inventory getInventory() {
            return null;
        }
    }
}