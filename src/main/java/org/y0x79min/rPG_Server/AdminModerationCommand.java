package org.y0x79min.rPG_Server;

import net.kyori.adventure.text.Component;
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

public class AdminModerationCommand implements CommandExecutor, TabCompleter {
    private final RPG_Server plugin;

    public AdminModerationCommand(RPG_Server plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String[] args) {
        if (!isAllowed(sender)) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }

        String name = command.getName().toLowerCase(Locale.ROOT);
        return switch (name) {
            case "k" -> handleKick(sender, label, args);
            case "b" -> handleBan(sender, label, args);
            case "t" -> handleTeleport(sender, label, args);
            default -> false;
        };
    }

    private boolean handleKick(CommandSender sender, String label, String[] args) {
        if (args.length < 1) {
            sender.sendMessage("§e사용법: /" + label + " <커스텀닉네임> [사유]");
            return true;
        }

        Player target = findOnlineByCustomNickname(args[0]);
        if (target == null) {
            sender.sendMessage("§c온라인 플레이어를 찾을 수 없습니다: §f" + args[0]);
            return true;
        }

        String reason = joinReason(args, 1);
        String message = reason.isBlank() ? "관리자에 의해 추방되었습니다." : reason;
        target.kick(Component.text(message));
        sender.sendMessage("§a" + displayName(target.getUniqueId()) + "§f 플레이어를 추방했습니다.");
        return true;
    }

    private boolean handleBan(CommandSender sender, String label, String[] args) {
        if (args.length < 1) {
            sender.sendMessage("§e사용법: /" + label + " <커스텀닉네임> [사유]");
            return true;
        }

        UUID uuid = findUuidByCustomNickname(args[0]);
        if (uuid == null) {
            sender.sendMessage("§c커스텀 닉네임을 찾을 수 없습니다: §f" + args[0]);
            return true;
        }

        PlayerInfoManager infoManager = plugin.getPlayerInfoManager();
        String realName = infoManager.getRealNickname(uuid);
        if (realName == null || realName.isBlank()) {
            Player online = Bukkit.getPlayer(uuid);
            realName = online == null ? null : online.getName();
        }

        if (realName == null || realName.isBlank()) {
            sender.sendMessage("§c밴에 사용할 실제 닉네임을 찾을 수 없습니다: §f" + args[0]);
            return true;
        }

        String reason = joinReason(args, 1);
        String commandLine = "ban " + realName + (reason.isBlank() ? "" : " " + reason);
        if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(), commandLine)) {
            sender.sendMessage("§c밴 명령 실행에 실패했습니다.");
            return true;
        }

        sender.sendMessage("§a" + displayName(uuid) + "§f 플레이어를 밴했습니다.");
        return true;
    }

    private boolean handleTeleport(CommandSender sender, String label, String[] args) {
        if (args.length != 1 && args.length != 2) {
            sender.sendMessage("§e사용법: /" + label + " <도착커스텀닉네임> 또는 /" + label + " <이동시킬커스텀닉네임> <도착커스텀닉네임>");
            return true;
        }

        Player from;
        Player to;
        if (args.length == 1) {
            if (!(sender instanceof Player player)) {
                sender.sendMessage("§c콘솔에서는 이동시킬 플레이어와 도착 플레이어를 모두 입력해야 합니다.");
                return true;
            }
            from = player;
            to = findOnlineByCustomNickname(args[0]);
        } else {
            from = findOnlineByCustomNickname(args[0]);
            to = findOnlineByCustomNickname(args[1]);
        }

        if (from == null) {
            sender.sendMessage("§c온라인 플레이어를 찾을 수 없습니다: §f" + args[0]);
            return true;
        }
        if (to == null) {
            sender.sendMessage("§c온라인 플레이어를 찾을 수 없습니다: §f" + args[args.length - 1]);
            return true;
        }

        plugin.getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(from, to.getLocation());
        sender.sendMessage("§a" + displayName(from.getUniqueId()) + "§f 플레이어를 §a" + displayName(to.getUniqueId()) + "§f 위치로 이동했습니다.");
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, String[] args) {
        if (!isAllowed(sender)) return List.of();

        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("k") && args.length == 1) {
            return startsWith(customNicknames(true), args[0]);
        }
        if (name.equals("b") && args.length == 1) {
            return startsWith(customNicknames(false), args[0]);
        }
        if (name.equals("t") && (args.length == 1 || args.length == 2)) {
            return startsWith(customNicknames(true), args[args.length - 1]);
        }
        return List.of();
    }

    private boolean isAllowed(CommandSender sender) {
        return sender.isOp();
    }

    private Player findOnlineByCustomNickname(String customNickname) {
        UUID uuid = findUuidByCustomNickname(customNickname);
        return uuid == null ? null : Bukkit.getPlayer(uuid);
    }

    private UUID findUuidByCustomNickname(String customNickname) {
        PlayerInfoManager infoManager = plugin.getPlayerInfoManager();
        if (infoManager == null) return null;

        UUID direct = infoManager.getUuidByCustomNickname(customNickname);
        if (direct != null) return direct;

        String target = normalizeNicknameInput(customNickname);
        if (target.isBlank()) return null;

        for (UUID uuid : infoManager.getYml().getAllUuids()) {
            String custom = infoManager.getCustomNickname(uuid);
            if (normalizeNicknameInput(custom).equals(target)) return uuid;
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            String custom = infoManager.getCustomNickname(player);
            if (normalizeNicknameInput(custom).equals(target)) return player.getUniqueId();
        }

        return null;
    }

    private List<String> customNicknames(boolean onlineOnly) {
        PlayerInfoManager infoManager = plugin.getPlayerInfoManager();
        if (infoManager == null) return List.of();

        Set<String> names = new LinkedHashSet<>();
        if (!onlineOnly) {
            for (UUID uuid : infoManager.getYml().getAllUuids()) {
                String custom = infoManager.getCustomNickname(uuid);
                String safe = stripLegacyColors(custom);
                if (safe != null && !safe.isBlank()) names.add(safe);
            }
        }
        for (Player player : Bukkit.getOnlinePlayers()) {
            String custom = infoManager.getCustomNickname(player);
            String safe = stripLegacyColors(custom);
            if (safe != null && !safe.isBlank()) names.add(safe);
        }

        List<String> out = new ArrayList<>(names);
        out.sort(Comparator.comparing(name -> name.toLowerCase(Locale.ROOT)));
        return out;
    }

    private List<String> startsWith(List<String> values, String prefix) {
        String normalized = normalizeNicknameInput(prefix);
        List<String> out = new ArrayList<>();
        for (String value : values) {
            if (normalizeNicknameInput(value).startsWith(normalized)) out.add(value);
        }
        return out;
    }

    private String normalizeNicknameInput(String nickname) {
        String stripped = stripLegacyColors(nickname);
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

    private String joinReason(String[] args, int start) {
        if (args.length <= start) return "";

        StringBuilder sb = new StringBuilder();
        for (int i = start; i < args.length; i++) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(args[i]);
        }
        return sb.toString().replace('\n', ' ').replace('\r', ' ').trim();
    }

    private String displayName(UUID uuid) {
        String name = plugin.getPlayerInfoManager().getDisplayNickname(uuid);
        return name == null || name.isBlank() ? uuid.toString() : name;
    }
}
