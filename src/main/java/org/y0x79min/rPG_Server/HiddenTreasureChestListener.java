package org.y0x79min.rPG_Server;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class HiddenTreasureChestListener implements Listener, CommandExecutor, TabCompleter {

    private static final String MAIN_WORLD = "world";
    private static final String PREFIX = "§7[§6숨겨진 보물상자§7] §f";

    private final RPG_Server plugin;
    private final File file;
    private FileConfiguration config;
    private final Map<UUID, PendingAction> pendingActions = new ConcurrentHashMap<>();

    public HiddenTreasureChestListener(RPG_Server plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "hidden_treasure_chests.yml");
        load();
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label,
            @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("플레이어만 사용할 수 있습니다.");
            return true;
        }
        if (!player.isOp() && !player.hasPermission("rpg.admin.treasurechest")) {
            player.sendMessage(PREFIX + "§c권한이 없습니다.");
            return true;
        }
        if (args.length < 1) {
            sendUsage(player, label);
            return true;
        }

        String mode = normalize(args[0]);
        if (mode.equals("등록") || mode.equals("add") || mode.equals("register")) {
            if (args.length < 3) {
                player.sendMessage(PREFIX + "§c사용법: /" + label + " 등록 <보상> <수량>");
                return true;
            }
            RewardSpec reward = parseReward(args[1], parseAmount(args[2], -1));
            if (reward == null) {
                player.sendMessage(PREFIX + "§c알 수 없는 보상이거나 수량이 올바르지 않습니다.");
                player.sendMessage("§7보상: 펫뽑기, 스킬뽑기, 골드, 어빌리티포인트, 일반보물상자, 고급보물상자, 에너지, 강화전용<자원>");
                return true;
            }
            pendingActions.put(player.getUniqueId(), PendingAction.register(reward));
            player.sendMessage(PREFIX + "§a등록할 블럭을 우클릭하세요. §7같은 위치에 등록하면 보상이 추가됩니다.");
            player.sendMessage(PREFIX + reward.displayName() + " §fx§e" + formatComma(reward.amount()));
            return true;
        }

        if (mode.equals("삭제") || mode.equals("remove") || mode.equals("delete")) {
            pendingActions.put(player.getUniqueId(), PendingAction.delete());
            player.sendMessage(PREFIX + "§c삭제할 보물상자 위치를 우클릭하세요.");
            return true;
        }

        if (mode.equals("취소") || mode.equals("cancel")) {
            pendingActions.remove(player.getUniqueId());
            player.sendMessage(PREFIX + "§7대기 중인 작업을 취소했습니다.");
            return true;
        }

        sendUsage(player, label);
        return true;
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
            @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            return starts(args[0], List.of("등록", "삭제", "취소"));
        }
        if (args.length == 2 && isRegisterArg(args[0])) {
            List<String> out = new ArrayList<>(List.of(
                    "펫뽑기", "스킬뽑기", "골드", "어빌리티포인트", "일반보물상자", "고급보물상자", "에너지",
                    "강화전용가죽", "강화전용나무", "강화전용돌", "강화전용구리", "강화전용철", "강화전용금", "강화전용다이아", "강화전용네더"));
            return starts(args[1], out);
        }
        if (args.length == 3 && isRegisterArg(args[0])) {
            return starts(args[2], List.of("1", "10", "100", "1000"));
        }
        return Collections.emptyList();
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onBlockRightClick(PlayerInteractEvent event) {
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK) return;
        Block block = event.getClickedBlock();
        if (block == null) return;
        Player player = event.getPlayer();

        PendingAction pending = pendingActions.remove(player.getUniqueId());
        if (pending != null) {
            event.setCancelled(true);
            handlePendingClick(player, block, pending);
            return;
        }

        if (!isMainWorld(block.getWorld())) return;
        ChestData chest = loadChest(locationKey(block.getLocation()));
        if (chest == null || chest.rewards().isEmpty()) return;

        event.setCancelled(true);
        UUID uuid = player.getUniqueId();
        if (chest.claimed().contains(uuid.toString())) {
            player.sendMessage(PREFIX + "§c더이상 보상이 없다.");
            player.playSound(player.getLocation(), Sound.BLOCK_CHEST_LOCKED, 0.8f, 1.1f);
            return;
        }

        List<Component> lines = new ArrayList<>();
        for (RewardSpec reward : chest.rewards()) {
            lines.add(reward.give(plugin, player));
        }
        addClaim(chest.key(), uuid);
        save();

        Component msg = Component.text("[", NamedTextColor.GRAY)
                .append(Component.text("숨겨진 보물상자", NamedTextColor.GOLD))
                .append(Component.text("] 보상을 획득했습니다.", NamedTextColor.WHITE));
        for (Component line : lines) {
            msg = msg.append(Component.newline()).append(line);
        }
        player.sendMessage(msg);
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.4f);
    }

    private void handlePendingClick(Player player, Block block, PendingAction pending) {
        if (!isMainWorld(block.getWorld())) {
            player.sendMessage(PREFIX + "§c숨겨진 보물상자는 메인 world에서만 설정할 수 있습니다.");
            return;
        }

        String key = locationKey(block.getLocation());
        if (pending.kind() == PendingKind.DELETE) {
            if (!config.isConfigurationSection("chests." + key)) {
                player.sendMessage(PREFIX + "§c이 위치에는 등록된 보물상자가 없습니다.");
                return;
            }
            config.set("chests." + key, null);
            save();
            player.sendMessage(PREFIX + "§c보물상자를 삭제했습니다. §7(" + key + ")");
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_BREAK, 0.6f, 1.2f);
            return;
        }

        RewardSpec reward = pending.reward();
        if (reward == null) return;
        appendReward(key, block.getLocation(), reward);
        save();
        player.sendMessage(PREFIX + "§a보물상자 보상을 등록했습니다. §7(" + key + ")");
        player.sendMessage(PREFIX + reward.displayName() + " §fx§e" + formatComma(reward.amount()));
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.8f, 1.5f);
    }

    private void appendReward(String key, Location location, RewardSpec reward) {
        String root = "chests." + key;
        config.set(root + ".world", MAIN_WORLD);
        config.set(root + ".x", location.getBlockX());
        config.set(root + ".y", location.getBlockY());
        config.set(root + ".z", location.getBlockZ());

        List<Map<?, ?>> old = config.getMapList(root + ".rewards");
        List<Map<String, Object>> rewards = new ArrayList<>();
        for (Map<?, ?> raw : old) {
            Map<String, Object> copy = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : raw.entrySet()) {
                if (entry.getKey() != null) copy.put(String.valueOf(entry.getKey()), entry.getValue());
            }
            rewards.add(copy);
        }
        rewards.add(reward.serialize());
        config.set(root + ".rewards", rewards);
        if (!config.isList(root + ".claimed")) {
            config.set(root + ".claimed", List.of());
        }
    }

    private ChestData loadChest(String key) {
        String root = "chests." + key;
        if (!config.isConfigurationSection(root)) return null;
        String world = config.getString(root + ".world", "");
        if (!MAIN_WORLD.equalsIgnoreCase(world)) return null;

        List<RewardSpec> rewards = new ArrayList<>();
        for (Map<?, ?> raw : config.getMapList(root + ".rewards")) {
            RewardSpec reward = RewardSpec.deserialize(raw);
            if (reward != null) rewards.add(reward);
        }
        return new ChestData(key, rewards, config.getStringList(root + ".claimed"));
    }

    private void addClaim(String key, UUID uuid) {
        String path = "chests." + key + ".claimed";
        List<String> claimed = config.getStringList(path);
        String text = uuid.toString();
        if (!claimed.contains(text)) {
            claimed.add(text);
            config.set(path, claimed);
        }
    }

    private RewardSpec parseReward(String rawType, int amount) {
        if (amount <= 0) return null;
        String raw = normalize(rawType);
        raw = raw.replace("강화전용", "").replace("강화", "").replace("전용", "");

        RewardKind kind = switch (raw) {
            case "펫뽑기", "펫뽑기권", "펫", "pet", "petticket" -> RewardKind.PET_TICKET;
            case "스킬뽑기", "스킬뽑기권", "스킬", "skill", "skillticket" -> RewardKind.SKILL_TICKET;
            case "골드", "돈", "money", "gold" -> RewardKind.MONEY;
            case "어빌리티포인트", "어빌", "어빌포인트", "ap", "ability", "abilitypoint" -> RewardKind.ABILITY_POINT;
            case "일반보물상자", "일반상자", "일반", "normal", "normalchest" -> RewardKind.NORMAL_CHEST;
            case "고급보물상자", "고급상자", "고급", "advanced", "advancedchest" -> RewardKind.ADVANCED_CHEST;
            case "에너지", "energy" -> RewardKind.ENERGY;
            default -> null;
        };
        if (kind != null) return new RewardSpec(kind, null, amount);

        EnhanceInfo.Res res = parseResource(raw);
        return res == null ? null : new RewardSpec(RewardKind.DEDICATED_RESOURCE, res, amount);
    }

    private EnhanceInfo.Res parseResource(String raw) {
        return switch (raw) {
            case "가죽", "leather" -> EnhanceInfo.Res.LEATHER;
            case "나무", "원목", "wood", "log" -> EnhanceInfo.Res.WOOD;
            case "돌", "스톤", "stone" -> EnhanceInfo.Res.STONE;
            case "구리", "동", "copper" -> EnhanceInfo.Res.COPPER;
            case "철", "iron" -> EnhanceInfo.Res.IRON;
            case "금", "gold" -> EnhanceInfo.Res.GOLD;
            case "다이아", "다이아몬드", "diamond" -> EnhanceInfo.Res.DIAMOND;
            case "네더", "네더라이트", "nether", "netherite" -> EnhanceInfo.Res.NETHER;
            default -> null;
        };
    }

    private void load() {
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        this.config = YamlConfiguration.loadConfiguration(file);
        if (!config.isConfigurationSection("chests")) {
            config.createSection("chests");
            save();
        }
    }

    private void save() {
        try {
            config.save(file);
        } catch (IOException ex) {
            plugin.getLogger().warning("[HiddenTreasureChest] hidden_treasure_chests.yml 저장 실패: " + ex.getMessage());
        }
    }

    private boolean isMainWorld(World world) {
        return world != null && MAIN_WORLD.equalsIgnoreCase(world.getName());
    }

    private String locationKey(Location location) {
        return location.getBlockX() + "_" + location.getBlockY() + "_" + location.getBlockZ();
    }

    private String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "").replace(" ", "");
    }

    private int parseAmount(String text, int fallback) {
        try {
            return Integer.parseInt(text.replace(",", ""));
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private boolean isRegisterArg(String arg) {
        String normalized = normalize(arg);
        return normalized.equals("등록") || normalized.equals("add") || normalized.equals("register");
    }

    private List<String> starts(String input, List<String> values) {
        String n = normalize(input);
        List<String> out = new ArrayList<>();
        for (String value : values) {
            if (normalize(value).startsWith(n)) out.add(value);
        }
        return out;
    }

    private void sendUsage(Player player, String label) {
        player.sendMessage(PREFIX + "§e/" + label + " 등록 <보상> <수량> §7입력 후 위치 우클릭");
        player.sendMessage(PREFIX + "§e/" + label + " 삭제 §7입력 후 위치 우클릭");
        player.sendMessage(PREFIX + "§7보상: 펫뽑기, 스킬뽑기, 골드, 어빌리티포인트, 일반보물상자, 고급보물상자, 에너지, 강화전용나무 등");
    }

    private static String formatComma(long value) {
        return String.format("%,d", value);
    }

    private static Component rewardLine(String label, Component icon, long amount, long before, long after, NamedTextColor color) {
        return Component.text(" - ", NamedTextColor.DARK_GRAY)
                .append(Component.text(label + " x", color))
                .append(Component.text(formatComma(amount), NamedTextColor.WHITE))
                .append(icon)
                .append(Component.text(" §7(보유 "))
                .append(Component.text(formatComma(before), NamedTextColor.WHITE))
                .append(Component.text(" → ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(after), NamedTextColor.WHITE))
                .append(Component.text(")", NamedTextColor.GRAY));
    }

    private static Component resourceLine(EnhanceInfo.Res res, long amount, long before, long after) {
        return Component.text(" - 강화 전용 " + DedicatedEnhanceResource.displayName(res) + " x", res.color)
                .append(Component.text(formatComma(amount), NamedTextColor.WHITE))
                .append(DedicatedEnhanceResource.sprite(res))
                .append(Component.text(" §7(보유 "))
                .append(Component.text(formatComma(before), NamedTextColor.WHITE))
                .append(Component.text(" → ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(after), NamedTextColor.WHITE))
                .append(Component.text(")", NamedTextColor.GRAY));
    }

    private record PendingAction(PendingKind kind, RewardSpec reward) {
        static PendingAction register(RewardSpec reward) {
            return new PendingAction(PendingKind.REGISTER, reward);
        }

        static PendingAction delete() {
            return new PendingAction(PendingKind.DELETE, null);
        }
    }

    private enum PendingKind {
        REGISTER,
        DELETE
    }

    private record ChestData(String key, List<RewardSpec> rewards, List<String> claimed) {
    }

    private enum RewardKind {
        PET_TICKET,
        SKILL_TICKET,
        MONEY,
        ABILITY_POINT,
        NORMAL_CHEST,
        ADVANCED_CHEST,
        ENERGY,
        DEDICATED_RESOURCE
    }

    private record RewardSpec(RewardKind kind, EnhanceInfo.Res resource, int amount) {
        Map<String, Object> serialize() {
            Map<String, Object> out = new HashMap<>();
            out.put("type", kind.name());
            out.put("amount", amount);
            if (resource != null) out.put("resource", resource.name());
            return out;
        }

        static RewardSpec deserialize(Map<?, ?> raw) {
            if (raw == null) return null;
            try {
                RewardKind kind = RewardKind.valueOf(String.valueOf(raw.get("type")));
                int amount = raw.get("amount") instanceof Number number
                        ? number.intValue()
                        : Integer.parseInt(String.valueOf(raw.get("amount")));
                EnhanceInfo.Res resource = null;
                Object resRaw = raw.get("resource");
                if (resRaw != null) resource = EnhanceInfo.Res.valueOf(String.valueOf(resRaw));
                if (amount <= 0) return null;
                return new RewardSpec(kind, resource, amount);
            } catch (Exception ignored) {
                return null;
            }
        }

        String displayName() {
            return switch (kind) {
                case PET_TICKET -> "§9펫 뽑기권§b🐤";
                case SKILL_TICKET -> "§d스킬 뽑기권§d📖";
                case MONEY -> "§e골드§e💰";
                case ABILITY_POINT -> "§3어빌리티 포인트§3🥇";
                case NORMAL_CHEST -> "§6일반 보물상자";
                case ADVANCED_CHEST -> "§d고급 보물상자";
                case ENERGY -> "§6에너지§e⚡";
                case DEDICATED_RESOURCE -> "§f강화 전용 " + DedicatedEnhanceResource.displayName(resource);
            };
        }

        Component give(RPG_Server plugin, Player player) {
            PlayerInfoManager pim = plugin.getPlayerInfoManager();
            PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
            if (state == null) {
                state = plugin.getPlayerStateManager().getYmlManager().loadOrCreate(player);
            }

            return switch (kind) {
                case PET_TICKET -> {
                    long before = state.getPetDrawTickets();
                    pim.addPetDrawTickets(player, amount);
                    long after = state.getPetDrawTickets();
                    yield rewardLine("펫 뽑기권", Component.text("🐤", NamedTextColor.BLUE), amount, before, after, NamedTextColor.BLUE);
                }
                case SKILL_TICKET -> {
                    long before = state.getSkillDrawTickets();
                    pim.addSkillDrawTickets(player, amount);
                    long after = state.getSkillDrawTickets();
                    yield rewardLine("스킬 뽑기권", Component.text("📖", NamedTextColor.LIGHT_PURPLE), amount, before, after, NamedTextColor.LIGHT_PURPLE);
                }
                case MONEY -> {
                    long before = pim.getMoney(player);
                    pim.addMoney(player, amount);
                    long after = pim.getMoney(player);
                    yield rewardLine("골드", Component.text("💰", NamedTextColor.YELLOW), amount, before, after, NamedTextColor.YELLOW);
                }
                case ABILITY_POINT -> {
                    long before = state.getAbilityPoints();
                    pim.addAbilityPoints(player, amount);
                    long after = state.getAbilityPoints();
                    yield rewardLine("어빌리티 포인트", Component.text("🥇", NamedTextColor.DARK_AQUA), amount, before, after, NamedTextColor.DARK_AQUA);
                }
                case NORMAL_CHEST -> {
                    long before = state.getTreasureNormalChests();
                    state.addTreasureNormalChests(amount);
                    plugin.getPlayerStateManager().getYmlManager().save(player, state);
                    long after = state.getTreasureNormalChests();
                    yield rewardLine("일반 보물상자", Component.text("▣", NamedTextColor.GOLD), amount, before, after, NamedTextColor.GOLD);
                }
                case ADVANCED_CHEST -> {
                    long before = state.getTreasureAdvancedChests();
                    state.addTreasureAdvancedChests(amount);
                    plugin.getPlayerStateManager().getYmlManager().save(player, state);
                    long after = state.getTreasureAdvancedChests();
                    yield rewardLine("고급 보물상자", Component.text("▣", NamedTextColor.LIGHT_PURPLE), amount, before, after, NamedTextColor.LIGHT_PURPLE);
                }
                case ENERGY -> {
                    long before = state.getEnergyPoints();
                    pim.addEnergyPoints(player, amount);
                    long after = state.getEnergyPoints();
                    yield rewardLine("에너지", Component.text("⚡", NamedTextColor.YELLOW), amount, before, after, NamedTextColor.GOLD);
                }
                case DEDICATED_RESOURCE -> {
                    long before = DedicatedEnhanceResource.get(state, resource);
                    pim.addDedicatedEnhanceResource(player, resource, amount);
                    long after = DedicatedEnhanceResource.get(state, resource);
                    yield resourceLine(resource, amount, before, after);
                }
            };
        }
    }
}
