package org.y0x79min.rPG_Server.enhanced;

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityCombustByBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.ItemTransferGuard;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.SecondJobQuestManager;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.Map;
import java.util.Set;

public class EnhancedItemGuardListener implements Listener {

    private final RPG_Server plugin;
    private static final int MAX_LOST_ITEMS = 54;

    private static final String MSG_Q_DROP = "§c장비 아이템은 인벤토리에서 드래그로만 버릴 수 있습니다.";
    private static final String MSG_ENHANCEABLE_OFFHAND = "§c강화 가능한 장비는 왼손에 장착할 수 없습니다.";

    private static final String LOST_TITLE = "§8분실물 보관함";

    private final NamespacedKey groundOwnerUuidKey;
    private final NamespacedKey groundOwnerNameKey;
    private final NamespacedKey groundDropTimeKey;
    private final NamespacedKey boundOwnerUuidKey;
    private final NamespacedKey cashItemKey;

    // 인벤토리 밖 클릭/인벤 닫힘으로 생긴 드랍은 Q드랍이 아니므로 짧게 표시
    private final Map<UUID, Long> nonKeyDropUntil = new ConcurrentHashMap<>();
    private final Set<UUID> savedLostGroundItemIds = ConcurrentHashMap.newKeySet();

    private final File lostFile;
    private YamlConfiguration lostConfig;

    public EnhancedItemGuardListener(RPG_Server plugin) {
        this.plugin = plugin;

        this.groundOwnerUuidKey = new NamespacedKey(plugin, "enh_ground_owner_uuid");
        this.groundOwnerNameKey = new NamespacedKey(plugin, "enh_ground_owner_name");
        this.groundDropTimeKey = new NamespacedKey(plugin, "enh_ground_drop_time");
        this.boundOwnerUuidKey = new NamespacedKey(plugin, "enh_owner_uuid");
        this.cashItemKey = new NamespacedKey(plugin, "cash_item");

        this.lostFile = new File(plugin.getDataFolder(), "lost_items.yml");
        reloadLostConfig();
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onInventoryDrag(org.bukkit.event.inventory.InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player p))
            return;

        if (plugin.getVanillaTreasureSpiderManager() != null
                && plugin.getVanillaTreasureSpiderManager().isNaturalChestGoldBag(e.getOldCursor())) {
            e.setCancelled(true);
            if (plugin.getVanillaTreasureSpiderManager().tryConsumeNaturalChestGoldBag(p, e.getOldCursor())) {
                e.setCursor(null);
            }
            return;
        }

        InventoryView view = e.getView();
        Inventory top = view.getTopInventory();

        boolean topIsPlayerOnly = top.getType() == InventoryType.CRAFTING;
        if (topIsPlayerOnly)
            return;

        // 강화 창고는 강화템 보관을 허용한다.
        // 세부 제한은 EnhancedItemStorageManager에서 처리한다.
        if (EnhancedItemStorageManager.isEnhanceStorageInventory(top))
            return;

        // 강화태그/퀘스트태그 붙은 아이템을 드래그로 상단 인벤토리에 뿌리는 것 방지
        boolean protectedItem = ItemTransferGuard.isRestrictedTransferItem(plugin, e.getOldCursor());
        boolean questItem = SecondJobQuestManager.isQuestItem(plugin, e.getOldCursor());
        if (!protectedItem && !questItem)
            return;

        int topSize = top.getSize();

