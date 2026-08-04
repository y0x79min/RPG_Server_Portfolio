package org.y0x79min.rPG_Server;

import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.generator.structure.Structure;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.y0x79min.rPG_Server.boss.BossRegionType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class FieldBossCommand implements CommandExecutor, TabCompleter {

    private static final String PERMISSION = "rpg.admin.fieldboss";

    private final RPG_Server plugin;

    public FieldBossCommand(RPG_Server plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
            String[] args) {
        if (!isAllowed(sender)) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("§c플레이어만 사용할 수 있습니다.");
            return true;
        }
        if (args.length != 2) {
            sendUsage(sender, label);
            return true;
        }
        if (plugin.getMiningWorldManager() == null || !plugin.getMiningWorldManager().isMiningWorld(player.getWorld())) {
            sender.sendMessage("§c마이닝월드에서만 사용할 수 있습니다.");
            return true;
        }

        BossRegionType type = findType(args[0]);
        if (type == null) {
            sender.sendMessage("§c필드보스 종류를 찾을 수 없습니다: §f" + args[0]);
            sender.sendMessage("§7예: §f/필드보스 mineshaft 30");
            return true;
        }

        int level;
        try {
            level = Integer.parseInt(args[1]);
        } catch (NumberFormatException ex) {
            sender.sendMessage("§c레벨은 숫자로 입력해야 합니다.");
            return true;
        }
        if (level < 1) {
            sender.sendMessage("§c레벨은 1 이상이어야 합니다.");
            return true;
        }

        LivingEntity boss = plugin.getBossRegionManager()
                .spawnManualFieldBoss(player.getLocation(), type, level);
        if (boss == null) {
            sender.sendMessage("§c필드보스 소환에 실패했습니다.");
            return true;
        }

        Location loc = boss.getLocation();
        sender.sendMessage("§a필드보스를 소환했습니다. §7종류: §f" + type.getDisplayNameKo()
                + " §7레벨: §f" + level
                + " §7좌표: §f" + loc.getBlockX() + ", " + loc.getBlockY() + ", " + loc.getBlockZ());
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
            @NotNull String alias, String[] args) {
        if (!isAllowed(sender))
            return List.of();
        if (args.length == 1) {
            return startsWith(typeSuggestions(), args[0]);
        }
        if (args.length == 2) {
            return startsWith(List.of("10", "20", "30", "50", "100"), args[1]);
        }
        return List.of();
    }

    private boolean isAllowed(CommandSender sender) {
        return sender.isOp() || sender.hasPermission(PERMISSION);
    }

    private void sendUsage(CommandSender sender, String label) {
        sender.sendMessage("§e사용법: /" + label + " <구조물이름> <레벨>");
        sender.sendMessage("§7예: §f/" + label + " mineshaft 30");
    }

    private BossRegionType findType(String input) {
        String normalized = normalize(input);
        if (normalized.isBlank())
            return null;

        for (BossRegionType type : BossRegionType.values()) {
            if (normalize(type.name()).equals(normalized))
                return type;
            if (normalize(type.getDisplayNameKo()).equals(normalized))
                return type;
            for (Structure structure : type.getStructures()) {
                String key = structure.getKey().getKey();
                if (normalize(key).equals(normalized))
                    return type;
            }
        }
        return null;
    }

    private List<String> typeSuggestions() {
        Set<String> values = new LinkedHashSet<>();
        for (BossRegionType type : BossRegionType.values()) {
            for (Structure structure : type.getStructures()) {
                values.add(structure.getKey().getKey());
            }
            values.add(type.name().toLowerCase(Locale.ROOT));
        }
        List<String> out = new ArrayList<>(values);
        out.sort(Comparator.naturalOrder());
        return out;
    }

    private List<String> startsWith(List<String> values, String prefix) {
        String normalizedPrefix = normalize(prefix);
        List<String> out = new ArrayList<>();
        for (String value : values) {
            if (normalize(value).startsWith(normalizedPrefix)) {
                out.add(value);
            }
        }
        return out;
    }

    private String normalize(String value) {
        if (value == null)
            return "";
        String cleaned = value.trim().toLowerCase(Locale.ROOT);
        int namespaceIndex = cleaned.indexOf(':');
        if (namespaceIndex >= 0 && namespaceIndex + 1 < cleaned.length()) {
            cleaned = cleaned.substring(namespaceIndex + 1);
        }
        return cleaned.replace("-", "_")
                .replace(" ", "_")
                .replace("　", "_");
    }
}
