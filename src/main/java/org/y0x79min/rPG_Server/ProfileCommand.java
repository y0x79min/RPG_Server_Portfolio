package org.y0x79min.rPG_Server;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class ProfileCommand implements CommandExecutor, TabCompleter {
    private final RPG_Server plugin;

    public ProfileCommand(RPG_Server plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String[] args) {
        if (!(sender instanceof Player viewer)) {
            sender.sendMessage("§c플레이어만 사용할 수 있습니다.");
            return true;
        }

        if (args.length != 1) {
            viewer.sendMessage("§e사용법: /" + label + " <커스텀닉네임>");
            return true;
        }

        UUID targetUuid = resolveUuid(args[0]);
        if (targetUuid == null) {
            viewer.sendMessage("§c해당 커스텀 닉네임을 찾을 수 없습니다: §f" + args[0]);
            return true;
        }

        if (viewer.getUniqueId().equals(targetUuid)) {
            plugin.getPlayerStateManager().getStatBook().open(viewer);
            return true;
        }

        plugin.getPlayerStateManager().getStatBook().openOtherPlayer(viewer, targetUuid);
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, String[] args) {
        if (args.length != 1) return List.of();

        Set<String> names = new LinkedHashSet<>();
        PlayerInfoManager infoManager = plugin.getPlayerInfoManager();
        for (Player player : Bukkit.getOnlinePlayers()) {
            String custom = infoManager.getCustomNickname(player);
            String safe = stripLegacyColors(custom);
            if (safe != null && !safe.isBlank()) names.add(safe);
        }

        String prefix = normalize(args[0]);
        List<String> out = new ArrayList<>();
        for (String name : names) {
            if (normalize(name).startsWith(prefix)) out.add(name);
        }
        out.sort(Comparator.comparing(name -> name.toLowerCase(Locale.ROOT)));
        return out;
    }

    private UUID resolveUuid(String rawName) {
        PlayerInfoManager infoManager = plugin.getPlayerInfoManager();
        if (infoManager == null) return null;

        UUID direct = infoManager.getUuidByCustomNickname(rawName);
        if (direct != null) return direct;

        String target = normalize(rawName);
        if (target.isBlank()) return null;

        for (UUID uuid : infoManager.getYml().getAllUuids()) {
            String custom = infoManager.getCustomNickname(uuid);
            if (normalize(custom).equals(target)) return uuid;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            String custom = infoManager.getCustomNickname(player);
            if (normalize(custom).equals(target)) return player.getUniqueId();
        }

        return null;
    }

    private String normalize(String text) {
        String stripped = stripLegacyColors(text);
        return stripped == null ? "" : stripped.trim().toLowerCase(Locale.ROOT);
    }

    private String stripLegacyColors(String text) {
        if (text == null) return null;

        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c == '§' || c == '&') && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(i + 1));
                if ((code >= '0' && code <= '9') || (code >= 'a' && code <= 'f') || code == 'k' || code == 'l'
                        || code == 'm' || code == 'n' || code == 'o' || code == 'r') {
                    i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }
}
