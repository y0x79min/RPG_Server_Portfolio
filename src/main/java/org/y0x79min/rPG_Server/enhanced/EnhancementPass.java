package org.y0x79min.rPG_Server.enhanced;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.configuration.file.YamlConfiguration;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.cash.CashPurchaseFormat;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfo;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

public final class EnhancementPass {

    private static RPG_Server plugin;
    private static File file;
    private static YamlConfiguration yml;

    private static final long NORMAL_PASS_PRICE = 6_900L;
    private static final long PREMIUM_PASS_PRICE = 13_900L;

    private static final List<EnhanceInfo.Res> RESOURCES = List.of(
            EnhanceInfo.Res.LEATHER,
            EnhanceInfo.Res.WOOD,
            EnhanceInfo.Res.STONE,
            EnhanceInfo.Res.COPPER,
            EnhanceInfo.Res.IRON,
            EnhanceInfo.Res.GOLD,
            EnhanceInfo.Res.DIAMOND,
            EnhanceInfo.Res.NETHER
    );

    private EnhancementPass() {
    }

    public static void init(RPG_Server pl) {
        plugin = pl;
        file = new File(plugin.getDataFolder(), "강화.yml");

        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }

        if (!file.exists()) {
            try {
                file.createNewFile();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }

        yml = YamlConfiguration.loadConfiguration(file);
    }

