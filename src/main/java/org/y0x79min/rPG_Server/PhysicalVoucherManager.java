package org.y0x79min.rPG_Server;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class PhysicalVoucherManager implements Listener, CommandExecutor, TabCompleter {

    private static final String COMMAND_NAME = "지급권";

    private final RPG_Server plugin;
    private final NamespacedKey voucherTypeKey;

    public PhysicalVoucherManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.voucherTypeKey = new NamespacedKey(plugin, "physical_voucher_type");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player admin)) {
            sender.sendMessage("§c플레이어 관리자만 사용할 수 있습니다.");
            return true;
        }
        if (!admin.isOp()) {
            admin.sendMessage("§c권한이 없습니다.");
            return true;
        }
        if (args.length != 1) {
            admin.sendMessage("§e사용법: /" + label + " <펫뽑|스뽑|에너지>");
            return true;
        }

        VoucherType type = VoucherType.from(args[0]);
        if (type == null) {
            admin.sendMessage("§c종류는 펫뽑, 스뽑, 에너지 중 하나여야 합니다.");
            return true;
        }

        ItemStack voucher = createVoucher(type);
        Map<Integer, ItemStack> leftovers = admin.getInventory().addItem(voucher);
        if (!leftovers.isEmpty()) {
            admin.sendMessage("§c인벤토리에 빈 공간이 없습니다.");
            return true;
        }

        admin.sendMessage("§7[§b지급권§7] " + type.colorCode + type.displayName
                + " 지급권 §f1개를 인벤토리에 넣었습니다.");
        admin.playSound(admin.getLocation(), Sound.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.8f, 1.35f);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return List.of();
    }

    @EventHandler
    public void onCommandList(PlayerCommandSendEvent event) {
        event.getCommands().removeIf(name -> name.equalsIgnoreCase(COMMAND_NAME)
                || name.toLowerCase(Locale.ROOT).endsWith(":" + COMMAND_NAME));
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVoucherSpawn(ItemSpawnEvent event) {
        VoucherType type = voucherType(event.getEntity().getItemStack());
        if (type != null) {
            applyGlow(event.getEntity(), type);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVoucherDrop(PlayerDropItemEvent event) {
        Item item = event.getItemDrop();
        VoucherType type = voucherType(item.getItemStack());
        if (type == null)
            return;
        item.setOwner(null);
        item.setPickupDelay(10);
        applyGlow(item, type);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onVoucherPickup(EntityPickupItemEvent event) {
        Item item = event.getItem();
        VoucherType type = voucherType(item.getItemStack());
        if (type == null)
            return;

        if (!(event.getEntity() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }

        int amount = Math.max(1, item.getItemStack().getAmount());
        PlayerInfoManager infoManager = plugin.getPlayerInfoManager();
        if (infoManager == null) {
            event.setCancelled(true);
            return;
        }

        long before = type.balance(infoManager, player);
        if (!type.add(infoManager, player, amount)) {
            event.setCancelled(true);
            player.sendMessage("§7[§b지급권§7] §c보상 적립에 실패했습니다.");
            return;
        }
        long after = type.balance(infoManager, player);

        event.setCancelled(true);
        removeGlow(item, type);
        item.remove();
        player.sendMessage("§7[§b지급권§7] " + type.colorCode + type.displayName + type.icon
                + " §f" + formatComma(amount) + "개를 획득했습니다."
                + " §7(보유량: §f" + formatComma(before) + type.icon
                + " §7→ §f§l" + formatComma(after) + type.icon
                + " §7| 변화량: §a+" + formatComma(amount) + type.icon + "§7)");
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.9f, 1.35f);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onVoucherDespawn(ItemDespawnEvent event) {
        VoucherType type = voucherType(event.getEntity().getItemStack());
        if (type != null) {
            removeGlow(event.getEntity(), type);
        }
    }

    private ItemStack createVoucher(VoucherType type) {
        ItemStack stack = new ItemStack(type.material, 1);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(Component.text(type.displayName + " 지급권 " + type.icon, type.textColor)
                .decorate(TextDecoration.BOLD)
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(
                Component.text("바닥에 던져 획득한 플레이어에게 즉시 지급됩니다.", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false)));
        if (type == VoucherType.ENERGY) {
            meta.setItemModel(NamespacedKey.minecraft("light"));
        }
        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(voucherTypeKey, PersistentDataType.STRING, type.id);
        stack.setItemMeta(meta);
        return stack;
    }

    private VoucherType voucherType(ItemStack stack) {
        if (stack == null || stack.getType().isAir())
            return null;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return null;
        String id = meta.getPersistentDataContainer().get(voucherTypeKey, PersistentDataType.STRING);
        return VoucherType.fromId(id);
    }

    private void applyGlow(Item item, VoucherType type) {
        if (item == null || type == null)
            return;
        item.setGlowing(true);
        for (Scoreboard scoreboard : currentScoreboards()) {
            Team team = scoreboard.getTeam(type.teamName);
            if (team == null) {
                team = scoreboard.registerNewTeam(type.teamName);
            }
            team.setColor(type.glowColor);
            team.addEntity(item);
        }
    }

    private void removeGlow(Item item, VoucherType type) {
        if (item == null || type == null)
            return;
        for (Scoreboard scoreboard : currentScoreboards()) {
            Team team = scoreboard.getTeam(type.teamName);
            if (team != null) {
                team.removeEntity(item);
            }
        }
    }

    private Set<Scoreboard> currentScoreboards() {
        Set<Scoreboard> scoreboards = new HashSet<>();
        scoreboards.add(Bukkit.getScoreboardManager().getMainScoreboard());
        for (Player player : Bukkit.getOnlinePlayers()) {
            scoreboards.add(player.getScoreboard());
        }
        return scoreboards;
    }

    private String formatComma(long value) {
        return String.format(Locale.US, "%,d", value);
    }

    private enum VoucherType {
        ENERGY("energy", "에너지", "⚡", "§e", Material.PAPER, NamedTextColor.YELLOW,
                ChatColor.YELLOW, "rpg_vch_energy"),
        SKILL("skill", "스킬뽑기권", "📖", "§d", Material.BOOK, NamedTextColor.LIGHT_PURPLE,
                ChatColor.LIGHT_PURPLE, "rpg_vch_skill"),
        PET("pet", "펫뽑기권", "🐤", "§9", Material.BONE, NamedTextColor.BLUE,
                ChatColor.BLUE, "rpg_vch_pet");

        private final String id;
        private final String displayName;
        private final String icon;
        private final String colorCode;
        private final Material material;
        private final NamedTextColor textColor;
        private final ChatColor glowColor;
        private final String teamName;

        VoucherType(String id, String displayName, String icon, String colorCode, Material material,
                NamedTextColor textColor, ChatColor glowColor, String teamName) {
            this.id = id;
            this.displayName = displayName;
            this.icon = icon;
            this.colorCode = colorCode;
            this.material = material;
            this.textColor = textColor;
            this.glowColor = glowColor;
            this.teamName = teamName;
        }

        private long balance(PlayerInfoManager infoManager, Player player) {
            return switch (this) {
                case ENERGY -> infoManager.getEnergyPoints(player);
                case SKILL -> infoManager.getSkillDrawTickets(player);
                case PET -> infoManager.getPetDrawTickets(player);
            };
        }

        private boolean add(PlayerInfoManager infoManager, Player player, int amount) {
            return switch (this) {
                case ENERGY -> infoManager.addEnergyPoints(player, amount);
                case SKILL -> infoManager.addSkillDrawTickets(player, amount);
                case PET -> infoManager.addPetDrawTickets(player, amount);
            };
        }

        private static VoucherType from(String raw) {
            if (raw == null)
                return null;
            return switch (raw.trim().toLowerCase(Locale.ROOT)) {
                case "에너지", "energy" -> ENERGY;
                case "스뽑", "스킬", "스킬뽑기권", "skill" -> SKILL;
                case "펫뽑", "펫", "펫뽑기권", "pet" -> PET;
                default -> null;
            };
        }

        private static VoucherType fromId(String id) {
            if (id == null)
                return null;
            for (VoucherType type : values()) {
                if (type.id.equals(id))
                    return type;
            }
            return null;
        }
    }
}
