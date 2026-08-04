package org.y0x79min.rPG_Server.mobs;

import com.destroystokyo.paper.entity.Pathfinder;
import com.destroystokyo.paper.event.entity.CreeperIgniteEvent;
import com.destroystokyo.paper.event.entity.EntityAddToWorldEvent;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import io.papermc.paper.event.player.PlayerToggleEntityAgeLockEvent;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.ExplosionPrimeEvent;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.Plugin;
import org.bukkit.persistence.PersistentDataType;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.mobs.skills.FieldBossSummonUtil;
import org.y0x79min.rPG_Server.mobs.skills.MiniCreeperSummonSkill;

import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class MobSpawner implements Listener {

    private final RPG_Server plugin;
    private final MonsterManager monsterManager;
    private final MobTags tags;

    public static final double BLOCKS_PER_LEVEL = 100.0;

    private int nether_level = 30;
    private int ender_level = 100;
    public double mobspawnLevel = BLOCKS_PER_LEVEL;
    // 기준점 (0, 0, 0) – 월드는 일단 첫 월드로 가정
    private final World baseWorld;
    private final Location baseLocation;

    // 몬스터팜방지
    // 청크 섹션당 자연/스포너 몹 최대 기록 수
    private static final int MAX_TRACKED_MOBS_PER_CHUNK_SECTION = 5;

    // 살아있는 채 오래 방치된 자연/스포너 몹 정리 시간
    private static final long NATURAL_SPAWN_DESPAWN_MS = 60L * 10L * 1000L;

    // 몹이 죽은 뒤 슬롯이 다시 열리기까지 걸리는 시간
    private static final long NATURAL_SPAWN_SLOT_COOLDOWN_MS = 60L * 1000L * 10L; // 10분

    // 몹 PDC에 저장되는 생성 위치 키
    private final NamespacedKey NATURAL_SPAWN_KEY;
    private final NamespacedKey ISLAND_WORKER_OWNER_KEY;
    private final NamespacedKey ISLAND_WORKER_TYPE_KEY;

    // 청크 PDC에 저장되는 section별 몹 목록 키 접두사
    private static final String NATURAL_SPAWN_CHUNK_KEY_PREFIX = "natural_mobs_s";

    public MobSpawner(RPG_Server plugin, MonsterManager monsterManager) {
        this.plugin = plugin;
        this.monsterManager = monsterManager;
        this.tags = new MobTags(plugin);

        this.NATURAL_SPAWN_KEY = new NamespacedKey(plugin, "natural_spawn");
        this.ISLAND_WORKER_OWNER_KEY = new NamespacedKey(plugin, "worker_owner");
        this.ISLAND_WORKER_TYPE_KEY = new NamespacedKey(plugin, "worker_type");

        // 기준 월드/좌표 – 필요에 따라 바꿔도 됨
        this.baseWorld = Bukkit.getWorlds().get(0);
        this.baseLocation = new Location(baseWorld, 0.0, 0.0, 0.0);

        Bukkit.getScheduler().runTask(plugin, this::lockLoadedSulfurCubeGrowth);
    }

    /**
     * 몹에 PDC 태그/스탯 세팅 (외부에서 직접 호출하고 싶을 때도 사용가능)
     */
    public MonsterInstance setupMonster(LivingEntity entity, int level, boolean boss) {
        return setupMonster(entity, level, boss, false);
    }

    public MonsterInstance setupMonster(LivingEntity entity, int level, boolean boss, boolean infini) {
        // 1. 기본 스탯(마크 원래 값) 읽기
        if (shouldRemoveFromIsland(entity)) {
            removeEntityNextTick(entity);
            return null;
        }

        AttributeInstance maxHealthAttr = entity.getAttribute(Attribute.MAX_HEALTH);
        double baseMaxHp = (maxHealthAttr != null) ? maxHealthAttr.getBaseValue() : 20.0;
        if (boss) {
            baseMaxHp = switch (entity.getType()) {
                case SILVERFISH -> 30.0;
                case SKELETON_HORSE -> 30.0;
                default -> baseMaxHp;
            };
        }
        AttributeInstance atkAttr = entity.getAttribute(Attribute.ATTACK_DAMAGE);
        double baseAtk = (atkAttr != null) ? atkAttr.getBaseValue() : 2.0;

        AttributeInstance moveAttr = entity.getAttribute(Attribute.MOVEMENT_SPEED);
        double baseMove = (moveAttr != null) ? moveAttr.getBaseValue() : 0.25;

        // 2. 레벨 기반 스탯 계산
        // 체력: 1레벨은 기본, 이후 레벨마다 10% 복리

        double hpScaleBase = switch (entity.getType()) {
            // 요청한 몹별 보정 기준 체력
            case ENDERMAN -> 30.0; // 30 / 20 = 1.5배
            case IRON_GOLEM -> 60.0; // 60 / 20 = 3배
            case WARDEN -> 100.0; // 100 / 20 = 5배
            case ELDER_GUARDIAN -> 50.0; // 50 / 20 = 2.5배
            case PIGLIN_BRUTE -> 40.0; // 40 / 20 = 2배
            case RAVAGER -> 60.0; // 60 / 20 = 3배
            case CREAKING -> 30.0; // 30 / 20 = 1.5배

            // 나머지는 원래 마크 기본 체력 사용
            default -> baseMaxHp;
        };

        // 몹체력,몬스터체력,
        // 좀비기준 기초체력 배율
        // 단, 체력 1 같은 애들이 너무 약해지는 걸 막기 위해 최소 배율은 1/5 = 0.2
        double hpScale = Math.max(hpScaleBase / 20.0, 0.2);

        double maxHp;

        if (infini) {
            int inifiniHP = 50 * level;
            if (level > 3)
                inifiniHP = 100 * level;
            if (level > 5)
                inifiniHP = 300 * level;
            if (level > 10)
                inifiniHP = 500 * level;
            if (level > 15)
                inifiniHP = 1000 * level;
            if (level > 20)
                inifiniHP = 5000 * level;
            if (level > 30)
                inifiniHP = 10000 * level;
            if (level > 35)
                inifiniHP = 50000 * level;
            if (level > 40)
                inifiniHP = 100000 * level;
            if (level > 45)
                inifiniHP = 500000 * level;
            if (level > 50)
                inifiniHP = 1000000 * level;
            if (level > 60)
                inifiniHP = 3000000 * level;

            maxHp = inifiniHP;
        } else {
            int hpLevel = Math.max(1, Math.min(level, 120));

            int[] hpLevels = {
                    1, 5, 10, 15, 20, 25, 30, 35, 40, 45, 50, 55, 60
            };

            double[] hpValues = {
                    20.0, // 1
                    40.0, // 5
                    100.0, // 10
                    300.0, // 15
                    600.0, // 20
                    2000.0, // 25
                    10000.0, // 30
                    30000.0, // 35
                    80000.0, // 40
                    200000.0, // 45
                    400000.0, // 50
                    700000.0, // 55
                    1000000.0 // 60
            };

            double base20Hp = 20.0;

            // 60레벨 이후는 10레벨당 2배
            // 단, 일반/보스 몹은 120레벨 이후 체력 증가 없음
            if (hpLevel >= 60) {
                base20Hp = 800000.0 * Math.pow(2.0, (hpLevel - 60) / 10.0);
            } else {
                for (int i = 0; i < hpLevels.length - 1; i++) {
                    int fromLv = hpLevels[i];
                    int toLv = hpLevels[i + 1];

                    if (hpLevel >= fromLv && hpLevel <= toLv) {
                        double fromHp = hpValues[i];
                        double toHp = hpValues[i + 1];

                        double progress = (hpLevel - fromLv) / (double) (toLv - fromLv);
                        base20Hp = fromHp * Math.pow(toHp / fromHp, progress);
                        break;
                    }
                }
            }

            maxHp = base20Hp * hpScale;

            if (boss) {
                maxHp *= 15;
            }
        }

        double curHp = maxHp;

        // 방어력: 레벨 * 10
        double defense = level * 2.0;
        if (infini)
            defense *= 3;
        else if (boss)
            defense *= 1.2;

        // 공격력:
        double attack;

        // 무한의탑은 기존 수치 그대로: baseAtk * level
        // 일반몹/보스몹은 새 성장식 적용
        if (infini) {
            attack = baseAtk * level;
        } else {
            if (level <= 10) {
                // 1레벨 = baseAtk
                // 10레벨까지 레벨당 30% 증가
                attack = baseAtk * (1.0 + ((level - 1) * 0.30));
            } else if (level <= 15) {
                // 10레벨 이후 15레벨까지는 레벨당 50% 증가
                attack = baseAtk * (1.0 + (9 * 0.30) + ((level - 10) * 0.80));
            } else {
                // 16레벨부터는 기존처럼 레벨 곱
                attack = baseAtk * level * Math.pow(1.03, level - 1);
            }
        }

        // infini 배율은 기존처럼 적용
        if (infini) {
            attack *= 2;

            // 무한의탑 1층만 공격력 절반
            if (level == 1) {
                attack *= 0.5;
            }
        }

        // boss 배율도 별도로 적용
        if (boss) {
            attack *= 3;
        }

        // 이동속도: 10 레벨당 1% 증가
        double moveSpeed = baseMove * (1.0 + 0.01 * (level / 10 - 1));
        if (infini)
            moveSpeed = baseMove * (1.0 + 0.01 * (level / 5 - 1));

        // 경험치: 레벨만큼
        int exp = level;
        if (infini)
            exp = 0;
        else if (boss)
            exp *= 10;

        MonsterStats stats = new MonsterStats(level, maxHp, curHp, defense, attack, moveSpeed, exp, boss);

        // 3. PDC 태그에 기록
        tags.setLevel(entity, level);
        tags.setMaxHp(entity, maxHp);
        tags.setCurHp(entity, curHp);
        tags.setDefense(entity, defense);
        tags.setAttack(entity, attack);
        tags.setMoveSpeed(entity, moveSpeed);
        tags.setExperience(entity, exp);
        tags.setBoss(entity, boss);
        if (boss) {
            entity.getPersistentDataContainer().set(
                    new NamespacedKey(plugin, "mob_is_boss"),
                    PersistentDataType.BYTE,
                    (byte) 1);
        }
        // 아이템은 나중에 셋업

        // 4. 실제 마인크래프트 체력/이속/공격력 적용
        if (maxHealthAttr != null) {
            maxHealthAttr.setBaseValue(3.0); // 항상 100 고정
            entity.setHealth(3.0);
        }
        /*
         * if (atkAttr != null) {
         * atkAttr.setBaseValue(attack);
         * }
         */

        if (moveAttr != null) {
            moveAttr.setBaseValue(moveSpeed);
        }

        // 5. MonsterInstance 생성 & 등록
        MonsterInstance inst = monsterManager.createInstance(entity, stats);
        MonsterNameUtil.updateHpBar(entity, stats);
        return inst;
    }

    // 팜유령펫방지
    private boolean shouldRemoveFromIsland(LivingEntity entity) {
        if (entity == null || entity instanceof Player)
            return false;

        World world = entity.getWorld();
        if (plugin.getIslandManager() == null || !plugin.getIslandManager().isIslandWorld(world)) {
            return false;
        }

        if (plugin.getPetSystemManager() != null
                && plugin.getPetSystemManager().isSummonedPet(entity)) {
            return false;
        }

        return !isIslandWorkerVillager(entity);
    }

    private void removeEntityNextTick(Entity entity) {
        if (entity == null || !entity.isValid())
            return;

        if (!plugin.isEnabled()) {
            entity.remove();
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (entity instanceof LivingEntity living && !shouldRemoveFromIsland(living)) {
                return;
            }
            if (entity.isValid()) {
                entity.remove();
            }
        });
    }

    private boolean isIslandWorkerVillager(LivingEntity entity) {
        if (!(entity instanceof Villager))
            return false;

        PersistentDataContainer pdc = entity.getPersistentDataContainer();
        if (pdc.has(ISLAND_WORKER_OWNER_KEY, PersistentDataType.STRING)
                && pdc.has(ISLAND_WORKER_TYPE_KEY, PersistentDataType.STRING)) {
            return true;
        }

        boolean hasOwnerTag = false;
        boolean hasTypeTag = false;
        for (String tag : entity.getScoreboardTags()) {
            if (tag.startsWith("rpg_worker_owner_"))
                hasOwnerTag = true;
            if (tag.equals("rpg_worker_type_lumberjack") || tag.equals("rpg_worker_type_farmer"))
                hasTypeTag = true;
            if (hasOwnerTag && hasTypeTag)
                return true;
        }

        return false;
    }

    // ==== 자연/인위적 소환 모두 감지해서 레벨 자동 설정 ====
    public int getLocationToLevel(LivingEntity ent) {
        return getLocationToLevel(ent.getLocation());
    }

    public int getLocationToLevel(Location loc) {
        Location levelOrigin = getLevelOrigin(loc.getWorld());
        double dx = loc.getX() - levelOrigin.getX();
        double dz = loc.getZ() - levelOrigin.getZ();

        // 수평 거리
        double distance = Math.sqrt(dx * dx + dz * dz);

        // 100블럭당 레벨 1, 예: 50 -> 1, 250 -> 3
        int baseLevel = (int) Math.floor(distance / mobspawnLevel) + 1;
        if (baseLevel < 1)
            baseLevel = 1;

        World world = loc.getWorld();
        if (world != null && plugin.getMiningWorldManager() != null) {
            if (plugin.getMiningWorldManager().isMiningNetherWorld(world)) {
                baseLevel += nether_level;
            } else if (plugin.getMiningWorldManager().isMiningEndWorld(world)) {
                baseLevel += ender_level;
            }
        }
        return baseLevel;
    }

    private Location getLevelOrigin(World world) {
        if (world != null
                && plugin.getMiningWorldManager() != null
                && plugin.getMiningWorldManager().isMiningWorld(world)) {
            return world.getSpawnLocation();
        }

        return baseLocation;
    }

    // 자연스폰
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onCreatureSpawn(CreatureSpawnEvent e) {
        LivingEntity ent = e.getEntity();
        lockSulfurCubeGrowth(ent);

        // 자연소환/스포너 소환만 청크 섹션 PDC 기록 제한 적용
        if (shouldTrackNaturalSpawn(e.getSpawnReason())) {
            if (!tryRegisterNaturalSpawnMob(ent)) {
                e.setCancelled(true);
                return;
            }

            // 해양 기념비에서 자연 생성되는 일반 가디언은 절반만 유지한다.
            // 추적 슬롯을 먼저 사망 처리하므로 제거된 가디언도 기존 쿨타임을 차지한다.
            if (shouldCullNaturalGuardian(ent, e.getSpawnReason())) {
                removeNaturalSpawnRecord(ent);

                e.setCancelled(true);
                return;
            }
        }

        // 몬스터팜 제한을 통과한 자연 생성 몹만 바이옴 희귀몹 추첨 대상으로 삼는다.
        if (plugin.getBiomeSoulManager() != null
                && plugin.getBiomeSoulManager().tryReplaceNaturalSpawn(e)) {
            releaseNaturalSpawnRecord(ent);
            return;
        }

        handleMobEnterWorld(ent);
    }

    public void removeNaturalSpawnRecord(LivingEntity entity) {
        if (entity == null)
            return;

        NaturalSpawnChunkData data = getNaturalSpawnChunkData(entity);
        if (data == null)
            return;

        markTrackedMobDeadInChunkPdc(entity.getUniqueId(), data);

        // 엔티티 쪽 PDC는 제거해도 됨.
        // 청크 PDC에는 deadAt이 남아서 설정된 쿨타임 동안 슬롯으로 유지됨.
        entity.getPersistentDataContainer().remove(NATURAL_SPAWN_KEY);
    }

    public void releaseNaturalSpawnRecord(LivingEntity entity) {
        if (entity == null)
            return;

        NaturalSpawnChunkData data = getNaturalSpawnChunkData(entity);
        if (data == null)
            return;

        removeTrackedMobFromChunkPdc(entity.getUniqueId(), data);
        entity.getPersistentDataContainer().remove(NATURAL_SPAWN_KEY);
    }

    private void markTrackedMobDeadInChunkPdc(UUID mobUuid, NaturalSpawnChunkData data) {
        World world = Bukkit.getWorld(data.worldName());
        if (world == null)
            return;

        // 원래 생성 청크를 강제로 로드하지 않음.
        if (!world.isChunkLoaded(data.chunkX(), data.chunkZ())) {
            return;
        }

        Chunk chunk = world.getChunkAt(data.chunkX(), data.chunkZ());
        NamespacedKey chunkKey = getNaturalSpawnChunkKey(data.sectionY());

        PersistentDataContainer chunkPdc = chunk.getPersistentDataContainer();
        String raw = chunkPdc.get(chunkKey, PersistentDataType.STRING);

        if (raw == null || raw.isBlank()) {
            chunkPdc.remove(chunkKey);
            return;
        }

        long now = System.currentTimeMillis();
        StringBuilder updated = new StringBuilder();

        String[] entries = raw.split(";");

        for (String entry : entries) {
            if (entry == null || entry.isBlank())
                continue;

            String[] parts = entry.split(":");
            if (parts.length < 2)
                continue;

            UUID uuid;
            long spawnAt;
            long deadAt = 0L;

            try {
                uuid = UUID.fromString(parts[0]);
                spawnAt = Long.parseLong(parts[1]);

                if (parts.length >= 3) {
                    deadAt = Long.parseLong(parts[2]);
                }
            } catch (IllegalArgumentException ex) {
                continue;
            }

            if (uuid.equals(mobUuid)) {
                deadAt = now;
            }

            if (!updated.isEmpty()) {
                updated.append(";");
            }

            updated.append(uuid).append(":").append(spawnAt).append(":").append(deadAt);
        }

        if (updated.isEmpty()) {
            chunkPdc.remove(chunkKey);
        } else {
            chunkPdc.set(chunkKey, PersistentDataType.STRING, updated.toString());
        }
    }

    private boolean shouldTrackNaturalSpawn(CreatureSpawnEvent.SpawnReason reason) {
        return reason == CreatureSpawnEvent.SpawnReason.NATURAL
                || reason == CreatureSpawnEvent.SpawnReason.SPAWNER
                || reason == CreatureSpawnEvent.SpawnReason.DEFAULT;
    }

    private boolean shouldCullNaturalGuardian(LivingEntity ent, CreatureSpawnEvent.SpawnReason reason) {
        return reason == CreatureSpawnEvent.SpawnReason.NATURAL
                && ent.getType() == EntityType.GUARDIAN
                && getNaturalSpawnChunkData(ent) != null
                && ThreadLocalRandom.current().nextBoolean();
    }

    private boolean tryRegisterNaturalSpawnMob(LivingEntity ent) {
        Location loc = ent.getLocation();
        World world = loc.getWorld();
        if (world == null)
            return true;

        // 마이닝 월드에서만 몬스터팜 방지 적용
        // 마이닝 오버월드/네더/엔더 포함 여부는 isMiningWorld(w) 안에서 처리
        if (!plugin.getMiningWorldManager().isMiningWorld(world)) {
            return true;
        }

        // 플레이어, 펫, 커스텀 낚시 물고기는 추적 제외
        if (!isTrackTargetLiving(ent)) {
            return true;
        }

        Chunk chunk = loc.getChunk();
        int sectionY = loc.getBlockY() >> 4;

        NamespacedKey chunkKey = getNaturalSpawnChunkKey(sectionY);
        PersistentDataContainer chunkPdc = chunk.getPersistentDataContainer();

        String raw = chunkPdc.get(chunkKey, PersistentDataType.STRING);

        // 죽은 슬롯 쿨타임 / 오래 방치된 살아있는 몹 기록 정리
        String cleaned = cleanupExpiredNaturalSpawnRecords(raw);

        int currentCount = countNaturalSpawnRecords(cleaned);
        if (currentCount >= MAX_TRACKED_MOBS_PER_CHUNK_SECTION) {
            if (cleaned.isBlank()) {
                chunkPdc.remove(chunkKey);
                if (ent.getType() == EntityType.GUARDIAN) {
                }
            } else {
                chunkPdc.set(chunkKey, PersistentDataType.STRING, cleaned);
            }
            return false;
        }

        long now = System.currentTimeMillis();

        String newEntry = ent.getUniqueId() + ":" + now + ":0";
        String updated = cleaned == null || cleaned.isBlank()
                ? newEntry
                : cleaned + ";" + newEntry;

        chunkPdc.set(chunkKey, PersistentDataType.STRING, updated);

        NaturalSpawnChunkData data = new NaturalSpawnChunkData(
                world.getName(),
                chunk.getX(),
                sectionY,
                chunk.getZ());

        setNaturalSpawnChunkData(ent, data);

        return true;
    }

    private boolean isTrackTargetLiving(LivingEntity ent) {
        if (ent instanceof Player)
            return false;

        if (plugin.getBiomeSoulManager() != null && plugin.getBiomeSoulManager().isRareMob(ent)) {
            return false;
        }

        if (tags.isBoss(ent) || FieldBossSummonUtil.isMarked(plugin, ent)) {
            return false;
        }

        // 소환된 펫이면 추적 제외
        if (plugin.getPetSystemManager() != null
                && plugin.getPetSystemManager().isSummonedPet(ent)) {
            return false;
        }

        // 커스텀 낚시 열대어면 추적 제외
        if (ent instanceof TropicalFish tf) {
            PersistentDataContainer pdc = tf.getPersistentDataContainer();
            if (pdc.has(new NamespacedKey(plugin, "fishing_rank"), PersistentDataType.STRING)
                    && pdc.has(new NamespacedKey(plugin, "fishing_size"), PersistentDataType.INTEGER)) {
                return false;
            }
        }

        // 몬스터 + 동물만 몬스터팜 제한 대상으로 잡음
        return ent instanceof Monster || ent instanceof Animals;
    }

    private NamespacedKey getNaturalSpawnChunkKey(int sectionY) {
        // NamespacedKey 값은 마이너스 포함 피하려고 n/p 접두사 붙임
        // 예: natural_mobs_s_p4, natural_mobs_s_n1
        String sectionName = sectionY < 0 ? "n" + Math.abs(sectionY) : "p" + sectionY;
        return new NamespacedKey(plugin, NATURAL_SPAWN_CHUNK_KEY_PREFIX + sectionName);
    }

    private String cleanupExpiredNaturalSpawnRecords(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }

        long now = System.currentTimeMillis();
        StringBuilder kept = new StringBuilder();

        String[] entries = raw.split(";");

        for (String entry : entries) {
            if (entry == null || entry.isBlank())
                continue;

            String[] parts = entry.split(":");
            if (parts.length < 2)
                continue;

            UUID uuid;
            long spawnAt;
            long deadAt = 0L;

            try {
                uuid = UUID.fromString(parts[0]);
                spawnAt = Long.parseLong(parts[1]);

                // 구버전 기록 uuid:spawnAt 도 호환
                if (parts.length >= 3) {
                    deadAt = Long.parseLong(parts[2]);
                }
            } catch (IllegalArgumentException ex) {
                // 깨진 기록은 버림
                continue;
            }

            // 이미 죽은 슬롯이면 deadAt 기준으로 설정된 쿨타임 적용
            if (deadAt > 0L) {
                boolean cooldownDone = now - deadAt >= NATURAL_SPAWN_SLOT_COOLDOWN_MS;

                if (cooldownDone) {
                    // 죽은 뒤 쿨타임이 지났으니 슬롯 반환
                    continue;
                }

                if (!kept.isEmpty()) {
                    kept.append(";");
                }

                kept.append(uuid).append(":").append(spawnAt).append(":").append(deadAt);
                continue;
            }

            Entity entity = Bukkit.getEntity(uuid);

            // 아직 살아있는 몹이면 10분 방치 여부 확인
            if (entity instanceof LivingEntity living && living.isValid() && !living.isDead()) {
                boolean tooOld = now - spawnAt >= NATURAL_SPAWN_DESPAWN_MS;

                if (tooOld && getNaturalSpawnChunkData(living) != null) {
                    living.remove();
                    // 방치몹 제거했으니 슬롯도 반환
                    continue;
                }

                if (!kept.isEmpty()) {
                    kept.append(";");
                }

                kept.append(uuid).append(":").append(spawnAt).append(":0");
                continue;
            }

            // deadAt이 없는데 엔티티가 안 보이는 경우:
            // 죽음 기록을 못 찍었거나, 언로드/꼬인 기록일 수 있음.
            // 바로 삭제하면 순간적으로 슬롯이 너무 빨리 열릴 수 있으니,
            // spawnAt 기준으로 설정된 쿨타임까지 최소 유지.
            boolean minimumCooldownDone = now - spawnAt >= NATURAL_SPAWN_SLOT_COOLDOWN_MS;

            if (minimumCooldownDone) {
                continue;
            }

            if (!kept.isEmpty()) {
                kept.append(";");
            }

            kept.append(uuid).append(":").append(spawnAt).append(":0");
        }

        return kept.toString();
    }

    private int countNaturalSpawnRecords(String raw) {
        if (raw == null || raw.isBlank()) {
            return 0;
        }

        int count = 0;
        String[] entries = raw.split(";");

        for (String entry : entries) {
            if (entry != null && !entry.isBlank()) {
                count++;
            }
        }

        return count;
    }

    private void setNaturalSpawnChunkData(LivingEntity ent, NaturalSpawnChunkData data) {
        String value = data.worldName()
                + "|"
                + data.chunkX()
                + "|"
                + data.sectionY()
                + "|"
                + data.chunkZ();

        ent.getPersistentDataContainer().set(
                NATURAL_SPAWN_KEY,
                PersistentDataType.STRING,
                value);
    }

    private NaturalSpawnChunkData getNaturalSpawnChunkData(LivingEntity ent) {
        String value = ent.getPersistentDataContainer().get(
                NATURAL_SPAWN_KEY,
                PersistentDataType.STRING);

        if (value == null || value.isBlank())
            return null;

        String[] split = value.split("\\|");
        if (split.length != 4)
            return null;

        try {
            String worldName = split[0];
            int chunkX = Integer.parseInt(split[1]);
            int sectionY = Integer.parseInt(split[2]);
            int chunkZ = Integer.parseInt(split[3]);

            return new NaturalSpawnChunkData(worldName, chunkX, sectionY, chunkZ);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private void removeTrackedMobFromChunkPdc(UUID mobUuid, NaturalSpawnChunkData data) {
        World world = Bukkit.getWorld(data.worldName());
        if (world == null)
            return;

        // 죽을 때 원래 생성 청크를 강제로 로드하지 않음.
        // 강제 로드하면 몬스터팜 방지하려다 서버에 부담 줄 수 있음.
        if (!world.isChunkLoaded(data.chunkX(), data.chunkZ())) {
            return;
        }

        Chunk chunk = world.getChunkAt(data.chunkX(), data.chunkZ());
        NamespacedKey chunkKey = getNaturalSpawnChunkKey(data.sectionY());

        PersistentDataContainer chunkPdc = chunk.getPersistentDataContainer();
        String raw = chunkPdc.get(chunkKey, PersistentDataType.STRING);

        if (raw == null || raw.isBlank()) {
            chunkPdc.remove(chunkKey);
            return;
        }

        StringBuilder kept = new StringBuilder();
        String[] entries = raw.split(";");

        for (String entry : entries) {
            if (entry == null || entry.isBlank())
                continue;

            String[] parts = entry.split(":");
            if (parts.length < 2)
                continue;

            UUID uuid;

            try {
                uuid = UUID.fromString(parts[0]);
            } catch (IllegalArgumentException ex) {
                // 깨진 기록은 버림
                continue;
            }

            if (uuid.equals(mobUuid)) {
                continue;
            }

            if (!kept.isEmpty()) {
                kept.append(";");
            }

            kept.append(entry);
        }

        if (kept.isEmpty()) {
            chunkPdc.remove(chunkKey);
        } else {
            chunkPdc.set(chunkKey, PersistentDataType.STRING, kept.toString());
        }
    }

    private record NaturalSpawnChunkData(
            String worldName,
            int chunkX,
            int sectionY,
            int chunkZ) {
    }

    // 청크로딩시
    @EventHandler
    public void onEntityAddToWorld(EntityAddToWorldEvent event) {
        if (!(event.getEntity() instanceof LivingEntity ent))
            return;
        lockSulfurCubeGrowth(ent);
        if (ent instanceof Player)
            return;
        if (tags.isBoss(ent) || TrainingBotManager.isTrainingTarget(ent))
            return;

        handleMobEnterWorld(ent);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onPlayerToggleEntityAgeLock(PlayerToggleEntityAgeLockEvent event) {
        if (event.getEntity() instanceof SulfurCube && !event.isAgeLocked()) {
            event.setCancelled(true);
        }
    }

    private void lockLoadedSulfurCubeGrowth() {
        for (World world : Bukkit.getWorlds()) {
            for (SulfurCube sulfurCube : world.getEntitiesByClass(SulfurCube.class)) {
                lockSulfurCubeGrowth(sulfurCube);
            }
        }
    }

    private void lockSulfurCubeGrowth(LivingEntity entity) {
        if (entity instanceof SulfurCube sulfurCube && !sulfurCube.getAgeLock()) {
            sulfurCube.setAgeLock(true);
        }
    }

    private int randomBetween(int min, int max) {
        if (max <= min)
            return min;
        return ThreadLocalRandom.current().nextInt(min, max + 1);
    }

    private void handleMobEnterWorld(LivingEntity ent) {
        Location loc = ent.getLocation();

        if (loc.getWorld() != null
                && ("InfiniteTowerWorld".equals(loc.getWorld().getName())
                        || "BossWorld".equals(loc.getWorld().getName())
                        || "world".equals(loc.getWorld().getName()))) {
            return;
        }
        // 소환된 펫이면 몬스터 등록 안 함
        if (plugin.getPetSystemManager() != null
                && plugin.getPetSystemManager().isSummonedPet(ent)) {
            return;
        }
        // 커스텀 열대어면 몬스터 등록 안 함
        if (ent instanceof TropicalFish tf) {
            PersistentDataContainer pdc = tf.getPersistentDataContainer();
            if (pdc.has(new NamespacedKey(plugin, "fishing_rank"), PersistentDataType.STRING)
                    && pdc.has(new NamespacedKey(plugin, "fishing_size"), PersistentDataType.INTEGER)) {
                return;
            }
        }

        // 이미 MonsterManager에 등록되어 있으면 중복 처리 방지
        if (monsterManager.getInstance(ent) != null) {
            return;
        }

        // PDC에 기존 RPG 몹 데이터가 있으면 MonsterManager 인스턴스 복구
        if (hasRpgMonsterData(ent)) {
            restoreMonster(ent);
            return;
        }

        // PDC도 없으면 신규 몹으로 세팅
        int baseLevel = getLocationToLevel(ent);

        if (tags.isBoss(ent)) {
            setupMonster(ent, baseLevel, true);
        } else {
            int minLevel = Math.max(1, baseLevel - 3);
            int maxLevel = baseLevel;
            int level = randomBetween(minLevel, maxLevel);

            setupMonster(ent, level, false);
        }
    }

    @EventHandler
    public void onEntityRemoveFromWorld(EntityRemoveFromWorldEvent event) {
        if (!(event.getEntity() instanceof LivingEntity ent))
            return;
        if (ent instanceof Player)
            return;

        if (ent.getPersistentDataContainer().has(new NamespacedKey(plugin, "tower_owner"), PersistentDataType.STRING)) {
            return;
        }
        if (tags.isBoss(ent) || TrainingBotManager.isTrainingTarget(ent)) {
            return;
        }

        monsterManager.removeInstance(ent);
    }

    private boolean hasRpgMonsterData(LivingEntity ent) {
        try {
            int level = tags.getLevel(ent);
            double maxHp = tags.getMaxHp(ent);
            double curHp = tags.getCurHp(ent);

            return level > 0 && maxHp > 0 && curHp >= 0;
        } catch (Exception ex) {
            return false;
        }
    }

    private MonsterInstance restoreMonster(LivingEntity ent) {
        int level = tags.getLevel(ent);
        double maxHp = tags.getMaxHp(ent);
        double curHp = tags.getCurHp(ent);
        double defense = tags.getDefense(ent);
        double attack = tags.getAttack(ent);
        double moveSpeed = tags.getMoveSpeed(ent);
        int exp = tags.getExperience(ent);
        boolean boss = tags.isBoss(ent);

        MonsterStats stats = new MonsterStats(
                level,
                maxHp,
                curHp,
                defense,
                attack,
                moveSpeed,
                exp,
                boss);

        AttributeInstance maxHealthAttr = ent.getAttribute(Attribute.MAX_HEALTH);
        if (maxHealthAttr != null) {
            maxHealthAttr.setBaseValue(3.0);

            if (ent.isDead()) {
                return null;
            }

            if (ent.getHealth() > 3.0) {
                ent.setHealth(3.0);
            } else if (ent.getHealth() <= 0.0) {
                ent.setHealth(3.0);
            }
        }

        AttributeInstance moveAttr = ent.getAttribute(Attribute.MOVEMENT_SPEED);
        if (moveAttr != null) {
            moveAttr.setBaseValue(moveSpeed);
        }

        MonsterInstance inst = monsterManager.createInstance(ent, stats);
        MonsterNameUtil.updateHpBar(ent, stats);

        return inst;
    }

    @EventHandler(ignoreCancelled = true)
    public void onMiniCreeperExplode(EntityExplodeEvent e) {
        if (!(e.getEntity() instanceof Creeper creeper))
            return;

        MonsterInstance inst = monsterManager.getInstance(creeper);
        if (inst == null)
            return;
        if (inst.getStats().isBoss())
            return; // 보스 크리퍼는 제외(또 따로 처리한다고 가정)

        // 블록 파괴 막기
        e.blockList().clear();
        e.setYield(0.0f);
    }

    @EventHandler(ignoreCancelled = true)
    public void onMiniCreeperDamage(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Creeper creeper))
            return;
        if (!(e.getEntity() instanceof Player)) {
            e.setCancelled(true);
            return;
        }

        MonsterInstance inst = monsterManager.getInstance(creeper);
        if (inst == null)
            return;

        MonsterStats stats = inst.getStats();
        if (stats.isBoss())
            return; // 보스 크리퍼면 여기선 무시 (미니만)

        double atk = stats.getAttack();

        // 플레이어에게 들어가는 폭발 데미지를 공격력으로 덮어쓰기
        e.setDamage(atk * 3);
    }

    @EventHandler
    public void onExplosionPrime(ExplosionPrimeEvent e) {
        if (!(e.getEntity() instanceof Creeper creeper))
            return;

        MonsterInstance inst = monsterManager.getInstance(creeper);
        if (inst == null)
            return;
        if (!inst.getStats().isBoss())
            return; // 보스 크리퍼만 처리

        // 바닐라 폭발 완전 캔슬
        e.setCancelled(true);

        MonsterStats stats = inst.getStats();
        double baseAtk = stats.getAttack(); // 스탯 공격력
        if (baseAtk <= 0)
            return;

        World world = creeper.getWorld();
        Location center = creeper.getLocation();

        // 폭발 연출 (소리 + 파티클)
        float volume = 2.0f;
        float pitch = 1.0f;
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, volume, pitch);
        world.spawnParticle(Particle.EXPLOSION, center, 20, 1.5, 1.5, 1.5, 0.0);

        // 폭발 반경 (기본 값을 그대로 쓰고 싶으면 e.getRadius(), 아니면 고정값)
        // double radius = e.getRadius(); // 보통 3~4 정도
        double radius = 5; // 보통 3~4 정도
        if (radius <= 0)
            radius = 4.0;

        for (Player p : world.getPlayers()) {
            if (!p.getWorld().equals(world))
                continue;

            double dist = p.getLocation().distance(center);
            if (dist > radius)
                continue;

            // 거리 비례 감쇠 (가까울수록 데미지 큼)
            double scale = 1.0 - (dist / radius);
            if (scale <= 0)
                continue;

            double dmg = baseAtk * scale; // ★ 스탯 공격력 기반

            // 나중에 방어력/커스텀 체력 계산으로 바꾸고 싶으면
            // 여기만 다른 유틸 함수로 교체하면 됨
            p.damage(dmg, creeper);
        }
    }

}
