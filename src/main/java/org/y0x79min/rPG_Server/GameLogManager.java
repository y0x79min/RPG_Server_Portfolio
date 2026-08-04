package org.y0x79min.rPG_Server;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.StringJoiner;
import java.util.UUID;

public class GameLogManager {
    public static final int CASH_CHARGE = 1;
    public static final int WRONG_DEPOSIT_CASH = 2;
    public static final int TRADE_COMPLETE = 3;
    public static final int CASH_SPEND = 4;
    public static final int ENERGY_ENHANCE = 5;
    public static final int SKILL_DRAW = 6;
    public static final int PET_DRAW = 7;
    public static final int BOSS_ENTER = 8;
    public static final int BOSS_CLEAR = 9;
    public static final int TOWER_ENTER = 10;
    public static final int TOWER_FLOOR_CLEAR = 11;
    public static final int ATTENDANCE_CLAIM = 12;
    public static final int TREASURE_OPEN = 13;
    public static final int NICKNAME_CHANGE = 14;
    public static final int FIELD_BOSS_SOUL = 15;

    private final JavaPlugin plugin;
    private final boolean disabled;
    private File file;
    private BufferedWriter writer;

    public GameLogManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.disabled = Bukkit.getPort() == 25566;
        this.file = resolveLogFile();
        if (disabled)
            return;
        open();
    }

    public synchronized void log(Player player, int type, Map<String, ?> payload) {
        UUID uuid = player == null ? null : player.getUniqueId();
        String name = player == null ? "" : player.getName();
        log(uuid, name, type, payload);
    }

    public synchronized void log(UUID uuid, String playerName, int type, Map<String, ?> payload) {
        if (disabled)
            return;

        try {
            if (writer == null) open();
            if (writer == null) return;
            String line = System.currentTimeMillis()
                    + "|" + type
                    + "|" + (uuid == null ? "" : uuid)
                    + "|" + enc(playerName == null ? "" : playerName)
                    + "|" + encodePayload(payload);
            writer.write(line);
            writer.newLine();
            writer.flush();
        } catch (IOException ex) {
            plugin.getLogger().warning("[GameLog] log write failed: " + ex.getMessage());
        }
    }

    public void cashCharge(UUID uuid, String playerName, String depositor, long amount, long beforeCash, long afterCash, boolean wrongFind) {
        log(uuid, playerName, wrongFind ? WRONG_DEPOSIT_CASH : CASH_CHARGE, Map.of(
                "dn", depositor,
                "amt", amount,
                "bc", beforeCash,
                "ac", afterCash
        ));
    }

    public void cashSpend(Player player, String item, long price, long afterCash) {
        UUID uuid = player == null ? null : player.getUniqueId();
        String name = player == null ? "" : player.getName();
        cashSpend(uuid, name, item, price, afterCash);
    }

    public void cashSpend(UUID uuid, String playerName, String item, long price, long afterCash) {
        log(uuid, playerName, CASH_SPEND, Map.of(
                "it", item,
                "pr", price,
                "bc", afterCash + Math.max(0L, price),
                "ac", afterCash
        ));
    }

    public void nickname(Player player, String kind, String before, String after, long price, long afterCash) {
        log(player, NICKNAME_CHANGE, Map.of(
                "k", kind,
                "bf", before,
                "af", after,
                "pr", price,
                "ac", afterCash
        ));
    }

    public void draw(Player player, boolean pet, int used, int before, int after, String result) {
        log(player, pet ? PET_DRAW : SKILL_DRAW, Map.of(
                "u", used,
                "bf", before,
                "af", after,
                "rs", result
        ));
    }

    public void attendance(Player player, String kind, int day, int multiplier, String reward, boolean cashUsed) {
        log(player, ATTENDANCE_CLAIM, Map.of(
                "k", kind,
                "d", day,
                "m", multiplier,
                "rw", reward,
                "cu", cashUsed ? 1 : 0
        ));
    }

    public void treasure(Player player, String chestType, int consumed, int multiplier, String rewardKind, String reward, boolean pass, boolean weekend) {
        log(player, TREASURE_OPEN, Map.of(
                "ct", chestType,
                "c", consumed,
                "m", multiplier,
                "rk", rewardKind,
                "rw", reward,
                "pa", pass ? 1 : 0,
                "we", weekend ? 1 : 0
        ));
    }

    public void bossEnter(Player player, String bossId, String bossName) {
        log(player, BOSS_ENTER, Map.of("id", bossId, "nm", bossName));
    }

    public void bossClear(UUID uuid, String playerName, String bossId, String bossName) {
        log(uuid, playerName, BOSS_CLEAR, Map.of("id", bossId, "nm", bossName));
    }

    public void towerEnter(Player player, int floor) {
        log(player, TOWER_ENTER, Map.of("fl", floor));
    }

    public void towerFloorClear(Player player, int floor, String remain) {
        log(player, TOWER_FLOOR_CLEAR, Map.of("fl", floor, "rm", remain));
    }

    public void fieldBossSoul(Player player, String region, String boss, boolean applied, String stat, int roll, int before, int after) {
        log(player, FIELD_BOSS_SOUL, Map.of(
                "rg", region,
                "bs", boss,
                "ok", applied ? 1 : 0,
                "st", stat,
                "rl", roll,
                "bf", before,
                "af", after
        ));
    }

    public void trade(Player a, Player b, long aMoney, long aCash, long bMoney, long bCash,
                      long aMoneyAfter, long aCashAfter, long bMoneyAfter, long bCashAfter,
                      List<ItemStack> aItems, List<ItemStack> bItems) {
        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("ou", b == null ? "" : b.getUniqueId().toString());
        payload.put("on", b == null ? "" : b.getName());
        payload.put("am", aMoney);
        payload.put("ac", aCash);
        payload.put("bm", bMoney);
        payload.put("bc", bCash);
        payload.put("ama", aMoneyAfter);
        payload.put("aca", aCashAfter);
        payload.put("bma", bMoneyAfter);
        payload.put("bca", bCashAfter);
        payload.put("ai", itemList(aItems));
        payload.put("bi", itemList(bItems));
        log(a, TRADE_COMPLETE, payload);
    }

    public void energyEnhance(Player player, String mode, int beforeEnergy, int cost, int afterEnergy, String oldOpt, String newOpt) {
        log(player, ENERGY_ENHANCE, Map.of(
                "md", mode,
                "be", beforeEnergy,
                "co", cost,
                "ae", afterEnergy,
                "old", oldOpt,
                "new", newOpt
        ));
    }

    public synchronized void close() {
        if (disabled)
            return;
        if (writer == null) return;
        try {
            writer.flush();
            writer.close();
        } catch (IOException ignored) {
        } finally {
            writer = null;
        }
    }

    public File getLogFile() {
        return file;
    }

    private File resolveLogFile() {
        String configured = plugin.getConfig().getString("game-log.path", "D:\\RPG_Server_Logs\\rpg-log.txt");
        if (configured != null && !configured.isBlank()) {
            return new File(configured);
        }
        return new File(plugin.getDataFolder(), "rpg-log.txt");
    }

    private void open() {
        try {
            File parent = file.getParentFile();
            if (parent != null && !parent.exists() && !parent.mkdirs()) {
                throw new IOException("cannot create log dir: " + parent.getAbsolutePath());
            }
            writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file, true), StandardCharsets.UTF_8));
        } catch (IOException ex) {
            File fallback = new File(plugin.getDataFolder(), "rpg-log.txt");
            if (!fallback.equals(file)) {
                plugin.getLogger().warning("[GameLog] cannot use configured path, fallback to plugin folder: " + ex.getMessage());
                file = fallback;
                open();
                return;
            }
            plugin.getLogger().warning("[GameLog] cannot open log file: " + ex.getMessage());
        }
    }

    private String encodePayload(Map<String, ?> payload) {
        if (payload == null || payload.isEmpty()) return "";
        StringJoiner joiner = new StringJoiner(";");
        for (Map.Entry<String, ?> entry : payload.entrySet()) {
            if (entry.getKey() == null || entry.getValue() == null) continue;
            joiner.add(entry.getKey() + "=" + enc(String.valueOf(entry.getValue())));
        }
        return joiner.toString();
    }

    public static String enc(String value) {
        if (value == null || value.isEmpty()) return "";
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(value.getBytes(StandardCharsets.UTF_8));
    }

    private String itemList(List<ItemStack> items) {
        if (items == null || items.isEmpty()) return "";
        List<String> parts = new ArrayList<>();
        for (ItemStack item : items) {
            if (item == null || item.getType().isAir()) continue;
            parts.add(itemSummary(item));
        }
        return String.join(" || ", parts);
    }

    private String itemSummary(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        String name = item.getType().name().toLowerCase(Locale.ROOT);
        if (meta != null && meta.hasDisplayName()) {
            name = PlainTextComponentSerializer.plainText().serialize(meta.displayName());
        }
        List<String> lore = new ArrayList<>();
        if (meta != null && meta.lore() != null) {
            meta.lore().forEach(c -> lore.add(PlainTextComponentSerializer.plainText().serialize(c)));
        }
        return item.getType().name() + "x" + item.getAmount() + ":" + name
                + (lore.isEmpty() ? "" : " [" + String.join(" / ", lore) + "]");
    }
}
