package org.y0x79min.rPG_Server;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.TropicalFishBucketMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

import java.text.DecimalFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class FishingSystemManager implements Listener {
    public enum FishingRankTier {
        D, C, B, A, S
    }

    private static final UUID FISH_SHOP_NPC_UUID = UUID.fromString("acb10ba0-68d1-27a6-bf89-08f0473b1512");
    private static final String TAG_FISHING_REWARD = "fishing_reward";
    public static final int MAX_FISHING_SKILL_LEVEL = 10;

    private final JavaPlugin plugin;

    private final NamespacedKey fishRankKey;
    private final NamespacedKey fishSizeKey;

    private final NamespacedKey fishPatternNameKey;
    private final NamespacedKey fishPatternShapeKey; // 0 or 1
    private final NamespacedKey fishPatternVariantRawKey; // 0~5
    private final NamespacedKey fishPatternVariantKey; // 1~6
    private final NamespacedKey fishBodyColorKey;
    private final NamespacedKey fishPatternColorKey;

    private final LifeSkillAdvancementManager lifeSkillAdvancementManager;
    private final DecimalFormat df = new DecimalFormat("0.00");

    /**
     * 커스텀 열대어 양동이 우클릭 후, 실제 물고기 소환까지 잠깐 들고갈 데이터
     */
    private final Map<UUID, PendingPlacedFishData> pendingPlacedFish = new ConcurrentHashMap<>();

    private final int EXP_BasicFish = 5;
    private final int EXP_Resorce = 10;
    private int EXP_Energy = 30;

    public FishingSystemManager(JavaPlugin plugin) {
        this.plugin = plugin;

        this.fishRankKey = new NamespacedKey(plugin, "fishing_rank");
        this.fishSizeKey = new NamespacedKey(plugin, "fishing_size");

        this.fishPatternNameKey = new NamespacedKey(plugin, "fishing_pattern_name");
        this.fishPatternShapeKey = new NamespacedKey(plugin, "fishing_pattern_shape");
        this.fishPatternVariantRawKey = new NamespacedKey(plugin, "fishing_pattern_variant_raw");
        this.fishPatternVariantKey = new NamespacedKey(plugin, "fishing_pattern_variant");
        this.fishBodyColorKey = new NamespacedKey(plugin, "fishing_body_color");
        this.fishPatternColorKey = new NamespacedKey(plugin, "fishing_pattern_color");

        this.lifeSkillAdvancementManager = new LifeSkillAdvancementManager(plugin);
        this.lifeSkillAdvancementManager.registerListener();
    }

    /**
     * Citizens 2.0.43의 26.2 NMS 구현은 보호된 NPC에 걸린 낚시찌를 해제할 때
     * Paper 26.2의 private FishingHook 필드에 직접 접근하여 IllegalAccessError를 낸다.
     * Citizens의 NORMAL 우선순위 리스너보다 먼저 충돌을 취소해 해당 코드가 실행되지 않게 한다.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onFishingHookHitCitizensNpc(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof FishHook hook))
            return;

        Entity hit = e.getHitEntity();
        if (hit == null)
            return;
        if (!hit.hasMetadata("NPC")
                && !hit.getScoreboardTags().contains(EntityRightClickBlockListener.CITIZENS_NPC_TAG))
            return;

        e.setCancelled(true);
        hook.remove();
    }

    @EventHandler(ignoreCancelled = true)
    public void onFishing(PlayerFishEvent e) {

        if (e.getState() == PlayerFishEvent.State.FISHING && e.getHook() != null) {
            if (e.getPlayer().isSneaking()) {
                e.setCancelled(true);
                e.getHook().remove();
                Bukkit.getScheduler().runTask(plugin, () -> openFishSellShop(e.getPlayer(), true));
                return;
            }

            if (!hasEmptyStorageSlot(e.getPlayer())) {
                e.setCancelled(true);
                e.getHook().remove();
                e.getPlayer().sendTitle("", "§c인벤토리를 비우고 낚시를 진행해주세요", 0, 40, 10);
                return;
            }

            PlayerState ps = RPG_Server.getInstance().getPlayerStateManager().getState(e.getPlayer().getUniqueId());
            if (ps != null) {
                int lvl = ps.getLifeSkillLevels().getOrDefault("fishing_bite_speed", 1);
                double minSec = getFishingMinWaitSeconds(lvl);
                double maxSec = getFishingMaxWaitSeconds(lvl);
                int lureLevel = getFishingRodLureLevel(e.getPlayer());

                e.getHook().setApplyLure(false);
                maxSec = Math.max(minSec, maxSec - lureLevel);
                e.getHook().setMinWaitTime((int) Math.round(minSec * 20.0));
                e.getHook().setMaxWaitTime((int) Math.round(maxSec * 20.0));
            }
            return;
        }

        if (e.getState() != PlayerFishEvent.State.CAUGHT_FISH)
            return;
        if (e.getHook() == null)
            return;

        Player p = e.getPlayer();
        PlayerState ps = RPG_Server.getInstance().getPlayerStateManager().getState(p.getUniqueId());
        if (ps == null)
            return;

        Entity caught = e.getCaught();

        if (caught instanceof Item vanillaItem) {
            vanillaItem.remove();
        } else if (caught != null && caught.isValid()) {
            caught.remove();
        }

        try {
            e.getHook().setHookedEntity(null);
        } catch (Throwable ignored) {
        }

        try {
            e.setExpToDrop(0);
        } catch (Throwable ignored) {
        }

        Location rewardLoc = e.getHook().getLocation().clone().add(0, 0.2, 0);

        double energyChance = getEnergyChance(ps);
        double resourceChance = getResourceChance(ps);
        double r = ThreadLocalRandom.current().nextDouble(100.0);

        if (r < energyChance) {
            spawnEnergyReward(p, rewardLoc);
            addFishingExpByType(p, ps, EXP_Energy);
            return;
        }
        if (r < energyChance + resourceChance) {
            spawnResourceReward(p, rewardLoc);
            addFishingExpByType(p, ps, EXP_Resorce);
            return;
        }

        spawnFishReward(p, rewardLoc, ps);
    }

    private boolean hasEmptyStorageSlot(Player player) {
        for (ItemStack item : player.getInventory().getStorageContents()) {
            if (item == null || item.getType().isAir()) {
                return true;
            }
        }
        return false;
    }

    private void spawnFishReward(Player p, Location loc, PlayerState ps) {
        boolean basicFish = ThreadLocalRandom.current().nextDouble() < 0.3;

        if (basicFish) {
            Material m = switch (ThreadLocalRandom.current().nextInt(4)) {
                case 0 -> Material.COD;
                case 1 -> Material.SALMON;
                case 2 -> Material.TROPICAL_FISH;
                default -> Material.PUFFERFISH;
            };

            ItemStack reward = new ItemStack(m, 1);
            Item item = spawnOwnerItem(p, loc, reward, true, true);

            preparePulledEntity(item);

            pullToPlayer(item, p, 20L, 1L, () -> {
                if (item.isValid())
                    item.remove();
                giveOrDropToOwner(p, reward, true, EXP_BasicFish);
            });

            addFishingExpByType(p, ps, 1);
            return;
        }

        int size = rollFishSize(ps);
        Rank rank = rollRank(ps);
        if (size >= 500 && RPG_Server.getInstance().getPlayerStateManager() != null) {
            AchievementManager achievements = RPG_Server.getInstance().getPlayerStateManager().getAchievementManager();
            if (achievements != null) {
                achievements.addProgressByKey(p, AchievementManager.PROGRESS_BIG_FISH, 1);
            }
        }

        TropicalFish.Pattern rolledPattern = rollPatternBySize(size);

        TropicalFish fish = p.getWorld().spawn(loc.clone().add(0, 0.2, 0), TropicalFish.class, tf -> {
            tf.setPattern(rolledPattern);
            tf.setBodyColor(rank.bodyColor);
            tf.setPatternColor(rank.patternColor);
            tf.setCollidable(false);
            tf.setGravity(false);
            tf.setInvulnerable(true);
            tf.setAI(false);
            tf.setSilent(true);
            tf.setPersistent(false);
        });

        // 기존처럼 사이즈 따라 대충 패턴 덮어씌우는 거 제거
        // 이제 실제로 굴린 패턴 그대로 저장/복원
        applyCustomFishDataToEntity(fish, rank.name, size, fish.getPattern(), fish.getBodyColor(),
                fish.getPatternColor(), false);

        preparePulledEntity(fish);

        pullToPlayer(fish, p, 20L, 1L, () -> {
            TropicalFish.Pattern pattern = fish.getPattern();
            DyeColor bodyColor = fish.getBodyColor();
            DyeColor patternColor = fish.getPatternColor();

            if (fish.isValid())
                fish.remove();

            ItemStack bucket = createCustomTropicalFishBucket(
                    rank.name,
                    size,
                    pattern,
                    bodyColor,
                    patternColor);

            double rankingScore = size * rank.multiplier;
            RPG_Server.getInstance().getRankingManager().addScore(
                    p.getUniqueId(),
                    RankingManager.TITLE_FISHING,
                    rankingScore,
                    new RankingManager.FishingExtraData(
                            size,
                            rank.name,
                            "TROPICAL_FISH",
                            pattern.name(),
                            bodyColor.name(),
                            patternColor.name()));

            int exp = 5 + (int) Math.max(1, Math.floor((size * rank.multiplier) / 10.0));
            addFishingExpByType(p, ps, exp);
            giveOrDropToOwner(p, bucket, true, exp, rank.name, size);
        });
    }

    private TropicalFish.Pattern rollPatternBySize(int size) {
        int leastByte = (size >= 100) ? 1 : 0;
        int secondByte = ThreadLocalRandom.current().nextInt(6); // 0~5 랜덤

        int patternIndex = (leastByte * 6) + secondByte;
        TropicalFish.Pattern[] values = TropicalFish.Pattern.values();

        if (patternIndex < 0 || patternIndex >= values.length) {
            return values[ThreadLocalRandom.current().nextInt(values.length)];
        }

        return values[patternIndex];
    }

    private void giveOrDropToOwner(Player p, ItemStack bucket, boolean b, int exp) {
        giveOrDropToOwner(p, bucket, b, exp, null, 0);
    }

    private void spawnResourceReward(Player p, Location loc) {
        Material m = pickResource();
        ItemStack reward = new ItemStack(m, 1);
        Item item = spawnOwnerItem(p, loc, reward, true, true);

        preparePulledEntity(item);

        pullToPlayer(item, p, 20L, 1L, () -> {
            if (item.isValid())
                item.remove();
            giveOrDropToOwner(p, reward, true, EXP_Resorce, item.getName(), 0);
        });
    }

    private void spawnEnergyReward(Player p, Location loc) {
        RPG_Server.getInstance().getPlayerInfoManager().addEnergyPoints(p, 1);

        ItemStack stack = new ItemStack(Material.END_CRYSTAL, 1);
        Item display = spawnOwnerItem(p, loc, stack, true, true);
        display.setPickupDelay(Integer.MAX_VALUE);
        display.setCanPlayerPickup(false);
        display.setGravity(false);

        preparePulledEntity(display);

        pullToPlayer(display, p, 20L, 1L, () -> {
            if (display.isValid())
                display.remove();
            celebrateEnergy(p);
        });
    }

    private void celebrateEnergy(Player p) {
        p.sendMessage("§b§l[낚시] §d§l대박!! §e에너지 §f+1 §a획득! §f/ 경험치: +§b§l " + EXP_Energy);
        Firework fw = p.getWorld().spawn(p.getLocation(), Firework.class);
        var fm = fw.getFireworkMeta();
        fm.addEffect(FireworkEffect.builder()
                .withColor(Color.YELLOW, Color.AQUA)
                .trail(true)
                .flicker(true)
                .with(FireworkEffect.Type.BALL)
                .build());
        fm.setPower(0);
        fw.setFireworkMeta(fm);
        Bukkit.getScheduler().runTaskLater(plugin, fw::detonate, 10L);
    }

    private void preparePulledEntity(Entity entity) {
        if (entity instanceof Item item) {
            item.setVelocity(new Vector(0, 0, 0));
            item.setGravity(false);
            item.setCanMobPickup(false);
            item.setWillAge(false);
        } else if (entity instanceof LivingEntity le) {
            le.setVelocity(new Vector(0, 0, 0));
            le.setGravity(false);
            le.setCollidable(false);
            le.setInvulnerable(true);
            le.setSilent(true);
            le.setAI(false);
        } else {
            entity.setVelocity(new Vector(0, 0, 0));
        }
    }

    private void pullToPlayer(Entity entity, Player p, long durationTicks, long intervalTicks, Runnable onArrive) {
        new BukkitRunnable() {
            long elapsed = 0L;

            @Override
            public void run() {
                if (!entity.isValid() || !p.isOnline()) {
                    cancel();
                    onArrive.run();
                    return;
                }

                if (elapsed >= durationTicks) {
                    cancel();
                    onArrive.run();
                    return;
                }

                BoundingBox playerBox = p.getBoundingBox().expand(0.2);
                BoundingBox entityBox = entity.getBoundingBox();

                if (playerBox.overlaps(entityBox)) {
                    cancel();
                    onArrive.run();
                    return;
                }

                Location current = entity.getLocation();
                Location target = p.getLocation().clone().add(0, 1.0, 0);

                Vector toTarget = target.toVector().subtract(current.toVector());
                double distSq = toTarget.lengthSquared();

                if (distSq < 0.5 * 0.5) {
                    cancel();
                    onArrive.run();
                    return;
                }

                double dist = Math.sqrt(distSq);
                Vector move = toTarget.normalize().multiply(Math.min(1.15, 0.22 + dist * 0.11));

                if (elapsed < 6) {
                    move.setY(move.getY() + 0.48 - (elapsed * 0.5));
                } else if (elapsed < 10) {
                    move.setY(move.getY() + 0.16);
                }

                Location next = current.clone().add(move);
                BoundingBox nextBox = entityBox.shift(
                        next.getX() - current.getX(),
                        next.getY() - current.getY(),
                        next.getZ() - current.getZ());

                if (playerBox.overlaps(nextBox)) {
                    cancel();
                    onArrive.run();
                    return;
                }

                entity.teleport(next);
                entity.setVelocity(new Vector(0, 0, 0));
                elapsed += Math.max(1L, intervalTicks);
            }
        }.runTaskTimer(plugin, 0L, Math.max(1L, intervalTicks));
    }

    private Item spawnOwnerItem(Player owner, Location loc, ItemStack stack, boolean ownerLore, boolean pickupLocked) {
        Item item = owner.getWorld().dropItem(loc, stack);
        item.setOwner(owner.getUniqueId());
        item.addScoreboardTag(TAG_FISHING_REWARD);

        if (pickupLocked) {
            item.setPickupDelay(Integer.MAX_VALUE);
            item.setCanPlayerPickup(false);
        } else {
            item.setPickupDelay(0);
            item.setCanPlayerPickup(true);
        }

        if (ownerLore) {
            String nick = RPG_Server.getInstance().getPlayerInfoManager().getDisplayNickname(owner);
            TextDisplay td = owner.getWorld().spawn(item.getLocation().add(0, 0.35, 0), TextDisplay.class);
            td.text(Component.text("소유자: " + nick, NamedTextColor.GRAY));
            td.setBillboard(Display.Billboard.CENTER);
            td.setSeeThrough(true);
            td.setPersistent(false);

            new BukkitRunnable() {
                @Override
                public void run() {
                    if (!item.isValid() || item.isDead()) {
                        td.remove();
                        cancel();
                        return;
                    }
                    td.teleport(item.getLocation().add(0, 0.35, 0));
                }
            }.runTaskTimer(plugin, 0L, 2L);
        }

        return item;
    }

    private void giveOrDropToOwner(Player owner, ItemStack stack, boolean ownerLore, int exp, String rank, int size) {
        HashMap<Integer, ItemStack> remain = owner.getInventory().addItem(stack);

        if (exp == EXP_BasicFish) {
            owner.sendActionBar(Component.text("§f[§a낚시§f] §b기본 물고기 §f획득! / 경험치: +§b§l" + exp));
        } else if (exp == EXP_Resorce) {
            owner.sendActionBar(Component.text("§f[§a낚시§f] 자원 §b" + rank + " §f획득! / 경험치: +§b§l" + exp));
        } else {
            owner.sendActionBar(Component
                    .text("§f[§a낚시§f] 열대어 [§b" + setRankColor(rank) + "§f]§c" + size + "cm §f/ 경험치: +§b§l" + exp));
        }

        if (remain.isEmpty())
            return;

        for (ItemStack left : remain.values()) {
            Item drop = spawnOwnerItem(owner, owner.getLocation().clone().add(0, 0.5, 0), left, ownerLore, false);
            drop.setPickupDelay(0);
            drop.setPickupDelay(0);

            if (exp == EXP_BasicFish) {
                owner.sendActionBar(Component.text("§f[§a낚시§f] §b기본 물고기 §f획득! / 경험치: +§b§l" + exp));
            } else if (exp == EXP_Resorce) {
                owner.sendActionBar(Component.text("§f[§a낚시§f] 자원 §b" + rank + " §f획득! / 경험치: +§b§l" + exp));
            } else {
                owner.sendActionBar(Component
                        .text("§f[§a낚시§f] 열대어 [" + setRankColor(rank) + "§f]§c" + size + "cm §f/ 경험치: +§b§l" + exp));
            }
        }
    }

    public static String setRankColor(String rank) {
        String re = "";
        if (rank.equals("D"))
            re = "§8";
        else if (rank.equals("C"))
            re = "§e";
        else if (rank.equals("B"))
            re = "§b";
        else if (rank.equals("A"))
            re = "§a";
        else if (rank.equals("S"))
            re = "§d";
        return re + rank;
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onNpcClick(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND)
            return;
        if (!(e.getRightClicked() instanceof LivingEntity le))
            return;
        if (!FISH_SHOP_NPC_UUID.equals(le.getUniqueId()))
            return;
        e.setCancelled(true);
        openFishSellShop(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onRemoteFishShopUse(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND)
            return;
        if (!e.getAction().isRightClick())
            return;
        Player player = e.getPlayer();
        if (!player.isSneaking())
            return;
        ItemStack item = e.getItem();
        if (item == null || item.getType() != Material.FISHING_ROD)
            return;

        e.setCancelled(true);
        e.setUseItemInHand(Event.Result.DENY);
        e.setUseInteractedBlock(Event.Result.DENY);
        openFishSellShop(player, true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent e) {
        if (!(e.getEntity() instanceof Player p))
            return;

        Item item = e.getItem();
        if (!item.getScoreboardTags().contains(TAG_FISHING_REWARD))
            return;

        UUID owner = item.getOwner();
        if (owner == null || !owner.equals(p.getUniqueId())) {
            e.setCancelled(true);
        }
    }

    private void openFishSellShop(Player p) {
        openFishSellShop(p, false);
    }

    private void openFishSellShop(Player p, boolean remoteShop) {
        if (p == null || !p.isOnline())
            return;

        List<DialogBody> body = new ArrayList<>();
        List<ActionButton> buttons = new ArrayList<>();

        if (remoteShop) {
            body.add(DialogBody.plainMessage(legacy("§b§l원격상점"), 500));
            body.add(DialogBody.plainMessage(
                    legacy("§b§l원격 상점§7이라 §7일반물고기는 §f10%§7의 §c§l수수료§7가\n§7등급이 있는 열대어는 §f5%§7의 §c§l수수료§f가 발생합니다."),
                    500));
        }

        body.add(DialogBody.item(
                new ItemStack(Material.FISHING_ROD),
                DialogBody.plainMessage(legacy("§7잡은 물고기를 골드로 판매합니다.")),
                true,
                true,
                32,
                32));

        body.add(DialogBody.plainMessage(
                legacy("§b§l낚시 상점\n§7판매할 항목의 판매 버튼을 클릭하세요."),
                500));

        boolean hasSellable = false;
        hasSellable |= addPlainFishDialogRow(
                p, Material.COD, "익히지 않은 대구", remoteShop, buttons);
        hasSellable |= addPlainFishDialogRow(
                p, Material.SALMON, "익히지 않은 연어", remoteShop, buttons);
        hasSellable |= addPlainFishDialogRow(
                p, Material.PUFFERFISH, "복어", remoteShop, buttons);
        hasSellable |= addPlainFishDialogRow(
                p, Material.TROPICAL_FISH, "열대어", remoteShop, buttons);
        hasSellable |= addCustomFishDialogRows(p, remoteShop, buttons);

        if (hasSellable) {
            // 판매 목록 바로 아래에 한 개짜리 행으로 표시됩니다.
            buttons.add(makeFishSellAllButton(remoteShop));
            body.add(DialogBody.plainMessage(Component.empty(), 500));
        } else {
            body.add(DialogBody.plainMessage(legacy("§c판매 가능한 물고기가 없습니다."), 500));
        }

        ActionButton closeButton = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .tooltip(Component.text("낚시 상점을 닫습니다.", NamedTextColor.GRAY))
                .action(null)
                .width(100)
                .build();

        final boolean dialogHasSellable = hasSellable;
        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("낚시 상점", NamedTextColor.AQUA)
                        .decorate(TextDecoration.BOLD))
                        .pause(false)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .build())
                .type(dialogHasSellable
                        ? DialogType.multiAction(buttons, closeButton, 4)
                        : DialogType.notice(closeButton)));

        p.showDialog(dialog);
    }

    private boolean addPlainFishDialogRow(Player p,
            Material type,
            String displayName,
            boolean remoteShop,
            List<ActionButton> buttons) {
        int count = countPlainSellableFish(p, type);
        if (count <= 0)
            return false;

        ItemStack target = new ItemStack(type, 1);
        long unitPrice = applyRemoteShopFee(getUnitSellPrice(target), remoteShop, false);
        if (unitPrice <= 0)
            return false;

        Component itemName = fishItemSprite(target)
                .append(Component.space())
                .append(legacy("§f" + displayName));
        Component itemHover = itemName
                .append(Component.newline())
                .append(legacy("§7판매가: §6" + formatComma(unitPrice) + "💰"))
                .append(Component.newline())
                .append(legacy("§7보유: §e" + count + "개"));

        buttons.add(makeFishDisabledDialogButton(
                itemName.append(legacy(" §7(보유 §e" + count + "개§7)")),
                itemHover,
                180));
        buttons.add(makeFishDisabledDialogButton(
                legacy("§6" + formatComma(unitPrice) + "💰"),
                itemHover,
                90));
        buttons.add(makeFishDialogSellButton(
                "1개 판매",
                itemName,
                1,
                unitPrice,
                player -> sellPlainFishFromDialogNew(
                        player, type, displayName, 1, remoteShop)));

        if (count > 1) {
            buttons.add(makeFishDialogSellButton(
                    count + "개 판매",
                    itemName,
                    count,
                    unitPrice * count,
                    player -> sellPlainFishFromDialogNew(
                            player, type, displayName, count, remoteShop)));
        } else {
            buttons.add(makeFishDisabledDialogButton(Component.text(" "), Component.empty(), 90));
        }

        return true;
    }

    private boolean addCustomFishDialogRows(Player p,
            boolean remoteShop,
            List<ActionButton> buttons) {
        boolean added = false;

        for (CustomFishSaleGroup group : collectCustomFishSaleGroups(p)) {
            ItemStack target = group.target();
            int count = group.amount();
            long unitPrice = applyRemoteShopFee(getUnitSellPrice(target), remoteShop, true);
            if (count <= 0 || unitPrice <= 0)
                continue;

            String displayName = getCustomTropicalFishBucketDialogNameNew(target);
            Component itemName = fishItemSprite(target)
                    .append(Component.space())
                    .append(legacy("§f" + displayName));
            Component itemHover = itemName
                    .append(Component.newline())
                    .append(legacy("§7판매가: §6" + formatComma(unitPrice) + "💰"))
                    .append(Component.newline())
                    .append(legacy("§7보유: §e" + count + "개"));

            buttons.add(makeFishDisabledDialogButton(
                    itemName.append(legacy(" §7(보유 §e" + count + "개§7)")),
                    itemHover,
                    180));
            buttons.add(makeFishDisabledDialogButton(
                    legacy("§6" + formatComma(unitPrice) + "💰"),
                    itemHover,
                    90));
            buttons.add(makeFishDialogSellButton(
                    "1개 판매",
                    itemName,
                    1,
                    unitPrice,
                    player -> sellCustomTropicalFishBucketFromDialogNew(
                            player, target, 1, remoteShop)));

            if (count > 1) {
                buttons.add(makeFishDialogSellButton(
                        count + "개 판매",
                        itemName,
                        count,
                        unitPrice * count,
                        player -> sellCustomTropicalFishBucketFromDialogNew(
                                player, target, count, remoteShop)));
            } else {
                buttons.add(makeFishDisabledDialogButton(Component.text(" "), Component.empty(), 90));
            }

            added = true;
        }

        return added;
    }

    private ActionButton makeFishDisabledDialogButton(Component label, Component tooltip, int width) {
        ActionButton.Builder builder = ActionButton.builder(label)
                .width(width)
                .action(null);
        if (tooltip != null && !tooltip.equals(Component.empty())) {
            builder.tooltip(tooltip);
        }
        return builder.build();
    }

    private ActionButton makeFishDialogSellButton(String label,
            Component itemName,
            int amount,
            long totalGold,
            FishDialogSellAction action) {
        return ActionButton.builder(Component.text(label, NamedTextColor.GREEN)
                .decorate(TextDecoration.BOLD))
                .tooltip(itemName.append(legacy("§f을(를) §b" + amount
                        + "개§f 팔아 §6골드 " + formatComma(totalGold)
                        + "💰§f를 획득합니다.")))
                .width(90)
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player player))
                        return;

                    audience.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> action.sell(player));
                })))
                .build();
    }

    private ActionButton makeFishSellAllButton(boolean remoteShop) {
        return ActionButton.builder(
                Component.text("판매 가능한 물고기 모두 판매", NamedTextColor.GREEN)
                        .decorate(TextDecoration.BOLD))
                .tooltip(legacy("§f판매 가능한 모든 물고기를 한 번에 판매합니다."))
                .width(220)
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player player))
                        return;

                    audience.closeDialog();
                    Bukkit.getScheduler().runTask(plugin,
                            () -> openFishSellAllConfirmDialog(player, remoteShop));
                })))
                .build();
    }

    private Component fishItemSprite(ItemStack item) {
        if (item == null || item.getType().isAir())
            return Component.empty();

        return Component.object(ObjectContents.sprite(
                Key.key("minecraft", "items"),
                Key.key("minecraft", "item/"
                        + item.getType().name().toLowerCase(Locale.ROOT))))
                .color(NamedTextColor.WHITE);
    }

    private List<CustomFishSaleGroup> collectCustomFishSaleGroups(Player p) {
        List<CustomFishSaleGroup> groups = new ArrayList<>();

        for (ItemStack item : p.getInventory().getContents()) {
            if (!isCustomTropicalFish(item))
                continue;

            ItemStack target = item.clone();
            target.setAmount(1);

            boolean merged = false;
            for (int i = 0; i < groups.size(); i++) {
                CustomFishSaleGroup current = groups.get(i);
                if (!current.target().isSimilar(target))
                    continue;

                groups.set(i, new CustomFishSaleGroup(
                        current.target(),
                        current.amount() + item.getAmount()));
                merged = true;
                break;
            }

            if (!merged) {
                groups.add(new CustomFishSaleGroup(target, item.getAmount()));
            }
        }

        return groups;
    }

    private int countCustomTropicalFishBuckets(Player p, ItemStack target) {
        if (p == null || target == null)
            return 0;

        int count = 0;
        for (ItemStack item : p.getInventory().getContents()) {
            if (!isCustomTropicalFish(item))
                continue;

            ItemStack one = item.clone();
            one.setAmount(1);
            if (one.isSimilar(target)) {
                count += item.getAmount();
            }
        }
        return count;
    }

    private void openFishSellAllConfirmDialog(Player p, boolean remoteShop) {
        List<FishBulkSaleEntry> entries = collectAllFishSaleEntries(p, remoteShop);
        long totalGold = entries.stream().mapToLong(FishBulkSaleEntry::totalGold).sum();

        if (entries.isEmpty() || totalGold <= 0) {
            p.sendMessage("§c[낚시 상점] 판매 가능한 물고기가 없습니다.");
            reopenFishSellShopNextTick(p, remoteShop);
            return;
        }

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(legacy("§b§l전체 판매 확인"), 500));
        StringBuilder saleList = new StringBuilder();
        for (FishBulkSaleEntry entry : entries) {
            if (!saleList.isEmpty()) {
                saleList.append('\n');
            }
            saleList.append("§f- ")
                    .append(entry.displayName())
                    .append(" §7x§e")
                    .append(entry.amount())
                    .append(" §7: §6")
                    .append(formatComma(entry.totalGold()))
                    .append("💰");
        }
        body.add(DialogBody.plainMessage(legacy(saleList.toString()), 500));
        body.add(DialogBody.plainMessage(legacy("\n§f위 목록을 §6골드 "
                + formatComma(totalGold) + "💰§f에 모두 파시겠습니까?"), 500));

        ActionButton sell = ActionButton
                .builder(Component.text("판매한다", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .width(100)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player player))
                        return;

                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> sellAllFishFromDialogNew(player, remoteShop));
                })))
                .build();

        ActionButton cancel = ActionButton.builder(Component.text("취소한다", NamedTextColor.GRAY))
                .width(100)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player player))
                        return;

                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> openFishSellShop(player, remoteShop));
                })))
                .build();

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("전체 판매 확인", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .build())
                .type(DialogType.confirmation(sell, cancel)));

        p.showDialog(dialog);
    }

    private List<FishBulkSaleEntry> collectAllFishSaleEntries(Player p, boolean remoteShop) {
        List<FishBulkSaleEntry> entries = new ArrayList<>();
        addPlainFishBulkSaleEntry(entries, p, Material.COD, "익히지 않은 대구", remoteShop);
        addPlainFishBulkSaleEntry(entries, p, Material.SALMON, "익히지 않은 연어", remoteShop);
        addPlainFishBulkSaleEntry(entries, p, Material.PUFFERFISH, "복어", remoteShop);
        addPlainFishBulkSaleEntry(entries, p, Material.TROPICAL_FISH, "열대어", remoteShop);

        for (CustomFishSaleGroup group : collectCustomFishSaleGroups(p)) {
            ItemStack target = group.target();
            long unitPrice = applyRemoteShopFee(getUnitSellPrice(target), remoteShop, true);
            if (unitPrice <= 0)
                continue;

            entries.add(new FishBulkSaleEntry(
                    getCustomTropicalFishBucketDialogNameNew(target),
                    group.amount(),
                    unitPrice * group.amount()));
        }

        return entries;
    }

    private void addPlainFishBulkSaleEntry(List<FishBulkSaleEntry> entries, Player p, Material type,
            String displayName, boolean remoteShop) {
        int count = countPlainSellableFish(p, type);
        if (count <= 0)
            return;

        long unitPrice = applyRemoteShopFee(getUnitSellPrice(new ItemStack(type, 1)), remoteShop, false);
        if (unitPrice <= 0)
            return;

        entries.add(new FishBulkSaleEntry(displayName, count, unitPrice * count));
    }

    private void sellPlainFishFromDialogNew(Player p, Material type, String displayName, int requestedAmount,
            boolean remoteShop) {
        int owned = countPlainSellableFish(p, type);
        int sellAmount = Math.min(owned, requestedAmount);

        if (sellAmount <= 0) {
            p.sendMessage("§c[낚시 상점] 판매할 " + displayName + "이(가) 없습니다.");
            reopenFishSellShopNextTick(p, remoteShop);
            return;
        }

        int removed = removePlainFish(p, type, sellAmount);
        if (removed <= 0) {
            p.sendMessage("§c[낚시 상점] 판매할 " + displayName + "이(가) 없습니다.");
            reopenFishSellShopNextTick(p, remoteShop);
            return;
        }

        long totalGold = applyRemoteShopFee(getUnitSellPrice(new ItemStack(type, 1)), remoteShop, false) * removed;
        if (totalGold <= 0) {
            p.sendMessage("§c[낚시 상점] 가격 계산에 실패했습니다.");
            reopenFishSellShopNextTick(p, remoteShop);
            return;
        }

        long beforeGold = RPG_Server.getInstance().getPlayerInfoManager().getMoney(p);
        RPG_Server.getInstance().getPlayerInfoManager().addMoney(p, totalGold);
        long afterGold = RPG_Server.getInstance().getPlayerInfoManager().getMoney(p);
        sendFishGoldGainMessage(p, totalGold, beforeGold, afterGold);

        p.updateInventory();
        reopenFishSellShopNextTick(p, remoteShop);
    }

    private void sellCustomTropicalFishBucketFromDialogNew(Player p,
            ItemStack target,
            int requestedAmount,
            boolean remoteShop) {
        if (!isCustomTropicalFish(target)) {
            p.sendMessage("§c[낚시 상점] 판매할 수 없는 열대어 양동이입니다.");
            reopenFishSellShopNextTick(p, remoteShop);
            return;
        }

        long unitPrice = applyRemoteShopFee(getUnitSellPrice(target), remoteShop, true);
        if (unitPrice <= 0) {
            p.sendMessage("§c[낚시 상점] 가격을 계산할 수 없는 열대어 양동이입니다.");
            reopenFishSellShopNextTick(p, remoteShop);
            return;
        }

        int owned = countCustomTropicalFishBuckets(p, target);
        int sellAmount = Math.min(owned, Math.max(0, requestedAmount));
        if (sellAmount <= 0) {
            p.sendMessage("§c[낚시 상점] 해당 열대어 양동이를 찾을 수 없습니다.");
            reopenFishSellShopNextTick(p, remoteShop);
            return;
        }

        int removed = removeCustomTropicalFishBuckets(p, target, sellAmount);
        if (removed <= 0) {
            p.sendMessage("§c[낚시 상점] 해당 열대어 양동이를 찾을 수 없습니다.");
            reopenFishSellShopNextTick(p, remoteShop);
            return;
        }

        long totalGold = unitPrice * removed;
        long beforeGold = RPG_Server.getInstance().getPlayerInfoManager().getMoney(p);
        RPG_Server.getInstance().getPlayerInfoManager().addMoney(p, totalGold);
        long afterGold = RPG_Server.getInstance().getPlayerInfoManager().getMoney(p);
        sendFishGoldGainMessage(p, totalGold, beforeGold, afterGold);

        if (getTropicalFishSize(target) >= 30 && RPG_Server.getInstance().getQuestManager() != null) {
            for (int i = 0; i < removed; i++) {
                RPG_Server.getInstance().getQuestManager().progress(
                        p,
                        QuestManager.QuestAction.FISH_SELL_30_TROPICAL);
            }
        }

        p.updateInventory();
        reopenFishSellShopNextTick(p, remoteShop);
    }

    private int removeCustomTropicalFishBuckets(Player p, ItemStack target, int amount) {
        if (p == null || target == null || amount <= 0)
            return 0;

        int left = amount;
        ItemStack[] contents = p.getInventory().getContents();

        for (int slot = 0; slot < contents.length && left > 0; slot++) {
            ItemStack item = contents[slot];
            if (!isCustomTropicalFish(item))
                continue;

            ItemStack one = item.clone();
            one.setAmount(1);
            if (!one.isSimilar(target))
                continue;

            int take = Math.min(left, item.getAmount());
            left -= take;
            int remain = item.getAmount() - take;

            if (remain <= 0) {
                p.getInventory().setItem(slot, null);
            } else {
                item.setAmount(remain);
                p.getInventory().setItem(slot, item);
            }
        }

        return amount - left;
    }

    private void sellAllFishFromDialogNew(Player p, boolean remoteShop) {
        long totalGold = 0L;

        for (Material type : List.of(Material.COD, Material.SALMON, Material.PUFFERFISH, Material.TROPICAL_FISH)) {
            int owned = countPlainSellableFish(p, type);
            if (owned <= 0)
                continue;

            int removed = removePlainFish(p, type, owned);
            if (removed <= 0)
                continue;

            totalGold += applyRemoteShopFee(getUnitSellPrice(new ItemStack(type, 1)), remoteShop, false) * removed;
        }

        ItemStack[] contents = p.getInventory().getContents();
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (!isCustomTropicalFish(item))
                continue;

            ItemStack one = item.clone();
            one.setAmount(1);

            long unitPrice = applyRemoteShopFee(getUnitSellPrice(one), remoteShop, true);
            if (unitPrice <= 0)
                continue;

            int amount = item.getAmount();
            totalGold += unitPrice * amount;

            if (getTropicalFishSize(one) >= 30 && RPG_Server.getInstance().getQuestManager() != null) {
                for (int i = 0; i < amount; i++) {
                    RPG_Server.getInstance().getQuestManager().progress(
                            p,
                            QuestManager.QuestAction.FISH_SELL_30_TROPICAL);
                }
            }

            p.getInventory().setItem(slot, null);
        }

        if (totalGold <= 0) {
            p.sendMessage("§c[낚시 상점] 판매 가능한 물고기가 없습니다.");
            reopenFishSellShopNextTick(p, remoteShop);
            return;
        }

        long beforeGold = RPG_Server.getInstance().getPlayerInfoManager().getMoney(p);
        RPG_Server.getInstance().getPlayerInfoManager().addMoney(p, totalGold);
        long afterGold = RPG_Server.getInstance().getPlayerInfoManager().getMoney(p);
        sendFishGoldGainMessage(p, totalGold, beforeGold, afterGold);

        p.updateInventory();
    }

    private String getCustomTropicalFishBucketDialogNameNew(ItemStack item) {
        if (!isCustomTropicalFish(item))
            return "커스텀 열대어";

        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        String rankName = pdc.get(fishRankKey, PersistentDataType.STRING);
        Integer size = pdc.get(fishSizeKey, PersistentDataType.INTEGER);

        if (rankName == null || size == null)
            return "커스텀 열대어";

        return "[" + rankName + "등급 " + size + "cm 열대어]";
    }

    private void sendFishGoldGainMessage(Player p, long amount, long beforeGold, long afterGold) {
        p.sendMessage("§a[낚시 상점] §6골드 " + formatComma(amount) + "💰§f를 획득했습니다. "
                + "§7(보유량: §f" + formatComma(beforeGold) + "💰 §7→ §f" + formatComma(afterGold) + "💰§7)");
    }

    private void reopenFishSellShopNextTick(Player p, boolean remoteShop) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline())
                return;
            openFishSellShop(p, remoteShop);
        }, 1L);
    }

    private String formatComma(long value) {
        return String.format(Locale.KOREA, "%,d", value);
    }

    private record FishBulkSaleEntry(String displayName, int amount, long totalGold) {
    }

    private record CustomFishSaleGroup(ItemStack target, int amount) {
    }

    private void openFishSellShopOld(Player p) {
        List<DialogBody> body = new ArrayList<>();

        body.add(DialogBody.item(
                new ItemStack(Material.FISHING_ROD),
                DialogBody.plainMessage(legacy("§7잡은 물고기를 골드로 판매합니다.")),
                true,
                true,
                32,
                32));

        body.add(DialogBody.plainMessage(legacy("§b§l낚시 상점\n§7판매할 항목의 판매 버튼을 클릭하세요."), 500));

        boolean hasSellable = false;

        hasSellable |= addPlainFishSellLine(p, Material.COD, "익히지 않은 대구", body);
        hasSellable |= addPlainFishSellLine(p, Material.SALMON, "익히지 않은 연어", body);
        hasSellable |= addPlainFishSellLine(p, Material.PUFFERFISH, "복어", body);
        hasSellable |= addPlainFishSellLine(p, Material.TROPICAL_FISH, "열대어", body);
        hasSellable |= addCustomTropicalFishBucketSellLines(p, body);

        if (!hasSellable) {
            body.add(DialogBody.plainMessage(legacy("§c판매 가능한 물고기가 없습니다."), 500));
        }

        ActionButton closeButton = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .tooltip(Component.text("낚시 상점을 닫습니다.", NamedTextColor.GRAY))
                .action(null)
                .width(100)
                .build();

        Dialog dialog = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("낚시 상점", NamedTextColor.AQUA).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .build())
                .type(DialogType.notice(closeButton)));

        p.showDialog(dialog);
    }

    private boolean addPlainFishSellLine(Player p,
            Material type,
            String displayName,
            List<DialogBody> body) {
        int count = countPlainSellableFish(p, type);
        if (count <= 0)
            return false;

        long unitPrice = getUnitSellPrice(new ItemStack(type, 1));
        if (unitPrice <= 0)
            return false;

        Component line = legacy("§f" + displayName + " " + count + "개 ");

        line = line.append(makeTextSellButton(
                "[1개 판매]",
                displayName,
                1,
                unitPrice,
                player -> sellPlainFishFromDialog(player, type, displayName, 1)));

        if (count > 1) {
            line = line.append(Component.text("    "));
            line = line.append(makeTextSellButton(
                    "[모두(" + count + "개) 판매]",
                    displayName,
                    count,
                    unitPrice * count,
                    player -> sellPlainFishFromDialog(player, type, displayName, count)));
        }

        body.add(DialogBody.plainMessage(line, 500));
        return true;
    }

    private boolean addCustomTropicalFishBucketSellLines(Player p, List<DialogBody> body) {
        boolean added = false;

        for (ItemStack item : p.getInventory().getContents()) {
            if (!isCustomTropicalFish(item))
                continue;

            ItemStack target = item.clone();
            target.setAmount(1);

            long price = getUnitSellPrice(target);
            if (price <= 0)
                continue;

            String displayName = getCustomTropicalFishBucketDialogName(target);

            Component line = legacy("§f" + displayName + " ")
                    .append(makeTextSellButton(
                            "[1개 판매]",
                            displayName,
                            1,
                            price,
                            player -> sellCustomTropicalFishBucketFromDialog(player, target, displayName)));

            body.add(DialogBody.plainMessage(line, 500));
            added = true;
        }

        return added;
    }

    private Component makeTextSellButton(String text,
            String itemName,
            int amount,
            long totalGold,
            FishDialogSellAction action) {
        return Component.text(text, NamedTextColor.GREEN)
                .decorate(TextDecoration.BOLD)
                .hoverEvent(HoverEvent.showText(
                        legacy("§e" + itemName + "§f를 §b" + amount + "개§f 팔아 §6골드 " + totalGold + "💰§f를 획득합니다.")))
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player player))
                        return;

                    aud.closeDialog();
                    Bukkit.getScheduler().runTask(plugin, () -> action.sell(player));
                }));
    }

    private void sellPlainFishFromDialog(Player p, Material type, String displayName, int requestedAmount) {
        int owned = countPlainSellableFish(p, type);
        int sellAmount = Math.min(owned, requestedAmount);

        if (sellAmount <= 0) {
            p.sendMessage("§c[낚시 상점] 판매할 " + displayName + "이(가) 없습니다.");
            reopenFishSellShopNextTick(p);
            return;
        }

        int removed = removePlainFish(p, type, sellAmount);
        if (removed <= 0) {
            p.sendMessage("§c[낚시 상점] 판매할 " + displayName + "이(가) 없습니다.");
            reopenFishSellShopNextTick(p);
            return;
        }

        long totalGold = getUnitSellPrice(new ItemStack(type, 1)) * removed;
        if (totalGold <= 0) {
            p.sendMessage("§c[낚시 상점] 가격 계산에 실패했습니다.");
            reopenFishSellShopNextTick(p);
            return;
        }

        RPG_Server.getInstance().getPlayerInfoManager().addMoney(p, totalGold);
        p.sendMessage("§a[낚시 상점] §f" + displayName + " §e" + removed + "개§f를 팔아 §6골드 " + totalGold + "💰§f를 획득했습니다.");

        p.updateInventory();
        reopenFishSellShopNextTick(p);
    }

    private void sellCustomTropicalFishBucketFromDialog(Player p, ItemStack target, String displayName) {
        if (!isCustomTropicalFish(target)) {
            p.sendMessage("§c[낚시 상점] 판매할 수 없는 열대어 양동이입니다.");
            reopenFishSellShopNextTick(p);
            return;
        }

        long price = getUnitSellPrice(target);
        if (price <= 0) {
            p.sendMessage("§c[낚시 상점] 가격을 계산할 수 없는 열대어 양동이입니다.");
            reopenFishSellShopNextTick(p);
            return;
        }

        int removed = removeCustomTropicalFishBucket(p, target);
        if (removed <= 0) {
            p.sendMessage("§c[낚시 상점] 해당 열대어 양동이를 찾을 수 없습니다.");
            reopenFishSellShopNextTick(p);
            return;
        }

        RPG_Server.getInstance().getPlayerInfoManager().addMoney(p, price);
        p.sendMessage("§a[낚시 상점] §f" + displayName + "§f를 팔아 §6골드 " + price + "💰§f를 획득했습니다.");

        if (getTropicalFishSize(target) >= 30 && RPG_Server.getInstance().getQuestManager() != null) {
            RPG_Server.getInstance().getQuestManager().progress(
                    p,
                    QuestManager.QuestAction.FISH_SELL_30_TROPICAL);
        }

        p.updateInventory();
        reopenFishSellShopNextTick(p);
    }

    private int countPlainSellableFish(Player p, Material type) {
        int count = 0;

        for (ItemStack item : p.getInventory().getContents()) {
            if (item == null || item.getType() == Material.AIR)
                continue;
            if (item.getType() != type)
                continue;

            count += item.getAmount();
        }

        return count;
    }

    private int removePlainFish(Player p, Material type, int amount) {
        int left = amount;
        ItemStack[] contents = p.getInventory().getContents();

        for (int slot = 0; slot < contents.length && left > 0; slot++) {
            ItemStack item = contents[slot];
            if (item == null || item.getType() == Material.AIR)
                continue;
            if (item.getType() != type)
                continue;

            int take = Math.min(left, item.getAmount());
            item.setAmount(item.getAmount() - take);
            left -= take;

            if (item.getAmount() <= 0) {
                p.getInventory().setItem(slot, null);
            } else {
                p.getInventory().setItem(slot, item);
            }
        }

        return amount - left;
    }

    private int removeCustomTropicalFishBucket(Player p, ItemStack target) {
        ItemStack[] contents = p.getInventory().getContents();

        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack item = contents[slot];
            if (item == null || item.getType() == Material.AIR)
                continue;
            if (!isCustomTropicalFish(item))
                continue;

            ItemStack one = item.clone();
            one.setAmount(1);

            if (!one.isSimilar(target))
                continue;

            if (item.getAmount() <= 1) {
                p.getInventory().setItem(slot, null);
            } else {
                item.setAmount(item.getAmount() - 1);
                p.getInventory().setItem(slot, item);
            }

            return 1;
        }

        return 0;
    }

    private String getCustomTropicalFishBucketDialogName(ItemStack item) {
        if (!isCustomTropicalFish(item))
            return "커스텀 열대어";

        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();

        String rankName = pdc.get(fishRankKey, PersistentDataType.STRING);
        Integer size = pdc.get(fishSizeKey, PersistentDataType.INTEGER);

        if (rankName == null || size == null) {
            return "커스텀 열대어";
        }

        return "[" + rankName + "급] " + size + "cm 열대어";
    }

    private void reopenFishSellShopNextTick(Player p) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline())
                return;
            openFishSellShop(p);
        }, 1L);
    }

    private long getUnitSellPrice(ItemStack item) {
        if (item == null || item.getType() == Material.AIR)
            return 0;

        return switch (item.getType()) {
            case COD, SALMON, PUFFERFISH, TROPICAL_FISH -> 10;
            case TROPICAL_FISH_BUCKET -> isCustomTropicalFish(item) ? getTropicalFishPrice(item) : 0;
            default -> 0;
        };
    }

    private long applyRemoteShopFee(long price, boolean remoteShop, boolean rankedTropicalFish) {
        if (!remoteShop || price <= 0)
            return price;

        long feePercent = rankedTropicalFish ? 5L : 10L;
        long fee = (price * feePercent + 99L) / 100L;
        return Math.max(0L, price - fee);
    }

    private Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text);
    }

    @FunctionalInterface
    private interface FishDialogSellAction {
        void sell(Player player);
    }

    private boolean isCustomTropicalFish(ItemStack item) {
        if (item == null)
            return false;
        if (item.getType() != Material.TROPICAL_FISH_BUCKET)
            return false;
        if (!item.hasItemMeta())
            return false;

        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        return pdc.has(fishRankKey, PersistentDataType.STRING)
                && pdc.has(fishSizeKey, PersistentDataType.INTEGER)
                && pdc.has(fishPatternNameKey, PersistentDataType.STRING)
                && pdc.has(fishPatternShapeKey, PersistentDataType.INTEGER)
                && pdc.has(fishPatternVariantRawKey, PersistentDataType.INTEGER)
                && pdc.has(fishPatternVariantKey, PersistentDataType.INTEGER)
                && pdc.has(fishBodyColorKey, PersistentDataType.STRING)
                && pdc.has(fishPatternColorKey, PersistentDataType.STRING);
    }

    private boolean isCustomTropicalFishEntity(TropicalFish fish) {
        PersistentDataContainer pdc = fish.getPersistentDataContainer();
        return pdc.has(fishRankKey, PersistentDataType.STRING)
                && pdc.has(fishSizeKey, PersistentDataType.INTEGER)
                && pdc.has(fishPatternNameKey, PersistentDataType.STRING)
                && pdc.has(fishPatternShapeKey, PersistentDataType.INTEGER)
                && pdc.has(fishPatternVariantRawKey, PersistentDataType.INTEGER)
                && pdc.has(fishPatternVariantKey, PersistentDataType.INTEGER)
                && pdc.has(fishBodyColorKey, PersistentDataType.STRING)
                && pdc.has(fishPatternColorKey, PersistentDataType.STRING);
    }

    private int getTropicalFishPrice(ItemStack item) {
        if (!isCustomTropicalFish(item))
            return 0;

        PersistentDataContainer pdc = item.getItemMeta().getPersistentDataContainer();
        String rankName = pdc.get(fishRankKey, PersistentDataType.STRING);
        Integer size = pdc.get(fishSizeKey, PersistentDataType.INTEGER);

        if (rankName == null || size == null)
            return 0;

        Rank rank = Rank.from(rankName);
        return (int) Math.round(size * rank.multiplier);
    }

    private int getTropicalFishSize(ItemStack item) {
        if (!isCustomTropicalFish(item))
            return 0;
        Integer size = item.getItemMeta().getPersistentDataContainer().get(fishSizeKey, PersistentDataType.INTEGER);
        return size == null ? 0 : size;
    }

    /**
     * 예전처럼 소환 취소 안 함.
     * 대신 "곧 소환될 물고기"에 적용할 데이터를 잠깐 저장.
     */
    @EventHandler(ignoreCancelled = true)
    public void onCustomFishBucketUse(PlayerInteractEvent e) {
        ItemStack item = e.getItem();
        if (!isCustomTropicalFish(item))
            return;
        if (!e.getAction().isRightClick())
            return;

        Player player = e.getPlayer();

        FishBucketData data = readFishBucketData(item);
        if (data == null)
            return;

        Block clickedBlock = e.getClickedBlock();
        Location baseLoc = clickedBlock != null
                ? clickedBlock.getLocation().add(0.5, 0.5, 0.5)
                : player.getLocation().clone();

        pendingPlacedFish.put(player.getUniqueId(),
                new PendingPlacedFishData(data, baseLoc, System.currentTimeMillis()));

        Bukkit.getScheduler().runTaskLater(plugin, () -> pendingPlacedFish.remove(player.getUniqueId()), 40L);
    }

    /**
     * 양동이로 실제 열대어가 소환되면 직전에 저장한 데이터로 덮어씀
     */
    @EventHandler(ignoreCancelled = true)
    public void onCustomFishSpawn(CreatureSpawnEvent e) {
        if (e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.BUCKET)
            return;
        if (!(e.getEntity() instanceof TropicalFish fish))
            return;

        PendingPlacedFishData best = null;
        UUID bestPlayer = null;
        double bestDist = Double.MAX_VALUE;
        long now = System.currentTimeMillis();

        for (Map.Entry<UUID, PendingPlacedFishData> entry : pendingPlacedFish.entrySet()) {
            PendingPlacedFishData data = entry.getValue();
            if (now - data.createdAt > 3000L)
                continue;
            if (data.baseLocation.getWorld() != fish.getWorld())
                continue;

            double dist = data.baseLocation.distanceSquared(fish.getLocation());
            if (dist <= 16.0 && dist < bestDist) {
                best = data;
                bestPlayer = entry.getKey();
                bestDist = dist;
            }
        }

        if (best == null)
            return;

        FishBucketData d = best.data;
        applyCustomFishDataToEntity(fish, d.rankName, d.size, d.pattern, d.bodyColor, d.patternColor, true);
        pendingPlacedFish.remove(bestPlayer);
    }

    /**
     * 커스텀 열대어를 물양동이로 다시 담을 때 바닐라 대신 직접 커스텀 양동이 생성
     */
    @EventHandler(ignoreCancelled = true)
    public void onCustomFishCapture(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND)
            return;
        if (!(e.getRightClicked() instanceof TropicalFish fish))
            return;

        Player player = e.getPlayer();
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() != Material.WATER_BUCKET)
            return;

        FishBucketData data = readFishEntityData(fish);
        if (data == null)
            return;

        e.setCancelled(true);

        ItemStack customBucket = createCustomTropicalFishBucket(
                data.rankName,
                data.size,
                data.pattern,
                data.bodyColor,
                data.patternColor);

        if (player.getGameMode() != GameMode.CREATIVE) {
            if (hand.getAmount() > 1) {
                hand.setAmount(hand.getAmount() - 1);
                player.getInventory().setItemInMainHand(hand);

                HashMap<Integer, ItemStack> remain = player.getInventory().addItem(customBucket);
                for (ItemStack left : remain.values()) {
                    player.getWorld().dropItemNaturally(player.getLocation(), left);
                }
            } else {
                player.getInventory().setItemInMainHand(customBucket);
            }
        } else {
            player.getInventory().setItemInMainHand(customBucket);
        }

        fish.remove();
        player.playSound(player.getLocation(), Sound.ITEM_BUCKET_FILL_FISH, 1.0f, 1.0f);
        player.swingMainHand();
        player.updateInventory();
    }

    private void applyCustomFishDataToEntity(TropicalFish fish,
            String rankName,
            int size,
            TropicalFish.Pattern pattern,
            DyeColor bodyColor,
            DyeColor patternColor,
            boolean spawnedFromBucket) {
        fish.setPattern(pattern);
        fish.setBodyColor(bodyColor);
        fish.setPatternColor(patternColor);

        var attr = fish.getAttribute(Attribute.SCALE);
        if (attr != null) {
            attr.setBaseValue(attr.getBaseValue() * (1.0 + (size / 50.0)));
        }

        fish.setPersistent(true);

        String entityName = "[" + setRankColor(rankName) + "§f]§c" + size + "cm";
        fish.customName(LegacyComponentSerializer.legacySection().deserialize(entityName));
        fish.setCustomNameVisible(true);

        PersistentDataContainer pdc = fish.getPersistentDataContainer();
        FishPatternInfo info = getPatternInfo(pattern);

        pdc.set(fishRankKey, PersistentDataType.STRING, rankName);
        pdc.set(fishSizeKey, PersistentDataType.INTEGER, size);
        pdc.set(fishPatternNameKey, PersistentDataType.STRING, pattern.name());
        pdc.set(fishPatternShapeKey, PersistentDataType.INTEGER, info.shape);
        pdc.set(fishPatternVariantRawKey, PersistentDataType.INTEGER, info.variantRaw);
        pdc.set(fishPatternVariantKey, PersistentDataType.INTEGER, info.variantOneBased);
        pdc.set(fishBodyColorKey, PersistentDataType.STRING, bodyColor.name());
        pdc.set(fishPatternColorKey, PersistentDataType.STRING, patternColor.name());
    }

    private ItemStack createCustomTropicalFishBucket(String rankName,
            int size,
            TropicalFish.Pattern pattern,
            DyeColor bodyColor,
            DyeColor patternColor) {
        ItemStack bucket = new ItemStack(Material.TROPICAL_FISH_BUCKET, 1);
        ItemMeta rawMeta = bucket.getItemMeta();

        if (!(rawMeta instanceof TropicalFishBucketMeta meta)) {
            return bucket;
        }

        meta.setPattern(pattern);
        meta.setBodyColor(bodyColor);
        meta.setPatternColor(patternColor);

        String display = "[§b" + setRankColor(rankName) + "§f]§c" + size + "cm §f열대어 양동이";
        meta.displayName(LegacyComponentSerializer.legacySection().deserialize(display));

        FishPatternInfo info = getPatternInfo(pattern);

        List<Component> lore = new ArrayList<>();
        lore.add(Component.text("랭크: " + rankName, NamedTextColor.GOLD));
        lore.add(Component.text("크기: " + size + "cm", NamedTextColor.AQUA));
        lore.add(Component.text("형태: " + info.shape, NamedTextColor.GRAY));
        lore.add(Component.text("줄무늬타입: " + info.variantOneBased));
        lore.add(Component.text("패턴: " + pattern.name(), NamedTextColor.GRAY));
        lore.add(Component.text("몸통색: " + bodyColor.name(), NamedTextColor.GRAY));
        lore.add(Component.text("무늬색: " + patternColor.name(), NamedTextColor.GRAY));
        meta.lore(lore);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(fishRankKey, PersistentDataType.STRING, rankName);
        pdc.set(fishSizeKey, PersistentDataType.INTEGER, size);
        pdc.set(fishPatternNameKey, PersistentDataType.STRING, pattern.name());
        pdc.set(fishPatternShapeKey, PersistentDataType.INTEGER, info.shape);
        pdc.set(fishPatternVariantRawKey, PersistentDataType.INTEGER, info.variantRaw);
        pdc.set(fishPatternVariantKey, PersistentDataType.INTEGER, info.variantOneBased);
        pdc.set(fishBodyColorKey, PersistentDataType.STRING, bodyColor.name());
        pdc.set(fishPatternColorKey, PersistentDataType.STRING, patternColor.name());

        bucket.setItemMeta(meta);
        return bucket;
    }

    private FishBucketData readFishBucketData(ItemStack item) {
        if (!isCustomTropicalFish(item))
            return null;

        ItemMeta meta = item.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();

        String rankName = pdc.get(fishRankKey, PersistentDataType.STRING);
        Integer size = pdc.get(fishSizeKey, PersistentDataType.INTEGER);
        String patternName = pdc.get(fishPatternNameKey, PersistentDataType.STRING);
        String bodyColorName = pdc.get(fishBodyColorKey, PersistentDataType.STRING);
        String patternColorName = pdc.get(fishPatternColorKey, PersistentDataType.STRING);

        if (rankName == null || size == null || patternName == null || bodyColorName == null
                || patternColorName == null) {
            return null;
        }

        TropicalFish.Pattern pattern;
        DyeColor bodyColor;
        DyeColor patternColor;

        try {
            pattern = TropicalFish.Pattern.valueOf(patternName);
            bodyColor = DyeColor.valueOf(bodyColorName);
            patternColor = DyeColor.valueOf(patternColorName);
        } catch (IllegalArgumentException ex) {
            return null;
        }

        return new FishBucketData(rankName, size, pattern, bodyColor, patternColor);
    }

    private FishBucketData readFishEntityData(TropicalFish fish) {
        PersistentDataContainer pdc = fish.getPersistentDataContainer();

        String rankName = pdc.get(fishRankKey, PersistentDataType.STRING);
        Integer size = pdc.get(fishSizeKey, PersistentDataType.INTEGER);

        // 엔티티 PDC가 있으면 그걸 우선, 없으면 현재 외형에서라도 최대한 복원
        if (rankName == null || size == null) {
            return null;
        }

        TropicalFish.Pattern pattern = fish.getPattern();
        DyeColor bodyColor = fish.getBodyColor();
        DyeColor patternColor = fish.getPatternColor();

        String storedPatternName = pdc.get(fishPatternNameKey, PersistentDataType.STRING);
        String storedBodyColorName = pdc.get(fishBodyColorKey, PersistentDataType.STRING);
        String storedPatternColorName = pdc.get(fishPatternColorKey, PersistentDataType.STRING);

        try {
            if (storedPatternName != null) {
                pattern = TropicalFish.Pattern.valueOf(storedPatternName);
            }
            if (storedBodyColorName != null) {
                bodyColor = DyeColor.valueOf(storedBodyColorName);
            }
            if (storedPatternColorName != null) {
                patternColor = DyeColor.valueOf(storedPatternColorName);
            }
        } catch (IllegalArgumentException ignored) {
        }

        return new FishBucketData(rankName, size, pattern, bodyColor, patternColor);
    }

    private FishPatternInfo getPatternInfo(TropicalFish.Pattern pattern) {
        TropicalFish.Pattern[] values = TropicalFish.Pattern.values();
        int idx = 0;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == pattern) {
                idx = i;
                break;
            }
        }

        int shape = idx / 6; // 0 or 1
        int variantRaw = idx % 6; // 0~5
        int variantOneBased = variantRaw + 1; // 1~6

        return new FishPatternInfo(shape, variantRaw, variantOneBased);
    }

    private void addFishingExpByType(Player p, PlayerState ps, int amount) {
        if (amount <= 0)
            return;

        String[] keys = {
                "fishing_bite_speed",
                "fishing_big_size",
                "fishing_rank_up",
                "fishing_energy_rate",
                "fishing_resource_rate"
        };
        Random random = ThreadLocalRandom.current();

        for (int i = 0; i < amount; i++) {
            String k = keys[random.nextInt(keys.length)];
            int lvl = ps.getLifeSkillLevels().getOrDefault(k, 1);
            if (lvl >= 10)
                continue;

            int exp = ps.getLifeSkillExp().getOrDefault(k, 0) + 1;
            int need = lvl * 300;

            if (exp >= need) {
                exp -= need;
                lvl++;
                p.sendMessage("§b[스킬] §f" + skillName(k) + " §a레벨 업! §eLv." + lvl);
            }

            ps.getLifeSkillLevels().put(k, Math.min(10, lvl));
            ps.getLifeSkillExp().put(k, Math.max(0, exp));
        }

        RPG_Server.getInstance().getPlayerStateManager().getYmlManager().save(p, ps);
        lifeSkillAdvancementManager.refreshProgress(p, ps);
    }

    public String skillName(String key) {
        return getFishingSkillName(key);
    }

    public static String getFishingSkillName(String key) {
        return switch (key) {
            case "fishing_bite_speed" -> "캐스팅 마스터리";
            case "fishing_big_size" -> "크기 선별";
            case "fishing_rank_up" -> "종류 선별";
            case "fishing_energy_rate" -> "에너지 캐치";
            case "fishing_resource_rate" -> "자원 캐치";
            default -> key;
        };
    }

    private double getFishingMinWaitSeconds(int level) {
        return getFishingMinWaitSecondsByLevel(level);
    }

    private double getFishingMaxWaitSeconds(int level) {
        return getFishingMaxWaitSecondsByLevel(level);
    }

    private int getFishingRodLureLevel(Player player) {
        if (player == null)
            return 0;

        ItemStack mainHand = player.getInventory().getItemInMainHand();
        ItemStack offHand = player.getInventory().getItemInOffHand();
        return Math.max(getFishingRodLureLevel(mainHand), getFishingRodLureLevel(offHand));
    }

    private int getFishingRodLureLevel(ItemStack item) {
        if (item == null || item.getType() != Material.FISHING_ROD)
            return 0;
        return Math.max(0, item.getEnchantmentLevel(Enchantment.LURE));
    }

    private double getFishSizeRollChance(int level) {
        return getFishSizeRollChanceByLevel(level);
    }

    private double getEnergyChance(PlayerState ps) {
        int lvl = ps.getLifeSkillLevels().getOrDefault("fishing_energy_rate", 1);
        return getEnergyChance(lvl);
    }

    private double getEnergyChance(int level) {
        return getEnergyChanceByLevel(level);
    }

    private double getResourceChance(PlayerState ps) {
        int lvl = ps.getLifeSkillLevels().getOrDefault("fishing_resource_rate", 1);
        return getResourceChance(lvl);
    }

    private double getResourceChance(int level) {
        return getResourceChanceByLevel(level);
    }

    private Map<Rank, Double> getRankChanceMap(int level) {
        Map<FishingRankTier, Double> sharedMap = getRankChanceMapByLevel(level);
        Map<Rank, Double> map = new EnumMap<>(Rank.class);
        map.put(Rank.D, sharedMap.get(FishingRankTier.D));
        map.put(Rank.C, sharedMap.get(FishingRankTier.C));
        map.put(Rank.B, sharedMap.get(FishingRankTier.B));
        map.put(Rank.A, sharedMap.get(FishingRankTier.A));
        map.put(Rank.S, sharedMap.get(FishingRankTier.S));
        return map;
    }

    public static double getFishingMinWaitSecondsByLevel(int level) {
        return Math.max(0.2, 5.0 - ((level - 1) * 0.3));
    }

    public static double getFishingMaxWaitSecondsByLevel(int level) {
        double min = getFishingMinWaitSecondsByLevel(level);
        return Math.max(min, 30.0 - ((level - 1) * 2.5));
    }

    public static double getFishSizeRollChanceByLevel(int level) {
        double chance = 5.0 - (Math.max(0, level - 1) * 0.4);
        return Math.max(0.5, chance);
    }

    public static double getEnergyChanceByLevel(int level) {
        return 0.02 * level;
    }

    public static double getResourceChanceByLevel(int level) {
        return 9.98 + (Math.max(0, level - 1) * 0.5);
    }

    public static Map<FishingRankTier, Double> getRankChanceMapByLevel(int level) {
        int eff = Math.max(0, level - 1);

        double d = 50 - eff;
        double c = 30 - eff;
        double b = 15 - (eff * 0.5);
        double a = 4 + (eff * 2.0);
        double s = 1 + (eff * 0.5);

        double sum = d + c + b + a + s;

        Map<FishingRankTier, Double> map = new EnumMap<>(FishingRankTier.class);
        map.put(FishingRankTier.D, d * 100.0 / sum);
        map.put(FishingRankTier.C, c * 100.0 / sum);
        map.put(FishingRankTier.B, b * 100.0 / sum);
        map.put(FishingRankTier.A, a * 100.0 / sum);
        map.put(FishingRankTier.S, s * 100.0 / sum);
        return map;
    }

    private int rollFishSize(PlayerState ps) {
        int lvl = ps.getLifeSkillLevels().getOrDefault("fishing_big_size", 1);
        double chance = getFishSizeRollChance(lvl);
        for (int i = 10; i <= 1000; i++) {
            if (ThreadLocalRandom.current().nextDouble(100) < chance) {
                return i;
            }
        }

        return ThreadLocalRandom.current().nextInt(900, 1001);
    }

    private Rank rollRank(PlayerState ps) {
        int lvl = ps.getLifeSkillLevels().getOrDefault("fishing_rank_up", 1);
        Map<Rank, Double> map = getRankChanceMap(lvl);

        double d = map.get(Rank.D);
        double c = map.get(Rank.C);
        double b = map.get(Rank.B);
        double a = map.get(Rank.A);

        double r = ThreadLocalRandom.current().nextDouble(100);
        if (r < d)
            return Rank.D;
        if (r < d + c)
            return Rank.C;
        if (r < d + c + b)
            return Rank.B;
        if (r < d + c + b + a)
            return Rank.A;
        return Rank.S;
    }

    private Material pickResource() {
        double r = ThreadLocalRandom.current().nextDouble(100);
        if (r < 20)
            return Material.LEATHER;
        if (r < 35)
            return Material.OAK_LOG;
        if (r < 50)
            return Material.SMOOTH_STONE;
        if (r < 63)
            return Material.COPPER_INGOT;
        if (r < 76)
            return Material.IRON_INGOT;
        if (r < 89)
            return Material.GOLD_INGOT;
        if (r < 97)
            return Material.DIAMOND;
        return Material.NETHERITE_SCRAP;
    }

    private enum Rank {
        D("D", 1.0, DyeColor.WHITE, DyeColor.LIGHT_GRAY),
        C("C", 1.5, DyeColor.YELLOW, DyeColor.LIGHT_GRAY),
        B("B", 2.0, DyeColor.LIGHT_BLUE, DyeColor.CYAN),
        A("A", 3.0, DyeColor.LIME, DyeColor.GREEN),
        S("S", 5.0, DyeColor.RED, DyeColor.ORANGE);

        final String name;
        final double multiplier;
        final DyeColor bodyColor;
        final DyeColor patternColor;

        Rank(String name, double multiplier, DyeColor bodyColor, DyeColor patternColor) {
            this.name = name;
            this.multiplier = multiplier;
            this.bodyColor = bodyColor;
            this.patternColor = patternColor;
        }

        static Rank from(String n) {
            for (Rank r : values()) {
                if (r.name.equalsIgnoreCase(n))
                    return r;
            }
            return D;
        }
    }

    private static class PendingPlacedFishData {
        final FishBucketData data;
        final Location baseLocation;
        final long createdAt;

        private PendingPlacedFishData(FishBucketData data, Location baseLocation, long createdAt) {
            this.data = data;
            this.baseLocation = baseLocation;
            this.createdAt = createdAt;
        }
    }

    private static class FishBucketData {
        final String rankName;
        final int size;
        final TropicalFish.Pattern pattern;
        final DyeColor bodyColor;
        final DyeColor patternColor;

        private FishBucketData(String rankName,
                int size,
                TropicalFish.Pattern pattern,
                DyeColor bodyColor,
                DyeColor patternColor) {
            this.rankName = rankName;
            this.size = size;
            this.pattern = pattern;
            this.bodyColor = bodyColor;
            this.patternColor = patternColor;
        }
    }

    private static class FishPatternInfo {
        final int shape; // 0 or 1
        final int variantRaw; // 0~5
        final int variantOneBased; // 1~6

        private FishPatternInfo(int shape, int variantRaw, int variantOneBased) {
            this.shape = shape;
            this.variantRaw = variantRaw;
            this.variantOneBased = variantOneBased;
        }
    }
}
