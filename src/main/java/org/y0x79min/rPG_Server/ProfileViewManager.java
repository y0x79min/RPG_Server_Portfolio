package org.y0x79min.rPG_Server;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.y0x79min.rPG_Server.boss.BossRegionType;
import org.y0x79min.rPG_Server.enhanced.SpecialEnchant;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class ProfileViewManager {

    private static final DecimalFormat NUMBER = new DecimalFormat("#,###");
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private ProfileViewManager() {
    }

    public static String skillMainLabel(String mainId) {
        return switch (mainId) {
            case "sword" -> "검";
            case "bow" -> "활";
            case "wand" -> "완드";
            case "spear" -> "창";
            case "mace" -> "철퇴";
            case "shield" -> "방패";
            default -> "뽑기";
        };
    }

    public static String skillGradeLabel(String grade) {
        return switch (grade == null ? "" : grade.toUpperCase(java.util.Locale.ROOT)) {
            case "B" -> "B급";
            case "A" -> "A급";
            case "S" -> "S급";
            case "SS" -> "SS급";
            default -> "C급";
        };
    }

    public static String skillTierLabel(String tier) {
        return "second".equalsIgnoreCase(tier) ? "2차" : "1차";
    }

    public static String petGradeLabel(String grade) {
        return skillGradeLabel(grade);
    }

    public static String buildWebProfileHtml(RPG_Server plugin, Player player) {
        if (plugin == null || player == null || !player.isOnline()) {
            return "<section class=\"profile\">온라인 플레이어만 확인할 수 있습니다.</section>";
        }

        UUID uuid = player.getUniqueId();
        PlayerState state = plugin.getPlayerStateManager().getState(uuid);
        PlayerInfoManager info = plugin.getPlayerInfoManager();

        long money = info.getMoney(uuid);
        long cash = info.getCash(uuid);
        int energy = info.getEnergyPoints(uuid);
        int skillTickets = info.getSkillDrawTickets(uuid);
        int petTickets = info.getPetDrawTickets(uuid);
        int ap = info.getAbilityPoints(uuid);
        int power = state == null ? 0 : (int) Math.round(state.getDisplayPower());

        StringBuilder html = new StringBuilder();
        html.append("<section class=\"profile\">")
                .append("<h2>").append(esc(displayName(plugin, uuid, player.getName()))).append(" <small>")
                .append(esc(player.getName())).append("</small></h2>")
                .append("<div class=\"top-lines\">")
                .append("<div>전투력 <b>").append(NUMBER.format(power)).append("</b></div>")
                .append("<div>골드 <b>").append(NUMBER.format(money)).append("</b> / 캐시 <b>").append(NUMBER.format(cash)).append("</b></div>")
                .append("<div>에너지 <b>").append(NUMBER.format(energy)).append("</b> / 스킬뽑기권 <b>")
                .append(NUMBER.format(skillTickets)).append("</b> / 펫뽑기권 <b>").append(NUMBER.format(petTickets)).append("</b></div>")
                .append("<div>어빌리티 AP <b>").append(NUMBER.format(ap)).append("</b>");
        if (state != null) {
            html.append(" / Lv.<b>").append(state.getAbilityLevel()).append("</b> [")
                    .append(state.getAbilityExp()).append("/")
                    .append(state.getAbilityLevel() >= 6 ? "MAX" : AbilityManager.requiredExp(state.getAbilityLevel()))
                    .append("]");
        }
        html.append("</div></div>");

        html.append("<div class=\"profile-tabs\">")
                .append(tabButton("stats", "스탯", true))
                .append(tabButton("soul", "보스 영혼", false))
                .append(tabButton("biome", "바이옴", false))
                .append(tabButton("ach", "업적", false))
                .append(tabButton("skills", "스킬", false))
                .append(tabButton("pets", "펫", false))
                .append(tabButton("ability", "어빌리티", false))
                .append(tabButton("items", "아이템", false))
                .append("</div>");

        html.append(tabPanel("stats", true, webStats(state)));
        html.append(tabPanel("soul", false, webSoul(plugin, state)));
        html.append(tabPanel("biome", false, webBiome(plugin, state)));
        html.append(tabPanel("ach", false, webAchievements(plugin, state)));
        html.append(tabPanel("skills", false, webSkills(plugin, state)));
        html.append(tabPanel("pets", false, webPets(plugin, state)));
        html.append(tabPanel("ability", false, webAbility(state)));
        html.append(tabPanel("items", false, webItems(player)));
        html.append("</section>");

        return html.toString();
    }

    private static String webStats(PlayerState state) {
        if (state == null) return "<p class=\"muted\">스탯 정보가 없습니다.</p>";
        List<String> lines = new ArrayList<>();
        lines.add("레벨: " + state.getLevel());
        lines.add("전투력: " + NUMBER.format((long) state.getDisplayPower()));
        lines.add("공격력: " + Math.round(state.getAttack()));
        lines.add("공격력 퍼센트: " + Math.round(state.getAttackPercent()) + "%");
        lines.add("대미지 범위: " + Math.round(state.getFinalMinPower()) + " ~ " + Math.round(state.getFinalMaxPower()));
        lines.add("최대 체력: " + Math.round(state.getMaxHealth()));
        lines.add("방어력: " + Math.round(state.getDefense()));
        lines.add("명중: " + Math.round(state.getAccuracy()));
        lines.add("회피: " + Math.round(state.getEvasion()));
        return pre(lines);
    }

    private static String webSoul(RPG_Server plugin, PlayerState state) {
        if (state == null) return "<p class=\"muted\">보스 영혼 정보가 없습니다.</p>";
        List<String> lines = new ArrayList<>();
        Map<String, Integer> values = state.getBossSoulExtraAttack();
        Map<String, String> types = state.getBossSoulStatTypeByRegion();
        for (BossRegionType t : BossRegionType.values()) {
            String key = t.name();
            String typeRaw = types.getOrDefault(key, t.getSoulStat().name());
            double realValue = plugin.getBossRegionManager().applySoulFormula(typeRaw, values.getOrDefault(key, 0));
            lines.add("Lv." + values.getOrDefault(key, 0) + " " + t.getDisplayNameKo() + " " + t.getBossTitleKo()
                    + " [" + soulStatKo(typeRaw) + "] : " + String.format(java.util.Locale.US, "%.1f", realValue));
        }
        return pre(lines);
    }

    private static String webBiome(RPG_Server plugin, PlayerState state) {
        if (state == null) return "<p class=\"muted\">바이옴 도감 정보가 없습니다.</p>";
        return componentPre(plugin.getBiomeSoulManager().buildProfileBody(state));
    }

    private static String webAchievements(RPG_Server plugin, PlayerState state) {
        if (state == null || state.getAchievementIds().isEmpty()) return "<p class=\"muted\">달성 업적이 없습니다.</p>";
        AchievementManager manager = plugin.getPlayerStateManager().getAchievementManager();
        List<String> lines = new ArrayList<>();
        for (String id : state.getAchievementIds()) {
            AchievementManager.AchievementDefinition def = manager.getAchievementDefinition(id);
            lines.add(def == null ? id : def.getName() + " - " + def.getDescription());
        }
        return pre(lines);
    }

    private static String webSkills(RPG_Server plugin, PlayerState state) {
        if (state == null) return "<p class=\"muted\">스킬 정보가 없습니다.</p>";
        StringBuilder html = new StringBuilder();

        List<String> mains = List.of("gacha", "sword", "bow", "wand", "spear", "mace", "shield");
        html.append("<div class=\"profile-subtabs profile-skill-main-tabs\">");
        for (int i = 0; i < mains.size(); i++) {
            String main = mains.get(i);
            html.append("<button class=\"profile-subtab profile-skill-main-tab").append(i == 0 ? " active" : "")
                    .append("\" onclick=\"profileSkillMainTab(this,'skill-main-").append(main).append("')\">")
                    .append(esc(skillMainLabel(main))).append("</button>");
        }
        html.append("</div>");

        for (int i = 0; i < mains.size(); i++) {
            String main = mains.get(i);
            html.append("<div id=\"skill-main-").append(main).append("\" class=\"profile-skill-main-panel")
                    .append(i == 0 ? " active" : "").append("\">")
                    .append("<div class=\"profile-subtabs profile-skill-subtabs\">");

            List<String> subs = "gacha".equals(main)
                    ? List.of("C", "B", "A", "S")
                    : List.of("first", "second");
            for (int j = 0; j < subs.size(); j++) {
                String sub = subs.get(j);
                html.append("<button class=\"profile-subtab profile-skill-subtab").append(j == 0 ? " active" : "")
                        .append("\" onclick=\"profileSkillSubtab(this,'skill-").append(main).append("-").append(sub).append("')\">")
                        .append(esc("gacha".equals(main) ? skillGradeLabel(sub) : skillTierLabel(sub)))
                        .append("</button>");
            }
            html.append("</div>");

            for (int j = 0; j < subs.size(); j++) {
                String sub = subs.get(j);
                Component c = plugin.getSkillSystemManager().buildProfileSkillBody(state, main, sub);
                html.append("<div id=\"skill-").append(main).append("-").append(sub).append("\" class=\"profile-skill-subpanel")
                        .append(j == 0 ? " active" : "").append("\">")
                        .append(componentPre(c))
                        .append("</div>");
            }
            html.append("</div>");
        }
        return html.toString();
    }

    private static String webPets(RPG_Server plugin, PlayerState state) {
        if (state == null) return "<p class=\"muted\">펫 정보가 없습니다.</p>";
        StringBuilder html = new StringBuilder();
        html.append("<div class=\"profile-subtabs\">");
        List<String> grades = List.of("C", "B", "A", "S", "SS");
        for (int i = 0; i < grades.size(); i++) {
            String grade = grades.get(i);
            html.append("<button class=\"profile-subtab").append(i == 0 ? " active" : "")
                    .append("\" onclick=\"profileSubtab(this,'pet-").append(grade).append("')\">")
                    .append(grade).append("급</button>");
        }
        html.append("</div>");
        for (int i = 0; i < grades.size(); i++) {
            String grade = grades.get(i);
            html.append("<div id=\"pet-").append(grade).append("\" class=\"profile-subpanel")
                    .append(i == 0 ? " active" : "").append("\">")
                    .append(componentPre(plugin.getPetSystemManager().buildProfilePetBody(state, grade)))
                    .append("</div>");
        }
        return html.toString();
    }

    private static String webAbility(PlayerState state) {
        if (state == null) return "<p class=\"muted\">어빌리티 정보가 없습니다.</p>";
        int level = state.getAbilityLevel();
        String need = level >= 6 ? "MAX" : String.valueOf(AbilityManager.requiredExp(level));
        StringBuilder html = new StringBuilder("<pre>");
        html.append("어빌리티 Lv.").append(level).append(" [")
                .append(state.getAbilityExp()).append('/').append(need).append("]\n")
                .append("-------------------------");
        List<PlayerState.AbilityLine> abilityLines = new ArrayList<>(state.getAbilityLines());
        abilityLines.removeIf(line -> line == null || line.getStatId().isBlank());
        abilityLines.sort(Comparator
                .comparing((PlayerState.AbilityLine line) -> {
                    SpecialEnchant.EStat stat = abilityStatById(line.getStatId());
                    return stat == null ? "" : stat.ko;
                })
                .thenComparing(PlayerState.AbilityLine::getValue, Comparator.reverseOrder())
                .thenComparing(PlayerState.AbilityLine::getChance, Comparator.reverseOrder()));
        for (PlayerState.AbilityLine line : abilityLines) {
            SpecialEnchant.EStat stat = abilityStatById(line.getStatId());
            String name = stat == null ? line.getStatId() : stat.ko;
            double displayLevel = abilityDisplayLevel(line);
            String levelText = displayLevel % 1.0 == 0.0
                    ? String.valueOf((int) displayLevel)
                    : String.format(java.util.Locale.US, "%.1f", displayLevel);
            String color = abilityProfileColor(displayLevel, state.getAbilityLevel());
            String weight = displayLevel >= state.getAbilityLevel() ? "font-weight:700;" : "";
            String suffix = stat != null && stat.percent ? "%" : "";
            html.append('\n')
                    .append("[Lv <span style=\"color:").append(color).append(';').append(weight).append("\">")
                    .append(esc(levelText)).append("</span>] ")
                    .append(esc(name)).append(' ')
                    .append("<span style=\"color:").append(color).append(';').append(weight).append("\">+")
                    .append(esc(String.format(java.util.Locale.US, "%.2f", line.getValue()))).append(esc(suffix))
                    .append("</span>");
            if (line.isLocked()) {
                html.append(" <span style=\"color:#6b7280\">[잠금]</span>");
            }
        }
        html.append("</pre>");
        return html.toString();
    }

    private static double abilityDisplayLevel(PlayerState.AbilityLine line) {
        if (line == null) return 0.0;
        return line.getLevel() + (line.getChance() >= 3 ? 0.5 : 0.0);
    }

    private static String abilityProfileColor(double displayLevel, int currentLevel) {
        if (displayLevel > currentLevel) return "#22c55e";
        if (displayLevel < currentLevel) return "#ca8a04";
        return "#111827";
    }

    private static String webItems(Player player) {
        StringBuilder html = new StringBuilder();
        PlayerInventory inv = player.getInventory();
        html.append("<h3>장비</h3><div class=\"equip-grid\">");
        appendSlot(html, "머리", inv.getHelmet());
        appendSlot(html, "갑옷", inv.getChestplate());
        appendSlot(html, "하의", inv.getLeggings());
        appendSlot(html, "신발", inv.getBoots());
        appendSlot(html, "보조", inv.getItemInOffHand());
        html.append("</div><h3>인벤토리</h3><div class=\"inventory-grid\">");
        ItemStack[] storage = inv.getStorageContents();
        for (int i = 0; i < 36; i++) {
            appendSlot(html, String.valueOf(i + 1), i < storage.length ? storage[i] : null);
        }
        html.append("</div>");
        return html.toString();
    }

    private static String tabButton(String id, String label, boolean active) {
        return "<button class=\"profile-tab" + (active ? " active" : "") + "\" onclick=\"profileTab(this,'" + id + "')\">" + esc(label) + "</button>";
    }

    private static String tabPanel(String id, boolean active, String content) {
        return "<div id=\"profile-" + id + "\" class=\"profile-panel" + (active ? " active" : "") + "\">" + content + "</div>";
    }

    private static String componentPre(Component component) {
        return "<pre>" + esc(PLAIN.serialize(component)) + "</pre>";
    }

    private static String pre(List<String> lines) {
        return "<pre>" + esc(String.join("\n", lines)) + "</pre>";
    }

    private static void appendSlot(StringBuilder html, String label, ItemStack item) {
        String name = itemName(item);
        String lore = itemLore(item);
        boolean empty = item == null || item.getType() == Material.AIR;
        html.append("<div class=\"slot").append(empty ? " empty" : "").append("\" data-lore=\"")
                .append(esc(lore)).append("\"><span>").append(esc(label)).append("</span><b>")
                .append(esc(name)).append("</b></div>");
    }

    private static String itemName(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return "";
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName()) {
            return PLAIN.serialize(meta.displayName()) + " x" + item.getAmount();
        }
        return item.getType().name() + " x" + item.getAmount();
    }

    private static String itemLore(ItemStack item) {
        if (item == null || item.getType() == Material.AIR) return "";
        List<String> lines = new ArrayList<>();
        lines.add(itemName(item));
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.lore() != null) {
            meta.lore().forEach(c -> lines.add(PLAIN.serialize(c)));
        }
        return String.join("\n", lines);
    }

    private static String soulStatKo(String raw) {
        try {
            return BossRegionType.SoulStat.valueOf(raw).ko();
        } catch (Exception ignored) {
            return raw == null ? "" : raw;
        }
    }

    private static SpecialEnchant.EStat abilityStatById(String id) {
        if (id == null) return null;
        for (SpecialEnchant.EStat stat : SpecialEnchant.EStat.values()) {
            if (stat.id.equals(id)) return stat;
        }
        return null;
    }

    private static String displayName(RPG_Server plugin, UUID uuid, String fallback) {
        try {
            String custom = plugin.getPlayerInfoManager().getDisplayNickname(uuid);
            return custom == null || custom.isBlank() ? fallback : custom;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static String esc(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }
}
