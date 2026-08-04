package org.y0x79min.rPG_Server;

import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class NurseNpcListener implements Listener {

    private static final UUID NURSE_NPC_UUID = UUID.fromString("459cc89b-9bf7-2ce9-be35-e40d58ba6243");
    private static final long HEAL_COOLDOWN_MS = 10L * 60L * 1000L;

    private final RPG_Server plugin;
    private final Map<UUID, Long> healedAt = new ConcurrentHashMap<>();

    public NurseNpcListener(RPG_Server plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onNpcClick(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND) return;

        Entity clicked = e.getRightClicked();
        if (!clicked.getUniqueId().equals(NURSE_NPC_UUID)) return;

        e.setCancelled(true);

        Player p = e.getPlayer();
        p.clearActiveItem();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            p.clearActiveItem();
        });

        healByNurse(p);
    }

    private void healByNurse(Player p) {
        UUID uuid = p.getUniqueId();
        long now = System.currentTimeMillis();
        long last = healedAt.getOrDefault(uuid, 0L);
        long remaining = HEAL_COOLDOWN_MS - (now - last);

        if (last > 0L && remaining > 0L) {
            p.sendMessage("§7[§a간호사§7]§f: 손님이 많아서 " + formatRemaining(remaining) + " 후에 다시 진료받으로 와주세요!");
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.7f, 0.8f);
            return;
        }

        PlayerStateManager stateManager = plugin.getPlayerStateManager();
        PlayerState state = stateManager.getState(uuid);
        if (state == null) {
            p.sendMessage("§7[§a간호사§7]§f: 신분증을 조회할수 없대요. 재접속 해보시겠어요?");
            return;
        }

        stateManager.recalcAll(p);
        state.setCurrentHealth(state.getMaxHealth());
        state.setCurrentMana(state.getMaxMana());

        p.setFoodLevel(20);
        p.setSaturation(20.0f);
        p.setExhaustion(0.0f);

        stateManager.recalcAll(p);
        healedAt.put(uuid, now);
        AchievementManager achievements = stateManager.getAchievementManager();
        if (achievements != null) {
            achievements.addProgressByKey(p, AchievementManager.PROGRESS_VILLAGE_HEAL, 1);
        }

        p.sendMessage("§7[§a간호사§7]§f: 치료를 마쳤습니다. 또 오세요!");
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.8f, 1.6f);
    }

    private String formatRemaining(long remainingMs) {
        long seconds = Math.max(1L, (long) Math.ceil(remainingMs / 1000.0));
        if (seconds < 60L) {
            return seconds + "초";
        }

        long minutes = (long) Math.ceil(seconds / 60.0);
        return minutes + "분";
    }
}
