package org.y0x79min.rPG_Server.mobs;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.MonsterLevelRange;
import org.y0x79min.rPG_Server.LuckUtil;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.Random;
import java.util.UUID;

public class KillRewardManager implements Listener {

    private static final String TAG_REWARD = "kill_reward_item";
    private static final String TAG_LOCKED = "kill_reward_locked";

    private final JavaPlugin plugin;
    private final Random random = new Random();

    public KillRewardManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler
    public void onMobDeath(EntityDeathEvent e) {
        if (!(e.getEntity().getKiller() instanceof Player killer)) return;
        if(e.getEntity() instanceof Animals ) return;
        Location loc = e.getEntity().getLocation();
        if (loc.getWorld() != null && "InfiniteTowerWorld".equalsIgnoreCase(loc.getWorld().getName())) return;
        // KillRewardManager 인스턴스를 필드로 가지고 있다가:
        MonsterInstance mi= RPG_Server.getInstance().getMonsterManager().getInstance(e.getEntity());
        if(mi == null) return;
        if (RPG_Server.getInstance().getMonsterInvasionManager() != null
                && RPG_Server.getInstance().getMonsterInvasionManager().isInvasionMob(e.getEntity())) {
            return;
        }
        MonsterStats ms = mi.getStats();
        if(ms == null) return;
        PlayerState ps =RPG_Server.getInstance().getPlayerStateManager().getState(killer.getUniqueId());
        if(ps == null ) return;
        int moblevel = mi.getStats().getLevel();
        if (!MonsterLevelRange.isWithin(ps, moblevel)) return;

        trySpawnItemFirework(killer, loc);
    }

    /**
     * 몹 다이 이벤트에서 호출하는 함수
     * ex) trySpawnItemFirework(killer, mob.getLocation());
     */
    public void trySpawnItemFirework(Player killer, Location mobLoc) {
        if (killer == null || mobLoc == null) return;

        org.y0x79min.rPG_Server.QuestManager questManager = RPG_Server.getInstance().getQuestManager();
        boolean questFirework = questManager != null
                && questManager.isCurrentQuest(
                killer,
                org.y0x79min.rPG_Server.QuestManager.QuestAction.RESOURCE_FIREWORK_STAGE
        );

        PlayerState state = RPG_Server.getInstance().getPlayerStateManager().getState(killer.getUniqueId());
        // 최초 발생 확률에만 행운을 적용하며, 이후 연쇄 단계 확률에는 적용하지 않는다.
        if (!questFirework && !LuckUtil.rollPercent(state, 1.0)) {
            return;
        }

        Material rewardType = questFirework ? Material.GOLD_INGOT : DedicatedEnhanceResource.material(pickRewardResource());
        Location center = mobLoc.clone().add(0, 0.5, 0);

        runStage(1, killer, center, rewardType, questFirework);
    }

    /**
     * 구리, 철, 금, 다이아, 네더라이트 중 하나 선택 (30,30,30,8,2%)
     */
    public EnhanceInfo.Res pickRewardResource() {
        double r = random.nextDouble() * 100.0;

        if (r < 30.0) {
            return EnhanceInfo.Res.LEATHER;
        } else if (r < 50.0) {
            return EnhanceInfo.Res.COPPER;
        } else if (r < 70.0) {
            return EnhanceInfo.Res.IRON;
        } else if (r < 90.0) {
            return EnhanceInfo.Res.GOLD;
        }  else if (r < 98.0) {
            return EnhanceInfo.Res.DIAMOND;
        }else {
            return EnhanceInfo.Res.NETHER;
        }
    }

    /**
     * 단계별 연쇄 처리
     */
    private void runStage(int stage, Player killer, Location loc, Material type) {
        runStage(stage, killer, loc, type, false);
    }

