package org.y0x79min.rPG_Server;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

public class AdminVoucherCommand implements CommandExecutor, TabCompleter {

    private final RPG_Server plugin;

    public AdminVoucherCommand(RPG_Server plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args) {
        if (!sender.isOp() && !sender.hasPermission("rpg.admin.voucher")) {
            sender.sendMessage("§c권한이 없습니다.");
            return true;
        }

        if (args.length < 3) {
            sender.sendMessage(
                    "§e사용법: /" + label
                            + " <플레이어|!all> <에너지|캐시|돈|골드|스뽑|펫뽑|어빌포인트|경험치> <수량> [메시지]");
            return true;
        }

        GrantType type = GrantType.from(args[1]);
        if (type == null) {
            sender.sendMessage(
                    "§c종류는 에너지, 캐시, 돈, 골드, 스뽑, 펫뽑, 어빌포인트, 경험치 중 하나여야 합니다.");
            return true;
        }

        long amount;

        try {
            amount = Long.parseLong(args[2]);
        } catch (NumberFormatException ex) {
            sender.sendMessage("§c수량은 숫자로 입력해야 합니다.");
            return true;
        }

        if (amount <= 0) {
            sender.sendMessage("§c수량은 1 이상이어야 합니다.");
            return true;
        }

        if (type.intValue && amount > Integer.MAX_VALUE) {
            sender.sendMessage("§c해당 재화 수량이 너무 큽니다.");
            return true;
        }

        String message = joinTail(args, 3);

        PlayerInfoManager infoManager = plugin.getPlayerInfoManager();

        String adminName = sender instanceof Player player
                ? infoManager.getDisplayNickname(player)
                : "서버";

        if ("!all".equalsIgnoreCase(args[0])) {
            int success = 0;

            for (Player target : Bukkit.getOnlinePlayers()) {
                if (grantOne(
                        sender,
                        target.getUniqueId(),
                        target,
                        type,
                        amount,
                        message,
                        adminName,
                        true)) {
                    success++;
                }
            }

            sender.sendMessage(
                    "§a온라인 플레이어 §f" + success + "명§a에게 "
                            + type.displayName + " 지급을 완료했습니다.");
            return true;
        }

        UUID uuid = resolveUuid(args[0]);

        if (uuid == null) {
            sender.sendMessage(
                    "§c플레이어를 찾을 수 없습니다: §f"
                            + stripLegacyColors(args[0]));
            return true;
        }

        Player online = Bukkit.getPlayer(uuid);

        if (grantOne(
                sender,
                uuid,
                online,
                type,
                amount,
                message,
                adminName,
                false)) {
            String name = infoManager.getDisplayNickname(uuid);

            sender.sendMessage(
                    "§a" + name
                            + "§f에게 "
                            + type.displayName
                            + " §f"
                            + formatComma(amount)
                            + type.icon
                            + "§a 지급 완료.");
        }

        return true;
    }

    private boolean grantOne(
            CommandSender sender,
            UUID uuid,
            Player online,
            GrantType type,
            long amount,
            String message,
            String adminName,
            boolean all) {
        PlayerInfoManager pim = plugin.getPlayerInfoManager();

        long before = type.balance(plugin, pim, uuid, online);
        boolean ok = type.add(plugin, pim, uuid, online, amount);

        if (!ok) {
            sender.sendMessage(
                    "§c지급 실패: §f"
                            + pim.getDisplayNickname(uuid));
            return false;
        }

        long after = type.balance(plugin, pim, uuid, online);

        if (online != null && online.isOnline()) {
            if (message != null && !message.isBlank()) {
                online.sendMessage(
                        "§f[§3서버§f] "
                                + message.replace('&', '§'));
            } else {
                online.sendMessage(
                        defaultMessage(
                                adminName,
                                type,
                                amount,
                                before,
                                after,
                                all));
            }

            online.playSound(
                    online.getLocation(),
                    Sound.ENTITY_ITEM_PICKUP,
                    0.9f,
                    1.25f);
        }

        return true;
    }

