package org.y0x79min.rPG_Server.playerinfo;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDismountEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.plugin.Plugin;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.y0x79min.rPG_Server.AchievementManager;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.skillsystem.PlayerRideDisplayManager;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public class PlayerNameDisplayUtil implements Listener {

    private static final String TEAM_NAME = "rpg_hide_name";
    private static final String DISPLAY_TAG = "rpg_custom_name_display";
    private static final String DISPLAY_GROUP = "player_name";
    private static final String DISPLAY_ID_SOLID = "solid";
    private static final String DISPLAY_ID_SEE_THROUGH = "see_through";
    private static final String DEFAULT_NAME = "§7[이름 미정]";

    // 월드 이동/리스폰 때 onDismount 재탑승 막는 시간
    private static final long DISMOUNT_SUPPRESS_MS = 1200L;

    private final RPG_Server plugin;
    private final PlayerInfoManager playerInfoManager;
    private final PlayerRideDisplayManager rideDisplays;

    private final Map<UUID, TextDisplay> displays = new HashMap<>();
    private final Map<UUID, TextDisplay> seeThroughDisplays = new HashMap<>();

    // uuid -> 이 시간까지 onDismount 무시
    private final Map<UUID, Long> suppressDismountUntil = new HashMap<>();

    public PlayerNameDisplayUtil(RPG_Server plugin, PlayerInfoManager playerInfoManager) {
        this.plugin = plugin;
        this.playerInfoManager = playerInfoManager;
        this.rideDisplays = plugin.getPlayerRideDisplayManager();

        Bukkit.getPluginManager().registerEvents(this, plugin);

        cleanupOldDisplaysInWorlds();
        hideVanillaNamesForAlreadyOnlinePlayers();
        createAllOnline();
    }

    public void createAllOnline() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            createOrUpdate(p);
        }
    }

    public void removeAll() {
        for (UUID uuid : displays.keySet().toArray(new UUID[0])) {
            remove(uuid);
        }
        for (UUID uuid : seeThroughDisplays.keySet().toArray(new UUID[0])) {
            remove(uuid);
        }

        cleanupOldDisplaysInWorlds();

        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();
        Team team = board.getTeam(TEAM_NAME);

        if (team != null) {
            for (String entry : team.getEntries().toArray(new String[0])) {
                team.removeEntry(entry);
            }
        }

        suppressDismountUntil.clear();
    }

    public void createOrUpdate(Player p) {
        if (p == null || !p.isOnline()) return;
        if (p.getGameMode() == GameMode.SPECTATOR) {
            hideVanillaName(p);
            remove(p.getUniqueId());
            removeMountedNameDisplays(p);
            return;
        }

        hideVanillaName(p);

        UUID uuid = p.getUniqueId();
        TextDisplay old = displays.get(uuid);

        if (old == null || !old.isValid() || old.isDead() || old.getWorld() != p.getWorld()) {
            remove(uuid);
            old = spawnDisplay(p, false);
            displays.put(uuid, old);
        }

        applyDisplayText(p, old);
        ensurePassenger(p, old);

        TextDisplay seeThrough = seeThroughDisplays.get(uuid);
        if (seeThrough == null || !seeThrough.isValid() || seeThrough.isDead()
                || seeThrough.getWorld() != p.getWorld()) {
            removeSeeThroughDisplay(uuid);
            seeThrough = spawnDisplay(p, true);
            seeThroughDisplays.put(uuid, seeThrough);
        }
        ensurePassenger(p, seeThrough);
        if (p.isSneaking()) {
            hideDisplayText(seeThrough);
        } else {
            applyDisplayText(p, seeThrough);
        }
    }

    public void refresh(Player p) {
        createOrUpdate(p);
    }

    public void updateNameNow(Player p, String legacyName) {
        if (p == null || !p.isOnline()) return;
        if (p.getGameMode() == GameMode.SPECTATOR) {
            hideVanillaName(p);
            remove(p.getUniqueId());
            removeMountedNameDisplays(p);
            return;
        }

        hideVanillaName(p);

        UUID uuid = p.getUniqueId();
        TextDisplay display = displays.get(uuid);

        if (display == null || !display.isValid() || display.isDead() || display.getWorld() != p.getWorld()) {
            remove(uuid);
            display = spawnDisplay(p, false);
            displays.put(uuid, display);
        }

        String fixedName = legacyName == null || legacyName.isBlank()
                ? DEFAULT_NAME
                : legacyName;

        Component component = LegacyComponentSerializer.legacySection().deserialize(fixedName);

        display.text(component);
        display.customName(component);
        display.setCustomNameVisible(false);

        ensurePassenger(p, display);

        TextDisplay seeThrough = seeThroughDisplays.get(uuid);
        if (seeThrough == null || !seeThrough.isValid() || seeThrough.isDead()
                || seeThrough.getWorld() != p.getWorld()) {
            removeSeeThroughDisplay(uuid);
            seeThrough = spawnDisplay(p, true);
            seeThroughDisplays.put(uuid, seeThrough);
        }
        ensurePassenger(p, seeThrough);
        if (p.isSneaking()) {
            hideDisplayText(seeThrough);
        } else {
            seeThrough.text(component);
            seeThrough.customName(component);
            seeThrough.setCustomNameVisible(false);
        }
    }

    public void prepareWorldMove(Player p) {
        if (p == null) return;

        UUID uuid = p.getUniqueId();

        suppressDismount(uuid, DISMOUNT_SUPPRESS_MS);

        remove(uuid);
        removeMountedNameDisplays(p);
        if (rideDisplays != null) {
            rideDisplays.removePlayer(uuid);
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;

            suppressDismountUntil.remove(uuid);
            createOrUpdate(p);
            if (plugin.getSkillSystemManager() != null) {
                plugin.getSkillSystemManager().getGhostSpearManager().syncPlayer(p);
            }
            if (plugin.getPlayerStateManager() != null) {
                plugin.getPlayerStateManager().getBuffManager().syncHud(p);
            }
        }, 20L);
    }

    /**
     * 리스폰처럼 월드/위치가 바뀐 뒤 다시 붙여야 하는 경우.
     * 리스폰 이벤트에서는 이미 위치가 정해진 뒤 1초 후 붙이면 됨.
     */
    public void reattachLater(Player p) {
        if (p == null) return;

        UUID uuid = p.getUniqueId();

        suppressDismount(uuid, DISMOUNT_SUPPRESS_MS);
        remove(uuid);
        removeMountedNameDisplays(p);
        if (rideDisplays != null) {
            rideDisplays.removePlayer(uuid);
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;

            suppressDismountUntil.remove(uuid);
            createOrUpdate(p);
            if (plugin.getSkillSystemManager() != null) {
                plugin.getSkillSystemManager().getGhostSpearManager().syncPlayer(p);
            }
            if (plugin.getPlayerStateManager() != null) {
                plugin.getPlayerStateManager().getBuffManager().syncHud(p);
            }
        }, 20L);
    }

    public void remove(Player p) {
        if (p == null) return;

        remove(p.getUniqueId());
        removeMountedNameDisplays(p);

        Team team = getOrCreateHideNameTeam();
        team.removeEntry(p.getName());

        p.setCustomName(null);
        p.customName(null);
        p.setCustomNameVisible(false);
    }

    public void remove(UUID uuid) {
        TextDisplay display = displays.remove(uuid);
        TextDisplay seeThroughDisplay = seeThroughDisplays.remove(uuid);

        if (rideDisplays != null) {
            rideDisplays.remove(uuid, DISPLAY_GROUP, DISPLAY_ID_SOLID);
            rideDisplays.remove(uuid, DISPLAY_GROUP, DISPLAY_ID_SEE_THROUGH);
        }

        if (display != null && display.isValid() && !display.isDead()) {
            Entity vehicle = display.getVehicle();

            if (vehicle != null) {
                vehicle.removePassenger(display);
            }

            display.remove();
        }

        if (seeThroughDisplay != null && seeThroughDisplay.isValid() && !seeThroughDisplay.isDead()) {
            Entity vehicle = seeThroughDisplay.getVehicle();
            if (vehicle != null) {
                vehicle.removePassenger(seeThroughDisplay);
            }
            seeThroughDisplay.remove();
        }
    }

    private void removeSeeThroughDisplay(UUID uuid) {
        TextDisplay display = seeThroughDisplays.remove(uuid);
        if (rideDisplays != null) {
            rideDisplays.remove(uuid, DISPLAY_GROUP, DISPLAY_ID_SEE_THROUGH);
        }
        if (display != null && display.isValid() && !display.isDead()) {
            Entity vehicle = display.getVehicle();
            if (vehicle != null) {
                vehicle.removePassenger(display);
            }
            display.remove();
        }
    }

    private void removeMountedNameDisplays(Player p) {
        if (p == null) return;

        if (rideDisplays != null) {
            rideDisplays.removeGroup(p.getUniqueId(), DISPLAY_GROUP);
        }

        for (Entity passenger : p.getPassengers().toArray(new Entity[0])) {
            if (passenger instanceof TextDisplay display
                    && display.getScoreboardTags().contains(DISPLAY_TAG)) {
                p.removePassenger(display);
                display.remove();
            }
        }
    }

    private void suppressDismount(UUID uuid, long millis) {
        if (uuid == null) return;
        suppressDismountUntil.put(uuid, System.currentTimeMillis() + millis);
    }

    private boolean isDismountSuppressed(UUID uuid) {
        if (uuid == null) return false;

        Long until = suppressDismountUntil.get(uuid);
        if (until == null) return false;

        if (System.currentTimeMillis() > until) {
            suppressDismountUntil.remove(uuid);
            return false;
        }

        return true;
    }
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onSneakToggle(PlayerToggleSneakEvent e) {
        Player p = e.getPlayer();
        UUID uuid = p.getUniqueId();

        TextDisplay display = displays.get(uuid);
        boolean sneaking = e.isSneaking();
        if (display != null && display.isValid() && !display.isDead()) {
            display.setSeeThrough(false);
        }
        if (sneaking) {
            hideDisplayText(seeThroughDisplays.get(uuid));
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline() && !p.isSneaking()) {
                createOrUpdate(p);
            }
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameModeChange(PlayerGameModeChangeEvent e) {
        Player p = e.getPlayer();

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;

            if (p.getGameMode() == GameMode.SPECTATOR) {
                hideVanillaName(p);
                remove(p.getUniqueId());
                removeMountedNameDisplays(p);
                return;
            }

            createOrUpdate(p);
        });
    }

    private TextDisplay spawnDisplay(Player p, boolean seeThrough) {
        // 탑승 패킷이 클라이언트에 반영되기 전 잠깐 보여도 발밑에서 튀어나오지 않게
        // 최초 생성 위치부터 머리 위로 잡는다.
        Location loc = p.getLocation().clone().add(0.0, p.getHeight() + 0.5, 0.0);

        java.util.function.Consumer<TextDisplay> initializer = td -> {
            td.addScoreboardTag(DISPLAY_TAG);
            td.setPersistent(false);
            td.setInvulnerable(true);
            td.setSilent(true);
            td.setGravity(false);
            td.setShadowed(true);
            td.setDefaultBackground(false);
            td.setSeeThrough(seeThrough);
            td.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
            td.setBillboard(TextDisplay.Billboard.CENTER);
            td.setAlignment(TextDisplay.TextAlignment.CENTER);

            // passenger는 플레이어 기준으로 붙기 때문에 translation으로 위로 올림.
            td.setTransformation(new org.bukkit.util.Transformation(
                    new org.joml.Vector3f(0.0f, 0.25f, 0.0f),
                    new org.joml.AxisAngle4f(0.0f, 0.0f, 0.0f, 1.0f),
                    new org.joml.Vector3f(0.7f, 0.7f, 0.7f),
                    new org.joml.AxisAngle4f(0.0f, 0.0f, 0.0f, 1.0f)
            ));
        };

        if (rideDisplays != null) {
            String displayId = seeThrough ? DISPLAY_ID_SEE_THROUGH : DISPLAY_ID_SOLID;
            return rideDisplays.spawn(p, DISPLAY_GROUP, displayId, TextDisplay.class, initializer);
        }
        return p.getWorld().spawn(loc, TextDisplay.class, initializer);
    }

    private void applyDisplayText(Player p, TextDisplay display) {
        if (display == null || !display.isValid() || display.isDead()) return;

        String name = getDisplayName(p);
        Component component = LegacyComponentSerializer.legacySection().deserialize(name);

        display.text(component);
        display.customName(component);
        display.setCustomNameVisible(false);
    }

    private void hideDisplayText(TextDisplay display) {
        if (display == null || !display.isValid() || display.isDead()) return;

        display.text(Component.empty());
        display.customName(Component.empty());
        display.setCustomNameVisible(false);
    }

    private String getDisplayName(Player p) {
        String nickname;

        PlayerInfo info = playerInfoManager.getOnlineInfo(p.getUniqueId());

        if (info == null) {
            String custom = playerInfoManager.getCustomNickname(p);
            nickname = custom == null || custom.isBlank() ? DEFAULT_NAME : custom;
        } else {
            nickname = info.hasCustomNickname() ? info.getCustomNickname() : DEFAULT_NAME;
        }

        String achievementName = getEquippedAchievementName(p);
        PlayerState state = plugin.getPlayerStateManager() == null
                ? null
                : plugin.getPlayerStateManager().getState(p.getUniqueId());
        int level = state == null ? 1 : Math.max(1, state.getLevel());
        String levelLine = "§7[§eLv.§6" + level + "§7] §f" + nickname;

        String displayed;
        if (achievementName == null || achievementName.isBlank()) {
            displayed = levelLine;
        } else {
            // 업적명 색이 아래 닉네임까지 번지는 걸 막기 위해 닉네임 앞에 §f 강제
            displayed = "『" + achievementName + "§f』\n" + levelLine;
        }

        if (plugin.getAfkManager() != null && plugin.getAfkManager().isAfk(p)) {
            return "§7§o잠수§r\n" + displayed;
        }
        return displayed;
    }
    private String getEquippedAchievementName(Player p) {
        if (p == null || !p.isOnline()) return null;

        try {
            if (plugin.getPlayerStateManager() == null) return null;
            if (plugin.getPlayerStateManager().getAchievementManager() == null) return null;

            AchievementManager.AchievementDefinition equipped =
                    plugin.getPlayerStateManager().getAchievementManager().getEquippedAchievement(p);

            if (equipped == null) return null;

            String name = equipped.getName();
            return name == null || name.isBlank() ? null : name;

        } catch (Exception ignored) {
            return null;
        }
    }
    private void ensurePassenger(Player p, TextDisplay display) {
        if (p == null || !p.isOnline()) return;
        if (display == null || !display.isValid() || display.isDead()) return;

        if (rideDisplays != null) {
            rideDisplays.ensurePassenger(p, display);
            return;
        }

        if (display.getVehicle() == p) return;

        Entity vehicle = display.getVehicle();

        if (vehicle != null) {
            vehicle.removePassenger(display);
        }

        p.addPassenger(display);
    }

    private void hideVanillaNamesForAlreadyOnlinePlayers() {
        for (Player p : Bukkit.getOnlinePlayers()) {
            hideVanillaName(p);
        }
    }

    private void hideVanillaName(Player p) {
        p.setCustomNameVisible(false);

        Team team = getOrCreateHideNameTeam();
        team.addEntry(p.getName());
    }

    private Team getOrCreateHideNameTeam() {
        Scoreboard board = Bukkit.getScoreboardManager().getMainScoreboard();

        Team team = board.getTeam(TEAM_NAME);

        if (team == null) {
            team = board.registerNewTeam(TEAM_NAME);
        }

        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.NEVER);
        team.setCanSeeFriendlyInvisibles(false);
        team.setAllowFriendlyFire(true);

        return team;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDismount(EntityDismountEvent e) {
        if (!(e.getEntity() instanceof TextDisplay display)) return;
        if (!display.getScoreboardTags().contains(DISPLAY_TAG)) return;
        if (!(e.getDismounted() instanceof Player p)) return;

        UUID uuid = p.getUniqueId();

        if (isDismountSuppressed(uuid)) {
            return;
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;
            if (isDismountSuppressed(uuid)) return;

            createOrUpdate(p);
        }, 1L);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();

        // 리스폰은 위치/월드 확정 후 붙이는 게 안전함.
        reattachLater(p);
    }

    public boolean teleportWorldMove(Player p, Location target) {
        if (p == null || target == null) return false;
        if (!p.isOnline()) return false;

        World fromWorld = p.getWorld();
        World toWorld = target.getWorld();

        // 같은 월드면 굳이 떼지 않고 기존 방식 유지
        if (fromWorld != null && toWorld != null && fromWorld.equals(toWorld)) {
            if (rideDisplays != null) {
                rideDisplays.removePlayer(p.getUniqueId());
            }
            boolean ok = p.teleport(target);

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (p.isOnline()) {
                    createOrUpdate(p);
                    if (plugin.getSkillSystemManager() != null) {
                        plugin.getSkillSystemManager().getGhostSpearManager().syncPlayer(p);
                    }
                    if (plugin.getPlayerStateManager() != null) {
                        plugin.getPlayerStateManager().getBuffManager().syncHud(p);
                    }
                }
            }, 1L);

            return ok;
        }
        prepareWorldMove(p);
        p.teleport(target);
        return true;
    }
    public void cleanupOldDisplaysInWorlds() {
        for (World world : Bukkit.getWorlds()) {
            for (TextDisplay display : world.getEntitiesByClass(TextDisplay.class)) {
                if (display.getScoreboardTags().contains(DISPLAY_TAG)) {
                    display.remove();
                }
            }
        }

        displays.clear();
        seeThroughDisplays.clear();
    }
}
