package org.y0x79min.rPG_Server.mobs;

import com.google.common.collect.Multimap;
import io.papermc.paper.event.player.PrePlayerAttackEntityEvent;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.boss.BossRegion;
import org.y0x79min.rPG_Server.boss.BossRegionManager;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import static org.y0x79min.rPG_Server.EntityRightClickBlockListener.CITIZENS_NPC_TAG;

public class MonsterDamageListener implements Listener {

    private final RPG_Server plugin;
    private final MonsterManager monsterManager;
    private final MobTags tags;
    private static final int IFRAME_TICKS = 7;
    private final BossRegionManager bossRegionManager;

    public MonsterDamageListener(RPG_Server plugin, MonsterManager monsterManager, MobTags tags,
            BossRegionManager bossRegionManager) {
        this.plugin = plugin;
        this.monsterManager = monsterManager;
        this.tags = tags;
        this.bossRegionManager = bossRegionManager;
    }

    private boolean isRankingEntity(Entity entity) {
        for (String tag : entity.getScoreboardTags()) {
            if (tag.startsWith("ranking_")) {
                return true;
            }
        }
        return false;
    }

    private void playCustomHurtSound(LivingEntity target) {
        Sound hurtSound = switch (target.getType()) {
            case ZOMBIE -> Sound.ENTITY_ZOMBIE_HURT;
            case SKELETON -> Sound.ENTITY_SKELETON_HURT;
            case CREEPER -> Sound.ENTITY_CREEPER_HURT;
            case SPIDER -> Sound.ENTITY_SPIDER_HURT;
            case SILVERFISH -> Sound.ENTITY_SILVERFISH_HURT;
            case ENDERMAN -> Sound.ENTITY_ENDERMAN_HURT;
            case BLAZE -> Sound.ENTITY_BLAZE_HURT;
            case SLIME -> Sound.ENTITY_SLIME_HURT;
            case MAGMA_CUBE -> Sound.ENTITY_MAGMA_CUBE_HURT;
            case WITCH -> Sound.ENTITY_WITCH_HURT;
            case EVOKER -> Sound.ENTITY_EVOKER_HURT;
            case VINDICATOR -> Sound.ENTITY_VINDICATOR_HURT;
            case PILLAGER -> Sound.ENTITY_PILLAGER_HURT;
            case RAVAGER -> Sound.ENTITY_RAVAGER_HURT;
            case CREAKING -> Sound.BLOCK_CREAKING_HEART_HURT;
            default -> Sound.ENTITY_GENERIC_HURT;
        };

        target.getWorld().playSound(target.getLocation(), hurtSound, 1.0f, 1.0f);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBossEndermanTeleport(EntityTeleportEvent event) {
        if (!(event.getEntity() instanceof Enderman))
            return;

        MonsterInstance instance = monsterManager.getInstance(event.getEntity());
        if (instance != null && instance.getStats() != null && instance.getStats().isBoss()) {
            event.setCancelled(true);
        }
    }

    // =========================================================
    // ✅ 원거리/투사체 처리
    // - 근접 플레이어 공격은 위 PrePlayerAttackEntityEvent에서 처리
    // - 여기서는 화살 같은 플레이어 투사체만 처리
    // =========================================================
    // =========================================================
    // ✅ 원거리/투사체 처리
    // - 근접 플레이어 공격은 PrePlayerAttackEntityEvent에서 처리
    // - 여기서는 화살 같은 플레이어 투사체만 처리
    // - 단, 창 우클릭/철퇴 낙하 같은 특수 직접 데미지는 여기서 감지 가능
    // =========================================================
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onSulfurTrainingCubeBasicAttack(PrePlayerAttackEntityEvent event) {
        if (!event.willAttack())
            return;
        if (!(event.getAttacked() instanceof LivingEntity target))
            return;
        if (!SulfurTrainingCubeManager.isSulfurTrainingCube(target))
            return;

        event.setCancelled(true);

        Player player = event.getPlayer();
        MonsterInstance inst = monsterManager.getInstance(target);
        if (inst == null) {
            plugin.getMobSpawner().setupMonster(target, 1, false);
            inst = monsterManager.getInstance(target);
        }
        if (inst == null || inst.getStats() == null)
            return;

        if (plugin.getSkillSystemManager() != null
                && plugin.getSkillSystemManager().tryActivateLeftClickSkillFromMelee(player)) {
            return;
        }

        float cooldownRatio = Math.max(0.0f, Math.min(1.0f, player.getCooledAttackStrength(0.5f)));
        if (plugin.getSkillSystemManager() != null) {
            plugin.getSkillSystemManager().tryTriggerSwordMasterBasicAttack(player, cooldownRatio);
            plugin.getSkillSystemManager().tryTriggerWhirlingBladeBasicAttack(player, cooldownRatio);
        }
        applyPlayerCustomDamage(player, target, inst, null, cooldownRatio);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onDamage(EntityDamageByEntityEvent e) {
        if (e.getEntity() instanceof Player) {
            return;
        }
        if (plugin.getSulfurTrainingCubeManager() != null
                && plugin.getSulfurTrainingCubeManager().isApplyingConvertedDamage(e.getEntity())) {
            return;
        }

        String worldName = e.getEntity().getWorld().getName();
        boolean trainingBotTarget = TrainingBotManager.isTrainingTarget(e.getEntity());

        if (!trainingBotTarget && (worldName.equals("world") || worldName.equalsIgnoreCase("tutorial"))) {
            if (!e.getDamager().isOp()) {
                e.setCancelled(true);
                return;
            }
        }

        // 고용 주민은 커스텀 데미지 시스템에서 아예 무시
        if (e.getEntity().getScoreboardTags().contains("rpg_island_worker")) {
            e.setCancelled(true);
            return;
        }

        if (plugin.getPetSystemManager() != null && plugin.getPetSystemManager().isSummonedPet(e.getEntity())) {
            e.setCancelled(true);
            return;
        }

        if (e.getEntity() instanceof EnderCrystal) {
            e.setCancelled(true);
            return;
        }

        if (!(e.getEntity() instanceof LivingEntity target))
            return;
        // ✅ 플레이어는 MonsterDamageListener에서 절대 처리하지 않음
        if (target instanceof Player) {
            return;
        }
        if (target.getScoreboardTags().contains(CITIZENS_NPC_TAG)) {
            e.setCancelled(true);
            return;
        }

        if (isRankingEntity(target)) {
            e.setCancelled(true);
            return;
        }

        /*
         * ✅ Player가 직접 넣은 데미지 처리
         *
         * 여기로 들어오는 것:
         * - 일반 근접 평타
         * - 창 우클릭/런지 계열 직접 데미지
         * - 철퇴 낙하 smash 직접 데미지
         *
         * 여기로 들어오면 안 되는 것:
         * - 화살
         * - 삼지창 투척
         * - 눈덩이/화염구 등 Projectile
         *
         * Projectile은 e.getDamager()가 Projectile이라 아래 원거리 로직으로 내려감.
         */
        if (e.getDamager() instanceof Player p) {
            String damageType = getDamageTypeKey(e);

            MonsterInstance inst = monsterManager.getInstance(target);
            if (plugin.getPartyQuestManager() != null
                    && plugin.getPartyQuestManager().handleInvalidDamageTarget(p, target)) {
                e.setCancelled(true);
                e.setDamage(0.0);
                return;
            }
            if (handleInvalidBossChallengeTarget(p, target, inst, e))
                return;

            if (inst == null) {
                int level = plugin.getMobSpawner().getLocationToLevel(target);
                plugin.getMobSpawner().setupMonster(target, level, false);
                inst = monsterManager.getInstance(target);
            }

            if (inst == null)
                return;
            if (inst.getStats() == null)
                return;

            // ===== 근접 좌클릭 스킬 우선 처리 =====
            // 일반 평타일 때만 스킬 발동시키는 게 안전함
            if (!isSpearDamage(damageType) && !isMaceSmashDamage(damageType)) {
                if (plugin.getSkillSystemManager() != null) {
                    boolean usedSkill = plugin.getSkillSystemManager().tryActivateLeftClickSkillFromMelee(p);
                    if (usedSkill) {
                        e.setCancelled(true);
                        return;
                    }
                }
            }

            if (isSpearDamage(damageType)) {
                ItemStack weapon = p.getInventory().getItemInMainHand();

                double vanillaDamage = e.getDamage();
                double baseDamage = getVanillaMainhandAttackDamage(weapon);

                double bonusDamage = Math.max(0.0, vanillaDamage - baseDamage);

                // 창: 추가데미지 50 = 최종뎀 +100%
                double finalDamageBonusPercent = Math.min(100.0, bonusDamage / 50.0 * 100.0);
                e.setDamage(0.0);

                applyPlayerCustomDamage(p, target, inst, null, 1.0f, Math.floor(finalDamageBonusPercent), e);

                return;
            }

            if (isMaceSmashDamage(damageType)) {
                ItemStack weapon = p.getInventory().getItemInMainHand();
                double vanillaDamage = e.getDamage();
                double baseDamage = getVanillaMainhandAttackDamage(weapon);
                double bonusDamage = Math.max(0.0, vanillaDamage - baseDamage);

                // 철퇴: 추가데미지
                double finalDamageBonusPercent = Math.min(300.0, bonusDamage * 6.0);

                e.setDamage(0.0);

                applyPlayerCustomDamage(p, target, inst, null, 1.0f, Math.floor(finalDamageBonusPercent), e);

                return;
            }

            float cool = getVanillaCooldownRatioFromDamage(e, p);

            e.setDamage(0.0);
            if (plugin.getSkillSystemManager() != null) {
                plugin.getSkillSystemManager().tryTriggerSwordMasterBasicAttack(p, cool);
                plugin.getSkillSystemManager().tryTriggerWhirlingBladeBasicAttack(p, cool);
            }
            applyPlayerCustomDamage(p, target, inst, null, cool, e);
            return;
        }

        Player p = null;
        Projectile proj = null;

        if (e.getDamager() instanceof Projectile pr && pr.getShooter() instanceof Player shooter) {
            p = shooter;
            proj = pr;
        }

        if (p == null || proj == null)
            return;

        MonsterInstance inst = monsterManager.getInstance(target);
        if (plugin.getPartyQuestManager() != null
                && plugin.getPartyQuestManager().handleInvalidDamageTarget(p, target)) {
            e.setCancelled(true);
            e.setDamage(0.0);
            return;
        }
        if (handleInvalidBossChallengeTarget(p, target, inst, e))
            return;

        if (inst == null) {
            int level = plugin.getMobSpawner().getLocationToLevel(target);
            plugin.getMobSpawner().setupMonster(target, level, false);
            inst = monsterManager.getInstance(target);
        }

        if (inst == null)
            return;
        if (inst.getStats() == null)
            return;

        // 바닐라 투사체 데미지는 0으로 만들고 커스텀 데미지만 적용
        e.setDamage(0.0);

        // 원거리 공격은 쿨다운 배율 적용 안 함
        applyPlayerCustomDamage(p, target, inst, proj, 1.0, e);
    }

    private boolean handleInvalidBossChallengeTarget(Player p, LivingEntity target, MonsterInstance inst,
            EntityDamageByEntityEvent e) {
        if (plugin.getBossChallengeManager() == null)
            return false;
        if (!plugin.getBossChallengeManager().handleInvalidDamageTarget(p, target, inst))
            return false;

        e.setCancelled(true);
        e.setDamage(0.0);
        return true;
    }

    private String format1(double value) {
        return String.format(java.util.Locale.US, "%.0f", value);
    }

    private float getVanillaCooldownRatioFromDamage(EntityDamageByEntityEvent e, Player p) {
        AttributeInstance attr = p.getAttribute(Attribute.ATTACK_DAMAGE);
        if (attr == null)
            return 1.0f;

        double baseAttackDamage = attr.getValue(); // 무기 들었을 때 기본 공격력 포함값
        if (baseAttackDamage <= 0.0)
            return 1.0f;

        double eventDamage = e.getDamage();

        // eventDamage가 baseAttackDamage보다 낮으면 공격쿨타임 때문에 감소한 비율
        double ratio = eventDamage / baseAttackDamage;

        // 0~1 제한
        return (float) Math.max(0.0, Math.min(1.0, ratio));
    }

    private String getDamageTypeKey(EntityDamageEvent e) {
        if (e.getDamageSource() == null || e.getDamageSource().getDamageType() == null) {
            return "";
        }

        try {
            return e.getDamageSource().getDamageType().getKey().toString();
        } catch (Throwable ex) {
            return "";
        }
    }

    private boolean isSpearDamage(String damageType) {
        return "minecraft:spear".equalsIgnoreCase(damageType);
    }

    private boolean isMaceSmashDamage(String damageType) {
        return "minecraft:mace_smash".equalsIgnoreCase(damageType);
    }

    private double getVanillaMainhandAttackDamage(ItemStack item) {
        if (item == null || item.getType().isAir())
            return 0.0;

        double base = 1.0;
        double addNumber = 0.0;
        double addScalar = 0.0;
        double multiplyScalar1 = 1.0;

        Multimap<Attribute, AttributeModifier> modifiers = null;

        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasAttributeModifiers()) {
            modifiers = meta.getAttributeModifiers(EquipmentSlot.HAND);
        }

        if (modifiers == null || modifiers.isEmpty()) {
            modifiers = item.getType().getDefaultAttributeModifiers(EquipmentSlot.HAND);
        }

        if (modifiers == null || modifiers.isEmpty()) {
            return 0.0;
        }

        for (AttributeModifier mod : modifiers.get(Attribute.ATTACK_DAMAGE)) {
            switch (mod.getOperation()) {
                case ADD_NUMBER -> addNumber += mod.getAmount();
                case ADD_SCALAR -> addScalar += mod.getAmount();
                case MULTIPLY_SCALAR_1 -> multiplyScalar1 *= (1.0 + mod.getAmount());
            }
        }

        double value = (base + addNumber);
        value = value * (1.0 + addScalar);
        value = value * multiplyScalar1;

        return Math.max(0.0, value);
    }
    // =========================================================
    // ✅ 플레이어 -> 커스텀 몹 데미지 계산 공통 메서드
    // proj == null 이면 근접
    // proj != null 이면 원거리/투사체
    // =========================================================

    private void applyPlayerCustomDamage(Player p, LivingEntity target, MonsterInstance inst, Projectile proj,
            double cool) {
        applyPlayerCustomDamage(p, target, inst, proj, cool, 0, null);
    }

    private void applyPlayerCustomDamage(Player p, LivingEntity target, MonsterInstance inst, Projectile proj,
            double cool, EntityDamageByEntityEvent event) {
        applyPlayerCustomDamage(p, target, inst, proj, cool, 0, event);
    }

    private void applyPlayerCustomDamage(Player p, LivingEntity target, MonsterInstance inst, Projectile proj,
            double cool, double speialAttackPer) {
        applyPlayerCustomDamage(p, target, inst, proj, cool, speialAttackPer, null);
    }

    private void applyPlayerCustomDamage(Player p, LivingEntity target, MonsterInstance inst, Projectile proj,
            double cool, double speialAttackPer, EntityDamageByEntityEvent event) {
        MonsterStats monsterStats = inst.getStats();
        if (monsterStats == null)
            return;

        long now = Bukkit.getCurrentTick();
        long last = inst.getLastHitTick();
        PlayerState state = RPG_Server.getInstance().getPlayerStateManager().getState(p.getUniqueId());
        if (state == null)
            return;

        Double minOverride = null;
        Double maxOverride = null;
        Double critChanceOverride = null;
        Double critDamageOverride = null;
        Double accuracyOverride = null;
        String gachaProcKey = null;
        String gachaProcSourceSkill = null;
        String normalSkillExpCastKey = null;
        String normalSkillExpSkillId = null;
        PlayerMonsterDamageCalculator.DamageStat damageStat = PlayerMonsterDamageCalculator.DamageStat.BASIC_ATTACK;

        if (proj != null) {
            PersistentDataContainer dc = proj.getPersistentDataContainer();

            NamespacedKey kMin = new NamespacedKey(plugin, "atk_min");
            NamespacedKey kMax = new NamespacedKey(plugin, "atk_max");
            NamespacedKey kCrit = new NamespacedKey(plugin, "crit");
            NamespacedKey kCritDmg = new NamespacedKey(plugin, "crit_dmg");
            NamespacedKey kAcc = new NamespacedKey(plugin, "accuracy");
            NamespacedKey kDamageStat = new NamespacedKey(plugin, "damage_stat");
            NamespacedKey kGachaProcKey = new NamespacedKey(plugin, "gacha_proc_key");
            NamespacedKey kGachaProcSourceSkill = new NamespacedKey(plugin, "gacha_proc_source_skill");
            NamespacedKey kNormalSkillExpCastKey = new NamespacedKey(plugin, "normal_skill_exp_cast_key");
            NamespacedKey kNormalSkillExpSkillId = new NamespacedKey(plugin, "normal_skill_exp_skill_id");

            Double sMin = dc.get(kMin, PersistentDataType.DOUBLE);
            Double sMax = dc.get(kMax, PersistentDataType.DOUBLE);
            Double sCrit = dc.get(kCrit, PersistentDataType.DOUBLE);
            Double sCritDmg = dc.get(kCritDmg, PersistentDataType.DOUBLE);
            Double sAcc = dc.get(kAcc, PersistentDataType.DOUBLE);
            String damageStatRaw = dc.get(kDamageStat, PersistentDataType.STRING);
            gachaProcKey = dc.get(kGachaProcKey, PersistentDataType.STRING);
            gachaProcSourceSkill = dc.get(kGachaProcSourceSkill, PersistentDataType.STRING);
            normalSkillExpCastKey = dc.get(kNormalSkillExpCastKey, PersistentDataType.STRING);
            normalSkillExpSkillId = dc.get(kNormalSkillExpSkillId, PersistentDataType.STRING);

            if (sMin != null && sMax != null) {
                minOverride = sMin;
                maxOverride = sMax;
            }

            critChanceOverride = sCrit;
            critDamageOverride = sCritDmg;
            accuracyOverride = sAcc;
            if ("skill".equalsIgnoreCase(damageStatRaw)) {
                damageStat = PlayerMonsterDamageCalculator.DamageStat.SKILL_ATTACK;
            }
        }

        String attackProcKey = gachaProcKey == null || gachaProcKey.isBlank()
                ? normalSkillExpCastKey
                : gachaProcKey;
        String procSourceSkill = gachaProcSourceSkill == null || gachaProcSourceSkill.isBlank()
                ? normalSkillExpSkillId
                : gachaProcSourceSkill;

        boolean ignoreHitIframe = shouldIgnoreHitIframe(proj)
                || damageStat == PlayerMonsterDamageCalculator.DamageStat.SKILL_ATTACK;

        if (ignoreHitIframe) {
            target.setNoDamageTicks(0);
        }

        if (!ignoreHitIframe && now - last < IFRAME_TICKS) {
            return;
        }

        if (!ignoreHitIframe) {
            inst.setLastHitTick(now);
        }

        double finalMultiplier = 1.0;

        // ✅ 근접 공격만 공격 쿨다운 배율 적용
        if (proj == null) {
            if (cool < 0.0)
                cool = 0.0;
            if (cool > 1.0)
                cool = 1.0;
            finalMultiplier *= cool;
        }

        ItemStack handNow = p.getInventory().getItemInMainHand();
        WeaponType weaponType = WeaponType.fromItem(handNow);

        if (proj == null && weaponType != null) {
            finalMultiplier *= weaponType.meleeDamageMultiplier();
        }

        if (plugin.getSkillSystemManager() != null && weaponType != null) {
            finalMultiplier *= plugin.getSkillSystemManager().weaponMasteryBonus(p, weaponType);
        }

        // 창돌진이나 철퇴낙하 추가딜
        if (speialAttackPer > 0) {
            finalMultiplier *= 1.0 + (speialAttackPer / 100.0);
        }

        if (plugin.getSulfurTrainingCubeManager() != null) {
            plugin.getSulfurTrainingCubeManager().prepareForIncomingDamage(target);
        }
        PlayerMonsterDamageCalculator.Result result = PlayerMonsterDamageCalculator.calculate(
                state,
                monsterStats,
                PlayerMonsterDamageCalculator.Options.builder(damageStat)
                        .statOverrides(minOverride, maxOverride, critChanceOverride, critDamageOverride,
                                accuracyOverride)
                        .finalMultiplier(finalMultiplier)
                        .build());

        if (result.missed()) {
            if (event != null) {
                event.setCancelled(true);
                event.setDamage(0.0);
            }
            spawnFloatingDamage(target, -10, false);
            return;
        }

        double dmg = result.damage();
        if (plugin.getBossChallengeManager() != null) {
            dmg = plugin.getBossChallengeManager().adjustBossChallengeIncomingDamage(target, dmg);
        }
        boolean isCritical = result.critical();
        boolean trainingBot = TrainingBotManager.isTrainingTarget(target);
        SulfurTrainingCubeManager.CustomDamageResult sulfurDamage = plugin.getSulfurTrainingCubeManager() == null
                ? new SulfurTrainingCubeManager.CustomDamageResult(false, false, 0.0)
                : plugin.getSulfurTrainingCubeManager().handleCustomDamage(target, p, dmg, event);
        if (sulfurDamage.handled() && !sulfurDamage.accepted()) {
            return;
        }

        Vector velocityBeforeRepeatedProjectileHit = null;
        if (proj != null
                && dmg >= 1.0
                && attackProcKey != null
                && !attackProcKey.isBlank()
                && plugin.getSkillSystemManager() != null
                && !plugin.getSkillSystemManager().tryConsumeSkillHitKnockback(attackProcKey, target)) {
            velocityBeforeRepeatedProjectileHit = target.getVelocity().clone();
        }
        if (velocityBeforeRepeatedProjectileHit != null) {
            Vector restoreVelocity = velocityBeforeRepeatedProjectileHit;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (target.isValid() && !target.isDead()) {
                    target.setVelocity(restoreVelocity);
                }
            });
        }