    private String defaultMessage(
            String adminName,
            GrantType type,
            long amount,
            long before,
            long after,
            boolean all) {
        String scope = all
                ? "§c§l모두에게 §f"
                : "";

        return "§f[§3서버§f]"
                + "§b§l" + adminName + "님§f이 "
                + scope
                + type.color
                + type.displayName
                + " §f§l"
                + formatComma(amount)
                + type.icon
                + " §f을(를) 지급하였습니다."
                + "\n§7(보유 "
                + type.displayName
                + ": §f"
                + formatComma(before)
                + type.icon
                + " §7→ §f§l"
                + formatComma(after)
                + type.icon
                + "§7)";
    }

    /**
     * 실제 닉네임, 커스텀 닉네임, 저장된 닉네임 순서로 UUID 검색.
     * 커스텀 닉네임은 색 코드와 대소문자를 무시한다.
     */
    private UUID resolveUuid(String input) {
        if (input == null || input.isBlank())
            return null;

        PlayerInfoManager infoManager = plugin.getPlayerInfoManager();
        if (infoManager == null)
            return null;

        String strippedInput = stripLegacyColors(input);

        // 현재 접속 중인 실제 마인크래프트 닉네임
        Player exact = Bukkit.getPlayerExact(input);

        if (exact == null && strippedInput != null) {
            exact = Bukkit.getPlayerExact(strippedInput);
        }

        if (exact != null)
            return exact.getUniqueId();

        // 기존 PlayerInfoManager 직접 검색
        UUID direct = infoManager.getUuidByCustomNickname(input);

        if (direct == null && strippedInput != null) {
            direct = infoManager.getUuidByCustomNickname(strippedInput);
        }

        if (direct != null)
            return direct;

        /*
         * 저장된 커스텀 닉네임을 전부 확인한다.
         * 예: 저장값 "§a테스터", 입력값 "테스터"도 일치한다.
         */
        String normalizedTarget = normalizeNicknameInput(input);

        if (!normalizedTarget.isBlank()) {
            for (UUID uuid : infoManager.getYml().getAllUuids()) {
                String customNickname = infoManager.getCustomNickname(uuid);

                if (normalizeNicknameInput(customNickname)
                        .equals(normalizedTarget)) {
                    return uuid;
                }
            }

            // YML에 아직 반영되지 않은 온라인 플레이어도 확인
            for (Player player : Bukkit.getOnlinePlayers()) {
                String customNickname = infoManager.getCustomNickname(player);

                if (normalizeNicknameInput(customNickname)
                        .equals(normalizedTarget)) {
                    return player.getUniqueId();
                }
            }
        }

        UUID uuid = infoManager.getUuidByRealNickname(input);

        if (uuid == null && strippedInput != null) {
            uuid = infoManager.getUuidByRealNickname(strippedInput);
        }

        if (uuid != null)
            return uuid;

        uuid = infoManager.getUuidByCashNick(input);

        if (uuid == null && strippedInput != null) {
            uuid = infoManager.getUuidByCashNick(strippedInput);
        }

        return uuid;
    }

    private String joinTail(String[] args, int start) {
        if (args == null || args.length <= start)
            return "";

        StringBuilder sb = new StringBuilder();

        for (int i = start; i < args.length; i++) {
            if (!sb.isEmpty())
                sb.append(' ');

            sb.append(args[i]);
        }

        return sb.toString();
    }

