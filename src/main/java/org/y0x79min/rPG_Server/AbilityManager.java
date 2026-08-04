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
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.enhanced.SpecialEnchant;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public final class AbilityManager {

    private static final int MAX_LEVEL = 6;
    private static final int MAX_LINES = 6;
    private static final int REQUIRED_PLAYER_LEVEL = 10;
    private static final long GOLD_PER_AP = 1000L;

    private final RPG_Server plugin;

    public AbilityManager(RPG_Server plugin) {
        this.plugin = plugin;
    }

    public void open(Player player) {
        if (player == null)
            return;

        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;

        ensureInitialAbility(player, state);

        int level = state.getAbilityLevel();
        int exp = state.getAbilityExp();
        String needExp = level >= MAX_LEVEL ? "MAX" : String.valueOf(requiredExp(level));
        int locked = state.getLockedAbilityLineCount();
        int lineCount = lineCount(level);
        int baseCost = resetCost(level);
        int finalCost = baseCost * (locked + 1);
        long goldCost = finalCost * GOLD_PER_AP;
        int ap = state.getAbilityPoints();
        long gold = plugin.getPlayerInfoManager().getMoney(player);
        boolean playerLevelReady = state.getLevel() >= REQUIRED_PLAYER_LEVEL;
        boolean allLocked = !state.getAbilityLines().isEmpty()
                && locked >= Math.min(lineCount, state.getAbilityLines().size());

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(legacy(
                "§3§l어빌리티 §fLv." + level + " §7[" + exp + "/" + needExp + "]"), 520));

        List<DisplayedLine> displayLines = sortedDisplayLines(state);
        if (displayLines.isEmpty()) {
            body.add(DialogBody.plainMessage(legacy(
                    "§7플레이어 레벨 §f" + REQUIRED_PLAYER_LEVEL + "§7부터 재설정할 수 있습니다."), 520));
        }
        body.add(DialogBody.plainMessage(legacy(
                "§3보유 어빌리티 포인트(AP): §f" + formatComma(ap) + "§3🥇"
                        + "\n§e보유 골드: §f" + formatComma(gold) + "§e💰"),
                520));
        body.add(DialogBody.plainMessage(legacy("§8§m-------------------------"), 520));

        if (displayLines.isEmpty()) {
            body.add(DialogBody.plainMessage(legacy("§8아직 어빌리티가 없습니다."), 520));
        } else {
            body.add(DialogBody.plainMessage(linesComponent(player, state, displayLines), 520));
        }

        body.add(DialogBody.plainMessage(legacy("§8§m-------------------------"), 520));
        if (!playerLevelReady) {
            body.add(DialogBody.plainMessage(legacy("§c§l재설정 불가 §7- 플레이어 레벨이 부족합니다."), 520));
        } else if (allLocked) {
            body.add(DialogBody.plainMessage(legacy("§c§l재설정 불가 §7- 모든 어빌리티 줄이 잠겨 있습니다."), 520));
        } else if (locked > 0) {
            body.add(DialogBody
                    .plainMessage(legacy("§c잠금 §f" + locked + "개§c로 재설정 비용이 §e" + (locked + 1) + "배§c가 됩니다."), 520));
        }

        DialogBase base = DialogBase
                .builder(Component.text("어빌리티 관리", NamedTextColor.DARK_AQUA).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        List<ActionButton> buttons = new ArrayList<>();
        boolean canClickReset = playerLevelReady && !allLocked;
        buttons.add(resetButton(canClickReset, ap >= finalCost,
                canClickReset ? "§f재설정 §7[§3AP §f-" + formatComma(finalCost) + "§3🥇§7]" : "재설정 불가",
                () -> openResetConfirm(player, ResetCurrency.AP)));
        buttons.add(resetButton(canClickReset, gold >= goldCost,
                canClickReset ? "§f재설정 §7[§e골드 §f-" + formatComma(goldCost) + "§e💰§7]" : "재설정 불가",
                () -> openResetConfirm(player, ResetCurrency.GOLD)));
        buttons.add(ActionButton.builder(Component.text("이전", NamedTextColor.GRAY))
                .width(80)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl) {
                        aud.closeDialog();
                        Bukkit.getScheduler().runTask(plugin, () -> plugin.getAllMenu().openMenu(pl));
                    }
                })))
                .build());

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(buttons, null, 3))));
    }

    private ActionButton resetButton(boolean enabled, boolean enough, String text, Runnable action) {
        Component label = "재설정 불가".equals(text)
                ? Component.text(text, NamedTextColor.RED).decorate(TextDecoration.BOLD)
                : legacy(text);
        ActionButton.Builder builder = ActionButton.builder(label)
                .width(150);
        if (!enabled) {
            return builder.tooltip(Component.text("재설정할 수 없습니다.", NamedTextColor.RED)).action(null).build();
        }
        builder.tooltip(enough
                ? Component.text("잠기지 않은 어빌리티 줄을 재설정합니다.", NamedTextColor.GRAY)
                : Component.text("재화가 부족합니다.", NamedTextColor.RED));
        builder.action(DialogAction.staticAction(ClickEvent.callback(aud -> {
            if (!(aud instanceof Player))
                return;
            Bukkit.getScheduler().runTask(plugin, action);
        })));
        return builder.build();
    }

    private void openResetConfirm(Player player, ResetCurrency currency) {
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;
        if (!canReset(player, state))
            return;

        int cost = resetCost(state.getAbilityLevel()) * (state.getLockedAbilityLineCount() + 1);
        long before = currency == ResetCurrency.AP
                ? state.getAbilityPoints()
                : plugin.getPlayerInfoManager().getMoney(player);
        long realCost = currency == ResetCurrency.AP ? cost : cost * GOLD_PER_AP;
        if (before < realCost) {
            player.sendMessage(currency == ResetCurrency.AP
                    ? "§c어빌리티 포인트가 부족합니다."
                    : "§c골드가 부족합니다.");
            open(player);
            return;
        }

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(legacy(
                "§3§l어빌리티 재설정 확인\n"
                        + "§7소모 재화: " + currency.format(realCost) + "\n"
                        + "§7보유량: " + currency.format(before) + " §8→ " + currency.format(before - realCost)),
                520));
        body.add(DialogBody.plainMessage(legacy("§8§m-------------------------"), 520));
        body.add(DialogBody.plainMessage(legacy("§f재설정 대상 어빌리티"), 520));
        body.add(DialogBody.plainMessage(legacy(unlockedAbilityText(state)), 520));
        body.add(DialogBody.plainMessage(legacy(
                "\n§c해당 어빌리티를 재설정하시겠습니까?"), 520));

        DialogBase base = DialogBase
                .builder(Component.text("어빌리티 재설정 확인", NamedTextColor.DARK_AQUA).decorate(TextDecoration.BOLD))
                .pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)
                .canCloseWithEscape(true)
                .body(body)
                .build();

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(ActionButton.builder(Component.text("재설정", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .width(120)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    Bukkit.getScheduler().runTask(plugin,
                            () -> {
                                if (currency == ResetCurrency.AP)
                                    resetWithAp(pl);
                                else
                                    resetWithGold(pl);
                            });
                })))
                .build());
        buttons.add(ActionButton.builder(Component.text("취소", NamedTextColor.WHITE))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl) {
                        Bukkit.getScheduler().runTask(plugin, () -> open(pl));
                    }
                })))
                .build());

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(base)
                .type(DialogType.multiAction(buttons, null, 2))));
    }

    private String unlockedAbilityText(PlayerState state) {
        List<String> lines = new ArrayList<>();
        for (DisplayedLine displayed : sortedDisplayLines(state)) {
            PlayerState.AbilityLine line = displayed.line();
            if (line.isLocked())
                continue;
            SpecialEnchant.EStat stat = statById(line.getStatId());
            if (stat == null)
                continue;
            String value = SpecialEnchant.formatStatValueText(stat, line.getValue()) + (stat.percent ? "%" : "");
            lines.add("§7- §f" + stat.ko + " §a+" + value);
        }
        if (lines.isEmpty())
            return "§8재설정될 어빌리티가 없습니다.";
        return String.join("\n", lines);
    }

    private void resetWithAp(Player player) {
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;

        int cost = resetCost(state.getAbilityLevel()) * (state.getLockedAbilityLineCount() + 1);
        if (!canReset(player, state))
            return;
        if (!state.takeAbilityPoints(cost)) {
            player.sendMessage("§c어빌리티 포인트가 부족합니다.");
            open(player);
            return;
        }

        reroll(player, state);
    }

    private void resetWithGold(Player player) {
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;

        int cost = resetCost(state.getAbilityLevel()) * (state.getLockedAbilityLineCount() + 1);
        long goldCost = cost * GOLD_PER_AP;
        if (!canReset(player, state))
            return;
        if (!plugin.getPlayerInfoManager().takeMoney(player, goldCost)) {
            player.sendMessage("§c골드가 부족합니다.");
            open(player);
            return;
        }

        reroll(player, state);
    }

    private boolean canReset(Player player, PlayerState state) {
        if (state.getLevel() < REQUIRED_PLAYER_LEVEL) {
            player.sendMessage("§c플레이어 레벨 10부터 어빌리티를 재설정할 수 있습니다.");
            open(player);
            return false;
        }

        int targetLines = lineCount(state.getAbilityLevel());
        int locked = state.getLockedAbilityLineCount();
        if (!state.getAbilityLines().isEmpty() && locked >= Math.min(targetLines, state.getAbilityLines().size())) {
            player.sendMessage("§c모든 어빌리티 줄이 잠겨 있어 재설정할 수 없습니다.");
            open(player);
            return false;
        }
        return true;
    }

    private void reroll(Player player, PlayerState state) {
        addAbilityExp(state, 1);
        int targetLines = lineCount(state.getAbilityLevel());

        List<PlayerState.AbilityLine> kept = new ArrayList<>();
        for (PlayerState.AbilityLine line : state.getAbilityLines()) {
            if (line != null && line.isLocked() && kept.size() < targetLines) {
                kept.add(line);
            }
        }

        int need = Math.max(0, targetLines - kept.size());
        List<SpecialEnchant.StatRollLine> rolled = SpecialEnchant.rollAbilityStatsLines(need, state.getAbilityLevel());
        for (SpecialEnchant.StatRollLine line : rolled) {
            kept.add(
                    new PlayerState.AbilityLine(line.stat.id, line.value, state.getAbilityLevel(), line.chance, false));
        }

        state.getAbilityLines().clear();
        state.getAbilityLines().addAll(kept);
        plugin.getPlayerStateManager().getYmlManager().save(player, state);
        plugin.getPlayerStateManager().recalcAll(player);
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(player, QuestManager.QuestAction.ABILITY_RESET);
        }
        player.playSound(player.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, SoundCategory.PLAYERS, 0.9f, 1.15f);
        open(player);
    }

    private void ensureInitialAbility(Player player, PlayerState state) {
        if (state.getLevel() < REQUIRED_PLAYER_LEVEL)
            return;
        if (!state.getAbilityLines().isEmpty())
            return;

        state.setAbilityLevel(Math.max(1, state.getAbilityLevel()));
        state.setAbilityExp(Math.max(0, state.getAbilityExp()));
        List<SpecialEnchant.StatRollLine> rolled = SpecialEnchant
                .rollAbilityStatsLines(lineCount(state.getAbilityLevel()), state.getAbilityLevel());
        for (SpecialEnchant.StatRollLine line : rolled) {
            state.getAbilityLines().add(
                    new PlayerState.AbilityLine(line.stat.id, line.value, state.getAbilityLevel(), line.chance, false));
        }
        plugin.getPlayerStateManager().getYmlManager().save(player, state);
        plugin.getPlayerStateManager().recalcAll(player);
    }

    private Component linesComponent(Player player, PlayerState state, List<DisplayedLine> displayLines) {
        Component out = Component.empty();
        boolean first = true;
        for (DisplayedLine line : displayLines) {
            if (!first)
                out = out.append(Component.text("\n"));
            first = false;
            out = out.append(lineComponent(player, state, line));
        }
        return out;
    }

    private Component lineComponent(Player player, PlayerState state, DisplayedLine displayed) {
        PlayerState.AbilityLine line = displayed.line();
        SpecialEnchant.EStat stat = statById(line.getStatId());
        if (stat == null)
            return legacy("§8잘못된 어빌리티 줄");

        double displayLevel = line.getLevel() + (line.getChance() >= 3 ? 0.5 : 0.0);
        String levelText = line.getChance() >= 3
                ? String.format(Locale.US, "%.1f", displayLevel)
                : String.valueOf(line.getLevel());
        String valueText = SpecialEnchant.formatStatValueText(stat, line.getValue()) + (stat.percent ? "%" : "");
        String valueColor = abilityValueColor(displayLevel, state.getAbilityLevel());
        String lock = line.isLocked() ? " §7[§c🔒§7]" : " §7[§a🔓§7]";
        String text = line.isLocked()
                ? "§7§m[Lv " + levelText + "] " + stat.ko + " +" + valueText + "§r" + lock
                : "§7[Lv " + valueColor + levelText + "§7] §f" + stat.ko + " "
                        + valueColor + "+" + valueText + "§r" + lock;

        Component component = legacy(text);
        component = component.hoverEvent(Component.text(line.isLocked()
                ? "잠금상태여서 돌리더라도 변하지않습니다. 해제를 하려면 클릭해주세요"
                : "클릭하면 이 어빌리티 줄을 잠급니다.", NamedTextColor.GRAY));
        component = component.clickEvent(ClickEvent.callback(aud -> {
            if (!(aud instanceof Player pl))
                return;
            aud.closeDialog();
            Bukkit.getScheduler().runTask(plugin, () -> toggleLock(pl, displayed.index()));
        }));
        return component;
    }

    private String abilityValueColor(double lineLevel, int currentLevel) {
        if (lineLevel < currentLevel)
            return "§e";
        if (lineLevel > currentLevel)
            return "§a§l";
        return "§f§l";
    }

    private void toggleLock(Player player, int index) {
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;
        if (index < 0 || index >= state.getAbilityLines().size()) {
            open(player);
            return;
        }
        PlayerState.AbilityLine line = state.getAbilityLines().get(index);
        line.setLocked(!line.isLocked());
        plugin.getPlayerStateManager().getYmlManager().save(player, state);
        open(player);
    }

    private List<DisplayedLine> sortedDisplayLines(PlayerState state) {
        List<DisplayedLine> out = new ArrayList<>();
        for (int i = 0; i < state.getAbilityLines().size(); i++) {
            PlayerState.AbilityLine line = state.getAbilityLines().get(i);
            if (line == null || line.getStatId().isBlank())
                continue;
            out.add(new DisplayedLine(i, line));
        }
        out.sort(Comparator
                .comparing((DisplayedLine d) -> {
                    SpecialEnchant.EStat stat = statById(d.line().getStatId());
                    return stat == null ? "" : stat.ko;
                })
                .thenComparing((DisplayedLine d) -> d.line().getValue(), Comparator.reverseOrder())
                .thenComparing((DisplayedLine d) -> d.line().getChance(), Comparator.reverseOrder()));
        return out;
    }

    private void addAbilityExp(PlayerState state, int amount) {
        if (state.getAbilityLevel() >= MAX_LEVEL) {
            state.setAbilityExp(0);
            return;
        }

        int level = state.getAbilityLevel();
        int exp = state.getAbilityExp() + Math.max(0, amount);
        while (level < MAX_LEVEL) {
            int need = requiredExp(level);
            if (need <= 0 || exp < need)
                break;
            exp -= need;
            level++;
        }
        state.setAbilityLevel(level);
        state.setAbilityExp(level >= MAX_LEVEL ? 0 : exp);
    }

    public static void addAbilityStats(PlayerState state, BasicStats to) {
        if (state == null || to == null)
            return;
        for (PlayerState.AbilityLine line : state.getAbilityLines()) {
            if (line == null || line.getValue() == 0.0)
                continue;
            SpecialEnchant.EStat stat = statById(line.getStatId());
            if (stat == null)
                continue;
            addStat(to, stat, line.getValue());
        }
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

    private static SpecialEnchant.EStat statById(String id) {
        if (id == null)
            return null;
        for (SpecialEnchant.EStat stat : SpecialEnchant.EStat.values()) {
            if (stat.id.equals(id))
                return stat;
        }
        return null;
    }

    public static int requiredExp(int level) {
        return switch (level) {
            case 1 -> 10;
            case 2 -> 50;
            case 3 -> 100;
            case 4 -> 200;
            case 5 -> 400;
            default -> 0;
        };
    }

    public static int resetCost(int level) {
        return switch (Math.max(1, Math.min(6, level))) {
            case 1 -> 10;
            case 2 -> 20;
            case 3 -> 30;
            case 4 -> 50;
            case 5 -> 70;
            default -> 100;
        };
    }

    public static int lineCount(int level) {
        return switch (Math.max(1, Math.min(6, level))) {
            case 1, 2 -> 2;
            case 3 -> 3;
            case 4 -> 4;
            case 5 -> 5;
            default -> 6;
        };
    }

    private static Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }

    private static String formatComma(long value) {
        return String.format(Locale.KOREA, "%,d", value);
    }

    private enum ResetCurrency {
        AP("§3AP", "§3🥇"),
        GOLD("§e골드", "§e💰");

        private final String label;
        private final String icon;

        ResetCurrency(String label, String icon) {
            this.label = label;
            this.icon = icon;
        }

        private String format(long amount) {
            return label + " §f" + formatComma(amount) + icon;
        }
    }

    private record DisplayedLine(int index, PlayerState.AbilityLine line) {
    }
}
