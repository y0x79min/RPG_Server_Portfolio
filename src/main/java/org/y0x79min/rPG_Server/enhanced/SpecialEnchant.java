package org.y0x79min.rPG_Server.enhanced;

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
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.y0x79min.rPG_Server.BasicStats;
import org.y0x79min.rPG_Server.PlayerStateManager;
import org.y0x79min.rPG_Server.RPG_Server;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public final class SpecialEnchant {

    private static RPG_Server plugin;

    public static void init(Plugin pl) {
        plugin = (RPG_Server) pl;
    }

    private static final int MAX_LINES = 6;

    // Enchant 메뉴에서 호출하는 진입점
    public static void open(Player player, int slotIndex) {
        if (plugin == null)
            return;

        ItemStack item = getSlotItem(player, slotIndex);
        if (item == null)
            return;

        if (!isSingleEnhanceItemOrWarn(player, item)) {
            return;
        }
        if (!canModifyOwnedItem(player, item)) {
            return;
        }

        ensureEnergyBase(player, item);

        // pending 있으면 결과창 그대로
        if (hasPending(item)) {
            openResultDialog(player, slotIndex, null, 0);
        } else {
            openInitialDialog(player, slotIndex, null);
        }
    }

    // ====== NBT Keys ======
    private static NamespacedKey k(String key) {
        return new NamespacedKey(plugin, key);
    }

    private static final String KEY_ENERGY_LVL = "energy_level";
    private static final String KEY_ENERGY_EXP = "energy_exp";
    private static final String KEY_PENDING = "energy_pending"; // "stat=value|chance;stat=value|chance;..."
    private static final double LEGACY_LEVEL_2_ATTACK_VALUE = 40.0;

    public enum EStat {
        attack("attack", "공격력", false),
        attackPercent("attackPercent", "공격력퍼센트", true),
        critChance("critChance", "크리티컬 확률", true),
        critDamage("critDamage", "크리티컬 추가 데미지", true),
        minDamage("minDamage", "최소 데미지", true),
        maxDamage("maxDamage", "최대 데미지", true),
        moveSpeed("moveSpeed", "이동속도", true),
        attackSpeed("attackSpeed", "공격속도", true),
        maxHealth("maxHealth", "최대 체력", false),
        defense("defense", "방어력", false),
        hpRegen("hpRegen", "체력 재생량", false),
        maxMana("maxMana", "최대 마나량", false),
        manaRegen("manaRegen", "마나 재생량", false),
        expGain("expGain", "경험치 획득량", true),
        extraOreChance("extraOreChance", "추가 광물 획득 확률", true),
        extraOreAmountRange("extraOreAmountRange", "추가 광물 개수 범위", false),
        accuracy("accuracy", "명중", false),
        evasion("evasion", "회피", false),

        normalMonsterDamage("normalMonsterDamage", "일반 몬스터 데미지", true),
        bossMonsterDamage("bossMonsterDamage", "보스 몬스터 데미지", true),
        basicAttackDamage("basicAttackDamage", "기본 공격 데미지", true),
        skillAttackDamage("skillAttackDamage", "스킬 공격 데미지", true);

        public final String id;
        public final String ko;
        public final boolean percent;

        EStat(String id, String ko, boolean percent) {
            this.id = id;
            this.ko = ko;
            this.percent = percent;
        }
    }

    // (구버전) 합산키 — 기존 아이템 호환용으로만 남김
    private static NamespacedKey statKey(EStat s) {
        return k("energy_" + s.id);
    }

    // (신버전) 줄 단위 키
    private static NamespacedKey statLineKey(EStat s, int line) {
        return k("energy_" + s.id + "_" + line); // 예: energy_attack_1
    }

    private static NamespacedKey chanceLineKey(EStat s, int line) {
        return k("energy_" + s.id + "_" + line + "_c"); // 예: energy_attack_1_c
    }

    public static double level2GoodAttackValue() {
        return calcEnergyStatValue(EStat.attack, 2, 3);
    }

    public static int migrateLegacyLevel2AttackEnergy(Player player) {
        if (player == null)
            return 0;
        int migrated = 0;
        PlayerInventory inv = player.getInventory();
        for (ItemStack item : inv.getContents()) {
            if (migrateLegacyLevel2AttackEnergy(item)) {
                migrated++;
            }
        }
        if (migrateLegacyLevel2AttackEnergy(inv.getItemInOffHand())) {
            migrated++;
        }
        for (ItemStack item : inv.getArmorContents()) {
            if (migrateLegacyLevel2AttackEnergy(item)) {
                migrated++;
            }
        }
        return migrated;
    }

    public static boolean migrateLegacyLevel2AttackEnergy(ItemStack item) {
        if (plugin == null || item == null || item.getType().isAir())
            return false;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return false;

        PersistentDataContainer dc = meta.getPersistentDataContainer();
        Integer level = dc.get(k(KEY_ENERGY_LVL), PersistentDataType.INTEGER);
        if (level == null || level != 2)
            return false;

        boolean changed = false;
        double fixedValue = level2GoodAttackValue();

        Double flat = dc.get(statKey(EStat.attack), PersistentDataType.DOUBLE);
        if (isLegacyLevel2AttackValue(flat)) {
            dc.set(statKey(EStat.attack), PersistentDataType.DOUBLE, fixedValue);
            changed = true;
        }

        for (int line = 1; line <= MAX_LINES; line++) {
            Double value = dc.get(statLineKey(EStat.attack, line), PersistentDataType.DOUBLE);
            if (!isLegacyLevel2AttackValue(value))
                continue;
            dc.set(statLineKey(EStat.attack, line), PersistentDataType.DOUBLE, fixedValue);
            dc.set(chanceLineKey(EStat.attack, line), PersistentDataType.INTEGER, 3);
            changed = true;
        }

        String pending = dc.get(k(KEY_PENDING), PersistentDataType.STRING);
        String migratedPending = migrateLegacyPendingAttack(pending, fixedValue);
        if (migratedPending != null) {
            dc.set(k(KEY_PENDING), PersistentDataType.STRING, migratedPending);
            changed = true;
        }

        if (!changed)
            return false;

        item.setItemMeta(meta);
        EnhanceInfo.Profile profile = EnhanceInfo.match(item);
        if (profile != null) {
            EnhanceInfo.recomputeTotalAndLore(item, profile);
        }
        return true;
    }

    private static boolean isLegacyLevel2AttackValue(Double value) {
        return value != null && Math.abs(value - LEGACY_LEVEL_2_ATTACK_VALUE) < 0.0001;
    }

    private static String migrateLegacyPendingAttack(String pending, double fixedValue) {
        if (pending == null || pending.isBlank())
            return null;

        String[] parts = pending.split(";");
        boolean changed = false;
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            if (part == null || part.isBlank())
                continue;

            String next = part;
            String[] kv = part.split("=", 2);
            if (kv.length == 2 && EStat.attack.id.equals(kv[0].trim())) {
                String[] vc = kv[1].split("\\|", 2);
                try {
                    double value = Double.parseDouble(vc[0].trim());
                    if (Math.abs(value - LEGACY_LEVEL_2_ATTACK_VALUE) < 0.0001) {
                        String chance = vc.length == 2 ? vc[1].trim() : "3";
                        next = EStat.attack.id + "=" + fixedValue + "|" + chance;
                        changed = true;
                    }
                } catch (NumberFormatException ignored) {
                }
            }

            if (out.length() > 0)
                out.append(";");
            out.append(next);
        }

        return changed ? out.toString() : null;
    }

    // ====== Ensure base tags ======

    private static void ensureEnergyBase(Player player, ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer dc = meta.getPersistentDataContainer();

        if (!dc.has(k(KEY_ENERGY_LVL), PersistentDataType.INTEGER)) {
            dc.set(k(KEY_ENERGY_LVL), PersistentDataType.INTEGER, 1);
        }
        if (!dc.has(k(KEY_ENERGY_EXP), PersistentDataType.INTEGER)) {
            dc.set(k(KEY_ENERGY_EXP), PersistentDataType.INTEGER, 0);
        }

        item.setItemMeta(meta);
        EnhanceInfo.recomputeTotalAndLore(item, EnhanceInfo.match(item));
    }

    private static int getRequiredEnergyCost(ItemStack item) {
        int lvl = readLevel(item);
        return Math.max(1, lvl);
    }

    // ====== UI: Initial ======
    private static void openInitialDialog(Player player, int slotIndex, String warn) {
        ItemStack item = getSlotItem(player, slotIndex);
        if (item == null)
            return;

        if (!isSingleEnhanceItemOrWarn(player, item)) {
            return;
        }

        ensureEnergyBase(player, item);

        int lvl = readLevel(item);
        int exp = readExp(item);
        String needStr = (lvl >= 6) ? "MAX" : String.valueOf(requiredExp(lvl));

        List<StatRollLine> curLines = readCurrentLines(item);

        int energy = plugin.getPlayerInfoManager().getEnergyPoints(player);
        int needEnergy = getRequiredEnergyCost(item);
        boolean hasEnergy = energy >= needEnergy;

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.item(item.clone()).build());

        body.add(DialogBody.plainMessage(
                Component.text("에너지 레벨: ", NamedTextColor.GRAY)
                        .append(Component.text("Lv." + lvl, NamedTextColor.LIGHT_PURPLE).decorate(TextDecoration.BOLD))
                        .append(Component.text("\n에너지 경험치: ", NamedTextColor.GRAY))
                        .append(Component.text(exp + " / " + needStr, NamedTextColor.WHITE)),
                500));

        body.add(DialogBody.plainMessage(Component.text("§9§l-- 기존 스탯 --"), 500));
        body.add(formatLinesBody(curLines));

        body.add(DialogBody.plainMessage(
                Component.text("§e§l⚡§f§l보유중인 에너지: §6" + energy + "§f§l개"),
                500));

        body.add(DialogBody.plainMessage(Component.text(" "), 500));

        if (!hasEnergy) {
            body.add(DialogBody.plainMessage(
                    Component.text("에너지가 부족합니다. (필요 " + needEnergy + "개)", NamedTextColor.RED)
                            .decorate(TextDecoration.BOLD),
                    500));
        } else if (warn != null && !warn.isBlank()) {
            body.add(DialogBody.plainMessage(Component.text(warn, NamedTextColor.RED).decorate(TextDecoration.BOLD),
                    500));
        }

        DialogBase base = DialogBase
                .builder(Component.text("장비 특수 강화", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        Component btnName = hasEnergy
                ? Component.text("에너지 강화 §f[ §e§l⚡ §f§l-" + needEnergy + " §f]", NamedTextColor.GREEN)
                        .decorate(TextDecoration.BOLD)
                : Component.text("에너지 강화§f[ §e§l⚡ §f§l-" + needEnergy + " §f]", NamedTextColor.RED)
                        .decorate(TextDecoration.BOLD);

        ActionButton enhanceBtn = ActionButton.builder(btnName)
                .width(140)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> doEnergyEnhance(pl, slotIndex));
                })))
                .build();

        ActionButton exit = ActionButton.builder(Component.text("이전", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;

                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(RPG_Server.getInstance(),
                            () -> Enchant.openEnhanceMenuFromOutside(pl, slotIndex));
                })))
                .width(80)
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(enhanceBtn), exit, 1)));
        player.showDialog(dialog);
    }

    // ====== UI: Result (pending exists) ======
    private static void openResultDialog(Player player, int slotIndex, String warn, int lastGain) {
        ItemStack item = getSlotItem(player, slotIndex);
        if (item == null)
            return;

        if (!isSingleEnhanceItemOrWarn(player, item)) {
            return;
        }

        ensureEnergyBase(player, item);

        int lvl = readLevel(item);
        int exp = readExp(item);
        String needStr = (lvl >= 6) ? "MAX" : String.valueOf(requiredExp(lvl));

        List<StatRollLine> curLines = readCurrentLines(item);
        List<StatRollLine> pendingLines = sortLinesForDisplay(readPendingLines(item));

        int energy = plugin.getPlayerInfoManager().getEnergyPoints(player);
        int needEnergy = getRequiredEnergyCost(item);
        boolean canReroll = energy >= needEnergy;

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.item(item.clone()).build());

        body.add(DialogBody.plainMessage(
                Component.text("에너지 레벨: ", NamedTextColor.GRAY)
                        .append(Component.text("Lv." + lvl, NamedTextColor.LIGHT_PURPLE).decorate(TextDecoration.BOLD))
                        .append(Component.text("\n에너지 경험치: ", NamedTextColor.GRAY))
                        .append(Component.text(exp + " / " + needStr, NamedTextColor.WHITE))
                        .append(bonusExpComponent(lastGain)),
                500));

        PowerCompareResult r = compareDisplayPower(player, item);

        body.add(DialogBody.plainMessage(Component.text("§9§l-- 기존 스탯 --"), 500));
        body.add(formatLinesBody(curLines));
        body.add(DialogBody.plainMessage(Component.text(ChatColor.RED + "🗡 " + r.keepPower), 500));

        body.add(DialogBody.plainMessage(Component.text("§b§l-- 새로운 스탯 --"), 500));
        body.add(formatLinesBody(pendingLines));
        body.add(DialogBody.plainMessage(
                Component.text(ChatColor.RED + "🗡 " + r.applyPower + " §f(" + formatPowerDelta(r) + "§f)"), 500));

        body.add(DialogBody.plainMessage(
                Component.text("§e§l⚡§f§l보유중인 에너지: §6" + energy + "§f§l개"),
                500));

        if (!canReroll) {
            body.add(DialogBody.plainMessage(
                    Component.text("에너지가 부족합니다. (필요 " + needEnergy + "개)", NamedTextColor.RED)
                            .decorate(TextDecoration.BOLD),
                    500));
        } else if (warn != null && !warn.isBlank()) {
            body.add(DialogBody.plainMessage(Component.text(warn, NamedTextColor.RED).decorate(TextDecoration.BOLD),
                    500));
        }

        DialogBase base = DialogBase
                .builder(Component.text("장비 특수 강화", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(false)
                .body(body)
                .build();

        ActionButton keep = ActionButton.builder(Component.text("§3§l기존 스탯 유지"))
                .width(110)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        ItemStack it = getSlotItem(pl, slotIndex);
                        if (it == null)
                            return;
                        if (!isSingleEnhanceItemOrWarn(pl, it))
                            return;
                        if (!canModifyOwnedItem(pl, it))
                            return;

                        clearPending(it);
                        openInitialDialog(pl, slotIndex, null);
                    });
                })))
                .build();

        ActionButton apply = ActionButton.builder(Component.text("§b§l바뀐 스탯 선택"))
                .width(110)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        ItemStack it = getSlotItem(pl, slotIndex);
                        if (it == null)
                            return;
                        if (!isSingleEnhanceItemOrWarn(pl, it))
                            return;
                        if (!canModifyOwnedItem(pl, it))
                            return;

                        applyPendingToCurrent(it);
                        openInitialDialog(pl, slotIndex, null);
                        plugin.getPlayerStateManager().recalcAll(pl);
                    });
                })))
                .build();

        Component rerollName = canReroll
                ? Component.text("다시돌리기§7[§f기존 스탯 유지§7] §e⚡ §f§l-" + needEnergy, NamedTextColor.GREEN)
                        .decorate(TextDecoration.BOLD)
                : Component.text("다시돌리기§7[§4에너지 부족§7] §e⚡ §f§l-" + needEnergy, NamedTextColor.RED)
                        .decorate(TextDecoration.BOLD);

        ActionButton reroll = ActionButton.builder(rerollName)
                .width(210)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> doReroll(pl, slotIndex));
                })))
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(List.of(keep, apply, reroll), null, 3)));
        player.showDialog(dialog);
    }

    private static boolean canModifyOwnedItem(Player player, ItemStack item) {
        if (player == null || item == null || item.getType().isAir())
            return false;

        if (EnhanceInfo.hasOwnerTag(item) && !EnhanceInfo.isOwnedBy(item, player.getUniqueId())) {
            player.sendMessage(Component.text("다른 플레이어에게 귀속된 장비는 에너지 강화할 수 없습니다.",
                    NamedTextColor.RED));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f, 0.7f);
            return false;
        }

        return true;
    }

    private static boolean isSingleEnhanceItemOrWarn(Player player, ItemStack item) {
        if (player == null)
            return false;
        if (item == null || item.getType().isAir())
            return false;

        if (item.getAmount() != 1) {
            player.sendMessage(Component.text("아이템이 겹쳐있습니다 1개만 두고 강화를 시도해주세요", NamedTextColor.RED));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f, 0.7f);
            return false;
        }

        return true;
    }

    private static void doEnergyEnhance(Player player, int slotIndex) {
        ItemStack item = getSlotItem(player, slotIndex);
        if (item == null)
            return;

        if (!isSingleEnhanceItemOrWarn(player, item)) {
            return;
        }
        if (!canModifyOwnedItem(player, item)) {
            return;
        }

        EnhanceInfo.Profile prof = EnhanceInfo.match(item);
        if (prof == null)
            return;

        ensureEnergyBase(player, item);

        int needEnergy = getRequiredEnergyCost(item);
        int beforeEnergy = plugin.getPlayerInfoManager().getEnergyPoints(player);
        String oldOptions = statLinesToLog(readCurrentLines(item));
        if (!plugin.getPlayerInfoManager().takeEnergyPoints(player, needEnergy)) {
            openInitialDialog(player, slotIndex, null);
            return;
        }

        EnhanceInfo.bindOwner(player, item);

        int lvl = readLevel(item);
        int exp = readExp(item);

        int gain = rollExpGain(lvl);
        exp += gain;
        playBonusExpSound(player, gain);

        while (lvl < 6) {
            int need = requiredExp(lvl);
            if (need <= 0)
                break;
            if (exp >= need) {
                exp -= need;
                lvl += 1;
            } else {
                break;
            }
        }

        writeLevelExp(item, lvl, exp);

        boolean weapon = EnhanceInfo.isWeaponProfile(prof);
        boolean pickaxe = prof != null && prof.id.equals("pickaxe_bonus");
        boolean wand = prof != null && prof.id.equals("atk_percent_wand");

        List<StatRollLine> lines = rollStatsLines(Math.max(1, Math.min(6, lvl)), lvl, weapon, pickaxe, wand);
        writePending(item, lines);
        if (plugin.getGameLogManager() != null) {
            plugin.getGameLogManager().energyEnhance(
                    player,
                    "initial",
                    beforeEnergy,
                    needEnergy,
                    plugin.getPlayerInfoManager().getEnergyPoints(player),
                    oldOptions,
                    statLinesToLog(lines));
        }
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(
                    player,
                    org.y0x79min.rPG_Server.QuestManager.QuestAction.ENERGY_ENHANCE);
        }

        openResultDialog(player, slotIndex, null, gain);
    }

    private static void doReroll(Player player, int slotIndex) {
        ItemStack item = getSlotItem(player, slotIndex);
        if (item == null)
            return;

        if (!isSingleEnhanceItemOrWarn(player, item)) {
            return;
        }
        if (!canModifyOwnedItem(player, item)) {
            return;
        }

        EnhanceInfo.Profile prof = EnhanceInfo.match(item);

        int needEnergy = getRequiredEnergyCost(item);
        int beforeEnergy = plugin.getPlayerInfoManager().getEnergyPoints(player);
        String oldOptions = statLinesToLog(readCurrentLines(item));
        if (!plugin.getPlayerInfoManager().takeEnergyPoints(player, needEnergy)) {
            openResultDialog(player, slotIndex, null, 0);
            return;
        }
        EnhanceInfo.bindOwner(player, item);

        int lvl = readLevel(item);
        int exp = readExp(item);

        int gain = rollExpGain(lvl);
        exp += gain;
        playBonusExpSound(player, gain);

        while (lvl < 6) {
            int need = requiredExp(lvl);
            if (need <= 0)
                break;
            if (exp >= need) {
                exp -= need;
                lvl += 1;
            } else
                break;
        }

        writeLevelExp(item, lvl, exp);

        boolean weapon = EnhanceInfo.isWeaponProfile(prof);
        boolean pickaxe = prof != null && prof.id.equals("pickaxe_bonus");
        boolean wand = prof != null && prof.id.equals("atk_percent_wand");

        List<StatRollLine> lines = rollStatsLines(Math.max(1, Math.min(6, lvl)), lvl, weapon, pickaxe, wand);
        writePending(item, lines);
        if (plugin.getGameLogManager() != null) {
            plugin.getGameLogManager().energyEnhance(
                    player,
                    "reroll",
                    beforeEnergy,
                    needEnergy,
                    plugin.getPlayerInfoManager().getEnergyPoints(player),
                    oldOptions,
                    statLinesToLog(lines));
        }

        openResultDialog(player, slotIndex, null, gain);
    }

    public static void setEnergyLevelDirect(ItemStack item, int level) {
        if (plugin == null || item == null)
            return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer dc = meta.getPersistentDataContainer();
        dc.set(k(KEY_ENERGY_LVL), PersistentDataType.INTEGER, Math.max(1, Math.min(6, level)));
        dc.set(k(KEY_ENERGY_EXP), PersistentDataType.INTEGER, 0);
        dc.remove(k(KEY_PENDING));

        item.setItemMeta(meta);
        EnhanceInfo.recomputeTotalAndLore(item, EnhanceInfo.match(item));
    }

    // ====== Roll rules ======
    private static List<StatRollLine> rollStatsLines(int count, int curEnergyLevel, boolean isWeapon, boolean isPickaxe,
            boolean isWand) {
        ThreadLocalRandom r = ThreadLocalRandom.current();

        List<EStat> pool = new ArrayList<>(Arrays.asList(EStat.values()));

        if (isWeapon) {
            // 무기류에는 기본적으로 방어/생존/이동 계열 옵션이 뜨지 않게 제거
            pool.remove(EStat.maxHealth);
            pool.remove(EStat.defense);
            pool.remove(EStat.hpRegen);
            pool.remove(EStat.evasion);
            pool.remove(EStat.moveSpeed);

            // 완드가 아닌 무기류에는 마나 계열 옵션이 뜨지 않게 제거
            // 완드/괭이는 무기 취급은 유지하되, 최대 마나/마나 재생 옵션만 예외로 허용
            if (!isWand) {
                pool.remove(EStat.maxMana);
                pool.remove(EStat.manaRegen);
            }

            // 곡괭이가 아닌 무기류에는 광물 계열 옵션이 뜨지 않게 제거
            // 곡괭이는 무기 취급은 유지하되, 추가 광물 확률/추가 광물 개수 옵션만 예외로 허용
            if (!isPickaxe) {
                pool.remove(EStat.extraOreChance);
                pool.remove(EStat.extraOreAmountRange);
            }
        }

        int pick = Math.max(0, count);
        List<StatRollLine> out = new ArrayList<>(pick);
        if (pick == 0 || pool.isEmpty())
            return out;

        int repeatProb = 10;
        EStat prev = null;

        for (int i = 0; i < pick; i++) {
            EStat s;

            if (i == 0) {
                s = pool.get(r.nextInt(pool.size()));
                prev = s;
                repeatProb = 10;
            } else {
                if (prev != null && r.nextInt(100) < repeatProb) {
                    s = prev;
                    repeatProb = Math.min(100, repeatProb + 10);
                } else {
                    s = pool.get(r.nextInt(pool.size()));
                    prev = s;
                    repeatProb = 10;
                }
            }

            int statLevel = curEnergyLevel;

            int chance = (i == 0) ? 3 : r.nextInt(0, 4);
            if (chance <= 2)
                chance = 2;

            double val = calcEnergyStatValue(s, statLevel, chance);

            out.add(new StatRollLine(s, val, chance));
        }

        return out;
    }

    public static List<StatRollLine> rollAbilityStatsLines(int count, int curAbilityLevel) {
        return rollStatsLines(count, curAbilityLevel, false, false, false);
    }

    public static double calcEnergyStatValue(EStat s, int statLevel, int chance) {
        statLevel = Math.max(1, Math.min(6, statLevel));
        chance = Math.max(1, Math.min(3, chance));

        // chance 2 = 기본값
        // chance 3 = 기본값보다 30% 증가
        double quality = (chance >= 3) ? 1.3 : 1.0;

        return switch (s) {
            case attack -> statLevel * 5.0 * quality;
            case attackPercent -> statLevel * 30.0 * quality;
            case critChance -> statLevel * 2.0 * quality;
            case critDamage -> statLevel * 2 * quality;
            case minDamage -> statLevel * 5 * quality;
            case maxDamage -> statLevel * 5 * quality;
            case moveSpeed -> statLevel * 4.0 * quality;
            case attackSpeed -> statLevel * 5.0 * quality;

            case maxHealth -> statLevel * 30.0 * quality;
            case defense -> statLevel * 2.0 * quality;
            case hpRegen -> statLevel * 3.0 * quality;

            case maxMana -> statLevel * 100.0 * quality;
            case manaRegen -> statLevel * 10.0 * quality;

            case expGain -> (statLevel * 5.0) * quality;
            case extraOreChance -> statLevel * 2.0 * quality;
            case extraOreAmountRange -> statLevel * 0.1 * quality;
            case accuracy -> statLevel * 2.0 * quality;
            case evasion -> statLevel * 2.0 * quality;

            case normalMonsterDamage -> statLevel * 5.0 * quality;
            case bossMonsterDamage -> statLevel * 5.0 * quality;
            case basicAttackDamage -> statLevel * 5.0 * quality;
            case skillAttackDamage -> statLevel * 5.0 * quality;
        };
    }

    public static String formatStatValueText(EStat s, double value) {
        if (s == EStat.extraOreAmountRange) {
            return String.format(java.util.Locale.US, "%.2f", value);
        }
        return String.valueOf((long) Math.round(value));
    }

    public static final class StatRollLine {
        public final EStat stat;
        public final double value;
        public final int chance;

        public StatRollLine(EStat stat, double value, int chance) {
            this.stat = stat;
            this.value = value;
            this.chance = chance;
        }
    }

    private static String statLinesToLog(List<StatRollLine> lines) {
        if (lines == null || lines.isEmpty())
            return "";
        StringBuilder sb = new StringBuilder();
        for (StatRollLine line : lines) {
            if (line == null || line.stat == null)
                continue;
            if (!sb.isEmpty())
                sb.append(',');
            sb.append(line.stat.name())
                    .append('=')
                    .append(String.format(Locale.US, "%.2f", line.value))
                    .append('@')
                    .append(line.chance);
        }
        return sb.toString();
    }

    // ====== Display sort ======
    public static List<StatRollLine> sortLinesForDisplay(List<StatRollLine> lines) {
        if (lines == null || lines.isEmpty()) {
            return List.of();
        }
        if (lines.size() == 1) {
            return new ArrayList<>(lines);
        }

        List<StatRollLine> out = new ArrayList<>(lines);
        StatRollLine first = out.get(0);
        List<StatRollLine> rest = new ArrayList<>(out.subList(1, out.size()));

        rest.sort((a, b) -> {
            boolean aSame = (a.stat == first.stat);
            boolean bSame = (b.stat == first.stat);

            if (aSame != bSame)
                return aSame ? -1 : 1;

            if (aSame) {
                int c = Double.compare(b.value, a.value);
                if (c != 0)
                    return c;
                return Integer.compare(b.chance, a.chance);
            }

            int n = a.stat.ko.compareTo(b.stat.ko);
            if (n != 0)
                return n;

            int c = Double.compare(b.value, a.value);
            if (c != 0)
                return c;

            return Integer.compare(b.chance, a.chance);
        });

        List<StatRollLine> result = new ArrayList<>();
        result.add(first);
        result.addAll(rest);
        return result;
    }

    // ====== EXP rules ======
    public static int requiredExp(int lvl) {
        return switch (lvl) {
            case 1 -> 100;
            case 2 -> 300;
            case 3 -> 500;
            case 4 -> 1000;
            case 5 -> 5000;
            default -> 0;
        };
    }

    private static int rollExpGain(int level) {
        int bonus = (6 - level);
        int x = ThreadLocalRandom.current().nextInt(1000);
        if (x <= bonus * 2)
            return 100;
        if (x <= 10 + bonus * 2)
            return 10;
        if (x <= 110 * bonus)
            return 3;
        return 1;
    }

    private static Component bonusExpComponent(int gain) {
        if (gain <= 1)
            return Component.text(" (+" + gain + ")", NamedTextColor.GRAY);

        if (gain == 3)
            return Component.text(" (+" + gain + ")", NamedTextColor.AQUA);
        if (gain == 10)
            return Component.text(" (+" + gain + ")", NamedTextColor.GREEN);

        return Component.text(" (+" + gain + ")", NamedTextColor.RED).decorate(TextDecoration.BOLD);
    }

    private static void playBonusExpSound(Player player, int gain) {
        if (gain <= 1)
            return;

        if (gain == 3) {
            player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.9f,
                    1.25f);
            return;
        }
        if (gain == 10) {
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 1.0f, 0.9f);
            player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.8f,
                    1.1f);
            return;
        }
        player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 1.0f, 0.85f);
        player.playSound(player.getLocation(), Sound.ITEM_TOTEM_USE, SoundCategory.PLAYERS, 0.9f, 1.0f);
        player.playSound(player.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.PLAYERS, 0.55f, 0.75f);
    }

    // ====== Read/Write Energy Data ======
    private static int readLevel(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return 1;
        Integer v = meta.getPersistentDataContainer().get(k(KEY_ENERGY_LVL), PersistentDataType.INTEGER);
        return (v == null || v < 1) ? 1 : Math.min(6, v);
    }

    private static int readExp(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return 0;
        Integer v = meta.getPersistentDataContainer().get(k(KEY_ENERGY_EXP), PersistentDataType.INTEGER);
        return (v == null || v < 0) ? 0 : v;
    }

    private static void writeLevelExp(ItemStack item, int lvl, int exp) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;
        PersistentDataContainer dc = meta.getPersistentDataContainer();

        dc.set(k(KEY_ENERGY_LVL), PersistentDataType.INTEGER, Math.max(1, Math.min(6, lvl)));
        dc.set(k(KEY_ENERGY_EXP), PersistentDataType.INTEGER, Math.max(0, exp));

        item.setItemMeta(meta);
        EnhanceInfo.recomputeTotalAndLore(item, EnhanceInfo.match(item));
    }

    private static boolean hasPending(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return false;
        String s = meta.getPersistentDataContainer().get(k(KEY_PENDING), PersistentDataType.STRING);
        return s != null && !s.isBlank();
    }

    private static void clearPending(ItemStack item) {
        if (item == null)
            return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;
        meta.getPersistentDataContainer().remove(k(KEY_PENDING));
        item.setItemMeta(meta);
    }

    private static void writePending(ItemStack item, List<StatRollLine> lines) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;

        StringBuilder sb = new StringBuilder();
        boolean first = true;

        for (StatRollLine line : lines) {
            if (!first)
                sb.append(";");
            first = false;

            sb.append(line.stat.id).append("=")
                    .append(line.value).append("|")
                    .append(line.chance);
        }

        meta.getPersistentDataContainer().set(k(KEY_PENDING), PersistentDataType.STRING, sb.toString());
        item.setItemMeta(meta);
    }

    private static List<StatRollLine> readPendingLines(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return List.of();

        String raw = meta.getPersistentDataContainer().get(k(KEY_PENDING), PersistentDataType.STRING);
        if (raw == null || raw.isBlank())
            return List.of();

        List<StatRollLine> out = new ArrayList<>();
        for (String p : raw.split(";")) {
            String[] kv = p.split("=", 2);
            if (kv.length != 2)
                continue;

            EStat st = byId(kv[0].trim());
            if (st == null)
                continue;

            String right = kv[1].trim();
            String[] vc = right.split("\\|", 2);

            try {
                double v = Double.parseDouble(vc[0].trim());
                int ch = 1;
                if (vc.length == 2) {
                    try {
                        ch = Integer.parseInt(vc[1].trim());
                    } catch (NumberFormatException ignored) {
                    }
                }
                if (v != 0)
                    out.add(new StatRollLine(st, v, Math.max(1, Math.min(3, ch))));
            } catch (NumberFormatException ignored) {
            }
        }
        return out;
    }

    private static EStat byId(String id) {
        for (EStat s : EStat.values()) {
            if (s.id.equals(id))
                return s;
        }
        return null;
    }

    // ====== Apply pending -> current (줄키로 저장) ======
    private static ItemStack applyPendingToCurrent(ItemStack item) {
        List<StatRollLine> lines = readPendingLines(item);

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return item;

        PersistentDataContainer dc = meta.getPersistentDataContainer();

        for (EStat s : EStat.values()) {
            dc.remove(statKey(s));
            for (int i = 1; i <= MAX_LINES; i++) {
                dc.remove(statLineKey(s, i));
                dc.remove(chanceLineKey(s, i));
            }
        }

        int lineNo = 1;
        for (StatRollLine line : lines) {
            if (lineNo > MAX_LINES)
                break;
            dc.set(statLineKey(line.stat, lineNo), PersistentDataType.DOUBLE, line.value);
            dc.set(chanceLineKey(line.stat, lineNo), PersistentDataType.INTEGER, line.chance);
            lineNo++;
        }

        dc.remove(k(KEY_PENDING));

        item.setItemMeta(meta);
        EnhanceInfo.recomputeTotalAndLore(item, EnhanceInfo.match(item));
        return item;
    }

    // ====== Current lines read ======
    private static List<StatRollLine> readCurrentLines(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return List.of();

        PersistentDataContainer dc = meta.getPersistentDataContainer();
        List<StatRollLine> out = new ArrayList<>();

        for (int line = 1; line <= MAX_LINES; line++) {
            EStat found = null;
            Double val = null;
            int ch = 1;

            for (EStat s : EStat.values()) {
                Double v = dc.get(statLineKey(s, line), PersistentDataType.DOUBLE);
                if (v == null || v == 0.0)
                    continue;

                found = s;
                val = v;

                Integer c = dc.get(chanceLineKey(s, line), PersistentDataType.INTEGER);
                if (c != null)
                    ch = c;

                break;
            }

            if (found != null && val != null) {
                out.add(new StatRollLine(found, val, Math.max(1, Math.min(3, ch))));
            }
        }

        for (EStat s : EStat.values()) {
            Double v = dc.get(statKey(s), PersistentDataType.DOUBLE);
            if (v == null || v == 0.0)
                continue;
            out.add(new StatRollLine(s, v, 1));
        }

        return sortLinesForDisplay(out);
    }

    // ====== Display (Dialog용) ======
    private static DialogBody formatLinesBody(List<StatRollLine> lines) {
        if (lines == null || lines.isEmpty()) {
            return DialogBody.plainMessage(Component.text("없음", NamedTextColor.DARK_GRAY), 500);
        }

        StringBuilder sb = new StringBuilder();
        for (StatRollLine line : lines) {
            EStat s = line.stat;
            double v = line.value;

            String valText = "extraOreAmountRange".equals(s.id)
                    ? String.format(java.util.Locale.US, "%.2f", v)
                    : String.valueOf((long) Math.round(v));

            String color = switch (line.chance) {
                case 3 -> "§a§l";
                case 2 -> "§f§l";
                default -> "§7§l";
            };

            sb.append("§7§l").append(s.ko).append(": ")
                    .append(color).append("+").append(valText).append(s.percent ? "%" : "")
                    .append("\n");
        }

        sb.setLength(sb.length() - 1);
        return DialogBody.plainMessage(Component.text(sb.toString()), 500);
    }

    // ====== Weapon check & slot ======
    private static ItemStack getSlotItem(Player player, int slotIndex) {
        PlayerInventory inv = player.getInventory();
        if (slotIndex < 0 || slotIndex >= inv.getSize())
            return null;
        ItemStack it = inv.getItem(slotIndex);
        if (it == null || it.getType().isAir())
            return null;
        return it;
    }

    // =========================================================
    // PlayerStateManager에서 읽어 반영할 때 쓰는 함수 (줄키 합산)
    // =========================================================
    public static void addEnergyStats(ItemStack item, BasicStats to) {
        if (plugin == null)
            return;
        if (item == null || item.getType().isAir())
            return;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer dc = meta.getPersistentDataContainer();

        boolean hasLine = hasAnyLineEnergy(dc);

        double attack = getSum(dc, EStat.attack, hasLine);
        double attackPercent = getSum(dc, EStat.attackPercent, hasLine);
        double critChance = getSum(dc, EStat.critChance, hasLine);
        double critDamage = getSum(dc, EStat.critDamage, hasLine);
        double minDamage = getSum(dc, EStat.minDamage, hasLine);
        double maxDamage = getSum(dc, EStat.maxDamage, hasLine);
        double moveSpeed = getSum(dc, EStat.moveSpeed, hasLine);
        double attackSpeed = getSum(dc, EStat.attackSpeed, hasLine);
        double maxHealth = getSum(dc, EStat.maxHealth, hasLine);
        double defense = getSum(dc, EStat.defense, hasLine);
        double hpRegen = getSum(dc, EStat.hpRegen, hasLine);
        double maxMana = getSum(dc, EStat.maxMana, hasLine);
        double manaRegen = getSum(dc, EStat.manaRegen, hasLine);
        double expGain = getSum(dc, EStat.expGain, hasLine);
        double extraOreChance = getSum(dc, EStat.extraOreChance, hasLine);
        double extraOreAmountRange = getSum(dc, EStat.extraOreAmountRange, hasLine);
        double accuracy = getSum(dc, EStat.accuracy, hasLine);
        double evasion = getSum(dc, EStat.evasion, hasLine);

        double normalMonsterDamage = getSum(dc, EStat.normalMonsterDamage, hasLine);
        double bossMonsterDamage = getSum(dc, EStat.bossMonsterDamage, hasLine);
        double basicAttackDamage = getSum(dc, EStat.basicAttackDamage, hasLine);
        double skillAttackDamage = getSum(dc, EStat.skillAttackDamage, hasLine);

        to.setAttack(to.getAttack() + attack);
        to.setAttackPercent(to.getAttackPercent() + attackPercent);
        to.setCritChance(to.getCritChance() + critChance);
        to.setCritDamage(to.getCritDamage() + critDamage);
        to.setMinDamage(to.getMinDamage() + minDamage);
        to.setMaxDamage(to.getMaxDamage() + maxDamage);
        to.setMoveSpeed(to.getMoveSpeed() + moveSpeed);
        to.setAttackSpeed(to.getAttackSpeed() + attackSpeed);
        to.setMaxHealth(to.getMaxHealth() + maxHealth);
        to.setDefense(to.getDefense() + defense);
        to.setHpRegen(to.getHpRegen() + hpRegen);
        to.setMaxMana(to.getMaxMana() + maxMana);
        to.setManaRegen(to.getManaRegen() + manaRegen);
        to.setExpGain(to.getExpGain() + expGain);
        to.setExtraOreChance(to.getExtraOreChance() + extraOreChance);
        to.setExtraOreAmountRange(to.getExtraOreAmountRange() + extraOreAmountRange);
        to.setAccuracy(to.getAccuracy() + accuracy);
        to.setEvasion(to.getEvasion() + evasion);

        to.setNormalMonsterDamage(to.getNormalMonsterDamage() + normalMonsterDamage);
        to.setBossMonsterDamage(to.getBossMonsterDamage() + bossMonsterDamage);
        to.setBasicAttackDamage(to.getBasicAttackDamage() + basicAttackDamage);
        to.setSkillAttackDamage(to.getSkillAttackDamage() + skillAttackDamage);
    }

    private static boolean hasAnyLineEnergy(PersistentDataContainer dc) {
        for (EStat s : EStat.values()) {
            for (int i = 1; i <= MAX_LINES; i++) {
                if (dc.has(statLineKey(s, i), PersistentDataType.DOUBLE))
                    return true;
            }
        }
        return false;
    }

    private static double getSum(PersistentDataContainer dc, EStat s, boolean hasLine) {
        double sum = 0.0;
        for (int i = 1; i <= MAX_LINES; i++) {
            Double v = dc.get(statLineKey(s, i), PersistentDataType.DOUBLE);
            if (v != null)
                sum += v;
        }
        Double flat = dc.get(statKey(s), PersistentDataType.DOUBLE);
        if (flat != null)
            sum += flat;
        return sum;
    }

    // ====== Power compare ======
    private static PowerCompareResult compareDisplayPower(Player player, ItemStack item) {
        if (plugin == null || player == null || item == null || item.getType().isAir()) {
            return new PowerCompareResult(0, 0);
        }

        PlayerStateManager psm = plugin.getPlayerStateManager();
        if (psm == null)
            return new PowerCompareResult(0, 0);

        PlayerStateManager.GearSlot slot = detectGearSlot(item);
        if (slot == null)
            return new PowerCompareResult(0, 0);

        ItemStack keepPreview = item.clone();
        clearPending(keepPreview);

        ItemStack applyPreview = item.clone();
        applyPendingToCurrent(applyPreview);

        int keepPower = psm.calcDisplayPowerPreview(player, keepPreview, slot);
        int applyPower = psm.calcDisplayPowerPreview(player, applyPreview, slot);

        return new PowerCompareResult(keepPower, applyPower);
    }

    private static String formatPowerDelta(PowerCompareResult r) {
        int diff = r.diff();
        if (diff >= 0)
            return "§a§l+" + diff;
        return "§4§l" + diff;
    }

    public static final class PowerCompareResult {
        public final int keepPower;
        public final int applyPower;

        public PowerCompareResult(int keepPower, int applyPower) {
            this.keepPower = keepPower;
            this.applyPower = applyPower;
        }

        public int diff() {
            return applyPower - keepPower;
        }
    }

    private static PlayerStateManager.GearSlot detectGearSlot(ItemStack item) {
        if (item == null || item.getType().isAir())
            return null;

        Material t = item.getType();
        String n = t.name();
        EnhanceInfo.Profile prof = EnhanceInfo.match(item);
        if (EnhanceInfo.isWeaponProfile(prof))
            return PlayerStateManager.GearSlot.WEAPON;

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
}