    @Override
    public List<String> onTabComplete(
            CommandSender sender,
            Command command,
            String alias,
            String[] args) {
        if (!sender.isOp()
                && !sender.hasPermission("rpg.admin.voucher")) {
            return List.of();
        }

        if (args.length == 1) {
            Set<String> names = new LinkedHashSet<>();

            names.add("!all");

            PlayerInfoManager infoManager = plugin.getPlayerInfoManager();

            for (Player player : Bukkit.getOnlinePlayers()) {
                // 실제 마인크래프트 닉네임
                names.add(player.getName());

                // 색 코드가 제거된 커스텀 닉네임
                String custom = infoManager.getCustomNickname(player);

                String safeCustom = stripLegacyColors(custom);

                if (safeCustom != null
                        && !safeCustom.isBlank()) {
                    names.add(safeCustom.trim());
                }
            }

            return startsWith(
                    new ArrayList<>(names),
                    args[0]);
        }

        if (args.length == 2) {
            return startsWith(
                    List.of(
                            "에너지",
                            "캐시",
                            "돈",
                            "골드",
                            "스뽑",
                            "펫뽑",
                            "어빌포인트",
                            "경험치"),
                    args[1]);
        }

        if (args.length == 3) {
            return startsWith(
                    List.of(
                            "1",
                            "5",
                            "10",
                            "30",
                            "100",
                            "1000"),
                    args[2]);
        }

        return List.of();
    }

    /**
     * 탭 완성 비교에서도 색 코드와 대소문자를 무시한다.
     */
    private List<String> startsWith(
            List<String> values,
            String prefix) {
        String normalizedPrefix = normalizeNicknameInput(prefix);

        return values.stream()
                .filter(value -> normalizeNicknameInput(value)
                        .startsWith(normalizedPrefix))
                .toList();
    }

    /**
     * 색 코드 제거, 앞뒤 공백 제거, 소문자 변환.
     */
    private String normalizeNicknameInput(String nickname) {
        String stripped = stripLegacyColors(nickname);

        return stripped == null
                ? ""
                : stripped.trim()
                        .toLowerCase(Locale.ROOT);
    }

    /**
     * §a, &b, §l 같은 레거시 색상/서식 코드를 제거한다.
     */
    private String stripLegacyColors(String text) {
        if (text == null)
            return null;

        StringBuilder out = new StringBuilder(text.length());

        for (int i = 0; i < text.length(); i++) {
            char current = text.charAt(i);

            if ((current == '§' || current == '&')
                    && i + 1 < text.length()) {
                char code = Character.toLowerCase(
                        text.charAt(i + 1));

                boolean isColor = code >= '0' && code <= '9'
                        || code >= 'a' && code <= 'f';

                boolean isFormat = code == 'k'
                        || code == 'l'
                        || code == 'm'
                        || code == 'n'
                        || code == 'o'
                        || code == 'r';

                if (isColor || isFormat) {
                    i++;
                    continue;
                }
            }

            out.append(current);
        }

        return out.toString();
    }

    private static String formatComma(long value) {
        return String.format("%,d", value)
                .replace(",", "¸");
    }

    private enum GrantType {
        ENERGY("에너지", "§6", "⚡", true) {
            @Override
            long balance(RPG_Server plugin, PlayerInfoManager pim, UUID uuid, Player online) {
                return pim.getEnergyPoints(uuid);
            }

            @Override
            boolean add(
                    RPG_Server plugin,
                    PlayerInfoManager pim,
                    UUID uuid,
                    Player online,
                    long amount) {
                return pim.addEnergyPoints(
                        uuid,
                        (int) amount);
            }
        },

        CASH("캐시", "§a", "💵", false) {
            @Override
            long balance(RPG_Server plugin, PlayerInfoManager pim, UUID uuid, Player online) {
                return pim.getCash(uuid);
            }

            @Override
            boolean add(
                    RPG_Server plugin,
                    PlayerInfoManager pim,
                    UUID uuid,
                    Player online,
                    long amount) {
                return pim.addCash(uuid, amount);
            }
        },

        MONEY("골드", "§e", "💰", false) {
            @Override
            long balance(RPG_Server plugin, PlayerInfoManager pim, UUID uuid, Player online) {
                return pim.getMoney(uuid);
            }

            @Override
            boolean add(
                    RPG_Server plugin,
                    PlayerInfoManager pim,
                    UUID uuid,
                    Player online,
                    long amount) {
                return pim.addMoney(uuid, amount);
            }
        },

