package org.y0x79min.rPG_Server;

import com.destroystokyo.paper.event.entity.ExperienceOrbMergeEvent;
import com.destroystokyo.paper.event.player.PlayerPickupExperienceEvent;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.ExperienceOrb;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerVelocityEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public final class AfkManager implements Listener, CommandExecutor {

    public static final String REWARD_TARGET_NAME = "y0x79min";
    private static final long HIT_WINDOW_MILLIS = 20L * 60L * 1000L;
    private static final int MAX_HITS_PER_WINDOW = 30;
    private static final long REWARD_ITEM_LIFETIME_TICKS = 20L * 30L;
    private static final long REWARD_ORB_LIFETIME_TICKS = 20L * 10L;

    private final RPG_Server plugin;
    private final Map<UUID, Boolean> afkPlayers = new ConcurrentHashMap<>();
    private final Map<UUID, HitWindow> hitWindows = new ConcurrentHashMap<>();
    private final Map<UUID, Long> cooldownMessageAt = new ConcurrentHashMap<>();
    private final Map<UUID, PendingBasicAttack> pendingBasicAttacks = new ConcurrentHashMap<>();
    private final NamespacedKey goldAmountKey;
    private final NamespacedKey rewardOrbOwnerKey;
    private final NamespacedKey rewardItemKey;
    private final OwnedDropUtil ownedDropUtil;

    public AfkManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.goldAmountKey = new NamespacedKey(plugin, "afk_reward_gold");
        this.rewardOrbOwnerKey = new NamespacedKey(plugin, "afk_reward_orb_owner");
        this.rewardItemKey = new NamespacedKey(plugin, "afk_reward_item");
        this.ownedDropUtil = new OwnedDropUtil(plugin);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("플레이어만 사용할 수 있는 명령어입니다.");
            return true;
        }

        if (isAfk(player)) {
            leaveAfk(player, true);
        } else {
            enterAfk(player);
        }
        return true;
    }

    public boolean isAfk(Player player) {
        return player != null && afkPlayers.containsKey(player.getUniqueId());
    }

    public boolean isRewardTarget(Player player) {
        if (player == null || !player.isOnline())
            return false;
        if (!isRewardWorld(player.getWorld()))
            return false;
        return REWARD_TARGET_NAME.equalsIgnoreCase(player.getName()) && isAfk(player);
    }

    public int getHitCount(UUID attackerUuid) {
        HitWindow window = hitWindows.get(attackerUuid);
        if (window == null || isExpired(window, System.currentTimeMillis()))
            return 0;
        return window.hitCount;
    }

    public long getFirstHitAt(UUID attackerUuid) {
        HitWindow window = hitWindows.get(attackerUuid);
        if (window == null || isExpired(window, System.currentTimeMillis()))
            return 0L;
        return window.firstHitAt;
    }

    public void handleRewardHit(Player attacker, Player target, double damage) {
        if (attacker == null || target == null || damage <= 0.0 || !isRewardTarget(target))
            return;
        if (!claimHit(attacker.getUniqueId()))
            return;

        Location origin = target.getLocation().clone().add(0.0, 1.0, 0.0);
        int itemCount = rewardItemCount(damage);
        for (int i = 0; i < itemCount; i++) {
            rollAndSpawnReward(attacker, target, origin, damage);
        }

        spawnExperienceOrbs(attacker, origin, 10);
    }

    public boolean canHitRewardTarget(Player attacker, Player target, boolean notify) {
        if (!isRewardTarget(target))
            return true;
        if (attacker == null)
            return false;

        long now = System.currentTimeMillis();
        HitWindow window = hitWindows.get(attacker.getUniqueId());
        if (window == null)
            return true;
        if (isExpired(window, now)) {
            hitWindows.remove(attacker.getUniqueId(), window);
            return true;
        }
        if (window.hitCount < MAX_HITS_PER_WINDOW)
            return true;

        if (notify) {
            sendCooldownMessage(attacker, Math.max(1L, HIT_WINDOW_MILLIS - (now - window.firstHitAt)), now);
        }
        return false;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = false)
    public void onPreBasicAttack(PrePlayerAttackEntityEvent event) {
        if (!isRewardWorld(event.getAttacked().getWorld()))
            return;
        if (!(event.getAttacked() instanceof Player target) || !isRewardTarget(target))
            return;

        Player attacker = event.getPlayer();
        PendingBasicAttack pending = new PendingBasicAttack(target.getUniqueId(), System.nanoTime());
        pendingBasicAttacks.put(attacker.getUniqueId(), pending);
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (!pendingBasicAttacks.remove(attacker.getUniqueId(), pending))
                return;
            if (!attacker.isOnline() || !target.isOnline() || !isRewardTarget(target))
                return;
            if (plugin.getPvpZoneManager() != null) {
                plugin.getPvpZoneManager().applyAfkBasicAttack(attacker, target);
            }
        });
    }

    public void markBasicAttackHandled(Player attacker, Player target) {
        if (attacker == null || target == null)
            return;
        PendingBasicAttack pending = pendingBasicAttacks.get(attacker.getUniqueId());
        if (pending != null && pending.targetUuid.equals(target.getUniqueId())) {
            pendingBasicAttacks.remove(attacker.getUniqueId(), pending);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onInput(PlayerInputEvent event) {
        Player player = event.getPlayer();
        if (!isAfk(player) || !hasInput(event.getInput()))
            return;
        leaveAfk(player, true);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        afkPlayers.remove(uuid);
        pendingBasicAttacks.remove(uuid);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onRewardTargetVelocity(PlayerVelocityEvent event) {
        if (isRewardTarget(event.getPlayer())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onRewardItemPickup(EntityPickupItemEvent event) {
        Item item = event.getItem();
        ItemStack stack = item.getItemStack();
        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return;

        if (!meta.getPersistentDataContainer().has(rewardItemKey, PersistentDataType.BYTE))
            return;
        if (!(event.getEntity() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }
        if (tryConsumeRewardItem(player, item)) {
            event.setCancelled(true);
            return;
        }
        if (!ownedDropUtil.canPickup(player, item, false)) {
            event.setCancelled(true);
            return;
        }

        item.setItemStack(stripRewardTags(item.getItemStack()));
        ownedDropUtil.clearOwnerTags(item);
    }

    public boolean tryConsumeRewardItem(Player player, Item item) {
        if (player == null || item == null || !item.isValid() || item.isDead())
            return false;

        ItemStack stack = item.getItemStack();
        ItemMeta meta = stack == null ? null : stack.getItemMeta();
        if (meta == null
                || !meta.getPersistentDataContainer().has(rewardItemKey, PersistentDataType.BYTE))
            return false;

        Long unitGold = meta.getPersistentDataContainer().get(goldAmountKey, PersistentDataType.LONG);
        if (unitGold == null || unitGold <= 0L)
            return false;
        if (!ownedDropUtil.canPickup(player, item, false))
            return true;

        long totalGold = unitGold * Math.max(1, stack.getAmount());
        long before = plugin.getPlayerInfoManager() == null
                ? 0L
                : plugin.getPlayerInfoManager().getMoney(player);
        if (plugin.getPlayerInfoManager() == null
                || !plugin.getPlayerInfoManager().addMoney(player, totalGold)) {
            return true;
        }

        ownedDropUtil.removeOwnerText(item);
        item.remove();
        long after = plugin.getPlayerInfoManager().getMoney(player);
        Component pickupMessage = goldPickupMessage(totalGold, before, after);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                player.sendActionBar(pickupMessage);
            }
        }, 1L);
        return true;
    }

    public ItemStack stripRewardTags(ItemStack stack) {
        if (stack == null || stack.getType().isAir())
            return stack;
        ItemStack clean = stack.clone();
        ItemMeta meta = clean.getItemMeta();
        if (meta == null)
            return clean;
        meta.getPersistentDataContainer().remove(rewardItemKey);
        meta.getPersistentDataContainer().remove(goldAmountKey);
        clean.setItemMeta(meta);
        return clean;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onExperiencePickup(PlayerPickupExperienceEvent event) {
        ExperienceOrb orb = event.getExperienceOrb();
        String rawOwner = orb.getPersistentDataContainer().get(rewardOrbOwnerKey, PersistentDataType.STRING);
        if (rawOwner == null)
            return;

        if (!event.getPlayer().getUniqueId().toString().equals(rawOwner)) {
            event.setCancelled(true);
            return;
        }

        if (ThreadLocalRandom.current().nextDouble() < 0.10
                && plugin.getPlayerStateManager() != null) {
            plugin.getPlayerStateManager().addExp(event.getPlayer(), 1);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onExperienceOrbMerge(ExperienceOrbMergeEvent event) {
        if (isRewardOrb(event.getMergeSource()) || isRewardOrb(event.getMergeTarget())) {
            event.setCancelled(true);
        }
    }

    public void shutdown() {
        afkPlayers.clear();
        hitWindows.clear();
        cooldownMessageAt.clear();
        pendingBasicAttacks.clear();
    }

    private void enterAfk(Player player) {
        afkPlayers.put(player.getUniqueId(), Boolean.TRUE);
        refreshVisuals(player);
        player.sendMessage(Component.text("[✦] ", NamedTextColor.DARK_GRAY)
                .append(Component.text("잠수 모드 ", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .append(Component.text("│ 잠수모드 입니다. ", NamedTextColor.WHITE))
                .append(Component.text("이동 키를 누르면 해제됩니다.", NamedTextColor.GRAY)));
    }

    private void leaveAfk(Player player, boolean notify) {
        if (afkPlayers.remove(player.getUniqueId()) == null)
            return;
        refreshVisuals(player);
        if (notify) {
            player.sendMessage(Component.text("[✦] ", NamedTextColor.DARK_GRAY)
                    .append(Component.text("잠수 해제 ", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                    .append(Component.text("│ 잠수해제되었습니다.", NamedTextColor.WHITE)));
        }
    }

    private void refreshVisuals(Player player) {
        if (plugin.getPlayerStateManager() != null) {
            plugin.getPlayerStateManager().refreshTabName(player);
        }
        if (plugin.getPlayerInfoManager() != null
                && plugin.getPlayerInfoManager().getNameDisplayUtil() != null) {
            plugin.getPlayerInfoManager().getNameDisplayUtil().refresh(player);
        }
    }

    private boolean claimHit(UUID attackerUuid) {
        long now = System.currentTimeMillis();
        HitWindow window = hitWindows.get(attackerUuid);
        if (window == null || isExpired(window, now)) {
            window = new HitWindow(0, now);
            hitWindows.put(attackerUuid, window);
            scheduleHitWindowReset(attackerUuid, now);
        }
        if (window.hitCount >= MAX_HITS_PER_WINDOW)
            return false;
        window.hitCount++;
        return true;
    }

    private void scheduleHitWindowReset(UUID attackerUuid, long firstHitAt) {
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            HitWindow current = hitWindows.get(attackerUuid);
            if (current != null && current.firstHitAt == firstHitAt) {
                hitWindows.remove(attackerUuid, current);
                cooldownMessageAt.remove(attackerUuid);
            }
        }, HIT_WINDOW_MILLIS / 50L);
    }

    private void sendCooldownMessage(Player attacker, long remainingMillis, long now) {
        Long lastSent = cooldownMessageAt.get(attacker.getUniqueId());
        if (lastSent != null && now - lastSent < 1_000L)
            return;
        cooldownMessageAt.put(attacker.getUniqueId(), now);

        long totalSeconds = Math.max(1L, (remainingMillis + 999L) / 1_000L);
        long minutes = totalSeconds / 60L;
        long seconds = totalSeconds % 60L;
        String remaining = minutes > 0L
                ? minutes + "분 " + seconds + "초"
                : seconds + "초";
        attacker.sendMessage(Component.text("[✦] ", NamedTextColor.DARK_GRAY)
                .append(Component.text("잠수 타격 쿨타임 ", NamedTextColor.RED).decorate(TextDecoration.BOLD))
                .append(Component.text("│ ", NamedTextColor.DARK_GRAY))
                .append(Component.text(remaining + " 남았습니다.", NamedTextColor.WHITE)));
    }

    private boolean isExpired(HitWindow window, long now) {
        return now - window.firstHitAt >= HIT_WINDOW_MILLIS;
    }

    private int rewardItemCount(double damage) {
        int base = ThreadLocalRandom.current().nextInt(3, 6);
        int damageSteps = (int) Math.min(100.0, Math.floor(Math.max(0.0, damage) / 10_000.0));
        double scaled = base * (1.0 + damageSteps * 0.10);
        int count = (int) Math.floor(scaled);
        if (ThreadLocalRandom.current().nextDouble() < scaled - count) {
            count++;
        }
        return Math.min(10, count);
    }

    private void rollAndSpawnReward(Player attacker, Player target, Location origin, double damage) {
        double roll = ThreadLocalRandom.current().nextDouble(100.0);
        PlayerState state = plugin.getPlayerStateManager().getState(attacker.getUniqueId());
        double luckMultiplier = LuckUtil.multiplier(state);
        double boostedCursor = 0.0;
        double originalSpecialTotal = 0.0;
        for (SpecialReward specialReward : SpecialReward.values()) {
            double originalPercent = specialReward.chance * 100.0;
            originalSpecialTotal += originalPercent;
            boostedCursor += originalPercent * luckMultiplier;
            if (roll < boostedCursor) {
                spawnSpecialReward(attacker, target, origin, specialReward);
                return;
            }
        }

        // 특별 보상 미당첨 시 특별 보상을 제외한 기존 보상표의 비율로 다시 추첨한다.
        double fallbackRoll = ThreadLocalRandom.current().nextDouble(100.0 - originalSpecialTotal);
        spawnRewardItem(attacker, origin, rollReward(damage, fallbackRoll));
    }

    private Reward rollReward(double damage, double roll) {
        if (roll < 4.0)
            return Reward.item(Material.LEATHER);
        if (roll < 8.0)
            return Reward.item(Material.OAK_LOG);
        if (roll < 12.0)
            return Reward.item(Material.SMOOTH_STONE);
        if (roll < 15.0)
            return Reward.item(Material.COPPER_INGOT);
        if (roll < 18.0)
            return Reward.item(Material.IRON_INGOT);
        if (roll < 21.0)
            return Reward.item(Material.GOLD_INGOT);
        if (roll < 23.0)
            return Reward.item(Material.DIAMOND);

        double cursor = 23.0;
        if (damage >= 10_000.0) {
            if (roll < cursor + 1.0)
                return Reward.item(Material.NETHERITE_INGOT);
            cursor += 1.0;
        }
        if (roll < cursor + 3.0)
            return Reward.item(Material.COOKED_BEEF);
        cursor += 3.0;
        if (roll < cursor + 3.0)
            return Reward.item(Material.CARROT);
        cursor += 3.0;
        if (roll < cursor + 3.0)
            return Reward.item(Material.COOKIE);
        cursor += 3.0;
        if (roll < cursor + 3.0)
            return Reward.item(Material.BREAD);
        cursor += 3.0;
        long goldMultiplier = goldRewardMultiplier(damage);
        if (roll < cursor + 3.0)
            return Reward.gold(5L * goldMultiplier);
        cursor += 3.0;
        if (roll < cursor + 2.0)
            return Reward.gold(3L * goldMultiplier);
        return Reward.gold(goldMultiplier);
    }

    private long goldRewardMultiplier(double damage) {
        if (damage >= 100_000.0)
            return 10L;
        if (damage >= 50_000.0)
            return 4L;
        if (damage >= 10_000.0)
            return 3L;
        if (damage >= 1_000.0)
            return 2L;
        return 1L;
    }

    private void spawnSpecialReward(Player attacker, Player target, Location origin, SpecialReward reward) {
        BossRewardDropManager rewardManager = plugin.getBossRewardDropManager();
        if (rewardManager == null)
            return;

        rewardManager.dropAfkSpecialReward(attacker, origin, reward.dropType,
                randomItemScatterVelocity());
        playSpecialRewardFountain(target, reward);
        broadcastSpecialReward(attacker, reward);
    }

    private void playSpecialRewardFountain(Player target, SpecialReward reward) {
        if (target == null || reward == null)
            return;

        World world = target.getWorld();
        world.playSound(target.getLocation(), reward.sound, SoundCategory.PLAYERS, 1.0f, reward.pitch);
        Particle.DustOptions dust = new Particle.DustOptions(reward.color, 1.35f);
        new BukkitRunnable() {
            int tick;

            @Override
            public void run() {
                if (!target.isOnline() || target.getWorld() != world || tick > 11) {
                    cancel();
                    return;
                }

                Location head = target.getLocation().add(0.0, target.getHeight() + 0.25, 0.0);
                double time = tick * 0.10;
                ThreadLocalRandom random = ThreadLocalRandom.current();
                for (int i = 0; i < 14; i++) {
                    double angle = random.nextDouble(Math.PI * 2.0);
                    double speed = random.nextDouble(0.35, 0.90);
                    double radius = speed * time;
                    double y = 0.15 + 1.75 * time - 1.25 * time * time;
                    Location point = head.clone().add(
                            Math.cos(angle) * radius,
                            y + random.nextDouble(-0.06, 0.07),
                            Math.sin(angle) * radius);
                    world.spawnParticle(Particle.DUST, point, 1, 0.015, 0.015, 0.015, 0.0, dust, true);
                }
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void broadcastSpecialReward(Player attacker, SpecialReward reward) {
        String nickname = plugin.getPlayerInfoManager() == null
                ? attacker.getName()
                : plugin.getPlayerInfoManager().getDisplayNickname(attacker);
        if (nickname == null || nickname.isBlank()) {
            nickname = attacker.getName();
        }

        Component message = Component.text("[", NamedTextColor.GRAY)
                .append(Component.text("잠수 보상", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.GRAY))
                .append(Component.text(nickname, NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text(" 님이 잠수중인 관리자를 때려서 ", NamedTextColor.WHITE))
                .append(Component.text(reward.announcementName, reward.textColor).decorate(TextDecoration.BOLD))
                .append(Component.text(reward.objectParticle + " 얻었습니다.", NamedTextColor.WHITE));
        Bukkit.broadcast(message);
    }

    private void spawnRewardItem(Player owner, Location origin, Reward reward) {
        ItemStack stack = new ItemStack(reward.material, 1);
        ItemMeta meta = stack.getItemMeta();
        meta.getPersistentDataContainer().set(rewardItemKey, PersistentDataType.BYTE, (byte) 1);
        if (reward.gold > 0L) {
            meta.displayName(Component.text(String.valueOf(reward.gold), NamedTextColor.WHITE)
                    .append(Component.text("💰", NamedTextColor.YELLOW))
                    .decoration(TextDecoration.ITALIC, false));
            meta.getPersistentDataContainer().set(goldAmountKey, PersistentDataType.LONG, reward.gold);
        }
        stack.setItemMeta(meta);

        Item item = origin.getWorld().dropItem(origin, stack);
        item.setOwner(owner.getUniqueId());
        item.setPickupDelay(10);
        item.setVelocity(randomItemScatterVelocity());
        ownedDropUtil.applyOwner(item, owner.getUniqueId(), 60);
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (item.isValid() && !item.isDead()) {
                ownedDropUtil.removeOwnerText(item);
                item.remove();
            }
        }, REWARD_ITEM_LIFETIME_TICKS);
    }

    private Component goldPickupMessage(long amount, long before, long after) {
        Component coin = Component.text("💰", NamedTextColor.YELLOW)
                .decoration(TextDecoration.BOLD, false);
        return Component.text("[", NamedTextColor.WHITE)
                .append(Component.text("잠수 보상", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                .append(Component.text("골드 ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text(formatComma(amount), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(coin)
                .append(Component.text("를 받았습니다. ", NamedTextColor.WHITE)
                        .decoration(TextDecoration.BOLD, false))
                .append(Component.text("(보유량: ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(before), NamedTextColor.WHITE))
                .append(coin)
                .append(Component.text(" → ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(after), NamedTextColor.WHITE))
                .append(coin)
                .append(Component.text(")", NamedTextColor.GRAY));
    }

    private String formatComma(long value) {
        return String.format(java.util.Locale.US, "%,d", value);
    }

    private void spawnExperienceOrbs(Player owner, Location origin, int count) {
        World world = origin.getWorld();
        if (world == null || count <= 0)
            return;

        List<ExperienceOrb> orbs = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            ExperienceOrb orb = world.spawn(origin, ExperienceOrb.class, spawned -> {
                spawned.setExperience(1);
                spawned.setCount(1);
                spawned.getPersistentDataContainer().set(rewardOrbOwnerKey, PersistentDataType.STRING,
                        owner.getUniqueId().toString());
                spawned.setVelocity(randomOrbScatterVelocity());
            });
            orbs.add(orb);
        }

        new BukkitRunnable() {
            int livedTicks;

            @Override
            public void run() {
                livedTicks += 2;
                if (livedTicks < 20)
                    return;
                if (!owner.isOnline() || livedTicks >= REWARD_ORB_LIFETIME_TICKS) {
                    cancel();
                    return;
                }

                Location target = owner.getLocation().add(0.0, 0.35, 0.0);
                boolean anyValid = false;
                for (ExperienceOrb orb : orbs) {
                    if (!orb.isValid() || orb.isDead() || orb.getWorld() != owner.getWorld())
                        continue;
                    anyValid = true;
                    Vector direction = target.toVector().subtract(orb.getLocation().toVector());
                    if (direction.lengthSquared() > 0.01) {
                        Vector velocity = direction.normalize().multiply(0.42);
                        orb.setVelocity(velocity);
                    }
                }
                if (!anyValid)
                    cancel();
            }
        }.runTaskTimer(plugin, 2L, 2L);

        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            for (ExperienceOrb orb : orbs) {
                if (orb.isValid() && !orb.isDead()) {
                    orb.remove();
                }
            }
        }, REWARD_ORB_LIFETIME_TICKS);
    }

    private Vector randomItemScatterVelocity() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double angle = random.nextDouble(Math.PI * 2.0);
        double horizontal = random.nextDouble(0.18, 0.48) * 0.3;
        return new Vector(Math.cos(angle) * horizontal, random.nextDouble(0.28, 0.62) * 1.1,
                Math.sin(angle) * horizontal);
    }

    private Vector randomOrbScatterVelocity() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double angle = random.nextDouble(Math.PI * 2.0);
        double horizontal = random.nextDouble(0.18, 0.48) * 0.9;
        return new Vector(Math.cos(angle) * horizontal, random.nextDouble(0.28, 0.62) * 1.9,
                Math.sin(angle) * horizontal);
    }

    private boolean isRewardOrb(ExperienceOrb orb) {
        return orb != null && orb.getPersistentDataContainer().has(rewardOrbOwnerKey, PersistentDataType.STRING);
    }

    private boolean isRewardWorld(World world) {
        return world != null && PvpZoneManager.WORLD_NAME.equalsIgnoreCase(world.getName());
    }

    private boolean hasInput(Input input) {
        return input != null
                && (input.isForward()
                        || input.isBackward()
                        || input.isLeft()
                        || input.isRight()
                        || input.isJump()
                        || input.isSneak()
                        || input.isSprint());
    }

    private static final class HitWindow {
        private int hitCount;
        private final long firstHitAt;

        private HitWindow(int hitCount, long firstHitAt) {
            this.hitCount = hitCount;
            this.firstHitAt = firstHitAt;
        }
    }

    private record PendingBasicAttack(UUID targetUuid, long token) {
    }

    private enum SpecialReward {
        PET_TICKET(
                0.0001,
                BossRewardDropManager.AfkSpecialReward.PET_TICKET,
                "펫뽑기권",
                "을",
                NamedTextColor.BLUE,
                Color.fromRGB(25, 40, 150),
                Sound.ENTITY_FIREWORK_ROCKET_TWINKLE,
                0.85f),
        SKILL_TICKET(
                0.0001,
                BossRewardDropManager.AfkSpecialReward.SKILL_TICKET,
                "스킬뽑기권",
                "을",
                NamedTextColor.LIGHT_PURPLE,
                Color.fromRGB(180, 70, 255),
                Sound.BLOCK_ENCHANTMENT_TABLE_USE,
                1.25f),
        ENERGY(
                0.0005,
                BossRewardDropManager.AfkSpecialReward.ENERGY,
                "에너지",
                "를",
                NamedTextColor.YELLOW,
                Color.fromRGB(255, 225, 35),
                Sound.BLOCK_BEACON_POWER_SELECT,
                1.45f);

        private final double chance;
        private final BossRewardDropManager.AfkSpecialReward dropType;
        private final String announcementName;
        private final String objectParticle;
        private final NamedTextColor textColor;
        private final Color color;
        private final Sound sound;
        private final float pitch;

        SpecialReward(double chance, BossRewardDropManager.AfkSpecialReward dropType,
                String announcementName, String objectParticle, NamedTextColor textColor,
                Color color, Sound sound, float pitch) {
            this.chance = chance;
            this.dropType = dropType;
            this.announcementName = announcementName;
            this.objectParticle = objectParticle;
            this.textColor = textColor;
            this.color = color;
            this.sound = sound;
            this.pitch = pitch;
        }
    }

    private static final class Reward {
        private final Material material;
        private final long gold;

        private Reward(Material material, long gold) {
            this.material = material;
            this.gold = gold;
        }

        private static Reward item(Material material) {
            return new Reward(material, 0L);
        }

        private static Reward gold(long amount) {
            return new Reward(Material.YELLOW_BUNDLE, amount);
        }
    }
}
