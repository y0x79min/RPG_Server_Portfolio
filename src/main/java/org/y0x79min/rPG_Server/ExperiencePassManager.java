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
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.y0x79min.rPG_Server.database.PlayerPassRepository;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ExperiencePassManager implements Listener {

    public static final String PASS_ID = "experience_30";
    public static final long PRICE = 2_900L;
    public static final double EXP_BONUS_PERCENT = 30.0;
    public static final long DURATION_MILLIS = 30L * 24L * 60L * 60L * 1000L;

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter EXPIRE_FORMAT = DateTimeFormatter
            .ofPattern("yyyy년 M월 d일 H시 m분", Locale.KOREA).withZone(KST);
    private static final DecimalFormat CASH_FORMAT;

    static {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.KOREA);
        symbols.setGroupingSeparator('¸');
        CASH_FORMAT = new DecimalFormat("#,###", symbols);
    }

    private final RPG_Server plugin;
    private final PlayerPassRepository repository;
    private final ConcurrentHashMap<UUID, Long> expiresAtByPlayer = new ConcurrentHashMap<>();
    private final Set<UUID> purchaseInProgress = ConcurrentHashMap.newKeySet();
    private BukkitTask expiryTask;

    public ExperiencePassManager(RPG_Server plugin, PlayerPassRepository repository) {
        this.plugin = plugin;
        this.repository = repository;
        this.expiryTask = Bukkit.getScheduler().runTaskTimer(plugin, this::expireOnlinePasses, 20L, 20L);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        load(event.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        expiresAtByPlayer.remove(uuid);
        purchaseInProgress.remove(uuid);
    }

    public void loadOnlinePlayers() {
        for (Player player : Bukkit.getOnlinePlayers())
            load(player.getUniqueId());
    }

    public void load(UUID uuid) {
        if (uuid == null)
            return;
        long expiresAt = repository.loadExpiresAt(uuid, PASS_ID);
        expiresAtByPlayer.put(uuid, expiresAt > System.currentTimeMillis() ? expiresAt : 0L);
    }

    /** recalcAll에서 사용하는 메모리 전용 조회. */
    public boolean hasActivePass(UUID uuid) {
        if (uuid == null)
            return false;
        long expiresAt = expiresAtByPlayer.getOrDefault(uuid, 0L);
        return expiresAt > System.currentTimeMillis();
    }

    public double bonusPercent(UUID uuid) {
        return hasActivePass(uuid) ? EXP_BONUS_PERCENT : 0.0;
    }

    public long price() { return PRICE; }

    public void shutdown() {
        if (expiryTask != null) {
            expiryTask.cancel();
            expiryTask = null;
        }
        expiresAtByPlayer.clear();
        purchaseInProgress.clear();
    }

    private void expireOnlinePasses() {
        long now = System.currentTimeMillis();
        for (Player player : Bukkit.getOnlinePlayers()) {
            UUID uuid = player.getUniqueId();
            long expiresAt = expiresAtByPlayer.getOrDefault(uuid, 0L);
            if (expiresAt <= 0L || expiresAt > now)
                continue;
            if (expiresAtByPlayer.remove(uuid, expiresAt)
                    && plugin.getPlayerStateManager() != null) {
                plugin.getPlayerStateManager().recalcAll(player);
                player.sendMessage("§7경험치 패스가 만료되었습니다.");
            }
        }
    }

    public String expireText(UUID uuid) {
        long expiresAt = expiresAtByPlayer.getOrDefault(uuid, 0L);
        return expiresAt > System.currentTimeMillis()
                ? EXPIRE_FORMAT.format(Instant.ofEpochMilli(expiresAt))
                : "만료";
    }

    public void openPurchaseFromCashShop(Player player) {
        if (player == null || !player.isOnline())
            return;
        if (hasActivePass(player.getUniqueId())) {
            reopenPassShop(player);
            return;
        }

        long have = plugin.getPlayerInfoManager().getCash(player);
        boolean enough = have >= PRICE;
        Component body = legacy("§d구매 시점부터 30일 동안 적용되는 시간제 패스입니다.\n"
                + "§e경험치 획득량 퍼센트가 30 증가합니다.\n\n"
                + "§f보유 캐시: §a" + formatCash(have) + " 캐시\n"
                + "§f구매 가격: §a" + formatCash(PRICE) + " 캐시\n\n"
                + (enough ? "§f구매하시겠습니까?" : "§c캐시가 부족합니다."));

        ActionButton buy = ActionButton.builder(legacy(enough
                        ? "§a§l구매 [ -" + formatCash(PRICE) + " 캐시 ]"
                        : "§c§l캐시 부족"))
                .width(140)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player p)
                        purchase(p);
                })))
                .build();
        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player p)
                        reopenPassShop(p);
                })))
                .build();

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("경험치 패스 구매", NamedTextColor.GOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(body, 520)))
                        .build())
                .type(DialogType.multiAction(List.of(buy, cancel), cancel, 2))));
    }

    private void purchase(Player player) {
        if (player == null || !player.isOnline())
            return;
        UUID uuid = player.getUniqueId();
        if (!purchaseInProgress.add(uuid))
            return;
        try {
            if (hasActivePass(uuid)) {
                reopenPassShop(player);
                return;
            }
            if (!plugin.getPlayerInfoManager().takeCash(uuid, PRICE, "경험치 패스")) {
                player.sendMessage("§c캐시가 부족합니다.");
                openPurchaseFromCashShop(player);
                return;
            }

            long now = System.currentTimeMillis();
            long expiresAt = now + DURATION_MILLIS;
            try {
                repository.save(uuid, PASS_ID, now, expiresAt);
            } catch (RuntimeException ex) {
                plugin.getPlayerInfoManager().addCash(uuid, PRICE);
                plugin.getLogger().warning("경험치 패스 저장 실패: " + ex.getMessage());
                player.sendMessage("§c패스 저장에 실패해 캐시를 환불했습니다. 다시 시도해주세요.");
                reopenPassShop(player);
                return;
            }

            expiresAtByPlayer.put(uuid, expiresAt);
            plugin.getPlayerStateManager().recalcAll(player);
            player.sendMessage("§7[ §2캐시상점 §7]§f 경험치 패스 구매 완료! §7(30일 동안 경험치 획득량 +30%)");
            reopenPassShop(player);
        } finally {
            purchaseInProgress.remove(uuid);
        }
    }

    private void reopenPassShop(Player player) {
        if (plugin.getCashShopManager() != null)
            plugin.getCashShopManager().openPassTab(player);
    }

    private Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }

    private String formatCash(long value) {
        return CASH_FORMAT.format(value);
    }
}
