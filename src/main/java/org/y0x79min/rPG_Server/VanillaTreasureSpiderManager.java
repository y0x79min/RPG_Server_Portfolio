package org.y0x79min.rPG_Server;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Spider;
import org.bukkit.entity.minecart.StorageMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.loot.Lootable;
import org.bukkit.loot.LootContext;
import org.bukkit.loot.LootTable;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MobTags;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public final class VanillaTreasureSpiderManager implements Listener {

    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final String LIMIT_MESSAGE = "§c해당 지역 종류의 보물 거미는 오늘은 더이상 발동하지 않습니다.";
    private static final String SPAWN_TITLE = "§6오래된 상자에서 보물을 머금은 거미가 튀어나왔습니다.";
    private static final double OWNER_NEAR_DISTANCE = 24.0;
    private static final long REWARD_LIFETIME_TICKS = 20L * 60L;

    private static final Map<String, ChestGroup> CHEST_GROUPS = Map.ofEntries(
            Map.entry("minecraft:chests/buried_treasure", new ChestGroup("buried_treasure", "지도 보물")),
            Map.entry("minecraft:chests/shipwreck_treasure", new ChestGroup("shipwreck", "난파선")),
            Map.entry("minecraft:chests/desert_pyramid", new ChestGroup("desert_pyramid", "피라미드")),
            Map.entry("minecraft:chests/jungle_temple", new ChestGroup("jungle_temple", "정글 사원")),
            Map.entry("minecraft:chests/simple_dungeon", new ChestGroup("simple_dungeon", "던전")),
            Map.entry("minecraft:chests/abandoned_mineshaft", new ChestGroup("abandoned_mineshaft", "폐광")),
            Map.entry("minecraft:chests/stronghold_library", new ChestGroup("stronghold_library", "스트롱홀드 도서관")),
            Map.entry("minecraft:chests/end_city_treasure", new ChestGroup("end_city", "엔드시티")),
            Map.entry("minecraft:chests/nether_bridge", new ChestGroup("nether_bridge", "네더 요새")),
            Map.entry("minecraft:chests/bastion_treasure", new ChestGroup("bastion", "바스티온")),
            Map.entry("minecraft:chests/ancient_city", new ChestGroup("ancient_city", "고대 도시")),
            Map.entry("minecraft:chests/pillager_outpost", new ChestGroup("pillager_outpost", "약탈자 전초기지")),
            Map.entry("minecraft:chests/ruined_portal", new ChestGroup("ruined_portal", "황폐해진 포탈")),
            Map.entry("minecraft:chests/woodland_mansion", new ChestGroup("woodland_mansion", "숲 대저택")),
            Map.entry("minecraft:chests/underwater_ruin_big", new ChestGroup("underwater_ruin", "해저 폐허")),
            Map.entry("minecraft:chests/underwater_ruin_small", new ChestGroup("underwater_ruin", "해저 폐허")),
            Map.entry("minecraft:chests/igloo_chest", new ChestGroup("igloo", "이글루"))
    );

    private static final List<ChestGroup> CHEST_GROUP_ORDER = List.of(
            new ChestGroup("buried_treasure", "지도 보물"),
            new ChestGroup("shipwreck", "난파선"),
            new ChestGroup("desert_pyramid", "피라미드"),
            new ChestGroup("jungle_temple", "정글 사원"),
            new ChestGroup("simple_dungeon", "던전"),
            new ChestGroup("abandoned_mineshaft", "폐광"),
            new ChestGroup("stronghold_library", "스트롱홀드 도서관"),
            new ChestGroup("end_city", "엔드시티"),
            new ChestGroup("nether_bridge", "네더 요새"),
            new ChestGroup("bastion", "바스티온"),
            new ChestGroup("ancient_city", "고대 도시"),
            new ChestGroup("pillager_outpost", "약탈자 전초기지"),
            new ChestGroup("ruined_portal", "황폐해진 포탈"),
            new ChestGroup("woodland_mansion", "숲 대저택"),
            new ChestGroup("underwater_ruin", "해저 폐허"),
            new ChestGroup("igloo", "이글루")
    );

    private final RPG_Server plugin;
    private final OwnedDropUtil ownedDropUtil;
    private final MobTags mobTags;
    private final NamespacedKey spiderKey;
    private final NamespacedKey spiderGradeKey;
    private final NamespacedKey spiderOwnerKey;
    private final NamespacedKey rewardKey;
    private final NamespacedKey rewardKindKey;
    private final NamespacedKey rewardAmountKey;
    private final NamespacedKey rewardResourceKey;
    private final NamespacedKey naturalChestGoldBagKey;
    private final NamespacedKey naturalChestGoldAmountKey;

    public VanillaTreasureSpiderManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.ownedDropUtil = new OwnedDropUtil(plugin);
        this.mobTags = new MobTags(plugin);
        this.spiderKey = new NamespacedKey(plugin, "treasure_spider_event");
        this.spiderGradeKey = new NamespacedKey(plugin, "treasure_spider_grade");
        this.spiderOwnerKey = new NamespacedKey(plugin, "treasure_spider_owner");
        this.rewardKey = new NamespacedKey(plugin, "treasure_spider_reward");
        this.rewardKindKey = new NamespacedKey(plugin, "treasure_spider_reward_kind");
        this.rewardAmountKey = new NamespacedKey(plugin, "treasure_spider_reward_amount");
        this.rewardResourceKey = new NamespacedKey(plugin, "treasure_spider_reward_resource");
        this.naturalChestGoldBagKey = new NamespacedKey(plugin, "natural_chest_gold_bag");
        this.naturalChestGoldAmountKey = new NamespacedKey(plugin, "natural_chest_gold_amount");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onNaturalChestLootGenerate(LootGenerateEvent event) {
        if (!isNaturalChestLootTable(event.getLootTable()))
            return;

        int occupiedSlots = 0;
        for (ItemStack loot : event.getLoot()) {
            if (loot != null && !loot.getType().isAir() && loot.getAmount() > 0) {
                occupiedSlots++;
            }
        }

        int inventorySize = event.getInventoryHolder() == null
                ? 27
                : event.getInventoryHolder().getInventory().getSize();
        String lootPath = event.getLootTable().getKey().getKey();
        boolean villageChest = lootPath.startsWith("chests/village/");
        boolean buriedTreasure = lootPath.equals("chests/buried_treasure");
        int bagLimit = villageChest ? 1 : 3;
        int maxBagCount = Math.min(bagLimit, Math.max(0, inventorySize - occupiedSlots));
        if (maxBagCount <= 0)
            return;
        int minBagCount = buriedTreasure ? 1 : 0;
        int bagCount = ThreadLocalRandom.current().nextInt(minBagCount, maxBagCount + 1);
        if (bagCount <= 0)
            return;

        Location location = event.getLootContext().getLocation();
        int level = Math.max(1, plugin.getMobSpawner().getLocationToLevel(location));
        long minGold = 100L + level;
        long maxGold = 100L + level * 10L;

        for (int i = 0; i < bagCount; i++) {
            long gold = ThreadLocalRandom.current().nextLong(minGold, maxGold + 1L);
            if (buriedTreasure) {
                gold *= 3L;
            }
            event.getLoot().add(createNaturalChestGoldBag(gold));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChestOpen(PlayerInteractEvent event) {
        if (event.getHand() != EquipmentSlot.HAND)
            return;
        if (event.getAction() != Action.RIGHT_CLICK_BLOCK)
            return;

        Block block = event.getClickedBlock();
        if (block == null || block.getType() != Material.CHEST)
            return;

        ChestGroup group = chestGroup(block);
        if (group == null)
            return;

        Player player = event.getPlayer();
        if (!tryClaim(player, group))
            return;

        event.setCancelled(true);
        materializeAndClearLootTable(block, player);
        announceAndSpawn(player, block.getLocation().clone().add(0.5, 1.05, 0.5), group);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onChestBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (block.getType() != Material.CHEST)
            return;

        ChestGroup group = chestGroup(block);
        if (group == null)
            return;

        Player player = event.getPlayer();
        if (!tryClaim(player, group))
            return;

        materializeAndClearLootTable(block, player);
        announceAndSpawn(player, block.getLocation().clone().add(0.5, 1.05, 0.5), group);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onStorageMinecartOpen(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND)
            return;
        if (!(event.getRightClicked() instanceof StorageMinecart minecart))
            return;

        ChestGroup group = chestGroup(minecart);
        if (group == null)
            return;

        Player player = event.getPlayer();
        if (!tryClaim(player, group))
            return;

        event.setCancelled(true);
        materializeAndClearLootTable(minecart, player);
        announceAndSpawn(player, minecart.getLocation().clone().add(0.0, 0.75, 0.0), group);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onTreasureSpiderDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        if (!pdc.has(spiderKey, PersistentDataType.BYTE))
            return;

        event.getDrops().clear();
        event.setDroppedExp(0);

        SpiderGrade grade = SpiderGrade.from(pdc.get(spiderGradeKey, PersistentDataType.STRING));
        UUID ownerUuid = parseUuid(pdc.get(spiderOwnerKey, PersistentDataType.STRING));
        if (grade == null || ownerUuid == null)
            return;

        Player killer = entity.getKiller();
        Player owner = Bukkit.getPlayer(ownerUuid);
        boolean rewardShow = killer != null
                && killer.getUniqueId().equals(ownerUuid)
                && owner != null
                && owner.isOnline()
                && sameWorldNear(owner, entity.getLocation(), OWNER_NEAR_DISTANCE);

        List<RewardDrop> rewards = rollRewards(grade);
        AchievementManager achievements = plugin.getPlayerStateManager().getAchievementManager();
        if (achievements != null) {
            int score = switch (grade) {
                case NORMAL -> 1;
                case RARE -> 2;
                case UNIQUE -> 5;
            };
            achievements.addProgressByKey(ownerUuid, AchievementManager.PROGRESS_TREASURE_SCORE, score);
            boolean ticketWin = rewards.stream().anyMatch(reward ->
                    reward.kind() == RewardKind.SKILL_TICKET || reward.kind() == RewardKind.PET_TICKET);
            if (ticketWin) {
                // 보상 개수와 관계없이 보물거미 한 마리의 당첨 결과는 1회로 계산한다.
                achievements.addProgressByKey(ownerUuid, AchievementManager.PROGRESS_LUCKY_TICKET_WIN, 1);
            }
        }
        if (rewardShow) {
            launchRewardShow(entity.getLocation(), owner, ownerUuid, rewards);
        } else {
            dropPlainRewards(entity.getLocation(), ownerUuid, rewards);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onRewardPickup(EntityPickupItemEvent event) {
        Item item = event.getItem();
        if (!isTreasureSpiderReward(item.getItemStack()))
            return;

        if (!(event.getEntity() instanceof Player player)) {
            event.setCancelled(true);
            return;
        }

        event.setCancelled(true);
        tryPickupTreasureSpiderReward(player, item);
    }

    public boolean isTreasureSpider(LivingEntity entity) {
        return entity != null && entity.getPersistentDataContainer().has(spiderKey, PersistentDataType.BYTE);
    }

    private boolean tryClaim(Player player, ChestGroup group) {
        String today = LocalDate.now(KST).toString();
        boolean claimed = plugin.getDatabaseManager().treasureSpiders()
                .tryClaimToday(player.getUniqueId(), group.id(), today, dailyLimit(player));
        if (!claimed) {
            player.sendMessage(LIMIT_MESSAGE);
        }
        return claimed;
    }

    public int dailyLimit(Player player) {
        PlayerState state = plugin.getPlayerStateManager() == null || player == null
                ? null
                : plugin.getPlayerStateManager().getState(player.getUniqueId());
        return state != null && state.getTreasurePassExpireAt() > System.currentTimeMillis() ? 2 : 1;
    }

    public List<TreasureSpiderRecord> todayRecords(Player player) {
        int limit = dailyLimit(player);
        Map<String, Integer> counts = plugin.getDatabaseManager().treasureSpiders()
                .getClaimCounts(player.getUniqueId(), LocalDate.now(KST).toString());
        List<TreasureSpiderRecord> records = new ArrayList<>();
        for (ChestGroup group : CHEST_GROUP_ORDER) {
            records.add(new TreasureSpiderRecord(
                    group.id(),
                    group.displayName(),
                    Math.min(limit, counts.getOrDefault(group.id(), 0)),
                    limit));
        }
        return records;
    }

    private ChestGroup chestGroup(Block block) {
        BlockState state = block.getState();
        if (!(state instanceof Lootable lootable))
            return null;
        return chestGroup(lootable);
    }

    private ChestGroup chestGroup(Lootable lootable) {
        if (!lootable.hasLootTable() || lootable.getLootTable() == null)
            return null;
        return CHEST_GROUPS.get(lootable.getLootTable().getKey().toString());
    }

    private void materializeAndClearLootTable(Block block, Player player) {
        BlockState state = block.getState();
        if (!(state instanceof Lootable lootable))
            return;
        LootTable table = lootable.getLootTable();
        if (table != null && state instanceof Chest chest) {
            long seed = lootable.getSeed();
            Random random = new Random(seed == 0L ? ThreadLocalRandom.current().nextLong() : seed);
            LootContext context = new LootContext.Builder(block.getLocation().clone().add(0.5, 0.5, 0.5))
                    .luck(0.0f)
                    .killer(player)
                    .build();
            table.fillInventory(chest.getSnapshotInventory(), random, context);
        }
        lootable.setLootTable(null);
        lootable.setSeed(0L);
        state.update(true, false);
    }

    private void materializeAndClearLootTable(StorageMinecart minecart, Player player) {
        LootTable table = minecart.getLootTable();
        if (table != null) {
            long seed = minecart.getSeed();
            Random random = new Random(seed == 0L ? ThreadLocalRandom.current().nextLong() : seed);
            LootContext context = new LootContext.Builder(minecart.getLocation())
                    .luck(0.0f)
                    .killer(player)
                    .build();
            table.fillInventory(minecart.getInventory(), random, context);
        }
        minecart.setLootTable(null);
        minecart.setSeed(0L);
    }

    private void announceAndSpawn(Player player, Location origin, ChestGroup group) {
        if (player == null || !player.isOnline())
            return;

        player.sendTitle("", SPAWN_TITLE, 5, 45, 10);
        player.playSound(player.getLocation(), Sound.BLOCK_CHEST_LOCKED, SoundCategory.PLAYERS, 0.8f, 0.75f);

        for (int i = 0; i < 5; i++) {
            spawnTreasureSpider(player, origin.clone(), group);
        }
    }

    private void spawnTreasureSpider(Player owner, Location location, ChestGroup group) {
        World world = location.getWorld();
        if (world == null)
            return;

        SpiderGrade grade = rollGrade(owner, group);
        Entity entity = world.spawnEntity(location, EntityType.SPIDER, CreatureSpawnEvent.SpawnReason.CUSTOM);
        if (!(entity instanceof Spider spider)) {
            entity.remove();
            return;
        }

        int level = plugin.getMobSpawner().getLocationToLevel(location);
        MonsterInstance inst = plugin.getMobSpawner().setupMonster(spider, level, false);
        if (inst != null && inst.getStats() != null) {
            inst.getStats().setAttack(1.0);
        }

        PersistentDataContainer pdc = spider.getPersistentDataContainer();
        pdc.set(spiderKey, PersistentDataType.BYTE, (byte) 1);
        pdc.set(spiderGradeKey, PersistentDataType.STRING, grade.name());
        pdc.set(spiderOwnerKey, PersistentDataType.STRING, owner.getUniqueId().toString());
        mobTags.setAttack(spider, 1.0);

        AttributeInstance attack = spider.getAttribute(Attribute.ATTACK_DAMAGE);
        if (attack != null) {
            attack.setBaseValue(1.0);
        }
        AttributeInstance scale = spider.getAttribute(Attribute.SCALE);
        if (scale != null) {
            scale.setBaseValue(0.3);
        }

        spider.setGlowing(true);
        applyGlowTeam(spider, grade);
        spider.setAI(true);
        spider.setAware(true);
        spider.setTarget(owner);
        keepTargetingOwner(spider, owner);
        spider.setVelocity(randomSpiderBurstVelocity());
        world.spawnParticle(Particle.POOF, spider.getLocation().add(0, 0.2, 0), 20, 0.25, 0.15, 0.25, 0.03);
        world.playSound(spider.getLocation(), Sound.ENTITY_SPIDER_AMBIENT, SoundCategory.HOSTILE, 0.9f, 1.35f);
    }

    private void keepTargetingOwner(Spider spider, Player owner) {
        UUID ownerUuid = owner.getUniqueId();
        new BukkitRunnable() {
            private int ticks = 0;

            @Override
            public void run() {
                if (ticks++ > 20 * 60 || !spider.isValid() || spider.isDead() || !owner.isOnline()) {
                    cancel();
                    return;
                }
                if (spider.getWorld() != owner.getWorld()) {
                    cancel();
                    return;
                }

                spider.setAI(true);
                spider.setAware(true);
                if (spider.getTarget() == null || !ownerUuid.equals(spider.getTarget().getUniqueId())) {
                    spider.setTarget(owner);
                }
            }
        }.runTaskTimer(plugin, 0L, 10L);
    }

    private Vector randomSpiderBurstVelocity() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        double angle = random.nextDouble(Math.PI * 2.0);
        double horizontal = random.nextDouble(0.35, 0.75);
        double vertical = random.nextDouble(0.28, 0.62);
        return new Vector(Math.cos(angle) * horizontal, vertical, Math.sin(angle) * horizontal);
    }

    private SpiderGrade rollGrade(Player owner, ChestGroup group) {
        PlayerState state = owner == null ? null
                : plugin.getPlayerStateManager().getState(owner.getUniqueId());
        if (group != null && "buried_treasure".equals(group.id())) {
            return LuckUtil.rollPercent(state, 30.0) ? SpiderGrade.UNIQUE : SpiderGrade.RARE;
        }

        if (LuckUtil.rollPercent(state, 0.5))
            return SpiderGrade.UNIQUE;

        // 유니크 미당첨 시 기존 노말:레어 비율(80:19.5)로 다시 추첨한다.
        double roll = ThreadLocalRandom.current().nextDouble(99.5);
        if (roll < 80.0)
            return SpiderGrade.NORMAL;
        return SpiderGrade.RARE;
    }

    private List<RewardDrop> rollRewards(SpiderGrade grade) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return switch (grade) {
            case NORMAL -> switch (random.nextInt(3)) {
                case 0 -> List.of(RewardDrop.money(10, 5));
                case 1 -> List.of(RewardDrop.money(10, 10));
                default -> List.of(RewardDrop.money(50, 10));
            };
            case RARE -> {
                double roll = random.nextDouble(100.0);
                if (roll < 47.0)
                    yield List.of(RewardDrop.money(150, 10));
                if (roll < 50.0)
                    yield List.of(RewardDrop.experienceElixir(30));
                EnhanceInfo.Res resource = DedicatedEnhanceResource.ORDER.get(random.nextInt(DedicatedEnhanceResource.ORDER.size()));
                int count = roll < 50.0 + (50.0 / 3.0) ? 3
                        : roll < 50.0 + (100.0 / 3.0) ? 6 : 10;
                yield List.of(RewardDrop.resource(resource, 3, count));
            }
            case UNIQUE -> {
                double roll = random.nextDouble(100.0);
                if (roll < 25.0 / 3.0)
                    yield List.of(RewardDrop.ability(3, 5));
                if (roll < 50.0 / 3.0)
                    yield List.of(RewardDrop.ability(4, 7));
                if (roll < 25.0)
                    yield List.of(RewardDrop.ability(5, 10));
                if (roll < 37.5)
                    yield List.of(RewardDrop.skillTicket(1));
                if (roll < 47.5)
                    yield List.of(RewardDrop.skillTicket(2));
                if (roll < 49.0)
                    yield List.of(RewardDrop.skillTicket(3));
                if (roll < 61.5)
                    yield List.of(RewardDrop.petTicket(1));
                if (roll < 71.5)
                    yield List.of(RewardDrop.petTicket(2));
                if (roll < 73.0)
                    yield List.of(RewardDrop.petTicket(3));
                if (roll < 85.5)
                    yield List.of(RewardDrop.energy(2));
                if (roll < 95.5)
                    yield List.of(RewardDrop.energy(3));
                if (roll < 98.0)
                    yield List.of(RewardDrop.energy(5));
                yield List.of(RewardDrop.experienceElixir(100));
            }
        };
    }

    private void launchRewardShow(Location origin, Player owner, UUID ownerUuid, List<RewardDrop> rewards) {
        spawnStageOneFirework(origin);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            List<Item> items = dropRewardItems(origin, ownerUuid, rewards, true);
            for (Item item : items) {
                startHoming(owner, item);
            }
        }, 6L);
    }

    private void dropPlainRewards(Location origin, UUID ownerUuid, List<RewardDrop> rewards) {
        dropRewardItems(origin, ownerUuid, rewards, false);
    }

    private List<Item> dropRewardItems(Location origin, UUID ownerUuid, List<RewardDrop> rewards, boolean fountain) {
        List<Item> out = new ArrayList<>();
        World world = origin.getWorld();
        if (world == null)
            return out;

        Location center = origin.clone().add(0, 0.35, 0);
        for (RewardDrop reward : rewards) {
            for (int i = 0; i < reward.count(); i++) {
                ItemStack stack = rewardItem(reward);
                Item item = world.dropItem(center, stack);
                item.setPickupDelay(fountain ? Integer.MAX_VALUE : 10);
                item.setGlowing(true);
                item.setInvulnerable(true);
                ownedDropUtil.applyOwner(item, ownerUuid, 0);
                if (fountain) {
                    item.setVelocity(new Vector(
                            ThreadLocalRandom.current().nextDouble(-0.42, 0.42),
                            ThreadLocalRandom.current().nextDouble(0.55, 0.95),
                            ThreadLocalRandom.current().nextDouble(-0.42, 0.42)));
                }
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    if (item.isValid() && !item.isDead()) {
                        ownedDropUtil.removeOwnerText(item);
                        item.remove();
                    }
                }, REWARD_LIFETIME_TICKS);
                out.add(item);
            }
        }
        return out;
    }

    private ItemStack rewardItem(RewardDrop reward) {
        ItemStack stack = switch (reward.kind()) {
            case MONEY -> new ItemStack(Material.YELLOW_BUNDLE);
            case RESOURCE -> new ItemStack(DedicatedEnhanceResource.material(reward.resource()));
            case ABILITY -> new ItemStack(Material.NETHER_STAR);
            case SKILL_TICKET -> new ItemStack(Material.BOOK);
            case PET_TICKET -> new ItemStack(Material.BONE);
            case ENERGY -> new ItemStack(Material.END_CRYSTAL);
            case EXPERIENCE_ELIXIR -> new ItemStack(Material.EXPERIENCE_BOTTLE);
        };

        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return stack;

        meta.displayName(reward.displayName().decoration(TextDecoration.ITALIC, false));
        String rewardLore = reward.kind() == RewardKind.EXPERIENCE_ELIXIR
                ? "획득 시 경험의 비약 아이템으로 지급됩니다."
                : "획득 시 즉시 계정 보상으로 적용됩니다.";
        meta.lore(List.of(Component.text(rewardLore, NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false)));
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(rewardKey, PersistentDataType.BYTE, (byte) 1);
        pdc.set(rewardKindKey, PersistentDataType.STRING, reward.kind().name());
        pdc.set(rewardAmountKey, PersistentDataType.INTEGER, reward.unitAmount());
        if (reward.resource() != null) {
            pdc.set(rewardResourceKey, PersistentDataType.STRING, reward.resource().name());
        }
        stack.setItemMeta(meta);
        return stack;
    }

    private boolean isNaturalChestLootTable(LootTable lootTable) {
        if (lootTable == null || !NamespacedKey.MINECRAFT.equals(lootTable.getKey().getNamespace()))
            return false;

        String path = lootTable.getKey().getKey();
        if (!path.startsWith("chests/"))
            return false;

        String chestPath = path.substring("chests/".length());
        if (chestPath.equals("spawn_bonus_chest") || chestPath.equals("jungle_temple_dispenser"))
            return false;

        // 시련의 회당 복도 전리품은 장식된 도자기, reward 계열은 금고/불길한 금고다.
        return !chestPath.equals("trial_chambers/corridor")
                && !chestPath.startsWith("trial_chambers/reward");
    }

    private ItemStack createNaturalChestGoldBag(long gold) {
        ItemStack stack = new ItemStack(Material.YELLOW_BUNDLE);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return stack;

        meta.displayName(Component.text(formatComma(gold), NamedTextColor.WHITE)
                .append(Component.text("💰", NamedTextColor.YELLOW))
                .decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("인벤토리에 들어왔다면 버렸다 주으세요.", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false)));
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(naturalChestGoldBagKey, PersistentDataType.BYTE, (byte) 1);
        pdc.set(naturalChestGoldAmountKey, PersistentDataType.LONG, gold);
        stack.setItemMeta(meta);
        return stack;
    }

    public boolean isNaturalChestGoldBag(ItemStack stack) {
        if (stack == null || stack.getType() != Material.YELLOW_BUNDLE)
            return false;
        ItemMeta meta = stack.getItemMeta();
        return meta != null
                && meta.getPersistentDataContainer().has(naturalChestGoldBagKey, PersistentDataType.BYTE);
    }

    public boolean tryConsumeNaturalChestGoldBag(Player player, ItemStack stack) {
        if (player == null || !isNaturalChestGoldBag(stack) || plugin.getPlayerInfoManager() == null)
            return false;

        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return false;
        long unitGold = meta.getPersistentDataContainer()
                .getOrDefault(naturalChestGoldAmountKey, PersistentDataType.LONG, 0L);
        if (unitGold <= 0L)
            return false;

        long amount;
        try {
            amount = Math.multiplyExact(unitGold, Math.max(1, stack.getAmount()));
        } catch (ArithmeticException ignored) {
            return false;
        }

        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        long before = pim.getMoney(player);
        if (!pim.addMoney(player, amount))
            return false;
        long after = pim.getMoney(player);

        player.sendMessage(naturalChestGoldMessage(amount, before, after));
        player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING,
                SoundCategory.PLAYERS, 0.8f, 1.5f);
        return true;
    }

    private Component naturalChestGoldMessage(long amount, long before, long after) {
        Component icon = Component.text("💰", NamedTextColor.YELLOW).decoration(TextDecoration.BOLD, false);
        return Component.text("[", NamedTextColor.WHITE)
                .append(Component.text("보물상자", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                .append(Component.text("골드 ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text(formatComma(amount), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(icon)
                .append(Component.text("를 획득했습니다. ", NamedTextColor.WHITE)
                        .decoration(TextDecoration.BOLD, false))
                .append(Component.text("(보유량: ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(before), NamedTextColor.WHITE))
                .append(icon)
                .append(Component.text(" → ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(after), NamedTextColor.WHITE))
                .append(icon)
                .append(Component.text(")", NamedTextColor.GRAY));
    }

    private void startHoming(Player owner, Item item) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (owner == null || !owner.isOnline() || item == null || !item.isValid() || item.isDead())
                return;
            item.setPickupDelay(0);
            new BukkitRunnable() {
                private int ticks = 0;

                @Override
                public void run() {
                    if (++ticks > 60 || !owner.isOnline() || !item.isValid() || item.isDead()) {
                        cancel();
                        return;
                    }
                    if (item.getWorld() != owner.getWorld()) {
                        cancel();
                        return;
                    }

                    Location target = owner.getLocation().clone().add(0, 1.0, 0);
                    double distance = item.getLocation().distance(target);
                    if (distance <= 1.2) {
                        tryPickupTreasureSpiderReward(owner, item);
                        cancel();
                        return;
                    }

                    Vector velocity = target.toVector().subtract(item.getLocation().toVector());
                    if (velocity.lengthSquared() > 0) {
                        item.setVelocity(velocity.normalize().multiply(Math.min(1.15, 0.25 + distance * 0.18)));
                    }
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }, 20L);
    }

    public boolean tryPickupTreasureSpiderReward(Player player, Item item) {
        if (player == null || item == null || !item.isValid() || item.isDead())
            return false;
        if (!ownedDropUtil.canPickup(player, item, false))
            return false;

        RewardDrop reward = rewardFromItem(item.getItemStack());
        if (reward == null)
            return false;

        if (!applyReward(player, reward))
            return false;

        ownedDropUtil.clearOwnerTags(item);
        item.remove();
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, SoundCategory.PLAYERS, 0.75f, 1.45f);
        return true;
    }

    private boolean applyReward(Player player, RewardDrop reward) {
        PlayerInfoManager pim = plugin.getPlayerInfoManager();
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null && plugin.getPlayerStateManager() != null) {
            state = plugin.getPlayerStateManager().getYmlManager().loadOrCreate(player);
        }
        if (pim == null || state == null)
            return false;

        int amount = reward.unitAmount();
        switch (reward.kind()) {
            case MONEY -> {
                long before = pim.getMoney(player);
                if (!pim.addMoney(player, amount))
                    return false;
                long after = pim.getMoney(player);
                player.sendMessage(towerRewardMessage("골드", Component.text("💰", NamedTextColor.YELLOW), amount, before, after, ""));
            }
            case RESOURCE -> {
                int before = DedicatedEnhanceResource.get(state, reward.resource());
                if (!pim.addDedicatedEnhanceResource(player, reward.resource(), amount))
                    return false;
                int after = DedicatedEnhanceResource.get(state, reward.resource());
                player.sendMessage(towerResourceMessage(reward.resource(), amount, before, after));
            }
            case ABILITY -> {
                long before = state.getAbilityPoints();
                if (!pim.addAbilityPoints(player, amount))
                    return false;
                long after = state.getAbilityPoints();
                player.sendMessage(towerRewardMessage("어빌리티 포인트", Component.text("🥇", NamedTextColor.DARK_AQUA), amount, before, after, "개"));
            }
            case SKILL_TICKET -> {
                long before = state.getSkillDrawTickets();
                if (!pim.addSkillDrawTickets(player, amount))
                    return false;
                long after = state.getSkillDrawTickets();
                player.sendMessage(towerRewardMessage("스킬뽑기권", Component.text("📖", NamedTextColor.LIGHT_PURPLE), amount, before, after, "개"));
            }
            case PET_TICKET -> {
                long before = state.getPetDrawTickets();
                if (!pim.addPetDrawTickets(player, amount))
                    return false;
                long after = state.getPetDrawTickets();
                player.sendMessage(towerRewardMessage("펫뽑기권", Component.text("🐤", NamedTextColor.BLUE), amount, before, after, "개"));
            }
            case ENERGY -> {
                long before = state.getEnergyPoints();
                if (!pim.addEnergyPoints(player, amount))
                    return false;
                long after = state.getEnergyPoints();
                player.sendMessage(towerRewardMessage("에너지", Component.text("⚡", NamedTextColor.GOLD), amount, before, after, "개"));
            }
            case EXPERIENCE_ELIXIR -> {
                BuffManager buffManager = plugin.getPlayerStateManager().getBuffManager();
                if (buffManager == null || !buffManager.giveExperienceElixir(
                        player.getUniqueId(), amount, 10, 1))
                    return false;
                player.sendMessage(Component.text("[", NamedTextColor.WHITE)
                        .append(Component.text("보물거미", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .append(Component.text("] ", NamedTextColor.WHITE))
                        .append(experienceBottleSprite())
                        .append(Component.text(" 경험의 비약 " + amount + "% (10분) x1개를 획득했습니다.",
                                NamedTextColor.AQUA).decorate(TextDecoration.BOLD)));
            }
        }
        return true;
    }

    private RewardDrop rewardFromItem(ItemStack stack) {
        if (stack == null || stack.getType().isAir())
            return null;
        ItemMeta meta = stack.getItemMeta();
        if (meta == null)
            return null;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        if (!pdc.has(rewardKey, PersistentDataType.BYTE))
            return null;
        RewardKind kind;
        try {
            kind = RewardKind.valueOf(pdc.get(rewardKindKey, PersistentDataType.STRING));
        } catch (Exception ignored) {
            return null;
        }
        int amount = Math.max(1, pdc.getOrDefault(rewardAmountKey, PersistentDataType.INTEGER, 1));
        EnhanceInfo.Res resource = null;
        String resourceText = pdc.get(rewardResourceKey, PersistentDataType.STRING);
        if (resourceText != null) {
            try {
                resource = EnhanceInfo.Res.valueOf(resourceText);
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
        return new RewardDrop(kind, resource, amount, 1);
    }

    public boolean isTreasureSpiderReward(ItemStack stack) {
        if (stack == null || stack.getType().isAir())
            return false;
        ItemMeta meta = stack.getItemMeta();
        return meta != null && meta.getPersistentDataContainer().has(rewardKey, PersistentDataType.BYTE);
    }

    private void spawnStageOneFirework(Location location) {
        World world = location.getWorld();
        if (world == null)
            return;
        Firework firework = world.spawn(location.clone().add(0, 0.5, 0), Firework.class, fw -> {
            FireworkMeta meta = fw.getFireworkMeta();
            meta.clearEffects();
            meta.addEffect(FireworkEffect.builder()
                    .withColor(Color.WHITE)
                    .with(FireworkEffect.Type.BURST)
                    .flicker(true)
                    .trail(true)
                    .build());
            meta.setPower(0);
            fw.setFireworkMeta(meta);
            fw.setVelocity(new Vector(0, 0.75, 0));
        });
        Bukkit.getScheduler().runTaskLater(plugin, firework::detonate, 2L);
    }

    private void applyGlowTeam(Entity entity, SpiderGrade grade) {
        if (Bukkit.getScoreboardManager() == null)
            return;
        String entry = entity.getUniqueId().toString();
        List<Scoreboard> boards = new ArrayList<>();
        boards.add(Bukkit.getScoreboardManager().getMainScoreboard());
        for (Player player : Bukkit.getOnlinePlayers()) {
            boards.add(player.getScoreboard());
        }
        for (Scoreboard board : boards) {
            Team team = board.getTeam(grade.teamName());
            if (team == null) {
                team = board.registerNewTeam(grade.teamName());
                team.setColor(grade.color());
                team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
            }
            team.addEntry(entry);
        }
    }

    public void refreshGlowFor(Player viewer) {
        if (viewer == null)
            return;
        Scoreboard scoreboard = viewer.getScoreboard();
        if (scoreboard == null)
            return;

        for (World world : Bukkit.getWorlds()) {
            for (Spider spider : world.getEntitiesByClass(Spider.class)) {
                PersistentDataContainer pdc = spider.getPersistentDataContainer();
                if (!pdc.has(spiderKey, PersistentDataType.BYTE))
                    continue;
                SpiderGrade grade = SpiderGrade.from(pdc.get(spiderGradeKey, PersistentDataType.STRING));
                if (grade == null)
                    continue;

                String entry = spider.getUniqueId().toString();
                removeEntryFromSpiderTeams(scoreboard, entry);
                Team team = getOrCreateGlowTeam(scoreboard, grade);
                team.addEntry(entry);
                spider.setGlowing(true);
            }
        }
    }

    private Team getOrCreateGlowTeam(Scoreboard scoreboard, SpiderGrade grade) {
        Team team = scoreboard.getTeam(grade.teamName());
        if (team == null) {
            team = scoreboard.registerNewTeam(grade.teamName());
        }
        team.setColor(grade.color());
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
        return team;
    }

    private void removeEntryFromSpiderTeams(Scoreboard scoreboard, String entry) {
        for (SpiderGrade grade : SpiderGrade.values()) {
            Team team = scoreboard.getTeam(grade.teamName());
            if (team != null && team.hasEntry(entry)) {
                team.removeEntry(entry);
            }
        }
    }

    private boolean sameWorldNear(Player player, Location location, double maxDistance) {
        return player.getWorld() == location.getWorld()
                && player.getLocation().distanceSquared(location) <= maxDistance * maxDistance;
    }

    private UUID parseUuid(String raw) {
        if (raw == null || raw.isBlank())
            return null;
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private Component towerPrefix() {
        return Component.text("[", NamedTextColor.WHITE)
                .append(Component.text("보물거미", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                .append(Component.text("] ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false));
    }

    private Component towerRewardMessage(String label, Component icon, long amount, long before, long after, String unit) {
        return towerPrefix()
                .append(Component.text(label + " ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text(formatComma(amount), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(icon.decoration(TextDecoration.BOLD, false))
                .append(Component.text(unit + "를 받았습니다. ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                .append(Component.text("(보유량: ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(before), NamedTextColor.WHITE))
                .append(icon.decoration(TextDecoration.BOLD, false))
                .append(Component.text(" → ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(after), NamedTextColor.WHITE))
                .append(icon.decoration(TextDecoration.BOLD, false))
                .append(Component.text(")", NamedTextColor.GRAY));
    }

    private Component towerResourceMessage(EnhanceInfo.Res res, int amount, int before, int after) {
        Component sprite = DedicatedEnhanceResource.sprite(res).decoration(TextDecoration.BOLD, false);
        return towerPrefix()
                .append(Component.text("강화 전용 자원 ", NamedTextColor.WHITE).decorate(TextDecoration.BOLD))
                .append(Component.text("(", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                .append(sprite)
                .append(Component.text(") ", NamedTextColor.GRAY).decoration(TextDecoration.BOLD, false))
                .append(Component.text(formatComma(amount), NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .append(Component.text("개를 받았습니다. ", NamedTextColor.WHITE).decoration(TextDecoration.BOLD, false))
                .append(Component.text("(보유량: ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(before), NamedTextColor.WHITE))
                .append(sprite)
                .append(Component.text(" → ", NamedTextColor.GRAY))
                .append(Component.text(formatComma(after), NamedTextColor.WHITE))
                .append(sprite)
                .append(Component.text(")", NamedTextColor.GRAY));
    }

    private Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text == null ? "" : text);
    }

    private String formatComma(long value) {
        return String.format(Locale.KOREA, "%,d", value);
    }

    public NamespacedKey spiderKey() {
        return spiderKey;
    }

    private record ChestGroup(String id, String displayName) {
    }

    public record TreasureSpiderRecord(String id, String displayName, int claimed, int limit) {
    }

    private enum SpiderGrade {
        NORMAL(ChatColor.WHITE),
        RARE(ChatColor.AQUA),
        UNIQUE(ChatColor.RED);

        private final ChatColor color;

        SpiderGrade(ChatColor color) {
            this.color = color;
        }

        private String teamName() {
            return "tspider_" + name().toLowerCase(Locale.ROOT);
        }

        private ChatColor color() {
            return color;
        }

        private static SpiderGrade from(String raw) {
            if (raw == null || raw.isBlank())
                return null;
            try {
                return valueOf(raw);
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
    }

    private enum RewardKind {
        MONEY,
        RESOURCE,
        ABILITY,
        SKILL_TICKET,
        PET_TICKET,
        ENERGY,
        EXPERIENCE_ELIXIR
    }

    private record RewardDrop(RewardKind kind, EnhanceInfo.Res resource, int unitAmount, int count) {
        private static RewardDrop money(int unitAmount, int count) {
            return new RewardDrop(RewardKind.MONEY, null, unitAmount, count);
        }

        private static RewardDrop resource(EnhanceInfo.Res resource, int unitAmount, int count) {
            return new RewardDrop(RewardKind.RESOURCE, resource, unitAmount, count);
        }

        private static RewardDrop ability(int unitAmount, int count) {
            return new RewardDrop(RewardKind.ABILITY, null, unitAmount, count);
        }

        private static RewardDrop skillTicket(int count) {
            return new RewardDrop(RewardKind.SKILL_TICKET, null, 1, count);
        }

        private static RewardDrop petTicket(int count) {
            return new RewardDrop(RewardKind.PET_TICKET, null, 1, count);
        }

        private static RewardDrop energy(int count) {
            return new RewardDrop(RewardKind.ENERGY, null, 1, count);
        }

        private static RewardDrop experienceElixir(int percent) {
            return new RewardDrop(RewardKind.EXPERIENCE_ELIXIR, null, percent, 1);
        }

        private Component displayName() {
            return switch (kind) {
                case MONEY -> Component.text("골드 " + unitAmount + "💰", NamedTextColor.YELLOW);
                case RESOURCE -> Component.text("강화 전용 " + DedicatedEnhanceResource.displayName(resource) + " x" + unitAmount, NamedTextColor.AQUA);
                case ABILITY -> Component.text("어빌리티 포인트 x" + unitAmount, NamedTextColor.DARK_AQUA);
                case SKILL_TICKET -> Component.text("스킬 뽑기권", NamedTextColor.LIGHT_PURPLE);
                case PET_TICKET -> Component.text("펫 뽑기권", NamedTextColor.BLUE);
                case ENERGY -> Component.text("에너지 x" + unitAmount, NamedTextColor.GOLD);
                case EXPERIENCE_ELIXIR -> experienceBottleSprite()
                        .append(Component.text(" 경험의 비약 " + unitAmount + "% (10분)", NamedTextColor.AQUA));
            };
        }
    }

    private static Component experienceBottleSprite() {
        return Component.object(ObjectContents.sprite(
                Key.key("minecraft", "items"),
                Key.key("minecraft", "item/experience_bottle"))).color(NamedTextColor.WHITE);
    }
}
