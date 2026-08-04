package org.y0x79min.rPG_Server.partyquest;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.type.Door;
import org.bukkit.entity.Bee;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Pillager;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Ravager;
import org.bukkit.entity.SkeletonHorse;
import org.bukkit.entity.Spider;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Vindicator;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.AchievementManager;
import org.y0x79min.rPG_Server.database.PartyQuestDataRepository;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.y0x79min.rPG_Server.island.VoidChunkGenerator;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterNameUtil;
import org.y0x79min.rPG_Server.mobs.MonsterStats;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class PartyQuestManager implements Listener {
    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();
    private static final String MAIN_WORLD = "world";
    public static final String PARTY_QUEST_WORLD = "PartyQuestWorld";
    private static final UUID PARTY_QUEST_NPC_UUID = UUID.fromString("6c521f39-acf0-2d47-9f83-2f7f7479ccc8");
    private static final int ROOM_SPACING = 1000;
    private static final int ESCAPE_FIRST_ROOM = 0;
    private static final int ESCAPE_LAST_ROOM = 50;
    private static final String QUEST_MOB_TAG = "partyquest_mob";
    private static final String HONEY_CAPTIVE_BEE_TAG = "honey_captive_bee";
    private static final String HONEY_ANGRY_BEE_TAG = "honey_angry_bee";
    private static final String HONEY_SEED_TAG = "honey_seed";

    private final RPG_Server plugin;
    private final PartyQuestDataRepository repository;
    private final Map<UUID, PartyQuestSession> sessions = new HashMap<>();
    private final Map<Integer, UUID> roomOccupants = new HashMap<>();
    private final Map<UUID, PartyQuestLobby> lobbies = new HashMap<>();
    private final Map<UUID, UUID> lobbyByPlayer = new HashMap<>();
    private final Set<UUID> respawningPlayers = new HashSet<>();
    private final Set<UUID> exitRespawnPlayers = new HashSet<>();
    private final Map<UUID, Location> allowedQuestTeleportDestinations = new HashMap<>();
    private final Map<UUID, ClearCountCache> clearCountCache = new ConcurrentHashMap<>();
    private final Map<UUID, CompletableFuture<Map<String, Integer>>> clearCountLoads = new ConcurrentHashMap<>();
    private final Map<UUID, Long> pendingMainDialogLoads = new HashMap<>();
    private long mainDialogLoadSequence = 0L;
    private final org.bukkit.NamespacedKey mobSessionKey;
    private final org.bukkit.NamespacedKey chestKeyItemKey;
    private final org.bukkit.NamespacedKey honeyHintRoomKey;
    private final org.bukkit.NamespacedKey honeySeedSessionKey;
    private final org.bukkit.NamespacedKey pyramidKeySpiderKey;
    private final EscapePrisonQuest escapeQuest;
    private final HoneyBeeRescueQuest honeyQuest;
    private final PyramidTreasureQuest pyramidQuest;

    private BukkitTask tickerTask;
    private static final long CLEAR_CACHE_TTL_MILLIS = 5_000L;

    public PartyQuestManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.repository = plugin.getDatabaseManager().partyQuests();
        this.mobSessionKey = new org.bukkit.NamespacedKey(plugin, "partyquest_session");
        this.chestKeyItemKey = new org.bukkit.NamespacedKey(plugin, "partyquest_stage2_key");
        this.honeyHintRoomKey = new org.bukkit.NamespacedKey(plugin, "partyquest_honey_hint_room");
        this.honeySeedSessionKey = new org.bukkit.NamespacedKey(plugin, "partyquest_honey_seed_session");
        this.pyramidKeySpiderKey = new org.bukkit.NamespacedKey(plugin, "partyquest_pyramid_key_spider");
        this.escapeQuest = new EscapePrisonQuest(chestKeyItemKey);
        this.honeyQuest = new HoneyBeeRescueQuest();
        this.pyramidQuest = new PyramidTreasureQuest();
        ensureWorld();
        startTicker();
    }

    private CompletableFuture<Map<String, Integer>> loadClearCountsAsync(UUID playerId) {
        if (playerId == null) {
            return CompletableFuture.completedFuture(Map.of());
        }

        ClearCountCache cached = clearCountCache.get(playerId);
        if (cached != null && today().equals(cached.date)
                && System.currentTimeMillis() - cached.loadedAtMillis <= CLEAR_CACHE_TTL_MILLIS) {
            return CompletableFuture.completedFuture(cached.counts);
        }

        return clearCountLoads.computeIfAbsent(playerId, uuid -> {
            CompletableFuture<Map<String, Integer>> future = new CompletableFuture<>();
            Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
                try {
                    Map<String, Integer> counts = new HashMap<>();
                    String date = today();
                    counts.put(EscapePrisonQuest.ID, repository.getClearCount(uuid, EscapePrisonQuest.ID, date));
                    counts.put(HoneyBeeRescueQuest.ID, repository.getClearCount(uuid, HoneyBeeRescueQuest.ID, date));
                    counts.put(PyramidTreasureQuest.ID, repository.getClearCount(uuid, PyramidTreasureQuest.ID, date));
                    Map<String, Integer> immutable = Map.copyOf(counts);
                    clearCountCache.put(uuid, new ClearCountCache(date, immutable, System.currentTimeMillis()));
                    future.complete(immutable);
                } catch (Throwable throwable) {
                    plugin.getLogger().warning("[PartyQuest] 클리어 횟수 로드 실패: " + throwable.getMessage());
                    future.completeExceptionally(throwable);
                } finally {
                    clearCountLoads.remove(uuid);
                }
            });
            return future;
        });
    }

    private boolean hasFreshClearCountCache(UUID playerId) {
        ClearCountCache cached = clearCountCache.get(playerId);
        return cached != null && today().equals(cached.date)
                && System.currentTimeMillis() - cached.loadedAtMillis <= CLEAR_CACHE_TTL_MILLIS;
    }

    private int cachedClearCount(UUID playerId, String questId) {
        ClearCountCache cached = clearCountCache.get(playerId);
        if (cached == null || !today().equals(cached.date)) {
            return 0;
        }
        return Math.max(0, cached.counts.getOrDefault(questId, 0));
    }

    private void recordClearAsync(UUID playerId, String questId, int limit) {
        if (playerId == null || questId == null || questId.isBlank()) {
            return;
        }
        clearCountCache.compute(playerId, (uuid, cached) -> {
            String date = today();
            Map<String, Integer> counts = new HashMap<>(cached == null || !date.equals(cached.date)
                    ? Map.of()
                    : cached.counts);
            counts.put(questId, Math.min(limit, counts.getOrDefault(questId, 0) + 1));
            return new ClearCountCache(date, Map.copyOf(counts), System.currentTimeMillis());
        });
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                repository.tryAddClear(playerId, questId, today(), limit);
            } catch (Throwable throwable) {
                plugin.getLogger().warning("[PartyQuest] 클리어 횟수 저장 실패: " + throwable.getMessage());
            }
        });
    }

    private void withFreshClearAllowed(Player player, String questId, Runnable allowed) {
        if (player == null || questId == null || allowed == null) {
            return;
        }
        if (!canPrepareLocal(player, questId, true)) {
            return;
        }
        loadClearCountsAsync(player.getUniqueId()).whenComplete((ignored, throwable) -> Bukkit.getScheduler()
                .runTask(plugin, () -> {
                    if (!player.isOnline()) {
                        return;
                    }
                    if (throwable != null || cachedClearCount(player.getUniqueId(), questId) >= dailyLimit(questId)) {
                        player.sendMessage("§c오늘 " + questName(questId) + " 클리어 제한을 모두 사용했습니다.");
                        return;
                    }
                    if (!canPrepareLocal(player, questId, true)) {
                        return;
                    }
                    allowed.run();
                }));
    }

    private void withFreshClearAllowed(List<UUID> memberIds, String questId, Runnable allowed, Runnable denied) {
        if (memberIds == null || memberIds.isEmpty() || questId == null || allowed == null) {
            return;
        }
        List<CompletableFuture<Map<String, Integer>>> futures = new ArrayList<>();
        for (UUID uuid : memberIds) {
            Player member = Bukkit.getPlayer(uuid);
            if (member == null || !member.isOnline() || !canPrepareLocal(member, questId, true)) {
                if (denied != null) {
                    denied.run();
                }
                return;
            }
            futures.add(loadClearCountsAsync(uuid));
        }
        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).whenComplete((ignored, throwable) ->
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (throwable != null) {
                        if (denied != null) {
                            denied.run();
                        }
                        return;
                    }
                    for (UUID uuid : memberIds) {
                        Player member = Bukkit.getPlayer(uuid);
                        if (member == null || !member.isOnline() || !canPrepare(member, questId, true)) {
                            if (denied != null) {
                                denied.run();
                            }
                            return;
                        }
                    }
                    allowed.run();
                }));
    }

    public void shutdown() {
        for (PartyQuestLobby lobby : new ArrayList<>(lobbies.values())) {
            closeLobby(lobby, "서버가 종료되어 파티퀘스트 모집방이 해제되었습니다.");
        }
        for (PartyQuestSession session : new HashSet<>(sessions.values())) {
            endSession(session, "파티퀘스트가 종료되었습니다.", true, true);
        }
        if (tickerTask != null) {
            tickerTask.cancel();
            tickerTask = null;
        }
    }

    public boolean isInPartyQuest(Player player) {
        return player != null && sessions.containsKey(player.getUniqueId());
    }

    public boolean isInLobby(UUID uuid) {
        return uuid != null && currentLobby(uuid) != null;
    }

    public boolean isInPartyQuestWorld(World world) {
        return world != null && PARTY_QUEST_WORLD.equals(world.getName());
    }

    public boolean isRestrictedEscapeSkill(Player player) {
        return player != null && sessions.containsKey(player.getUniqueId());
    }

    public boolean handleQuestMobDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof LivingEntity living)) {
            return false;
        }
        String sessionRaw = living.getPersistentDataContainer().get(mobSessionKey, PersistentDataType.STRING);
        if (sessionRaw == null) {
            return false;
        }
        PartyQuestSession session = sessionById(sessionRaw);
        event.getDrops().clear();
        event.setDroppedExp(0);
        plugin.getMonsterManager().removeInstance(living);

        if (session == null || session.ending) {
            return true;
        }

        session.mobs.remove(living.getUniqueId());
        if (PyramidTreasureQuest.ID.equals(session.questId)) {
            session.pyramidWaveLanes.remove(living.getUniqueId());
            session.pyramidWaveNextMoveAt.remove(living.getUniqueId());
            session.pyramidWaveSteps.remove(living.getUniqueId());
            if (living.getScoreboardTags().contains(PyramidTreasureQuest.TREASURE_SPIDER_TAG)) {
                Player killer = living.getKiller();
                if (killer != null && sessions.get(killer.getUniqueId()) == session) {
                    int exp = applyExpGain(killer, PyramidTreasureQuest.TREASURE_SPIDER_EXP);
                    plugin.getPlayerStateManager().addFixedExp(killer, exp);
                    killer.sendActionBar(Component.text("보물거미 처치 경험치 +" + exp, NamedTextColor.AQUA));
                }
                Byte keySpider = living.getPersistentDataContainer()
                        .get(pyramidKeySpiderKey, PersistentDataType.BYTE);
                if (keySpider != null && keySpider == (byte) 1 && !session.pyramidKeyFound) {
                    session.pyramidKeyFound = true;
                    showPyramidKeyFound(session, living.getLocation());
                    updateProgressBar(session);
                }
            }
            updatePyramidStatueBar(session);
            return true;
        }
        if (HoneyBeeRescueQuest.ID.equals(session.questId)) {
            if (session.stage == 1 && living.getType() == EntityType.ZOMBIFIED_PIGLIN) {
                Integer roomIndex = living.getPersistentDataContainer()
                        .get(honeyHintRoomKey, PersistentDataType.INTEGER);
                if (roomIndex != null && roomIndex >= 0 && roomIndex < 4
                        && ThreadLocalRandom.current().nextDouble() < 0.05) {
                    showHoneyPasswordHint(session, living.getLocation(), roomIndex);
                }
                if (roomIndex != null) {
                    scheduleHoneyGuardRespawn(session, roomIndex);
                }
            } else if (session.stage == 2 && living.getType() == EntityType.BEE) {
                plugin.getMonsterManager().removeInstance(living);
            }
            return true;
        }
        if (session.stage == 1 && living.getType() == EntityType.VINDICATOR) {
            if (ThreadLocalRandom.current().nextDouble() < 0.12) {
                session.stageKeys++;
                showFloatingKey(living.getLocation(), Material.TRIAL_KEY, "+1");
                updateProgressBar(session);
            }
            scheduleStageOneRespawn(session);
        } else if (session.stage == 2 && living.getType() == EntityType.PILLAGER) {
            showStageTwoHintOnly(session, living.getLocation());
            if (!session.stage2KeyFound) {
                scheduleStageTwoRespawn(session);
            }
        } else if (session.stage == 3 && living.getType() == EntityType.RAVAGER) {
            handleRavagerDeath(session, living.getLocation(), living.getScoreboardTags().contains("pq_blue_guardian"));
        }
        return true;
    }

    public boolean handleInvalidDamageTarget(Player attacker, LivingEntity target) {
        if (isHoneyFlowerCarryBlocked(attacker)) {
            attacker.sendActionBar(Component.text("꽃을 들고있는 동안에는 공격할 수 없습니다.", NamedTextColor.RED));
            return true;
        }
        if (target == null) {
            return false;
        }
        String sessionRaw = target.getPersistentDataContainer().get(mobSessionKey, PersistentDataType.STRING);
        if (sessionRaw == null) {
            return false;
        }
        PartyQuestSession session = sessionById(sessionRaw);
        if (session == null) {
            return true;
        }
        if (PyramidTreasureQuest.ID.equals(session.questId)) {
            return attacker == null || sessions.get(attacker.getUniqueId()) != session;
        }
        if (HoneyBeeRescueQuest.ID.equals(session.questId)) {
            if (target.getScoreboardTags().contains(HONEY_CAPTIVE_BEE_TAG)) {
                return true;
            }
            return attacker == null || sessions.get(attacker.getUniqueId()) != session;
        }
        if (!EscapePrisonQuest.ID.equals(session.questId)) {
            return true;
        }
        if (attacker == null || sessions.get(attacker.getUniqueId()) != session) {
            return true;
        }
        Location attackerLoc = attacker.getLocation();
        if (session.stage == 1 && target.getType() == EntityType.VINDICATOR
                && attackerLoc.getZ() > session.slot.cz()) {
            attacker.sendActionBar(Component.text("유리벽 너머에서는 간수에게 피해를 줄 수 없습니다.", NamedTextColor.RED));
            return true;
        }
        if (session.stage == 2 && target.getType() == EntityType.PILLAGER) {
            int sx = session.slot.cx() + EscapePrisonQuest.STAGE_TWO_OFFSET_X;
            if (attackerLoc.getX() < sx + 2.0) {
                attacker.sendActionBar(Component.text("철장 안쪽에서는 간수에게 피해를 줄 수 없습니다.", NamedTextColor.RED));
                return true;
            }
        }
        return false;
    }

    @EventHandler(ignoreCancelled = false)
    public void onNpcClick(PlayerInteractEntityEvent event) {
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
            return;
        }
        if (handlePyramidFloorMove(event.getPlayer(), event.getRightClicked())) {
            event.setCancelled(true);
            return;
        }
        if (handleHoneyLockClick(event.getPlayer(), event.getRightClicked())) {
            event.setCancelled(true);
            return;
        }
        if (!(event.getRightClicked() instanceof LivingEntity npc)) {
            return;
        }
        if (!npc.getUniqueId().equals(PARTY_QUEST_NPC_UUID)) {
            return;
        }
        event.setCancelled(true);
        openMainDialog(event.getPlayer());
    }

    @EventHandler(ignoreCancelled = true)
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        PartyQuestSession session = sessions.get(uuid);
        if (session != null) {
            endSession(session, displayName(uuid) + "님이 나가셔서 파티퀘스트가 종료되었습니다.", true, true);
            clearCountCache.remove(uuid);
            clearCountLoads.remove(uuid);
            return;
        }
        if (isMainWorld(event.getPlayer().getWorld())) {
            leaveLobby(uuid, null);
        }
        clearCountCache.remove(uuid);
        clearCountLoads.remove(uuid);
    }

    @EventHandler(ignoreCancelled = true)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        loadClearCountsAsync(uuid);
        exitRespawnPlayers.remove(uuid);
        respawningPlayers.remove(uuid);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            if (isInPartyQuestWorld(player.getWorld())) {
                teleport(player, exitLocation());
            }
        });
    }

    @EventHandler(ignoreCancelled = false, priority = EventPriority.LOWEST)
    public void onHoneyFlowerCarrierDamage(EntityDamageByEntityEvent event) {
        Player attacker = null;
        if (event.getDamager() instanceof Player player) {
            attacker = player;
        } else if (event.getDamager() instanceof Projectile projectile
                && projectile.getShooter() instanceof Player player) {
            attacker = player;
        }
        if (!isHoneyFlowerCarryBlocked(attacker)) {
            return;
        }
        event.setCancelled(true);
        event.setDamage(0.0);
        attacker.sendActionBar(Component.text("꽃을 들고있는 동안에는 공격할 수 없습니다.", NamedTextColor.RED));
    }

    @EventHandler(ignoreCancelled = true)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        PartyQuestSession session = sessions.get(uuid);
        if (lobbyByPlayer.containsKey(uuid) && !isMainWorld(event.getPlayer().getWorld()) && session == null) {
            leaveLobby(uuid, "공원을 벗어나 모집방에서 나갔습니다.");
        }
        if (session != null && !isInPartyQuestWorld(event.getPlayer().getWorld())) {
            if (respawningPlayers.contains(uuid)) {
                Bukkit.getScheduler().runTask(plugin, () -> {
                    if (sessions.get(uuid) == session && event.getPlayer().isOnline()) {
                        teleport(event.getPlayer(), stageSpawn(session));
                    }
                });
                return;
            }
            endSession(session, displayName(uuid) + "님이 파티퀘스트 월드를 벗어나 파티퀘스트가 종료되었습니다.", true, true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onRespawn(PlayerRespawnEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        if (exitRespawnPlayers.remove(uuid)) {
            Location exit = exitLocation();
            event.setRespawnLocation(exit);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (event.getPlayer().isOnline()) {
                    teleport(event.getPlayer(), exit);
                }
                respawningPlayers.remove(uuid);
            }, 1L);
            return;
        }
        PartyQuestSession session = sessions.get(uuid);
        if (session == null) {
            return;
        }
        event.setRespawnLocation(stageSpawn(session));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (sessions.get(uuid) == session && event.getPlayer().isOnline()) {
                teleport(event.getPlayer(), stageSpawn(session));
            }
            respawningPlayers.remove(uuid);
        }, 1L);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        Player player = event.getPlayer();
        PartyQuestSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }
        respawningPlayers.add(player.getUniqueId());
        player.setRespawnLocation(stageSpawn(session), true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        PartyQuestSession session = sessions.get(event.getPlayer().getUniqueId());
        if (session == null || event.getTo() == null) {
            return;
        }
        if (event.getTo().getY() <= 0.0) {
            teleport(event.getPlayer(), stageSpawn(session));
            event.getPlayer().sendActionBar(Component.text("현재 단계 시작 위치로 이동했습니다.", NamedTextColor.YELLOW));
            return;
        }
        if (HoneyBeeRescueQuest.ID.equals(session.questId)
                && session.stage == 1
                && honeyQuest.isStageTwoTrigger(session, event.getTo())) {
            completeHoneyStageOne(session);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        Player player = event.getPlayer();
        PartyQuestSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }
        Location allowed = allowedQuestTeleportDestinations.get(player.getUniqueId());
        Location destination = event.getTo();
        if (allowed != null && destination != null && allowed.getWorld() == destination.getWorld()
                && allowed.distanceSquared(destination) <= 0.25) {
            allowedQuestTeleportDestinations.remove(player.getUniqueId());
            return;
        }
        event.setCancelled(true);
        player.sendActionBar(Component.text("파티퀘스트 중에는 임의로 순간이동할 수 없습니다.", NamedTextColor.RED));
    }

    @EventHandler(ignoreCancelled = false, priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        PartyQuestSession session = sessions.get(player.getUniqueId());
        if (session != null) {
            ItemStack item = event.getItem();
            if (item != null && (item.getType() == Material.ENDER_PEARL || item.getType() == Material.CHORUS_FRUIT)) {
                event.setCancelled(true);
                player.sendActionBar(Component.text("파티퀘스트 중에는 해당 이동 아이템을 사용할 수 없습니다.",
                        NamedTextColor.RED));
                return;
            }
        }

        if (session != null && PyramidTreasureQuest.ID.equals(session.questId)
                && handlePyramidBlockInteract(event, player, session)) {
            return;
        }

        if (session != null && HoneyBeeRescueQuest.ID.equals(session.questId)
                && handleHoneyBlockInteract(event, player, session)) {
            return;
        }

        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null || session == null) {
            return;
        }

        Block block = event.getClickedBlock();
        Material type = block.getType();
        if (type == Material.IRON_TRAPDOOR || isQuestDoor(type) || type == Material.BELL
                || type == Material.IRON_DOOR) {
            event.setCancelled(true);
        }

        if (type == Material.IRON_TRAPDOOR) {
            handleTrapdoor(player, session, block);
        } else if (isQuestDoor(type) || type == Material.IRON_DOOR) {
            handleDoor(player, session, block);
        } else if (type == Material.BELL) {
            handleBell(player, session);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player)) {
            return;
        }
        PartyQuestSession session = sessions.get(player.getUniqueId());
        if (session == null || session.stage != 2) {
            return;
        }
        Location loc = event.getInventory().getLocation();
        if (loc == null
                || !session.stage2Chests.contains(blockKey(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()))) {
            return;
        }
        if (session.stage2KeyFound) {
            return;
        }
        long now = System.currentTimeMillis();
        long until = session.chestCooldownUntil.getOrDefault(player.getUniqueId(), 0L);
        if (until > now) {
            event.setCancelled(true);
            long left = Math.max(1L, (long) Math.ceil((until - now) / 1000.0));
            player.sendTitle("", "상자오픈 쿨타임이 " + left + "초 남았습니다.", 0, 25, 5);
            return;
        }
        session.chestCooldownUntil.put(player.getUniqueId(), now + 5000L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        PartyQuestSession session = sessions.get(player.getUniqueId());
        if (session == null || session.stage != 2 || session.stage2KeyFound) {
            return;
        }
        Inventory top = event.getView().getTopInventory();
        Location loc = top.getLocation();
        if (loc == null
                || !session.stage2Chests.contains(blockKey(loc.getBlockX(), loc.getBlockY(), loc.getBlockZ()))) {
            return;
        }
        ItemStack clicked = event.getCurrentItem();
        if (!isStageTwoKey(clicked)) {
            return;
        }
        event.setCancelled(true);
        top.clear();
        session.stage2KeyFound = true;
        session.stageKeys = 1;
        session.chestCooldownUntil.clear();
        clearQuestMobs(session);
        broadcast(session, "§a열쇠를 찾았다!");
        updateProgressBar(session);
        player.closeInventory();
    }

    @EventHandler(ignoreCancelled = true)
    public void onHoneySeedPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        Item item = event.getItem();
        if (!item.getScoreboardTags().contains(HONEY_SEED_TAG)) {
            return;
        }
        String raw = item.getPersistentDataContainer().get(honeySeedSessionKey, PersistentDataType.STRING);
        PartyQuestSession session = raw == null ? null : sessionById(raw);
        if (session == null || sessions.get(player.getUniqueId()) != session
                || !HoneyBeeRescueQuest.ID.equals(session.questId) || session.stage != 2) {
            return;
        }
        event.setCancelled(true);
        item.remove();
        session.honeySeeds++;
        updateProgressBar(session);
        broadcast(session, "§e[납치된 벌]: §f맵 끝 잔디쪽으로가서 우클릭해서 씨앗을 심고 나한테 안 준 꽃을 가져와!");
    }

    @EventHandler(ignoreCancelled = false, priority = EventPriority.HIGHEST)
    public void onHoneyObjectDamage(EntityDamageEvent event) {
        Entity entity = event.getEntity();
        if (!entity.getScoreboardTags().contains(HONEY_CAPTIVE_BEE_TAG)
                && !entity.getScoreboardTags().contains(HONEY_ANGRY_BEE_TAG)) {
            return;
        }
        String raw = entity.getPersistentDataContainer().get(mobSessionKey, PersistentDataType.STRING);
        PartyQuestSession session = raw == null ? null : sessionById(raw);
        if (session == null || !HoneyBeeRescueQuest.ID.equals(session.questId)) {
            return;
        }
        if (entity.getScoreboardTags().contains(HONEY_CAPTIVE_BEE_TAG)
                || session.honeyCompletedFlowers
                || !(event instanceof EntityDamageByEntityEvent byEntity)
                || !(byEntity.getDamager() instanceof Player player)
                || sessions.get(player.getUniqueId()) != session) {
            event.setCancelled(true);
            event.setDamage(0.0);
            if (entity instanceof LivingEntity living) {
                Bukkit.getScheduler().runTask(plugin, () -> living.setVelocity(new Vector(0, 0, 0)));
            }
        } else if (entity instanceof LivingEntity living) {
            Bukkit.getScheduler().runTask(plugin, () -> living.setVelocity(new Vector(0, 0, 0)));
        }
    }

    public void openMainDialog(Player player) {
        if (player == null || !player.isOnline()) {
            return;
        }
        if (!hasFreshClearCountCache(player.getUniqueId())) {
            long token = ++mainDialogLoadSequence;
            pendingMainDialogLoads.put(player.getUniqueId(), token);
            loadClearCountsAsync(player.getUniqueId()).whenComplete((ignored, throwable) -> Bukkit.getScheduler()
                    .runTask(plugin, () -> {
                        if (!player.isOnline()
                                || !Objects.equals(pendingMainDialogLoads.get(player.getUniqueId()), token)) {
                            return;
                        }
                        pendingMainDialogLoads.remove(player.getUniqueId());
                        if (throwable != null) {
                            player.sendMessage("§c파티퀘스트 기록을 불러오지 못했습니다. 잠시 후 다시 시도해주세요.");
                            return;
                        }
                        openMainDialogLoaded(player);
                    }));
            return;
        }
        openMainDialogLoaded(player);
    }

    private void openMainDialogLoaded(Player player) {
        if (!isMainWorld(player.getWorld())) {
            player.sendMessage("§c파티퀘스트는 공원에서만 입장할 수 있습니다.");
            return;
        }
        PartyQuestLobby current = currentLobby(player.getUniqueId());
        if (current != null) {
            openLobbyDialog(player, current, null);
            return;
        }

        boolean canEscape = canPrepare(player, EscapePrisonQuest.ID, false);
        boolean canHoney = canPrepare(player, HoneyBeeRescueQuest.ID, false);
        boolean canPyramid = canPrepare(player, PyramidTreasureQuest.ID, false);
        int openEscape = countOpenLobbies(EscapePrisonQuest.ID);
        int openHoney = countOpenLobbies(HoneyBeeRescueQuest.ID);
        int openPyramid = countOpenLobbies(PyramidTreasureQuest.ID);
        Component escapeTooltip = entryTooltip(player, EscapePrisonQuest.ID, canEscape);
        Component honeyTooltip = entryTooltip(player, HoneyBeeRescueQuest.ID, canHoney);
        Component pyramidTooltip = entryTooltip(player, PyramidTreasureQuest.ID, canPyramid);
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(ActionButton.builder(LEGACY.deserialize("§7[§eLv.§6"
                + EscapePrisonQuest.REQUIRED_LEVEL + "§7] §9§l" + EscapePrisonQuest.NAME))
                .tooltip(escapeTooltip).action(null).width(150).build());
        buttons.add(ActionButton.builder(Component.text("혼자입장",
                        canEscape ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY))
                .tooltip(escapeTooltip)
                .action(canEscape ? DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin,
                                () -> withFreshClearAllowed(p, EscapePrisonQuest.ID,
                                        () -> startSession(p, List.of(p.getUniqueId()), false, EscapePrisonQuest.ID)));
                    }
                })) : null).width(90).build());
        buttons.add(ActionButton.builder(Component.text("같이입장 §7[§9모집중 §f" + openEscape + "§7]",
                        canEscape ? NamedTextColor.AQUA : NamedTextColor.DARK_GRAY))
                .tooltip(escapeTooltip.append(Component.text("\n모집중인 방: " + openEscape, NamedTextColor.WHITE)))
                .action(canEscape ? DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin, () -> openLobbyList(p, EscapePrisonQuest.ID, null));
                    }
                })) : null).width(130).build());

        buttons.add(ActionButton.builder(LEGACY.deserialize("§7[§eLv.§6"
                + HoneyBeeRescueQuest.REQUIRED_LEVEL + "§7] §e§l" + HoneyBeeRescueQuest.NAME))
                .tooltip(honeyTooltip).action(null).width(150).build());
        buttons.add(ActionButton.builder(Component.text("혼자입장",
                        canHoney ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY))
                .tooltip(honeyTooltip)
                .action(canHoney ? DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin,
                                () -> withFreshClearAllowed(p, HoneyBeeRescueQuest.ID,
                                        () -> startSession(p, List.of(p.getUniqueId()), false, HoneyBeeRescueQuest.ID)));
                    }
                })) : null).width(90).build());
        buttons.add(ActionButton.builder(Component.text("같이입장 §7[§9모집중 §f" + openHoney + "§7]",
                        canHoney ? NamedTextColor.AQUA : NamedTextColor.DARK_GRAY))
                .tooltip(honeyTooltip.append(Component.text("\n모집중인 방: " + openHoney, NamedTextColor.WHITE)))
                .action(canHoney ? DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin, () -> openLobbyList(p, HoneyBeeRescueQuest.ID, null));
                    }
                })) : null).width(130).build());

        buttons.add(ActionButton.builder(LEGACY.deserialize("§7[§eLv.§6"
                + PyramidTreasureQuest.REQUIRED_LEVEL + "§7] §6§l" + PyramidTreasureQuest.NAME))
                .tooltip(pyramidTooltip).action(null).width(150).build());
        buttons.add(ActionButton.builder(Component.text("혼자입장",
                        canPyramid ? NamedTextColor.GREEN : NamedTextColor.DARK_GRAY))
                .tooltip(pyramidTooltip)
                .action(canPyramid ? DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin,
                                () -> withFreshClearAllowed(p, PyramidTreasureQuest.ID,
                                        () -> startSession(p, List.of(p.getUniqueId()), false, PyramidTreasureQuest.ID)));
                    }
                })) : null).width(90).build());
        buttons.add(ActionButton.builder(Component.text("같이입장 §7[§9모집중 §f" + openPyramid + "§7]",
                        canPyramid ? NamedTextColor.AQUA : NamedTextColor.DARK_GRAY))
                .tooltip(pyramidTooltip.append(Component.text("\n모집중인 방: " + openPyramid, NamedTextColor.WHITE)))
                .action(canPyramid ? DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin, () -> openLobbyList(p, PyramidTreasureQuest.ID, null));
                    }
                })) : null).width(130).build());

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> audience.closeDialog())))
                .width(100).build();

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("파티퀘스트 입장", NamedTextColor.GOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(Component.text(
                                "파티퀘스트를 선택하고 입장 방식을 고르세요. 같이입장은 모집방을 만든 뒤 파티원과 함께 시작할 수 있습니다.",
                                NamedTextColor.GRAY), 520)))
                        .build())
                .type(DialogType.multiAction(buttons, close, 3))));
    }

    private void openLobbyList(Player player, String questId, String notice) {
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(
                Component.text(questName(questId) + " 모집방", NamedTextColor.GOLD).decorate(TextDecoration.BOLD),
                520));
        if (notice != null && !notice.isBlank()) {
            body.add(DialogBody.plainMessage(Component.text(notice, NamedTextColor.YELLOW), 520));
        }
        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(ActionButton.builder(Component.text("모집방 만들기", NamedTextColor.GREEN))
                .tooltip(Component.text(questName(questId) + " 파티퀘스트 모집방을 만듭니다.", NamedTextColor.YELLOW))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin, () -> createLobby(p, questId));
                    }
                })))
                .width(160)
                .build());
        for (PartyQuestLobby lobby : openLobbies(questId)) {
            String ownerName = "파티장: " + displayName(lobby.owner);
            buttons.add(ActionButton
                    .builder(Component.text(
                            ownerName + " [" + lobby.members.size() + "/" + maxPlayers(lobby.questId) + "]",
                            NamedTextColor.AQUA))
                    .tooltip(Component.text(lobbyTooltip(lobby), NamedTextColor.YELLOW))
                    .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                        if (audience instanceof Player p) {
                            Bukkit.getScheduler().runTask(plugin, () -> joinLobby(p, lobby.id));
                        }
                    })))
                    .width(180)
                    .build());
        }
        buttons.add(ActionButton.builder(Component.text("새로고침", NamedTextColor.AQUA))
                .tooltip(Component.text("모집방 목록을 다시 불러옵니다.", NamedTextColor.YELLOW))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin, () -> openLobbyList(p, questId, null));
                    }
                })))
                .width(110)
                .build());
        ActionButton back = ActionButton.builder(Component.text("뒤로", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin, () -> openMainDialog(p));
                    }
                })))
                .width(100)
                .build();
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(questName(questId) + " 같이입장", NamedTextColor.GOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(buttons, back, 1))));
    }

    private void createLobby(Player owner, String questId) {
        if (!canPrepareLocal(owner, questId, true)) {
            return;
        }
        withFreshClearAllowed(owner, questId, () -> createLobbyAfterClearCheck(owner, questId));
    }

    private void createLobbyAfterClearCheck(Player owner, String questId) {
        if (!canPrepare(owner, questId, true)) {
            return;
        }
        if (currentLobby(owner.getUniqueId()) != null) {
            openLobbyDialog(owner, currentLobby(owner.getUniqueId()), null);
            return;
        }
        UUID id = UUID.randomUUID();
        PartyQuestLobby lobby = new PartyQuestLobby(id, owner.getUniqueId(), questId);
        lobby.members.add(owner.getUniqueId());
        lobbies.put(id, lobby);
        lobbyByPlayer.put(owner.getUniqueId(), id);
        showLobbyBar(lobby);
        openLobbyDialog(owner, lobby, "모집방을 만들었습니다.");
    }

    private void joinLobby(Player player, UUID lobbyId) {
        PartyQuestLobby lobby = lobbies.get(lobbyId);
        if (lobby == null || lobby.started) {
            openMainDialog(player);
            player.sendMessage("§c이미 사라진 모집방입니다.");
            return;
        }
        if (!canPrepareLocal(player, lobby.questId, true)) {
            return;
        }
        withFreshClearAllowed(player, lobby.questId, () -> joinLobbyAfterClearCheck(player, lobbyId));
    }

    private void joinLobbyAfterClearCheck(Player player, UUID lobbyId) {
        PartyQuestLobby lobby = lobbies.get(lobbyId);
        if (lobby == null || lobby.started) {
            openMainDialog(player);
            player.sendMessage("§c이미 사라진 모집방입니다.");
            return;
        }
        if (!canPrepare(player, lobby.questId, true)) {
            return;
        }
        if (lobby.members.size() >= maxPlayers(lobby.questId)) {
            openLobbyList(player, lobby.questId, "모집방 인원이 가득 찼습니다.");
            return;
        }
        leaveLobby(player.getUniqueId(), null);
        lobby.members.add(player.getUniqueId());
        lobbyByPlayer.put(player.getUniqueId(), lobby.id);
        refreshLobby(lobby, displayName(player.getUniqueId()) + "님이 모집방에 참가했습니다.");
    }

    private void openLobbyDialog(Player player, PartyQuestLobby lobby, String notice) {
        if (lobby == null) {
            openMainDialog(player);
            return;
        }
        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(lobbyTitle(lobby), 520));
        if (notice != null && !notice.isBlank()) {
            body.add(DialogBody.plainMessage(Component.text(notice, NamedTextColor.YELLOW), 520));
        }

        List<ActionButton> buttons = new ArrayList<>();
        for (int i = 0; i < maxPlayers(lobby.questId); i++) {
            if (i < lobby.members.size()) {
                UUID member = lobby.members.get(i);
                buttons.add(ActionButton.builder(lobbyPlayerLabelComponent(lobby, member))
                        .tooltip(Component.text("클릭시 프로필 오픈", NamedTextColor.YELLOW))
                        .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                            if (audience instanceof Player viewer) {
                                Bukkit.getScheduler().runTask(plugin, () -> plugin.getPlayerStateManager().getStatBook()
                                        .openOtherPlayer(viewer, member));
                            }
                        })))
                        .width(150)
                        .build());
            } else {
                buttons.add(ActionButton.builder(Component.text("입장 대기중", NamedTextColor.DARK_GRAY))
                        .width(150)
                        .build());
            }
        }

        boolean ownerView = Objects.equals(lobby.owner, player.getUniqueId());
        for (int i = 0; i < maxPlayers(lobby.questId); i++) {
            if (ownerView && i < lobby.members.size()) {
                UUID member = lobby.members.get(i);
                if (!Objects.equals(member, lobby.owner)) {
                    buttons.add(ActionButton.builder(Component.text("§4추방하기"))
                            .tooltip(Component.text("모집방에서 내보냅니다.", NamedTextColor.YELLOW))
                            .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                                if (audience instanceof Player p) {
                                    Bukkit.getScheduler().runTask(plugin, () -> kickLobbyMember(p, lobby.id, member));
                                }
                            })))
                            .width(150)
                            .build());
                    continue;
                }
            }
            buttons.add(blankButton());
        }

        if (ownerView) {
            buttons.add(ActionButton.builder(Component.text("시작하기", NamedTextColor.GREEN))
                    .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                        if (audience instanceof Player p) {
                            Bukkit.getScheduler().runTask(plugin, () -> startLobby(p, lobby.id));
                        }
                    })))
                    .width(150)
                    .build());
            buttons.add(leaveLobbyButton(lobby));
            buttons.add(blankButton());
            buttons.add(blankButton());
        } else {
            buttons.add(blankButton());
            buttons.add(leaveLobbyButton(lobby));
            buttons.add(blankButton());
            buttons.add(blankButton());
        }

        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text(questName(lobby.questId) + " 모집방", NamedTextColor.GOLD))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(buttons, null, maxPlayers(lobby.questId)))));
    }

    private ActionButton leaveLobbyButton(PartyQuestLobby lobby) {
        return ActionButton.builder(Component.text("나가기", NamedTextColor.RED))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    audience.closeDialog();
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin, () -> leaveLobbyAndOpenList(p, lobby.questId,
                                "모집방에서 나갔습니다."));
                    }
                })))
                .width(150)
                .build();
    }

    private void startLobby(Player leader, UUID lobbyId) {
        PartyQuestLobby lobby = lobbies.get(lobbyId);
        if (lobby == null || !Objects.equals(lobby.owner, leader.getUniqueId())) {
            return;
        }
        List<UUID> members = new ArrayList<>(lobby.members);
        withFreshClearAllowed(members, lobby.questId, () -> startLobbyAfterClearCheck(leader, lobbyId),
                () -> refreshLobby(lobby, "입장 조건을 만족하지 못한 플레이어가 있습니다."));
    }

    private void startLobbyAfterClearCheck(Player leader, UUID lobbyId) {
        PartyQuestLobby lobby = lobbies.get(lobbyId);
        if (lobby == null || !Objects.equals(lobby.owner, leader.getUniqueId())) {
            return;
        }
        lobby.started = true;
        List<UUID> members = new ArrayList<>(lobby.members);
        closeLobby(lobby, null);
        startSession(leader, members, true, lobby.questId);
    }

    private void kickLobbyMember(Player owner, UUID lobbyId, UUID target) {
        PartyQuestLobby lobby = lobbies.get(lobbyId);
        if (lobby == null || !Objects.equals(lobby.owner, owner.getUniqueId()) || Objects.equals(lobby.owner, target)) {
            return;
        }
        if (!lobby.members.contains(target)) {
            openLobbyDialog(owner, lobby, "이미 나간 플레이어입니다.");
            return;
        }
        lobby.members.remove(target);
        lobbyByPlayer.remove(target);
        Player kicked = Bukkit.getPlayer(target);
        if (kicked != null && kicked.isOnline()) {
            kicked.hideBossBar(lobby.bar);
            kicked.sendMessage("§7[§b파티퀘스트§7] §f모집방에서 강퇴되었습니다.");
            openLobbyList(kicked, lobby.questId, "모집방에서 강퇴되었습니다.");
        }
        refreshLobby(lobby, displayName(target) + "님을 강퇴했습니다.");
    }

    private void leaveLobbyAndOpenList(Player player, String questId, String message) {
        leaveLobby(player.getUniqueId(), message);
        if (player.isOnline() && isMainWorld(player.getWorld())) {
            openLobbyList(player, questId, null);
        }
    }

    private void startSession(Player leader, List<UUID> members, boolean restoreLobbyAfterEnd, String questId) {
        if (leader == null || members == null || members.isEmpty()) {
            return;
        }
        List<UUID> validMembers = new ArrayList<>();
        for (UUID uuid : members) {
            Player member = Bukkit.getPlayer(uuid);
            if (member == null || !member.isOnline() || !canPrepare(member, questId, true)) {
                leader.sendMessage("파티원 중 입장 조건을 만족하지 못한 사람이 있어 입장이 취소되었습니다.");
                return;
            }
            validMembers.add(uuid);
        }

        int room = findFreeRoom(questId);
        if (room < 0) {
            leader.sendMessage("해당 파티퀘스트의 방을 모두 사용중입니다. 잠시후 시도해주세요.");
            return;
        }
        RoomSlot slot = roomSlot(room);
        if (slot.world() == null) {
            leader.sendMessage("파티퀘스트 월드를 찾을 수 없어 입장이 취소되었습니다.");
            return;
        }

        roomOccupants.put(room, leader.getUniqueId());
        forceLoadRoomChunks(slot, questId, true);

        BossBar timerBar = BossBar.bossBar(
                Component.text(questName(questId) + " 제한시간 " + formatSec(timeLimit(questId)), NamedTextColor.RED),
                1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
        BossBar progressBar = BossBar.bossBar(initialProgressName(questId),
                0f, BossBar.Color.GREEN, BossBar.Overlay.PROGRESS);
        PartyQuestSession session = new PartyQuestSession(UUID.randomUUID(), questId, room, slot, timerBar,
                progressBar);
        session.members.addAll(validMembers);
        session.restoreLobbyAfterEnd = restoreLobbyAfterEnd;
        session.lobbyOwner = leader.getUniqueId();
        session.startedAt = System.currentTimeMillis();
        session.stage = 1;
        session.stageKeys = 0;
        session.escapePoints = 0;
        session.stage2KeyFound = false;
        session.honeySeeds = 0;
        session.honeyBeeHealth = 20;
        session.honeyGivenFlowers.clear();
        session.honeyPlants.clear();
        session.honeyCarriedFlowers.clear();
        session.honeyFlowerDisplays.clear();
        session.honeyLockSolved = false;
        session.honeyCompletedFlowers = false;
        session.honeyGoldenDandelionSpawned = false;
        session.honeyGoldenDandelionDelivered = false;
        session.openedCorrectFloors.clear();

        clearRoomEntities(session);
        closeNearbyInventories(slot);
        if (PyramidTreasureQuest.ID.equals(questId)) {
            pyramidQuest.generateRoom(slot);
            pyramidQuest.prepareSession(session);
        } else if (HoneyBeeRescueQuest.ID.equals(questId)) {
            honeyQuest.generateRoom(slot);
            honeyQuest.prepareSession(session);
        } else {
            escapeQuest.generateRoom(slot);
            escapeQuest.prepareSession(session);
        }
        for (UUID uuid : validMembers) {
            Player member = Bukkit.getPlayer(uuid);
            if (member == null || !member.isOnline() || !isMainWorld(member.getWorld())) {
                endSession(session, "입장 전 위치가 변경되어 입장이 취소되었습니다.", true, true);
                return;
            }
        }

        for (UUID uuid : validMembers) {
            Player member = Bukkit.getPlayer(uuid);
            if (member == null) {
                continue;
            }
            sessions.put(uuid, session);
            member.showBossBar(timerBar);
            member.showBossBar(progressBar);
            teleport(member, stageSpawn(session));
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (sessions.get(uuid) == session && session.stage == 1 && member.isOnline()) {
                    teleport(member, stageSpawn(session));
                }
            }, 1L);
            member.sendMessage("§7[§b파티퀘스트§7] §f" + questName(questId)
                    + "에 입장했습니다. 클리어하면 골드 보상을 받습니다.");
            if (HoneyBeeRescueQuest.ID.equals(questId) && member.getName().equalsIgnoreCase("y0x79min")) {
                String password = honeyPasswordText(session);
                member.sendMessage("§7[§e테스트§7] §f1단계 비밀번호: §a§l" + password);
                member.sendTitle("", "테스트 비밀번호: " + password, 0, 80, 10);
            }
        }
        if (PyramidTreasureQuest.ID.equals(questId)) {
            runPyramidStageOneIntro(session);
        } else if (HoneyBeeRescueQuest.ID.equals(questId)) {
            runHoneyStageOneIntro(session);
        } else {
            runStageOneIntro(session);
        }
    }

    private void runPyramidStageOneIntro(PartyQuestSession session) {
        runSubtitleSequence(session, List.of(
                "피라미드 안의 네 점프맵을 탐험하자.",
                "각 점프맵 끝의 보물상자를 조사하면 보물거미가 나타난다.",
                "보물거미 중 하나가 가진 열쇠를 찾아 철 다락문으로 들어가자."),
                0, 45, null);
    }

    private boolean handlePyramidBlockInteract(PlayerInteractEvent event, Player player, PartyQuestSession session) {
        if (event.getHand() != org.bukkit.inventory.EquipmentSlot.HAND) {
            return false;
        }
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK || event.getClickedBlock() == null) {
            return false;
        }
        Block block = event.getClickedBlock();
        if (session.stage == 1) {
            int entrance = pyramidQuest.pyramidTrapdoorIndex(session, block);
            if (entrance >= 0) {
                event.setCancelled(true);
                teleport(player, pyramidQuest.parkourSpawn(session, entrance));
                player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_TRAPDOOR_OPEN,
                        SoundCategory.PLAYERS, 0.9f, 1.1f);
                return true;
            }
            int exit = pyramidQuest.parkourExitIndex(session, block);
            if (exit >= 0) {
                event.setCancelled(true);
                teleport(player, pyramidQuest.stageOneCenter(session));
                player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_TRAPDOOR_OPEN,
                        SoundCategory.PLAYERS, 0.9f, 1.1f);
                return true;
            }
            if (pyramidQuest.isGiveUpTrapdoor(session, block)) {
                event.setCancelled(true);
                openGiveUpDialog(player, session);
                return true;
            }
            int chest = pyramidQuest.chestIndex(session, block);
            if (chest >= 0) {
                event.setCancelled(true);
                if (!session.pyramidCheckedChests.add(chest)) {
                    player.sendTitle("", "이미 확인한 상자다.", 0, 30, 5);
                    return true;
                }
                block.setType(Material.AIR, false);
                spawnPyramidTreasureSpiders(session, player, chest, block.getLocation());
                Component search = Component.text("거미를 잡고 열쇠가 있는지 조사해보자.", NamedTextColor.GOLD);
                forEachMember(session, member -> {
                    member.sendMessage(search);
                    member.sendActionBar(search);
                });
                updateProgressBar(session);
                return true;
            }
            if (pyramidQuest.isStageTwoGate(session, block)) {
                event.setCancelled(true);
                if (!session.pyramidKeyFound) {
                    player.sendTitle("", "열쇠를 구해야 한다. 나무 다락문으로 가서 상자를 조사하자.", 0, 45, 5);
                    return true;
                }
                completePyramidStageOne(session);
                return true;
            }
        } else if (session.stage == 2 && pyramidQuest.isFloorMoveTrapdoor(session, block)) {
            event.setCancelled(true);
            Location target = pyramidQuest.floorMoveTarget(session, block);
            if (target != null) {
                teleport(player, target);
                player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME,
                        SoundCategory.PLAYERS, 0.8f, 1.3f);
            }
            return true;
        } else if (session.stage == 2 && pyramidQuest.isStageTwoExitTrapdoor(session, block)) {
            event.setCancelled(true);
            openGiveUpDialog(player, session);
            return true;
        }
        return false;
    }

    private boolean handlePyramidFloorMove(Player player, Entity entity) {
        return false;
    }

    private void spawnPyramidTreasureSpiders(PartyQuestSession session, Player opener, int chestIndex,
            Location chestLocation) {
        boolean keyChest = chestIndex == session.pyramidKeyChestIndex;
        for (int i = 0; i < 5; i++) {
            final boolean keySpider = keyChest && i == session.pyramidKeySpiderIndex;
            LivingEntity living = spawnQuestMob(session, EntityType.SPIDER,
                    chestLocation.clone().add(0.5, 1.0, 0.5), entity -> {
                        entity.addScoreboardTag(PyramidTreasureQuest.TREASURE_SPIDER_TAG);
                        if (keySpider) {
                            entity.getPersistentDataContainer().set(pyramidKeySpiderKey,
                                    PersistentDataType.BYTE, (byte) 1);
                        }
                    });
            if (living instanceof Spider spider) {
                AttributeInstance scale = spider.getAttribute(Attribute.SCALE);
                if (scale != null) {
                    scale.setBaseValue(0.45);
                }
                spider.setTarget(opener);
                spider.setVelocity(new Vector(
                        -ThreadLocalRandom.current().nextDouble(0.38, 0.62),
                        ThreadLocalRandom.current().nextDouble(0.28, 0.48),
                        ThreadLocalRandom.current().nextDouble(-0.32, 0.32)));
            }
        }
        opener.playSound(opener.getLocation(), Sound.ENTITY_SPIDER_AMBIENT,
                SoundCategory.HOSTILE, 1.2f, 0.8f);
        opener.sendTitle("", "보물거미가 나타났다!", 0, 30, 5);
    }

    private void showPyramidKeyFound(PartyQuestSession session, Location location) {
        ItemDisplay display = (ItemDisplay) location.getWorld().spawnEntity(
                location.clone().add(0, 1.2, 0), EntityType.ITEM_DISPLAY);
        display.setItemStack(new ItemStack(Material.TRIAL_KEY));
        display.setBillboard(Display.Billboard.CENTER);
        display.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f(1.15f, 1.15f, 1.15f), new AxisAngle4f()));
        display.addScoreboardTag(PyramidTreasureQuest.DISPLAY_TAG);
        Location base = display.getLocation();
        for (int i = 1; i <= 20; i++) {
            int step = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (display.isValid()) {
                    display.teleport(base.clone().add(0, step * 0.045, 0));
                }
            }, i * 2L);
        }
        Bukkit.getScheduler().runTaskLater(plugin, display::remove, 40L);
        sendTitle(session, "", "열쇠를 얻었다. 나가서 피라미드의 철 다락문을 이용하자.", 0, 55, 10);
        forEachMember(session, player -> player.playSound(player.getLocation(),
                Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 1.0f, 1.5f));
    }

    private void completePyramidStageOne(PartyQuestSession session) {
        if (!isActive(session) || session.stage != 1 || !session.pyramidKeyFound) {
            return;
        }
        session.stage = 2;
        clearQuestMobs(session);
        session.pyramidStatueHealth = PyramidTreasureQuest.STATUE_MAX_HEALTH;
        session.pyramidStatueBar = BossBar.bossBar(
                Component.text("웨이브 준비 | 동상 체력 " + session.pyramidStatueHealth + "/"
                        + PyramidTreasureQuest.STATUE_MAX_HEALTH, NamedTextColor.GOLD),
                1f, BossBar.Color.YELLOW, BossBar.Overlay.PROGRESS);
        forEachMember(session, player -> {
            player.showBossBar(session.pyramidStatueBar);
            teleport(player, pyramidQuest.stageTwoSpawn(session));
        });
        updateProgressBar(session);
        updatePyramidStatueBar(session);
        runPyramidStageTwoIntro(session);
    }

    private void runPyramidStageTwoIntro(PartyQuestSession session) {
        runSubtitleSequence(session, List.of(
                "네 개의 통로에서 파라오의 부하들이 몰려온다.",
                "몹이 동상에 닿으면 동상의 블럭과 체력이 하나씩 사라진다.",
                "두 층을 오가며 6웨이브 동안 동상을 지켜내자."),
                0, 45, () -> {
                    session.pyramidWaveStarted = true;
                    startPyramidWave(session, 1);
                });
    }

    private void startPyramidWave(PartyQuestSession session, int wave) {
        if (!isActive(session) || session.stage != 2 || session.pyramidVictorySequence) {
            return;
        }
        session.pyramidWave = wave;
        session.pyramidWaveSpawning = true;
        session.pyramidNextWaveAt = 0L;
        session.pyramidWavePulseAt = 0L;
        session.pyramidWaveSpawnIndex = 0;
        session.pyramidWavePulseCount = 0;
        session.pyramidWaveBlocksSinceLastSpawn = 0.0;
        int mobsPerLane = pyramidQuest.mobsPerLane(wave);
        session.pyramidPendingSpawns = PyramidTreasureQuest.WAVE_LANES * mobsPerLane;
        updateProgressBar(session);
        updatePyramidStatueBar(session);
        sendTitle(session, "§6§l웨이브 " + wave, "네 개의 통로를 방어하자", 5, 35, 5);
    }

    private void spawnPyramidWaveMob(PartyQuestSession session, int lane, int index) {
        if (session.pyramidWave >= PyramidTreasureQuest.TOTAL_WAVES) {
            spawnPyramidBossPair(session, lane);
            return;
        }
        EntityType type = pyramidWaveMobType(session.pyramidWave, lane, index);
        LivingEntity living = spawnQuestMob(session, type, pyramidQuest.waveSpawn(session, lane), entity -> {
            entity.addScoreboardTag(PyramidTreasureQuest.WAVE_MOB_TAG);
            if (entity instanceof Mob mob) {
                mob.setAI(false);
            }
        });
        spawnPyramidMobSpawnEffect(living.getLocation());
        living.setVelocity(new Vector(0, 0, 0));
        trackPyramidWaveMob(session, living, lane);
    }

    private void spawnPyramidBossPair(PartyQuestSession session, int lane) {
        Location spawn = pyramidQuest.waveSpawn(session, lane);
        LivingEntity horse = spawnQuestMob(session, EntityType.SKELETON_HORSE, spawn, entity -> {
            entity.addScoreboardTag(PyramidTreasureQuest.WAVE_MOB_TAG);
            entity.addScoreboardTag(PyramidTreasureQuest.WAVE_BOSS_TAG);
            entity.addScoreboardTag(PyramidTreasureQuest.WAVE_BOSS_HORSE_TAG);
            if (entity instanceof Mob mob) {
                mob.setAI(false);
            }
            AttributeInstance scale = entity.getAttribute(Attribute.SCALE);
            if (scale != null) {
                scale.setBaseValue(1.3);
            }
        });
        if (horse instanceof SkeletonHorse skeletonHorse) {
            skeletonHorse.setTamed(true);
            skeletonHorse.setJumpStrength(0.0);
        }

        LivingEntity rider = spawnQuestMob(session, EntityType.PARCHED, spawn.clone().add(0.0, 0.2, 0.0), entity -> {
            entity.addScoreboardTag(PyramidTreasureQuest.WAVE_MOB_TAG);
            entity.addScoreboardTag(PyramidTreasureQuest.WAVE_BOSS_TAG);
            entity.addScoreboardTag(PyramidTreasureQuest.WAVE_BOSS_RIDER_TAG);
            if (entity instanceof Mob mob) {
                mob.setAI(false);
            }
            AttributeInstance scale = entity.getAttribute(Attribute.SCALE);
            if (scale != null) {
                scale.setBaseValue(1.3);
            }
        });
        horse.addPassenger(rider);
        spawnPyramidMobSpawnEffect(spawn);
        trackPyramidWaveMob(session, horse, lane);
        trackPyramidWaveMob(session, rider, lane);
    }

    private void spawnPyramidMobSpawnEffect(Location location) {
        if (location == null || location.getWorld() == null) {
            return;
        }
        Location center = location.clone().add(0.0, 0.9, 0.0);
        location.getWorld().spawnParticle(Particle.LARGE_SMOKE, center, 28, 0.55, 0.55, 0.55, 0.04);
        location.getWorld().spawnParticle(Particle.SMOKE, center, 22, 0.45, 0.45, 0.45, 0.03);
        location.getWorld().playSound(center, Sound.ENTITY_WITHER_SHOOT, SoundCategory.HOSTILE, 0.33f, 0.65f);
    }

    private void trackPyramidWaveMob(PartyQuestSession session, Entity entity, int lane) {
        session.pyramidWaveLanes.put(entity.getUniqueId(), lane);
        session.pyramidWaveSteps.put(entity.getUniqueId(), 0);
        session.pyramidWaveProgress.put(entity.getUniqueId(), 0.0);
    }

    private EntityType pyramidWaveMobType(int wave, int lane, int index) {
        return ThreadLocalRandom.current().nextBoolean() ? EntityType.HUSK : EntityType.PARCHED;
    }

    private void tickPyramidSession(PartyQuestSession session, long now) {
        if (session.stage != 2 || !session.pyramidWaveStarted
                || session.pyramidVictorySequence || session.pyramidFailureSequence) {
            return;
        }
        if (session.pyramidWavePulseAt == 0L) {
            session.pyramidWavePulseAt = now;
        }
        if (now >= session.pyramidWavePulseAt) {
            runPyramidWavePulse(session);
            session.pyramidWavePulseAt = now + 1000L;
        }

        updatePyramidStatueBar(session);
        if (session.pyramidWaveSpawning || session.pyramidPendingSpawns > 0
                || !session.pyramidWaveLanes.isEmpty()) {
            session.pyramidNextWaveAt = 0L;
            return;
        }
        if (session.pyramidWave >= PyramidTreasureQuest.TOTAL_WAVES) {
            if (session.pyramidStatueHealth > 0) {
                startPyramidVictorySequence(session);
            }
            return;
        }
        if (session.pyramidNextWaveAt == 0L) {
            session.pyramidNextWaveAt = now + 3000L;
            sendTitle(session, "", "3초 후 다음 웨이브가 시작된다.", 0, 35, 5);
        } else if (now >= session.pyramidNextWaveAt) {
            startPyramidWave(session, session.pyramidWave + 1);
        }
    }

    private void runPyramidWavePulse(PartyQuestSession session) {
        if (session.pyramidWaveSpawnIndex == 0) {
            spawnPyramidWaveLanePack(session);
            return;
        }

        double moveBlocks = pyramidQuest.waveMoveBlocksPerPulse(session.pyramidWave);
        session.pyramidWavePulseCount++;
        movePyramidWaveMobs(session, moveBlocks);
        if (!isActive(session) || session.pyramidFailureSequence) {
            return;
        }

        if (session.pyramidWaveSpawning && session.pyramidWave < PyramidTreasureQuest.TOTAL_WAVES) {
            session.pyramidWaveBlocksSinceLastSpawn += moveBlocks;
            while (session.pyramidWaveBlocksSinceLastSpawn >= 2
                    && session.pyramidWaveSpawnIndex < pyramidQuest.mobsPerLane(session.pyramidWave)) {
                session.pyramidWaveBlocksSinceLastSpawn -= 2;
                spawnPyramidWaveLanePack(session);
            }
        }
    }

    private void spawnPyramidWaveLanePack(PartyQuestSession session) {
        int mobsPerLane = pyramidQuest.mobsPerLane(session.pyramidWave);
        if (session.pyramidWaveSpawnIndex >= mobsPerLane) {
            session.pyramidWaveSpawning = false;
            return;
        }
        int spawnIndex = session.pyramidWaveSpawnIndex++;
        for (int lane = 0; lane < PyramidTreasureQuest.WAVE_LANES; lane++) {
            spawnPyramidWaveMob(session, lane, spawnIndex);
            session.pyramidPendingSpawns = Math.max(0, session.pyramidPendingSpawns - 1);
        }
        if (session.pyramidWaveSpawnIndex >= mobsPerLane) {
            session.pyramidWaveSpawning = false;
        }
        updatePyramidStatueBar(session);
    }

    private void movePyramidWaveMobs(PartyQuestSession session, double moveBlocks) {
        for (Map.Entry<UUID, Integer> entry : new ArrayList<>(session.pyramidWaveLanes.entrySet())) {
            UUID uuid = entry.getKey();
            Entity entity = Bukkit.getEntity(uuid);
            if (!(entity instanceof LivingEntity living) || !entity.isValid()) {
                session.pyramidWaveLanes.remove(uuid);
                session.pyramidWaveNextMoveAt.remove(uuid);
                session.pyramidWaveSteps.remove(uuid);
                session.pyramidWaveProgress.remove(uuid);
                session.mobs.remove(uuid);
                continue;
            }
            living.setVelocity(new Vector(0, 0, 0));
            Entity vehicle = living.getVehicle();
            if (vehicle != null && vehicle.isValid()
                    && session.pyramidWaveLanes.containsKey(vehicle.getUniqueId())) {
                int vehicleStep = session.pyramidWaveSteps.getOrDefault(vehicle.getUniqueId(), 0);
                session.pyramidWaveSteps.put(uuid, vehicleStep);
                session.pyramidWaveProgress.put(uuid,
                        session.pyramidWaveProgress.getOrDefault(vehicle.getUniqueId(), (double) vehicleStep));
                continue;
            }
            double nextProgress = session.pyramidWaveProgress.getOrDefault(uuid,
                    (double) session.pyramidWaveSteps.getOrDefault(uuid, 0)) + Math.max(0.1, moveBlocks);
            session.pyramidWaveProgress.put(uuid, nextProgress);
            session.pyramidWaveSteps.put(uuid, (int) Math.floor(nextProgress));
            boolean reached = pyramidQuest.moveWaveMobDistance(session, living, entry.getValue(), nextProgress);
            if (reached) {
                session.pyramidWaveLanes.remove(uuid);
                session.pyramidWaveNextMoveAt.remove(uuid);
                session.pyramidWaveSteps.remove(uuid);
                session.pyramidWaveProgress.remove(uuid);
                session.mobs.remove(uuid);
                for (Entity passenger : new ArrayList<>(living.getPassengers())) {
                    if (passenger instanceof LivingEntity passengerLiving
                            && passenger.getScoreboardTags().contains(PyramidTreasureQuest.WAVE_MOB_TAG)) {
                        session.pyramidWaveLanes.remove(passenger.getUniqueId());
                        session.pyramidWaveNextMoveAt.remove(passenger.getUniqueId());
                        session.pyramidWaveSteps.remove(passenger.getUniqueId());
                        session.pyramidWaveProgress.remove(passenger.getUniqueId());
                        session.mobs.remove(passenger.getUniqueId());
                        plugin.getMonsterManager().removeInstance(passengerLiving);
                        damagePyramidStatue(session, pyramidStatueDamage(passengerLiving));
                        passengerLiving.remove();
                    }
                }
                plugin.getMonsterManager().removeInstance(living);
                living.remove();
                damagePyramidStatue(session, pyramidStatueDamage(living));
                if (!isActive(session)) {
                    return;
                }
            }
        }
    }

    private int pyramidStatueDamage(LivingEntity living) {
        double ratio = monsterHealthRatio(living);
        if (living.getScoreboardTags().contains(PyramidTreasureQuest.WAVE_BOSS_RIDER_TAG)) {
            return scaledDamageByHealth(ratio, 3, 8);
        }
        if (living.getScoreboardTags().contains(PyramidTreasureQuest.WAVE_BOSS_HORSE_TAG)) {
            return scaledDamageByHealth(ratio, 3, 5);
        }
        return 1;
    }

    private double monsterHealthRatio(LivingEntity living) {
        MonsterInstance inst = plugin.getMonsterManager().getInstance(living);
        if (inst == null || inst.getStats() == null || inst.getStats().getMaxHp() <= 0.0) {
            AttributeInstance maxHealth = living.getAttribute(Attribute.MAX_HEALTH);
            double max = maxHealth == null ? living.getHealth() : maxHealth.getBaseValue();
            return max <= 0.0 ? 0.0 : Math.max(0.0, Math.min(1.0, living.getHealth() / max));
        }
        return Math.max(0.0, Math.min(1.0, inst.getStats().getCurrentHp() / inst.getStats().getMaxHp()));
    }

    private int scaledDamageByHealth(double ratio, int min, int max) {
        return Math.max(min, Math.min(max, (int) Math.round(min + (max - min) * ratio)));
    }

    private void damagePyramidStatue(PartyQuestSession session, int amount) {
        if (session.pyramidStatueHealth <= 0 || session.pyramidFailureSequence) {
            return;
        }
        int damage = Math.max(1, amount);
        session.pyramidStatueHealth = Math.max(0, session.pyramidStatueHealth - damage);
        int damageNumber = PyramidTreasureQuest.STATUE_MAX_HEALTH - session.pyramidStatueHealth;
        pyramidQuest.removeStatuePiece(session, damageNumber);
        Location statue = new Location(session.slot.world(),
                session.slot.cx() + PyramidTreasureQuest.STAGE_TWO_OFFSET_X + 11,
                session.slot.cy() + 8, session.slot.cz());
        statue.getWorld().spawnParticle(Particle.BLOCK, statue, 12 + damage * 10, 1.8, 3.0, 3.5, 0.08,
                Material.SANDSTONE.createBlockData());
        statue.getWorld().playSound(statue, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.BLOCKS, 1.25f, 0.55f);
        statue.getWorld().playSound(statue, Sound.ENTITY_WITHER_BREAK_BLOCK, SoundCategory.BLOCKS, 1.0f, 0.75f);
        statue.getWorld().playSound(statue, Sound.BLOCK_ANVIL_LAND, SoundCategory.BLOCKS, 0.75f, 0.45f);
        updatePyramidStatueBar(session);
        if (session.pyramidStatueHealth <= 0) {
            startPyramidFailureSequence(session);
        }
    }

    private void startPyramidFailureSequence(PartyQuestSession session) {
        if (!isActive(session) || session.pyramidFailureSequence) {
            return;
        }
        session.pyramidFailureSequence = true;
        session.pyramidWaveSpawning = false;
        session.pyramidPendingSpawns = 0;
        clearQuestMobs(session);
        updatePyramidStatueBar(session);
        sendTitle(session, "§c§l실패", "파라오 동상이 완전히 파괴되었습니다.", 5, 45, 10);
        Location statue = new Location(session.slot.world(),
                session.slot.cx() + PyramidTreasureQuest.STAGE_TWO_OFFSET_X + 11,
                session.slot.cy() + 8, session.slot.cz());
        for (int tick = 0; tick <= 20; tick += 4) {
            int delay = tick;
            double remainingRatio = 0.50 - (0.40 * (delay / 20.0));
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!isActive(session) || statue.getWorld() == null) {
                    return;
                }
                pyramidQuest.collapseStatueToRemnant(session, remainingRatio);
                Location burst = statue.clone().add(
                        ThreadLocalRandom.current().nextDouble(-1.8, 1.9),
                        ThreadLocalRandom.current().nextDouble(-2.0, 4.2),
                        ThreadLocalRandom.current().nextDouble(-3.2, 3.3));
                statue.getWorld().spawnParticle(Particle.EXPLOSION, burst, 2, 0.9, 0.9, 0.9, 0.0);
                statue.getWorld().spawnParticle(Particle.LARGE_SMOKE, burst, 32, 1.5, 1.6, 1.5, 0.06);
                statue.getWorld().spawnParticle(Particle.BLOCK, burst, 70, 1.7, 1.8, 1.7, 0.14,
                        Material.SANDSTONE.createBlockData());
                statue.getWorld().playSound(burst, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.BLOCKS, 1.4f, 0.45f);
                statue.getWorld().playSound(burst, Sound.ENTITY_WITHER_BREAK_BLOCK, SoundCategory.BLOCKS, 1.0f, 0.62f);
            }, delay);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (isActive(session)) {
                endSession(session, "파라오 동상이 완전히 파괴되어 보물찾기에 실패했습니다.", true, true);
            }
        }, 45L);
    }

    private void updatePyramidStatueBar(PartyQuestSession session) {
        if (session.pyramidStatueBar == null) {
            return;
        }
        int remaining = session.pyramidWaveLanes.size() + session.pyramidPendingSpawns;
        int shownWave = Math.max(1, session.pyramidWave);
        session.pyramidStatueBar.progress(Math.max(0f, Math.min(1f,
                session.pyramidStatueHealth / (float) PyramidTreasureQuest.STATUE_MAX_HEALTH)));
        session.pyramidStatueBar.name(Component.text("웨이브 " + shownWave + "/"
                + PyramidTreasureQuest.TOTAL_WAVES + " | 남은 몹 " + remaining
                + " | 동상 체력 " + session.pyramidStatueHealth + "/"
                + PyramidTreasureQuest.STATUE_MAX_HEALTH,
                session.pyramidStatueHealth <= 5 ? NamedTextColor.RED : NamedTextColor.GOLD));
    }

    private void startPyramidVictorySequence(PartyQuestSession session) {
        if (!isActive(session) || session.pyramidVictorySequence || session.pyramidStatueHealth <= 0) {
            return;
        }
        session.pyramidVictorySequence = true;
        pyramidQuest.setStatueEyesRed(session);
        sendTitle(session, "", "파라오 동상의 눈이 붉게 빛난다...", 5, 35, 5);
        forEachMember(session, player -> player.playSound(player.getLocation(),
                Sound.ENTITY_WITHER_SPAWN, SoundCategory.HOSTILE, 0.8f, 1.4f));
        Bukkit.getScheduler().runTaskLater(plugin, () -> launchPyramidTntBarrage(session), 20L);
    }

    private void launchPyramidTntBarrage(PartyQuestSession session) {
        if (!isActive(session)) {
            return;
        }
        List<Location> eyes = pyramidQuest.statueEyeLocations(session.slot);
        List<Location> holes = pyramidQuest.waveHoleLocations(session.slot);
        for (int volley = 0; volley < 5; volley++) {
            int volleyIndex = volley;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!isActive(session)) {
                    return;
                }
                for (int lane = 0; lane < holes.size(); lane++) {
                    launchPyramidTnt(eyes.get((lane + volleyIndex) % eyes.size()), holes.get(lane));
                }
                session.slot.world().playSound(eyes.get(0), Sound.ENTITY_TNT_PRIMED,
                        SoundCategory.BLOCKS, 1.4f, 1.0f + volleyIndex * 0.05f);
            }, volley * 6L);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> revealPyramidTreasure(session), 62L);
    }

    private void launchPyramidTnt(Location source, Location target) {
        TNTPrimed tnt = source.getWorld().spawn(source.clone().add(0.5, 0.3, 0.5), TNTPrimed.class);
        tnt.addScoreboardTag(PyramidTreasureQuest.DISPLAY_TAG);
        tnt.setFuseTicks(24);
        tnt.setYield(0f);
        tnt.setIsIncendiary(false);
        Vector velocity = target.toVector().subtract(tnt.getLocation().toVector());
        if (velocity.lengthSquared() > 0.0001) {
            velocity.normalize().multiply(2.55);
        }
        tnt.setVelocity(velocity);
    }

    private void revealPyramidTreasure(PartyQuestSession session) {
        if (!isActive(session)) {
            return;
        }
        pyramidQuest.revealTreasure(session);
        for (Location hole : pyramidQuest.waveHoleLocations(session.slot)) {
            hole.getWorld().spawnParticle(Particle.EXPLOSION, hole, 8, 1.5, 1.5, 1.5, 0.0);
            hole.getWorld().spawnParticle(Particle.BLOCK, hole, 80, 2.0, 2.0, 2.0, 0.12,
                    Material.SANDSTONE.createBlockData());
            hole.getWorld().playSound(hole, Sound.ENTITY_GENERIC_EXPLODE,
                    SoundCategory.BLOCKS, 1.6f, 0.8f);
        }
        sendTitle(session, "§6§l보물을 찾았다!", "피라미드의 보물창고가 열렸다.", 5, 55, 10);
        Bukkit.getScheduler().runTaskLater(plugin, () -> completeQuest(session), 40L);
    }

    private void runStageOneIntro(PartyQuestSession session) {
        runSubtitleSequence(session, List.of(
                "이상한 감옥에서 탈출해야한다.",
                "유리벽 너머에 있는 간수들을 처치하고 열쇠를 얻자.",
                "열쇠를 얻었으면 올바른 문을 찾고 기억해서 계속 나아가야한다."), 0, 40,
                () -> spawnStageOneMobs(session));
    }

    private void runStageTwoIntro(PartyQuestSession session) {
        runSubtitleSequence(session, List.of(
                "이번엔 상자에서 열쇠를 찾아야한다.",
                "철장 너머의 간수들을 처치하고 열쇠위치를 추궁하자."), 0, 40,
                () -> spawnStageTwoMobs(session));
    }

    private void runStageThreeIntro(PartyQuestSession session) {
        runSubtitleSequence(session, List.of(
                "종을 울리면 최후의 문지기가 나온다.",
                "문지기의 색상과 블럭의 색상이 일치하는 곳에서 문지기를 처치해야한다."), 0, 40, null);
    }

    private void startTicker() {
        tickerTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long now = System.currentTimeMillis();
            for (PartyQuestSession session : new HashSet<>(sessions.values())) {
                if (session.ending) {
                    continue;
                }
                int elapsed = (int) ((now - session.startedAt) / 1000L);
                int limit = timeLimit(session.questId);
                int left = Math.max(0, limit - elapsed);
                session.timerBar.progress(Math.max(0f, Math.min(1f, left / (float) limit)));
                session.timerBar.name(Component.text(questName(session.questId) + " 제한시간 " + formatSec(left),
                        NamedTextColor.RED));
                if (PyramidTreasureQuest.ID.equals(session.questId)) {
                    tickPyramidSession(session, now);
                } else if (HoneyBeeRescueQuest.ID.equals(session.questId)) {
                    tickHoneySession(session, now);
                }
                if (left <= 0) {
                    endSession(session, "제한 시간이 종료되어 파티퀘스트가 종료되었습니다.", true, true);
                }
            }
        }, 20L, 5L);
    }

    private void spawnStageOneMobs(PartyQuestSession session) {
        while (countMobs(session, EntityType.VINDICATOR) < EscapePrisonQuest.STAGE_ONE_MAX_VINDICATORS) {
            spawnQuestMob(session, EntityType.VINDICATOR, randomStageOneMobLocation(session));
        }
    }

    private void scheduleStageOneRespawn(PartyQuestSession session) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (isActive(session) && session.stage == 1
                    && countMobs(session, EntityType.VINDICATOR) < EscapePrisonQuest.STAGE_ONE_MAX_VINDICATORS) {
                spawnQuestMob(session, EntityType.VINDICATOR, randomStageOneMobLocation(session));
            }
        }, 20L);
    }

    private void spawnStageTwoMobs(PartyQuestSession session) {
        if (session.stage2KeyFound) {
            return;
        }
        while (countMobs(session, EntityType.PILLAGER) < 8) {
            spawnQuestMob(session, EntityType.PILLAGER, randomStageTwoMobLocation(session));
        }
    }

    private void scheduleStageTwoRespawn(PartyQuestSession session) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (isActive(session) && session.stage == 2 && !session.stage2KeyFound) {
                spawnQuestMob(session, EntityType.PILLAGER, randomStageTwoMobLocation(session));
            }
        }, 20L);
    }

    private LivingEntity spawnQuestMob(PartyQuestSession session, EntityType type, Location location) {
        return spawnQuestMob(session, type, location, null);
    }

    private LivingEntity spawnQuestMob(PartyQuestSession session, EntityType type, Location location,
            java.util.function.Consumer<LivingEntity> beforeStats) {
        LivingEntity entity = (LivingEntity) location.getWorld().spawnEntity(location, type,
                CreatureSpawnEvent.SpawnReason.CUSTOM);
        entity.addScoreboardTag(QUEST_MOB_TAG);
        entity.getPersistentDataContainer().set(mobSessionKey, PersistentDataType.STRING, session.id.toString());
        entity.setPersistent(true);
        if (beforeStats != null) {
            beforeStats.accept(entity);
        }
        if (entity instanceof Mob mob) {
            mob.setRemoveWhenFarAway(false);
            Player target = firstOnlineMember(session);
            if (target != null) {
                mob.setTarget(target);
            }
        }
        if (entity instanceof Pillager pillager) {
            if (pillager.getEquipment() != null) {
                pillager.getEquipment().setItemInMainHand(new ItemStack(Material.CROSSBOW));
                pillager.getEquipment().setItemInMainHandDropChance(0f);
            }
        }
        MonsterStats stats = questMobStats(session, entity);
        plugin.getMonsterManager().createInstance(entity, stats);
        AttributeInstance maxHealth = entity.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.setBaseValue(3.0);
            entity.setHealth(3.0);
        }
        AttributeInstance moveSpeed = entity.getAttribute(Attribute.MOVEMENT_SPEED);
        if (moveSpeed != null) {
            moveSpeed.setBaseValue(stats.getMoveSpeed());
        }
        if (entity.getAttribute(Attribute.FOLLOW_RANGE) != null) {
            entity.getAttribute(Attribute.FOLLOW_RANGE).setBaseValue(40.0);
        }
        MonsterNameUtil.updateHpBar(entity, stats);
        if (type == EntityType.RAVAGER && entity instanceof Ravager ravager) {
            boolean blue = ThreadLocalRandom.current().nextBoolean();
            ravager.setGlowing(true);
            ravager.addScoreboardTag(blue ? "pq_blue_guardian" : "pq_red_guardian");
            applyGlowTeam(ravager, blue);
        }
        session.mobs.add(entity.getUniqueId());
        return entity;
    }

    private MonsterStats questMobStats(PartyQuestSession session, LivingEntity entity) {
        if (PyramidTreasureQuest.ID.equals(session.questId)) {
            int level = PyramidTreasureQuest.REQUIRED_LEVEL;
            AttributeInstance maxHealthAttr = entity.getAttribute(Attribute.MAX_HEALTH);
            double baseMaxHp = maxHealthAttr != null ? maxHealthAttr.getBaseValue() : 20.0;
            AttributeInstance atkAttr = entity.getAttribute(Attribute.ATTACK_DAMAGE);
            double baseAtk = atkAttr != null ? atkAttr.getBaseValue() : 2.0;
            AttributeInstance moveAttr = entity.getAttribute(Attribute.MOVEMENT_SPEED);
            double baseMove = moveAttr != null ? moveAttr.getBaseValue() : 0.25;
            double hpScaleBase = switch (entity.getType()) {
                case ENDERMAN -> 30.0;
                case IRON_GOLEM -> 60.0;
                case WARDEN -> 100.0;
                case ELDER_GUARDIAN -> 50.0;
                case PIGLIN_BRUTE -> 40.0;
                case RAVAGER -> 60.0;
                case CREAKING -> 30.0;
                default -> baseMaxHp;
            };
            double hpScale = Math.max(hpScaleBase / 20.0, 0.2);
            boolean treasureSpider = entity.getScoreboardTags()
                    .contains(PyramidTreasureQuest.TREASURE_SPIDER_TAG);
            boolean waveMob = entity.getScoreboardTags().contains(PyramidTreasureQuest.WAVE_MOB_TAG);
            boolean waveBoss = entity.getScoreboardTags().contains(PyramidTreasureQuest.WAVE_BOSS_TAG);
            double hpMultiplier = treasureSpider ? 0.5
                    : waveBoss ? 30.0
                    : waveMob ? pyramidWaveHealthMultiplier(session.pyramidWave) * 3.0 : 1.0;
            double attackMultiplier = treasureSpider ? 0.3 : 1.0;
            double base20Hp = 20.0 * Math.pow(1.15, level - 1) * 1.5;
            double maxHp = base20Hp * hpScale * hpMultiplier;
            double attack = ((baseAtk * level * Math.pow(1.03, level - 1)) / 3.0) * attackMultiplier;
            double defense = level * 2.0;
            double speed = baseMove * (1.0 + 0.01 * (level / 10 - 1));
            return new MonsterStats(level, maxHp, maxHp, defense, attack, speed, 0.0, waveBoss, level, level);
        }
        if (HoneyBeeRescueQuest.ID.equals(session.questId)) {
            int level = entity.getType() == EntityType.BEE ? 25 : HoneyBeeRescueQuest.REQUIRED_LEVEL;
            AttributeInstance maxHealthAttr = entity.getAttribute(Attribute.MAX_HEALTH);
            double baseMaxHp = maxHealthAttr != null ? maxHealthAttr.getBaseValue() : 20.0;
            AttributeInstance atkAttr = entity.getAttribute(Attribute.ATTACK_DAMAGE);
            double baseAtk = atkAttr != null ? atkAttr.getBaseValue() : 2.0;
            AttributeInstance moveAttr = entity.getAttribute(Attribute.MOVEMENT_SPEED);
            double baseMove = moveAttr != null ? moveAttr.getBaseValue() : 0.25;
            double hpMultiplier = entity.getType() == EntityType.BEE ? 20.0 : 4.0;
            double base20Hp = 20.0 * Math.pow(1.15, level - 1) * 1.5;
            double maxHp = base20Hp * Math.max(baseMaxHp / 20.0, 0.2) * hpMultiplier;
            double attack = (baseAtk * level * Math.pow(1.03, level - 1)) / 3.0;
            double defense = level * 2.0;
            double speed = baseMove * (1.0 + 0.01 * (level / 10 - 1));
            return new MonsterStats(level, maxHp, maxHp, defense, attack, speed, 0.0, false, level, level);
        }
        int levelBonus = switch (session.stage) {
            case 2 -> 2;
            case 3 -> 4;
            default -> 0;
        };
        double hpMultiplier = switch (session.stage) {
            case 2 -> 4.0;
            case 3 -> 5.0;
            default -> 3.0;
        };
        int level = EscapePrisonQuest.REQUIRED_LEVEL + levelBonus;
        AttributeInstance maxHealthAttr = entity.getAttribute(Attribute.MAX_HEALTH);
        double baseMaxHp = maxHealthAttr != null ? maxHealthAttr.getBaseValue() : 20.0;
        AttributeInstance atkAttr = entity.getAttribute(Attribute.ATTACK_DAMAGE);
        double baseAtk = atkAttr != null ? atkAttr.getBaseValue() : 2.0;
        AttributeInstance moveAttr = entity.getAttribute(Attribute.MOVEMENT_SPEED);
        double baseMove = moveAttr != null ? moveAttr.getBaseValue() : 0.25;

        double hpScaleBase = switch (entity.getType()) {
            case ENDERMAN -> 30.0;
            case IRON_GOLEM -> 60.0;
            case WARDEN -> 100.0;
            case ELDER_GUARDIAN -> 50.0;
            case PIGLIN_BRUTE -> 40.0;
            case RAVAGER -> 60.0;
            case CREAKING -> 30.0;
            default -> baseMaxHp;
        };
        double hpScale = Math.max(hpScaleBase / 20.0, 0.2);
        double base20Hp = 20.0 * Math.pow(1.15, level - 1) * 1.5;
        double maxHp = base20Hp * hpScale * hpMultiplier;
        double attack = (baseAtk * level * Math.pow(1.03, level - 1)) / 3.0;
        double defense = level * 2.0;
        double speed = baseMove * (1.0 + 0.01 * (level / 10 - 1));
        return new MonsterStats(level, maxHp, maxHp, defense, attack, speed, 0.0, false, level, level);
    }

    private double pyramidWaveHealthMultiplier(int wave) {
        if (wave >= PyramidTreasureQuest.TOTAL_WAVES - 1) {
            return 5.0;
        }
        int safeWave = Math.max(1, wave);
        double progress = (safeWave - 1) / (double) Math.max(1, PyramidTreasureQuest.TOTAL_WAVES - 2);
        return 2.0 + (3.0 * Math.max(0.0, Math.min(1.0, progress)));
    }

    private void handleTrapdoor(Player player, PartyQuestSession session, Block block) {
        if (HoneyBeeRescueQuest.ID.equals(session.questId)) {
            if (session.stage == 1
                    && near(block.getLocation(), session.slot.cx(), session.slot.cy() + 1, session.slot.cz() + 17, 3)) {
                openGiveUpDialog(player, session);
                return;
            }
            if (session.stage == 2
                    && near(block.getLocation(), session.slot.cx() + HoneyBeeRescueQuest.STAGE_TWO_OFFSET_X + 2,
                            session.slot.cy() + 1, session.slot.cz(), 3)) {
                openGiveUpDialog(player, session);
            }
            return;
        }
        if (session.stage == 1
                && near(block.getLocation(), session.slot.cx(), session.slot.cy() + 1, session.slot.cz() + 7, 3)) {
            openGiveUpDialog(player, session);
            return;
        }
        if (session.stage == 2
                && near(block.getLocation(), session.slot.cx() + EscapePrisonQuest.STAGE_TWO_OFFSET_X - 1,
                        session.slot.cy() + 1, session.slot.cz() + 0, 3)) {
            openGiveUpDialog(player, session);
            return;
        }
        if (session.stage == 3
                && near(block.getLocation(), session.slot.cx() + EscapePrisonQuest.STAGE_THREE_OFFSET_X + 4,
                        session.slot.cy() + 13, session.slot.cz() - 6, 3)) {
            openGiveUpDialog(player, session);
            return;
        }
        if (session.stage == 1) {
            int floor = floorByY(session, block.getY());
            if (floor >= 2 && floor <= EscapePrisonQuest.STAGE_ONE_LAST_FLOOR) {
                teleport(player, stageOneSpawn(session));
                player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_TRAPDOOR_OPEN, SoundCategory.PLAYERS, 0.8f,
                        1.1f);
            }
        }
    }

    private void openGiveUpDialog(Player player, PartyQuestSession session) {
        ActionButton exit = ActionButton.builder(Component.text("나가기", NamedTextColor.RED))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p) {
                        Bukkit.getScheduler().runTask(plugin, () -> endSession(session,
                                displayName(p.getUniqueId()) + "님이 파티퀘스트 포기를 선택하여 다같이 퇴장합니다.",
                                true, true));
                    }
                })))
                .width(120)
                .build();
        ActionButton cancel = ActionButton.builder(Component.text("취소", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> audience.closeDialog())))
                .width(120)
                .build();
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("파티퀘스트 포기", NamedTextColor.RED))
                        .pause(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .canCloseWithEscape(true)
                        .body(List.of(DialogBody.plainMessage(Component.text(
                                "포기하겠습니까? 파티원들과 함께 모두 나가집니다.",
                                NamedTextColor.YELLOW), 520)))
                        .build())
                .type(DialogType.multiAction(List.of(exit), cancel, 1))));
    }

    private void handleDoor(Player player, PartyQuestSession session, Block block) {
        if (HoneyBeeRescueQuest.ID.equals(session.questId)) {
            handleHoneyDoor(player, session, block);
            return;
        }
        if (session.stage == 1) {
            int floor = floorByY(session, block.getY());
            if (floor < 1 || floor > EscapePrisonQuest.STAGE_ONE_LAST_FLOOR) {
                return;
            }
            if (floor == 1 && isStageOneGuardDoor(session, block)) {
                boolean onSafeSide = player.getLocation().getZ() > session.slot.cz();
                Location target = new Location(session.slot.world(), session.slot.cx() + 0.5, session.slot.cy() + 1.1,
                        session.slot.cz() + (onSafeSide ? -2.5 : 2.5), onSafeSide ? 180f : 0f, 0f);
                teleport(player, target);
                player.playSound(player.getLocation(), Sound.BLOCK_IRON_DOOR_OPEN, SoundCategory.PLAYERS, 0.8f, 1.1f);
                return;
            }
            if (floor == 1 && block.getType() != Material.IRON_DOOR) {
                return;
            }
            if (floor == 1) {
                if (!session.openedCorrectFloors.contains(floor)) {
                    if (!consumeKey(player, session)) {
                        return;
                    }
                    session.openedCorrectFloors.add(floor);
                }
                teleport(player, floorSpawn(session, 2));
                return;
            }
            int door = doorIndexByX(session, block.getX());
            if (door == session.trueDoors.getOrDefault(floor, 1)) {
                if (floor == EscapePrisonQuest.STAGE_ONE_LAST_FLOOR && !hasOpenedStageOneRoute(session)) {
                    player.sendActionBar(Component.text(
                            "이전 층의 올바른 문을 모두 열어야 마지막 문을 열 수 있습니다.",
                            NamedTextColor.RED));
                    return;
                }
                if (!session.openedCorrectFloors.contains(floor)) {
                    if (!consumeKey(player, session)) {
                        return;
                    }
                    session.openedCorrectFloors.add(floor);
                }
                if (floor == EscapePrisonQuest.STAGE_ONE_LAST_FLOOR) {
                    completeStageOne(session);
                } else {
                    teleport(player, floorSpawn(session, floor + 1));
                }
            } else {
                if (!consumeKey(player, session)) {
                    return;
                }
                teleport(player, stageOneSpawn(session));
                player.sendMessage("잘못된 문입니다. 1층으로 돌아가 열쇠를 다시 모으세요.");
            }
            return;
        }
        if (session.stage == 2) {
            int sx = session.slot.cx() + EscapePrisonQuest.STAGE_TWO_OFFSET_X;
            if (near(block.getLocation(), sx + EscapePrisonQuest.STAGE_TWO_EXIT_DOOR_REL_X,
                    session.slot.cy() + 1, session.slot.cz(), 4)) {
                if (!session.stage2KeyFound) {
                    player.sendActionBar(Component.text("2단계 감옥 탈출 열쇠가 있어야 합니다.",
                            NamedTextColor.RED));
                    return;
                }
                completeStageTwo(session);
            } else if (near(block.getLocation(), sx + EscapePrisonQuest.STAGE_TWO_CELL_DOOR_REL_X,
                    session.slot.cy() + 1, session.slot.cz(), 4)) {
                boolean onChestSide = player.getLocation().getX() < sx + 0.5;
                Location target = new Location(session.slot.world(), sx + (onChestSide ? 2.5 : -1.5),
                        session.slot.cy() + 1.1, session.slot.cz() + 0.5, onChestSide ? 90f : -90f, 0f);
                teleport(player, target);
                player.playSound(player.getLocation(), Sound.BLOCK_IRON_DOOR_OPEN, SoundCategory.PLAYERS, 0.8f, 1.1f);
            }
            return;
        }
        if (session.stage == 3) {
            int sx = session.slot.cx() + EscapePrisonQuest.STAGE_THREE_OFFSET_X;
            int lowerY = lowerDoorY(block);
            if (block.getX() == sx && lowerY == session.slot.cy() + 1 && block.getZ() == session.slot.cz() + 8) {
                if (session.escapePoints >= EscapePrisonQuest.ESCAPE_POINT_GOAL) {
                    completeQuest(session);
                } else {
                    player.sendActionBar(Component.text("탈옥포인트: " + session.escapePoints + " / "
                            + EscapePrisonQuest.ESCAPE_POINT_GOAL,
                            NamedTextColor.YELLOW));
                }
            }
        }
    }

    private boolean hasOpenedStageOneRoute(PartyQuestSession session) {
        for (int floor = 1; floor < EscapePrisonQuest.STAGE_ONE_LAST_FLOOR; floor++) {
            if (!session.openedCorrectFloors.contains(floor)) {
                return false;
            }
        }
        return true;
    }

    private int lowerDoorY(Block block) {
        if (block.getBlockData() instanceof Door door && door.getHalf() == Bisected.Half.TOP) {
            return block.getY() - 1;
        }
        return block.getY();
    }

    private boolean consumeKey(Player player, PartyQuestSession session) {
        if (session.stageKeys <= 0) {
            player.sendActionBar(Component.text("문 열쇠가 부족합니다.", NamedTextColor.RED));
            return false;
        }
        session.stageKeys--;
        updateProgressBar(session);
        player.playSound(player.getLocation(), Sound.BLOCK_IRON_DOOR_OPEN, SoundCategory.PLAYERS, 0.8f, 1.2f);
        return true;
    }

    private void completeStageOne(PartyQuestSession session) {
        if (!isActive(session) || session.stage != 1) {
            return;
        }
        session.stage = 2;
        session.stageKeys = 0;
        clearQuestMobs(session);
        updateProgressBar(session);
        forEachMember(session, player -> teleport(player, stageTwoSpawn(session)));
        runStageTwoIntro(session);
    }

    private void completeStageTwo(PartyQuestSession session) {
        if (!isActive(session) || session.stage != 2) {
            return;
        }
        session.stage = 3;
        session.stageKeys = 0;
        session.escapePoints = 0;
        clearQuestMobs(session);
        updateProgressBar(session);
        forEachMember(session, player -> teleport(player, stageThreeSpawn(session)));
        runStageThreeIntro(session);
    }

    private void handleBell(Player player, PartyQuestSession session) {
        if (session.stage != 3) {
            return;
        }
        if (countMobs(session, EntityType.RAVAGER) >= EscapePrisonQuest.STAGE_THREE_MAX_RAVAGERS) {
            player.sendTitle("", EscapePrisonQuest.STAGE_THREE_MAX_RAVAGERS + "마리까지 소환이 최대입니다.", 0, 25, 5);
            return;
        }
        spawnQuestMob(session, EntityType.RAVAGER, randomStageThreeMobLocation(session));
        player.playSound(player.getLocation(), Sound.BLOCK_BELL_USE, SoundCategory.PLAYERS, 1.0f, 1.0f);
    }

    private void handleRavagerDeath(PartyQuestSession session, Location death, boolean blue) {
        boolean redPad = inPad(session, death, false);
        boolean bluePad = inPad(session, death, true);
        int delta = 0;
        if ((blue && bluePad) || (!blue && redPad)) {
            delta = 5;
        } else if ((blue && redPad) || (!blue && bluePad)) {
            delta = -3;
        }
        session.escapePoints = Math.max(0, Math.min(EscapePrisonQuest.ESCAPE_POINT_GOAL, session.escapePoints + delta));
        if (delta > 0) {
            death.getWorld().playSound(death, Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.8f, 1.4f);
        } else if (delta < 0) {
            death.getWorld().playSound(death, Sound.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 0.7f, 1.2f);
        }
        updateProgressBar(session);
        if (session.escapePoints >= EscapePrisonQuest.ESCAPE_POINT_GOAL) {
            completeQuest(session);
        }
    }

    private void completeQuest(PartyQuestSession session) {
        if (!isActive(session) || session.completed) {
            return;
        }
        session.completed = true;
        clearQuestMobs(session);
        forEachMember(session, player -> {
            player.playSound(player.getLocation(), Sound.BLOCK_IRON_DOOR_OPEN, SoundCategory.PLAYERS, 1.0f, 0.8f);
            giveRewards(player, session);
            recordClearAsync(player.getUniqueId(), session.questId, dailyLimit(session.questId));
            AchievementManager achievements = plugin.getPlayerStateManager().getAchievementManager();
            if (achievements != null) {
                String progressKey = switch (session.questId) {
                    case EscapePrisonQuest.ID -> AchievementManager.PROGRESS_ESCAPE_CLEAR;
                    case HoneyBeeRescueQuest.ID -> AchievementManager.PROGRESS_HONEY_CLEAR;
                    case PyramidTreasureQuest.ID -> AchievementManager.PROGRESS_PYRAMID_CLEAR;
                    default -> null;
                };
                if (progressKey != null) {
                    achievements.addProgressByKey(player, progressKey, 1);
                }
            }
            player.sendTitle("§a§l" + questName(session.questId) + " 성공!", "§f보상이 지급되었습니다.", 5, 60, 10);
        });
        long exitDelay = PyramidTreasureQuest.ID.equals(session.questId) ? 80L : 20L;
        Bukkit.getScheduler().runTaskLater(plugin, () -> endSession(session, null, true, false), exitDelay);
    }

    private void giveRewards(Player player, PartyQuestSession session) {
        String questId = session.questId;
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        Map<EnhanceInfo.Res, Integer> rewards = new LinkedHashMap<>();
        List<EnhanceInfo.Res> order = DedicatedEnhanceResource.ORDER;
        double multiplier = HoneyBeeRescueQuest.ID.equals(questId) && session.honeyGoldenDandelionDelivered ? 1.5 : 1.0;
        int rolls = (int) Math.round(rewardResourceRolls(questId) * multiplier);
        int amountPerRoll = rewardResourceAmountPerRoll(questId);
        int rewardExp = (int) Math.round(rewardExp(questId) * multiplier);
        for (int i = 0; i < rolls; i++) {
            EnhanceInfo.Res res = order.get(ThreadLocalRandom.current().nextInt(order.size()));
            rewards.merge(res, amountPerRoll, Integer::sum);
            DedicatedEnhanceResource.add(state, res, amountPerRoll);
        }
        plugin.getPlayerStateManager().getYmlManager().save(player, state);
        plugin.getPlayerStateManager().addExp(player, rewardExp);
        long rewardGold = rewardGold(questId);
        if (rewardGold > 0L) {
            plugin.getPlayerInfoManager().addMoney(player, rewardGold);
        }

        player.sendMessage(
                Component.text("[파티퀘스트: " + questName(questId) + "]", NamedTextColor.GOLD).decorate(TextDecoration.BOLD)
                        .append(Component.text(" 보상을 받았습니다.", NamedTextColor.WHITE)
                                .decoration(TextDecoration.BOLD, false)));
        for (Map.Entry<EnhanceInfo.Res, Integer> entry : rewards.entrySet()) {
            player.sendMessage(Component.text(" - 강화 전용 자원 ", NamedTextColor.WHITE)
                    .append(DedicatedEnhanceResource.sprite(entry.getKey()))
                    .append(Component.text(" " + entry.getValue() + "개", NamedTextColor.GREEN)
                            .decorate(TextDecoration.BOLD)));
        }
        player.sendMessage(
                Component.text("경험치 " + formatComma(rewardExp) + "을 받았습니다.", NamedTextColor.AQUA));
        if (rewardGold > 0L) {
            player.sendMessage(Component.text("골드 " + formatComma(rewardGold) + "💰를 받았습니다.", NamedTextColor.GOLD));
        }
        if (multiplier > 1.0) {
            player.sendMessage(Component.text("황금민들레 효과로 보상이 50% 증가했습니다.", NamedTextColor.YELLOW)
                    .decorate(TextDecoration.BOLD));
        }
    }

    private void endSession(PartyQuestSession session, String message, boolean teleportOut, boolean refund) {
        if (session == null || session.ending) {
            return;
        }
        session.ending = true;
        cleanupHoneyCarryState(session);
        for (UUID uuid : new ArrayList<>(session.members)) {
            sessions.remove(uuid);
            allowedQuestTeleportDestinations.remove(uuid);
        }
        roomOccupants.remove(session.roomIndex);
        clearRoomEntities(session);
        removeGlowTeams(session);
        for (UUID uuid : new ArrayList<>(session.members)) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                player.hideBossBar(session.timerBar);
                player.hideBossBar(session.progressBar);
                if (session.honeyBeeBar != null) {
                    player.hideBossBar(session.honeyBeeBar);
                }
                if (session.pyramidStatueBar != null) {
                    player.hideBossBar(session.pyramidStatueBar);
                }
                if (teleportOut) {
                    if (player.isDead()) {
                        exitRespawnPlayers.add(uuid);
                        player.setRespawnLocation(exitLocation(), true);
                    } else {
                        teleport(player, exitLocation());
                    }
                }
                if (message != null) {
                    player.sendMessage("§7[§b파티퀘스트§7] §f" + message);
                }
            }
        }
        forceLoadRoomChunks(session.slot, session.questId, false);
        restoreLobbyAfterSession(session);
    }

    private void cleanupHoneyCarryState(PartyQuestSession session) {
        if (session == null || !HoneyBeeRescueQuest.ID.equals(session.questId)) {
            return;
        }
        for (UUID displayId : new ArrayList<>(session.honeyFlowerDisplays.values())) {
            removeDisplay(displayId);
        }
        for (UUID uuid : new ArrayList<>(session.honeyCarriedFlowers.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                clearHoneyCarrierSlow(player);
            }
        }
        session.honeyCarriedFlowers.clear();
        session.honeyFlowerDisplays.clear();
    }

    private void restoreLobbyAfterSession(PartyQuestSession session) {
        if (!session.restoreLobbyAfterEnd || session.members.isEmpty()) {
            return;
        }
        List<UUID> online = new ArrayList<>();
        for (UUID uuid : session.members) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                online.add(uuid);
            }
        }
        if (online.isEmpty()) {
            return;
        }
        UUID owner = online.contains(session.lobbyOwner) ? session.lobbyOwner : online.get(0);
        PartyQuestLobby lobby = new PartyQuestLobby(UUID.randomUUID(), owner, session.questId);
        lobby.members.add(owner);
        for (UUID uuid : online) {
            if (!uuid.equals(owner)) {
                lobby.members.add(uuid);
            }
        }
        lobbies.put(lobby.id, lobby);
        for (UUID uuid : lobby.members) {
            lobbyByPlayer.put(uuid, lobby.id);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> showLobbyBar(lobby), 2L);
    }

    private void updateProgressBar(PartyQuestSession session) {
        if (PyramidTreasureQuest.ID.equals(session.questId)) {
            if (session.stage == 1) {
                float checked = session.pyramidCheckedChests.size() / 4f;
                session.progressBar.progress(Math.max(0f, Math.min(0.5f, checked * 0.5f)));
                session.progressBar.name(Component.text("1단계 | 확인한 상자 "
                        + session.pyramidCheckedChests.size() + "/4 | 열쇠 "
                        + (session.pyramidKeyFound ? "획득" : "미획득"), NamedTextColor.GOLD));
            } else {
                float waveProgress = Math.max(0f, Math.min(1f,
                        session.pyramidWave / (float) PyramidTreasureQuest.TOTAL_WAVES));
                session.progressBar.progress(0.5f + waveProgress * 0.5f);
                session.progressBar.name(Component.text("2단계 | 웨이브 "
                        + Math.max(1, session.pyramidWave) + "/" + PyramidTreasureQuest.TOTAL_WAVES,
                        NamedTextColor.GOLD));
            }
            updatePyramidStatueBar(session);
            return;
        }
        if (HoneyBeeRescueQuest.ID.equals(session.questId)) {
            if (session.stage == 1) {
                session.progressBar.progress(0f);
                session.progressBar.name(Component.text("1단계 0%", NamedTextColor.GREEN));
            } else {
                session.progressBar.progress(0.5f);
                session.progressBar.name(Component.text("50% 2단계 | 씨앗: " + session.honeySeeds,
                        NamedTextColor.GREEN));
            }
            updateHoneyBeeBar(session);
            return;
        }
        if (session.stage == 1) {
            session.progressBar.progress(0f);
            session.progressBar.name(Component.text("1단계 문 열쇠: " + session.stageKeys, NamedTextColor.GREEN));
        } else if (session.stage == 2) {
            session.progressBar.progress(0.33f);
            session.progressBar.name(Component.text("2단계 문 열쇠: " + session.stageKeys, NamedTextColor.GREEN));
        } else {
            float progress = Math.max(0.60f, Math.min(1f, 0.60f + (session.escapePoints / 100f)));
            session.progressBar.progress(progress);
            session.progressBar.name(Component.text("탈옥포인트: " + session.escapePoints + " / "
                    + EscapePrisonQuest.ESCAPE_POINT_GOAL, NamedTextColor.GREEN));
        }
    }

    private boolean canPrepare(Player player, String questId, boolean message) {
        if (!canPrepareLocal(player, questId, message)) {
            return false;
        }
        if (!hasFreshClearCountCache(player.getUniqueId())
                || cachedClearCount(player.getUniqueId(), questId) >= dailyLimit(questId)) {
            if (message) {
                player.sendMessage("§c오늘 " + questName(questId) + " 클리어 제한을 모두 사용했거나 기록 확인 중입니다.");
            }
            return false;
        }
        return true;
    }

    private boolean canPrepareLocal(Player player, String questId, boolean message) {
        if (player == null || !player.isOnline()) {
            return false;
        }
        if (plugin.getSlotMachineManager() != null && plugin.getSlotMachineManager().isInSession(player)) {
            if (message) {
                player.sendMessage("§c슬롯머신 이용 중에는 파티퀘스트에 입장할 수 없습니다.");
            }
            return false;
        }
        if (!isMainWorld(player.getWorld())) {
            if (message) {
                player.sendMessage("§c파티퀘스트는 공원에서만 입장할 수 있습니다.");
            }
            return false;
        }
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null || state.getLevel() < requiredLevel(questId)) {
            if (message) {
                player.sendMessage("§c입장 레벨이 부족합니다. 필요 레벨: " + requiredLevel(questId));
            }
            return false;
        }
        if (sessions.containsKey(player.getUniqueId())) {
            if (message) {
                player.sendMessage("§c이미 파티퀘스트에 입장 중입니다.");
            }
            return false;
        }
        if (plugin.getBossChallengeManager() != null
                && plugin.getBossChallengeManager().isInRaidLobby(player.getUniqueId())) {
            if (message) {
                player.sendMessage("§c보스 대기방에 참가 중에는 파티퀘스트 모집방에 참가할 수 없습니다.");
            }
            return false;
        }
        return true;
    }

    private Component entryTooltip(Player player, String questId, boolean canEnter) {
        int level = plugin.getPlayerStateManager().getState(player.getUniqueId()).getLevel();
        int clears = cachedClearCount(player.getUniqueId(), questId);
        Component detail = Component
                .text("입장레벨: " + level + " / " + requiredLevel(questId),
                        level >= requiredLevel(questId) ? NamedTextColor.GREEN : NamedTextColor.RED)
                .append(Component.text("\n하루 제한: " + clears + " / " + dailyLimit(questId),
                        clears < dailyLimit(questId) ? NamedTextColor.GREEN : NamedTextColor.RED))
                .append(Component.text("\n\n보상", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text("\n강화전용 자원(랜덤) "
                        + formatComma(rewardResourceRolls(questId)
                                * rewardResourceAmountPerRoll(questId))
                        + "개", NamedTextColor.AQUA))
                .append(Component.text("\n경험치 " + formatComma(rewardExp(questId)), NamedTextColor.AQUA))
                .append(Component.text("\n골드 " + formatComma(rewardGold(questId)) + "💰", NamedTextColor.GOLD));
        if (canEnter) {
            return Component.text("입장 조건을 만족했습니다.", NamedTextColor.YELLOW)
                    .append(Component.text("\n"))
                    .append(detail);
        }
        return Component.text("조건을 만족하지못합니다", NamedTextColor.GRAY)
                .append(Component.text("\n"))
                .append(detail);
    }

    private String questName(String questId) {
        if (PyramidTreasureQuest.ID.equals(questId)) {
            return PyramidTreasureQuest.NAME;
        }
        return HoneyBeeRescueQuest.ID.equals(questId) ? HoneyBeeRescueQuest.NAME : EscapePrisonQuest.NAME;
    }

    private int requiredLevel(String questId) {
        if (PyramidTreasureQuest.ID.equals(questId)) {
            return PyramidTreasureQuest.REQUIRED_LEVEL;
        }
        return HoneyBeeRescueQuest.ID.equals(questId) ? HoneyBeeRescueQuest.REQUIRED_LEVEL
                : EscapePrisonQuest.REQUIRED_LEVEL;
    }

    private long rewardGold(String questId) {
        if (PyramidTreasureQuest.ID.equals(questId)) {
            return PyramidTreasureQuest.ENTRY_FEE;
        }
        return HoneyBeeRescueQuest.ID.equals(questId) ? HoneyBeeRescueQuest.ENTRY_FEE : EscapePrisonQuest.ENTRY_FEE;
    }

    private int dailyLimit(String questId) {
        if (PyramidTreasureQuest.ID.equals(questId)) {
            return PyramidTreasureQuest.DAILY_LIMIT;
        }
        return HoneyBeeRescueQuest.ID.equals(questId) ? HoneyBeeRescueQuest.DAILY_LIMIT
                : EscapePrisonQuest.DAILY_LIMIT;
    }

    private int maxPlayers(String questId) {
        if (PyramidTreasureQuest.ID.equals(questId)) {
            return PyramidTreasureQuest.MAX_PLAYERS;
        }
        return HoneyBeeRescueQuest.ID.equals(questId) ? HoneyBeeRescueQuest.MAX_PLAYERS : EscapePrisonQuest.MAX_PLAYERS;
    }

    private int timeLimit(String questId) {
        if (PyramidTreasureQuest.ID.equals(questId)) {
            return PyramidTreasureQuest.TIME_LIMIT_SECONDS;
        }
        return HoneyBeeRescueQuest.ID.equals(questId) ? HoneyBeeRescueQuest.TIME_LIMIT_SECONDS
                : EscapePrisonQuest.TIME_LIMIT_SECONDS;
    }

    private int rewardResourceRolls(String questId) {
        if (PyramidTreasureQuest.ID.equals(questId)) {
            return PyramidTreasureQuest.REWARD_RESOURCE_ROLLS;
        }
        return HoneyBeeRescueQuest.ID.equals(questId) ? HoneyBeeRescueQuest.REWARD_RESOURCE_ROLLS
                : EscapePrisonQuest.REWARD_RESOURCE_ROLLS;
    }

    private int rewardResourceAmountPerRoll(String questId) {
        if (PyramidTreasureQuest.ID.equals(questId)) {
            return PyramidTreasureQuest.REWARD_RESOURCE_AMOUNT_PER_ROLL;
        }
        return HoneyBeeRescueQuest.ID.equals(questId) ? HoneyBeeRescueQuest.REWARD_RESOURCE_AMOUNT_PER_ROLL
                : EscapePrisonQuest.REWARD_RESOURCE_AMOUNT_PER_ROLL;
    }

    private int rewardExp(String questId) {
        if (PyramidTreasureQuest.ID.equals(questId)) {
            return PyramidTreasureQuest.REWARD_EXP;
        }
        return HoneyBeeRescueQuest.ID.equals(questId) ? HoneyBeeRescueQuest.REWARD_EXP : EscapePrisonQuest.REWARD_EXP;
    }

    private Component initialProgressName(String questId) {
        if (PyramidTreasureQuest.ID.equals(questId)) {
            return Component.text("1단계 | 확인한 상자 0/4 | 열쇠 미획득", NamedTextColor.GOLD);
        }
        if (HoneyBeeRescueQuest.ID.equals(questId)) {
            return Component.text("1단계 0%", NamedTextColor.GREEN);
        }
        return Component.text("1단계 문 열쇠: 0", NamedTextColor.GREEN);
    }

    private void runSubtitleSequence(PartyQuestSession session, List<String> lines, int firstDelayTicks,
            int intervalTicks, Runnable done) {
        session.introRunning = true;
        for (int i = 0; i < lines.size(); i++) {
            int delay = firstDelayTicks + i * intervalTicks;
            String line = lines.get(i);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!isActive(session)) {
                    return;
                }
                sendTitle(session, "", line, 0, Math.max(30, intervalTicks), 5);
                broadcast(session, "§e" + line);
            }, delay);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!isActive(session)) {
                return;
            }
            session.introRunning = false;
            if (done != null) {
                done.run();
            }
        }, firstDelayTicks + lines.size() * intervalTicks);
    }

    private void runHoneyStageOneIntro(PartyQuestSession session) {
        session.introRunning = true;
        List<String> lines = List.of(
                "나쁜 벌집에 납치된 벌을 구하자",
                "1층 문지기 좀비 피그맨을을 잡고",
                "벌집으로 올라가는 문 비밀번호를 얻고",
                "나무에 올바른 비밀번호를 설정해 #을 우클릭하면",
                "나무 뒤 철문이 열리고 안으로 들어가자");
        int[] delays = { 0, 40, 80, 120, 200 };
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!isActive(session)) {
                    return;
                }
                sendTitle(session, "", line, 0, 40, 5);
                broadcast(session, "§e" + line);
            }, delays[i]);
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!isActive(session)) {
                return;
            }
            session.introRunning = false;
            spawnHoneyStageOneMobs(session);
        }, 240L);
    }

    private void runHoneyStageTwoIntro(PartyQuestSession session) {
        runSubtitleSequence(session, List.of(
                "납치된 벌이있다.",
                "납치된 벌을 공격하기 전에 나쁜 벌을 잡아야한다.",
                "납치된 벌이 주기적으로 소환 하는 씨앗을 우클릭해 맵 끝 잔디블록에 우클릭해 심으면",
                "랜덤한 꽃이 나오는데 모든 색의 꽃을 납치된벌에게 가져다 줘야한다."), 0, 40, () -> {
                    spawnCaptiveBee(session);
                    session.honeyStageTwoStarted = true;
                    session.honeyLastSeedDropAt = System.currentTimeMillis();
                    session.honeyLastAngryBeeSpawnAt = 0L;
                });
    }

    private void spawnHoneyStageOneMobs(PartyQuestSession session) {
        for (int i = 0; i < 4; i++) {
            spawnHoneyGuards(session, i);
        }
    }

    private void spawnHoneyGuards(PartyQuestSession session, int roomIndex) {
        while (countHoneyGuards(session, roomIndex) < 4) {
            LivingEntity mob = spawnQuestMob(session, EntityType.ZOMBIFIED_PIGLIN,
                    honeyQuest.hintMobSpawn(session, roomIndex).clone().add(
                            ThreadLocalRandom.current().nextDouble(-2.5, 2.5), 0,
                            ThreadLocalRandom.current().nextDouble(-2.5, 2.5)));
            mob.getPersistentDataContainer().set(honeyHintRoomKey, PersistentDataType.INTEGER, roomIndex);
        }
    }

    private void scheduleHoneyGuardRespawn(PartyQuestSession session, int roomIndex) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (isActive(session) && session.stage == 1 && HoneyBeeRescueQuest.ID.equals(session.questId)) {
                spawnHoneyGuards(session, roomIndex);
            }
        }, 20L);
    }

    private int countHoneyGuards(PartyQuestSession session, int roomIndex) {
        int count = 0;
        for (UUID uuid : new ArrayList<>(session.mobs)) {
            Entity entity = Bukkit.getEntity(uuid);
            if (!(entity instanceof LivingEntity living) || !entity.isValid()) {
                session.mobs.remove(uuid);
                continue;
            }
            Integer idx = living.getPersistentDataContainer().get(honeyHintRoomKey, PersistentDataType.INTEGER);
            if (idx != null && idx == roomIndex) {
                count++;
            }
        }
        return count;
    }

    private void showHoneyPasswordHint(PartyQuestSession session, Location loc, int roomIndex) {
        int digit = session.honeyPassword.get(roomIndex);
        TextDisplay display = (TextDisplay) loc.getWorld().spawnEntity(loc.clone().add(0, 3.2, 0),
                EntityType.TEXT_DISPLAY);
        display.text(Component.text(digit + "..", NamedTextColor.AQUA).decorate(TextDecoration.BOLD));
        display.setBillboard(Display.Billboard.CENTER);
        display.setSeeThrough(true);
        display.setGlowing(true);
        display.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f(1.6f, 1.6f, 1.6f), new AxisAngle4f()));
        display.addScoreboardTag(HoneyBeeRescueQuest.DISPLAY_TAG);
        Bukkit.getScheduler().runTaskLater(plugin, display::remove, 100L);
    }

    private String honeyPasswordText(PartyQuestSession session) {
        StringBuilder sb = new StringBuilder();
        for (Integer digit : session.honeyPassword) {
            sb.append(digit == null ? 0 : digit);
        }
        return sb.toString();
    }

    private boolean handleHoneyLockClick(Player player, Entity entity) {
        if (player == null || entity == null || !entity.getScoreboardTags().contains(HoneyBeeRescueQuest.LOCK_TAG)) {
            return false;
        }
        PartyQuestSession session = sessionAt(entity.getLocation(), HoneyBeeRescueQuest.ID);
        if (session == null || sessions.get(player.getUniqueId()) != session || session.stage != 1) {
            return true;
        }
        if (entity.getScoreboardTags().contains(HoneyBeeRescueQuest.LOCK_SUBMIT_TAG)) {
            submitHoneyLock(player, session);
            return true;
        }
        for (String tag : entity.getScoreboardTags()) {
            if (tag.startsWith(HoneyBeeRescueQuest.LOCK_UP_PREFIX)) {
                changeHoneyDigit(session, parseTrailingInt(tag, HoneyBeeRescueQuest.LOCK_UP_PREFIX), 1);
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, 0.7f, 1.4f);
                return true;
            }
            if (tag.startsWith(HoneyBeeRescueQuest.LOCK_DOWN_PREFIX)) {
                changeHoneyDigit(session, parseTrailingInt(tag, HoneyBeeRescueQuest.LOCK_DOWN_PREFIX), -1);
                player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, SoundCategory.PLAYERS, 0.7f, 0.8f);
                return true;
            }
        }
        return true;
    }

    private int parseTrailingInt(String tag, String prefix) {
        try {
            return Integer.parseInt(tag.substring(prefix.length()));
        } catch (Exception ignored) {
            return -1;
        }
    }

    private void changeHoneyDigit(PartyQuestSession session, int index, int delta) {
        if (index < 0 || index >= session.honeyEnteredDigits.size() || session.honeyLockSolved) {
            return;
        }
        int next = Math.floorMod(session.honeyEnteredDigits.get(index) + delta, 10);
        session.honeyEnteredDigits.set(index, next);
        updateHoneyDigitDisplay(session, index);
    }

    private void updateHoneyDigitDisplay(PartyQuestSession session, int index) {
        Location center = new Location(session.slot.world(), session.slot.cx(), session.slot.cy() + 5,
                session.slot.cz() + 5);
        String tag = "honey_lock_digit_" + index;
        for (Entity entity : session.slot.world().getNearbyEntities(center, 8, 6, 4)) {
            if (entity instanceof TextDisplay display && entity.getScoreboardTags().contains(tag)) {
                display.text(Component.text(String.valueOf(session.honeyEnteredDigits.get(index)),
                        NamedTextColor.WHITE).decorate(TextDecoration.BOLD));
            }
        }
    }

    private void submitHoneyLock(Player player, PartyQuestSession session) {
        long now = System.currentTimeMillis();
        if (session.honeySubmitCooldownUntil > now || session.honeyLockSolved) {
            player.sendTitle("", "비밀번호가 틀렸습니다.", 0, 25, 5);
            return;
        }
        if (session.honeyEnteredDigits.equals(session.honeyPassword)) {
            session.honeyLockSolved = true;
            openHoneyBackDoors(session);
            broadcast(session, "§a나무 뒤 철문이 열렸다!");
            return;
        }
        session.honeySubmitCooldownUntil = now + 5000L;
        setHoneySubmitColor(session, true);
        player.sendTitle("", "비밀번호가 틀렸습니다.", 0, 35, 5);
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f, 0.6f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (isActive(session) && !session.honeyLockSolved) {
                setHoneySubmitColor(session, false);
            }
        }, 100L);
    }

    private void setHoneySubmitColor(PartyQuestSession session, boolean red) {
        Location center = new Location(session.slot.world(), session.slot.cx(), session.slot.cy() + 5,
                session.slot.cz() + 5);
        for (Entity entity : session.slot.world().getNearbyEntities(center, 8, 6, 4)) {
            if (entity instanceof TextDisplay display
                    && entity.getScoreboardTags().contains(HoneyBeeRescueQuest.LOCK_SUBMIT_TAG)) {
                display.text(LEGACY.deserialize((red ? "§c" : "§9") + "§l#"));
            }
        }
    }

    private void openHoneyBackDoors(PartyQuestSession session) {
        setDoorOpen(session.slot.world().getBlockAt(session.slot.cx(), session.slot.cy() + 1,
                session.slot.cz() - 5), true);
        Location sound = new Location(session.slot.world(), session.slot.cx(), session.slot.cy() + 2,
                session.slot.cz() - 5);
        session.slot.world().playSound(sound, Sound.BLOCK_IRON_DOOR_OPEN, SoundCategory.BLOCKS, 1.2f, 0.8f);
        forEachMember(session, player -> player.playSound(player.getLocation(),
                Sound.BLOCK_IRON_DOOR_OPEN, SoundCategory.PLAYERS, 1.0f, 0.8f));
    }

    private void setDoorOpen(Block block, boolean open) {
        if (block.getBlockData() instanceof Door door) {
            door.setOpen(open);
            block.setBlockData(door, false);
            Block other = door.getHalf() == Bisected.Half.TOP ? block.getRelative(BlockFace.DOWN)
                    : block.getRelative(BlockFace.UP);
            if (other.getBlockData() instanceof Door otherDoor) {
                otherDoor.setOpen(open);
                other.setBlockData(otherDoor, false);
            }
        }
    }

    private void handleHoneyDoor(Player player, PartyQuestSession session, Block block) {
        if (session.stage != 1) {
            return;
        }
        int front = honeyQuest.treeDoorIndex(session, block, true);
        if (front >= 0) {
            teleport(player, honeyQuest.hintRoomSpawn(session, front));
            player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_DOOR_OPEN, SoundCategory.PLAYERS, 0.8f, 1.1f);
            return;
        }
        int back = honeyQuest.treeDoorIndex(session, block, false);
        if (back >= 0 && !session.honeyLockSolved) {
            player.sendActionBar(Component.text("비밀번호를 먼저 맞춰야 합니다.", NamedTextColor.RED));
            return;
        }
        int hint = honeyQuest.hintRoomIndexAt(session, block.getLocation());
        if (hint >= 0 && block.getType() == Material.OAK_DOOR) {
            teleport(player, honeyQuest.stageOneSpawn(session));
            player.playSound(player.getLocation(), Sound.BLOCK_WOODEN_DOOR_OPEN, SoundCategory.PLAYERS, 0.8f, 1.1f);
        }
    }

    private void completeHoneyStageOne(PartyQuestSession session) {
        if (!isActive(session) || session.stage != 1 || !session.honeyLockSolved) {
            return;
        }
        session.stage = 2;
        session.honeySeeds = 0;
        clearQuestMobs(session);
        updateProgressBar(session);
        session.honeyBeeBar = BossBar.bossBar(Component.text("납치된 벌 체력: 20 | 빨간 꽃, 주황 꽃, 흰 꽃, 분홍 꽃, 보라색 꽃, 파란색 꽃",
                NamedTextColor.RED), 1f, BossBar.Color.RED, BossBar.Overlay.PROGRESS);
        forEachMember(session, player -> {
            player.showBossBar(session.honeyBeeBar);
            teleport(player, honeyQuest.stageTwoSpawn(session));
        });
        runHoneyStageTwoIntro(session);
    }

    private void spawnCaptiveBee(PartyQuestSession session) {
        Location loc = honeyCaptiveLocation(session);
        loc.setYaw(ThreadLocalRandom.current().nextFloat(0f, 360f));
        Bee bee = (Bee) loc.getWorld().spawnEntity(loc, EntityType.BEE, CreatureSpawnEvent.SpawnReason.CUSTOM);
        bee.addScoreboardTag(QUEST_MOB_TAG);
        bee.addScoreboardTag(HONEY_CAPTIVE_BEE_TAG);
        bee.getPersistentDataContainer().set(mobSessionKey, PersistentDataType.STRING, session.id.toString());
        bee.setBaby();
        bee.setAgeLock(true);
        bee.setAI(false);
        bee.setInvulnerable(true);
        bee.setPersistent(true);
        bee.setRemoveWhenFarAway(false);
        session.honeyCaptiveBee = bee.getUniqueId();
        session.mobs.add(bee.getUniqueId());
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (bee.isValid()) {
                bee.customName(Component.text("납치된 벌", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD));
                bee.setCustomNameVisible(true);
            }
        }, 5L);
    }

    private Location honeyCaptiveLocation(PartyQuestSession session) {
        return new Location(session.slot.world(), session.slot.cx() + HoneyBeeRescueQuest.STAGE_TWO_OFFSET_X + 0.5,
                session.slot.cy() + 2.0, session.slot.cz() + 0.5);
    }

    private boolean handleHoneyBlockInteract(PlayerInteractEvent event, Player player, PartyQuestSession session) {
        Block block = event.getClickedBlock();
        if (block == null || session.stage != 2 || !session.honeyStageTwoStarted) {
            return false;
        }
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && block.getType() == Material.GRASS_BLOCK) {
            boolean testPlayer = "y0x79min".equalsIgnoreCase(player.getName());
            if ((!testPlayer && session.honeySeeds <= 0) || !isHoneyPlantableEdge(session, block.getLocation())) {
                return false;
            }
            Block plantBlock = block.getRelative(BlockFace.UP);
            if (plantBlock.getType() != Material.AIR) {
                player.sendActionBar(Component.text("여기에는 씨앗을 심을 수 없습니다.", NamedTextColor.RED));
                event.setCancelled(true);
                return true;
            }
            event.setCancelled(true);
            if (session.honeySeeds > 0) {
                session.honeySeeds--;
            }
            plantBlock.setType(Material.MANGROVE_PROPAGULE, false);
            HoneyFlower flower = randomHoneyFlowerForPlant(session);
            TextDisplay timer = spawnFloatingText(plantBlock.getLocation().add(0.5, 1.3, 0.5),
                    "10s", NamedTextColor.YELLOW, 1.0f);
            session.honeyPlants.put(blockKey(plantBlock.getX(), plantBlock.getY(), plantBlock.getZ()),
                    new HoneyPlant(flower, System.currentTimeMillis() + 10_000L, timer.getUniqueId()));
            updateProgressBar(session);
            return true;
        }
        if (event.getAction() == Action.LEFT_CLICK_BLOCK) {
            String key = blockKey(block.getX(), block.getY(), block.getZ());
            HoneyPlant plant = session.honeyPlants.get(key);
            if (plant == null) {
                return false;
            }
            event.setCancelled(true);
            if (!plant.grown) {
                player.sendActionBar(Component.text("아직 꽃이 자라지 않았습니다.", NamedTextColor.YELLOW));
                return true;
            }
            if (session.honeyCarriedFlowers.containsKey(player.getUniqueId())) {
                player.sendMessage("§e이미 꽃을 들고있으니 먼저 납치된 벌에게 전해주자");
                player.sendTitle("", "이미 꽃을 들고있으니 먼저 납치된 벌에게 전해주자", 0, 35, 5);
                return true;
            }
            block.setType(Material.AIR, false);
            removeDisplay(plant.display);
            session.honeyPlants.remove(key);
            session.honeyCarriedFlowers.put(player.getUniqueId(), plant.flower);
            ItemDisplay display = (ItemDisplay) player.getWorld().spawnEntity(player.getEyeLocation(),
                    EntityType.ITEM_DISPLAY);
            display.setItemStack(new ItemStack(plant.flower.material));
            display.setBillboard(Display.Billboard.CENTER);
            display.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                    new Vector3f(0.7f, 0.7f, 0.7f), new AxisAngle4f()));
            display.addScoreboardTag(HoneyBeeRescueQuest.DISPLAY_TAG);
            session.honeyFlowerDisplays.put(player.getUniqueId(), display.getUniqueId());
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.8f, 1.3f);
            return true;
        }
        return false;
    }

    public boolean isHoneyFlowerCarryBlocked(Player player) {
        if (player == null) {
            return false;
        }
        PartyQuestSession session = sessions.get(player.getUniqueId());
        return session != null
                && HoneyBeeRescueQuest.ID.equals(session.questId)
                && session.stage == 2
                && session.honeyCarriedFlowers.containsKey(player.getUniqueId());
    }

    private boolean isHoneyPlantableEdge(PartyQuestSession session, Location loc) {
        double dx = loc.getBlockX() + 0.5 - (session.slot.cx() + HoneyBeeRescueQuest.STAGE_TWO_OFFSET_X + 0.5);
        double dz = loc.getBlockZ() + 0.5 - (session.slot.cz() + 0.5);
        double dist = Math.sqrt(dx * dx + dz * dz);
        return dist >= HoneyBeeRescueQuest.STAGE_TWO_RADIUS - 4.0
                && dist <= HoneyBeeRescueQuest.STAGE_TWO_RADIUS - 2.0;
    }

    private TextDisplay spawnFloatingText(Location loc, String text, NamedTextColor color, float scale) {
        TextDisplay display = (TextDisplay) loc.getWorld().spawnEntity(loc, EntityType.TEXT_DISPLAY);
        display.text(Component.text(text, color).decorate(TextDecoration.BOLD));
        display.setBillboard(Display.Billboard.CENTER);
        display.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f(scale, scale, scale), new AxisAngle4f()));
        display.addScoreboardTag(HoneyBeeRescueQuest.DISPLAY_TAG);
        return display;
    }

    private void tickHoneySession(PartyQuestSession session, long now) {
        updateHoneyPlants(session, now);
        updateHoneyCarriedFlowers(session);
        if (session.stage != 2 || !session.honeyStageTwoStarted || session.honeyCompletedFlowers) {
            return;
        }
        if (session.honeyCaptiveBee == null || Bukkit.getEntity(session.honeyCaptiveBee) == null) {
            spawnCaptiveBee(session);
        }
        long seedInterval = (long) (20_000L * (1.0 + (20 - session.honeyBeeHealth) * 0.05));
        if (now - session.honeyLastSeedDropAt >= seedInterval) {
            session.honeyLastSeedDropAt = now;
            dropHoneySeed(session);
        }
        if (now - session.honeyLastAngryBeeSpawnAt >= 2000L) {
            session.honeyLastAngryBeeSpawnAt = now;
            spawnAngryBee(session);
        }
        updateAngryBees(session);
    }

    private void updateHoneyPlants(PartyQuestSession session, long now) {
        for (Map.Entry<String, HoneyPlant> entry : new ArrayList<>(session.honeyPlants.entrySet())) {
            HoneyPlant plant = entry.getValue();
            Entity display = Bukkit.getEntity(plant.display);
            long left = Math.max(0L, (plant.growAt - now + 999L) / 1000L);
            if (!plant.grown && display instanceof TextDisplay text) {
                text.text(Component.text(left + "s", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD));
            }
            if (!plant.grown && now >= plant.growAt) {
                String[] parts = entry.getKey().split(":");
                Block block = session.slot.world().getBlockAt(Integer.parseInt(parts[0]), Integer.parseInt(parts[1]),
                        Integer.parseInt(parts[2]));
                block.setType(plant.flower.material, false);
                plant.grown = true;
                if (display instanceof TextDisplay text) {
                    text.text(Component.text(plant.flower.golden ? "황금민들레" : "꽃", plant.flower.color)
                            .decorate(TextDecoration.BOLD));
                }
                if (plant.flower.golden && !plant.goldenAnnounced) {
                    plant.goldenAnnounced = true;
                    sendTitle(session, "어디선가 황금민들레가 자랐다!",
                            "납치된 벌에게 가져다주면 보상이 50% 늘어난다.", 5, 70, 10);
                }
            }
        }
    }

    private void updateHoneyCarriedFlowers(PartyQuestSession session) {
        Location captive = honeyCaptiveLocation(session);
        for (UUID uuid : new ArrayList<>(session.honeyCarriedFlowers.keySet())) {
            Player player = Bukkit.getPlayer(uuid);
            UUID displayId = session.honeyFlowerDisplays.get(uuid);
            Entity display = displayId == null ? null : Bukkit.getEntity(displayId);
            if (player == null || !player.isOnline() || sessions.get(uuid) != session) {
                if (display != null) {
                    display.remove();
                }
                if (player != null && player.isOnline()) {
                    clearHoneyCarrierSlow(player);
                }
                session.honeyCarriedFlowers.remove(uuid);
                session.honeyFlowerDisplays.remove(uuid);
                continue;
            }
            player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 0, false, false, true));
            if (display != null) {
                Location loc = player.getEyeLocation()
                        .add(player.getEyeLocation().getDirection().normalize().multiply(1.2))
                        .add(0, -0.25, 0);
                display.teleport(loc);
            }
            if (player.getLocation().distanceSquared(captive) <= 9.0) {
                deliverHoneyFlower(session, player);
            }
        }
    }

    private void deliverHoneyFlower(PartyQuestSession session, Player player) {
        HoneyFlower flower = session.honeyCarriedFlowers.remove(player.getUniqueId());
        UUID displayId = session.honeyFlowerDisplays.remove(player.getUniqueId());
        removeDisplay(displayId);
        clearHoneyCarrierSlow(player);
        if (flower == null) {
            return;
        }
        Location captive = honeyCaptiveLocation(session);
        if (flower.golden) {
            session.honeyGoldenDandelionDelivered = true;
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 1.0f, 2.0f);
            captive.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, captive.clone().add(0, 1.0, 0),
                    45, 0.7, 0.7, 0.7, 0.03);
            updateHoneyBeeBar(session);
            return;
        }
        if (session.honeyGivenFlowers.add(flower)) {
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.7f, 1.8f);
            captive.getWorld().spawnParticle(Particle.HAPPY_VILLAGER, captive.clone().add(0, 1.0, 0),
                    25, 0.6, 0.6, 0.6, 0.02);
            updateHoneyBeeBar(session);
            if (session.honeyGivenFlowers.size() >= HoneyFlower.requiredCount()) {
                completeHoneyFlowerObjective(session);
            }
        } else {
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f, 0.5f);
            captive.getWorld().spawnParticle(Particle.ASH, captive.clone().add(0, 1.0, 0),
                    20, 0.5, 0.5, 0.5, 0.01);
            player.sendTitle("", "이미준꽃", 0, 35, 5);
        }
    }

    private void clearHoneyCarrierSlow(Player player) {
        PotionEffect effect = player.getPotionEffect(PotionEffectType.SLOWNESS);
        if (effect != null && effect.getAmplifier() == 0 && effect.getDuration() <= 60) {
            player.removePotionEffect(PotionEffectType.SLOWNESS);
        }
    }

    private void dropHoneySeed(PartyQuestSession session) {
        Location loc = honeyCaptiveLocation(session).add(ThreadLocalRandom.current().nextDouble(-1.4, 1.4),
                0.2, ThreadLocalRandom.current().nextDouble(-1.4, 1.4));
        Item item = loc.getWorld().dropItem(loc, new ItemStack(Material.SPIDER_EYE));
        item.addScoreboardTag(HONEY_SEED_TAG);
        item.addScoreboardTag(HoneyBeeRescueQuest.DISPLAY_TAG);
        item.getPersistentDataContainer().set(honeySeedSessionKey, PersistentDataType.STRING, session.id.toString());
        item.setPickupDelay(0);
    }

    private HoneyFlower randomHoneyFlowerForPlant(PartyQuestSession session) {
        if (!session.honeyGoldenDandelionSpawned && ThreadLocalRandom.current().nextDouble() < 0.01) {
            session.honeyGoldenDandelionSpawned = true;
            return HoneyFlower.GOLDEN_DANDELION;
        }
        return HoneyFlower.randomRequired();
    }

    private void spawnAngryBee(PartyQuestSession session) {
        Location center = honeyCaptiveLocation(session);
        int dir = ThreadLocalRandom.current().nextInt(4);
        double r = 17.5;
        double x = switch (dir) {
            case 0 -> center.getX() + r;
            case 1 -> center.getX() - r;
            default -> center.getX() + ThreadLocalRandom.current().nextDouble(-r, r);
        };
        double z = switch (dir) {
            case 2 -> center.getZ() + r;
            case 3 -> center.getZ() - r;
            default -> center.getZ() + ThreadLocalRandom.current().nextDouble(-r, r);
        };
        Location spawn = facing(new Location(center.getWorld(), x, session.slot.cy() + 2.0, z), center);
        LivingEntity entity = spawnQuestMob(session, EntityType.BEE, spawn);
        entity.addScoreboardTag(HONEY_ANGRY_BEE_TAG);
        entity.customName(Component.text("화난 벌", NamedTextColor.RED).decorate(TextDecoration.BOLD));
        entity.setCustomNameVisible(true);
        entity.setGlowing(true);
        if (entity instanceof Bee bee) {
            bee.setAnger(20 * 60 * 5);
            AttributeInstance speed = bee.getAttribute(Attribute.MOVEMENT_SPEED);
            if (speed != null) {
                speed.setBaseValue(speed.getBaseValue() * 1.4);
            }
        }
        if (entity instanceof Mob mob) {
            mob.setAI(false);
        }
    }

    private void updateAngryBees(PartyQuestSession session) {
        Location target = honeyCaptiveLocation(session);
        for (UUID uuid : new ArrayList<>(session.mobs)) {
            Entity entity = Bukkit.getEntity(uuid);
            if (!(entity instanceof LivingEntity living) || !entity.getScoreboardTags().contains(HONEY_ANGRY_BEE_TAG)) {
                continue;
            }
            if (!living.isValid()) {
                session.mobs.remove(uuid);
                continue;
            }
            double dist = living.getLocation().distance(target);
            if (dist > 1.5) {
                Vector step = target.toVector().subtract(living.getLocation().toVector()).normalize().multiply(0.4);
                Location next = facing(living.getLocation().add(step), target);
                living.teleport(next);
                living.setVelocity(new Vector(0, 0, 0));
                continue;
            }
            living.setVelocity(new Vector(0, 0, 0));
            Location fx = living.getLocation().add(0, 0.8, 0);
            living.getWorld().spawnParticle(Particle.ANGRY_VILLAGER, fx, 7, 0.25, 0.25, 0.25, 0.0);
            if (System.currentTimeMillis() - session.honeyLastBeeDamageAt >= 1000L && session.honeyBeeHealth > 0) {
                session.honeyLastBeeDamageAt = System.currentTimeMillis();
                damageCaptiveBee(session);
            }
        }
    }

    private void damageCaptiveBee(PartyQuestSession session) {
        session.honeyBeeHealth = Math.max(0, session.honeyBeeHealth - 1);
        Location loc = honeyCaptiveLocation(session).add(ThreadLocalRandom.current().nextDouble(-0.6, 0.6),
                ThreadLocalRandom.current().nextDouble(0.8, 1.6),
                ThreadLocalRandom.current().nextDouble(-0.6, 0.6));
        loc.getWorld().spawnParticle(Particle.SWEEP_ATTACK, honeyCaptiveLocation(session).add(0, 1.0, 0),
                3, 0.4, 0.3, 0.4, 0.0);
        forEachMember(session, player -> {
            player.playSound(player.getLocation(), Sound.ENTITY_BEE_HURT, SoundCategory.HOSTILE, 1.0f, 0.9f);
            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_HURT, SoundCategory.PLAYERS, 0.7f, 1.0f);
        });
        TextDisplay damage = spawnFloatingText(loc, "-1", NamedTextColor.RED, 1.0f);
        Bukkit.getScheduler().runTaskLater(plugin, damage::remove, 25L);
        updateHoneyBeeBar(session);
        if (session.honeyBeeHealth <= 0) {
            endSession(session, "납치된 벌을 구하지 못했습니다.", true, true);
        }
    }

    private void updateHoneyBeeBar(PartyQuestSession session) {
        if (session.honeyBeeBar == null) {
            return;
        }
        session.honeyBeeBar.progress(Math.max(0f, Math.min(1f, session.honeyBeeHealth / 20f)));
        session.honeyBeeBar.color(session.honeyGoldenDandelionDelivered ? BossBar.Color.YELLOW : BossBar.Color.RED);
        session.honeyBeeBar.name(Component.text("납치된 벌 체력: " + session.honeyBeeHealth + " | ",
                session.honeyGoldenDandelionDelivered ? NamedTextColor.YELLOW : NamedTextColor.RED)
                .append(honeyFlowerLabel(session, HoneyFlower.RED))
                .append(Component.text(", ", NamedTextColor.GRAY))
                .append(honeyFlowerLabel(session, HoneyFlower.ORANGE))
                .append(Component.text(", ", NamedTextColor.GRAY))
                .append(honeyFlowerLabel(session, HoneyFlower.WHITE))
                .append(Component.text(", ", NamedTextColor.GRAY))
                .append(honeyFlowerLabel(session, HoneyFlower.PINK))
                .append(Component.text(", ", NamedTextColor.GRAY))
                .append(honeyFlowerLabel(session, HoneyFlower.PURPLE))
                .append(Component.text(", ", NamedTextColor.GRAY))
                .append(honeyFlowerLabel(session, HoneyFlower.BLUE)));
    }

    private Component honeyFlowerLabel(PartyQuestSession session, HoneyFlower flower) {
        NamedTextColor color = session.honeyGivenFlowers.contains(flower) ? flower.color : NamedTextColor.GRAY;
        return Component.text(flower.label, color);
    }

    private void completeHoneyFlowerObjective(PartyQuestSession session) {
        if (session.honeyCompletedFlowers) {
            return;
        }
        session.honeyCompletedFlowers = true;
        for (UUID uuid : new ArrayList<>(session.mobs)) {
            Entity entity = Bukkit.getEntity(uuid);
            if (entity instanceof LivingEntity living && living.getScoreboardTags().contains(HONEY_ANGRY_BEE_TAG)) {
                living.setInvulnerable(true);
                living.setVelocity(new Vector(0, 0, 0));
                if (living instanceof Mob mob) {
                    mob.setAI(false);
                }
            }
        }
        sendTitle(session, "", "모든꽃의 향을 담은 꿀을 만들어냈다", 0, 45, 5);
        spawnRisingHoneycomb(session);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!isActive(session)) {
                return;
            }
            sendTitle(session, "", "꿀냄새를 맡은 납치된벌의 가족이 구하러왔다", 0, 60, 5);
            spawnFamilyBees(session);
            playFamilyBeeWingLoop(session, 100L);
            Bukkit.getScheduler().runTaskLater(plugin, () -> completeQuest(session), 100L);
        }, 20L);
    }

    private void playFamilyBeeWingLoop(PartyQuestSession session, long durationTicks) {
        for (long tick = 0L; tick < durationTicks; tick += 10L) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!isActive(session) || session.honeyCompletedFlowers && session.completed) {
                    return;
                }
                forEachMember(session, player -> {
                    player.playSound(player.getLocation(), Sound.ENTITY_BEE_LOOP,
                            SoundCategory.HOSTILE, 1.2f, 0.75f);
                    player.playSound(player.getLocation(), Sound.ENTITY_BEE_LOOP_AGGRESSIVE,
                            SoundCategory.HOSTILE, 0.8f, 0.8f);
                });
            }, tick);
        }
    }

    private void spawnRisingHoneycomb(PartyQuestSession session) {
        Location base = honeyCaptiveLocation(session).add(-0.5, 1.8, -0.5);
        BlockDisplay display = (BlockDisplay) base.getWorld().spawnEntity(base, EntityType.BLOCK_DISPLAY);
        display.setBlock(Material.HONEYCOMB_BLOCK.createBlockData());
        display.addScoreboardTag(HoneyBeeRescueQuest.DISPLAY_TAG);
        display.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f(1.2f, 1.2f, 1.2f), new AxisAngle4f()));
        for (int i = 1; i <= 20; i++) {
            int step = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (display.isValid()) {
                    display.teleport(base.clone().add(0, step * 0.06, 0));
                }
            }, i);
        }
    }

    private void spawnFamilyBees(PartyQuestSession session) {
        Location center = honeyCaptiveLocation(session);
        double r = HoneyBeeRescueQuest.STAGE_TWO_RADIUS - 2.0;
        Vector[] dirs = { new Vector(1, 0, 0), new Vector(-1, 0, 0), new Vector(0, 0, 1), new Vector(0, 0, -1) };
        for (Vector dir : dirs) {
            Location wall = center.clone().add(dir.clone().multiply(HoneyBeeRescueQuest.STAGE_TWO_RADIUS - 3.0))
                    .add(0, 1.8, 0);
            playFamilyBeeBreachEffect(wall, dir);
            Location loc = facing(center.clone().add(dir.clone().multiply(r)).add(0, 1.0, 0), center);
            Bee bee = (Bee) loc.getWorld().spawnEntity(loc, EntityType.BEE, CreatureSpawnEvent.SpawnReason.CUSTOM);
            bee.addScoreboardTag(QUEST_MOB_TAG);
            bee.getPersistentDataContainer().set(mobSessionKey, PersistentDataType.STRING, session.id.toString());
            bee.setAI(false);
            bee.setInvulnerable(true);
            bee.setPersistent(true);
            AttributeInstance scale = bee.getAttribute(Attribute.SCALE);
            if (scale != null) {
                scale.setBaseValue(6.0);
            }
            bee.getWorld().playSound(loc, Sound.ENTITY_BEE_LOOP, SoundCategory.HOSTILE, 1.2f, 0.7f);
            bee.setVelocity(dir.clone().multiply(-0.05));
            session.mobs.add(bee.getUniqueId());
        }
    }

    private void playFamilyBeeBreachEffect(Location wall, Vector dir) {
        World world = wall.getWorld();
        if (world == null) {
            return;
        }
        Location front = wall.clone().subtract(dir.clone().normalize().multiply(1.0));
        world.spawnParticle(Particle.EXPLOSION, front, 12, 1.1, 1.1, 1.1, 0.0);
        world.spawnParticle(Particle.POOF, front, 90, 1.4, 1.1, 1.4, 0.13);
        world.spawnParticle(Particle.CLOUD, front, 45, 1.0, 0.8, 1.0, 0.08);
        world.spawnParticle(Particle.BLOCK, front, 85, 1.15, 1.0, 1.15, 0.08,
                Material.OAK_LEAVES.createBlockData());
        world.playSound(front, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.HOSTILE, 1.8f, 0.7f);
        world.playSound(front, Sound.ENTITY_BEE_LOOP, SoundCategory.HOSTILE, 1.8f, 0.65f);
        world.playSound(front, Sound.ENTITY_BEE_LOOP_AGGRESSIVE, SoundCategory.HOSTILE, 1.3f, 0.75f);
        world.playSound(front, Sound.BLOCK_BEEHIVE_EXIT, SoundCategory.HOSTILE, 1.2f, 0.8f);
    }

    private Location facing(Location from, Location to) {
        Vector direction = to.toVector().subtract(from.toVector());
        direction.setY(0.0);
        if (direction.lengthSquared() > 0.0001) {
            from.setDirection(direction);
        }
        return from;
    }

    private void removeDisplay(UUID uuid) {
        if (uuid == null) {
            return;
        }
        Entity entity = Bukkit.getEntity(uuid);
        if (entity != null) {
            entity.remove();
        }
    }

    private PartyQuestSession sessionAt(Location loc, String questId) {
        if (loc == null) {
            return null;
        }
        for (PartyQuestSession session : new HashSet<>(sessions.values())) {
            if (!questId.equals(session.questId) || session.slot.world() != loc.getWorld()) {
                continue;
            }
            double rangeX = PyramidTreasureQuest.ID.equals(questId) ? 340.0 : 220.0;
            double rangeZ = PyramidTreasureQuest.ID.equals(questId) ? 140.0 : 120.0;
            if (Math.abs(loc.getX() - session.slot.cx()) < rangeX
                    && Math.abs(loc.getZ() - session.slot.cz()) < rangeZ
                    && Math.abs(loc.getY() - session.slot.cy()) < 80) {
                return session;
            }
        }
        return null;
    }

    private int findFreeRoom(String questId) {
        int first;
        int last;
        if (PyramidTreasureQuest.ID.equals(questId)) {
            first = PyramidTreasureQuest.FIRST_ROOM;
            last = PyramidTreasureQuest.LAST_ROOM;
        } else if (HoneyBeeRescueQuest.ID.equals(questId)) {
            first = HoneyBeeRescueQuest.FIRST_ROOM;
            last = HoneyBeeRescueQuest.LAST_ROOM;
        } else {
            first = ESCAPE_FIRST_ROOM;
            last = ESCAPE_LAST_ROOM;
        }
        for (int i = first; i <= last; i++) {
            UUID owner = roomOccupants.get(i);
            if (owner == null) {
                return i;
            }
            PartyQuestSession session = sessions.get(owner);
            Player player = Bukkit.getPlayer(owner);
            if (session == null || player == null || !player.isOnline()) {
                if (session != null) {
                    endSession(session, null, true, true);
                } else {
                    roomOccupants.remove(i);
                }
                return i;
            }
        }
        return -1;
    }

    private RoomSlot roomSlot(int index) {
        int col = index % 10;
        int row = index / 10;
        return new RoomSlot(Bukkit.getWorld(PARTY_QUEST_WORLD), 1000 + col * ROOM_SPACING, 20,
                1000 + row * ROOM_SPACING);
    }

    private boolean roomExists(RoomSlot slot) {
        return slot.world().getBlockAt(slot.cx(), slot.cy(), slot.cz()).getType() == Material.BEDROCK;
    }

    private void showFloatingKey(Location base, Material material, String plusText) {
        Location itemLoc = base.clone().add(0, 1.45, 0);
        TextDisplay text = (TextDisplay) base.getWorld().spawnEntity(itemLoc, EntityType.TEXT_DISPLAY);
        text.text(itemSprite("item/trial_key").append(Component.text(" " + plusText, NamedTextColor.YELLOW)
                .decorate(TextDecoration.BOLD)));
        text.setBillboard(Display.Billboard.CENTER);
        text.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f(1.25f, 1.25f, 1.25f), new AxisAngle4f()));
        text.addScoreboardTag(EscapePrisonQuest.DISPLAY_TAG);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            text.remove();
        }, 30L);
    }

    private void showStageTwoHintOnly(PartyQuestSession session, Location loc) {
        if (ThreadLocalRandom.current().nextDouble() >= 0.03) {
            return;
        }
        int pick = ThreadLocalRandom.current().nextInt(3);
        Component text = switch (pick) {
            case 0 -> Component.text("상자위치는 " + session.trueChestLayer + "층...", NamedTextColor.AQUA)
                    .decorate(TextDecoration.BOLD);
            case 1 -> Component.text("상자위치는 " + session.trueChestCol + "열...", NamedTextColor.AQUA)
                    .decorate(TextDecoration.BOLD);
            default -> Component.text("상자위치는 " + session.trueChestRow + "행...", NamedTextColor.AQUA)
                    .decorate(TextDecoration.BOLD);
        };
        TextDisplay display = (TextDisplay) loc.getWorld().spawnEntity(loc.clone().add(0, 3.5, 0),
                EntityType.TEXT_DISPLAY);
        display.text(text);
        display.setBillboard(Display.Billboard.CENTER);
        display.setSeeThrough(true);
        display.setGlowing(true);
        display.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f(1.2f, 1.2f, 1.2f), new AxisAngle4f()));
        display.addScoreboardTag(EscapePrisonQuest.DISPLAY_TAG);
        Bukkit.getScheduler().runTaskLater(plugin, display::remove, 100L);
    }

    private boolean isStageTwoKey(ItemStack item) {
        return escapeQuest.isStageTwoKey(item);
    }

    private void clearQuestMobs(PartyQuestSession session) {
        for (UUID uuid : new ArrayList<>(session.mobs)) {
            Entity entity = Bukkit.getEntity(uuid);
            if (entity != null) {
                plugin.getMonsterManager().removeInstance(entity);
                entity.remove();
            }
        }
        session.mobs.clear();
        session.pyramidWaveLanes.clear();
        session.pyramidWaveNextMoveAt.clear();
        session.pyramidWaveSteps.clear();
        session.pyramidWaveProgress.clear();
        session.pyramidPendingSpawns = 0;
        session.pyramidWavePulseAt = 0L;
        session.pyramidWaveSpawnIndex = 0;
        session.pyramidWavePulseCount = 0;
        session.pyramidWaveBlocksSinceLastSpawn = 0.0;
    }

    private void clearRoomEntities(PartyQuestSession session) {
        clearQuestMobs(session);
        Location center;
        double rangeX;
        double rangeZ;
        if (PyramidTreasureQuest.ID.equals(session.questId)) {
            center = new Location(session.slot.world(), session.slot.cx() + 70, session.slot.cy() + 20,
                    session.slot.cz());
            rangeX = 235;
            rangeZ = 145;
        } else if (HoneyBeeRescueQuest.ID.equals(session.questId)) {
            center = new Location(session.slot.world(), session.slot.cx() + 50, session.slot.cy() + 20,
                    session.slot.cz() + 15);
            rangeX = 210;
            rangeZ = 115;
        } else {
            center = new Location(session.slot.world(),
                    session.slot.cx() + EscapePrisonQuest.STAGE_TWO_OFFSET_X, session.slot.cy() + 8, session.slot.cz());
            rangeX = 110;
            rangeZ = 35;
        }
        for (Entity entity : session.slot.world().getNearbyEntities(center, rangeX, 80, rangeZ)) {
            if (entity instanceof Player) {
                continue;
            }
            if (entity.getScoreboardTags().contains(EscapePrisonQuest.DISPLAY_TAG)
                    || entity.getScoreboardTags().contains(QUEST_MOB_TAG)) {
                plugin.getMonsterManager().removeInstance(entity);
                entity.remove();
            }
        }
    }

    private void forceLoadRoomChunks(RoomSlot slot, String questId, boolean force) {
        if (slot.world() == null) {
            return;
        }
        if (PyramidTreasureQuest.ID.equals(questId)) {
            setForceLoadedRect(slot.world(), slot.cx() - 24, slot.cx() + 24,
                    slot.cz() - 24, slot.cz() + 24, force);
            for (int i = 0; i < 4; i++) {
                int startX = slot.cx() - 120 + (i % 2) * 140;
                int centerZ = slot.cz() - 80 + (i / 2) * 160;
                setForceLoadedRect(slot.world(), startX - 4, startX + 64,
                        centerZ - 13, centerZ + 14, force);
            }
            int stageTwoX = slot.cx() + PyramidTreasureQuest.STAGE_TWO_OFFSET_X;
            setForceLoadedRect(slot.world(), stageTwoX - 25, stageTwoX + 21,
                    slot.cz() - 17, slot.cz() + 17, force);
            return;
        }
        setForceLoadedRect(slot.world(), slot.cx() - 64, slot.cx() + 176,
                slot.cz() - 48, slot.cz() + 64, force);
    }

    private void setForceLoadedRect(World world, int minX, int maxX, int minZ, int maxZ, boolean force) {
        int minChunkX = minX >> 4;
        int maxChunkX = maxX >> 4;
        int minChunkZ = minZ >> 4;
        int maxChunkZ = maxZ >> 4;
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                world.setChunkForceLoaded(chunkX, chunkZ, force);
            }
        }
    }

    private void ensureWorld() {
        if (Bukkit.getWorld(PARTY_QUEST_WORLD) != null) {
            return;
        }
        WorldCreator creator = new WorldCreator(PARTY_QUEST_WORLD);
        creator.environment(World.Environment.NORMAL);
        creator.generator(new VoidChunkGenerator());
        World world = creator.createWorld();
        if (world == null) {
            return;
        }
        world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
        world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
        world.setGameRule(GameRule.LOCATOR_BAR, false);
        world.setTime(6000L);
        world.setSpawnLocation(0, 64, 0);
    }

    private void applyGlowTeam(LivingEntity entity, boolean blue) {
        PartyQuestSession session = sessionByMob(entity);
        String name = "pq_" + (blue ? "blue_" : "red_") + (session == null ? "misc" : session.roomIndex);
        entity.setGlowing(true);
        applyGlowTeam(Bukkit.getScoreboardManager().getMainScoreboard(), entity, name, blue);
        if (session != null) {
            forEachMember(session, player -> applyGlowTeam(player.getScoreboard(), entity, name, blue));
            session.glowTeams.add(name);
        }
    }

    private void applyGlowTeam(Scoreboard board, LivingEntity entity, String name, boolean blue) {
        if (board == null || entity == null) {
            return;
        }
        Team team = board.getTeam(name);
        if (team == null) {
            team = board.registerNewTeam(name);
        }
        team.color(blue ? NamedTextColor.BLUE : NamedTextColor.RED);
        team.addEntry(entity.getUniqueId().toString());
    }

    public void refreshGlowFor(Player player) {
        if (player == null) {
            return;
        }
        PartyQuestSession session = sessions.get(player.getUniqueId());
        if (session == null) {
            return;
        }
        if (session.stage != 3) {
            return;
        }
        for (UUID uuid : new ArrayList<>(session.mobs)) {
            Entity entity = Bukkit.getEntity(uuid);
            if (!(entity instanceof LivingEntity living) || entity.getType() != EntityType.RAVAGER) {
                continue;
            }
            boolean blue = living.getScoreboardTags().contains("pq_blue_guardian");
            if (blue || living.getScoreboardTags().contains("pq_red_guardian")) {
                String name = "pq_" + (blue ? "blue_" : "red_") + session.roomIndex;
                living.setGlowing(true);
                applyGlowTeam(player.getScoreboard(), living, name, blue);
            }
        }
    }

    private void removeGlowTeams(PartyQuestSession session) {
        for (String teamName : new ArrayList<>(session.glowTeams)) {
            unregisterGlowTeam(Bukkit.getScoreboardManager().getMainScoreboard(), teamName);
            forEachMember(session, player -> unregisterGlowTeam(player.getScoreboard(), teamName));
        }
        session.glowTeams.clear();
    }

    private void unregisterGlowTeam(Scoreboard board, String teamName) {
        if (board == null) {
            return;
        }
        Team team = board.getTeam(teamName);
        if (team != null) {
            team.unregister();
        }
    }

    private void refundPaid(Map<UUID, Long> paid) {
        for (Map.Entry<UUID, Long> entry : paid.entrySet()) {
            plugin.getPlayerInfoManager().addMoney(entry.getKey(), entry.getValue());
        }
    }

    private void closeNearbyInventories(RoomSlot slot) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getWorld() == slot.world() && player.getLocation()
                    .distanceSquared(new Location(slot.world(), slot.cx(), slot.cy(), slot.cz())) < 160 * 160) {
                player.closeInventory();
            }
        }
    }

    private Location stageOneSpawn(PartyQuestSession session) {
        return new Location(session.slot.world(), session.slot.cx() + 0.5, session.slot.cy() + 1.1,
                session.slot.cz() + 8.5, 180f, 0f);
    }

    private Location floorSpawn(PartyQuestSession session, int floor) {
        int baseY = session.slot.cy() + (floor - 1) * 7;
        return new Location(session.slot.world(), session.slot.cx() + 0.5, baseY + 1.1, session.slot.cz() - 3.5, 0f,
                0f);
    }

    private Location stageTwoSpawn(PartyQuestSession session) {
        return new Location(session.slot.world(),
                session.slot.cx() + EscapePrisonQuest.STAGE_TWO_OFFSET_X - 1.5, session.slot.cy() + 1.1,
                session.slot.cz() + 0.5, 90f, 0f);
    }

    private Location stageThreeSpawn(PartyQuestSession session) {
        return new Location(session.slot.world(),
                session.slot.cx() + EscapePrisonQuest.STAGE_THREE_OFFSET_X + 0.5, session.slot.cy() + 13.1,
                session.slot.cz() - 6.5, 0f, 0f);
    }

    private Location stageSpawn(PartyQuestSession session) {
        if (PyramidTreasureQuest.ID.equals(session.questId)) {
            return session.stage == 2 ? pyramidQuest.stageTwoSpawn(session) : pyramidQuest.stageOneSpawn(session);
        }
        if (HoneyBeeRescueQuest.ID.equals(session.questId)) {
            return session.stage == 2 ? honeyQuest.stageTwoSpawn(session) : honeyQuest.stageOneSpawn(session);
        }
        return switch (session.stage) {
            case 2 -> stageTwoSpawn(session);
            case 3 -> stageThreeSpawn(session);
            default -> stageOneSpawn(session);
        };
    }

    public Location exitLocation() {
        return new Location(Bukkit.getWorld(MAIN_WORLD), 7.5, 37, 4.6);
    }

    private Location randomStageOneMobLocation(PartyQuestSession session) {
        return new Location(session.slot.world(),
                session.slot.cx() + ThreadLocalRandom.current().nextDouble(-10.5, 10.5),
                session.slot.cy() + 1.1,
                session.slot.cz() + ThreadLocalRandom.current().nextDouble(-28.0, -1.5));
    }

    private Location randomStageTwoMobLocation(PartyQuestSession session) {
        return new Location(session.slot.world(),
                session.slot.cx() + EscapePrisonQuest.STAGE_TWO_OFFSET_X
                        + ThreadLocalRandom.current().nextDouble(3.0, 27.0),
                session.slot.cy() + 1.1,
                session.slot.cz() + ThreadLocalRandom.current().nextDouble(-13.0, 14.0));
    }

    private Location randomStageThreeMobLocation(PartyQuestSession session) {
        return new Location(session.slot.world(),
                session.slot.cx() + EscapePrisonQuest.STAGE_THREE_OFFSET_X
                        + ThreadLocalRandom.current().nextDouble(-5.0, 5.0),
                session.slot.cy() + 1.1,
                session.slot.cz() + ThreadLocalRandom.current().nextDouble(-1.0, 6.0));
    }

    private boolean inPad(PartyQuestSession session, Location loc, boolean blue) {
        int cx = session.slot.cx() + EscapePrisonQuest.STAGE_THREE_OFFSET_X;
        int cz = session.slot.cz();
        int minX = blue ? cx + 4 : cx - 6;
        int maxX = blue ? cx + 6 : cx - 4;
        return loc.getBlockX() >= minX && loc.getBlockX() <= maxX
                && loc.getBlockZ() >= cz && loc.getBlockZ() <= cz + 2;
    }

    private int floorByY(PartyQuestSession session, int y) {
        int rel = y - session.slot.cy();
        return Math.max(1, Math.min(EscapePrisonQuest.STAGE_ONE_LAST_FLOOR, rel / 7 + 1));
    }

    private int doorIndexByX(PartyQuestSession session, int x) {
        int dx = x - session.slot.cx();
        if (dx <= -2)
            return 1;
        if (dx == -1 || dx == 0)
            return 2;
        if (dx <= 2)
            return 3;
        return 4;
    }

    private boolean isQuestDoor(Material type) {
        return type == Material.OAK_DOOR || type == Material.CHERRY_DOOR || type == Material.BAMBOO_DOOR
                || type == Material.WARPED_DOOR || type == Material.IRON_DOOR;
    }

    private boolean isStageOneGuardDoor(PartyQuestSession session, Block block) {
        return block.getType() == Material.OAK_DOOR
                && Math.abs(block.getX() - session.slot.cx()) <= 1
                && Math.abs(block.getZ() - session.slot.cz()) <= 1
                && block.getY() >= session.slot.cy() + 1
                && block.getY() <= session.slot.cy() + 3;
    }

    private boolean near(Location loc, int x, int y, int z, int radius) {
        if (loc == null) {
            return false;
        }
        return Math.abs(loc.getBlockX() - x) <= radius
                && Math.abs(loc.getBlockY() - y) <= radius
                && Math.abs(loc.getBlockZ() - z) <= radius;
    }

    private String blockKey(int x, int y, int z) {
        return x + ":" + y + ":" + z;
    }

    private String today() {
        return LocalDate.now(ZoneId.systemDefault()).toString();
    }

    private int countMobs(PartyQuestSession session, EntityType type) {
        int count = 0;
        for (UUID uuid : new ArrayList<>(session.mobs)) {
            Entity entity = Bukkit.getEntity(uuid);
            if (entity == null || !entity.isValid()) {
                session.mobs.remove(uuid);
                continue;
            }
            if (entity.getType() == type) {
                count++;
            }
        }
        return count;
    }

    private boolean isActive(PartyQuestSession session) {
        return session != null && !session.ending && sessions.containsValue(session);
    }

    private PartyQuestSession sessionById(String raw) {
        try {
            UUID id = UUID.fromString(raw);
            for (PartyQuestSession session : new HashSet<>(sessions.values())) {
                if (session.id.equals(id)) {
                    return session;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private PartyQuestSession sessionByMob(LivingEntity entity) {
        String raw = entity.getPersistentDataContainer().get(mobSessionKey, PersistentDataType.STRING);
        return raw == null ? null : sessionById(raw);
    }

    private Player firstOnlineMember(PartyQuestSession session) {
        for (UUID uuid : session.members) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline() && player.getGameMode() != GameMode.SPECTATOR) {
                return player;
            }
        }
        return null;
    }

    private void forEachMember(PartyQuestSession session, java.util.function.Consumer<Player> action) {
        for (UUID uuid : new ArrayList<>(session.members)) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                action.accept(player);
            }
        }
    }

    private void sendTitle(PartyQuestSession session, String title, String subtitle, int fadeIn, int stay,
            int fadeOut) {
        forEachMember(session, player -> player.sendTitle(title, subtitle, fadeIn, stay, fadeOut));
    }

    private void broadcast(PartyQuestSession session, String message) {
        forEachMember(session, player -> player.sendMessage(message));
    }

    private void teleport(Player player, Location location) {
        if (player == null || location == null) {
            return;
        }
        UUID uuid = player.getUniqueId();
        if (sessions.containsKey(uuid)) {
            Location allowedDestination = location.clone();
            allowedQuestTeleportDestinations.put(uuid, allowedDestination);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                Location current = allowedQuestTeleportDestinations.get(uuid);
                if (current == allowedDestination) {
                    allowedQuestTeleportDestinations.remove(uuid);
                }
            }, 5L);
        }
        plugin.getPlayerInfoManager().getNameDisplayUtil().teleportWorldMove(player, location);
    }

    private boolean isMainWorld(World world) {
        return world != null && MAIN_WORLD.equals(world.getName());
    }

    private String formatSec(int seconds) {
        return String.format(Locale.KOREA, "%02d:%02d", seconds / 60, seconds % 60);
    }

    private String formatComma(long value) {
        return String.format(Locale.KOREA, "%,d", value);
    }

    private int applyExpGain(Player player, int baseExp) {
        if (player == null || baseExp <= 0) {
            return 0;
        }
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null) {
            return 0;
        }
        double rate = state.getExpGain() / 100.0;
        if (rate <= 0) {
            rate = 1.0;
        }
        return Math.max(0, (int) Math.round(baseExp * rate));
    }

    private static Component itemSprite(String spritePath) {
        return Component.object(ObjectContents.sprite(
                Key.key("minecraft", "items"),
                Key.key("minecraft", spritePath.toLowerCase(Locale.ROOT)))).color(NamedTextColor.WHITE);
    }

    private int countOpenLobbies(String questId) {
        return openLobbies(questId).size();
    }

    private List<PartyQuestLobby> openLobbies(String questId) {
        List<PartyQuestLobby> out = new ArrayList<>();
        for (PartyQuestLobby lobby : lobbies.values()) {
            if (!lobby.started && Objects.equals(lobby.questId, questId)
                    && lobby.members.size() < maxPlayers(lobby.questId)) {
                out.add(lobby);
            }
        }
        out.sort(Comparator.comparingLong(l -> l.createdAt));
        return out;
    }

    private PartyQuestLobby currentLobby(UUID player) {
        UUID id = lobbyByPlayer.get(player);
        if (id == null) {
            return null;
        }
        PartyQuestLobby lobby = lobbies.get(id);
        if (lobby == null) {
            lobbyByPlayer.remove(player);
        }
        return lobby;
    }

    private void leaveLobby(UUID player, String message) {
        PartyQuestLobby lobby = currentLobby(player);
        if (lobby == null) {
            return;
        }
        lobby.members.remove(player);
        lobbyByPlayer.remove(player);
        Player p = Bukkit.getPlayer(player);
        if (p != null) {
            p.hideBossBar(lobby.bar);
        }
        if (p != null && message != null) {
            p.sendMessage("§7[§b파티퀘스트§7] §f" + message);
        }
        if (lobby.members.isEmpty()) {
            lobbies.remove(lobby.id);
            return;
        }
        String notice = displayName(player) + "님이 모집방에서 나갔습니다.";
        if (!Objects.equals(lobby.owner, player)) {
            refreshLobby(lobby, notice);
        }
        if (Objects.equals(lobby.owner, player)) {
            lobby.owner = lobby.members.get(0);
            refreshLobby(lobby, notice);
            broadcastLobby(lobby, "§7[§b파티퀘스트§7] §f방장이 변경되었습니다.");
        }
    }

    private void closeLobby(PartyQuestLobby lobby, String message) {
        if (lobby == null) {
            return;
        }
        lobbies.remove(lobby.id);
        for (UUID uuid : new ArrayList<>(lobby.members)) {
            lobbyByPlayer.remove(uuid);
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                player.hideBossBar(lobby.bar);
            }
            if (player != null && message != null) {
                player.sendMessage(message);
            }
        }
    }

    private void broadcastLobby(PartyQuestLobby lobby, String message) {
        for (UUID uuid : lobby.members) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                player.sendMessage(message);
            }
        }
    }

    private void refreshLobby(PartyQuestLobby lobby, String notice) {
        updateLobbyBar(lobby);
        for (UUID uuid : new ArrayList<>(lobby.members)) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline() && isMainWorld(player.getWorld())) {
                openLobbyDialog(player, lobby, notice);
            }
        }
    }

    private void showLobbyBar(PartyQuestLobby lobby) {
        updateLobbyBar(lobby);
        for (UUID uuid : lobby.members) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                player.showBossBar(lobby.bar);
            }
        }
    }

    private void updateLobbyBar(PartyQuestLobby lobby) {
        lobby.bar.progress(Math.max(0.05f, Math.min(1f, lobby.members.size() / (float) maxPlayers(lobby.questId))));
        lobby.bar.name(Component.text(questName(lobby.questId) + " 모집방 ", NamedTextColor.GOLD)
                .append(Component.text(lobby.members.size() + "/" + maxPlayers(lobby.questId), NamedTextColor.AQUA))
                .append(Component.text("  파티장: ", NamedTextColor.GRAY))
                .append(Component.text(displayName(lobby.owner), NamedTextColor.WHITE))
                .append(Component.text("  파티원: ", NamedTextColor.GRAY))
                .append(Component.text(lobbyMembersText(lobby), NamedTextColor.WHITE)));
        for (UUID uuid : lobby.members) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null) {
                player.showBossBar(lobby.bar);
            }
        }
    }

    private String lobbyMembersText(PartyQuestLobby lobby) {
        List<String> names = new ArrayList<>();
        for (UUID uuid : lobby.members) {
            if (!uuid.equals(lobby.owner)) {
                names.add(displayName(uuid));
            }
        }
        return names.isEmpty() ? "없음" : String.join(", ", names);
    }

    private String lobbyTooltip(PartyQuestLobby lobby) {
        return "파티장: " + displayName(lobby.owner)
                + "\n파티원: " + lobbyMembersText(lobby)
                + "\n현재 인원: " + lobby.members.size() + "/" + maxPlayers(lobby.questId);
    }

    private Component lobbyTitle(PartyQuestLobby lobby) {
        return Component.text("[", NamedTextColor.DARK_GRAY)
                .append(Component.text(questName(lobby.questId), NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.DARK_GRAY))
                .append(Component.text("모집방", NamedTextColor.AQUA))
                .append(Component.text("  [", NamedTextColor.DARK_GRAY))
                .append(Component.text(lobby.members.size(), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(Component.text("/", NamedTextColor.GRAY))
                .append(Component.text(maxPlayers(lobby.questId), NamedTextColor.GREEN))
                .append(Component.text("]", NamedTextColor.DARK_GRAY))
                .append(Component.text("  파티장: ", NamedTextColor.GRAY))
                .append(Component.text(displayName(lobby.owner), NamedTextColor.WHITE));
    }

    private Component lobbyPlayerLabelComponent(PartyQuestLobby lobby, UUID uuid) {
        Component crown = Objects.equals(lobby.owner, uuid)
                ? Component.text("♛ ", NamedTextColor.GOLD).decorate(TextDecoration.BOLD)
                : Component.empty();
        return crown
                .append(Component.text("[", NamedTextColor.DARK_GRAY))
                .append(Component.text("Lv.", NamedTextColor.YELLOW))
                .append(Component.text(playerLevel(uuid), NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.DARK_GRAY))
                .append(Component.text(displayName(uuid), NamedTextColor.WHITE));
    }

    private ActionButton blankButton() {
        return ActionButton.builder(Component.text(" ", NamedTextColor.DARK_GRAY))
                .width(1)
                .build();
    }

    private int playerLevel(UUID uuid) {
        PlayerState state = plugin.getPlayerStateManager().getState(uuid);
        return state == null ? 1 : state.getLevel();
    }

    private String displayName(UUID uuid) {
        String nick = plugin.getPlayerInfoManager().getDisplayNickname(uuid);
        if (nick != null && !nick.isBlank()) {
            return LEGACY.serialize(LEGACY.deserialize(nick)).replaceAll("(?i)" + '\u00a7' + "[0-9A-FK-ORX]", "");
        }
        Player player = Bukkit.getPlayer(uuid);
        return player == null ? uuid.toString() : player.getName();
    }

    record RoomSlot(World world, int cx, int cy, int cz) {
    }

    private record ClearCountCache(String date, Map<String, Integer> counts, long loadedAtMillis) {
    }

    private static final class PartyQuestLobby {
        private final UUID id;
        private final String questId;
        private UUID owner;
        private final List<UUID> members = new ArrayList<>();
        private final BossBar bar = BossBar.bossBar(Component.text("파티퀘스트 모집방"), 0f, BossBar.Color.BLUE,
                BossBar.Overlay.PROGRESS);
        private final long createdAt = System.currentTimeMillis();
        private boolean started;

        private PartyQuestLobby(UUID id, UUID owner, String questId) {
            this.id = id;
            this.owner = owner;
            this.questId = questId;
        }
    }

    private enum HoneyFlower {
        RED(Material.RED_TULIP, "빨간 꽃", NamedTextColor.RED),
        ORANGE(Material.ORANGE_TULIP, "주황 꽃", NamedTextColor.GOLD),
        WHITE(Material.WHITE_TULIP, "흰 꽃", NamedTextColor.WHITE),
        PINK(Material.PINK_TULIP, "분홍 꽃", NamedTextColor.LIGHT_PURPLE),
        PURPLE(Material.ALLIUM, "보라색 꽃", NamedTextColor.DARK_PURPLE),
        BLUE(Material.CORNFLOWER, "파란색 꽃", NamedTextColor.BLUE),
        GOLDEN_DANDELION(Material.DANDELION, "황금민들레", NamedTextColor.YELLOW, true);

        private final Material material;
        private final String label;
        private final NamedTextColor color;
        private final boolean golden;

        HoneyFlower(Material material, String label, NamedTextColor color) {
            this(material, label, color, false);
        }

        HoneyFlower(Material material, String label, NamedTextColor color, boolean golden) {
            this.material = material;
            this.label = label;
            this.color = color;
            this.golden = golden;
        }

        private static HoneyFlower randomRequired() {
            HoneyFlower[] values = { RED, ORANGE, WHITE, PINK, PURPLE, BLUE };
            return values[ThreadLocalRandom.current().nextInt(values.length)];
        }

        private static int requiredCount() {
            return 6;
        }
    }

    private static final class HoneyPlant {
        private final HoneyFlower flower;
        private final long growAt;
        private final UUID display;
        private boolean grown;
        private boolean goldenAnnounced;

        private HoneyPlant(HoneyFlower flower, long growAt, UUID display) {
            this.flower = flower;
            this.growAt = growAt;
            this.display = display;
        }
    }

    static final class PartyQuestSession {
        final UUID id;
        final String questId;
        final int roomIndex;
        final RoomSlot slot;
        final BossBar timerBar;
        final BossBar progressBar;
        final List<UUID> members = new ArrayList<>();
        final Map<UUID, Long> paidFees = new LinkedHashMap<>();
        UUID lobbyOwner;
        boolean restoreLobbyAfterEnd;
        final Set<UUID> mobs = new HashSet<>();
        final Map<Integer, Integer> trueDoors = new HashMap<>();
        final Set<Integer> openedCorrectFloors = new HashSet<>();
        final Set<String> stage2Chests = new HashSet<>();
        final Map<UUID, Long> chestCooldownUntil = new HashMap<>();
        final Set<String> glowTeams = new HashSet<>();
        final List<Integer> honeyPassword = new ArrayList<>();
        final List<Integer> honeyEnteredDigits = new ArrayList<>();
        final Map<String, HoneyPlant> honeyPlants = new HashMap<>();
        final Set<HoneyFlower> honeyGivenFlowers = new HashSet<>();
        final Map<UUID, HoneyFlower> honeyCarriedFlowers = new HashMap<>();
        final Map<UUID, UUID> honeyFlowerDisplays = new HashMap<>();
        final Set<Integer> pyramidCheckedChests = new HashSet<>();
        final Map<UUID, Integer> pyramidWaveLanes = new HashMap<>();
        final Map<UUID, Long> pyramidWaveNextMoveAt = new HashMap<>();
        final Map<UUID, Integer> pyramidWaveSteps = new HashMap<>();
        final Map<UUID, Double> pyramidWaveProgress = new HashMap<>();
        String trueChest;
        int trueChestLayer;
        int trueChestCol;
        String trueChestRow;
        int stage = 1;
        int stageKeys = 0;
        int escapePoints = 0;
        int honeySeeds = 0;
        int honeyBeeHealth = 20;
        int pyramidKeyChestIndex;
        int pyramidKeySpiderIndex;
        int pyramidWave;
        int pyramidStatueHealth = PyramidTreasureQuest.STATUE_MAX_HEALTH;
        int pyramidPendingSpawns;
        int pyramidWaveSpawnIndex;
        int pyramidWavePulseCount;
        double pyramidWaveBlocksSinceLastSpawn;
        long startedAt;
        long honeySubmitCooldownUntil;
        long honeyLastSeedDropAt;
        long honeyLastAngryBeeSpawnAt;
        long honeyLastBeeDamageAt;
        long pyramidNextWaveAt;
        long pyramidWavePulseAt;
        UUID honeyCaptiveBee;
        BossBar honeyBeeBar;
        BossBar pyramidStatueBar;
        boolean stage2KeyFound;
        boolean introRunning;
        boolean completed;
        boolean ending;
        boolean honeyLockSolved;
        boolean honeyStageTwoStarted;
        boolean honeyCompletedFlowers;
        boolean honeyGoldenDandelionSpawned;
        boolean honeyGoldenDandelionDelivered;
        boolean pyramidKeyFound;
        boolean pyramidWaveStarted;
        boolean pyramidWaveSpawning;
        boolean pyramidVictorySequence;
        boolean pyramidFailureSequence;

        private PartyQuestSession(UUID id, String questId, int roomIndex, RoomSlot slot, BossBar timerBar,
                BossBar progressBar) {
            this.id = id;
            this.questId = questId;
            this.roomIndex = roomIndex;
            this.slot = slot;
            this.timerBar = timerBar;
            this.progressBar = progressBar;
        }
    }
}
