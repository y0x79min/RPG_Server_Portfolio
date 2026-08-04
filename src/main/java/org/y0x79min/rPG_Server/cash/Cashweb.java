package org.y0x79min.rPG_Server.cash;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.AchievementManager;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfo;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.text.DecimalFormat;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Cashweb {

    private final RPG_Server plugin;

    private HttpServer server;

    private File ymlFile;
    private YamlConfiguration yml;

    private int port;
    private String token;

    private final Object ymlLock = new Object();

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private static final DateTimeFormatter WEB_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");

    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");

    private static final DecimalFormat MONEY_FORMAT = new DecimalFormat("#,###");
    private static final String WRONG_DEPOSIT_FIND_PREFIX = "[오입력 캐시찾기] ";
    private static final Pattern CASH_NICK_CANDIDATE_PATTERN = Pattern.compile("[A-Za-z]{3}[0-9]{2}");

    public Cashweb(RPG_Server plugin) {
        this.plugin = plugin;
    }

    public void initializeStorage() {
        loadOrCreateYml();
    }

    public void start() {
        loadOrCreateYml();

        if (server != null) {
            plugin.getLogger().warning("[CashWeb] 이미 웹서버가 실행 중입니다.");
            return;
        }

        try {
            server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);

            server.createContext("/sms", this::handleSmsRequest);
            server.createContext("/manageadmin", this::handleManageAdminRequest);

            server.setExecutor(Executors.newFixedThreadPool(3));
            server.start();

            plugin.getLogger().info("[CashWeb] 웹서버 시작됨. port=" + port);
            plugin.getLogger().info("[CashWeb] SMS URL: /sms?token=토큰값");
            plugin.getLogger().info("[CashWeb] 관리자 URL: /manageadmin?token=토큰값");
        } catch (IOException e) {
            plugin.getLogger().severe("[CashWeb] 웹서버 시작 실패: " + e.getMessage());
            e.printStackTrace();
        }
    }

    public void stop() {
        if (server == null) return;

        server.stop(0);
        server = null;

        plugin.getLogger().info("[CashWeb] 웹서버 종료됨.");
    }

    private void loadOrCreateYml() {
        synchronized (ymlLock) {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }

            ymlFile = new File(plugin.getDataFolder(), "cashweb.yml");

            if (!ymlFile.exists()) {
                try {
                    ymlFile.createNewFile();
                } catch (IOException e) {
                    throw new RuntimeException("[CashWeb] cashweb.yml 생성 실패", e);
                }

                yml = YamlConfiguration.loadConfiguration(ymlFile);

                yml.set("settings.port", 3131);
                yml.set("settings.token", "여기에_토큰_넣기");
                yml.set("settings.admin-title", "CashWeb 입금 기록");
                yml.set("next-record-id", 1);
                yml.createSection("records");
                yml.createSection("processed-sms");

                saveYml();
            } else {
                yml = YamlConfiguration.loadConfiguration(ymlFile);
            }

            port = yml.getInt("settings.port", 3131);
            token = yml.getString("settings.token", "여기에_토큰_넣기");

            boolean changed = false;

            if (!yml.contains("next-record-id")) {
                yml.set("next-record-id", 1);
                changed = true;
            }

            if (!yml.contains("records")) {
                yml.createSection("records");
                changed = true;
            }

            if (!yml.contains("processed-sms")) {
                yml.createSection("processed-sms");
                changed = true;
            }

            // 기존 records 기준으로 processed-sms 인덱스 보강.
            // 이미 있는 값은 유지하고, 없는 인덱스만 추가한다.
            if (rebuildMissingProcessedSmsIndex()) {
                changed = true;
            }

            if (changed) {
                saveYml();
            }

            if (token == null || token.isBlank() || token.equals("여기에_토큰_넣기")) {
                plugin.getLogger().warning("[CashWeb] cashweb.yml의 settings.token 값을 반드시 바꾸세요.");
            }
        }
    }

    private void reloadYml() {
        synchronized (ymlLock) {
            yml = YamlConfiguration.loadConfiguration(ymlFile);
            port = yml.getInt("settings.port", 3131);
            token = yml.getString("settings.token", "여기에_토큰_넣기");
        }
    }

    private void saveYml() {
        synchronized (ymlLock) {
            try {
                yml.save(ymlFile);
            } catch (IOException e) {
                plugin.getLogger().severe("[CashWeb] cashweb.yml 저장 실패: " + e.getMessage());
                e.printStackTrace();
            }
        }
    }

    private void handleSmsRequest(HttpExchange exchange) throws IOException {
        try {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendText(exchange, 405, "POST only");
                return;
            }

            reloadYml();

            String query = exchange.getRequestURI().getQuery();
            String requestToken = getQueryParam(query, "token");

            if (!isValidToken(requestToken)) {
                sendText(exchange, 403, "Forbidden");
                return;
            }

            String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);

            if (body.isBlank()) {
                sendText(exchange, 400, "Empty body");
                return;
            }

            String smsText = extractSmsText(body);
            SmsDeposit deposit = parseKbankSms(smsText);

            if (deposit == null) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    String smsDbId = extractSmsMetaValue(smsText, "SMS_DB_ID");
                    String smsDateRaw = extractSmsMetaValue(smsText, "SMS_DATE_RAW");

                    if (isDuplicateSms(smsDbId, smsDateRaw)) {
                        plugin.getLogger().warning("[CashWeb] 중복 파싱실패 SMS 무시: SMS_DB_ID="
                                + emptyToDash(smsDbId) + ", SMS_DATE_RAW=" + emptyToDash(smsDateRaw));
                        return;
                    }

                    saveRecord(
                            -1,
                            "파싱실패",
                            "",
                            null,
                            false,
                            "문자 파싱 실패",
                            smsText,
                            smsDbId,
                            smsDateRaw
                    );
                });

                sendText(exchange, 400, "Parse failed");
                return;
            }

            Bukkit.getScheduler().runTask(plugin, () -> {
                if (isDuplicateSms(deposit.smsDbId(), deposit.smsDateRaw())) {
                    plugin.getLogger().warning("[CashWeb] 중복 SMS 무시: SMS_DB_ID="
                            + emptyToDash(deposit.smsDbId())
                            + ", SMS_DATE_RAW=" + emptyToDash(deposit.smsDateRaw())
                            + ", cashNick=" + deposit.cashNick()
                            + ", amount=" + deposit.amount());
                    return;
                }

                CashGiveResult result = tryGiveCash(deposit.cashNick(), deposit.amount());

                String customNickname = "일치 유저 없음";

                if (result.playerUuid() != null) {
                    PlayerInfo info = plugin.getPlayerInfoManager().getOrLoad(result.playerUuid());

                    if (info != null) {
                        String nick = info.getCustomNickname();
                        if (nick != null && !nick.isBlank()) {
                            customNickname = nick;
                        } else {
                            customNickname = "커스텀닉 없음";
                        }
                    }
                }

                saveRecord(
                        deposit.amount(),
                        customNickname,
                        deposit.cashNick(),
                        result.playerUuid(),
                        result.success(),
                        result.message(),
                        deposit.rawText(),
                        deposit.smsDbId(),
                        deposit.smsDateRaw()
                );

                plugin.getLogger().info("======================================");
                plugin.getLogger().info("[캐시충전] " + formatSmsDateRawForView(deposit.smsDateRaw()));
                plugin.getLogger().info("SMS_DB_ID: " + emptyToDash(deposit.smsDbId()));
                plugin.getLogger().info("SMS_DATE_RAW: " + emptyToDash(deposit.smsDateRaw()));
                plugin.getLogger().info("입금자: " + deposit.cashNick() + "[" + customNickname + "] / " + MONEY_FORMAT.format(deposit.amount()) + "원");
                plugin.getLogger().info("성공여부: " + result.success());
                plugin.getLogger().info("결과: " + result.message());
                plugin.getLogger().info("======================================");
            });

            sendText(exchange, 200, "OK");
        } catch (Exception e) {
            plugin.getLogger().severe("[캐시충전] SMS 요청 처리 중 오류: " + e.getMessage());
            e.printStackTrace();

            try {
                sendText(exchange, 500, "Internal Server Error");
            } catch (Exception ignored) {
            }
        }
    }

    public WrongDepositFindResult findWrongDepositAndGive(Player player, String inputTime, String inputCashNick, String inputAmountText) {
        if (player == null) {
            return WrongDepositFindResult.invalidInput();
        }

        ParsedWrongDepositInput input = parseWrongDepositInput(inputTime, inputCashNick, inputAmountText);

        if (input == null) {
            return WrongDepositFindResult.invalidInput();
        }

        synchronized (ymlLock) {
            reloadYml();

            ConfigurationSection records = yml.getConfigurationSection("records");

            if (records == null) {
                return WrongDepositFindResult.notFound();
            }

            List<String> keys = new ArrayList<>(records.getKeys(false));
            keys.sort((a, b) -> Integer.compare(parseIntOrDefault(b, 0), parseIntOrDefault(a, 0)));

            for (String key : keys) {
                String path = "records." + key;

                boolean success = yml.getBoolean(path + ".cash-give-success", false);
                if (success) {
                    continue;
                }

                String playerUuidText = yml.getString(path + ".player-uuid", "");
                if (playerUuidText != null && !playerUuidText.isBlank()) {
                    continue;
                }

                int amount = yml.getInt(path + ".amount", 0);
                if (amount != input.amount()) {
                    continue;
                }

                String cashNick = yml.getString(path + ".cash-nick", "");
                if (!normalizeWrongDepositText(cashNick).equals(normalizeWrongDepositText(input.cashNick()))) {
                    continue;
                }

                String smsDateRaw = yml.getString(path + ".sms-date-raw", "");
                if (!isSameWrongDepositMinute(smsDateRaw, input.month(), input.day(), input.hour(), input.minute())) {
                    continue;
                }

                UUID uuid = player.getUniqueId();

                long beforeCash = plugin.getPlayerInfoManager().getCash(uuid);
                boolean paid = plugin.getPlayerInfoManager().addCash(uuid, amount);

                if (!paid) {
                    return WrongDepositFindResult.payFailed(amount);
                }
                long afterCash = plugin.getPlayerInfoManager().getCash(uuid);
                if (plugin.getGameLogManager() != null) {
                    plugin.getGameLogManager().cashCharge(uuid, player.getName(), cashNick, amount, beforeCash, afterCash, true);
                }

                PlayerInfo info = plugin.getPlayerInfoManager().getOrLoad(uuid);

                String customNickname = player.getName();

                if (info != null) {
                    String nick = info.getCustomNickname();

                    if (nick != null && !nick.isBlank()) {
                        customNickname = nick;
                    }
                }

                String oldMessage = yml.getString(path + ".message", "");
                if (oldMessage == null) {
                    oldMessage = "";
                }

                if (!oldMessage.startsWith(WRONG_DEPOSIT_FIND_PREFIX)) {
                    oldMessage = WRONG_DEPOSIT_FIND_PREFIX + oldMessage;
                }

                yml.set(path + ".depositor-name", customNickname);
                yml.set(path + ".player-uuid", uuid.toString());
                yml.set(path + ".cash-give-success", true);
                yml.set(path + ".message", oldMessage);
                yml.set(path + ".wrong-deposit-find", true);
                yml.set(path + ".wrong-deposit-find-player-name", player.getName());
                yml.set(path + ".wrong-deposit-find-player-uuid", uuid.toString());
                yml.set(path + ".wrong-deposit-find-at", System.currentTimeMillis());

                plugin.getPlayerStateManager().getAchievementManager().addProgressByKey(
                        uuid,
                        AchievementManager.PROGRESS_DONATION,
                        amount
                );
                saveYml();

                player.sendMessage("§6§l[오입력 캐시찾기] §f캐시 §a" + MONEY_FORMAT.format(amount) + "§f원이 지급되었습니다.");
                player.sendMessage("  §7보유 캐시: §f" + MONEY_FORMAT.format(beforeCash) + " §7-> §a" + MONEY_FORMAT.format(afterCash));

                return WrongDepositFindResult.success(amount);
            }
        }

        return WrongDepositFindResult.notFound();
    }
    private ParsedWrongDepositInput parseWrongDepositInput(String inputTime, String inputCashNick, String inputAmountText) {
        if (inputTime == null || inputCashNick == null || inputAmountText == null) {
            return null;
        }

        String time = inputTime.trim();
        String cashNick = inputCashNick.trim();
        String amountRaw = inputAmountText
                .trim()
                .replace(",", "")
                .replace("원", "")
                .replace(" ", "");

        if (time.isBlank() || cashNick.isBlank() || amountRaw.isBlank()) {
            return null;
        }

        int amount;

        try {
            amount = Integer.parseInt(amountRaw);
        } catch (NumberFormatException e) {
            return null;
        }

        if (amount <= 0) {
            return null;
        }

        String[] split = time.split("[/\\-:.\\s]+");

        if (split.length != 4) {
            return null;
        }

        try {
            int month = Integer.parseInt(split[0]);
            int day = Integer.parseInt(split[1]);
            int hour = Integer.parseInt(split[2]);
            int minute = Integer.parseInt(split[3]);

            if (month < 1 || month > 12) return null;
            if (day < 1 || day > 31) return null;
            if (hour < 0 || hour > 23) return null;
            if (minute < 0 || minute > 59) return null;

            return new ParsedWrongDepositInput(month, day, hour, minute, cashNick, amount);
        } catch (Exception e) {
            return null;
        }
    }

    private boolean isSameWrongDepositMinute(String smsDateRaw, int month, int day, int hour, int minute) {
        if (smsDateRaw == null || smsDateRaw.isBlank()) {
            return false;
        }

        try {
            long millis = Long.parseLong(smsDateRaw.trim());

            LocalDateTime smsTime = Instant.ofEpochMilli(millis)
                    .atZone(KOREA_ZONE)
                    .toLocalDateTime();

            LocalDateTime inputTime = LocalDateTime.of(
                    smsTime.getYear(),
                    month,
                    day,
                    hour,
                    minute
            );

            long diffSeconds = Math.abs(java.time.Duration.between(inputTime, smsTime).getSeconds());

            // 문자 수신 시간이 실제 입금시간보다 1분 정도 늦게 찍히는 경우 허용
            return diffSeconds <= 90;
        } catch (Exception e) {
            return false;
        }
    }

    private String normalizeWrongDepositText(String text) {
        if (text == null) {
            return "";
        }

        return text
                .trim()
                .replace(" ", "")
                .replace("\u00A0", "")
                .toUpperCase();
    }
    /**
     * 아이폰 단축어에서 {"msg":"..."} 형태로 보낼 때 msg만 추출.
     * 그냥 문자 원문만 보내도 처리됨.
     */
    private String extractSmsText(String body) {
        if (body == null) return "";

        String text = body.trim();

        Matcher jsonMsg = Pattern
                .compile("\"msg\"\\s*:\\s*\"((?:\\\\.|[^\"])*)\"")
                .matcher(text);

        if (jsonMsg.find()) {
            return unescapeJson(jsonMsg.group(1)).trim();
        }

        return text;
    }

    private String unescapeJson(String s) {
        if (s == null) return "";

        StringBuilder out = new StringBuilder();

        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);

            if (c != '\\' || i + 1 >= s.length()) {
                out.append(c);
                continue;
            }

            char n = s.charAt(++i);

            switch (n) {
                case 'n' -> out.append('\n');
                case 'r' -> out.append('\r');
                case 't' -> out.append('\t');
                case '"' -> out.append('"');
                case '\\' -> out.append('\\');
                default -> {
                    out.append('\\');
                    out.append(n);
                }
            }
        }

        return out.toString();
    }

    private SmsDeposit parseKbankSms(String text) {
        if (text == null || text.isBlank()) return null;

        String normalized = text
                .replace("\r\n", "\n")
                .replace("\r", "\n")
                .trim();

        String smsDbId = extractSmsMetaValue(normalized, "SMS_DB_ID");
        String smsDateRaw = extractSmsMetaValue(normalized, "SMS_DATE_RAW");

        int amount = -1;

        Pattern amountPattern = Pattern.compile("입금\\s*([\\d,]+)\\s*원");
        Matcher amountMatcher = amountPattern.matcher(normalized);

        if (amountMatcher.find()) {
            try {
                amount = Integer.parseInt(amountMatcher.group(1).replace(",", ""));
            } catch (NumberFormatException ignored) {
                amount = -1;
            }
        }

        String cashNick = null;
        String[] lines = normalized.split("\n");

        for (int i = lines.length - 1; i >= 0; i--) {
            String line = lines[i].trim();

            if (line.isEmpty()) continue;
            if (line.startsWith("SMS_DB_ID=")) continue;
            if (line.startsWith("SMS_DATE_RAW=")) continue;

            cashNick = line;
            break;
        }

        if (amount <= 0 || cashNick == null || cashNick.isBlank()) {
            return null;
        }

        return new SmsDeposit(amount, cashNick, normalized, smsDbId, smsDateRaw);
    }

    private String extractSmsMetaValue(String text, String key) {
        if (text == null || text.isBlank() || key == null || key.isBlank()) {
            return "";
        }

        Pattern pattern = Pattern.compile(
                "^\\s*" + Pattern.quote(key) + "\\s*=\\s*(.*?)\\s*$",
                Pattern.MULTILINE
        );

        Matcher matcher = pattern.matcher(text);

        if (matcher.find()) {
            return matcher.group(1).trim();
        }

        return "";
    }

    private String makeDuplicateKey(String smsDbId, String smsDateRaw) {
        if (smsDbId == null || smsDbId.isBlank()) return "";
        if (smsDateRaw == null || smsDateRaw.isBlank()) return "";

        // YAML path에 안전하게 쓰려고 숫자/문자만 남긴 값끼리 조합.
        // 현재 SMS_DB_ID, SMS_DATE_RAW는 숫자라 그대로 안전함.
        return smsDbId.trim() + "_" + smsDateRaw.trim();
    }

    private boolean isDuplicateSms(String smsDbId, String smsDateRaw) {
        String duplicateKey = makeDuplicateKey(smsDbId, smsDateRaw);

        if (duplicateKey.isBlank()) {
            return false;
        }

        synchronized (ymlLock) {
            reloadYml();
            return yml.contains("processed-sms." + duplicateKey);
        }
    }

    /**
     * 기존 records에는 sms-db-id/sms-date-raw가 있는데 processed-sms 인덱스가 없을 수 있으므로,
     * 서버 시작 시 한 번 보강한다.
     *
     * @return yml 변경 여부
     */
    private boolean rebuildMissingProcessedSmsIndex() {
        ConfigurationSection records = yml.getConfigurationSection("records");
        if (records == null) {
            return false;
        }

        if (!yml.contains("processed-sms")) {
            yml.createSection("processed-sms");
        }

        boolean changed = false;

        for (String key : records.getKeys(false)) {
            String path = "records." + key;

            int id = yml.getInt(path + ".id", parseIntOrDefault(key, 0));

            String smsDbId = yml.getString(path + ".sms-db-id", "");
            String smsDateRaw = yml.getString(path + ".sms-date-raw", "");

            // 예전 기록에 sms-db-id/sms-date-raw가 없고 raw-text에만 있는 경우 복구.
            String rawText = yml.getString(path + ".raw-text", "");
            if ((smsDbId == null || smsDbId.isBlank()) && rawText != null && !rawText.isBlank()) {
                smsDbId = extractSmsMetaValue(rawText, "SMS_DB_ID");
                if (smsDbId != null && !smsDbId.isBlank()) {
                    yml.set(path + ".sms-db-id", smsDbId);
                    changed = true;
                }
            }

            if ((smsDateRaw == null || smsDateRaw.isBlank()) && rawText != null && !rawText.isBlank()) {
                smsDateRaw = extractSmsMetaValue(rawText, "SMS_DATE_RAW");
                if (smsDateRaw != null && !smsDateRaw.isBlank()) {
                    yml.set(path + ".sms-date-raw", smsDateRaw);
                    yml.set(path + ".received-at", null);
                    changed = true;
                }
            }

            String duplicateKey = makeDuplicateKey(smsDbId, smsDateRaw);
            if (duplicateKey.isBlank()) {
                continue;
            }

            String indexPath = "processed-sms." + duplicateKey;
            if (!yml.contains(indexPath)) {
                yml.set(indexPath, id);
                changed = true;
            }
        }

        return changed;
    }

    private String formatSmsDateRawForView(String smsDateRaw) {
        if (smsDateRaw == null || smsDateRaw.isBlank()) {
            return "문자수신시간없음";
        }

        try {
            long millis = Long.parseLong(smsDateRaw.trim());

            return Instant.ofEpochMilli(millis)
                    .atZone(KOREA_ZONE)
                    .format(WEB_TIME_FORMAT);
        } catch (Exception e) {
            return smsDateRaw;
        }
    }

    private String emptyToDash(String text) {
        if (text == null || text.isBlank()) return "-";
        return text;
    }

    private CashGiveResult tryGiveCash(String cashNick, int amount) {
        if (cashNick == null || cashNick.isBlank()) {
            return CashGiveResult.fail(null, "캐시닉이 비어 있습니다.");
        }

        if (amount <= 0) {
            return CashGiveResult.fail(null, "금액이 올바르지 않습니다.");
        }

        // 1차: 문자에서 읽은 입금자명 전체로 기존 완전 일치 비교.
        UUID uuid = plugin.getPlayerInfoManager().getUuidByCashNick(cashNick);

        // 은행 앱이 실제 이름 등을 입금자명에 자동으로 붙이는 경우가 있어,
        // 완전 일치가 실패했을 때만 ABC12 형식 후보가 정확히 하나면 2차 비교한다.
        if (uuid == null) {
            String candidate = extractSingleCashNickCandidate(cashNick);
            if (candidate != null) {
                uuid = plugin.getPlayerInfoManager().getUuidByCashNick(candidate);
            }
        }

        if (uuid == null) {
            return CashGiveResult.fail(null, "캐시닉과 일치하는 유저가 없습니다: " + cashNick);
        }

        long beforeCash = plugin.getPlayerInfoManager().getCash(uuid);

        boolean ok = plugin.getPlayerInfoManager().addCash(uuid, amount);

        if (!ok) {
            return CashGiveResult.fail(uuid, "캐시 지급 실패: playerInfo에 유저 정보가 없습니다.");
        }
        plugin.getPlayerStateManager().getAchievementManager().addProgressByKey(uuid, AchievementManager.PROGRESS_DONATION, amount);
        long afterCash = plugin.getPlayerInfoManager().getCash(uuid);
        Player online = Bukkit.getPlayer(uuid);
        if (plugin.getGameLogManager() != null) {
            plugin.getGameLogManager().cashCharge(uuid, online != null ? online.getName() : cashNick, cashNick, amount, beforeCash, afterCash, false);
        }

        if (online != null && online.isOnline()) {
            online.sendMessage("§a§l[캐시충전] §f캐시 §a" + MONEY_FORMAT.format(amount) + "§f원이 충전되었습니다.");
            online.sendMessage("  §7보유 캐시: §f" + MONEY_FORMAT.format(beforeCash) + " §7-> §a" + MONEY_FORMAT.format(afterCash));
        }

        return CashGiveResult.success(
                uuid,
                "캐시 " + MONEY_FORMAT.format(amount) + " 지급 완료 (" + MONEY_FORMAT.format(beforeCash) + " -> " + MONEY_FORMAT.format(afterCash) + ")"
        );
    }

    private String extractSingleCashNickCandidate(String depositorName) {
        if (depositorName == null || depositorName.isBlank()) {
            return null;
        }

        Matcher matcher = CASH_NICK_CANDIDATE_PATTERN.matcher(depositorName);
        if (!matcher.find()) {
            return null;
        }

        String candidate = matcher.group();
        if (matcher.find()) {
            return null;
        }

        return candidate.toUpperCase(java.util.Locale.ROOT);
    }

    private void saveRecord(
            int amount,
            String depositorName,
            String cashNick,
            UUID playerUuid,
            boolean cashGiveSuccess,
            String message,
            String rawText,
            String smsDbId,
            String smsDateRaw
    ) {
        synchronized (ymlLock) {
            reloadYml();

            int id = yml.getInt("next-record-id", 1);
            String path = "records." + id;

            yml.set(path + ".id", id);

            // yml에는 SMS_DATE_RAW 원본 저장.
            yml.set(path + ".received-at", null);

            yml.set(path + ".sms-db-id", smsDbId == null ? "" : smsDbId);
            yml.set(path + ".sms-date-raw", smsDateRaw == null ? "" : smsDateRaw);

            // 중복검사용 인덱스. 이후부터는 records 전체검사 없이 이 키만 본다.
            String duplicateKey = makeDuplicateKey(smsDbId, smsDateRaw);
            if (!duplicateKey.isBlank()) {
                yml.set("processed-sms." + duplicateKey, id);
            }

            yml.set(path + ".amount", amount);

            // depositor-name은 매칭된 유저 커스텀닉.
            yml.set(path + ".depositor-name", depositorName == null ? "" : depositorName);

            // cash-nick은 문자 마지막 줄, 즉 입금자 매칭용 닉네임.
            yml.set(path + ".cash-nick", cashNick == null ? "" : cashNick);

            yml.set(path + ".player-uuid", playerUuid == null ? "" : playerUuid.toString());
            yml.set(path + ".cash-give-success", cashGiveSuccess);
            yml.set(path + ".message", message == null ? "" : message);
            yml.set(path + ".raw-text", rawText == null ? "" : rawText);

            yml.set("next-record-id", id + 1);

            saveYml();
        }
    }

    private void handleManageAdminRequest(HttpExchange exchange) throws IOException {
        try {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                sendText(exchange, 405, "GET only");
                return;
            }

            reloadYml();

            String query = exchange.getRequestURI().getQuery();
            String requestToken = getQueryParam(query, "token");

            if (!isValidToken(requestToken)) {
                sendText(exchange, 403, "Forbidden");
                return;
            }

            String html = buildAdminHtml();

            byte[] bytes = html.getBytes(StandardCharsets.UTF_8);

            exchange.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
            exchange.sendResponseHeaders(200, bytes.length);

            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        } catch (Exception e) {
            plugin.getLogger().severe("[CashWeb] 관리자 페이지 처리 중 오류: " + e.getMessage());
            e.printStackTrace();

            try {
                sendText(exchange, 500, "Internal Server Error");
            } catch (Exception ignored) {
            }
        }
    }

    public String buildAdminHtml() {
        List<RecordView> records = loadRecordsForView();

        String title = yml.getString("settings.admin-title", "CashWeb 입금 기록");
        String now = LocalDateTime.now().format(TIME_FORMAT);

        StringBuilder sb = new StringBuilder();

        sb.append("<!doctype html>");
        sb.append("<html lang=\"ko\">");
        sb.append("<head>");
        sb.append("<meta charset=\"utf-8\">");
        sb.append("<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">");
        sb.append("<title>").append(escapeHtml(title)).append("</title>");

        sb.append("<style>");
        sb.append("body{font-family:Arial,'Malgun Gothic',sans-serif;background:#f6f7fb;margin:0;padding:24px;color:#222;}");
        sb.append(".wrap{max-width:1500px;margin:0 auto;}");
        sb.append(".top{display:flex;justify-content:space-between;align-items:flex-start;gap:16px;margin-bottom:16px;}");
        sb.append("h1{margin:0 0 8px;font-size:26px;}");
        sb.append(".meta{color:#666;font-size:14px;}");
        sb.append(".filter{background:#fff;border-radius:12px;padding:12px 16px;box-shadow:0 4px 18px rgba(0,0,0,.08);white-space:nowrap;}");
        sb.append(".filter label{cursor:pointer;font-weight:bold;}");
        sb.append("table{width:100%;border-collapse:collapse;background:#fff;border-radius:12px;overflow:hidden;box-shadow:0 4px 18px rgba(0,0,0,.08);}");
        sb.append("th,td{padding:10px 12px;border-bottom:1px solid #eee;text-align:left;font-size:14px;vertical-align:top;}");
        sb.append("th{background:#20293a;color:#fff;position:sticky;top:0;}");
        sb.append("tr:hover{background:#fafafa;}");
        sb.append(".ok{color:#0a8f3c;font-weight:bold;}");
        sb.append(".fail{color:#d92929;font-weight:bold;}");
        sb.append(".raw{white-space:pre-wrap;max-width:420px;color:#555;font-size:12px;line-height:1.45;}");
        sb.append(".user{white-space:pre-line;line-height:1.45;}");
        sb.append(".none{color:#d92929;font-weight:bold;}");
        sb.append(".badge{display:inline-block;padding:3px 8px;border-radius:999px;background:#eee;font-weight:bold;}");
        sb.append(".amount{font-weight:bold;}");
        sb.append(".wrongFind{color:#f08c00;font-weight:bold;}");
        sb.append("</style>");

        sb.append("<script>");
        sb.append("function applyFilter(){");
        sb.append("const onlyFail=document.getElementById('onlyFail').checked;");
        sb.append("document.querySelectorAll('tbody tr[data-failed]').forEach(tr=>{");
        sb.append("const failed=tr.getAttribute('data-failed')==='true';");
        sb.append("tr.style.display=(onlyFail&&!failed)?'none':'';");
        sb.append("});");
        sb.append("}");
        sb.append("</script>");

        sb.append("</head>");
        sb.append("<body>");
        sb.append("<div class=\"wrap\">");

        sb.append("<div class=\"top\">");
        sb.append("<div>");
        sb.append("<h1>").append(escapeHtml(title)).append("</h1>");
        sb.append("<div class=\"meta\">새로고침 시간: ").append(escapeHtml(now)).append(" / 기록 수: ").append(records.size()).append("</div>");
        sb.append("</div>");

        sb.append("<div class=\"filter\">");
        sb.append("<label><input type=\"checkbox\" id=\"onlyFail\" onchange=\"applyFilter()\"> 실패만 보기</label>");
        sb.append("<div class=\"meta\">캐시닉 불일치 기준</div>");
        sb.append("</div>");
        sb.append("</div>");

        sb.append("<table>");
        sb.append("<thead>");
        sb.append("<tr>");
        sb.append("<th>ID</th>");
        sb.append("<th>문자시간<br><span style=\"font-size:12px;color:#cfd6e6;\">SMS_DATE_RAW 변환</span></th>");
        sb.append("<th>금액</th>");
        sb.append("<th>캐시닉<br><span style=\"font-size:12px;color:#cfd6e6;\">문자 마지막 줄</span></th>");
        sb.append("<th>커스텀닉</th>");
        sb.append("<th>일치 유저</th>");
        sb.append("<th>지급여부</th>");
        sb.append("<th>SMS_DB_ID</th>");
        sb.append("<th>SMS_DATE_RAW</th>");
        sb.append("<th>원문</th>");
        sb.append("</tr>");
        sb.append("</thead>");
        sb.append("<tbody>");

        if (records.isEmpty()) {
            sb.append("<tr><td colspan=\"10\">기록이 없습니다.</td></tr>");
        } else {
            for (RecordView r : records) {
                boolean failedByCashNick = !r.matched();

                sb.append("<tr data-failed=\"").append(failedByCashNick).append("\">");
                sb.append("<td>").append(r.id()).append("</td>");
                sb.append("<td>").append(escapeHtml(r.receivedAt())).append("</td>");
                sb.append("<td class=\"amount\">").append(formatMoney(r.amount())).append("</td>");
                sb.append("<td><span class=\"badge\">").append(escapeHtml(r.cashNick())).append("</span></td>");
                sb.append("<td>").append(escapeHtml(r.depositorName())).append("</td>");

                if (r.matched()) {
                    sb.append("<td class=\"user\">")
                            .append(escapeHtml(r.userDisplay()))
                            .append("</td>");
                } else {
                    sb.append("<td class=\"none\">일치하는 유저가 없습니다</td>");
                }

                if (r.message() != null && r.message().startsWith(WRONG_DEPOSIT_FIND_PREFIX)) {
                    sb.append("<td class=\"wrongFind\">오입력된 입금자명 캐시찾기로 지급완료</td>");
                } else if (r.cashGiveSuccess()) {
                    sb.append("<td class=\"ok\">성공</td>");
                } else {
                    sb.append("<td class=\"fail\">실패</td>");
                }

                sb.append("<td>").append(escapeHtml(r.smsDbId())).append("</td>");
                sb.append("<td>").append(escapeHtml(r.smsDateRaw())).append("</td>");
                sb.append("<td class=\"raw\">").append(escapeHtml(r.rawText())).append("</td>");
                sb.append("</tr>");
            }
        }

        sb.append("</tbody>");
        sb.append("</table>");

        sb.append("</div>");
        sb.append("</body>");
        sb.append("</html>");

        return sb.toString();
    }

    public String buildManagementCashHtml() {
        List<RecordView> records = loadRecordsForView();
        String title = yml.getString("settings.admin-title", "CashWeb 입금 기록");
        String now = LocalDateTime.now().format(TIME_FORMAT);

        StringBuilder sb = new StringBuilder();
        sb.append("<div class=\"cash-web-panel\">");
        sb.append("<div class=\"top\">");
        sb.append("<div>");
        sb.append("<h2>").append(escapeHtml(title)).append("</h2>");
        sb.append("<div class=\"meta\">새로고침 시간: ").append(escapeHtml(now))
                .append(" / 기록 수: ").append(records.size()).append("</div>");
        sb.append("</div>");
        sb.append("<div class=\"filter\">");
        sb.append("<label><input type=\"checkbox\" id=\"cashOnlyFail\" onchange=\"applyCashFilter()\"> 실패만 보기</label>");
        sb.append("<div class=\"meta\">캐시닉 불일치 기준</div>");
        sb.append("</div>");
        sb.append("</div>");

        sb.append("<table class=\"cash-table\">");
        sb.append("<thead><tr>");
        sb.append("<th>ID</th>");
        sb.append("<th>문자시간<br><span>SMS_DATE_RAW 변환</span></th>");
        sb.append("<th>금액</th>");
        sb.append("<th>캐시닉<br><span>문자 마지막 줄</span></th>");
        sb.append("<th>입금자</th>");
        sb.append("<th>일치 유저</th>");
        sb.append("<th>지급여부</th>");
        sb.append("<th>SMS_DB_ID</th>");
        sb.append("<th>SMS_DATE_RAW</th>");
        sb.append("<th>원문</th>");
        sb.append("</tr></thead><tbody>");

        if (records.isEmpty()) {
            sb.append("<tr><td colspan=\"10\">기록이 없습니다.</td></tr>");
        } else {
            for (RecordView r : records) {
                boolean failedByCashNick = !r.matched();
                sb.append("<tr data-cash-failed=\"").append(failedByCashNick).append("\">");
                sb.append("<td>").append(r.id()).append("</td>");
                sb.append("<td>").append(escapeHtml(r.receivedAt())).append("</td>");
                sb.append("<td class=\"amount\">").append(formatMoney(r.amount())).append("</td>");
                sb.append("<td><span class=\"badge\">").append(escapeHtml(r.cashNick())).append("</span></td>");
                sb.append("<td>").append(escapeHtml(r.depositorName())).append("</td>");
                if (r.matched()) {
                    sb.append("<td class=\"user\">").append(escapeHtml(r.userDisplay())).append("</td>");
                } else {
                    sb.append("<td class=\"none\">일치하는 유저가 없습니다</td>");
                }
                if (r.message() != null && r.message().startsWith(WRONG_DEPOSIT_FIND_PREFIX)) {
                    sb.append("<td class=\"wrongFind\">잘못 입금된 입금자명 캐시찾기로 지급완료</td>");
                } else if (r.cashGiveSuccess()) {
                    sb.append("<td class=\"ok\">성공</td>");
                } else {
                    sb.append("<td class=\"fail\">실패</td>");
                }
                sb.append("<td>").append(escapeHtml(r.smsDbId())).append("</td>");
                sb.append("<td>").append(escapeHtml(r.smsDateRaw())).append("</td>");
                sb.append("<td class=\"raw\">").append(escapeHtml(r.rawText())).append("</td>");
                sb.append("</tr>");
            }
        }

        sb.append("</tbody></table>");
        sb.append("</div>");
        return sb.toString();
    }

    private List<RecordView> loadRecordsForView() {
        List<RecordView> list = new ArrayList<>();

        synchronized (ymlLock) {
            reloadYml();

            ConfigurationSection section = yml.getConfigurationSection("records");

            if (section == null) {
                return list;
            }

            for (String key : section.getKeys(false)) {
                String path = "records." + key;

                int id = yml.getInt(path + ".id", parseIntOrDefault(key, 0));

                String receivedAtRaw = yml.getString(path + ".received-at", "");
                String smsDbId = yml.getString(path + ".sms-db-id", "");
                String smsDateRaw = yml.getString(path + ".sms-date-raw", receivedAtRaw);
                String receivedAt = formatSmsDateRawForView(smsDateRaw);

                int amount = yml.getInt(path + ".amount", 0);

                String depositorName = yml.getString(path + ".depositor-name", "");
                String cashNick = yml.getString(path + ".cash-nick", "");

                if (cashNick == null || cashNick.isBlank()) {
                    cashNick = yml.getString(path + ".custom-nickname", "");
                }

                String playerUuidText = yml.getString(path + ".player-uuid", "");

                boolean success = yml.getBoolean(path + ".cash-give-success", false);
                String message = yml.getString(path + ".message", "");
                String rawText = yml.getString(path + ".raw-text", "");

                boolean matched = false;
                String userDisplay = "";

                UUID uuid = parseUuid(playerUuidText);

                if (uuid != null) {
                    PlayerInfo info = plugin.getPlayerInfoManager().getOrLoad(uuid);

                    if (info != null) {
                        matched = true;

                        String customNick = info.getCustomNickname();
                        if (customNick == null || customNick.isBlank()) {
                            customNick = "커스텀닉 없음";
                        }

                        String realNick = info.getRealNickname();
                        if (realNick == null || realNick.isBlank()) {
                            realNick = "Unknown";
                        }

                        userDisplay = customNick + "\n" + uuid + "\n" + realNick;

                        // 예전 기록에서 depositor-name이 cashNick과 같게 저장된 경우,
                        // 웹 표시만이라도 현재 커스텀닉으로 보정.
                        if (depositorName == null || depositorName.isBlank() || depositorName.equals(cashNick)) {
                            depositorName = customNick;
                        }
                    }
                }

                list.add(new RecordView(
                        id,
                        receivedAt,
                        amount,
                        depositorName == null ? "" : depositorName,
                        cashNick == null ? "" : cashNick,
                        playerUuidText == null ? "" : playerUuidText,
                        matched,
                        userDisplay,
                        success,
                        message == null ? "" : message,
                        smsDbId == null ? "" : smsDbId,
                        smsDateRaw == null ? "" : smsDateRaw,
                        rawText == null ? "" : rawText
                ));
            }
        }

        list.sort(Comparator.comparingInt(RecordView::id).reversed());

        return list;
    }

    private boolean isValidToken(String requestToken) {
        return token != null
                && !token.isBlank()
                && !"여기에_토큰_넣기".equals(token)
                && token.equals(requestToken);
    }

    private String getQueryParam(String query, String key) {
        if (query == null || query.isBlank()) return null;

        String[] parts = query.split("&");

        for (String part : parts) {
            String[] kv = part.split("=", 2);

            if (kv.length != 2) continue;

            String k = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
            String v = URLDecoder.decode(kv[1], StandardCharsets.UTF_8);

            if (key.equals(k)) {
                return v;
            }
        }

        return null;
    }

    private void sendText(HttpExchange exchange, int status, String text) throws IOException {
        byte[] bytes = text.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set("Content-Type", "text/plain; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);

        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private String escapeHtml(String s) {
        if (s == null) return "";

        return s
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;")
                .replace("'", "&#39;");
    }

    private String formatMoney(int amount) {
        if (amount <= 0) return "-";
        return MONEY_FORMAT.format(amount) + "원";
    }

    private int parseIntOrDefault(String text, int def) {
        try {
            return Integer.parseInt(text);
        } catch (Exception e) {
            return def;
        }
    }

    private UUID parseUuid(String text) {
        if (text == null || text.isBlank()) return null;

        try {
            return UUID.fromString(text);
        } catch (Exception e) {
            return null;
        }
    }

    private record SmsDeposit(
            int amount,
            String cashNick,
            String rawText,
            String smsDbId,
            String smsDateRaw
    ) {
    }

    private record CashGiveResult(
            boolean success,
            UUID playerUuid,
            String message
    ) {
        static CashGiveResult success(UUID playerUuid, String message) {
            return new CashGiveResult(true, playerUuid, message);
        }

        static CashGiveResult fail(UUID playerUuid, String message) {
            return new CashGiveResult(false, playerUuid, message);
        }
    }

    private record RecordView(
            int id,
            String receivedAt,
            int amount,
            String depositorName,
            String cashNick,
            String playerUuid,
            boolean matched,
            String userDisplay,
            boolean cashGiveSuccess,
            String message,
            String smsDbId,
            String smsDateRaw,
            String rawText
    ) {
    }

    private record ParsedWrongDepositInput(
            int month,
            int day,
            int hour,
            int minute,
            String cashNick,
            int amount
    ) {
    }

    public record WrongDepositFindResult(
            WrongDepositFindStatus status,
            int amount
    ) {
        static WrongDepositFindResult success(int amount) {
            return new WrongDepositFindResult(WrongDepositFindStatus.SUCCESS, amount);
        }

        static WrongDepositFindResult invalidInput() {
            return new WrongDepositFindResult(WrongDepositFindStatus.INVALID_INPUT, 0);
        }

        static WrongDepositFindResult notFound() {
            return new WrongDepositFindResult(WrongDepositFindStatus.NOT_FOUND, 0);
        }

        static WrongDepositFindResult payFailed(int amount) {
            return new WrongDepositFindResult(WrongDepositFindStatus.PAY_FAILED, amount);
        }
    }

    public enum WrongDepositFindStatus {
        SUCCESS,
        INVALID_INPUT,
        NOT_FOUND,
        PAY_FAILED
    }
}
