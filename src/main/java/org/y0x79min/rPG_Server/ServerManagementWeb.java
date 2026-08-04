package org.y0x79min.rPG_Server;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.kyori.adventure.text.Component;
import org.bukkit.BanEntry;
import org.bukkit.BanList;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.awt.Desktop;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Date;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

public final class ServerManagementWeb implements Listener {

    private static final int DEFAULT_PORT = 3132;
    private static final int CHAT_LIMIT = 100;
    private static final String ACCESS_TOKEN = "<WEB_MANAGEMENT_ACCESS_TOKEN>";
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.of("Asia/Seoul"));

    private final RPG_Server plugin;
    private final ArrayDeque<ChatLine> recentChats = new ArrayDeque<>();
    private HttpServer server;
    private int port;

    public ServerManagementWeb(RPG_Server plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (server != null)
            return;

        port = plugin.getConfig().getInt("server-management-web.port", DEFAULT_PORT);

        try {
            server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 0);
            server.createContext("/", this::handleIndex);
            server.createContext("/api/dashboard", this::handleDashboard);
            server.createContext("/api/chat", this::handleChat);
            server.createContext("/api/profile", this::handleProfile);
            server.createContext("/api/cash", this::handleCash);
            server.createContext("/api/moderation", this::handleModeration);
            server.createContext("/api/bans", this::handleBans);
            server.setExecutor(Executors.newFixedThreadPool(4));
            server.start();

            Bukkit.getPluginManager().registerEvents(this, plugin);

            String url = "http://127.0.0.1:" + port + "/?token=" + url(ACCESS_TOKEN);
            plugin.getLogger().info("[ServerManagementWeb] started: " + url);
            openBrowser(url);
        } catch (IOException ex) {
            plugin.getLogger().severe("[ServerManagementWeb] start failed: " + ex.getMessage());
            server = null;
        }
    }

    public void stop() {
        if (server == null)
            return;
        server.stop(0);
        server = null;
        plugin.getLogger().info("[ServerManagementWeb] stopped");
    }

    @EventHandler
    public void onChat(AsyncChatEvent event) {
        String message = PlainTextComponentSerializer.plainText().serialize(event.message());
        Player player = event.getPlayer();
        String custom = displayName(player.getUniqueId(), player.getName());
        synchronized (recentChats) {
            recentChats.addFirst(
                    new ChatLine(System.currentTimeMillis(), player.getUniqueId(), player.getName(), custom, message));
            while (recentChats.size() > CHAT_LIMIT)
                recentChats.removeLast();
        }
    }

    private void handleIndex(HttpExchange exchange) throws IOException {
        if (!authorized(exchange))
            return;

        if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendText(exchange, 405, "GET only");
            return;
        }

        try (InputStream in = plugin.getResource("server-management.html")) {
            if (in == null) {
                sendText(exchange, 404, "server-management.html not found");
                return;
            }
            byte[] bytes = in.readAllBytes();
            send(exchange, 200, "text/html; charset=utf-8", bytes);
        }
    }

    private void handleDashboard(HttpExchange exchange) throws IOException {
        if (!authorized(exchange))
            return;
        sendJson(exchange, sync(this::dashboardJson));
    }

    private void handleChat(HttpExchange exchange) throws IOException {
        if (!authorized(exchange))
            return;

        StringBuilder sb = new StringBuilder();
        sb.append("{\"items\":[");
        synchronized (recentChats) {
            boolean first = true;
            for (ChatLine line : recentChats) {
                if (!first)
                    sb.append(',');
                first = false;
                sb.append("{\"time\":\"").append(json(TIME.format(Instant.ofEpochMilli(line.time())))).append("\",")
                        .append("\"uuid\":\"").append(line.uuid()).append("\",")
                        .append("\"name\":\"").append(json(line.name())).append("\",")
                        .append("\"custom\":\"").append(json(line.custom())).append("\",")
                        .append("\"message\":\"").append(json(line.message())).append("\"}");
            }
        }
        sb.append("]}");
        sendJson(exchange, sb.toString());
    }

    private void handleProfile(HttpExchange exchange) throws IOException {
        if (!authorized(exchange))
            return;

        String uuidText = queryParam(exchange.getRequestURI().getRawQuery(), "uuid");
        UUID uuid = parseUuid(uuidText);
        if (uuid == null) {
            sendJson(exchange, "{\"error\":\"invalid uuid\"}");
            return;
        }
        sendJson(exchange, sync(() -> profileJson(uuid)));
    }

    private void handleCash(HttpExchange exchange) throws IOException {
        if (!authorized(exchange))
            return;

        String html = sync(() -> plugin.getCashweb() == null ? "<p>CashWeb is not ready.</p>"
                : plugin.getCashweb().buildManagementCashHtml());
        send(exchange, 200, "text/html; charset=utf-8", html.getBytes(StandardCharsets.UTF_8));
    }

    private void handleModeration(HttpExchange exchange) throws IOException {
        if (!authorized(exchange))
            return;

        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendText(exchange, 405, "POST only");
            return;
        }

        Map<String, String> body = formParams(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
        String action = body.getOrDefault("action", "");
        UUID uuid = parseUuid(body.get("uuid"));
        if (uuid == null) {
            sendJson(exchange, "{\"ok\":false,\"error\":\"invalid uuid\"}");
            return;
        }

        sendJson(exchange, sync(() -> moderationActionJson(action, uuid)));
    }

    private void handleBans(HttpExchange exchange) throws IOException {
        if (!authorized(exchange))
            return;

        sendJson(exchange, sync(this::bansJson));
    }

    private String dashboardJson() {
        Runtime runtime = Runtime.getRuntime();
        long used = runtime.totalMemory() - runtime.freeMemory();
        long max = runtime.maxMemory();
        double[] tps = Bukkit.getTPS();

        StringBuilder sb = new StringBuilder();
        sb.append("{");
        sb.append("\"online\":").append(Bukkit.getOnlinePlayers().size()).append(",");
        sb.append("\"maxPlayers\":").append(Bukkit.getMaxPlayers()).append(",");
        sb.append("\"tps\":").append(String.format(java.util.Locale.US, "%.2f", tps.length > 0 ? tps[0] : 20.0))
                .append(",");
        sb.append("\"memoryUsed\":\"").append(json(formatBytes(used))).append("\",");
        sb.append("\"memoryMax\":\"").append(json(formatBytes(max))).append("\",");
        sb.append("\"players\":[");

        boolean first = true;
        for (Player player : Bukkit.getOnlinePlayers()) {
            PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
            if (!first)
                sb.append(',');
            first = false;
            sb.append("{")
                    .append("\"uuid\":\"").append(player.getUniqueId()).append("\",")
                    .append("\"name\":\"").append(json(player.getName())).append("\",")
                    .append("\"real\":\"").append(json(realName(player.getUniqueId(), player.getName()))).append("\",")
                    .append("\"custom\":\"").append(json(displayName(player.getUniqueId(), player.getName())))
                    .append("\",")
                    .append("\"world\":\"").append(json(player.getWorld().getName())).append("\",")
                    .append("\"level\":").append(state == null ? 0 : state.getLevel()).append(",")
                    .append("\"power\":").append(state == null ? 0 : Math.round(state.getDisplayPower()))
                    .append("}");
        }
        sb.append("]}");
        return sb.toString();
    }

    private String moderationActionJson(String action, UUID uuid) {
        PlayerInfoManager info = plugin.getPlayerInfoManager();
        String realName = realName(uuid, "");
        String customName = displayName(uuid, realName == null || realName.isBlank() ? uuid.toString() : realName);
        Player online = Bukkit.getPlayer(uuid);

        if ("kick".equalsIgnoreCase(action)) {
            if (online == null || !online.isOnline()) {
                return "{\"ok\":false,\"error\":\"offline\"}";
            }
            online.kick(Component.text("관리자에 의해 추방되었습니다."));
            return "{\"ok\":true,\"message\":\"kicked\",\"name\":\"" + json(customName) + "\"}";
        }

        if ("ban".equalsIgnoreCase(action)) {
            if ((realName == null || realName.isBlank()) && online != null) {
                realName = online.getName();
            }
            if (realName == null || realName.isBlank()) {
                realName = info == null ? null : info.getRealNickname(uuid);
            }
            if (realName == null || realName.isBlank()) {
                return "{\"ok\":false,\"error\":\"missing real name\"}";
            }

            String commandLine = "ban " + realName + " 웹 관리자 밴";
            if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(), commandLine)) {
                return "{\"ok\":false,\"error\":\"ban failed\"}";
            }
            if (online != null && online.isOnline()) {
                online.kick(Component.text("관리자에 의해 밴 처리되었습니다."));
            }
            return "{\"ok\":true,\"message\":\"banned\",\"name\":\"" + json(customName) + "\"}";
        }

        return "{\"ok\":false,\"error\":\"unknown action\"}";
    }

    private String bansJson() {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"items\":[");

        boolean first = true;
        for (BanEntry entry : Bukkit.getBanList(BanList.Type.NAME).getBanEntries()) {
            if (!first)
                sb.append(',');
            first = false;

            String realName = entry.getTarget();
            UUID uuid = uuidByRealName(realName);
            String custom = uuid == null ? "" : displayName(uuid, realName);

            sb.append("{")
                    .append("\"name\":\"").append(json(realName)).append("\",")
                    .append("\"custom\":\"").append(json(custom)).append("\",")
                    .append("\"reason\":\"").append(json(entry.getReason())).append("\",")
                    .append("\"source\":\"").append(json(entry.getSource())).append("\",")
                    .append("\"created\":\"").append(json(formatDate(entry.getCreated()))).append("\",")
                    .append("\"expires\":\"").append(json(formatDate(entry.getExpiration()))).append("\"")
                    .append("}");
        }

        sb.append("]}");
        return sb.toString();
    }

    private String profileJson(UUID uuid) {
        Player player = Bukkit.getPlayer(uuid);
        if (player == null || !player.isOnline()) {
            return "{\"error\":\"offline\"}";
        }
        return "{\"html\":\"" + json(ProfileViewManager.buildWebProfileHtml(plugin, player)) + "\"}";
    }

    private <T> T sync(Supplier<T> supplier) {
        if (Bukkit.isPrimaryThread())
            return supplier.get();
        try {
            return Bukkit.getScheduler().callSyncMethod(plugin, supplier::get).get(3, TimeUnit.SECONDS);
        } catch (Exception ex) {
            throw new RuntimeException(ex);
        }
    }

    private boolean authorized(HttpExchange exchange) {
        String requestToken = queryParam(exchange.getRequestURI().getRawQuery(), "token");
        if (ACCESS_TOKEN.equals(requestToken))
            return true;

        exchange.close();
        return false;
    }

    private String displayName(UUID uuid, String fallback) {
        try {
            String custom = plugin.getPlayerInfoManager().getDisplayNickname(uuid);
            return custom == null || custom.isBlank() ? fallback : custom;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private String realName(UUID uuid, String fallback) {
        try {
            String real = plugin.getPlayerInfoManager().getRealNickname(uuid);
            return real == null || real.isBlank() ? fallback : real;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private UUID uuidByRealName(String realName) {
        try {
            PlayerInfoManager info = plugin.getPlayerInfoManager();
            if (info == null)
                return null;

            UUID uuid = info.getUuidByRealNickname(realName);
            if (uuid != null)
                return uuid;

            Player online = Bukkit.getPlayerExact(realName);
            return online == null ? null : online.getUniqueId();
        } catch (Exception ignored) {
            return null;
        }
    }

    private void openBrowser(String url) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
            }
        } catch (Exception ignored) {
        }
    }

    private String queryParam(String query, String key) {
        if (query == null || query.isBlank())
            return null;
        for (String part : query.split("&")) {
            String[] kv = part.split("=", 2);
            if (kv.length != 2)
                continue;
            String k = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
            if (key.equals(k))
                return URLDecoder.decode(kv[1], StandardCharsets.UTF_8);
        }
        return null;
    }

    private Map<String, String> formParams(String body) {
        java.util.HashMap<String, String> out = new java.util.HashMap<>();
        if (body == null || body.isBlank())
            return out;

        for (String part : body.split("&")) {
            String[] kv = part.split("=", 2);
            if (kv.length == 0 || kv[0].isBlank())
                continue;
            String key = URLDecoder.decode(kv[0], StandardCharsets.UTF_8);
            String value = kv.length == 2 ? URLDecoder.decode(kv[1], StandardCharsets.UTF_8) : "";
            out.put(key, value);
        }
        return out;
    }

    private UUID parseUuid(String text) {
        if (text == null || text.isBlank())
            return null;
        try {
            return UUID.fromString(text);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private String formatBytes(long bytes) {
        double mb = bytes / 1024.0 / 1024.0;
        return String.format(java.util.Locale.US, "%.1f MB", mb);
    }

    private String formatDate(Date date) {
        return date == null ? "영구" : TIME.format(date.toInstant());
    }

    private void sendJson(HttpExchange exchange, String json) throws IOException {
        send(exchange, 200, "application/json; charset=utf-8", json.getBytes(StandardCharsets.UTF_8));
    }

    private void sendText(HttpExchange exchange, int status, String text) throws IOException {
        send(exchange, status, "text/plain; charset=utf-8", text.getBytes(StandardCharsets.UTF_8));
    }

    private void send(HttpExchange exchange, int status, String contentType, byte[] bytes) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    private String json(String value) {
        if (value == null)
            return "";
        return value.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "");
    }

    private String url(String value) {
        return java.net.URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8);
    }

    private record ChatLine(long time, UUID uuid, String name, String custom, String message) {
    }
}
