package org.y0x79min.rPG_Server.pet;

import org.bukkit.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.mobs.TrainingBotManager;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class PetSkillController {

    public static final String PET_DAMAGE_SOURCE_PREFIX = "pet.skill.";

    private static final double PROJECTILE_SPEED_PER_TICK = 0.75;
    private static final double PROJECTILE_HIT_RADIUS = 0.75;
    private static final int GUARANTEED_HIT_TICKS = 10;

    // 침 폭발 별도 쿨타임: 플레이어 UUID -> 다음 사용 가능 시간
    private final Map<UUID, Long> explosionCooldownUntil = new ConcurrentHashMap<>();

    // 침 태우기 쿨타임: 플레이어 UUID -> 다음 사용 가능 시간
    private final Map<UUID, Long> sFieldCooldownUntil = new ConcurrentHashMap<>();

    private final RPG_Server plugin;
    private final PetSystemManager petManager;

    // 플레이어 UUID -> 펫이 공격할 타깃 몹 UUID
    private final Map<UUID, UUID> petTargets = new ConcurrentHashMap<>();

    // 플레이어 UUID -> 다음 공격 가능 시간
    private final Map<UUID, Long> cooldownUntil = new ConcurrentHashMap<>();

    public PetSkillController(RPG_Server plugin, PetSystemManager petManager) {
        this.plugin = plugin;
        this.petManager = petManager;
    }

    public void rememberTarget(Player owner, LivingEntity target) {
        if (owner == null || target == null) return;
        if (!owner.isOnline()) return;
        if (!isValidMonsterTarget(target)) return;
        if (!owner.getWorld().equals(target.getWorld())) return;

        UUID ownerId = owner.getUniqueId();

        petTargets.put(ownerId, target.getUniqueId());

        // 플레이어 데미지가 들어간 같은 틱에 바로 펫 데미지를 넣으면
        // 무적시간/HP 갱신/이벤트 순서랑 겹칠 수 있으니 1틱 뒤에 즉시 발사 검사.
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!owner.isOnline()) return;

            UUID currentTargetId = petTargets.get(ownerId);
            if (currentTargetId == null) return;
            if (!currentTargetId.equals(target.getUniqueId())) return;

            tryAttackFromOwner(owner);
        }, 1L);
    }

    public void clear(UUID playerId) {
        if (playerId == null) return;
        petTargets.remove(playerId);
        cooldownUntil.remove(playerId);
        explosionCooldownUntil.remove(playerId);
        sFieldCooldownUntil.remove(playerId);
    }

    public void clearTarget(UUID playerId) {
        if (playerId == null) return;
        petTargets.remove(playerId);
    }

    public void clearAll() {
        petTargets.clear();
        cooldownUntil.clear();
        explosionCooldownUntil.clear();
        sFieldCooldownUntil.clear();
    }

    private void tryAttackFromOwner(Player owner) {
        if (owner == null || !owner.isOnline()) return;

        UUID ownerId = owner.getUniqueId();

        UUID petEntityId = petManager.getSummonedPetEntityId(ownerId);
        if (petEntityId == null) return;

        Entity petEntity = petManager.findEntityByUuid(petEntityId);
        if (!(petEntity instanceof Mob pet)) return;

        String petSkinId = petManager.getSummonedPetId(ownerId);
        if (petSkinId == null || petSkinId.isBlank()) return;

        PetSpeciesDef petDef = petManager.findSpeciesBySkinId(petSkinId);
        if (petDef == null) return;

        tryAttack(owner, pet, petDef);
    }

    public void tryAttack(Player owner, Mob pet, PetSpeciesDef petDef) {
        if (owner == null || pet == null || petDef == null) return;
        if (!owner.isOnline()) return;
        if (!pet.isValid() || pet.isDead()) return;
        if (!owner.getWorld().equals(pet.getWorld())) return;

        UUID ownerId = owner.getUniqueId();

        UUID targetId = petTargets.get(ownerId);
        if (targetId == null) return;

        Entity found = petManager.findEntityByUuid(targetId);
        if (!(found instanceof LivingEntity target)) {
            petTargets.remove(ownerId);
            return;
        }

        if (!target.isValid() || target.isDead()) {
            petTargets.remove(ownerId);
            return;
        }

        if (!owner.getWorld().equals(target.getWorld()) || !pet.getWorld().equals(target.getWorld())) {
            petTargets.remove(ownerId);
            return;
        }

        int petLevel = getPetLevel(owner, petDef);
        PetSkillSpec spec = PetSkillSpec.of(petDef.grade(), petLevel);

        // 발동 사거리는 플레이어 기준
        double range = spec.range();
        if (owner.getLocation().distanceSquared(target.getLocation()) > range * range) {
            petTargets.remove(ownerId);
            return;
        }

        long now = System.currentTimeMillis();
        long until = cooldownUntil.getOrDefault(ownerId, 0L);
        if (until > now) {
            petTargets.remove(ownerId);
            return;
        }

        petTargets.remove(ownerId);
        cooldownUntil.put(ownerId, now + adjustedCooldownMillis(ownerId, spec.cooldownSeconds() * 1000.0));

        boolean useExplosion = shouldUseExplosion(ownerId, petDef.grade(), petLevel, now);
        boolean useField = shouldUseField(ownerId, petDef.grade(), petLevel, now);

        shoot(owner, pet, target, spec, useExplosion, useField);
    }
    private boolean shouldUseExplosion(UUID ownerId, PetGrade grade, int petLevel, long now) {
        if (ownerId == null || grade == null) return false;

        if (!canUseExplosion(grade, petLevel)) {
            return false;
        }

        // SS급 침 폭발은 별도 쿨타임 없이 침뱉기마다 폭발.
        if (grade == PetGrade.SS) {
            return true;
        }

        long until = explosionCooldownUntil.getOrDefault(ownerId, 0L);
        if (until > now) {
            return false;
        }

        // 침뱉기 시전 시점에 바로 쿨타임 시작.
        explosionCooldownUntil.put(ownerId, now + adjustedCooldownMillis(ownerId, explosionCooldownMillis(grade)));
        return true;
    }

    private boolean shouldUseField(UUID ownerId, PetGrade grade, int petLevel, long now) {
        if (ownerId == null || grade == null) return false;

        if (!canUseField(grade, petLevel)) {
            return false;
        }

        long until = sFieldCooldownUntil.getOrDefault(ownerId, 0L);
        if (until > now) {
            return false;
        }

        // 침뱉기 시전 시점에 바로 쿨타임 시작.
        sFieldCooldownUntil.put(ownerId, now + adjustedCooldownMillis(ownerId, fieldCooldownMillis(grade)));
        return true;
    }

    private long adjustedCooldownMillis(UUID ownerId, double baseMillis) {
        PlayerState state = ownerId == null ? null : plugin.getPlayerStateManager().getState(ownerId);
        double reduction = state == null ? 0.0 : state.getPetSkillCooldownReduction();
        reduction = Math.max(0.0, Math.min(100.0, reduction));
        return Math.max(0L, Math.round(baseMillis * (1.0 - reduction / 100.0)));
    }
    private int getPetLevel(Player owner, PetSpeciesDef petDef) {
        PlayerState st = plugin.getPlayerStateManager().getState(owner.getUniqueId());
        if (st == null) return 1;

        return Math.max(1, st.getPetLevels().getOrDefault(petDef.id(), 1));
    }

    public static boolean canUseExplosion(PetGrade grade, int petLevel) {
        if (grade == null) return false;

        return switch (grade) {
            case A -> petLevel >= 5;
            case S -> petLevel >= 3;
            case SS -> petLevel >= 2;
            default -> false;
        };
    }

    public static boolean canUseField(PetGrade grade, int petLevel) {
        if (grade == null) return false;

        return switch (grade) {
            case S -> petLevel >= 5;
            case SS -> petLevel >= 3;
            default -> false;
        };
    }

    public static boolean canUnlockExplosionNextLevel(PetGrade grade, int petLevel) {
        if (grade == null) return false;
        int nextLevel = Math.min(10, Math.max(1, petLevel) + 1);

        return !canUseExplosion(grade, petLevel) && canUseExplosion(grade, nextLevel);
    }

    public static boolean canUnlockFieldNextLevel(PetGrade grade, int petLevel) {
        if (grade == null) return false;
        int nextLevel = Math.min(10, Math.max(1, petLevel) + 1);

        return !canUseField(grade, petLevel) && canUseField(grade, nextLevel);
    }

    private void shoot(Player owner, Mob pet, LivingEntity target, PetSkillSpec spec, boolean useExplosion, boolean useField) {
        World world = pet.getWorld();

        Location start = pet.getLocation().clone().add(0, Math.max(0.45, pet.getHeight() * 0.65), 0);
        UUID targetId = target.getUniqueId();

        facePetTo(pet, targetBodyLocation(target));

        Particle.DustOptions dust = new Particle.DustOptions(spec.color(), spec.dustSize());

        world.playSound(start, Sound.ENTITY_LLAMA_SPIT, 0.8f, spec.soundPitch());
        world.playSound(start, Sound.ENTITY_BREEZE_SHOOT, 0.35f, spec.soundPitch() + 0.2f);

        new BukkitRunnable() {
            Location pos = start.clone();
            int tick = 0;

            @Override
            public void run() {
                if (!owner.isOnline()) {
                    clearTarget(owner.getUniqueId());
                    cancel();
                    return;
                }

                if (!pet.isValid() || pet.isDead()) {
                    clearTarget(owner.getUniqueId());
                    cancel();
                    return;
                }

                if (pos.getWorld() == null || !pos.getWorld().equals(world)) {
                    clearTarget(owner.getUniqueId());
                    cancel();
                    return;
                }

                LivingEntity liveTarget = liveProjectileTarget(owner, pet, targetId);
                if (liveTarget == null) {
                    clearTarget(owner.getUniqueId());
                    cancel();
                    return;
                }

                Location targetLoc = targetBodyLocation(liveTarget);
                facePetTo(pet, targetLoc);

                tick++;
                double progress = Math.min(1.0, tick / (double) GUARANTEED_HIT_TICKS);
                Vector path = targetLoc.toVector().subtract(start.toVector());
                pos = start.clone().add(path.multiply(progress));

                spawnProjectileTrail(world, pos, dust, spec);

                if (tick >= GUARANTEED_HIT_TICKS) {
                    cancel();
                    impact(owner, liveTarget, targetLoc, spec, useExplosion, useField);
                    return;
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private LivingEntity liveProjectileTarget(Player owner, Mob pet, UUID targetId) {
        if (owner == null || pet == null || targetId == null) return null;
        Entity found = petManager.findEntityByUuid(targetId);
        if (!(found instanceof LivingEntity target)) return null;
        if (!target.isValid() || target.isDead()) return null;
        if (!owner.getWorld().equals(target.getWorld()) || !pet.getWorld().equals(target.getWorld())) return null;
        if (!isValidMonsterTarget(target)) return null;
        return target;
    }

    private Location targetBodyLocation(LivingEntity target) {
        return target.getLocation().clone().add(0, Math.max(0.45, target.getHeight() * 0.55), 0);
    }

    private void facePetTo(Mob pet, Location targetLoc) {
        if (pet == null || targetLoc == null) return;
        if (pet.getWorld() == null || targetLoc.getWorld() == null) return;
        if (!pet.getWorld().equals(targetLoc.getWorld())) return;

        Location loc = pet.getLocation().clone();
        Vector dir = targetLoc.toVector().subtract(loc.toVector());

        if (dir.lengthSquared() < 0.0001) return;

        loc.setDirection(dir);
        pet.setRotation(loc.getYaw(), loc.getPitch());
    }

    private void spawnProjectileTrail(World world, Location pos, Particle.DustOptions dust, PetSkillSpec spec) {
        world.spawnParticle(
                Particle.DUST,
                pos,
                spec.trailCount(),
                0.045,
                0.045,
                0.045,
                0.0,
                dust,
                true
        );

        world.spawnParticle(
                Particle.SPIT,
                pos,
                1,
                0.025,
                0.025,
                0.025,
                0.01
        );
    }

    private LivingEntity findProjectileHit(Player owner, Mob pet, Location pos, double radius) {
        if (pos == null || pos.getWorld() == null) return null;

        LivingEntity best = null;
        double bestDistSq = Double.MAX_VALUE;
        double radiusSq = radius * radius;

        for (Entity entity : pos.getWorld().getNearbyEntities(pos, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity le)) continue;
            if (entity.equals(owner) || entity.equals(pet)) continue;
            if (!isValidMonsterTarget(le)) continue;

            Location body = le.getLocation().add(0, le.getHeight() * 0.5, 0);
            double distSq = body.distanceSquared(pos);

            if (distSq > radiusSq) continue;
            if (distSq >= bestDistSq) continue;

            bestDistSq = distSq;
            best = le;
        }

        return best;
    }


    private void impact(Player owner, LivingEntity hitTarget, Location impactLoc, PetSkillSpec spec, boolean useExplosion, boolean useField) {
        if (owner == null || impactLoc == null || impactLoc.getWorld() == null) return;

        World world = impactLoc.getWorld();

        boolean damagedAny = false;

        if (hitTarget != null && isValidMonsterTarget(hitTarget)) {
            double dealt = plugin.getSkillSystemManager().applyPetBasicDamage(
                    owner,
                    hitTarget,
                    spec.directDamagePercent(),
                    PET_DAMAGE_SOURCE_PREFIX + spec.grade().name().toLowerCase(Locale.ROOT)
            );

            if (dealt >= 1.0) {
                damagedAny = true;
            }
        }

        if (useExplosion && spec.explosionRadius() > 0.0) {
            spawnExplosionEffect(world, impactLoc, spec);

            List<LivingEntity> targets = findAreaTargets(impactLoc, spec.explosionRadius(), spec.explosionLimit());

            for (LivingEntity areaTarget : targets) {
                double dealt = plugin.getSkillSystemManager().applyPetBasicDamage(
                        owner,
                        areaTarget,
                        spec.explosionDamagePercent(),
                        PET_DAMAGE_SOURCE_PREFIX + spec.grade().name().toLowerCase(Locale.ROOT) + ".explosion"
                );

                if (dealt >= 1.0) {
                    damagedAny = true;
                }
            }
        }

        if (useField && spec.fieldRadius() > 0.0 && spec.fieldDurationTicks() > 0) {
            startDamageField(owner, impactLoc, spec);

            // S급 장판은 이후 틱에서 데미지가 들어가므로,
            // 장판이 깔릴 정도면 스킬은 유효하게 발동한 것으로 보고 타깃 초기화.
            damagedAny = true;
        }

        // 플레이어 공격 1회당 펫 스킬 1회만 반응한다.
        // 타깃은 발사 시점에 이미 소비했으므로 여기서는 퀘스트 진행만 처리한다.
        if (damagedAny) {
            if (plugin.getQuestManager() != null) {
                plugin.getQuestManager().progress(
                        owner,
                        org.y0x79min.rPG_Server.QuestManager.QuestAction.PET_SKILL_ATTACK
                );
            }
        }
    }

    private void spawnExplosionEffect(World world, Location center, PetSkillSpec spec) {
        if (world == null || center == null) return;

        Particle.DustOptions mainDust = new Particle.DustOptions(spec.color(), spec.explosionDustSize());
        Particle.DustOptions paleDust = new Particle.DustOptions(spec.paleColor(), spec.explosionDustSize() * 0.75f);

        world.spawnParticle(
                Particle.FLASH,
                center,
                spec.flashCount(),
                spec.explosionRadius() * 0.25,
                0.35,
                spec.explosionRadius() * 0.25,
                0.0,
                spec.color(),
                true
        );

        world.spawnParticle(
                Particle.DUST,
                center,
                spec.explosionParticleCount(),
                spec.explosionRadius() * 0.35,
                0.45,
                spec.explosionRadius() * 0.35,
                0.0,
                mainDust,
                true
        );

        world.spawnParticle(
                Particle.DUST,
                center,
                Math.max(8, spec.explosionParticleCount() / 2),
                spec.explosionRadius() * 0.45,
                0.55,
                spec.explosionRadius() * 0.45,
                0.0,
                paleDust,
                true
        );

        world.spawnParticle(
                Particle.CRIT,
                center,
                Math.max(8, spec.explosionParticleCount() / 3),
                spec.explosionRadius() * 0.28,
                0.35,
                spec.explosionRadius() * 0.28,
                0.08
        );

        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, 0.65f, spec.explosionPitch());
        world.playSound(center, Sound.BLOCK_BEACON_POWER_SELECT, 0.55f, spec.explosionPitch() + 0.2f);
    }

    private List<LivingEntity> findAreaTargets(Location center, double radius, int limit) {
        List<LivingEntity> list = new ArrayList<>();

        if (center == null || center.getWorld() == null) return list;

        double radiusSq = radius * radius;

        for (Entity entity : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
            if (!(entity instanceof LivingEntity le)) continue;
            if (!isValidMonsterTarget(le)) continue;

            Location body = le.getLocation().add(0, le.getHeight() * 0.5, 0);
            if (body.distanceSquared(center) > radiusSq) continue;

            list.add(le);
        }

        list.sort(Comparator.comparingDouble(le ->
                le.getLocation().add(0, le.getHeight() * 0.5, 0).distanceSquared(center)
        ));

        if (list.size() > limit) {
            return new ArrayList<>(list.subList(0, limit));
        }

        return list;
    }

    private void startDamageField(Player owner, Location center, PetSkillSpec spec) {
        World world = center.getWorld();
        if (world == null) return;

        Location fieldCenter = center.clone();

        new BukkitRunnable() {
            int lived = 0;

            @Override
            public void run() {
                if (!owner.isOnline()) {
                    cancel();
                    return;
                }

                if (fieldCenter.getWorld() == null) {
                    cancel();
                    return;
                }

                drawFieldParticles(fieldCenter, spec);

                for (LivingEntity le : findAreaTargets(fieldCenter, spec.fieldRadius(), 64)) {
                    plugin.getSkillSystemManager().applyPetBasicDamage(
                            owner,
                            le,
                            spec.fieldTickDamagePercent(),
                            PET_DAMAGE_SOURCE_PREFIX + spec.grade().name().toLowerCase(Locale.ROOT) + ".field"
                    );
                }

                lived += spec.fieldTickPeriodTicks();

                if (lived >= spec.fieldDurationTicks()) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, spec.fieldTickPeriodTicks());
    }

    private void drawFieldParticles(Location center, PetSkillSpec spec) {
        World world = center.getWorld();
        if (world == null) return;

        Particle.DustOptions redDust = new Particle.DustOptions(spec.color(), 1.25f);

        int points = 36;
        double radius = spec.fieldRadius();

        for (int i = 0; i < points; i++) {
            if (i % 2 != 0) continue;

            double angle = Math.PI * 2.0 * i / points;
            double x = Math.cos(angle) * radius;
            double z = Math.sin(angle) * radius;

            Location edge = center.clone().add(x, 0.08 + randomFieldParticleY(), z);

            world.spawnParticle(
                    Particle.DUST,
                    edge,
                    1,
                    0.02,
                    0.02,
                    0.02,
                    0.0,
                    redDust,
                    true
            );
        }

        Location edge2 = center.clone().add(0, 0.12 + randomFieldParticleY(), 0);
        world.spawnParticle(
                Particle.FLAME,
                edge2,
                22,
                radius * 0.45,
                0.3,
                radius * 0.45,
                0.01
        );

        world.spawnParticle(
                Particle.ENTITY_EFFECT,
                center.clone().add(0, 0.15, 0),
                18,
                radius * 0.42,
                0.3,
                radius * 0.42,
                0.0,
                Color.fromRGB(255, 35, 35),
                true
        );
    }

    private double randomFieldParticleY() {
        return java.util.concurrent.ThreadLocalRandom.current().nextDouble(-1.0, 1);
    }

    private boolean isValidMonsterTarget(LivingEntity target) {
        if (target == null) return false;
        if (!target.isValid() || target.isDead()) return false;
        boolean trainingBot = TrainingBotManager.isTrainingTarget(target);

        String worldName = target.getWorld().getName();
        if (!trainingBot && (worldName.equals("world") || worldName.equalsIgnoreCase("tutorial"))) {
            return false;
        }

        if (petManager.isSummonedPet(target)) {
            return false;
        }

        return plugin.getSkillSystemManager() != null
                && plugin.getSkillSystemManager().isValidSkillMonsterTarget(target);
    }

    public static double cooldownSeconds(PetGrade grade) {
        return switch (grade) {
            case C -> 6.0;
            case B -> 5.0;
            case A -> 4.0;
            case S -> 3.0;
            case SS -> 2.0;
        };
    }

    public static double range(PetGrade grade) {
        return switch (grade) {
            case C -> 5.0;
            case B -> 8.0;
            case A -> 15.0;
            case S -> 20.0;
            case SS -> 30.0;
        };
    }

    public static double directDamagePercent(PetGrade grade, int petLevel) {
        return switch (grade) {
            case C -> scaleByLevel(petLevel, 50.0, 70.0);
            case B -> scaleByLevel(petLevel, 80.0, 100.0);
            case A -> scaleByLevel(petLevel, 120.0, 180.0);
            case S -> scaleByLevel(petLevel, 200.0, 250.0);
            case SS -> scaleByLevel(petLevel, 260.0, 300.0);
        };
    }

    public static double explosionDamagePercent(PetGrade grade, int petLevel) {
        return switch (grade) {
            case C, B -> 0.0;
            case A -> scaleByLevel(petLevel, 100.0, 200.0);
            case S -> scaleByLevel(petLevel, 200.0, 400.0);
            case SS -> scaleByLevel(petLevel, 200.0, 400.0);
        };
    }

    public static double fieldTickDamagePercent(PetGrade grade, int petLevel) {
        return switch (grade) {
            case C, B, A -> 0.0;
            case S -> scaleByLevel(petLevel, 10.0, 30.0);
            case SS -> scaleByLevel(petLevel, 40.0, 50.0);
        };
    }

    public static double explosionCooldownSeconds(PetGrade grade) {
        return explosionCooldownMillis(grade) / 1000.0;
    }

    public static double fieldCooldownSeconds(PetGrade grade) {
        return fieldCooldownMillis(grade) / 1000.0;
    }

    private static long explosionCooldownMillis(PetGrade grade) {
        return switch (grade) {
            case A -> 6000L;
            case S -> 3000L;
            case SS -> 0L;
            default -> 0L;
        };
    }

    private static long fieldCooldownMillis(PetGrade grade) {
        return switch (grade) {
            case S -> 9000L;
            case SS -> 5000L;
            default -> 0L;
        };
    }

    private static double scaleByLevel(int petLevel, double lv1Value, double lv10Value) {
        int lv = Math.max(1, Math.min(10, petLevel));

        if (lv <= 1) return lv1Value;
        if (lv >= 10) return lv10Value;

        double t = (lv - 1) / 9.0;
        return lv1Value + ((lv10Value - lv1Value) * t);
    }

    private record PetSkillSpec(
            PetGrade grade,
            int petLevel,
            double cooldownSeconds,
            double range,
            double directDamagePercent,
            Color color,
            Color paleColor,
            float dustSize,
            int trailCount,
            float soundPitch,
            double explosionRadius,
            int explosionLimit,
            double explosionDamagePercent,
            int flashCount,
            int explosionParticleCount,
            float explosionDustSize,
            float explosionPitch,
            double fieldRadius,
            int fieldDurationTicks,
            int fieldTickPeriodTicks,
            double fieldTickDamagePercent
    ) {
        static PetSkillSpec of(PetGrade grade, int petLevel) {
            return switch (grade) {
                case C -> new PetSkillSpec(
                        grade,
                        petLevel,
                        PetSkillController.cooldownSeconds(grade),
                        PetSkillController.range(grade),
                        PetSkillController.directDamagePercent(grade, petLevel),
                        Color.WHITE,
                        Color.fromRGB(235, 235, 235),
                        1.05f,
                        3,
                        1.35f,
                        0.0,
                        0,
                        0.0,
                        0,
                        0,
                        0.0f,
                        1.0f,
                        0.0,
                        0,
                        4,
                        0.0
                );

                case B -> new PetSkillSpec(
                        grade,
                        petLevel,
                        PetSkillController.cooldownSeconds(grade),
                        PetSkillController.range(grade),
                        PetSkillController.directDamagePercent(grade, petLevel),
                        Color.fromRGB(80, 220, 255),
                        Color.fromRGB(180, 245, 255),
                        1.12f,
                        4,
                        1.5f,
                        0.0,
                        0,
                        0.0,
                        0,
                        0,
                        0.0f,
                        1.1f,
                        0.0,
                        0,
                        4,
                        0.0
                );

                case A -> new PetSkillSpec(
                        grade,
                        petLevel,
                        PetSkillController.cooldownSeconds(grade),
                        PetSkillController.range(grade),
                        PetSkillController.directDamagePercent(grade, petLevel),
                        Color.fromRGB(90, 255, 90),
                        Color.fromRGB(190, 255, 170),
                        1.22f,
                        5,
                        1.65f,
                        3.0,
                        5,
                        PetSkillController.explosionDamagePercent(grade, petLevel),
                        4,
                        42,
                        1.35f,
                        1.35f,
                        0.0,
                        0,
                        4,
                        0.0
                );

                case S -> new PetSkillSpec(
                        grade,
                        petLevel,
                        PetSkillController.cooldownSeconds(grade),
                        PetSkillController.range(grade),
                        PetSkillController.directDamagePercent(grade, petLevel),
                        Color.fromRGB(170, 65, 220),
                        Color.fromRGB(220, 150, 255),
                        1.45f,
                        7,
                        0.9f,
                        5.0,
                        8,
                        PetSkillController.explosionDamagePercent(grade, petLevel),
                        8,
                        90,
                        1.65f,
                        0.85f,
                        5.0,
                        50,
                        5,
                        PetSkillController.fieldTickDamagePercent(grade, petLevel)
                );

                case SS -> new PetSkillSpec(
                        grade,
                        petLevel,
                        PetSkillController.cooldownSeconds(grade),
                        PetSkillController.range(grade),
                        PetSkillController.directDamagePercent(grade, petLevel),
                        Color.fromRGB(120, 0, 0),
                        Color.fromRGB(255, 70, 70),
                        1.7f,
                        9,
                        0.75f,
                        8.0,
                        10,
                        PetSkillController.explosionDamagePercent(grade, petLevel),
                        12,
                        140,
                        1.9f,
                        0.65f,
                        8.0,
                        50,
                        5,
                        PetSkillController.fieldTickDamagePercent(grade, petLevel)
                );
            };
        }
    }
}