        for (int rawSlot : e.getRawSlots()) {
            if (rawSlot < topSize) {
                e.setCancelled(true);
                p.sendMessage(questItem ? "§c퀘스트 아이템은 따로 보관할 수 없습니다." : "§c강화된 아이템은 따로 보관할 수 없습니다.");
                playBlockFeedback(p);
                return;
            }
        }
    }

    public static final UUID 분실물_NPC_UUID = UUID.fromString("213a0ccf-af7f-2170-9aec-1bb1b3c6dada");

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onNpcClick(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND)
            return;
        Entity clicked = e.getRightClicked();
        if (!clicked.getUniqueId().equals(분실물_NPC_UUID))
            return;

        e.setCancelled(true);

        Player p = e.getPlayer();
        p.clearActiveItem();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline())
                return;
            p.clearActiveItem();
        });

        openLostItemStorage(p);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onPutEnhancedItemInItemFrame(PlayerInteractEntityEvent e) {
        if (!(e.getRightClicked() instanceof ItemFrame itemFrame))
            return;
        if (!isEmpty(itemFrame.getItem()))
            return;

        Player p = e.getPlayer();
        ItemStack held = itemInHand(p, e.getHand());
        if (!isEnhancedEquipment(held))
            return;

        e.setCancelled(true);
        p.sendMessage("§c강화된 장비는 아이템 액자에 넣을 수 없습니다.");
        playBlockFeedback(p);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p))
            return;

        InventoryView view = e.getView();
        Inventory top = view.getTopInventory();
        Inventory clickedInv = e.getClickedInventory();

        ItemStack cursor = e.getCursor();
        ItemStack current = e.getCurrentItem();

        boolean topIsPlayerOnly = top.getType() == InventoryType.CRAFTING;
        boolean topIsEnhanceStorage = EnhancedItemStorageManager.isEnhanceStorageInventory(top);

        if (blockBundleStorageAttempt(e, p, current, cursor))
            return;

        if (blockEnhanceableOffhandSwapAttempt(e, p, current))
            return;

        // 강화태그 붙은 아이템은 작업대/화로/상자/커스텀 GUI 등
        // 플레이어 인벤토리가 아닌 모든 상단 인벤토리에 넣을 수 없음.
        // 단, 강화 창고는 예외. 강화 창고 내부 제한은 EnhancedItemStorageManager에서 처리.
        if (!topIsPlayerOnly && !topIsEnhanceStorage) {

            // 커서에 들고 상단 인벤토리에 놓기
            if (clickedInv != null
                    && clickedInv.equals(top)
                    && ItemTransferGuard.isRestrictedTransferItem(plugin, cursor)
                    && placesItemFromCursorToInventory(e.getAction())) {
                e.setCancelled(true);
                p.sendMessage(SecondJobQuestManager.isQuestItem(plugin, cursor)
                        ? "§c퀘스트 아이템은 따로 보관할 수 없습니다."
                        : "§c강화된 아이템은 따로 보관할 수 없습니다.");
                playBlockFeedback(p);
                return;
            }

            // 플레이어 인벤에서 상단 인벤토리로 쉬프트 클릭 이동
            if (e.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY
                    && clickedInv != null
                    && !clickedInv.equals(top)
                    && ItemTransferGuard.isRestrictedTransferItem(plugin, current)) {
                e.setCancelled(true);
                p.sendMessage(SecondJobQuestManager.isQuestItem(plugin, current)
                        ? "§c퀘스트 아이템은 따로 보관할 수 없습니다."
                        : "§c강화된 아이템은 따로 보관할 수 없습니다.");
                playBlockFeedback(p);
                return;
            }

            // 상단 인벤토리 슬롯에서 숫자키로 핫바 강화템과 교체
            if (clickedInv != null
                    && clickedInv.equals(top)
                    && e.getClick() == ClickType.NUMBER_KEY) {
                int hotbar = e.getHotbarButton();

                if (hotbar >= 0 && hotbar < 9) {
                    ItemStack hotbarItem = p.getInventory().getItem(hotbar);

                    if (ItemTransferGuard.isRestrictedTransferItem(plugin, hotbarItem)) {
                        e.setCancelled(true);
                        p.sendMessage(SecondJobQuestManager.isQuestItem(plugin, hotbarItem)
                                ? "§c퀘스트 아이템은 따로 보관할 수 없습니다."
                                : "§c강화된 아이템은 따로 보관할 수 없습니다.");
                        playBlockFeedback(p);
                        return;
                    }
                }
            }
        }

        // 분실물 보관함은 꺼내기만 허용하고 넣기는 막음
        if (top.getHolder() instanceof LostItemHolder) {
            if (clickedInv != null && clickedInv.equals(top)) {
                if (!isEmpty(cursor) && placesItemFromCursorToInventory(e.getAction())) {
                    e.setCancelled(true);
                    return;
                }
            }

            if (e.getAction() == InventoryAction.MOVE_TO_OTHER_INVENTORY
                    && clickedInv != null
                    && !clickedInv.equals(top)) {
                e.setCancelled(true);
                return;
            }
        }

        // 인벤토리 밖 클릭 드랍은 Q드랍이 아님
        if (clickedInv == null
                && isOutsideClick(e)
                && dropsOutside(e.getAction())
                && !isEmpty(cursor)) {
            markNonKeyDrop(p);
            return;
        }

        // Q / Ctrl+Q 드랍 처리
        if (e.getClick() == ClickType.DROP || e.getClick() == ClickType.CONTROL_DROP) {
            if (isEmpty(current))
                return;

            boolean canRegisterQSkill = plugin.getSkillSystemManager().canRegisterDropKeySkill(current);
            boolean enhanced = isEnhancedProtectedItem(current);
            boolean questItem = SecondJobQuestManager.isQuestItem(plugin, current);

            // 조건 1, 2
            if (!canRegisterQSkill && !enhanced && !questItem) {
                return;
            }

            e.setCancelled(true);

            boolean assignedQSkill = plugin.getSkillSystemManager().hasAssignedDropKeySkill(p, current);

            // 조건 3: 스킬 등록한 템은 경고 없음
            if (assignedQSkill) {
                plugin.getSkillSystemManager().tryUseDropKeySkill(p, current);
                return;
            }

            p.sendMessage(questItem ? "§c퀘스트 아이템은 인벤토리에서 드래그로 버리셔야 합니다." : MSG_Q_DROP);
            playBlockFeedback(p);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onSwapEnhanceableEquipmentToOffhand(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();
        if (!isEnhanceableEquipment(e.getMainHandItem()))
            return;

        e.setCancelled(true);
        p.sendMessage(MSG_ENHANCEABLE_OFFHAND);
        playBlockFeedback(p);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInventoryClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player p))
            return;

        // 커서에 들고 닫혀서 드랍되는 경우도 Q가 아니므로 표시
        ItemStack cursor = p.getItemOnCursor();
        if (!isEmpty(cursor)) {
            markNonKeyDrop(p);
        }

        Inventory inv = e.getInventory();
        if (!(inv.getHolder() instanceof LostItemHolder holder))
            return;

        saveLostStorageContents(holder.ownerUuid(), inv.getContents());
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onDrop(PlayerDropItemEvent e) {
        Player p = e.getPlayer();
        UUID uuid = p.getUniqueId();

        Item itemEntity = e.getItemDrop();
        ItemStack item = itemEntity.getItemStack();

        // 인벤토리에서 직접 버린 0강 장비는 일반 아이템처럼 처리한다.
        // 실제 강화 수치가 있을 때만 소유자 태그와 분실물 보호를 적용한다.
        boolean enhanced = hasPositiveResourceEnhancement(item);
        boolean cashItem = isCashItem(item);
        boolean questItem = SecondJobQuestManager.isQuestItem(plugin, item);
        boolean restrictedTransferItem = ItemTransferGuard.isRestrictedTransferItem(plugin, item);
        boolean canRegisterQSkill = plugin.getSkillSystemManager().canRegisterDropKeySkill(item);

        boolean nonKeyDrop = consumeNonKeyDrop(uuid);

        if (restrictedTransferItem && !enhanced && !questItem) {
            e.setCancelled(true);
            p.sendMessage("§c보호 아이템은 버릴 수 없습니다.");
            playBlockFeedback(p);
            return;
        }

        if (questItem) {
            e.setCancelled(true);
            if (nonKeyDrop) {
                if (plugin.getSecondJobQuestManager() != null) {
                    plugin.getSecondJobQuestManager().openQuestItemDiscardDialog(p, item);
                }
            } else {
                p.sendMessage("§c퀘스트 아이템은 인벤토리에서 드래그로 버리셔야 합니다.");
                playBlockFeedback(p);
            }
            return;
        }

        if (!nonKeyDrop && cashItem) {
            e.setCancelled(true);
            p.sendMessage("§c캐시아이템은 인벤토리에서 드래그로 버리셔야 합니다.");
            playBlockFeedback(p);
            return;
        }

        // 조건 1, 2: Q드랍 제한
        if (!nonKeyDrop && (canRegisterQSkill || enhanced)) {
            e.setCancelled(true);

            boolean assignedQSkill = plugin.getSkillSystemManager().hasAssignedDropKeySkill(p, item);

            // 조건 3: 스킬 등록된 템이면 경고 없이 스킬만 시도
            if (assignedQSkill) {
                plugin.getSkillSystemManager().tryUseDropKeySkill(p, item);
                return;
            }

            p.sendMessage(MSG_Q_DROP);
            playBlockFeedback(p);
            return;
        }

        // 조건 4: 강화템이 Q 이외의 방식으로 드랍되면 소유권 태그 부착
        if (enhanced) {
            attachGroundOwner(itemEntity, p);
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onEntityPickup(EntityPickupItemEvent e) {
        Item itemEntity = e.getItem();
        ItemStack stack = itemEntity.getItemStack();

        UUID ownerUuid = getGroundOwnerUuid(stack);
        if (ownerUuid == null)
            return;

        Entity picker = e.getEntity();

        // 조건 6: 버린 사람만 먹기 가능
        if (!(picker instanceof Player p)) {
            e.setCancelled(true);
            return;
        }

        if (!p.getUniqueId().equals(ownerUuid)) {
            e.setCancelled(true);
            return;
        }

        // 먹을 때 조건4에서 생긴 PDC 제거
        ItemStack cleaned = removeGroundOwnerTags(stack);
        itemEntity.setItemStack(cleaned);
        itemEntity.customName(null);
        itemEntity.setCustomNameVisible(false);
    }

    // 조건 5: 호퍼, 마인카트 호퍼 등 인벤토리류 흡수 방지
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onInventoryPickup(InventoryPickupItemEvent e) {
        Item item = e.getItem();
        if (!ItemTransferGuard.isRestrictedTransferItem(plugin, item.getItemStack())
                && getGroundOwnerUuid(item.getItemStack()) == null
                && item.getOwner() == null)
            return;

        e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onInventoryMoveItem(InventoryMoveItemEvent e) {
        if (!ItemTransferGuard.isRestrictedTransferItem(plugin, e.getItem()))
            return;

        e.setCancelled(true);
    }

    // 조건 7: 자연 소멸 시 분실물 보관함 저장
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onItemDespawn(ItemDespawnEvent e) {
        Item itemEntity = e.getEntity();

        if (getLostOwnerUuid(itemEntity.getItemStack()) == null)
            return;

        saveLostItemFromGround(itemEntity);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onItemRemoveFromWorld(EntityRemoveFromWorldEvent e) {
        if (!(e.getEntity() instanceof Item itemEntity))
            return;

        Location loc = itemEntity.getLocation();
        if (loc.getWorld() == null)
            return;
        if (loc.getY() > loc.getWorld().getMinHeight() - 8)
            return;

        saveLostItemFromGround(itemEntity);
    }

    // 조건 7: 불, 용암, 폭발, 공허 등으로 파괴될 상황이면 분실물 보관함 저장
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onItemDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Item itemEntity))
            return;

        if (getLostOwnerUuid(itemEntity.getItemStack()) == null)
            return;

        switch (e.getCause()) {
            case LAVA,
                    FIRE,
                    FIRE_TICK,
                    HOT_FLOOR,
                    CONTACT,
                    BLOCK_EXPLOSION,
                    ENTITY_EXPLOSION,
                    VOID -> {
                saveLostItemFromGround(itemEntity);
                e.setCancelled(true);
                itemEntity.remove();
            }

            default -> {
            }
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onItemCombust(EntityCombustByBlockEvent e) {
        if (!(e.getEntity() instanceof Item itemEntity))
            return;

        if (getLostOwnerUuid(itemEntity.getItemStack()) == null)
            return;

        saveLostItemFromGround(itemEntity);
        e.setCancelled(true);
        itemEntity.remove();
    }

    // 조건 8: 나중에 메뉴나 명령어에서 이 메서드 호출하면 됨
    public void openLostItemStorage(Player p) {
        if (p == null)
            return;

        List<ItemStack> items = loadLostItems(p.getUniqueId());

        LostItemHolder holder = new LostItemHolder(p.getUniqueId());
        Inventory inv = Bukkit.createInventory(holder, 54, LOST_TITLE);
        p.sendMessage("§e[분실물] §f강화 아이템을 거래중 인벤토리가 가득차거나 실수로 버렸을때 자연환경에 의해 소멸됐을때 보관함으로 이동됩니다.");
        p.sendMessage("§e[분실물] §f분실물 보관함이 가득 찰 시 오래된것부터 삭제됩니다.");
        for (int i = 0; i < Math.min(54, items.size()); i++) {
            inv.setItem(i, items.get(i));
        }

        p.openInventory(inv);
    }

    private void attachGroundOwner(Item itemEntity, Player owner) {
        if (itemEntity == null || owner == null)
            return;

        ItemStack stack = itemEntity.getItemStack();
        if (isEmpty(stack))
            return;

        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(groundOwnerUuidKey, PersistentDataType.STRING, owner.getUniqueId().toString());
        pdc.set(groundOwnerNameKey, PersistentDataType.STRING, owner.getName());
        pdc.set(groundDropTimeKey, PersistentDataType.LONG, System.currentTimeMillis());

        stack.setItemMeta(meta);
        itemEntity.setItemStack(stack);

        Component ownerName = owner.displayName();

        itemEntity.customName(
                Component.text("장비소유: ", NamedTextColor.YELLOW)
                        .append(ownerName));
        owner.sendMessage("§c강화 장비를 다른 플레이어에게 주려면 다른 플레이어를 우클릭 하여 교환기능으로 교환하세요.");
        itemEntity.setCustomNameVisible(true);

        itemEntity.setThrower(owner.getUniqueId());
    }

    private UUID getGroundOwnerUuid(ItemStack stack) {
        if (isEmpty(stack))
            return null;
        if (!stack.hasItemMeta())
            return null;

        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return null;

        String raw = meta.getPersistentDataContainer().get(groundOwnerUuidKey, PersistentDataType.STRING);
        if (raw == null || raw.isBlank())
            return null;

        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private UUID getBoundOwnerUuid(ItemStack stack) {
        if (isEmpty(stack))
            return null;
        if (!stack.hasItemMeta())
            return null;
        if (!isEnhancedProtectedItem(stack))
            return null;

        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return null;

        String raw = meta.getPersistentDataContainer().get(boundOwnerUuidKey, PersistentDataType.STRING);
        if (raw == null || raw.isBlank())
            return null;

        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private UUID getLostOwnerUuid(ItemStack stack) {
        UUID groundOwnerUuid = getGroundOwnerUuid(stack);
        return groundOwnerUuid != null ? groundOwnerUuid : getBoundOwnerUuid(stack);
    }

    private ItemStack removeGroundOwnerTags(ItemStack stack) {
        if (isEmpty(stack))
            return stack;

        ItemStack copy = stack.clone();
        ItemMeta meta = copy.getItemMeta();
        if (meta == null)
            return copy;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.remove(groundOwnerUuidKey);
        pdc.remove(groundOwnerNameKey);
        pdc.remove(groundDropTimeKey);

        copy.setItemMeta(meta);
        return copy;
    }

    private void saveLostItemFromGround(Item itemEntity) {
        if (itemEntity == null)
            return;
        UUID itemEntityUuid = itemEntity.getUniqueId();
        if (!savedLostGroundItemIds.add(itemEntityUuid))
            return;

        ItemStack stack = itemEntity.getItemStack();
        UUID ownerUuid = getLostOwnerUuid(stack);
        if (ownerUuid == null) {
            clearSavedLostItemMarkLater(itemEntityUuid);
            return;
        }

        ItemStack clean = removeGroundOwnerTags(stack);
        addLostItem(ownerUuid, clean);
        notifyLostItemSaved(ownerUuid);
        clearSavedLostItemMarkLater(itemEntityUuid);
    }

    private void clearSavedLostItemMarkLater(UUID itemEntityUuid) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> savedLostGroundItemIds.remove(itemEntityUuid), 20L);
    }

    private void notifyLostItemSaved(UUID ownerUuid) {
        Player owner = Bukkit.getPlayer(ownerUuid);
        if (owner == null || !owner.isOnline())
            return;

        owner.sendMessage("§e[분실물] §f강화 아이템이 분실물 보관함으로 이동했습니다.");
    }

    private void reloadLostConfig() {
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }

        this.lostConfig = YamlConfiguration.loadConfiguration(lostFile);
    }

    private void saveLostConfig() {
        try {
            lostConfig.save(lostFile);
        } catch (IOException ex) {
            plugin.getLogger().warning("분실물 보관함 저장 실패: " + ex.getMessage());
        }
    }

    private List<ItemStack> loadLostItems(UUID ownerUuid) {
        reloadLostConfig();

        String path = "players." + ownerUuid + ".items";
        List<?> raw = lostConfig.getList(path, new ArrayList<>());

        List<ItemStack> items = new ArrayList<>();

        if (raw == null) {
            return items;
        }

        for (Object obj : raw) {
            if (obj instanceof ItemStack item && !isEmpty(item)) {
                items.add(removeGroundOwnerTags(item.clone()));
            }
        }

        return items;
    }

    private void addLostItem(UUID ownerUuid, ItemStack item) {
        if (ownerUuid == null || isEmpty(item))
            return;

        List<ItemStack> items = loadLostItems(ownerUuid);
        items.add(removeGroundOwnerTags(item.clone()));
        trimOldLostItems(items);

        String path = "players." + ownerUuid + ".items";
        lostConfig.set(path, items);
        saveLostConfig();
    }

    public void addLostItems(UUID ownerUuid, List<ItemStack> newItems) {
        if (ownerUuid == null || newItems == null || newItems.isEmpty())
            return;

        List<ItemStack> items = loadLostItems(ownerUuid);
        for (ItemStack item : newItems) {
            if (!isEmpty(item)) {
                items.add(removeGroundOwnerTags(item.clone()));
            }
        }
        trimOldLostItems(items);

        String path = "players." + ownerUuid + ".items";
        lostConfig.set(path, items);
        saveLostConfig();
    }

    private void saveLostStorageContents(UUID ownerUuid, ItemStack[] contents) {
        if (ownerUuid == null)
            return;

        List<ItemStack> items = new ArrayList<>();

        if (contents != null) {
            for (ItemStack item : contents) {
                if (!isEmpty(item)) {
                    items.add(removeGroundOwnerTags(item.clone()));
                }
            }
        }
        trimOldLostItems(items);

        String path = "players." + ownerUuid + ".items";
        lostConfig.set(path, items);
        saveLostConfig();
    }

    private void trimOldLostItems(List<ItemStack> items) {
        while (items.size() > MAX_LOST_ITEMS) {
            items.remove(0);
        }
    }

    private void markNonKeyDrop(Player p) {
        if (p == null)
            return;

        nonKeyDropUntil.put(p.getUniqueId(), System.currentTimeMillis() + 500L);
    }

    private boolean consumeNonKeyDrop(UUID uuid) {
        Long until = nonKeyDropUntil.remove(uuid);
        if (until == null)
            return false;

        return until >= System.currentTimeMillis();
    }

    private boolean isOutsideClick(InventoryClickEvent e) {
        return e.getSlotType() == InventoryType.SlotType.OUTSIDE || e.getRawSlot() == -999;
    }

    private boolean dropsOutside(InventoryAction action) {
        return action == InventoryAction.DROP_ALL_CURSOR
                || action == InventoryAction.DROP_ONE_CURSOR;
    }

    private boolean placesItemFromCursorToInventory(InventoryAction action) {
        return action == InventoryAction.PLACE_ALL
                || action == InventoryAction.PLACE_ONE
                || action == InventoryAction.PLACE_SOME
                || action == InventoryAction.SWAP_WITH_CURSOR;
    }

    private boolean blockBundleStorageAttempt(InventoryClickEvent e, Player p, ItemStack current, ItemStack cursor) {
        if ((ItemTransferGuard.isBundle(cursor) && ItemTransferGuard.isRestrictedTransferItem(plugin, current))
                || (ItemTransferGuard.isBundle(current) && ItemTransferGuard.isRestrictedTransferItem(plugin, cursor))) {
            e.setCancelled(true);
            p.sendMessage("§c이 아이템은 꾸러미에 넣을 수 없습니다.");
            playBlockFeedback(p);
            return true;
        }

        if (e.getClick() == ClickType.NUMBER_KEY) {
            int hotbar = e.getHotbarButton();
            if (hotbar >= 0 && hotbar < 9) {
                ItemStack hotbarItem = p.getInventory().getItem(hotbar);
                if ((ItemTransferGuard.isBundle(current) && ItemTransferGuard.isRestrictedTransferItem(plugin, hotbarItem))
                        || (ItemTransferGuard.isBundle(hotbarItem) && ItemTransferGuard.isRestrictedTransferItem(plugin, current))) {
                    e.setCancelled(true);
                    p.sendMessage("§c이 아이템은 꾸러미에 넣을 수 없습니다.");
                    playBlockFeedback(p);
                    return true;
                }
            }
        }

        if (e.getClick() == ClickType.SWAP_OFFHAND) {
            ItemStack offhand = p.getInventory().getItemInOffHand();
            if ((ItemTransferGuard.isBundle(current) && ItemTransferGuard.isRestrictedTransferItem(plugin, offhand))
                    || (ItemTransferGuard.isBundle(offhand) && ItemTransferGuard.isRestrictedTransferItem(plugin, current))) {
                e.setCancelled(true);
                p.sendMessage("§c이 아이템은 꾸러미에 넣을 수 없습니다.");
                playBlockFeedback(p);
                return true;
            }
        }

        return false;
    }

    private boolean blockEnhanceableOffhandSwapAttempt(InventoryClickEvent e, Player p, ItemStack current) {
        if (e.getClick() != ClickType.SWAP_OFFHAND)
            return false;
        if (!isEnhanceableEquipment(current))
            return false;

        e.setCancelled(true);
        p.sendMessage(MSG_ENHANCEABLE_OFFHAND);
        playBlockFeedback(p);
        return true;
    }

    private void playBlockFeedback(Player p) {
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f, 0.7f);
    }

    private boolean isEmpty(ItemStack item) {
        return item == null || item.getType().isAir();
    }

    // 강화 장비 판별: 기존 enh_ PDC 기준 유지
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

    /**
     * Returns true only when enhancement PDC exists and the summed resource
     * enhancement level is above zero. Zero-enhancement items can be stored and
     * manually dropped like normal items.
     */
    private boolean hasPositiveResourceEnhancement(ItemStack item) {
        if (!isEnhancedProtectedItem(item))
            return false;

        EnhanceInfo.Profile profile = EnhanceInfo.match(item);
        if (profile == null)
            return true;

        return EnhanceInfo.totalResourceLevel(item, profile) > 0;
    }

    private boolean isCashItem(ItemStack item) {
        if (item == null || item.getType().isAir())
            return false;
        if (!item.hasItemMeta())
            return false;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return false;

        Byte value = meta.getPersistentDataContainer().get(cashItemKey, PersistentDataType.BYTE);
        return value != null && value == (byte) 1;
    }

    private ItemStack itemInHand(Player player, EquipmentSlot hand) {
        if (hand == EquipmentSlot.OFF_HAND)
            return player.getInventory().getItemInOffHand();

        return player.getInventory().getItemInMainHand();
    }

    private boolean isEnhancedEquipment(ItemStack item) {
        return EnhanceInfo.match(item) != null && EnhanceInfo.hasEnhanceData(item);
    }

    private boolean isEnhanceableEquipment(ItemStack item) {
        return EnhanceInfo.match(item) != null;
    }

    private static final class LostItemHolder implements InventoryHolder {
        private final UUID ownerUuid;

        private LostItemHolder(UUID ownerUuid) {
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