        if (dmg > 0.0) {
            forceDismountPetRideOnDamage(p);
        }

        if (!sulfurDamage.handled()) {
            spawnFloatingDamage(target, dmg, isCritical, speialAttackPer);
        }

        double curHp = monsterStats.getCurrentHp();
        inst.addDamageCapped(p.getUniqueId(), dmg, curHp);

        if (!sulfurDamage.handled() && proj == null && dmg > 0) {
            target.playHurtAnimation(0f);
            playCustomHurtSound(target);
        }
        if (!trainingBot && dmg > 0.0) {
            retargetIdleMobToAttacker(target, p);
        }
        if (!trainingBot) {
            curHp -= dmg;
            if (curHp < 0)
                curHp = 0;

            monsterStats.setCurrentHp(curHp);
        }

        boolean fairyArrowDamage = plugin.getSkillSystemManager() != null
                && plugin.getSkillSystemManager().isFairyArrow(proj);
        if (dmg >= 1.0 && plugin.getPetSystemManager() != null && !fairyArrowDamage) {
            plugin.getPetSystemManager().rememberPetTargetFromOwnerAttack(p, target);
        }

        if (dmg >= 1.0 && plugin.getSkillSystemManager() != null && !fairyArrowDamage) {
            plugin.getSkillSystemManager().grantNormalSkillExpOnProjectileHit(
                    p, inst, normalSkillExpCastKey, normalSkillExpSkillId);
            double sourceDamagePercent = estimateFairyArrowSourceDamagePercent(state, damageStat, minOverride,
                    maxOverride, finalMultiplier);
            if (plugin.getSkillSystemManager().tryConsumeAttackProcKey(
                    attackProcKey, "gacha.s.fairy_arrow", target)) {
                plugin.getSkillSystemManager().tryTriggerFairyArrow(p, target, procSourceSkill,
                        sourceDamagePercent);
            }
            if (plugin.getSkillSystemManager().tryConsumeAttackProcKey(
                    attackProcKey, "gacha.s.chain_lightning", target)) {
                plugin.getSkillSystemManager().tryTriggerChainLightning(p, target, procSourceSkill,
                        sourceDamagePercent);
            }
        }

