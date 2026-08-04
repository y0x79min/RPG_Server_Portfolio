package org.y0x79min.rPG_Server.pet;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.OwnedDropUtil;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;

import java.util.HashMap;
import java.util.Locale;
import java.util.UUID;

public class PetItemPickupController {

    private static final long PICKUP_TICK_PERIOD = 2L;

    // 펫과 아이템 거리가 이 값 이하가 되면 실제로 인벤에 넣는다.
    private static final double PET_PICKUP_DISTANCE = 0.95;

    // 아이템 끌림 최대 속도.
    private static final double MAX_PULL_SPEED = 0.75;
    private static final double TARGET_Y_OFFSET = 0.85;

    // 평소에는 이 이상 위로 못 튀게 제한
    private static final double NORMAL_MAX_Y_PULL = 0.22;

    // 바닥/블럭에 걸렸을 때만 순간적으로 주는 위쪽 힘
    private static final double STUCK_UPWARD_BOOST = 0.32;

    // 아이템이 거의 안 움직인다고 판단할 속도
    private static final double STUCK_SPEED_THRESHOLD = 0.04;

    private final RPG_Server plugin;
    private final PetSystemManager petManager;
    private final OwnedDropUtil ownedDropUtil;

    private final NamespacedKey rewardKey;
    private final NamespacedKey uuidKey;

    private BukkitTask task;

    public PetItemPickupController(RPG_Server plugin, PetSystemManager petManager) {
        this.plugin = plugin;
        this.petManager = petManager;
        this.ownedDropUtil = new OwnedDropUtil(plugin);

        this.rewardKey = new NamespacedKey(plugin, "mobKillReward");
        this.uuidKey = new NamespacedKey(plugin, "mobKillRewardUuids");
    }

    public void start() {
        stop();

        task = new BukkitRunnable() {
            @Override
            public void run() {
                tickPickup();
            }
        }.runTaskTimer(plugin, 20L, PICKUP_TICK_PERIOD);
    }

