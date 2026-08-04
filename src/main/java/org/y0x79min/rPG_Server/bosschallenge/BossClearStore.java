package org.y0x79min.rPG_Server.bosschallenge;

import org.bukkit.Bukkit;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.database.BossChallengeClearRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.WeekFields;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public class BossClearStore {
    private static final ZoneId ZONE = ZoneId.systemDefault();
    private static final long CACHE_TTL_MILLIS = 5_000L;
    private static final String META_LAST_WEEKLY_RESET_KEY = "last_weekly_reset_key";

    private final RPG_Server plugin;
    private final BossChallengeClearRepository repository;
    private final Map<UUID, CachedClears> playerCache = new ConcurrentHashMap<>();
    private final Map<UUID, CompletableFuture<Map<String, Long>>> inFlightLoads = new ConcurrentHashMap<>();
    private final Map<String, BossChallengeManager.ResetPolicy> bossModes = new ConcurrentHashMap<>();
    private volatile String lastWeeklyResetKey = "";

    public BossClearStore(RPG_Server plugin) {
        this.plugin = plugin;
        this.repository = plugin.getDatabaseManager().bossChallengeClears();
        this.lastWeeklyResetKey = repository.getMeta(META_LAST_WEEKLY_RESET_KEY);
    }

    public boolean hasFreshCache(UUID player) {
        CachedClears cached = playerCache.get(player);
        return cached != null && System.currentTimeMillis() - cached.loadedAtMillis <= CACHE_TTL_MILLIS;
    }

    public void invalidate(UUID player) {
        if (player == null) {
            return;
        }
        playerCache.remove(player);
        inFlightLoads.remove(player);
    }

    public CompletableFuture<Map<String, Long>> loadPlayerClearsAsync(UUID player) {
        if (player == null) {
            return CompletableFuture.completedFuture(Map.of());
        }

        CachedClears cached = playerCache.get(player);
        if (cached != null && System.currentTimeMillis() - cached.loadedAtMillis <= CACHE_TTL_MILLIS) {
            return CompletableFuture.completedFuture(cached.clears);
        }

        return inFlightLoads.computeIfAbsent(player, uuid -> {
            CompletableFuture<Map<String, Long>> future = new CompletableFuture<>();
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                try {
                    Map<String, Long> loaded = Map.copyOf(repository.loadPlayerClears(uuid));
                    playerCache.put(uuid, new CachedClears(loaded, System.currentTimeMillis()));
                    future.complete(loaded);
                } catch (Throwable throwable) {
                    plugin.getLogger().warning("[BossChallenge] 클리어 기록 로드 실패: " + throwable.getMessage());
                    future.completeExceptionally(throwable);
                } finally {
                    inFlightLoads.remove(uuid);
                }
            });
            return future;
        });
    }

    public CompletableFuture<Boolean> canEnterFreshAsync(UUID player, BossChallengeManager.BossDefinition def) {
        if (player == null || def == null) {
            return CompletableFuture.completedFuture(false);
        }

        CompletableFuture<Boolean> future = new CompletableFuture<>();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                Map<String, Long> loaded = new HashMap<>(repository.loadPlayerClears(player));
                playerCache.put(player, new CachedClears(Map.copyOf(loaded), System.currentTimeMillis()));
                future.complete(canEnterFromLast(loaded.get(def.id()), def));
            } catch (Throwable throwable) {
                plugin.getLogger().warning("[BossChallenge] 입장 기록 확인 실패: " + throwable.getMessage());
                future.complete(false);
            }
        });
        return future;
    }

    public CompletableFuture<Boolean> canEnterAllFreshAsync(Collection<UUID> players,
                                                           BossChallengeManager.BossDefinition def) {
        if (players == null || players.isEmpty() || def == null) {
            return CompletableFuture.completedFuture(false);
        }

        CompletableFuture<?>[] checks = players.stream()
                .map(uuid -> canEnterFreshAsync(uuid, def))
                .toArray(CompletableFuture[]::new);

        return CompletableFuture.allOf(checks).thenApply(ignored -> {
            for (CompletableFuture<?> check : checks) {
                if (!Boolean.TRUE.equals(check.join())) {
                    return false;
                }
            }
            return true;
        });
    }

    public Long getLastClear(UUID player, String bossId) {
        CachedClears cached = playerCache.get(player);
        if (cached == null) {
            return null;
        }
        return cached.clears.get(bossId);
    }

    public void markClear(UUID player, String bossId, long epochMillis) {
        if (player == null || bossId == null || bossId.isBlank() || epochMillis <= 0L) {
            return;
        }

        playerCache.compute(player, (uuid, cached) -> {
            Map<String, Long> next = new HashMap<>(cached == null ? Map.of() : cached.clears);
            next.put(bossId, epochMillis);
            return new CachedClears(Map.copyOf(next), System.currentTimeMillis());
        });

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                repository.markClear(player, bossId, epochMillis);
            } catch (Throwable throwable) {
                plugin.getLogger().warning("[BossChallenge] 클리어 기록 저장 실패: " + throwable.getMessage());
            }
        });
    }

    public void clearWeeklyRecords() {
        Set<String> weeklyBossIds = new HashSet<>();
        for (Map.Entry<String, BossChallengeManager.ResetPolicy> entry : bossModes.entrySet()) {
            if (entry.getValue() == BossChallengeManager.ResetPolicy.WEEKLY) {
                weeklyBossIds.add(entry.getKey());
            }
        }
        if (weeklyBossIds.isEmpty()) {
            return;
        }

        for (UUID uuid : playerCache.keySet()) {
            playerCache.computeIfPresent(uuid, (ignored, cached) -> {
                Map<String, Long> next = new HashMap<>(cached.clears);
                for (String bossId : weeklyBossIds) {
                    next.remove(bossId);
                }
                return new CachedClears(Map.copyOf(next), System.currentTimeMillis());
            });
        }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                repository.deleteBossClears(weeklyBossIds);
            } catch (Throwable throwable) {
                plugin.getLogger().warning("[BossChallenge] 주간 클리어 초기화 실패: " + throwable.getMessage());
            }
        });
    }

    public void setBossMode(String bossId, BossChallengeManager.ResetPolicy mode) {
        if (bossId == null || bossId.isBlank() || mode == null) {
            return;
        }
        bossModes.put(bossId, mode);
    }

    public boolean canEnter(UUID player, BossChallengeManager.BossDefinition def) {
        if (player == null || def == null || !hasFreshCache(player)) {
            return false;
        }
        return canEnterFromLast(getLastClear(player, def.id()), def);
    }

    public String getClearText(UUID player, String bossId) {
        Long last = getLastClear(player, bossId);
        if (last == null) return "미클리어";
        return LocalDate.ofInstant(Instant.ofEpochMilli(last), ZONE).toString();
    }

    public void setLastWeeklyResetKey(String key) {
        lastWeeklyResetKey = key == null ? "" : key;
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                repository.setMeta(META_LAST_WEEKLY_RESET_KEY, lastWeeklyResetKey);
            } catch (Throwable throwable) {
                plugin.getLogger().warning("[BossChallenge] 주간 초기화 키 저장 실패: " + throwable.getMessage());
            }
        });
    }

    public String getLastWeeklyResetKey() {
        return lastWeeklyResetKey == null ? "" : lastWeeklyResetKey;
    }

    public void save() {
    }

    private boolean canEnterFromLast(Long last, BossChallengeManager.BossDefinition def) {
        if (last == null) return true;

        Instant lastInstant = Instant.ofEpochMilli(last);
        LocalDate nowDate = LocalDate.now(ZONE);
        LocalDate lastDate = LocalDate.ofInstant(lastInstant, ZONE);

        return switch (def.resetPolicy()) {
            case DAILY -> !nowDate.isEqual(lastDate);
            case WEEKLY -> {
                WeekFields wf = WeekFields.of(Locale.KOREA);
                int nowY = nowDate.get(wf.weekBasedYear());
                int nowW = nowDate.get(wf.weekOfWeekBasedYear());
                int lastY = lastDate.get(wf.weekBasedYear());
                int lastW = lastDate.get(wf.weekOfWeekBasedYear());
                yield nowY != lastY || nowW != lastW;
            }
            case MONTHLY -> !YearMonth.from(nowDate).equals(YearMonth.from(lastDate));
        };
    }

    private record CachedClears(Map<String, Long> clears, long loadedAtMillis) {
    }
}