    public static void addConsumed(UUID uuid, EnhanceInfo.Res res, int amount) {
        if (uuid == null || res == null || amount <= 0) return;
        ensureLoaded();

        String path = base(uuid) + ".consumed." + res.name();
        long current = yml.getLong(path, 0L);
        yml.set(path, current + amount);
        save();
        Player player = org.bukkit.Bukkit.getPlayer(uuid);
        if (player != null
                && player.isOnline()
                && RPG_Server.getInstance().getTutorialManager() != null
                && RPG_Server.getInstance().getTutorialManager().isInTutorialWorld(player)) {
            checkTutorialEnhancePassStep(uuid);
        }
    }
    private static void checkTutorialEnhancePassStep(UUID uuid) {
        ensureLoaded();

        // 가죽 제외
        if (getConsumed(uuid, EnhanceInfo.Res.WOOD) < 1) return;
        if (getConsumed(uuid, EnhanceInfo.Res.STONE) < 1) return;
        if (getConsumed(uuid, EnhanceInfo.Res.COPPER) < 1) return;
        if (getConsumed(uuid, EnhanceInfo.Res.IRON) < 1) return;
        if (getConsumed(uuid, EnhanceInfo.Res.GOLD) < 1) return;
        if (getConsumed(uuid, EnhanceInfo.Res.DIAMOND) < 1) return;
        if (getConsumed(uuid, EnhanceInfo.Res.NETHER) < 1) return;

        if(plugin.getTutorialManager().getTutorialStep(uuid)==2) {
            plugin.getTutorialManager().setTutorialStep(uuid, 200);
            Bukkit.getPlayer(uuid).sendMessage("§f[§a튜토리얼§f]§e강화 튜토리얼을 완료했습니다. 다음방으로 넘어가 주세요");
        }
    }
    public static void open(Player player, int slotIndex, String message) {
        if (player == null) return;
        ensureLoaded();

        UUID uuid = player.getUniqueId();

        boolean normal = hasNormalPass(uuid);
        boolean premium = hasPremiumPass(uuid);
        int percent = refundPercent(uuid);

        List<DialogBody> body = new java.util.ArrayList<>();

        if (message != null && !message.isBlank()) {
            body.add(DialogBody.plainMessage(
                    Component.text(message, NamedTextColor.GREEN).decorate(TextDecoration.BOLD),
                    500
            ));
        }

        body.add(DialogBody.plainMessage(passTitle(normal, premium), 500));
        body.add(DialogBody.plainMessage(
                Component.text("강화에 쓰인 자원의 ", NamedTextColor.WHITE)
                        .append(Component.text(percent + "%", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                        .append(Component.text(" 환급", NamedTextColor.WHITE)),
                500
        ));

        body.add(DialogBody.plainMessage(Component.text(" "), 500));

        List<ActionButton> buttons = new java.util.ArrayList<>();

        for (EnhanceInfo.Res res : RESOURCES) {
            buttons.add(ActionButton.builder(Component.text("§l" + res.ko, resColor(res)))
                    .width(90)
                    .tooltip(resourceTooltip(uuid, res, percent))
                    .action(null)
                    .build());
        }

        for (EnhanceInfo.Res res : RESOURCES) {
            buttons.add(claimButton(player, res));
        }

        // 줄바꿈 2줄
        for (int i = 0; i < 16; i++) {
            buttons.add(spacerButton(1));
        }

        // 마지막 줄 오른쪽 2칸에 구매 버튼 배치
        for (int i = 0; i < 6; i++) {
            buttons.add(spacerButton(1));
        }

        buttons.add(normalPassButton(player));
        buttons.add(premiumPassButton(player));

        ActionButton exit = ActionButton.builder(Component.text("이전", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl)) return;

                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(RPG_Server.getInstance(), () -> Enchant.openEnhanceMenuFromOutside(pl, slotIndex));
                })))
                .build();

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("자원 패스", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(buttons, exit, 8)));

        player.showDialog(dialog);
    }

    private static ActionButton claimButton(Player player, EnhanceInfo.Res res) {
        UUID uuid = player.getUniqueId();
        long claimable = claimableAmount(uuid, res);

        String label = claimable <= 0
                ? "§4보상 없음"
                : "§2§l" + formatComma(claimable) + "§f개 받기";

        return ActionButton.builder(Component.text(label))
                .width(90)
                .tooltip(resourceTooltip(uuid, res, refundPercent(uuid)))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl)) return;
                    claim(pl, res);
                })))
                .build();
    }

    private static void claim(Player player, EnhanceInfo.Res res) {
        ensureLoaded();

        UUID uuid = player.getUniqueId();
        long claimable = claimableAmount(uuid, res);

        if (claimable <= 0) {
            open(player, -1, res.ko + " 환급받을 보상이 없습니다.");
            return;
        }

        Material mat = toMaterial(res);
        int maxAddable = maxAddable(player, mat);
        int give = (int) Math.min(claimable, maxAddable);

        if (give <= 0) {
            open(player, -1, "인벤토리 공간이 부족합니다.");
            return;
        }

        ItemStack item = new ItemStack(mat, give);
        var leftovers = player.getInventory().addItem(item);
        int left = leftovers.values().stream().mapToInt(ItemStack::getAmount).sum();
        int actualGiven = give - left;

        if (actualGiven <= 0) {
            open(player, -1, "인벤토리 공간이 부족합니다.");
            return;
        }

        addRefunded(uuid, res, actualGiven);
        open(player, -1, res.ko + " " + formatComma(actualGiven) + "개 환급 완료!");
    }

    private static ActionButton normalPassButton(Player player) {
        UUID uuid = player.getUniqueId();

        if (hasNormalPass(uuid)) {
            return ActionButton.builder(Component.text("노말 패스 적용중", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                    .width(90)
                    .tooltip(Component.text("이미 노말 자원 패스를 보유중입니다."))
                    .action(null)
                    .build();
        }

        return ActionButton.builder(Component.text("노말 패스 구매", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .width(90)
                .tooltip(Component.text(formatComma(NORMAL_PASS_PRICE) + "캐시로 노말 자원 패스를 구매합니다."))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl)) return;
                    // 현재 자원 패스 다이얼로그를 닫지 않아야 ESC/이전으로 돌아갈 수 있음
                    openPassBuyInfoDialog(pl, PassType.NORMAL);
                })))
                .build();
    }

    private static ActionButton premiumPassButton(Player player) {
        UUID uuid = player.getUniqueId();

        if (hasPremiumPass(uuid)) {
            return ActionButton.builder(Component.text("프리미엄 패스 적용중", NamedTextColor.LIGHT_PURPLE).decorate(TextDecoration.BOLD))
                    .width(90)
                    .tooltip(Component.text("이미 프리미엄 자원 패스를 보유중입니다."))
                    .action(null)
                    .build();
        }

        return ActionButton.builder(Component.text("프리미엄 패스 구매", NamedTextColor.LIGHT_PURPLE).decorate(TextDecoration.BOLD))
                .width(90)
                .tooltip(Component.text(formatComma(PREMIUM_PASS_PRICE) + "캐시로 프리미엄 자원 패스를 구매합니다."))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl)) return;
                    // 현재 자원 패스 다이얼로그를 닫지 않아야 ESC/이전으로 돌아갈 수 있음
                    openPassBuyInfoDialog(pl, PassType.PREMIUM);
                })))
                .build();
    }

    private static void openPassBuyInfoDialog(Player player, PassType type) {
        ensureLoaded();

        UUID uuid = player.getUniqueId();

        if (type == PassType.NORMAL && hasNormalPass(uuid)) {
            open(player, -1, "이미 노말 자원 패스를 보유중입니다.");
            return;
        }

        if (type == PassType.PREMIUM && hasPremiumPass(uuid)) {
            open(player, -1, "이미 프리미엄 자원 패스를 보유중입니다.");
            return;
        }

        int before = refundPercent(uuid);
        int after = refundPercentAfterBuy(uuid, type);
        long price = passPrice(type);

        PlayerInfoManager pim = RPG_Server.getInstance().getPlayerInfoManager();
        PlayerInfo info = pim == null ? null : pim.getOrLoad(uuid);
        long cash = info == null ? 0L : info.getCash();

        String passName = type.displayName;

        List<DialogBody> body = new java.util.ArrayList<>();
        body.add(DialogBody.plainMessage(
                Component.text(passName + " 자원 패스 구매", type.color).decorate(TextDecoration.BOLD),
                500
        ));
        body.add(DialogBody.plainMessage(
                Component.text(passName + " 자원 패스를 구매하면", NamedTextColor.WHITE),
                500
        ));
        body.add(DialogBody.plainMessage(
                Component.text("사용한 자원의 환급량이 기존 ", NamedTextColor.WHITE)
                        .append(Component.text(before + "%", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                        .append(Component.text(" 에서 ", NamedTextColor.WHITE))
                        .append(Component.text(after + "%", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                        .append(Component.text(" 으로 변경됩니다.", NamedTextColor.WHITE)),
                500
        ));
        body.add(DialogBody.plainMessage(
                Component.text("이전에 사용한 자원들도 포함됩니다.", NamedTextColor.AQUA).decorate(TextDecoration.BOLD),
                500
        ));

        body.add(DialogBody.plainMessage(Component.text(" "), 500));
        body.add(DialogBody.plainMessage(
                Component.text("지금 구매하시면", NamedTextColor.WHITE).decorate(TextDecoration.BOLD),
                500
        ));
        body.add(DialogBody.plainMessage(
                Component.text("아래 자원을 즉시 더 환급 받을 수 있습니다.", NamedTextColor.YELLOW),
                500
        ));

        for (Component line : immediateRefundPreviewLines(uuid, after)) {
            body.add(DialogBody.plainMessage(line, 500));
        }

        body.add(DialogBody.plainMessage(Component.text(" "), 500));
        body.add(DialogBody.plainMessage(
                Component.text("보유중인 캐시: ", NamedTextColor.WHITE)
                        .append(Component.text(formatComma(cash) + "💵", NamedTextColor.GREEN).decorate(TextDecoration.BOLD)),
                500
        ));

        ActionButton buy = ActionButton.builder(Component.text(formatComma(price) + "💵", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .width(120)
                .tooltip(Component.text(formatComma(price) + "캐시로 구매합니다."))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl)) return;
                    // 1차 구매 확인 다이얼로그를 닫지 않아야 2차에서 ESC/이전 시 1차로 돌아감
                    openPassFinalConfirmDialog(pl, type);
                })))
                .build();

        ActionButton previous = ActionButton.builder(Component.text("이전", NamedTextColor.GRAY))
                .width(80)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("자원 패스 구매", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(List.of(buy), previous, 1)));

        player.showDialog(dialog);
    }

    private static void openPassFinalConfirmDialog(Player player, PassType type) {
        ensureLoaded();

        PlayerInfoManager pim = RPG_Server.getInstance().getPlayerInfoManager();
        if (pim == null) {
            open(player, -1, "플레이어 정보를 불러올 수 없습니다.");
            return;
        }

        PlayerInfo info = pim.getOrLoad(player.getUniqueId());
        if (info == null) {
            open(player, -1, "플레이어 정보를 불러올 수 없습니다.");
            return;
        }

        long price = passPrice(type);
        long have = info.getCash();

        Component confirmBody = CashPurchaseFormat.legacy("§7상품설명:\n" + type.displayName + " 자원 패스\n\n"
                + "§d" + type.displayName + " 자원 패스 영구적용\n"
                + "§f자원 환급률: §e§l" + refundPercent(player.getUniqueId()) + "% §f-> §a§l"
                + refundPercentAfterBuy(player.getUniqueId(), type) + "%\n"
                + "§b이전에 사용한 자원도 포함됩니다."
                + CashPurchaseFormat.cashInfo(have, price, "구매", "되고 자원 패스가 적용됩니다."));

        List<DialogBody> body = List.of(DialogBody.plainMessage(confirmBody, 520));

        boolean enoughCash = have >= price;
        ActionButton buy = ActionButton.builder(CashPurchaseFormat.legacy(enoughCash
                        ? CashPurchaseFormat.buyLabel(price)
                        : CashPurchaseFormat.notEnoughLabel(price)))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl)) return;
                    aud.closeDialog();
                    buyPass(pl, type);
                })))
                .build();

        ActionButton previous = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("구매확인", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(List.of(buy, previous), previous, 2)));

        player.showDialog(dialog);
    }

    private static void buyPass(Player player, PassType type) {
        ensureLoaded();

        UUID uuid = player.getUniqueId();

        if (type == PassType.NORMAL && hasNormalPass(uuid)) {
            open(player, -1, "이미 노말 자원 패스를 보유중입니다.");
            return;
        }

        if (type == PassType.PREMIUM && hasPremiumPass(uuid)) {
            open(player, -1, "이미 프리미엄 자원 패스를 보유중입니다.");
            return;
        }

        PlayerInfoManager pim = RPG_Server.getInstance().getPlayerInfoManager();
        if (pim == null) {
            open(player, -1, "플레이어 정보를 불러올 수 없습니다.");
            return;
        }

        long price = passPrice(type);

        if (!pim.takeCash(player, price, type.displayName + " 자원 패스")) {
            open(player, -1, "캐시가 부족합니다.");
            return;
        }

        long now = System.currentTimeMillis();

        if (type == PassType.NORMAL) {
            yml.set(base(uuid) + ".pass.normalPurchaseAt", now);
        } else {
            yml.set(base(uuid) + ".pass.premiumPurchaseAt", now);
        }

        save();
        open(player, -1, type.displayName + " 자원 패스를 구매했습니다.");
    }

    public static boolean hasNormalResourcePass(UUID uuid) {
        ensureLoaded();
        return uuid != null && hasNormalPass(uuid);
    }

    public static boolean hasPremiumResourcePass(UUID uuid) {
        ensureLoaded();
        return uuid != null && hasPremiumPass(uuid);
    }

    public static long normalResourcePassPrice() {
        return NORMAL_PASS_PRICE;
    }

    public static long premiumResourcePassPrice() {
        return PREMIUM_PASS_PRICE;
    }

    public static int currentRefundPercent(UUID uuid) {
        ensureLoaded();
        return uuid == null ? 1 : refundPercent(uuid);
    }

    public static int refundPercentAfterNormalPass(UUID uuid) {
        ensureLoaded();
        return uuid == null ? 10 : refundPercentAfterBuy(uuid, PassType.NORMAL);
    }

    public static int refundPercentAfterPremiumPass(UUID uuid) {
        ensureLoaded();
        return uuid == null ? 20 : refundPercentAfterBuy(uuid, PassType.PREMIUM);
    }

    public static void openNormalPassPurchaseFromCashShop(Player player) {
        openPassBuyInfoDialog(player, PassType.NORMAL);
    }

    public static void openPremiumPassPurchaseFromCashShop(Player player) {
        openPassBuyInfoDialog(player, PassType.PREMIUM);
    }

    private static Component passTitle(boolean normal, boolean premium) {
        if (normal && premium) {
            return Component.text("노말, 프리미엄 모든 자원 패스 적용중", NamedTextColor.GOLD).decorate(TextDecoration.BOLD);
        }

        if (normal) {
            return Component.text("노말 자원 패스 적용중", NamedTextColor.AQUA).decorate(TextDecoration.BOLD);
        }

        if (premium) {
            return Component.text("프리미엄 자원 패스 적용중", NamedTextColor.LIGHT_PURPLE).decorate(TextDecoration.BOLD);
        }

        return Component.text("무료 자원 패스 적용중", NamedTextColor.WHITE).decorate(TextDecoration.BOLD);
    }

    private static List<Component> immediateRefundPreviewLines(UUID uuid, int afterPercent) {
        List<Component> lines = new java.util.ArrayList<>();

        Component line1 = Component.empty();
        Component line2 = Component.empty();

        for (int i = 0; i < RESOURCES.size(); i++) {
            EnhanceInfo.Res res = RESOURCES.get(i);
            long amount = claimableAmountWithPercent(uuid, res, afterPercent);

            Component part = Component.text(res.ko + ": ", resColor(res))
                    .decorate(TextDecoration.BOLD)
                    .append(Component.text(formatComma(amount) + "개", amount > 0 ? NamedTextColor.GREEN : NamedTextColor.GRAY)
                            .decorate(TextDecoration.BOLD));

            if (i < 4) {
                if (i > 0) line1 = line1.append(Component.text(", ", NamedTextColor.WHITE));
                line1 = line1.append(part);
            } else {
                if (i > 4) line2 = line2.append(Component.text(", ", NamedTextColor.WHITE));
                line2 = line2.append(part);
            }
        }

        lines.add(line1);
        lines.add(line2);
        return lines;
    }

    private static Component resourceTooltip(UUID uuid, EnhanceInfo.Res res, int percent) {
        long consumed = getConsumed(uuid, res);
        long refunded = getRefunded(uuid, res);
        long totalRefund = (consumed * percent) / 100L;
        long claimable = Math.max(0L, totalRefund - refunded);

        return Component.text("총 사용: ", NamedTextColor.GRAY)
                .append(Component.text(formatComma(consumed) + "개", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.newline())
                .append(Component.text("환급률: ", NamedTextColor.GRAY))
                .append(Component.text(percent + "%", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                .append(Component.newline())
                .append(Component.text("환급 가능 총량: ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(totalRefund) + "개", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(Component.newline())
                .append(Component.text("이미 받은 환급: ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(refunded) + "개", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .append(Component.newline())
                .append(Component.text("환급 가능: ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(claimable) + "개", claimable > 0 ? NamedTextColor.GREEN : NamedTextColor.RED).decorate(TextDecoration.BOLD));
    }

    private static long claimableAmount(UUID uuid, EnhanceInfo.Res res) {
        return claimableAmountWithPercent(uuid, res, refundPercent(uuid));
    }

    private static long claimableAmountWithPercent(UUID uuid, EnhanceInfo.Res res, int percent) {
        long consumed = getConsumed(uuid, res);
        long refunded = getRefunded(uuid, res);

        long totalRefund = (consumed * percent) / 100L;
        return Math.max(0L, totalRefund - refunded);
    }

    private static int refundPercent(UUID uuid) {
        boolean normal = hasNormalPass(uuid);
        boolean premium = hasPremiumPass(uuid);

        if (normal && premium) return 30;
        if (premium) return 20;
        if (normal) return 10;
        return 1;
    }

    private static int refundPercentAfterBuy(UUID uuid, PassType type) {
        boolean normal = hasNormalPass(uuid) || type == PassType.NORMAL;
        boolean premium = hasPremiumPass(uuid) || type == PassType.PREMIUM;

        if (normal && premium) return 30;
        if (premium) return 20;
        if (normal) return 10;
        return 1;
    }

    private static long passPrice(PassType type) {
        return switch (type) {
            case NORMAL -> NORMAL_PASS_PRICE;
            case PREMIUM -> PREMIUM_PASS_PRICE;
        };
    }

    private static boolean hasNormalPass(UUID uuid) {
        return yml.getLong(base(uuid) + ".pass.normalPurchaseAt", 0L) > 0L;
    }

    private static boolean hasPremiumPass(UUID uuid) {
        return yml.getLong(base(uuid) + ".pass.premiumPurchaseAt", 0L) > 0L;
    }

    private static long getConsumed(UUID uuid, EnhanceInfo.Res res) {
        return yml.getLong(base(uuid) + ".consumed." + res.name(), 0L);
    }

    private static long getRefunded(UUID uuid, EnhanceInfo.Res res) {
        return yml.getLong(base(uuid) + ".refunded." + res.name(), 0L);
    }

    private static void addRefunded(UUID uuid, EnhanceInfo.Res res, long amount) {
        if (amount <= 0) return;

        String path = base(uuid) + ".refunded." + res.name();
        long current = yml.getLong(path, 0L);
        yml.set(path, current + amount);
        save();
    }

    private static String base(UUID uuid) {
        return "players." + uuid;
    }

    private static Material toMaterial(EnhanceInfo.Res res) {
        return switch (res) {
            case WOOD -> Material.OAK_LOG;
            case STONE -> Material.SMOOTH_STONE;
            case COPPER -> Material.COPPER_INGOT;
            case IRON -> Material.IRON_INGOT;
            case GOLD -> Material.GOLD_INGOT;
            case DIAMOND -> Material.DIAMOND;
            case NETHER -> Material.NETHERITE_INGOT;
            case LEATHER -> Material.LEATHER;
        };
    }

    private static TextColor resColor(EnhanceInfo.Res res) {
        return switch (res) {
            case WOOD -> TextColor.fromHexString("#2ECC71");
            case STONE -> TextColor.fromHexString("#D0D0D0");
            case COPPER -> TextColor.fromHexString("#B87333");
            case IRON -> TextColor.fromHexString("#F2F2F2");
            case GOLD -> TextColor.fromHexString("#FFD700");
            case DIAMOND -> TextColor.fromHexString("#55FFFF");
            case NETHER -> TextColor.fromHexString("#6B2E8E");
            case LEATHER -> TextColor.fromHexString("#C49A6C");
        };
    }

    private static int maxAddable(Player player, Material mat) {
        int size = mat.getMaxStackSize();
        int space = 0;

        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType().isAir()) {
                space += size;
            } else if (item.getType() == mat) {
                space += Math.max(0, size - item.getAmount());
            }
        }

        return space;
    }

    private static ActionButton spacerButton(int width) {
        return ActionButton.builder(Component.text(" "))
                .action(null)
                .tooltip(null)
                .width(width)
                .build();
    }

    private static String formatComma(long value) {
        return String.format(Locale.KOREA, "%,d", value);
    }

    private static void ensureLoaded() {
        if (plugin == null) {
            plugin = RPG_Server.getInstance();
        }

        if (file == null) {
            file = new File(plugin.getDataFolder(), "강화.yml");
        }

        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }

        if (!file.exists()) {
            try {
                file.createNewFile();
            } catch (IOException e) {
                e.printStackTrace();
            }
        }

        if (yml == null) {
            yml = YamlConfiguration.loadConfiguration(file);
        }
    }

    private static void save() {
        try {
            yml.save(file);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private enum PassType {
        NORMAL("노말", NamedTextColor.AQUA),
        PREMIUM("프리미엄", NamedTextColor.LIGHT_PURPLE);

        private final String displayName;
        private final NamedTextColor color;

        PassType(String displayName, NamedTextColor color) {
            this.displayName = displayName;
            this.color = color;
        }
    }
}