        SKILL("스킬뽑기권", "§d", "📖", true) {
            @Override
            long balance(RPG_Server plugin, PlayerInfoManager pim, UUID uuid, Player online) {
                return pim.getSkillDrawTickets(uuid);
            }

            @Override
            boolean add(
                    RPG_Server plugin,
                    PlayerInfoManager pim,
                    UUID uuid,
                    Player online,
                    long amount) {
                return pim.addSkillDrawTickets(
                        uuid,
                        (int) amount);
            }
        },

        PET("펫뽑기권", "§9", "🐤", true) {
            @Override
            long balance(RPG_Server plugin, PlayerInfoManager pim, UUID uuid, Player online) {
                return pim.getPetDrawTickets(uuid);
            }

            @Override
            boolean add(
                    RPG_Server plugin,
                    PlayerInfoManager pim,
                    UUID uuid,
                    Player online,
                    long amount) {
                return pim.addPetDrawTickets(
                        uuid,
                        (int) amount);
            }
        },

        ABILITY("어빌리티 포인트", "§3", "🥇", true) {
            @Override
            long balance(RPG_Server plugin, PlayerInfoManager pim, UUID uuid, Player online) {
                return pim.getAbilityPoints(uuid);
            }

            @Override
            boolean add(
                    RPG_Server plugin,
                    PlayerInfoManager pim,
                    UUID uuid,
                    Player online,
                    long amount) {
                return pim.addAbilityPoints(
                        uuid,
                        (int) amount);
            }
        },

        EXP("경험치", "§a", "EXP", true) {
            @Override
            long balance(RPG_Server plugin, PlayerInfoManager pim, UUID uuid, Player online) {
                PlayerState state = online != null && online.isOnline()
                        ? plugin.getPlayerStateManager().getState(uuid)
                        : plugin.getPlayerStateManager().getYmlManager().loadOrCreate(uuid);
                return state == null ? 0L : state.getExp();
            }

            @Override
            boolean add(
                    RPG_Server plugin,
                    PlayerInfoManager pim,
                    UUID uuid,
                    Player online,
                    long amount) {
                if (amount > Integer.MAX_VALUE)
                    return false;
                if (online != null && online.isOnline()) {
                    plugin.getPlayerStateManager().addExp(online, (int) amount);
                    return true;
                }

                PlayerState state = plugin.getPlayerStateManager().getYmlManager().loadOrCreate(uuid);
                if (state == null)
                    return false;
                int exp = Math.max(0, state.getExp()) + (int) amount;
                while (true) {
                    int req = plugin.getPlayerStateManager().getRequiredExp(state.getLevel());
                    if (exp < req)
                        break;
                    exp -= req;
                    state.setLevel(state.getLevel() + 1);
                }
                state.setExp(exp);
                plugin.getPlayerStateManager().getYmlManager().save(uuid, state);
                return true;
            }
        };

        private final String displayName;
        private final String color;
        private final String icon;
        private final boolean intValue;

        GrantType(
                String displayName,
                String color,
                String icon,
                boolean intValue) {
            this.displayName = displayName;
            this.color = color;
            this.icon = icon;
            this.intValue = intValue;
        }

        abstract long balance(
                RPG_Server plugin,
                PlayerInfoManager pim,
                UUID uuid,
                Player online);

        abstract boolean add(
                RPG_Server plugin,
                PlayerInfoManager pim,
                UUID uuid,
                Player online,
                long amount);

        private static GrantType from(String raw) {
            if (raw == null)
                return null;

            return switch (raw.toLowerCase(Locale.ROOT)) {
                case "energy", "에너지" -> ENERGY;
                case "cash", "캐시" -> CASH;

                case "money", "돈", "골드", "gold" ->
                    MONEY;

                case "skill", "스킬", "스뽑", "스킬뽑기권" ->
                    SKILL;

                case "pet", "펫", "펫뽑", "펫뽑기권" ->
                    PET;

                case "ap", "어빌", "어빌포인트",
                        "어빌리티포인트", "어빌리티 포인트" ->
                    ABILITY;

                case "exp", "experience", "경험치" ->
                    EXP;

                default -> null;
            };
        }
    }
}