        if (dmg >= 1.0
                && proj != null
                && damageStat == PlayerMonsterDamageCalculator.DamageStat.BASIC_ATTACK
                && (proj instanceof Arrow || proj instanceof Trident)
                && plugin.getSkillSystemManager() != null) {
            double attackRatio = 1.0;
            if (proj instanceof Arrow) {
                Double bowForce = proj.getPersistentDataContainer().get(
                        new NamespacedKey(plugin, "aura_master_bow_force"),
                        PersistentDataType.DOUBLE);
                attackRatio = bowForce == null || bowForce < 0.8 ? 0.0 : 1.0;
            }
            plugin.getSkillSystemManager().tryTriggerSwordMasterBasicAttack(
                    p,
                    attackRatio,
                    proj.getVelocity(),
                    target.getLocation().add(0.0, target.getHeight() * 0.5, 0.0));
        }

        if (!trainingBot) {
            tags.setCurHp(target, curHp);
        }

        if (dmg >= 1.0
                && proj == null
                && weaponType == WeaponType.MACE
                && speialAttackPer > 0.0
                && plugin.getSkillSystemManager() != null) {
            plugin.getSkillSystemManager().tryTriggerFallingEnhancement(p, target, speialAttackPer);
        }

        if (!trainingBot && curHp <= 0) {
            target.setHealth(0.0);
        }

