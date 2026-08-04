package org.y0x79min.rPG_Server.mobs;

import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitRunnable;
import org.y0x79min.rPG_Server.AchievementManager;
import org.y0x79min.rPG_Server.MonsterLevelRange;
import org.y0x79min.rPG_Server.OwnedDropUtil;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.PlayerStateManager;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.boss.BossRegionManager;
import org.y0x79min.rPG_Server.bosschallenge.skills.PoisonWitchFrogSummonSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.PoisonWitchGlowSquidHealSkill;
import org.y0x79min.rPG_Server.bosschallenge.skills.ThirdJobWitherSkeletonSummonSkill;
import org.y0x79min.rPG_Server.mobs.skills.FieldBossSummonUtil;

import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class MonsterDeathListener implements Listener {

    private final MonsterManager monsterManager;
    private final MobTags tags;
    private final PlayerStateManager playerStateManager;
    private final BossRegionManager bossRegionManager;
    private final RPG_Server plugin;

    // 레벨차 보상 허용 범위
    // 최대 체력의 20% 이상 딜해야 보상 후보
    private final double thresholdInt = 0.20;

    private static final long REWARD_PROTECT_MILLIS = 60_000L;
    private final OwnedDropUtil ownedDropUtil;

    public MonsterDeathListener(
            MonsterManager monsterManager,
            MobTags tags,
            PlayerStateManager playerStateManager,
            BossRegionManager bossRegionManager,
            RPG_Server plugin) {
        this.monsterManager = monsterManager;
        this.tags = tags;
        this.playerStateManager = playerStateManager;
        this.bossRegionManager = bossRegionManager;
        this.plugin = plugin;
        this.ownedDropUtil = new OwnedDropUtil(plugin);
    }

    @EventHandler
    public void onDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        Entity dead = event.getEntity();

        // 몹스포너 방지
        plugin.getMobSpawner().removeNaturalSpawnRecord(entity);

        if (entity instanceof TropicalFish) {
            event.getDrops().clear();
            event.getDrops().add(new ItemStack(Material.TROPICAL_FISH, 1));
        }

        // 경험치 구슬 드랍 금지
        event.setDroppedExp(0);

        if (plugin.getPartyQuestManager() != null && plugin.getPartyQuestManager().handleQuestMobDeath(event)) {
            return;
        }

        MonsterInstance inst = monsterManager.getInstance(dead);
        if (dead.getScoreboardTags().contains(ThirdJobWitherSkeletonSummonSkill.SUMMON_TAG)) {
            event.getDrops().clear();
            if (inst != null) {
                cleanupMonsterSkills(inst);
                monsterManager.removeInstance(dead);
            }
            return;
        }
        if (dead.getScoreboardTags().contains(PoisonWitchGlowSquidHealSkill.SUMMON_TAG)
                || dead.getScoreboardTags().contains(PoisonWitchFrogSummonSkill.SUMMON_TAG)) {
            event.getDrops().clear();
            event.setDroppedExp(0);
            if (inst != null) {
                cleanupMonsterSkills(inst);
                monsterManager.removeInstance(dead);
            }
            return;
        }
        if (FieldBossSummonUtil.isMarked(plugin, entity)) {
            if (inst != null) {
                cleanupMonsterSkills(inst);
                monsterManager.removeInstance(dead);
            }
            giveFieldBossSummonExp(entity, inst);
            return;
        }
        if (plugin.getVanillaTreasureSpiderManager() != null
                && plugin.getVanillaTreasureSpiderManager().isTreasureSpider(entity)) {
            event.getDrops().clear();
            event.setDroppedExp(0);
            if (inst != null) {
                cleanupMonsterSkills(inst);
                monsterManager.removeInstance(dead);
            }
            return;
        }
        if (inst == null)
            return;

        cleanupMonsterSkills(inst);

        // 죽음 이벤트가 들어온 순간부터 커스텀 몹 시스템에서 먼저 제거
        monsterManager.removeInstance(dead);

        // 혹시 죽음 이벤트 후에도 엔티티가 살아있는 이상상태면 강제 제거
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (entity.getHealth() > 0) {
                plugin.getLogger().warning("[DeathFix] 버그몹 제거");
                dead.remove();
                monsterManager.removeInstance(dead);
            }
        }, 10L);
        MonsterStats stats = inst.getStats();
        if (stats == null)
            return;

        double maxHp = stats.getMaxHp();

        if (maxHp > 0) {

            double totalExp = stats.getExperience() * getExpMultiplier(dead, stats);

            double threshold = maxHp * thresholdInt;

            /*
             * 드랍템 소유자 선정:
             * 1. 플레이어 상태 있음
             * 2. 플레이어가 몹보다 21레벨 이상 높으면 전리품 제외
             * 3. 최대 체력의 20% 이상 딜
             * 4. 그중 가장 많은 데미지를 넣은 1명
             */
            UUID topDropOwner = null;
            double topDamage = -1.0;

            UUID topKillCreditOwner = null;
            double topKillCreditDamage = -1.0;

            for (Map.Entry<UUID, Double> e : inst.getDamageByPlayer().entrySet()) {
                UUID uuid = e.getKey();

                PlayerState ps = playerStateManager.getState(uuid);
                if (ps == null)
                    continue;

                double dmg = e.getValue() == null ? 0.0 : e.getValue();
                if (dmg < threshold)
                    continue;

                if (canReceiveLoot(ps, stats) && dmg > topDamage) {
                    topDamage = dmg;
                    topDropOwner = uuid;
                }

                if (isWithinRewardLevelRange(ps, stats) && dmg > topKillCreditDamage) {
                    topKillCreditDamage = dmg;
                    topKillCreditOwner = uuid;
                }
            }

            if (topDropOwner != null) {
                // 일반몹 전리품은 60초 소유권
                for (ItemStack item : event.getDrops()) {
                    ownedDropUtil.tagOwner(item, topDropOwner, 60);
                }

                Bukkit.getScheduler().runTaskLater(plugin, () -> markRewardDroppedItems(dead.getLocation()), 1L);
            } else {
                event.getDrops().clear();
            }

            // 적대적 몹 처치 진행도는 공용 레벨범위 기준으로 인정
            // 시련의탑 몹은 출석/헌터 업적/초보자 사냥 퀘스트 카운트에서 제외
            if (topKillCreditOwner != null && getExpMultiplier(entity, stats) >= 1.0 && !isTowerMonster(dead)) {
                Player ownerPlayer = Bukkit.getPlayer(topKillCreditOwner);

                if (ownerPlayer != null && ownerPlayer.isOnline()
                        && plugin.getAttendanceManager() != null) {
                    plugin.getAttendanceManager().handleMonsterDeathForAttendance(ownerPlayer, inst);
                }

                // 사냥 업적은 UUID 기준으로 처리
                // 온라인/오프라인 처리 가능한 addProgressByKey(UUID, key, amount) 기준
                plugin.getPlayerStateManager()
                        .getAchievementManager()
                        .addProgressByKey(
                                topKillCreditOwner,
                                AchievementManager.PROGRESS_MONSTER_KILL,
                                1);

                if (ownerPlayer != null && plugin.getQuestManager() != null) {
                    plugin.getQuestManager().progress(
                            ownerPlayer,
                            org.y0x79min.rPG_Server.QuestManager.QuestAction.HOSTILE_MONSTER_KILL);
                }

                if (ownerPlayer != null
                        && plugin.getMonsterInvasionManager() != null
                        && !plugin.getMonsterInvasionManager().isInvasionMob(entity)) {
                    plugin.getMonsterInvasionManager().tryStartFromKill(ownerPlayer, stats);
                }
            }

            // EXP 지급
            for (Map.Entry<UUID, Double> e : inst.getDamageByPlayer().entrySet()) {
                UUID uuid = e.getKey();

                PlayerState ps = playerStateManager.getState(uuid);
                if (ps == null)
                    continue;
                if (!canReceiveExp(ps, stats))
                    continue;

                Player p = Bukkit.getPlayer(uuid);
                if (p == null || !p.isOnline())
                    continue;

                if (totalExp != 0) {
                    double dmg = e.getValue() == null ? 0.0 : e.getValue();
                    if (dmg < threshold)
                        continue;

                    double ratio = dmg / maxHp;
                    int give = (int) Math.round(totalExp * ratio);
                    if (give <= 0)
                        continue;
                    int finalGive = calculateMonsterKillExp(ps, stats, give);
                    if (finalGive <= 0)
                        continue;

                    spawnRisingExpTextForPlayer(
                            p,
                            dead.getLocation().clone(),
                            "§aEXP §f§l+" + finalGive);

                    playerStateManager.addFixedExp(p, finalGive);
                }
            }
        }

        // 보스 소울/리스폰 처리
        if (stats.isBoss() && dead instanceof LivingEntity le) {
            bossRegionManager.handleBossDeath(le, inst);
        }
    }

    private boolean isTowerMonster(Entity entity) {
        return entity != null
                && entity.getWorld() != null
                && "InfiniteTowerWorld".equalsIgnoreCase(entity.getWorld().getName());
    }

    private void giveFieldBossSummonExp(LivingEntity entity, MonsterInstance inst) {
        Player killer = entity.getKiller();
        if ((killer == null || !killer.isOnline()) && inst != null) {
            UUID topDamager = null;
            double topDamage = -1.0;
            for (Map.Entry<UUID, Double> entry : inst.getDamageByPlayer().entrySet()) {
                double damage = entry.getValue() == null ? 0.0 : entry.getValue();
                if (damage > topDamage) {
                    topDamage = damage;
                    topDamager = entry.getKey();
                }
            }
            if (topDamager != null) {
                killer = Bukkit.getPlayer(topDamager);
            }
        }
        if (killer == null || !killer.isOnline())
            return;

        PlayerState state = playerStateManager.getState(killer.getUniqueId());
        int gained = calculateExpGainOnly(state, 1);
        if (gained <= 0)
            return;
        spawnRisingExpTextForPlayer(
                killer,
                entity.getLocation().clone(),
                "§aEXP §f§l+" + gained);
        playerStateManager.addFixedExp(killer, gained);
    }

    private boolean canReceiveExp(PlayerState ps, MonsterStats stats) {
        if (ps == null || stats == null)
            return false;

        int playerLevel = ps.getLevel();
        int monsterLevel = stats.getLevel();

        // 낮은 몹은 레벨차가 많이 나도 경험치 지급
        if (monsterLevel <= playerLevel)
            return true;

        // 높은 몹은 기존 레벨범위 안일 때만 경험치 지급
        // 예: +10까지 허용, +11부터 쩔 방지
        return MonsterLevelRange.isWithin(ps, stats);
    }

    private boolean canReceiveLoot(PlayerState ps, MonsterStats stats) {
        if (ps == null || stats == null)
            return false;

        int playerLevel = ps.getLevel();
        int monsterLevel = stats.getLevel();

        // 높은 몹은 레벨차가 많이 나도 드랍 지급
        if (monsterLevel >= playerLevel)
            return true;

        // 낮은 몹은 기존 레벨범위 안일 때만 드랍 지급
        return MonsterLevelRange.isWithin(ps, stats);
    }

    private boolean isWithinRewardLevelRange(PlayerState ps, MonsterStats stats) {
        if (ps == null || stats == null)
            return false;

        // 업적/출석/퀘스트 처치 카운트는 너무 널널하면 악용될 수 있어서
        // 일단 기존 레벨범위 유지 추천
        return MonsterLevelRange.isWithin(ps, stats);
    }

    private double getExpMultiplier(Entity entity, MonsterStats stats) {
        // 보스는 무조건 100%
        if (stats != null && stats.isBoss()) {
            return 1.0;
        }

        // 일반 적대 몬스터는 100%
        if (entity instanceof Monster || entity instanceof IronGolem) {
            return 1.0;
        }

        // 선공/공격성 동물 취급: 100%
        if (entity instanceof Hoglin
                || entity instanceof Zoglin) {
            return 1.0;
        }

        // 중립/조건부 공격성: 50%
        if (entity instanceof Wolf
                || entity instanceof PolarBear
                || entity instanceof Bee
                || entity instanceof Goat
                || entity instanceof Llama
                || entity instanceof TraderLlama
                || entity instanceof Dolphin
                || entity instanceof Panda) {
            return 0.3;
        }
        return 0.05;
        /*
         * // 완전 무공격성 동물/물고기: 5%
         * if (entity instanceof Animals || entity instanceof org.bukkit.entity.Fish) {
         * return 0.05;
         * }
         *
         * // 그 외 커스텀 LivingEntity는 기본 100%로 둘지, 5%로 둘지 선택
         * // 네 몹 시스템이면 커스텀 몹일 가능성이 있으니까 일단 100% 추천
         * return 0.05;
         */
    }

    private int calculateMonsterKillExp(PlayerState ps, MonsterStats stats, int baseExp) {
        if (ps == null || stats == null || baseExp <= 0)
            return 0;
        double higherLevelBonus = MonsterLevelRange.higherLevelExpMultiplier(ps.getLevel(), stats.getLevel());
        return calculateExpGainOnly(ps, (int) Math.round(baseExp * higherLevelBonus));
    }

    private int calculateExpGainOnly(PlayerState ps, int baseExp) {
        if (ps == null || baseExp <= 0)
            return 0;
        double rate = ps.getExpGain() / 100.0;
        if (rate <= 0)
            rate = 1.0;
        return Math.max(0, (int) Math.round(baseExp * rate));
    }

    private void spawnRisingExpTextForPlayer(Player viewer, Location loc, String text) {
        World world = loc.getWorld();
        if (world == null)
            return;

        world.spawn(loc, org.bukkit.entity.TextDisplay.class, td -> {
            td.text(LegacyComponentSerializer.legacySection().deserialize(text));
            td.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
            td.setShadowed(true);
            td.setSeeThrough(true);
            td.setAlignment(org.bukkit.entity.TextDisplay.TextAlignment.CENTER);
            td.setLineWidth(220);

            // viewer 한 명에게만 보이게
            td.setVisibleByDefault(false);
            viewer.showEntity(plugin, td);

            new BukkitRunnable() {
                int lived = 0;

                @Override
                public void run() {
                    if (!td.isValid() || !viewer.isOnline()) {
                        if (td.isValid())
                            td.remove();
                        cancel();
                        return;
                    }

                    td.teleport(td.getLocation().add(
                            ThreadLocalRandom.current().nextDouble(-0.01, 0.01),
                            0.035,
                            ThreadLocalRandom.current().nextDouble(-0.01, 0.01)));

                    lived++;
                    if (lived >= 20) {
                        td.remove();
                        cancel();
                    }
                }
            }.runTaskTimer(plugin, 0L, 1L);
        });
    }

    private void spawnFixedNoticeTextForPlayer(Player viewer, Location loc, String text) {
        World world = loc.getWorld();
        if (world == null)
            return;

        world.spawn(loc, org.bukkit.entity.TextDisplay.class, td -> {
            td.text(LegacyComponentSerializer.legacySection().deserialize(text));
            td.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
            td.setShadowed(true);
            td.setSeeThrough(true);
            td.setAlignment(org.bukkit.entity.TextDisplay.TextAlignment.CENTER);
            td.setLineWidth(260);

            // viewer 한 명에게만 보이게
            td.setVisibleByDefault(false);
            viewer.showEntity(plugin, td);

            new BukkitRunnable() {
                int lived = 0;

                @Override
                public void run() {
                    if (!td.isValid() || !viewer.isOnline()) {
                        if (td.isValid())
                            td.remove();
                        cancel();
                        return;
                    }

                    lived++;
                    if (lived >= 40) {
                        td.remove();
                        cancel();
                    }
                }
            }.runTaskTimer(plugin, 0L, 1L);
        });
    }

    @EventHandler(ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player))
            return;

        if (!ownedDropUtil.canPickup(player, event.getItem(), true)) {
            event.setCancelled(true);
        }
    }

    private void markRewardDroppedItems(Location center) {
        if (center == null || center.getWorld() == null)
            return;

        for (Entity entity : center.getWorld().getNearbyEntities(center, 2.5, 2.5, 2.5)) {
            if (!(entity instanceof Item itemEntity))
                continue;
            if (!ownedDropUtil.isOwned(itemEntity.getItemStack()))
                continue;

            ownedDropUtil.attachOwnerTextFromTags(itemEntity);
        }
    }

    @EventHandler
    public void onMount(EntityMountEvent event) {
        Entity rider = event.getEntity();
        Entity mount = event.getMount();

        if (!(rider instanceof Player player))
            return;
        if (player.getGameMode() == GameMode.SPECTATOR)
            return;
        if (!(mount instanceof SkeletonHorse horse))
            return;

        MonsterInstance inst = monsterManager.getInstance(horse);
        if (inst == null)
            return;
        if (inst.getStats() == null)
            return;

        boolean isBoss = false;
        try {
            isBoss = inst.getStats().isBoss();
        } catch (Exception ignored) {
            try {
                isBoss = inst.getStats().isBoss();
            } catch (Exception ignored2) {
                // 네 stats 구조에 맞게 여기만 맞추면 됨
            }
        }

        if (!isBoss)
            return;

        event.setCancelled(true);
        player.sendActionBar(net.kyori.adventure.text.Component.text("보스는 탑승할 수 없습니다.")
                .color(net.kyori.adventure.text.format.NamedTextColor.RED));
    }

    private void cleanupMonsterSkills(MonsterInstance inst) {
        if (inst == null || inst.getSkills() == null)
            return;

        for (MonsterSkill skill : inst.getSkills()) {
            if (skill == null)
                continue;
            try {
                skill.cleanup(inst);
            } catch (Exception ex) {
                plugin.getLogger().warning("[MonsterSkill] cleanup 실패: " + skill.getId() + " - " + ex.getMessage());
            }
        }
    }
}
