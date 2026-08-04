package org.y0x79min.rPG_Server.worldtravel;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.bosschallenge.BossChallengeManager;
import org.y0x79min.rPG_Server.infinite.InfiniteTowerManager;
import org.y0x79min.rPG_Server.mining.MiningWorldManager;
import org.y0x79min.rPG_Server.mobs.skills.CreakingShadowEncirclementSkill;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class WorldTravelListener implements Listener {
    private static final String PARK_WORLD = "world";
    private static final String TOWER_WORLD = "InfiniteTowerWorld";
    private static final String BOSS_WORLD = "BossWorld";
    private static final String PARTY_QUEST_WORLD = "PartyQuestWorld";
    private static final int PARK_SPEED_AMPLIFIER = 1;
    private static final int PARK_SPEED_DURATION_TICKS = Integer.MAX_VALUE;
    private static final int PARK_SPEED_REFRESH_THRESHOLD_TICKS = 20 * 60;

    private final WorldTravelStore store;
    private final InfiniteTowerManager towerManager;
    private final BossChallengeManager bossManager;

    private final Set<UUID> skipSaveFromOnce = ConcurrentHashMap.newKeySet();
    private final Set<UUID> diedInMiningWorld = ConcurrentHashMap.newKeySet();

    public WorldTravelListener(WorldTravelStore store,
            InfiniteTowerManager towerManager,
            BossChallengeManager bossManager) {
        this.store = store;
        this.towerManager = towerManager;
        this.bossManager = bossManager;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent e) {
        scheduleParkSpeedUpdate(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent e) {
        Player p = e.getPlayer();
        Location from = e.getFrom();
        Location to = e.getTo();

        if (p == null || from == null || to == null)
            return;

        World fromW = from.getWorld();
        World toW = to.getWorld();
        if (fromW == null || toW == null)
            return;

        scheduleParkSpeedUpdate(p);

        boolean fromMining = isMiningWorld(fromW);
        boolean toMining = isMiningWorld(toW);

        if (isIslandWorld(fromW) && isPortalCause(e.getCause())) {
            e.setCancelled(true);
            p.sendMessage("§c마인팜에서는 네더/엔드 포탈을 사용할 수 없습니다.");
            return;
        }

        if (!toMining && isVanillaNetherOrEnd(toW)) {
            e.setCancelled(true);
            p.sendMessage("§c일반 지옥/엔드 월드로는 이동할 수 없습니다. 통합 메뉴의 야생 이동에서 마이닝 월드를 이용해주세요.");
            return;
        }

        if (!fromW.equals(toW) && isMiningEndWorld(toW)) {
            Location adjusted = to.clone();
            adjusted.setY(adjusted.getY() + 10.0);
            e.setTo(adjusted);
            to = adjusted;
            toW = adjusted.getWorld();
            if (toW == null)
                return;
        }

        boolean bothNormal = fromW.getEnvironment() == World.Environment.NORMAL
                && toW.getEnvironment() == World.Environment.NORMAL;

        if (!bothNormal && !fromMining && !toMining)
            return;

        if (TOWER_WORLD.equals(toW.getName())
                && towerManager != null
                && !towerManager.isChallenging(p.getUniqueId())) {
            e.setTo(towerManager.exitLocation());
            return;
        }

        if (BOSS_WORLD.equals(toW.getName())
                && bossManager != null
                && !bossManager.isChallenging(p.getUniqueId())) {
            e.setTo(bossManager.exitLocation());
            return;
        }

        if (PARTY_QUEST_WORLD.equals(toW.getName())
                && RPG_Server.getInstance().getPartyQuestManager() != null
                && !RPG_Server.getInstance().getPartyQuestManager().isInPartyQuest(p)) {
            e.setTo(RPG_Server.getInstance().getPartyQuestManager().exitLocation());
            return;
        }

        // 월드가 안 바뀌었으면 저장/복원 처리 안 함
        if (fromW.equals(toW)) {
            return;
        }

        if (fromW.getName().equals("island")) {
            RPG_Server.getInstance().getIslandManager().clearIslandWorldBorder(p);
        }

        if (!TOWER_WORLD.equals(toW.getName())
                && towerManager != null
                && towerManager.isChallenging(p.getUniqueId())) {
            p.sendMessage("시련의 탑 입장중일땐 이용할수없습니다.");
            e.setCancelled(true);
            return;
        }

        if (!BOSS_WORLD.equals(toW.getName())
                && bossManager != null
                && bossManager.isChallenging(p.getUniqueId())) {
            p.sendMessage("보스 도전중일땐 이용할수없습니다.");
            e.setCancelled(true);
            return;
        }

        if (!PARTY_QUEST_WORLD.equals(toW.getName())
                && RPG_Server.getInstance().getPartyQuestManager() != null
                && RPG_Server.getInstance().getPartyQuestManager().isInPartyQuest(p)) {
            p.sendMessage("§c파티퀘스트 진행 중에는 이동할 수 없습니다.");
            e.setCancelled(true);
            return;
        }

        UUID uuid = p.getUniqueId();

        RPG_Server.getInstance()
                .getPlayerInfoManager()
                .getNameDisplayUtil()
                .prepareWorldMove(p);

        // 이동 전 월드/좌표 저장
        boolean skipSave = skipSaveFromOnce.remove(uuid);

        if (!skipSave && !isInstanceWorld(fromW)) {
            store.saveFrom(uuid, from);

            if (fromMining && !toMining) {
                store.saveLastMining(uuid, from);
            }
        }

        if (isInstanceWorld(toW))
            return;

        if (toW.getName().equals("tutorial"))
            return;
        if (toW.getName().equals("island"))
            return;
        if (toMining)
            return;

        // 이동 후 월드에 저장된 좌표가 있으면 그 위치로 이동
        Location saved = store.loadTo(uuid, toW);
        if (saved != null) {
            e.setTo(saved);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent e) {
        Player player = e.getPlayer();
        if (player == null || !isIslandWorld(player.getWorld()))
            return;

        e.setCancelled(true);
        player.sendMessage("§c마인팜에서는 네더/엔드 포탈을 사용할 수 없습니다.");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onVoidDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player player))
            return;
        if (e.getCause() != EntityDamageEvent.DamageCause.VOID)
            return;

        World world = player.getWorld();
        if (world == null)
            return;

        String worldName = world.getName();

        if (worldName.equals("world")) {
            e.setCancelled(true);

            Bukkit.getScheduler().runTask(RPG_Server.getInstance(), () -> {
                if (!player.isOnline())
                    return;
                RPG_Server.getInstance().getMiningWorldManager().teleportToMainFromMining(player);
            });
            return;
        }

        if (worldName.equals("island")) {
            e.setCancelled(true);

            Bukkit.getScheduler().runTask(RPG_Server.getInstance(), () -> {
                if (!player.isOnline())
                    return;
                RPG_Server.getInstance().getIslandManager().teleportToIsland(player);
            });
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        Location deathLoc = p.getLocation();
        World deathWorld = deathLoc.getWorld();

        if (deathWorld == null)
            return;

        UUID uuid = p.getUniqueId();

        // 죽은 뒤 리스폰/텔포로 월드 이동할 때 죽은 위치가 다시 저장되는 것 방지
        skipSaveFromOnce.add(uuid);

        boolean diedInMining = canUseStoredRespawnWorld(deathWorld);

        if (diedInMining) {
            diedInMiningWorld.add(uuid);

            // 죽은 정확한 마이닝 위치를 "죽은 위치로 가기" 버튼 전용 좌표로 저장
            Location activeReturnLocation = CreakingShadowEncirclementSkill.getActiveReturnLocation(uuid);
            store.saveMiningDeathLocation(uuid, activeReturnLocation != null ? activeReturnLocation : deathLoc);

            // 기존 야생 이동 버튼이 쓰는 해당 마이닝월드 좌표는 무조건 삭제
            // 침대/리스폰 위치 유무와 상관없이 삭제됨
            store.clearWorldLocation(uuid, deathWorld);

            return;
        }

        diedInMiningWorld.remove(uuid);

        // 마이닝월드가 아닌 곳에서 죽어도 해당 월드 저장 좌표 삭제
        store.clearWorldLocation(uuid, deathWorld);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        scheduleParkSpeedUpdate(p);

        boolean miningDeath = diedInMiningWorld.remove(p.getUniqueId());

        InfiniteTowerManager tm = RPG_Server.getInstance().getInfiniteTowerManager();
        BossChallengeManager bm = RPG_Server.getInstance().getBossChallengeManager();

        Location playerRespawn = p.getRespawnLocation();
        World playerRespawnWorld = playerRespawn == null ? null : playerRespawn.getWorld();

        if (playerRespawnWorld != null && playerRespawnWorld.getName().equals("world")) {
            Location tmloc = tm == null ? null : tm.exitLocation();
            Location bmloc = bm == null ? null : bm.exitLocation();

            if (tmloc != null
                    && (int) Math.floor(playerRespawn.getX()) == (int) Math.floor(tmloc.getX())
                    && (int) Math.floor(playerRespawn.getZ()) == (int) Math.floor(tmloc.getZ())) {
                tmloc.setYaw(180);
                tmloc.setPitch(0);
                e.setRespawnLocation(tmloc);
                p.setRespawnLocation(playerRespawnWorld.getSpawnLocation());
                return;
            } else if (bmloc != null
                    && (int) Math.floor(playerRespawn.getX()) == (int) Math.floor(bmloc.getX())
                    && (int) Math.floor(playerRespawn.getZ()) == (int) Math.floor(bmloc.getZ())) {
                bmloc.setYaw(180);
                bmloc.setPitch(0);
                e.setRespawnLocation(bmloc);
                p.setRespawnLocation(playerRespawnWorld.getSpawnLocation());
                return;
            }
        }

        // 마이닝월드에서 죽었으면 침대/리스폰앵커/개인 리스폰 위치 전부 무시
        // 무조건 일반 world 스폰으로 보냄
        if (miningDeath) {
            setMainWorldSpawn(e);
            return;
        }

        World eventRespawnWorld = e.getRespawnLocation().getWorld();

        if (eventRespawnWorld != null && PARTY_QUEST_WORLD.equals(eventRespawnWorld.getName())) {
            if (RPG_Server.getInstance().getPartyQuestManager() != null
                    && RPG_Server.getInstance().getPartyQuestManager().isInPartyQuest(p)) {
                return;
            }
            setMainWorldSpawn(e);
            return;
        }

        if (eventRespawnWorld != null && BOSS_WORLD.equals(eventRespawnWorld.getName())) {
            if (bm != null && bm.isChallenging(p.getUniqueId())) {
                return;
            }
            setMainWorldSpawn(e);
            return;
        }

        // 마이닝월드로 리스폰되는 상황은 마이닝 사망이 아니어도 막음
        if (canUseStoredRespawnWorld(eventRespawnWorld)) {
            setMainWorldSpawn(e);
            return;
        }

        World respawnWorld = e.getRespawnLocation().getWorld();
        if (respawnWorld == null)
            return;

        // 지옥/엔더에서 죽으면 바닐라 world 스폰으로
        if (respawnWorld.getEnvironment() == World.Environment.NETHER
                || respawnWorld.getEnvironment() == World.Environment.THE_END) {

            World main = Bukkit.getWorld("world");
            if (main != null) {
                e.setRespawnLocation(main.getSpawnLocation());
            }
        } else {
            // 그 외는 해당 월드 스폰
            e.setRespawnLocation(respawnWorld.getSpawnLocation());
        }
    }

    private void scheduleParkSpeedUpdate(Player player) {
        if (player == null)
            return;

        Bukkit.getScheduler().runTask(RPG_Server.getInstance(), () -> updateParkSpeed(player));
    }

    private void updateParkSpeed(Player player) {
        if (player == null || !player.isOnline())
            return;

        PotionEffect current = player.getPotionEffect(PotionEffectType.SPEED);
        if (isParkWorld(player.getWorld())) {
            if (current == null
                    || current.getAmplifier() < PARK_SPEED_AMPLIFIER
                    || current.getDuration() < PARK_SPEED_REFRESH_THRESHOLD_TICKS) {
                player.addPotionEffect(new PotionEffect(
                        PotionEffectType.SPEED,
                        PARK_SPEED_DURATION_TICKS,
                        PARK_SPEED_AMPLIFIER,
                        false,
                        false,
                        true));
            }
            return;
        }

        if (current != null && current.getAmplifier() <= PARK_SPEED_AMPLIFIER) {
            player.removePotionEffect(PotionEffectType.SPEED);
        }
    }

    private boolean isParkWorld(World world) {
        return world != null && PARK_WORLD.equals(world.getName());
    }

    private boolean canUseStoredRespawnWorld(World world) {
        if (world == null)
            return false;

        return RPG_Server.getInstance().getMiningWorldManager() != null
                && RPG_Server.getInstance().getMiningWorldManager().isMiningWorld(world);
    }

    private boolean isMiningWorld(World world) {
        return RPG_Server.getInstance().getMiningWorldManager() != null
                && RPG_Server.getInstance().getMiningWorldManager().isMiningWorld(world);
    }

    private boolean isMiningEndWorld(World world) {
        return RPG_Server.getInstance().getMiningWorldManager() != null
                && RPG_Server.getInstance().getMiningWorldManager().isMiningEndWorld(world);
    }

    private boolean isIslandWorld(World world) {
        return RPG_Server.getInstance().getIslandManager() != null
                && RPG_Server.getInstance().getIslandManager().isIslandWorld(world);
    }

    private boolean isPortalCause(PlayerTeleportEvent.TeleportCause cause) {
        return cause == PlayerTeleportEvent.TeleportCause.NETHER_PORTAL
                || cause == PlayerTeleportEvent.TeleportCause.END_PORTAL;
    }

    private boolean isVanillaNetherOrEnd(World world) {
        if (world == null)
            return false;
        return world.getEnvironment() == World.Environment.NETHER
                || world.getEnvironment() == World.Environment.THE_END;
    }

    private boolean isInstanceWorld(World world) {
        if (world == null)
            return false;
        String name = world.getName();
        return TOWER_WORLD.equals(name) || BOSS_WORLD.equals(name) || PARTY_QUEST_WORLD.equals(name);
    }

    private void saveMiningReturnAfterDeath(Player player, World deathWorld) {
        if (player == null || deathWorld == null)
            return;

        MiningWorldManager mining = RPG_Server.getInstance().getMiningWorldManager();
        if (mining == null)
            return;
        if (!mining.isMiningNetherWorld(deathWorld) && !mining.isMiningEndWorld(deathWorld))
            return;

        World miningOver = Bukkit.getWorld(mining.getCurrentOverWorldName());
        if (miningOver == null)
            return;

        Location respawn = player.getRespawnLocation();
        Location target = null;

        if (respawn != null && respawn.getWorld() != null && respawn.getWorld().equals(miningOver)) {
            target = respawn.clone();
        }

        if (target == null) {
            target = miningOver.getSpawnLocation();
        }

        store.saveLastMiningOver(player.getUniqueId(), target);
    }

    private void setMainWorldSpawn(PlayerRespawnEvent event) {
        World main = Bukkit.getWorld("world");
        if (main != null) {
            event.setRespawnLocation(main.getSpawnLocation());
        }
    }
}