        if (dmg >= 1.0 && plugin.getSkillSystemManager() != null && !fairyArrowDamage) {
            plugin.getSkillSystemManager().tryTriggerGhostSpear(p, target, attackProcKey, procSourceSkill);
        }

        MonsterNameUtil.updateHpBar(target, monsterStats);

        if (inst.getStats().isBoss()) {
            BossRegion region = bossRegionManager.getRegionByEntity(target);
            if (region != null) {
                if (dmg >= 1.0 && plugin.getQuestManager() != null) {
                    plugin.getQuestManager().progress(
                            p,
                            org.y0x79min.rPG_Server.QuestManager.QuestAction.FIELD_BOSS_DAMAGE);
                }
                bossRegionManager.updateBossHpBar(region, inst);
            }

            if (plugin.getBossChallengeManager() != null) {
                plugin.getBossChallengeManager().updateHpBarByEntity(target);
            }
        }

        if (dmg >= 1.0 && fairyArrowDamage && plugin.getSkillSystemManager() != null) {
            plugin.getSkillSystemManager().handleFairyArrowBounce(p, target, proj);
        }

        if (ignoreHitIframe) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (target.isValid() && !target.isDead()) {
                    target.setNoDamageTicks(0);
                }
            });
        }
    }

    private void forceDismountPetRideOnDamage(Player player) {
        if (player == null || plugin.getPetSystemManager() == null)
            return;
        if (plugin.getPetSystemManager().isPetRiding(player.getUniqueId())) {
            plugin.getPetSystemManager().forceDismountPet(player, true);
        }
    }

    private void retargetIdleMobToAttacker(LivingEntity target, Player attacker) {
        if (!(target instanceof Mob mob))
            return;
        if (attacker == null || !attacker.isOnline() || attacker.isDead())
            return;
        if (attacker.getGameMode() == GameMode.SPECTATOR)
            return;
        if (!target.getWorld().equals(attacker.getWorld()))
            return;

        LivingEntity current = mob.getTarget();
        if (current != null && current.isValid() && !current.isDead())
            return;

        mob.setTarget(attacker);
    }

    private boolean shouldIgnoreHitIframe(Projectile proj) {
        if (proj == null)
            return false;

        Byte flag = proj.getPersistentDataContainer().get(
                new NamespacedKey(plugin, "ignore_hit_iframe"),
                PersistentDataType.BYTE);
        return flag != null && flag == (byte) 1;
    }

    private double estimateFairyArrowSourceDamagePercent(
            PlayerState state,
            PlayerMonsterDamageCalculator.DamageStat damageStat,
            Double minOverride,
            Double maxOverride,
            double finalMultiplier) {
        double safeFinalMultiplier = Math.max(0.0, finalMultiplier);
        if (state == null || damageStat != PlayerMonsterDamageCalculator.DamageStat.SKILL_ATTACK) {
            return 100.0 * safeFinalMultiplier;
        }
        if (minOverride == null || maxOverride == null) {
            return 100.0 * safeFinalMultiplier;
        }

        double baseAvg = (state.getFinalMinPower() + state.getFinalMaxPower()) * 0.5;
        if (baseAvg <= 0.0)
            return 100.0 * safeFinalMultiplier;

        double overrideAvg = (Math.max(0.0, minOverride) + Math.max(0.0, maxOverride)) * 0.5;
        return Math.max(0.0, overrideAvg / baseAvg * 100.0 * safeFinalMultiplier);
    }

    public void spawnFloatingDamage(LivingEntity target, double damage, boolean critical) {
        spawnFloatingDamage(target, damage, critical, 0);
    }

    public void spawnFloatingDamage(LivingEntity target, double damage, boolean critical, double spatper) {
        if (target == null || plugin.getSkillSystemManager() == null)
            return;
        plugin.getSkillSystemManager().spawnFloatingDamage(
                target,
                damage,
                critical,
                "basic_attack",
                spatper);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCustomMobNaturalDamage(EntityDamageEvent e) {

        // 랭킹 물고기 취소
        if (isRankingEntity(e.getEntity())) {
            e.setCancelled(true);
            return;
        }

        // 고용 주민은 낙하/불/용암/질식/공허/폭발/독 등 모든 일반 데미지 무시
        if (e.getEntity().getScoreboardTags().contains("rpg_island_worker")) {
            e.setCancelled(true);
            return;
        }
        if (!(e.getEntity() instanceof LivingEntity mob))
            return;

        if (e.getEntity() instanceof LivingEntity living) {
            living.setFireTicks(0);
            living.setFreezeTicks(0);
        }

        // 커스텀 몹만
        MonsterInstance inst = monsterManager.getInstance(mob);

        if (inst == null)
            return;

        // 플레이어 투사체 공격은 기존 onDamage(EntityDamageByEntityEvent)에서 처리
        // 플레이어 근접 공격은 PrePlayerAttackEntityEvent에서 처리
        if (e instanceof EntityDamageByEntityEvent de) {
            if (isPlayerSource(de))
                return;
        }
        EntityDamageEvent.DamageCause cause = e.getCause();

        // 끼임 데미지 -> 캔슬
        if (cause == EntityDamageEvent.DamageCause.SUFFOCATION ||
                cause == EntityDamageEvent.DamageCause.CRAMMING) {

            e.setDamage(0.0);
            e.setCancelled(true);
            return;
        }

        // 좀비류 "햇빛" 화상만 허용
        // 보스는 햇빛 화상도 받지 않게 막음
        if (cause == EntityDamageEvent.DamageCause.FIRE_TICK
                && !inst.getStats().isBoss()
                && isSunBurningZombie(mob)) {
            return;
        }
        // 그 외 자연/환경/몹끼리 데미지 전부 무효
        e.setDamage(0.0);
        e.setCancelled(true);
    }

    private boolean isPlayerSource(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Player)
            return true;
        if (e.getDamager() instanceof Projectile proj && proj.getShooter() instanceof Player)
            return true;
        return false;
    }

    private boolean isSunBurningZombie(LivingEntity mob) {
        if (!(mob instanceof org.bukkit.entity.Zombie)
                && !(mob instanceof org.bukkit.entity.Phantom)
                && !(mob instanceof org.bukkit.entity.Skeleton)) {
            return false;
        }

        World w = mob.getWorld();
        long time = w.getTime();
        if (time > 12300)
            return false;

        Location l = mob.getLocation();

        if (l.getBlock().getLightFromSky() < 15)
            return false;
        if (mob.isInWaterOrBubbleColumn())
            return false;

        int highest = w.getHighestBlockYAt(l);
        return l.getBlockY() >= highest - 1;
    }
}