    private void runStage(int stage, Player killer, Location loc, Material type, boolean forceQuestFirework) {
        if (stage < 1 || stage > 5) return;
        if (killer == null || !killer.isOnline()) return;

        org.y0x79min.rPG_Server.QuestManager questManager = RPG_Server.getInstance().getQuestManager();
        boolean questFirework = forceQuestFirework
                || (questManager != null
                && questManager.isCurrentQuest(
                killer,
                org.y0x79min.rPG_Server.QuestManager.QuestAction.RESOURCE_FIREWORK_STAGE
        ));

        // 단계별 폭죽(이펙트) 먼저
        spawnStageFireworks(stage, loc);
        if (questFirework && questManager != null) {
            questManager.progress(killer, org.y0x79min.rPG_Server.QuestManager.QuestAction.RESOURCE_FIREWORK_STAGE);
        }

        // 단계별로 "날아가는 시간" 후에 아이템 뿌리기
        long flightDelayTicks = 2L;

        int amount;
        switch (stage) {
            case 1 -> amount = 10;
            case 2 -> amount = 20;
            case 3 -> amount = 30;
            case 4 -> amount = 50;
            case 5 -> amount = 100;
            default -> amount = 0;
        }

        if (amount > 0) {
            long finalFlightDelayTicks = flightDelayTicks;
            plugin.getServer().getScheduler().runTaskLater(
                    plugin,
                    () -> spawnRewardItems(killer, loc, type, amount),
                    finalFlightDelayTicks
            );
        }

        // 다음 단계 확률
        int maxStage = questFirework ? 4 : 5;
        if (stage >= maxStage) return;

        double nextChance;
        if (questFirework) {
            nextChance = 1.0;
        } else {
            switch (stage) {
                case 1 -> nextChance = 0.5;  // 50%
                case 2 -> nextChance = 0.5;  // 40%
                case 3 -> nextChance = 0.5;  // 30%
                case 4 -> nextChance = 0.5;  // 20%
                default -> nextChance = 0.0;
            }
        }

        // 1초 후 다음 단계 판정
        plugin.getServer().getScheduler().runTaskLater(plugin, () -> {
            if (!killer.isOnline()) return;
            if (random.nextDouble() < nextChance) {
                runStage(stage + 1, killer, loc, type, questFirework);
            }
        }, (stage+1)*10L);
    }

    /**
     * 단계별 폭죽 이펙트
     */
    private void spawnStageFireworks(int stage, Location base) {
        World world = base.getWorld();
        if (world == null) return;

        double flySeconds=0.1;

        // 단계별 구성
        if (stage >= 1) {
            // 흰색 분출폭발
            spawnFirework(world, base, Color.WHITE, FireworkEffect.Type.BURST, flySeconds);
        }
        if (stage >= 2) {
            // 하늘색 분출폭발 추가
            spawnFirework(world, base, Color.AQUA, FireworkEffect.Type.BURST, flySeconds);
        }
        if (stage >= 3) {
            // 노랑색 별폭발
            spawnFirework(world, base, Color.YELLOW, FireworkEffect.Type.STAR, flySeconds+0.1);
        }
        if (stage >= 4) {
            // 연두색 작은 구형 폭발
            spawnFirework(world, base, Color.LIME, FireworkEffect.Type.BALL, flySeconds+0.1);
        }
        if (stage >= 5) {
            // 붉은색 큰 구형 폭발
            spawnFirework(world, base, Color.RED, FireworkEffect.Type.BALL_LARGE, flySeconds+0.1);
        }
    }

    private void spawnFirework(World world, Location loc, Color color, FireworkEffect.Type type, double flySeconds) {
        Firework firework = world.spawn(loc, Firework.class, fw -> {
            FireworkMeta meta = fw.getFireworkMeta();
            FireworkEffect effect = FireworkEffect.builder()
                    .withColor(color)
                    .with(type)
                    .flicker(true)
                    .trail(true)
                    .build();
            meta.clearEffects();
            meta.addEffect(effect);
            meta.setPower(0); // 파워는 0, 실제 폭발은 직접 detonate
            fw.setFireworkMeta(meta);

            fw.setShotAtAngle(false);
            fw.setVelocity(new Vector(0, 0.8, 0)); // 위로 날아가게
        });

        long delay = Math.max(1L, Math.round(flySeconds * 20.0));
        plugin.getServer().getScheduler().runTaskLater(plugin, firework::detonate, delay);
    }

