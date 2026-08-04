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
import org.bukkit.ChatColor;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.Damageable;
import org.bukkit.persistence.PersistentDataType;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;

import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class EquipmentRepairNpcListener implements Listener {

    private static final UUID TARGET_NPC_UUID = UUID.fromString("fa8df557-1b0e-43b4-81d3-8529e3053390");
    private static final String TARGET_NPC_NAME_STRIPPED = "[NPC]장비 내구도 수리";

    private final RPG_Server plugin;

    public EquipmentRepairNpcListener(RPG_Server plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onNpcRightClick(PlayerInteractEntityEvent e) {
        if (!isRepairNpc(e.getRightClicked()))
            return;
        if (e.getHand() != EquipmentSlot.HAND)
            return;

        handleRepairNpcClick(e.getPlayer(), e.getRightClicked(), e);

        Player p = e.getPlayer();
        p.clearActiveItem();
    }

    private void handleRepairNpcClick(Player player, Entity clicked, org.bukkit.event.Cancellable e) {
        if (!isRepairNpc(clicked))
            return;

        e.setCancelled(true);
        openRepairDialog(player, clicked);
    }

    private void openRepairDialog(Player player, Entity npc) {
        List<RepairEntry> repairableItems = collectRepairableItems(player);
        long playerMoney = plugin.getPlayerInfoManager().getMoney(player);

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text("보유 골드 ", NamedTextColor.YELLOW)
                .append(Component.text(formatNumber(playerMoney), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(Component.text("💰", NamedTextColor.YELLOW)), 500));
        body.add(DialogBody.plainMessage(Component.text(" "), 500));

        if (repairableItems.isEmpty()) {
            body.add(DialogBody.plainMessage(Component.text("수리 가능한 장비가 없어.", NamedTextColor.GRAY), 500));
        } else {
            for (RepairEntry entry : repairableItems) {
                body.add(DialogBody.item(
                        entry.item().clone(),
                        DialogBody.plainMessage(
                                buildRepairLine(player, npc, entry, playerMoney), 150),
                        true,
                        true,
                        20,
                        20));
            }
        }

        DialogBase base = DialogBase
                .builder(Component.text("장비 내구도 수리", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        ActionButton closeButton = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .width(80)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.notice(closeButton)));

        player.showDialog(dialog);
    }

    private Component buildRepairLine(Player player, Entity npc, RepairEntry entry, long playerMoney) {
        boolean enough = playerMoney >= entry.repairCost();
        NamedTextColor actionColor = enough ? NamedTextColor.GREEN : NamedTextColor.RED;
        Component repairAction = Component.text("[수리하기]", actionColor)
                .decorate(TextDecoration.BOLD)
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;

                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        tryRepair(p, npc, entry);
                        openRepairDialog(p, npc);
                    });
                }));

        return Component.text("수리비용 ", NamedTextColor.GOLD)
                .append(Component.text(formatNumber(entry.repairCost()), NamedTextColor.AQUA)
                        .decorate(TextDecoration.BOLD))
                .append(Component.text("§e💰"))
                .append(Component.text("  ", NamedTextColor.WHITE))
                .append(repairAction);
    }

    private List<RepairEntry> collectRepairableItems(Player player) {
        List<RepairEntry> result = new ArrayList<>();
        PlayerInventory inv = player.getInventory();

        ItemStack[] storage = inv.getStorageContents();
        for (int i = 0; i < storage.length; i++) {
            addRepairEntry(result, RepairSlotType.STORAGE, i, storage[i]);
        }

        addRepairEntry(result, RepairSlotType.HELMET, -1, inv.getHelmet());
        addRepairEntry(result, RepairSlotType.CHESTPLATE, -1, inv.getChestplate());
        addRepairEntry(result, RepairSlotType.LEGGINGS, -1, inv.getLeggings());
        addRepairEntry(result, RepairSlotType.BOOTS, -1, inv.getBoots());
        addRepairEntry(result, RepairSlotType.OFF_HAND, -1, inv.getItemInOffHand());

        return result;
    }

    private void addRepairEntry(List<RepairEntry> result, RepairSlotType slotType, int index, ItemStack item) {
        if (item == null || item.getType().isAir())
            return;
        if (item.getType().getMaxDurability() <= 0 || !(item.getItemMeta() instanceof Damageable damageable))
            return;

        int currentDamage = Math.max(0, damageable.getDamage());
        if (currentDamage <= 0)
            return;

        EnhanceInfo.Profile profile = EnhanceInfo.match(item);
        boolean enhanced = EnhanceInfo.hasEnhanceData(item);
        if (enhanced && profile == null)
            return;

        long repairCost = calculateRepairCost(item, profile, enhanced, currentDamage);
        result.add(new RepairEntry(slotType, index, item.clone(), profile, enhanced, currentDamage, repairCost));
    }

    private void tryRepair(Player player, Entity npc, RepairEntry entry) {
        ItemStack target = getRepairTargetFromEntry(player, entry);
        if (!isSameRepairItem(target, entry.item())) {
            target = findRepairTarget(player, entry.item());
        }

        if (target == null || target.getType().isAir()) {
            tellNpc(player, npc, "그걸 왜 가져와?");
            return;
        }

        if (target.getType().getMaxDurability() <= 0 || !(target.getItemMeta() instanceof Damageable damageable)) {
            tellNpc(player, npc, "그걸 왜 가져와?");
            return;
        }

        int currentDamage = Math.max(0, damageable.getDamage());
        if (currentDamage <= 0) {
            tellNpc(player, npc, "수리할 필요가 없겠는데?");
            return;
        }

        EnhanceInfo.Profile profile = EnhanceInfo.match(target);
        boolean enhanced = EnhanceInfo.hasEnhanceData(target);

        if (enhanced && profile == null) {
            tellNpc(player, npc, "그 장비는 강화 정보가 이상해서 수리할 수 없어.");
            return;
        }

        long repairCost = calculateRepairCost(target, profile, enhanced, currentDamage);

        if (!plugin.getPlayerInfoManager().takeMoney(player.getUniqueId(), repairCost)) {
            tellNpc(player, npc, "비용이 부족해.");
            return;
        }

        damageable.setDamage(0);
        target.setItemMeta(damageable);

        if (enhanced && profile != null) {
            EnhanceInfo.recomputeTotalAndLore(target, profile);
        }

        RPG_Server.getInstance().getPlayerStateManager().recalcAll(player);

        tellNpc(player, npc, "고마워! 다음에 또 와.");
        player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 0.8f, 1.0f);
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(
                    player,
                    QuestManager.QuestAction.EQUIPMENT_REPAIR);
        }
    }

    private long calculateRepairCost(ItemStack item,
            EnhanceInfo.Profile profile,
            boolean enhanced,
            int currentDamage) {

        if (!enhanced) {
            return Math.max(1L, currentDamage);
        }

        EnhanceInfo.Snapshot snap = EnhanceInfo.snapshot(item, profile);
        int totalEnhanceLevel = profile.resources.stream().mapToInt(snap::level).sum();

        long perPointCost = 1L + (totalEnhanceLevel / 100L);

        if (item.getType().name().endsWith("_PICKAXE")) {
            int energyLevel = 1;

            if (item.hasItemMeta()) {
                Integer lv = item.getItemMeta().getPersistentDataContainer()
                        .get(new NamespacedKey(plugin, "energy_level"), PersistentDataType.INTEGER);

                energyLevel = lv == null ? 1 : Math.max(1, lv);
            }

            perPointCost *= energyLevel;
        }

        return Math.max(1L, perPointCost * currentDamage);
    }

    private ItemStack getRepairTargetFromEntry(Player player, RepairEntry entry) {
        PlayerInventory inv = player.getInventory();
        return switch (entry.slotType()) {
            case STORAGE -> {
                ItemStack[] storage = inv.getStorageContents();
                if (entry.index() < 0 || entry.index() >= storage.length) {
                    yield null;
                }
                yield storage[entry.index()];
            }
            case HELMET -> inv.getHelmet();
            case CHESTPLATE -> inv.getChestplate();
            case LEGGINGS -> inv.getLeggings();
            case BOOTS -> inv.getBoots();
            case OFF_HAND -> inv.getItemInOffHand();
        };
    }

    private ItemStack findRepairTarget(Player player, ItemStack originalItem) {
        PlayerInventory inv = player.getInventory();

        ItemStack main = inv.getItemInMainHand();
        if (isSameRepairItem(main, originalItem))
            return main;

        ItemStack helmet = inv.getHelmet();
        if (isSameRepairItem(helmet, originalItem))
            return helmet;

        ItemStack chest = inv.getChestplate();
        if (isSameRepairItem(chest, originalItem))
            return chest;

        ItemStack legs = inv.getLeggings();
        if (isSameRepairItem(legs, originalItem))
            return legs;

        ItemStack boots = inv.getBoots();
        if (isSameRepairItem(boots, originalItem))
            return boots;

        ItemStack off = inv.getItemInOffHand();
        if (isSameRepairItem(off, originalItem))
            return off;

        ItemStack[] contents = inv.getContents();
        for (ItemStack item : contents) {
            if (isSameRepairItem(item, originalItem))
                return item;
        }

        return null;
    }

    private boolean isSameRepairItem(ItemStack a, ItemStack b) {
        if (a == null || b == null)
            return false;
        if (a.getType().isAir() || b.getType().isAir())
            return false;
        if (a.getAmount() != b.getAmount())
            return false;

        return a.isSimilar(b);
    }

    private boolean isRepairNpc(Entity clicked) {
        if (clicked.getUniqueId().equals(TARGET_NPC_UUID))
            return true;

        String rawName = clicked.getCustomName();
        if (rawName == null || rawName.isBlank())
            return false;

        String stripped = ChatColor.stripColor(rawName);
        if (stripped == null)
            return false;

        String normalized = stripped.replace(" ", "");

        return normalized.equals(TARGET_NPC_NAME_STRIPPED.replace(" ", ""))
                || normalized.equals("장비내구도수리");
    }

    private void tellNpc(Player player, Entity npc, String message) {
        String npcName = npc.getCustomName();

        if (npcName == null || npcName.isBlank()) {
            npcName = npc.getName();
        }

        player.sendMessage(npcName + ": " + message);
    }

    private static String formatNumber(long value) {
        return NumberFormat.getNumberInstance(Locale.KOREA).format(value).replace(",", "¸");
    }

    private enum RepairSlotType {
        STORAGE,
        HELMET,
        CHESTPLATE,
        LEGGINGS,
        BOOTS,
        OFF_HAND
    }

    private record RepairEntry(
            RepairSlotType slotType,
            int index,
            ItemStack item,
            EnhanceInfo.Profile profile,
            boolean enhanced,
            int currentDamage,
            long repairCost) {
    }
}
