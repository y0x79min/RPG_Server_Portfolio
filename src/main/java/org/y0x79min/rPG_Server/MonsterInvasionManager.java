package org.y0x79min.rPG_Server;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Material;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MobTags;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterStats;
import net.kyori.adventure.title.Title;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class MonsterInvasionManager implements Listener {

    private static final int WARNING_SECONDS = 5;
    private static final int EVENT_SECONDS = 60;
    private static final int MAX_ALIVE = 10;
    private static final double NORMAL_CHANCE = 0.005;

    private final RPG_Server plugin;
    private final NamespacedKey invasionMobKey;
    private final NamespacedKey invasionOwnerKey;
    private final MobTags mobTags;
    private final Map<UUID, InvasionSession> sessions = new ConcurrentHashMap<>();

    public MonsterInvasionManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.invasionMobKey = new NamespacedKey(plugin, "monster_invasion_mob");
        this.invasionOwnerKey = new NamespacedKey(plugin, "monster_invasion_owner");
        this.mobTags = new MobTags(plugin);
    }

    public void tryStartFromKill(Player player, MonsterStats killedStats) {
        if (player == null || killedStats == null)
            return;
        if (plugin.getMiningWorldManager() == null || !plugin.getMiningWorldManager().isMiningWorld(player.getWorld()))
            return;
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;
        if (!MonsterLevelRange.isWithin(state, killedStats))
            return;
        if (sessions.containsKey(player.getUniqueId()))
            return;

        if (ThreadLocalRandom.current().nextDouble() >= NORMAL_CHANCE)
            return;

        startWarning(player, state.getLevel(), rollTotalMonsters());
    }

    public boolean isInvasionMob(Entity entity) {
        if (entity == null)
            return false;
        Byte flag = entity.getPersistentDataContainer().get(invasionMobKey, PersistentDataType.BYTE);
        return flag != null && flag == (byte) 1;
    }

    public void shutdown() {
        for (InvasionSession session : new ArrayList<>(sessions.values())) {
            endSession(session, false, "shutdown");
        }
        sessions.clear();
    }

    private int rollTotalMonsters() {
        double r = ThreadLocalRandom.current().nextDouble(100.0);
        if (r < 40.0)
            return 30;
        if (r < 75.0)
            return 50;
        if (r < 90.0)
            return 70;
        return 50;
    }

    private void startWarning(Player player, int level, int totalMonsters) {
        UUID ownerUuid = player.getUniqueId();
        World world = player.getWorld();
        InvasionSession session = new InvasionSession(ownerUuid, world.getName(), Math.max(1, level), totalMonsters);
        sessions.put(ownerUuid, session);
        session.bossBar = Bukkit.createBossBar("", BarColor.YELLOW, BarStyle.SEGMENTED_10);
        session.bossBar.addPlayer(player);
        updatePreparingBossBar(session, 0);

        player.showTitle(Title.title(
                legacy("§c§l" + WARNING_SECONDS + "초 후 몬스터 침공 이벤트가 발동됩니다."),
                legacy("§7다른 월드로 이동하면 침공이 취소되니 주의해주세요"),
                Title.Times.times(
                        java.time.Duration.ofMillis(300),
                        java.time.Duration.ofSeconds(4),
                        java.time.Duration.ofMillis(500))));
        player.playSound(player.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.7f, 1.2f);

        session.prepareTask = Bukkit.getScheduler().runTaskTimer(plugin, new Runnable() {
            int tick = 0;

            @Override
            public void run() {
                Player live = Bukkit.getPlayer(ownerUuid);
                if (live == null || !live.isOnline() || live.getWorld() == null
                        || !live.getWorld().getName().equals(session.worldName)) {
                    endSession(session, false, "cancelled-before-start");
                    return;
                }
                tick += 2;
                updatePreparingBossBar(session, Math.min(WARNING_SECONDS * 20, tick));
            }
        }, 0L, 2L);

        session.startTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player live = Bukkit.getPlayer(ownerUuid);
            if (live == null || !live.isOnline() || live.getWorld() == null
                    || !live.getWorld().getName().equals(session.worldName)) {
                endSession(session, false, "cancelled-before-start");
                return;
            }
            beginInvasion(session, live);
        }, WARNING_SECONDS * 20L);
    }

    private void beginInvasion(InvasionSession session, Player player) {
        session.started = true;
        session.remainingSeconds = EVENT_SECONDS;
        if (session.prepareTask != null) {
            session.prepareTask.cancel();
            session.prepareTask = null;
        }
        if (session.bossBar == null) {
            session.bossBar = Bukkit.createBossBar("", BarColor.RED, BarStyle.SEGMENTED_10);
            session.bossBar.addPlayer(player);
        }
        session.bossBar.setColor(BarColor.RED);
        updateBossBar(session);

        player.showTitle(Title.title(
                legacy("§4§l몬스터 침공 시작!"),
                legacy("§f몰려오는 몬스터를 처치하세요."),
                Title.Times.times(
                        java.time.Duration.ofMillis(200),
                        java.time.Duration.ofSeconds(3),
                        java.time.Duration.ofMillis(400))));
        player.playSound(player.getLocation(), Sound.EVENT_RAID_HORN, 1.0f, 1.0f);

        fillAliveMobs(session);
        session.tickTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> tick(session), 20L, 20L);
    }

    private void tick(InvasionSession session) {
        Player player = Bukkit.getPlayer(session.ownerUuid);
        if (player == null || !player.isOnline() || player.getWorld() == null
                || !player.getWorld().getName().equals(session.worldName)) {
            endSession(session, false, "world-changed");
            return;
        }

        cleanupDeadMobRefs(session);
        fillAliveMobs(session);
        updateBossBar(session);

        if (session.killed >= session.totalMonsters) {
            endSession(session, true, "cleared");
            return;
        }

        session.remainingSeconds--;
        if (session.remainingSeconds <= 0) {
            endSession(session, false, "timeout");
        }
    }

    private void fillAliveMobs(InvasionSession session) {
        Player player = Bukkit.getPlayer(session.ownerUuid);
        if (player == null || !player.isOnline())
            return;

        cleanupDeadMobRefs(session);
        while (session.alive.size() < MAX_ALIVE && session.spawned < session.totalMonsters) {
            Zombie zombie = spawnOne(player, session.level);
            if (zombie == null)
                break;
            session.alive.add(zombie.getUniqueId());
            session.spawned++;
        }
    }

    private Zombie spawnOne(Player player, int level) {
        Location spawnLoc = findSpawnLocation(player);
        World world = spawnLoc.getWorld();
        if (world == null)
            return null;

        Zombie zombie = (Zombie) world.spawnEntity(spawnLoc, EntityType.ZOMBIE);
        zombie.getEquipment().setHelmet(new ItemStack(Material.LEATHER_HELMET));
        zombie.setRemoveWhenFarAway(false);
        zombie.setPersistent(false);
        zombie.setTarget(player);
        zombie.getPersistentDataContainer().set(invasionMobKey, PersistentDataType.BYTE, (byte) 1);
        zombie.getPersistentDataContainer().set(invasionOwnerKey, PersistentDataType.STRING,
                player.getUniqueId().toString());

        MonsterInstance inst = plugin.getMobSpawner().setupMonster(zombie, level, false);
        if (inst != null) {
            scaleInvasionStats(zombie, inst.getStats());
        }
        AttributeInstance follow = zombie.getAttribute(Attribute.FOLLOW_RANGE);
        if (follow != null) {
            follow.setBaseValue(100.0);
        }
        zombie.setTarget(player);

        world.spawnParticle(Particle.SMOKE, spawnLoc.clone().add(0, 1, 0), 18, 0.35, 0.6, 0.35, 0.02);
        world.playSound(spawnLoc, Sound.ENTITY_ZOMBIE_AMBIENT, 0.8f, 0.75f);
        return zombie;
    }

    private void scaleInvasionStats(LivingEntity entity, MonsterStats stats) {
        if (entity == null || stats == null)
            return;
        stats.setMaxHp(Math.max(1.0, stats.getMaxHp() * 0.2));
        stats.setCurrentHp(stats.getMaxHp());
        stats.setAttack(Math.max(1.0, stats.getAttack() * 0.2));
        stats.setDefense(Math.max(0.0, stats.getDefense() * 0.2));
        stats.setAccuracy(Math.max(0.0, stats.getAccuracy() * 0.2));
        stats.setEvasion(Math.max(0.0, stats.getEvasion() * 0.2));

        mobTags.setMaxHp(entity, stats.getMaxHp());
        mobTags.setCurHp(entity, stats.getCurrentHp());
        mobTags.setAttack(entity, stats.getAttack());
        mobTags.setDefense(entity, stats.getDefense());

        AttributeInstance maxHealth = entity.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.setBaseValue(3.0);
            entity.setHealth(3.0);
        }
    }

    private Location findSpawnLocation(Player player) {
        World world = player.getWorld();
        Location base = player.getLocation();
        ThreadLocalRandom random = ThreadLocalRandom.current();

        for (int i = 0; i < 40; i++) {
            double angle = random.nextDouble(Math.PI * 2.0);
            double radius = random.nextDouble(6.0, 13.0);
            int x = base.getBlockX() + (int) Math.round(Math.cos(angle) * radius);
            int z = base.getBlockZ() + (int) Math.round(Math.sin(angle) * radius);
            int y = Math.min(world.getMaxHeight() - 2,
                    Math.max(world.getMinHeight() + 1, base.getBlockY() + random.nextInt(-4, 5)));

            Location candidate = findGround(world, x, y, z);
            if (candidate == null)
                continue;
            if (candidate.distanceSquared(base) < 25.0)
                continue;
            if (!hasLineTowardPlayer(candidate, base))
                continue;
            return candidate;
        }

        Vector dir = base.getDirection().setY(0);
        if (dir.lengthSquared() < 0.01) {
            dir = new Vector(1, 0, 0);
        }
        Location fallback = base.clone().subtract(dir.normalize().multiply(7.0));
        Location ground = findGround(world, fallback.getBlockX(), fallback.getBlockY(), fallback.getBlockZ());
        return ground == null ? base.clone().add(6, 0, 0) : ground;
    }

    private Location findGround(World world, int x, int startY, int z) {
        int min = world.getMinHeight() + 1;
        int max = world.getMaxHeight() - 2;
        int clamped = Math.max(min, Math.min(max, startY));

        for (int dy = 0; dy <= 8; dy++) {
            int[] ys = { clamped + dy, clamped - dy };
            for (int y : ys) {
                if (y < min || y > max)
                    continue;
                if (world.getBlockAt(x, y - 1, z).getType().isSolid()
                        && world.getBlockAt(x, y, z).isPassable()
                        && world.getBlockAt(x, y + 1, z).isPassable()) {
                    return new Location(world, x + 0.5, y, z + 0.5);
                }
            }
        }
        return null;
    }

    private boolean hasLineTowardPlayer(Location spawn, Location player) {
        if (spawn.getWorld() == null || player.getWorld() == null || !spawn.getWorld().equals(player.getWorld()))
            return false;
        Location from = spawn.clone().add(0, 1.0, 0);
        Location to = player.clone().add(0, 1.0, 0);
        Vector direction = to.toVector().subtract(from.toVector());
        double distance = direction.length();
        if (distance <= 0.1)
            return true;
        return spawn.getWorld().rayTraceBlocks(from, direction.normalize(), distance) == null;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInvasionMobDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!isInvasionMob(entity))
            return;

        event.getDrops().clear();
        event.setDroppedExp(0);

        UUID ownerUuid = ownerUuid(entity);
        InvasionSession session = ownerUuid == null ? null : sessions.get(ownerUuid);
        if (session == null)
            return;

        session.alive.remove(entity.getUniqueId());
        session.killed = Math.min(session.totalMonsters, session.killed + 1);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (sessions.get(session.ownerUuid) == session && session.started) {
                fillAliveMobs(session);
                updateBossBar(session);
                if (session.killed >= session.totalMonsters) {
                    endSession(session, true, "cleared");
                }
            }
        });
    }

    @EventHandler
    public void onPlayerChangedWorld(PlayerChangedWorldEvent event) {
        InvasionSession session = sessions.get(event.getPlayer().getUniqueId());
        if (session != null) {
            endSession(session, false, "world-changed");
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        InvasionSession session = sessions.get(event.getPlayer().getUniqueId());
        if (session != null) {
            endSession(session, false, "quit");
        }
    }

    private UUID ownerUuid(Entity entity) {
        if (entity == null)
            return null;
        String raw = entity.getPersistentDataContainer().get(invasionOwnerKey, PersistentDataType.STRING);
        if (raw == null)
            return null;
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private void cleanupDeadMobRefs(InvasionSession session) {
        Iterator<UUID> it = session.alive.iterator();
        while (it.hasNext()) {
            UUID id = it.next();
            Entity entity = Bukkit.getEntity(id);
            if (!(entity instanceof LivingEntity living) || !living.isValid() || living.isDead()) {
                it.remove();
            }
        }
    }

    private void updateBossBar(InvasionSession session) {
        if (session.bossBar == null)
            return;
        int remaining = Math.max(0, session.totalMonsters - session.killed);
        session.bossBar.setTitle("§c몬스터 침공 §7| §f남은시간: §e" + Math.max(0, session.remainingSeconds)
                + "초 §7| §f남은 몬스터: §c" + remaining);
        session.bossBar.setProgress(Math.max(0.0, Math.min(1.0, session.remainingSeconds / (double) EVENT_SECONDS)));
    }

    private void updatePreparingBossBar(InvasionSession session, int elapsedTicks) {
        if (session.bossBar == null)
            return;
        double progress = Math.max(0.0, Math.min(1.0, elapsedTicks / (double) (WARNING_SECONDS * 20)));
        int preparing = Math.min(session.totalMonsters, (int) Math.round(session.totalMonsters * progress));
        session.bossBar.setTitle("§e몬스터 침공 준비중 §7| §f침공 준비중인 몬스터: §c" + preparing);
        session.bossBar.setProgress(progress);
    }

    private void endSession(InvasionSession session, boolean cleared, String reason) {
        if (session == null)
            return;
        sessions.remove(session.ownerUuid, session);

        if (session.startTask != null) {
            session.startTask.cancel();
        }
        if (session.prepareTask != null) {
            session.prepareTask.cancel();
        }
        if (session.tickTask != null) {
            session.tickTask.cancel();
        }
        if (session.bossBar != null) {
            session.bossBar.removeAll();
        }

        for (UUID id : new ArrayList<>(session.alive)) {
            Entity entity = Bukkit.getEntity(id);
            if (entity != null) {
                plugin.getMonsterManager().removeInstance(entity);
                entity.remove();
            }
        }
        session.alive.clear();

        Player player = Bukkit.getPlayer(session.ownerUuid);
        if (player != null && player.isOnline()) {
            if (cleared) {
                player.sendMessage("§7[§c침공§7] §f몬스터 침공을 모두 막아냈습니다!");
                player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
            } else if (!"shutdown".equals(reason)) {
                player.sendMessage("§7[§c침공§7] §7몬스터 침공 이벤트가 종료되었습니다.");
            }
        }
    }

    private Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }

    private static final class InvasionSession {
        private final UUID ownerUuid;
        private final String worldName;
        private final int level;
        private final int totalMonsters;
        private final List<UUID> alive = new ArrayList<>();
        private BukkitTask startTask;
        private BukkitTask prepareTask;
        private BukkitTask tickTask;
        private BossBar bossBar;
        private boolean started;
        private int spawned;
        private int killed;
        private int remainingSeconds = EVENT_SECONDS;

        private InvasionSession(UUID ownerUuid, String worldName, int level, int totalMonsters) {
            this.ownerUuid = ownerUuid;
            this.worldName = worldName;
            this.level = level;
            this.totalMonsters = totalMonsters;
        }
    }
}
