package org.y0x79min.rPG_Server.enhanced;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.datacomponent.DataComponentTypes;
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
import org.bukkit.block.data.Levelled;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.BlockDataMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.y0x79min.rPG_Server.PlayerStateManager;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public final class EquipmentAbsorb implements Listener {

    private static RPG_Server plugin;
    private static final Map<UUID, AbsorbSession> SESSIONS = new ConcurrentHashMap<>();
    private static final int MAX_ENERGY_LINES = 6;
    private static final String KEY_DEDICATED_MATERIAL = "absorb_dedicated_material";
    private static final String KEY_DEDICATED_ID = "absorb_dedicated_id";
    private static final String KEY_DEDICATED_RES_PREFIX = "absorb_res_";
    private static final DecimalFormat MONEY_FORMAT;

    static {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.KOREA);
        symbols.setGroupingSeparator('¸');
        MONEY_FORMAT = new DecimalFormat("#,###", symbols);
    }

    public static void init(RPG_Server pl) {
        plugin = pl;
        Bukkit.getPluginManager().registerEvents(new EquipmentAbsorb(), pl);
    }

    public static ItemStack createDedicatedMaterial(EnumMap<EnhanceInfo.Res, Integer> resources,
            int energyLevel,
            List<DedicatedEnergySpec> energySpecs) {
        ItemStack item = new ItemStack(Material.ENCHANTED_BOOK, 1);
        item.setData(DataComponentTypes.MAX_STACK_SIZE, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return item;

        int level = clampEnergyLevel(energyLevel);
        applyLightDisplayData(item, level);
        meta = item.getItemMeta();
        if (meta == null)
            return item;

        PersistentDataContainer dc = meta.getPersistentDataContainer();
        dc.set(key(KEY_DEDICATED_MATERIAL), PersistentDataType.BYTE, (byte) 1);
        dc.set(key(KEY_DEDICATED_ID), PersistentDataType.STRING, UUID.randomUUID().toString());
        dc.set(key("energy_level"), PersistentDataType.INTEGER, level);
        dc.set(key("energy_exp"), PersistentDataType.INTEGER, 0);

        for (EnhanceInfo.Res res : DedicatedEnhanceResource.ORDER) {
            int value = Math.max(0, resources == null ? 0 : resources.getOrDefault(res, 0));
            dc.set(dedicatedResourceKey(res), PersistentDataType.INTEGER, value);
        }

        int line = 1;
        if (energySpecs != null) {
            for (DedicatedEnergySpec spec : energySpecs) {
                if (spec == null || spec.stat() == null || line > MAX_ENERGY_LINES)
                    continue;
                int chance = spec.good() ? 3 : 1;
                double value = energyValue(spec.stat(), level, chance);
                dc.set(key("energy_" + spec.stat().id + "_" + line), PersistentDataType.DOUBLE, value);
                dc.set(key("energy_" + spec.stat().id + "_" + line + "_c"), PersistentDataType.INTEGER, chance);
                line++;
            }
        }

        meta.displayName(legacy("§e§l흡수강화 전용재료"));
        meta.setItemModel(NamespacedKey.minecraft("light"));
        meta.lore(dedicatedMaterialLore(resources, level, energySpecs));
        item.setItemMeta(meta);
        return item;
    }

    public record DedicatedEnergySpec(SpecialEnchant.EStat stat, boolean good) {
    }

    public static void open(Player player, int targetSlot) {
        if (plugin == null || player == null)
            return;

        ItemStack target = getSlotItem(player, targetSlot);
        if (target == null) {
            player.sendMessage(legacy("§c흡수 대상 장비를 찾을 수 없습니다."));
            return;
        }

        if (!isSingleItemOrWarn(player, target))
            return;

        EnhanceInfo.Profile targetProfile = EnhanceInfo.match(target);
        if (targetProfile == null) {
            player.sendMessage(legacy("§c강화 가능한 장비가 아닙니다."));
            return;
        }

        if (!EnhanceInfo.hasOwnerTag(target)) {
            Enchant.openFirstBindConfirmDialog(player, targetSlot,
                    legacy("§c해당 아이템을 장비 흡수하면 아이템 이름이 §f§l"
                            + EnhanceInfo.previewBoundName(player, target)
                            + "§c로 변경되고 귀속 상태가 됩니다.\n"
                            + "§c⚠ §e§l귀속상태가 되면 교환이 불가능 합니다.§7(캐시로 해제 가능) §c⚠"),
                    () -> openSelectInventory(player, targetSlot),
                    () -> Enchant.openEnhanceMenuFromOutside(player, targetSlot));
            return;
        }

        openSelectInventory(player, targetSlot);
    }

    private static void openSelectInventory(Player player, int targetSlot) {
        ItemStack target = getSlotItem(player, targetSlot);
        EnhanceInfo.Profile targetProfile = EnhanceInfo.match(target);
        if (target == null || targetProfile == null)
            return;

        AbsorbSession session = new AbsorbSession(player.getUniqueId(), targetSlot, target.clone(), targetProfile);
        session.state = AbsorbState.SELECTING;
        SESSIONS.put(player.getUniqueId(), session);

        List<MaterialCandidate> candidates = collectMaterialCandidates(player, session);
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(legacy("§7흡수 대상"), 520));
        body.add(DialogBody.item(target.clone()).build());

        if (candidates.isEmpty()) {
            body.add(DialogBody.plainMessage(legacy("§8선택 가능한 흡수 재료가 없습니다."), 520));
        } else {
            body.add(DialogBody.plainMessage(legacy("§e§l흡수 재료 선택"), 520));
            for (MaterialCandidate candidate : candidates) {
                body.add(DialogBody.item(
                        candidate.preview().clone(),
                        DialogBody.plainMessage(buildSelectLine(player, session, candidate), 180),
                        true,
                        true,
                        20,
                        20));
            }
        }

        DialogBase base = DialogBase.builder(legacy("§6§l장비 흡수 재료 선택"))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        ActionButton cancel = ActionButton.builder(legacy("§7취소"))
                .width(80)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl) {
                        SESSIONS.remove(pl.getUniqueId());
                        Bukkit.getScheduler().runTask(plugin,
                                () -> Enchant.openEnhanceMenuFromOutside(pl, targetSlot));
                    }
                    aud.closeDialog();
                })))
                .build();

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.notice(cancel))));
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player player = e.getPlayer();
        AbsorbSession session = SESSIONS.get(player.getUniqueId());
        if (session == null)
            return;

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline())
                return;
            if (session.state == AbsorbState.RUNNING)
                openProgressDialog(player, session);
            if (session.state == AbsorbState.ENERGY_CHOICE)
                openEnergyChoiceDialog(player, session, null);
        }, 20L);
    }

    private static List<MaterialCandidate> collectMaterialCandidates(Player player, AbsorbSession session) {
        List<MaterialCandidate> result = new ArrayList<>();
        PlayerInventory inv = player.getInventory();
        ItemStack[] storage = inv.getStorageContents();

        for (int i = 0; i < storage.length; i++) {
            addMaterialCandidate(player, session, result, MaterialRef.storage(i));
        }

        addMaterialCandidate(player, session, result, MaterialRef.offHand());

        if (EnhanceInfo.isArmorProfile(session.targetProfile)) {
            addMaterialCandidate(player, session, result, MaterialRef.helmet());
            addMaterialCandidate(player, session, result, MaterialRef.chestplate());
            addMaterialCandidate(player, session, result, MaterialRef.leggings());
            addMaterialCandidate(player, session, result, MaterialRef.boots());
        }

        return result;
    }

    private static void addMaterialCandidate(Player player,
            AbsorbSession session,
            List<MaterialCandidate> result,
            MaterialRef ref) {
        ItemStack target = getSlotItem(player, session.targetSlot);
        ItemStack material = ref.get(player);
        String fail = validateMaterial(player, session.targetSlot, ref, target, material, false);
        if (fail != null)
            return;

        EnhanceInfo.Profile targetProfile = EnhanceInfo.match(target);
        EnhanceInfo.Profile materialProfile = isDedicatedAbsorbMaterial(material) ? null : EnhanceInfo.match(material);
        AbsorbPlan plan = buildPlan(target, targetProfile, material, materialProfile);
        boolean materialHasEnergyLine = hasEnergyLines(material);
        if (!plan.hasAnyAttempt() && !materialHasEnergyLine)
            return;

        result.add(new MaterialCandidate(ref, material.clone(), plan, materialProfile));
    }

    private static Component buildSelectLine(Player player, AbsorbSession session, MaterialCandidate candidate) {
        Component action = Component.text("\n§a§l[흡수재료 선택]")
                .decorate(TextDecoration.BOLD)
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;

                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> handleMaterialPick(pl, session, candidate.ref()));
                }));

        ItemStack item = candidate.preview();
        String kind = isDedicatedAbsorbMaterial(item) ? "전용재료" : "장비재료";
        return Component.text(candidate.ref().display() + " ", NamedTextColor.GRAY)
                .append(Component.text(kind + " ", NamedTextColor.YELLOW))
                .append(Component.text("예상비용 " + formatMoney(candidate.plan().totalMoneyCost) + "💰  ",
                        NamedTextColor.AQUA))
                .append(action);
    }

    private static void handleMaterialPick(Player player, AbsorbSession session, MaterialRef materialRef) {
        if (session == null || SESSIONS.get(player.getUniqueId()) != session)
            return;
        ItemStack target = getSlotItem(player, session.targetSlot);
        ItemStack material = materialRef.get(player);

        String fail = validateMaterial(player, session.targetSlot, materialRef, target, material);
        if (fail != null) {
            player.sendMessage(legacy("§c" + fail));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f, 0.7f);
            openSelectInventory(player, session.targetSlot);
            return;
        }

        EnhanceInfo.Profile targetProfile = EnhanceInfo.match(target);
        EnhanceInfo.Profile materialProfile = isDedicatedAbsorbMaterial(material) ? null : EnhanceInfo.match(material);
        AbsorbPlan plan = buildPlan(target, targetProfile, material, materialProfile);
        boolean materialHasEnergyLine = hasEnergyLines(material);

        if (!plan.hasAnyAttempt() && !materialHasEnergyLine) {
            player.sendMessage(legacy("§c재료에서 원본 장비에 강화 시도할 수 있는 자원이나 에너지가 나오지 않습니다."));
            openSelectInventory(player, session.targetSlot);
            return;
        }

        session.materialRef = materialRef;
        session.materialClone = material.clone();
        session.materialProfile = materialProfile;
        session.plan = plan;
        session.cost = plan.totalMoneyCost;
        session.state = AbsorbState.CONFIRMING;

        openConfirmDialog(player, session, null);
    }

    private static String validateMaterial(Player player, int targetSlot, MaterialRef materialRef, ItemStack target,
            ItemStack material) {
        return validateMaterial(player, targetSlot, materialRef, target, material, true);
    }

    private static String validateMaterial(Player player, int targetSlot, MaterialRef materialRef, ItemStack target,
            ItemStack material, boolean warnStacked) {
        if (target == null || target.getType().isAir())
            return "흡수 대상 장비를 찾을 수 없습니다.";
        if (material == null || material.getType().isAir())
            return "흡수 재료 장비를 찾을 수 없습니다.";
        if (materialRef == null)
            return "흡수 재료 위치를 찾을 수 없습니다.";
        if (materialRef.isSameTargetSlot(targetSlot))
            return "흡수 대상 장비 자신은 재료로 사용할 수 없습니다.";
        boolean singleTarget = warnStacked ? isSingleItemOrWarn(player, target) : isSingleItem(target);
        boolean singleMaterial = warnStacked ? isSingleItemOrWarn(player, material) : isSingleItem(material);
        if (!singleTarget || !singleMaterial)
            return "겹쳐진 아이템은 사용할 수 없습니다.";

        EnhanceInfo.Profile tp = EnhanceInfo.match(target);
        if (tp == null)
            return "강화 가능한 장비만 흡수할 수 있습니다.";

        boolean dedicatedMaterial = isDedicatedAbsorbMaterial(material);
        EnhanceInfo.Profile mp = dedicatedMaterial ? null : EnhanceInfo.match(material);
        if (!dedicatedMaterial && mp == null)
            return "강화 가능한 장비만 흡수할 수 있습니다.";

        if (!dedicatedMaterial) {
            boolean targetWeapon = EnhanceInfo.isWeaponProfile(tp);
            boolean materialWeapon = EnhanceInfo.isWeaponProfile(mp);
            boolean targetArmor = EnhanceInfo.isArmorProfile(tp);
            boolean materialArmor = EnhanceInfo.isArmorProfile(mp);

            if (targetWeapon != materialWeapon || targetArmor != materialArmor) {
                return "무기는 무기류끼리, 방어구는 방어구류끼리만 흡수할 수 있습니다.";
            }

            if (!new HashSet<>(tp.resources).equals(new HashSet<>(mp.resources))) {
                return "흡수 대상과 재료 장비의 강화 자원 종류가 같아야 합니다.";
            }

            if (EnhanceInfo.hasOwnerTag(material) && !EnhanceInfo.isOwnedBy(material, player.getUniqueId())) {
                return "재료 장비가 다른 플레이어에게 귀속되어 있습니다.";
            }
        }

        boolean anyEnhanced = false;
        for (EnhanceInfo.Res res : tp.resources) {
            int amount = dedicatedMaterial
                    ? dedicatedResourceAmount(material, res)
                    : EnhanceInfo.snapshot(material, mp).level(res);
            if (amount > 0) {
                anyEnhanced = true;
                break;
            }
        }
        if (!anyEnhanced && !hasEnergyLines(material))
            return "재료는 최소 1개 이상의 자원 또는 에너지가 있어야 합니다.";

        return null;
    }

    private static AbsorbPlan buildPlan(ItemStack target,
            EnhanceInfo.Profile targetProfile,
            ItemStack material,
            EnhanceInfo.Profile materialProfile) {
        EnhanceInfo.Snapshot targetSnap = EnhanceInfo.snapshot(target, targetProfile);

        AbsorbPlan plan = new AbsorbPlan();

        for (EnhanceInfo.Res res : targetProfile.resources) {
            int targetLevel = targetSnap.level(res);
            boolean dedicatedMaterial = isDedicatedAbsorbMaterial(material);
            int extracted = dedicatedMaterial
                    ? dedicatedResourceAmount(material, res)
                    : sumCostFromZeroToLevel(EnhanceInfo.snapshot(material, materialProfile).level(res));

            ResourcePlan rp = new ResourcePlan(res, targetLevel, extracted);
            int previewLevel = targetLevel;
            int left = extracted;

            while (previewLevel < targetProfile.maxLevel) {
                int need = previewLevel + 1;
                if (left < need)
                    break;
                left -= need;
                rp.attempts++;
                rp.moneyCost += Math.max(0, previewLevel);
                previewLevel++;
            }

            rp.bestLevel = previewLevel;
            plan.resources.add(rp);
            plan.totalMoneyCost += rp.moneyCost;
        }

        return plan;
    }

    private static int sumCostFromZeroToLevel(int level) {
        if (level <= 0)
            return 0;
        return level * (level + 1) / 2;
    }

    private static void openConfirmDialog(Player player, AbsorbSession session, String warn) {
        ItemStack target = getSlotItem(player, session.targetSlot);
        ItemStack material = session.materialRef == null ? null : session.materialRef.get(player);
        if (target == null || material == null || session.plan == null)
            return;

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(legacy("§7┌─ §f§l원본 아이템 §a§l(강화 대상) §7─┐"), 520));
        body.add(DialogBody.item(target.clone()).build());
        body.add(DialogBody.plainMessage(legacy("\n\n§7┌─ §f§l재료 아이템 §c§l(소멸)§7─┐"), 520));
        body.add(DialogBody.item(material.clone()).build());
        body.add(DialogBody.plainMessage(legacy("§7재료에서 추출한 자원량으로 강화 시도시 §f[§a원본 보다 하락하진 않음§f]"), 520));

        Component resourcePreviewText = Component.text("         [자원 별 추출 개수]", NamedTextColor.YELLOW)
                .decorate(TextDecoration.BOLD)
                .append(Component.text("          ", NamedTextColor.DARK_GRAY))
                .append(Component.text("[흡수 시 최소, 최대 결과]                          ", NamedTextColor.YELLOW)
                        .decorate(TextDecoration.BOLD));

        boolean hasResourcePreviewLine = false;

        for (ResourcePlan rp : session.plan.resources) {
            if (rp.extracted <= 0 && rp.attempts <= 0)
                continue;

            hasResourcePreviewLine = true;

            int up = Math.max(0, rp.bestLevel - rp.beforeLevel);

            String leftVisible = "[" + rp.res.ko + "] "
                    + rp.extracted;

            String resultVisible = rp.beforeLevel + " ~ " + rp.bestLevel + "강";

            resourcePreviewText = resourcePreviewText
                    .append(Component.newline())

                    // 왼쪽: [자원이름] n아이콘
                    .append(resourceBracketName(rp.res))
                    .append(Component.text(" ", NamedTextColor.GRAY))
                    .append(Component.text(String.valueOf(rp.extracted), NamedTextColor.WHITE)
                            .decorate(TextDecoration.BOLD))
                    .append(resSprite(rp.res))

                    // 왼쪽 영역 최소 15자 맞춤
                    .append(Component.text(spacesToMinWidth(leftVisible, 15), NamedTextColor.DARK_GRAY))

                    // 오른쪽: n ~ n강
                    .append(Component.text(String.valueOf(rp.beforeLevel), NamedTextColor.GREEN)
                            .decorate(TextDecoration.BOLD))
                    .append(Component.text(" ~ ", NamedTextColor.GRAY))
                    .append(Component.text(String.valueOf(rp.bestLevel), NamedTextColor.GREEN)
                            .decorate(TextDecoration.BOLD))
                    .append(Component.text("강", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))

                    // [ 최대 +n강 ]
                    .append(maxUpText(up).decorate(TextDecoration.BOLD))

                    // 오른쪽 결과 영역 최소 20자 맞춤
                    .append(Component.text(spacesToMinWidth(resultVisible, 20), NamedTextColor.DARK_GRAY));
        }

        if (hasResourcePreviewLine) {
            body.add(DialogBody.plainMessage(resourcePreviewText, 520));
        }

        EnergySnapshot targetEnergy = readEnergySnapshot(target);
        EnergySnapshot materialEnergy = readEnergySnapshot(material);
        boolean materialHasEnergyLine = !materialEnergy.lines.isEmpty();

        if (!hasResourcePreviewLine && materialHasEnergyLine) {
            body.add(DialogBody.plainMessage(legacy("§7재료템의 강화 상태로는 자원강화에 쓸 자원이 나오지 않습니다."), 520));
        }

        if (materialHasEnergyLine) {
            String countRange = energyPickCountRange(targetEnergy, materialEnergy);
            body.add(DialogBody.plainMessage(legacy(
                    "§b§l[ 에너지 흡수 안내 ]\n"
                            + "§f강화 템과 재료템의 에너지들을 수치 없이 모두 나열한 뒤,\n"
                            + "§e" + countRange + "개§f의 에너지가 랜덤으로 부여됩니다.\n"
                            + "§7흡수 후 원본 아이템의 에너지를 유지할지, 랜덤으로 정해진 에너지를 선택할지 정할 수 있습니다."),
                    520));
        }

        body.add(DialogBody.plainMessage(legacy(
                "§c§l[ 형판 강화 안내 ]\n"
                        + "§f재료의 형판은 사라지니 미리 추출해두세요\n"
                        + "§c복구되지않습니다."),
                520));

        DialogBase base = DialogBase.builder(legacy("§6§l장비 흡수 확인"))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        ActionButton absorb = ActionButton.builder(legacy("§a§l흡수 하기 §f[ §c-" + formatMoney(session.cost) + "💰 §f]"))
                .width(170)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> startAbsorb(pl, session));
                })))
                .build();

        ActionButton cancel = ActionButton.builder(legacy("§7취소"))
                .width(80)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    SESSIONS.remove(pl.getUniqueId());
                    Bukkit.getScheduler().runTask(plugin,
                            () -> Enchant.openEnhanceMenuFromOutside(pl, session.targetSlot));
                })))
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.confirmation(absorb, cancel)));

        player.showDialog(dialog);
    }

    private static String spacesToMinWidth(String visibleText, int minWidth) {
        int len = visibleText == null ? 0 : visibleText.length();
        int spaces = Math.max(1, minWidth - len);
        return " ".repeat(spaces);
    }

    private static Component maxUpText(int up) {
        return Component.text("[", NamedTextColor.GRAY)
                .append(Component.text("최대 ", NamedTextColor.DARK_GRAY))
                .append(Component.text(up + "회", NamedTextColor.GRAY))
                .append(Component.text(" 성공가능", NamedTextColor.DARK_GRAY))
                .append(Component.text("]", NamedTextColor.GRAY));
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

    private static TextColor resTextColor(EnhanceInfo.Res res) {
        return switch (res) {
            case WOOD -> TextColor.fromHexString("#55FF55");
            case STONE -> TextColor.fromHexString("#AAAAAA");
            case COPPER -> TextColor.fromHexString("#FFAA00");
            case IRON -> TextColor.fromHexString("#FFFFFF");
            case GOLD -> TextColor.fromHexString("#FFFF55");
            case DIAMOND -> TextColor.fromHexString("#55FFFF");
            case NETHER -> TextColor.fromHexString("#FF55FF");
            case LEATHER -> TextColor.fromHexString("#D29B5F");
        };
    }

    private static Component resourceBracketName(EnhanceInfo.Res res) {
        return Component.text("[", NamedTextColor.WHITE).decorate(TextDecoration.BOLD)
                .append(Component.text(res.ko, resTextColor(res)).decorate(TextDecoration.BOLD))
                .append(Component.text("]", NamedTextColor.WHITE).decorate(TextDecoration.BOLD));
    }

    private static void startAbsorb(Player player, AbsorbSession session) {
        if (session == null || session.state != AbsorbState.CONFIRMING)
            return;

        ItemStack target = getSlotItem(player, session.targetSlot);
        ItemStack material = session.materialRef == null ? null : session.materialRef.get(player);
        String fail = validateMaterial(player, session.targetSlot, session.materialRef, target, material);
        if (fail != null) {
            openConfirmDialog(player, session, fail);
            return;
        }

        if (getMoney(player) < session.cost) {
            SESSIONS.remove(player.getUniqueId());
            player.closeDialog();
            player.sendMessage(legacy("§c골드가 부족합니다. 필요 금액: §f" + formatMoney(session.cost) + "💰"));
            return;
        }

        // 실제 돈 차감/재료 소모/원본 변경은 비동기 계산이 끝난 뒤 한 번에 처리함.
        // 계산 중 서버가 꺼지면 원본/재료/돈이 그대로 남도록 하기 위함.
        session.state = AbsorbState.RUNNING;
        session.results.clear();
        session.runningStartedAt = System.currentTimeMillis();
        openProgressDialog(player, session);

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> runResourceSimulation(player.getUniqueId(), session));
    }

    private static void runResourceSimulation(UUID playerId, AbsorbSession session) {
        for (ResourcePlan rp : session.plan.resources) {
            ResourceResult rr = simulateResource(session.targetProfile, rp);
            session.results.put(rp.res, rr);

            Bukkit.getScheduler().runTask(plugin, () -> {
                Player online = Bukkit.getPlayer(playerId);
                if (online != null && online.isOnline() && SESSIONS.get(playerId) == session) {
                    openProgressDialog(online, session);
                }
            });
        }

        Bukkit.getScheduler().runTask(plugin, () -> finishResourceSimulation(playerId, session));
    }

    private static ResourceResult simulateResource(EnhanceInfo.Profile profile, ResourcePlan rp) {
        int current = rp.beforeLevel;
        int left = rp.extracted;
        int success = 0;
        int keep = 0;

        while (current < profile.maxLevel) {
            int need = current + 1;
            if (left < need)
                break;
            left -= need;

            int chance = EnhanceInfo.calcEnhanceSuccessChance(current, profile.maxLevel);
            boolean ok = ThreadLocalRandom.current().nextInt(100) < chance;
            if (ok) {
                current++;
                success++;
                continue;
            }

            keep++;
        }

        return new ResourceResult(rp.res, rp.beforeLevel, current, success, keep);
    }

    private static void finishResourceSimulation(UUID playerId, AbsorbSession session) {
        Player player = Bukkit.getPlayer(playerId);
        if (player == null || !player.isOnline())
            return;
        if (SESSIONS.get(playerId) != session)
            return;

        ItemStack target = getSlotItem(player, session.targetSlot);
        ItemStack material = session.materialRef == null ? null : session.materialRef.get(player);

        String fail = validateMaterial(player, session.targetSlot, session.materialRef, target, material);
        if (fail != null) {
            SESSIONS.remove(playerId);
            player.sendMessage(legacy("§c흡수 완료 적용 실패: " + fail));
            return;
        }

        if (getMoney(player) < session.cost || !takeMoney(player, session.cost)) {
            SESSIONS.remove(playerId);
            player.sendMessage(legacy("§c흡수 완료 시점에 골드가 부족해서 적용되지 않았습니다. 필요 금액: §f" + formatMoney(session.cost) + "💰"));
            return;
        }

        // 완료 적용 시점에 재료템 소멸
        session.materialRef.set(player, null);

        EnhanceInfo.ensure(target, session.targetProfile);
        EnhanceInfo.bindOwner(player, target);

        for (ResourcePlan rp : session.plan.resources) {
            ResourceResult rr = session.results.get(rp.res);
            if (rr == null)
                continue;
            int value = session.targetProfile.valueForLevel(rp.res, rr.afterLevel);
            EnhanceInfo.setLevelAndValue(target, session.targetProfile, rp.res, rr.afterLevel, value);
            if (rr.afterLevel > rr.beforeLevel) {
                session.targetProfile.applyUpgrade(target, rp.res);
            }
        }

        EnhanceInfo.recomputeTotalAndLore(target, session.targetProfile);
        session.mixedEnergy = rollMixedEnergy(target, session.targetProfile, session.materialClone,
                session.materialProfile);
        session.state = AbsorbState.ENERGY_CHOICE;

        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.8f, 1.3f);
        openEnergyChoiceDialog(player, session, null);
    }

    private static void openProgressDialog(Player player, AbsorbSession session) {
        List<DialogBody> body = new ArrayList<>();

        body.add(DialogBody.plainMessage(legacy("§e§l자원 흡수 진행중"), 520));
        body.add(DialogBody.item(namedItem(Material.BARRIER, "§c강화 진행중입니다")).build());

        StringBuilder progressText = new StringBuilder();

        for (ResourcePlan rp : session.plan.resources) {
            ResourceResult rr = session.results.get(rp.res);

            if (!progressText.isEmpty()) {
                progressText.append("\n");
            }

            if (rr == null) {
                progressText
                        .append("§7")
                        .append(rp.res.ko)
                        .append(" 강화 진행중 ...");
            } else {
                progressText
                        .append("§f")
                        .append(rr.res.ko)
                        .append(" §e")
                        .append(rr.beforeLevel)
                        .append("강 §7→ §a")
                        .append(rr.afterLevel)
                        .append("강 §f[§2성공 ")
                        .append(rr.success)
                        .append(" §7/ §f유지 ")
                        .append(rr.keep)
                        .append("§f]");
            }
        }

        if (!progressText.isEmpty()) {
            body.add(DialogBody.plainMessage(legacy(progressText.toString()), 520));
        }

        DialogBase base = DialogBase.builder(legacy("§6§l장비 흡수"))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(false)
                .body(body)
                .build();

        ActionButton wait = ActionButton.builder(legacy("§7흡수 진행중 ..."))
                .width(140)
                .action(null)
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(wait), null, 1)));

        player.showDialog(dialog);
    }

    private static String resourceNameVisible(EnhanceInfo.Res res) {
        return "[" + res.ko + "]";
    }

    private static String resourceNamePadding(EnhanceInfo.Res res, int minWidth) {
        return spacesToMinWidth(resourceNameVisible(res), minWidth);
    }

    private static void openEnergyChoiceDialog(Player player, AbsorbSession session, String warn) {
        ItemStack target = getSlotItem(player, session.targetSlot);
        if (target == null)
            return;

        EnergySnapshot keep = readEnergySnapshot(target);
        EnergySnapshot mixed = session.mixedEnergy == null
                ? rollMixedEnergy(target, session.targetProfile, session.materialClone, session.materialProfile)
                : session.mixedEnergy;

        session.mixedEnergy = mixed;

        PowerPair power = comparePower(player, target, mixed);

        List<String> left = energyDisplayLines(keep.lines);
        List<String> right = energyDisplayLines(mixed.lines);
        int rows = Math.max(left.size(), right.size());

        List<DialogBody> body = new ArrayList<>();

        StringBuilder resourceResultText = new StringBuilder();

        resourceResultText.append("§7[ §e§l자원 흡수 결과 §7]\n");

        if (session.plan == null || session.plan.resources.isEmpty()) {
            resourceResultText.append("\n§8자원 흡수 결과가 없습니다.");
        } else {
            for (ResourcePlan rp : session.plan.resources) {
                ResourceResult rr = session.results.get(rp.res);

                if (rp.extracted <= 0 && rp.attempts <= 0 && rr == null)
                    continue;

                resourceResultText.append("\n");

                if (rr == null) {
                    resourceResultText
                            .append("§7[")
                            .append(rp.res.ko)
                            .append("] 강화 결과 없음");
                    continue;
                }
                String nameVisible = "[" + rr.res.ko + "]";

                String levelVisible = rr.beforeLevel + "강 → " + rr.afterLevel + "강";

                String countVisible = "[성공 " + rr.success
                        + " / 유지 " + rr.keep + "]";

                resourceResultText
                        .append("§f[")
                        .append(resLegacyColor(rr.res))
                        .append(rr.res.ko)
                        .append("§f]")

                        // [나무], [다이아], [네더] 부분 최소 폭 맞춤
                        .append(spacesToMinWidth(nameVisible, 8))

                        .append("§e")
                        .append(rr.beforeLevel)
                        .append("강 §7→ §2")
                        .append(rr.afterLevel)
                        .append("강")

                        // n강 → n강 부분 최소 폭 맞춤
                        .append(spacesToMinWidth(levelVisible, 13))

                        .append("§f[")
                        .append("§a성공 ")
                        .append(rr.success)
                        .append(" §7/ §f유지 ")
                        .append(rr.keep)
                        .append("§f]")

                        // 뒤쪽도 필요하면 유지
                        .append(spacesToMinWidth(countVisible, 30));
            }
        }

        body.add(DialogBody.plainMessage(legacy(resourceResultText.toString()), 520));

        StringBuilder energyResultText = new StringBuilder();

        energyResultText
                .append(" \n")
                .append("§7[ §e§l에너지 흡수 결과 §7]\n")
                .append("§f원본 에너지와 흡수 후 에너지 중 하나를 선택하세요.\n\n")
                .append("§9§l에너지 Lv.")
                .append(keep.level)
                .append("[원본]          §b§l에너지 Lv.")
                .append(mixed.level)
                .append("[흡수 후]");

        for (int i = 0; i < rows; i++) {
            String l = i < left.size() ? left.get(i) : "";
            String r = i < right.size() ? right.get(i) : "";

            energyResultText
                    .append("\n")
                    .append(padRight(l, 30))
                    .append(r);
        }

        energyResultText
                .append("\n")
                .append("§c🗡 ")
                .append(power.keepPower)
                .append("                  §c🗡 ")
                .append(power.applyPower)
                .append(" §f(")
                .append(formatPowerDelta(power.applyPower - power.keepPower))
                .append("§f)");

        body.add(DialogBody.plainMessage(legacy(energyResultText.toString()), 520));

        if (warn != null && !warn.isBlank()) {
            body.add(DialogBody.plainMessage(legacy("§c" + warn), 520));
        }

        DialogBase base = DialogBase.builder(legacy("§6§l장비 흡수 완료"))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(false)
                .body(body)
                .build();

        ActionButton keepBtn = ActionButton.builder(legacy("§3§l원본 에너지 선택"))
                .width(150)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;

                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> finishAbsorbWithEnergyChoice(pl, session, false));
                })))
                .build();

        ActionButton applyBtn = ActionButton.builder(legacy("§b§l흡수 후 에너지 선택"))
                .width(160)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;

                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> finishAbsorbWithEnergyChoice(pl, session, true));
                })))
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(keepBtn, applyBtn), null, 2)));

        player.showDialog(dialog);
    }

    private static String resLegacyColor(EnhanceInfo.Res res) {
        return switch (res) {
            case WOOD -> "§a§l";
            case STONE -> "§7§l";
            case COPPER -> "§6§l";
            case IRON -> "§f§l";
            case GOLD -> "§e§l";
            case DIAMOND -> "§b§l";
            case NETHER -> "§d§l";
            case LEATHER -> "§6§l";
        };
    }

    private static void finishAbsorbWithEnergyChoice(Player player, AbsorbSession session, boolean applyMixed) {
        if (session == null || SESSIONS.get(player.getUniqueId()) != session)
            return;
        ItemStack target = getSlotItem(player, session.targetSlot);
        if (target == null) {
            SESSIONS.remove(player.getUniqueId());
            return;
        }

        if (applyMixed && session.mixedEnergy != null) {
            writeEnergySnapshot(target, session.mixedEnergy);
            EnhanceInfo.recomputeTotalAndLore(target, EnhanceInfo.match(target));
        }

        SESSIONS.remove(player.getUniqueId());
        plugin.getPlayerStateManager().recalcAll(player);
        player.sendMessage(legacy("§a장비 흡수가 완료되었습니다."));
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.8f, 1.2f);
        Enchant.openEnhanceMenuFromOutside(player, session.targetSlot);
    }

    private static EnergySnapshot rollMixedEnergy(ItemStack target,
            EnhanceInfo.Profile targetProfile,
            ItemStack material,
            EnhanceInfo.Profile materialProfile) {
        EnergySnapshot targetEnergy = readEnergySnapshot(target);
        EnergySnapshot materialEnergy = readEnergySnapshot(material);

        int min = Math.min(targetEnergy.level, materialEnergy.level);
        int max = Math.max(targetEnergy.level, materialEnergy.level);
        int newLevel = ThreadLocalRandom.current().nextInt(min, max + 1);

        List<EnergyLine> pool = new ArrayList<>();
        pool.addAll(targetEnergy.lines);
        pool.addAll(materialEnergy.lines);
        Collections.shuffle(pool, ThreadLocalRandom.current());

        List<EnergyLine> picked = new ArrayList<>();
        int pickCount = Math.min(newLevel, Math.min(MAX_ENERGY_LINES, pool.size()));
        boolean weapon = EnhanceInfo.isWeaponProfile(targetProfile);
        boolean pickaxe = targetProfile != null && targetProfile.id.equals("pickaxe_bonus");
        boolean wand = targetProfile != null && targetProfile.id.equals("atk_percent_wand");

        for (EnergyLine line : pool) {
            if (picked.size() >= pickCount)
                break;
            if (!isEnergyStatAllowed(line.stat, weapon, pickaxe, wand))
                continue;
            picked.add(new EnergyLine(line.stat, energyValue(line.stat, newLevel, line.chance), line.chance));
        }

        EnergySnapshot out = new EnergySnapshot();
        out.level = newLevel;
        out.exp = 0;
        out.lines = sortEnergyLines(picked);
        return out;
    }

    private static boolean isEnergyStatAllowed(SpecialEnchant.EStat stat, boolean weapon, boolean pickaxe,
            boolean wand) {
        if (!weapon)
            return true;

        if (stat == SpecialEnchant.EStat.maxHealth
                || stat == SpecialEnchant.EStat.defense
                || stat == SpecialEnchant.EStat.hpRegen
                || stat == SpecialEnchant.EStat.evasion
                || stat == SpecialEnchant.EStat.moveSpeed) {
            return false;
        }

        if (!wand && (stat == SpecialEnchant.EStat.maxMana || stat == SpecialEnchant.EStat.manaRegen)) {
            return false;
        }

        if (!pickaxe && (stat == SpecialEnchant.EStat.extraOreChance
                || stat == SpecialEnchant.EStat.extraOreAmountRange)) {
            return false;
        }

        return true;
    }

    private static double energyValue(SpecialEnchant.EStat s, int statLevel, int chance) {
        return SpecialEnchant.calcEnergyStatValue(s, statLevel, chance);
    }

    private static EnergySnapshot readEnergySnapshot(ItemStack item) {
        EnergySnapshot snap = new EnergySnapshot();
        if (item == null || item.getType().isAir())
            return snap;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return snap;
        PersistentDataContainer dc = meta.getPersistentDataContainer();

        snap.level = clampEnergyLevel(getInt(dc, "energy_level", 1));
        snap.exp = Math.max(0, getInt(dc, "energy_exp", 0));

        for (int line = 1; line <= MAX_ENERGY_LINES; line++) {
            for (SpecialEnchant.EStat stat : SpecialEnchant.EStat.values()) {
                Double value = dc.get(key("energy_" + stat.id + "_" + line), PersistentDataType.DOUBLE);
                if (value == null || value == 0.0)
                    continue;
                int chance = Math.max(1, Math.min(3, getInt(dc, "energy_" + stat.id + "_" + line + "_c", 1)));
                snap.lines.add(new EnergyLine(stat, value, chance));
                break;
            }
        }

        if (snap.lines.isEmpty()) {
            for (SpecialEnchant.EStat stat : SpecialEnchant.EStat.values()) {
                Double value = dc.get(key("energy_" + stat.id), PersistentDataType.DOUBLE);
                if (value == null || value == 0.0)
                    continue;
                snap.lines.add(new EnergyLine(stat, value, 1));
            }
        }

        snap.lines = sortEnergyLines(snap.lines);
        return snap;
    }

    private static boolean hasEnergyLines(ItemStack item) {
        return !readEnergySnapshot(item).lines.isEmpty();
    }

    private static String energyPickCountRange(EnergySnapshot targetEnergy, EnergySnapshot materialEnergy) {
        int min = Math.min(targetEnergy.level, materialEnergy.level);
        int max = Math.max(targetEnergy.level, materialEnergy.level);
        return min == max ? String.valueOf(min) : min + "~" + max;
    }

    private static void writeEnergySnapshot(ItemStack item, EnergySnapshot snap) {
        if (item == null || item.getType().isAir() || snap == null)
            return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;
        PersistentDataContainer dc = meta.getPersistentDataContainer();

        dc.set(key("energy_level"), PersistentDataType.INTEGER, clampEnergyLevel(snap.level));
        dc.set(key("energy_exp"), PersistentDataType.INTEGER, Math.max(0, snap.exp));
        dc.remove(key("energy_pending"));

        for (SpecialEnchant.EStat stat : SpecialEnchant.EStat.values()) {
            dc.remove(key("energy_" + stat.id));
            for (int i = 1; i <= MAX_ENERGY_LINES; i++) {
                dc.remove(key("energy_" + stat.id + "_" + i));
                dc.remove(key("energy_" + stat.id + "_" + i + "_c"));
            }
        }

        int line = 1;
        for (EnergyLine l : snap.lines) {
            if (line > MAX_ENERGY_LINES)
                break;
            dc.set(key("energy_" + l.stat.id + "_" + line), PersistentDataType.DOUBLE, l.value);
            dc.set(key("energy_" + l.stat.id + "_" + line + "_c"), PersistentDataType.INTEGER,
                    Math.max(1, Math.min(3, l.chance)));
            line++;
        }

        item.setItemMeta(meta);
    }

    private static List<EnergyLine> sortEnergyLines(List<EnergyLine> lines) {
        if (lines == null || lines.isEmpty())
            return new ArrayList<>();
        List<EnergyLine> out = new ArrayList<>(lines);
        out.sort((a, b) -> {
            int n = a.stat.ko.compareTo(b.stat.ko);
            if (n != 0)
                return n;
            int v = Double.compare(b.value, a.value);
            if (v != 0)
                return v;
            return Integer.compare(b.chance, a.chance);
        });
        return out;
    }

    private static List<String> energyDisplayLines(List<EnergyLine> lines) {
        if (lines == null || lines.isEmpty())
            return List.of("§8없음");
        List<String> out = new ArrayList<>();
        for (EnergyLine line : lines) {
            String color = switch (line.chance) {
                case 3 -> "§a§l";
                case 2 -> "§f§l";
                default -> "§7§l";
            };
            String val = line.stat == SpecialEnchant.EStat.extraOreAmountRange
                    ? String.format(Locale.US, "%.2f", line.value)
                    : String.valueOf(Math.round(line.value));
            out.add("§7§l" + line.stat.ko + ": " + color + "+" + val + (line.stat.percent ? "%" : ""));
        }
        return out;
    }

    private static PowerPair comparePower(Player player, ItemStack currentItem, EnergySnapshot mixed) {
        PlayerStateManager psm = plugin.getPlayerStateManager();
        PlayerStateManager.GearSlot slot = detectGearSlot(currentItem);
        if (psm == null || slot == null)
            return new PowerPair(0, 0);

        ItemStack keep = currentItem.clone();
        ItemStack apply = currentItem.clone();
        writeEnergySnapshot(apply, mixed);
        EnhanceInfo.recomputeTotalAndLore(apply, EnhanceInfo.match(apply));

        return new PowerPair(
                psm.calcDisplayPowerPreview(player, keep, slot),
                psm.calcDisplayPowerPreview(player, apply, slot));
    }

    private static PlayerStateManager.GearSlot detectGearSlot(ItemStack item) {
        if (item == null || item.getType().isAir())
            return null;
        EnhanceInfo.Profile prof = EnhanceInfo.match(item);
        if (EnhanceInfo.isWeaponProfile(prof))
            return PlayerStateManager.GearSlot.WEAPON;
        String n = item.getType().name();
        if (n.endsWith("_HELMET"))
            return PlayerStateManager.GearSlot.HELMET;
        if (n.endsWith("_CHESTPLATE"))
            return PlayerStateManager.GearSlot.CHESTPLATE;
        if (n.endsWith("_LEGGINGS"))
            return PlayerStateManager.GearSlot.LEGGINGS;
        if (n.endsWith("_BOOTS"))
            return PlayerStateManager.GearSlot.BOOTS;
        return null;
    }

    private static long getMoney(Player player) {
        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        return pim == null ? 0L : pim.getMoney(player);
    }

    private static boolean takeMoney(Player player, long amount) {
        if (amount <= 0)
            return true;
        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        return pim != null && pim.takeMoney(player, amount);
    }

    private static ItemStack getSlotItem(Player player, int slot) {
        if (player == null)
            return null;
        PlayerInventory inv = player.getInventory();
        if (slot < 0 || slot >= inv.getSize())
            return null;
        ItemStack item = inv.getItem(slot);
        if (item == null || item.getType().isAir())
            return null;
        return item;
    }

    private static boolean isSingleItemOrWarn(Player player, ItemStack item) {
        if (player == null || item == null || item.getType().isAir())
            return false;
        if (item.getAmount() != 1) {
            player.sendMessage(legacy("§c아이템이 겹쳐있습니다 1개만 두고 시도해주세요"));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f, 0.7f);
            return false;
        }
        return true;
    }

    private static boolean isSingleItem(ItemStack item) {
        return item != null && !item.getType().isAir() && item.getAmount() == 1;
    }

    private static ItemStack namedItem(Material type, String name) {
        ItemStack item = new ItemStack(type, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            meta.displayName(legacy(name));
            item.setItemMeta(meta);
        }
        return item;
    }

    private static void applyLightDisplayData(ItemStack item, int energyLevel) {
        if (item == null)
            return;

        ItemStack light = new ItemStack(Material.LIGHT, 1);
        ItemMeta lightMeta = light.getItemMeta();
        if (lightMeta instanceof BlockDataMeta blockDataMeta
                && Material.LIGHT.createBlockData() instanceof Levelled lightData) {
            lightData.setLevel(Math.max(lightData.getMinimumLevel(),
                    Math.min(lightData.getMaximumLevel(), clampEnergyLevel(energyLevel))));
            blockDataMeta.setBlockData(lightData);
            light.setItemMeta(lightMeta);
            item.copyDataFrom(light, type -> type == DataComponentTypes.BLOCK_DATA);
        }
    }

    private static boolean isDedicatedAbsorbMaterial(ItemStack item) {
        if (item == null || item.getType() != Material.ENCHANTED_BOOK || !item.hasItemMeta())
            return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer()
                .has(key(KEY_DEDICATED_MATERIAL), PersistentDataType.BYTE);
    }

    private static int dedicatedResourceAmount(ItemStack item, EnhanceInfo.Res res) {
        if (!isDedicatedAbsorbMaterial(item) || res == null)
            return 0;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return 0;
        Integer value = meta.getPersistentDataContainer().get(dedicatedResourceKey(res), PersistentDataType.INTEGER);
        return Math.max(0, value == null ? 0 : value);
    }

    private static NamespacedKey dedicatedResourceKey(EnhanceInfo.Res res) {
        return key(KEY_DEDICATED_RES_PREFIX + res.name().toLowerCase(Locale.ROOT));
    }

    private static List<Component> dedicatedMaterialLore(EnumMap<EnhanceInfo.Res, Integer> resources,
            int energyLevel,
            List<DedicatedEnergySpec> energySpecs) {
        List<Component> lore = new ArrayList<>();
        lore.add(legacy(" "));
        lore.add(legacy("§e§l[ 자원 개수 ]"));
        for (EnhanceInfo.Res res : DedicatedEnhanceResource.ORDER) {
            int value = Math.max(0, resources == null ? 0 : resources.getOrDefault(res, 0));
            lore.add(legacy(resLegacyColor(res) + res.ko + " §f" + value + "개"));
        }
        lore.add(legacy(" "));
        lore.add(legacy("§b§l[ 에너지 Lv." + clampEnergyLevel(energyLevel) + " ]"));
        if (energySpecs == null || energySpecs.isEmpty()) {
            lore.add(legacy("§8없음"));
        } else {
            for (DedicatedEnergySpec spec : energySpecs) {
                if (spec == null || spec.stat() == null)
                    continue;
                int chance = spec.good() ? 3 : 1;
                double value = energyValue(spec.stat(), energyLevel, chance);
                String color = spec.good() ? "§a§l" : "§7§l";
                String val = spec.stat() == SpecialEnchant.EStat.extraOreAmountRange
                        ? String.format(Locale.US, "%.2f", value)
                        : String.valueOf(Math.round(value));
                lore.add(legacy("§7§l" + spec.stat().ko + ": " + color + "+" + val
                        + (spec.stat().percent ? "%" : "")));
            }
        }
        return lore;
    }

    private static NamespacedKey key(String key) {
        return new NamespacedKey(plugin, key);
    }

    private static int getInt(PersistentDataContainer dc, String key, int def) {
        Integer v = dc.get(key(key), PersistentDataType.INTEGER);
        return v == null ? def : v;
    }

    private static int clampEnergyLevel(int level) {
        return Math.max(1, Math.min(6, level));
    }

    private static String formatMoney(long money) {
        return MONEY_FORMAT.format(money);
    }

    private static String formatPowerDelta(int diff) {
        return diff >= 0 ? "§a§l+" + diff : "§4§l" + diff;
    }

    private static String padRight(String text, int visibleWidth) {
        String stripped = ChatColor.stripColor(text == null ? "" : text);
        int len = stripped == null ? 0 : stripped.length();
        int count = Math.max(2, visibleWidth - len);
        return (text == null ? "" : text) + " ".repeat(count);
    }

    private static Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }

    private enum AbsorbState {
        SELECTING,
        CONFIRMING,
        RUNNING,
        ENERGY_CHOICE
    }

    private static final class AbsorbSession {
        final UUID playerId;
        final int targetSlot;
        final ItemStack targetClone;
        final EnhanceInfo.Profile targetProfile;

        MaterialRef materialRef;
        ItemStack materialClone;
        EnhanceInfo.Profile materialProfile;
        AbsorbPlan plan;
        long cost;
        AbsorbState state;
        long runningStartedAt;
        EnergySnapshot mixedEnergy;
        final EnumMap<EnhanceInfo.Res, ResourceResult> results = new EnumMap<>(EnhanceInfo.Res.class);

        AbsorbSession(UUID playerId, int targetSlot, ItemStack targetClone, EnhanceInfo.Profile targetProfile) {
            this.playerId = playerId;
            this.targetSlot = targetSlot;
            this.targetClone = targetClone;
            this.targetProfile = targetProfile;
        }
    }

    private record MaterialCandidate(MaterialRef ref, ItemStack preview, AbsorbPlan plan,
            EnhanceInfo.Profile materialProfile) {
    }

    private record MaterialRef(MaterialRefType type, int storageSlot) {
        static MaterialRef storage(int slot) {
            return new MaterialRef(MaterialRefType.STORAGE, slot);
        }

        static MaterialRef offHand() {
            return new MaterialRef(MaterialRefType.OFF_HAND, -1);
        }

        static MaterialRef helmet() {
            return new MaterialRef(MaterialRefType.HELMET, -1);
        }

        static MaterialRef chestplate() {
            return new MaterialRef(MaterialRefType.CHESTPLATE, -1);
        }

        static MaterialRef leggings() {
            return new MaterialRef(MaterialRefType.LEGGINGS, -1);
        }

        static MaterialRef boots() {
            return new MaterialRef(MaterialRefType.BOOTS, -1);
        }

        ItemStack get(Player player) {
            if (player == null)
                return null;
            PlayerInventory inv = player.getInventory();
            return switch (type) {
                case STORAGE -> storageSlot < 0 || storageSlot >= inv.getStorageContents().length
                        ? null
                        : inv.getItem(storageSlot);
                case OFF_HAND -> inv.getItemInOffHand();
                case HELMET -> inv.getHelmet();
                case CHESTPLATE -> inv.getChestplate();
                case LEGGINGS -> inv.getLeggings();
                case BOOTS -> inv.getBoots();
            };
        }

        void set(Player player, ItemStack item) {
            if (player == null)
                return;
            PlayerInventory inv = player.getInventory();
            switch (type) {
                case STORAGE -> {
                    if (storageSlot >= 0 && storageSlot < inv.getStorageContents().length)
                        inv.setItem(storageSlot, item);
                }
                case OFF_HAND -> inv.setItemInOffHand(item);
                case HELMET -> inv.setHelmet(item);
                case CHESTPLATE -> inv.setChestplate(item);
                case LEGGINGS -> inv.setLeggings(item);
                case BOOTS -> inv.setBoots(item);
            }
        }

        boolean isSameTargetSlot(int targetSlot) {
            return switch (type) {
                case STORAGE -> storageSlot == targetSlot;
                case BOOTS -> targetSlot == 36;
                case LEGGINGS -> targetSlot == 37;
                case CHESTPLATE -> targetSlot == 38;
                case HELMET -> targetSlot == 39;
                case OFF_HAND -> targetSlot == 40;
            };
        }

        String display() {
            return switch (type) {
                case STORAGE -> "인벤 " + (storageSlot + 1);
                case OFF_HAND -> "보조손";
                case HELMET -> "착용 머리";
                case CHESTPLATE -> "착용 상의";
                case LEGGINGS -> "착용 하의";
                case BOOTS -> "착용 신발";
            };
        }
    }

    private enum MaterialRefType {
        STORAGE,
        OFF_HAND,
        HELMET,
        CHESTPLATE,
        LEGGINGS,
        BOOTS
    }

    private static final class AbsorbPlan {
        final List<ResourcePlan> resources = new ArrayList<>();
        long totalMoneyCost = 0L;

        boolean hasAnyAttempt() {
            for (ResourcePlan rp : resources) {
                if (rp.attempts > 0)
                    return true;
            }
            return false;
        }
    }

    private static final class ResourcePlan {
        final EnhanceInfo.Res res;
        final int beforeLevel;
        final int extracted;
        int attempts;
        int bestLevel;
        long moneyCost;

        ResourcePlan(EnhanceInfo.Res res, int beforeLevel, int extracted) {
            this.res = res;
            this.beforeLevel = beforeLevel;
            this.extracted = extracted;
            this.bestLevel = beforeLevel;
        }
    }

    private static final class ResourceResult {
        final EnhanceInfo.Res res;
        final int beforeLevel;
        final int afterLevel;
        final int success;
        final int keep;

        ResourceResult(EnhanceInfo.Res res, int beforeLevel, int afterLevel, int success, int keep) {
            this.res = res;
            this.beforeLevel = beforeLevel;
            this.afterLevel = afterLevel;
            this.success = success;
            this.keep = keep;
        }
    }

    private static final class EnergySnapshot {
        int level = 1;
        int exp = 0;
        List<EnergyLine> lines = new ArrayList<>();
    }

    private static final class EnergyLine {
        final SpecialEnchant.EStat stat;
        final double value;
        final int chance;

        EnergyLine(SpecialEnchant.EStat stat, double value, int chance) {
            this.stat = stat;
            this.value = value;
            this.chance = Math.max(1, Math.min(3, chance));
        }
    }

    private static final class PowerPair {
        final int keepPower;
        final int applyPower;

        PowerPair(int keepPower, int applyPower) {
            this.keepPower = keepPower;
            this.applyPower = applyPower;
        }
    }
}
