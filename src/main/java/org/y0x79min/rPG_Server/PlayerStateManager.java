package org.y0x79min.rPG_Server;

import com.destroystokyo.paper.event.player.PlayerArmorChangeEvent;
import com.destroystokyo.paper.event.player.PlayerLaunchProjectileEvent;
import com.google.common.collect.Multimap;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.attribute.AttributeModifier;
import org.bukkit.damage.DamageSource;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.*;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.event.inventory.PrepareSmithingEvent;
import org.bukkit.event.player.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.y0x79min.rPG_Server.boss.BossRegionType;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.y0x79min.rPG_Server.enhanced.SpecialEnchant;
import org.y0x79min.rPG_Server.enhanced.SmithingTemplateEnhancementManager;
import org.y0x79min.rPG_Server.infinite.InfiniteTowerManager;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.bukkit.inventory.meta.Damageable;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class PlayerStateManager implements Listener {

    private static final double MAX_MOVE_SPEED_PERCENT = 200.0;
    private static final String MOB_PROJECTILE_SHOOTER_UUID_KEY = "mob_projectile_shooter_uuid";

    private final RPG_Server plugin;
    private final PlayerYMLManager ymlManager;
    private final BuffManager buffManager;
    private final AchievementManager achievementManager;
    private final StatBook statBook;
    private final ScoreboardManager scoreboardManager;

    private final Map<UUID, PlayerState> states = new ConcurrentHashMap<>();
    private final Map<UUID, Long> ownerWarnCooldown = new ConcurrentHashMap<>();
    private final Map<UUID, Long> smithingTemplateCopyWarnCooldown = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> manaRegenAirTickCounter = new ConcurrentHashMap<>();
    // 피격판정시간
    private final long regainTick = 1000L * 5;

    // 출혈 화면 파티클 유지시간 / 태스크
    private final Map<UUID, Long> bleedEffectUntil = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> bleedEffectTasks = new ConcurrentHashMap<>();
    // 마나 사용 후 자연회복 차단 이펙트 유지시간 / 태스크
    private final Map<UUID, Long> manaRegenBlockedUntil = new ConcurrentHashMap<>();
    private final Map<UUID, BukkitTask> manaRegenEffectTasks = new ConcurrentHashMap<>();
    private final Map<UUID, Boolean> airSyncGuard = new ConcurrentHashMap<>();

    // ✅ BossRegionManager랑 동일 스케일
    private static final int SOUL_SCALE = 1000;

    // ====== 전투력 프리뷰용 슬롯 ======
    public enum GearSlot {
        WEAPON,
        HELMET,
        CHESTPLATE,
        LEGGINGS,
        BOOTS
    }

    public PlayerStateManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.ymlManager = new PlayerYMLManager(plugin);
        this.buffManager = new BuffManager(plugin, this, ymlManager);
        this.achievementManager = new AchievementManager(plugin, this, ymlManager);
        this.statBook = new StatBook(this, achievementManager);
        this.scoreboardManager = new ScoreboardManager(plugin, this);
    }

    public PlayerYMLManager getYmlManager() {
        return ymlManager;
    }

    public BuffManager getBuffManager() {
        return buffManager;
    }

    public AchievementManager getAchievementManager() {
        return achievementManager;
    }

    public StatBook getStatBook() {
        return statBook;
    }

    public ScoreboardManager getScoreboardManager() {
        return scoreboardManager;
    }

    public PlayerState getState(UUID uuid) {
        PlayerState state = states.get(uuid);
        if (state != null)
            return state;
        Player player = Bukkit.getPlayer(uuid);
        if (player == null)
            return null;
        state = ymlManager.loadOrCreate(player);
        states.put(uuid, state);
        recalcAll(player);
        scoreboardManager.setup(player, state);
        sendStatusActionBar(player, state, "");
        updateVanillaExpUI(player, state);

        return state;
    }

    public void initializeOnlinePlayersAfterEnable() {
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                PlayerState state = getState(player.getUniqueId());
                if (state == null)
                    continue;

                recalcAll(player);
                scoreboardManager.setup(player, state);
                sendStatusActionBar(player, state, "");
                updateVanillaExpUI(player, state);
                refreshTabName(player);
            }
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        PlayerState state = ymlManager.loadOrCreate(player);
        states.put(player.getUniqueId(), state);

        SpecialEnchant.migrateLegacyLevel2AttackEnergy(player);
        recalcAll(player);
        buffManager.syncHud(player);

        achievementManager.addProgress(player, "FIRST_LOGIN", 1);

        scoreboardManager.setup(player, state);
        sendStatusActionBar(player, state, "");

        updateVanillaExpUI(player, state);
        refreshTabName(player);

        String displayName = buildJoinQuitDisplayName(player, state);

        if (displayName == null) {
            event.joinMessage(legacy("§e새로운 유저가 입장 했습니다."));
        } else {
            event.joinMessage(legacy(displayName + "§e님이 입장 했습니다."));
        }
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();

        PlayerState state = states.get(player.getUniqueId());
        String displayName = buildJoinQuitDisplayName(player, state);

        if (displayName == null) {
            event.quitMessage(legacy("§e새로운 유저가 퇴장했습니다."));
        } else {
            event.quitMessage(legacy(displayName + "§e님이 퇴장했습니다."));
        }

        stopBleedScreenEffect(player.getUniqueId());
        manaRegenAirTickCounter.remove(player.getUniqueId());
        scoreboardManager.clear(player);
        buffManager.onPlayerQuit(player);

        PlayerState removedState = states.remove(player.getUniqueId());
        if (removedState != null) {
            ymlManager.save(player, removedState);
        }
    }

    private String buildJoinQuitDisplayName(Player player, PlayerState state) {
        String customName = getCustomNicknameForMessage(player);

        // 커스텀 닉네임 없으면 "새로운 유저" 메시지로 처리
        if (customName == null) {
            return null;
        }

        String achievementPrefix = getEquippedAchievementPrefix(state);

        return achievementPrefix + "§f" + customName;
    }

    private String getCustomNicknameForMessage(Player player) {
        if (player == null)
            return null;
        if (plugin.getPlayerInfoManager() == null)
            return null;

        String custom = plugin.getPlayerInfoManager().getCustomNickname(player);
        if (custom == null || custom.trim().isEmpty()) {
            return null;
        }

        return custom.trim();
    }

    private String getEquippedAchievementPrefix(PlayerState state) {
        if (state == null)
            return "";

        String equippedId = state.getEquippedAchievementId();
        if (equippedId == null || equippedId.isBlank())
            return "";

        AchievementManager.AchievementDefinition def = achievementManager.getAchievementDefinition(equippedId);

        if (def == null)
            return "";
        if (!state.getAchievementIds().contains(equippedId))
            return "";

        return "§f[" + def.getName() + "§f] ";
    }

    private Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text);
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Player player = event.getPlayer();
        PlayerState state = getState(player.getUniqueId());
        if (state == null)
            return;

        state.setCurrentHealth((int) (state.getMaxHealth() / 10));
        state.setCurrentMana(state.getMaxMana() / 10);

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            player.setFoodLevel(10);
            applyAttributes(player, state);
            sendStatusActionBar(player, state, "");
            updateVanillaExpUI(player, state);
            buffManager.syncHud(player);
        }, 1L);
    }

    // =========================================================
    // ✅ 실제 스탯 반영(기존 동작)
    // =========================================================
    public void recalcAll(Player player) {
        PlayerState state = getState(player.getUniqueId());
        if (state == null)
            return;

        PlayerInventory inv = player.getInventory();
        ItemStack weapon = inv.getItemInMainHand();
        ItemStack[] armors = new ItemStack[] {
                inv.getHelmet(),
                inv.getChestplate(),
                inv.getLeggings(),
                inv.getBoots()
        };

        recalcAllInternal(player, state, weapon, armors, true);
    }

    // =========================================================
    // ✅ 프리뷰 전투력 계산 (실제 state / 인벤토리 변경 금지)
    // =========================================================

    public int calcDisplayPowerPreview(Player player, ItemStack item, GearSlot slot) {
        if (player == null || item == null)
            return 0;
        PlayerState src = getState(player.getUniqueId());
        if (src == null)
            return 0;

        // 1) 프리뷰용 PlayerState 복제 (실제 state 건드리지 않음)
        PlayerState preview = cloneForPreview(src);

        // 2) 장비 스냅샷(전부 clone) + 대상 슬롯만 교체
        PlayerInventory inv = player.getInventory();

        ItemStack weapon = safeClone(inv.getItemInMainHand());
        ItemStack helmet = safeClone(inv.getHelmet());
        ItemStack chest = safeClone(inv.getChestplate());
        ItemStack legs = safeClone(inv.getLeggings());
        ItemStack boots = safeClone(inv.getBoots());

        ItemStack repl = safeClone(item);

        switch (slot) {
            case WEAPON -> weapon = repl;
            case HELMET -> helmet = repl;
            case CHESTPLATE -> chest = repl;
            case LEGGINGS -> legs = repl;
            case BOOTS -> boots = repl;
        }

        ItemStack[] armors = new ItemStack[] { helmet, chest, legs, boots };

        // 3) recalcAll과 동일한 계산을 "프리뷰 state"에만 수행 (UI/속성반영 X)
        recalcAllInternal(player, preview, weapon, armors, false);

        return (int) preview.getDisplayPower();
    }

    private ItemStack safeClone(ItemStack it) {
        if (it == null || it.getType().isAir())
            return null;
        return it.clone();
    }

    private PlayerState cloneForPreview(PlayerState src) {
        PlayerState ps = new PlayerState(src.getPlayerId());

        ps.setLevel(src.getLevel());
        ps.setExp(src.getExp());

        ps.setCurrentHealth(src.getCurrentHealth());
        ps.setCurrentMana(src.getCurrentMana());

        ps.setLastDamagedAt(src.getLastDamagedAt());
        ps.setFinalMinPower(src.getFinalMinPower());
        ps.setFinalMaxPower(src.getFinalMaxPower());
        ps.setDisplayPower(src.getDisplayPower());

        ps.getBossSoulExtraAttack().clear();
        ps.getBossSoulExtraAttack().putAll(src.getBossSoulExtraAttack());

        ps.getBossSoulStatTypeByRegion().clear();
        ps.getBossSoulStatTypeByRegion().putAll(src.getBossSoulStatTypeByRegion());
        ps.getBiomeSoulLevels().putAll(src.getBiomeSoulLevels());

        ps.getActiveBuffs().clear();
        ps.getActiveBuffs().putAll(src.getActiveBuffs());

        ps.getAchievementIds().clear();
        ps.getAchievementIds().addAll(src.getAchievementIds());
        ps.getAchievementProgress().clear();
        ps.getAchievementProgress().putAll(src.getAchievementProgress());
        ps.getAchievementAchievedAt().clear();
        ps.getAchievementAchievedAt().putAll(src.getAchievementAchievedAt());
        ps.setEquippedAchievementId(src.getEquippedAchievementId());
        ps.getGachaSkillLevels().putAll(src.getGachaSkillLevels());
        ps.getGachaSkillExp().putAll(src.getGachaSkillExp());
        ps.getGachaSkillEnabled().putAll(src.getGachaSkillEnabled());
        ps.getNormalSkillLevels().putAll(src.getNormalSkillLevels());
        ps.getNormalSkillExp().putAll(src.getNormalSkillExp());
        ps.getSkillShortcuts().putAll(src.getSkillShortcuts());
        ps.getPetLevels().putAll(src.getPetLevels());
        ps.getPetExp().putAll(src.getPetExp());
        ps.setPetFood(src.getPetFood());
        ps.setSummonedPetId(src.getSummonedPetId());
        ps.setPetDrawTickets(src.getPetDrawTickets());
        ps.setPetDrawLevel(src.getPetDrawLevel());
        ps.setPetDrawExp(src.getPetDrawExp());
        ps.setGuaranteedPetAGradeDrawTickets(src.getGuaranteedPetAGradeDrawTickets());
        ps.setPetDrawLevel5RewardClaimed(src.isPetDrawLevel5RewardClaimed());
        ps.setAbilityPoints(src.getAbilityPoints());
        ps.setAbilityLevel(src.getAbilityLevel());
        ps.setAbilityExp(src.getAbilityExp());
        ps.setSecondJobCompleted(src.isSecondJobCompleted());
        ps.setSecondJobQuestStep(src.getSecondJobQuestStep());
        ps.setSecondJobQuestProgress(src.getSecondJobQuestProgress());
        ps.setThirdJobCompleted(src.isThirdJobCompleted());
        ps.setThirdJobQuestStep(src.getThirdJobQuestStep());
        ps.setThirdJobQuestProgress(src.getThirdJobQuestProgress());
        ps.getDedicatedEnhanceResources().clear();
        ps.getDedicatedEnhanceResources().putAll(src.getDedicatedEnhanceResources());
        ps.getAbilityLines().clear();
        for (PlayerState.AbilityLine line : src.getAbilityLines()) {
            if (line == null)
                continue;
            ps.getAbilityLines().add(new PlayerState.AbilityLine(
                    line.getStatId(),
                    line.getValue(),
                    line.getLevel(),
                    line.getChance(),
                    line.isLocked()));
        }

        return ps;
    }

    // =========================================================
    // ✅ recalcAll 동일 로직 (applySideEffects=true면 기존처럼 UI/속성 반영)
    // =========================================================
    private void recalcAllInternal(Player player, PlayerState state, ItemStack weaponItem, ItemStack[] armors,
            boolean applySideEffects) {
        if (state == null)
            return;

        double oldMaxHealth = state.getMaxHealth();
        double oldCurrentHealth = state.getCurrentHealth();

        state.getStats().reset();

        // ===== 기본값(필드) 초기화 =====
        state.setAttack(0);
        state.setAttackPercent(100);
        state.setCritChance(10);
        state.setCritDamage(130);
        state.setMinDamage(50);
        state.setMaxDamage(100);
        state.setMoveSpeed(100);
        state.setAttackSpeed(100);
        state.setMaxHealth(20);
        state.setDefense(0);

        state.setHpRegen(0);
        state.setMaxMana(20);
        state.setManaRegen(0);
        state.setExpGain(100);
        state.setExtraOreChance(1);
        state.setExtraOreAmountRange(1);
        state.setAccuracy(0);
        state.setEvasion(0);

        state.setNormalMonsterDamage(100);
        state.setBossMonsterDamage(100);
        state.setBasicAttackDamage(100);
        state.setSkillAttackDamage(100);
        state.setPetDamagePercent(100);
        state.setPetSkillCooldownReduction(0);
        state.setGoldGain(100);
        state.setLuck(0);
        state.setSkillCooldownReductionSeconds(0);

        // ===== 레벨 적용(필드) =====
        int level = state.getLevel();
        state.setAttack(state.getAttack() + level * 3);
        state.setDefense(state.getDefense() + level);
        state.setMaxHealth(state.getMaxHealth() + level * 10);

        state.setHpRegen(state.getHpRegen() + 1 + (level / 10.0));
        state.setMaxMana(state.getMaxMana() + 1 + level * 10);
        state.setManaRegen(state.getManaRegen() + level);
        state.setAccuracy(state.getAccuracy() + level);
        state.setEvasion(state.getEvasion() + level);

        // ===== 그룹 스탯 리셋 =====
        state.getWeaponStats().reset();
        state.getArmorStats().reset();
        state.getBossSoulStats().reset();
        state.getBuffStats().reset();
        state.getAchievementStats().reset();

        // ===== 그룹 스탯 계산 =====
        calculateWeaponStatsWithItem(player, state, weaponItem, applySideEffects);
        calculateArmorStatsWithItems(player, state, armors, applySideEffects);
        calculateBossSoulStats(state);
        calculateBuffStats(player, state);
        calculateAchievementStats(player, state);

        // ===== 합산 =====
        BasicStats totalAdd = new BasicStats();
        totalAdd.add(state.getWeaponStats());
        totalAdd.add(state.getArmorStats());
        totalAdd.add(state.getBossSoulStats());
        totalAdd.add(state.getBuffStats());
        totalAdd.add(state.getAchievementStats());
        AbilityManager.addAbilityStats(state, totalAdd);

        state.getStats().add(totalAdd);

        state.setPetDamagePercent(Math.max(0.0, state.getPetDamagePercent()));
        state.setPetSkillCooldownReduction(Math.max(0.0, Math.min(100.0, state.getPetSkillCooldownReduction())));
        state.setGoldGain(Math.max(0.0, Math.min(200.0, state.getGoldGain())));
        state.setLuck(Math.max(0.0, Math.min(100.0, state.getLuck())));
        state.setSkillCooldownReductionSeconds(
                Math.max(0.0, Math.min(10.0, state.getSkillCooldownReductionSeconds())));

        // 경험치 패스는 접속할 때 읽어 둔 메모리 캐시만 조회한다.
        ExperiencePassManager experiencePass = plugin.getExperiencePassManager();
        if (experiencePass != null) {
            state.setExpGain(state.getExpGain() + experiencePass.bonusPercent(player.getUniqueId()));
        }
        if (applySideEffects && plugin.getSkillSystemManager() != null) {
            plugin.getSkillSystemManager().applyPassiveBonuses(player);
        }

        if (plugin.getPetSystemManager() != null) {
            state.setAttack(state.getAttack() + plugin.getPetSystemManager().getPetAttackBonus(player));
        }

        if (state.getMoveSpeed() > MAX_MOVE_SPEED_PERCENT) {
            state.setMoveSpeed(MAX_MOVE_SPEED_PERCENT);
        }

        // 커스텀 체력/마나 보정
        if (oldCurrentHealth <= 0) {
            state.setCurrentHealth(state.getMaxHealth());
        } else if (oldMaxHealth > 0) {
            double healthRatio = Math.max(0.0, Math.min(1.0, oldCurrentHealth / oldMaxHealth));
            state.setCurrentHealth(state.getMaxHealth() * healthRatio);
        }
        if (state.getCurrentMana() <= 0)
            state.setCurrentMana(state.getMaxMana());
        if (state.getCurrentHealth() > state.getMaxHealth())
            state.setCurrentHealth(state.getMaxHealth());
        if (state.getCurrentMana() > state.getMaxMana())
            state.setCurrentMana(state.getMaxMana());

        // 최종 전투력
        calculateFinalPower(state);

        if (applySideEffects) {
            checkTutorialFullGearStep(player, weaponItem, armors);

            scoreboardManager.updatePowerLine(player, state);
            scoreboardManager.updateCooldownRows(player);
            applyAttributes(player, state);
            sendStatusActionBar(player, state, "");
        }
    }

    private void checkTutorialFullGearStep(Player player, ItemStack weaponItem, ItemStack[] armors) {
        if (player == null || !player.isOnline())
            return;

        TutorialManager tutorialManager = plugin.getTutorialManager();
        if (tutorialManager == null)
            return;

        // 튜토리얼 월드에서만 검사
        if (!tutorialManager.isInTutorialWorld(player))
            return;

        // 이 단계에서만 처리. completeTutorialStep(player, 3)은 tutorial 값을 4로 올림.
        if (tutorialManager.getTutorialStep(player) != 3)
            return;

        // 손에 무기 필요
        if (weaponItem == null || weaponItem.getType().isAir())
            return;

        EnhanceInfo.Profile weaponProfile = EnhanceInfo.match(weaponItem);
        if (weaponProfile == null || !EnhanceInfo.isWeaponProfile(weaponProfile))
            return;

        // 소유자 불일치면 실제 계산에 안 들어가니까 제외
        if (!canUseEnhancedStats(player, weaponItem, false))
            return;

        // 모든 방어구 필요
        if (armors == null || armors.length < 4)
            return;

        for (ItemStack armor : armors) {
            if (armor == null || armor.getType().isAir())
                return;

            EnhanceInfo.Profile armorProfile = EnhanceInfo.match(armor);
            if (armorProfile == null || !EnhanceInfo.isArmorProfile(armorProfile))
                return;

            // 소유자 불일치면 실제 계산에 안 들어가니까 제외
            if (!canUseEnhancedStats(player, armor, false))
                return;
        }

        tutorialManager.completeTutorialStep(player, 3);
    }

    private void calculateWeaponStats(Player player, PlayerState state) {
        ItemStack main = player.getInventory().getItemInMainHand();
        calculateWeaponStatsWithItem(player, state, main, true);
    }

    private void calculateWeaponStatsWithItem(Player player, PlayerState state, ItemStack main,
            boolean warnOwnerMismatch) {
        BasicStats weaponStats = state.getWeaponStats();
        weaponStats.reset();

        if (main == null || main.getType().isAir())
            return;
        if (!canUseEnhancedStats(player, main, warnOwnerMismatch))
            return;

        EnhanceInfo.Profile prof = EnhanceInfo.match(main);

        // 방어구를 손에 들고 있을 때 무기 공격 스탯으로 잘못 반영되는 현상 방지
        if (prof != null && !EnhanceInfo.isWeaponProfile(prof)) {
            return;
        }

        // ✅ 바닐라 무기 공격력 먼저 반영
        double vanillaAttack = getVanillaMainhandAttackDamage(main);
        weaponStats.setAttack(vanillaAttack);

        // ✅ 강화 프로필이 없는 일반 바닐라 무기도 공격력은 반영되게
        if (prof == null) {
            SpecialEnchant.addEnergyStats(main, weaponStats);
            return;
        }

        int total = EnhanceInfo.snapshot(main, prof).total;
        double effMul = EnhanceInfo.enhanceEfficiencyMultiplier(main);

        if ("pickaxe_bonus".equals(prof.id)) {
            // 곡괭이 자원강화 전용 보너스
            // 풀강(8800%) 기준: 추가 광물 확률 +80%, 추가 광물 개수 +3
            double effectiveTotal = total * effMul;
            weaponStats.setExtraOreChance(
                    weaponStats.getExtraOreChance() + EnhanceInfo.pickaxeBonusChanceFromTotal(effectiveTotal));
            weaponStats.setExtraOreAmountRange(
                    weaponStats.getExtraOreAmountRange() + EnhanceInfo.pickaxeBonusAmountFromTotal(effectiveTotal));
        } else if (EnhanceInfo.isAxeEfficiencyProfile(prof)) {
            // 도끼 자원강화는 효율 인챈트 표시/적용 전용입니다.
        } else {
            // ✅ 강화 수치는 공격력%로 반영
            weaponStats.setAttackPercent(total * effMul);
        }

        // ✅ 에너지 강화 추가
        if (!EnhanceInfo.isAxeEfficiencyProfile(prof)) {
            addScaledEnergyStats(main, weaponStats, effMul);
        }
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

    private void calculateArmorStats(Player player, PlayerState state) {
        PlayerInventory inv = player.getInventory();
        ItemStack[] armors = new ItemStack[] {
                inv.getHelmet(),
                inv.getChestplate(),
                inv.getLeggings(),
                inv.getBoots()
        };
        calculateArmorStatsWithItems(player, state, armors, true);
    }

    private void calculateArmorStatsWithItems(Player player, PlayerState state, ItemStack[] armors,
            boolean warnOwnerMismatch) {
        BasicStats armorStats = state.getArmorStats();
        armorStats.reset();

        if (armors == null || armors.length < 4)
            return;

        double totalAcc = 0;
        double totalHp = 0;
        double totalDef = 0;
        double totalRegen = 0;

        for (ItemStack item : armors) {
            if (item == null || item.getType().isAir())
                continue;
            if (!canUseEnhancedStats(player, item, warnOwnerMismatch))
                continue;

            EnhanceInfo.Profile prof = EnhanceInfo.match(item);
            if (prof == null)
                continue;

            int total = EnhanceInfo.snapshot(item, prof).total;

            double effMul = EnhanceInfo.enhanceEfficiencyMultiplier(item);

            switch (prof.id) {
                case "acc_helmet" -> totalAcc += (total / 10.0) * effMul;
                case "maxhp_chest" -> totalHp += total * effMul;
                case "def_legs" -> totalDef += (total / 10.0) * effMul;
                case "regen_boots" -> totalRegen += total * effMul;
            }
            addScaledEnergyStats(item, armorStats, effMul);
            SmithingTemplateEnhancementManager.addTemplateStats(item, armorStats);
        }

        armorStats.setAccuracy(totalAcc);
        armorStats.setMaxHealth(totalHp);
        armorStats.setDefense(totalDef);
        armorStats.setHpRegen(totalRegen);
    }

    private void calculateBossSoulStats(PlayerState state) {
        BasicStats bossStats = state.getBossSoulStats();
        bossStats.reset();

        Map<String, Integer> values = state.getBossSoulExtraAttack();
        Map<String, String> types = state.getBossSoulStatTypeByRegion();

        for (BossRegionType t : BossRegionType.values()) {
            String soulKey = t.name();

            int applied = values.getOrDefault(soulKey, 0);
            if (applied <= 0)
                continue;

            String type = types.getOrDefault(soulKey, t.getSoulStat().name());
            double realValue = RPG_Server.getInstance()
                    .getBossRegionManager()
                    .applySoulFormula(type, applied);

            switch (type) {
                case "ATTACK" -> bossStats.setAttack(bossStats.getAttack() + realValue);
                case "ATTACK_PERCENT" -> bossStats.setAttackPercent(bossStats.getAttackPercent() + realValue);
                case "CRIT_CHANCE" -> bossStats.setCritChance(bossStats.getCritChance() + realValue);
                case "CRIT_DAMAGE" -> bossStats.setCritDamage(bossStats.getCritDamage() + realValue);
                case "MIN_DAMAGE" -> bossStats.setMinDamage(bossStats.getMinDamage() + realValue);
                case "MAX_DAMAGE" -> bossStats.setMaxDamage(bossStats.getMaxDamage() + realValue);
                case "MOVE_SPEED" -> bossStats.setMoveSpeed(bossStats.getMoveSpeed() + realValue);
                case "ATTACK_SPEED" -> bossStats.setAttackSpeed(bossStats.getAttackSpeed() + realValue);
                case "MAX_HEALTH" -> bossStats.setMaxHealth(bossStats.getMaxHealth() + realValue);
                case "DEFENSE" -> bossStats.setDefense(bossStats.getDefense() + realValue);
                case "HP_REGEN" -> bossStats.setHpRegen(bossStats.getHpRegen() + realValue);
                case "MAX_MANA" -> bossStats.setMaxMana(bossStats.getMaxMana() + realValue);
                case "MANA_REGEN" -> bossStats.setManaRegen(bossStats.getManaRegen() + realValue);
                case "EXP_GAIN" -> bossStats.setExpGain(bossStats.getExpGain() + realValue);
                case "EXTRA_ORE_CHANCE" -> bossStats.setExtraOreChance(bossStats.getExtraOreChance() + realValue);
                case "EXTRA_ORE_AMOUNT_RANGE" ->
                    bossStats.setExtraOreAmountRange(bossStats.getExtraOreAmountRange() + realValue);
                case "BASIC_ATTACK_DAMAGE" ->
                    bossStats.setBasicAttackDamage(bossStats.getBasicAttackDamage() + realValue);
                case "NORMAL_MONSTER_DAMAGE" ->
                    bossStats.setNormalMonsterDamage(bossStats.getNormalMonsterDamage() + realValue);
                case "SKILL_ATTACK_DAMAGE" ->
                    bossStats.setSkillAttackDamage(bossStats.getSkillAttackDamage() + realValue);
                case "BOSS_MONSTER_DAMAGE" ->
                    bossStats.setBossMonsterDamage(bossStats.getBossMonsterDamage() + realValue);
                case "ACCURACY" -> bossStats.setAccuracy(bossStats.getAccuracy() + realValue);
                case "EVASION" -> bossStats.setEvasion(bossStats.getEvasion() + realValue);
            }
        }

        if (plugin.getBiomeSoulManager() != null) {
            plugin.getBiomeSoulManager().applyStats(state, bossStats);
        }
    }

    private void calculateBuffStats(Player player, PlayerState state) {
        BasicStats buff = buffManager.getTotalBuffEffect(player);
        state.getBuffStats().reset();
        state.getBuffStats().add(buff);
    }

    private void calculateAchievementStats(Player player, PlayerState state) {
        BasicStats ach = achievementManager.getTotalAchievementEffect(player);
        state.getAchievementStats().reset();
        state.getAchievementStats().add(ach);
    }

    private void calculateFinalPower(PlayerState state) {
        double atk = state.getAttack();
        double atkPercent = state.getAttackPercent();
        double minDamagePercent = state.getMinDamage();
        double maxDamagePercent = state.getMaxDamage();

        double realMin = minDamagePercent;
        if (realMin > maxDamagePercent)
            realMin = maxDamagePercent;

        double atkMul = (atkPercent / 100.0);
        double minMul = realMin / 100.0;
        double maxMul = maxDamagePercent / 100.0;

        double minPower = atk * atkMul * minMul;
        double maxPower = atk * atkMul * maxMul;
        state.setFinalMinPower(minPower);
        state.setFinalMaxPower(maxPower);

        double avgBase = (minPower + maxPower) / 2.0;
        avgBase = avgBase + (state.getAccuracy());
        avgBase = avgBase + (state.getEvasion());
        avgBase = avgBase + (state.getDefense());

        // 최대체력 / 체력재생 전투력 반영
        avgBase = avgBase + (state.getMaxHealth() / 100.0);
        avgBase = avgBase + (state.getHpRegen() / 10.0);

        avgBase = avgBase * (1.0 + ((state.getCritChance() / 100.0) * (state.getCritDamage() / 100.0)));
        avgBase = avgBase * (1.0 + (state.getNormalMonsterDamage() + state.getBossMonsterDamage()
                + state.getBasicAttackDamage() + state.getSkillAttackDamage() - 400.0) / 400.0);
        avgBase = avgBase * (1.0 + ((state.getAttackSpeed() - 100.0) / 100.0) / 5.0);

        int powerInt = (int) Math.round(avgBase);
        state.setDisplayPower(powerInt);
    }

    @EventHandler
    public void onItemHeldChange(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            recalcAll(player);
            Bukkit.getScheduler().runTask(plugin, () -> scoreboardManager.updateCooldownRows(player));
        });
    }

    @EventHandler
    public void onArmorChange(PlayerArmorChangeEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> recalcAll(player));
    }

    @EventHandler
    public void onSwapHandItems(PlayerSwapHandItemsEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> {
            recalcAll(player);
            Bukkit.getScheduler().runTask(plugin, () -> scoreboardManager.updateCooldownRows(player));
        });
    }

    @EventHandler
    public void onDropItem(PlayerDropItemEvent event) {
        Player player = event.getPlayer();

        if (player.getWorld().getName().equalsIgnoreCase("tutorial")) {
            event.setCancelled(true);
            player.sendMessage("§c튜토리얼 월드에서는 아이템을 버릴 수 없습니다.");
            return;
        }
        Bukkit.getScheduler().runTask(plugin, () -> recalcAll(player));
    }

    @EventHandler
    public void onPickupItem(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player))
            return;

        VanillaTreasureSpiderManager treasureManager = plugin.getVanillaTreasureSpiderManager();
        ItemStack pickedStack = event.getItem().getItemStack();
        if (treasureManager != null && treasureManager.isNaturalChestGoldBag(pickedStack)) {
            event.setCancelled(true);
            if (treasureManager.tryConsumeNaturalChestGoldBag(player, pickedStack)) {
                event.getItem().remove();
            }
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> recalcAll(player));
    }

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player))
            return;

        VanillaTreasureSpiderManager treasureManager = plugin.getVanillaTreasureSpiderManager();
        if (treasureManager != null) {
            ItemStack current = event.getCurrentItem();
            if (treasureManager.isNaturalChestGoldBag(current)) {
                event.setCancelled(true);
                if (treasureManager.tryConsumeNaturalChestGoldBag(player, current)) {
                    event.setCurrentItem(null);
                }
                return;
            }

            ItemStack cursor = event.getCursor();
            if (treasureManager.isNaturalChestGoldBag(cursor)) {
                event.setCancelled(true);
                if (treasureManager.tryConsumeNaturalChestGoldBag(player, cursor)) {
                    event.setCursor(null);
                }
                return;
            }

            int hotbarButton = event.getHotbarButton();
            if (hotbarButton >= 0) {
                ItemStack hotbarItem = player.getInventory().getItem(hotbarButton);
                if (treasureManager.isNaturalChestGoldBag(hotbarItem)) {
                    event.setCancelled(true);
                    if (treasureManager.tryConsumeNaturalChestGoldBag(player, hotbarItem)) {
                        player.getInventory().setItem(hotbarButton, null);
                    }
                    return;
                }
            }

            if (event.getClick() == ClickType.SWAP_OFFHAND) {
                ItemStack offhand = player.getInventory().getItemInOffHand();
                if (treasureManager.isNaturalChestGoldBag(offhand)) {
                    event.setCancelled(true);
                    if (treasureManager.tryConsumeNaturalChestGoldBag(player, offhand)) {
                        player.getInventory().setItemInOffHand(new ItemStack(Material.AIR));
                    }
                    return;
                }
            }
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> recalcAll(player), 1L);
    }

    @EventHandler(ignoreCancelled = true)
    public void onEnhancedItemDurability(PlayerItemDamageEvent event) {
        ItemStack item = event.getItem();
        if (item == null || item.getType().isAir())
            return;

        EnhanceInfo.Profile profile = EnhanceInfo.match(item);
        if (profile == null)
            return;
        // 강화 가능한 재질이라는 이유만으로 일반 장비에 강화 PDC/0강 로어를 만들면 안 된다.
        // 실제 강화 데이터가 있는 장비에만 내구도 보호와 로어 갱신을 적용한다.
        if (!EnhanceInfo.hasEnhanceData(item))
            return;

        // 강화된 아이템이면 90% 확률로 내구도 감소 취소
        if (ThreadLocalRandom.current().nextDouble(100.0) < 50.0) {
            event.setCancelled(true);
            event.setDamage(0);
            return;
        }

        if (item.getType().getMaxDurability() <= 0)
            return;
        ItemMeta meta = item.getItemMeta();
        if (!(meta instanceof org.bukkit.inventory.meta.Damageable dmgMeta))
            return;

        int beforeTier = EnhanceInfo.durabilityPenaltyTier(item);
        int max = item.getType().getMaxDurability();
        int current = dmgMeta.getDamage();
        int incoming = Math.max(0, event.getDamage());
        int maxAllowedDamage = max - 1;
        int next = current + incoming;

        if (next > maxAllowedDamage) {
            int allowed = maxAllowedDamage - current;
            if (allowed <= 0) {
                event.setCancelled(true);
                event.setDamage(0);
            } else {
                event.setDamage(allowed);
            }
        }

        int applied = Math.max(0, event.getDamage());
        int predictedDamage = Math.min(max - 1, current + applied);
        int remain = Math.max(0, max - predictedDamage);
        int pct = (int) Math.round((remain * 100.0) / max);

        int afterTier;
        if (pct >= 71)
            afterTier = 0;
        else if (pct >= 51)
            afterTier = 1;
        else if (pct >= 31)
            afterTier = 2;
        else if (pct >= 21)
            afterTier = 3;
        else if (pct >= 11)
            afterTier = 4;
        else if (pct >= 6)
            afterTier = 5;
        else
            afterTier = 6;

        if (beforeTier != afterTier) {
            Bukkit.getScheduler().runTask(plugin, () -> {
                EnhanceInfo.recomputeTotalAndLore(item, profile);
                recalcAll(event.getPlayer());
            });
        }
    }

    @EventHandler
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        if (containsLockedEnhancedItem(event.getInventory().getItem(0), event.getInventory().getItem(1))) {
            event.setResult(null);
        }
    }

    @EventHandler
    public void onPrepareGrindstone(PrepareGrindstoneEvent event) {
        if (containsLockedEnhancedItem(event.getInventory().getItem(0), event.getInventory().getItem(1))) {
            event.setResult(null);
        }
    }

    @EventHandler
    public void onPrepareSmithing(PrepareSmithingEvent event) {
        if (containsLockedEnhancedItem(event.getInventory().getItem(0), event.getInventory().getItem(1),
                event.getInventory().getItem(2))) {
            event.setResult(null);
        }
    }

    @EventHandler
    public void onPrepareCraft(PrepareItemCraftEvent event) {
        if (isSmithingTemplate(event.getRecipe() != null ? event.getRecipe().getResult() : null)) {
            event.getInventory().setResult(null);
            warnSmithingTemplateCopy(event);
            return;
        }
        if (containsLockedEnhancedItem(event.getInventory().getMatrix())) {
            event.getInventory().setResult(null);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPrepareEnchant(org.bukkit.event.enchantment.PrepareItemEnchantEvent event) {
        if (containsLockedEnhancedItem(event.getItem())) {
            event.setCancelled(true);
            event.getEnchanter().sendMessage("§c강화 로어가 있는 장비는 인챈트 테이블에서 사용할 수 없습니다.");
        }
    }

    private boolean containsLockedEnhancedItem(ItemStack... items) {
        if (items == null)
            return false;
        for (ItemStack it : items) {
            if (it == null || it.getType().isAir())
                continue;
            if (EnhanceInfo.hasEnhanceData(it))
                return true;
        }
        return false;
    }

    private boolean isSmithingTemplate(ItemStack item) {
        return item != null && item.getType().name().endsWith("_SMITHING_TEMPLATE");
    }

    private void warnSmithingTemplateCopy(PrepareItemCraftEvent event) {
        for (HumanEntity viewer : event.getViewers()) {
            if (!(viewer instanceof Player player))
                continue;

            long now = System.currentTimeMillis();
            long last = smithingTemplateCopyWarnCooldown.getOrDefault(player.getUniqueId(), 0L);
            if (now - last < 2000L)
                continue;

            smithingTemplateCopyWarnCooldown.put(player.getUniqueId(), now);
            player.sendMessage(ChatColor.RED + "대장장이 형판 복사 금지");
        }
    }

    private boolean canUseEnhancedStats(Player player, ItemStack item, boolean warn) {
        if (player == null || item == null || item.getType().isAir())
            return true;
        if (!EnhanceInfo.hasEnhanceData(item))
            return true;
        if (EnhanceInfo.isOwnedBy(item, player.getUniqueId()))
            return true;

        if (!warn)
            return false;
        long now = System.currentTimeMillis();
        long last = ownerWarnCooldown.getOrDefault(player.getUniqueId(), 0L);
        if (now - last > 3000L) {
            ownerWarnCooldown.put(player.getUniqueId(), now);
            String itemName = item.getItemMeta() != null && item.getItemMeta().displayName() != null
                    ? LegacyComponentSerializer.legacySection().serialize(item.getItemMeta().displayName())
                    : item.getType().name();
            player.sendMessage("§c" + itemName + "의 소유자가 아니여서 강화효과를 적용받고있지 않습니다.");
        }
        return false;
    }

    private void addScaledEnergyStats(ItemStack item, BasicStats target, double mul) {
        BasicStats tmp = new BasicStats();
        SpecialEnchant.addEnergyStats(item, tmp);
        tmp.multiply(mul);
        target.add(tmp);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p))
            return;

        PlayerState state = getState(p.getUniqueId());

        if (e instanceof EntityDamageByEntityEvent de) {
            Entity damager = de.getDamager();

            if (damager instanceof Player
                    || damager instanceof Projectile proj && proj.getShooter() instanceof Player) {
                if (plugin.getPvpZoneManager() != null
                        && plugin.getPvpZoneManager().shouldDeferToLeftClickSkill(de, p)) {
                    return;
                }
                if (plugin.getPvpZoneManager() != null && plugin.getPvpZoneManager().handlePlayerCausedDamage(de, p)) {
                    return;
                }
                e.setCancelled(true);
                e.setDamage(0.0);
                return;
            }
        }
        String safeWorldName = p.getWorld().getName();
        if (safeWorldName.equalsIgnoreCase("island")
                || safeWorldName.equalsIgnoreCase("tutorial")
                || safeWorldName.equalsIgnoreCase("world")) {
            e.setCancelled(true);
            e.setDamage(0.0);
            return;
        }
        if (state == null)
            return;
        // 펫 탑승 중 끼임 데미지 방지
        if ((e.getCause() == EntityDamageEvent.DamageCause.SUFFOCATION
                || e.getCause() == EntityDamageEvent.DamageCause.FALL)
                && plugin.getPetSystemManager() != null
                && plugin.getPetSystemManager().isPetRiding(p.getUniqueId())) {
            e.setCancelled(true);
            e.setDamage(0.0);
            return;
        }
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL
                && plugin.getSkillSystemManager() != null
                && plugin.getSkillSystemManager().doubleJumpInputState.getOrDefault(p.getUniqueId(), 0) >= 3) {
            e.setCancelled(true);
            e.setDamage(0.0);
            return;
        }
        if (state.getCurrentHealth() <= 0)
            return;
        if (p.isDead())
            return;
        AttributeInstance attr = p.getAttribute(Attribute.MAX_HEALTH);
        if (attr != null && attr.getValue() != 20)
            recalcAll(p);

        double dmg = e.getFinalDamage();

        MonsterInstance mobInst = null;
        boolean fromMobProjectile = false;
        LivingEntity attacker = null;

        // 패링성공
        // 스킬무적시간 (패링포함)
        if (plugin.getSkillSystemManager() != null
                && plugin.getSkillSystemManager().isInvincible(p.getUniqueId(), System.currentTimeMillis())) {
            e.setCancelled(true);
            e.setDamage(0.0);
            return;
        }
        if (e instanceof EntityDamageByEntityEvent de) {
            Entity damager = de.getDamager();

            if (damager instanceof LivingEntity living && !(living instanceof Player)) {
                attacker = living;
            } else if (damager instanceof Projectile proj) {
                attacker = resolveMobProjectileAttacker(proj);
                fromMobProjectile = true;
            }

            if (attacker != null && isMonsterCandidate(attacker)) {
                mobInst = plugin.getMonsterManager().getInstance(attacker);

                if (mobInst == null) {
                    int level = plugin.getMobSpawner().getLocationToLevel(attacker);
                    plugin.getMobSpawner().setupMonster(attacker, level, false);
                    mobInst = plugin.getMonsterManager().getInstance(attacker);
                }
            }
        }

        // 몹이 아니면 그대로 커스텀 HP만 깎음
        if (mobInst == null) {

            if (p.getNoDamageTicks() > 0) {

                e.setDamage(0);
                e.setCancelled(true);
                return;
            }
            e.setDamage(0);
            applyAttributes(p, state);
            double newHp = state.getCurrentHealth() - dmg;
            if (newHp < 0)
                newHp = 0;
            state.setCurrentHealth(newHp);
            state.setLastDamagedAt(System.currentTimeMillis());
            triggerBleedScreenEffect(p);
            // p.playHurtAnimation(0f);
            // p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 1.0f, 1.0f);

            String damageText;
            if (dmg >= 1.0) {
                damageText = String.valueOf((int) dmg);
            } else {
                double rounded = Math.round(dmg * 10.0) / 10.0;
                if (rounded < 0.1)
                    rounded = 0.1;
                damageText = String.format("%.1f", rounded);
            }

            if (state.getCurrentHealth() <= 0) {
                state.setCurrentHealth(0);
                applyAttributes(p, state);
                sendStatusActionBar(p, state, "§4§l-" + damageText);
                p.setHealth(0.0);
                return;
            }

            applyAttributes(p, state);
            sendStatusActionBar(p, state, "§4§l-" + damageText);
            return;
        }

        // ===== (A) 회피 판정 =====
        if (plugin.getSkillSystemManager() != null
                && plugin.getSkillSystemManager().tryConsumeAnyParry(p)) {
            e.setCancelled(true);
            e.setDamage(0.0);
            return;
        }

        String worldName = p.getWorld().getName();
        boolean dodgeDisabledWorld = worldName.equalsIgnoreCase("InfiniteTowerWorld")
                || worldName.equalsIgnoreCase("BossWorld")
                || worldName.equalsIgnoreCase("PartyQuestWorld");

        double mobAcc = mobInst.getStats().getAccuracy();
        double playerEva = state.getEvasion();

        if (!dodgeDisabledWorld) {

            double diff = playerEva - mobAcc;
            double dodgeChance = Math.max(0, diff * 1.0);
            dodgeChance = Math.min(90, dodgeChance);

            if (Math.random() * 100.0 < dodgeChance) {
                e.setDamage(0);
                e.setCancelled(true);
                sendStatusActionBar(p, state, "§3§l회피!");
                return;
            }
        }

        // ===== (B) 몹 공격력 기반 데미지 =====
        dmg = mobInst.getStats().getAttack();

        // ===== (C) 방어 계산 =====
        double def = state.getDefense();
        double pen = Math.max(0.0, mobAcc - playerEva);
        double effDef = Math.max(0.0, def - pen);
        dmg = dmg / (1.0 + (effDef / 500.0));

        // ===== (D) 커스텀 HP 차감 =====
        double newHp = state.getCurrentHealth() - dmg;
        if (newHp < 0)
            newHp = 0;
        state.setCurrentHealth(newHp);
        state.setLastDamagedAt(System.currentTimeMillis());

        triggerBleedScreenEffect(p);
        e.setDamage(0);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_HURT, 1.0f, 1.0f);
        p.playHurtAnimation(0f);
        damageAllArmor(p);
        // 피격 밀림
        if (e instanceof EntityDamageByEntityEvent de) {
            Entity damager = de.getDamager();

            if (damager instanceof LivingEntity living) {
                applySafeKnockback(p, living, 0.4, 0.35);
            } else if (damager instanceof Projectile proj && proj.getShooter() instanceof Entity shooter) {
                applySafeKnockback(p, shooter, 0.4, 0.35);
            }
        }
        String damageText;
        if (dmg >= 1.0) {
            damageText = String.valueOf((int) dmg);
        } else {
            double rounded = Math.round(dmg * 10.0) / 10.0;
            if (rounded < 0.1)
                rounded = 0.1;
            damageText = String.format("%.1f", rounded);
        }

        if (state.getCurrentHealth() <= 0) {
            InfiniteTowerManager tm = RPG_Server.getInstance().getInfiniteTowerManager();
            if (tm.isChallenging(p.getUniqueId())) {
                tm.endChallenge(p.getUniqueId(), false, "시련의 탑 이용도중 사망하였습니다.");
                p.setRespawnLocation(tm.exitLocation(), true);
            }
            state.setCurrentHealth(0);
            applyAttributes(p, state);
            sendStatusActionBar(p, state, "§4§l-" + damageText);
            p.setHealth(0.0);
            return;
        }
        applyAttributes(p, state);
        sendStatusActionBar(p, state, "§4§l-" + damageText);
    }

    public boolean applyMonsterSkillDamage(Player target, MonsterInstance mobInst, double rawDamage) {
        if (target == null || mobInst == null || rawDamage <= 0.0)
            return false;

        PlayerState state = getState(target.getUniqueId());
        if (state == null)
            return false;
        if (state.getCurrentHealth() <= 0)
            return false;
        if (target.isDead())
            return false;

        if (plugin.getSkillSystemManager() != null
                && plugin.getSkillSystemManager().tryConsumeAnyParry(target)) {
            return false;
        }

        String worldName = target.getWorld().getName();
        boolean dodgeDisabledWorld = worldName.equalsIgnoreCase("InfiniteTowerWorld")
                || worldName.equalsIgnoreCase("BossWorld")
                || worldName.equalsIgnoreCase("PartyQuestWorld");

        double mobAcc = mobInst.getStats().getAccuracy();
        double playerEva = state.getEvasion();

        if (!dodgeDisabledWorld) {
            double diff = playerEva - mobAcc;
            double dodgeChance = Math.max(0, diff * 1.0);
            dodgeChance = Math.min(90, dodgeChance);

            if (Math.random() * 100.0 < dodgeChance) {
                sendStatusActionBar(target, state, "§3§l회피!");
                return false;
            }
        }

        double def = state.getDefense();
        double pen = Math.max(0.0, mobAcc - playerEva);
        double effDef = Math.max(0.0, def - pen);
        double dmg = rawDamage / (1.0 + (effDef / 500.0));

        double newHp = state.getCurrentHealth() - dmg;
        if (newHp < 0)
            newHp = 0;
        state.setCurrentHealth(newHp);
        state.setLastDamagedAt(System.currentTimeMillis());

        triggerBleedScreenEffect(target);
        target.playSound(target.getLocation(), Sound.ENTITY_PLAYER_HURT, 1.0f, 1.0f);
        target.playHurtAnimation(0f);
        damageAllArmor(target);

        LivingEntity attacker = mobInst.getEntity();
        if (attacker != null) {
            applySafeKnockback(target, attacker, 0.4, 0.35);
        }

        String damageText;
        if (dmg >= 1.0) {
            damageText = String.valueOf((int) dmg);
        } else {
            double rounded = Math.round(dmg * 10.0) / 10.0;
            if (rounded < 0.1)
                rounded = 0.1;
            damageText = String.format("%.1f", rounded);
        }

        if (state.getCurrentHealth() <= 0) {
            InfiniteTowerManager tm = RPG_Server.getInstance().getInfiniteTowerManager();
            if (tm.isChallenging(target.getUniqueId())) {
                tm.endChallenge(target.getUniqueId(), false, "§c시련탑 이용중 사망했습니다.");
                target.setRespawnLocation(tm.exitLocation(), true);
            }
            state.setCurrentHealth(0);
            applyAttributes(target, state);
            sendStatusActionBar(target, state, "§4§l-" + damageText);
            target.setHealth(0.0);
            return true;
        }

        applyAttributes(target, state);
        sendStatusActionBar(target, state, "§4§l-" + damageText);
        return true;
    }

    public boolean applyMonsterSkillMaxHealthDamage(Player target, MonsterInstance mobInst, double maxHealthPercent) {
        if (target == null || mobInst == null || maxHealthPercent <= 0.0)
            return false;

        PlayerState state = getState(target.getUniqueId());
        if (state == null)
            return false;

        double rawDamage = Math.max(0.0, state.getMaxHealth() * maxHealthPercent);
        return applyMonsterSkillDamage(target, mobInst, rawDamage);
    }

    public boolean applyMonsterSkillFixedMaxHealthDamage(Player target, MonsterInstance mobInst,
            double maxHealthPercent) {
        if (target == null || mobInst == null || maxHealthPercent <= 0.0)
            return false;

        PlayerState state = getState(target.getUniqueId());
        if (state == null)
            return false;
        if (state.getCurrentHealth() <= 0)
            return false;
        if (target.isDead())
            return false;

        if (plugin.getSkillSystemManager() != null
                && plugin.getSkillSystemManager().tryConsumeAnyParry(target)) {
            return false;
        }

        double dmg = Math.max(0.0, state.getMaxHealth() * maxHealthPercent);
        if (dmg <= 0.0)
            return false;

        double newHp = state.getCurrentHealth() - dmg;
        if (newHp < 0)
            newHp = 0;
        state.setCurrentHealth(newHp);
        state.setLastDamagedAt(System.currentTimeMillis());

        triggerBleedScreenEffect(target);
        target.playSound(target.getLocation(), Sound.ENTITY_PLAYER_HURT, 1.0f, 0.85f);
        target.playHurtAnimation(0f);
        damageAllArmor(target);

        LivingEntity attacker = mobInst.getEntity();
        if (attacker != null) {
            applySafeKnockback(target, attacker, 0.35, 0.25);
        }

        String damageText;
        if (dmg >= 1.0) {
            damageText = String.valueOf((int) dmg);
        } else {
            double rounded = Math.round(dmg * 10.0) / 10.0;
            if (rounded < 0.1)
                rounded = 0.1;
            damageText = String.format("%.1f", rounded);
        }

        if (state.getCurrentHealth() <= 0) {
            InfiniteTowerManager tm = RPG_Server.getInstance().getInfiniteTowerManager();
            if (tm.isChallenging(target.getUniqueId())) {
                tm.endChallenge(target.getUniqueId(), false, "§c시련탑 이용중 사망했습니다.");
                target.setRespawnLocation(tm.exitLocation(), true);
            }
            state.setCurrentHealth(0);
            applyAttributes(target, state);
            sendStatusActionBar(target, state, "§4§l-" + damageText);
            target.setHealth(0.0);
            return true;
        }

        applyAttributes(target, state);
        sendStatusActionBar(target, state, "§4§l-" + damageText);
        return true;
    }

    public void damageAllArmor(Player p) {
        PlayerInventory inv = p.getInventory();

        ItemStack[] armors = {
                inv.getHelmet(),
                inv.getChestplate(),
                inv.getLeggings(),
                inv.getBoots()
        };

        for (ItemStack armor : armors) {
            if (armor == null || armor.getType().isAir())
                continue;
            if (!(armor.getItemMeta() instanceof Damageable meta))
                continue;

            int max = armor.getType().getMaxDurability();
            if (max <= 0)
                continue;

            int currentDamage = meta.getDamage();
            if (currentDamage < max) {
                meta.setDamage(currentDamage + 1);
                armor.setItemMeta(meta);
            }
        }
    }

    private void applySafeKnockback(Player p, Entity source, double horizontalPower, double yPower) {
        if (p == null || !p.isValid() || source == null || !source.isValid())
            return;

        Vector dir = p.getLocation().toVector().subtract(source.getLocation().toVector());

        // Y는 수평 넉백 계산에 방해되니 먼저 제거
        dir.setY(0);

        // 길이가 너무 작으면 normalize 금지
        if (dir.lengthSquared() <= 1.0e-6) {
            return;
        }

        dir.normalize().multiply(horizontalPower);
        dir.setY(yPower);

        if (!Double.isFinite(dir.getX()) || !Double.isFinite(dir.getY()) || !Double.isFinite(dir.getZ())) {
            return;
        }

        p.setVelocity(dir);
    }

    private boolean isMonsterCandidate(LivingEntity entity) {
        return entity instanceof Mob;
    }

    private LivingEntity resolveMobProjectileAttacker(Projectile projectile) {
        if (projectile == null)
            return null;

        if (projectile.getShooter() instanceof LivingEntity shooter
                && !(shooter instanceof Player)
                && isMonsterCandidate(shooter)) {
            return shooter;
        }

        String raw = projectile.getPersistentDataContainer().get(
                new NamespacedKey(plugin, MOB_PROJECTILE_SHOOTER_UUID_KEY),
                PersistentDataType.STRING);
        if (raw == null || raw.isBlank())
            return null;

        try {
            Entity entity = Bukkit.getEntity(UUID.fromString(raw));
            if (entity instanceof LivingEntity living
                    && !(living instanceof Player)
                    && isMonsterCandidate(living)) {
                return living;
            }
        } catch (IllegalArgumentException ignored) {
        }

        return null;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMobProjectileLaunch(ProjectileLaunchEvent event) {
        Projectile projectile = event.getEntity();
        if (!(projectile.getShooter() instanceof LivingEntity shooter))
            return;
        if (shooter instanceof Player)
            return;
        if (!isMonsterCandidate(shooter))
            return;

        MonsterInstance inst = plugin.getMonsterManager().getInstance(shooter);
        if (inst == null) {
            int level = plugin.getMobSpawner().getLocationToLevel(shooter);
            plugin.getMobSpawner().setupMonster(shooter, level, false);
            inst = plugin.getMonsterManager().getInstance(shooter);
        }
        if (inst == null)
            return;

        projectile.getPersistentDataContainer().set(
                new NamespacedKey(plugin, MOB_PROJECTILE_SHOOTER_UUID_KEY),
                PersistentDataType.STRING,
                shooter.getUniqueId().toString());
    }

    @EventHandler
    public void onRegain(EntityRegainHealthEvent e) {
        if (!(e.getEntity() instanceof Player p))
            return;

        if (e.getRegainReason() != EntityRegainHealthEvent.RegainReason.SATIATED) {
            e.setCancelled(true);
            return;
        }

        PlayerState state = getState(p.getUniqueId());
        if (state == null) {
            e.setCancelled(true);
            return;
        }

        long now = System.currentTimeMillis();
        long lastHit = state.getLastDamagedAt();

        if (lastHit > 0 && (now - lastHit) < regainTick) {
            e.setCancelled(true);
            return;
        }

        e.setAmount(0.0); // 바닐라 체력 회복 막기

        double regen = Math.max(0.0, state.getHpRegen());
        if (regen <= 0.0)
            return;

        double oldHp = Math.max(0.0, Math.min(state.getCurrentHealth(), state.getMaxHealth()));
        double newHp = Math.min(state.getMaxHealth(), oldHp + regen);
        double gained = newHp - oldHp;

        if (gained <= 0.0)
            return;

        state.setCurrentHealth(newHp);
        applyAttributes(p, state);

        String healText;
        if (gained >= 1.0) {
            healText = "§2+" + (int) Math.round(gained);
        } else {
            double rounded = Math.round(gained * 10.0) / 10.0;
            if (rounded < 0.1)
                rounded = 0.1;
            healText = "§2+" + String.format("%.1f", rounded);
        }

        sendStatusActionBar(p, state, healText);
    }

    private void triggerBleedScreenEffect(Player player) {
        UUID uuid = player.getUniqueId();
        bleedEffectUntil.put(uuid, System.currentTimeMillis() + regainTick);

        BukkitTask old = bleedEffectTasks.get(uuid);
        if (old != null && !old.isCancelled()) {
            return;
        }

        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || !player.isValid()) {
                stopBleedScreenEffect(uuid);
                return;
            }

            Long until = bleedEffectUntil.get(uuid);
            if (until == null || System.currentTimeMillis() >= until) {
                stopBleedScreenEffect(uuid);
                return;
            }

            spawnBleedParticles(player);
        }, 0L, 3L); // 0.1초

        bleedEffectTasks.put(uuid, task);
    }

    private void stopBleedScreenEffect(UUID uuid) {
        BukkitTask task = bleedEffectTasks.remove(uuid);
        if (task != null) {
            task.cancel();
        }
        bleedEffectUntil.remove(uuid);
    }

    public void triggerManaRegenBlockEffect(Player player) {
        UUID uuid = player.getUniqueId();
        manaRegenBlockedUntil.put(uuid, System.currentTimeMillis() + regainTick);

        PlayerState state = getState(uuid);
        if (state != null) {
            syncManaToAir(player, state);
        }

        BukkitTask old = manaRegenEffectTasks.get(uuid);
        if (old != null && !old.isCancelled()) {
            return;
        }

        BukkitTask task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || !player.isValid()) {
                stopManaRegenBlockEffect(uuid);
                return;
            }

            Long until = manaRegenBlockedUntil.get(uuid);
            if (until == null || System.currentTimeMillis() >= until) {
                stopManaRegenBlockEffect(uuid);
                return;
            }

            spawnManaBlockedParticles(player);
        }, 0L, 3L);

        manaRegenEffectTasks.put(uuid, task);
    }

    public boolean isManaRegenBlocked(UUID uuid) {
        Long until = manaRegenBlockedUntil.get(uuid);
        if (until == null)
            return false;
        long now = System.currentTimeMillis();
        if (now < until)
            return true;
        manaRegenBlockedUntil.remove(uuid);
        return false;
    }

    private void stopManaRegenBlockEffect(UUID uuid) {
        BukkitTask task = manaRegenEffectTasks.remove(uuid);
        if (task != null) {
            task.cancel();
        }
        manaRegenBlockedUntil.remove(uuid);
    }

    private void spawnBleedParticles(Player player) {
        Location eye = player.getEyeLocation();

        Vector forward = eye.getDirection().normalize();
        Vector worldUp = new Vector(0, 1, 0);

        Vector right = forward.clone().crossProduct(worldUp);
        if (right.lengthSquared() < 1.0e-6) {
            right = new Vector(1, 0, 0);
        } else {
            right.normalize();
        }

        Vector up = right.clone().crossProduct(forward).normalize();

        // 플레이어 눈을 중심으로 하는 구 반지름
        double r = 0.33;

        double x1 = -0.055;
        double y1 = -0.225;
        double z1 = Math.sqrt(Math.max(0.0, r * r - x1 * x1 - y1 * y1));
        ;

        Location p1 = eye.clone().add(
                right.clone().multiply(x1)
                        .add(up.clone().multiply(y1))
                        .add(forward.clone().multiply(z1)));

        player.spawnParticle(Particle.FALLING_LAVA, p1, 1, 0.006, 0.012, 0.006, 0.0);
    }

    private void spawnManaBlockedParticles(Player player) {
        Location eye = player.getEyeLocation();

        Vector forward = eye.getDirection().normalize();
        Vector worldUp = new Vector(0, 1, 0);

        Vector right = forward.clone().crossProduct(worldUp);
        if (right.lengthSquared() < 1.0e-6) {
            right = new Vector(1, 0, 0);
        } else {
            right.normalize();
        }

        Vector up = right.clone().crossProduct(forward).normalize();

        double r = 0.33;

        // 출혈 파티클이 왼쪽(-)이라 마나 차단은 오른쪽(+)으로 배치
        double x1 = 0.055;
        double y1 = -0.225;
        double z1 = Math.sqrt(Math.max(0.0, r * r - x1 * x1 - y1 * y1));

        Location p1 = eye.clone().add(
                right.clone().multiply(x1)
                        .add(up.clone().multiply(y1))
                        .add(forward.clone().multiply(z1)));

        player.spawnParticle(Particle.FALLING_WATER, p1, 1, 0.006, 0.007, 0.006, 0.0);
    }

    private int getIntNbt(ItemStack item, String key) {
        if (item == null || item.getType().isAir())
            return 0;
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return 0;

        PersistentDataContainer container = meta.getPersistentDataContainer();
        NamespacedKey nKey = new NamespacedKey(plugin, key);
        Integer value = container.get(nKey, PersistentDataType.INTEGER);
        return value != null ? value : 0;
    }

    private void applyAttributes(Player player, PlayerState state) {
        AttributeInstance attr = player.getAttribute(Attribute.MAX_HEALTH);
        if (attr == null)
            return;
        if (player.isDead())
            return;
        attr.setBaseValue(20.0);
        double maxHp = Math.max(1.0, state.getMaxHealth());
        double curHp = Math.max(0.0, Math.min(state.getCurrentHealth(), maxHp));
        double ratio = curHp / maxHp;
        if (Double.isNaN(ratio) || Double.isInfinite(ratio))
            ratio = 1.0;
        ratio = Math.max(0.0, Math.min(1.0, ratio));

        double mcHealth = 20.0 * ratio;

        if (mcHealth <= 0.0)
            mcHealth = 0.0;
        if (mcHealth > 20.0)
            mcHealth = 20.0;
        if (mcHealth >= 19 && mcHealth < 20)
            mcHealth = 19;
        mcHealth = Math.max(0.5, mcHealth);
        player.setHealth(mcHealth);

        AttributeInstance attr_speed = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (attr_speed != null) {
            attr_speed.setBaseValue(0.1 * (Math.min(state.getMoveSpeed(), MAX_MOVE_SPEED_PERCENT) / 100));
        }

        AttributeInstance as = player.getAttribute(Attribute.ATTACK_SPEED);
        if (as == null) {
            syncManaToAir(player, state);
            return;
        }

        double mult = state.getAttackSpeed() / 100.0;
        if (mult <= 0)
            mult = 1.0;

        ItemStack hand = player.getInventory().getItemInMainHand();
        Multimap<Attribute, AttributeModifier> defs = hand.getType().getDefaultAttributeModifiers(EquipmentSlot.HAND);

        double addNumber = 0.0;
        var it = defs.get(Attribute.ATTACK_SPEED).iterator();
        if (it.hasNext())
            addNumber = it.next().getAmount();

        double desiredTotal = (4.0 + addNumber) * mult;
        double baseToSet = desiredTotal - addNumber;

        as.setBaseValue(baseToSet);
        syncManaToAir(player, state);
    }

    private void sendStatusActionBar(Player player, PlayerState state, String num) {
        sendStatusActionBar(player, state, num, "");
    }

    public void sendStatusActionBarMpDelta(Player player, String mpNum) {
        PlayerState state = getState(player.getUniqueId());
        if (state == null)
            return;
        sendStatusActionBar(player, state, "", mpNum);
    }

    public void sendStatusActionBarHpDelta(Player player, String hpNum) {
        PlayerState state = getState(player.getUniqueId());
        if (state == null)
            return;
        sendStatusActionBar(player, state, hpNum, "");
    }

    private void sendStatusActionBar(Player player, PlayerState state, String hpNum, String mpNum) {
        final int ch = (int) Math.round(state.getCurrentHealth());
        final int mh = (int) Math.round(state.getMaxHealth());
        final int cm = (int) Math.round(state.getCurrentMana());
        final int mm = (int) Math.round(state.getMaxMana());
        final String fHpNum = (hpNum == null ? "" : hpNum);
        final String fMpNum = (mpNum == null ? "" : mpNum);

        final String hpSignCheck = ChatColor.stripColor(fHpNum);
        final String mpSignCheck = ChatColor.stripColor(fMpNum);

        final String hpP1;
        final String hpP2;
        if (hpSignCheck.startsWith("-")) {
            hpP1 = "§c§o";
            hpP2 = "§c";
        } else if (hpSignCheck.startsWith("+")) {
            hpP1 = "§2§l";
            hpP2 = "§2";
        } else {
            hpP1 = "";
            hpP2 = "";
        }
        final String mpP1;
        final String mpP2;
        if (mpSignCheck.startsWith("-")) {
            mpP1 = "§b§o";
            mpP2 = "§b";
        } else if (mpSignCheck.startsWith("+")) {
            mpP1 = "§9§l";
            mpP2 = "§9";
        } else {
            mpP1 = "";
            mpP2 = "";
        }

        sendStatusActionBarRaw(player, ch, mh, cm, mm, fHpNum, hpP1, fMpNum, mpP1);

        if (!hpP2.isEmpty() || !mpP2.isEmpty()) {
            final Player fp = player;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!fp.isOnline())
                    return;
                sendStatusActionBarRaw(fp, ch, mh, cm, mm, fHpNum, hpP2, fMpNum, mpP2);
            }, 2L);
        }
    }

    private void sendStatusActionBarRaw(Player player, int ch, int mh, int cm, int mm,
            String hpNum, String hpPrefix, String mpNum, String mpPrefix) {
        String text = "[ HP " + hpPrefix + ch + "§f/" + mh + " ]" + (hpNum == null ? "" : hpNum)
                + "§f             [ MP " + mpPrefix + cm + "§f/" + mm + " ]"
                + (mpNum == null ? "" : (mpPrefix + mpNum));
        Component msg = LegacyComponentSerializer.legacySection().deserialize(text);
        player.sendActionBar(msg);
    }

    @EventHandler(ignoreCancelled = true)
    public void onAirChange(EntityAirChangeEvent e) {
        if (!(e.getEntity() instanceof Player p))
            return;
        PlayerState state = getState(p.getUniqueId());
        if (state == null)
            return;

        UUID uuid = p.getUniqueId();
        if (Boolean.TRUE.equals(airSyncGuard.get(uuid)))
            return;

        int maxAir = Math.max(20, p.getMaximumAir());

        // 물 밖이면 마나 바꾸지 말고 현재 마나 비율로 공기만 동기화
        if (p.isUnderWater()) {
        }

        // 마나 리젠 차단 상태면 공기게이지도 현재 마나 비율로 고정
        if (isManaRegenBlocked(uuid)) {
            int fixedAir = (int) Math.round(maxAir * (state.getCurrentMana() / Math.max(1.0, state.getMaxMana())));
            if (fixedAir < 0)
                fixedAir = 0;
            if (fixedAir > maxAir)
                fixedAir = maxAir;
            e.setAmount(fixedAir);
            return;
        }

        // 공기 변화 이벤트 10번 중 1번만 실제 마나 회복
        int count = manaRegenAirTickCounter.getOrDefault(uuid, 0) + 1;
        if (count < 30) {
            manaRegenAirTickCounter.put(uuid, count);

            int fixedAir = (int) Math.round(maxAir * (state.getCurrentMana() / Math.max(1.0, state.getMaxMana())));
            if (fixedAir < 0)
                fixedAir = 0;
            if (fixedAir > maxAir)
                fixedAir = maxAir;
            e.setAmount(fixedAir);
            return;
        }
        manaRegenAirTickCounter.put(uuid, 0);

        double oldMana = Math.max(0.0, Math.min(state.getCurrentMana(), state.getMaxMana()));
        double regen = Math.max(0.0, state.getManaRegen());
        if (regen <= 0.0) {
            int fixedAir = (int) Math.round(maxAir * (oldMana / Math.max(1.0, state.getMaxMana())));
            if (fixedAir < 0)
                fixedAir = 0;
            if (fixedAir > maxAir)
                fixedAir = maxAir;
            e.setAmount(fixedAir);
            return;
        }

        double newMana = Math.min(state.getMaxMana(), oldMana + regen);
        double gained = newMana - oldMana;

        state.setCurrentMana(newMana);

        int syncedAir = (int) Math.round(maxAir * (newMana / Math.max(1.0, state.getMaxMana())));
        if (syncedAir < 0)
            syncedAir = 0;
        if (syncedAir > maxAir)
            syncedAir = maxAir;
        e.setAmount(syncedAir);

        if (gained > 0.0) {
            String mpText;
            if (gained >= 1.0) {
                mpText = "+" + (int) Math.round(gained);
            } else {
                double rounded = Math.round(gained * 10.0) / 10.0;
                if (rounded < 0.1)
                    rounded = 0.1;
                mpText = "+" + String.format("%.1f", rounded);
            }

            applyAttributes(p, state);
            sendStatusActionBarMpDelta(p, mpText);
        }
    }

    private void syncManaToAir(Player player, PlayerState state) {
        int maxAir = 300;
        if (player.getMaximumAir() != maxAir)
            player.setMaximumAir(maxAir);

        double mm = Math.max(1.0, state.getMaxMana());
        double ratio = Math.max(0.0, Math.min(1.0, state.getCurrentMana() / mm));
        int air = (int) Math.round(maxAir * ratio);
        if (air < 0)
            air = 0;
        if (air > maxAir)
            air = maxAir;

        UUID uuid = player.getUniqueId();
        if (player.getRemainingAir() == air)
            return;

        airSyncGuard.put(uuid, true);
        try {
            player.setRemainingAir(air);
        } finally {
            Bukkit.getScheduler().runTask(plugin, () -> airSyncGuard.remove(uuid));
        }
    }

    public int getRequiredExp(int level) {
        level = Math.max(1, level);

        double baseMultiplier;

        if (level <= 10) {
            baseMultiplier = 150.0;
        } else if (level <= 15) {
            baseMultiplier = 300.0;
        } else if (level <= 22) {
            baseMultiplier = 500.0;
        } else if (level <= 30) {
            baseMultiplier = 700.0;
        } else if (level <= 40) {
            baseMultiplier = 1000.0;
        } else if (level <= 50) {
            baseMultiplier = 1500.0;
        } else if (level <= 60) {
            baseMultiplier = 3000.0;
        } else {
            baseMultiplier = 5000.0;
        }

        double base = level * baseMultiplier;
        double mul = Math.pow(1.01, level - 1);

        long req = Math.round(base * mul);

        if (req < 1)
            req = 1;
        if (req > Integer.MAX_VALUE)
            req = Integer.MAX_VALUE;

        return (int) req;
    }

    public double getCurrentExpPercent(PlayerState state) {
        if (state == null)
            return 0.0;

        int level = Math.max(1, state.getLevel());
        int curExp = Math.max(0, state.getExp());
        int req = getRequiredExp(level);
        if (req <= 0)
            return 0.0;

        double pct = (curExp / (double) req) * 100.0;
        if (pct < 0.0)
            pct = 0.0;
        if (pct > 100.0)
            pct = 100.0;
        return pct;
    }

    private void updateVanillaExpUI(Player player, PlayerState state) {
        int lvl = Math.max(1, state.getLevel());
        int curExp = Math.max(0, state.getExp());
        int req = getRequiredExp(lvl);

        float progress = (req <= 0) ? 0f : (float) curExp / (float) req;
        if (progress < 0f)
            progress = 0f;
        if (progress > 0.9999f)
            progress = 0.9999f;

        player.setLevel(lvl);
        player.setExp(progress);
        player.setTotalExperience(0);
    }

    // 자연경험치
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onVanillaExpGain(PlayerExpChangeEvent e) {
        Player player = e.getPlayer();
        PlayerState state = getState(player.getUniqueId());
        if (state == null)
            return;

        int amount = e.getAmount();
        if (amount <= 0)
            return;

        e.setAmount(0);
        // addExp(player, 1);
    }

    public void addExp(Player player, int amount) {
        addFixedExp(player, amount);
    }

    public void addFixedExp(Player player, int gained) {
        PlayerState state = getState(player.getUniqueId());
        if (state == null)
            return;
        int beforeLevel = state.getLevel();

        int exp = Math.max(0, state.getExp()) + gained;
        boolean leveledUp = false;

        while (true) {
            int req = getRequiredExp(state.getLevel());
            if (exp < req)
                break;

            exp -= req;
            state.setLevel(state.getLevel() + 1);
            leveledUp = true;
        }

        state.setExp(exp);

        if (leveledUp) {
            recalcAll(player);
            playLevelUpEffect(player, beforeLevel, state.getLevel());
        }

        updateVanillaExpUI(player, state);
        refreshTabName(player);
        refreshCustomNameDisplay(player);
        scoreboardManager.updateLevelExpLine(player, state);
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().checkAutoComplete(player);
        }
    }

    private void refreshCustomNameDisplay(Player player) {
        if (player == null || !player.isOnline())
            return;

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline())
                return;

            try {
                if (plugin.getPlayerInfoManager() != null
                        && plugin.getPlayerInfoManager().getNameDisplayUtil() != null) {
                    plugin.getPlayerInfoManager().getNameDisplayUtil().refresh(player);
                }
            } catch (Exception ignored) {
            }
        });
    }

    public void refreshTabName(Player player) {
        if (player == null || !player.isOnline())
            return;

        PlayerState state = getState(player.getUniqueId());
        int level = state == null ? 1 : Math.max(1, state.getLevel());

        String nick = null;
        if (plugin.getPlayerInfoManager() != null) {
            nick = plugin.getPlayerInfoManager().getCustomNickname(player);
        }

        if (nick == null || nick.trim().isEmpty()) {
            nick = "§o[이름미정]";
        } else {
            nick = nick.trim();
        }

        String tabName = "§7[§eLv.§6" + level + "§7] §f" + nick;
        if (plugin.getAfkManager() != null && plugin.getAfkManager().isAfk(player)) {
            tabName = "§8§o[§7§oLv." + level + "§8§o] §f§o" + nick;
        }

        player.playerListName(LegacyComponentSerializer.legacySection().deserialize(tabName));
    }

    private void playLevelUpEffect(Player player, int beforeLevel, int afterLevel) {
        if (player == null || !player.isOnline())
            return;

        player.sendMessage("§f[§e레벨업§f] §eLv." + beforeLevel + " §f-> §e§lLv." + afterLevel);
        if (beforeLevel < 10 && afterLevel >= 10) {
            player.sendMessage("§f[§3어빌리티§f] §f10레벨 달성! §3어빌리티 재설정§f을 사용할 수 있습니다.");
        }
        Location center = player.getLocation().clone().add(0.0, 2.35, 0.0);
        World world = center.getWorld();
        if (world == null)
            return;

        world.playSound(center, Sound.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 1.2f, 1.25f);
        world.playSound(center, Sound.ENTITY_FIREWORK_ROCKET_BLAST, SoundCategory.PLAYERS, 1.0f, 1.15f);
        world.playSound(center, Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, SoundCategory.PLAYERS, 0.9f, 1.45f);

        Particle.DustOptions white = new Particle.DustOptions(Color.WHITE, 1.7f);
        Particle.DustOptions yellow = new Particle.DustOptions(Color.YELLOW, 1.5f);

        world.spawnParticle(Particle.FIREWORK, center, 60, 0.45, 0.35, 0.45, 0.09);
        world.spawnParticle(Particle.DUST, center, 70, 0.75, 0.45, 0.75, 0.04, white);
        world.spawnParticle(Particle.DUST, center, 70, 0.75, 0.45, 0.75, 0.04, yellow);
        world.spawnParticle(Particle.END_ROD, center, 24, 0.55, 0.35, 0.55, 0.05);
    }

    public void setCustomLevel(Player player, int level) {
        setCustomLevelAndExp(player, level, 0);
    }

    public void setCustomExp(Player player, int exp) {
        if (player == null)
            return;

        PlayerState state = getState(player.getUniqueId());
        if (state == null)
            return;

        int safeExp = Math.max(0, exp);
        int req = getRequiredExp(state.getLevel());

        if (safeExp >= req) {
            safeExp = Math.max(0, req - 1);
        }

        state.setExp(safeExp);

        recalcAll(player);
        updateVanillaExpUI(player, state);
        refreshTabName(player);
        scoreboardManager.updateLevelExpLine(player, state);
        scoreboardManager.updatePowerLine(player, state);
        sendStatusActionBar(player, state, "");
        ymlManager.save(player, state);
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().checkAutoComplete(player);
        }
    }

    public void setCustomLevelAndExp(Player player, int level, int exp) {
        if (player == null)
            return;

        PlayerState state = getState(player.getUniqueId());
        if (state == null)
            return;

        int safeLevel = Math.max(1, level);
        int req = getRequiredExp(safeLevel);
        int safeExp = Math.max(0, exp);

        if (safeExp >= req) {
            safeExp = Math.max(0, req - 1);
        }

        state.setLevel(safeLevel);
        state.setExp(safeExp);

        recalcAll(player);
        updateVanillaExpUI(player, state);
        refreshTabName(player);
        scoreboardManager.updateLevelExpLine(player, state);
        scoreboardManager.updatePowerLine(player, state);
        sendStatusActionBar(player, state, "");
        ymlManager.save(player, state);
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().checkAutoComplete(player);
        }
    }

    private static final String NO_PICKUP_TRIDENT_TAG = "rpg_no_pickup_trident";

    @EventHandler(ignoreCancelled = true)
    public void onLaunchProjectile(PlayerLaunchProjectileEvent e) {
        Player p = e.getPlayer();

        if (!(e.getProjectile() instanceof Projectile projectile))
            return;

        PlayerState st = getState(p.getUniqueId());
        if (st == null)
            return;

        ItemStack used = e.getItemStack();

        PersistentDataContainer dc = projectile.getPersistentDataContainer();

        if (projectile instanceof Trident trident) {
            if (used == null || used.getType() != Material.TRIDENT)
                return;

            // 손에 든 삼지창 소비 방지
            e.setShouldConsume(false);

            // 발사체는 못 줍게
            trident.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);

            // 원본 삼지창 외형/강화정보를 발사체에 복사
            trident.setItemStack(used.clone());

            // 발사체의 충성 효과만 제거
            trident.setLoyaltyLevel(0);

            // 우리가 만든 복사 삼지창 표시
            trident.addScoreboardTag(NO_PICKUP_TRIDENT_TAG);

            // 삼지창은 던진 순간 스탯 그대로 저장
            dc.set(new NamespacedKey(plugin, "shooter_uuid"), PersistentDataType.STRING, p.getUniqueId().toString());
            dc.set(new NamespacedKey(plugin, "atk_min"), PersistentDataType.DOUBLE, st.getFinalMinPower());
            dc.set(new NamespacedKey(plugin, "atk_max"), PersistentDataType.DOUBLE, st.getFinalMaxPower());
            dc.set(new NamespacedKey(plugin, "crit"), PersistentDataType.DOUBLE, st.getCritChance());
            dc.set(new NamespacedKey(plugin, "crit_dmg"), PersistentDataType.DOUBLE, st.getCritDamage());
            dc.set(new NamespacedKey(plugin, "accuracy"), PersistentDataType.DOUBLE, st.getAccuracy());

            // 혹시 어딘가에 안 박히고 오래 떠도 30초 뒤 제거
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!trident.isDead() && trident.isValid()) {
                    trident.remove();
                }
            }, 20L * 30);

            return;
        }

        // 삼지창 말고 나머지 던지는 투사체는 최종뎀 10%
        dc.set(new NamespacedKey(plugin, "shooter_uuid"), PersistentDataType.STRING, p.getUniqueId().toString());
        dc.set(new NamespacedKey(plugin, "atk_min"), PersistentDataType.DOUBLE, st.getFinalMinPower() / 10.0);
        dc.set(new NamespacedKey(plugin, "atk_max"), PersistentDataType.DOUBLE, st.getFinalMaxPower() / 10.0);
        dc.set(new NamespacedKey(plugin, "crit"), PersistentDataType.DOUBLE, st.getCritChance());
        dc.set(new NamespacedKey(plugin, "crit_dmg"), PersistentDataType.DOUBLE, st.getCritDamage());
        dc.set(new NamespacedKey(plugin, "accuracy"), PersistentDataType.DOUBLE, st.getAccuracy());
    }

    @EventHandler(ignoreCancelled = true)
    public void onProjectileHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Trident trident))
            return;
        if (!trident.getScoreboardTags().contains(NO_PICKUP_TRIDENT_TAG))
            return;

        // 땅/몹/플레이어에 맞고 1초 뒤 제거
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!trident.isDead() && trident.isValid()) {
                trident.remove();
            }
        }, 60L);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCreativeOnlyArrowBlockHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Arrow arrow))
            return;
        if (!(arrow.getShooter() instanceof Player player))
            return;
        if (e.getHitBlock() == null)
            return;
        if (!shouldRemoveStuckPlayerArrow(arrow, player))
            return;

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!arrow.isDead() && arrow.isValid()) {
                arrow.remove();
            }
        }, 20L);
    }

    private boolean shouldRemoveStuckPlayerArrow(Arrow arrow, Player player) {
        if (arrow == null)
            return false;
        if (player != null && player.getGameMode() == GameMode.CREATIVE)
            return true;
        PersistentDataContainer dc = arrow.getPersistentDataContainer();
        if (dc.has(new NamespacedKey(plugin, "remove_when_stuck"), PersistentDataType.BYTE))
            return true;
        if (arrow.getPickupStatus() != AbstractArrow.PickupStatus.ALLOWED)
            return true;

        var tags = arrow.getScoreboardTags();
        if (tags.contains("rpg_arrow_rain_arrow")
                || tags.contains("rpg_arrow_rain_triggered")
                || tags.contains("rpg_storm_poem_arrow")
                || tags.contains("rpg_storm_poem2_arrow")
                || tags.contains("rpg_arrow_boom_source")
                || tags.contains("rpg_arrow_boom_triggered")) {
            return true;
        }

        return dc.has(new NamespacedKey(plugin, "fairy_arrow"), PersistentDataType.BYTE)
                || dc.has(new NamespacedKey(plugin, "arrow_boom"), PersistentDataType.BYTE);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onShootBow(EntityShootBowEvent e) {
        if (!(e.getEntity() instanceof Player p))
            return;
        if (!(e.getProjectile() instanceof Arrow arrow))
            return;

        PlayerState st = getState(p.getUniqueId());
        if (st == null)
            return;

        double mul = st.getAttackSpeed() / 100.0;
        if (mul <= 0)
            mul = 1.0;

        Vector after = arrow.getVelocity().multiply(mul);
        arrow.setVelocity(after);

        PersistentDataContainer dc = arrow.getPersistentDataContainer();
        if (isNonConsumedBowShot(p, e)) {
            dc.set(new NamespacedKey(plugin, "remove_when_stuck"), PersistentDataType.BYTE, (byte) 1);
        }
        dc.set(new NamespacedKey(plugin, "shooter_uuid"), PersistentDataType.STRING, p.getUniqueId().toString());
        dc.set(new NamespacedKey(plugin, "atk_min"), PersistentDataType.DOUBLE,
                st.getFinalMinPower() * (after.length() / 1.5));
        dc.set(new NamespacedKey(plugin, "atk_max"), PersistentDataType.DOUBLE,
                st.getFinalMaxPower() * (after.length() / 1.5));
        dc.set(new NamespacedKey(plugin, "crit"), PersistentDataType.DOUBLE, st.getCritChance());
        dc.set(new NamespacedKey(plugin, "crit_dmg"), PersistentDataType.DOUBLE, st.getCritDamage());
        dc.set(new NamespacedKey(plugin, "accuracy"), PersistentDataType.DOUBLE, st.getAccuracy());
        dc.set(new NamespacedKey(plugin, "snapshot_level"), PersistentDataType.INTEGER, st.getLevel());
        dc.set(new NamespacedKey(plugin, "attack_speed"), PersistentDataType.DOUBLE, st.getAttackSpeed());
        dc.set(new NamespacedKey(plugin, "basic_attack_damage"), PersistentDataType.DOUBLE, st.getBasicAttackDamage());
        dc.set(new NamespacedKey(plugin, "skill_attack_damage"), PersistentDataType.DOUBLE, st.getSkillAttackDamage());
        dc.set(new NamespacedKey(plugin, "normal_monster_damage"), PersistentDataType.DOUBLE,
                st.getNormalMonsterDamage());
        dc.set(new NamespacedKey(plugin, "boss_monster_damage"), PersistentDataType.DOUBLE, st.getBossMonsterDamage());
        dc.set(new NamespacedKey(plugin, "aura_master_bow_force"), PersistentDataType.DOUBLE, (double) e.getForce());

    }

    private boolean isNonConsumedBowShot(Player player, EntityShootBowEvent event) {
        if (player != null && player.getGameMode() == GameMode.CREATIVE)
            return true;

        ItemStack bow = event.getBow();
        return bow != null && bow.getEnchantmentLevel(Enchantment.INFINITY) > 0;
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent e) {
        e.setKeepInventory(true); // 인벤 유지
        e.getDrops().clear(); // 드랍 제거(혹시 남는 거 방지)
        e.deathMessage(null);
    }

    @EventHandler(ignoreCancelled = true)
    public void onRightClickOtherPlayer(PlayerInteractEntityEvent e) {
        if (!(e.getRightClicked() instanceof Player target))
            return;

        Player viewer = e.getPlayer();
        if (viewer.getUniqueId().equals(target.getUniqueId()))
            return;

        e.setCancelled(true);

        if (plugin.getPvpZoneManager() != null && plugin.getPvpZoneManager().canPvp(viewer, target)) {
            return;
        }

        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!viewer.isOnline())
                return;
            if (!target.isOnline())
                return;

            statBook.openOtherPlayer(viewer, target);
        });
    }

}
