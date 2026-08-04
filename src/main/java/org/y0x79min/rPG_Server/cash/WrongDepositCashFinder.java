package org.y0x79min.rPG_Server.cash;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.RPG_Server;

import java.io.File;
import java.io.IOException;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.MonthDay;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class WrongDepositCashFinder {

    private final RPG_Server plugin;

    private static final ZoneId KOREA_ZONE = ZoneId.of("Asia/Seoul");

    /*
     * 네 캐시 입금 로그 파일명이 다르면 여기만 바꿔.
     * 예: cash-charge-log.yml / cash_deposit_logs.yml / cash.yml 등
     */
    private static final String CASH_LOG_FILE_NAME = "cash-charge-log.yml";

    private static final String WRONG_FIND_PREFIX = "[오입력 캐시찾기] ";

    public WrongDepositCashFinder(RPG_Server plugin) {
        this.plugin = plugin;
    }

    public FindResult findAndPay(Player player, String inputTime, String inputDepositorName, String inputAmountText) {
        ParsedInput parsed = parseInput(inputTime, inputDepositorName, inputAmountText);

        if (parsed == null) {
            return FindResult.invalidInput();
        }

        File file = new File(plugin.getDataFolder(), CASH_LOG_FILE_NAME);

        if (!file.exists()) {
            return FindResult.fileError();
        }

        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);

        List<String> paths = new ArrayList<>();
        collectSections(yml, "", paths);

        for (String path : paths) {
            ConfigurationSection section = yml.getConfigurationSection(path);
            if (section == null) continue;

            if (!looksLikeCashLog(section)) continue;

            boolean success = section.getBoolean("success", false);
            if (success) {
                continue;
            }

            int logAmount = readAmount(section);
            if (logAmount <= 0 || logAmount != parsed.amount()) {
                continue;
            }

            String logDepositorName = readDepositorName(section);
            if (!normalizeName(logDepositorName).equals(normalizeName(parsed.depositorName()))) {
                continue;
            }

            if (!isSameMinute(section, parsed.monthDay(), parsed.hour(), parsed.minute())) {
                continue;
            }

            String currentUuid = section.getString("player-uuid", "");
            if (currentUuid != null && !currentUuid.isBlank()) {
                return FindResult.alreadyProcessed(logAmount);
            }

            UUID uuid = player.getUniqueId();

            long beforeCash = plugin.getPlayerInfoManager().getCash(uuid);
            boolean paid = plugin.getPlayerInfoManager().addCash(uuid, logAmount);
            if (!paid) {
                return FindResult.payFailed(logAmount);
            }
            long afterCash = plugin.getPlayerInfoManager().getCash(uuid);
            if (plugin.getGameLogManager() != null) {
                plugin.getGameLogManager().cashCharge(uuid, player.getName(), logDepositorName, logAmount, beforeCash, afterCash, true);
            }

            section.set("player-uuid", uuid.toString());
            section.set("success", true);

            String oldMessage = section.getString("message", "");
            if (oldMessage == null) oldMessage = "";

            if (!oldMessage.startsWith(WRONG_FIND_PREFIX)) {
                section.set("message", WRONG_FIND_PREFIX + oldMessage);
            }

            section.set("wrong-depositor-find", true);
            section.set("wrong-depositor-find-player-name", player.getName());
            section.set("wrong-depositor-find-player-uuid", uuid.toString());
            section.set("wrong-depositor-find-at", System.currentTimeMillis());

            try {
                yml.save(file);
            } catch (IOException e) {
                plugin.getLogger().warning("[오입력 캐시찾기] 캐시 로그 저장 실패: " + e.getMessage());
                return FindResult.fileError();
            }

            return FindResult.success(logAmount);
        }

        return FindResult.notFound();
    }

    private ParsedInput parseInput(String inputTime, String depositorName, String amountText) {
        if (inputTime == null || depositorName == null || amountText == null) {
            return null;
        }

        String time = inputTime.trim();
        String name = depositorName.trim();
        String amountRaw = amountText.trim().replace(",", "").replace("원", "").replace(" ", "");

        if (time.isBlank() || name.isBlank() || amountRaw.isBlank()) {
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

            return new ParsedInput(MonthDay.of(month, day), hour, minute, name, amount);
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * yml 안의 모든 섹션 경로 수집.
     * 로그가 logs.xxx 형태든 deposits.xxx 형태든 최대한 찾게 함.
     */
    private void collectSections(ConfigurationSection section, String path, List<String> out) {
        for (String key : section.getKeys(false)) {
            String childPath = path.isBlank() ? key : path + "." + key;

            if (section.isConfigurationSection(key)) {
                out.add(childPath);
                ConfigurationSection child = section.getConfigurationSection(key);
                if (child != null) {
                    collectSections(child, childPath, out);
                }
            }
        }
    }

    /**
     * 캐시 로그처럼 보이는 섹션인지 확인.
     * 네 yml 필드명이 조금 달라도 최대한 잡도록 넓게 검사.
     */
    private boolean looksLikeCashLog(ConfigurationSection section) {
        boolean hasSuccess = section.contains("success");
        boolean hasAmount = section.contains("amount")
                || section.contains("cash")
                || section.contains("price")
                || section.contains("money");

        boolean hasDepositor = section.contains("depositorName")
                || section.contains("depositor-name")
                || section.contains("depositor")
                || section.contains("sender")
                || section.contains("name");

        return hasSuccess && hasAmount && hasDepositor;
    }

    private int readAmount(ConfigurationSection section) {
        String[] keys = {
                "amount",
                "cash",
                "price",
                "money"
        };

        for (String key : keys) {
            if (!section.contains(key)) continue;

            Object value = section.get(key);
            if (value instanceof Number number) {
                return number.intValue();
            }

            if (value instanceof String s) {
                try {
                    return Integer.parseInt(s.replace(",", "").replace("원", "").trim());
                } catch (NumberFormatException ignored) {
                }
            }
        }

        return -1;
    }

    private String readDepositorName(ConfigurationSection section) {
        String[] keys = {
                "depositorName",
                "depositor-name",
                "depositor",
                "sender",
                "name"
        };

        for (String key : keys) {
            String value = section.getString(key);
            if (value != null && !value.isBlank()) {
                return value;
            }
        }

        return "";
    }

    /**
     * 입력한 월/일/시/분과 로그 시간이 같은지 확인.
     * 우선 timestamp 계열 필드를 보고, 없으면 문자열 시간 필드도 확인.
     */
    private boolean isSameMinute(ConfigurationSection section, MonthDay inputMonthDay, int inputHour, int inputMinute) {
        Long millis = readMillis(section);

        if (millis != null && millis > 0) {
            LocalDateTime dateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), KOREA_ZONE);

            return dateTime.getMonthValue() == inputMonthDay.getMonthValue()
                    && dateTime.getDayOfMonth() == inputMonthDay.getDayOfMonth()
                    && dateTime.getHour() == inputHour
                    && dateTime.getMinute() == inputMinute;
        }

        String[] stringTimeKeys = {
                "time",
                "date",
                "receivedAt",
                "received-at",
                "createdAt",
                "created-at"
        };

        for (String key : stringTimeKeys) {
            String value = section.getString(key);
            if (value == null || value.isBlank()) continue;

            ParsedInputTime parsed = parseLooseTime(value);
            if (parsed == null) continue;

            if (parsed.monthDay().equals(inputMonthDay)
                    && parsed.hour() == inputHour
                    && parsed.minute() == inputMinute) {
                return true;
            }
        }

        return false;
    }

    private Long readMillis(ConfigurationSection section) {
        String[] keys = {
                "received-at",
                "receivedAt",
                "sms-date-raw",
                "smsDateRaw",
                "sms-date",
                "smsDate",
                "timestamp",
                "timeMillis",
                "created-at",
                "createdAt"
        };

        for (String key : keys) {
            if (!section.contains(key)) continue;

            Object value = section.get(key);

            if (value instanceof Number number) {
                return number.longValue();
            }

            if (value instanceof String s) {
                String raw = s.trim().replace("'", "").replace("\"", "");
                if (raw.matches("\\d+")) {
                    try {
                        return Long.parseLong(raw);
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }

        return null;
    }

    /**
     * 문자열 시간이 들어있는 경우 대충 파싱.
     * 예:
     * 05/18/16/30
     * 05-18 16:30
     * 2026-05-18 16:30
     */
    private ParsedInputTime parseLooseTime(String raw) {
        if (raw == null) return null;

        String[] split = raw.trim().split("[/\\-:.\\s]+");

        try {
            if (split.length >= 5) {
                int month = Integer.parseInt(split[1]);
                int day = Integer.parseInt(split[2]);
                int hour = Integer.parseInt(split[3]);
                int minute = Integer.parseInt(split[4]);
                return new ParsedInputTime(MonthDay.of(month, day), hour, minute);
            }

            if (split.length >= 4) {
                int month = Integer.parseInt(split[0]);
                int day = Integer.parseInt(split[1]);
                int hour = Integer.parseInt(split[2]);
                int minute = Integer.parseInt(split[3]);
                return new ParsedInputTime(MonthDay.of(month, day), hour, minute);
            }
        } catch (Exception ignored) {
        }

        return null;
    }

    private String normalizeName(String s) {
        if (s == null) return "";
        return s.trim().replace(" ", "").toUpperCase();
    }

    private record ParsedInput(
            MonthDay monthDay,
            int hour,
            int minute,
            String depositorName,
            int amount
    ) {
    }

    private record ParsedInputTime(
            MonthDay monthDay,
            int hour,
            int minute
    ) {
    }

    public record FindResult(
            Status status,
            int amount
    ) {
        public static FindResult success(int amount) {
            return new FindResult(Status.SUCCESS, amount);
        }

        public static FindResult invalidInput() {
            return new FindResult(Status.INVALID_INPUT, 0);
        }

        public static FindResult notFound() {
            return new FindResult(Status.NOT_FOUND, 0);
        }

        public static FindResult alreadyProcessed(int amount) {
            return new FindResult(Status.ALREADY_PROCESSED, amount);
        }

        public static FindResult payFailed(int amount) {
            return new FindResult(Status.PAY_FAILED, amount);
        }

        public static FindResult fileError() {
            return new FindResult(Status.FILE_ERROR, 0);
        }
    }

    public enum Status {
        SUCCESS,
        INVALID_INPUT,
        NOT_FOUND,
        ALREADY_PROCESSED,
        PAY_FAILED,
        FILE_ERROR
    }
}
