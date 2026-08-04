package org.y0x79min.rPG_Server.mining;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;

import java.util.Collection;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

public class OreBonusListener implements Listener {

    private static final Set<Material> ORE_BLOCKS = Set.of(
            Material.COAL_ORE, Material.DEEPSLATE_COAL_ORE,
            Material.IRON_ORE, Material.DEEPSLATE_IRON_ORE,
            Material.COPPER_ORE, Material.DEEPSLATE_COPPER_ORE,
            Material.GOLD_ORE, Material.DEEPSLATE_GOLD_ORE,
            Material.DIAMOND_ORE, Material.DEEPSLATE_DIAMOND_ORE,
            Material.LAPIS_ORE, Material.DEEPSLATE_LAPIS_ORE,
            Material.REDSTONE_ORE, Material.DEEPSLATE_REDSTONE_ORE,
            Material.NETHER_GOLD_ORE,
            Material.ANCIENT_DEBRIS
    );

    // 바닐라 행운 인챈트가 서버의 추가 광물 스탯과 중첩되지 않도록 모든 블럭 드랍에서 행운 효과를 제거한다.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockDropItems(BlockDropItemEvent event) {
        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        if (tool == null || !tool.containsEnchantment(Enchantment.FORTUNE)) return;

        ItemStack noFortuneTool = tool.clone();
        noFortuneTool.removeEnchantment(Enchantment.FORTUNE);

        Collection<ItemStack> drops = event.getBlockState().getDrops(noFortuneTool, player);

        for (Item item : event.getItems()) {
            item.remove();
        }
        event.getItems().clear();

        Location dropLoc = event.getBlockState().getLocation().add(0.5, 0.5, 0.5);
        World world = dropLoc.getWorld();
        if (world == null) return;

        for (ItemStack drop : drops) {
            if (drop == null || drop.getType().isAir() || drop.getAmount() <= 0) continue;
            world.dropItemNaturally(dropLoc, drop);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOreBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        Material type = block.getType();
        if (!ORE_BLOCKS.contains(type)) return;

        Player player = event.getPlayer();
        ItemStack tool = player.getInventory().getItemInMainHand();
        boolean silkTouch = tool != null && tool.containsEnchantment(Enchantment.SILK_TOUCH);

        // 섬손이면 추가 효과 적용 안 함.
        // 고대 잔해도 섬손이면 그냥 기본 마인크래프트 동작 그대로 둠.
        if (silkTouch) return;

        // 고대 잔해는 섬손이 아닐 때만 원본 드랍을 네더라이트 파편으로 강제 변경
        if (type == Material.ANCIENT_DEBRIS) {
            handleAncientDebrisBreak(event, block, player);
            return;
        }

        PlayerState state = RPG_Server.getInstance().getPlayerStateManager().getState(player.getUniqueId());
        if (state == null) return;

        double chance = Math.max(0.0, state.getExtraOreChance());
        int maxExtra = Math.max(0, (int) Math.round(state.getExtraOreAmountRange()));
        if (chance <= 0.0 || maxExtra <= 0) return;

        if (ThreadLocalRandom.current().nextDouble(100.0) >= chance) return;

        int bonusAmount = ThreadLocalRandom.current().nextInt(1, maxExtra + 1);

        if (shouldKeepItemBonusDrop(type)) {
            if (!dropBonusOreItem(block, player, tool, bonusAmount)) return;
            spawnLuckyFloatingText(block.getLocation(), bonusAmount);
            return;
        }

        EnhanceInfo.Res resource = resourceForOre(type);
        if (resource == null) return;

        if (!grantLuckyDedicatedResource(player, state, resource, bonusAmount)) return;
        spawnLuckyFloatingText(block.getLocation(), bonusAmount);
    }

    private boolean dropBonusOreItem(Block block, Player player, ItemStack tool, int bonusAmount) {
        Collection<ItemStack> drops = block.getDrops(withoutFortune(tool), player);
        if (drops.isEmpty()) return false;

        ItemStack base = drops.iterator().next();
        if (base.getType().isAir()) return false;

        ItemStack bonusDrop = base.clone();
        bonusDrop.setAmount(bonusAmount);
        block.getWorld().dropItemNaturally(block.getLocation().add(0.5, 0.5, 0.5), bonusDrop);
        return true;
    }

    private boolean shouldKeepItemBonusDrop(Material type) {
        return type == Material.COAL_ORE
                || type == Material.DEEPSLATE_COAL_ORE
                || type == Material.LAPIS_ORE
                || type == Material.DEEPSLATE_LAPIS_ORE
                || type == Material.REDSTONE_ORE
                || type == Material.DEEPSLATE_REDSTONE_ORE
                || type == Material.NETHER_GOLD_ORE;
    }

    private ItemStack withoutFortune(ItemStack tool) {
        if (tool == null || !tool.containsEnchantment(Enchantment.FORTUNE)) return tool;

        ItemStack copy = tool.clone();
        copy.removeEnchantment(Enchantment.FORTUNE);
        return copy;
    }

