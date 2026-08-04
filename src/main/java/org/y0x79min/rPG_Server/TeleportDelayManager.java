package org.y0x79min.rPG_Server;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

public class TeleportDelayManager implements Listener {

    private static final long DEFAULT_DELAY_SECONDS = 3L;
    private static final int MAX_CHARGE_DUST_COUNT = 24;
    private static final int MAX_CHARGE_GLOW_COUNT = 16;
    private static final int MAX_CHARGE_SPARK_COUNT = 8;
    private static final float MAX_CHARGE_BEACON_VOLUME = 1.2f;
    private static final float MAX_CHARGE_CHIME_VOLUME = 0.35f;

    private final RPG_Server plugin;
    private final Map<UUID, PendingTeleport> pending = new ConcurrentHashMap<>();

    public TeleportDelayManager(RPG_Server plugin) {
        this.plugin = plugin;
    }

    public void start(Player player, String label, Runnable action) {
        start(player, label, isDeathLocationTeleport(label) ? 5L : DEFAULT_DELAY_SECONDS, action);
    }

    public void start(Player player, String label, long delaySeconds, Runnable action) {
        if (player == null || action == null)
            return;

        long safeDelaySeconds = Math.max(1L, delaySeconds);
        long delayTicks = safeDelaySeconds * 20L;
        long delayMillis = safeDelaySeconds * 1000L;

        UUID uuid = player.getUniqueId();
        cancel(uuid, false);
        if (player.isInsideVehicle()) {
            player.leaveVehicle();
        }

        Location start = player.getLocation().clone();
        player.sendMessage("§e" + label + "§f 이동까지 §a" + safeDelaySeconds + "초§f 남았습니다. §7움직이면 취소됩니다.");

        BossBar bossBar = Bukkit.createBossBar(
                "§e" + label + " §f이동 준비 중... §a" + safeDelaySeconds + "초",
                BarColor.BLUE,
                BarStyle.SOLID);
        bossBar.setProgress(1.0);
        bossBar.addPlayer(player);

        long startedAt = System.currentTimeMillis();
        AtomicInteger effectStep = new AtomicInteger();
        double chargeStepCount = safeDelaySeconds + 1.0;
        BukkitTask barTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            PendingTeleport current = pending.get(uuid);
            if (current == null)
                return;
            if (!player.isOnline()) {
                cancel(uuid, false);
                return;
            }
            if (player.isInsideVehicle()) {
                player.leaveVehicle();
                cancel(uuid, false);
                player.sendMessage("§c탑승 상태가 되어 이동이 취소되었습니다.");
                return;
            }

            long elapsed = System.currentTimeMillis() - startedAt;
            long remaining = Math.max(0L, delayMillis - elapsed);
            double progress = Math.max(0.0, Math.min(1.0, remaining / (double) delayMillis));
            bossBar.setProgress(progress);
            bossBar.setTitle("§e" + label + " §f이동 준비 중... §a"
                    + Math.max(0L, (long) Math.ceil(remaining / 1000.0)) + "초");
            int step = effectStep.getAndIncrement();
            double steppedCharge = Math.min(1.0, (step + 1.0) / chargeStepCount);
            playRecallChargeEffect(player, step, steppedCharge);
        }, 0L, 20L);

        BukkitTask task = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            PendingTeleport removed = pending.remove(uuid);
            if (removed == null)
                return;
            removed.cleanup();
            if (!player.isOnline())
                return;

            if (player.isInsideVehicle()) {
                player.leaveVehicle();
                player.sendMessage("§c탑승 상태가 되어 이동이 취소되었습니다.");
                return;
            }

            playRecallFinishEffect(player);
            action.run();
        }, delayTicks);

        pending.put(uuid, new PendingTeleport(start, task, barTask, bossBar));
    }

    public void cancel(Player player) {
        if (player == null)
            return;
        cancel(player.getUniqueId(), true);
    }

    private void cancel(UUID uuid, boolean notify) {
        PendingTeleport removed = pending.remove(uuid);
        if (removed == null)
            return;

        removed.cleanup();
        if (notify) {
            Player player = Bukkit.getPlayer(uuid);
            if (player != null && player.isOnline()) {
                player.sendMessage("§c움직여서 이동이 취소되었습니다.");
            }
        }
    }

    @EventHandler
    public void onInput(PlayerInputEvent event) {
        if (!pending.containsKey(event.getPlayer().getUniqueId()))
            return;
        if (!hasMoveInput(event.getInput()))
            return;

        cancel(event.getPlayer());
    }

    @EventHandler
    public void onMount(EntityMountEvent event) {
        if (!(event.getEntity() instanceof Player player))
            return;
        if (!pending.containsKey(player.getUniqueId()))
            return;

        event.setCancelled(true);
        player.leaveVehicle();
        cancel(player.getUniqueId(), false);
        player.sendMessage("§c탑승 상태가 되어 이동이 취소되었습니다.");
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        cancel(event.getPlayer().getUniqueId(), false);
    }

    private boolean hasMoveInput(Input input) {
        return input != null
                && (input.isForward()
                        || input.isBackward()
                        || input.isLeft()
                        || input.isRight()
                        || input.isJump()
                        || input.isSneak()
                        || input.isSprint());
    }

    private boolean isDeathLocationTeleport(String label) {
        if (label == null)
            return false;
        return label.contains("죽은 위치") || label.contains("二");
    }

    private void playRecallChargeEffect(Player player, int step, double charge) {
        if (player == null || !player.isOnline())
            return;
        World world = player.getWorld();
        if (world == null)
            return;

        charge = Math.max(0.0, Math.min(1.0, charge));

        int dustCount = Math.max(1, (int) Math.round(MAX_CHARGE_DUST_COUNT * charge));
        int glowCount = Math.max(1, (int) Math.round(MAX_CHARGE_GLOW_COUNT * charge));
        int sparkCount = Math.max(1, (int) Math.round(MAX_CHARGE_SPARK_COUNT * charge));
        double height = 0.15 + ((step % 4) / 3.0) * 1.9;
        double radius = 0.42 + charge * 0.18;
        double angle = step * 1.45;
        Location base = player.getLocation().clone().add(Math.cos(angle) * radius, height,
                Math.sin(angle) * radius);

        Particle.DustOptions skyBlue = new Particle.DustOptions(Color.fromRGB(105, 225, 255), 1.05f);
        world.spawnParticle(Particle.DUST, base, dustCount, 0.16, 0.08, 0.16, 0.0, skyBlue);
        world.spawnParticle(Particle.GLOW, player.getLocation().clone().add(0, 0.9 + charge * 0.6, 0),
                glowCount, 0.38, 0.55 + charge * 0.25, 0.38, 0.01);
        world.spawnParticle(Particle.END_ROD, base, sparkCount, 0.18, 0.10, 0.18, 0.015);

        float pitch = (float) (0.65 + charge * 0.75);
        float volume = (float) (MAX_CHARGE_BEACON_VOLUME * charge);
        player.playSound(player.getLocation(), Sound.BLOCK_BEACON_AMBIENT, SoundCategory.PLAYERS, volume, pitch);
        if (charge > 0.55) {
            player.playSound(player.getLocation(), Sound.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS,
                    (float) (MAX_CHARGE_CHIME_VOLUME * charge), (float) (0.9 + charge * 0.7));
        }
    }

    private void playRecallFinishEffect(Player player) {
        if (player == null || !player.isOnline())
            return;
        World world = player.getWorld();
        if (world == null)
            return;

        Location loc = player.getLocation().clone().add(0, 1.0, 0);
        Particle.DustOptions skyBlue = new Particle.DustOptions(Color.fromRGB(120, 235, 255), 1.35f);
        world.spawnParticle(Particle.DUST, loc, 14, 0.35, 0.65, 0.35, 0.0, skyBlue);
        world.spawnParticle(Particle.GLOW, loc, 24, 0.42, 0.75, 0.42, 0.03);

        player.playSound(player.getLocation(), Sound.ENTITY_GLOW_SQUID_SQUIRT, SoundCategory.PLAYERS, 1.5f, 1.45f);
        player.playSound(player.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_3, SoundCategory.PLAYERS, 1.35f, 1.75f);
        player.playSound(player.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, SoundCategory.PLAYERS, 1.25f, 1.35f);
    }

    private record PendingTeleport(Location start, BukkitTask task, BukkitTask barTask, BossBar bossBar) {
        private void cleanup() {
            task.cancel();
            barTask.cancel();
            bossBar.removeAll();
        }
    }
}
