package org.y0x79min.rPG_Server;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.Display;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class BossRewardDropManager implements Listener {

    private static final long REWARD_PROTECT_MILLIS = 60_000L;
    private static final long AFK_REWARD_LIFETIME_TICKS = 20L * 30L;
    private static final double QUEST_PAPER_CHANCE = 0.01;
    private static final double SPECIAL_REWARD_CHANCE = 0.005;

    private final RPG_Server plugin;
    private final NamespacedKey rewardKey;
    private final NamespacedKey uuidKey;
    private final NamespacedKey dropTimeKey;
    private final NamespacedKey permanentOwnerRewardKey;
    private final NamespacedKey bossDropTypeKey;
    private final NamespacedKey afkRewardSourceKey;
    private final OwnedDropUtil ownedDropUtil;

    public BossRewardDropManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.rewardKey = new NamespacedKey(plugin, "mobKillReward");
        this.uuidKey = new NamespacedKey(plugin, "mobKillRewardUuids");
        this.dropTimeKey = new NamespacedKey(plugin, "mobKillRewardDropTime");
        this.permanentOwnerRewardKey = new NamespacedKey(plugin, "permanentOwnerReward");
        this.bossDropTypeKey = new NamespacedKey(plugin, "boss_reward_drop_type");
        this.afkRewardSourceKey = new NamespacedKey(plugin, "afk_special_reward");
        this.ownedDropUtil = new OwnedDropUtil(plugin);
    }

    public void rollFieldBossDrops(Player winner, Location dropLocation, int bossLevel, String bossName) {
        if (winner == null || dropLocation == null || bossLevel <= 0)
            return;

        PlayerState state = plugin.getPlayerStateManager().getState(winner.getUniqueId());
        if (state == null)
            return;
        if (!MonsterLevelRange.isWithin(state, bossLevel))
            return;

        if (LuckUtil.rollProbability(state, QUEST_PAPER_CHANCE)) {
            dropOwnedReward(dropLocation, winner.getUniqueId(), BossDropType.QUEST_PAPER);
        }
        if (LuckUtil.rollProbability(state, SPECIAL_REWARD_CHANCE)) {
            dropOwnedReward(dropLocation, winner.getUniqueId(), BossDropType.ENERGY);
        }
        if (LuckUtil.rollProbability(state, SPECIAL_REWARD_CHANCE)) {
            dropOwnedReward(dropLocation, winner.getUniqueId(), BossDropType.SKILL_TICKET);
            broadcastFieldBossSpecialReward(winner, BossDropType.SKILL_TICKET, bossLevel, bossName);
        }
        if (LuckUtil.rollProbability(state, SPECIAL_REWARD_CHANCE)) {
            dropOwnedReward(dropLocation, winner.getUniqueId(), BossDropType.PET_TICKET);
            broadcastFieldBossSpecialReward(winner, BossDropType.PET_TICKET, bossLevel, bossName);
        }
    }

    private void broadcastFieldBossSpecialReward(Player winner, BossDropType type, int bosslevel, String bossName) {
        if (winner == null || type == null)
            return;
        String nickname = plugin.getPlayerInfoManager() == null
                ? winner.getName()
                : plugin.getPlayerInfoManager().getDisplayNickname(winner);
        if (nickname == null || nickname.isBlank()) {
            nickname = winner.getName();
        }

        String rewardText = type == BossDropType.SKILL_TICKET
                ? "§d§l스킬뽑기권§f을"
                : "§9§l펫뽑기권§f을";
        Bukkit.broadcastMessage("§7[§6필드보스§7] §f§l" + nickname
                + "§f 님이 필드보스 §7[§eLv.§6" + bosslevel + "§7] §a" + bossName + "§f을 처치하여 " + rewardText + " 얻었습니다.");
    }

    public void dropAfkSpecialReward(Player owner, Location dropLocation, AfkSpecialReward reward,
            Vector initialVelocity) {
        if (owner == null || dropLocation == null || reward == null)
            return;

        BossDropType type = switch (reward) {
            case ENERGY -> BossDropType.ENERGY;
            case SKILL_TICKET -> BossDropType.SKILL_TICKET;
            case PET_TICKET -> BossDropType.PET_TICKET;
        };
        dropOwnedReward(dropLocation, owner.getUniqueId(), type, initialVelocity, true);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player))
            return;

        Item itemEntity = event.getItem();
        BossDropType type = getBossDropType(itemEntity.getItemStack());
        if (type == null)
            return;

        if (!ownedDropUtil.canPickup(player, itemEntity, false)) {
            event.setCancelled(true);
            return;
        }

        if (type == BossDropType.QUEST_PAPER) {
            ownedDropUtil.clearOwnerTags(itemEntity);

            ItemStack clean = stripBossDropTags(itemEntity.getItemStack());
            itemEntity.setItemStack(clean);
            return;
        }

        event.setCancelled(true);

        applySpecialReward(player, type, isAfkReward(itemEntity.getItemStack()));
        playPickupFeedback(player, itemEntity.getLocation(), type);

        removeDropGlow(itemEntity, type);
        ownedDropUtil.clearOwnerTags(itemEntity);
        itemEntity.remove();
    }

    public boolean tryConsumeSpecialDrop(Player player, Item itemEntity) {
        if (player == null || itemEntity == null || !itemEntity.isValid() || itemEntity.isDead())
            return false;

        BossDropType type = getBossDropType(itemEntity.getItemStack());
        if (type == null || type == BossDropType.QUEST_PAPER)
            return false;

        if (!ownedDropUtil.canPickup(player, itemEntity, false)) {
            return true;
        }

        applySpecialReward(player, type, isAfkReward(itemEntity.getItemStack()));
        playPickupFeedback(player, itemEntity.getLocation(), type);

        removeDropGlow(itemEntity, type);
        ownedDropUtil.clearOwnerTags(itemEntity);
        itemEntity.remove();
        return true;
    }

    public boolean isConsumableSpecialDrop(ItemStack stack) {
        BossDropType type = getBossDropType(stack);
        return type != null && type != BossDropType.QUEST_PAPER;
    }

    public ItemStack stripBossDropTags(ItemStack stack) {
        if (stack == null || stack.getType().isAir())
            return stack;

        ItemStack clean = stack.clone();
        ItemMeta meta = clean.getItemMeta();
        if (meta == null)
            return clean;

        meta.getPersistentDataContainer().remove(bossDropTypeKey);
        meta.getPersistentDataContainer().remove(afkRewardSourceKey);
        clean.setItemMeta(meta);
        return clean;
    }

    private void dropOwnedReward(Location location, UUID ownerUuid, BossDropType type) {
        dropOwnedReward(location, ownerUuid, type, null, false);
    }

    private void dropOwnedReward(Location location, UUID ownerUuid, BossDropType type, Vector initialVelocity,
            boolean afkReward) {
        World world = location.getWorld();
        if (world == null || ownerUuid == null || type == null)
            return;

        ItemStack stack = createDropItem(type);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(bossDropTypeKey, PersistentDataType.STRING, type.id);
        if (afkReward) {
            pdc.set(afkRewardSourceKey, PersistentDataType.BYTE, (byte) 1);
        }
        stack.setItemMeta(meta);

        Item item = world.dropItem(location, stack);
        item.setPickupDelay(10);
        item.setOwner(ownerUuid);
        if (initialVelocity != null) {
            item.setVelocity(initialVelocity);
        }

        // 0 = 영구 소유권
        ownedDropUtil.applyOwner(item, ownerUuid, 0);
        applyDropGlow(item, type);

        long lifetimeTicks = afkReward ? AFK_REWARD_LIFETIME_TICKS : REWARD_PROTECT_MILLIS / 50L;
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (item.isValid() && !item.isDead()) {
                removeDropGlow(item, type);
                ownedDropUtil.removeOwnerText(item);
                item.remove();
            }
        }, lifetimeTicks);

        playDropEffect(item.getLocation(), type);
        spawnFloatingText(item.getLocation().clone().add(0, 2.0, 0), type);
    }

    private void applyDropGlow(Item item, BossDropType type) {
        if (item == null || type == null)
            return;
        item.setGlowing(true);

        Set<Scoreboard> scoreboards = new HashSet<>();
        scoreboards.add(Bukkit.getScoreboardManager().getMainScoreboard());
        for (Player player : Bukkit.getOnlinePlayers()) {
            scoreboards.add(player.getScoreboard());
        }
        for (Scoreboard scoreboard : scoreboards) {
            Team team = scoreboard.getTeam(type.glowTeamName());
            if (team == null) {
                team = scoreboard.registerNewTeam(type.glowTeamName());
            }
            team.setColor(type.glowColor());
            team.addEntity(item);
        }
    }

    private void removeDropGlow(Item item, BossDropType type) {
        if (item == null || type == null)
            return;
        Set<Scoreboard> scoreboards = new HashSet<>();
        scoreboards.add(Bukkit.getScoreboardManager().getMainScoreboard());
        for (Player player : Bukkit.getOnlinePlayers()) {
            scoreboards.add(player.getScoreboard());
        }
        for (Scoreboard scoreboard : scoreboards) {
            Team team = scoreboard.getTeam(type.glowTeamName());
            if (team != null) {
                team.removeEntity(item);
            }
        }
    }

    private ItemStack createDropItem(BossDropType type) {
        if (type == BossDropType.QUEST_PAPER && plugin.getDailyQuestManager() != null) {
            return plugin.getDailyQuestManager().createQuestPaperItem();
        }

        ItemStack item = new ItemStack(type.material, 1);
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return item;

        meta.displayName(legacy(type.itemName).decoration(TextDecoration.ITALIC, false));
        meta.lore(java.util.List.of(
                Component.text("획득 시 즉시 계정 보상으로 적용됩니다.", NamedTextColor.GRAY)
                        .decoration(TextDecoration.ITALIC, false)));
        if (type == BossDropType.ENERGY) {
            meta.setItemModel(NamespacedKey.minecraft("light"));
        }
        if (type != BossDropType.QUEST_PAPER) {
            meta.setEnchantmentGlintOverride(true);
        }
        item.setItemMeta(meta);
        return item;
    }

    private boolean canPickup(Player player, ItemStack stack) {
        ItemMeta meta = stack == null ? null : stack.getItemMeta();
        if (meta == null)
            return true;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String raw = pdc.get(uuidKey, PersistentDataType.STRING);

        boolean owner = raw != null
                && !raw.isBlank()
                && Arrays.asList(raw.split(",")).contains(player.getUniqueId().toString());

        if (owner)
            return true;
        player.sendTitle(
                "",
                "§7소유권 아이템입니다. §f" + ownerName(raw) + "§7님의 아이템이며 §c시간이 지나도 획득할 수 없습니다.",
                0,
                20,
                10);
        return false;
    }

    private void applySpecialReward(Player player, BossDropType type, boolean afkReward) {
        if (player == null || type == null || plugin.getPlayerInfoManager() == null)
            return;

        String prefix = afkReward ? "§7[§b잠수 보상§7] " : "§7[§6필드보스§7] ";
        long before;
        boolean added;
        String rewardText;
        String icon;
        switch (type) {
            case ENERGY -> {
                before = plugin.getPlayerInfoManager().getEnergyPoints(player);
                added = plugin.getPlayerInfoManager().addEnergyPoints(player, 1);
                rewardText = "§e에너지⚡";
                icon = "⚡";
            }
            case SKILL_TICKET -> {
                before = plugin.getPlayerInfoManager().getSkillDrawTickets(player);
                added = plugin.getPlayerInfoManager().addSkillDrawTickets(player, 1);
                rewardText = "§d스킬뽑기권📖";
                icon = "📖";
            }
            case PET_TICKET -> {
                before = plugin.getPlayerInfoManager().getPetDrawTickets(player);
                added = plugin.getPlayerInfoManager().addPetDrawTickets(player, 1);
                rewardText = "§9펫뽑기권🐤";
                icon = "🐤";
            }
            default -> {
                return;
            }
        }

        if (!added) {
            player.sendMessage(prefix + "§c보상 적립에 실패했습니다.");
            return;
        }
        if (type == BossDropType.SKILL_TICKET || type == BossDropType.PET_TICKET) {
            AchievementManager achievements = plugin.getPlayerStateManager().getAchievementManager();
            if (achievements != null) {
                achievements.addProgressByKey(player, AchievementManager.PROGRESS_LUCKY_TICKET_WIN, 1);
                if (afkReward) {
                    achievements.addProgressByKey(player, AchievementManager.PROGRESS_AFK_TICKET_WIN, 1);
                }
            }
        }
        long after = switch (type) {
            case ENERGY -> plugin.getPlayerInfoManager().getEnergyPoints(player);
            case SKILL_TICKET -> plugin.getPlayerInfoManager().getSkillDrawTickets(player);
            case PET_TICKET -> plugin.getPlayerInfoManager().getPetDrawTickets(player);
            default -> before;
        };

        String message = prefix + rewardText + " §f1개를 획득했습니다.";
        if (afkReward) {
            message += " §7(보유량: §f" + formatComma(before) + icon
                    + " §7→ §f§l" + formatComma(after) + icon
                    + " §7| 변화량: §a+1" + icon + "§7)";
        }
        player.sendMessage(message);
    }

    private String formatComma(long value) {
        return String.format(java.util.Locale.US, "%,d", value);
    }

    private void playDropEffect(Location origin, BossDropType type) {
        World world = origin.getWorld();
        if (world == null)
            return;

        new BukkitRunnable() {
            int count = 0;

            @Override
            public void run() {
                if (count >= 3) {
                    cancel();
                    return;
                }

                Location loc = origin.clone().add(
                        ThreadLocalRandom.current().nextDouble(-0.25, 0.25),
                        ThreadLocalRandom.current().nextDouble(0.15, 0.75),
                        ThreadLocalRandom.current().nextDouble(-0.25, 0.25));
                world.spawnParticle(Particle.FLASH, loc, 1, 0.45, 0.25, 0.45, 0.0, type.flashColor, true);
                world.playSound(loc, Sound.ENTITY_FIREWORK_ROCKET_BLAST, SoundCategory.PLAYERS, 0.9f, 1.25f);
                count++;
            }
        }.runTaskTimer(plugin, 0L, 3L);
    }

    private void spawnFloatingText(Location location, BossDropType type) {
        World world = location.getWorld();
        if (world == null)
            return;

        TextDisplay display = world.spawn(location, TextDisplay.class, td -> {
            td.text(legacy(type.textDisplay));
            td.setBillboard(Display.Billboard.CENTER);
            td.setShadowed(true);
            td.setSeeThrough(true);
            td.setAlignment(TextDisplay.TextAlignment.CENTER);
            td.setLineWidth(240);
            td.setTransformation(new Transformation(
                    new Vector3f(0, 0, 0),
                    new Quaternionf(),
                    new Vector3f(0.5f, 0.5f, 0.5f),
                    new Quaternionf()));
        });

        new BukkitRunnable() {
            int lived = 0;

            @Override
            public void run() {
                if (!display.isValid() || display.isDead()) {
                    cancel();
                    return;
                }

                display.teleport(display.getLocation().add(0, 0.025, 0));
                lived++;
                if (lived >= 60) {
                    display.remove();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void playPickupFeedback(Player player, Location loc, BossDropType type) {
        if (player == null)
            return;
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.7f, 1.45f);
        if (loc != null && loc.getWorld() != null) {
        }
    }

    private BossDropType getBossDropType(ItemStack stack) {
        if (stack == null || stack.getType().isAir())
            return null;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return null;

        String id = meta.getPersistentDataContainer().get(bossDropTypeKey, PersistentDataType.STRING);
        return BossDropType.from(id);
    }

    private boolean isAfkReward(ItemStack stack) {
        if (stack == null || stack.getType().isAir())
            return false;
        ItemMeta meta = stack.getItemMeta();
        return meta != null
                && meta.getPersistentDataContainer().has(afkRewardSourceKey, PersistentDataType.BYTE);
    }

    private String ownerName(String raw) {
        if (raw == null || raw.isBlank())
            return "[이름미정]";
        try {
            return ownerName(UUID.fromString(raw.split(",")[0].trim()));
        } catch (IllegalArgumentException ignored) {
            return "[이름미정]";
        }
    }

    private String ownerName(UUID ownerUuid) {
        if (ownerUuid == null)
            return "[이름미정]";

        try {
            if (plugin.getPlayerInfoManager() != null) {
                String custom = plugin.getPlayerInfoManager().getCustomNickname(ownerUuid);
                if (custom != null && !custom.trim().isEmpty()) {
                    return custom.trim();
                }
            }
        } catch (Exception ignored) {
        }

        OfflinePlayer offline = Bukkit.getOfflinePlayer(ownerUuid);
        String name = offline.getName();
        return name == null || name.isBlank() ? "[이름미정]" : name;
    }

    private Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }

    public enum AfkSpecialReward {
        ENERGY,
        SKILL_TICKET,
        PET_TICKET
    }

    private enum BossDropType {
        QUEST_PAPER("quest_paper", Material.FLOWER_BANNER_PATTERN, "§f§l누군가 잃어버린 의뢰서", "§f§l누군가 잃어버린 의뢰서", Color.WHITE),
        ENERGY("energy", Material.PAPER, "§e에너지⚡", "에너지§e⚡", Color.fromRGB(255, 235, 70)),
        SKILL_TICKET("skill_ticket", Material.BOOK, "§d스킬뽑기권📖", "스킬뽑기권§d📖", Color.fromRGB(210, 130, 255)),
        PET_TICKET("pet_ticket", Material.BONE, "§9펫뽑기권🐤", "펫뽑기권§9🐤", Color.fromRGB(25, 40, 150));

        private final String id;
        private final Material material;
        private final String itemName;
        private final String textDisplay;
        private final Color flashColor;

        BossDropType(String id, Material material, String itemName, String textDisplay, Color flashColor) {
            this.id = id;
            this.material = material;
            this.itemName = itemName;
            this.textDisplay = textDisplay;
            this.flashColor = flashColor;
        }

        private String glowTeamName() {
            return switch (this) {
                case ENERGY -> "rpg_drop_energy";
                case SKILL_TICKET -> "rpg_drop_skill";
                case PET_TICKET -> "rpg_drop_pet";
                case QUEST_PAPER -> "rpg_drop_quest";
            };
        }

        private ChatColor glowColor() {
            return switch (this) {
                case ENERGY -> ChatColor.YELLOW;
                case SKILL_TICKET -> ChatColor.LIGHT_PURPLE;
                case PET_TICKET -> ChatColor.BLUE;
                case QUEST_PAPER -> ChatColor.WHITE;
            };
        }

        private static BossDropType from(String id) {
            if (id == null || id.isBlank())
                return null;
            for (BossDropType type : values()) {
                if (type.id.equals(id))
                    return type;
            }
            return null;
        }
    }
}