    /**
     * 아이템 뿌리기 + 1.5초 뒤부터 플레이어에게 끌려가는 로직 시작
     */
    private void spawnRewardItems(Player killer, Location center, Material type, int amount) {
        World world = center.getWorld();
        if (world == null) return;

        for (int i = 0; i < amount; i++) {
            ItemStack stack = new ItemStack(type, 1);
            Item item = world.dropItem(center, stack);

            item.addScoreboardTag(TAG_REWARD);
            item.addScoreboardTag(TAG_LOCKED);

            // 환경에 의한 파괴 방지용 (지원되는 서버면)
            try {
                item.setInvulnerable(true);
            } catch (NoSuchMethodError ignored) {
            }

            // 처음엔 아무도 못 줍게 (pickupDelay + 이벤트 둘 다로 막음)
            item.setPickupDelay(Integer.MAX_VALUE);

            // 랜덤 방향 + 위쪽 힘 (3~5블록 정도 날아가게 대충 설정)
            double vx = randomRange(-0.4, 0.4);
            double vz = randomRange(-0.4, 0.4);
            double vy = randomRange(0.7, 1.0);
            item.setVelocity(new Vector(vx, vy, vz));

            // 1.5초 뒤부터 소유자에게 끌려가게 시작
            long homingDelay = 50L; // 1.5초
            plugin.getServer().getScheduler().runTaskLater(plugin,
                    () -> startHoming(item, killer),
                    homingDelay);
            spawnOwnerText(item, killer);
        }
    }

    private void spawnOwnerText(Item item, Player killer) {
        String nick = RPG_Server.getInstance().getPlayerInfoManager().getDisplayNickname(killer);
        TextDisplay td = item.getWorld().spawn(item.getLocation().add(0, 0.35, 0), TextDisplay.class);
        td.text(net.kyori.adventure.text.Component.text("소유자: " + nick));
        td.setBillboard(Display.Billboard.CENTER);
        td.setSeeThrough(true);
        td.setTransformation(new Transformation(
                new Vector3f(0, 0, 0),
                new Quaternionf(),
                new Vector3f(0.25f, 0.25f, 0.25f),
                new Quaternionf()
        ));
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

    private double randomRange(double min, double max) {
        return min + (max - min) * random.nextDouble();
    }

    /**
     * 아이템이 플레이어 쪽으로 날아가게 만드는 반복 태스크
     */
    private void startHoming(Item item, Player killer) {
        if (item == null || !item.isValid() || killer == null || !killer.isOnline()) return;

        // 이 시점부터는 처치자만 줍게 설정
        item.removeScoreboardTag(TAG_LOCKED);
        item.setPickupDelay(0);
        try {
            item.setOwner(killer.getUniqueId());
        } catch (NoSuchMethodError ignored) {
        }

        new BukkitRunnable() {
            int lifeTicks = 20 * 10; // 최대 10초 정도만 동작

            @Override
            public void run() {
                if (lifeTicks-- <= 0) {
                    cancel();
                    return;
                }
                if (!item.isValid() || item.isDead()) {
                    cancel();
                    return;
                }
                if (killer == null || !killer.isOnline()) {
                    cancel();
                    return;
                }

                Location itemLoc = item.getLocation();
                Location targetLoc = killer.getLocation().clone().add(0, 1.0, 0); // 가슴 높이 정도로
                if (itemLoc.getWorld() == null
                        || targetLoc.getWorld() == null
                        || !itemLoc.getWorld().equals(targetLoc.getWorld())) {
                    cancel();
                    return;
                }
                double distance = itemLoc.distance(targetLoc);

                // 0.3블록 이내면 더 이상 강제로 끌어당기지 않음
                if (distance <= 0.3) {
                    cancel();
                    return;
                }

                Vector dir = targetLoc.toVector().subtract(itemLoc.toVector());
                if (dir.lengthSquared() == 0) return;

                double speed = 2;
                Vector vel = dir.normalize().multiply(speed);
                item.setVelocity(vel);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /**
     * 아이템 픽업 제어: 보상 아이템은 항상 처치한 플레이어만 먹을 수 있게
     */
    @EventHandler
    public void onPickup(EntityPickupItemEvent event) {
        Item item = event.getItem();
        Entity entity = event.getEntity();

        if (!item.getScoreboardTags().contains(TAG_REWARD)) {
            return;
        }

        // 아직 락 상태면 무조건 막기
        if (item.getScoreboardTags().contains(TAG_LOCKED)) {
            event.setCancelled(true);
            return;
        }

        if (!(entity instanceof Player player)) {
            event.setCancelled(true);
            return;
        }

        UUID owner = null;
        try {
            owner = item.getOwner();
        } catch (NoSuchMethodError ignored) {
        }

        // owner가 설정돼 있으면 owner만, 없으면 안전하게 막기
        if (owner == null || !owner.equals(player.getUniqueId())) {
            event.setCancelled(true);
        }
    }
}
