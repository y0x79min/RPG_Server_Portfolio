package org.y0x79min.rPG_Server.boss;

import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;

public class BossBoatBlockListener implements Listener {

    private final RPG_Server plugin;

    public BossBoatBlockListener(RPG_Server plugin) {
        this.plugin = plugin;
    }

    @EventHandler(ignoreCancelled = true)
    public void onBossEnterBoat(VehicleEnterEvent e) {
        // 보트만 검사
        if (!(e.getVehicle() instanceof Boat)) return;

        Entity entered = e.getEntered();

        // RPG 커스텀 몬스터인지 확인
        MonsterInstance inst = plugin.getMonsterManager().getInstance(entered);
        if (inst == null) return;

        // 보스 몬스터면 보트 탑승 차단
        if (inst.getStats().isBoss()) {
            e.setCancelled(true);
        }
    }
}