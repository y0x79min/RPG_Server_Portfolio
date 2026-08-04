package org.y0x79min.rPG_Server.worldtravel;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.QuestManager;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.mining.MiningWorldManager;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class MiningHomeCommand implements CommandExecutor {

    private static final long HOME_COOLDOWN_MILLIS = 60_000L;

    private final RPG_Server plugin;
    private final WorldTravelStore store;

    private final Map<UUID, Long> homeCooldowns = new ConcurrentHashMap<>();

    public MiningHomeCommand(RPG_Server plugin, WorldTravelStore store) {
        this.plugin = plugin;
        this.store = store;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("플레이어만 사용할 수 있습니다.");
            return true;
        }

        String cmd = command.getName().toLowerCase();

        if (cmd.equals("sh")) {
            setMiningHome(player);
            return true;
        }

        if (cmd.equals("h")) {
            teleportMiningHome(player);
            return true;
        }

        return true;
    }

    private void setMiningHome(Player player) {
        if (currentMiningWorldName(player) == null) {
            player.sendMessage("§c/sh는 현재 마이닝 월드에서만 사용할 수 있습니다.");
            return;
        }

        store.saveMiningHome(player.getUniqueId(), player.getLocation());
        player.sendMessage("§a현재 마이닝 월드의 홈 위치를 저장했습니다.");
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(player, QuestManager.QuestAction.MINING_HOME_SET);
        }
    }

    private void teleportMiningHome(Player player) {
        String currentMiningWorldName = currentMiningWorldName(player);
        if (currentMiningWorldName == null) {
            player.sendMessage("§c/h는 현재 마이닝 월드에서만 사용할 수 있습니다.");
            return;
        }

        long now = System.currentTimeMillis();
        long until = homeCooldowns.getOrDefault(player.getUniqueId(), 0L);

        if (until > now) {
            long remainSec = (long) Math.ceil((until - now) / 1000.0);
            player.sendMessage("§c/h는 쿨타임 중입니다. §f" + remainSec + "초§c 남았습니다.");
            return;
        }

        Location target = store.loadMiningHome(player.getUniqueId(), currentMiningWorldName);

        if (target == null || target.getWorld() == null) {
            player.sendMessage("§c현재 마이닝 월드에 저장된 홈이 없습니다.");
            player.sendMessage("§7/sh로 현재 월드의 홈을 먼저 저장하세요.");
            return;
        }

        World targetWorld = target.getWorld();
        int chunkX = target.getBlockX() >> 4;
        int chunkZ = target.getBlockZ() >> 4;

        if (!targetWorld.isChunkLoaded(chunkX, chunkZ)) {
            targetWorld.loadChunk(chunkX, chunkZ);
        }

        Location finalTarget = target;
        plugin.getTeleportDelayManager().start(
                player,
                "마이닝 홈",
                () -> {
                    RPG_Server.getInstance()
                            .getPlayerInfoManager()
                            .getNameDisplayUtil()
                            .teleportWorldMove(player, finalTarget);

                    homeCooldowns.put(player.getUniqueId(), System.currentTimeMillis() + HOME_COOLDOWN_MILLIS);
                    player.sendMessage("§a마이닝 홈으로 이동했습니다.");
                    if (plugin.getQuestManager() != null) {
                        plugin.getQuestManager().progress(player, QuestManager.QuestAction.MINING_HOME_USE);
                    }
                });
    }

    private String currentMiningWorldName(Player player) {
        if (player == null || player.getWorld() == null)
            return null;

        MiningWorldManager mining = plugin.getMiningWorldManager();
        if (mining == null)
            return null;

        return mining.isMiningWorld(player.getWorld())
                ? player.getWorld().getName()
                : null;
    }
}
