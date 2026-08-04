package org.y0x79min.rPG_Server.enhanced;

import com.destroystokyo.paper.event.player.PlayerArmorChangeEvent;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.y0x79min.rPG_Server.AdminAccess;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.cash.CashPurchaseFormat;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.LocalDate;
import java.time.ZoneId;

public final class Enchant implements Listener {

    private static final UUID ADMIN_UUID = UUID.fromString("a2d58f9c-3ed4-4495-b9ea-1c58d0f674e5");
    private static RPG_Server plugin;
    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");
    private static final LocalDate PICKAXE_LORE_MIGRATION_END = LocalDate.of(2026, 7, 25);
    private static final Map<UUID, AdminEditSession> ADMIN_EDIT_SESSIONS = new HashMap<>();
    private static final long UNBIND_PRICE = 500L;
    private static final String CASH_ICON = "§a💵";
    private static final DecimalFormat CASH_FORMAT;

    static {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.KOREA);
        symbols.setGroupingSeparator('¸');
        CASH_FORMAT = new DecimalFormat("#,###", symbols);
    }

    public static void init(RPG_Server pl) {
        plugin = pl;
        EnhanceInfo.init(pl);
        SpecialEnchant.init(pl);
        EnhancementPass.init(pl);
        EquipmentAbsorb.init(pl);
        SmithingTemplateEnhancementManager.init(pl);

        EnhancedItemGuardListener guardListener = new EnhancedItemGuardListener(pl);
        pl.setEnhancedItemGuardListener(guardListener);

        Bukkit.getPluginManager().registerEvents(new Enchant(), pl);
        Bukkit.getPluginManager().registerEvents(guardListener, pl);
    }

    private static void refreshPlayerStats(Player player) {
        if (plugin == null || player == null || !player.isOnline())
            return;
        if (plugin.getPlayerStateManager() == null)
            return;

        plugin.getPlayerStateManager().recalcAll(player);
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p))
            return;

        if (e.getView().getTopInventory().getType() != InventoryType.CRAFTING)
            return;
        if (e.getClickedInventory() == null || e.getClickedInventory().getType() != InventoryType.PLAYER)
            return;
        if (!e.getClick().isRightClick())
            return;

        ItemStack clicked = e.getCurrentItem();
        if (clicked == null || clicked.getType() == Material.AIR)
            return;

        EnhanceInfo.Profile prof = EnhanceInfo.match(clicked);
        if (prof == null)
            return;

        e.setCancelled(true);

        if (!isSingleEnhanceItemOrWarn(p, clicked)) {
            return;
        }

        openEnhanceMenuDialog(p, e.getSlot());
    }

    public static void giveTutorialNetheriteArmorSet(Player player) {
        if (player == null)
            return;

        giveTutorialEnhancedArmor(player, new ItemStack(Material.NETHERITE_HELMET, 1));
        giveTutorialEnhancedArmor(player, new ItemStack(Material.NETHERITE_CHESTPLATE, 1));
        giveTutorialEnhancedArmor(player, new ItemStack(Material.NETHERITE_LEGGINGS, 1));
        giveTutorialEnhancedArmor(player, new ItemStack(Material.NETHERITE_BOOTS, 1));

        player.sendMessage("§f[§a튜토리얼§f]§e모든 자원 1강 네더라이트 방어구 세트를 지급했습니다.");
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
    }

    private static void giveTutorialEnhancedArmor(Player player, ItemStack item) {
        if (player == null || item == null || item.getType() == Material.AIR)
            return;

        EnhanceInfo.Profile profile = EnhanceInfo.match(item);
        if (profile == null) {
            player.getInventory().addItem(item);
            return;
        }

        EnhanceInfo.ensure(item, profile);
        EnhanceInfo.bindOwner(player, item);

        for (EnhanceInfo.Res res : profile.resources) {
            int lvl = 1;
            int val = profile.valueForLevel(res, lvl);

            EnhanceInfo.setLevelAndValue(item, profile, res, lvl, val);
            profile.applyUpgrade(item, res);
        }

        EnhanceInfo.recomputeTotalAndLore(item, profile);
        player.getInventory().addItem(item);
    }

    @EventHandler
    public void onAdminChatInput(AsyncPlayerChatEvent e) {
        AdminEditSession session = ADMIN_EDIT_SESSIONS.get(e.getPlayer().getUniqueId());
        if (session == null)
            return;

        e.setCancelled(true);
        String msg = e.getMessage().trim();

        if (msg.equalsIgnoreCase("취소")) {
            ADMIN_EDIT_SESSIONS.remove(e.getPlayer().getUniqueId());
            Bukkit.getScheduler().runTask(plugin, () -> {
                e.getPlayer().sendMessage(Component.text("관리자 강화 설정을 취소했습니다.", NamedTextColor.YELLOW));
                openEnhanceMenuDialog(e.getPlayer(), session.slotIndex);
            });
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> handleAdminChatStep(e.getPlayer(), session, msg));
    }

    private static void openEnhanceMenuDialog(Player player, int slotIndex) {
        if (plugin == null)
            return;

        PlayerInventory inv = player.getInventory();
        if (slotIndex < 0 || slotIndex >= inv.getSize())
            return;

        ItemStack item = inv.getItem(slotIndex);
        if (item == null || item.getType() == Material.AIR)
            return;

        EnhanceInfo.Profile prof = EnhanceInfo.match(item);
        if (prof == null)
            return;

        if (!canModifyOwnedItem(player, item))
            return;

        if (!isSingleEnhanceItemOrWarn(player, item)) {
            return;
        }

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.item(item.clone()).build());

        if (!EnhanceInfo.hasOwnerTag(item)) {
            String previewName = EnhanceInfo.previewBoundName(player, item);
            body.add(DialogBody.plainMessage(
                    Component.text("해당 아이템을 강화하면 아이템 이름이 ", NamedTextColor.RED)
                            .append(Component.text(previewName, NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                            .append(Component.text("로 변경되고 귀속 상태가 됩니다.\n※귀속상태에서 교환이 불가능합니다.", NamedTextColor.RED)),
                    500));
            body.add(DialogBody.plainMessage(Component.text(" "), 500));
        }

        if (EnhanceInfo.isToolEfficiencyProfile(prof)) {
            String guideText = EnhanceInfo.isAxeEfficiencyProfile(prof)
                    ? EnhanceInfo.axeEfficiencyGuideText()
                    : EnhanceInfo.pickaxeEfficiencyGuideText();
            body.add(DialogBody.plainMessage(
                    legacy(guideText)
                            .decorate(TextDecoration.BOLD),
                    500));
            body.add(DialogBody.plainMessage(Component.text(" "), 500));
        } else if ("acc_helmet".equals(prof.id)) {
            body.add(DialogBody.plainMessage(
                    legacy(EnhanceInfo.helmetAquaAffinityGuideText()).decorate(TextDecoration.BOLD),
                    500));
            body.add(DialogBody.plainMessage(Component.text(" "), 500));
        } else if ("regen_boots".equals(prof.id)) {
            body.add(DialogBody.plainMessage(
                    legacy(EnhanceInfo.bootsDepthStriderGuideText()).decorate(TextDecoration.BOLD),
                    500));
            body.add(DialogBody.plainMessage(Component.text(" "), 500));
        } else {
            body.add(DialogBody.plainMessage(
                    legacy(EnhanceInfo.unbreakingGuideText()).decorate(TextDecoration.BOLD),
                    500));
            body.add(DialogBody.plainMessage(Component.text(" "), 500));
        }

        DialogBase base = DialogBase.builder(Component.text("장비 강화", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        ActionButton resEnhance = ActionButton
                .builder(Component.text("장비 자원 강화", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .width(130)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        ItemStack current = pl.getInventory().getItem(slotIndex);
                        if (!isSingleEnhanceItemOrWarn(pl, current))
                            return;
                        openEnhanceDialog(pl, slotIndex, " ");
                    });
                })))
                .build();

        ActionButton specialEnhance = ActionButton
                .builder(Component.text("장비 에너지 강화", NamedTextColor.LIGHT_PURPLE).decorate(TextDecoration.BOLD))
                .width(130)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        ItemStack current = pl.getInventory().getItem(slotIndex);
                        if (!isSingleEnhanceItemOrWarn(pl, current))
                            return;

                        if (!EnhanceInfo.hasOwnerTag(current)) {
                            openFirstBindConfirmDialog(pl, slotIndex,
                                    Component.text("해당 아이템을 에너지 강화하면 아이템 이름이 ", NamedTextColor.RED)
                                            .append(Component.text(EnhanceInfo.previewBoundName(pl, current),
                                                    NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                                            .append(Component.text("로 변경되고 귀속 상태가 됩니다.\n※귀속상태에서 교환이 불가능합니다.",
                                                    NamedTextColor.RED)),
                                    () -> SpecialEnchant.open(pl, slotIndex),
                                    () -> openEnhanceMenuDialog(pl, slotIndex));
                            return;
                        }

                        SpecialEnchant.open(pl, slotIndex);
                    });
                })))
                .build();

        Material menuItemType = item.getType();
        boolean axeMenuItem = EnhanceInfo.isAxeMaterial(menuItemType);
        boolean pickaxeMenuItem = menuItemType.name().endsWith("_PICKAXE");
        boolean hideSkillManage = axeMenuItem || pickaxeMenuItem;
        WeaponType weaponType = WeaponType.fromItem(item);

        ActionButton skillManageButton;
        if (weaponType == null) {
            skillManageButton = ActionButton
                    .builder(Component.text("스킬 관리", NamedTextColor.DARK_GRAY).decorate(TextDecoration.BOLD))
                    .width(130)
                    .tooltip(Component.text("스킬 관리는 무기 아이템에서만 사용할 수 있습니다.", NamedTextColor.GRAY))
                    .action(null)
                    .build();
        } else {
            skillManageButton = ActionButton
                    .builder(Component.text("스킬 관리", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                    .width(130)
                    .tooltip(Component.text("현재 무기에 맞는 스킬 탭을 엽니다.", NamedTextColor.GRAY))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (!(aud instanceof Player pl))
                            return;
                        aud.closeDialog();

                        Bukkit.getScheduler().runTask(plugin, () -> {
                            ItemStack current = pl.getInventory().getItem(slotIndex);
                            if (current == null || current.getType() == Material.AIR)
                                return;

                            WeaponType currentType = WeaponType.fromItem(current);
                            if (currentType == null) {
                                pl.sendMessage(Component.text("스킬 관리는 무기 아이템에서만 사용할 수 있습니다.", NamedTextColor.RED));
                                return;
                            }

                            plugin.getSkillSystemManager().openSkillManageDialog(pl, currentType);
                        });
                    })))
                    .build();
        }

        ActionButton absorbButton = ActionButton
                .builder(Component.text("장비 흡수 강화", NamedTextColor.BLUE).decorate(TextDecoration.BOLD))
                .width(130)
                .tooltip(Component.text("강화된 장비를 재료로 소모해 대상 장비에 자원/에너지 강화를 흡수합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        ItemStack current = pl.getInventory().getItem(slotIndex);
                        if (!isSingleEnhanceItemOrWarn(pl, current))
                            return;
                        EquipmentAbsorb.open(pl, slotIndex);
                    });
                })))
                .build();

        ActionButton passButton = ActionButton
                .builder(Component.text("자원 패스", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .width(130)
                .tooltip(Component.text("강화에 사용한 자원의 일부를 환급받습니다."))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        ItemStack current = pl.getInventory().getItem(slotIndex);
                        if (!isSingleEnhanceItemOrWarn(pl, current))
                            return;
                        EnhancementPass.open(pl, slotIndex, " ");
                    });
                })))
                .build();

        ActionButton permanentDeleteButton = buildPermanentDeleteButton(slotIndex);

        List<ActionButton> buttons = new ArrayList<>();

        // 1줄: 장비 자원 강화 / 장비 에너지 강화 / 장비 흡수
        buttons.add(resEnhance);
        buttons.add(axeMenuItem ? spacerButton(1) : specialEnhance);
        buttons.add(absorbButton);

        // 2줄: 스킬 관리 / 귀속해제 또는 빈칸 / 빈칸
        buttons.add(hideSkillManage ? spacerButton(1) : skillManageButton);

        buttons.add(EnhanceInfo.isArmorProfile(prof)
                ? SmithingTemplateEnhancementManager.createEnhanceMenuButton(slotIndex)
                : spacerButton(1));

        if (EnhanceInfo.hasOwnerTag(item)) {
            buttons.add(buildUnbindButton(slotIndex));
        } else {
            buttons.add(spacerButton(1));
        }

        // 3줄: 공백 한 줄
        buttons.add(spacerButton(1));
        buttons.add(spacerButton(1));
        buttons.add(spacerButton(1));

        // 4줄: 자원 패스 / 빈칸 / 빈칸
        buttons.add(passButton);
        buttons.add(spacerButton(1));
        buttons.add(spacerButton(1));

        // 관리자 버튼은 OP면 다음줄에 표시
        if (isAdminPresetUser(player)) {
            buttons.add(spacerButton(1));
            buttons.add(spacerButton(1));

            buttons.add(
                    ActionButton.builder(Component.text("관리자 전용 설정", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                            .width(130)
                            .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                                if (!(aud instanceof Player pl))
                                    return;
                                aud.closeDialog();
                                Bukkit.getScheduler().runTask(plugin, () -> openAdminPresetDialog(pl, slotIndex));
                            })))
                            .build());
        }

        buttons.add(spacerButton(1));
        buttons.add(spacerButton(1));
        buttons.add(permanentDeleteButton);

        ActionButton exit = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .width(80)
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(buttons, exit, 3)));

        player.showDialog(dialog);
    }

    private static ActionButton buildPermanentDeleteButton(int slotIndex) {
        return ActionButton.builder(Component.text("장비 영구 삭제", NamedTextColor.DARK_RED).decorate(TextDecoration.BOLD))
                .width(130)
                .tooltip(Component.text("선택한 장비를 복구할 수 없게 삭제합니다.", NamedTextColor.RED))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();

                    Bukkit.getScheduler().runTask(plugin, () -> openPermanentDeleteConfirmDialog(pl, slotIndex));
                })))
                .build();
    }

    private static void openPermanentDeleteConfirmDialog(Player player, int slotIndex) {
        if (plugin == null || player == null)
            return;

        PlayerInventory inv = player.getInventory();
        if (slotIndex < 0 || slotIndex >= inv.getSize())
            return;

        ItemStack item = inv.getItem(slotIndex);
        if (item == null || item.getType() == Material.AIR) {
            player.sendMessage(Component.text("아이템을 찾을 수 없습니다.", NamedTextColor.RED));
            return;
        }

        if (!isSingleEnhanceItemOrWarn(player, item))
            return;

        EnhanceInfo.Profile profile = EnhanceInfo.match(item);
        if (profile == null) {
            player.sendMessage(Component.text("강화 가능한 장비가 아닙니다.", NamedTextColor.RED));
            return;
        }

        if (EnhanceInfo.hasOwnerTag(item) && !EnhanceInfo.isOwnedBy(item, player.getUniqueId())) {
            player.sendMessage(Component.text("다른 플레이어에게 귀속된 장비는 삭제할 수 없습니다.", NamedTextColor.RED));
            openEnhanceMenuDialog(player, slotIndex);
            return;
        }

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.item(item.clone()).build());
        body.add(DialogBody.plainMessage(buildPermanentDeleteItemText(item), 520));
        body.add(DialogBody.plainMessage(
                Component.text("\n정말 삭제하겠습니까? 복구할 수 없습니다.", NamedTextColor.RED)
                        .decorate(TextDecoration.BOLD),
                520));

        DialogBase base = DialogBase
                .builder(Component.text("장비 영구 삭제", NamedTextColor.DARK_RED).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        ActionButton delete = ActionButton
                .builder(Component.text("삭제하기", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .width(120)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();

                    Bukkit.getScheduler().runTask(plugin, () -> handlePermanentDelete(pl, slotIndex));
                })))
                .build();

        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.WHITE))
                .width(80)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();

                    Bukkit.getScheduler().runTask(plugin, () -> openEnhanceMenuDialog(pl, slotIndex));
                })))
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.confirmation(delete, cancel)));

        player.showDialog(dialog);
    }

    private static Component buildPermanentDeleteItemText(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        Component text = Component.text("삭제 대상", NamedTextColor.DARK_RED).decorate(TextDecoration.BOLD)
                .append(Component.newline());

        Component name = meta != null && meta.displayName() != null
                ? meta.displayName()
                : Component.translatable(item.getType().translationKey()).color(NamedTextColor.WHITE);

        text = text.append(Component.text("이름: ", NamedTextColor.GRAY))
                .append(name)
                .append(Component.newline())
                .append(Component.text("로어:", NamedTextColor.GRAY));

        List<Component> lore = meta == null ? null : meta.lore();
        if (lore == null || lore.isEmpty()) {
            return text.append(Component.newline())
                    .append(Component.text("없음", NamedTextColor.DARK_GRAY));
        }

        for (Component line : lore) {
            text = text.append(Component.newline()).append(line);
        }
        return text;
    }

    private static void handlePermanentDelete(Player player, int slotIndex) {
        if (plugin == null || player == null)
            return;

        PlayerInventory inv = player.getInventory();
        if (slotIndex < 0 || slotIndex >= inv.getSize())
            return;

        ItemStack item = inv.getItem(slotIndex);
        if (item == null || item.getType() == Material.AIR) {
            player.sendMessage(Component.text("아이템을 찾을 수 없습니다.", NamedTextColor.RED));
            return;
        }

        if (!isSingleEnhanceItemOrWarn(player, item))
            return;

        EnhanceInfo.Profile profile = EnhanceInfo.match(item);
        if (profile == null) {
            player.sendMessage(Component.text("강화 가능한 장비가 아닙니다.", NamedTextColor.RED));
            return;
        }

        if (EnhanceInfo.hasOwnerTag(item) && !EnhanceInfo.isOwnedBy(item, player.getUniqueId())) {
            player.sendMessage(Component.text("다른 플레이어에게 귀속된 장비는 삭제할 수 없습니다.", NamedTextColor.RED));
            openEnhanceMenuDialog(player, slotIndex);
            return;
        }

        inv.setItem(slotIndex, null);
        refreshPlayerStats(player);
        player.sendMessage(Component.text("장비를 영구 삭제했습니다.", NamedTextColor.RED).decorate(TextDecoration.BOLD));
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, SoundCategory.PLAYERS, 0.8f, 0.8f);
    }

    private static ActionButton buildUnbindButton(int slotIndex) {
        return ActionButton.builder(Component.text("귀속해제", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .width(130)
                .tooltip(Component.text("캐시를 사용해 아이템 귀속을 해제합니다.", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;

                    Bukkit.getScheduler().runTask(plugin, () -> {
                        ItemStack current = pl.getInventory().getItem(slotIndex);

                        if (current == null || current.getType() == Material.AIR) {
                            pl.sendMessage(Component.text("아이템을 찾을 수 없습니다.", NamedTextColor.RED));
                            return;
                        }

                        if (!isSingleEnhanceItemOrWarn(pl, current))
                            return;

                        EnhanceInfo.Profile profile = EnhanceInfo.match(current);
                        if (profile == null) {
                            pl.sendMessage(Component.text("강화 가능한 장비가 아닙니다.", NamedTextColor.RED));
                            return;
                        }

                        if (!EnhanceInfo.hasOwnerTag(current)) {
                            pl.sendMessage(Component.text("이미 귀속이 해제된 아이템입니다.", NamedTextColor.YELLOW));
                            openEnhanceMenuDialog(pl, slotIndex);
                            return;
                        }

                        openUnbindConfirmDialog(pl, slotIndex);
                    });
                })))
                .build();
    }

    private static void openUnbindConfirmDialog(Player player, int slotIndex) {
        if (plugin == null || player == null)
            return;

        PlayerInventory inv = player.getInventory();
        if (slotIndex < 0 || slotIndex >= inv.getSize())
            return;

        ItemStack item = inv.getItem(slotIndex);
        if (item == null || item.getType() == Material.AIR) {
            player.sendMessage(Component.text("아이템을 찾을 수 없습니다.", NamedTextColor.RED));
            return;
        }

        if (!isSingleEnhanceItemOrWarn(player, item))
            return;

        EnhanceInfo.Profile profile = EnhanceInfo.match(item);
        if (profile == null) {
            player.sendMessage(Component.text("강화 가능한 장비가 아닙니다.", NamedTextColor.RED));
            return;
        }

        if (!EnhanceInfo.hasOwnerTag(item)) {
            player.sendMessage(Component.text("이미 귀속이 해제된 아이템입니다.", NamedTextColor.YELLOW));
            openEnhanceMenuDialog(player, slotIndex);
            return;
        }

        if (!canModifyOwnedItem(player, item))
            return;

        long have = getCash(player);
        boolean enoughCash = have >= UNBIND_PRICE;

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.item(item.clone()).build());

        body.add(DialogBody.plainMessage(
                CashPurchaseFormat.legacy("§7상품설명:\n아이템 귀속 해제\n\n"
                        + "§f귀속 해제 후 플레이어간 거래가 가능해집니다.\n"
                        + "§c⚠ §e§l귀속을 해제하더라도 강화하면 다시 귀속상태가 됩니다. §c⚠"
                        + CashPurchaseFormat.cashInfo(have, UNBIND_PRICE, "구매", "되고 아이템 귀속이 해제됩니다.")),
                520));

        DialogBase base = DialogBase.builder(Component.text("귀속해제", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        ActionButton confirm = enoughCash
                ? ActionButton.builder(CashPurchaseFormat.legacy(CashPurchaseFormat.buyLabel(UNBIND_PRICE)))
                        .width(150)
                        .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                            if (!(aud instanceof Player pl))
                                return;

                            Bukkit.getScheduler().runTask(plugin, () -> handleUnbind(pl, slotIndex));
                        })))
                        .build()
                : ActionButton.builder(CashPurchaseFormat.legacy(CashPurchaseFormat.notEnoughLabel(UNBIND_PRICE)))
                        .width(130)
                        .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                            if (!(aud instanceof Player pl))
                                return;

                            Bukkit.getScheduler().runTask(plugin, () -> plugin.getCashChargeDialog().open(pl,
                                    () -> openUnbindConfirmDialog(pl, slotIndex)));
                        })))
                        .build();

        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .width(80)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;

                    Bukkit.getScheduler().runTask(plugin, () -> openEnhanceMenuDialog(pl, slotIndex));
                })))
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.confirmation(confirm, cancel)));

        player.showDialog(dialog);
    }

    private static void handleUnbind(Player player, int slotIndex) {
        if (plugin == null || player == null)
            return;

        PlayerInventory inv = player.getInventory();
        if (slotIndex < 0 || slotIndex >= inv.getSize())
            return;

        ItemStack item = inv.getItem(slotIndex);
        if (item == null || item.getType() == Material.AIR) {
            player.sendMessage(Component.text("아이템을 찾을 수 없습니다.", NamedTextColor.RED));
            return;
        }

        if (!isSingleEnhanceItemOrWarn(player, item))
            return;

        EnhanceInfo.Profile profile = EnhanceInfo.match(item);
        if (profile == null) {
            player.sendMessage(Component.text("강화 가능한 장비가 아닙니다.", NamedTextColor.RED));
            return;
        }

        if (!EnhanceInfo.hasOwnerTag(item)) {
            player.sendMessage(Component.text("이미 귀속이 해제된 아이템입니다.", NamedTextColor.YELLOW));
            openEnhanceMenuDialog(player, slotIndex);
            return;
        }

        if (!canModifyOwnedItem(player, item))
            return;

        if (!takeCash(player, UNBIND_PRICE)) {
            openUnbindConfirmDialog(player, slotIndex);
            return;
        }

        boolean removed = EnhanceInfo.unbindOwner(item);

        if (!removed || EnhanceInfo.hasOwnerTag(item)) {
            addCash(player, UNBIND_PRICE);
            player.sendMessage(Component.text("귀속 해제에 실패했습니다. 캐시는 차감되지 않았습니다.", NamedTextColor.RED));
            openEnhanceMenuDialog(player, slotIndex);
            return;
        }

        // 강화 로어는 유지해야 하니까 로어만 다시 계산
        // displayName은 unbindOwner()에서 null로 제거됨
        EnhanceInfo.recomputeTotalAndLore(item, profile);
        player.sendMessage(legacy("§7[ §2귀속해제 §7]§f 아이템 귀속이 해제되었습니다. §7잔여 캐시: §a"
                + formatCash(getCash(player)) + CASH_ICON));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.8f, 1.6f);

        openEnhanceMenuDialog(player, slotIndex);
    }

    private static long getCash(Player player) {
        if (plugin == null || plugin.getPlayerInfoManager() == null || player == null)
            return 0L;
        return plugin.getPlayerInfoManager().getCash(player);
    }

    private static boolean takeCash(Player player, long amount) {
        if (plugin == null || plugin.getPlayerInfoManager() == null || player == null)
            return false;
        if (amount <= 0)
            return true;
        return plugin.getPlayerInfoManager().takeCash(player.getUniqueId(), amount, "장비 귀속해제");
    }

    private static void addCash(Player player, long amount) {
        if (plugin == null || plugin.getPlayerInfoManager() == null || player == null)
            return;
        if (amount <= 0)
            return;
        plugin.getPlayerInfoManager().addCash(player.getUniqueId(), amount);
    }

    private static String afterCashColor(long afterCash) {
        return afterCash < 0 ? "§c§l" : "§2§l";
    }

    private static String formatCash(long value) {
        return CASH_FORMAT.format(value);
    }

    private static Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }

    @EventHandler
    public void onOwnerNameRefreshInventoryClick(InventoryClickEvent e) {
        EnhanceInfo.refreshOwnerNameFromTag(e.getCurrentItem());
        EnhanceInfo.refreshOwnerNameFromTag(e.getCursor());
    }

    @EventHandler
    public void onOwnerNameRefreshArmorChange(PlayerArmorChangeEvent e) {
        EnhanceInfo.refreshOwnerNameFromTag(e.getNewItem());
    }

    @EventHandler
    public void onOwnerNameRefreshMainHand(PlayerItemHeldEvent e) {
        Player p = e.getPlayer();
        ItemStack item = p.getInventory().getItem(e.getNewSlot());

        EnhanceInfo.refreshOwnerNameFromTag(item);
    }

    @EventHandler
    public void onOwnerNameRefreshSwapHand(PlayerSwapHandItemsEvent e) {
        EnhanceInfo.refreshOwnerNameFromTag(e.getMainHandItem());
        EnhanceInfo.refreshOwnerNameFromTag(e.getOffHandItem());
    }

    @EventHandler
    public void onPickaxeLoreMigrationJoin(PlayerJoinEvent e) {
        if (LocalDate.now(KOREA_ZONE).isAfter(PICKAXE_LORE_MIGRATION_END))
            return;

        Player player = e.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> migratePickaxeLoreOnJoin(player));
    }

    private static void migratePickaxeLoreOnJoin(Player player) {
        if (plugin == null || player == null || !player.isOnline())
            return;

        boolean migrated = false;
        for (ItemStack item : player.getInventory().getContents()) {
            if (item == null || item.getType().isAir())
                continue;

            EnhanceInfo.Profile profile = EnhanceInfo.match(item);
            if (profile == null || !"pickaxe_bonus".equals(profile.id))
                continue;
            if (!EnhanceInfo.hasEnhanceData(item))
                continue;

            EnhanceInfo.recomputeTotalAndLore(item, profile);
            migrated = true;
        }

        if (migrated && plugin.getPlayerStateManager() != null) {
            plugin.getPlayerStateManager().recalcAll(player);
        }
    }

    public static void openEnhanceMenuFromOutside(Player player, int slotIndex) {
        openEnhanceMenuDialog(player, slotIndex);
    }

    private static ActionButton backToEnhanceMenuButton(int slotIndex) {
        return ActionButton.builder(Component.text("이전", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;

                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> openEnhanceMenuDialog(pl, slotIndex));
                })))
                .width(80)
                .build();
    }

    private static ActionButton spacerButton(int width) {
        return ActionButton.builder(Component.text(" "))
                .action(null)
                .tooltip(null)
                .width(width)
                .build();
    }

    private static void openEnhanceDialog(Player player, int slotIndex, String message) {
        if (plugin == null)
            return;

        PlayerInventory inv = player.getInventory();
        if (slotIndex < 0 || slotIndex >= inv.getSize())
            return;

        ItemStack item = inv.getItem(slotIndex);
        if (item == null || item.getType() == Material.AIR) {
            player.sendMessage(Component.text("장비를 찾을 수 없습니다.", NamedTextColor.RED));
            return;
        }

        EnhanceInfo.Profile p = EnhanceInfo.match(item);
        if (p == null) {
            player.sendMessage(Component.text("강화 가능한 장비가 아닙니다.", NamedTextColor.RED));
            return;
        }

        // 여기서 ensure / recompute 절대 호출하지 않음
        EnhanceInfo.Snapshot snap = EnhanceInfo.snapshot(item, p);

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.item(item.clone()).build());

        var meta = item.getItemMeta();
        if (meta != null && meta.lore() != null && !meta.lore().isEmpty()) {
            Component loreText = Component.empty();

            List<Component> loreLines = meta.lore();
            for (int i = 0; i < loreLines.size(); i++) {
                loreText = loreText.append(loreLines.get(i));

                if (i != loreLines.size() - 1) {
                    loreText = loreText.append(Component.newline());
                }
            }

            body.add(DialogBody.plainMessage(loreText, 500));
        }

        body.add(DialogBody.plainMessage(Component.text(" "), 500));
        body.add(DialogBody.plainMessage(buildStatusLine(message), 500));

        DialogBase base = DialogBase.builder(Component.text("장비 강화", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        List<ActionButton> buttons = new ArrayList<>();
        for (EnhanceInfo.Res r : p.resources) {
            buttons.add(buildResButton(player, slotIndex, p, snap, r));
        }

        ActionButton exit = backToEnhanceMenuButton(slotIndex);

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(buttons, exit, Math.max(1, p.resources.size()))));

        player.showDialog(dialog);
    }

    private static Component atlasSprite(String atlas, String spritePath) {
        return Component.object(ObjectContents.sprite(
                Key.key("minecraft", atlas),
                Key.key("minecraft", spritePath))).color(NamedTextColor.WHITE);
    }

    private static Component blockSprite(String spritePath) {
        return atlasSprite("blocks", spritePath);
    }

    private static Component itemSprite(String spritePath) {
        return atlasSprite("items", spritePath);
    }

    private static Component resSprite(EnhanceInfo.Res res) {
        return switch (res) {
            case WOOD -> blockSprite("block/oak_log");
            case STONE -> blockSprite("block/smooth_stone");
            case COPPER -> itemSprite("item/copper_ingot");
            case IRON -> itemSprite("item/iron_ingot");
            case GOLD -> itemSprite("item/gold_ingot");
            case DIAMOND -> itemSprite("item/diamond");
            case NETHER -> itemSprite("item/netherite_ingot");
            case LEATHER -> itemSprite("item/leather");
        };
    }

    private static Component buildNeedLine(EnhanceInfo.Res res, int required, long moneyCost) {
        return Component.text("필요: ", NamedTextColor.GRAY)
                .append(Component.text(String.valueOf(required), NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(resSprite(res).color(TextColor.color(0xFFFFFF)))
                .append(Component.text(" & ", NamedTextColor.GRAY))
                .append(Component.text(String.valueOf(moneyCost), NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text("💰", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD));
    }

    private static Component buildOwnedLine(EnhanceInfo.Res res,
            int owned,
            long ownedMoney,
            boolean enoughMaterial,
            boolean enoughMoney) {
        NamedTextColor matColor = enoughMaterial ? NamedTextColor.GREEN : NamedTextColor.RED;
        NamedTextColor moneyColor = enoughMoney ? NamedTextColor.GREEN : NamedTextColor.RED;

        return Component.text("보유: ", NamedTextColor.GRAY)
                .append(Component.text(String.valueOf(owned), matColor).decorate(TextDecoration.BOLD))
                .append(resSprite(res).color(TextColor.color(0xFFFFFF)))
                .append(Component.text(" & ", NamedTextColor.GRAY))
                .append(Component.text(String.valueOf(ownedMoney), moneyColor).decorate(TextDecoration.BOLD))
                .append(Component.text("💰", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD));
    }

    private static Component pickaxeStatComponent(int rawTotal, NamedTextColor valueColor) {
        double chance = EnhanceInfo.pickaxeBonusChanceFromTotal(rawTotal);
        double amount = EnhanceInfo.pickaxeBonusAmountFromTotal(rawTotal);
        return Component.text(String.format(java.util.Locale.US, "확률 +%.2f%% / 개수 +%.3f", chance, amount), valueColor)
                .decorate(TextDecoration.BOLD);
    }

    private static Component axeEfficiencyComponent(EnhanceInfo.Profile profile, int totalLevel,
            NamedTextColor valueColor) {
        int efficiencyLevel = EnhanceInfo.axeEfficiencyLevelFromTotalLevel(totalLevel);
        return Component.text("효율 " + efficiencyLevel, valueColor).decorate(TextDecoration.BOLD);
    }

    private static Component axeEfficiencyDeltaComponent(int beforeTotalLevel, int afterTotalLevel,
            NamedTextColor valueColor) {
        int before = EnhanceInfo.axeEfficiencyLevelFromTotalLevel(beforeTotalLevel);
        int after = EnhanceInfo.axeEfficiencyLevelFromTotalLevel(afterTotalLevel);
        int delta = Math.max(0, after - before);
        return Component.text("효율 +" + delta, valueColor).decorate(TextDecoration.BOLD);
    }

    private static Component profileStatComponent(EnhanceInfo.Profile profile, int rawValue,
            NamedTextColor valueColor) {
        if ("pickaxe_bonus".equals(profile.id)) {
            return pickaxeStatComponent(rawValue, valueColor);
        }
        if (EnhanceInfo.isAxeEfficiencyProfile(profile)) {
            return axeEfficiencyComponent(profile, rawValue, valueColor);
        }
        return Component.text("+" + profile.format(rawValue), valueColor).decorate(TextDecoration.BOLD);
    }

    private static int sumLevels(EnhanceInfo.Snapshot snap, EnhanceInfo.Profile profile) {
        if (snap == null || profile == null)
            return 0;
        int total = 0;
        for (EnhanceInfo.Res r : profile.resources) {
            total += snap.level(r);
        }
        return total;
    }

    private static ActionButton buildResButton(Player player,
            int slotIndex,
            EnhanceInfo.Profile profile,
            EnhanceInfo.Snapshot snap,
            EnhanceInfo.Res res) {

        int curLvl = snap.level(res);
        int max = profile.maxLevel;
        int nextLvl = Math.min(max, curLvl + 1);
        int required = (curLvl >= max) ? 0 : (curLvl + 1);
        long moneyCost = (curLvl >= max) ? 0L : curLvl;

        int inventoryOwned = countInventoryMaterial(player, res);
        int dedicatedOwned = DedicatedEnhanceResource.get(
                RPG_Server.getInstance().getPlayerStateManager().getState(player.getUniqueId()),
                res);
        int owned = safeAddForDisplay(inventoryOwned, dedicatedOwned);
        long ownedMoney = getMoney(player);

        boolean enoughMaterial = owned >= required;
        boolean enoughMoney = ownedMoney >= moneyCost;
        boolean enoughAll = enoughMaterial && enoughMoney;

        int chance = (curLvl >= max) ? 0 : EnhanceInfo.calcEnhanceSuccessChance(curLvl, max);
        int downgradeChance = (curLvl >= max) ? 0 : EnhanceInfo.calcEnhanceActualDowngradeChance(curLvl, max);

        int curStat = snap.value(res);
        int nextStat = (curLvl >= max) ? curStat : profile.valueForLevel(res, nextLvl);
        int delta = Math.max(0, nextStat - curStat);
        int curDisplayStat = EnhanceInfo.isAxeEfficiencyProfile(profile) ? sumLevels(snap, profile) : curStat;
        int nextDisplayStat = EnhanceInfo.isAxeEfficiencyProfile(profile) ? curDisplayStat + (curLvl >= max ? 0 : 1)
                : nextStat;
        int deltaDisplayStat = EnhanceInfo.isAxeEfficiencyProfile(profile) ? nextDisplayStat - curDisplayStat : delta;

        Component name;
        if (curLvl >= max) {
            name = bracketedName(res).append(Component.text(" [MAX]", NamedTextColor.GRAY));
        } else if (!enoughAll) {
            name = Component.text("[" + res.ko + " 강화]", NamedTextColor.RED).decorate(TextDecoration.ITALIC);
        } else {
            name = bracketedName(res);
        }

        List<Component> lore = new ArrayList<>();
        NamedTextColor LABEL = NamedTextColor.GRAY;
        NamedTextColor VALUE = NamedTextColor.WHITE;
        NamedTextColor GOOD = NamedTextColor.GREEN;
        NamedTextColor BAD = NamedTextColor.RED;
        NamedTextColor INFO = NamedTextColor.AQUA;

        if (curLvl >= max) {
            lore.add(Component.text("[MAX]", LABEL).decorate(TextDecoration.BOLD));
        } else {
            lore.add(Component.text("[+" + curLvl + "]", VALUE).decorate(TextDecoration.BOLD)
                    .append(Component.text(" → ", LABEL))
                    .append(Component.text("[+" + nextLvl + "]", VALUE).decorate(TextDecoration.BOLD)));
        }

        if (curLvl >= max) {
            lore.add(Component.text("필요: ", LABEL)
                    .append(Component.text("MAX", VALUE).decorate(TextDecoration.BOLD)));
        } else {
            lore.add(buildNeedLine(res, required, moneyCost));
        }

        lore.add(buildOwnedLine(res, owned, ownedMoney, enoughMaterial, enoughMoney));
        if (dedicatedOwned > 0) {
            lore.add(Component.text("강화 전용: ", LABEL)
                    .append(Component.text(String.valueOf(dedicatedOwned), NamedTextColor.AQUA)
                            .decorate(TextDecoration.BOLD))
                    .append(resSprite(res))
                    .append(Component.text(" (우선 사용)", LABEL)));
        }

        if (curLvl < max) {
            lore.add(Component.text("성공 확률: ", LABEL)
                    .append(Component.text(chance + "%", INFO).decorate(TextDecoration.BOLD)));
            if (curLvl > 0) {
                lore.add(Component.text("하락 확률: ", LABEL)
                        .append(Component.text(downgradeChance + "%", BAD).decorate(TextDecoration.BOLD)));
            }
        }

        lore.add(Component.text("────────────", LABEL));

        if (curLvl < max) {
            lore.add(Component.text("증가량: ", LABEL)
                    .append(EnhanceInfo.isAxeEfficiencyProfile(profile)
                            ? axeEfficiencyDeltaComponent(curDisplayStat, nextDisplayStat, GOOD)
                            : profileStatComponent(profile, deltaDisplayStat, GOOD)));
            lore.add(Component.text("성공 시: ", LABEL)
                    .append(profileStatComponent(profile, curDisplayStat, VALUE))
                    .append(Component.text(" → ", LABEL))
                    .append(profileStatComponent(profile, nextDisplayStat, GOOD)));

            if (curLvl > 0) {
                int downLvl = curLvl - 1;
                int downStat = profile.valueForLevel(res, downLvl);
                int downDisplayStat = EnhanceInfo.isAxeEfficiencyProfile(profile) ? curDisplayStat - 1 : downStat;
                lore.add(Component.text("하락 시: ", LABEL)
                        .append(profileStatComponent(profile, curDisplayStat, VALUE))
                        .append(Component.text(" → ", LABEL))
                        .append(profileStatComponent(profile, downDisplayStat, BAD)));
            }
        }

        lore.add(Component.text(" ", VALUE));

        if (curLvl >= max) {
            lore.add(Component.text("최대 단계입니다.", LABEL));
        } else {
            if (!enoughMaterial)
                lore.add(Component.text("강화 자원이 부족합니다", BAD).decorate(TextDecoration.BOLD));
            if (!enoughMoney) {
                lore.add(Component.text("필요한 ", BAD).decorate(TextDecoration.BOLD)
                        .append(Component.text("💰", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                        .append(Component.text("이 부족합니다.", BAD).decorate(TextDecoration.BOLD)));
            }
            if (enoughAll)
                lore.add(Component.text("클릭 시 강화", GOOD).decorate(TextDecoration.BOLD));
        }

        Component tip = Component.empty();
        for (int i = 0; i < lore.size(); i++) {
            tip = tip.append(lore.get(i));
            if (i != lore.size() - 1)
                tip = tip.append(Component.newline());
        }

        return ActionButton.builder(name)
                .tooltip(tip)
                .width(80)
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player pl))
                        return;
                    audience.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        ItemStack current = pl.getInventory().getItem(slotIndex);
                        if (current == null || current.getType() == Material.AIR)
                            return;
                        if (!EnhanceInfo.hasOwnerTag(current)) {
                            openFirstBindConfirmDialog(pl, slotIndex,
                                    Component.text("해당 아이템을 강화하면 아이템 이름이 ", NamedTextColor.RED)
                                            .append(Component.text(EnhanceInfo.previewBoundName(pl, current),
                                                    NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                                            .append(Component.text(
                                                    "로 변경되고 귀속 상태가 됩니다.\n§c⚠ §e§l귀속상태가 되면 교환이 불가능 합니다.§7(캐시로 해제 가능) §c⚠",
                                                    NamedTextColor.RED)),
                                    () -> handleEnhance(pl, slotIndex, res),
                                    () -> openEnhanceDialog(pl, slotIndex, " "));
                            return;
                        }
                        handleEnhance(pl, slotIndex, res);
                    });
                })))
                .build();
    }

    private static void handleEnhance(Player player, int slotIndex, EnhanceInfo.Res res) {
        PlayerInventory inv = player.getInventory();
        if (slotIndex < 0 || slotIndex >= inv.getSize())
            return;

        ItemStack item = inv.getItem(slotIndex);
        if (item == null || item.getType() == Material.AIR) {
            openEnhanceDialog(player, slotIndex, "장비를 찾을 수 없습니다.");
            return;
        }

        if (!isSingleEnhanceItemOrWarn(player, item)) {
            return;
        }

        EnhanceInfo.Profile p = EnhanceInfo.match(item);
        if (p == null) {
            openEnhanceDialog(player, slotIndex, "강화 가능한 장비가 아닙니다.");
            return;
        }

        if (!canModifyOwnedItem(player, item)) {
            openEnhanceDialog(player, slotIndex, "다른 플레이어에게 귀속된 장비는 강화할 수 없습니다.");
            return;
        }

        EnhanceInfo.Snapshot snap = EnhanceInfo.snapshot(item, p);

        int curLvl = snap.level(res);
        if (curLvl >= p.maxLevel) {
            openEnhanceDialog(player, slotIndex, res.ko + " 강화는 이미 MAX 입니다.");
            return;
        }

        int required = curLvl + 1;
        long moneyCost = curLvl;

        int owned = countMaterial(player, res);
        long ownedMoney = getMoney(player);
        boolean enoughMaterial = owned >= required;
        boolean enoughMoney = ownedMoney >= moneyCost;

        if (!enoughMaterial && !enoughMoney) {
            openEnhanceDialog(player, slotIndex, "강화 자원이 부족합니다.\n필요한 골드가 부족합니다.");
            return;
        }
        if (!enoughMaterial) {
            openEnhanceDialog(player, slotIndex, "강화 자원이 부족합니다.");
            return;
        }
        if (!enoughMoney) {
            openEnhanceDialog(player, slotIndex, "필요한 골드가 부족합니다.");
            return;
        }

        int chance = EnhanceInfo.calcEnhanceSuccessChance(curLvl, p.maxLevel);
        if (chance <= 0) {
            openEnhanceDialog(player, slotIndex, "강화 확률이 0%입니다.");
            return;
        }

        int downgradeChance = EnhanceInfo.calcEnhanceActualDowngradeChance(curLvl, p.maxLevel);

        takeMoney(player, moneyCost);
        consumeMaterial(player, res, required);
        EnhancementPass.addConsumed(player.getUniqueId(), res, required);

        // 실제 강화 시도 시점에만 태그/로어/PDC 생성
        EnhanceInfo.ensure(item, p);
        EnhanceInfo.bindOwner(player, item);

        int roll = ThreadLocalRandom.current().nextInt(100);
        if (roll < chance) {
            int nextLvl = curLvl + 1;
            int nextVal = p.valueForLevel(res, nextLvl);

            EnhanceInfo.setLevelAndValue(item, p, res, nextLvl, nextVal);
            p.applyUpgrade(item, res);
            EnhanceInfo.recomputeTotalAndLore(item, p);
            inv.setItem(slotIndex, item);
            refreshPlayerStats(player);

            playSuccessEffects(player, nextLvl);
            if (RPG_Server.getInstance().getQuestManager() != null) {
                RPG_Server.getInstance().getQuestManager().progress(
                        player,
                        org.y0x79min.rPG_Server.QuestManager.QuestAction.RESOURCE_ENHANCE);
                if (res == EnhanceInfo.Res.DIAMOND) {
                    RPG_Server.getInstance().getQuestManager().progress(
                            player,
                            org.y0x79min.rPG_Server.QuestManager.QuestAction.DIAMOND_RESOURCE_ENHANCE);
                }
                if (res == EnhanceInfo.Res.NETHER) {
                    RPG_Server.getInstance().getQuestManager().progress(
                            player,
                            org.y0x79min.rPG_Server.QuestManager.QuestAction.NETHER_RESOURCE_ENHANCE);
                }
            }
            openEnhanceDialog(player, slotIndex, "성공: " + res.ko + " +" + curLvl + " → +" + nextLvl);
            return;
        }

        if (roll < chance + downgradeChance) {
            int newLvl = Math.max(0, curLvl - 1);
            int newVal = p.valueForLevel(res, newLvl);
            EnhanceInfo.setLevelAndValue(item, p, res, newLvl, newVal);
            EnhanceInfo.recomputeTotalAndLore(item, p);
            inv.setItem(slotIndex, item);
            refreshPlayerStats(player);
            playDowngradeEffects(player);
            openEnhanceDialog(player, slotIndex, "하락: " + res.ko + " +" + curLvl + " → +" + newLvl);
        } else {
            EnhanceInfo.recomputeTotalAndLore(item, p);
            inv.setItem(slotIndex, item);
            refreshPlayerStats(player);
            playFailEffects(player);
            openEnhanceDialog(player, slotIndex, "실패: " + res.ko + " +" + curLvl + " 유지");
        }
    }

    private static boolean canModifyOwnedItem(Player player, ItemStack item) {
        if (player == null || item == null || item.getType() == Material.AIR)
            return false;

        if (EnhanceInfo.hasOwnerTag(item) && !EnhanceInfo.isOwnedBy(item, player.getUniqueId())) {
            player.sendMessage(Component.text("다른 플레이어에게 귀속된 장비는 강화할 수 없습니다.", NamedTextColor.RED));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f, 0.7f);
            return false;
        }

        return true;
    }

    private static boolean isSingleEnhanceItemOrWarn(Player player, ItemStack item) {
        if (item == null || item.getType() == Material.AIR)
            return false;

        if (item.getAmount() != 1) {
            player.sendMessage(Component.text("아이템이 겹쳐있습니다 1개만 두고 강화를 시도해주세요", NamedTextColor.RED));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f, 0.7f);
            return false;
        }

        return true;
    }

    public static void openFirstBindConfirmDialog(Player player, int slotIndex, Component warning, Runnable onContinue,
            Runnable onCancel) {
        List<DialogBody> body = new ArrayList<>();
        ItemStack item = player.getInventory().getItem(slotIndex);
        if (item != null && item.getType() != Material.AIR) {
            body.add(DialogBody.item(item.clone()).build());
        }
        body.add(DialogBody.plainMessage(warning, 500));
        body.add(DialogBody
                .plainMessage(Component.text("강화하시겠습니까?", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD), 500));

        DialogBase base = DialogBase.builder(Component.text("강화 경고", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        ActionButton cont = ActionButton
                .builder(Component.text("강화 이어서하기", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .width(150)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, onContinue);
                }))).build();

        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    aud.closeDialog();
                    if (onCancel != null)
                        Bukkit.getScheduler().runTask(plugin, onCancel);
                }))).build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(cont), cancel, 1)));
        player.showDialog(dialog);
    }

    private static void openAdminPresetDialog(Player player, int slotIndex) {
        if (plugin == null)
            return;

        PlayerInventory inv = player.getInventory();
        if (slotIndex < 0 || slotIndex >= inv.getSize())
            return;

        ItemStack item = inv.getItem(slotIndex);
        if (item == null || item.getType() == Material.AIR) {
            player.sendMessage(Component.text("아이템을 찾을 수 없습니다.", NamedTextColor.RED));
            return;
        }

        EnhanceInfo.Profile profile = EnhanceInfo.match(item);
        if (profile == null) {
            player.sendMessage(Component.text("강화 가능한 장비가 아닙니다.", NamedTextColor.RED));
            return;
        }

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.item(item.clone()).build());
        body.add(DialogBody.plainMessage(
                Component.text("관리자 전용 설정", NamedTextColor.RED).decorate(TextDecoration.BOLD), 500));
        body.add(DialogBody.plainMessage(
                Component.text("아래 버튼을 눌러 채팅 입력 방식으로 강화 수치를 설정합니다.", NamedTextColor.YELLOW), 500));
        body.add(DialogBody.plainMessage(
                Component.text("무기: 나무/돌/구리/철/금/다이아/네더", NamedTextColor.GRAY), 500));

        if (EnhanceInfo.isArmorProfile(profile)) {
            body.add(DialogBody.plainMessage(
                    Component.text("방어구: 가죽/철/구리/금/다이아/네더", NamedTextColor.GRAY), 500));
        }

        body.add(DialogBody.plainMessage(
                Component.text("마지막에 에너지 레벨도 설정됩니다.", NamedTextColor.GRAY), 500));

        DialogBase base = DialogBase
                .builder(Component.text("관리자 설정", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        List<ActionButton> actions = new ArrayList<>();

        actions.add(ActionButton.builder(Component.text("설정 시작", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .width(120)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> startAdminPresetWizard(pl, slotIndex));
                })))
                .build());

        ActionButton exit = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .width(80)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(actions, exit, 1)));

        player.showDialog(dialog);
    }

    private static void handleAdminChatStep(Player player, AdminEditSession session, String msg) {
        Integer value;
        try {
            value = Integer.parseInt(msg);
        } catch (NumberFormatException ex) {
            player.sendMessage(Component.text("숫자만 입력해라. 현재 입력: " + session.currentPrompt(), NamedTextColor.RED));
            return;
        }

        if (!session.accept(value)) {
            player.sendMessage(Component.text("범위를 벗어났다. 현재 입력: " + session.currentPrompt(), NamedTextColor.RED));
            return;
        }

        if (!session.isFinished()) {
            player.sendMessage(Component.text("다음 입력: " + session.currentPrompt(), NamedTextColor.YELLOW));
            return;
        }

        ADMIN_EDIT_SESSIONS.remove(player.getUniqueId());
        applyAdminPreset(player, session);
    }

    private static void applyAdminPreset(Player player, AdminEditSession session) {
        ItemStack item = player.getInventory().getItem(session.slotIndex);
        if (item == null || item.getType() == Material.AIR)
            return;

        EnhanceInfo.Profile p = EnhanceInfo.match(item);
        if (p == null)
            return;

        EnhanceInfo.ensure(item, p);
        for (EnhanceInfo.Res res : p.resources) {
            int lvl = Math.max(0, Math.min(p.maxLevel, session.resourceLevels.getOrDefault(res, 0)));
            int val = p.valueForLevel(res, lvl);
            EnhanceInfo.setLevelAndValue(item, p, res, lvl, val);
            if (lvl > 0) {
                p.applyUpgrade(item, res);
            }
        }

        SpecialEnchant.setEnergyLevelDirect(item, Math.max(1, Math.min(6, session.energyLevel)));
        EnhanceInfo.recomputeTotalAndLore(item, p);
        player.getInventory().setItem(session.slotIndex, item);
        refreshPlayerStats(player);

        player.sendMessage(Component.text("관리자 설정 적용 완료", NamedTextColor.GREEN).decorate(TextDecoration.BOLD));
        openEnhanceMenuDialog(player, session.slotIndex);
    }

    private static final class AdminEditSession {
        private final int slotIndex;
        private final EnhanceInfo.Profile profile;
        private final List<EnhanceInfo.Res> order;
        private final EnumMap<EnhanceInfo.Res, Integer> resourceLevels = new EnumMap<>(EnhanceInfo.Res.class);
        private int index = 0;
        private int energyLevel = 1;

        private AdminEditSession(int slotIndex, EnhanceInfo.Profile profile) {
            this.slotIndex = slotIndex;
            this.profile = profile;
            this.order = new ArrayList<>(profile.resources);
        }

        private boolean accept(int value) {
            if (index < order.size()) {
                if (value < 0 || value > profile.maxLevel)
                    return false;
                resourceLevels.put(order.get(index), value);
                index++;
                return true;
            }
            if (value < 1 || value > 6)
                return false;
            energyLevel = value;
            index++;
            return true;
        }

        private boolean isFinished() {
            return index > order.size();
        }

        private String currentPrompt() {
            if (index < order.size()) {
                return order.get(index).ko + " 강화 수치 (0~" + profile.maxLevel + ")";
            }
            return "에너지 레벨 (1~6)";
        }
    }

    private static int countMaterial(Player player, EnhanceInfo.Res res) {
        PlayerState state = RPG_Server.getInstance().getPlayerStateManager().getState(player.getUniqueId());
        return safeAddForDisplay(countInventoryMaterial(player, res), DedicatedEnhanceResource.get(state, res));
    }

    private static int countInventoryMaterial(Player player, EnhanceInfo.Res res) {
        int count = 0;
        PlayerInventory inv = player.getInventory();
        for (int i = 0; i < inv.getSize(); i++) {
            ItemStack stack = inv.getItem(i);
            if (stack == null || stack.getType() == Material.AIR)
                continue;
            if (res.matches(stack.getType()))
                count += stack.getAmount();
        }
        return count;
    }

    private static void consumeMaterial(Player player, EnhanceInfo.Res res, int amount) {
        PlayerState state = RPG_Server.getInstance().getPlayerStateManager().getState(player.getUniqueId());
        int dedicated = DedicatedEnhanceResource.get(state, res);
        int useDedicated = Math.min(amount, dedicated);
        if (useDedicated > 0 && DedicatedEnhanceResource.take(state, res, useDedicated)) {
            RPG_Server.getInstance().getPlayerStateManager().getYmlManager().save(player, state);
            amount -= useDedicated;
        }
        if (amount <= 0)
            return;

        PlayerInventory inv = player.getInventory();
        int remaining = amount;
        for (int i = 0; i < inv.getSize() && remaining > 0; i++) {
            ItemStack stack = inv.getItem(i);
            if (stack == null || stack.getType() == Material.AIR)
                continue;
            if (!res.matches(stack.getType()))
                continue;
            int take = Math.min(stack.getAmount(), remaining);
            stack.setAmount(stack.getAmount() - take);
            remaining -= take;
            if (stack.getAmount() <= 0)
                inv.setItem(i, null);
        }
    }

    private static int safeAddForDisplay(int a, int b) {
        long sum = (long) Math.max(0, a) + Math.max(0, b);
        return (int) Math.min(Integer.MAX_VALUE, sum);
    }

    private static long getMoney(Player player) {
        PlayerInfoManager pim = RPG_Server.getInstance().getPlayerInfoManager();
        if (pim == null)
            return 0L;
        return pim.getMoney(player);
    }

    private static boolean takeMoney(Player player, long amount) {
        if (amount <= 0)
            return true;
        PlayerInfoManager pim = RPG_Server.getInstance().getPlayerInfoManager();
        if (pim == null)
            return false;
        return pim.takeMoney(player, amount);
    }

    private static void playSuccessEffects(Player player, int levelAfter) {
        World world = player.getWorld();
        world.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.9f, 1.2f);
        var loc = player.getLocation().add(0, 1.35, 0);
        int count = Math.max(1, levelAfter);
        Particle.DustOptions GOLD1 = new Particle.DustOptions(Color.fromRGB(255, 215, 0), 1.15f);
        Particle.DustOptions GOLD2 = new Particle.DustOptions(Color.fromRGB(255, 240, 160), 1.05f);
        Particle.DustOptions WHITE = new Particle.DustOptions(Color.fromRGB(255, 255, 255), 1.05f);
        for (int i = 0; i < 3; i++) {
            Particle.DustOptions dust = (i == 0 ? GOLD1 : (i == 1 ? GOLD2 : WHITE));
            world.spawnParticle(Particle.DUST, loc, count, 0.35, 0.45, 0.35, 0.01, dust);
        }
    }

    private static void playFailEffects(Player player) {
        World world = player.getWorld();
        world.playSound(player.getLocation(), Sound.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 0.6f, 0.45f);
        var loc = player.getLocation().add(0, 1.25, 0);
        Particle.DustOptions DARK = new Particle.DustOptions(Color.fromRGB(25, 25, 25), 1.1f);
        world.spawnParticle(Particle.DUST, loc, 10, 0.30, 0.35, 0.30, 0.01, DARK);
    }

    private static void playDowngradeEffects(Player player) {
        World world = player.getWorld();
        world.playSound(player.getLocation(), Sound.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, SoundCategory.PLAYERS, 1.0f, 0.5f);
        var loc = player.getLocation().add(0, 1.25, 0);
        Particle.DustOptions DARK = new Particle.DustOptions(Color.fromRGB(25, 25, 25), 1.15f);
        Particle.DustOptions RED = new Particle.DustOptions(Color.fromRGB(200, 30, 30), 1.15f);
        world.spawnParticle(Particle.DUST, loc, 10, 0.35, 0.40, 0.35, 0.01, DARK);
        world.spawnParticle(Particle.DUST, loc, 10, 0.35, 0.40, 0.35, 0.01, RED);
    }

    private static TextColor resHex(EnhanceInfo.Res r) {
        return switch (r) {
            case WOOD -> TextColor.fromHexString("#2ECC71");
            case STONE -> TextColor.fromHexString("#D0D0D0");
            case COPPER -> TextColor.fromHexString("#B87333");
            case IRON -> TextColor.fromHexString("#F2F2F2");
            case GOLD -> TextColor.fromHexString("#FFD700");
            case DIAMOND -> TextColor.fromHexString("#55FFFF");
            case NETHER -> TextColor.fromHexString("#6B2E8E");
            case LEATHER -> TextColor.fromHexString("#C49A6C");
        };
    }

    private static Component bracketedName(EnhanceInfo.Res r) {
        return Component.text("[", NamedTextColor.WHITE).decorate(TextDecoration.BOLD)
                .append(Component.text(r.ko + " 강화", resHex(r)).decorate(TextDecoration.BOLD))
                .append(Component.text("]", NamedTextColor.WHITE).decorate(TextDecoration.BOLD));
    }

    private static Component buildStatusLine(String message) {
        if (message == null || message.isBlank())
            return Component.text(" ", NamedTextColor.WHITE);

        String[] lines = message.trim().split("\\n");
        Component result = Component.empty();
        for (int i = 0; i < lines.length; i++) {
            String m = lines[i].trim();
            Component lineComp;
            if (m.startsWith("성공")) {
                lineComp = Component.text("✔ ", NamedTextColor.GREEN).decorate(TextDecoration.BOLD)
                        .append(Component.text(m, NamedTextColor.GREEN));
            } else if (m.startsWith("하락")) {
                lineComp = Component.text("✖ ", NamedTextColor.RED).decorate(TextDecoration.BOLD)
                        .append(Component.text(m, NamedTextColor.RED).decorate(TextDecoration.BOLD));
            } else if (m.startsWith("실패")) {
                lineComp = Component.text("• ", NamedTextColor.GRAY)
                        .append(Component.text(m, NamedTextColor.GRAY));
            } else if (m.contains("부족") || m.contains("없습니다") || m.contains("찾을 수") || m.contains("아닙니다")
                    || m.contains("0%")) {
                if (m.contains("💰")) {
                    lineComp = Component.text("! ", NamedTextColor.RED).decorate(TextDecoration.BOLD)
                            .append(Component.text("필요한 ", NamedTextColor.RED))
                            .append(Component.text("💰", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                            .append(Component.text("이 부족합니다.", NamedTextColor.RED));
                } else {
                    lineComp = Component.text("! ", NamedTextColor.RED).decorate(TextDecoration.BOLD)
                            .append(Component.text(m, NamedTextColor.RED));
                }
            } else {
                lineComp = Component.text("• ", NamedTextColor.WHITE)
                        .append(Component.text(m, NamedTextColor.WHITE));
            }
            result = result.append(lineComp);
            if (i != lines.length - 1)
                result = result.append(Component.newline());
        }
        return result;
    }

    private static final class AdminPresetSession {
        final UUID playerId;
        final int slotIndex;
        final EnhanceInfo.Profile profile;
        final List<EnhanceInfo.Res> order;

        int step = 0;
        final Map<EnhanceInfo.Res, Integer> levels = new ConcurrentHashMap<>();
        int energyLevel = 1;

        AdminPresetSession(UUID playerId, int slotIndex, EnhanceInfo.Profile profile) {
            this.playerId = playerId;
            this.slotIndex = slotIndex;
            this.profile = profile;
            this.order = new ArrayList<>(profile.resources);
        }

        boolean isEnergyStep() {
            return step >= order.size();
        }

        boolean isFinished() {
            return step > order.size();
        }

        EnhanceInfo.Res currentRes() {
            if (step < 0 || step >= order.size())
                return null;
            return order.get(step);
        }
    }

    private static final Map<UUID, AdminPresetSession> ADMIN_PRESET_SESSIONS = new ConcurrentHashMap<>();

    private static boolean isAdminPresetUser(Player player) {
        return AdminAccess.isOwner(player);
    }

    private static void startAdminPresetWizard(Player player, int slotIndex) {
        if (plugin == null || player == null)
            return;

        if (!isAdminPresetUser(player)) {
            player.sendMessage(Component.text("관리자만 사용할 수 있습니다.", NamedTextColor.RED));
            return;
        }

        PlayerInventory inv = player.getInventory();
        if (slotIndex < 0 || slotIndex >= inv.getSize()) {
            player.sendMessage(Component.text("슬롯이 올바르지 않습니다.", NamedTextColor.RED));
            return;
        }

        ItemStack item = inv.getItem(slotIndex);
        if (item == null || item.getType() == Material.AIR) {
            player.sendMessage(Component.text("아이템을 찾을 수 없습니다.", NamedTextColor.RED));
            return;
        }

        EnhanceInfo.Profile profile = EnhanceInfo.match(item);
        if (profile == null) {
            player.sendMessage(Component.text("강화 가능한 장비가 아닙니다.", NamedTextColor.RED));
            return;
        }

        AdminPresetSession session = new AdminPresetSession(player.getUniqueId(), slotIndex, profile);
        ADMIN_PRESET_SESSIONS.put(player.getUniqueId(), session);

        player.sendMessage(Component.text("관리자 강화 설정을 시작합니다.", NamedTextColor.GOLD).decorate(TextDecoration.BOLD));
        player.sendMessage(Component.text("취소하려면 채팅에 취소 입력", NamedTextColor.GRAY));
        sendNextAdminPresetPrompt(player, session);
    }

    private static void sendNextAdminPresetPrompt(Player player, AdminPresetSession session) {
        if (player == null || session == null)
            return;

        if (!session.isEnergyStep()) {
            EnhanceInfo.Res res = session.currentRes();
            if (res == null)
                return;

            player.sendMessage(
                    Component.text("[관리자 설정] ", NamedTextColor.RED).decorate(TextDecoration.BOLD)
                            .append(Component.text(res.ko + " 강화 레벨을 입력하세요. (0~" + session.profile.maxLevel + ")",
                                    NamedTextColor.YELLOW)));
            return;
        }

        player.sendMessage(
                Component.text("[관리자 설정] ", NamedTextColor.RED).decorate(TextDecoration.BOLD)
                        .append(Component.text("에너지 레벨을 입력하세요. (1~6)", NamedTextColor.LIGHT_PURPLE)));
    }

    @EventHandler
    public void onAdminPresetChat(AsyncPlayerChatEvent e) {
        Player player = e.getPlayer();
        AdminPresetSession session = ADMIN_PRESET_SESSIONS.get(player.getUniqueId());
        if (session == null)
            return;

        e.setCancelled(true);
        String msg = e.getMessage() == null ? "" : e.getMessage().trim();

        if (msg.equalsIgnoreCase("취소")) {
            ADMIN_PRESET_SESSIONS.remove(player.getUniqueId());
            Bukkit.getScheduler().runTask(plugin,
                    () -> player.sendMessage(Component.text("관리자 강화 설정이 취소되었습니다.", NamedTextColor.RED)));
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> handleAdminPresetInput(player, msg));
    }

    private static void handleAdminPresetInput(Player player, String input) {
        if (plugin == null || player == null)
            return;

        AdminPresetSession session = ADMIN_PRESET_SESSIONS.get(player.getUniqueId());
        if (session == null)
            return;

        PlayerInventory inv = player.getInventory();
        if (session.slotIndex < 0 || session.slotIndex >= inv.getSize()) {
            ADMIN_PRESET_SESSIONS.remove(player.getUniqueId());
            player.sendMessage(Component.text("슬롯이 올바르지 않아 취소되었습니다.", NamedTextColor.RED));
            return;
        }

        ItemStack item = inv.getItem(session.slotIndex);
        if (item == null || item.getType() == Material.AIR) {
            ADMIN_PRESET_SESSIONS.remove(player.getUniqueId());
            player.sendMessage(Component.text("아이템이 없어져 취소되었습니다.", NamedTextColor.RED));
            return;
        }

        EnhanceInfo.Profile liveProfile = EnhanceInfo.match(item);
        if (liveProfile == null || !liveProfile.id.equals(session.profile.id)) {
            ADMIN_PRESET_SESSIONS.remove(player.getUniqueId());
            player.sendMessage(Component.text("아이템 종류가 바뀌어 취소되었습니다.", NamedTextColor.RED));
            return;
        }

        int value;
        try {
            value = Integer.parseInt(input);
        } catch (NumberFormatException ex) {
            player.sendMessage(Component.text("숫자만 입력하세요.", NamedTextColor.RED));
            sendNextAdminPresetPrompt(player, session);
            return;
        }

        if (!session.isEnergyStep()) {
            if (value < 0 || value > session.profile.maxLevel) {
                player.sendMessage(
                        Component.text("0 ~ " + session.profile.maxLevel + " 사이 숫자를 입력하세요.", NamedTextColor.RED));
                sendNextAdminPresetPrompt(player, session);
                return;
            }

            EnhanceInfo.Res res = session.currentRes();
            session.levels.put(res, value);
            session.step++;
            sendNextAdminPresetPrompt(player, session);
            return;
        }

        if (value < 1 || value > 6) {
            player.sendMessage(Component.text("에너지 레벨은 1 ~ 6만 가능합니다.", NamedTextColor.RED));
            sendNextAdminPresetPrompt(player, session);
            return;
        }

        session.energyLevel = value;
        session.step++;

        applyAdminPreset(player, session, item);
        ADMIN_PRESET_SESSIONS.remove(player.getUniqueId());
    }

    private static void applyAdminPreset(Player player, AdminPresetSession session, ItemStack item) {
        EnhanceInfo.Profile profile = session.profile;
        if (profile == null || item == null)
            return;

        EnhanceInfo.ensure(item, profile);

        for (EnhanceInfo.Res res : profile.resources) {
            int lvl = session.levels.getOrDefault(res, 0);
            int val = profile.valueForLevel(res, lvl);
            EnhanceInfo.setLevelAndValue(item, profile, res, lvl, val);

            if (lvl > 0) {
                profile.applyUpgrade(item, res);
            }
        }

        setEnergyLevelDirect(item, session.energyLevel);

        EnhanceInfo.recomputeTotalAndLore(item, profile);
        player.getInventory().setItem(session.slotIndex, item);
        refreshPlayerStats(player);

        player.sendMessage(Component.text("관리자 강화 설정이 적용되었습니다.", NamedTextColor.GREEN).decorate(TextDecoration.BOLD));
        openEnhanceMenuDialog(player, session.slotIndex);
    }

    private static void setEnergyLevelDirect(ItemStack item, int level) {
        if (plugin == null || item == null)
            return;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        NamespacedKey lvlKey = new NamespacedKey(plugin, "energy_level");
        NamespacedKey expKey = new NamespacedKey(plugin, "energy_exp");

        int finalLevel = Math.max(1, Math.min(6, level));
        pdc.set(lvlKey, PersistentDataType.INTEGER, finalLevel);
        pdc.set(expKey, PersistentDataType.INTEGER, 0);

        item.setItemMeta(meta);
    }
}
