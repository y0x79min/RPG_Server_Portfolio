// EnhanceInfo.java
package org.y0x79min.rPG_Server.enhanced;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Banner;
import org.bukkit.block.BlockState;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class EnhanceInfo {

    private static Plugin plugin;
    private static final String KEY_OWNER_UUID = "enh_owner_uuid";
    private static final String KEY_OWNER_NAME = "enh_owner_name";
    private static final String KEY_SHIELD_VISUAL_TIER = "enh_shield_visual_tier";
    private static final String KEY_PICKAXE_AUTO_EFFICIENCY = "enh_pickaxe_auto_efficiency";
    private static final String KEY_LEGACY_PICKAXE_AUTO_AQUA_AFFINITY = "enh_pickaxe_auto_aqua_affinity";
    private static final String KEY_HELMET_AUTO_AQUA_AFFINITY = "enh_helmet_auto_aqua_affinity";
    private static final String KEY_AXE_AUTO_EFFICIENCY = "enh_axe_auto_efficiency";
    private static final String KEY_BOOTS_AUTO_DEPTH_STRIDER = "enh_boots_auto_depth_strider";
    private static final String KEY_BOW_AUTO_INFINITY = "enh_bow_auto_infinity";
    private static final String KEY_AUTO_UNBREAKING = "enh_auto_unbreaking";
    private static final String KEY_AUTO_UNBREAKING_BASE = "enh_auto_unbreaking_base";
    private static final double PICKAXE_BONUS_TOTAL_VALUE_CAP = 8800.0;
    private static final double PICKAXE_BONUS_MAX_CHANCE = 80.0;
    private static final double PICKAXE_BONUS_MAX_AMOUNT = 3.0;
    public static final int[][] PICKAXE_EFFICIENCY_TOTAL_LEVELS = {
            { 70, 1 },
            { 140, 2 },
            { 210, 3 },
            { 280, 4 },
            { 350, 5 },
            { 420, 6 },
            { 490, 7 },
            { 560, 8 },
            { 630, 9 },
            { 700, 10 },
    };
    public static final int[][] AXE_EFFICIENCY_TOTAL_LEVELS = {
            { 10, 1 },
            { 30, 2 },
            { 60, 3 },
            { 100, 4 },
            { 150, 5 },
            { 300, 6 },
            { 350, 7 },
    };

    // ====== 프로필 목록 ======
    private static final List<Profile> PROFILES = new ArrayList<>();

    public static void init(Plugin pl) {
        plugin = pl;
        PROFILES.clear();

        PROFILES.add(Profile.swordAtkPercent(pl));
        PROFILES.add(Profile.bowAtkPercent(pl));
        PROFILES.add(Profile.wandAtkPercent(pl));
        PROFILES.add(Profile.spearAtkPercent(pl));
        PROFILES.add(Profile.maceAtkPercent(pl));
        PROFILES.add(Profile.shieldAtkPercent(pl));
        PROFILES.add(Profile.pickaxeBonusPercent(pl));
        PROFILES.add(Profile.axeEfficiency(pl));

        PROFILES.add(Profile.helmetAccuracy(pl));
        PROFILES.add(Profile.chestMaxHp(pl));
        PROFILES.add(Profile.legsDefense(pl));
        PROFILES.add(Profile.bootsRegen(pl));
    }

    public static Profile match(ItemStack item) {
        if (item == null)
            return null;
        for (Profile p : PROFILES) {
            if (p.supports(item))
                return p;
        }
        return null;
    }

    public static boolean hasEnhanceData(ItemStack item) {
        if (plugin == null)
            return false;
        if (item == null)
            return false;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return false;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        for (NamespacedKey key : pdc.getKeys()) {
            if (!key.getNamespace().equals(plugin.getName().toLowerCase(Locale.ROOT)))
                continue;
            String k = key.getKey();
            if (k.startsWith("enh_") || k.startsWith("energy_"))
                return true;
        }
        return false;
    }

    public static boolean isOwnedBy(ItemStack item, UUID playerUuid) {
        if (plugin == null)
            return true;
        if (item == null || playerUuid == null)
            return true;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return true;
        String owner = meta.getPersistentDataContainer().get(new NamespacedKey(plugin, KEY_OWNER_UUID),
                PersistentDataType.STRING);
        if (owner == null || owner.isBlank())
            return true;
        return owner.equals(playerUuid.toString());
    }

    public static void updateOwnerNameIfChanged(Player player, ItemStack item) {
        if (plugin == null)
            return;
        if (player == null || item == null || item.getType() == Material.AIR)
            return;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();

        String ownerUuidText = pdc.get(
                new NamespacedKey(plugin, KEY_OWNER_UUID),
                PersistentDataType.STRING);

        // 귀속 아이템 아니면 리턴
        if (ownerUuidText == null || ownerUuidText.isBlank())
            return;

        UUID ownerUuid;
        try {
            ownerUuid = UUID.fromString(ownerUuidText);
        } catch (IllegalArgumentException ex) {
            return;
        }

        // 남의 귀속템이면 현재 플레이어 닉네임으로 바꾸면 안 됨
        if (!ownerUuid.equals(player.getUniqueId()))
            return;

        String currentNick = player.getName();
        if (RPG_Server.getInstance() != null && RPG_Server.getInstance().getPlayerInfoManager() != null) {
            String n = RPG_Server.getInstance().getPlayerInfoManager().getDisplayNickname(player);
            if (n != null && !n.isBlank())
                currentNick = n;
        }

        String savedOwnerName = pdc.get(
                new NamespacedKey(plugin, KEY_OWNER_NAME),
                PersistentDataType.STRING);

        if (currentNick.equals(savedOwnerName))
            return;

        pdc.set(
                new NamespacedKey(plugin, KEY_OWNER_NAME),
                PersistentDataType.STRING,
                currentNick);

        meta.displayName(Component.text(boundNameOf(currentNick, item.getType()), NamedTextColor.WHITE));
        item.setItemMeta(meta);
    }

    public static void refreshOwnerNameFromTag(ItemStack item) {
        if (plugin == null)
            return;
        if (item == null || item.getType() == Material.AIR)
            return;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();

        String ownerUuidText = pdc.get(
                new NamespacedKey(plugin, KEY_OWNER_UUID),
                PersistentDataType.STRING);

        // 귀속 아이템 아니면 리턴
        if (ownerUuidText == null || ownerUuidText.isBlank())
            return;

        UUID ownerUuid;
        try {
            ownerUuid = UUID.fromString(ownerUuidText);
        } catch (IllegalArgumentException ex) {
            return;
        }

        String latestNick = null;

        if (RPG_Server.getInstance() != null && RPG_Server.getInstance().getPlayerInfoManager() != null) {
            latestNick = RPG_Server.getInstance().getPlayerInfoManager().getDisplayNickname(ownerUuid);
        }

        if (latestNick == null || latestNick.isBlank()) {
            latestNick = Bukkit.getOfflinePlayer(ownerUuid).getName();
        }

        if (latestNick == null || latestNick.isBlank())
            return;

        String savedOwnerName = pdc.get(
                new NamespacedKey(plugin, KEY_OWNER_NAME),
                PersistentDataType.STRING);

        if (latestNick.equals(savedOwnerName))
            return;

        pdc.set(
                new NamespacedKey(plugin, KEY_OWNER_NAME),
                PersistentDataType.STRING,
                latestNick);

        meta.displayName(Component.text(boundNameOf(latestNick, item.getType()), NamedTextColor.WHITE));
        item.setItemMeta(meta);
    }

    public static boolean unbindOwner(ItemStack item) {
        if (plugin == null)
            return false;
        if (item == null || item.getType() == Material.AIR)
            return false;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return false;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();

        NamespacedKey ownerUuidKey = new NamespacedKey(plugin, KEY_OWNER_UUID);
        NamespacedKey ownerNameKey = new NamespacedKey(plugin, KEY_OWNER_NAME);

        boolean hadOwner = pdc.has(ownerUuidKey, PersistentDataType.STRING)
                || pdc.has(ownerNameKey, PersistentDataType.STRING);

        pdc.remove(ownerUuidKey);
        pdc.remove(ownerNameKey);

        // 귀속으로 바뀐 커스텀 이름까지 완전히 제거
        // null로 두면 마크 기본 아이템 이름으로 돌아감
        meta.displayName(null);

        item.setItemMeta(meta);

        return hadOwner;
    }

    public static void setOwnerIfAbsent(Player player, ItemStack item) {
        if (hasOwnerTag(item))
            return;
        bindOwner(player, item);
    }

    public static void bindOwner(Player player, ItemStack item) {
        if (plugin == null)
            return;
        if (player == null || item == null)
            return;
        Profile p = match(item);
        if (p == null)
            return;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();

        String nick = player.getName();
        if (RPG_Server.getInstance() != null && RPG_Server.getInstance().getPlayerInfoManager() != null) {
            String n = RPG_Server.getInstance().getPlayerInfoManager().getDisplayNickname(player);
            if (n != null && !n.isBlank())
                nick = n;
        }

        pdc.set(new NamespacedKey(plugin, KEY_OWNER_UUID), PersistentDataType.STRING, player.getUniqueId().toString());
        pdc.set(new NamespacedKey(plugin, KEY_OWNER_NAME), PersistentDataType.STRING, nick);
        meta.displayName(Component.text(boundNameOf(nick, item.getType()), NamedTextColor.WHITE));
        item.setItemMeta(meta);
    }

    public static String previewBoundName(Player player, ItemStack item) {
        String nick = (player == null ? "플레이어" : player.getName());
        if (player != null && RPG_Server.getInstance() != null
                && RPG_Server.getInstance().getPlayerInfoManager() != null) {
            String n = RPG_Server.getInstance().getPlayerInfoManager().getDisplayNickname(player);
            if (n != null && !n.isBlank())
                nick = n;
        }
        return boundNameOf(nick, item == null ? null : item.getType());
    }

    public static String boundNameOf(String ownerName, Material type) {
        return ownerName + "§f의 " + toSimpleItemTypeKo(type);
    }

    public static String getOwnerName(ItemStack item) {
        if (plugin == null || item == null)
            return null;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return null;
        return meta.getPersistentDataContainer().get(
                new NamespacedKey(plugin, KEY_OWNER_NAME),
                PersistentDataType.STRING);
    }

    public static boolean hasOwnerTag(ItemStack item) {
        if (plugin == null)
            return false;
        if (item == null)
            return false;

        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return false;

        String owner = meta.getPersistentDataContainer().get(
                new NamespacedKey(plugin, KEY_OWNER_UUID),
                PersistentDataType.STRING);
        return owner != null && !owner.isBlank();
    }

    public static int durabilityPercent(ItemStack item) {
        if (item == null || item.getType().getMaxDurability() <= 0)
            return 100;
        ItemMeta meta = item.getItemMeta();
        if (!(meta instanceof org.bukkit.inventory.meta.Damageable dmg))
            return 100;

        int max = item.getType().getMaxDurability();
        int remain = Math.max(0, max - dmg.getDamage());
        return (int) Math.round((remain * 100.0) / max);
    }

    public static int durabilityPenaltyPercent(ItemStack item) {
        int pct = durabilityPercent(item);
        if (pct >= 71)
            return 0;
        if (pct >= 51)
            return 10;
        if (pct >= 31)
            return 20;
        if (pct >= 21)
            return 40;
        if (pct >= 11)
            return 60;
        if (pct >= 6)
            return 80;
        return 90;
    }

    public static int durabilityPenaltyTier(ItemStack item) {
        int pct = durabilityPercent(item);
        if (pct >= 71)
            return 0;
        if (pct >= 51)
            return 1;
        if (pct >= 31)
            return 2;
        if (pct >= 21)
            return 3;
        if (pct >= 11)
            return 4;
        if (pct >= 6)
            return 5;
        return 6;
    }

    public static double enhanceEfficiencyMultiplier(ItemStack item) {
        return Math.max(0.0, 1.0 - (durabilityPenaltyPercent(item) / 100.0));
    }

    public static boolean isArmorProfile(Profile p) {
        if (p == null)
            return false;
        return p.id.equals("acc_helmet") || p.id.equals("maxhp_chest") || p.id.equals("def_legs")
                || p.id.equals("regen_boots");
    }

    public static boolean isWeaponProfile(Profile p) {
        if (p == null)
            return false;
        return p.id.startsWith("atk_percent_") || p.id.equals("pickaxe_bonus") || p.id.equals("axe_efficiency");
    }

    public static boolean isAxeEfficiencyProfile(Profile p) {
        return p != null && p.id.equals("axe_efficiency");
    }

    public static boolean isToolEfficiencyProfile(Profile p) {
        return p != null && (p.id.equals("pickaxe_bonus") || p.id.equals("axe_efficiency"));
    }

    public static boolean isAxeMaterial(Material type) {
        if (type == null)
            return false;
        return type == Material.WOODEN_AXE
                || type == Material.STONE_AXE
                || type == Material.IRON_AXE
                || type == Material.GOLDEN_AXE
                || type == Material.DIAMOND_AXE
                || type == Material.NETHERITE_AXE
                || type == Material.matchMaterial("COPPER_AXE");
    }

    public static int calcEnhanceSuccessChance(int curLvl, int maxLevel) {
        if (curLvl >= maxLevel)
            return 0;

        // 0강 100% -> 31강 30%
        if (curLvl <= 31) {
            return (int) Math.round(100.0 - ((70.0 / 31.0) * curLvl));
        }

        if (curLvl <= 40)
            return 30;
        if (curLvl <= 50)
            return 28;
        if (curLvl <= 60)
            return 25;
        if (curLvl <= 70)
            return 20;
        if (curLvl <= 80)
            return 15;
        if (curLvl <= 90)
            return 10;

        return 5;
    }

    public static int calcEnhanceDowngradeChance(int curLvl) {
        if (curLvl <= 0)
            return 0;

        // 1~30강까지 하락확률 30%
        if (curLvl <= 30)
            return 30;

        // 91~100강은 하락확률 3%
        if (curLvl >= 91)
            return 3;

        // 그 외는 성공확률 - 5%
        return Math.max(0, calcEnhanceSuccessChance(curLvl, 100) - 5);
    }

    public static int calcEnhanceActualDowngradeChance(int curLvl, int maxLevel) {
        if (curLvl <= 0 || curLvl >= maxLevel)
            return 0;

        int successChance = calcEnhanceSuccessChance(curLvl, maxLevel);
        int maxDowngradeChance = Math.max(0, 100 - successChance);
        return Math.min(calcEnhanceDowngradeChance(curLvl), maxDowngradeChance);
    }

    public static int calcEnhanceKeepChance(int curLvl, int maxLevel) {
        if (curLvl >= maxLevel)
            return 0;

        int successChance = calcEnhanceSuccessChance(curLvl, maxLevel);
        int downgradeChance = calcEnhanceActualDowngradeChance(curLvl, maxLevel);
        return Math.max(0, 100 - successChance - downgradeChance);
    }

    public static double pickaxeBonusChanceFromTotal(double totalPercent) {
        double normalized = Math.max(0.0, Math.min(1.0, totalPercent / PICKAXE_BONUS_TOTAL_VALUE_CAP));
        return PICKAXE_BONUS_MAX_CHANCE * normalized;
    }

    public static double pickaxeBonusAmountFromTotal(double totalPercent) {
        double normalized = Math.max(0.0, Math.min(1.0, totalPercent / PICKAXE_BONUS_TOTAL_VALUE_CAP));
        return PICKAXE_BONUS_MAX_AMOUNT * normalized;
    }

    public static int pickaxeEfficiencyLevelFromTotalLevel(int totalLevel) {
        return efficiencyLevelFromTotalLevel(totalLevel, PICKAXE_EFFICIENCY_TOTAL_LEVELS);
    }

    public static int axeEfficiencyLevelFromTotalLevel(int totalLevel) {
        return efficiencyLevelFromTotalLevel(totalLevel, AXE_EFFICIENCY_TOTAL_LEVELS);
    }

    private static int efficiencyLevelFromTotalLevel(int totalLevel, int[][] thresholds) {
        int efficiencyLevel = 0;
        for (int[] threshold : thresholds) {
            if (threshold == null || threshold.length < 2)
                continue;
            if (totalLevel >= threshold[0]) {
                efficiencyLevel = Math.max(efficiencyLevel, threshold[1]);
            }
        }
        return Math.max(0, efficiencyLevel);
    }

    public static String pickaxeEfficiencyGuideText() {
        return "§b자원 강화 총합 70강마다 효율이 1씩 증가합니다."
                + "\n" + unbreakingGuideText()
                + "\n" + pickaxeToolHasteGuideText();
    }

    public static String axeEfficiencyGuideText() {
        return efficiencyGuideText(AXE_EFFICIENCY_TOTAL_LEVELS)
                + "\n" + unbreakingGuideText()
                + "\n" + toolHasteGuideText();
    }

    public static String bootsDepthStriderGuideText() {
        return "§b자원 강화 합 100강에 물갈퀴 I, 200강에 물갈퀴 II, 300강에 물갈퀴 III이 적용됩니다."
                + "\n" + unbreakingGuideText();
    }

    public static String helmetAquaAffinityGuideText() {
        return "§b자원 강화 합 200강에 친수성이 적용됩니다."
                + "\n" + unbreakingGuideText();
    }

    public static String unbreakingGuideText() {
        return "§b자원강화 총합 100강마다 내구성이 1씩 증가합니다.";
    }

    private static String toolHasteGuideText() {
        return "§e200강: 우클릭 시 성급함 I 30초 §7(쿨타임 90초)"
                + "\n§e300강: 우클릭 시 성급함 II 30초 §7(쿨타임 80초)"
                + "\n§e350강: 우클릭 시 성급함 III 30초 §7(쿨타임 70초)";
    }

    private static String pickaxeToolHasteGuideText() {
        return "§e총합 200강마다 곡괭이 스킬 레벨이 1씩 증가합니다."
                + "\n§7스킬 1레벨: 우클릭시 성급함I 30초 발동§8(쿨타임 90s)"
                + "\n§7스킬 2레벨: 우클릭시 성급함II 30초 발동§8(쿨타임 80s)"
                + "\n§7스킬 3레벨: 우클릭시 성급함III 30초 발동§8(쿨타임 70s)";
    }

    private static String efficiencyGuideText(int[][] thresholds) {
        StringBuilder text = new StringBuilder("§f자원 강화 합이 ");
        boolean first = true;
        for (int[] threshold : thresholds) {
            if (threshold == null || threshold.length < 2)
                continue;
            if (!first)
                text.append("§f · ");
            text.append("§e").append(threshold[0]).append("강");
            first = false;
        }
        text.append("§f마다 §e효율 인챈트 레벨이 상승§f합니다.");
        return text.toString();
    }

    private static String trimDouble(double value, int maxDecimal) {
        java.math.BigDecimal bd = java.math.BigDecimal.valueOf(value)
                .setScale(maxDecimal, java.math.RoundingMode.HALF_UP)
                .stripTrailingZeros();

        return bd.toPlainString();
    }

    private static Component pickaxeResourceLoreLine(Res res, int lvl, int rawValue) {
        double chance = pickaxeBonusChanceFromTotal(rawValue);
        double amount = pickaxeBonusAmountFromTotal(rawValue);

        return Component.text("[", NamedTextColor.WHITE)
                .append(Component.text("+" + lvl, res.color).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.WHITE))
                .append(Component.text(res.ko + ": ", res.color))
                .append(Component.text(
                        "+" + trimDouble(chance, 2) + "% / +" + trimDouble(amount, 2) + "개",
                        res.color).decorate(TextDecoration.BOLD));
    }

    private static Component axeResourceLoreLine(Res res, int lvl) {
        return Component.text("[", NamedTextColor.WHITE)
                .append(Component.text("+" + lvl, res.color).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.WHITE))
                .append(Component.text(res.ko + ": ", res.color))
                .append(Component.text("효율 강화", res.color).decorate(TextDecoration.BOLD));
    }

    public static String toSimpleItemTypeKo(Material type) {
        if (type == null)
            return "장비";
        String n = type.name();
        if (n.endsWith("_SWORD"))
            return "검";
        if (n.equals("BOW"))
            return "활";
        if (n.equals("CROSSBOW"))
            return "쇠뇌";
        if (n.endsWith("_HOE"))
            return "완드";
        if (n.endsWith("_SPEAR"))
            return "창";
        if (n.equals("TRIDENT"))
            return "삼지창";
        if (n.equals("MACE"))
            return "철퇴";
        if (n.equals("SHIELD"))
            return "방패";
        if (n.endsWith("_PICKAXE"))
            return "곡괭이";
        if (n.endsWith("_AXE"))
            return "도끼";
        if (n.endsWith("_HELMET"))
            return "투구";
        if (n.endsWith("_CHESTPLATE"))
            return "갑옷";
        if (n.endsWith("_LEGGINGS"))
            return "바지";
        if (n.endsWith("_BOOTS"))
            return "신발";
        return "장비";
    }

    // =========================
    // 자원 정의
    // =========================
    public enum Res {
        WOOD("나무", "원목", NamedTextColor.GREEN),
        STONE("돌", "매끄러운 돌", NamedTextColor.GRAY),
        COPPER("구리", "구리 주괴", NamedTextColor.GOLD),
        IRON("철", "철 주괴", NamedTextColor.WHITE),
        GOLD("금", "금 주괴", NamedTextColor.YELLOW),
        DIAMOND("다이아", "다이아몬드", NamedTextColor.AQUA),
        NETHER("네더", "네더라이트 주괴", NamedTextColor.DARK_PURPLE),

        LEATHER("가죽", "가죽", NamedTextColor.GOLD);

        public final String ko;
        public final String matKo;
        public final NamedTextColor color;

        Res(String ko, String matKo, NamedTextColor color) {
            this.ko = ko;
            this.matKo = matKo;
            this.color = color;
        }

        public boolean matches(Material m) {
            if (m == null)
                return false;
            return switch (this) {
                case WOOD -> isAnyLog(m);
                case STONE -> (m == Material.SMOOTH_STONE);
                case COPPER -> (m == Material.COPPER_INGOT);
                case IRON -> (m == Material.IRON_INGOT);
                case GOLD -> (m == Material.GOLD_INGOT);
                case DIAMOND -> (m == Material.DIAMOND);
                case NETHER -> (m == Material.NETHERITE_INGOT);
                case LEATHER -> (m == Material.LEATHER);
            };
        }

        private static boolean isAnyLog(Material m) {
            String n = m.name();
            return n.endsWith("_LOG") || n.endsWith("_STEM") || n.endsWith("_HYPHAE");
        }
    }

    // =========================
    // 프로필
    // =========================
    public static final class Profile {
        public final String id;
        public final String totalStatKo;
        public final boolean suffixPercent;
        public final int displayScale;
        public final int maxLevel;
        public final List<Res> resources;

        private final SupportCheck supportCheck;
        private final Upgrade upgrade;
        private final BaseMap baseMap;
        private final int multiply;

        private final NamespacedKey totalKey;
        private final EnumMap<Res, KeyPair> keyPairs = new EnumMap<>(Res.class);

        private Profile(Plugin pl,
                String id,
                String totalStatKo,
                boolean suffixPercent,
                int displayScale,
                int maxLevel,
                List<Res> resources,
                SupportCheck supportCheck,
                Upgrade upgrade,
                BaseMap baseMap,
                int multiply) {

            this.id = id;
            this.totalStatKo = totalStatKo;
            this.suffixPercent = suffixPercent;
            this.displayScale = displayScale;
            this.maxLevel = maxLevel;
            this.resources = resources;
            this.supportCheck = supportCheck;
            this.upgrade = upgrade;
            this.baseMap = baseMap;
            this.multiply = multiply;

            this.totalKey = new NamespacedKey(pl, "enh_" + id + "_total");
            for (Res r : resources) {
                NamespacedKey lvl = new NamespacedKey(pl,
                        "enh_" + id + "_" + r.name().toLowerCase(Locale.ROOT) + "_lvl");
                NamespacedKey val = new NamespacedKey(pl,
                        "enh_" + id + "_" + r.name().toLowerCase(Locale.ROOT) + "_val");
                keyPairs.put(r, new KeyPair(lvl, val));
            }
        }

        public boolean supports(ItemStack item) {
            return supportCheck.supports(item);
        }

        public int valueForLevel(Res r, int level) {
            level = Math.max(0, Math.min(maxLevel, level));
            if (level == 0)
                return 0;

            int base = baseMap.baseOf(r);
            return tierSum(level, base) * multiply;
        }

        public void applyUpgrade(ItemStack item, Res successRes) {
            upgrade.apply(item, successRes);
        }

        public String format(int rawValue) {
            int scale = Math.max(1, displayScale);

            if (scale == 1) {
                return suffixPercent ? (rawValue + "%") : String.valueOf(rawValue);
            }

            int whole = rawValue / scale;
            int frac = Math.abs(rawValue % scale);

            if (frac == 0) {
                return suffixPercent ? (whole + "%") : String.valueOf(whole);
            }
            return suffixPercent ? (whole + "." + frac + "%") : (whole + "." + frac);
        }

        private static int tierSum(int level, int base) {
            int full = level / 10;
            int rem = level % 10;

            int total = 0;
            for (int t = 1; t <= full; t++)
                total += 10 * base * t;
            if (rem > 0)
                total += rem * base * (full + 1);
            return total;
        }

        // ===== 프로필 팩토리 =====
        public static Profile swordAtkPercent(Plugin pl) {
            return new Profile(
                    pl,
                    "atk_percent_sword",
                    "총 공격력퍼센트",
                    true,
                    1,
                    100,
                    List.of(Res.WOOD, Res.STONE, Res.COPPER, Res.IRON, Res.GOLD, Res.DIAMOND, Res.NETHER),
                    item -> item != null && item.getType().name().endsWith("_SWORD"),
                    Upgrade.swordUpgrade(),
                    BaseMap.swordLike(),
                    1);
        }

        public static Profile bowAtkPercent(Plugin pl) {
            return new Profile(
                    pl,
                    "atk_percent_bow",
                    "총 공격력퍼센트",
                    true,
                    1,
                    100,
                    List.of(Res.WOOD, Res.STONE, Res.COPPER, Res.IRON, Res.GOLD, Res.DIAMOND, Res.NETHER),
                    item -> item != null && (item.getType() == Material.BOW || item.getType() == Material.CROSSBOW),
                    Upgrade.noUpgrade(),
                    BaseMap.swordLike(),
                    1);
        }

        public static Profile wandAtkPercent(Plugin pl) {
            return new Profile(
                    pl,
                    "atk_percent_wand",
                    "총 공격력퍼센트",
                    true,
                    1,
                    100,
                    List.of(Res.WOOD, Res.STONE, Res.COPPER, Res.IRON, Res.GOLD, Res.DIAMOND, Res.NETHER),
                    item -> WeaponType.fromItem(item) == WeaponType.WAND,
                    Upgrade.wandUpgrade(),
                    BaseMap.swordLike(),
                    1);
        }

        public static Profile spearAtkPercent(Plugin pl) {
            return new Profile(pl, "atk_percent_spear", "총 공격력퍼센트", true, 1, 100,
                    List.of(Res.WOOD, Res.STONE, Res.COPPER, Res.IRON, Res.GOLD, Res.DIAMOND, Res.NETHER),
                    item -> item != null
                            && (item.getType() == Material.TRIDENT || item.getType().name().endsWith("_SPEAR")),
                    Upgrade.spearUpgrade(), BaseMap.swordLike(), 1);
        }

        public static Profile maceAtkPercent(Plugin pl) {
            return new Profile(pl, "atk_percent_mace", "총 공격력퍼센트", true, 1, 100,
                    List.of(Res.WOOD, Res.STONE, Res.COPPER, Res.IRON, Res.GOLD, Res.DIAMOND, Res.NETHER),
                    item -> item != null && item.getType() == Material.MACE,
                    Upgrade.noUpgrade(), BaseMap.swordLike(), 1);
        }

        public static Profile shieldAtkPercent(Plugin pl) {
            return new Profile(pl, "atk_percent_shield", "총 공격력퍼센트", true, 1, 100,
                    List.of(Res.WOOD, Res.STONE, Res.COPPER, Res.IRON, Res.GOLD, Res.DIAMOND, Res.NETHER),
                    item -> item != null && item.getType() == Material.SHIELD,
                    Upgrade.shieldColorUpgrade(), BaseMap.swordLike(), 1);
        }

        public static Profile pickaxeBonusPercent(Plugin pl) {
            return new Profile(pl, "pickaxe_bonus", "추가 광물 획득 보너스", true, 1, 100,
                    List.of(Res.WOOD, Res.STONE, Res.COPPER, Res.IRON, Res.GOLD, Res.DIAMOND, Res.NETHER),
                    item -> item != null && item.getType().name().endsWith("_PICKAXE"),
                    Upgrade.pickaxeUpgrade(), BaseMap.swordLike(), 1);
        }

        public static Profile axeEfficiency(Plugin pl) {
            return new Profile(pl, "axe_efficiency", "효율", false, 1, 50,
                    List.of(Res.WOOD, Res.STONE, Res.COPPER, Res.IRON, Res.GOLD, Res.DIAMOND, Res.NETHER),
                    item -> item != null && isAxeMaterial(item.getType()),
                    Upgrade.axeUpgrade(), BaseMap.swordLike(), 1);
        }

        public static Profile helmetAccuracy(Plugin pl) {
            return new Profile(
                    pl,
                    "acc_helmet",
                    "총 명중",
                    false,
                    10,
                    100,
                    List.of(Res.LEATHER, Res.COPPER, Res.IRON, Res.GOLD, Res.DIAMOND, Res.NETHER),
                    item -> item != null && item.getType().name().endsWith("_HELMET"),
                    Upgrade.armorUpgrade(ArmorPiece.HELMET),
                    BaseMap.armorLike(),
                    1);
        }

        public static Profile chestMaxHp(Plugin pl) {
            return new Profile(
                    pl,
                    "maxhp_chest",
                    "총 최대체력",
                    false,
                    1,
                    100,
                    List.of(Res.LEATHER, Res.COPPER, Res.IRON, Res.GOLD, Res.DIAMOND, Res.NETHER),
                    item -> item != null && item.getType().name().endsWith("_CHESTPLATE"),
                    Upgrade.armorUpgrade(ArmorPiece.CHESTPLATE),
                    BaseMap.armorLike(),
                    10);
        }

        public static Profile legsDefense(Plugin pl) {
            return new Profile(
                    pl,
                    "def_legs",
                    "총 방어력",
                    false,
                    10,
                    100,
                    List.of(Res.LEATHER, Res.COPPER, Res.IRON, Res.GOLD, Res.DIAMOND, Res.NETHER),
                    item -> item != null && item.getType().name().endsWith("_LEGGINGS"),
                    Upgrade.armorUpgrade(ArmorPiece.LEGGINGS),
                    BaseMap.armorLike(),
                    1);
        }

        public static Profile bootsRegen(Plugin pl) {
            return new Profile(
                    pl,
                    "regen_boots",
                    "총 체력재생",
                    false,
                    1,
                    100,
                    List.of(Res.LEATHER, Res.COPPER, Res.IRON, Res.GOLD, Res.DIAMOND, Res.NETHER),
                    item -> item != null && item.getType().name().endsWith("_BOOTS"),
                    Upgrade.armorUpgrade(ArmorPiece.BOOTS),
                    BaseMap.armorLike(),
                    1);
        }
    }

    // =========================
    // base 규칙
    // =========================
    private interface BaseMap {
        int baseOf(Res r);

        static BaseMap swordLike() {
            return r -> switch (r) {
                case WOOD, STONE -> 1;
                case COPPER, IRON, GOLD -> 2;
                case DIAMOND -> 3;
                case NETHER -> 5;
                default -> 0;
            };
        }

        static BaseMap armorLike() {
            return r -> switch (r) {
                case LEATHER -> 1;
                case IRON, COPPER, GOLD -> 2;
                case DIAMOND -> 3;
                case NETHER -> 5;
                default -> 0;
            };
        }
    }

    // =========================
    // 승급
    // =========================
    private interface Upgrade {
        void apply(ItemStack item, Res successRes);

        static Upgrade noUpgrade() {
            return (item, successRes) -> {
            };
        }

        static Upgrade swordUpgrade() {
            return (item, successRes) -> {
                if (item == null)
                    return;
                Material cur = item.getType();
                if (!cur.name().endsWith("_SWORD"))
                    return;

                int curTier = swordTier(cur);
                int targetTier = swordResTier(successRes);
                if (targetTier <= curTier)
                    return;

                Material next = materialOfSwordTier(targetTier);
                if (next != null)
                    item.setType(next);
            };
        }

        static Upgrade shieldColorUpgrade() {
            return (item, successRes) -> {
                if (item == null || item.getType() != Material.SHIELD || plugin == null)
                    return;

                int targetTier = swordResTier(successRes);
                if (targetTier <= 0)
                    return;

                ItemMeta meta = item.getItemMeta();
                if (!(meta instanceof BlockStateMeta blockStateMeta))
                    return;

                PersistentDataContainer pdc = blockStateMeta.getPersistentDataContainer();
                NamespacedKey tierKey = new NamespacedKey(plugin, KEY_SHIELD_VISUAL_TIER);
                int currentTier = pdc.getOrDefault(tierKey, PersistentDataType.INTEGER,
                        inferShieldVisualTier(blockStateMeta));
                if (targetTier <= currentTier)
                    return;

                DyeColor color = shieldColorOfTier(targetTier);
                if (color == null)
                    return;

                BlockState state = blockStateMeta.getBlockState();
                if (!(state instanceof Banner banner))
                    return;

                banner.setBaseColor(color);
                banner.update(true);
                blockStateMeta.setBlockState(banner);
                pdc.set(tierKey, PersistentDataType.INTEGER, targetTier);
                item.setItemMeta(blockStateMeta);
            };
        }

        static Upgrade pickaxeUpgrade() {
            return (item, successRes) -> {
                if (item == null)
                    return;

                Material cur = item.getType();
                if (!cur.name().endsWith("_PICKAXE"))
                    return;

                int curTier = pickaxeTier(cur);
                int targetTier = swordResTier(successRes);

                if (targetTier <= curTier)
                    return;

                Material next = materialOfPickaxeTier(targetTier);
                if (next != null)
                    item.setType(next);
            };
        }

        static Upgrade axeUpgrade() {
            return (item, successRes) -> {
                if (item == null)
                    return;

                Material cur = item.getType();
                if (!isAxeMaterial(cur))
                    return;

                int curTier = axeTier(cur);
                int targetTier = swordResTier(successRes);

                if (targetTier <= curTier)
                    return;

                Material next = materialOfAxeTier(targetTier);
                if (next != null)
                    item.setType(next);
            };
        }

        private static int pickaxeTier(Material m) {
            return switch (m.name()) {
                case "WOODEN_PICKAXE" -> 0;
                case "STONE_PICKAXE" -> 1;
                case "COPPER_PICKAXE" -> 2;
                case "IRON_PICKAXE" -> 3;
                case "GOLDEN_PICKAXE" -> 4;
                case "DIAMOND_PICKAXE" -> 5;
                case "NETHERITE_PICKAXE" -> 6;
                default -> -1;
            };
        }

        private static Material materialOfPickaxeTier(int tier) {
            return switch (tier) {
                case 0 -> Material.WOODEN_PICKAXE;
                case 1 -> Material.STONE_PICKAXE;
                case 2 -> Material.matchMaterial("COPPER_PICKAXE");
                case 3 -> Material.IRON_PICKAXE;
                case 4 -> Material.GOLDEN_PICKAXE;
                case 5 -> Material.DIAMOND_PICKAXE;
                case 6 -> Material.NETHERITE_PICKAXE;
                default -> null;
            };
        }

        private static int axeTier(Material m) {
            return switch (m.name()) {
                case "WOODEN_AXE" -> 0;
                case "STONE_AXE" -> 1;
                case "COPPER_AXE" -> 2;
                case "IRON_AXE" -> 3;
                case "GOLDEN_AXE" -> 4;
                case "DIAMOND_AXE" -> 5;
                case "NETHERITE_AXE" -> 6;
                default -> -1;
            };
        }

        private static Material materialOfAxeTier(int tier) {
            return switch (tier) {
                case 0 -> Material.WOODEN_AXE;
                case 1 -> Material.STONE_AXE;
                case 2 -> Material.matchMaterial("COPPER_AXE");
                case 3 -> Material.IRON_AXE;
                case 4 -> Material.GOLDEN_AXE;
                case 5 -> Material.DIAMOND_AXE;
                case 6 -> Material.NETHERITE_AXE;
                default -> null;
            };
        }

        static Upgrade wandUpgrade() {
            return (item, successRes) -> {
                if (item == null)
                    return;
                Material cur = item.getType();
                if (!cur.name().endsWith("_HOE"))
                    return;

                int curTier = wandTier(cur);
                int targetTier = swordResTier(successRes);
                if (targetTier <= curTier)
                    return;

                Material next = materialOfWandTier(targetTier);
                if (next != null)
                    item.setType(next);
            };
        }

        private static int wandTier(Material m) {
            return switch (m.name()) {
                case "WOODEN_HOE" -> 0;
                case "STONE_HOE" -> 1;
                case "COPPER_HOE" -> 2;
                case "IRON_HOE" -> 3;
                case "GOLDEN_HOE" -> 4;
                case "DIAMOND_HOE" -> 5;
                case "NETHERITE_HOE" -> 6;
                default -> -1;
            };
        }

        private static Material materialOfWandTier(int tier) {
            return switch (tier) {
                case 0 -> Material.WOODEN_HOE;
                case 1 -> Material.STONE_HOE;
                case 2 -> Material.matchMaterial("COPPER_HOE");
                case 3 -> Material.IRON_HOE;
                case 4 -> Material.GOLDEN_HOE;
                case 5 -> Material.DIAMOND_HOE;
                case 6 -> Material.NETHERITE_HOE;
                default -> null;
            };
        }

        static Upgrade spearUpgrade() {
            return (item, successRes) -> {
                if (item == null)
                    return;
                Material cur = item.getType();
                String n = cur.name();
                if (!n.endsWith("_SPEAR"))
                    return; // 삼지창은 등급 승급 없음

                int curTier = swordTierByName(n.replace("_SPEAR", "_SWORD"));
                int targetTier = swordResTier(successRes);
                if (targetTier <= curTier)
                    return;

                Material next = materialOfSpearTier(targetTier);
                if (next != null)
                    item.setType(next);
            };
        }

        static Upgrade armorUpgrade(ArmorPiece piece) {
            return (item, successRes) -> {
                if (item == null)
                    return;
                Material cur = item.getType();
                String n = cur.name();
                if (!n.endsWith(piece.suffix))
                    return;

                int curTier = armorTier(cur);
                int targetTier = armorResTier(successRes);
                if (targetTier <= curTier)
                    return;

                Material next = materialOfArmorTier(piece, targetTier);
                if (next != null)
                    item.setType(next);
            };
        }

        private static int swordTier(Material m) {
            return swordTierByName(m.name());
        }

        private static int swordTierByName(String name) {
            return switch (name) {
                case "WOODEN_SWORD" -> 0;
                case "STONE_SWORD" -> 1;
                case "COPPER_SWORD" -> 2;
                case "IRON_SWORD" -> 3;
                case "GOLDEN_SWORD" -> 4;
                case "DIAMOND_SWORD" -> 5;
                case "NETHERITE_SWORD" -> 6;
                default -> -1;
            };
        }

        private static int swordResTier(Res r) {
            return switch (r) {
                case WOOD -> 0;
                case STONE -> 1;
                case COPPER -> 2;
                case IRON -> 3;
                case GOLD -> 4;
                case DIAMOND -> 5;
                case NETHER -> 6;
                default -> -1;
            };
        }

        private static int inferShieldVisualTier(BlockStateMeta meta) {
            BlockState state = meta.getBlockState();
            if (!(state instanceof Banner banner))
                return 0;
            DyeColor color = banner.getBaseColor();
            if (color == null)
                return 0;
            return switch (color) {
                case GRAY -> 1;
                case ORANGE -> 2;
                case LIGHT_GRAY -> 3;
                case YELLOW -> 4;
                case LIGHT_BLUE -> 5;
                case BLACK -> 6;
                default -> 0;
            };
        }

        private static DyeColor shieldColorOfTier(int tier) {
            return switch (tier) {
                case 1 -> DyeColor.GRAY;
                case 2 -> DyeColor.ORANGE;
                case 3 -> DyeColor.LIGHT_GRAY;
                case 4 -> DyeColor.YELLOW;
                case 5 -> DyeColor.LIGHT_BLUE;
                case 6 -> DyeColor.BLACK;
                default -> null;
            };
        }

        private static Material materialOfSwordTier(int tier) {
            return switch (tier) {
                case 0 -> Material.WOODEN_SWORD;
                case 1 -> Material.STONE_SWORD;
                case 2 -> Material.matchMaterial("COPPER_SWORD");
                case 3 -> Material.IRON_SWORD;
                case 4 -> Material.GOLDEN_SWORD;
                case 5 -> Material.DIAMOND_SWORD;
                case 6 -> Material.NETHERITE_SWORD;
                default -> null;
            };
        }

        private static Material materialOfSpearTier(int tier) {
            String name = switch (tier) {
                case 0 -> "WOODEN_SPEAR";
                case 1 -> "STONE_SPEAR";
                case 2 -> "COPPER_SPEAR";
                case 3 -> "IRON_SPEAR";
                case 4 -> "GOLDEN_SPEAR";
                case 5 -> "DIAMOND_SPEAR";
                case 6 -> "NETHERITE_SPEAR";
                default -> null;
            };
            return name == null ? null : Material.matchMaterial(name);
        }

        private static int armorTier(Material m) {
            String n = m.name();
            if (n.startsWith("LEATHER_"))
                return 0;
            if (n.startsWith("COPPER_"))
                return 1;
            if (n.startsWith("IRON_"))
                return 2;
            if (n.startsWith("GOLDEN_"))
                return 3;
            if (n.startsWith("DIAMOND_"))
                return 4;
            if (n.startsWith("NETHERITE_"))
                return 5;
            return -1;
        }

        private static int armorResTier(Res r) {
            return switch (r) {
                case LEATHER -> 0;
                case COPPER -> 1;
                case IRON -> 2;
                case GOLD -> 3;
                case DIAMOND -> 4;
                case NETHER -> 5;
                default -> -1;
            };
        }

        private static Material materialOfArmorTier(ArmorPiece piece, int tier) {
            return switch (tier) {
                case 0 -> Material.matchMaterial("LEATHER_" + piece.suffix);
                case 1 -> Material.matchMaterial("COPPER_" + piece.suffix);
                case 2 -> Material.matchMaterial("IRON_" + piece.suffix);
                case 3 -> Material.matchMaterial("GOLDEN_" + piece.suffix);
                case 4 -> Material.matchMaterial("DIAMOND_" + piece.suffix);
                case 5 -> Material.matchMaterial("NETHERITE_" + piece.suffix);
                default -> null;
            };
        }
    }

    private enum ArmorPiece {
        HELMET("HELMET"),
        CHESTPLATE("CHESTPLATE"),
        LEGGINGS("LEGGINGS"),
        BOOTS("BOOTS");

        final String suffix;

        ArmorPiece(String suffix) {
            this.suffix = suffix;
        }
    }

    private interface SupportCheck {
        boolean supports(ItemStack item);
    }

    private static final class KeyPair {
        final NamespacedKey lvl;
        final NamespacedKey val;

        KeyPair(NamespacedKey lvl, NamespacedKey val) {
            this.lvl = lvl;
            this.val = val;
        }
    }

    // =========================
    // PDC/로어 공통 처리
    // =========================
    public static void ensure(ItemStack item, Profile p) {
        if (item == null)
            return;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        boolean changed = false;

        if (pdc.get(p.totalKey, PersistentDataType.INTEGER) == null) {
            pdc.set(p.totalKey, PersistentDataType.INTEGER, 0);
            changed = true;
        }

        for (Res r : p.resources) {
            KeyPair kp = p.keyPairs.get(r);

            Integer lvl = pdc.get(kp.lvl, PersistentDataType.INTEGER);
            Integer val = pdc.get(kp.val, PersistentDataType.INTEGER);

            if (lvl == null) {
                pdc.set(kp.lvl, PersistentDataType.INTEGER, 0);
                changed = true;
            }
            if (val == null) {
                pdc.set(kp.val, PersistentDataType.INTEGER, 0);
                changed = true;
            }
        }

        // ✅ 무기면 에너지 기본값도 여기서 보장(초기 Lv.1 / Exp.0)
        NamespacedKey K_LVL = new NamespacedKey(plugin, "energy_level");
        NamespacedKey K_EXP = new NamespacedKey(plugin, "energy_exp");

        if (pdc.get(K_LVL, PersistentDataType.INTEGER) == null) {
            pdc.set(K_LVL, PersistentDataType.INTEGER, 1);
            changed = true;
        }
        if (pdc.get(K_EXP, PersistentDataType.INTEGER) == null) {
            pdc.set(K_EXP, PersistentDataType.INTEGER, 0);
            changed = true;
        }

        if (changed) {
            item.setItemMeta(meta);
            recomputeTotalAndLore(item, p);
        }
    }

    public static Snapshot snapshot(ItemStack item, Profile p) {
        Snapshot s = new Snapshot();
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return s;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        Integer total = pdc.get(p.totalKey, PersistentDataType.INTEGER);
        s.total = (total == null ? 0 : total);

        for (Res r : p.resources) {
            KeyPair kp = p.keyPairs.get(r);
            Integer lvl = pdc.get(kp.lvl, PersistentDataType.INTEGER);
            Integer val = pdc.get(kp.val, PersistentDataType.INTEGER);
            s.levels.put(r, lvl == null ? 0 : lvl);
            s.values.put(r, val == null ? 0 : val);
        }

        return s;
    }

    public static int totalResourceLevel(ItemStack item, Profile profile) {
        if (item == null || profile == null)
            return 0;
        Snapshot snapshot = snapshot(item, profile);
        int totalLevel = 0;
        for (Res resource : profile.resources) {
            totalLevel += snapshot.level(resource);
        }
        return Math.max(0, totalLevel);
    }

    public static void setLevelAndValue(ItemStack item, Profile p, Res r, int level, int value) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        KeyPair kp = p.keyPairs.get(r);

        pdc.set(kp.lvl, PersistentDataType.INTEGER, level);
        pdc.set(kp.val, PersistentDataType.INTEGER, value);

        item.setItemMeta(meta);
    }

    private static Component totalLevelPrefix(int totalLevel) {
        return Component.text("[", NamedTextColor.RED).decorate(TextDecoration.BOLD)
                .append(Component.text("+" + Math.max(0, totalLevel), NamedTextColor.WHITE)
                        .decorate(TextDecoration.BOLD))
                .append(Component.text("]", NamedTextColor.RED).decorate(TextDecoration.BOLD));
    }

    // EnhanceInfo.java 의 recomputeTotalAndLore() 안에서,
    // "✅ 에너지 로어" 구간을 아래 코드로 교체 (전체 메서드 형태로 제공)

    public static void recomputeTotalAndLore(ItemStack item, Profile p) {
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();

        int total = 0;
        int totalLevel = 0;
        for (Res r : p.resources) {
            KeyPair kp = p.keyPairs.get(r);
            Integer v = pdc.get(kp.val, PersistentDataType.INTEGER);
            Integer lvl = pdc.get(kp.lvl, PersistentDataType.INTEGER);
            total += (v == null ? 0 : v);
            totalLevel += (lvl == null ? 0 : lvl);
        }
        pdc.set(p.totalKey, PersistentDataType.INTEGER, total);

        List<Component> lore = new ArrayList<>();

        if ("pickaxe_bonus".equals(p.id)) {
            double chance = pickaxeBonusChanceFromTotal(total);
            double amount = pickaxeBonusAmountFromTotal(total);

            lore.add(totalLevelPrefix(totalLevel)
                    .append(Component.text("추가 광물 확률", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                    .append(Component.text(": ", NamedTextColor.WHITE))
                    .append(Component.text("+" + trimDouble(chance, 2) + "%", NamedTextColor.RED)
                            .decorate(TextDecoration.BOLD)));

            lore.add(Component.text("추가 광물 개수", NamedTextColor.WHITE).decorate(TextDecoration.BOLD)
                    .append(Component.text(": ", NamedTextColor.WHITE))
                    .append(Component.text("+" + trimDouble(amount, 2) + "개", NamedTextColor.RED)
                            .decorate(TextDecoration.BOLD)));
        } else if ("axe_efficiency".equals(p.id)) {
            int efficiencyLevel = axeEfficiencyLevelFromTotalLevel(totalLevel);
            lore.add(totalLevelPrefix(totalLevel)
                    .append(Component.text("효율", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                    .append(Component.text(": ", NamedTextColor.WHITE))
                    .append(Component.text("+" + efficiencyLevel, NamedTextColor.RED).decorate(TextDecoration.BOLD)));
        } else {
            lore.add(totalLevelPrefix(totalLevel)
                    .append(Component.text(p.totalStatKo, NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                    .append(Component.text(": ", NamedTextColor.WHITE))
                    .append(Component.text("+" + p.format(total), NamedTextColor.RED).decorate(TextDecoration.BOLD)));
        }

        for (Res r : p.resources) {
            KeyPair kp = p.keyPairs.get(r);
            int lvl = getInt(pdc, kp.lvl);
            int val = getInt(pdc, kp.val);

            if ("pickaxe_bonus".equals(p.id)) {
                lore.add(pickaxeResourceLoreLine(r, lvl, val));
            } else if ("axe_efficiency".equals(p.id)) {
                lore.add(axeResourceLoreLine(r, lvl));
            } else {
                lore.add(Component.text("[", NamedTextColor.WHITE)
                        .append(Component.text("+" + lvl, r.color).decorate(TextDecoration.BOLD))
                        .append(Component.text("] ", NamedTextColor.WHITE))
                        .append(Component.text(r.ko + ": ", r.color))
                        .append(Component.text("+" + p.format(val), r.color).decorate(TextDecoration.BOLD)));
            }
        }
        if ("pickaxe_bonus".equals(p.id)) {
            applyPickaxeAutoEfficiency(item, p, meta, pdc);
        } else if ("axe_efficiency".equals(p.id)) {
            applyAxeAutoEfficiency(item, p, meta, pdc);
        } else if ("acc_helmet".equals(p.id)) {
            applyHelmetAutoAquaAffinity(item, meta, pdc, totalLevel);
        } else if ("regen_boots".equals(p.id)) {
            applyBootsAutoDepthStrider(item, meta, pdc, totalLevel);
        }
        applyBowCrossbowAutoInfinity(item, meta, pdc, totalLevel);
        applyAutoUnbreaking(item, meta, pdc, totalLevel);
        WeaponType weaponType = WeaponType.fromItem(item);
        if (weaponType == WeaponType.BOW || weaponType == WeaponType.WAND) {
            int reducedPercent = (int) Math.round((1.0 - weaponType.meleeDamageMultiplier()) * 100.0);
            lore.add(
                    Component.text("근접공격(좌클릭)시 최종데미지 ", NamedTextColor.DARK_GRAY)
                            .append(Component.text("-" + reducedPercent + "%", NamedTextColor.RED)
                                    .decorate(TextDecoration.BOLD)));
        }

        // =========================
        // ✅ 에너지 로어: 공백 1줄 + 에너지 1줄 + 현재 스탯(줄 그대로, chance 색)
        // =========================
        NamespacedKey K_LVL = new NamespacedKey(plugin, "energy_level");
        NamespacedKey K_EXP = new NamespacedKey(plugin, "energy_exp");

        Integer lvlObj = pdc.get(K_LVL, PersistentDataType.INTEGER);
        Integer expObj = pdc.get(K_EXP, PersistentDataType.INTEGER);

        int lvl = (lvlObj == null || lvlObj < 1) ? 1 : Math.min(6, lvlObj);
        int exp = (expObj == null || expObj < 0) ? 0 : expObj;

        if (lvlObj == null)
            pdc.set(K_LVL, PersistentDataType.INTEGER, lvl);
        if (expObj == null)
            pdc.set(K_EXP, PersistentDataType.INTEGER, exp);

        lore.add(Component.text(" "));

        String needStr = (lvl >= 6) ? "MAX" : String.valueOf(SpecialEnchant.requiredExp(lvl));
        lore.add(Component.text("§e§l⚡§f§l에너지 §d§lLv." + lvl + "§f (" + exp + "/" + needStr + ")"));

        final int MAX_LINES = 6;
        boolean anyLine = false;
        java.util.EnumSet<SpecialEnchant.EStat> lineStats = java.util.EnumSet.noneOf(SpecialEnchant.EStat.class);

        // (신버전) 줄키(energy_{id}_{line}) 먼저 출력
        for (int line = 1; line <= MAX_LINES; line++) {
            SpecialEnchant.EStat found = null;
            Double val = null;
            int ch = 1;

            for (SpecialEnchant.EStat def : SpecialEnchant.EStat.values()) {
                NamespacedKey vk = new NamespacedKey(plugin, "energy_" + def.id + "_" + line);
                Double v = pdc.get(vk, PersistentDataType.DOUBLE);
                if (v == null || v == 0.0)
                    continue;

                found = def;
                val = v;

                NamespacedKey ck = new NamespacedKey(plugin, "energy_" + def.id + "_" + line + "_c");
                Integer cObj = pdc.get(ck, PersistentDataType.INTEGER);
                if (cObj != null)
                    ch = cObj;

                break;
            }

            if (found == null || val == null)
                continue;

            anyLine = true;
            lineStats.add(found);

            String valText = (found == SpecialEnchant.EStat.extraOreAmountRange)
                    ? trimDouble(val, 2)
                    : String.valueOf((long) Math.round(val));

            NamedTextColor color = (ch >= 3) ? NamedTextColor.GREEN
                    : (ch == 2 ? NamedTextColor.WHITE : NamedTextColor.GRAY);

            lore.add(
                    Component.text(found.ko + ": ", NamedTextColor.GRAY)
                            .append(Component.text("+" + valText + (found.percent ? "%" : ""), color)
                                    .decorate(TextDecoration.BOLD)));
        }

        // (구버전 호환) 줄키가 하나도 없으면 energy_{id}로 출력
        if (!anyLine) {
            boolean anyFlat = false;

            for (SpecialEnchant.EStat def : SpecialEnchant.EStat.values()) {
                NamespacedKey sk = new NamespacedKey(plugin, "energy_" + def.id);
                Double v = pdc.get(sk, PersistentDataType.DOUBLE);
                if (v == null || v == 0.0)
                    continue;

                anyFlat = true;

                String valText = (def == SpecialEnchant.EStat.extraOreAmountRange)
                        ? trimDouble(v, 2)
                        : String.valueOf((long) Math.round(v));

                lore.add(
                        Component.text(def.ko + ": ", NamedTextColor.GRAY)
                                .append(Component.text("+" + valText + (def.percent ? "%" : ""), NamedTextColor.WHITE)
                                        .decorate(TextDecoration.BOLD)));
            }

            if (!anyFlat) {
                lore.add(Component.text("없음", NamedTextColor.DARK_GRAY));
            }
        }

        if (anyLine) {
            for (SpecialEnchant.EStat def : SpecialEnchant.EStat.values()) {
                if (lineStats.contains(def))
                    continue;
                NamespacedKey sk = new NamespacedKey(plugin, "energy_" + def.id);
                Double v = pdc.get(sk, PersistentDataType.DOUBLE);
                if (v == null || v == 0.0)
                    continue;

                String valText = (def == SpecialEnchant.EStat.extraOreAmountRange)
                        ? trimDouble(v, 2)
                        : String.valueOf((long) Math.round(v));

                lore.add(
                        Component.text(def.ko + ": ", NamedTextColor.GRAY)
                                .append(Component.text("+" + valText + (def.percent ? "%" : ""), NamedTextColor.WHITE)
                                        .decorate(TextDecoration.BOLD)));
            }
        }

        if (isArmorProfile(p)) {
            lore.add(Component.text(" "));
            SmithingTemplateEnhancementManager.appendEquipmentLore(item, lore);
        }

        if (p.id.equals("atk_percent_sword")
                || p.id.equals("atk_percent_bow")
                || p.id.equals("atk_percent_wand")
                || p.id.equals("acc_helmet")
                || p.id.equals("maxhp_chest")
                || p.id.equals("def_legs")
                || p.id.equals("regen_boots")) {
            lore.add(Component.text(" "));
            int pen = durabilityPenaltyPercent(item);
            lore.add(Component.text("§c§o내구도로 인한 강화효율 §f§l" + pen + "% §c§o감소"));
        }

        meta.lore(lore);
        item.setItemMeta(meta);
    }

    private static void applyPickaxeAutoEfficiency(ItemStack item, Profile p, ItemMeta meta,
            PersistentDataContainer pdc) {
        if (plugin == null)
            return;
        if (item == null || item.getType().isAir())
            return;
        if (p == null || !"pickaxe_bonus".equals(p.id))
            return;
        if (meta == null)
            return;
        if (!item.getType().name().endsWith("_PICKAXE"))
            return;

        int totalLevel = 0;

        for (Res r : p.resources) {
            KeyPair kp = p.keyPairs.get(r);
            int lvl = getInt(pdc, kp.lvl);
            totalLevel += lvl;
        }

        int efficiencyLevel = pickaxeEfficiencyLevelFromTotalLevel(totalLevel);

        NamespacedKey key = new NamespacedKey(plugin, KEY_PICKAXE_AUTO_EFFICIENCY);
        removeLegacyPickaxeAutoAquaAffinity(meta, pdc);

        if (efficiencyLevel <= 0) {
            pdc.remove(key);
            meta.removeEnchant(Enchantment.EFFICIENCY);
            return;
        }

        pdc.set(key, PersistentDataType.INTEGER, efficiencyLevel);

        int currentLevel = meta.getEnchantLevel(Enchantment.EFFICIENCY);

        if (currentLevel != efficiencyLevel) {
            meta.removeEnchant(Enchantment.EFFICIENCY);
            meta.addEnchant(Enchantment.EFFICIENCY, efficiencyLevel, true);
        }

    }

    private static void removeLegacyPickaxeAutoAquaAffinity(ItemMeta meta, PersistentDataContainer pdc) {
        NamespacedKey key = new NamespacedKey(plugin, KEY_LEGACY_PICKAXE_AUTO_AQUA_AFFINITY);
        if (!pdc.has(key, PersistentDataType.BYTE))
            return;

        pdc.remove(key);
        meta.removeEnchant(Enchantment.AQUA_AFFINITY);
    }

    private static void applyHelmetAutoAquaAffinity(ItemStack item, ItemMeta meta,
            PersistentDataContainer pdc, int totalLevel) {
        if (plugin == null || item == null || item.getType().isAir() || meta == null)
            return;
        if (!item.getType().name().endsWith("_HELMET"))
            return;

        NamespacedKey key = new NamespacedKey(plugin, KEY_HELMET_AUTO_AQUA_AFFINITY);
        boolean autoApplied = pdc.has(key, PersistentDataType.BYTE);

        if (totalLevel < 200) {
            if (autoApplied) {
                pdc.remove(key);
                meta.removeEnchant(Enchantment.AQUA_AFFINITY);
            }
            return;
        }

        pdc.set(key, PersistentDataType.BYTE, (byte) 1);
        if (meta.getEnchantLevel(Enchantment.AQUA_AFFINITY) != 1) {
            meta.removeEnchant(Enchantment.AQUA_AFFINITY);
            meta.addEnchant(Enchantment.AQUA_AFFINITY, 1, true);
        }
    }

    private static void applyBowCrossbowAutoInfinity(ItemStack item, ItemMeta meta, PersistentDataContainer pdc,
            int totalLevel) {
        if (plugin == null)
            return;
        if (item == null || item.getType().isAir())
            return;
        if (meta == null)
            return;
        if (item.getType() != Material.BOW && item.getType() != Material.CROSSBOW)
            return;

        NamespacedKey key = new NamespacedKey(plugin, KEY_BOW_AUTO_INFINITY);

        if (totalLevel <= 0) {
            pdc.remove(key);
            if (meta.getEnchantLevel(Enchantment.INFINITY) <= 1) {
                meta.removeEnchant(Enchantment.INFINITY);
            }
            return;
        }

        pdc.set(key, PersistentDataType.INTEGER, 1);
        if (meta.getEnchantLevel(Enchantment.INFINITY) != 1) {
            meta.removeEnchant(Enchantment.INFINITY);
            meta.addEnchant(Enchantment.INFINITY, 1, true);
        }
    }

    private static void applyAxeAutoEfficiency(ItemStack item, Profile p, ItemMeta meta, PersistentDataContainer pdc) {
        if (plugin == null)
            return;
        if (item == null || item.getType().isAir())
            return;
        if (p == null || !"axe_efficiency".equals(p.id))
            return;
        if (meta == null)
            return;
        if (!isAxeMaterial(item.getType()))
            return;

        int totalLevel = 0;

        for (Res r : p.resources) {
            KeyPair kp = p.keyPairs.get(r);
            int lvl = getInt(pdc, kp.lvl);
            totalLevel += lvl;
        }

        int efficiencyLevel = axeEfficiencyLevelFromTotalLevel(totalLevel);

        NamespacedKey key = new NamespacedKey(plugin, KEY_AXE_AUTO_EFFICIENCY);

        if (efficiencyLevel <= 0) {
            pdc.remove(key);
            meta.removeEnchant(Enchantment.EFFICIENCY);
            return;
        }

        pdc.set(key, PersistentDataType.INTEGER, efficiencyLevel);

        int currentLevel = meta.getEnchantLevel(Enchantment.EFFICIENCY);

        if (currentLevel != efficiencyLevel) {
            meta.removeEnchant(Enchantment.EFFICIENCY);
            meta.addEnchant(Enchantment.EFFICIENCY, efficiencyLevel, true);
        }
    }

    private static void applyBootsAutoDepthStrider(ItemStack item, ItemMeta meta,
            PersistentDataContainer pdc, int totalLevel) {
        if (plugin == null || item == null || meta == null || !item.getType().name().endsWith("_BOOTS"))
            return;

        int level = totalLevel >= 300 ? 3 : totalLevel >= 200 ? 2 : totalLevel >= 100 ? 1 : 0;
        NamespacedKey key = new NamespacedKey(plugin, KEY_BOOTS_AUTO_DEPTH_STRIDER);
        boolean autoApplied = pdc.has(key, PersistentDataType.BYTE);

        if (level <= 0) {
            if (autoApplied) {
                pdc.remove(key);
                meta.removeEnchant(Enchantment.DEPTH_STRIDER);
            }
            return;
        }

        pdc.set(key, PersistentDataType.BYTE, (byte) 1);
        if (meta.getEnchantLevel(Enchantment.DEPTH_STRIDER) != level) {
            meta.removeEnchant(Enchantment.DEPTH_STRIDER);
            meta.addEnchant(Enchantment.DEPTH_STRIDER, level, true);
        }
    }

    private static void applyAutoUnbreaking(ItemStack item, ItemMeta meta,
            PersistentDataContainer pdc, int totalLevel) {
        if (plugin == null || item == null || item.getType().isAir() || meta == null)
            return;

        int level = Math.max(0, totalLevel / 100);
        NamespacedKey key = new NamespacedKey(plugin, KEY_AUTO_UNBREAKING);
        NamespacedKey baseKey = new NamespacedKey(plugin, KEY_AUTO_UNBREAKING_BASE);
        Integer previousAutoLevel = pdc.get(key, PersistentDataType.INTEGER);

        if (level <= 0) {
            if (previousAutoLevel == null)
                return;

            int baseLevel = getInt(pdc, baseKey);
            pdc.remove(key);
            pdc.remove(baseKey);
            setUnbreakingLevel(meta, baseLevel);
            return;
        }

        int baseLevel;
        if (previousAutoLevel == null) {
            baseLevel = meta.getEnchantLevel(Enchantment.UNBREAKING);
            pdc.set(baseKey, PersistentDataType.INTEGER, baseLevel);
        } else {
            baseLevel = getInt(pdc, baseKey);
        }

        pdc.set(key, PersistentDataType.INTEGER, level);
        setUnbreakingLevel(meta, Math.max(baseLevel, level));
    }

    private static void setUnbreakingLevel(ItemMeta meta, int level) {
        if (meta.getEnchantLevel(Enchantment.UNBREAKING) == level)
            return;

        meta.removeEnchant(Enchantment.UNBREAKING);
        if (level > 0)
            meta.addEnchant(Enchantment.UNBREAKING, level, true);
    }

    private static int getInt(PersistentDataContainer pdc, NamespacedKey k) {
        Integer v = pdc.get(k, PersistentDataType.INTEGER);
        return v == null ? 0 : v;
    }

    public static final class Snapshot {
        public int total = 0;
        final EnumMap<Res, Integer> levels = new EnumMap<>(Res.class);
        final EnumMap<Res, Integer> values = new EnumMap<>(Res.class);

        public int level(Res r) {
            return levels.getOrDefault(r, 0);
        }

        public int value(Res r) {
            return values.getOrDefault(r, 0);
        }
    }
}