    public void stop() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void tickPickup() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player == null || !player.isOnline()) continue;

            UUID playerId = player.getUniqueId();

            String petSkinId = petManager.getSummonedPetId(playerId);
            if (petSkinId == null || petSkinId.isBlank()) continue;

            PetSpeciesDef petDef = petManager.findSpeciesBySkinId(petSkinId);
            if (petDef == null) continue;

            UUID petEntityId = petManager.getSummonedPetEntityId(playerId);
            if (petEntityId == null) continue;

            Entity petEntity = petManager.findEntityByUuid(petEntityId);
            if (!(petEntity instanceof Mob pet)) continue;
            if (!pet.isValid() || pet.isDead()) continue;

            if (!player.getWorld().equals(pet.getWorld())) continue;

            PlayerState st = plugin.getPlayerStateManager().getState(playerId);
            if (st == null) continue;

            int petLevel = Math.max(1, st.getPetLevels().getOrDefault(petDef.id(), 1));
            double range = itemPullRange(petDef.grade(), petLevel);

            pullOwnedItems(player, pet, range);
        }
    }

    private void pullOwnedItems(Player player, Mob pet, double range) {
        World world = player.getWorld();
        Location playerLoc = player.getLocation();

        for (Entity nearby : player.getNearbyEntities(range, range, range)) {
            if (!(nearby instanceof Item item)) continue;
            if (!item.isValid() || item.isDead()) continue;
            if (!item.getWorld().equals(world)) continue;

            // 박스 범위 말고 실제 플레이어 기준 구형 거리로 재검사
            if (item.getLocation().distanceSquared(playerLoc) > range * range) continue;

            if (!isOwnedRewardItem(item, player.getUniqueId())) continue;

            ItemStack originalStack = item.getItemStack();
            if (originalStack == null || originalStack.getType().isAir() || originalStack.getAmount() <= 0) continue;

            boolean treasureChest = plugin.getTreasureEventManager() != null
                    && plugin.getTreasureEventManager().isTreasureChestItem(originalStack);
            boolean dedicatedReward = plugin.getTreasureEventManager() != null
                    && plugin.getTreasureEventManager().isDedicatedRewardItem(originalStack);
            boolean consumableBossDrop = plugin.getBossRewardDropManager() != null
                    && plugin.getBossRewardDropManager().isConsumableSpecialDrop(originalStack);
            boolean treasureSpiderReward = plugin.getVanillaTreasureSpiderManager() != null
                    && plugin.getVanillaTreasureSpiderManager().isTreasureSpiderReward(originalStack);
            boolean biomeSoulReward = plugin.getBiomeSoulManager() != null
                    && plugin.getBiomeSoulManager().isSoulItem(originalStack);

            if (treasureChest) {
                if (!plugin.getTreasureEventManager().canStorePickedChest(player, item)) continue;
            } else if (dedicatedReward) {
                if (!plugin.getTreasureEventManager().canPickupDedicatedReward(player, item)) continue;
            } else if (!consumableBossDrop && !treasureSpiderReward && !biomeSoulReward) {
                // 중요:
                // 소유권 PDC가 붙은 상태로 검사하면 일반 뼈다귀/썩은고기와 안 합쳐질 수 있음.
                // 그래서 소유권 태그 제거본 기준으로 인벤 수납 가능 여부를 검사한다.
                ItemStack cleanStack = removeRewardTags(originalStack);

                // 인벤에 못 들어가는 상태면 아예 끌어오지 않음.
                // 단, 인벤이 꽉 차 있어도 같은 아이템 스택에 합쳐질 공간이 있으면 true.
                if (!canPlayerReceive(player, cleanStack)) continue;
            }

            Location itemLoc = item.getLocation();
            Location petTarget = pet.getLocation().add(0, TARGET_Y_OFFSET, 0);

            double distanceToPet = itemLoc.distance(petTarget);

            if (distanceToPet <= PET_PICKUP_DISTANCE) {
                giveItemToPlayer(player, item);
                continue;
            }

            Vector pull = petTarget.toVector().subtract(itemLoc.toVector());

            if (pull.lengthSquared() < 0.0001) continue;

            double speed = pullSpeed(distanceToPet);
            Vector velocity = pull.normalize().multiply(speed);

// 기본적으로는 Y축을 약하게 제한해서 하늘로 안 날아가게 함
            if (velocity.getY() > NORMAL_MAX_Y_PULL) {
                velocity.setY(NORMAL_MAX_Y_PULL);
            }

// 아이템이 바닥/블럭에 걸려서 거의 못 움직일 때만 순간적으로 위쪽 힘 추가
            if (isItemProbablyStuck(item, velocity)) {
                velocity.setY(Math.max(velocity.getY(), STUCK_UPWARD_BOOST));
            }

            item.setPickupDelay(2);
            item.setVelocity(velocity);
        }
    }
    private boolean isItemProbablyStuck(Item item, Vector nextVelocity) {
        if (item == null || nextVelocity == null) return false;

        Vector current = item.getVelocity();

        // 수평으로 당기려는 힘은 있는데 현재 아이템이 거의 안 움직이면 걸린 걸로 판단
        double currentHorizontalSpeed = Math.sqrt(
                current.getX() * current.getX()
                        + current.getZ() * current.getZ()
        );

        double nextHorizontalSpeed = Math.sqrt(
                nextVelocity.getX() * nextVelocity.getX()
                        + nextVelocity.getZ() * nextVelocity.getZ()
        );

        if (nextHorizontalSpeed < 0.08) {
            return false;
        }

        if (currentHorizontalSpeed > STUCK_SPEED_THRESHOLD) {
            return false;
        }

        // 땅 위에 있거나 아래쪽으로 떨어지는 중이면 턱/블럭에 걸린 상황일 가능성이 높음
        return item.isOnGround() || current.getY() <= 0.01;
    }
    private boolean isOwnedRewardItem(Item item, UUID playerId) {
        if (item == null || playerId == null) return false;

        ItemStack stack = item.getItemStack();
        if (stack == null || stack.getType().isAir()) return false;

        ItemMeta meta = stack.getItemMeta();
        if (meta == null) return false;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();

        Byte reward = pdc.get(rewardKey, PersistentDataType.BYTE);
        if (reward == null || reward != (byte) 1) return false;

        String ownerText = pdc.get(uuidKey, PersistentDataType.STRING);
        if (ownerText == null || ownerText.isBlank()) return false;

        String myUuid = playerId.toString();

        // 현재는 최고 딜러 1명 UUID 문자열.
        // 나중에 혹시 "uuid,uuid" 형태로 바뀌어도 대응.
        for (String part : ownerText.split(",")) {
            if (part.trim().equalsIgnoreCase(myUuid)) {
                return true;
            }
        }

        return false;
    }

    private ItemStack removeRewardTags(ItemStack stack) {
        if (stack == null) return null;

        ItemStack clean = stack.clone();
        ItemMeta meta = clean.getItemMeta();

        if (meta == null) {
            return clean;
        }

        clean.setItemMeta(meta);
        ownedDropUtil.clearOwnerTags(clean);
        if (plugin.getBossRewardDropManager() != null) {
            clean = plugin.getBossRewardDropManager().stripBossDropTags(clean);
        }
        if (plugin.getAfkManager() != null) {
            clean = plugin.getAfkManager().stripRewardTags(clean);
        }
        return clean;
    }

    private boolean canPlayerReceive(Player player, ItemStack stack) {
        if (player == null || stack == null || stack.getType().isAir()) return false;

        ItemStack testStack = removeRewardTags(stack);
        if (testStack == null || testStack.getType().isAir()) return false;

        int amountLeft = testStack.getAmount();

        PlayerInventory inv = player.getInventory();
        ItemStack[] contents = inv.getStorageContents();

        for (ItemStack slot : contents) {
            if (amountLeft <= 0) return true;

            if (slot == null || slot.getType().isAir()) {
                int maxStackSize = Math.min(testStack.getMaxStackSize(), inv.getMaxStackSize());
                amountLeft -= maxStackSize;
                continue;
            }

            // 여기서 testStack은 소유권 PDC 제거본이라
            // 인벤 안의 일반 뼈다귀 4개 같은 것과 정상적으로 합쳐질 수 있음.
            if (!slot.isSimilar(testStack)) continue;

            int max = Math.min(slot.getMaxStackSize(), inv.getMaxStackSize());
            int free = max - slot.getAmount();

            if (free <= 0) continue;

            amountLeft -= free;
        }

        return amountLeft <= 0;
    }

    private void giveItemToPlayer(Player player, Item item) {
        if (player == null || item == null || !item.isValid() || item.isDead()) return;

        if (plugin.getTreasureEventManager() != null
                && plugin.getTreasureEventManager().tryStorePickedChest(player, item)) {
            return;
        }

        if (plugin.getTreasureEventManager() != null
                && plugin.getTreasureEventManager().tryPickupDedicatedReward(player, item)) {
            return;
        }

        ItemStack originalStack = item.getItemStack();
        if (originalStack == null || originalStack.getType().isAir() || originalStack.getAmount() <= 0) return;

        if (plugin.getAfkManager() != null
                && plugin.getAfkManager().tryConsumeRewardItem(player, item)) {
            return;
        }

        if (plugin.getBossRewardDropManager() != null
                && plugin.getBossRewardDropManager().tryConsumeSpecialDrop(player, item)) {
            return;
        }

        if (plugin.getVanillaTreasureSpiderManager() != null
                && plugin.getVanillaTreasureSpiderManager().tryPickupTreasureSpiderReward(player, item)) {
            return;
        }

        if (plugin.getBiomeSoulManager() != null
                && plugin.getBiomeSoulManager().tryPickupSoulDrop(player, item)) {
            return;
        }

        // 실제 지급도 소유권 태그 제거본으로 넣어야
        // 기존 일반 아이템 스택과 합쳐짐.
        ItemStack cleanStack = removeRewardTags(originalStack);

        if (!canPlayerReceive(player, cleanStack)) return;

        HashMap<Integer, ItemStack> leftover = player.getInventory().addItem(cleanStack.clone());

        if (leftover.isEmpty()) {
            item.getWorld().spawnParticle(
                    Particle.HAPPY_VILLAGER,
                    item.getLocation().add(0, 0.25, 0),
                    3,
                    0.12,
                    0.12,
                    0.12,
                    0.01
            );

            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.25f, 1.6f);
            ownedDropUtil.removeOwnerText(item);
            item.remove();
            return;
        }

        // 거의 안 오지만, 인벤 상태가 틱 사이에 바뀌면 남은 것만 바닥에 유지.
        ItemStack remain = leftover.values().iterator().next();

        // 남은 아이템은 다시 소유권 태그가 있는 원본 형태로 유지시키는 게 맞음.
        ItemStack remainOriginal = originalStack.clone();
        remainOriginal.setAmount(remain.getAmount());
        item.setItemStack(remainOriginal);
    }

    private double pullSpeed(double distanceToPet) {
        // 가까울수록 너무 튀지 않고, 멀면 조금 빠르게 당김.
        double speed = 0.22 + (distanceToPet * 0.055);
        return Math.min(speed, MAX_PULL_SPEED);
    }

    public double itemPullRange(PetGrade grade, int petLevel) {
        double min = switch (grade) {
            case C -> 3.0;
            case B -> 5.0;
            case A -> 10.0;
            case S -> 15.0;
            case SS -> 21.0;
        };

        double max = switch (grade) {
            case C -> 4.0;
            case B -> 9.0;
            case A -> 15.0;
            case S -> 20.0;
            case SS -> 30.0;
        };

        int lv = Math.max(1, Math.min(5, petLevel));

        // Lv.1 = 최소 범위, Lv.5 = 최대 범위
        double t = (lv - 1) / 4.0;

        return min + ((max - min) * t);
    }

    public String itemPullRangeText(PetGrade grade, int petLevel) {
        return String.format(Locale.KOREA, "%.1f", itemPullRange(grade, petLevel));
    }
}
