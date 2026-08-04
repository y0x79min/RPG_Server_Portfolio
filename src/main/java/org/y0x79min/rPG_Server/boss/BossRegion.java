package org.y0x79min.rPG_Server.boss;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.bukkit.Location;

import java.util.*;

public class BossRegion {

    private final String id;
    private final BossRegionType type;
    private final World world;
    private final BoundingBox box;
    private final Vector center;

    // 안에 있는 플레이어
    private final Set<UUID> playersInside = new HashSet<>();

    private static final double MIN_RADIUS_XZ = 20.0;
    private static final double VERTICAL_PADDING = 10.0;

    // 보스 관련
    private UUID bossUuid;
    private int bossLevel;
    private long lastDeathTick = -1L; // -1이면 아직 안 죽음
    private long lastDeathMillis = -1L;
    private boolean persistedBossAlive;
    private double persistedBossCurrentHp = -1.0;
    private double persistedBossMaxHp = -1.0;
    private UUID firstDiscovererUuid;

    // 보스바 / 리셋 태스크
    private BossBar bossBar;
    private int emptyResetTaskId = -1;
    private long emptyResetDeadlineMillis = -1L;

    private final double enterRadiusXZ;

    public BossRegion(String id,
                      BossRegionType type,
                      World world,
                      BoundingBox box,
                      Vector center) {
        this.id = id;
        this.type = type;
        this.world = world;
        this.box = box;
        this.center = center;
        // ✅ box 기반으로 XZ "반지름"(대충 구조물 크기의 절반) 계산 후 최소 20 보정
        double halfX = (box.getMaxX() - box.getMinX()) / 2.0;
        double halfZ = (box.getMaxZ() - box.getMinZ()) / 2.0;
        double r = Math.max(halfX, halfZ);
        this.enterRadiusXZ = Math.max(MIN_RADIUS_XZ, r);
    }

    public String getId() {
        return id;
    }

    public BossRegionType getType() {
        return type;
    }

    public World getWorld() {
        return world;
    }

    public BoundingBox getBox() {
        return box;
    }

    public Vector getCenter() {
        return center;
    }

    public boolean contains(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        if (!loc.getWorld().getUID().equals(world.getUID())) return false;

        // ✅ Y는 기존처럼 위아래 여유
        double y = loc.getY();
        if (y < box.getMinY() - VERTICAL_PADDING) return false;
        if (y > box.getMaxY() + VERTICAL_PADDING) return false;

        // ✅ XZ는 "정사각형" 판정 (연산 가벼움)
        double dx = loc.getX() - center.getX();
        double dz = loc.getZ() - center.getZ();
        return Math.abs(dx) <= enterRadiusXZ && Math.abs(dz) <= enterRadiusXZ;
    }

    // ===== 플레이어 관리 =====
    public void addPlayer(Player p) {
        playersInside.add(p.getUniqueId());
    }

    public void removePlayer(Player p) {
        playersInside.remove(p.getUniqueId());
    }

    public boolean isEmpty() {
        return playersInside.isEmpty();
    }

    public Set<UUID> getPlayersInside() {
        return Collections.unmodifiableSet(playersInside);
    }

    // ===== 보스 관리 =====
    public UUID getBossUuid() {
        return bossUuid;
    }

    public void setBossUuid(UUID bossUuid) {
        this.bossUuid = bossUuid;
    }

    public int getBossLevel() {
        return bossLevel;
    }

    public void setBossLevel(int bossLevel) {
        this.bossLevel = bossLevel;
    }

    public long getLastDeathTick() {
        return lastDeathTick;
    }

    public void setLastDeathTick(long lastDeathTick) {
        this.lastDeathTick = lastDeathTick;
    }

    public long getLastDeathMillis() {
        return lastDeathMillis;
    }

    public void setLastDeathMillis(long lastDeathMillis) {
        this.lastDeathMillis = lastDeathMillis;
    }

    public boolean isPersistedBossAlive() {
        return persistedBossAlive;
    }

    public void setPersistedBossAlive(boolean persistedBossAlive) {
        this.persistedBossAlive = persistedBossAlive;
    }

    public double getPersistedBossCurrentHp() {
        return persistedBossCurrentHp;
    }

    public void setPersistedBossCurrentHp(double persistedBossCurrentHp) {
        this.persistedBossCurrentHp = persistedBossCurrentHp;
    }

    public double getPersistedBossMaxHp() {
        return persistedBossMaxHp;
    }

    public void setPersistedBossMaxHp(double persistedBossMaxHp) {
        this.persistedBossMaxHp = persistedBossMaxHp;
    }

    public UUID getFirstDiscovererUuid() {
        return firstDiscovererUuid;
    }

    public void setFirstDiscovererUuid(UUID firstDiscovererUuid) {
        this.firstDiscovererUuid = firstDiscovererUuid;
    }

    public LivingEntity getBossEntity() {
        if (bossUuid == null) return null;
        Entity e = Bukkit.getEntity(bossUuid);
        return (e instanceof LivingEntity le) ? le : null;
    }

    // ===== 보스바 / 리셋 태스크 =====
    public BossBar getBossBar() {
        return bossBar;
    }

    public void setBossBar(BossBar bossBar) {
        this.bossBar = bossBar;
    }

    public int getEmptyResetTaskId() {
        return emptyResetTaskId;
    }

    public void setEmptyResetTaskId(int emptyResetTaskId) {
        this.emptyResetTaskId = emptyResetTaskId;
    }

    public long getEmptyResetDeadlineMillis() {
        return emptyResetDeadlineMillis;
    }

    public void setEmptyResetDeadlineMillis(long emptyResetDeadlineMillis) {
        this.emptyResetDeadlineMillis = emptyResetDeadlineMillis;
    }

}