    private void handleAncientDebrisBreak(BlockBreakEvent event, Block block, Player player) {
        event.setDropItems(false);

        World world = block.getWorld();
        Location dropLoc = block.getLocation().add(0.5, 0.5, 0.5);

        // 원본 드랍 1개를 네더라이트 파편으로 대체
        world.dropItemNaturally(dropLoc, new ItemStack(Material.NETHERITE_SCRAP, 1));

        PlayerState state = RPG_Server.getInstance().getPlayerStateManager().getState(player.getUniqueId());
        if (state == null) return;

        double chance = Math.max(0.0, state.getExtraOreChance());
        int maxExtra = Math.max(0, (int) Math.round(state.getExtraOreAmountRange()));
        if (chance <= 0.0 || maxExtra <= 0) return;

        if (ThreadLocalRandom.current().nextDouble(100.0) >= chance) return;

        int bonusAmount = ThreadLocalRandom.current().nextInt(1, maxExtra + 1);
        world.dropItemNaturally(dropLoc, new ItemStack(Material.NETHERITE_SCRAP, bonusAmount));

        spawnLuckyFloatingText(block.getLocation(), bonusAmount);
    }

    private EnhanceInfo.Res resourceForOre(Material ore) {
        return switch (ore) {
            case COPPER_ORE, DEEPSLATE_COPPER_ORE -> EnhanceInfo.Res.COPPER;
            case IRON_ORE, DEEPSLATE_IRON_ORE -> EnhanceInfo.Res.IRON;
            case GOLD_ORE, DEEPSLATE_GOLD_ORE -> EnhanceInfo.Res.GOLD;
            case DIAMOND_ORE, DEEPSLATE_DIAMOND_ORE -> EnhanceInfo.Res.DIAMOND;
            default -> null;
        };
    }

    private boolean grantLuckyDedicatedResource(Player player, PlayerState state, EnhanceInfo.Res resource, int amount) {
        int before = DedicatedEnhanceResource.get(state, resource);
        if (!RPG_Server.getInstance().getPlayerInfoManager().addDedicatedEnhanceResource(player, resource, amount)) {
            player.sendActionBar(Component.text("강화 전용 자원 보유 한도를 초과하여 획득하지 못했습니다.", NamedTextColor.RED));
            return false;
        }

        int after = DedicatedEnhanceResource.get(state, resource);
        player.sendActionBar(luckyResourceActionBar(resource, amount, before, after));
        return true;
    }

    private Component luckyResourceActionBar(EnhanceInfo.Res resource, int amount, int before, int after) {
        Component sprite = DedicatedEnhanceResource.sprite(resource).decoration(TextDecoration.BOLD, false);

        return luckyPrefix()
                .append(Component.text("강화 전용 자원 ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text("(", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                .append(sprite)
                .append(Component.text(") ", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                .append(Component.text(formatComma(amount), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(Component.text("개를 받았습니다. ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                .append(Component.text("(보유량: ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(before), NamedTextColor.WHITE))
                .append(sprite)
                .append(Component.text(" → ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(after), NamedTextColor.WHITE))
                .append(sprite)
                .append(Component.text(")", NamedTextColor.GRAY));
    }

    private Component luckyPrefix() {
        return Component.text("[", NamedTextColor.WHITE)
                .append(Component.text("추가 광물", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false));
    }

    private String formatComma(long value) {
        return String.format(Locale.KOREA, "%,d", value).replace(",", "¸");
    }

    private void spawnLuckyFloatingText(Location blockLoc, int bonusAmount) {
        World world = blockLoc.getWorld();
        if (world == null) return;

        Location spawnLoc = blockLoc.clone().add(0.5, 1.2, 0.5);
        TextDisplay td = (TextDisplay) world.spawnEntity(spawnLoc, EntityType.TEXT_DISPLAY);

        td.text(Component.text("§aLucky! §f§l+" + bonusAmount));
        td.setBillboard(Display.Billboard.CENTER);
        td.setShadowed(true);
        td.setSeeThrough(true);
        td.setAlignment(TextDisplay.TextAlignment.CENTER);
        td.setLineWidth(160);
        td.setTransformation(new org.bukkit.util.Transformation(
                new Vector3f(0, 0, 0), new Quaternionf(),
                new Vector3f(1f, 1f, 1f), new Quaternionf()
        ));

        new org.bukkit.scheduler.BukkitRunnable() {
            int lived = 0;

            @Override
            public void run() {
                if (!td.isValid()) {
                    cancel();
                    return;
                }

                td.teleport(td.getLocation().add(0.0, 0.03, 0.0));
                lived++;
                if (lived >= 20) {
                    td.remove();
                    cancel();
                }
            }
        }.runTaskTimer(RPG_Server.getInstance(), 0L, 1L);
    }
}
