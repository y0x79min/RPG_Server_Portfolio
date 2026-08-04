package org.y0x79min.rPG_Server.enhanced;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.y0x79min.rPG_Server.RPG_Server;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AbsorbDedicatedMaterialCommand implements CommandExecutor, TabCompleter {

    private static final List<String> RESOURCE_SUGGESTIONS = List.of("0", "1", "5", "10", "30", "55", "100");
    private static final List<String> ENERGY_LEVEL_SUGGESTIONS = List.of("1", "2", "3", "4", "5", "6");
    private static final List<String> QUALITY_SUGGESTIONS = List.of("g", "b");

    @SuppressWarnings("unused")
    private final RPG_Server plugin;

    public AbsorbDedicatedMaterialCommand(RPG_Server plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c플레이어만 사용할 수 있습니다.");
            return true;
        }
        if (!sender.isOp() && !sender.hasPermission("rpg.admin.absorbmaterial")) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }
        if (args.length < 9) {
            sendUsage(sender, label);
            return true;
        }

        EnumMap<EnhanceInfo.Res, Integer> resources = new EnumMap<>(EnhanceInfo.Res.class);
        for (int i = 0; i < DedicatedEnhanceResource.ORDER.size(); i++) {
            Integer value = parseNonNegativeInt(args[i]);
            if (value == null) {
                sender.sendMessage("§c자원 개수는 0 이상의 숫자로 입력해야 합니다.");
                return true;
            }
            resources.put(DedicatedEnhanceResource.ORDER.get(i), value);
        }

        Integer energyLevel = parseNonNegativeInt(args[8]);
        if (energyLevel == null || energyLevel < 1 || energyLevel > 6) {
            sender.sendMessage("§c에너지레벨은 1~6 사이여야 합니다.");
            return true;
        }

        int requiredArgs = 9 + (energyLevel * 2);
        if (args.length != requiredArgs) {
            sender.sendMessage("§c에너지레벨 " + energyLevel + "은 스탯종류/g-b 쌍이 "
                    + energyLevel + "개 필요합니다.");
            sendUsage(sender, label);
            return true;
        }

        List<EquipmentAbsorb.DedicatedEnergySpec> specs = new ArrayList<>();
        for (int i = 0; i < energyLevel; i++) {
            String statInput = args[9 + (i * 2)];
            String qualityInput = args[10 + (i * 2)];

            SpecialEnchant.EStat stat = findStat(statInput);
            if (stat == null) {
                sender.sendMessage("§c알 수 없는 스탯종류입니다: §f" + statInput);
                return true;
            }

            Boolean good = parseQuality(qualityInput);
            if (good == null) {
                sender.sendMessage("§c좋은/나쁜 선택은 g 또는 b로 입력해야 합니다.");
                return true;
            }

            specs.add(new EquipmentAbsorb.DedicatedEnergySpec(stat, good));
        }

        ItemStack item = EquipmentAbsorb.createDedicatedMaterial(resources, energyLevel, specs);
        Map<Integer, ItemStack> leftover = player.getInventory().addItem(item);
        for (ItemStack remain : leftover.values()) {
            player.getWorld().dropItemNaturally(player.getLocation(), remain);
        }

        player.sendMessage("§a흡수강화 전용재료를 지급했습니다.");
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.isOp() && !sender.hasPermission("rpg.admin.absorbmaterial"))
            return List.of();

        int index = args.length - 1;
        if (index >= 0 && index <= 7)
            return startsWith(RESOURCE_SUGGESTIONS, args[index]);
        if (index == 8)
            return startsWith(ENERGY_LEVEL_SUGGESTIONS, args[index]);
        if (index >= 9 && (index - 9) % 2 == 0)
            return startsWith(statSuggestions(), args[index]);
        if (index >= 10)
            return startsWith(QUALITY_SUGGESTIONS, args[index]);
        return List.of();
    }

    private void sendUsage(CommandSender sender, String label) {
        sender.sendMessage("§e사용법: /" + label
                + " <가죽개수> <나무개수> <돌개수> <구리개수> <철개수> <금개수> <다이아개수> <네더개수>"
                + " <에너지레벨> <스탯종류> <g|b> ...");
    }

    private Integer parseNonNegativeInt(String input) {
        try {
            int value = Integer.parseInt(input);
            return value < 0 ? null : value;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private SpecialEnchant.EStat findStat(String input) {
        if (input == null || input.isBlank())
            return null;
        String normalized = input.toLowerCase(Locale.ROOT);
        for (SpecialEnchant.EStat stat : SpecialEnchant.EStat.values()) {
            if (stat.id.equalsIgnoreCase(input)
                    || stat.name().equalsIgnoreCase(input)
                    || stat.ko.equals(input)
                    || stat.ko.replace(" ", "").equals(input.replace(" ", ""))) {
                return stat;
            }
        }
        return switch (normalized) {
            case "공", "공격", "공격력" -> SpecialEnchant.EStat.attack;
            case "공퍼", "공격력퍼센트" -> SpecialEnchant.EStat.attackPercent;
            case "크확" -> SpecialEnchant.EStat.critChance;
            case "크뎀" -> SpecialEnchant.EStat.critDamage;
            case "최소뎀" -> SpecialEnchant.EStat.minDamage;
            case "최대뎀" -> SpecialEnchant.EStat.maxDamage;
            case "이속" -> SpecialEnchant.EStat.moveSpeed;
            case "공속" -> SpecialEnchant.EStat.attackSpeed;
            case "체력", "최대체력" -> SpecialEnchant.EStat.maxHealth;
            case "방어", "방어력" -> SpecialEnchant.EStat.defense;
            case "체젠", "체력재생" -> SpecialEnchant.EStat.hpRegen;
            case "마나", "최대마나" -> SpecialEnchant.EStat.maxMana;
            case "마젠", "마나재생" -> SpecialEnchant.EStat.manaRegen;
            case "경험치" -> SpecialEnchant.EStat.expGain;
            case "광물확률" -> SpecialEnchant.EStat.extraOreChance;
            case "광물개수" -> SpecialEnchant.EStat.extraOreAmountRange;
            case "명중" -> SpecialEnchant.EStat.accuracy;
            case "회피" -> SpecialEnchant.EStat.evasion;
            case "일몹뎀" -> SpecialEnchant.EStat.normalMonsterDamage;
            case "보스뎀" -> SpecialEnchant.EStat.bossMonsterDamage;
            case "기본공격뎀" -> SpecialEnchant.EStat.basicAttackDamage;
            case "스킬뎀" -> SpecialEnchant.EStat.skillAttackDamage;
            default -> null;
        };
    }

    private Boolean parseQuality(String input) {
        if (input == null)
            return null;
        String normalized = input.toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "g", "good", "좋은", "좋음" -> true;
            case "b", "bad", "나쁜", "나쁨" -> false;
            default -> null;
        };
    }

    private List<String> statSuggestions() {
        List<String> out = new ArrayList<>();
        for (SpecialEnchant.EStat stat : SpecialEnchant.EStat.values()) {
            out.add(stat.id);
        }
        return out;
    }

    private List<String> startsWith(List<String> values, String prefix) {
        if (prefix == null || prefix.isBlank())
            return values;
        String normalized = prefix.toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        for (String value : values) {
            if (value.toLowerCase(Locale.ROOT).startsWith(normalized)) {
                out.add(value);
            }
        }
        return out;
    }
}
