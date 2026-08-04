package org.y0x79min.rPG_Server;

import com.destroystokyo.paper.ClientOption;
import com.destroystokyo.paper.event.player.PlayerClientOptionsChangeEvent;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

public class ParticleWarningListener implements Listener {

    private final JavaPlugin plugin;

    public ParticleWarningListener(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();

        // 접속 직후에는 현재 클라이언트 설정을 직접 읽어서 체크
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;

            ClientOption.ParticleVisibility visibility =
                    p.getClientOption(ClientOption.PARTICLE_VISIBILITY);

            if (visibility != ClientOption.ParticleVisibility.ALL) {
                sendWarning(p);
            }
        }, 20L);
    }

    @EventHandler
    public void onClientOptionsChange(PlayerClientOptionsChangeEvent e) {
        if (!e.hasParticleVisibilityChanged()) return;

        ClientOption.ParticleVisibility newVisibility = e.getParticleVisibility();

        if (newVisibility != ClientOption.ParticleVisibility.ALL) {
            sendWarning(e.getPlayer());
        }
    }

    private void sendWarning(Player p) {
        p.sendMessage(ChatColor.RED + "⚠ 입자 설정이 '모두'가 아닙니다.");
        p.sendMessage(ChatColor.RED + "비디오 설정에서 입자를 '모두'로 바꿔주세요.");
    }
}