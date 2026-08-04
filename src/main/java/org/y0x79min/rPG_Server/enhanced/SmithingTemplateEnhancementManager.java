package org.y0x79min.rPG_Server.enhanced;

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
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.BrushableBlock;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockDispenseLootEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.BasicStats;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class SmithingTemplateEnhancementManager implements Listener {

    private static final UUID NPC_UUID = UUID.fromString("cf0a3d54-daf5-20be-ae91-06ebc0a5af26");
    private static final long GOLD_PER_LEVEL = 5_000L;
    private static final int MAX_LEVEL = 6;

    private static RPG_Server plugin;

    private enum ApplyOpenSource {
        NPC,
        EQUIPMENT_MENU
    }

    private static NamespacedKey templateLevelKey;
    private static NamespacedKey templateStatKey;
    private static NamespacedKey equipmentTemplateKey;
    private static NamespacedKey equipmentTemplateLevelKey;
    private static NamespacedKey equipmentTemplateStatKey;

    public static void init(RPG_Server pl) {
        plugin = pl;
        templateLevelKey = new NamespacedKey(pl, "smithing_template_level");
        templateStatKey = new NamespacedKey(pl, "smithing_template_stat");
        equipmentTemplateKey = new NamespacedKey(pl, "equipment_template_material");
        equipmentTemplateLevelKey = new NamespacedKey(pl, "equipment_template_level");
        equipmentTemplateStatKey = new NamespacedKey(pl, "equipment_template_stat");
        Bukkit.getPluginManager().registerEvents(new SmithingTemplateEnhancementManager(), pl);
    }

    public static ActionButton createEnhanceMenuButton(int slotIndex) {
        return ActionButton.builder(Component.text("형판 강화", NamedTextColor.LIGHT_PURPLE).decorate(TextDecoration.BOLD))
                .width(130)
                .tooltip(Component.text("방어구에 장식 형판 스탯을 부여합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player player))
                        return;
                    Bukkit.getScheduler().runTask(plugin, () -> openApplyFromEnhanceMenu(player, slotIndex));
                })))
                .build();
    }

    public static void appendEquipmentLore(ItemStack item, List<Component> lore) {
        if (item == null || item.getType().isAir() || lore == null)
            return;

        TemplateData data = readEquipmentTemplate(item);
        if (data == null) {
            lore.add(itemSprite("item/netherite_upgrade_smithing_template")
                    .append(Component.text("형판 부여 없음", NamedTextColor.GRAY)));
            return;
        }

        double value = templateStatValue(data.stat(), data.level());
        lore.add(sprite(data.type())
                .append(Component.text("형판 ", NamedTextColor.WHITE))
                .append(Component.text("Lv." + data.level(), NamedTextColor.LIGHT_PURPLE)
                        .decorate(TextDecoration.BOLD)));
        lore.add(Component.text(data.stat().ko + ": ", NamedTextColor.GRAY)
                .append(Component.text("+" + statValueText(data.stat(), value), NamedTextColor.GREEN)
                        .decorate(TextDecoration.BOLD)));
    }

    public static void addTemplateStats(ItemStack item, BasicStats to) {
        if (item == null || to == null)
            return;
        TemplateData data = readEquipmentTemplate(item);
        if (data == null)
            return;
        addStat(to, data.stat(), templateStatValue(data.stat(), data.level()));
    }

    public static void migratePlayerTemplates(Player player) {
        if (player == null)
            return;
        boolean changed = false;
        PlayerInventory inv = player.getInventory();
        ItemStack[] contents = inv.getContents();
        for (ItemStack item : contents) {
            changed |= migrateTemplateItem(item);
        }
        if (changed && plugin != null && plugin.getPlayerStateManager() != null) {
            plugin.getPlayerStateManager().recalcAll(player);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> migratePlayerTemplates(event.getPlayer()), 20L);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player player) {
            migratePlayerTemplates(player);
        }
        migrateInventoryContents(event.getInventory());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPickupTemplate(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player))
            return;

        ItemStack dropped = event.getItem().getItemStack();
        TemplateType type = TemplateType.fromMaterial(dropped == null ? null : dropped.getType());
        if (type == null)
            return;

        TemplateSource source = TemplateSource.fromTemplateType(type);
        if (readTemplateData(dropped) == null && dropped.getAmount() > 1) {
            ItemStack single = dropped.clone();
            single.setAmount(1);
            assignTemplateIfNeeded(single, source);
            if (!canFit(player, single)) {
                event.setCancelled(true);
                return;
            }

            event.setCancelled(true);
            player.getInventory().addItem(single);
            dropped.setAmount(dropped.getAmount() - 1);
            event.getItem().setItemStack(dropped);
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.25f, 1.4f);
            return;
        }

        assignTemplateIfNeeded(dropped, source);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLootGenerate(LootGenerateEvent event) {
        TemplateSource source = TemplateSource.fromLootTable(event.getLootTable().getKey().toString());
        for (ItemStack item : event.getLoot()) {
            assignTemplateIfNeeded(item, source);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockDispenseLoot(BlockDispenseLootEvent event) {
        TemplateSource source = TemplateSource.fromLootTable(event.getLootTable().getKey().toString());
        for (ItemStack item : event.getDispensedLoot()) {
            assignTemplateIfNeeded(item, source);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onElderGuardianDeath(EntityDeathEvent event) {
        if (event.getEntityType() != EntityType.ELDER_GUARDIAN)
            return;
        for (ItemStack item : event.getDrops()) {
            assignTemplateIfNeeded(item, TemplateSource.TIDE);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockDropItems(BlockDropItemEvent event) {
        TemplateSource source = event.getBlockState().getType() == Material.SUSPICIOUS_GRAVEL
                ? TemplateSource.TRAIL_RUINS
                : TemplateSource.NORMAL;
        for (org.bukkit.entity.Item item : event.getItems()) {
            assignTemplateIfNeeded(item.getItemStack(), source);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBrushSuspiciousBlock(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK)
            return;
        Block block = event.getClickedBlock();
        if (block == null)
            return;
        if (block.getType() != Material.SUSPICIOUS_GRAVEL && block.getType() != Material.SUSPICIOUS_SAND)
            return;
        Bukkit.getScheduler().runTask(plugin, () -> migrateBrushableBlock(block));
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSmithingTableUse(PlayerInteractEvent event) {
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND)
            return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK)
            return;
        Block block = event.getClickedBlock();
        if (block == null || block.getType() != Material.SMITHING_TABLE)
            return;
        event.setCancelled(true);
        openSmithingTableInventory(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSmithingTableInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player))
            return;
        if (!(event.getView().getTopInventory().getHolder() instanceof TemplateEquipmentHolder holder))
            return;

        event.setCancelled(true);
        if (event.getClickedInventory() == null || event.getClickedInventory() != event.getView().getTopInventory())
            return;
        Integer slotIndex = holder.sourceSlots.get(event.getRawSlot());
        if (slotIndex == null)
            return;
        player.closeInventory();
        Bukkit.getScheduler().runTask(plugin, () -> openApplyFromEnhanceMenu(player, slotIndex));
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onNpcRightClick(PlayerInteractEntityEvent event) {
        if (!event.getRightClicked().getUniqueId().equals(NPC_UUID))
            return;
        event.setCancelled(true);
        openNpcMenu(event.getPlayer());
    }

    private static void migrateBrushableBlock(Block block) {
        if (block == null)
            return;
        BlockState state = block.getState();
        if (!(state instanceof BrushableBlock brushable))
            return;
        ItemStack item = brushable.getItem();
        if (!assignTemplateIfNeeded(item, TemplateSource.TRAIL_RUINS))
            return;
        brushable.setItem(item);
        state.update(true, false);
    }

    private static boolean canModifyOwnedEquipment(Player player, ItemStack item) {
        if (player == null || item == null || item.getType().isAir())
            return false;

        if (EnhanceInfo.hasOwnerTag(item) && !EnhanceInfo.isOwnedBy(item, player.getUniqueId())) {
            player.sendMessage(Component.text("다른 플레이어에게 귀속된 장비에는 형판 강화를 할 수 없습니다.",
                    NamedTextColor.RED));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f, 0.7f);
            return false;
        }

        return true;
    }

    private static void openApplyFromEnhanceMenu(Player player, int slotIndex) {
        openApplyAfterEquipmentSelection(player, slotIndex, ApplyOpenSource.EQUIPMENT_MENU);
    }

    private static void openApplyAfterEquipmentSelection(
            Player player,
            int slotIndex,
            ApplyOpenSource source) {
        migratePlayerTemplates(player);
        ItemStack item = getSlotItem(player, slotIndex);
        if (!isEnhanceArmor(item)) {
            player.sendMessage(Component.text("형판 강화는 강화 가능한 방어구에만 사용할 수 있습니다.", NamedTextColor.RED));
            return;
        }
        if (!canModifyOwnedEquipment(player, item))
            return;
        if (findTemplateSlots(player).isEmpty()) {
            player.sendMessage(Component.text("사용 가능한 형판이 없습니다.", NamedTextColor.RED));
            return;
        }

        if (!EnhanceInfo.hasOwnerTag(item)) {
            Component warning = Component.text("해당 아이템에 형판을 부여하면 아이템 이름이 ", NamedTextColor.RED)
                    .append(Component.text(
                            EnhanceInfo.previewBoundName(player, item),
                            NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                    .append(Component.text(
                            "로 변경되고 귀속 상태가 됩니다.\n※귀속상태에서 교환이 불가능합니다.",
                            NamedTextColor.RED));

            Enchant.openFirstBindConfirmDialog(
                    player,
                    slotIndex,
                    warning,
                    () -> openSelectTemplateDialog(player, slotIndex, source),
                    () -> returnFromApplyFlow(player, source));
            return;
        }

        openSelectTemplateDialog(player, slotIndex, source);
    }

    private static void openNpcMenu(Player player) {
        migratePlayerTemplates(player);
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(
                ActionButton.builder(Component.text("형판 부여", NamedTextColor.LIGHT_PURPLE).decorate(TextDecoration.BOLD))
                        .width(170)
                        .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                            if (aud instanceof Player p)
                                Bukkit.getScheduler().runTask(plugin, () -> openSelectEquipmentDialog(p));
                        })))
                        .build());
        buttons.add(ActionButton.builder(Component.text("형판 합성", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .width(170)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player p)
                        Bukkit.getScheduler().runTask(plugin, () -> openCombineMainDialog(p));
                })))
                .build());
        buttons.add(
                ActionButton.builder(Component.text("장비 형판 추출", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                        .width(170)
                        .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                            if (aud instanceof Player p)
                                Bukkit.getScheduler().runTask(plugin, () -> openExtractSelectDialog(p));
                        })))
                        .build());
        buttons.add(
                ActionButton.builder(Component.text("형판 보조 재료 바꾸기", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                        .width(170)
                        .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                            if (aud instanceof Player p)
                                Bukkit.getScheduler().runTask(plugin, () -> openColorChangeSelectDialog(p));
                        })))
                        .build());

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("형판 강화", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(
                                guideText("원하는 작업을 선택해주세요."), 520)))
                        .build())
                .type(DialogType.multiAction(buttons, closeButton(), 2)));
        player.showDialog(dialog);
    }

    private static void openSelectEquipmentDialog(Player player) {
        migratePlayerTemplates(player);
        List<SlotItem> items = findEquipmentSlots(player, false);
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(guideText("형판을 부여할 장비를 선택해주세요."), 520));
        addSlotSelectionBodies(
                body,
                player,
                items,
                slot -> openApplyAfterEquipmentSelection(
                        player,
                        slot,
                        ApplyOpenSource.NPC),
                "형판을 부여할 수 있는 장비가 없습니다.");
        showDialog(player, "형판 부여", body, List.of(backToNpcButton(), closeButton()), 2);
    }

    private static void openSelectTemplateDialog(
            Player player,
            int equipmentSlot,
            ApplyOpenSource source) {
        migratePlayerTemplates(player);
        ItemStack equipment = getSlotItem(player, equipmentSlot);
        if (!isEnhanceArmor(equipment))
            return;
        if (!canModifyOwnedEquipment(player, equipment))
            return;

        List<DialogBody> body = new ArrayList<>();
        body.add(itemBody(equipment.clone()));
        body.add(DialogBody.plainMessage(guideText("해당 장비에 부여할 형판을 선택해주세요."), 520));
        List<SlotItem> templates = findTemplateSlots(player);
        addSlotSelectionBodies(
                body,
                player,
                templates,
                templateSlot -> openSelectMaterialDialog(player, equipmentSlot, templateSlot, source),
                "사용 가능한 형판이 없습니다.");
        showDialog(player, "형판 선택", body, List.of(applyBackButton(source), closeButton()), 2);
    }

    private static void openSelectMaterialDialog(
            Player player,
            int equipmentSlot,
            int templateSlot,
            ApplyOpenSource source) {
        migratePlayerTemplates(player);

        ItemStack equipment = getSlotItem(player, equipmentSlot);
        ItemStack template = getSlotItem(player, templateSlot);

        if (!isEnhanceArmor(equipment) || readTemplateData(template) == null)
            return;
        if (!canModifyOwnedEquipment(player, equipment))
            return;

        List<AuxMaterial> available = availableAuxMaterials(player);
        List<DialogBody> body = new ArrayList<>();

        body.add(itemBody(equipment.clone()));
        body.add(DialogBody.plainMessage(
                guideText("형판에 사용할 보조 재료를 선택해주세요."),
                520));
        body.add(itemBody(templatePreview(template)));

        if (available.isEmpty()) {
            body.add(DialogBody.plainMessage(missingAuxMaterialsText(), 520));
            showDialog(
                    player,
                    "보조 재료 선택",
                    body,
                    List.of(applyBackButton(source), closeButton()),
                    2);
            return;
        }

        for (AuxMaterial aux : available) {
            Component selectLine = Component.text("[선택하기] ", NamedTextColor.GREEN)
                    .decorate(TextDecoration.BOLD)
                    .append(aux.sprite())
                    .append(Component.text(" " + aux.ko, NamedTextColor.WHITE))
                    .hoverEvent(HoverEvent.showText(
                            Component.text(aux.ko + " 사용", NamedTextColor.GRAY)))
                    .clickEvent(ClickEvent.callback(aud -> {
                        if (aud instanceof Player p && p.getUniqueId().equals(player.getUniqueId())) {
                            Bukkit.getScheduler().runTask(
                                    plugin,
                                    () -> openApplyConfirmDialog(
                                            p,
                                            equipmentSlot,
                                            templateSlot,
                                            aux,
                                            source));
                        }
                    }));

            body.add(DialogBody.plainMessage(selectLine, 520));
        }

        showDialog(
                player,
                "보조 재료 선택",
                body,
                List.of(applyBackButton(source), closeButton()),
                2);
    }

    private static void openApplyConfirmDialog(
            Player player,
            int equipmentSlot,
            int templateSlot,
            AuxMaterial aux,
            ApplyOpenSource source) {
        migratePlayerTemplates(player);
        ItemStack equipment = getSlotItem(player, equipmentSlot);
        ItemStack template = getSlotItem(player, templateSlot);
        TemplateData templateData = readTemplateData(template);
        if (!isEnhanceArmor(equipment) || templateData == null)
            return;
        if (!canModifyOwnedEquipment(player, equipment))
            return;

        boolean hasExisting = readEquipmentTemplate(equipment) != null;
        long price = applyCost(templateData.level(), hasExisting);
        ItemStack result = equipment.clone();
        EnhanceInfo.Profile resultProfile = EnhanceInfo.match(result);
        if (resultProfile != null) {
            EnhanceInfo.ensure(result, resultProfile);
            EnhanceInfo.bindOwner(player, result);
        }
        applyTemplateToEquipment(result, templateData, aux.trimMaterial());

        List<DialogBody> body = new ArrayList<>();
        body.add(itemBody(equipment.clone()));
        body.add(DialogBody.plainMessage(Component.text("+", NamedTextColor.GRAY), 520));
        body.add(itemBody(templatePreview(template)));
        body.add(DialogBody.plainMessage(Component.text("사용 보조 재료: ", NamedTextColor.GRAY)
                .append(aux.sprite())
                .append(Component.text(" " + aux.ko, NamedTextColor.WHITE)), 520));
        body.add(DialogBody.plainMessage(Component.text("↓", NamedTextColor.GRAY), 520));
        body.add(itemBody(result));
        body.add(DialogBody.plainMessage(legacy(
                "§7합성하면 재료로 선택한 형판은 사라집니다.\n"
                        + "§7장비에 형판 효과가 있으면 부여 가격이 2배가 되고 기존 형판효과는 다시 형판으로 인벤토리에 반환됩니다."),
                520));

        ActionButton apply = ActionButton.builder(legacy("§d§l형판 부여§7[-§f" + formatComma(price) + "§e💰§7]"))
                .width(140)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player p)
                        Bukkit.getScheduler().runTask(
                                plugin,
                                () -> doApply(p, equipmentSlot, templateSlot, aux, source));
                })))
                .build();
        showDialog(player, "형판 부여 확인", body, List.of(apply, applyCancelButton(source)), 2);
    }

    private static void doApply(
            Player player,
            int equipmentSlot,
            int templateSlot,
            AuxMaterial aux,
            ApplyOpenSource source) {
        migratePlayerTemplates(player);
        ItemStack equipment = getSlotItem(player, equipmentSlot);
        ItemStack template = getSlotItem(player, templateSlot);
        TemplateData templateData = readTemplateData(template);
        if (!isEnhanceArmor(equipment) || templateData == null)
            return;
        if (!canModifyOwnedEquipment(player, equipment))
            return;
        if (!hasItem(player, aux.material(), 1)) {
            player.sendMessage(Component.text("보조 재료가 부족합니다.", NamedTextColor.RED));
            return;
        }
        TemplateData old = readEquipmentTemplate(equipment);
        long price = applyCost(templateData.level(), old != null);
        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        if (pim == null || pim.getMoney(player) < price || !pim.takeMoney(player, price)) {
            player.sendMessage(Component.text("골드가 부족합니다.", NamedTextColor.RED));
            return;
        }

        ItemStack oldTemplate = old == null ? null : createTemplateItem(old);
        if (oldTemplate != null && !canFitAfterConsuming(player, templateSlot, oldTemplate)) {
            pim.addMoney(player, price);
            player.sendMessage(Component.text("기존 형판을 돌려받을 인벤토리 공간이 부족합니다.", NamedTextColor.RED));
            return;
        }

        ItemStack current = getSlotItem(player, equipmentSlot);
        if (!isEnhanceArmor(current)) {
            pim.addMoney(player, price);
            player.sendMessage(Component.text("장비를 찾을 수 없습니다.", NamedTextColor.RED));
            return;
        }

        if (!consumeOne(player, templateSlot, templateData)) {
            pim.addMoney(player, price);
            player.sendMessage(Component.text("재료로 사용할 형판을 찾을 수 없습니다.", NamedTextColor.RED));
            return;
        }
        if (!consumeMaterial(player, aux.material(), 1)) {
            pim.addMoney(player, price);
            player.getInventory().addItem(createTemplateItem(templateData));
            player.sendMessage(Component.text("보조 재료가 부족합니다.", NamedTextColor.RED));
            return;
        }

        if (oldTemplate != null) {
            Map<Integer, ItemStack> left = player.getInventory().addItem(oldTemplate);
            if (!left.isEmpty()) {
                pim.addMoney(player, price);
                player.getInventory().addItem(createTemplateItem(templateData));
                player.getInventory().addItem(new ItemStack(aux.material(), 1));
                player.sendMessage(Component.text("기존 형판을 추출할 인벤토리 공간이 부족해서 부여를 취소했습니다.", NamedTextColor.RED));
                return;
            }
        }

        current = getSlotItem(player, equipmentSlot);
        if (!isEnhanceArmor(current)) {
            pim.addMoney(player, price);
            player.getInventory().addItem(createTemplateItem(templateData));
            player.getInventory().addItem(new ItemStack(aux.material(), 1));
            if (oldTemplate != null)
                player.getInventory().removeItem(oldTemplate);
            player.sendMessage(Component.text("장비를 찾을 수 없어 형판 부여를 취소했습니다.", NamedTextColor.RED));
            return;
        }
        EnhanceInfo.Profile currentProfile = EnhanceInfo.match(current);
        if (currentProfile != null) {
            EnhanceInfo.ensure(current, currentProfile);
            EnhanceInfo.bindOwner(player, current);
        }
        applyTemplateToEquipment(current, templateData, aux.trimMaterial());
        setSlotItem(player, equipmentSlot, current);
        refreshPlayer(player);
        player.playSound(player.getLocation(), Sound.BLOCK_SMITHING_TABLE_USE, SoundCategory.PLAYERS, 1.0f, 1.1f);
        player.sendMessage(Component.text("형판을 부여했습니다.", NamedTextColor.GREEN));
        returnFromApplyFlow(player, source);
    }

    private static void openCombineMainDialog(Player player) {
        migratePlayerTemplates(player);
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(legacy(
                "§f§l형판 합성은 같은 레벨 형판끼리만 할 수 있습니다.\n"
                        + "§7합성 결과로 메인 형판의 무늬가 유지됩니다.\n\n"
                        + "§f§l메인 형판을 골라주세요."),
                520));
        addSlotSelectionBodies(body, player, findTemplateSlots(player), slot -> openCombineMaterialDialog(player, slot),
                "합성 가능한 형판이 없습니다.");
        showDialog(player, "형판 합성", body, List.of(backToNpcButton(), closeButton()), 2);
    }

    private static void openCombineMaterialDialog(Player player, int mainSlot) {
        migratePlayerTemplates(player);
        TemplateData main = readTemplateData(getSlotItem(player, mainSlot));
        if (main == null)
            return;
        List<SlotItem> candidates = findTemplateSlots(player).stream()
                .filter(si -> si.slot() != mainSlot)
                .filter(si -> {
                    TemplateData data = readTemplateData(si.item());
                    return data != null && data.level() == main.level();
                })
                .toList();

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(legacy(
                "§f§l형판 합성은 같은 레벨 형판끼리만 할 수 있습니다.\n"
                        + "§7합성 결과로 메인 형판의 무늬가 유지됩니다.\n\n"
                        + "§f§l재료가 될 형판을 골라주세요.\n"
                        + "§c§l해당 형판 무늬는 사라집니다."),
                520));
        addSlotSelectionBodies(body, player, candidates, slot -> openCombineConfirmDialog(player, mainSlot, slot),
                "같은 레벨의 재료 형판이 없습니다.");
        showDialog(player, "형판 합성", body, List.of(backToNpcButton(), closeButton()), 2);
    }

    private static void openCombineConfirmDialog(Player player, int mainSlot, int materialSlot) {
        migratePlayerTemplates(player);
        ItemStack mainItem = getSlotItem(player, mainSlot);
        ItemStack materialItem = getSlotItem(player, materialSlot);
        TemplateData main = readTemplateData(mainItem);
        TemplateData material = readTemplateData(materialItem);
        if (main == null || material == null || main.level() != material.level() || mainSlot == materialSlot)
            return;

        int min = Math.max(1, main.level() - 1);
        int max = Math.min(MAX_LEVEL, main.level() + 1);
        long price = main.level() * GOLD_PER_LEVEL;
        Chance chance = Chance.of(main.level());

        ItemStack resultPreview = createTemplateItem(new TemplateData(main.type(), main.level(), randomStat()));
        ItemMeta meta = resultPreview.getItemMeta();
        if (meta != null) {
            meta.lore(List.of(
                    Component.text("Lv." + min + "~" + max, NamedTextColor.LIGHT_PURPLE).decorate(TextDecoration.BOLD),
                    Component.text("랜덤 스탯 부여", NamedTextColor.GRAY)));
            resultPreview.setItemMeta(meta);
        }

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(guideText("합성 결과로 메인 형판의 무늬가 유지됩니다."), 520));
        body.add(itemBody(templatePreview(mainItem)));
        body.add(DialogBody.plainMessage(Component.text("+", NamedTextColor.GRAY), 520));
        body.add(itemBody(templatePreview(materialItem)));
        body.add(DialogBody.plainMessage(Component.text("↓", NamedTextColor.GRAY), 520));
        body.add(itemBody(resultPreview));
        body.add(DialogBody.plainMessage(legacy(
                "\n§7레벨 상승 확률: §a" + chance.up + "%\n"
                        + "§7레벨 유지 확률: §f" + chance.keep + "%\n"
                        + "§7레벨 하락 확률: §c" + chance.down + "%\n"
                        + "§7합성비용: §f" + formatComma(price) + "§e💰"),
                520));

        ActionButton combine = ActionButton.builder(legacy("§b§l합성하기§7[-§f" + formatComma(price) + "§e💰§7]"))
                .width(140)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    aud.closeDialog();
                    if (aud instanceof Player p)
                        Bukkit.getScheduler().runTask(plugin, () -> doCombine(p, mainSlot, materialSlot));
                })))
                .build();
        showDialog(player, "형판 합성 확인", body, List.of(combine, cancelToNpcButton()), 2);
    }

    private static void doCombine(Player player, int mainSlot, int materialSlot) {
        migratePlayerTemplates(player);
        ItemStack mainItem = getSlotItem(player, mainSlot);
        ItemStack materialItem = getSlotItem(player, materialSlot);
        TemplateData main = readTemplateData(mainItem);
        TemplateData material = readTemplateData(materialItem);
        if (main == null || material == null || main.level() != material.level() || mainSlot == materialSlot)
            return;

        long price = main.level() * GOLD_PER_LEVEL;
        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        if (pim == null || pim.getMoney(player) < price || !pim.takeMoney(player, price)) {
            player.sendMessage(Component.text("골드가 부족합니다.", NamedTextColor.RED));
            return;
        }

        ItemStack liveMain = getSlotItem(player, mainSlot);
        if (!sameTemplate(liveMain, main)) {
            pim.addMoney(player, price);
            player.sendMessage(Component.text("메인 형판을 찾을 수 없습니다.", NamedTextColor.RED));
            return;
        }

        int nextLevel = rollCombineLevel(main.level());
        TemplateData result = new TemplateData(main.type(), nextLevel, randomStat());
        ItemStack resultItem = createTemplateItem(result);

        if (!consumeOne(player, materialSlot, material)) {
            pim.addMoney(player, price);
            player.sendMessage(Component.text("재료 형판을 찾을 수 없습니다.", NamedTextColor.RED));
            return;
        }
        if (liveMain.getAmount() <= 1) {
            setSlotItem(player, mainSlot, resultItem);
        } else {
            liveMain.setAmount(liveMain.getAmount() - 1);
            setSlotItem(player, mainSlot, liveMain);
            Map<Integer, ItemStack> left = player.getInventory().addItem(resultItem);
            if (!left.isEmpty()) {
                player.getWorld().dropItemNaturally(player.getLocation(), resultItem);
                player.sendMessage(Component.text("인벤토리가 부족해 합성 결과가 바닥에 떨어졌습니다.", NamedTextColor.YELLOW));
            }
        }

        sendCombineResult(player, main.level(), result);
        playCombineResultEffects(player, main.level(), nextLevel);
        openNpcMenu(player);
    }

    private static void openExtractSelectDialog(Player player) {
        migratePlayerTemplates(player);
        List<SlotItem> items = findEquipmentSlots(player, true);
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(guideText("형판이 부여된 장비를 선택해주세요."), 520));
        addSlotSelectionBodies(body, player, items, slot -> openExtractConfirmDialog(player, slot),
                "형판이 부여된 장비가 없습니다.");
        showDialog(player, "장비 형판 추출", body, List.of(backToNpcButton(), closeButton()), 2);
    }

    private static void openExtractConfirmDialog(Player player, int equipmentSlot) {
        ItemStack equipment = getSlotItem(player, equipmentSlot);
        TemplateData data = readEquipmentTemplate(equipment);
        if (!isEnhanceArmor(equipment) || data == null)
            return;
        if (!canModifyOwnedEquipment(player, equipment))
            return;
        long price = data.level() * GOLD_PER_LEVEL;
        ItemStack clean = equipment.clone();
        clearEquipmentTemplate(clean);
        ItemStack template = createTemplateItem(data);

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(guideText("추출 결과"), 520));
        body.add(itemBody(clean));
        body.add(itemBody(template));
        body.add(DialogBody.plainMessage(legacy("§7추출비용: §f" + formatComma(price) + "§e💰"), 520));

        ActionButton extract = ActionButton.builder(legacy("§e§l추출하기§7[-§f" + formatComma(price) + "§e💰§7]"))
                .width(140)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player p)
                        Bukkit.getScheduler().runTask(plugin, () -> doExtract(p, equipmentSlot));
                })))
                .build();
        showDialog(player, "장비 형판 추출", body, List.of(extract, cancelToNpcButton()), 2);
    }

    private static void doExtract(Player player, int equipmentSlot) {
        ItemStack equipment = getSlotItem(player, equipmentSlot);
        TemplateData data = readEquipmentTemplate(equipment);
        if (!isEnhanceArmor(equipment) || data == null)
            return;
        if (!canModifyOwnedEquipment(player, equipment))
            return;
        ItemStack template = createTemplateItem(data);
        if (!canFit(player, template)) {
            player.closeDialog();
            player.sendMessage(Component.text("인벤토리가 부족합니다.", NamedTextColor.RED));
            return;
        }

        long price = data.level() * GOLD_PER_LEVEL;
        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        if (pim == null || pim.getMoney(player) < price || !pim.takeMoney(player, price)) {
            player.sendMessage(Component.text("골드가 부족합니다.", NamedTextColor.RED));
            return;
        }

        clearEquipmentTemplate(equipment);
        setSlotItem(player, equipmentSlot, equipment);
        player.getInventory().addItem(template);
        refreshPlayer(player);
        player.playSound(player.getLocation(), Sound.BLOCK_SMITHING_TABLE_USE, SoundCategory.PLAYERS, 1.0f, 0.8f);
        player.sendMessage(Component.text("장비에서 형판을 추출했습니다.", NamedTextColor.GREEN));
        openNpcMenu(player);
    }

    private static void openColorChangeSelectDialog(Player player) {
        migratePlayerTemplates(player);
        List<SlotItem> items = findEquipmentSlots(player, true);
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(guideText("보조 재료 색을 바꿀 장비를 선택해주세요."), 520));
        addSlotSelectionBodies(body, player, items, slot -> openColorChangeMaterialDialog(player, slot),
                "형판이 부여된 장비가 없습니다.");
        showDialog(player, "형판 보조 재료 바꾸기", body, List.of(backToNpcButton(), closeButton()), 2);
    }

    private static void openColorChangeMaterialDialog(Player player, int equipmentSlot) {
        ItemStack equipment = getSlotItem(player, equipmentSlot);
        TemplateData data = readEquipmentTemplate(equipment);

        if (!isEnhanceArmor(equipment) || data == null)
            return;
        if (!canModifyOwnedEquipment(player, equipment))
            return;

        List<AuxMaterial> available = availableAuxMaterials(player);
        List<DialogBody> body = new ArrayList<>();

        body.add(itemBody(equipment.clone()));
        body.add(DialogBody.plainMessage(
                guideText("새 보조 재료 색을 선택해주세요."),
                520));
        body.add(DialogBody.plainMessage(
                Component.text(
                        "무늬, 레벨, 스탯은 그대로 유지됩니다.",
                        NamedTextColor.GRAY),
                520));

        if (available.isEmpty()) {
            body.add(DialogBody.plainMessage(missingAuxMaterialsText(), 520));
            showDialog(
                    player,
                    "형판 보조 재료 바꾸기",
                    body,
                    List.of(backToNpcButton(), closeButton()),
                    2);
            return;
        }

        for (AuxMaterial aux : available) {
            Component selectLine = Component.text("[선택하기] ", NamedTextColor.GREEN)
                    .decorate(TextDecoration.BOLD)
                    .append(aux.sprite())
                    .append(Component.text(" " + aux.ko, NamedTextColor.WHITE))
                    .hoverEvent(HoverEvent.showText(
                            Component.text(
                                    aux.ko + " 색으로 변경",
                                    NamedTextColor.GRAY)))
                    .clickEvent(ClickEvent.callback(aud -> {
                        if (aud instanceof Player p && p.getUniqueId().equals(player.getUniqueId())) {
                            Bukkit.getScheduler().runTask(
                                    plugin,
                                    () -> doChangeTrimMaterial(
                                            p,
                                            equipmentSlot,
                                            aux));
                        }
                    }));

            body.add(DialogBody.plainMessage(selectLine, 520));
        }

        showDialog(
                player,
                "형판 보조 재료 바꾸기",
                body,
                List.of(backToNpcButton(), closeButton()),
                2);
    }

    private static void doChangeTrimMaterial(Player player, int equipmentSlot, AuxMaterial aux) {
        ItemStack equipment = getSlotItem(player, equipmentSlot);
        TemplateData data = readEquipmentTemplate(equipment);
        if (!isEnhanceArmor(equipment) || data == null)
            return;
        if (!canModifyOwnedEquipment(player, equipment))
            return;
        if (!hasItem(player, aux.material(), 1)) {
            player.sendMessage(Component.text("보조 재료가 부족합니다.", NamedTextColor.RED));
            return;
        }

        if (!consumeMaterial(player, aux.material(), 1)) {
            player.sendMessage(Component.text("보조 재료가 부족합니다.", NamedTextColor.RED));
            return;
        }

        changeEquipmentTrimMaterial(equipment, data, aux.trimMaterial());
        setSlotItem(player, equipmentSlot, equipment);
        refreshPlayer(player);
        player.playSound(player.getLocation(), Sound.BLOCK_SMITHING_TABLE_USE, SoundCategory.PLAYERS, 1.0f, 1.2f);
        player.sendMessage(Component.text("형판 보조 재료 색을 변경했습니다.", NamedTextColor.GREEN));
        openNpcMenu(player);
    }

    private static void openSmithingTableInventory(Player player) {
        migratePlayerTemplates(player);
        TemplateEquipmentHolder holder = new TemplateEquipmentHolder();
        Inventory inv = Bukkit.createInventory(holder, 27, Component.text("먼저 강화할 장비를 우클릭해주세요"));
        holder.inventory = inv;

        int index = 0;
        for (SlotItem slotItem : findEquipmentSlots(player, false)) {
            if (index >= inv.getSize())
                break;
            inv.setItem(index, slotItem.item().clone());
            holder.sourceSlots.put(index, slotItem.slot());
            index++;
        }
        player.openInventory(inv);
    }

    private static Component clickableSlotList(Player player, List<SlotItem> items, SlotClick click, String emptyText) {
        if (items == null || items.isEmpty()) {
            return Component.text(emptyText, NamedTextColor.RED);
        }

        Component out = Component.empty();
        for (SlotItem slotItem : items) {
            ItemStack item = slotItem.item();
            if (!out.equals(Component.empty()))
                out = out.append(Component.newline());
            Component line = itemIcon(item)
                    .append(Component.text(" "))
                    .append(itemDisplayName(item))
                    .append(templateSummary(item))
                    .hoverEvent(HoverEvent.showText(itemTooltip(item)))
                    .clickEvent(ClickEvent.callback(aud -> {
                        if (aud instanceof Player p && p.getUniqueId().equals(player.getUniqueId())) {
                            Bukkit.getScheduler().runTask(plugin, () -> click.run(slotItem.slot()));
                        }
                    }));
            out = out.append(line);
        }
        return out;
    }

    private static void addSlotSelectionBodies(
            List<DialogBody> body,
            Player player,
            List<SlotItem> items,
            SlotClick click,
            String emptyText) {

        if (items == null || items.isEmpty()) {
            body.add(DialogBody.plainMessage(
                    Component.text(emptyText, NamedTextColor.RED)
                            .decorate(TextDecoration.BOLD),
                    520));
            return;
        }

        for (SlotItem slotItem : items) {
            ItemStack item = slotItem.item();

            body.add(itemBody(item.clone()));

            Component selectLine = Component.text("[선택하기] ", NamedTextColor.GREEN)
                    .decorate(TextDecoration.BOLD)
                    .append(itemDisplayName(item))
                    .append(templateSummary(item))
                    .append(Component.newline())
                    .hoverEvent(HoverEvent.showText(itemTooltip(item)))
                    .clickEvent(ClickEvent.callback(aud -> {
                        if (aud instanceof Player p
                                && p.getUniqueId().equals(player.getUniqueId())) {
                            Bukkit.getScheduler().runTask(
                                    plugin,
                                    () -> click.run(slotItem.slot()));
                        }
                    }));

            body.add(DialogBody.plainMessage(selectLine, 520));
        }
    }

    private static Component templateSummary(ItemStack item) {
        TemplateData data = readTemplateData(item);
        if (data == null)
            data = readEquipmentTemplate(item);
        if (data == null)
            return Component.empty();
        return Component.text("  Lv." + data.level() + " ", NamedTextColor.LIGHT_PURPLE)
                .append(Component.text(data.stat().ko + " +" + statValueText(data.stat(),
                        templateStatValue(data.stat(), data.level())), NamedTextColor.GREEN));
    }

    private static List<SlotItem> findEquipmentSlots(Player player, boolean onlyWithTemplate) {
        List<SlotItem> out = new ArrayList<>();
        PlayerInventory inv = player.getInventory();
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (!isEnhanceArmor(item))
                continue;
            if (EnhanceInfo.hasOwnerTag(item) && !EnhanceInfo.isOwnedBy(item, player.getUniqueId()))
                continue;
            if (onlyWithTemplate && readEquipmentTemplate(item) == null)
                continue;
            out.add(new SlotItem(i, item.clone()));
        }
        out.sort(Comparator.comparingInt(SlotItem::slot));
        return out;
    }

    private static List<SlotItem> findTemplateSlots(Player player) {
        List<SlotItem> out = new ArrayList<>();
        PlayerInventory inv = player.getInventory();
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (readTemplateData(item) == null)
                continue;
            out.add(new SlotItem(i, item.clone()));
        }
        out.sort(Comparator.comparingInt(SlotItem::slot));
        return out;
    }

    private static boolean migrateTemplateItem(ItemStack item) {
        return assignTemplateIfNeeded(item,
                TemplateSource.fromTemplateType(TemplateType.fromMaterial(item == null ? null : item.getType())));
    }

    private static boolean migrateInventoryContents(Inventory inventory) {
        if (inventory == null)
            return false;
        boolean changed = false;
        for (ItemStack item : inventory.getContents()) {
            changed |= migrateTemplateItem(item);
        }
        return changed;
    }

    private static boolean assignTemplateIfNeeded(ItemStack item, TemplateSource source) {
        TemplateType type = TemplateType.fromMaterial(item == null ? null : item.getType());
        if (type == null)
            return false;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return false;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        Integer level = pdc.get(templateLevelKey, PersistentDataType.INTEGER);
        String statId = pdc.get(templateStatKey, PersistentDataType.STRING);
        boolean changed = false;

        if (level == null || level < 1 || level > MAX_LEVEL) {
            level = rollInitialLevel(source == null ? TemplateSource.NORMAL : source);
            pdc.set(templateLevelKey, PersistentDataType.INTEGER, level);
            changed = true;
        }

        SpecialEnchant.EStat stat = statById(statId);
        if (stat == null) {
            stat = randomStat();
            pdc.set(templateStatKey, PersistentDataType.STRING, stat.id);
            changed = true;
        }

        if (changed) {
            item.setItemMeta(meta);
            refreshTemplateLore(item);
        }
        return changed;
    }

    private static void refreshTemplateLore(ItemStack item) {
        TemplateData data = readTemplateData(item);
        if (data == null)
            return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;
        meta.lore(List.of(
                templateLevelLore(data.level()),
                Component.text(data.stat().ko + ": ", NamedTextColor.GRAY)
                        .append(Component.text("+" + statValueText(data.stat(),
                                templateStatValue(data.stat(), data.level())), NamedTextColor.GREEN)
                                .decorate(TextDecoration.BOLD))));
        item.setItemMeta(meta);
    }

    private static Component templateLevelLore(int level) {
        return Component.text("[", NamedTextColor.GRAY)
                .append(Component.text("Lv.", NamedTextColor.LIGHT_PURPLE))
                .append(Component.text(String.valueOf(level), NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                .append(Component.text(" 형판", NamedTextColor.WHITE))
                .append(Component.text("]", NamedTextColor.GRAY));
    }

    private static ItemStack createTemplateItem(TemplateData data) {
        ItemStack item = new ItemStack(data.type().material());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            PersistentDataContainer pdc = meta.getPersistentDataContainer();
            pdc.set(templateLevelKey, PersistentDataType.INTEGER, data.level());
            pdc.set(templateStatKey, PersistentDataType.STRING, data.stat().id);
            item.setItemMeta(meta);
        }
        refreshTemplateLore(item);
        return item;
    }

    public static ItemStack createRandomTrailRuinsRuleTemplateItem() {
        TemplateType[] types = TemplateType.values();
        TemplateType type = types[ThreadLocalRandom.current().nextInt(types.length)];
        return createTemplateItem(new TemplateData(type, rollInitialLevel(TemplateSource.TRAIL_RUINS), randomStat()));
    }

    private static ItemStack templatePreview(ItemStack item) {
        ItemStack clone = item.clone();
        clone.setAmount(1);
        refreshTemplateLore(clone);
        return clone;
    }

    private static TemplateData readTemplateData(ItemStack item) {
        TemplateType type = TemplateType.fromMaterial(item == null ? null : item.getType());
        if (type == null)
            return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return null;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        Integer level = pdc.get(templateLevelKey, PersistentDataType.INTEGER);
        SpecialEnchant.EStat stat = statById(pdc.get(templateStatKey, PersistentDataType.STRING));
        if (level == null || level < 1 || level > MAX_LEVEL || stat == null)
            return null;
        return new TemplateData(type, level, stat);
    }

    private static TemplateData readEquipmentTemplate(ItemStack item) {
        if (equipmentTemplateKey == null || equipmentTemplateLevelKey == null || equipmentTemplateStatKey == null)
            return null;
        if (item == null || item.getType().isAir())
            return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return null;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        TemplateType type = TemplateType.fromMaterialName(pdc.get(equipmentTemplateKey, PersistentDataType.STRING));
        Integer level = pdc.get(equipmentTemplateLevelKey, PersistentDataType.INTEGER);
        SpecialEnchant.EStat stat = statById(pdc.get(equipmentTemplateStatKey, PersistentDataType.STRING));
        if (type == null || level == null || level < 1 || level > MAX_LEVEL || stat == null)
            return null;
        return new TemplateData(type, level, stat);
    }

    private static void applyTemplateToEquipment(ItemStack equipment, TemplateData data, TrimMaterial material) {
        ItemMeta meta = equipment.getItemMeta();
        if (!(meta instanceof ArmorMeta armorMeta))
            return;
        PersistentDataContainer pdc = armorMeta.getPersistentDataContainer();
        pdc.set(equipmentTemplateKey, PersistentDataType.STRING, data.type().material().name());
        pdc.set(equipmentTemplateLevelKey, PersistentDataType.INTEGER, data.level());
        pdc.set(equipmentTemplateStatKey, PersistentDataType.STRING, data.stat().id);
        armorMeta.setTrim(new ArmorTrim(material, data.type().pattern()));
        equipment.setItemMeta(armorMeta);
        recomputeEquipmentLore(equipment);
    }

    private static void changeEquipmentTrimMaterial(ItemStack equipment, TemplateData data, TrimMaterial material) {
        ItemMeta meta = equipment.getItemMeta();
        if (!(meta instanceof ArmorMeta armorMeta))
            return;
        armorMeta.setTrim(new ArmorTrim(material, data.type().pattern()));
        equipment.setItemMeta(armorMeta);
        recomputeEquipmentLore(equipment);
    }

    private static void clearEquipmentTemplate(ItemStack equipment) {
        ItemMeta meta = equipment.getItemMeta();
        if (!(meta instanceof ArmorMeta armorMeta))
            return;
        PersistentDataContainer pdc = armorMeta.getPersistentDataContainer();
        pdc.remove(equipmentTemplateKey);
        pdc.remove(equipmentTemplateLevelKey);
        pdc.remove(equipmentTemplateStatKey);
        armorMeta.setTrim(null);
        equipment.setItemMeta(armorMeta);
        recomputeEquipmentLore(equipment);
    }

    private static void recomputeEquipmentLore(ItemStack equipment) {
        EnhanceInfo.Profile profile = EnhanceInfo.match(equipment);
        if (profile != null) {
            EnhanceInfo.recomputeTotalAndLore(equipment, profile);
        }
    }

    private static boolean isEnhanceArmor(ItemStack item) {
        EnhanceInfo.Profile profile = EnhanceInfo.match(item);
        return profile != null && EnhanceInfo.isArmorProfile(profile);
    }

    private static double templateStatValue(SpecialEnchant.EStat stat, int templateLevel) {
        int clamped = Math.max(1, Math.min(MAX_LEVEL, templateLevel));
        return SpecialEnchant.calcEnergyStatValue(stat, clamped, 3) * templateMultiplier(clamped);
    }

    private static double templateMultiplier(int level) {
        if (level >= 6)
            return 4.0;
        if (level >= 4)
            return 3.0;
        if (level >= 2)
            return 2.0;
        return 1.0;
    }

    private static String statValueText(SpecialEnchant.EStat stat, double value) {
        return SpecialEnchant.formatStatValueText(stat, value) + (stat.percent ? "%" : "");
    }

    private static SpecialEnchant.EStat randomStat() {
        SpecialEnchant.EStat[] values = SpecialEnchant.EStat.values();
        return values[ThreadLocalRandom.current().nextInt(values.length)];
    }

    private static SpecialEnchant.EStat statById(String id) {
        if (id == null || id.isBlank())
            return null;
        for (SpecialEnchant.EStat stat : SpecialEnchant.EStat.values()) {
            if (stat.id.equalsIgnoreCase(id))
                return stat;
        }
        return null;
    }

    private static int rollInitialLevel(TemplateSource source) {
        int roll = ThreadLocalRandom.current().nextInt(100_000);
        return switch (source) {
            case TRAIL_RUINS -> roll < 70_000 ? 1 : (roll < 99_000 ? 2 : 3);
            case TIDE -> roll < 90_000 ? 1 : 2;
            case NORMAL -> {
                if (roll < 95_000)
                    yield 1;
                yield 2;
            }
        };
    }

    private static int rollCombineLevel(int current) {
        Chance chance = Chance.of(current);
        int roll = ThreadLocalRandom.current().nextInt(100);
        if (roll < chance.up)
            return Math.min(MAX_LEVEL, current + 1);
        if (roll < chance.up + chance.keep)
            return current;
        return Math.max(1, current - 1);
    }

    private static void sendCombineResult(Player player, int beforeLevel, TemplateData result) {
        String outcome = result.level() > beforeLevel ? "상승" : (result.level() < beforeLevel ? "하락" : "유지");
        NamedTextColor outcomeColor = result.level() > beforeLevel
                ? NamedTextColor.AQUA
                : (result.level() < beforeLevel ? NamedTextColor.RED : NamedTextColor.GREEN);
        double value = templateStatValue(result.stat(), result.level());
        player.sendMessage(Component.text("형판 합성 결과: ", NamedTextColor.GRAY)
                .append(Component.text(outcome, outcomeColor).decorate(TextDecoration.BOLD))
                .append(Component.text("  Lv." + beforeLevel + " → Lv.", NamedTextColor.WHITE))
                .append(Component.text(String.valueOf(result.level()), NamedTextColor.YELLOW)
                        .decorate(TextDecoration.BOLD))
                .append(Component.text("  " + result.stat().ko + ": +", NamedTextColor.GRAY))
                .append(Component.text(statValueText(result.stat(), value), NamedTextColor.GREEN)
                        .decorate(TextDecoration.BOLD)));
    }

    private static void playCombineResultEffects(Player player, int beforeLevel, int afterLevel) {
        World world = player.getWorld();

        if (afterLevel > beforeLevel) {
            playCombineUpgradeEffects(player, beforeLevel);
            return;
        }

        if (afterLevel < beforeLevel) {
            world.playSound(
                    player.getLocation(),
                    Sound.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR,
                    SoundCategory.PLAYERS,
                    1.0f,
                    0.5f);
            return;
        }

        // 유지: 경험치 띵 소리 대신 짧은 틱 소리
        player.playSound(
                player.getLocation(),
                Sound.BLOCK_ANVIL_LAND,
                SoundCategory.PLAYERS,
                0.7f,
                1.8f);
    }

    private static void playCombineUpgradeEffects(Player player, int fromLevel) {
        World world = player.getWorld();

        Location center = player.getEyeLocation()
                .add(player.getEyeLocation().getDirection().normalize().multiply(0.55));

        int clamped = Math.max(1, Math.min(5, fromLevel));

        // 레벨에 따라 입자 수와 폭발 반경만 자연스럽게 증가
        int count = 28 + clamped * 14;
        double speed = 0.10 + clamped * 0.055;
        int life = 7 + clamped / 2;

        world.playSound(
                player.getLocation(),
                Sound.UI_TOAST_CHALLENGE_COMPLETE,
                SoundCategory.PLAYERS,
                1.0f,
                1.15f);

        world.playSound(
                player.getLocation(),
                Sound.ENTITY_PLAYER_LEVELUP,
                SoundCategory.PLAYERS,
                1.0f,
                1.6f);

        world.playSound(
                player.getLocation(),
                Sound.ITEM_TOTEM_USE,
                SoundCategory.PLAYERS,
                0.7f,
                1.35f);

        Color[] palette = upgradePalette(clamped);

        Particle.DustOptions core = new Particle.DustOptions(
                palette[palette.length - 1],
                1.4f);

        // 폭발 순간 중앙 섬광
        world.spawnParticle(
                Particle.DUST,
                center,
                8 + clamped * 2,
                0.07,
                0.07,
                0.07,
                0.0,
                core,
                true);

        List<TemplateBurstTrail> trails = new ArrayList<>(count);
        ThreadLocalRandom random = ThreadLocalRandom.current();

        for (int i = 0; i < count; i++) {
            Color color = weightedUpgradeColor(palette);

            float particleSize = (float) random.nextDouble(
                    0.85 + clamped * 0.04,
                    1.05 + clamped * 0.07);

            Particle.DustOptions dust = new Particle.DustOptions(
                    color,
                    particleSize);

            // 구 표면 전체로 균등하게 발사
            Vector direction = randomUnitVector();

            // 폭죽은 입자 속도가 서로 비슷해야 둥근 형태가 나옴
            double velocity = speed * random.nextDouble(0.88, 1.12);

            // 중심에서 바로 출발하되 완전히 한 점에 겹치지는 않게 아주 조금 이동
            Location spawn = center.clone()
                    .add(direction.clone().multiply(random.nextDouble(0.01, 0.04)));

            trails.add(new TemplateBurstTrail(
                    spawn,
                    direction.multiply(velocity),
                    life + random.nextInt(0, 3),
                    dust));
        }

        new BukkitRunnable() {
            @Override
            public void run() {
                if (trails.isEmpty()) {
                    cancel();
                    return;
                }

                tickTemplateBurstTrails(world, trails);
                trails.removeIf(trail -> trail.life <= 0);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private static void tickTemplateBurstTrails(
            World world,
            List<TemplateBurstTrail> trails) {
        for (TemplateBurstTrail trail : trails) {
            if (trail.life <= 0)
                continue;

            trail.previousPosition = trail.position.clone();
            trail.position.add(trail.velocity);

            /*
             * 처음에는 직선으로 확 퍼지고,
             * 끝부분부터만 아주 약하게 아래로 떨어지게 한다.
             */
            // 공기 저항
            trail.velocity.multiply(0.98);

            // 폭발 직후부터 약한 중력 적용
            double gravity = trail.age < 3 ? 0.006 : 0.014;
            trail.velocity.setY(trail.velocity.getY() - gravity);
            Vector segment = trail.position.toVector()
                    .subtract(trail.previousPosition.toVector());

            /*
             * 기존처럼 0.10 간격으로 선 전체를 채우지 않는다.
             * 처음 3틱만 두 점, 이후에는 한 점만 생성해서
             * 나뭇가지가 아니라 폭죽 잔광처럼 보이게 한다.
             */
            int points = trail.age < 3 ? 2 : 1;

            for (int i = 1; i <= points; i++) {
                double progress = (double) i / points;

                Location draw = trail.previousPosition.clone()
                        .add(segment.clone().multiply(progress));

                world.spawnParticle(
                        Particle.DUST,
                        draw,
                        1,
                        0.0,
                        0.0,
                        0.0,
                        0.0,
                        trail.dust,
                        true);
            }

            trail.age++;
            trail.life--;
        }
    }

    private static final class TemplateBurstTrail {
        private Location previousPosition;
        private final Location position;
        private final Vector velocity;
        private int life;
        private int age;
        private final Particle.DustOptions dust;

        private TemplateBurstTrail(
                Location start,
                Vector velocity,
                int life,
                Particle.DustOptions dust) {
            this.previousPosition = start.clone();
            this.position = start.clone();
            this.velocity = velocity.clone();
            this.life = life;
            this.age = 0;
            this.dust = dust;
        }
    }

    private static Color[] upgradePalette(int fromLevel) {
        return switch (fromLevel) {
            case 1 -> new Color[] { Color.WHITE };
            case 2 -> new Color[] { Color.WHITE, Color.YELLOW };
            case 3 -> new Color[] { Color.WHITE, Color.YELLOW, Color.AQUA };
            case 4 -> new Color[] { Color.AQUA, Color.LIME };
            default -> new Color[] { Color.PURPLE, Color.RED };
        };
    }

    private static Color weightedUpgradeColor(Color[] palette) {
        if (palette.length <= 1)
            return palette[0];
        ThreadLocalRandom random = ThreadLocalRandom.current();
        if (random.nextDouble() < 0.70)
            return palette[palette.length - 1];
        return palette[random.nextInt(palette.length - 1)];
    }

    private static Vector randomUnitVector() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double theta = random.nextDouble(0.0, Math.PI * 2.0);
        double z = random.nextDouble(-1.0, 1.0);
        double horizontal = Math.sqrt(Math.max(0.0, 1.0 - z * z));
        return new Vector(Math.cos(theta) * horizontal, z, Math.sin(theta) * horizontal).normalize();
    }

    private static void addStat(BasicStats to, SpecialEnchant.EStat stat, double value) {
        switch (stat) {
            case attack -> to.setAttack(to.getAttack() + value);
            case attackPercent -> to.setAttackPercent(to.getAttackPercent() + value);
            case critChance -> to.setCritChance(to.getCritChance() + value);
            case critDamage -> to.setCritDamage(to.getCritDamage() + value);
            case minDamage -> to.setMinDamage(to.getMinDamage() + value);
            case maxDamage -> to.setMaxDamage(to.getMaxDamage() + value);
            case moveSpeed -> to.setMoveSpeed(to.getMoveSpeed() + value);
            case attackSpeed -> to.setAttackSpeed(to.getAttackSpeed() + value);
            case maxHealth -> to.setMaxHealth(to.getMaxHealth() + value);
            case defense -> to.setDefense(to.getDefense() + value);
            case hpRegen -> to.setHpRegen(to.getHpRegen() + value);
            case maxMana -> to.setMaxMana(to.getMaxMana() + value);
            case manaRegen -> to.setManaRegen(to.getManaRegen() + value);
            case expGain -> to.setExpGain(to.getExpGain() + value);
            case extraOreChance -> to.setExtraOreChance(to.getExtraOreChance() + value);
            case extraOreAmountRange -> to.setExtraOreAmountRange(to.getExtraOreAmountRange() + value);
            case accuracy -> to.setAccuracy(to.getAccuracy() + value);
            case evasion -> to.setEvasion(to.getEvasion() + value);
            case normalMonsterDamage -> to.setNormalMonsterDamage(to.getNormalMonsterDamage() + value);
            case bossMonsterDamage -> to.setBossMonsterDamage(to.getBossMonsterDamage() + value);
            case basicAttackDamage -> to.setBasicAttackDamage(to.getBasicAttackDamage() + value);
            case skillAttackDamage -> to.setSkillAttackDamage(to.getSkillAttackDamage() + value);
        }
    }

    private static List<AuxMaterial> availableAuxMaterials(Player player) {
        return Arrays.stream(AuxMaterial.values())
                .filter(aux -> hasItem(player, aux.material(), 1))
                .toList();
    }

    private static boolean hasItem(Player player, Material material, int amount) {
        int count = 0;
        for (ItemStack item : player.getInventory().getContents()) {
            if (item != null && item.getType() == material)
                count += item.getAmount();
            if (count >= amount)
                return true;
        }
        return false;
    }

    private static boolean consumeMaterial(Player player, Material material, int amount) {
        int remain = amount;
        PlayerInventory inv = player.getInventory();
        ItemStack[] contents = inv.getContents();
        for (int i = 0; i < contents.length && remain > 0; i++) {
            ItemStack item = inv.getItem(i);
            if (item == null || item.getType() != material)
                continue;
            int take = Math.min(remain, item.getAmount());
            item.setAmount(item.getAmount() - take);
            remain -= take;
            inv.setItem(i, item.getAmount() <= 0 ? null : item);
        }
        return remain <= 0;
    }

    private static boolean consumeOne(Player player, int slot, TemplateData expected) {
        ItemStack item = getSlotItem(player, slot);
        if (!sameTemplate(item, expected))
            return false;
        if (item.getAmount() <= 1) {
            setSlotItem(player, slot, null);
        } else {
            item.setAmount(item.getAmount() - 1);
            setSlotItem(player, slot, item);
        }
        return true;
    }

    private static boolean sameTemplate(ItemStack item, TemplateData expected) {
        TemplateData data = readTemplateData(item);
        return data != null && expected != null
                && data.type() == expected.type()
                && data.level() == expected.level()
                && data.stat() == expected.stat();
    }

    private static boolean canFitAfterConsuming(Player player, int consumingSlot, ItemStack item) {
        if (canFit(player, item))
            return true;
        ItemStack consuming = getSlotItem(player, consumingSlot);
        return consuming != null && consuming.getAmount() <= 1;
    }

    private static boolean canFit(Player player, ItemStack item) {
        PlayerInventory inv = player.getInventory();
        for (ItemStack content : inv.getStorageContents()) {
            if (content == null || content.getType().isAir())
                return true;
            if (content.isSimilar(item) && content.getAmount() < content.getMaxStackSize())
                return true;
        }
        return false;
    }

    private static ItemStack getSlotItem(Player player, int slot) {
        if (player == null || slot < 0)
            return null;
        ItemStack[] contents = player.getInventory().getContents();
        if (slot >= contents.length)
            return null;
        return player.getInventory().getItem(slot);
    }

    private static void setSlotItem(Player player, int slot, ItemStack item) {
        if (player == null || slot < 0)
            return;
        if (slot >= player.getInventory().getContents().length)
            return;
        player.getInventory().setItem(slot, item);
    }

    private static long applyCost(int level, boolean hasExisting) {
        long cost = Math.max(1, level) * GOLD_PER_LEVEL;
        return hasExisting ? cost * 2L : cost;
    }

    private static Component missingAuxMaterialsText() {
        Component line = Component.empty();
        for (AuxMaterial aux : AuxMaterial.values()) {
            if (!line.equals(Component.empty()))
                line = line.append(Component.newline());
            line = line.append(aux.sprite()).append(Component.text(" " + aux.ko, NamedTextColor.WHITE));
        }
        return line.append(Component.newline())
                .append(Component.text("위 재료가 없어서 형판 부여를 할 수 없습니다.", NamedTextColor.RED));
    }

    private static void showDialog(Player player, String title, List<DialogBody> body, List<ActionButton> buttons,
            int columns) {
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text(title, NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(buttons, null, Math.max(1, columns))));
        player.showDialog(dialog);
    }

    private static ActionButton applyBackButton(ApplyOpenSource source) {
        return ActionButton.builder(Component.text("이전", NamedTextColor.GRAY))
                .width(80)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player player)
                        Bukkit.getScheduler().runTask(plugin, () -> returnFromApplyFlow(player, source));
                })))
                .build();
    }

    private static ActionButton applyCancelButton(ApplyOpenSource source) {
        return ActionButton.builder(Component.text("취소하기", NamedTextColor.GRAY))
                .width(100)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player player)
                        Bukkit.getScheduler().runTask(plugin, () -> returnFromApplyFlow(player, source));
                })))
                .build();
    }

    private static void returnFromApplyFlow(Player player, ApplyOpenSource source) {
        if (source == ApplyOpenSource.NPC) {
            openNpcMenu(player);
            return;
        }
        player.closeDialog();
    }

    private static ActionButton backToNpcButton() {
        return ActionButton.builder(Component.text("이전", NamedTextColor.GRAY))
                .width(80)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player player)
                        Bukkit.getScheduler().runTask(plugin, () -> openNpcMenu(player));
                })))
                .build();
    }

    private static ActionButton cancelToNpcButton() {
        return ActionButton.builder(Component.text("취소하기", NamedTextColor.GRAY))
                .width(100)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player player)
                        Bukkit.getScheduler().runTask(plugin, () -> openNpcMenu(player));
                })))
                .build();
    }

    private static ActionButton closeButton() {
        return ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .width(80)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();
    }

    private static DialogBody itemBody(ItemStack item) {
        return DialogBody.item(item)
                .showDecorations(true)
                .showTooltip(true)
                .build();
    }

    private static Component guideText(String text) {
        return Component.text(text, NamedTextColor.GOLD).decorate(TextDecoration.BOLD);
    }

    private static Component itemTooltip(ItemStack item) {
        Component out = itemDisplayName(item);
        ItemMeta meta = item == null ? null : item.getItemMeta();
        List<Component> lore = meta == null ? null : meta.lore();
        if (lore != null) {
            for (Component line : lore) {
                out = out.append(Component.newline()).append(line);
            }
        }
        return out;
    }

    private static Component itemDisplayName(ItemStack item) {
        if (item == null || item.getType().isAir())
            return Component.text("없음", NamedTextColor.DARK_GRAY);
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.displayName() != null)
            return meta.displayName();
        return Component.translatable(item.getType().translationKey()).color(NamedTextColor.WHITE);
    }

    private static Component itemIcon(ItemStack item) {
        if (item == null || item.getType().isAir())
            return Component.text("□", NamedTextColor.DARK_GRAY);
        return itemSprite("item/" + item.getType().name().toLowerCase(Locale.ROOT));
    }

    private static Component sprite(TemplateType type) {
        return itemSprite("item/" + type.material().name().toLowerCase(Locale.ROOT));
    }

    private static Component itemSprite(String spritePath) {
        return Component.object(ObjectContents.sprite(
                Key.key("minecraft", "items"),
                Key.key("minecraft", spritePath.toLowerCase(Locale.ROOT)))).color(NamedTextColor.WHITE);
    }

    private static Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text);
    }

    private static String formatComma(long value) {
        return String.format(Locale.KOREA, "%,d", value);
    }

    private static void refreshPlayer(Player player) {
        if (plugin.getPlayerStateManager() != null)
            plugin.getPlayerStateManager().recalcAll(player);
    }

    private enum TemplateSource {
        NORMAL,
        TRAIL_RUINS,
        TIDE;

        static TemplateSource fromTemplateType(TemplateType type) {
            if (type == null)
                return NORMAL;
            if (type.trailRuins())
                return TRAIL_RUINS;
            if (type == TemplateType.TIDE)
                return TIDE;
            return NORMAL;
        }

        static TemplateSource fromLootTable(String key) {
            if (key == null)
                return NORMAL;
            String lower = key.toLowerCase(Locale.ROOT);
            if (lower.contains("trail_ruins") || lower.contains("archaeology/trail"))
                return TRAIL_RUINS;
            if (lower.contains("trial_chambers") || lower.contains("vault"))
                return NORMAL;
            return NORMAL;
        }
    }

    private enum TemplateType {
        SENTRY(Material.SENTRY_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.SENTRY, "보초 갑옷 장식", false),
        VEX(Material.VEX_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.VEX, "벡스 갑옷 장식", false),
        WILD(Material.WILD_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.WILD, "야생 갑옷 장식", false),
        COAST(Material.COAST_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.COAST, "해안 갑옷 장식", false),
        DUNE(Material.DUNE_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.DUNE, "사구 갑옷 장식", false),
        WAYFINDER(Material.WAYFINDER_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.WAYFINDER, "길잡이 갑옷 장식", true),
        RAISER(Material.RAISER_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.RAISER, "사육사 갑옷 장식", true),
        SHAPER(Material.SHAPER_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.SHAPER, "조형가 갑옷 장식", true),
        HOST(Material.HOST_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.HOST, "주인 갑옷 장식", true),
        WARD(Material.WARD_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.WARD, "파수 갑옷 장식", false),
        SILENCE(Material.SILENCE_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.SILENCE, "고요 갑옷 장식", false),
        TIDE(Material.TIDE_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.TIDE, "물결 갑옷 장식", false),
        SNOUT(Material.SNOUT_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.SNOUT, "돼지 코 갑옷 장식", false),
        RIB(Material.RIB_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.RIB, "갈비뼈 갑옷 장식", false),
        EYE(Material.EYE_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.EYE, "눈 갑옷 장식", false),
        SPIRE(Material.SPIRE_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.SPIRE, "첨탑 갑옷 장식", false),
        FLOW(Material.FLOW_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.FLOW, "흐름 갑옷 장식", false),
        BOLT(Material.BOLT_ARMOR_TRIM_SMITHING_TEMPLATE, TrimPattern.BOLT, "나사 갑옷 장식", false);

        private static final Map<Material, TemplateType> BY_MATERIAL = new EnumMap<>(Material.class);

        static {
            for (TemplateType type : values()) {
                BY_MATERIAL.put(type.material, type);
            }
        }

        private final Material material;
        private final TrimPattern pattern;
        private final String ko;
        private final boolean trailRuins;

        TemplateType(Material material, TrimPattern pattern, String ko, boolean trailRuins) {
            this.material = material;
            this.pattern = pattern;
            this.ko = ko;
            this.trailRuins = trailRuins;
        }

        Material material() {
            return material;
        }

        TrimPattern pattern() {
            return pattern;
        }

        boolean trailRuins() {
            return trailRuins;
        }

        static TemplateType fromMaterial(Material material) {
            return material == null ? null : BY_MATERIAL.get(material);
        }

        static TemplateType fromMaterialName(String name) {
            if (name == null || name.isBlank())
                return null;
            try {
                return fromMaterial(Material.valueOf(name));
            } catch (IllegalArgumentException ex) {
                return null;
            }
        }
    }

    private enum AuxMaterial {
        AMETHYST(Material.AMETHYST_SHARD, "자수정 조각", TrimMaterial.AMETHYST),
        COPPER(Material.COPPER_INGOT, "구리 주괴", TrimMaterial.COPPER),
        DIAMOND(Material.DIAMOND, "다이아몬드", TrimMaterial.DIAMOND),
        EMERALD(Material.EMERALD, "에메랄드", TrimMaterial.EMERALD),
        GOLD(Material.GOLD_INGOT, "금 주괴", TrimMaterial.GOLD),
        IRON(Material.IRON_INGOT, "철 주괴", TrimMaterial.IRON),
        LAPIS(Material.LAPIS_LAZULI, "청금석", TrimMaterial.LAPIS),
        QUARTZ(Material.QUARTZ, "네더 석영", TrimMaterial.QUARTZ),
        NETHERITE(Material.NETHERITE_INGOT, "네더라이트 주괴", TrimMaterial.NETHERITE),
        REDSTONE(Material.REDSTONE, "레드스톤 가루", TrimMaterial.REDSTONE),
        RESIN(Material.RESIN_BRICK, "수지 벽돌", TrimMaterial.RESIN);

        private final Material material;
        private final String ko;
        private final TrimMaterial trimMaterial;

        AuxMaterial(Material material, String ko, TrimMaterial trimMaterial) {
            this.material = material;
            this.ko = ko;
            this.trimMaterial = trimMaterial;
        }

        Material material() {
            return material;
        }

        TrimMaterial trimMaterial() {
            return trimMaterial;
        }

        Component sprite() {
            return itemSprite("item/" + material.name().toLowerCase(Locale.ROOT));
        }
    }

    private record TemplateData(TemplateType type, int level, SpecialEnchant.EStat stat) {
    }

    private record SlotItem(int slot, ItemStack item) {
    }

    private record Chance(int up, int keep, int down) {
        static Chance of(int level) {
            return switch (level) {
                case 1 -> new Chance(30, 70, 0);
                case 2 -> new Chance(25, 50, 25);
                case 3 -> new Chance(20, 60, 20);
                case 4 -> new Chance(15, 70, 15);
                case 5 -> new Chance(10, 80, 10);
                default -> new Chance(0, 95, 5);
            };
        }
    }

    @FunctionalInterface
    private interface SlotClick {
        void run(int slot);
    }

    private static final class TemplateEquipmentHolder implements InventoryHolder {
        private final Map<Integer, Integer> sourceSlots = new java.util.HashMap<>();
        private Inventory inventory;

        @Override
        public Inventory getInventory() {
            return Objects.requireNonNull(inventory);
        }
    }

}
