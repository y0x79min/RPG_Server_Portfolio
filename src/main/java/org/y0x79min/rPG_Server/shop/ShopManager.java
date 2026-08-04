// ShopManager.java
package org.y0x79min.rPG_Server.shop;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.command.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.Merchant;
import org.bukkit.inventory.MerchantRecipe;
import org.bukkit.plugin.Plugin;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoBootstrap;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.lang.reflect.Method;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class ShopManager implements Listener, CommandExecutor, TabCompleter {
    private static final String ADMIN_PERMISSION = "rpg.admin.shop";

    private final Plugin plugin;
    private final PlayerInfoManager playerInfoManager;
    private final PlayerInfoBootstrap playerInfoBootstrap;

    private final MoneyItemUtil moneyUtil;
    private final ShopYml shopYml;

    // 상점 세션(플레이어별): 판매 결과 돈 자동 환전 + 구매용 가짜 골드 입력 관리
    private final Map<UUID, ShopSession> shopSessions = new ConcurrentHashMap<>();

    // OP가 /상점 npc 설정 <상점> 친 뒤, 다음 우클릭 엔티티를 등록하기 위한 대기 상태
    private final Map<UUID, String> npcBindWaiting = new ConcurrentHashMap<>();

    public ShopManager(Plugin plugin, PlayerInfoBootstrap playerInfoBootstrap) {
        this.plugin = plugin;
        this.playerInfoBootstrap = playerInfoBootstrap;
        this.playerInfoManager = playerInfoBootstrap.getManager();
        this.moneyUtil = new MoneyItemUtil(plugin);
        this.shopYml = new ShopYml(plugin);

        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    public void shutdown() {
        shopSessions.clear();
        npcBindWaiting.clear();
    }

    // =========================================================
    // 판매상점(주민상점) 열기
    // =========================================================
    public void openSellShop(Player p, String shopName, long seed) {
        Map<Integer, ShopYml.Trade> trades = shopYml.loadShop(shopName);

        // 결과가 MONEY면 판매, 조건1이 MONEY고 결과가 ITEM이면 구매.
        List<Integer> sellKeys = new ArrayList<>();
        List<Integer> buyKeys = new ArrayList<>();
        Map<Integer, ShopYml.Trade> sellTrades = new HashMap<>();
        Map<Integer, ShopYml.Trade> buyTrades = new HashMap<>();
        for (var e : trades.entrySet()) {
            ShopYml.Trade t = e.getValue();
            if (t != null && t.result != null && t.result.kind == ShopYml.Spec.Kind.MONEY) {
                sellTrades.put(e.getKey(), t);
                sellKeys.add(e.getKey());
            } else if (t != null
                    && t.cond1 != null && t.cond1.kind == ShopYml.Spec.Kind.MONEY
                    && t.result != null && t.result.kind == ShopYml.Spec.Kind.ITEM
                    && t.result.item != null) {
                buyTrades.put(e.getKey(), t);
                buyKeys.add(e.getKey());
            }
        }
        if (sellKeys.isEmpty() && buyKeys.isEmpty()) {
            p.sendMessage(ChatColor.RED + "상점 데이터가 없습니다: " + shopName);
            return;
        }
        Collections.sort(sellKeys);
        Collections.sort(buyKeys);

        // 세션 생성(결과 돈 자동 환전 + 구매용 가짜 골드 태그용)
        UUID sessionId = UUID.randomUUID();
        ShopSession session = new ShopSession(shopName, seed, sessionId);

        // 특가 1개(시드가 0이면 없음)
        int specialIdx = -1;
        int specialPct = 0;
        if (seed != 0 && !sellKeys.isEmpty()) {
            Random r = new Random(seed ^ (long) shopName.hashCode() * 31L);
            specialIdx = sellKeys.get(r.nextInt(sellKeys.size()));
            specialPct = 10 + r.nextInt(21); // 10~30
        }

        Merchant merchant = Bukkit.createMerchant(Component.text("상점: " + shopName));
        List<MerchantRecipe> recipes = new ArrayList<>();

        for (int idx : sellKeys) {
            ShopYml.Trade t = sellTrades.get(idx);

            ItemStack c1 = (t.cond1 != null && t.cond1.kind == ShopYml.Spec.Kind.ITEM && t.cond1.item != null)
                    ? t.cond1.item.clone()
                    : null;
            ItemStack c2 = (t.cond2 != null && t.cond2.kind == ShopYml.Spec.Kind.ITEM && t.cond2.item != null)
                    ? t.cond2.item.clone()
                    : null;

            if (c1 == null)
                continue;

            long originalPrice = t.result.money;
            int outAmount = Math.max(1, t.result.amount);

            ItemStack result;
            if (idx == specialIdx) {
                long specialPrice = ceilPercentUp(originalPrice, specialPct);
                result = moneyUtil.makeMagmaSpecialMoneyShop(specialPrice, outAmount, specialPct, originalPrice,
                        sessionId);
            } else {
                result = moneyUtil.makeSlimeMoneyShop(originalPrice, outAmount, sessionId);
            }

            MerchantRecipe recipe = new MerchantRecipe(result, Integer.MAX_VALUE);
            recipe.setExperienceReward(false);
            recipe.setVillagerExperience(0);
            recipe.setPriceMultiplier(0f);

            List<ItemStack> ing = new ArrayList<>();
            ing.add(c1);
            if (c2 != null && !c2.getType().isAir())
                ing.add(c2);
            recipe.setIngredients(ing);

            recipes.add(recipe);
        }

        for (int idx : buyKeys) {
            ShopYml.Trade t = buyTrades.get(idx);
            ItemStack result = t.result.item.clone();
            ItemStack moneyInput = moneyUtil.makeSlimeMoneyShopInput(t.cond1.money, t.cond1.amount, sessionId);

            MerchantRecipe recipe = new MerchantRecipe(result, Integer.MAX_VALUE);
            recipe.setExperienceReward(false);
            recipe.setVillagerExperience(0);
            recipe.setPriceMultiplier(0f);

            List<ItemStack> ing = new ArrayList<>();
            ing.add(moneyInput);
            if (t.cond2 != null && t.cond2.kind == ShopYml.Spec.Kind.ITEM && t.cond2.item != null
                    && !t.cond2.item.getType().isAir()) {
                ing.add(t.cond2.item.clone());
            }
            recipe.setIngredients(ing);

            session.buyTradesByRecipeIndex.put(recipes.size(), t);
            recipes.add(recipe);
        }

        merchant.setRecipes(recipes);
        p.openMerchant(merchant, true);
        shopSessions.put(p.getUniqueId(), session);
        Bukkit.getScheduler().runTask(plugin, () -> refreshBuyInputMoney(p));
    }

    private void openNpcShop(Player player, String shopName) {
        Map<Integer, ShopYml.Trade> trades = shopYml.loadShop(shopName);
        if (isPureDialogSellShop(trades)) {
            openDialogSellShop(player, shopName, 0L);
            return;
        }
        openSellShop(player, shopName, 0L);
    }

    private boolean isPureDialogSellShop(Map<Integer, ShopYml.Trade> trades) {
        if (trades == null || trades.isEmpty())
            return false;

        for (ShopYml.Trade trade : trades.values()) {
            if (trade == null
                    || trade.cond1 == null
                    || trade.cond1.kind != ShopYml.Spec.Kind.ITEM
                    || trade.cond1.item == null
                    || trade.cond1.item.getType().isAir()
                    || trade.result == null
                    || trade.result.kind != ShopYml.Spec.Kind.MONEY) {
                return false;
            }
            if (trade.cond2 != null && trade.cond2.kind == ShopYml.Spec.Kind.MONEY) {
                return false;
            }
        }
        return true;
    }

    private void openDialogSellShop(Player player, String shopName, long seed) {
        if (player == null || !player.isOnline())
            return;

        Map<Integer, ShopYml.Trade> trades = shopYml.loadShop(shopName);
        if (!isPureDialogSellShop(trades)) {
            openSellShop(player, shopName, seed);
            return;
        }

        List<Integer> keys = sortedTradeKeys(trades);
        SalePricing pricing = salePricing(shopName, seed, keys);
        List<DialogBody> body = new ArrayList<>();
        List<ActionButton> buttons = new ArrayList<>();

        body.add(DialogBody.plainMessage(
                legacy("§b§l" + shopName + "\n§7판매할 항목의 판매 버튼을 클릭하세요."),
                500));

        boolean hasListings = false;
        ItemStack[] contents = player.getInventory().getStorageContents();
        for (int tradeIndex : keys) {
            ShopYml.Trade trade = trades.get(tradeIndex);
            long unitGold = saleTransactionGold(trade, tradeIndex, pricing);
            if (unitGold <= 0)
                continue;

            hasListings = true;
            int transactions = maxSellTransactions(contents, trade);
            int ownedItems = ownedTradeInputCount(contents, trade);
            int inputItems = tradeInputItemCount(trade);
            Component itemName = tradeInputDescription(trade);
            Component itemHover = itemName
                    .append(Component.newline())
                    .append(legacy("§7판매가: §6" + formatComma(unitGold) + "💰"))
                    .append(Component.newline())
                    .append(legacy("§7보유: §e" + ownedItems + "개"));
            buttons.add(makeDisabledDialogButton(
                    itemName.append(legacy(" §7(보유 §e" + ownedItems + "개§7)")),
                    itemHover,
                    180));
            buttons.add(makeDisabledDialogButton(
                    legacy("§6" + formatComma(unitGold) + "💰"),
                    itemHover,
                    90));

            if (transactions <= 0) {
                buttons.add(makeDisabledDialogButton(
                        Component.text("미보유", NamedTextColor.GRAY).decorate(TextDecoration.BOLD),
                        itemHover,
                        90));
                buttons.add(makeDisabledDialogButton(Component.text(" "), Component.empty(), 90));
            } else {
                buttons.add(makeDialogSellButton(
                        inputItems + "개 판매",
                        itemName,
                        inputItems,
                        unitGold,
                        p -> sellDialogTrade(p, shopName, seed, tradeIndex, 1)));

                if (transactions > 1) {
                    int sellItems = safeMultiplyToInt(inputItems, transactions);
                    buttons.add(makeDialogSellButton(
                            sellItems + "개 판매",
                            itemName,
                            sellItems,
                            safeMultiply(unitGold, transactions),
                            p -> sellDialogTrade(p, shopName, seed, tradeIndex, transactions)));
                } else {
                    buttons.add(makeDisabledDialogButton(Component.text(" "), Component.empty(), 90));
                }
            }
        }

        final boolean dialogHasListings = hasListings;
        if (dialogHasListings) {
            // 판매 목록 바로 아래에 한 개짜리 행으로 표시됩니다.
            buttons.add(makeDialogSellAllButton(shopName, seed));
            body.add(DialogBody.plainMessage(Component.empty(), 500));
        } else {
            body.add(DialogBody.plainMessage(legacy("§c판매 가능한 아이템이 없습니다."), 500));
        }

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .tooltip(Component.text("상점을 닫습니다.", NamedTextColor.GRAY))
                .action(null)
                .width(100)
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(shopName, NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .build())
                .type(dialogHasListings ? DialogType.multiAction(buttons, close, 4) : DialogType.notice(close)));
        player.showDialog(dialog);
    }

    private ActionButton makeDisabledDialogButton(Component label, Component tooltip, int width) {
        ActionButton.Builder builder = ActionButton.builder(label)
                .width(width)
                .action(null);
        if (tooltip != null && !tooltip.equals(Component.empty())) {
            builder.tooltip(tooltip);
        }
        return builder.build();
    }

    private ActionButton makeDialogSellButton(String label, Component itemName, int itemAmount,
            long totalGold, DialogShopSellAction action) {
        return ActionButton.builder(Component.text(label, NamedTextColor.GREEN)
                .decorate(TextDecoration.BOLD))
                .tooltip(itemName.append(legacy("§f을(를) §b" + itemAmount + "개§f 팔아 §6골드 "
                        + formatComma(totalGold) + "💰§f를 획득합니다.")))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player player))
                        return;
                    audience.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> action.sell(player));
                })))
                .build();
    }

    private ActionButton makeDialogSellAllButton(String shopName, long seed) {
        return ActionButton.builder(
                Component.text("판매 가능한 아이템 모두 판매", NamedTextColor.GREEN)
                        .decorate(TextDecoration.BOLD))
                .tooltip(legacy("§f판매 가능한 모든 아이템을 한 번에 판매합니다."))
                .width(220)
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player player))
                        return;
                    audience.closeDialog();
                    Bukkit.getScheduler().runTask(plugin,
                            () -> openDialogSellAllConfirm(player, shopName, seed));
                })))
                .build();
    }

    private void openDialogSellAllConfirm(Player player, String shopName, long seed) {
        List<DialogSaleEntry> entries = collectDialogBulkSaleEntries(player, shopName, seed);
        long totalGold = entries.stream()
                .mapToLong(DialogSaleEntry::totalGold)
                .reduce(0L, ShopManager::safeAdd);

        if (entries.isEmpty() || totalGold <= 0L) {
            player.sendMessage("§c[" + shopName + "] 판매 가능한 아이템이 없습니다.");
            reopenDialogSellShopNextTick(player, shopName, seed);
            return;
        }

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(legacy("§b§l전체 판매 확인"), 500));
        Component saleList = Component.empty();
        for (DialogSaleEntry entry : entries) {
            saleList = saleList
                    .append(Component.text("- ", NamedTextColor.WHITE))
                    .append(entry.itemName())
                    .append(legacy(" §7x§e" + entry.itemAmount() + "개 §7: §6"
                            + formatComma(entry.totalGold()) + "💰"))
                    .append(Component.newline());
        }
        body.add(DialogBody.plainMessage(saleList, 500));
        body.add(DialogBody.plainMessage(
                legacy("\n§f위 목록을 §6골드 " + formatComma(totalGold) + "💰§f에 모두 파시겠습니까?"),
                500));

        ActionButton sell = ActionButton.builder(Component.text("판매한다", NamedTextColor.GREEN)
                .decorate(TextDecoration.BOLD))
                .width(100)
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player p))
                        return;
                    audience.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> sellAllDialogItems(p, shopName, seed));
                })))
                .build();

        ActionButton cancel = ActionButton.builder(Component.text("취소한다", NamedTextColor.GRAY))
                .width(100)
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player p))
                        return;
                    audience.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> openDialogSellShop(p, shopName, seed));
                })))
                .build();

        Dialog dialog = Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("전체 판매 확인", NamedTextColor.AQUA)
                        .decorate(TextDecoration.BOLD))
                        .pause(false)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .build())
                .type(DialogType.confirmation(sell, cancel)));
        player.showDialog(dialog);
    }

    private void sellDialogTrade(Player player, String shopName, long seed, int tradeIndex,
            int requestedTransactions) {
        Map<Integer, ShopYml.Trade> trades = shopYml.loadShop(shopName);
        ShopYml.Trade trade = trades.get(tradeIndex);
        if (!isPureDialogSellShop(trades) || trade == null) {
            player.sendMessage("§c[" + shopName + "] 상점 정보가 변경되었습니다.");
            return;
        }

        int available = maxSellTransactions(player.getInventory().getStorageContents(), trade);
        int transactions = Math.min(Math.max(0, requestedTransactions), available);
        ItemStack[] contents = player.getInventory().getStorageContents();
        if (transactions <= 0 || !removeTradeInputs(contents, trade, transactions)) {
            player.sendMessage("§c[" + shopName + "] 판매할 아이템이 부족합니다.");
            reopenDialogSellShopNextTick(player, shopName, seed);
            return;
        }
        player.getInventory().setStorageContents(contents);

        SalePricing pricing = salePricing(shopName, seed, sortedTradeKeys(trades));
        long totalGold = safeMultiply(saleTransactionGold(trade, tradeIndex, pricing), transactions);
        giveDialogShopGold(player, shopName, totalGold);
        player.updateInventory();
        reopenDialogSellShopNextTick(player, shopName, seed);
    }

    private void sellAllDialogItems(Player player, String shopName, long seed) {
        List<DialogSaleEntry> entries = collectDialogBulkSaleEntries(player, shopName, seed);
        if (entries.isEmpty()) {
            player.sendMessage("§c[" + shopName + "] 판매 가능한 아이템이 없습니다.");
            reopenDialogSellShopNextTick(player, shopName, seed);
            return;
        }

        Map<Integer, ShopYml.Trade> trades = shopYml.loadShop(shopName);
        ItemStack[] contents = player.getInventory().getStorageContents();
        long totalGold = 0L;
        for (DialogSaleEntry entry : entries) {
            ShopYml.Trade trade = trades.get(entry.tradeIndex());
            if (trade == null)
                continue;
            if (removeTradeInputs(contents, trade, entry.transactions())) {
                totalGold = safeAdd(totalGold, entry.totalGold());
            }
        }

        if (totalGold <= 0L) {
            player.sendMessage("§c[" + shopName + "] 판매 가능한 아이템이 없습니다.");
            reopenDialogSellShopNextTick(player, shopName, seed);
            return;
        }

        player.getInventory().setStorageContents(contents);
        giveDialogShopGold(player, shopName, totalGold);
        player.updateInventory();
    }

    private List<DialogSaleEntry> collectDialogBulkSaleEntries(Player player, String shopName, long seed) {
        Map<Integer, ShopYml.Trade> trades = shopYml.loadShop(shopName);
        if (!isPureDialogSellShop(trades))
            return Collections.emptyList();

        List<Integer> keys = sortedTradeKeys(trades);
        SalePricing pricing = salePricing(shopName, seed, keys);
        ItemStack[] simulated = cloneContents(player.getInventory().getStorageContents());
        List<DialogSaleEntry> entries = new ArrayList<>();

        for (int tradeIndex : keys) {
            ShopYml.Trade trade = trades.get(tradeIndex);
            int transactions = maxSellTransactions(simulated, trade);
            long unitGold = saleTransactionGold(trade, tradeIndex, pricing);
            if (transactions <= 0 || unitGold <= 0L)
                continue;
            if (!removeTradeInputs(simulated, trade, transactions))
                continue;
            entries.add(new DialogSaleEntry(
                    tradeIndex,
                    tradeInputDescription(trade),
                    transactions,
                    safeMultiplyToInt(tradeInputItemCount(trade), transactions),
                    safeMultiply(unitGold, transactions)));
        }
        return entries;
    }

    private int maxSellTransactions(ItemStack[] contents, ShopYml.Trade trade) {
        List<RequiredItem> requirements = tradeRequirements(trade);
        if (requirements.isEmpty())
            return 0;
        int max = Integer.MAX_VALUE;
        for (RequiredItem requirement : requirements) {
            int owned = countSimilar(contents, requirement.item());
            max = Math.min(max, owned / requirement.amount());
        }
        return Math.max(0, max == Integer.MAX_VALUE ? 0 : max);
    }

    private int ownedTradeInputCount(ItemStack[] contents, ShopYml.Trade trade) {
        int owned = 0;
        for (RequiredItem requirement : tradeRequirements(trade)) {
            int count = countSimilar(contents, requirement.item());
            owned = count > Integer.MAX_VALUE - owned ? Integer.MAX_VALUE : owned + count;
        }
        return owned;
    }

    private int tradeInputItemCount(ShopYml.Trade trade) {
        int amount = 0;
        for (RequiredItem requirement : tradeRequirements(trade)) {
            amount = requirement.amount() > Integer.MAX_VALUE - amount
                    ? Integer.MAX_VALUE
                    : amount + requirement.amount();
        }
        return Math.max(1, amount);
    }

    private boolean removeTradeInputs(ItemStack[] contents, ShopYml.Trade trade, int transactions) {
        if (contents == null || transactions <= 0)
            return false;
        List<RequiredItem> requirements = tradeRequirements(trade);
        for (RequiredItem requirement : requirements) {
            long needed = (long) requirement.amount() * transactions;
            if (needed > Integer.MAX_VALUE || countSimilar(contents, requirement.item()) < needed)
                return false;
        }
        for (RequiredItem requirement : requirements) {
            int left = requirement.amount() * transactions;
            for (int slot = 0; slot < contents.length && left > 0; slot++) {
                ItemStack current = contents[slot];
                if (current == null || !current.isSimilar(requirement.item()))
                    continue;
                int take = Math.min(left, current.getAmount());
                left -= take;
                int remain = current.getAmount() - take;
                if (remain <= 0) {
                    contents[slot] = null;
                } else {
                    current.setAmount(remain);
                }
            }
        }
        return true;
    }

    private List<RequiredItem> tradeRequirements(ShopYml.Trade trade) {
        List<RequiredItem> requirements = new ArrayList<>();
        addRequirement(requirements, trade == null ? null : trade.cond1);
        addRequirement(requirements, trade == null ? null : trade.cond2);
        return requirements;
    }

    private void addRequirement(List<RequiredItem> requirements, ShopYml.Spec spec) {
        if (spec == null || spec.kind != ShopYml.Spec.Kind.ITEM || spec.item == null || spec.item.getType().isAir())
            return;
        ItemStack one = spec.item.clone();
        int amount = Math.max(1, one.getAmount());
        one.setAmount(1);
        for (int i = 0; i < requirements.size(); i++) {
            RequiredItem current = requirements.get(i);
            if (current.item().isSimilar(one)) {
                requirements.set(i, new RequiredItem(one, current.amount() + amount));
                return;
            }
        }
        requirements.add(new RequiredItem(one, amount));
    }

    private int countSimilar(ItemStack[] contents, ItemStack target) {
        if (contents == null || target == null)
            return 0;
        int count = 0;
        for (ItemStack item : contents) {
            if (item != null && item.isSimilar(target)) {
                count = Math.min(Integer.MAX_VALUE, count + item.getAmount());
            }
        }
        return count;
    }

    private ItemStack[] cloneContents(ItemStack[] contents) {
        ItemStack[] copy = new ItemStack[contents == null ? 0 : contents.length];
        for (int i = 0; i < copy.length; i++) {
            copy[i] = contents[i] == null ? null : contents[i].clone();
        }
        return copy;
    }

    private Component tradeInputDescription(ShopYml.Trade trade) {
        List<RequiredItem> requirements = tradeRequirements(trade);
        Component out = Component.empty();
        for (int i = 0; i < requirements.size(); i++) {
            RequiredItem requirement = requirements.get(i);
            if (i > 0)
                out = out.append(Component.text(" + ", NamedTextColor.GRAY));
            out = out.append(itemSprite(requirement.item()))
                    .append(Component.space())
                    .append(itemDisplayName(requirement.item()))
                    .append(Component.text(" x" + requirement.amount(), NamedTextColor.YELLOW));
        }
        return out;
    }

    private Component itemSprite(ItemStack item) {
        if (item == null || item.getType().isAir()) {
            return Component.empty();
        }
        return Component.object(ObjectContents.sprite(
                Key.key("minecraft", "items"),
                Key.key("minecraft", "item/" + item.getType().name().toLowerCase(Locale.ROOT))))
                .color(NamedTextColor.WHITE);
    }

    private Component itemDisplayName(ItemStack item) {
        if (item == null)
            return Component.text("알 수 없는 아이템", NamedTextColor.WHITE);
        if (item.hasItemMeta() && item.getItemMeta().displayName() != null)
            return item.getItemMeta().displayName();
        return Component.translatable(item.getType().translationKey()).color(NamedTextColor.WHITE);
    }

    private long saleTransactionGold(ShopYml.Trade trade, int tradeIndex, SalePricing pricing) {
        if (trade == null || trade.result == null || trade.result.kind != ShopYml.Spec.Kind.MONEY)
            return 0L;
        long unit = Math.max(0L, trade.result.money);
        if (pricing != null && tradeIndex == pricing.specialTradeIndex()) {
            unit = ceilPercentUp(unit, pricing.specialPercent());
        }
        return safeMultiply(unit, Math.max(1, trade.result.amount));
    }

    private SalePricing salePricing(String shopName, long seed, List<Integer> sellKeys) {
        if (seed == 0L || sellKeys == null || sellKeys.isEmpty())
            return new SalePricing(-1, 0);
        Random random = new Random(seed ^ (long) shopName.hashCode() * 31L);
        return new SalePricing(sellKeys.get(random.nextInt(sellKeys.size())), 10 + random.nextInt(21));
    }

    private List<Integer> sortedTradeKeys(Map<Integer, ShopYml.Trade> trades) {
        List<Integer> keys = new ArrayList<>(trades.keySet());
        Collections.sort(keys);
        return keys;
    }

    private void giveDialogShopGold(Player player, String shopName, long amount) {
        if (amount <= 0L)
            return;
        long before = playerInfoManager.getMoney(player);
        playerInfoManager.addMoney(player, amount);
        long after = playerInfoManager.getMoney(player);
        player.sendMessage("§a[" + shopName + "] §6골드 " + formatComma(amount) + "💰§f를 획득했습니다. "
                + "§7(보유량: §f" + formatComma(before) + "💰 §7→ §f" + formatComma(after) + "💰§7)");
        player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
    }

    private void reopenDialogSellShopNextTick(Player player, String shopName, long seed) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline())
                openDialogSellShop(player, shopName, seed);
        });
    }

    private static long safeMultiply(long left, long right) {
        if (left <= 0L || right <= 0L)
            return 0L;
        if (left > Long.MAX_VALUE / right)
            return Long.MAX_VALUE;
        return left * right;
    }

    private static long safeAdd(long left, long right) {
        if (right > 0L && left > Long.MAX_VALUE - right)
            return Long.MAX_VALUE;
        return left + right;
    }

    private static int safeMultiplyToInt(int left, int right) {
        long result = (long) left * (long) right;
        return result > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) Math.max(0L, result);
    }

    private String formatComma(long value) {
        return String.format(Locale.KOREA, "%,d", value);
    }

    private Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }

    @FunctionalInterface
    private interface DialogShopSellAction {
        void sell(Player player);
    }

    private record SalePricing(int specialTradeIndex, int specialPercent) {
    }

    private record RequiredItem(ItemStack item, int amount) {
    }

    private record DialogSaleEntry(int tradeIndex, Component itemName, int transactions, int itemAmount,
            long totalGold) {
    }

    private long ceilPercentUp(long base, int pct) {
        if (base <= 0)
            return 0;
        long mul = 100L + pct;
        return (base * mul + 99L) / 100L; // 올림
    }

    // =========================================================
    // 명령어
    // =========================================================
    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player p)) {
            sender.sendMessage("플레이어만 사용 가능합니다.");
            return true;
        }
        if (!p.isOp() && !p.hasPermission(ADMIN_PERMISSION)) {
            p.sendMessage(ChatColor.RED + "권한이 없습니다.");
            return true;
        }

        if (args.length == 0) {
            help(p);
            return true;
        }

        String sub = args[0];

        if (sub.equalsIgnoreCase("돈") || sub.equalsIgnoreCase("골드")) {
            if (args.length < 2) {
                p.sendMessage(ChatColor.YELLOW + "/상점 골드 <가격>");
                return true;
            }
            long price;
            try {
                price = Long.parseLong(args[1]);
            } catch (NumberFormatException e) {
                p.sendMessage(ChatColor.RED + "가격은 숫자만 가능합니다.");
                return true;
            }
            if (price < 0)
                price = 0;

            ItemStack money = moneyUtil.makeSlimeMoney(price, 1);
            p.getInventory().addItem(money);
            return true;
        }

        if (sub.equalsIgnoreCase("설정")) {
            if (args.length < 2) {
                p.sendMessage(ChatColor.YELLOW + "/상점 설정 <상점이름>");
                return true;
            }
            String shopName = args[1];
            openEditor(p, shopName);
            return true;
        }

        if (sub.equalsIgnoreCase("열기")) {
            if (args.length < 2) {
                p.sendMessage(ChatColor.YELLOW + "/상점 열기 <상점이름>");
                return true;
            }
            String shopName = args[1];
            if (!shopYml.hasShop(shopName)) {
                p.sendMessage(ChatColor.RED + "존재하지 않는 상점입니다: " + shopName);
                return true;
            }
            long seed = new Random().nextLong(); // 테스트용 랜덤 시드
            openSellShop(p, shopName, seed);
            return true;
        }

        // /상점 npc 설정 <상점이름>
        // /상점 npc 제거 <id>
        if (sub.equalsIgnoreCase("npc")) {
            if (args.length < 2) {
                p.sendMessage(ChatColor.YELLOW + "/상점 npc 설정 <상점이름>");
                p.sendMessage(ChatColor.YELLOW + "/상점 npc 제거 <id>");
                return true;
            }

            String sub2 = args[1];

            if (sub2.equalsIgnoreCase("설정")) {
                if (args.length < 3) {
                    p.sendMessage(ChatColor.YELLOW + "/상점 npc 설정 <상점이름>");
                    return true;
                }
                String shopName = args[2];
                if (!shopYml.hasShop(shopName)) {
                    p.sendMessage(ChatColor.RED + "존재하지 않는 상점입니다: " + shopName);
                    return true;
                }

                npcBindWaiting.put(p.getUniqueId(), shopName);
                p.sendMessage(ChatColor.GREEN + "이제 등록할 NPC를 우클릭하세요. (상점: " + shopName + ")");
                return true;
            }

            if (sub2.equalsIgnoreCase("제거")) {
                if (args.length < 3) {
                    p.sendMessage(ChatColor.YELLOW + "/상점 npc 제거 <id>");
                    return true;
                }
                int id;
                try {
                    id = Integer.parseInt(args[2]);
                } catch (NumberFormatException e) {
                    p.sendMessage(ChatColor.RED + "id는 숫자만 가능합니다.");
                    return true;
                }

                boolean ok = shopYml.removeNpc(id);
                if (!ok) {
                    p.sendMessage(ChatColor.RED + "해당 id가 없습니다: " + id);
                    return true;
                }
                p.sendMessage(ChatColor.YELLOW + "NPC 바인딩 제거 완료: id " + id);
                return true;
            }

            p.sendMessage(ChatColor.YELLOW + "/상점 npc 설정 <상점이름>");
            p.sendMessage(ChatColor.YELLOW + "/상점 npc 제거 <id>");
            return true;
        }

        help(p);
        return true;
    }

    private void help(Player p) {
        p.sendMessage(ChatColor.YELLOW + "/상점 골드 <가격>");
        p.sendMessage(ChatColor.YELLOW + "/상점 설정 <상점이름>");
        p.sendMessage(ChatColor.YELLOW + "/상점 열기 <상점이름>");
        p.sendMessage(ChatColor.YELLOW + "/상점 npc 설정 <상점이름>");
        p.sendMessage(ChatColor.YELLOW + "/상점 npc 제거 <id>");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String alias, String[] args) {
        if (!sender.isOp() && !sender.hasPermission(ADMIN_PERMISSION))
            return Collections.emptyList();

        if (args.length == 1)
            return Arrays.asList("골드", "설정", "열기", "npc");

        if (args.length == 2) {
            if (args[0].equalsIgnoreCase("설정") || args[0].equalsIgnoreCase("열기")) {
                return new ArrayList<>(shopYml.getShopNames());
            }
            if (args[0].equalsIgnoreCase("npc")) {
                return Arrays.asList("설정", "제거");
            }
        }

        if (args.length == 3 && args[0].equalsIgnoreCase("npc")) {
            if (args[1].equalsIgnoreCase("설정")) {
                return new ArrayList<>(shopYml.getShopNames());
            }
            if (args[1].equalsIgnoreCase("제거")) {
                List<String> out = new ArrayList<>();
                for (int id : shopYml.getNpcIds())
                    out.add(String.valueOf(id));
                return out;
            }
        }

        return Collections.emptyList();
    }

    // =========================================================
    // NPC 우클릭 처리
    // - OP가 대기중이면: 그 엔티티를 id로 등록 + yml 저장 + id 메시지
    // - 일반 유저면: 등록된 엔티티면 상점 오픈(seed=0)
    // =========================================================
    @EventHandler
    public void onNpcRightClick(PlayerInteractEntityEvent e) {
        if (e.getHand() != org.bukkit.inventory.EquipmentSlot.HAND)
            return; // 중복 이벤트 방지
        Player p = e.getPlayer();
        Entity clicked = e.getRightClicked();

        String waitShop = npcBindWaiting.get(p.getUniqueId());
        if (waitShop != null) {

            e.setCancelled(true);

            // 바인딩 등록
            String name = (clicked.customName() != null) ? Component.text().content("").build().toString() : null;
            // 위 line은 의미 없음(Adventure Component), 아래에서 Bukkit 이름 처리
            String entityName = (clicked.getCustomName() != null && !clicked.getCustomName().isEmpty())
                    ? clicked.getCustomName()
                    : clicked.getName();

            int id = shopYml.registerNpc(clicked.getUniqueId(), entityName, waitShop);
            npcBindWaiting.remove(p.getUniqueId());

            p.sendMessage(ChatColor.GREEN + "NPC 등록 완료: id " + id + " (이름: " + entityName + ", 상점: " + waitShop + ")");
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1f, 1.2f);
            return;
        }

        // 일반 유저/OP 모두: 등록된 NPC면 상점 열기
        String entityName = (clicked.getCustomName() != null && !clicked.getCustomName().isEmpty())
                ? clicked.getCustomName()
                : clicked.getName();

        ShopYml.NpcBinding bind = shopYml.findNpc(clicked.getUniqueId(), entityName);
        if (bind == null)
            return;

        // 기본 상호작용 막고 상점 열기

        e.setCancelled(true);
        p.clearActiveItem();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline())
                return;
            p.clearActiveItem();
        });
        if (bind.shopName == null || bind.shopName.isEmpty() || !shopYml.hasShop(bind.shopName)) {
            if (p.isOp())
                p.sendMessage(ChatColor.RED + "NPC에 등록된 상점이 없거나 삭제됨: id " + bind.id);
            return;
        }

        openNpcShop(p, bind.shopName);
    }

    // =========================================================
    // 설정 GUI(상자 6줄) : 닫을 때만 저장
    // =========================================================
    private void openEditor(Player p, String shopName) {
        EditorHolder holder = new EditorHolder(shopName);
        Inventory inv = Bukkit.createInventory(holder, 54, Component.text("상점 설정: " + shopName));

        Map<Integer, ShopYml.Trade> trades = shopYml.loadShop(shopName);
        for (int idx : trades.keySet()) {
            ShopYml.Trade t = trades.get(idx);
            SlotTriple st = SlotTriple.ofTradeIndex(idx);

            inv.setItem(st.cond1Slot, specToEditorItem(t.cond1));
            inv.setItem(st.cond2Slot, specToEditorItem(t.cond2));
            inv.setItem(st.resultSlot, specToEditorItem(t.result));
        }

        p.openInventory(inv);
    }

    private ItemStack specToEditorItem(ShopYml.Spec spec) {
        if (spec == null || spec.kind == ShopYml.Spec.Kind.EMPTY)
            return null;
        if (spec.kind == ShopYml.Spec.Kind.MONEY)
            return moneyUtil.makeSlimeMoney(spec.money, spec.amount);
        if (spec.kind == ShopYml.Spec.Kind.ITEM)
            return spec.item == null ? null : spec.item.clone();
        return null;
    }

    @EventHandler
    public void onEditorClose(InventoryCloseEvent e) {
        Inventory top = e.getView().getTopInventory();
        InventoryHolder holder = top.getHolder();
        if (!(holder instanceof EditorHolder eh))
            return;

        Map<Integer, ShopYml.Trade> out = new HashMap<>();

        for (int idx = 1; idx <= 18; idx++) {
            SlotTriple st = SlotTriple.ofTradeIndex(idx);

            ShopYml.Spec c1 = itemToSpec(top.getItem(st.cond1Slot));
            ShopYml.Spec c2 = itemToSpec(top.getItem(st.cond2Slot));
            ShopYml.Spec r = itemToSpec(top.getItem(st.resultSlot));

            if (c1.kind == ShopYml.Spec.Kind.EMPTY &&
                    c2.kind == ShopYml.Spec.Kind.EMPTY &&
                    r.kind == ShopYml.Spec.Kind.EMPTY) {
                continue;
            }

            out.put(idx, new ShopYml.Trade(idx, c1, c2, r));
        }

        shopYml.saveShop(eh.shopName, out);
    }

    private ShopYml.Spec itemToSpec(ItemStack it) {
        if (it == null || it.getType().isAir())
            return ShopYml.Spec.empty();

        if (moneyUtil.isMoney(it)) {
            long price = moneyUtil.getMoneyPrice(it);
            int amt = Math.max(1, it.getAmount());
            return ShopYml.Spec.money(price, amt);
        }
        return ShopYml.Spec.item(it);
    }

    // =========================================================
    // 주민상점 결과 클릭 시 자동 환전
    // =========================================================
    @EventHandler
    public void onMerchantClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p))
            return;

        ShopSession session = shopSessions.get(p.getUniqueId());
        if (session == null)
            return;

        if (e.getView().getTopInventory().getType() != InventoryType.MERCHANT)
            return;

        if (moneyUtil.isShopInputMoney(e.getCurrentItem(), session.sessionId)
                || moneyUtil.isShopInputMoney(e.getCursor(), session.sessionId)) {
            e.setCancelled(true);
            resetShopWindow(p, session);
            return;
        }

        if (e.getRawSlot() == 0) {
            ItemStack input = e.getView().getTopInventory().getItem(0);
            if (moneyUtil.isShopInputMoney(input, session.sessionId)) {
                e.setCancelled(true);
                resetShopWindow(p, session);
                return;
            }
        }

        if (e.getRawSlot() != 2) {
            Bukkit.getScheduler().runTask(plugin, () -> refreshBuyInputMoney(p));
            return;
        }

        ShopYml.Trade buyTrade = selectedBuyTrade(p, session);
        if (buyTrade != null) {
            if (e.isShiftClick()) {
                e.setCancelled(true);
                p.sendMessage(ChatColor.RED + "구매는 일반 클릭으로만 가능합니다.");
                Bukkit.getScheduler().runTask(plugin, () -> refreshBuyInputMoney(p));
                return;
            }

            long price = buyPrice(buyTrade);
            if (playerInfoManager.getMoney(p) < price) {
                e.setCancelled(true);
                p.sendMessage(ChatColor.RED + "골드가 부족합니다. 필요 골드: " + price + "💰");
                Bukkit.getScheduler().runTask(plugin, () -> refreshBuyInputMoney(p));
                return;
            }

            if (!playerInfoManager.takeMoney(p, price)) {
                e.setCancelled(true);
                p.sendMessage(ChatColor.RED + "골드 차감에 실패했습니다.");
                Bukkit.getScheduler().runTask(plugin, () -> refreshBuyInputMoney(p));
                return;
            }

            Bukkit.getScheduler().runTask(plugin, () -> {
                removeShopInputMoney(p, session.sessionId);
                refreshBuyInputMoney(p);
            });
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            long total = 0L;

            ItemStack cursor = p.getItemOnCursor();
            if (moneyUtil.isShopResultMoney(cursor, session.sessionId)) {
                long price = moneyUtil.getMoneyPrice(cursor);
                total += price * (long) cursor.getAmount();
                p.setItemOnCursor(null);
            }

            ItemStack[] cont = p.getInventory().getStorageContents();
            boolean changed = false;
            for (int i = 0; i < cont.length; i++) {
                ItemStack it = cont[i];
                if (moneyUtil.isShopResultMoney(it, session.sessionId)) {
                    long price = moneyUtil.getMoneyPrice(it);
                    total += price * (long) it.getAmount();
                    cont[i] = null;
                    changed = true;
                }
            }
            if (changed)
                p.getInventory().setStorageContents(cont);

            if (total > 0) {
                playerInfoManager.addMoney(p, total);
                p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
            }
        });
    }

    @EventHandler
    public void onMerchantDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player p))
            return;

        ShopSession session = shopSessions.get(p.getUniqueId());
        if (session == null)
            return;
        if (e.getView().getTopInventory().getType() != InventoryType.MERCHANT)
            return;

        if (e.getRawSlots().contains(0) || moneyUtil.isShopInputMoney(e.getOldCursor(), session.sessionId)) {
            e.setCancelled(true);
            resetShopWindow(p, session);
        }
    }

    @EventHandler
    public void onMerchantClose(InventoryCloseEvent e) {
        if (!(e.getPlayer() instanceof Player p))
            return;
        if (e.getView().getTopInventory().getType() != InventoryType.MERCHANT)
            return;

        ShopSession session = shopSessions.remove(p.getUniqueId());
        if (session != null) {
            removeShopInputMoney(p, session.sessionId);
        }
    }

    private void refreshBuyInputMoney(Player player) {
        if (player == null || !player.isOnline())
            return;

        ShopSession session = shopSessions.get(player.getUniqueId());
        if (session == null)
            return;
        if (player.getOpenInventory().getTopInventory().getType() != InventoryType.MERCHANT)
            return;

        Inventory top = player.getOpenInventory().getTopInventory();
        ShopYml.Trade trade = selectedBuyTrade(player, session);
        ItemStack current = top.getItem(0);

        if (trade == null) {
            if (moneyUtil.isShopInputMoney(current, session.sessionId)) {
                top.setItem(0, null);
            }
            return;
        }

        if (current == null || current.getType().isAir()) {
            top.setItem(0, moneyUtil.makeSlimeMoneyShopInput(trade.cond1.money, trade.cond1.amount, session.sessionId));
        }
    }

    private ShopYml.Trade selectedBuyTrade(Player player, ShopSession session) {
        if (player == null || session == null)
            return null;
        if (player.getOpenInventory().getTopInventory().getType() != InventoryType.MERCHANT)
            return null;

        int selectedIndex = selectedRecipeIndex(player.getOpenInventory().getTopInventory());
        if (selectedIndex >= 0) {
            ShopYml.Trade direct = session.buyTradesByRecipeIndex.get(selectedIndex);
            if (direct != null)
                return direct;
        }

        ItemStack result = player.getOpenInventory().getTopInventory().getItem(2);
        if (result == null || result.getType().isAir())
            return null;

        for (ShopYml.Trade trade : session.buyTradesByRecipeIndex.values()) {
            if (trade.result != null && trade.result.item != null && result.isSimilar(trade.result.item)) {
                return trade;
            }
        }
        return null;
    }

    private int selectedRecipeIndex(Inventory inventory) {
        if (inventory == null)
            return -1;
        try {
            Method method = inventory.getClass().getMethod("getSelectedRecipeIndex");
            Object value = method.invoke(inventory);
            if (value instanceof Number number)
                return number.intValue();
        } catch (Throwable ignored) {
        }
        return -1;
    }

    private long buyPrice(ShopYml.Trade trade) {
        if (trade == null || trade.cond1 == null || trade.cond1.kind != ShopYml.Spec.Kind.MONEY)
            return 0L;
        return Math.max(0L, trade.cond1.money) * Math.max(1, trade.cond1.amount);
    }

    private void resetShopWindow(Player player, ShopSession session) {
        if (player == null || session == null)
            return;
        removeShopInputMoney(player, session.sessionId);
        player.closeInventory();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                openSellShop(player, session.shopName, session.seed);
            }
        });
    }

    private void removeShopInputMoney(Player player, UUID sessionId) {
        if (player == null || sessionId == null)
            return;

        if (moneyUtil.isShopInputMoney(player.getItemOnCursor(), sessionId)) {
            player.setItemOnCursor(null);
        }

        Inventory top = player.getOpenInventory().getTopInventory();
        if (top.getType() == InventoryType.MERCHANT) {
            for (int slot = 0; slot < top.getSize(); slot++) {
                if (moneyUtil.isShopInputMoney(top.getItem(slot), sessionId)) {
                    top.setItem(slot, null);
                }
            }
        }

        ItemStack[] contents = player.getInventory().getStorageContents();
        boolean changed = false;
        for (int i = 0; i < contents.length; i++) {
            if (moneyUtil.isShopInputMoney(contents[i], sessionId)) {
                contents[i] = null;
                changed = true;
            }
        }
        if (changed)
            player.getInventory().setStorageContents(contents);
    }

    // =========================================================
    // 슬롯 매핑 (1~18)
    // =========================================================
    private static final class ShopSession {
        final String shopName;
        final long seed;
        final UUID sessionId;
        final Map<Integer, ShopYml.Trade> buyTradesByRecipeIndex = new HashMap<>();

        ShopSession(String shopName, long seed, UUID sessionId) {
            this.shopName = shopName;
            this.seed = seed;
            this.sessionId = sessionId;
        }
    }

    private static final class SlotTriple {
        final int cond1Slot;
        final int cond2Slot;
        final int resultSlot;

        private SlotTriple(int c1, int c2, int r) {
            this.cond1Slot = c1;
            this.cond2Slot = c2;
            this.resultSlot = r;
        }

        static SlotTriple ofTradeIndex(int idx) {
            int baseRow = (idx <= 9) ? 0 : 3;
            int col = (idx - 1) % 9;

            int c1 = baseRow * 9 + col;
            int c2 = (baseRow + 1) * 9 + col;
            int r = (baseRow + 2) * 9 + col;

            return new SlotTriple(c1, c2, r);
        }
    }

    private static final class EditorHolder implements InventoryHolder {
        final String shopName;

        EditorHolder(String shopName) {
            this.shopName = shopName;
        }

        @Override
        public Inventory getInventory() {
            return null;
        }
    }
}