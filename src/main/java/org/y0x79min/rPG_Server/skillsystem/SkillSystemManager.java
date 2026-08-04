package org.y0x79min.rPG_Server.skillsystem;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.ListIterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Input;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.Statistic;
import org.bukkit.Vibration;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Waterlogged;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Hoglin;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Zoglin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerStatisticIncrementEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.DrawLevelProfile;
import org.y0x79min.rPG_Server.MonsterLevelRange;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.y0x79min.rPG_Server.island.IslandWorkerManager;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterNameUtil;
import org.y0x79min.rPG_Server.mobs.MonsterStats;
import org.y0x79min.rPG_Server.mobs.PlayerMonsterDamageCalculator;
import org.y0x79min.rPG_Server.mobs.SulfurTrainingCubeManager;
import org.y0x79min.rPG_Server.mobs.TrainingBotManager;
import org.y0x79min.rPG_Server.pet.PetSkillController;
import org.y0x79min.rPG_Server.skillsystem.skills.bow.ArrowBoomSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.bow.BackstepShotSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.bow.DoubleShotSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.bow.PiercingShotSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.bow.StormPoem2Skill;
import org.y0x79min.rPG_Server.skillsystem.skills.bow.StormPoemOverheatEnhancementSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.bow.StormPoemSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.bow.TripleShotSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.mace.MaceDownSmashSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.mace.MaceElectricSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.mace.FallingEnhancementSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.mace.ThunderMaceSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.mace.ThunderMaceElectricEnhancementSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.mace.RotationMaceSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.mace.dropMaceSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.mace.jumpSlamSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.shield.ParrySkill;
import org.y0x79min.rPG_Server.skillsystem.skills.shield.ShieldChasingSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.shield.AreaTauntSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.spear.CheonchangjinSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.spear.HyeonwolSlashSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.spear.GhostSpearManager;
import org.y0x79min.rPG_Server.skillsystem.skills.spear.GhostSpearSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.spear.SpearPrisonSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.spear.RapidStabSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.spear.RapidStabEnhancementSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.spear.SweepThrustSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.spear.WindPiercingStrikeSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.sword.BaldoSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.sword.DashSlashSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.sword.EogiyeonggeomSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.sword.SamgyeokChamSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.sword.SlaughterSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.sword.TaesanSlashSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.sword.TripleSlashSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.sword.WhirlingBladeSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.wand.EnergyBallSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.wand.FireEnchantSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.wand.FireTornadoSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.wand.FrostEnchantSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.wand.HomingEnergyShotSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.wand.MeteorSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.wand.VacuumManaBallSkill;
import org.y0x79min.rPG_Server.skillsystem.skills.wand.VacuumManaBallEnhancementSkill;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

public class SkillSystemManager implements Listener {

    public static final UUID SKILL_GACHA_NPC_UUID = UUID.fromString("3d46c9fa-b91a-25c2-bd60-002bd6432a4f");

    private final RPG_Server plugin;
    private final Map<String, ActiveSkill> activeSkills = new LinkedHashMap<>();
    private final GachaSkillRegistry gachaSkillRegistry = new GachaSkillRegistry();
    private static final int GACHA_SKILL_MAX_LEVEL = 10;
    private static final double FAIRY_ARROW_SPEED = 0.72;
    private static final double FAIRY_ARROW_INITIAL_SPEED = 0.36;
    private static final double FAIRY_ARROW_RISE_SPEED = 0.22;
    private static final double FAIRY_ARROW_BOUNCE_RISE_HEIGHT = 2.0;
    private static final String STORM_POEM_ID = StormPoemSkill.ID;
    private static final String STORM_POEM2_ID = StormPoem2Skill.ID;
    private static final String STORM_POEM2_OVERHEAT_ID = StormPoem2Skill.ID + ".overheat";
    private static final String ARROW_BOOM_ID = ArrowBoomSkill.ID;
    private static final String ARROW_BOOM_TAG = "rpg_arrow_boom_source";
    private static final String ARROW_BOOM_DISPLAY_TAG = "rpg_arrow_boom_tnt_display";
    private static final double STORM_POEM2_OVERHEAT_AIM_DISTANCE = 64.0;
    private static final String SHIELD_CHASING_ID = ShieldChasingSkill.ID;
    private static final double SHIELD_CHASING_RANGE = 10.0;
    private static final double SHIELD_CHASING_SPEED = 0.58;
    private static final double SHIELD_CHASING_RISE_HEIGHT = 4.0;
    private static final double SHIELD_CHASING_RISE_SPEED = 0.28;
    public static final String FIRE_ENCHANT_ID = FireEnchantSkill.ID;
    private static final int STORM_START_DELAY_TICKS = 5;
    private static final int STORM_FIRE_INTERVAL_TICKS = 3;
    private static final int STORM_MAX_ARROWS = 10;
    private static final int FIRE_ENCHANT_BURN_TICKS = 5;
    private static final double FIRE_ENCHANT_EXPLOSION_RADIUS = 3.0;
    private static final int FIRE_ENCHANT_EXPLOSION_MAX_TARGETS = 5;
    public static final String FROST_ENCHANT_ID = FrostEnchantSkill.ID;
    private static final int FROST_ENCHANT_MAX_TARGETS = 7;
    private static final int FROST_ENCHANT_FIELD_TICKS = 40;
    private static final int FROST_ENCHANT_DAMAGE_INTERVAL_TICKS = 10;
    private static final double FROST_ENCHANT_SNOW_HEIGHT = 3.5;

    // 스킬별 쿨타임
    private final Map<UUID, Map<String, Long>> skillCooldowns = new ConcurrentHashMap<>();

    // 단축키 슬롯별 쿨타임
    private final Map<UUID, Map<SkillShortcutSlot, Long>> globalSlotCooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, Map<SkillShortcutSlot, ComboWindow>> comboWindows = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastCooldownEndScoreboardRefresh = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> activeComboCastIndexes = new ConcurrentHashMap<>();

    private final Map<UUID, Long> castSeq = new ConcurrentHashMap<>();
    private final Map<String, Set<UUID>> castRewardedPlayers = new ConcurrentHashMap<>();
    private final Set<String> projectileSkillExpRewardedCasts = ConcurrentHashMap.newKeySet();

    private final Map<UUID, Long> castLockUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> recoveryLockUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> castMovementLockUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> recoveryMovementLockUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> movementLockUntil = new ConcurrentHashMap<>();
    private final Map<UUID, Long> invincibleUntil = new ConcurrentHashMap<>();

    // 제자리사냥 방지
    private static final int STATIONARY_SKILL_LIMIT = 10;

    private final Map<UUID, StationarySkillPosition> lastStationarySkillEndPositions = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> stationarySkillCastCounts = new ConcurrentHashMap<>();
    private final Map<UUID, Long> stationarySkillRecordSeq = new ConcurrentHashMap<>();

    private final Map<UUID, Integer> drawAnimationSessions = new ConcurrentHashMap<>();
    private final Map<UUID, ItemStack> activeSkillTriggerItems = new ConcurrentHashMap<>();
    private final Map<UUID, Map<Long, Set<UUID>>> fairyArrowTargetReservations = new ConcurrentHashMap<>();
    private final Map<String, SkillDamageSnapshot> skillDamageSnapshots = new ConcurrentHashMap<>();
    private final Set<String> consumedGachaProcKeys = ConcurrentHashMap.newKeySet();
    private final Set<String> consumedSkillKnockbackKeys = ConcurrentHashMap.newKeySet();
    private final Map<UUID, BowChargeState> bowChargeStates = new ConcurrentHashMap<>();
    private final Map<UUID, FireEnchantBurnState> fireEnchantBurns = new ConcurrentHashMap<>();
    private final Map<UUID, EnhancedToolHasteState> enhancedToolHasteStates = new ConcurrentHashMap<>();
    private final Map<UUID, Long> enhancedToolHasteCooldowns = new ConcurrentHashMap<>();
    private final NamespacedKey enhancedToolHasteItemKey;
    private final GhostSpearManager ghostSpearManager;

    // Q 입력 직후 활 좌클 이벤트가 같이 들어오는 것 방지용
    private final Map<UUID, Long> dropKeySuppressLeftClickUntil = new ConcurrentHashMap<>();

    // 텔레포트 전용 0.45초 쿨타임
    private final Map<UUID, Long> teleportCooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, ParryState> parryStates = new ConcurrentHashMap<>();

    // 마지막으로 열었던 UI 탭 상태
    private final Map<UUID, SkillManageMainTab> lastMainTabs = new ConcurrentHashMap<>();
    private final Map<UUID, GachaGrade> lastGachaGradeTabs = new ConcurrentHashMap<>();
    private final Map<UUID, SkillTier> lastWeaponTierTabs = new ConcurrentHashMap<>();

    private static final int GACHA_MAX_LEVEL_C = 30;
    private static final int GACHA_MAX_LEVEL_B = 20;
    private static final int GACHA_MAX_LEVEL_A = 10;
    private static final int GACHA_MAX_LEVEL_S = 10;

    private int gachaMaxLevel(GachaGrade grade) {
        if (grade == null)
            return 10;

        return switch (grade) {
            case C, B, A -> Integer.MAX_VALUE;
            case S -> GACHA_MAX_LEVEL_S;
        };
    }

    private int gachaMaxLevel(GachaSkillDefinition definition) {
        if (definition == null)
            return 10;
        return switch (definition.id()) {
            case "gacha.a.teleport", "gacha.a.double_jump" -> 10;
            default -> gachaMaxLevel(definition.grade());
        };
    }

    private boolean isGachaSkillMastered(PlayerState st, GachaSkillDefinition definition) {
        if (st == null || definition == null)
            return false;
        if (gachaMaxLevel(definition) == Integer.MAX_VALUE)
            return false;
        return st.getGachaSkillLevels().getOrDefault(definition.id(), 0) >= gachaMaxLevel(definition);
    }

    private boolean isAllGachaSkillsMastered(PlayerState st) {
        if (st == null)
            return false;

        ensureAllGachaSkillEntries(st);

        for (GachaSkillDefinition definition : gachaSkillRegistry.all()) {
            if (!isGachaSkillMastered(st, definition)) {
                return false;
            }
        }

        return true;
    }

    private boolean isGradeAllMastered(PlayerState st, GachaGrade grade) {
        if (st == null || grade == null)
            return false;

        ensureAllGachaSkillEntries(st);

        List<GachaSkillDefinition> list = gachaSkillRegistry.getByGrade(grade);
        if (list == null || list.isEmpty())
            return true;

        for (GachaSkillDefinition definition : list) {
            if (!isGachaSkillMastered(st, definition)) {
                return false;
            }
        }

        return true;
    }

    public SkillSystemManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.enhancedToolHasteItemKey = new NamespacedKey(plugin, "enh_tool_haste_item_id");

        register(new TripleSlashSkill());
        register(new DashSlashSkill());
        register(new TaesanSlashSkill());
        register(new WhirlingBladeSkill());
        register(new SamgyeokChamSkill());
        register(new SlaughterSkill());
        register(new EogiyeonggeomSkill());
        register(new BaldoSkill());

        register(new PiercingShotSkill());
        register(new DoubleShotSkill());
        register(new TripleShotSkill());
        register(new StormPoemSkill());
        register(new ArrowBoomSkill());
        register(new BackstepShotSkill());
        register(new StormPoem2Skill());
        register(new StormPoemOverheatEnhancementSkill());

        register(new EnergyBallSkill());
        register(new HomingEnergyShotSkill());
        register(new VacuumManaBallSkill());
        register(new FireEnchantSkill());
        register(new FireTornadoSkill());
        register(new MeteorSkill());
        register(new FrostEnchantSkill());
        VacuumManaBallEnhancementSkill vacuumManaBallEnhancement = new VacuumManaBallEnhancementSkill();
        register(vacuumManaBallEnhancement);
        Bukkit.getPluginManager().registerEvents(vacuumManaBallEnhancement, plugin);

        register(new SweepThrustSkill());
        register(new RapidStabSkill());
        register(new HyeonwolSlashSkill());
        register(new WindPiercingStrikeSkill());
        GhostSpearSkill ghostSpearSkill = new GhostSpearSkill();
        register(ghostSpearSkill);
        register(new SpearPrisonSkill());
        register(new CheonchangjinSkill());
        register(new RapidStabEnhancementSkill());
        this.ghostSpearManager = new GhostSpearManager(this, ghostSpearSkill);

        register(new dropMaceSkill());
        register(new jumpSlamSkill());
        register(new MaceDownSmashSkill());
        register(new ThunderMaceSkill());
        register(new FallingEnhancementSkill());
        register(new MaceElectricSkill());
        register(new ThunderMaceElectricEnhancementSkill());
        register(new RotationMaceSkill());

        register(new ParrySkill());
        register(new ShieldChasingSkill());
        AreaTauntSkill areaTauntSkill = new AreaTauntSkill();
        register(areaTauntSkill);
        Bukkit.getPluginManager().registerEvents(areaTauntSkill, plugin);

        Bukkit.getScheduler().runTask(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                migrateSweepThrustToggleShortcut(player);
            }
        });
    }

    public RPG_Server getPlugin() {
        return plugin;
    }

    public GhostSpearManager getGhostSpearManager() {
        return ghostSpearManager;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onSweepThrustToggleShortcutMigrationJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTask(plugin, () -> migrateSweepThrustToggleShortcut(event.getPlayer()));
    }

    private boolean migrateSweepThrustToggleShortcut(Player player) {
        if (player == null || !player.isOnline())
            return false;

        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return false;

        ensureNormalSkillEntries(state);

        boolean changed = false;
        if (!state.isNormalSkillEnabled(SweepThrustSkill.ID)) {
            state.getNormalSkillEnabled().put(SweepThrustSkill.ID, true);
            changed = true;
        }

        boolean removedShortcut = state.getSkillShortcuts().entrySet()
                .removeIf(entry -> SweepThrustSkill.ID.equals(entry.getValue()));
        changed |= removedShortcut;

        if (changed) {
            clearSweepThrustComboWindows(player.getUniqueId());
            plugin.getPlayerStateManager().getScoreboardManager().updateCooldownRows(player);
        }
        return changed;
    }

    private void clearSweepThrustComboWindows(UUID uuid) {
        Map<SkillShortcutSlot, ComboWindow> map = comboWindows.get(uuid);
        if (map == null)
            return;

        map.entrySet().removeIf(entry -> SweepThrustSkill.ID.equals(entry.getValue().triggerSkillId())
                || SweepThrustSkill.ID.equals(entry.getValue().comboSkillId()));
        if (map.isEmpty()) {
            comboWindows.remove(uuid);
        }
    }

    public void tryTriggerFallingEnhancement(Player player, LivingEntity primaryTarget,
            double maceBonusPercent) {
        ActiveSkill skill = activeSkills.get(FallingEnhancementSkill.ID);
        if (skill instanceof FallingEnhancementSkill fallingEnhancement) {
            fallingEnhancement.tryTrigger(this, player, primaryTarget, maceBonusPercent);
        }
    }

    public void tryTriggerGhostSpear(Player attacker, LivingEntity target, String sourceAttackId,
            String sourceSkillId) {
        if (!tryConsumeAttackProcKey(sourceAttackId, GhostSpearSkill.ID))
            return;
        ghostSpearManager.tryTrigger(attacker, target, sourceAttackId, sourceSkillId);
    }

    public void shutdown() {
        ActiveSkill overheatEnhancement = activeSkills.get(StormPoemOverheatEnhancementSkill.ID);
        if (overheatEnhancement instanceof StormPoemOverheatEnhancementSkill enhancement) {
            enhancement.shutdown();
        }
        ActiveSkill rapidStabEnhancement = activeSkills.get(RapidStabEnhancementSkill.ID);
        if (rapidStabEnhancement instanceof RapidStabEnhancementSkill enhancement) {
            enhancement.shutdown();
        }
        ActiveSkill vacuumEnhancement = activeSkills.get(VacuumManaBallEnhancementSkill.ID);
        if (vacuumEnhancement instanceof VacuumManaBallEnhancementSkill enhancement) {
            enhancement.shutdown();
        }
        ActiveSkill areaTaunt = activeSkills.get(AreaTauntSkill.ID);
        if (areaTaunt instanceof AreaTauntSkill skill) {
            skill.shutdown();
        }
        ActiveSkill thunderMaceElectric = activeSkills.get(ThunderMaceElectricEnhancementSkill.ID);
        if (thunderMaceElectric instanceof ThunderMaceElectricEnhancementSkill enhancement) {
            enhancement.shutdown();
        }
        ghostSpearManager.shutdown();
        clearFloatingDamageDisplays();
    }

    public int getCurrentComboCastIndex(Player player) {
        if (player == null)
            return 1;
        return Math.max(1, activeComboCastIndexes.getOrDefault(player.getUniqueId(), 1));
    }

    private void setActiveComboCastIndex(UUID uuid, int index) {
        if (uuid == null)
            return;
        activeComboCastIndexes.put(uuid, Math.max(1, index));
    }

    private void clearActiveComboCastIndex(UUID uuid) {
        if (uuid != null) {
            activeComboCastIndexes.remove(uuid);
        }
    }

    public void saveAllCooldowns() {
        // 서버를 끄지 않는 기준이면 메모리 맵으로 유지되므로 따로 저장할 것 없음
    }

    private void register(ActiveSkill skill) {
        activeSkills.put(skill.id(), skill);
    }

    public ActiveSkill getActiveSkill(String skillId) {
        return skillId == null ? null : activeSkills.get(skillId);
    }

    private void ensureNormalSkillEntries(PlayerState st) {
        if (st == null)
            return;

        for (ActiveSkill skill : activeSkills.values()) {
            st.getNormalSkillLevels().putIfAbsent(skill.id(), 1);
            st.getNormalSkillExp().putIfAbsent(skill.id(), 0);
            if (skill.toggleSkill()) {
                st.getNormalSkillEnabled().putIfAbsent(skill.id(), false);
            }
        }
    }

    public ActionButton createSkillManageButton() {
        return ActionButton.builder(Component.text("스킬 관리", NamedTextColor.DARK_PURPLE))
                .tooltip(Component.text("뽑기 스킬 / 1차 스킬 / 2차 스킬 / 3차 스킬 관리", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player p))
                        return;
                    aud.closeDialog();
                    openSkillManageDialog(p);
                })))
                .width(100)
                .build();
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = false)
    public void onSkillNpcClick(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND)
            return;
        Entity clicked = e.getRightClicked();
        if (!clicked.getUniqueId().equals(SKILL_GACHA_NPC_UUID))
            return;

        e.setCancelled(true);

        Player p = e.getPlayer();
        p.clearActiveItem();
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline())
                return;
            p.clearActiveItem();
        });

        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st != null && isAllGachaSkillsMastered(st)) {
            p.sendMessage("§e모든 스킬을 마스터하셔서 뽑을 필요가 없네요?");
            return;
        }
        openSkillDrawDialog(p);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onTrainingBotRightClickSkill(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND)
            return;
        if (!TrainingBotManager.isTrainingTarget(e.getRightClicked()))
            return;

        Player p = e.getPlayer();
        if (getCurrentWeaponType(p.getInventory().getItemInMainHand()) == WeaponType.BOW) {
            return;
        }

        SkillShortcutSlot slot = p.isSneaking()
                ? SkillShortcutSlot.SHIFT_RIGHT_CLICK
                : SkillShortcutSlot.RIGHT_CLICK;

        boolean used = tryActivateShortcutSkill(p, slot, false, true, true);
        if (!used)
            return;

        e.setCancelled(true);
        // p.clearActiveItem();
    }

    private boolean isRightClickAction(Action action) {
        return action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK;
    }

    private boolean hasSkillBlockerEntityAhead(Player player, double maxDistance) {
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection().normalize();

        var result = player.getWorld().rayTraceEntities(
                eye,
                dir,
                maxDistance,
                0.35,
                entity -> isSkillBlockerEntity(player, entity));

        return result != null && result.getHitEntity() != null;
    }

    private boolean isSkillBlockerEntity(Player player, Entity entity) {
        if (entity == null || entity.equals(player))
            return false;

        // 몬스터는 스킬 막는 대상으로 취급 안 함
        if (entity instanceof LivingEntity le) {
            if (plugin.getMonsterManager().getInstance(le) != null) {
                return false;
            }
        }

        if (plugin.getPetSystemManager() != null
                && plugin.getPetSystemManager().isSummonedPet(entity)) {
            return true;
        }

        // 네 스킬 가챠 NPC
        if (entity.getUniqueId().equals(SKILL_GACHA_NPC_UUID)) {
            return true;
        }

        // Citizens 류 NPC 태그 대응
        if (entity.hasMetadata("NPC"))
            return true;
        if (entity.getScoreboardTags().contains("NPC"))
            return true;
        if (entity.getScoreboardTags().contains("CITIZENS_NPC"))
            return true;
        if (IslandWorkerManager.isIslandWorker(entity))
            return false;

        // 일반 상호작용 엔티티도 막고 싶으면 유지
        // 너무 과하면 아래 둘은 지워도 됨
        if (entity instanceof org.bukkit.entity.Villager)
            return true;
        if (entity instanceof org.bukkit.entity.AbstractVillager)
            return true;

        return false;
    }

    @EventHandler(ignoreCancelled = false, priority = EventPriority.HIGHEST)
    public void onUseSkillShortcut(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND)
            return;

        Action action = e.getAction();
        if (action != Action.LEFT_CLICK_AIR && action != Action.LEFT_CLICK_BLOCK
                && action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Player p = e.getPlayer();
        if (isSlotMachineUseBlocked(p, true)) {
            e.setCancelled(true);
            e.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            return;
        }

        boolean isLeftClickAction = action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK;
        if (isLeftClickAction && shouldSuppressLeftClickAfterDropKey(p)) {
            e.setCancelled(true);
            e.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            return;
        }
        if (isLeftClickAction && tryActivateSweepThrustToggle(p, null)) {
            e.setCancelled(true);
            e.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            return;
        }
        if (isLeftClickAction && tryActivateWindPiercingFromBasicAttack(p)) {
            e.setCancelled(true);
            e.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            return;
        }

        // 우클릭 계열은 앞에 NPC/상호작용 엔티티가 있으면 스킬 사용 막기
        // 단, 활/쇠뇌는 장전/발사 우클릭과 충돌이 크므로 제외
        ItemStack hand = p.getInventory().getItemInMainHand();
        WeaponType wt = getCurrentWeaponType(hand);
        boolean bowLike = wt == WeaponType.BOW;
        if (!bowLike && isRightClickAction(action) && hasSkillBlockerEntityAhead(p, 4.0)) {
            return;
        }

        if (action == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null
                && e.getClickedBlock().getType() == Material.BREWING_STAND) {
            return;
        }

        if (isPartyQuestContainerOrTrapdoorUse(p, action, e.getClickedBlock())) {
            return;
        }

        if (handleEnhancedToolHasteRightClick(p, action)) {
            e.setCancelled(true);
            e.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
            e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            return;
        }

        SkillShortcutSlot slot = toSlot(action, p.isSneaking());
        if (slot == null)
            return;

        WeaponType weaponType = wt;

        boolean isBowRightClick = weaponType == WeaponType.BOW &&
                (slot == SkillShortcutSlot.RIGHT_CLICK || slot == SkillShortcutSlot.SHIFT_RIGHT_CLICK);

        boolean used = tryActivateShortcutSkill(
                p,
                slot,
                false,
                !isBowRightClick,
                true);

        if (used) {
            e.setCancelled(true);
        }
    }

    private boolean isPartyQuestContainerOrTrapdoorUse(Player player, Action action, Block block) {
        if (action != Action.RIGHT_CLICK_BLOCK || block == null) {
            return false;
        }
        if (plugin.getPartyQuestManager() == null || !plugin.getPartyQuestManager().isInPartyQuest(player)) {
            return false;
        }
        Material type = block.getType();
        return type == Material.CHEST
                || type == Material.TRAPPED_CHEST
                || type.name().endsWith("_TRAPDOOR");
    }

    @EventHandler(ignoreCancelled = false, priority = EventPriority.HIGHEST)
    public void onBlockVanillaAttackDuringSkillLock(PlayerInteractEvent e) {
        if (e.getHand() != EquipmentSlot.HAND)
            return;

        Action action = e.getAction();
        if (action != Action.LEFT_CLICK_AIR && action != Action.LEFT_CLICK_BLOCK
                && action != Action.RIGHT_CLICK_AIR && action != Action.RIGHT_CLICK_BLOCK) {
            return;
        }

        Player p = e.getPlayer();
        ItemStack hand = p.getInventory().getItemInMainHand();
        WeaponType weaponType = getCurrentWeaponType(hand);
        if (weaponType == null)
            return;

        long now = System.currentTimeMillis();
        UUID uuid = p.getUniqueId();

        boolean locked = getCastLockRemain(uuid, now) > 0 || getRecoveryLockRemain(uuid, now) > 0;
        if (!locked)
            return;

        boolean isLeftClick = action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK;
        boolean isBowRightClick = weaponType == WeaponType.BOW
                && (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK);

        if (!isLeftClick && !isBowRightClick)
            return;

        e.setCancelled(true);
        e.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);

        if (isBowRightClick) {
            p.clearActiveItem();
        }
    }

    @EventHandler(ignoreCancelled = false, priority = EventPriority.HIGHEST)
    public void onUseLeftClickSkillOnEntity(EntityDamageByEntityEvent e) {
        if (plugin.getSulfurTrainingCubeManager() != null
                && plugin.getSulfurTrainingCubeManager().isApplyingConvertedDamage(e.getEntity())) {
            return;
        }
        if (IslandWorkerManager.isIslandWorker(e.getEntity())) {
            e.setCancelled(true);
            e.setDamage(0.0);
            return;
        }

        if (!(e.getDamager() instanceof Player p))
            return;
        if (!(e.getEntity() instanceof LivingEntity))
            return;
        if (isSlotMachineUseBlocked(p, true)) {
            e.setCancelled(true);
            e.setDamage(0.0);
            return;
        }

        if (shouldSuppressLeftClickAfterDropKey(p)) {
            e.setCancelled(true);
            e.setDamage(0.0);
            return;
        }

        ItemStack hand = p.getInventory().getItemInMainHand();
        WeaponType weaponType = getCurrentWeaponType(hand);
        if (weaponType == null)
            return;

        if (tryActivateSweepThrustToggle(p, (LivingEntity) e.getEntity())) {
            return;
        }
        if (tryActivateWindPiercingFromBasicAttack(p)) {
            e.setCancelled(true);
            e.setDamage(0.0);
            return;
        }

        SkillShortcutSlot slot = p.isSneaking()
                ? SkillShortcutSlot.SHIFT_LEFT_CLICK
                : SkillShortcutSlot.LEFT_CLICK;

        boolean used = tryActivateShortcutSkill(p, slot, true, false, false);
        if (!used)
            return;

        e.setCancelled(true);
        e.setDamage(0.0);
    }

    public boolean tryActivateLeftClickSkillFromMelee(Player p) {
        if (isSlotMachineUseBlocked(p, true)) {
            return false;
        }
        SkillShortcutSlot slot = p.isSneaking()
                ? SkillShortcutSlot.SHIFT_LEFT_CLICK
                : SkillShortcutSlot.LEFT_CLICK;

        return tryActivateShortcutSkill(p, slot, true, false, false);
    }

    private boolean tryActivateSweepThrustToggle(Player p, LivingEntity preferredTarget) {
        if (p == null || !p.isOnline() || p.isDead())
            return false;
        if (isSlotMachineUseBlocked(p, true))
            return false;
        if (p.isSneaking())
            return false;

        ItemStack weaponItem = p.getInventory().getItemInMainHand();
        if (getCurrentWeaponType(weaponItem) != WeaponType.SPEAR)
            return false;

        ActiveSkill rawSkill = activeSkills.get(SweepThrustSkill.ID);
        if (!(rawSkill instanceof SweepThrustSkill skill))
            return false;

        UUID uuid = p.getUniqueId();
        PlayerState state = plugin.getPlayerStateManager().getState(uuid);
        if (state == null)
            return false;

        ensureNormalSkillEntries(state);
        if (!state.isNormalSkillEnabled(skill.id()))
            return false;

        int level = state.getNormalSkillLevels().getOrDefault(skill.id(), 1);
        if (state.getLevel() < skill.requiredPlayerLevel())
            return false;
        if (isActiveSkillLocked(state, skill))
            return false;

        long now = System.currentTimeMillis();
        if (getCastLockRemain(uuid, now) > 0)
            return false;
        if (getRecoveryLockRemain(uuid, now) > 0 && !skill.canCancelRecovery())
            return false;
        if (getSkillCooldownRemain(uuid, skill.id(), now) > 0)
            return false;

        LivingEntity target = skill.findCrosshairTarget(this, p, SweepThrustSkill.DASH_TARGET_RANGE);
        if (target == null && preferredTarget != null && isValidSweepThrustPreferredTarget(p, preferredTarget)) {
            target = preferredTarget;
        }
        if (target == null)
            return false;

        skill.prepareTarget(p, target);
        rememberActiveSkillTriggerItem(uuid, weaponItem);

        if (!skill.canActivate(this, p, state, level)) {
            skill.clearPreparedTarget(p);
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        double manaCost = skill.manaCost(level);
        if (manaCost > 0.0 && state.getCurrentMana() < manaCost) {
            p.sendActionBar(Component.text("마나가 부족합니다.", NamedTextColor.RED));
            skill.clearPreparedTarget(p);
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        StationarySkillUseCheck stationaryCheck = evaluateStationarySkillUse(p);
        if (stationaryCheck.blocked()) {
            skill.clearPreparedTarget(p);
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        if (manaCost > 0.0) {
            state.setCurrentMana(state.getCurrentMana() - manaCost);
            plugin.getPlayerStateManager().sendStatusActionBarMpDelta(p, "§b§l-" + (int) Math.round(manaCost));
            plugin.getPlayerStateManager().triggerManaRegenBlockEffect(p);
        }

        long endAt = now + Math.round(effectiveSkillCooldownSeconds(p, state, skill, level) * 1000.0);
        setSkillCooldown(uuid, skill.id(), endAt);
        refreshScoreboard(p, state);

        int castDelayTicks = Math.max(0, skill.castDelayTicks(p, state, level));
        int recoveryTicks = effectiveSkillRecoveryTicks(p, state, skill, level);
        applySkillLocks(p, skill, level, castDelayTicks, recoveryTicks);
        applySkillInvincibility(p, skill, level);
        skill.onCastStart(this, p, state, level);

        ItemStack triggerItem = weaponItem == null ? null : weaponItem.clone();
        if (castDelayTicks <= 0) {
            boolean ok = skill.cast(this, p, state, level);
            clearActiveSkillTriggerItem(uuid);
            if (!ok) {
                rollbackReservedDirectSkillUse(p, state, skill.id(), manaCost);
                skill.clearPreparedTarget(p);
                return false;
            }
            commitStationarySkillUse(uuid, stationaryCheck);
            scheduleStationarySkillEndPositionRecord(p, skill, level, castDelayTicks, recoveryTicks);
            if (plugin.getQuestManager() != null) {
                plugin.getQuestManager().onNormalSkillUsed(p, skill.requiredPlayerLevel());
            }
            scheduleWindPiercingFollowupFromSweep(p, triggerItem);
            return true;
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) {
                clearSkillLocks(uuid);
                clearActiveSkillTriggerItem(uuid);
                skill.clearPreparedTarget(p);
                return;
            }

            PlayerState currentState = plugin.getPlayerStateManager().getState(uuid);
            if (currentState == null) {
                clearSkillLocks(uuid);
                clearActiveSkillTriggerItem(uuid);
                skill.clearPreparedTarget(p);
                return;
            }

            if (plugin.getPartyQuestManager() != null
                    && plugin.getPartyQuestManager().isHoneyFlowerCarryBlocked(p)) {
                clearSkillLocks(uuid);
                clearActiveSkillTriggerItem(uuid);
                skill.clearPreparedTarget(p);
                p.sendActionBar(Component.text("꽃을 들고있는 동안에는 스킬을 사용할 수 없습니다.", NamedTextColor.RED));
                return;
            }

            boolean ok = skill.cast(this, p, currentState, level);
            clearActiveSkillTriggerItem(uuid);
            if (!ok) {
                rollbackReservedDirectSkillUse(p, currentState, skill.id(), manaCost);
                skill.clearPreparedTarget(p);
                return;
            }

            commitStationarySkillUse(uuid, stationaryCheck);
            scheduleStationarySkillEndPositionRecord(p, skill, level, castDelayTicks, recoveryTicks);
            if (plugin.getQuestManager() != null) {
                plugin.getQuestManager().onNormalSkillUsed(p, skill.requiredPlayerLevel());
            }
            scheduleWindPiercingFollowupFromSweep(p, triggerItem);
        }, castDelayTicks);

        return true;
    }

    private boolean isValidSweepThrustPreferredTarget(Player player, LivingEntity target) {
        if (player == null || target == null)
            return false;
        if (!target.isValid() || target.isDead() || target.getHealth() <= 0.0)
            return false;
        if (target.getWorld() != player.getWorld())
            return false;
        if (!isValidSkillTarget(player, target))
            return false;
        return target.getLocation().distanceSquared(player.getEyeLocation()) <= SweepThrustSkill.DASH_TARGET_RANGE
                * SweepThrustSkill.DASH_TARGET_RANGE;
    }

    private void rollbackReservedDirectSkillUse(Player p, PlayerState state, String skillId, double manaCost) {
        if (manaCost > 0.0) {
            state.setCurrentMana(state.getCurrentMana() + manaCost);
            plugin.getPlayerStateManager().sendStatusActionBarMpDelta(p, "§b§l+" + (int) Math.round(manaCost));
        }
        clearSkillCooldown(p.getUniqueId(), skillId);
        clearSkillLocks(p.getUniqueId());
        refreshScoreboard(p, state);
    }

    private void scheduleWindPiercingFollowupFromSweep(Player player, ItemStack triggerItem) {
        Bukkit.getScheduler().runTaskLater(plugin, () -> tryActivateWindPiercingFollowup(player, triggerItem, true),
                6L);
    }

    private boolean tryActivateWindPiercingFromBasicAttack(Player player) {
        if (player == null || !player.isOnline() || player.isDead() || player.isSneaking())
            return false;

        ItemStack weaponItem = player.getInventory().getItemInMainHand();
        if (getCurrentWeaponType(weaponItem) != WeaponType.SPEAR)
            return false;

        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return false;

        ensureNormalSkillEntries(state);
        if (state.isNormalSkillEnabled(SweepThrustSkill.ID))
            return false;

        return tryActivateWindPiercingFollowup(player, weaponItem == null ? null : weaponItem.clone(), false);
    }

    private boolean tryActivateWindPiercingFollowup(Player player, ItemStack triggerItem, boolean ignoreCooldown) {
        if (player == null || !player.isOnline() || player.isDead())
            return false;

        ActiveSkill rawSkill = activeSkills.get(WindPiercingStrikeSkill.ID);
        if (!(rawSkill instanceof WindPiercingStrikeSkill skill))
            return false;

        UUID uuid = player.getUniqueId();
        PlayerState state = plugin.getPlayerStateManager().getState(uuid);
        if (state == null)
            return false;

        ensureNormalSkillEntries(state);
        if (!state.isNormalSkillEnabled(skill.id()))
            return false;

        ItemStack weaponItem = triggerItem != null ? triggerItem : player.getInventory().getItemInMainHand();
        if (getCurrentWeaponType(weaponItem) != WeaponType.SPEAR)
            return false;

        int level = state.getNormalSkillLevels().getOrDefault(skill.id(), 1);
        if (state.getLevel() < skill.requiredPlayerLevel())
            return false;
        if (isActiveSkillLocked(state, skill))
            return false;

        long now = System.currentTimeMillis();
        if (getCastLockRemain(uuid, now) > 0)
            return false;
        if (getRecoveryLockRemain(uuid, now) > 0 && !skill.canCancelRecovery())
            return false;
        if (!ignoreCooldown && getSkillCooldownRemain(uuid, skill.id(), now) > 0)
            return false;

        rememberActiveSkillTriggerItem(uuid, weaponItem);
        if (!skill.canActivate(this, player, state, level)) {
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        double manaCost = skill.manaCost(level);
        if (state.getCurrentMana() < manaCost) {
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        if (manaCost > 0.0) {
            state.setCurrentMana(state.getCurrentMana() - manaCost);
            plugin.getPlayerStateManager().sendStatusActionBarMpDelta(player,
                    "§b§l-" + (int) Math.round(manaCost));
            plugin.getPlayerStateManager().triggerManaRegenBlockEffect(player);
        }

        long endAt = now + Math.round(effectiveSkillCooldownSeconds(player, state, skill, level) * 1000.0);
        long existingEndAt = now + getSkillCooldownRemain(uuid, skill.id(), now);
        setSkillCooldown(uuid, skill.id(), Math.max(existingEndAt, endAt));
        refreshScoreboard(player, state);

        int castDelayTicks = Math.max(0, skill.castDelayTicks(player, state, level));
        int recoveryTicks = effectiveSkillRecoveryTicks(player, state, skill, level);
        applySkillLocks(player, skill, level, castDelayTicks, recoveryTicks);
        applySkillInvincibility(player, skill, level);
        skill.onCastStart(this, player, state, level);

        boolean ok = skill.cast(this, player, state, level);
        clearActiveSkillTriggerItem(uuid);
        if (!ok) {
            rollbackReservedDirectSkillUse(player, state, skill.id(), manaCost);
            return false;
        }

        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().onNormalSkillUsed(player, skill.requiredPlayerLevel());
        }
        return true;
    }

    public boolean hasUsableLeftClickSkill(Player p) {
        SkillShortcutSlot slot = p.isSneaking()
                ? SkillShortcutSlot.SHIFT_LEFT_CLICK
                : SkillShortcutSlot.LEFT_CLICK;

        WeaponType weaponType = getCurrentWeaponType(p.getInventory().getItemInMainHand());
        if (weaponType == null)
            return false;

        PlayerState state = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (state == null)
            return false;

        String skillId = state.getSkillShortcuts().get(slot.key(weaponType));
        if (skillId == null || skillId.isBlank())
            return false;

        ActiveSkill skill = activeSkills.get(skillId);
        if (skill == null)
            return false;

        long now = System.currentTimeMillis();

        long castRemain = getCastLockRemain(p.getUniqueId(), now);
        if (castRemain > 0)
            return true;

        long recoveryRemain = getRecoveryLockRemain(p.getUniqueId(), now);
        if (recoveryRemain > 0 && !skill.canCancelRecovery())
            return true;

        long globalRemain = getGlobalSlotRemain(p.getUniqueId(), slot, now);
        if (globalRemain > 0)
            return false;

        long cdRemain = getSkillCooldownRemain(p.getUniqueId(), skillId, now);
        if (cdRemain > 0)
            return false;

        int level = state.getNormalSkillLevels().getOrDefault(skillId, 1);
        if (state.getLevel() < skill.requiredPlayerLevel())
            return false;

        double manaCost = skill.manaCost(level);
        if (state.getCurrentMana() < manaCost)
            return false;

        return true;
    }

    private boolean isSlotAllowedForWeapon(WeaponType weaponType, SkillShortcutSlot slot) {
        if (weaponType == null || slot == null)
            return false;

        // 검은 일반 좌클릭만 등록/사용 불가
        if (weaponType == WeaponType.SWORD
                && slot == SkillShortcutSlot.LEFT_CLICK) {
            return false;
        }

        // 완드는 우클릭만 좌클릭으로 변경
        // 쉬프트 우클릭은 기존처럼 유지
        if (weaponType == WeaponType.WAND
                && slot == SkillShortcutSlot.RIGHT_CLICK) {
            return false;
        }

        // 활/쇠뇌는 우클릭 계열을 장전/폭풍의 시 감지용으로 비워둠
        // 기존 쉬프트 우클릭 스킬은 좌클릭으로 이동
        if (weaponType == WeaponType.BOW
                && (slot == SkillShortcutSlot.RIGHT_CLICK || slot == SkillShortcutSlot.SHIFT_RIGHT_CLICK)) {
            return false;
        }

        // 창/삼지창은 일반 좌클/우클 없음
        if (weaponType == WeaponType.SPEAR
                && (slot == SkillShortcutSlot.LEFT_CLICK || slot == SkillShortcutSlot.RIGHT_CLICK)) {
            return false;
        }

        // 철퇴는 일반 좌클릭 없음
        if (weaponType == WeaponType.MACE
                && slot == SkillShortcutSlot.LEFT_CLICK) {
            return false;
        }

        // 방패는 좌클릭 계열 제거
        if (weaponType == WeaponType.SHIELD
                && (slot == SkillShortcutSlot.LEFT_CLICK || slot == SkillShortcutSlot.SHIFT_LEFT_CLICK)) {
            return false;
        }

        // 곡괭이는 스킬 무기 아님
        if (weaponType == WeaponType.PICKAXE) {
            return false;
        }

        return true;
    }

    public boolean tryConsumeAnyParry(Player p) {
        if (p == null)
            return false;

        ParryState st = parryStates.get(p.getUniqueId());
        if (st == null)
            return false;

        long now = System.currentTimeMillis();
        if (now > st.untilMillis()) {
            parryStates.remove(p.getUniqueId());
            return false;
        }

        triggerParry(p, st);
        return true;
    }

    private void triggerParry(Player p, ParryState st) {
        parryStates.remove(p.getUniqueId());

        // 성공 시 쿨타임 0.1초로 줄이는 코드 쓰고 있으면 유지
        reduceParryCooldownOnSuccess(p, st);

        // 성공 후 후딜까지 제거하고 싶으면 유지
        clearSkillLocks(p.getUniqueId());
        grantInvincibility(p.getUniqueId(), 0.5);

        p.getWorld().playSound(p.getLocation(), Sound.ITEM_SHIELD_BLOCK, 1.0f, 0.9f);
        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 0.75f, 1.45f);
        p.getWorld().playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 0.8f, 1.7f);

        startParryShockwave(p, st);
        tryTriggerShieldChasingOnParry(p);
    }

    private void startParryShockwave(Player p, ParryState st) {
        final Location origin = p.getLocation().add(0, 1.0, 0);
        final double maxRadius = Math.max(0.5, st.radius());
        final int totalTicks = Math.max(5, (int) Math.ceil(maxRadius * 1.5));

        final String castKey = nextCastKey(p);
        final Set<UUID> damaged = ConcurrentHashMap.newKeySet();

        // 진한 하늘색
        final Particle.DustOptions skyBlueDust = new Particle.DustOptions(Color.fromRGB(45, 190, 255), 1.45f);

        // 밝은 하늘색
        final Particle.DustOptions paleSkyBlueDust = new Particle.DustOptions(Color.fromRGB(170, 245, 255), 1.15f);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead()) {
                    cancel();
                    return;
                }

                if (tick > totalTicks) {
                    cancel();
                    return;
                }

                double progress = tick / (double) totalTicks;
                double radius = maxRadius * progress;

                drawParrySphere(origin, radius, skyBlueDust, paleSkyBlueDust);

                // 진행 중간중간 FLASH 추가
                // 너무 매틱마다 터지면 과해서 0틱, 중간, 마지막 근처만 출력
                if (tick == 0 || tick == totalTicks / 2 || tick == totalTicks) {
                    spawnParryStepFlash(origin, radius, maxRadius);
                }

                // 파티클 자체에 닿았는지가 아니라,
                // 퍼지는 충격파 반경이 몹 위치까지 도달했는지로 데미지 판정
                double reachPadding = 0.65;

                for (LivingEntity le : findSkillTargets(p, origin, maxRadius + 1.0)) {
                    if (damaged.size() >= ParrySkill.MAX_TARGETS)
                        break;
                    if (!le.isValid() || le.isDead())
                        continue;
                    if (le.getWorld() != origin.getWorld())
                        continue;
                    if (!damaged.add(le.getUniqueId()))
                        continue;

                    Location body = le.getLocation().add(0, le.getHeight() * 0.5, 0);
                    double dist = body.distance(origin);

                    if (dist > radius + reachPadding) {
                        damaged.remove(le.getUniqueId());
                        continue;
                    }

                    applySkillDamage(p, le, st.damagePercent(), castKey, st.skillId());

                    Location hit = le.getLocation().add(0, le.getHeight() * 0.55, 0);

                    le.getWorld().spawnParticle(
                            Particle.CRIT,
                            hit,
                            10,
                            0.18,
                            0.18,
                            0.18,
                            0.02);

                    le.getWorld().spawnParticle(
                            Particle.DUST,
                            hit,
                            8,
                            0.16,
                            0.16,
                            0.16,
                            0.01,
                            skyBlueDust,
                            true);

                    le.getWorld().playSound(hit, Sound.ITEM_SHIELD_BLOCK, 0.45f, 1.8f);
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void tryTriggerShieldChasingOnParry(Player player) {
        if (player == null || !player.isOnline() || player.isDead())
            return;

        ActiveSkill rawSkill = activeSkills.get(SHIELD_CHASING_ID);
        if (!(rawSkill instanceof ShieldChasingSkill skill))
            return;

        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;
        ensureNormalSkillEntries(state);
        if (!state.isSecondJobCompleted())
            return;
        if (!state.isNormalSkillEnabled(skill.id()))
            return;
        if (isActiveSkillLocked(state, skill))
            return;

        int level = Math.max(1, state.getNormalSkillLevels().getOrDefault(skill.id(), 1));
        long now = System.currentTimeMillis();
        if (getSkillCooldownRemain(player.getUniqueId(), skill.id(), now) > 0)
            return;

        double manaCost = skill.manaCost(level);
        if (state.getCurrentMana() < manaCost) {
            player.sendActionBar(Component.text("마나가 부족해 쉴드 체이싱을 발동할 수 없습니다.", NamedTextColor.RED));
            return;
        }

        ItemStack shield = shieldItemInHand(player);
        if (shield == null)
            return;

        Set<UUID> reserved = new HashSet<>();
        LivingEntity first = findShieldChasingTarget(player, null, reserved);
        if (first == null)
            return;
        LivingEntity second = findShieldChasingTarget(player, first.getUniqueId(), reserved);
        if (second == null)
            second = first;

        state.setCurrentMana(state.getCurrentMana() - manaCost);
        plugin.getPlayerStateManager().sendStatusActionBarMpDelta(player, "§b§l-" + (int) Math.round(manaCost));
        plugin.getPlayerStateManager().triggerManaRegenBlockEffect(player);
        setSkillCooldown(player.getUniqueId(), skill.id(),
                now + Math.round(effectiveSkillCooldownSeconds(player, state, skill, level) * 1000.0));
        refreshScoreboard(player, state);

        String castKey = nextCastKey(player);
        int bounces = skill.bounceCount(level);
        double damagePercent = skill.damagePercent(level);

        World world = player.getWorld();
        Location base = player.getEyeLocation().add(player.getEyeLocation().getDirection().normalize().multiply(0.7));
        Vector side = player.getEyeLocation().getDirection().clone().crossProduct(new Vector(0, 1, 0));
        if (side.lengthSquared() < 0.001) {
            side = new Vector(1, 0, 0);
        }
        side.normalize().multiply(0.45);

        world.playSound(player.getLocation(), Sound.ITEM_SHIELD_BLOCK, SoundCategory.PLAYERS, 0.9f, 1.55f);
        world.playSound(player.getLocation(), Sound.ITEM_TRIDENT_RETURN, SoundCategory.PLAYERS, 0.65f, 1.25f);

        launchShieldChasingDisplay(player, shield, base.clone().add(side), first, level, bounces, damagePercent,
                castKey + ".1");
        launchShieldChasingDisplay(player, shield, base.clone().subtract(side), second, level, bounces, damagePercent,
                castKey + ".2");

        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().onNormalSkillUsed(player, skill.requiredPlayerLevel());
        }
    }

    private ItemStack shieldItemInHand(Player player) {
        if (player == null)
            return null;
        ItemStack main = player.getInventory().getItemInMainHand();
        if (main != null && main.getType() == Material.SHIELD) {
            ItemStack copy = main.clone();
            copy.setAmount(1);
            return copy;
        }
        ItemStack off = player.getInventory().getItemInOffHand();
        if (off != null && off.getType() == Material.SHIELD) {
            ItemStack copy = off.clone();
            copy.setAmount(1);
            return copy;
        }
        return null;
    }

    private LivingEntity findShieldChasingTarget(Player player, UUID exclude, Set<UUID> reserved) {
        if (player == null || player.getWorld() == null)
            return null;

        Location origin = player.getLocation().add(0.0, 1.0, 0.0);
        LivingEntity best = null;
        LivingEntity fallback = null;
        double bestDist = Double.MAX_VALUE;
        double fallbackDist = Double.MAX_VALUE;

        for (LivingEntity le : player.getWorld().getNearbyLivingEntities(origin,
                SHIELD_CHASING_RANGE, SHIELD_CHASING_RANGE, SHIELD_CHASING_RANGE)) {
            if (!isValidSkillTarget(player, le))
                continue;
            if (exclude != null && exclude.equals(le.getUniqueId()))
                continue;

            double dist = le.getLocation().distanceSquared(origin);
            if (dist < fallbackDist) {
                fallback = le;
                fallbackDist = dist;
            }
            if ((reserved == null || !reserved.contains(le.getUniqueId())) && dist < bestDist) {
                best = le;
                bestDist = dist;
            }
        }

        LivingEntity chosen = best != null ? best : fallback;
        if (chosen != null && reserved != null) {
            reserved.add(chosen.getUniqueId());
        }
        return chosen;
    }

    private void launchShieldChasingDisplay(Player attacker, ItemStack shieldItem, Location start,
            LivingEntity initialTarget, int level, int remainingBounces, double damagePercent, String castKey) {
        if (attacker == null || shieldItem == null || start == null || start.getWorld() == null
                || initialTarget == null)
            return;

        World world = start.getWorld();
        ItemDisplay display = world.spawn(start, ItemDisplay.class, entity -> {
            entity.setItemStack(shieldItem);
            entity.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
            entity.setTransformation(new Transformation(
                    new Vector3f(0f, 0f, 0f),
                    new Quaternionf(),
                    new Vector3f(0.666f, 0.666f, 0.666f),
                    new Quaternionf()));
            entity.setInterpolationDelay(0);
            entity.setInterpolationDuration(1);
            entity.setGlowing(true);
        });

        launchShieldChasingRise(attacker, display, initialTarget, null, level, Math.max(0, remainingBounces),
                damagePercent, castKey);
    }

    private void launchShieldChasingRise(Player attacker, ItemDisplay display, LivingEntity preferredTarget,
            UUID excludeTargetId, int level, int remainingBounces, double damagePercent, String castKey) {
        if (attacker == null || display == null || !display.isValid())
            return;

        Particle.DustOptions blue = new Particle.DustOptions(Color.fromRGB(90, 210, 255), 1.05f);
        Location start = display.getLocation();
        Location peak = start.clone().add(0.0, SHIELD_CHASING_RISE_HEIGHT, 0.0);
        new BukkitRunnable() {
            int lived = 0;

            @Override
            public void run() {
                if (!display.isValid() || attacker == null || !attacker.isOnline() || attacker.isDead()) {
                    display.remove();
                    cancel();
                    return;
                }

                Location loc = display.getLocation();
                Vector up = new Vector(0.0, 1.0, 0.0);
                Location next = loc.clone().add(up.clone().multiply(SHIELD_CHASING_RISE_SPEED));
                alignChasingShield(display, up);
                display.teleport(next);
                next.getWorld().spawnParticle(Particle.DUST, next, 2, 0.05, 0.05, 0.05, 0.0, blue, true);
                if (lived % 2 == 0) {
                    next.getWorld().spawnParticle(Particle.GLOW, next, 1, 0.03, 0.03, 0.03, 0.0);
                }

                lived++;
                if (next.getY() >= peak.getY() || lived >= 24) {
                    LivingEntity nextTarget = preferredTarget != null
                            && preferredTarget.isValid()
                            && !preferredTarget.isDead()
                            && preferredTarget.getWorld() == display.getWorld()
                                    ? preferredTarget
                                    : findShieldChasingTarget(attacker, excludeTargetId, null);
                    if (nextTarget == null) {
                        display.remove();
                        cancel();
                        return;
                    }
                    guideShieldChasingDisplay(attacker, display, nextTarget, level, remainingBounces, damagePercent,
                            castKey);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void guideShieldChasingDisplay(Player attacker, ItemDisplay display, LivingEntity target, int level,
            int remainingBounces, double damagePercent, String castKey) {
        Particle.DustOptions blue = new Particle.DustOptions(Color.fromRGB(90, 210, 255), 1.05f);
        new BukkitRunnable() {
            int lived = 0;
            LivingEntity currentTarget = target;

            @Override
            public void run() {
                if (!display.isValid() || attacker == null || !attacker.isOnline() || attacker.isDead()) {
                    display.remove();
                    cancel();
                    return;
                }

                if (currentTarget == null || !currentTarget.isValid() || currentTarget.isDead()
                        || currentTarget.getWorld() != display.getWorld()) {
                    currentTarget = findShieldChasingTarget(attacker, null, null);
                    if (currentTarget == null) {
                        display.remove();
                        cancel();
                        return;
                    }
                }

                Location loc = display.getLocation();
                Location aim = currentTarget.getLocation().add(0.0, currentTarget.getHeight() * 0.55, 0.0);
                Vector toTarget = aim.toVector().subtract(loc.toVector());
                if (toTarget.lengthSquared() < 0.75 * 0.75) {
                    applySkillDamage(attacker, currentTarget, damagePercent, castKey + "." + lived, SHIELD_CHASING_ID);
                    aim.getWorld().spawnParticle(Particle.CRIT, aim, 14, 0.18, 0.18, 0.18, 0.04);
                    aim.getWorld().spawnParticle(Particle.DUST, aim, 10, 0.16, 0.16, 0.16, 0.02, blue, true);
                    aim.getWorld().playSound(aim, Sound.ITEM_SHIELD_BLOCK, SoundCategory.PLAYERS, 0.75f, 1.75f);

                    if (remainingBounces <= 0) {
                        display.remove();
                        cancel();
                        return;
                    }

                    UUID hitId = currentTarget.getUniqueId();
                    launchShieldChasingRise(attacker, display, null, hitId, level, remainingBounces - 1,
                            damagePercent, castKey);
                    cancel();
                    return;
                }

                if (toTarget.lengthSquared() > 0.0001) {
                    Vector dir = toTarget.normalize();
                    Location next = loc.clone().add(dir.clone().multiply(SHIELD_CHASING_SPEED));
                    alignChasingShield(display, dir);
                    display.teleport(next);
                    next.getWorld().spawnParticle(Particle.DUST, next, 2, 0.05, 0.05, 0.05, 0.0, blue, true);
                    if (lived % 2 == 0) {
                        next.getWorld().spawnParticle(Particle.GLOW, next, 1, 0.03, 0.03, 0.03, 0.0);
                    }
                }

                lived++;
                if (lived >= 100) {
                    display.remove();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void alignChasingShield(ItemDisplay display, Vector direction) {
        if (display == null || direction == null || direction.lengthSquared() < 0.0001)
            return;
        Vector dir = direction.clone().normalize();
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ()));
        float pitch = (float) Math.toDegrees(-Math.asin(dir.getY()));
        display.setRotation(yaw, pitch);
    }

    private void drawParrySphere(Location origin,
            double radius,
            Particle.DustOptions skyBlueDust,
            Particle.DustOptions paleSkyBlueDust) {
        if (origin == null || origin.getWorld() == null)
            return;
        if (radius <= 0.05)
            return;

        World world = origin.getWorld();

        // 반경이 커질수록 점 개수도 증가
        int rings = Math.max(5, (int) Math.ceil(radius * 3.0));
        int pointsPerRing = Math.max(14, (int) Math.ceil(radius * 10.0));

        for (int ring = 0; ring <= rings; ring++) {
            double theta = Math.PI * ring / rings;
            double y = Math.cos(theta) * radius;
            double ringRadius = Math.sin(theta) * radius;

            // 위/아래 꼭짓점은 너무 많이 찍지 않게 처리
            int points = Math.max(8, (int) Math.ceil(pointsPerRing * Math.max(0.25, Math.sin(theta))));

            for (int i = 0; i < points; i++) {
                // 너무 빽빽하면 렉나니까 일부만 찍음
                if ((i + ring) % 2 != 0)
                    continue;

                double phi = Math.PI * 2.0 * i / points;

                double x = Math.cos(phi) * ringRadius;
                double z = Math.sin(phi) * ringRadius;

                Location loc = origin.clone().add(x, y, z);

                Particle.DustOptions dust = ((i + ring) % 4 == 0)
                        ? paleSkyBlueDust
                        : skyBlueDust;

                world.spawnParticle(
                        Particle.DUST,
                        loc,
                        1,
                        0.0,
                        0.0,
                        0.0,
                        0.0,
                        dust,
                        true);
            }
        }

        // 바닥 원형 충격파도 같이 표시
        int floorPoints = Math.max(24, (int) Math.ceil(radius * 16.0));
        Location floor = origin.clone().add(0, -0.9, 0);

        for (int i = 0; i < floorPoints; i++) {
            if (i % 2 != 0)
                continue;

            double a = Math.PI * 2.0 * i / floorPoints;
            double x = Math.cos(a) * radius;
            double z = Math.sin(a) * radius;

            world.spawnParticle(
                    Particle.DUST,
                    floor.clone().add(x, 0.05, z),
                    1,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    skyBlueDust,
                    true);
        }
    }

    private void spawnParryStepFlash(Location origin, double radius, double maxRadius) {
        if (origin == null || origin.getWorld() == null)
            return;
        if (radius <= 0.05)
            return;

        World world = origin.getWorld();
        Color flashColor = Color.fromRGB(180, 250, 255);

        double progress = Math.min(1.0, Math.max(0.0, radius / maxRadius));

        int centerCount = (int) Math.round(8 + progress * 22);
        int ringCount = (int) Math.round(2 + progress * 6);

        double centerOffset = Math.max(0.25, radius * 0.45);
        double ringOffset = 0.25 + progress * 0.35;
        double yOffset = 0.35 + progress * 0.3;

        // 중심부 번쩍임
        world.spawnParticle(
                Particle.FLASH,
                origin,
                centerCount,
                centerOffset,
                yOffset,
                centerOffset,
                0.0,
                flashColor,
                true);

        // 현재 충격파 반경 테두리 번쩍임
        int points = Math.max(6, (int) Math.ceil(radius * 1.3));
        Location floor = origin.clone().add(0, -0.6, 0);

        for (int i = 0; i < points; i++) {
            double a = Math.PI * 2.0 * i / points;
            double x = Math.cos(a) * radius;
            double z = Math.sin(a) * radius;

            Location loc = floor.clone().add(x, 0.0, z);

            world.spawnParticle(
                    Particle.FLASH,
                    loc,
                    ringCount,
                    ringOffset,
                    0.22,
                    ringOffset,
                    0.0,
                    flashColor,
                    true);
        }
    }

    public boolean isScoreboardSlotActive(Player player, SkillShortcut shortcut) {
        if (shortcut == SkillShortcut.R && enhancedToolHasteSpec(player) != null) {
            return true;
        }

        SkillShortcutSlot slot = convertShortcut(shortcut);
        if (slot == null)
            return false;

        WeaponType weaponType = getCurrentWeaponType(player.getInventory().getItemInMainHand());
        if (weaponType == null)
            return false;
        if (!isSlotAllowedForWeapon(weaponType, slot))
            return false;

        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return false;

        String skillId = state.getSkillShortcuts().get(slot.key(weaponType));
        return skillId != null && !skillId.isBlank();
    }

    private boolean handleEnhancedToolHasteRightClick(Player player, Action action) {
        if (player == null || player.isSneaking() || !isRightClickAction(action))
            return false;

        EnhancedToolHasteSpec spec = enhancedToolHasteSpec(player);
        if (spec == null)
            return false;

        long now = System.currentTimeMillis();
        long remain = getEnhancedToolHasteCooldownRemain(player.getUniqueId(), now);
        if (remain > 0L) {
            player.sendActionBar(Component.text("성급함 스킬 쿨타임: " + formatSec(remain), NamedTextColor.RED));
            return true;
        }

        ItemStack held = player.getInventory().getItemInMainHand();
        String itemId = ensureEnhancedToolHasteItemId(held);
        if (itemId == null)
            return false;

        cancelEnhancedToolHaste(player);

        long cooldownUntil = now + spec.cooldownSeconds() * 1000L;
        enhancedToolHasteCooldowns.put(player.getUniqueId(), cooldownUntil);
        plugin.getPlayerStateManager().getScoreboardManager()
                .startCooldownTicker(player.getUniqueId(), SkillShortcutSlot.RIGHT_CLICK, cooldownUntil);

        PotionEffect effect = new PotionEffect(
                PotionEffectType.HASTE,
                spec.durationSeconds() * 20,
                spec.effectLevel() - 1,
                false,
                true,
                true);
        player.addPotionEffect(effect, true);

        EnhancedToolHasteState active = new EnhancedToolHasteState(itemId, now + spec.durationSeconds() * 1000L);
        enhancedToolHasteStates.put(player.getUniqueId(), active);
        startEnhancedToolHasteMonitor(player, active);

        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state != null) {
            refreshScoreboard(player, state);
        }

        player.sendActionBar(Component.text(
                "성급함 " + romanLevel(spec.effectLevel()) + " 효과가 " + spec.durationSeconds() + "초간 적용됩니다.",
                NamedTextColor.YELLOW));
        player.playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, SoundCategory.PLAYERS, 0.7f, 1.5f);
        return true;
    }

    private EnhancedToolHasteSpec enhancedToolHasteSpec(Player player) {
        if (player == null || !player.isOnline() || player.isDead())
            return null;

        ItemStack held = player.getInventory().getItemInMainHand();
        if (held == null || held.getType().isAir() || !EnhanceInfo.isOwnedBy(held, player.getUniqueId()))
            return null;

        EnhanceInfo.Profile profile = EnhanceInfo.match(held);
        if (profile == null || !("pickaxe_bonus".equals(profile.id) || "axe_efficiency".equals(profile.id)))
            return null;

        int totalLevel = EnhanceInfo.totalResourceLevel(held, profile);
        if ("pickaxe_bonus".equals(profile.id)) {
            int hasteLevel = Math.min(3, totalLevel / 200);
            if (hasteLevel <= 0)
                return null;
            if (hasteLevel == 1)
                return new EnhancedToolHasteSpec(1, 30, 90);
            if (hasteLevel == 2)
                return new EnhancedToolHasteSpec(2, 30, 80);
            return new EnhancedToolHasteSpec(3, 30, 70);
        }

        if (totalLevel >= 350)
            return new EnhancedToolHasteSpec(3, 30, 70);
        if (totalLevel >= 300)
            return new EnhancedToolHasteSpec(2, 30, 80);
        if (totalLevel >= 200)
            return new EnhancedToolHasteSpec(1, 30, 90);
        return null;
    }

    private String ensureEnhancedToolHasteItemId(ItemStack item) {
        if (item == null || item.getType().isAir())
            return null;
        var meta = item.getItemMeta();
        if (meta == null)
            return null;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        String itemId = pdc.get(enhancedToolHasteItemKey, PersistentDataType.STRING);
        if (itemId == null || itemId.isBlank()) {
            itemId = UUID.randomUUID().toString();
            pdc.set(enhancedToolHasteItemKey, PersistentDataType.STRING, itemId);
            item.setItemMeta(meta);
        }
        return itemId;
    }

    private String enhancedToolHasteItemId(ItemStack item) {
        if (item == null || item.getType().isAir())
            return null;
        var meta = item.getItemMeta();
        if (meta == null)
            return null;
        return meta.getPersistentDataContainer().get(enhancedToolHasteItemKey, PersistentDataType.STRING);
    }

    private void startEnhancedToolHasteMonitor(Player player, EnhancedToolHasteState active) {
        new BukkitRunnable() {
            @Override
            public void run() {
                EnhancedToolHasteState current = enhancedToolHasteStates.get(player.getUniqueId());
                if (current != active) {
                    cancel();
                    return;
                }

                boolean expired = System.currentTimeMillis() >= active.effectUntilMillis();
                boolean changedItem = !active.itemId().equals(
                        enhancedToolHasteItemId(player.getInventory().getItemInMainHand()));
                if (!player.isOnline() || player.isDead() || expired || changedItem) {
                    cancelEnhancedToolHaste(player);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }

    private void cancelEnhancedToolHaste(Player player) {
        if (player == null)
            return;
        EnhancedToolHasteState removed = enhancedToolHasteStates.remove(player.getUniqueId());
        if (removed != null) {
            player.removePotionEffect(PotionEffectType.HASTE);
        }
    }

    private long getEnhancedToolHasteCooldownRemain(UUID uuid, long now) {
        long until = enhancedToolHasteCooldowns.getOrDefault(uuid, 0L);
        if (until <= now) {
            enhancedToolHasteCooldowns.remove(uuid, until);
            return 0L;
        }
        return until - now;
    }

    private String romanLevel(int level) {
        return switch (level) {
            case 2 -> "II";
            case 3 -> "III";
            default -> "I";
        };
    }

    private record EnhancedToolHasteSpec(int effectLevel, int durationSeconds, int cooldownSeconds) {
    }

    private record EnhancedToolHasteState(String itemId, long effectUntilMillis) {
    }

    public String getShortcutDisplay(Player player, SkillShortcut shortcut) {
        // 서버는 클라이언트의 실제 키 변경값을 못 읽음.
        // 기본 표시만 반환.
        if (shortcut == null)
            return "?";

        return shortcut.display();
    }

    private String slotDisplayName(Player player, SkillShortcutSlot slot) {
        return switch (slot) {
            case LEFT_CLICK -> "좌클릭";
            case RIGHT_CLICK -> "우클릭";
            case SHIFT_LEFT_CLICK -> "쉬프트+좌클릭";
            case SHIFT_RIGHT_CLICK -> "쉬프트+우클릭";
            case DROP_KEY -> "단축키 [Q]";
            case SWAP_HAND_KEY -> "단축키 [F]";
        };
    }

    private boolean hasAssignedShortcutSkill(Player p, SkillShortcutSlot slot, ItemStack weaponItem) {
        WeaponType weaponType = getCurrentWeaponType(weaponItem);
        if (weaponType == null)
            return false;
        if (!isSlotAllowedForWeapon(weaponType, slot))
            return false;

        PlayerState state = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (state == null)
            return false;

        String skillId = state.getSkillShortcuts().get(slot.key(weaponType));
        if (skillId == null || skillId.isBlank())
            return false;

        return activeSkills.containsKey(skillId);
    }

    public boolean tryActivateShortcutSkill(Player p,
            SkillShortcutSlot slot,
            boolean cancelWhenLocked,
            boolean cancelWhenCoolingDown,
            boolean showFailMessage) {
        return tryActivateShortcutSkill(
                p,
                slot,
                cancelWhenLocked,
                cancelWhenCoolingDown,
                showFailMessage,
                p.getInventory().getItemInMainHand());
    }

    private boolean tryActivateShortcutSkill(Player p,
            SkillShortcutSlot slot,
            boolean cancelWhenLocked,
            boolean cancelWhenCoolingDown,
            boolean showFailMessage,
            ItemStack weaponItem) {
        if (isSlotMachineUseBlocked(p, showFailMessage)) {
            return false;
        }
        if (plugin.getPartyQuestManager() != null
                && plugin.getPartyQuestManager().isHoneyFlowerCarryBlocked(p)) {
            if (showFailMessage) {
                p.sendActionBar(Component.text("꽃을 들고있는 동안에는 스킬을 사용할 수 없습니다.", NamedTextColor.RED));
            }
            return true;
        }
        WeaponType weaponType = getCurrentWeaponType(weaponItem);
        if (weaponType == null)
            return false;

        if (!isSlotAllowedForWeapon(weaponType, slot)) {
            return false;
        }

        PlayerState state = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (state == null)
            return false;

        String skillId = state.getSkillShortcuts().get(slot.key(weaponType));
        if (skillId == null || skillId.isBlank())
            return false;

        ActiveSkill skill = activeSkills.get(skillId);
        if (skill == null)
            return false;

        if (SweepThrustSkill.ID.equals(skill.id()) || WindPiercingStrikeSkill.ID.equals(skill.id())) {
            clearComboWindow(p.getUniqueId(), slot);
            return false;
        }

        if (skill.weaponType() != weaponType) {
            return false;
        }

        long now = System.currentTimeMillis();
        UUID uuid = p.getUniqueId();
        rememberActiveSkillTriggerItem(uuid, weaponItem);

        ComboWindow comboWindow = getValidComboWindow(uuid, slot, skillId, now);
        if (comboWindow != null) {
            boolean used = tryActivateComboSkill(p, state, weaponType, slot, comboWindow, now, showFailMessage,
                    weaponItem);
            if (!used) {
                clearActiveSkillTriggerItem(uuid);
            }
            return used || cancelWhenCoolingDown;
        }

        long castRemain = getCastLockRemain(uuid, now);
        if (castRemain > 0) {
            clearActiveSkillTriggerItem(uuid);
            return cancelWhenLocked;
        }

        long recoveryRemain = getRecoveryLockRemain(uuid, now);
        if (recoveryRemain > 0 && !skill.canCancelRecovery()) {
            clearActiveSkillTriggerItem(uuid);
            return cancelWhenLocked;
        }

        long globalRemain = getGlobalSlotRemain(uuid, slot, now);
        if (skill.usesSharedShortcutCooldown() && globalRemain > 0) {
            clearActiveSkillTriggerItem(uuid);
            return cancelWhenCoolingDown;
        }

        long cdRemain = getSkillCooldownRemain(uuid, skillId, now);
        if (cdRemain > 0) {
            clearActiveSkillTriggerItem(uuid);
            return cancelWhenCoolingDown;
        }

        int level = state.getNormalSkillLevels().getOrDefault(skillId, 1);
        if (state.getLevel() < skill.requiredPlayerLevel()) {
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        if (isActiveSkillLocked(state, skill)) {
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        if (!skill.canActivate(this, p, state, level)) {
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        double manaCost = skill.manaCost(level);
        if (state.getCurrentMana() < manaCost) {
            if (showFailMessage) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    p.sendActionBar(Component.text("마나가 부족합니다.", NamedTextColor.RED));
                }, 1L);
            }
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        StationarySkillUseCheck stationaryCheck = evaluateStationarySkillUse(p);
        if (stationaryCheck.blocked()) {
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        state.setCurrentMana(state.getCurrentMana() - manaCost);
        plugin.getPlayerStateManager().sendStatusActionBarMpDelta(p, "§b§l-" + (int) Math.round(manaCost));
        plugin.getPlayerStateManager().triggerManaRegenBlockEffect(p);

        long cdMillis = (long) Math.round(effectiveSkillCooldownSeconds(p, state, skill, level) * 1000.0);
        long endAt = now + cdMillis;

        setSkillCooldown(uuid, skillId, endAt);
        if (skill.usesSharedShortcutCooldown()) {
            setGlobalSlotCooldown(uuid, slot, endAt);
        } else {
            plugin.getPlayerStateManager().getScoreboardManager().startCooldownTicker(uuid, slot, endAt);
            scheduleScoreboardRefreshAtCooldownEnd(uuid, endAt);
        }

        int castDelayTicks = Math.max(0, skill.castDelayTicks(p, state, level));
        int recoveryTicks = effectiveSkillRecoveryTicks(p, state, skill, level);

        applySkillLocks(p, skill, level, castDelayTicks, recoveryTicks);
        applySkillInvincibility(p, skill, level);

        skill.onCastStart(this, p, state, level);

        if (castDelayTicks <= 0) {
            boolean ok = skill.cast(this, p, state, level);
            clearActiveSkillTriggerItem(uuid);
            if (!ok) {
                rollbackReservedSkillUse(p, state, skillId, slot, manaCost);
                return false;
            }

            commitStationarySkillUse(uuid, stationaryCheck);
            scheduleStationarySkillEndPositionRecord(p, skill, level, castDelayTicks, recoveryTicks);

            if (plugin.getQuestManager() != null) {
                plugin.getQuestManager().onNormalSkillUsed(p, skill.requiredPlayerLevel());
            }
            openComboWindowIfAvailable(p, state, skill, slot, System.currentTimeMillis());
            return true;
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) {
                clearSkillLocks(uuid);
                clearActiveSkillTriggerItem(uuid);
                return;
            }

            PlayerState currentState = plugin.getPlayerStateManager().getState(uuid);
            if (currentState == null) {
                clearSkillLocks(uuid);
                clearActiveSkillTriggerItem(uuid);
                return;
            }

            if (plugin.getPartyQuestManager() != null
                    && plugin.getPartyQuestManager().isHoneyFlowerCarryBlocked(p)) {
                clearSkillLocks(uuid);
                clearActiveSkillTriggerItem(uuid);
                p.sendActionBar(Component.text("꽃을 들고있는 동안에는 스킬을 사용할 수 없습니다.", NamedTextColor.RED));
                return;
            }

            boolean ok = skill.cast(this, p, currentState, level);
            clearActiveSkillTriggerItem(uuid);
            if (!ok) {
                rollbackReservedSkillUse(p, currentState, skillId, slot, manaCost);
                return;
            }

            commitStationarySkillUse(uuid, stationaryCheck);
            scheduleStationarySkillEndPositionRecord(p, skill, level, castDelayTicks, recoveryTicks);

            if (plugin.getQuestManager() != null) {
                plugin.getQuestManager().onNormalSkillUsed(p, skill.requiredPlayerLevel());
            }
            openComboWindowIfAvailable(p, currentState, skill, slot, System.currentTimeMillis());
        }, castDelayTicks);

        return true;
    }

    private boolean tryActivateComboSkill(Player p,
            PlayerState state,
            WeaponType weaponType,
            SkillShortcutSlot slot,
            ComboWindow window,
            long now,
            boolean showFailMessage,
            ItemStack weaponItem) {
        UUID uuid = p.getUniqueId();
        if (plugin.getPartyQuestManager() != null
                && plugin.getPartyQuestManager().isHoneyFlowerCarryBlocked(p)) {
            if (showFailMessage) {
                p.sendActionBar(Component.text("꽃을 들고있는 동안에는 스킬을 사용할 수 없습니다.", NamedTextColor.RED));
            }
            return true;
        }
        rememberActiveSkillTriggerItem(uuid, weaponItem);
        ActiveSkill comboSkill = activeSkills.get(window.comboSkillId());
        if (comboSkill == null || comboSkill.weaponType() != weaponType) {
            clearActiveSkillTriggerItem(uuid);
            return false;
        }
        if (comboSkill.toggleSkill() && !state.isNormalSkillEnabled(comboSkill.id())) {
            clearActiveSkillTriggerItem(uuid);
            return false;
        }
        if (isActiveSkillLocked(state, comboSkill)) {
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        boolean selfCombo = comboSkill.id().equals(window.triggerSkillId());
        int comboCastIndex = Math.max(1, window.comboCastIndex());

        long castRemain = getCastLockRemain(uuid, now);
        if (castRemain > 0) {
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        long recoveryRemain = getRecoveryLockRemain(uuid, now);
        if (recoveryRemain > 0 && !comboSkill.canActivateComboDuringRecovery()) {
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        int level = state.getNormalSkillLevels().getOrDefault(comboSkill.id(), 1);
        if (!selfCombo && getSkillCooldownRemain(uuid, comboSkill.id(), now) > 0) {
            clearActiveSkillTriggerItem(uuid);
            return false;
        }
        if (!comboSkill.canActivate(this, p, state, level)) {
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        double manaCost = comboSkill.manaCost(level);
        if (state.getCurrentMana() < manaCost) {
            if (showFailMessage) {
                Bukkit.getScheduler().runTaskLater(plugin, () -> {
                    p.sendActionBar(Component.text("마나가 부족합니다.", NamedTextColor.RED));
                }, 1L);
            }
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        StationarySkillUseCheck stationaryCheck = evaluateStationarySkillUse(p);
        if (stationaryCheck.blocked()) {
            clearActiveSkillTriggerItem(uuid);
            return false;
        }

        clearComboWindow(uuid, slot);

        state.setCurrentMana(state.getCurrentMana() - manaCost);
        if (manaCost > 0.0) {
            plugin.getPlayerStateManager().sendStatusActionBarMpDelta(p, "§b§l-" + (int) Math.round(manaCost));
            plugin.getPlayerStateManager().triggerManaRegenBlockEffect(p);
        }

        long existingGlobalEnd = globalSlotCooldowns.getOrDefault(uuid, Collections.emptyMap()).getOrDefault(slot, 0L);
        if (!selfCombo) {
            long cdMillis = (long) Math.round(
                    effectiveSkillCooldownSeconds(p, state, comboSkill, level) * 1000.0);
            long endAt = now + cdMillis;
            setSkillCooldown(uuid, comboSkill.id(), endAt);
            setGlobalSlotCooldown(uuid, slot, Math.max(existingGlobalEnd, endAt));
        }
        refreshScoreboard(p, state);

        int castDelayTicks = Math.max(0, comboSkill.castDelayTicks(p, state, level));
        int recoveryTicks = Math.max(0, comboSkill.recoveryTicks(level));
        applySkillLocks(p, comboSkill, level, castDelayTicks, recoveryTicks);
        applySkillInvincibility(p, comboSkill, level);
        comboSkill.onCastStart(this, p, state, level);

        if (castDelayTicks <= 0) {
            setActiveComboCastIndex(uuid, comboCastIndex);
            boolean ok;
            try {
                ok = comboSkill.cast(this, p, state, level);
            } finally {
                clearActiveComboCastIndex(uuid);
            }
            clearActiveSkillTriggerItem(uuid);
            if (!ok) {
                rollbackReservedComboSkillUse(p, state, comboSkill.id(), manaCost);
                return false;
            }

            commitStationarySkillUse(uuid, stationaryCheck);
            scheduleStationarySkillEndPositionRecord(p, comboSkill, level, castDelayTicks, recoveryTicks);
            if (plugin.getQuestManager() != null) {
                plugin.getQuestManager().onNormalSkillUsed(p, comboSkill.requiredPlayerLevel());
            }
            openComboWindowIfAvailable(p, state, comboSkill, slot, System.currentTimeMillis(), comboCastIndex);
            return true;
        }

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) {
                clearSkillLocks(uuid);
                clearActiveSkillTriggerItem(uuid);
                return;
            }

            PlayerState currentState = plugin.getPlayerStateManager().getState(uuid);
            if (currentState == null) {
                clearSkillLocks(uuid);
                clearActiveSkillTriggerItem(uuid);
                return;
            }

            if (plugin.getPartyQuestManager() != null
                    && plugin.getPartyQuestManager().isHoneyFlowerCarryBlocked(p)) {
                clearSkillLocks(uuid);
                clearActiveSkillTriggerItem(uuid);
                p.sendActionBar(Component.text("꽃을 들고있는 동안에는 스킬을 사용할 수 없습니다.", NamedTextColor.RED));
                return;
            }

            setActiveComboCastIndex(uuid, comboCastIndex);
            boolean ok;
            try {
                ok = comboSkill.cast(this, p, currentState, level);
            } finally {
                clearActiveComboCastIndex(uuid);
            }
            clearActiveSkillTriggerItem(uuid);
            if (!ok) {
                rollbackReservedComboSkillUse(p, currentState, comboSkill.id(), manaCost);
                return;
            }

            commitStationarySkillUse(uuid, stationaryCheck);
            scheduleStationarySkillEndPositionRecord(p, comboSkill, level, castDelayTicks, recoveryTicks);
            if (plugin.getQuestManager() != null) {
                plugin.getQuestManager().onNormalSkillUsed(p, comboSkill.requiredPlayerLevel());
            }
            openComboWindowIfAvailable(p, currentState, comboSkill, slot, System.currentTimeMillis(), comboCastIndex);
        }, castDelayTicks);

        return true;
    }

    private void openComboWindowIfAvailable(Player player,
            PlayerState state,
            ActiveSkill triggerSkill,
            SkillShortcutSlot slot,
            long now) {
        openComboWindowIfAvailable(player, state, triggerSkill, slot, now, 1);
    }

    private void openComboWindowIfAvailable(Player player,
            PlayerState state,
            ActiveSkill triggerSkill,
            SkillShortcutSlot slot,
            long now,
            int triggerComboCastCount) {
        if (player == null || state == null || triggerSkill == null || slot == null)
            return;

        int safeTriggerComboCastCount = Math.max(1, triggerComboCastCount);

        for (ActiveSkill candidate : activeSkills.values()) {
            boolean selfCombo = candidate == triggerSkill
                    && candidate.comboTriggerSkillIds().contains(candidate.id());
            if (candidate == triggerSkill && !selfCombo)
                continue;
            if (!candidate.comboTriggerSkillIds().contains(triggerSkill.id()))
                continue;
            if (candidate.weaponType() != triggerSkill.weaponType())
                continue;
            if (candidate.toggleSkill() && !state.isNormalSkillEnabled(candidate.id()))
                continue;
            if (isActiveSkillLocked(state, candidate))
                continue;
            int level = state.getNormalSkillLevels().getOrDefault(candidate.id(), 1);
            double windowSeconds = candidate.comboWindowSeconds(level);
            if (windowSeconds <= 0.0)
                continue;
            if (!selfCombo && getSkillCooldownRemain(player.getUniqueId(), candidate.id(), now) > 0)
                continue;

            int nextComboCastIndex = 1;
            if (selfCombo) {
                int maxComboCasts = Math.max(1, candidate.maxComboCasts(level));
                if (safeTriggerComboCastCount >= maxComboCasts)
                    continue;
                nextComboCastIndex = safeTriggerComboCastCount + 1;
            }

            long until = now + Math.max(1L, Math.round(windowSeconds * 1000.0));
            comboWindows.computeIfAbsent(player.getUniqueId(), k -> new ConcurrentHashMap<>())
                    .put(slot, new ComboWindow(triggerSkill.id(), candidate.id(), until, nextComboCastIndex));
            plugin.getPlayerStateManager().getScoreboardManager()
                    .startCooldownTicker(player.getUniqueId(), slot, until);
            refreshScoreboard(player, state);
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline())
                    return;
                PlayerState liveState = plugin.getPlayerStateManager().getState(player.getUniqueId());
                if (liveState != null) {
                    refreshScoreboard(player, liveState);
                }
            }, Math.max(1L, Math.round(windowSeconds * 20.0)) + 1L);
            return;
        }

        refreshScoreboard(player, state);
    }

    private void refreshScoreboard(Player player, PlayerState state) {
        if (player == null || state == null || !player.isOnline())
            return;
        plugin.getPlayerStateManager().getScoreboardManager().updateCooldownRows(player);
    }

    private StationarySkillUseCheck evaluateStationarySkillUse(Player player) {
        UUID uuid = player.getUniqueId();

        StationarySkillPosition current = StationarySkillPosition.from(player.getLocation());
        StationarySkillPosition last = lastStationarySkillEndPositions.get(uuid);

        boolean sameAsLast = current != null && current.equals(last);
        boolean blocked = sameAsLast
                && stationarySkillCastCounts.getOrDefault(uuid, 0) >= STATIONARY_SKILL_LIMIT;

        return new StationarySkillUseCheck(sameAsLast, blocked);
    }

    private void commitStationarySkillUse(UUID uuid, StationarySkillUseCheck check) {
        if (uuid == null || check == null)
            return;

        if (check.sameAsLast()) {
            stationarySkillCastCounts.merge(uuid, 1,
                    (oldValue, add) -> Math.min(STATIONARY_SKILL_LIMIT, oldValue + add));
        } else {
            stationarySkillCastCounts.put(uuid, 0);
        }
    }

    private void scheduleStationarySkillEndPositionRecord(Player player,
            ActiveSkill skill,
            int level,
            int castDelayTicks,
            int recoveryTicks) {
        if (player == null || skill == null)
            return;

        UUID uuid = player.getUniqueId();

        long seq = stationarySkillRecordSeq.merge(uuid, 1L, Long::sum);
        int delayTicks = Math.max(1, skill.stationaryPositionRecordDelayTicks(level, castDelayTicks, recoveryTicks));

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline())
                return;

            if (stationarySkillRecordSeq.getOrDefault(uuid, 0L) != seq)
                return;

            StationarySkillPosition pos = StationarySkillPosition.from(player.getLocation());
            if (pos != null) {
                lastStationarySkillEndPositions.put(uuid, pos);
            }
        }, delayTicks);
    }

    @EventHandler
    public void onStationarySkillPlayerQuit(PlayerQuitEvent e) {
        UUID uuid = e.getPlayer().getUniqueId();

        lastStationarySkillEndPositions.remove(uuid);
        stationarySkillCastCounts.remove(uuid);
        stationarySkillRecordSeq.remove(uuid);
        bowChargeStates.remove(uuid);
    }

    private record StationarySkillUseCheck(
            boolean sameAsLast,
            boolean blocked) {
    }

    private record ComboWindow(
            String triggerSkillId,
            String comboSkillId,
            long untilMillis,
            int comboCastIndex) {
    }

    private record StationarySkillPosition(
            UUID worldId,
            int x,
            int y,
            int z) {

        private static StationarySkillPosition from(Location loc) {
            if (loc == null || loc.getWorld() == null)
                return null;

            return new StationarySkillPosition(
                    loc.getWorld().getUID(),
                    loc.getBlockX(),
                    loc.getBlockY(),
                    loc.getBlockZ());
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onHeldItemChangeDuringSkill(PlayerItemHeldEvent e) {
        Player player = e.getPlayer();
        long now = System.currentTimeMillis();

        if (getCastLockRemain(player.getUniqueId(), now) > 0
                || getRecoveryLockRemain(player.getUniqueId(), now) > 0) {
            e.setCancelled(true);
        }
    }

    private void applySkillLocks(Player player, ActiveSkill skill, int level, int castDelayTicks, int recoveryTicks) {
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();

        long castUntil = now + (castDelayTicks * 50L);
        long recoveryUntil = castUntil + (recoveryTicks * 50L);

        if (castDelayTicks > 0 && skill.lockSkillUseDuringCast()) {
            castLockUntil.put(uuid, castUntil);
        } else {
            castLockUntil.remove(uuid);
        }

        if ((recoveryTicks > 0 || castDelayTicks > 0) && skill.lockSkillUseDuringRecovery()) {
            recoveryLockUntil.put(uuid, recoveryUntil);
        } else {
            recoveryLockUntil.remove(uuid);
        }

        if (castDelayTicks > 0 && skill.lockMovementDuringCast()) {
            castMovementLockUntil.put(uuid, castUntil);
        } else {
            castMovementLockUntil.remove(uuid);
        }

        if (recoveryTicks > 0 && skill.lockMovementDuringRecovery()) {
            recoveryMovementLockUntil.put(uuid, recoveryUntil);
        } else {
            recoveryMovementLockUntil.remove(uuid);
        }

        long totalTicks = Math.max(0, castDelayTicks + recoveryTicks);
        if (totalTicks > 0) {
            new BukkitRunnable() {
                @Override
                public void run() {
                    if (!player.isOnline()) {
                        clearSkillLocks(uuid);
                        cancel();
                        return;
                    }

                    if (isMovementLocked(uuid, System.currentTimeMillis())) {
                        return;
                    }

                    castMovementLockUntil.remove(uuid);
                    recoveryMovementLockUntil.remove(uuid);
                    cancel();
                }
            }.runTaskTimer(plugin, totalTicks + 1L, 2L);
        }
    }

    private void applySkillInvincibility(Player player, ActiveSkill skill, int level) {
        double startDelaySec = skill.invincibleStartDelaySeconds(level);
        double durationSec = skill.invincibleDurationSeconds(level);
        if (durationSec <= 0.0 || startDelaySec < 0.0)
            return;

        long delayTicks = Math.max(0L, Math.round(startDelaySec * 20.0));
        long durationMs = Math.max(1L, Math.round(durationSec * 1000.0));
        UUID uuid = player.getUniqueId();
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!player.isOnline())
                return;
            invincibleUntil.put(uuid, System.currentTimeMillis() + durationMs);
        }, delayTicks);
    }

    private void clearSkillLocks(UUID uuid) {
        castLockUntil.remove(uuid);
        recoveryLockUntil.remove(uuid);
        castMovementLockUntil.remove(uuid);
        recoveryMovementLockUntil.remove(uuid);
        movementLockUntil.remove(uuid);
    }

    private boolean isMovementLocked(UUID uuid, long now) {
        long castUntil = castMovementLockUntil.getOrDefault(uuid, 0L);
        long recoveryUntil = recoveryMovementLockUntil.getOrDefault(uuid, 0L);
        long until = Math.max(castUntil, recoveryUntil);

        if (until <= now) {
            movementLockUntil.remove(uuid);
            castMovementLockUntil.remove(uuid);
            recoveryMovementLockUntil.remove(uuid);
            return false;
        }

        return true;
    }

    public boolean isInvincible(UUID uuid, long now) {
        long until = invincibleUntil.getOrDefault(uuid, 0L);
        if (until <= now) {
            invincibleUntil.remove(uuid);
            return false;
        }
        return true;
    }

    public void grantInvincibility(UUID uuid, double durationSeconds) {
        if (durationSeconds <= 0.0)
            return;
        invincibleUntil.put(uuid, System.currentTimeMillis() + Math.max(1L, Math.round(durationSeconds * 1000.0)));
    }

    private long getCastLockRemain(UUID uuid, long now) {
        long until = castLockUntil.getOrDefault(uuid, 0L);
        if (until <= now) {
            castLockUntil.remove(uuid);
            return 0L;
        }
        return until - now;
    }

    private long getRecoveryLockRemain(UUID uuid, long now) {
        long until = recoveryLockUntil.getOrDefault(uuid, 0L);
        if (until <= now) {
            recoveryLockUntil.remove(uuid);
            return 0L;
        }
        return until - now;
    }

    private boolean shouldSuppressLeftClickAfterDropKey(Player p) {
        UUID uuid = p.getUniqueId();
        long now = System.currentTimeMillis();

        long until = dropKeySuppressLeftClickUntil.getOrDefault(uuid, 0L);
        if (until <= now) {
            dropKeySuppressLeftClickUntil.remove(uuid);
            return false;
        }

        return true;
    }

    private void suppressLeftClickAfterDropKey(Player p) {
        // 너무 길면 실제 좌클 조작감이 나빠짐.
        // 150ms면 Q와 같이 튀는 좌클 이벤트만 막기 충분함.
        dropKeySuppressLeftClickUntil.put(p.getUniqueId(), System.currentTimeMillis() + 50L);
    }

    @EventHandler(ignoreCancelled = false, priority = EventPriority.HIGHEST)
    public void onMoveDuringSkillLock(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        UUID uuid = p.getUniqueId();

        if (!isMovementLocked(uuid, System.currentTimeMillis()))
            return;

        Input input = p.getCurrentInput();

        boolean tryingMove = input.isForward()
                || input.isBackward()
                || input.isLeft()
                || input.isRight()
                || input.isSprint()
                || input.isJump();

        if (!tryingMove)
            return;

        Location from = e.getFrom();
        Location to = e.getTo();
        if (to == null)
            return;

        // 시점만 움직인 건 허용
        if (from.getWorld().equals(to.getWorld())
                && from.getX() == to.getX()
                && from.getY() == to.getY()
                && from.getZ() == to.getZ()) {
            return;
        }

        Location fixed = to.clone();

        // X/Z만 원래 위치로 되돌림.
        // Y는 유지해서 낙하, 점프, 일부 밀림은 덜 망가짐.
        fixed.setX(from.getX());
        fixed.setZ(from.getZ());

        e.setTo(fixed);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onJumpDuringSkillLock(com.destroystokyo.paper.event.player.PlayerJumpEvent e) {
        Player p = e.getPlayer();

        if (isMovementLocked(p.getUniqueId(), System.currentTimeMillis())) {
            e.setCancelled(true);
        }
    }

    private void rollbackReservedSkillUse(Player p, PlayerState state, String skillId, SkillShortcutSlot slot,
            double manaCost) {
        state.setCurrentMana(state.getCurrentMana() + manaCost);
        plugin.getPlayerStateManager().sendStatusActionBarMpDelta(p, "§b§l+" + (int) Math.round(manaCost));

        clearSkillCooldown(p.getUniqueId(), skillId);
        clearGlobalSlotCooldown(p.getUniqueId(), slot);
        clearSkillLocks(p.getUniqueId());
    }

    private void rollbackReservedComboSkillUse(Player p, PlayerState state, String skillId, double manaCost) {
        state.setCurrentMana(state.getCurrentMana() + manaCost);
        if (manaCost > 0.0) {
            plugin.getPlayerStateManager().sendStatusActionBarMpDelta(p, "§b§l+" + (int) Math.round(manaCost));
        }

        clearSkillCooldown(p.getUniqueId(), skillId);
        clearSkillLocks(p.getUniqueId());
    }

    private void clearSkillCooldown(UUID uuid, String skillId) {
        Map<String, Long> map = skillCooldowns.get(uuid);
        if (map == null)
            return;
        map.remove(skillId);
        if (map.isEmpty()) {
            skillCooldowns.remove(uuid);
        }
    }

    private void clearGlobalSlotCooldown(UUID uuid, SkillShortcutSlot slot) {
        Map<SkillShortcutSlot, Long> map = globalSlotCooldowns.get(uuid);
        if (map == null)
            return;
        map.remove(slot);
        if (map.isEmpty()) {
            globalSlotCooldowns.remove(uuid);
        }
        Player player = Bukkit.getPlayer(uuid);
        if (player != null && player.isOnline()) {
            plugin.getPlayerStateManager().getScoreboardManager().updateCooldownRowForSlot(player, slot);
        }
    }

    public void openSkillDrawDialog(Player p) {
        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st != null && isAllGachaSkillsMastered(st)) {
            p.sendMessage("§e모든 스킬을 마스터하셔서 뽑을 필요가 없네요?");
            return;
        }

        int tickets = plugin.getPlayerInfoManager().getSkillDrawTickets(p);
        int drawLevel = st == null ? 1 : st.getSkillDrawLevel();
        int drawExp = st == null ? 0 : st.getSkillDrawExp();

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text("§e보유 스킬 뽑기권: §f§l" + tickets + "§d📖"), 500));
        body.add(DialogBody.plainMessage(
                legacy("§d스킬뽑기 §fLv." + drawLevel + " §7[" + DrawLevelProfile.progressText(drawLevel, drawExp) + "]"),
                500));
        body.add(DialogBody.plainMessage(buildSkillDrawProbabilityInfo(drawLevel), 500));
        body.add(DialogBody.plainMessage(Component.text("§7MAX레벨을 달성한 스킬은 뽑기에서 나오지 않습니다."), 500));

        List<ActionButton> buttons = new ArrayList<>();
        if (tickets <= 0) {
            buttons.add(ActionButton.builder(Component.text("뽑기권이 없습니다", NamedTextColor.DARK_GRAY)).action(null)
                    .width(180).build());
        } else {
            buttons.add(ActionButton.builder(Component.text("스킬 1개 뽑기", NamedTextColor.LIGHT_PURPLE))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (aud instanceof Player player)
                            performDraw(player, 1);
                    }))).width(180).build());

            if (tickets > 1) {
                int bulk = Math.min(30, tickets);
                buttons.add(ActionButton.builder(Component.text("스킬 " + bulk + "개 뽑기", NamedTextColor.LIGHT_PURPLE))
                        .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                            if (aud instanceof Player player)
                                performDraw(player, bulk);
                        }))).width(180).build());
            }
        }

        Dialog d = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("스킬뽑기", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false).afterAction(DialogBase.DialogAfterAction.NONE).body(body).build())
                .type(DialogType.multiAction(buttons, null, 1)));
        p.showDialog(d);
    }

    private void performDraw(Player p, int count) {
        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;

        ensureAllGachaSkillEntries(st);

        if (isAllGachaSkillsMastered(st)) {
            p.sendMessage("§e모든 스킬을 마스터하셔서 뽑을 필요가 없네요?");
            openSkillDrawDialog(p);
            return;
        }

        int beforeTickets = plugin.getPlayerInfoManager().getSkillDrawTickets(p);
        int drawableCount = count;

        if (drawableCount <= 0) {
            p.sendMessage("§e모든 스킬을 마스터하셔서 뽑을 필요가 없네요?");
            openSkillDrawDialog(p);
            return;
        }

        if (!plugin.getPlayerInfoManager().takeSkillDrawTickets(p, drawableCount)) {
            p.sendMessage("§c뽑기권이 부족합니다.");
            openSkillDrawDialog(p);
            return;
        }

        List<DrawResult> results = new ArrayList<>();

        for (int i = 0; i < drawableCount; i++) {
            GachaSkillDefinition definition = rollOneDefinition(st);
            if (definition == null)
                break;

            int beforeLv = st.getGachaSkillLevels().getOrDefault(definition.id(), 0);
            int beforeExp = st.getGachaSkillExp().getOrDefault(definition.id(), 0);

            GachaProgress after = gainGachaSkill(st, definition.id());

            results.add(new DrawResult(
                    definition,
                    beforeLv,
                    beforeExp,
                    after.level(),
                    after.exp(),
                    after.levelUp()));

            st.addSkillDrawExp(1);
        }

        if (results.isEmpty()) {
            p.sendMessage("§e모든 스킬을 마스터하셔서 뽑을 필요가 없네요?");
            openSkillDrawDialog(p);
            return;
        }

        plugin.getPlayerStateManager().getYmlManager().save(p, st);

        showDrawAnimation(p, results);

        if (plugin.getGameLogManager() != null) {
            plugin.getGameLogManager().draw(p, false, results.size(), beforeTickets,
                    plugin.getPlayerInfoManager().getSkillDrawTickets(p), drawResultText(results));
        }

        plugin.getPlayerStateManager().recalcAll(p);

        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(
                    p,
                    org.y0x79min.rPG_Server.QuestManager.QuestAction.SKILL_DRAW);
        }
    }

    private String drawResultText(List<DrawResult> results) {
        if (results == null || results.isEmpty())
            return "";
        StringBuilder sb = new StringBuilder();
        for (DrawResult result : results) {
            if (result == null || result.definition() == null)
                continue;
            if (!sb.isEmpty())
                sb.append(',');
            sb.append(result.definition().id())
                    .append('@')
                    .append(result.afterLv())
                    .append(':')
                    .append(result.afterExp());
            if (result.levelUp())
                sb.append('+');
        }
        return sb.toString();
    }

    private void showDrawAnimation(Player p, List<DrawResult> results) {
        final int maxDots = 60;
        final int dotStep = 3;

        final List<String> lines = new ArrayList<>();
        for (int i = 0; i < results.size(); i++) {
            lines.add("§7.");
        }

        int sessionId = drawAnimationSessions.merge(p.getUniqueId(), 1, Integer::sum);

        showDrawDialogFrame(p, lines, results, sessionId);

        new BukkitRunnable() {
            int t = 1;

            @Override
            public void run() {
                if (!p.isOnline()) {
                    cancel();
                    return;
                }

                if (drawAnimationSessions.getOrDefault(p.getUniqueId(), -1) != sessionId) {
                    cancel();
                    return;
                }

                if (t <= maxDots) {
                    String dots = ".".repeat(t);

                    for (int i = 0; i < lines.size(); i++) {
                        lines.set(i, "§7" + dots);
                    }

                    showDrawDialogFrame(p, lines, results, sessionId);
                    t += dotStep;
                    return;
                }

                cancel();
                revealGradesSequentially(p, results, lines, ".".repeat(maxDots), 0, sessionId);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void revealGradesSequentially(
            Player p,
            List<DrawResult> results,
            List<String> lines,
            String dotLine,
            int idx,
            int sessionId) {
        if (!p.isOnline())
            return;
        if (drawAnimationSessions.getOrDefault(p.getUniqueId(), -1) != sessionId)
            return;

        if (idx >= results.size()) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline())
                    return;
                if (drawAnimationSessions.getOrDefault(p.getUniqueId(), -1) != sessionId)
                    return;

                revealAllSkillNames(p, results);
            }, 6L);
            return;
        }

        DrawResult r = results.get(idx);

        lines.set(idx, r.definition().grade().colorCode() + "§k" + dotLine);
        showDrawDialogFrame(p, lines, results, sessionId);

        p.playSound(p.getLocation(), r.definition().grade().sound(), 1f, 1f);

        Bukkit.getScheduler().runTaskLater(plugin,
                () -> revealGradesSequentially(p, results, lines, dotLine, idx + 1, sessionId), 6L);
    }

    private void revealAllSkillNames(Player p, List<DrawResult> results) {
        if (!p.isOnline())
            return;

        // 결과창이 뜬 뒤에는 이전 예약 연출이 다시 창을 못 열게 무효화
        drawAnimationSessions.merge(p.getUniqueId(), 1, Integer::sum);

        showDrawResultDialogFrame(p, results);
    }

    private void showDrawResultDialogFrame(Player p, List<DrawResult> results) {
        Component resultLines = Component.empty();
        boolean first = true;

        for (DrawResult r : results) {
            Component line = buildDrawResultLine(r);

            if (!first) {
                resultLines = resultLines.append(Component.text("\n"));
            }

            resultLines = resultLines.append(line);
            first = false;
        }

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(resultLines, 500));

        ActionButton button = ActionButton.builder(
                Component.text("뽑기 완료", NamedTextColor.GREEN).decorate(TextDecoration.BOLD))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player player))
                        return;
                    Bukkit.getScheduler().runTask(plugin, () -> openSkillDrawDialog(player));
                })))
                .width(180)
                .build();

        Dialog d = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("스킬뽑기", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(List.of(button), null, 1)));

        p.showDialog(d);

        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.5f);
    }

    private void showDrawDialogFrame(
            Player p,
            List<String> lines,
            List<DrawResult> results,
            int sessionId) {
        if (!p.isOnline())
            return;
        if (drawAnimationSessions.getOrDefault(p.getUniqueId(), -1) != sessionId)
            return;

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(legacy(String.join("\n", lines)), 500));

        ActionButton skip = ActionButton.builder(
                Component.text("스킵하기", NamedTextColor.YELLOW).decorate(TextDecoration.BOLD))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player player))
                        return;

                    // 기존 예약된 연출 프레임 무효화
                    drawAnimationSessions.merge(player.getUniqueId(), 1, Integer::sum);

                    // 바로 결과창 표시
                    showDrawResultDialogFrame(player, results);
                })))
                .width(180)
                .build();

        Dialog d = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("스킬뽑기", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        // 연출 중에는 ESC로 닫아도 예약 프레임이 다시 뜨는 문제가 생기니까 스킵 버튼만 쓰게 막음
                        .canCloseWithEscape(false)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(body)
                        .build())
                .type(DialogType.multiAction(List.of(skip), null, 1)));

        p.showDialog(d);
    }

    private GachaSkillDefinition rollOneDefinition(PlayerState st) {
        if (st == null)
            return null;

        ensureAllGachaSkillEntries(st);

        List<GachaGrade> availableGrades = new ArrayList<>();

        if (!isGradeAllMastered(st, GachaGrade.C))
            availableGrades.add(GachaGrade.C);
        if (!isGradeAllMastered(st, GachaGrade.B))
            availableGrades.add(GachaGrade.B);
        if (!isGradeAllMastered(st, GachaGrade.A))
            availableGrades.add(GachaGrade.A);
        if (!isGradeAllMastered(st, GachaGrade.S))
            availableGrades.add(GachaGrade.S);

        if (availableGrades.isEmpty())
            return null;

        GachaGrade grade = rollAvailableGrade(availableGrades, st.getSkillDrawLevel());

        List<GachaSkillDefinition> candidates = new ArrayList<>();
        for (GachaSkillDefinition definition : gachaSkillRegistry.getByGrade(grade)) {
            if (!isGachaSkillMastered(st, definition)) {
                candidates.add(definition);
            }
        }

        if (candidates.isEmpty())
            return null;

        return candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
    }

    private GachaGrade rollAvailableGrade(List<GachaGrade> availableGrades, int drawLevel) {
        DrawLevelProfile.Entry entry = DrawLevelProfile.entry(drawLevel);
        double totalWeight = 0.0;

        for (GachaGrade grade : availableGrades) {
            totalWeight += gachaGradeWeight(grade, entry);
        }

        if (totalWeight <= 0.0) {
            return availableGrades.get(ThreadLocalRandom.current().nextInt(availableGrades.size()));
        }

        double r = ThreadLocalRandom.current().nextDouble(totalWeight);
        double acc = 0.0;

        for (GachaGrade grade : availableGrades) {
            acc += gachaGradeWeight(grade, entry);
            if (r < acc) {
                return grade;
            }
        }

        return availableGrades.get(availableGrades.size() - 1);
    }

    private double gachaGradeWeight(GachaGrade grade, DrawLevelProfile.Entry entry) {
        return switch (grade) {
            case C -> entry.c();
            case B -> entry.b();
            case A -> entry.a();
            case S -> entry.s();
        };
    }

    private boolean hasAnyDrawableGachaSkill(PlayerState st) {
        if (st == null)
            return false;

        for (GachaSkillDefinition definition : gachaSkillRegistry.all()) {
            if (!isGachaSkillMastered(st, definition.id())) {
                return true;
            }
        }

        return false;
    }

    private boolean hasDrawableSkillInGrade(PlayerState st, GachaGrade grade) {
        if (st == null || grade == null)
            return false;

        for (GachaSkillDefinition definition : gachaSkillRegistry.getByGrade(grade)) {
            if (!isGachaSkillMastered(st, definition.id())) {
                return true;
            }
        }

        return false;
    }

    private GachaSkillDefinition rollDrawableByGrade(PlayerState st, GachaGrade grade) {
        List<GachaSkillDefinition> candidates = new ArrayList<>();

        for (GachaSkillDefinition definition : gachaSkillRegistry.getByGrade(grade)) {
            if (!isGachaSkillMastered(st, definition.id())) {
                candidates.add(definition);
            }
        }

        if (candidates.isEmpty())
            return null;
        return candidates.get(ThreadLocalRandom.current().nextInt(candidates.size()));
    }

    private boolean isGachaSkillMastered(PlayerState st, String skillId) {
        if (st == null || skillId == null)
            return false;
        GachaSkillDefinition definition = gachaSkillRegistry.get(skillId);
        if (definition == null)
            return false;
        return isGachaSkillMastered(st, definition);
    }

    private String gachaExpDisplay(GachaSkillDefinition definition, int level, int exp) {
        if (level >= gachaMaxLevel(definition)) {
            return "MAX";
        }
        return "Exp(" + exp + "/" + gachaExpMax(definition, level) + ")";
    }

    private Component buildSkillDrawProbabilityInfo(int currentLevel) {
        Component row = Component.empty();
        for (int level = 1; level <= DrawLevelProfile.MAX_LEVEL; level++) {
            if (level > 1) {
                row = row.append(Component.text(" "));
            }
            String color = level == currentLevel ? "§e§l" : "§7";
            row = row.append(legacy(color + "[" + level + "레벨 확률]")
                    .hoverEvent(HoverEvent.showText(legacy(
                            "§d스킬 뽑기\n" + DrawLevelProfile.tooltip(level)
                                    + "\n\n§eS급 10레벨 스킬은 뽑기에서 제외됩니다."
                                    + "\n§eS급 스킬이 모두 10레벨이면 S급만 제외됩니다."))));
        }
        return row;
    }

    /**
     * 아직 안 뽑은 스킬도 0렙/0exp로 미리 박아둠.
     */
    private void ensureAllGachaSkillEntries(PlayerState st) {
        migrateLegacyGachaSkillEntries(st);

        st.getGachaSkillLevels().remove("gacha.s.bow_master");
        st.getGachaSkillExp().remove("gacha.s.bow_master");
        st.getGachaSkillEnabled().remove("gacha.s.bow_master");

        for (GachaSkillDefinition definition : gachaSkillRegistry.all()) {
            st.getGachaSkillLevels().putIfAbsent(definition.id(), 0);
            st.getGachaSkillExp().putIfAbsent(definition.id(), 0);
            st.getGachaSkillEnabled().putIfAbsent(definition.id(), true);

            int level = st.getGachaSkillLevels().getOrDefault(definition.id(), 0);
            int maxLevel = gachaMaxLevel(definition);
            if (level >= maxLevel) {
                st.getGachaSkillLevels().put(definition.id(), maxLevel);
                st.getGachaSkillExp().put(definition.id(), 0);
            }
        }
    }

    private void migrateLegacyGachaSkillEntries(PlayerState st) {
        mergeLegacyGachaSkillEntry(st, "gacha.c.hp_training", "gacha.c.strong_body");
        mergeLegacyGachaSkillEntry(st, "gacha.c.hpRegen_training", "gacha.c.strong_body");
        mergeLegacyGachaSkillEntry(st, "gacha.c.defense_training", "gacha.c.strong_body");
        mergeLegacyGachaSkillEntry(st, "gacha.c.mp_training", "gacha.b.mana_resonance");
        mergeLegacyGachaSkillEntry(st, "gacha.c.mpRegen_training", "gacha.b.mana_resonance");

        mergeLegacyGachaSkillEntry(st, "gacha.b.accuracy", "gacha.c.accuracy");
        mergeLegacyGachaSkillEntry(st, "gacha.b.evasion", "gacha.c.evasion");
        mergeLegacyGachaSkillEntry(st, "gacha.b.attackPercent", "gacha.c.attackPercent");
        mergeLegacyGachaSkillEntry(st, "gacha.b.moveSpeed", "gacha.c.moveSpeed");
        mergeLegacyGachaSkillEntry(st, "gacha.b.attackSpeed", "gacha.c.attackSpeed");

        mergeLegacyGachaSkillEntry(st, "gacha.a.sword_mastery", "gacha.b.sword_mastery");
        mergeLegacyGachaSkillEntry(st, "gacha.a.bow_mastery", "gacha.b.bow_mastery");
        mergeLegacyGachaSkillEntry(st, "gacha.a.wand_mastery", "gacha.b.wand_mastery");

        mergeLegacyGachaSkillEntry(st, "gacha.s.extraOre", "gacha.a.extraOre");
        mergeLegacyGachaSkillEntry(st, "gacha.s.exp", "gacha.a.exp");
    }

    private void mergeLegacyGachaSkillEntry(PlayerState st, String legacyId, String currentId) {
        boolean hasLegacyLevel = st.getGachaSkillLevels().containsKey(legacyId);
        boolean hasLegacyExp = st.getGachaSkillExp().containsKey(legacyId);
        boolean hasLegacyEnabled = st.getGachaSkillEnabled().containsKey(legacyId);
        if (!hasLegacyLevel && !hasLegacyExp && !hasLegacyEnabled)
            return;

        int legacyLevel = st.getGachaSkillLevels().getOrDefault(legacyId, 0);
        int legacyExp = st.getGachaSkillExp().getOrDefault(legacyId, 0);
        boolean legacyEnabled = st.getGachaSkillEnabled().getOrDefault(legacyId, true);
        boolean targetExists = st.getGachaSkillLevels().containsKey(currentId)
                || st.getGachaSkillExp().containsKey(currentId)
                || st.getGachaSkillEnabled().containsKey(currentId);

        st.getGachaSkillLevels().put(currentId,
                Math.max(st.getGachaSkillLevels().getOrDefault(currentId, 0), legacyLevel));
        st.getGachaSkillExp().put(currentId, Math.max(st.getGachaSkillExp().getOrDefault(currentId, 0), legacyExp));
        if (!targetExists) {
            st.getGachaSkillEnabled().put(currentId, legacyEnabled);
        }

        st.getGachaSkillLevels().remove(legacyId);
        st.getGachaSkillExp().remove(legacyId);
        st.getGachaSkillEnabled().remove(legacyId);
    }

    private GachaProgress gainGachaSkill(PlayerState st, String skillId) {
        ensureAllGachaSkillEntries(st);

        GachaSkillDefinition definition = gachaSkillRegistry.get(skillId);
        if (definition == null) {
            int lv = st.getGachaSkillLevels().getOrDefault(skillId, 0);
            int exp = st.getGachaSkillExp().getOrDefault(skillId, 0);
            return new GachaProgress(lv, exp, false);
        }

        int maxLevel = gachaMaxLevel(definition);

        int beforeLv = st.getGachaSkillLevels().getOrDefault(skillId, 0);
        int level = beforeLv;
        int exp = st.getGachaSkillExp().getOrDefault(skillId, 0);

        if (level >= maxLevel) {
            st.getGachaSkillLevels().put(skillId, maxLevel);
            st.getGachaSkillExp().put(skillId, 0);
            return new GachaProgress(maxLevel, 0, false);
        }

        // 처음 뽑은 스킬
        if (level <= 0) {
            st.getGachaSkillLevels().put(skillId, 1);
            st.getGachaSkillExp().put(skillId, 0);
            return new GachaProgress(1, 0, false);
        }

        exp += 1;

        while (level < maxLevel) {
            int need = gachaExpMax(definition, level);
            if (exp < need)
                break;

            exp -= need;
            level++;

            if (level >= maxLevel) {
                level = maxLevel;
                exp = 0;
                break;
            }
        }

        st.getGachaSkillLevels().put(skillId, level);
        st.getGachaSkillExp().put(skillId, exp);

        return new GachaProgress(level, exp, level > beforeLv);
    }

    public boolean grantGachaSkillReward(Player player, String skillId, int amount) {
        if (player == null || skillId == null || skillId.isBlank() || amount <= 0)
            return false;

        PlayerState st = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (st == null)
            return false;

        GachaSkillDefinition definition = gachaSkillRegistry.get(skillId);
        if (definition == null)
            return false;

        ensureAllGachaSkillEntries(st);

        int beforeLevel = st.getGachaSkillLevels().getOrDefault(skillId, 0);
        int beforeExp = st.getGachaSkillExp().getOrDefault(skillId, 0);
        GachaProgress progress = new GachaProgress(beforeLevel, beforeExp, false);

        for (int i = 0; i < amount; i++) {
            progress = gainGachaSkill(st, skillId);
        }

        plugin.getPlayerStateManager().getYmlManager().save(player, st);
        plugin.getPlayerStateManager().recalcAll(player);

        player.sendMessage(legacy(definition.grade().colorCode() + definition.name()
                + " §f획득 §7("
                + "Lv." + beforeLevel + " " + gachaExpText(definition, beforeLevel, beforeExp)
                + " §7→ §fLv." + progress.level() + " " + gachaExpText(definition, progress.level(), progress.exp())
                + "§7)"));
        return true;
    }

    public boolean grantMovementSkillSet(Player player) {
        boolean teleport = grantGachaSkillReward(player, "gacha.a.teleport", 1);
        boolean doubleJump = grantGachaSkillReward(player, "gacha.a.double_jump", 1);
        return teleport && doubleJump;
    }

    public boolean grantTripleJumpPackage(Player player) {
        int amount = 1 + doubleJumpExpNeededFromLevelOneToFive();
        return grantGachaSkillReward(player, "gacha.a.double_jump", amount);
    }

    public int doubleJumpExpNeededFromLevelOneToFive() {
        GachaSkillDefinition definition = gachaSkillRegistry.get("gacha.a.double_jump");
        if (definition == null)
            return 0;

        int exp = 0;
        for (int level = 1; level < 5; level++) {
            exp += gachaExpMax(definition, level);
        }
        return exp;
    }

    public void openSkillManageDialog(Player p) {
        UUID uuid = p.getUniqueId();
        SkillManageMainTab mainTab = lastMainTabs.getOrDefault(uuid, SkillManageMainTab.GACHA);
        GachaGrade gachaGrade = lastGachaGradeTabs.getOrDefault(uuid, GachaGrade.C);
        SkillTier activeTier = lastWeaponTierTabs.getOrDefault(uuid, SkillTier.FIRST);

        openSkillManageDialog(p, mainTab, gachaGrade, activeTier);
    }

    public Component buildProfileSkillBody(PlayerState st, String mainTabId, String subTabId) {
        if (st == null)
            return legacy("§8스킬 정보가 없습니다.");

        ensureAllGachaSkillEntries(st);
        ensureNormalSkillEntries(st);

        SkillManageMainTab mainTab = parseProfileSkillMainTab(mainTabId);
        GachaGrade gachaGrade = parseProfileGachaGrade(subTabId);
        SkillTier activeTier = parseProfileSkillTier(subTabId);

        Component out = Component.empty();

        if (mainTab == SkillManageMainTab.GACHA) {
            boolean first = true;
            for (GachaSkillDefinition definition : gachaSkillRegistry.getByGrade(gachaGrade)) {
                int lv = st.getGachaSkillLevels().getOrDefault(definition.id(), 0);
                int exp = st.getGachaSkillExp().getOrDefault(definition.id(), 0);
                boolean enabled = st.isGachaSkillEnabled(definition.id());

                String lineText = lv <= 0
                        ? definition.grade().colorCode() + definition.name() + " §7Lv.0 §8(미보유)"
                        : definition.grade().colorCode() + definition.name() + " §7Lv." + lv + " §8"
                                + gachaExpDisplay(definition, lv, exp)
                                + (enabled ? " §7[§a활성화§7]" : " §7[§c비활성화§7]");

                if (!first)
                    out = out.append(Component.newline()).append(Component.newline());
                out = out.append(legacy(lineText).hoverEvent(HoverEvent.showText(legacy(definition.tooltip(lv)))));
                first = false;
            }
            return out;
        }

        WeaponType activeWeapon = weaponTypeFromSkillManageTab(mainTab);
        if (activeWeapon == null)
            return out.append(legacy("§8스킬 정보가 없습니다."));

        boolean first = true;
        for (ActiveSkill skill : activeSkills.values()) {
            if (skill.weaponType() != activeWeapon || skill.tier() != activeTier)
                continue;

            int lv = st.getNormalSkillLevels().getOrDefault(skill.id(), 1);
            int exp = st.getNormalSkillExp().getOrDefault(skill.id(), 0);
            boolean locked = isActiveSkillLocked(st, skill);

            Component line = locked
                    ? legacy("§f§l" + skill.displayName() + " §c" + activeSkillLockLabel(st, skill))
                            .hoverEvent(HoverEvent.showText(legacy(buildActiveSkillLockedTooltip(skill))))
                    : legacy("§f§l" + skill.displayName() + " §7Lv." + lv + " "
                            + normalSkillExpText(skill, lv, exp)
                            + (skill.toggleSkill()
                                    ? (st.isNormalSkillEnabled(skill.id()) ? " §7[§a활성화§7]" : " §7[§c비활성화§7]")
                                    : ""))
                            .hoverEvent(HoverEvent.showText(legacy(buildActiveSkillTooltip(skill, lv))));

            if (!first)
                out = out.append(Component.newline()).append(Component.newline());
            out = out.append(line);
            first = false;
        }

        if (first)
            out = out.append(legacy("§8보유하거나 표시할 스킬이 없습니다."));
        return out;
    }

    private SkillManageMainTab parseProfileSkillMainTab(String id) {
        if (id == null)
            return SkillManageMainTab.GACHA;
        return switch (id.toLowerCase(Locale.ROOT)) {
            case "sword" -> SkillManageMainTab.SWORD;
            case "bow" -> SkillManageMainTab.BOW;
            case "wand" -> SkillManageMainTab.WAND;
            case "spear" -> SkillManageMainTab.SPEAR;
            case "mace" -> SkillManageMainTab.MACE;
            case "shield" -> SkillManageMainTab.SHIELD;
            default -> SkillManageMainTab.GACHA;
        };
    }

    private GachaGrade parseProfileGachaGrade(String id) {
        if (id == null)
            return GachaGrade.C;
        try {
            return GachaGrade.valueOf(id.toUpperCase(Locale.ROOT));
        } catch (Exception ignored) {
            return GachaGrade.C;
        }
    }

    private SkillTier parseProfileSkillTier(String id) {
        if ("third".equalsIgnoreCase(id) || "3".equals(id))
            return SkillTier.THIRD;
        if ("second".equalsIgnoreCase(id) || "2".equals(id))
            return SkillTier.SECOND;
        return SkillTier.FIRST;
    }

    private Component profileSkillMainTabText(String label, boolean selected) {
        return legacy("§7[ " + (selected ? "§a" : "§7") + label + " §7]");
    }

    private Component profileSkillSubTabText(String label, boolean selected) {
        return legacy("§7[ " + (selected ? "§e" : "§7") + label + " §7]");
    }

    private void openSkillManageDialog(Player p, SkillManageMainTab mainTab, GachaGrade gachaGrade,
            SkillTier activeTier) {
        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;

        ensureAllGachaSkillEntries(st);
        ensureNormalSkillEntries(st);
        final SkillTier currentActiveTier = activeTier != SkillTier.FIRST && !st.isSecondJobCompleted()
                ? SkillTier.FIRST
                : activeTier;
        rememberSkillManageTab(p.getUniqueId(), mainTab, gachaGrade, currentActiveTier);

        List<DialogBody> body = new ArrayList<>();

        Component topGacha = buildTopTab("§l뽑기 스킬", mainTab == SkillManageMainTab.GACHA, aud -> {
            if (aud instanceof Player pl)
                Bukkit.getScheduler().runTask(plugin,
                        () -> openSkillManageDialog(pl,
                                SkillManageMainTab.GACHA,
                                lastGachaGradeTabs.getOrDefault(pl.getUniqueId(), GachaGrade.C),
                                lastWeaponTierTabs.getOrDefault(pl.getUniqueId(), SkillTier.FIRST)));
        });

        Component topSword = buildTopTab("검 스킬", mainTab == SkillManageMainTab.SWORD, aud -> {
            if (aud instanceof Player pl)
                Bukkit.getScheduler().runTask(plugin,
                        () -> openSkillManageDialog(pl,
                                SkillManageMainTab.SWORD,
                                lastGachaGradeTabs.getOrDefault(pl.getUniqueId(), GachaGrade.C),
                                lastWeaponTierTabs.getOrDefault(pl.getUniqueId(), SkillTier.FIRST)));
        });

        Component topBow = buildTopTab("활/쇠뇌 스킬", mainTab == SkillManageMainTab.BOW, aud -> {
            if (aud instanceof Player pl)
                Bukkit.getScheduler().runTask(plugin,
                        () -> openSkillManageDialog(pl,
                                SkillManageMainTab.BOW,
                                lastGachaGradeTabs.getOrDefault(pl.getUniqueId(), GachaGrade.C),
                                lastWeaponTierTabs.getOrDefault(pl.getUniqueId(), SkillTier.FIRST)));
        });

        Component topWand = buildTopTab("완드 스킬", mainTab == SkillManageMainTab.WAND, aud -> {
            if (aud instanceof Player pl)
                Bukkit.getScheduler().runTask(plugin,
                        () -> openSkillManageDialog(pl,
                                SkillManageMainTab.WAND,
                                lastGachaGradeTabs.getOrDefault(pl.getUniqueId(), GachaGrade.C),
                                lastWeaponTierTabs.getOrDefault(pl.getUniqueId(), SkillTier.FIRST)));
        });
        Component topSpear = buildTopTab("창/삼지창 스킬", mainTab == SkillManageMainTab.SPEAR, aud -> {
            if (aud instanceof Player pl)
                Bukkit.getScheduler().runTask(plugin,
                        () -> openSkillManageDialog(pl, SkillManageMainTab.SPEAR,
                                lastGachaGradeTabs.getOrDefault(pl.getUniqueId(), GachaGrade.C),
                                lastWeaponTierTabs.getOrDefault(pl.getUniqueId(), SkillTier.FIRST)));
        });
        Component topMace = buildTopTab("철퇴 스킬", mainTab == SkillManageMainTab.MACE, aud -> {
            if (aud instanceof Player pl)
                Bukkit.getScheduler().runTask(plugin,
                        () -> openSkillManageDialog(pl, SkillManageMainTab.MACE,
                                lastGachaGradeTabs.getOrDefault(pl.getUniqueId(), GachaGrade.C),
                                lastWeaponTierTabs.getOrDefault(pl.getUniqueId(), SkillTier.FIRST)));
        });
        Component topShield = buildTopTab("방패 스킬", mainTab == SkillManageMainTab.SHIELD, aud -> {
            if (aud instanceof Player pl)
                Bukkit.getScheduler().runTask(plugin,
                        () -> openSkillManageDialog(pl, SkillManageMainTab.SHIELD,
                                lastGachaGradeTabs.getOrDefault(pl.getUniqueId(), GachaGrade.C),
                                lastWeaponTierTabs.getOrDefault(pl.getUniqueId(), SkillTier.FIRST)));
        });

        body.add(DialogBody.plainMessage(Component.empty()
                .append(topGacha)
                .append(Component.text("  "))
                .append(topSword)
                .append(Component.text("  "))
                .append(topBow)
                .append(Component.text("  "))
                .append(topWand)
                .append(Component.text("  "))
                .append(topSpear).append(Component.text("  "))
                .append(topMace).append(Component.text("  "))
                .append(topShield), 500));

        if (mainTab == SkillManageMainTab.GACHA) {
            Component cTab = buildSubTab("C급", gachaGrade == GachaGrade.C, aud -> {
                if (aud instanceof Player pl)
                    Bukkit.getScheduler().runTask(plugin,
                            () -> openSkillManageDialog(pl,
                                    SkillManageMainTab.GACHA,
                                    GachaGrade.C,
                                    lastWeaponTierTabs.getOrDefault(pl.getUniqueId(), SkillTier.FIRST)));
            });
            Component bTab = buildSubTab("B급", gachaGrade == GachaGrade.B, aud -> {
                if (aud instanceof Player pl)
                    Bukkit.getScheduler().runTask(plugin,
                            () -> openSkillManageDialog(pl,
                                    SkillManageMainTab.GACHA,
                                    GachaGrade.B,
                                    lastWeaponTierTabs.getOrDefault(pl.getUniqueId(), SkillTier.FIRST)));
            });
            Component aTab = buildSubTab("A급", gachaGrade == GachaGrade.A, aud -> {
                if (aud instanceof Player pl)
                    Bukkit.getScheduler().runTask(plugin,
                            () -> openSkillManageDialog(pl,
                                    SkillManageMainTab.GACHA,
                                    GachaGrade.A,
                                    lastWeaponTierTabs.getOrDefault(pl.getUniqueId(), SkillTier.FIRST)));
            });
            Component sTab = buildSubTab("S급", gachaGrade == GachaGrade.S, aud -> {
                if (aud instanceof Player pl)
                    Bukkit.getScheduler().runTask(plugin,
                            () -> openSkillManageDialog(pl,
                                    SkillManageMainTab.GACHA,
                                    GachaGrade.S,
                                    lastWeaponTierTabs.getOrDefault(pl.getUniqueId(), SkillTier.FIRST)));
            });

            body.add(DialogBody.plainMessage(Component.empty()
                    .append(cTab).append(Component.text(" "))
                    .append(bTab).append(Component.text(" "))
                    .append(aTab).append(Component.text(" "))
                    .append(sTab), 500));

            Component skillList = Component.empty();
            boolean firstSkillLine = true;

            for (GachaSkillDefinition definition : gachaSkillRegistry.getByGrade(gachaGrade)) {
                int lv = st.getGachaSkillLevels().getOrDefault(definition.id(), 0);
                int exp = st.getGachaSkillExp().getOrDefault(definition.id(), 0);

                String lineText = lv <= 0
                        ? definition.grade().colorCode() + definition.name() + " §7Lv.0 §8(미보유)"
                        : definition.grade().colorCode() + definition.name() + " §7Lv." + lv + " §8"
                                + gachaExpDisplay(definition, lv, exp);

                Component line = legacy(lineText)
                        .hoverEvent(HoverEvent.showText(legacy(definition.tooltip(lv))));
                Component toggle = buildGachaSkillToggle(definition, st.isGachaSkillEnabled(definition.id()), mainTab,
                        gachaGrade, currentActiveTier);

                if (!firstSkillLine) {
                    skillList = skillList.append(Component.text("\n\n"));
                }

                skillList = skillList.append(line).append(Component.text("  ")).append(toggle);
                firstSkillLine = false;
            }

            if (!firstSkillLine) {
                body.add(DialogBody.plainMessage(skillList, 500));
            }
        } else {
            WeaponType activeWeapon = weaponTypeFromSkillManageTab(mainTab);
            if (activeWeapon == null)
                return;

            Component firstTierTab = buildSubTab("1차", currentActiveTier == SkillTier.FIRST, aud -> {
                if (aud instanceof Player pl)
                    Bukkit.getScheduler().runTask(plugin,
                            () -> openSkillManageDialog(pl, mainTab, gachaGrade, SkillTier.FIRST));
            });
            Component secondTierTab = buildSubTab("2차", currentActiveTier == SkillTier.SECOND, aud -> {
                if (aud instanceof Player pl)
                    Bukkit.getScheduler().runTask(plugin,
                            () -> openSkillManageDialog(pl, mainTab, gachaGrade, SkillTier.SECOND));
            });
            Component thirdTierTab = buildSubTab("3차", currentActiveTier == SkillTier.THIRD, aud -> {
                if (aud instanceof Player pl)
                    Bukkit.getScheduler().runTask(plugin,
                            () -> openSkillManageDialog(pl, mainTab, gachaGrade, SkillTier.THIRD));
            });
            boolean hasThirdTierSkill = hasActiveSkillTier(activeWeapon, SkillTier.THIRD);

            Component tierTabs = Component.empty().append(firstTierTab);
            if (st.isSecondJobCompleted()) {
                tierTabs = tierTabs.append(Component.text(" ")).append(secondTierTab);
                if (hasThirdTierSkill) {
                    tierTabs = tierTabs.append(Component.text(" ")).append(thirdTierTab);
                }
            }

            body.add(DialogBody.plainMessage(tierTabs, 500));

            Component skillList = Component.empty();
            boolean firstSkillLine = true;

            for (ActiveSkill skill : activeSkills.values()) {
                if (skill.tier() != currentActiveTier)
                    continue;
                if (skill.weaponType() != activeWeapon)
                    continue;

                int lv = st.getNormalSkillLevels().getOrDefault(skill.id(), 1);
                int exp = st.getNormalSkillExp().getOrDefault(skill.id(), 0);

                boolean levelLocked = isActiveSkillLocked(st, skill);

                Component line;

                if (levelLocked) {
                    line = Component.empty()
                            .append(Component.text(skill.displayName(), NamedTextColor.WHITE)
                                    .decorate(TextDecoration.BOLD))
                            .append(Component.text(" "))
                            .append(Component
                                    .text(activeSkillLockLabel(st, skill), NamedTextColor.RED)
                                    .decoration(TextDecoration.BOLD, false))
                            .hoverEvent(HoverEvent.showText(legacy(buildActiveSkillLockedTooltip(skill))))
                            .clickEvent(ClickEvent.callback(aud -> {
                                if (aud instanceof Player pl) {
                                    pl.sendMessage("§c스킬 레벨제한으로 인해 사용할 수 없습니다.");
                                }
                            }));
                } else {
                    line = Component.empty()
                            .append(Component.text(skill.displayName(), NamedTextColor.WHITE)
                                    .decorate(TextDecoration.BOLD))
                            .append(Component.text(" §7Lv." + lv + " " + normalSkillExpText(skill, lv, exp)))
                            .hoverEvent(HoverEvent.showText(legacy(buildActiveSkillTooltip(skill, lv))))
                            .clickEvent(ClickEvent.callback(aud -> {
                                if (aud instanceof Player pl) {
                                    openActiveSkillDetail(pl, skill, mainTab, currentActiveTier);
                                }
                            }));
                }

                if (!firstSkillLine) {
                    skillList = skillList.append(Component.text("\n\n"));
                }

                skillList = skillList.append(line);
                if (!levelLocked && skill.toggleSkill()) {
                    skillList = skillList.append(Component.text("  "))
                            .append(buildNormalSkillToggleText(skill, st.isNormalSkillEnabled(skill.id()), mainTab,
                                    gachaGrade, currentActiveTier));
                }
                firstSkillLine = false;
            }

            if (!firstSkillLine) {
                body.add(DialogBody.plainMessage(skillList, 500));
            }
        }

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(ActionButton.builder(Component.text(" ", NamedTextColor.DARK_GRAY)).action(null).width(1).build());

        Dialog d = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("스킬 관리", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false).afterAction(DialogBase.DialogAfterAction.NONE).body(body).build())
                .type(DialogType.multiAction(buttons, null, 2)));
        p.showDialog(d);
    }

    private Component buildGachaSkillToggle(
            GachaSkillDefinition definition,
            boolean enabled,
            SkillManageMainTab mainTab,
            GachaGrade gachaGrade,
            SkillTier activeTier) {
        String label = enabled ? "[활성화 상태]" : "[비활성화 상태]";
        NamedTextColor color = enabled ? NamedTextColor.GREEN : NamedTextColor.RED;
        return Component.text(label, color)
                .hoverEvent(HoverEvent.showText(Component.text("클릭해서 적용 여부를 전환합니다.", NamedTextColor.GRAY)))
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        PlayerState current = plugin.getPlayerStateManager().getState(pl.getUniqueId());
                        if (current == null)
                            return;
                        ensureAllGachaSkillEntries(current);
                        boolean nowEnabled = current.isGachaSkillEnabled(definition.id());
                        current.getGachaSkillEnabled().put(definition.id(), !nowEnabled);
                        plugin.getPlayerStateManager().recalcAll(pl);
                        openSkillManageDialog(pl, mainTab, gachaGrade, activeTier);
                    });
                }));
    }

    private String buildActiveSkillLockedTooltip(ActiveSkill skill) {
        StringBuilder sb = new StringBuilder();
        sb.append("§c").append(skill.displayName()).append("\n");
        sb.append("§c스킬 레벨제한으로 인해 사용할 수 없습니다.").append("\n");
        sb.append("§7스킬 레벨 제한: §cLv.").append(skill.requiredPlayerLevel());
        if (!skill.requiredNormalSkillLevels().isEmpty()) {
            sb.append("\n§7선행 스킬:");
            for (var entry : skill.requiredNormalSkillLevels().entrySet()) {
                ActiveSkill required = activeSkills.get(entry.getKey());
                String name = required != null ? required.displayName() : entry.getKey();
                sb.append("\n§8- §f").append(name).append(" §7Lv.").append(entry.getValue()).append(" 이상");
            }
        }
        return sb.toString();
    }

    private boolean isActiveSkillLocked(PlayerState st, ActiveSkill skill) {
        if (st == null || skill == null)
            return true;
        if (skill.tier() != SkillTier.FIRST && !st.isSecondJobCompleted())
            return true;
        if (skill.tier() == SkillTier.THIRD && !st.isThirdJobCompleted())
            return true;
        if (st.getLevel() < skill.requiredPlayerLevel())
            return true;
        for (var entry : skill.requiredNormalSkillLevels().entrySet()) {
            if (st.getNormalSkillLevels().getOrDefault(entry.getKey(), 1) < entry.getValue()) {
                return true;
            }
        }
        return false;
    }

    private String activeSkillLockLabel(PlayerState st, ActiveSkill skill) {
        if (st == null || skill == null)
            return "스킬 조건 미달";
        if (skill.tier() != SkillTier.FIRST && !st.isSecondJobCompleted()) {
            return skill.tier().displayName() + " 전직 필요";
        }
        if (skill.tier() == SkillTier.THIRD && !st.isThirdJobCompleted()) {
            return "3차 전직 필요";
        }
        if (st.getLevel() < skill.requiredPlayerLevel()) {
            return "스킬 레벨 제한[Lv." + skill.requiredPlayerLevel() + "]";
        }
        for (var entry : skill.requiredNormalSkillLevels().entrySet()) {
            int current = st.getNormalSkillLevels().getOrDefault(entry.getKey(), 1);
            if (current < entry.getValue()) {
                ActiveSkill required = activeSkills.get(entry.getKey());
                String name = required != null ? required.displayName() : entry.getKey();
                return "선행 스킬 필요[" + name + " Lv." + entry.getValue() + "]";
            }
        }
        return "스킬 조건 미달";
    }

    private Component buildNormalSkillToggleText(
            ActiveSkill skill,
            boolean enabled,
            SkillManageMainTab mainTab,
            GachaGrade gachaGrade,
            SkillTier activeTier) {
        String label = enabled ? "[활성화 상태]" : "[비활성화 상태]";
        NamedTextColor color = enabled ? NamedTextColor.GREEN : NamedTextColor.RED;
        return Component.text(label, color)
                .hoverEvent(HoverEvent.showText(Component.text("클릭해서 온오프 상태를 전환합니다.", NamedTextColor.GRAY)))
                .clickEvent(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        toggleNormalSkill(pl, skill, mainTab, gachaGrade, activeTier, true);
                    });
                }));
    }

    private void toggleNormalSkill(Player player, ActiveSkill skill, SkillManageMainTab mainTab, GachaGrade gachaGrade,
            SkillTier activeTier, boolean returnToList) {
        if (player == null || skill == null || !skill.toggleSkill())
            return;

        PlayerState st = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (st == null)
            return;

        ensureNormalSkillEntries(st);

        boolean enabled = st.isNormalSkillEnabled(skill.id());
        if (!enabled) {
            if (isActiveSkillLocked(st, skill)) {
                player.sendMessage("§c스킬 조건을 만족하지 못해 활성화할 수 없습니다.");
                return;
            }

            for (String incompatibleId : skill.incompatibleToggleSkillIds()) {
                if (!st.isNormalSkillEnabled(incompatibleId))
                    continue;

                ActiveSkill other = activeSkills.get(incompatibleId);
                if (other == null)
                    continue;

                player.sendMessage("§c" + weaponTypeName(other.weaponType()) + " 스킬의 §7[§f"
                        + other.tier().displayName() + "§7] §f" + other.displayName()
                        + " §c스킬을 비활성화 해주고 다시 활성화 해주세요.");
                return;
            }
        }

        st.getNormalSkillEnabled().put(skill.id(), !enabled);
        plugin.getPlayerStateManager().getYmlManager().save(player, st);
        player.sendMessage((enabled ? "§c비활성화: " : "§a활성화: ") + skill.displayName());

        if (GhostSpearSkill.ID.equals(skill.id())) {
            ghostSpearManager.syncPlayer(player);
        }

        if (returnToList) {
            openSkillManageDialog(player, mainTab, gachaGrade, activeTier);
        } else {
            openActiveSkillDetail(player, skill, mainTab, activeTier);
        }
    }

    private void rememberSkillManageTab(UUID uuid, SkillManageMainTab mainTab, GachaGrade gachaGrade,
            SkillTier activeTier) {
        lastMainTabs.put(uuid, mainTab);
        lastGachaGradeTabs.put(uuid, gachaGrade);

        if (mainTab != SkillManageMainTab.GACHA) {
            lastWeaponTierTabs.put(uuid, activeTier);
        }
    }

    private WeaponType weaponTypeFromSkillManageTab(SkillManageMainTab tab) {
        return switch (tab) {
            case SWORD -> WeaponType.SWORD;
            case BOW -> WeaponType.BOW;
            case WAND -> WeaponType.WAND;
            case SPEAR -> WeaponType.SPEAR;
            case MACE -> WeaponType.MACE;
            case SHIELD -> WeaponType.SHIELD;
            case GACHA -> null;
        };
    }

    private boolean hasActiveSkillTier(WeaponType weaponType, SkillTier tier) {
        if (weaponType == null || tier == null)
            return false;
        for (ActiveSkill skill : activeSkills.values()) {
            if (skill.weaponType() == weaponType && skill.tier() == tier) {
                return true;
            }
        }
        return false;
    }

    private Component buildTopTab(String text, boolean selected, java.util.function.Consumer<Player> onClick) {
        Component component = selected
                ? Component.text("§7§l[§9§l" + text + "§7§l]")
                : Component.text("§8§l[" + text + "]");

        return component.clickEvent(ClickEvent.callback(aud -> {
            if (!(aud instanceof Player player))
                return;
            onClick.accept(player);
        }));
    }

    private Component buildSubTab(String text, boolean selected, java.util.function.Consumer<Player> onClick) {
        Component component = selected
                ? Component.text("§7§l[§f§l" + text + "§7§l]")
                : Component.text("§8§l[" + text + "]");

        return component.clickEvent(ClickEvent.callback(aud -> {
            if (!(aud instanceof Player player))
                return;
            onClick.accept(player);
        }));
    }

    private boolean isNormalSkillMaxLevel(ActiveSkill skill, int level) {
        return skill != null && level >= skill.maxLevel();
    }

    private String normalSkillExpText(ActiveSkill skill, int level, int exp) {
        if (isNormalSkillMaxLevel(skill, level)) {
            return "§6§l[MAX]";
        }

        return "§8Exp(" + exp + "/" + normalSkillRequiredExp(level) + ")";
    }

    private String normalSkillExpPlainText(ActiveSkill skill, int level, int exp) {
        if (isNormalSkillMaxLevel(skill, level)) {
            return "§6§l[MAX]";
        }

        return "§f" + exp + "/" + normalSkillRequiredExp(level);
    }

    private void openActiveSkillDetail(Player p, ActiveSkill skill, SkillManageMainTab returnMainTab,
            SkillTier returnTier) {
        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;

        int lv = st.getNormalSkillLevels().getOrDefault(skill.id(), 1);
        int exp = st.getNormalSkillExp().getOrDefault(skill.id(), 0);

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text("§7§l『 §f§l" + skill.displayName() + " §7§l』"), 500));
        body.add(DialogBody.plainMessage(Component.text(
                "§7티어: §f" + skill.tier().displayName() + "  §7무기: §f" + weaponTypeName(skill.weaponType()) + "\n" +
                        "\n§7레벨: §f" + lv + "  §7경험치: " + normalSkillExpPlainText(skill, lv, exp)),
                500));
        body.add(DialogBody.plainMessage(legacy("§9" + skill.description(lv)), 500));

        List<ActionButton> btns = new ArrayList<>();

        if (skill.toggleSkill()) {
            boolean enabled = st.isNormalSkillEnabled(skill.id());
            body.add(DialogBody.plainMessage(legacy("§7현재 상태: " + (enabled ? "§a§l활성화" : "§c§l비활성화")), 500));
            btns.add(ActionButton.builder(legacy(enabled ? "§c§l비활성화하기" : "§a§l활성화하기"))
                    .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                        if (aud instanceof Player pl) {
                            toggleNormalSkill(pl, skill, returnMainTab,
                                    lastGachaGradeTabs.getOrDefault(pl.getUniqueId(), GachaGrade.C),
                                    returnTier, false);
                        }
                    })))
                    .width(160)
                    .build());
        } else {
            addShortcutButtonRow(
                    btns,
                    p,
                    st,
                    skill,
                    returnMainTab,
                    returnTier,
                    SkillShortcutSlot.LEFT_CLICK,
                    SkillShortcutSlot.RIGHT_CLICK);

            addShortcutButtonRow(
                    btns,
                    p,
                    st,
                    skill,
                    returnMainTab,
                    returnTier,
                    SkillShortcutSlot.SHIFT_LEFT_CLICK,
                    SkillShortcutSlot.SHIFT_RIGHT_CLICK);

            addShortcutButtonRow(
                    btns,
                    p,
                    st,
                    skill,
                    returnMainTab,
                    returnTier,
                    SkillShortcutSlot.DROP_KEY,
                    SkillShortcutSlot.SWAP_HAND_KEY);
        }

        btns.add(ActionButton.builder(Component.text("이전", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl) {
                        openSkillManageDialog(pl,
                                returnMainTab,
                                lastGachaGradeTabs.getOrDefault(pl.getUniqueId(), GachaGrade.C),
                                returnTier);
                    }
                }))).width(120).build());

        Dialog d = Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("스킬 상세", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false).afterAction(DialogBase.DialogAfterAction.NONE).body(body).build())
                .type(DialogType.multiAction(btns, null, 2)));
        p.showDialog(d);
    }

    public void openSkillManageDialog(Player p, WeaponType weaponType) {
        if (p == null || weaponType == null)
            return;

        SkillManageMainTab mainTab = switch (weaponType) {
            case SWORD -> SkillManageMainTab.SWORD;
            case BOW -> SkillManageMainTab.BOW;
            case WAND -> SkillManageMainTab.WAND;
            case SPEAR -> SkillManageMainTab.SPEAR;
            case MACE -> SkillManageMainTab.MACE;
            case SHIELD -> SkillManageMainTab.SHIELD;
            case PICKAXE -> SkillManageMainTab.SWORD;
        };

        UUID uuid = p.getUniqueId();
        GachaGrade gachaGrade = lastGachaGradeTabs.getOrDefault(uuid, GachaGrade.C);
        SkillTier activeTier = lastWeaponTierTabs.getOrDefault(uuid, SkillTier.FIRST);

        openSkillManageDialog(p, mainTab, gachaGrade, activeTier);
    }

    private void unequipShortcut(Player p, ActiveSkill skill, SkillShortcutSlot slot, SkillManageMainTab returnMainTab,
            SkillTier returnTier) {
        long rem = getGlobalSlotRemain(p.getUniqueId(), slot, System.currentTimeMillis());
        if (rem > 0) {
            p.sendMessage("§c해당 단축키 슬롯이 쿨타임 중이라 해제할 수 없습니다. (§f" + formatSec(rem) + "§c)");
            return;
        }

        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;

        String targetKey = slot.key(skill.weaponType());
        String currentAssigned = st.getSkillShortcuts().get(targetKey);

        if (!skill.id().equals(currentAssigned)) {
            openActiveSkillDetail(p, skill, returnMainTab, returnTier);
            return;
        }

        st.getSkillShortcuts().remove(targetKey);

        p.sendMessage("§e등록 해제: " + skill.displayName() + " -> " + slotDisplayName(p, slot));
        plugin.getPlayerStateManager().getScoreboardManager().updateCooldownRows(p);

        openActiveSkillDetail(p, skill, returnMainTab, returnTier);
    }

    private void addShortcutButtonRow(List<ActionButton> btns,
            Player p,
            PlayerState st,
            ActiveSkill skill,
            SkillManageMainTab returnMainTab,
            SkillTier returnTier,
            SkillShortcutSlot leftSlot,
            SkillShortcutSlot rightSlot) {

        boolean leftAllowed = isSlotAllowedForWeapon(skill.weaponType(), leftSlot);
        boolean rightAllowed = isSlotAllowedForWeapon(skill.weaponType(), rightSlot);

        if (leftAllowed) {
            btns.add(buildShortcutButton(p, st, skill, leftSlot, returnMainTab, returnTier));
        } else {
            btns.add(blankButton(1));
        }

        if (rightAllowed) {
            btns.add(buildShortcutButton(p, st, skill, rightSlot, returnMainTab, returnTier));
        } else {
            btns.add(blankButton(1));
        }
    }

    private ActionButton buildShortcutButton(Player p,
            PlayerState st,
            ActiveSkill skill,
            SkillShortcutSlot slot,
            SkillManageMainTab returnMainTab,
            SkillTier returnTier) {
        String key = slot.key(skill.weaponType());
        String assignedSkillId = st.getSkillShortcuts().get(key);
        boolean assigned = assignedSkillId != null && !assignedSkillId.isBlank();
        boolean sameSkillAssigned = skill.id().equals(assignedSkillId);

        String assignedName = "없음";
        if (assigned) {
            ActiveSkill assignedSkill = activeSkills.get(assignedSkillId);
            assignedName = assignedSkill != null ? assignedSkill.displayName() : assignedSkillId;
        }

        String buttonText = slotDisplayName(p, slot);
        if (sameSkillAssigned) {
            buttonText = "§9§l" + buttonText + " [등록됨]";
        }

        Component slotName = Component.text(
                buttonText,
                sameSkillAssigned ? NamedTextColor.GREEN : (assigned ? NamedTextColor.GREEN : NamedTextColor.GRAY));

        Component tooltip = Component.text(
                "현재 등록: " + assignedName,
                sameSkillAssigned ? NamedTextColor.GREEN : (assigned ? NamedTextColor.GREEN : NamedTextColor.GRAY));

        return ActionButton.builder(slotName)
                .tooltip(tooltip)
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;

                    PlayerState currentState = plugin.getPlayerStateManager().getState(pl.getUniqueId());
                    if (currentState == null)
                        return;

                    String currentAssigned = currentState.getSkillShortcuts().get(slot.key(skill.weaponType()));

                    if (skill.id().equals(currentAssigned)) {
                        unequipShortcut(pl, skill, slot, returnMainTab, returnTier);
                        return;
                    }

                    equipShortcut(pl, skill, slot, returnMainTab, returnTier);
                })))
                .width(120)
                .build();
    }

    private ActionButton blankButton(int width) {
        return ActionButton.builder(Component.text(" ", NamedTextColor.DARK_GRAY))
                .action(null)
                .width(width)
                .build();
    }

    private void equipShortcut(Player p, ActiveSkill skill, SkillShortcutSlot slot, SkillManageMainTab returnMainTab,
            SkillTier returnTier) {
        if (SweepThrustSkill.ID.equals(skill.id())) {
            PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
            if (st != null) {
                ensureNormalSkillEntries(st);
                st.getNormalSkillEnabled().put(SweepThrustSkill.ID, true);
                st.getSkillShortcuts().entrySet()
                        .removeIf(entry -> SweepThrustSkill.ID.equals(entry.getValue()));
                clearSweepThrustComboWindows(p.getUniqueId());
                p.sendMessage("§a돌격 찌르기는 단축키 대신 활성화 상태로 전환되었습니다.");
                plugin.getPlayerStateManager().getScoreboardManager().updateCooldownRows(p);
            }
            openActiveSkillDetail(p, skill, returnMainTab, returnTier);
            return;
        }

        long rem = getGlobalSlotRemain(p.getUniqueId(), slot, System.currentTimeMillis());
        if (rem > 0) {
            p.sendMessage("§c해당 단축키 슬롯이 쿨타임 중이라 변경할 수 없습니다. (§f" + formatSec(rem) + "§c)");
            return;
        }

        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;

        String targetKey = slot.key(skill.weaponType());
        String currentAssigned = st.getSkillShortcuts().get(targetKey);

        // 이미 같은 스킬이 등록되어 있으면 아무 일도 안 함
        if (skill.id().equals(currentAssigned)) {
            return;
        }

        for (WeaponType wt : WeaponType.values()) {
            for (SkillShortcutSlot s : SkillShortcutSlot.values()) {
                String key = s.key(wt);
                if (skill.id().equals(st.getSkillShortcuts().get(key))) {
                    st.getSkillShortcuts().remove(key);
                }
            }
        }

        st.getSkillShortcuts().put(targetKey, skill.id());
        p.sendMessage("§a등록 완료: " + skill.displayName() + " -> " + slotDisplayName(p, slot));
        plugin.getPlayerStateManager().getScoreboardManager().updateCooldownRows(p);
        openActiveSkillDetail(p, skill, returnMainTab, returnTier);
    }

    public void applyPassiveBonuses(Player p) {
        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;

        ensureAllGachaSkillEntries(st);

        for (var e : st.getGachaSkillLevels().entrySet()) {
            String id = e.getKey();
            int lv = e.getValue();

            if (lv <= 0)
                continue;
            if (!st.isGachaSkillEnabled(id))
                continue;

            switch (id) {
                case "gacha.c.strong_body" -> {
                    st.setMaxHealth(st.getMaxHealth() + GachaSkillEffects.strongBodyHealth(lv));
                    st.setHpRegen(st.getHpRegen() + GachaSkillEffects.strongBodyHpRegen(lv));
                    st.setDefense(st.getDefense() + GachaSkillEffects.strongBodyDefense(lv));
                }

                case "gacha.c.accuracy" ->
                    st.setAccuracy(st.getAccuracy() + calcAccuracyTraining(lv));

                case "gacha.c.evasion" ->
                    st.setEvasion(st.getEvasion() + calcEvasionTraining(lv));

                case "gacha.c.attackPercent" ->
                    st.setAttackPercent(st.getAttackPercent() + calcAttackPercentTraining(lv));

                case "gacha.c.moveSpeed" ->
                    st.setMoveSpeed(st.getMoveSpeed() + calcMoveSpeedTraining(lv));

                case "gacha.c.attackSpeed" ->
                    st.setAttackSpeed(st.getAttackSpeed() + calcAttackSpeedTraining(lv));

                case "gacha.b.mana_resonance" -> {
                    st.setMaxMana(st.getMaxMana() + GachaSkillEffects.manaResonanceMaxMana(lv));
                    st.setManaRegen(st.getManaRegen() + GachaSkillEffects.manaResonanceManaRegen(lv));
                    st.setSkillAttackDamage(
                            st.getSkillAttackDamage() + GachaSkillEffects.manaResonanceSkillDamage(st.getMaxMana()));
                }

                case "gacha.b.sword_mastery",
                        "gacha.b.bow_mastery",
                        "gacha.b.wand_mastery",
                        "gacha.b.spear_mastery",
                        "gacha.b.shield_mastery",
                        "gacha.b.mace_mastery" ->
                    applyHeldWeaponMasteryDamage(st, p, id, lv);

                case "gacha.a.attack" ->
                    st.setAttack(st.getAttack() + calcAttackTraining(lv, st.getLevel()));

                case "gacha.a.crit" ->
                    applyCritTraining(st, lv);

                case "gacha.a.Damage" ->
                    applyDamageTraining(st, lv);

                case "gacha.a.extraOre" ->
                    applyExtraOreTraining(st, lv);

                case "gacha.a.exp" ->
                    st.setExpGain(st.getExpGain() + calcExpTraining(lv, st.getLevel()));
            }
        }
    }

    private double calcHpTraining(int lv) {
        return 10 + (lv - 1) * 2;
    }

    private double calcHpRegenTraining(int lv) {
        return 2 + (lv - 1) * 2;
    }

    private double calcMpTraining(int lv) {
        return 4 + (lv - 1) * 2;
    }

    private double calcMpRegenTraining(int lv) {
        return 2 + (lv - 1) * 0.5;
    }

    private double calcDefenseTraining(int lv) {
        return 1 + (lv - 1) * 0.2;
    }

    private double calcAccuracyTraining(int lv) {
        return 1 + (lv - 1);
    }

    private double calcEvasionTraining(int lv) {
        return 1 + (lv - 1);
    }

    private double calcAttackPercentTraining(int lv) {
        return 10 + (lv - 1) * 5;
    }

    private double calcMoveSpeedTraining(int lv) {
        return 1 + (lv - 1);
    }

    private double calcAttackSpeedTraining(int lv) {
        return 1 + (lv - 1);
    }

    private double calcAttackTraining(int lv, int playerLevel) {
        double flatAttack = 10 + (lv - 1) * 15;
        double attackPerLevel = 0.6 + (lv - 1) * 0.2;
        return flatAttack + (Math.max(1, playerLevel) * attackPerLevel);
    }

    private double calcExpTraining(int lv, int playerLevel) {
        double flatAttack = 10 + (lv - 1) * 5;
        double attackPerLevel = 0.2 + (lv - 1) * 0.1;
        return flatAttack + (Math.max(1, playerLevel) * attackPerLevel);
    }

    private void applyCritTraining(PlayerState st, int lv) {
        double critChanceAdd = 10 + (lv - 1) * 3;
        double critDamageAdd = 10 + (lv - 1) * 5;

        double beforeCritChance = st.getCritChance();
        double afterCritChance = beforeCritChance + critChanceAdd;

        double overflowCritChance = Math.max(0.0, afterCritChance - 100.0);
        double bonusPerFivePercent = 1 + (lv - 1);
        double overflowCritDamageAdd = Math.floor(overflowCritChance / 5.0) * bonusPerFivePercent;

        st.setCritChance(afterCritChance);
        st.setCritDamage(st.getCritDamage() + critDamageAdd + overflowCritDamageAdd);
    }

    private void applyDamageTraining(PlayerState st, int lv) {
        double minDamageAdd = 10 + (lv - 1) * 6;
        double maxDamageAdd = 10 + (lv - 1) * 5;

        double finalMinDamage = st.getMinDamage() + minDamageAdd;
        double finalMaxDamage = st.getMaxDamage() + maxDamageAdd;

        double overflowMinDamage = Math.max(0.0, finalMinDamage - finalMaxDamage);
        double attackBonusPerOverflow = 1 + (lv - 1) * 0.1;
        double attackAdd = overflowMinDamage * attackBonusPerOverflow;

        st.setMinDamage(finalMinDamage);
        st.setMaxDamage(finalMaxDamage);

        if (attackAdd > 0.0) {
            st.setAttack(st.getAttack() + attackAdd);
        }
    }

    private void applyExtraOreTraining(PlayerState st, int lv) {
        double chanceAdd = GachaSkillEffects.extraOreChance(lv);
        double amountAdd = GachaSkillEffects.extraOreAmount(lv);

        double finalChance = st.getExtraOreChance() + chanceAdd;

        double overflowChance = Math.max(0.0, finalChance - 100.0);
        double bonusAmountPerFivePercent = GachaSkillEffects.extraOreOverflowAmountPerFivePercent(lv);
        double overflowAmountAdd = Math.floor(overflowChance / 5.0) * bonusAmountPerFivePercent;

        st.setExtraOreChance(finalChance);
        st.setExtraOreAmountRange(st.getExtraOreAmountRange() + amountAdd + overflowAmountAdd);
    }

    private void applyHeldWeaponMasteryDamage(PlayerState st, Player p, String skillId, int level) {
        WeaponType heldType = WeaponType.fromItem(p.getInventory().getItemInMainHand());
        if (heldType == null || heldType != weaponMasteryType(skillId))
            return;

        double percent = GachaSkillEffects.weaponMasteryDamagePercent(level) / 100.0;
        st.setMinDamage(st.getMinDamage() * (1.0 + percent));
        st.setMaxDamage(st.getMaxDamage() * (1.0 + percent));
    }

    private WeaponType weaponMasteryType(String skillId) {
        return switch (skillId) {
            case "gacha.b.sword_mastery" -> WeaponType.SWORD;
            case "gacha.b.bow_mastery" -> WeaponType.BOW;
            case "gacha.b.wand_mastery" -> WeaponType.WAND;
            case "gacha.b.spear_mastery" -> WeaponType.SPEAR;
            case "gacha.b.shield_mastery" -> WeaponType.SHIELD;
            case "gacha.b.mace_mastery" -> WeaponType.MACE;
            default -> null;
        };
    }

    public double weaponMasteryBonus(Player p, WeaponType type) {
        return 1.0;
    }

    // 0 = 준비 상태
    // 1 = 땅에서 점프키 누른 상태
    // 2 = 점프키를 뗐고, 공중 더블점프 입력 대기 상태
    // 3 = 더블점프 이미 사용한 상태
    public final Map<UUID, Integer> doubleJumpInputState = new ConcurrentHashMap<>();

    @EventHandler(ignoreCancelled = true)
    public void onMoveResetAirJump(PlayerMoveEvent e) {
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR)
            return;
        if (plugin.getPetSystemManager() != null
                && plugin.getPetSystemManager().isPetRiding(p.getUniqueId()))
            return;

        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;

        boolean hasDoubleJump = st.getGachaSkillLevels().getOrDefault("gacha.a.double_jump", 0) > 0
                && st.isGachaSkillEnabled("gacha.a.double_jump");
        if (!hasDoubleJump)
            return;

        if (p.isOnGround()) {
            UUID uuid = p.getUniqueId();

            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline())
                    return;
                if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR)
                    return;

                PlayerState currentState = plugin.getPlayerStateManager().getState(uuid);
                if (currentState == null)
                    return;

                boolean stillHasDoubleJump = currentState.getGachaSkillLevels()
                        .getOrDefault("gacha.a.double_jump", 0) > 0
                        && currentState.isGachaSkillEnabled("gacha.a.double_jump");
                if (!stillHasDoubleJump)
                    return;

                if (!p.isOnGround())
                    return;

                boolean holdingJump = p.getCurrentInput().isJump();
                doubleJumpInputState.put(uuid, holdingJump ? 1 : 0);
            }, 1L);
        } else {
            UUID uuid = p.getUniqueId();

            if (doubleJumpInputState.getOrDefault(uuid, 0) == 0
                    && !p.getCurrentInput().isJump()
                    && p.getVelocity().getY() < -0.08) {
                doubleJumpInputState.put(uuid, 2);
            }
        }
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onJumpSkill(PlayerInputEvent e) {
        Player p = e.getPlayer();

        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        if (plugin.getPetSystemManager() != null
                && plugin.getPetSystemManager().isPetRiding(p.getUniqueId())) {
            return;
        }

        UUID uuid = p.getUniqueId();

        int state = doubleJumpInputState.getOrDefault(uuid, 0);
        boolean nowJump = e.getInput().isJump();

        // 점프키를 뗀 순간
        if (!nowJump) {
            // 첫 점프키를 뗐으면 더블점프 대기
            if (state == 1) {
                doubleJumpInputState.put(uuid, 2);
            }
            // 더블점프 후 점프키를 뗐으면 트리플점프 대기
            else if (state == 3) {
                doubleJumpInputState.put(uuid, 4);
            }
            return;
        }

        PlayerState st = plugin.getPlayerStateManager().getState(uuid);
        if (st == null)
            return;

        int jumpLv = Math.min(10, st.getGachaSkillLevels().getOrDefault("gacha.a.double_jump", 0));
        if (jumpLv <= 0)
            return;
        if (!st.isGachaSkillEnabled("gacha.a.double_jump"))
            return;

        // 땅에서는 첫 점프로 기록만 함
        if (p.isOnGround()) {
            if (state == 0 || state == 5) {
                doubleJumpInputState.put(uuid, 1);
            }
            return;
        }

        // 더블점프 발동
        if (state == 2) {
            useAirJump(p, st, uuid, jumpLv, 3);
            return;
        }

        // 트리플점프 발동: 더블점프 레벨 5 이상만 가능
        if (state == 4) {
            if (jumpLv < 5)
                return;

            useAirJump(p, st, uuid, jumpLv, 5);
        }
    }

    private void useAirJump(Player p, PlayerState st, UUID uuid, int jumpLv, int nextState) {
        if (plugin.getPartyQuestManager() != null && plugin.getPartyQuestManager().isRestrictedEscapeSkill(p)) {
            p.sendActionBar(Component.text("파티퀘스트 중에는 더블점프를 사용할 수 없습니다.", NamedTextColor.RED));
            return;
        }
        ItemStack chestplate = p.getInventory().getChestplate();
        if (chestplate != null && chestplate.getType() == Material.ELYTRA)
            return;

        double mana = Math.max(0.0, 10 - (jumpLv - 1));
        if (st.getCurrentMana() < mana)
            return;

        doubleJumpInputState.put(uuid, nextState);

        st.setCurrentMana(st.getCurrentMana() - mana);
        plugin.getPlayerStateManager().sendStatusActionBarMpDelta(p, "§b§l-" + (int) Math.round(mana));
        plugin.getPlayerStateManager().triggerManaRegenBlockEffect(p);

        double moveSpeed = Math.max(100.0, Math.min(200.0, st.getMoveSpeed()));
        double moveSpeedScale = 1.0 + ((moveSpeed - 100.0) / 2.0) / 100.0;
        Vector look = p.getLocation()
                .getDirection()
                .normalize()
                .multiply((0.3 + (jumpLv * 0.04)) * moveSpeedScale);

        Vector straightUp = new Vector(0, 0.1 + (jumpLv * 0.01), 0);

        p.setVelocity(p.getVelocity().add(look).add(straightUp));

        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_BREEZE_JUMP, 0.8f, 1.2f);
        p.getWorld().spawnParticle(
                Particle.CLOUD,
                p.getLocation().add(0, 0.1, 0),
                18,
                0.18,
                0.08,
                0.18,
                0.01);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSneakJumpTeleport(PlayerStatisticIncrementEvent e) {
        if (e.getStatistic() != Statistic.JUMP)
            return;

        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE || p.getGameMode() == GameMode.SPECTATOR)
            return;

        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;

        if (!p.isSneaking())
            return;
        int teleLv = Math.min(10, st.getGachaSkillLevels().getOrDefault("gacha.a.teleport", 0));
        if (teleLv <= 0)
            return;
        if (!st.isGachaSkillEnabled("gacha.a.teleport"))
            return;
        if (plugin.getPartyQuestManager() != null && plugin.getPartyQuestManager().isRestrictedEscapeSkill(p)) {
            p.sendActionBar(Component.text("파티퀘스트 중에는 텔레포트를 사용할 수 없습니다.", NamedTextColor.RED));
            return;
        }
        tryTeleportByMoveDirection(p, st, teleLv);
    }

    private void tryTeleportByMoveDirection(Player p, PlayerState st, int lv) {
        if (!tryUseTeleport(p))
            return;

        double mana = Math.max(0.0, 10 - (lv - 1));
        if (st.getCurrentMana() < mana)
            return;

        double range = 3.0 + ((lv - 1) * (0.5));
        Vector dir = getTeleportDirection(p);
        if (dir.lengthSquared() < 0.001)
            return;

        Location base = getTeleportStartBase(p);
        Location best = null;

        for (double d = 0.5; d <= range; d += 0.5) {
            Location probe = base.clone().add(dir.clone().multiply(d));
            Location safe = findSafeTeleportLocation(probe, p);
            if (safe != null) {
                best = safe;
            } else {
                continue;
            }
        }

        if (best == null)
            return;
        if (best.distanceSquared(p.getLocation()) < 0.04)
            return;

        st.setCurrentMana(st.getCurrentMana() - mana);
        plugin.getPlayerStateManager().sendStatusActionBarMpDelta(p, "§b§l-" + (int) Math.round(mana));
        plugin.getPlayerStateManager().triggerManaRegenBlockEffect(p);

        best.setYaw(p.getLocation().getYaw());
        best.setPitch(p.getLocation().getPitch());

        p.teleport(best);
        p.setVelocity(new Vector(0, 0, 0));
        p.setFallDistance(0f);

        p.getWorld().playSound(best, Sound.ENTITY_SHULKER_TELEPORT, 0.8f, 1.2f);
        p.getWorld().spawnParticle(Particle.PORTAL, best.clone().add(0, 1, 0), 30, 0.3, 0.4, 0.3, 0.02);
    }

    private Location getTeleportStartBase(Player p) {
        Location loc = p.getLocation().clone();
        World world = loc.getWorld();
        if (world == null)
            return loc;

        double feetY = loc.getY();
        int blockX = loc.getBlockX();
        int blockZ = loc.getBlockZ();

        // 플레이어 발밑 블럭과 그 아래 블럭 둘 다 검사
        int checkY1 = Math.max(world.getMinHeight(), (int) Math.floor(feetY - 0.01));
        int checkY2 = Math.max(world.getMinHeight(), checkY1 - 1);

        double bestStandY = -10000;

        Block b1 = world.getBlockAt(blockX, checkY1, blockZ);
        double y1 = getStandY(b1);
        if (y1 > bestStandY && y1 <= feetY + 0.6) {
            bestStandY = y1;
        }

        Block b2 = world.getBlockAt(blockX, checkY2, blockZ);
        double y2 = getStandY(b2);
        if (y2 > bestStandY && y2 <= feetY + 0.6) {
            bestStandY = y2;
        }

        if (bestStandY > -9990) {
            loc.setY(bestStandY);
        }

        return loc;
    }

    public boolean tryUseTeleport(Player p) {
        if (isSlotMachineUseBlocked(p, true)) {
            return false;
        }
        long now = System.currentTimeMillis();
        long until = teleportCooldowns.getOrDefault(p.getUniqueId(), 0L);
        if (until > now) {
            return false;
        }
        teleportCooldowns.put(p.getUniqueId(), now + 450L);
        return true;
    }

    private Vector getTeleportDirection(Player p) {
        Input input = p.getCurrentInput();

        Vector forward = p.getLocation().getDirection().setY(0);
        if (forward.lengthSquared() < 1.0E-6) {
            forward = new Vector(0, 0, 1);
        } else {
            forward.normalize();
        }

        Vector right = new Vector(-forward.getZ(), 0, forward.getX()).normalize();

        Vector dir = new Vector(0, 0, 0);

        // 전후
        if (input.isForward()) {
            dir.add(forward);
        }
        if (input.isBackward()) {
            dir.subtract(forward);
        }

        // 좌우
        if (input.isRight()) {
            dir.add(right);
        }
        if (input.isLeft()) {
            dir.subtract(right);
        }

        // 입력 없으면 바라보는 방향
        if (dir.lengthSquared() < 1.0E-6) {
            return forward;
        }

        return dir.normalize();
    }

    private Location findSafeTeleportLocation(Location probe, Player p) {
        World world = probe.getWorld();
        if (world == null)
            return null;

        int blockX = probe.getBlockX();
        int blockZ = probe.getBlockZ();
        int baseY = probe.getBlockY();

        for (int groundY = baseY - 3; groundY <= baseY + 3; groundY++) {
            Block ground = world.getBlockAt(blockX, groundY, blockZ);
            double standY = getStandY(ground);
            if (standY < -9990)
                continue;

            if (!canFitAt(world, blockX, blockZ, standY))
                continue;

            return new Location(
                    world,
                    blockX + 0.5,
                    standY,
                    blockZ + 0.5,
                    p.getLocation().getYaw(),
                    p.getLocation().getPitch());
        }

        return null;
    }

    private double getStandY(Block ground) {
        if (ground.isEmpty())
            return -10000;

        var boxes = ground.getCollisionShape().getBoundingBoxes();
        if (boxes.isEmpty())
            return -10000;

        double maxY = -1;
        for (var box : boxes) {
            if (box.getMaxY() > maxY) {
                maxY = box.getMaxY();
            }
        }

        if (maxY < 0)
            return -10000;
        return ground.getY() + maxY;
    }

    private boolean canFitAt(World world, int blockX, int blockZ, double standY) {
        Location bodyLoc = new Location(world, blockX + 0.5, standY + 0.501, blockZ + 0.5);
        Location headLoc = new Location(world, blockX + 0.5, standY + 1.501, blockZ + 0.5);

        Block body = bodyLoc.getBlock();
        Block head = headLoc.getBlock();

        return isTeleportPassable(body) && isTeleportPassable(head);
    }

    private boolean isTeleportPassable(Block block) {
        Material type = block.getType();

        if (type == Material.AIR || type == Material.CAVE_AIR || type == Material.VOID_AIR)
            return true;
        if (type == Material.LIGHT || type == Material.WATER)
            return true;

        BlockData data = block.getBlockData();
        if (data instanceof Waterlogged wl && wl.isWaterlogged())
            return true;

        if (block.isPassable())
            return true;
        return block.getCollisionShape().getBoundingBoxes().isEmpty();
    }

    public String nextCastKey(Player p) {
        long next = castSeq.merge(p.getUniqueId(), 1L, Long::sum);
        String castKey = p.getUniqueId() + ":" + next;
        SkillDamageSnapshot snapshot = createSkillDamageSnapshot(p);
        if (snapshot != null) {
            skillDamageSnapshots.put(castKey, snapshot);
            Bukkit.getScheduler().runTaskLater(plugin, () -> skillDamageSnapshots.remove(castKey), 20L * 30L);
        }
        return castKey;
    }

    public List<LivingEntity> findMonstersInRadius(Location center, double radius) {
        return findSkillTargets(null, center, radius);
    }

    public List<LivingEntity> findSkillTargets(Player attacker, Location center, double radius) {
        List<LivingEntity> out = new ArrayList<>();

        if (center == null || center.getWorld() == null)
            return out;

        double radiusSq = radius * radius;

        for (Entity ent : center.getWorld().getNearbyEntities(center, radius, radius, radius)) {
            if (!(ent instanceof LivingEntity le))
                continue;
            if (attacker != null ? !isValidSkillTarget(attacker, le) : !isValidSkillMonsterTarget(le))
                continue;

            Location bodyCenter = le.getLocation().add(0, le.getHeight() * 0.5, 0);
            if (bodyCenter.distanceSquared(center) > radiusSq)
                continue;

            out.add(le);
        }

        return out;
    }

    public LivingEntity findFrontMonster(Player p, double dist) {
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();

        LivingEntity best = null;
        double bestDot = 0.50;
        double bestDist = Double.MAX_VALUE;

        for (Entity ent : p.getWorld().getNearbyEntities(eye, dist, dist, dist)) {
            if (!(ent instanceof LivingEntity le))
                continue;
            if (!isValidSkillTarget(p, le))
                continue;

            Vector to = le.getLocation().add(0, le.getHeight() * 0.5, 0).toVector().subtract(eye.toVector());
            double len = to.length();
            if (len <= 0.0001 || len > dist)
                continue;

            double dot = to.normalize().dot(dir);
            if (len <= 0.6 || dot > bestDot) {
                if (len >= bestDist)
                    continue;
                bestDist = len;
                bestDot = dot;
                best = le;
            }
        }

        return best;
    }

    public List<LivingEntity> findFrontMonsters(Player p, double dist, int limit) {
        List<LivingEntity> out = new ArrayList<>();
        Location eye = p.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        for (Entity ent : p.getWorld().getNearbyEntities(eye, dist, dist, dist)) {
            if (!(ent instanceof LivingEntity le))
                continue;
            if (!isValidSkillTarget(p, le))
                continue;
            Vector to = le.getLocation().add(0, le.getHeight() * 0.5, 0).toVector().subtract(eye.toVector());
            double len = to.length();
            if (len <= 0.0001 || len > dist)
                continue;
            double dot = to.normalize().dot(dir);
            if (dot >= 0.35)
                out.add(le);
            if (out.size() >= limit)
                break;
        }
        return out;
    }

    public List<LivingEntity> findNearbyMonsters(Location center, double radius, int limit) {
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity le : findMonstersInRadius(center, radius)) {
            out.add(le);
            if (out.size() >= limit)
                break;
        }
        return out;
    }

    public void activateParryWindow(Player player, int windowTicks, double radius, double damagePercent,
            String skillId) {
        SkillShortcutSlot slot = findAssignedParrySlot(player, skillId);

        parryStates.put(
                player.getUniqueId(),
                new ParryState(
                        System.currentTimeMillis() + (windowTicks * 50L),
                        radius,
                        damagePercent,
                        skillId,
                        slot));

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || tick >= windowTicks) {
                    cancel();
                    return;
                }

                Location c = player.getLocation().add(0, 1.0, 0);
                World w = player.getWorld();

                for (int i = 0; i < 20; i++) {
                    double a = (Math.PI * 2.0 * i) / 20.0;
                    double x = Math.cos(a) * 1.2;
                    double z = Math.sin(a) * 1.2;

                    w.spawnParticle(Particle.END_ROD, c.clone().add(x, 0.0, z), 1, 0.0, 0.0, 0.0, 0.0);

                    if (i % 2 == 0) {
                        w.spawnParticle(Particle.GLOW, c.clone().add(x, 0.35, z), 1, 0.0, 0.0, 0.0, 0.0);
                    }
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private SkillShortcutSlot findAssignedParrySlot(Player player, String skillId) {
        if (player == null || skillId == null)
            return null;

        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return null;

        for (SkillShortcutSlot slot : SkillShortcutSlot.values()) {
            String key = slot.key(WeaponType.SHIELD);
            String assigned = state.getSkillShortcuts().get(key);

            if (skillId.equals(assigned)) {
                return slot;
            }
        }

        return null;
    }

    private void reduceParryCooldownOnSuccess(Player player, ParryState st) {
        if (player == null || st == null)
            return;

        long endAt = System.currentTimeMillis() + 1000L;

        setSkillCooldown(player.getUniqueId(), st.skillId(), endAt);

        if (st.slot() != null) {
            setGlobalSlotCooldown(player.getUniqueId(), st.slot(), endAt);
        }
    }

    public boolean isValidSkillMonsterTarget(LivingEntity le) {
        if (le == null)
            return false;
        if (le instanceof Player)
            return false;
        if (IslandWorkerManager.isIslandWorker(le))
            return false;

        if (plugin.getPetSystemManager() != null
                && plugin.getPetSystemManager().isSummonedPet(le)) {
            return false;
        }

        MonsterInstance inst = plugin.getMonsterManager().getInstance(le);
        return inst != null && inst.getStats() != null;
    }

    public boolean isValidSkillTarget(Player attacker, LivingEntity target) {
        if (target instanceof Player playerTarget) {
            return plugin.getPvpZoneManager() != null && plugin.getPvpZoneManager().canPvp(attacker, playerTarget);
        }
        return isValidSkillMonsterTarget(target);
    }

    public boolean isBossMonster(LivingEntity le) {
        if (le == null)
            return false;
        MonsterInstance inst = plugin.getMonsterManager().getInstance(le);
        return inst != null && inst.getStats() != null && inst.getStats().isBoss();
    }

    public void applySkillDamage(Player attacker, LivingEntity target, double percent, String castKey, String skillId) {
        applySkillDamageInternal(attacker, target, percent, castKey, skillId, true);
    }

    private void applySGradeSkillDamage(Player attacker, LivingEntity target, double percent, String castKey,
            String skillId) {
        applySkillDamageInternal(attacker, target, percent, castKey, skillId, false);
    }

    private void applySGradeSkillDamage(Player attacker, LivingEntity target, double percent, String castKey,
            String skillId, SkillDamageSnapshot snapshot) {
        applySkillDamageInternal(attacker, target, percent, castKey, skillId, false, snapshot);
    }

    public SkillDamageSnapshot createSkillDamageSnapshot(Player attacker) {
        if (attacker == null)
            return null;

        PlayerState state = plugin.getPlayerStateManager().getState(attacker.getUniqueId());
        if (state == null)
            return null;

        PlayerState snapshot = new PlayerState(state.getPlayerId());
        snapshot.setLevel(state.getLevel());
        snapshot.setFinalMinPower(state.getFinalMinPower());
        snapshot.setFinalMaxPower(state.getFinalMaxPower());
        snapshot.setCritChance(state.getCritChance());
        snapshot.setCritDamage(state.getCritDamage());
        snapshot.setAccuracy(state.getAccuracy());
        snapshot.setAttackSpeed(state.getAttackSpeed());
        snapshot.setBasicAttackDamage(state.getBasicAttackDamage());
        snapshot.setSkillAttackDamage(state.getSkillAttackDamage());
        snapshot.setNormalMonsterDamage(state.getNormalMonsterDamage());
        snapshot.setBossMonsterDamage(state.getBossMonsterDamage());

        WeaponType weaponType = WeaponType.fromItem(attacker.getInventory().getItemInMainHand());
        return new SkillDamageSnapshot(snapshot, weaponType);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBowUtilityArrowShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player))
            return;
        if (!(event.getProjectile() instanceof Arrow arrow))
            return;
        if (!player.isOnline() || player.isDead())
            return;

        PlayerState st = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (st == null)
            return;

        ensureNormalSkillEntries(st);
        boolean arrowRainSourceReady = isArrowRainSourceReady(player, st);
        if (arrowRainSourceReady) {
            writeArrowBoomSourceSnapshot(player, arrow);
            applyArrowRainSourceGlowColor(arrow);
        }

        boolean stormPoem2Overheat = tryTriggerStormPoem2Volley(player, arrow, st);
        if (!stormPoem2Overheat && arrowRainSourceReady) {
            startArrowRainSourceTrail(player, arrow);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onArrowBoomArrowShoot(EntityShootBowEvent event) {
        if (!(event.getEntity() instanceof Player player))
            return;
        if (!(event.getProjectile() instanceof Arrow arrow))
            return;
        if (!player.isOnline() || player.isDead())
            return;

        ActiveSkill skill = activeSkills.get(ARROW_BOOM_ID);
        if (skill == null)
            return;

        PlayerState st = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (st == null)
            return;

        ensureNormalSkillEntries(st);
        if (!st.isSecondJobCompleted() || !st.isNormalSkillEnabled(ARROW_BOOM_ID) || isActiveSkillLocked(st, skill))
            return;

        long now = System.currentTimeMillis();
        if (getSkillCooldownRemain(player.getUniqueId(), ARROW_BOOM_ID, now) > 0)
            return;

        int level = Math.max(1, st.getNormalSkillLevels().getOrDefault(ARROW_BOOM_ID, 1));
        long endAt = now + Math.round(effectiveSkillCooldownSeconds(player, st, skill, level) * 1000.0);
        setSkillCooldown(player.getUniqueId(), ARROW_BOOM_ID, endAt);

        writeArrowBoomSourceSnapshot(player, arrow);

        PersistentDataContainer dc = arrow.getPersistentDataContainer();
        dc.set(new NamespacedKey(plugin, "arrow_boom"), PersistentDataType.BYTE, (byte) 1);
        dc.set(new NamespacedKey(plugin, "arrow_boom_level"), PersistentDataType.INTEGER, level);
        dc.set(new NamespacedKey(plugin, "arrow_boom_cast_key"), PersistentDataType.STRING, nextCastKey(player));
        arrow.addScoreboardTag(ARROW_BOOM_TAG);

        attachArrowBoomDisplay(arrow);
        player.getWorld().playSound(player.getLocation(), Sound.ENTITY_TNT_PRIMED, SoundCategory.PLAYERS, 0.55f, 1.65f);

        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().onNormalSkillUsed(player, skill.requiredPlayerLevel());
        }
    }

    private boolean isArrowRainSourceReady(Player player, PlayerState st) {
        ActiveSkill skill = activeSkills.get(STORM_POEM_ID);
        if (player == null || st == null || skill == null)
            return false;
        if (!st.isSecondJobCompleted() || !st.isNormalSkillEnabled(STORM_POEM_ID) || isActiveSkillLocked(st, skill))
            return false;
        return getSkillCooldownRemain(player.getUniqueId(), STORM_POEM_ID, System.currentTimeMillis()) <= 0;
    }

    private void startArrowRainSourceTrail(Player player, Arrow arrow) {
        if (player == null || arrow == null)
            return;

        Particle.DustOptions rainBlue = new Particle.DustOptions(Color.fromRGB(90, 185, 255), 0.95f);
        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (!player.isOnline() || arrow.isDead() || !arrow.isValid()
                        || arrow.getScoreboardTags().contains("rpg_arrow_rain_triggered")) {
                    removeArrowRainSourceGlowColor(arrow);
                    cancel();
                    return;
                }
                if (ticks % 3 == 0) {
                    Vector velocity = arrow.getVelocity();
                    Vector back = velocity.lengthSquared() > 0.0001
                            ? velocity.clone().normalize().multiply(-0.42)
                            : new Vector(0.0, 0.0, 0.0);
                    Location tail = arrow.getLocation().clone().add(back);
                    World world = tail.getWorld();
                    if (world != null) {
                        world.spawnParticle(Particle.ENCHANTED_HIT, tail, 2, 0.025, 0.025, 0.025, 0.01);
                        world.spawnParticle(Particle.CRIT, tail, 1, 0.02, 0.02, 0.02, 0.01);
                        world.spawnParticle(Particle.DUST, tail, 1, 0.02, 0.02, 0.02, 0.0, rainBlue, true);
                    }
                }
                ticks++;
                if (ticks >= 100) {
                    removeArrowRainSourceGlowColor(arrow);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private boolean tryTriggerStormPoem2Volley(Player player, Arrow sourceArrow, PlayerState st) {
        ActiveSkill rawSkill = activeSkills.get(STORM_POEM2_ID);
        if (!(rawSkill instanceof StormPoem2Skill skill))
            return false;
        if (player == null || sourceArrow == null || st == null)
            return false;
        if (sourceArrow.getScoreboardTags().contains("rpg_storm_poem2_arrow"))
            return false;

        if (!st.isNormalSkillEnabled(skill.id()) || isActiveSkillLocked(st, skill))
            return false;

        Vector sourceVelocity = sourceArrow.getVelocity();
        if (sourceVelocity.length() < 1.0)
            return false;

        long now = System.currentTimeMillis();
        if (getSkillCooldownRemain(player.getUniqueId(), skill.id(), now) > 0)
            return false;

        int level = Math.max(1, st.getNormalSkillLevels().getOrDefault(skill.id(), 1));
        setSkillCooldown(player.getUniqueId(), skill.id(),
                now + Math.round(effectiveSkillCooldownSeconds(player, st, skill, level) * 1000.0));
        boolean overheatMode = getSkillCooldownRemain(player.getUniqueId(), STORM_POEM2_OVERHEAT_ID, now) <= 0;
        if (overheatMode) {
            setSkillCooldown(player.getUniqueId(), STORM_POEM2_OVERHEAT_ID,
                    now + Math.round(StormPoem2Skill.overheatCooldownSeconds() * 1000.0));
        }
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().onNormalSkillUsed(player, skill.requiredPlayerLevel());
        }

        Vector aimDirection = sourceVelocity.lengthSquared() > 0.0001
                ? sourceVelocity.clone().normalize()
                : player.getEyeLocation().getDirection().normalize();
        String gachaProcKey = nextCastKey(player) + ".storm_poem2";

        ActiveSkill enhancementRaw = activeSkills.get(StormPoemOverheatEnhancementSkill.ID);
        boolean enhancedOverheat = overheatMode
                && enhancementRaw instanceof StormPoemOverheatEnhancementSkill enhancementSkill
                && enhancementSkill.isEnabled(st);
        if (enhancedOverheat) {
            StormPoemOverheatEnhancementSkill enhancementSkill =
                    (StormPoemOverheatEnhancementSkill) enhancementRaw;
            int enhancementLevel = Math.max(1,
                    st.getNormalSkillLevels().getOrDefault(StormPoemOverheatEnhancementSkill.ID, 1));
            enhancementSkill.prepareOverheatSource(
                    this, player, sourceArrow, level, enhancementLevel, aimDirection, gachaProcKey);
            playStormPoem2OverheatStartSound(player);
            if (plugin.getQuestManager() != null) {
                plugin.getQuestManager().onNormalSkillUsed(player, enhancementRaw.requiredPlayerLevel());
            }
            return true;
        }

        if (sourceVelocity.lengthSquared() > 0.0001) {
            float speed = (float) sourceVelocity.length();
            Location shotStart = stormPoem2ShotStart(player, aimDirection, 0, overheatMode);
            sourceArrow.teleport(shotStart);
            sourceArrow.setVelocity(stormPoem2ShotVelocity(player, shotStart, aimDirection, speed, overheatMode));
        }
        markStormPoem2Arrow(player, sourceArrow, level, false, overheatMode, gachaProcKey);
        startStormPoem2Trail(player, sourceArrow, overheatMode);
        if (overheatMode) {
            playStormPoem2OverheatStartSound(player);
        }
        launchStormPoem2ExtraArrows(player, sourceArrow, aimDirection, level, overheatMode, gachaProcKey);
        return overheatMode;
    }

    private void launchStormPoem2ExtraArrows(Player player, Arrow sourceArrow, Vector aimDirection, int level,
            boolean overheatMode, String gachaProcKey) {
        Vector velocity = sourceArrow.getVelocity();
        if (velocity.lengthSquared() < 0.0001)
            return;

        Vector direction = aimDirection == null || aimDirection.lengthSquared() < 0.0001
                ? velocity.clone().normalize()
                : aimDirection.clone().normalize();
        float speed = (float) velocity.length();
        Location start = sourceArrow.getLocation().clone();
        World world = start.getWorld();
        if (world == null)
            return;

        double damage = sourceArrow.getDamage();
        boolean critical = sourceArrow.isCritical();
        int fireTicks = sourceArrow.getFireTicks();

        world.playSound(player.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, SoundCategory.PLAYERS, 0.55f, 1.55f);
        int totalArrows = overheatMode ? StormPoem2Skill.OVERHEAT_TOTAL_ARROWS : StormPoem2Skill.TOTAL_ARROWS;
        long shotIntervalTicks = overheatMode
                ? StormPoem2Skill.OVERHEAT_SHOT_INTERVAL_TICKS
                : StormPoem2Skill.SHOT_INTERVAL_TICKS;
        AtomicBoolean overheatCancelled = new AtomicBoolean(false);
        if (overheatMode) {
            long firingTicks = Math.max(1L, (totalArrows - 1L) * shotIntervalTicks + 1L);
            new BukkitRunnable() {
                long ticks;

                @Override
                public void run() {
                    if (!player.isOnline() || player.isDead()
                            || getCurrentWeaponType(player.getInventory().getItemInMainHand()) != WeaponType.BOW) {
                        overheatCancelled.set(true);
                        cancel();
                        return;
                    }
                    if (ticks++ >= firingTicks) {
                        cancel();
                    }
                }
            }.runTaskTimer(plugin, 0L, 1L);
        }
        for (int i = 1; i < totalArrows; i++) {
            int shotIndex = i;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!player.isOnline() || player.isDead())
                    return;
                if (overheatMode && (overheatCancelled.get()
                        || getCurrentWeaponType(player.getInventory().getItemInMainHand()) != WeaponType.BOW)) {
                    overheatCancelled.set(true);
                    return;
                }
                Vector liveDirection = player.getEyeLocation().getDirection();
                if (liveDirection.lengthSquared() < 0.0001) {
                    liveDirection = direction.clone();
                } else {
                    liveDirection.normalize();
                }
                Location shotStart = stormPoem2ShotStart(player, liveDirection, shotIndex, overheatMode);
                World shotWorld = shotStart.getWorld();
                if (shotWorld == null)
                    return;
                Vector shotVelocity = stormPoem2ShotVelocity(player, shotStart, liveDirection, speed, overheatMode);
                Arrow arrow = shotWorld.spawnArrow(shotStart, shotVelocity.clone().normalize(), speed, 0.0f);
                arrow.setShooter(player);
                arrow.setDamage(damage);
                arrow.setCritical(critical);
                arrow.setFireTicks(fireTicks);
                markStormPoem2Arrow(player, arrow, level, true, overheatMode, gachaProcKey);
                arrow.setVelocity(shotVelocity);
                spawnStormPoem2BowGatherFx(player, shotStart, liveDirection, shotIndex, overheatMode);
                startStormPoem2Trail(player, arrow, overheatMode);
                shotWorld.playSound(shotStart, Sound.ENTITY_ARROW_SHOOT, SoundCategory.PLAYERS, 0.48f,
                        1.35f + Math.min(0.35f, shotIndex * 0.025f));
            }, shotIndex * shotIntervalTicks);
        }
    }

    private void markStormPoem2Arrow(Player player, Arrow arrow, int level, boolean extraArrow, boolean overheatMode,
            String gachaProcKey) {
        if (arrow == null)
            return;

        PersistentDataContainer dc = arrow.getPersistentDataContainer();
        if (gachaProcKey != null && !gachaProcKey.isBlank()) {
            dc.set(new NamespacedKey(plugin, "gacha_proc_key"), PersistentDataType.STRING, gachaProcKey);
            dc.set(new NamespacedKey(plugin, "gacha_proc_source_skill"), PersistentDataType.STRING, STORM_POEM2_ID);
            dc.set(new NamespacedKey(plugin, "normal_skill_exp_cast_key"), PersistentDataType.STRING, gachaProcKey);
            dc.set(new NamespacedKey(plugin, "normal_skill_exp_skill_id"), PersistentDataType.STRING, STORM_POEM2_ID);
        }
        if (!extraArrow) {
            applyStormPoem2ArrowGlowColor(arrow, overheatMode);
            return;
        }

        dc.set(new NamespacedKey(plugin, "remove_when_stuck"), PersistentDataType.BYTE, (byte) 1);
        dc.set(new NamespacedKey(plugin, "ignore_hit_iframe"), PersistentDataType.BYTE, (byte) 1);
        dc.set(new NamespacedKey(plugin, "damage_stat"), PersistentDataType.STRING, "skill");
        double damagePercent = overheatMode
                ? StormPoem2Skill.overheatDamagePercent(level)
                : StormPoem2Skill.stormDamagePercent(level);
        dc.set(new NamespacedKey(plugin, "source_damage_percent"), PersistentDataType.DOUBLE, damagePercent);

        PlayerState state = player == null ? null : plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (player != null && state != null) {
            double damageMul = damagePercent / 100.0;
            double velocityDamageMul = Math.max(0.0, arrow.getVelocity().length() / 1.5);
            dc.set(new NamespacedKey(plugin, "shooter_uuid"), PersistentDataType.STRING,
                    player.getUniqueId().toString());
            dc.set(new NamespacedKey(plugin, "atk_min"), PersistentDataType.DOUBLE,
                    state.getFinalMinPower() * velocityDamageMul * damageMul);
            dc.set(new NamespacedKey(plugin, "atk_max"), PersistentDataType.DOUBLE,
                    state.getFinalMaxPower() * velocityDamageMul * damageMul);
            dc.set(new NamespacedKey(plugin, "crit"), PersistentDataType.DOUBLE, state.getCritChance());
            dc.set(new NamespacedKey(plugin, "crit_dmg"), PersistentDataType.DOUBLE, state.getCritDamage());
            dc.set(new NamespacedKey(plugin, "accuracy"), PersistentDataType.DOUBLE, state.getAccuracy());
            dc.set(new NamespacedKey(plugin, "snapshot_level"), PersistentDataType.INTEGER, state.getLevel());
            dc.set(new NamespacedKey(plugin, "attack_speed"), PersistentDataType.DOUBLE, state.getAttackSpeed());
            dc.set(new NamespacedKey(plugin, "basic_attack_damage"), PersistentDataType.DOUBLE,
                    state.getBasicAttackDamage());
            dc.set(new NamespacedKey(plugin, "skill_attack_damage"), PersistentDataType.DOUBLE,
                    state.getSkillAttackDamage());
            dc.set(new NamespacedKey(plugin, "normal_monster_damage"), PersistentDataType.DOUBLE,
                    state.getNormalMonsterDamage());
            dc.set(new NamespacedKey(plugin, "boss_monster_damage"), PersistentDataType.DOUBLE,
                    state.getBossMonsterDamage());
        }
        if (extraArrow) {
            arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            arrow.addScoreboardTag("rpg_storm_poem2_arrow");
        }
        applyStormPoem2ArrowGlowColor(arrow, overheatMode);
    }

    private void playStormPoem2OverheatStartSound(Player player) {
        World world = player.getWorld();
        Location loc = player.getLocation();
        world.playSound(loc, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.45f, 0.58f);
        world.playSound(loc, Sound.ENTITY_WITHER_BREAK_BLOCK, SoundCategory.PLAYERS, 0.65f, 0.82f);
        world.playSound(loc, Sound.BLOCK_ANVIL_LAND, SoundCategory.PLAYERS, 0.35f, 0.62f);
        world.playSound(loc, Sound.ITEM_TRIDENT_THUNDER, SoundCategory.PLAYERS, 0.55f, 1.45f);
    }

    private void applyStormPoem2ArrowGlowColor(Arrow arrow, boolean overheatMode) {
        if (arrow == null)
            return;
        if (arrow.getPersistentDataContainer().has(new NamespacedKey(plugin, "arrow_rain_source_ready"),
                PersistentDataType.BYTE)) {
            return;
        }

        arrow.setGlowing(true);
        String entry = arrow.getUniqueId().toString();
        for (org.bukkit.scoreboard.Scoreboard board : getStormPoem2GlowScoreboardsToApply()) {
            org.bukkit.scoreboard.Team team = getOrCreateStormPoem2GlowTeam(board, overheatMode);
            team.addEntry(entry);
        }
    }

    private void removeStormPoem2ArrowGlowColor(Arrow arrow) {
        if (arrow == null)
            return;

        arrow.setGlowing(false);
        String entry = arrow.getUniqueId().toString();
        for (org.bukkit.scoreboard.Scoreboard board : getStormPoem2GlowScoreboardsToApply()) {
            removeStormPoem2GlowEntry(board, "sp2_blue", entry);
            removeStormPoem2GlowEntry(board, "sp2_red", entry);
        }
    }

    private List<org.bukkit.scoreboard.Scoreboard> getStormPoem2GlowScoreboardsToApply() {
        List<org.bukkit.scoreboard.Scoreboard> boards = new ArrayList<>();

        if (Bukkit.getScoreboardManager() != null) {
            boards.add(Bukkit.getScoreboardManager().getMainScoreboard());
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            org.bukkit.scoreboard.Scoreboard board = player.getScoreboard();
            if (board != null && !boards.contains(board)) {
                boards.add(board);
            }
        }

        return boards;
    }

    private org.bukkit.scoreboard.Team getOrCreateStormPoem2GlowTeam(org.bukkit.scoreboard.Scoreboard board,
            boolean overheatMode) {
        String teamName = overheatMode ? "sp2_red" : "sp2_blue";
        org.bukkit.scoreboard.Team team = board.getTeam(teamName);
        if (team == null) {
            team = board.registerNewTeam(teamName);
        }

        team.color(overheatMode ? NamedTextColor.RED : NamedTextColor.AQUA);
        team.setOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY,
                org.bukkit.scoreboard.Team.OptionStatus.NEVER);
        team.setAllowFriendlyFire(false);
        team.setCanSeeFriendlyInvisibles(false);

        return team;
    }

    private void removeStormPoem2GlowEntry(org.bukkit.scoreboard.Scoreboard board, String teamName, String entry) {
        org.bukkit.scoreboard.Team team = board.getTeam(teamName);
        if (team != null && team.hasEntry(entry)) {
            team.removeEntry(entry);
        }
    }

    private void applyArrowRainSourceGlowColor(Arrow arrow) {
        if (arrow == null)
            return;

        arrow.getPersistentDataContainer().set(new NamespacedKey(plugin, "arrow_rain_source_ready"),
                PersistentDataType.BYTE, (byte) 1);
        arrow.setGlowing(true);
        String entry = arrow.getUniqueId().toString();
        for (org.bukkit.scoreboard.Scoreboard board : getStormPoem2GlowScoreboardsToApply()) {
            removeStormPoem2GlowEntry(board, "sp2_blue", entry);
            removeStormPoem2GlowEntry(board, "sp2_red", entry);
            org.bukkit.scoreboard.Team team = getOrCreateArrowRainSourceGlowTeam(board);
            team.addEntry(entry);
        }
    }

    private void removeArrowRainSourceGlowColor(Arrow arrow) {
        if (arrow == null)
            return;

        arrow.getPersistentDataContainer().remove(new NamespacedKey(plugin, "arrow_rain_source_ready"));
        arrow.setGlowing(false);
        String entry = arrow.getUniqueId().toString();
        for (org.bukkit.scoreboard.Scoreboard board : getStormPoem2GlowScoreboardsToApply()) {
            removeStormPoem2GlowEntry(board, "arrow_rain_src", entry);
        }
    }

    private org.bukkit.scoreboard.Team getOrCreateArrowRainSourceGlowTeam(org.bukkit.scoreboard.Scoreboard board) {
        org.bukkit.scoreboard.Team team = board.getTeam("arrow_rain_src");
        if (team == null) {
            team = board.registerNewTeam("arrow_rain_src");
        }

        team.color(NamedTextColor.GREEN);
        team.setOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY,
                org.bukkit.scoreboard.Team.OptionStatus.NEVER);
        team.setAllowFriendlyFire(false);
        team.setCanSeeFriendlyInvisibles(false);

        return team;
    }

    private Location stormPoem2ShotStart(Player player, Vector direction, int shotIndex, boolean overheatMode) {
        Vector forward = direction.clone();
        if (forward.lengthSquared() < 0.0001) {
            forward = player.getEyeLocation().getDirection();
        }
        forward.normalize();

        Vector right = new Vector(-forward.getZ(), 0.0, forward.getX());
        if (right.lengthSquared() < 0.0001) {
            right = new Vector(1.0, 0.0, 0.0);
        } else {
            right.normalize();
        }

        ThreadLocalRandom random = ThreadLocalRandom.current();
        double scale = 1.0 + random.nextDouble(-0.08, 0.14);
        double forwardOffset = 0.65 * scale + random.nextDouble(-0.065, 0.065);
        double rightOffset = 0.22 * scale + random.nextDouble(-0.022, 0.022);
        double verticalOffset = -0.18 * scale + random.nextDouble(-0.018, 0.018);
        return player.getEyeLocation().clone()
                .add(forward.clone().multiply(forwardOffset))
                .add(right.clone().multiply(rightOffset))
                .add(0.0, verticalOffset, 0.0);
    }

    private Vector stormPoem2ShotVelocity(Player player, Location shotStart, Vector direction, float speed,
            boolean overheatMode) {
        if (!overheatMode || player == null || shotStart == null) {
            return direction.clone().normalize().multiply(speed);
        }

        Location aimPoint = player.getEyeLocation().clone()
                .add(direction.clone().normalize().multiply(STORM_POEM2_OVERHEAT_AIM_DISTANCE));
        Vector corrected = aimPoint.toVector().subtract(shotStart.toVector());
        if (corrected.lengthSquared() < 0.0001) {
            corrected = direction.clone();
        }
        return corrected.normalize().multiply(speed);
    }

    private void startStormPoem2Trail(Player player, Arrow arrow, boolean overheatMode) {
        if (player == null || arrow == null)
            return;

        Particle.DustOptions mainDust = overheatMode
                ? new Particle.DustOptions(Color.fromRGB(255, 45, 25), 1.1f)
                : new Particle.DustOptions(Color.fromRGB(45, 170, 255), 1.1f);
        Particle.DustOptions accentDust = overheatMode
                ? new Particle.DustOptions(Color.fromRGB(255, 95, 35), 0.85f)
                : new Particle.DustOptions(Color.fromRGB(160, 245, 255), 0.8f);
        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (!player.isOnline() || arrow.isDead() || !arrow.isValid()) {
                    removeStormPoem2ArrowGlowColor(arrow);
                    cancel();
                    return;
                }

                Location loc = arrow.getLocation();
                World world = loc.getWorld();
                if (world != null) {
                    Vector velocity = arrow.getVelocity();
                    Vector back = velocity.lengthSquared() > 0.0001
                            ? velocity.clone().normalize().multiply(-0.38)
                            : new Vector(0.0, 0.0, 0.0);
                    Location tail = loc.clone().add(back);
                    world.spawnParticle(Particle.DUST, tail, 1, 0.025, 0.025, 0.025, 0.0, mainDust, true);
                    if (ticks % 2 == 0) {
                        if (overheatMode) {
                            world.spawnParticle(Particle.FLAME, tail, 1, 0.025, 0.025, 0.025, 0.005);
                        } else {
                            world.spawnParticle(Particle.BUBBLE_POP, tail, 1, 0.035, 0.035, 0.035, 0.0);
                        }
                        world.spawnParticle(Particle.DUST, tail, 1, 0.02, 0.02, 0.02, 0.0, accentDust, true);
                    }
                    if (!overheatMode && ticks % 5 == 0) {
                        world.spawnParticle(Particle.GLOW, tail, 1, 0.025, 0.025, 0.025, 0.0);
                    }
                }

                ticks++;
                if (ticks >= 80) {
                    removeStormPoem2ArrowGlowColor(arrow);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void spawnStormPoem2BowGatherFx(Player player, Location bowPoint, Vector direction, int shotIndex,
            boolean overheatMode) {
        if (player == null || bowPoint == null || bowPoint.getWorld() == null)
            return;

        Vector forward = direction.clone();
        if (forward.lengthSquared() < 0.0001) {
            forward = player.getEyeLocation().getDirection();
        }
        forward.normalize();
        Vector right = new Vector(-forward.getZ(), 0.0, forward.getX());
        if (right.lengthSquared() < 0.0001) {
            right = new Vector(1.0, 0.0, 0.0);
        } else {
            right.normalize();
        }
        Vector up = right.clone().crossProduct(forward);
        if (up.lengthSquared() < 0.0001) {
            up = new Vector(0.0, 1.0, 0.0);
        } else {
            up.normalize();
        }

        World world = bowPoint.getWorld();
        if (!overheatMode) {
            Particle.DustOptions stormBlue = new Particle.DustOptions(Color.fromRGB(80, 205, 255), 0.95f);
            for (int i = 0; i < 6; i++) {
                double angle = Math.PI * 2.0 * i / 6.0 + shotIndex * 0.45;
                Location outer = bowPoint.clone()
                        .add(right.clone().multiply(Math.cos(angle) * 0.18))
                        .add(up.clone().multiply(Math.sin(angle) * 0.18))
                        .subtract(forward.clone().multiply(0.12));
                Vector pull = bowPoint.toVector().subtract(outer.toVector()).normalize().multiply(0.07);
                world.spawnParticle(Particle.DUST, outer, 0, pull.getX(), pull.getY(), pull.getZ(), 1.0, stormBlue,
                        true);
            }
            if (shotIndex % 2 == 0) {
                world.spawnParticle(Particle.END_ROD, bowPoint, 1, 0.025, 0.025, 0.025, 0.006);
            }
            return;
        }

        Particle.DustOptions stormRed = new Particle.DustOptions(Color.fromRGB(255, 55, 30), 0.85f);
        if (shotIndex % 3 != 0) {
            world.spawnParticle(Particle.DUST, bowPoint, 1, 0.025, 0.025, 0.025, 0.0, stormRed, true);
            return;
        }
        for (int i = 0; i < 2; i++) {
            double angle = Math.PI * i + shotIndex * 0.45;
            Location outer = bowPoint.clone()
                    .add(right.clone().multiply(Math.cos(angle) * 0.30))
                    .add(up.clone().multiply(Math.sin(angle) * 0.30))
                    .subtract(forward.clone().multiply(0.25));
            Vector pull = bowPoint.toVector().subtract(outer.toVector()).normalize().multiply(0.08);
            world.spawnParticle(Particle.DUST, outer, 0, pull.getX(), pull.getY(), pull.getZ(), 1.0, stormRed, true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onArrowRainSourceImpact(ProjectileHitEvent event) {
        if (!(event.getEntity() instanceof Arrow arrow))
            return;
        if (!(arrow.getShooter() instanceof Player player))
            return;
        if (arrow.getPersistentDataContainer().has(new NamespacedKey(plugin, "fairy_arrow"), PersistentDataType.BYTE))
            return;
        Location impact = arrow.getLocation().clone();
        if (impact.getWorld() == null)
            impact.setWorld(player.getWorld());
        ActiveSkill enhancementRaw = activeSkills.get(StormPoemOverheatEnhancementSkill.ID);
        if (enhancementRaw instanceof StormPoemOverheatEnhancementSkill enhancementSkill) {
            enhancementSkill.tryTriggerImpact(this, player, arrow, impact);
        }
        tryTriggerArrowBoom(player, arrow, impact);

        if (arrow.getScoreboardTags().contains("rpg_arrow_rain_arrow")
                || arrow.getScoreboardTags().contains("rpg_arrow_rain_triggered")
                || arrow.getScoreboardTags().contains("rpg_storm_poem_arrow")
                || arrow.getScoreboardTags().contains("rpg_storm_poem2_arrow")) {
            return;
        }

        PersistentDataContainer dc = arrow.getPersistentDataContainer();
        String shooterUuid = dc.get(new NamespacedKey(plugin, "shooter_uuid"), PersistentDataType.STRING);
        if (!player.getUniqueId().toString().equals(shooterUuid))
            return;

        arrow.addScoreboardTag("rpg_arrow_rain_triggered");
        removeArrowRainSourceGlowColor(arrow);
        tryTriggerArrowRain(player, arrow, impact);
    }

    private void writeArrowBoomSourceSnapshot(Player player, Arrow arrow) {
        if (player == null || arrow == null)
            return;

        PlayerState source = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (source == null)
            return;

        PersistentDataContainer dc = arrow.getPersistentDataContainer();
        dc.set(new NamespacedKey(plugin, "shooter_uuid"), PersistentDataType.STRING, player.getUniqueId().toString());
        if (dc.has(new NamespacedKey(plugin, "atk_min"), PersistentDataType.DOUBLE))
            return;

        dc.set(new NamespacedKey(plugin, "atk_min"), PersistentDataType.DOUBLE, source.getFinalMinPower());
        dc.set(new NamespacedKey(plugin, "atk_max"), PersistentDataType.DOUBLE, source.getFinalMaxPower());
        dc.set(new NamespacedKey(plugin, "crit"), PersistentDataType.DOUBLE, source.getCritChance());
        dc.set(new NamespacedKey(plugin, "crit_dmg"), PersistentDataType.DOUBLE, source.getCritDamage());
        dc.set(new NamespacedKey(plugin, "accuracy"), PersistentDataType.DOUBLE, source.getAccuracy());
        dc.set(new NamespacedKey(plugin, "snapshot_level"), PersistentDataType.INTEGER, source.getLevel());
        dc.set(new NamespacedKey(plugin, "attack_speed"), PersistentDataType.DOUBLE, source.getAttackSpeed());
        dc.set(new NamespacedKey(plugin, "basic_attack_damage"), PersistentDataType.DOUBLE,
                source.getBasicAttackDamage());
        dc.set(new NamespacedKey(plugin, "skill_attack_damage"), PersistentDataType.DOUBLE,
                source.getSkillAttackDamage());
        dc.set(new NamespacedKey(plugin, "normal_monster_damage"), PersistentDataType.DOUBLE,
                source.getNormalMonsterDamage());
        dc.set(new NamespacedKey(plugin, "boss_monster_damage"), PersistentDataType.DOUBLE,
                source.getBossMonsterDamage());
    }

    private void attachArrowBoomDisplay(Arrow arrow) {
        if (arrow == null || arrow.getWorld() == null)
            return;

        BlockDisplay display = (BlockDisplay) arrow.getWorld().spawnEntity(arrow.getLocation(),
                EntityType.BLOCK_DISPLAY);
        display.setBlock(Bukkit.createBlockData(Material.TNT));
        display.setPersistent(false);
        display.setBrightness(new Display.Brightness(15, 15));
        display.addScoreboardTag(ARROW_BOOM_DISPLAY_TAG);
        display.setTransformation(new Transformation(
                new Vector3f(-0.25f, -0.25f, -0.25f),
                new Quaternionf(),
                new Vector3f(0.50f, 0.50f, 0.50f),
                new Quaternionf()));
        arrow.addPassenger(display);

        new BukkitRunnable() {
            int ticks = 0;

            @Override
            public void run() {
                if (display == null || !display.isValid()) {
                    cancel();
                    return;
                }
                if (arrow == null || !arrow.isValid() || arrow.isDead() || ticks >= 20 * 20) {
                    display.remove();
                    cancel();
                    return;
                }
                ticks++;
            }
        }.runTaskTimer(plugin, 20L, 20L);
    }

    private void tryTriggerArrowBoom(Player player, Arrow sourceArrow, Location impact) {
        if (player == null || sourceArrow == null || impact == null || impact.getWorld() == null)
            return;
        if (!sourceArrow.getPersistentDataContainer().has(new NamespacedKey(plugin, "arrow_boom"),
                PersistentDataType.BYTE)) {
            return;
        }
        if (sourceArrow.getScoreboardTags().contains("rpg_arrow_boom_triggered"))
            return;

        sourceArrow.addScoreboardTag("rpg_arrow_boom_triggered");
        removeArrowBoomDisplay(sourceArrow);

        ActiveSkill skill = activeSkills.get(ARROW_BOOM_ID);
        if (skill == null)
            return;

        PersistentDataContainer dc = sourceArrow.getPersistentDataContainer();
        Integer rawLevel = dc.get(new NamespacedKey(plugin, "arrow_boom_level"), PersistentDataType.INTEGER);
        String castKey = dc.get(new NamespacedKey(plugin, "arrow_boom_cast_key"), PersistentDataType.STRING);
        int level = Math.max(1, rawLevel == null ? 1 : rawLevel);
        if (castKey == null || castKey.isBlank()) {
            castKey = nextCastKey(player);
        }

        SkillDamageSnapshot snapshot = dc.has(new NamespacedKey(plugin, "arrow_boom_player_snapshot"),
                PersistentDataType.BYTE)
                        ? createSkillDamageSnapshot(player)
                        : createArrowRainDamageSnapshot(player, sourceArrow);
        double percent = pdcDouble(dc, "arrow_boom_damage_percent", skill.damagePercent(level));
        double damageRadius = pdcDouble(dc, "arrow_boom_damage_radius", ArrowBoomSkill.DAMAGE_RADIUS);
        double particleRadius = pdcDouble(dc, "arrow_boom_particle_radius", ArrowBoomSkill.PARTICLE_RADIUS);
        launchArrowBoomExplosion(player, impact, percent, damageRadius, particleRadius, castKey, snapshot);
    }

    private void removeArrowBoomDisplay(Arrow arrow) {
        if (arrow == null)
            return;
        for (Entity passenger : new ArrayList<>(arrow.getPassengers())) {
            if (passenger.getScoreboardTags().contains(ARROW_BOOM_DISPLAY_TAG)) {
                passenger.remove();
            }
        }
    }

    private void launchArrowBoomExplosion(Player player, Location center, double percent, double damageRadius,
            double particleRadius, String castKey, SkillDamageSnapshot snapshot) {
        World world = center.getWorld();
        if (world == null)
            return;

        spawnArrowBoomExplosionFx(world, center, particleRadius);
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.85f, 1.15f);

        List<LivingEntity> targets = findSkillTargets(player, center, Math.max(0.1, damageRadius));
        targets.sort(java.util.Comparator.comparingDouble(target -> target.getLocation().distanceSquared(center)));
        for (int i = 0; i < Math.min(targets.size(), ArrowBoomSkill.MAX_TARGETS); i++) {
            applySkillDamage(player, targets.get(i), percent, castKey, ARROW_BOOM_ID, snapshot);
        }
    }

    private void spawnArrowBoomExplosionFx(World world, Location center, double particleRadius) {
        Location core = center.clone().add(0.0, 0.35, 0.0);
        double radius = Math.max(0.1, particleRadius);

        double sizeScale = radius / ArrowBoomSkill.PARTICLE_RADIUS;
        world.spawnParticle(Particle.EXPLOSION, core,
                Math.max(1, (int) Math.round(7 * sizeScale)), 0.55 * sizeScale,
                0.35 * sizeScale, 0.55 * sizeScale, 0.02);
        world.spawnParticle(Particle.FLAME, core, Math.max(8, (int) Math.round(130 * sizeScale)),
                radius * 0.55, radius * 0.34, radius * 0.55, 0.085);
        world.spawnParticle(Particle.SMOKE, core, Math.max(6, (int) Math.round(90 * sizeScale)),
                radius * 0.50, radius * 0.30, radius * 0.50, 0.045);

        Particle.DustOptions redDust = new Particle.DustOptions(Color.fromRGB(255, 45, 20), 1.55f);
        Particle.DustOptions orangeDust = new Particle.DustOptions(Color.fromRGB(255, 135, 25), 1.75f);

        int spherePoints = Math.max(18, (int) Math.round(84 * sizeScale));
        double goldenAngle = Math.PI * (3.0 - Math.sqrt(5.0));
        for (int i = 0; i < spherePoints; i++) {
            double y = 1.0 - (2.0 * (i + 0.5) / spherePoints);
            double horizontal = Math.sqrt(Math.max(0.0, 1.0 - y * y));
            double angle = i * goldenAngle;

            Vector direction = new Vector(
                    Math.cos(angle) * horizontal,
                    y,
                    Math.sin(angle) * horizontal).normalize();

            double speed = 0.55 + (i % 5) * 0.055;
            Particle.DustOptions dust = (i & 1) == 0 ? orangeDust : redDust;
            Location burstStart = core.clone().add(direction.clone().multiply(0.25));

            // count=0 + offset 벡터를 주면 중심에서 바깥으로 튀는 방향성 파티클처럼 보인다.
            world.spawnParticle(Particle.DUST, burstStart, 0,
                    direction.getX() * speed,
                    direction.getY() * speed,
                    direction.getZ() * speed,
                    1.0, dust, true);

            // 순간적으로 구 껍질도 같이 찍어서 폭발 크기가 확실하게 보이게 보강.
            world.spawnParticle(Particle.DUST, core.clone().add(direction.clone().multiply(radius * 0.72)),
                    1, 0.035, 0.035, 0.035, 0.0, dust, true);

            if (i % 3 == 0) {
                world.spawnParticle(Particle.FLAME, burstStart, 0,
                        direction.getX() * 0.35,
                        direction.getY() * 0.35,
                        direction.getZ() * 0.35,
                        0.9);
            }
        }

        int ringPoints = 72;
        for (int i = 0; i < ringPoints; i++) {
            double angle = (Math.PI * 2.0 * i) / ringPoints;
            Vector out = new Vector(Math.cos(angle), 0.0, Math.sin(angle));
            Location ring = center.clone().add(out.clone().multiply(radius)).add(0.0, 0.08, 0.0);

            world.spawnParticle(Particle.FLAME, ring, 2, 0.04, 0.02, 0.04, 0.015);
            world.spawnParticle(Particle.DUST, ring, 1, 0.035, 0.02, 0.035, 0.0, orangeDust, true);
        }
    }

    private void tryTriggerArrowRain(Player player, Arrow sourceArrow, Location impact) {
        if (player == null || sourceArrow == null || impact == null || impact.getWorld() == null)
            return;
        if (!player.isOnline() || player.isDead())
            return;

        ActiveSkill skill = activeSkills.get(STORM_POEM_ID);
        if (skill == null)
            return;

        PlayerState st = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (st == null)
            return;

        ensureNormalSkillEntries(st);
        if (!st.isSecondJobCompleted() || !st.isNormalSkillEnabled(STORM_POEM_ID) || isActiveSkillLocked(st, skill))
            return;

        long now = System.currentTimeMillis();
        if (getSkillCooldownRemain(player.getUniqueId(), STORM_POEM_ID, now) > 0)
            return;

        int level = Math.max(1, st.getNormalSkillLevels().getOrDefault(STORM_POEM_ID, 1));
        SkillDamageSnapshot snapshot = createArrowRainDamageSnapshot(player, sourceArrow);
        if (snapshot == null)
            return;

        setSkillCooldown(player.getUniqueId(), STORM_POEM_ID,
                now + Math.round(effectiveSkillCooldownSeconds(player, st, skill, level) * 1000.0));
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().onNormalSkillUsed(player, skill.requiredPlayerLevel());
        }

        launchArrowRain(player, impact, level, snapshot);
    }

    private SkillDamageSnapshot createArrowRainDamageSnapshot(Player player, Arrow sourceArrow) {
        PlayerState source = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (source == null || sourceArrow == null)
            return null;

        PersistentDataContainer dc = sourceArrow.getPersistentDataContainer();
        Double min = dc.get(new NamespacedKey(plugin, "atk_min"), PersistentDataType.DOUBLE);
        Double max = dc.get(new NamespacedKey(plugin, "atk_max"), PersistentDataType.DOUBLE);
        Double crit = dc.get(new NamespacedKey(plugin, "crit"), PersistentDataType.DOUBLE);
        Double critDmg = dc.get(new NamespacedKey(plugin, "crit_dmg"), PersistentDataType.DOUBLE);
        Double accuracy = dc.get(new NamespacedKey(plugin, "accuracy"), PersistentDataType.DOUBLE);
        if (min == null || max == null || crit == null || critDmg == null || accuracy == null)
            return createSkillDamageSnapshot(player);

        PlayerState snapshot = new PlayerState(source.getPlayerId());
        Integer level = dc.get(new NamespacedKey(plugin, "snapshot_level"), PersistentDataType.INTEGER);
        snapshot.setLevel(level == null ? source.getLevel() : level);
        snapshot.setFinalMinPower(min);
        snapshot.setFinalMaxPower(max);
        snapshot.setCritChance(crit);
        snapshot.setCritDamage(critDmg);
        snapshot.setAccuracy(accuracy);
        snapshot.setAttackSpeed(pdcDouble(dc, "attack_speed", source.getAttackSpeed()));
        snapshot.setBasicAttackDamage(pdcDouble(dc, "basic_attack_damage", source.getBasicAttackDamage()));
        snapshot.setSkillAttackDamage(pdcDouble(dc, "skill_attack_damage", source.getSkillAttackDamage()));
        snapshot.setNormalMonsterDamage(pdcDouble(dc, "normal_monster_damage", source.getNormalMonsterDamage()));
        snapshot.setBossMonsterDamage(pdcDouble(dc, "boss_monster_damage", source.getBossMonsterDamage()));
        return new SkillDamageSnapshot(snapshot, WeaponType.BOW);
    }

    private double pdcDouble(PersistentDataContainer dc, String key, double fallback) {
        Double value = dc.get(new NamespacedKey(plugin, key), PersistentDataType.DOUBLE);
        return value == null ? fallback : value;
    }

    private void launchArrowRain(Player player, Location impact, int level, SkillDamageSnapshot snapshot) {
        World world = impact.getWorld();
        if (world == null)
            return;

        ActiveSkill skill = activeSkills.getOrDefault(STORM_POEM_ID, new StormPoemSkill());
        String castKey = nextCastKey(player);
        double percent = skill.damagePercent(level);
        int maxDamageHits = StormPoemSkill.maxDamageHits(level);
        AtomicInteger damageHits = new AtomicInteger();

        world.playSound(impact, Sound.ENTITY_ARROW_HIT_PLAYER, SoundCategory.PLAYERS, 0.75f, 1.55f);
        world.playSound(impact, Sound.ENTITY_GLOW_SQUID_AMBIENT, SoundCategory.PLAYERS, 0.65f, 1.75f);
        world.spawnParticle(Particle.GLOW, impact.clone().add(0.0, 0.25, 0.0), 18, 0.8, 0.25, 0.8, 0.02);

        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int wave = 0; wave < 10; wave++) {
            int arrowsThisWave = 3;
            int waveIndex = wave;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                for (int j = 0; j < arrowsThisWave; j++) {
                    Location start = randomArrowRainStart(impact, random);
                    launchSingleArrowRainArrow(player, world, start, impact.getY(), percent, castKey, snapshot,
                            damageHits, maxDamageHits);
                }
            }, waveIndex * 3L);
        }
    }

    private Location randomArrowRainStart(Location impact, ThreadLocalRandom random) {
        double angle = random.nextDouble(Math.PI * 2.0);
        double radius = Math.sqrt(random.nextDouble()) * 2.0;
        return impact.clone().add(
                Math.cos(angle) * radius,
                5.0 + random.nextDouble(0.0, 2.6),
                Math.sin(angle) * radius);
    }

    private void launchSingleArrowRainArrow(Player player, World world, Location start, double floorY, double percent,
            String castKey, SkillDamageSnapshot snapshot, AtomicInteger damageHits, int maxDamageHits) {
        if (player == null || !player.isOnline() || world == null || start == null)
            return;

        Vector down = new Vector(0.0, -1.0, 0.0);
        Arrow arrow = world.spawnArrow(start, down, 1.3f, 0.0f);
        arrow.setShooter(player);
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setDamage(0.0);
        arrow.setCritical(false);
        arrow.setGravity(false);
        arrow.setGlowing(true);
        arrow.setPierceLevel(127);
        arrow.setNoPhysics(true);
        arrow.addScoreboardTag("rpg_arrow_rain_arrow");
        alignFairyArrow(arrow, down);
        world.playSound(start, Sound.ENTITY_ARROW_SHOOT, SoundCategory.PLAYERS, 0.42f, 1.9f);

        new BukkitRunnable() {
            int ticks = 0;
            Location current = start.clone();
            final double speed = 0.58;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || arrow.isDead() || !arrow.isValid()) {
                    arrow.remove();
                    cancel();
                    return;
                }

                current.add(0.0, -speed, 0.0);
                arrow.teleport(current);
                arrow.setVelocity(down.clone().multiply(speed));
                alignFairyArrow(arrow, down);

                Location tail = current.clone().add(0.0, 0.34, 0.0);
                world.spawnParticle(Particle.ENCHANTED_HIT, tail, 2, 0.018, 0.018, 0.018, 0.01);
                if (ticks % 2 == 0) {
                    world.spawnParticle(Particle.CRIT, tail, 1, 0.02, 0.02, 0.02, 0.01);
                }

                LivingEntity hit = findArrowRainHit(player, current);
                if (hit != null) {
                    int previousHits = damageHits.getAndUpdate(value -> value < maxDamageHits ? value + 1 : value);
                    if (previousHits < maxDamageHits) {
                        applySkillDamage(player, hit, percent, castKey, STORM_POEM_ID, snapshot);
                    }
                    world.spawnParticle(Particle.GLOW, current, 8, 0.18, 0.18, 0.18, 0.02);
                    world.playSound(current, Sound.ENTITY_ARROW_HIT, SoundCategory.PLAYERS, 0.45f, 1.8f);
                    arrow.remove();
                    cancel();
                    return;
                }

                ticks++;
                if (ticks >= 22 || current.getY() <= floorY - 0.35) {
                    arrow.remove();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private LivingEntity findArrowRainHit(Player attacker, Location arrowLoc) {
        if (arrowLoc == null || arrowLoc.getWorld() == null)
            return null;

        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        Vector point = arrowLoc.toVector();

        for (LivingEntity le : arrowLoc.getWorld().getNearbyLivingEntities(arrowLoc, 0.75, 1.0, 0.75)) {
            if (!isValidSkillTarget(attacker, le))
                continue;
            if (!le.getBoundingBox().expand(0.6, 0.55, 0.6).contains(point))
                continue;

            double dist = le.getLocation().add(0.0, le.getHeight() * 0.5, 0.0).distanceSquared(arrowLoc);
            if (dist < bestDist) {
                best = le;
                bestDist = dist;
            }
        }

        return best;
    }

    public void applySkillDamage(Player attacker, LivingEntity target, double percent, String castKey, String skillId,
            SkillDamageSnapshot snapshot) {
        applySkillDamageInternal(attacker, target, percent, castKey, skillId, true, snapshot);
    }

    private void applySkillDamageInternal(Player attacker, LivingEntity target, double percent, String castKey,
            String skillId, boolean grantNormalSkillExp) {
        applySkillDamageInternal(attacker, target, percent, castKey, skillId, grantNormalSkillExp, null);
    }

    private void applySkillDamageInternal(Player attacker, LivingEntity target, double percent, String castKey,
            String skillId, boolean grantNormalSkillExp, SkillDamageSnapshot snapshot) {
        if (target instanceof Player playerTarget) {
            SkillDamageSnapshot effectiveSnapshot = snapshot != null ? snapshot : findSkillDamageSnapshot(castKey);
            PlayerState damageState = effectiveSnapshot != null && effectiveSnapshot.state() != null
                    ? effectiveSnapshot.state()
                    : plugin.getPlayerStateManager().getState(attacker.getUniqueId());
            if (damageState == null)
                return;

            double finalMultiplier = 1.0;
            WeaponType currentWeapon = effectiveSnapshot != null ? effectiveSnapshot.weaponType() : null;
            if (currentWeapon == null) {
                currentWeapon = WeaponType.fromItem(attacker.getInventory().getItemInMainHand());
            }
            if (currentWeapon != null) {
                finalMultiplier *= weaponMasteryBonus(attacker, currentWeapon);
            }

            Double minOverride = null;
            Double maxOverride = null;
            Double critOverride = null;
            Double critDamageOverride = null;
            Double accuracyOverride = null;
            if (effectiveSnapshot != null && effectiveSnapshot.state() != null) {
                minOverride = damageState.getFinalMinPower();
                maxOverride = damageState.getFinalMaxPower();
                critOverride = damageState.getCritChance();
                critDamageOverride = damageState.getCritDamage();
                accuracyOverride = damageState.getAccuracy();
            }

            if (plugin.getPvpZoneManager() != null) {
                boolean firstKnockback = tryConsumeSkillHitKnockback(castKey, playerTarget);
                Vector velocityBeforeHit = firstKnockback ? null : playerTarget.getVelocity().clone();
                boolean damaged = plugin.getPvpZoneManager().applySkillDamage(attacker, playerTarget, percent, true,
                        minOverride, maxOverride, critOverride, critDamageOverride, accuracyOverride, finalMultiplier);
                if (damaged && velocityBeforeHit != null) {
                    playerTarget.setVelocity(velocityBeforeHit);
                }
                if (!damaged && firstKnockback) {
                    releaseSkillHitKnockback(castKey, playerTarget);
                }
                if (damaged) {
                    tryTriggerGhostSpear(attacker, playerTarget, castKey, skillId);
                }
            }
            return;
        }

        if (IslandWorkerManager.isIslandWorker(target))
            return;

        String worldName = target.getWorld().getName();
        boolean trainingBot = TrainingBotManager.isTrainingTarget(target);

        if (!trainingBot && (worldName.equals("world") || worldName.equalsIgnoreCase("tutorial"))) {
            return;
        }
        if (plugin.getPetSystemManager() != null && plugin.getPetSystemManager().isSummonedPet(target)) {
            return;
        }

        MonsterInstance inst = plugin.getMonsterManager().getInstance(target);
        if (plugin.getPartyQuestManager() != null
                && plugin.getPartyQuestManager().handleInvalidDamageTarget(attacker, target)) {
            return;
        }
        if (handleInvalidBossChallengeTarget(attacker, target, inst))
            return;
        if (inst == null)
            return;

        PlayerState state = plugin.getPlayerStateManager().getState(attacker.getUniqueId());
        if (state == null)
            return;
        SkillDamageSnapshot effectiveSnapshot = snapshot != null ? snapshot : findSkillDamageSnapshot(castKey);
        PlayerState damageState = effectiveSnapshot != null && effectiveSnapshot.state() != null
                ? effectiveSnapshot.state()
                : state;

        MonsterStats monsterStats = inst.getStats();
        if (monsterStats == null)
            return;

        double preCriticalMultiplier = 1.0;

        // 활일 때 공속에 의한 추가 피해
        ActiveSkill usedSkill = activeSkills.get(skillId);
        if (usedSkill != null && usedSkill.weaponType() == WeaponType.BOW) {
            double bowBonusPercent = Math.max(0.0, (damageState.getAttackSpeed() - 100.0) / 3.0);
            preCriticalMultiplier *= 1.0 + (bowBonusPercent / 100.0);
        }

        double finalMultiplier = 1.0;
        WeaponType currentWeapon = effectiveSnapshot != null ? effectiveSnapshot.weaponType() : null;
        if (currentWeapon == null) {
            ItemStack handNow = attacker.getInventory().getItemInMainHand();
            currentWeapon = WeaponType.fromItem(handNow);
        }
        if (currentWeapon != null) {
            finalMultiplier *= weaponMasteryBonus(attacker, currentWeapon);
        }

        if (plugin.getSulfurTrainingCubeManager() != null) {
            plugin.getSulfurTrainingCubeManager().prepareForIncomingDamage(target);
        }
        PlayerMonsterDamageCalculator.Result result = PlayerMonsterDamageCalculator.calculate(
                damageState,
                monsterStats,
                PlayerMonsterDamageCalculator.Options.builder(PlayerMonsterDamageCalculator.DamageStat.SKILL_ATTACK)
                        .percent(percent)
                        .preCriticalMultiplier(preCriticalMultiplier)
                        .finalMultiplier(finalMultiplier)
                        .build());

        if (result.missed()) {
            spawnFloatingDamage(target, -10, false, skillId);
            return;
        }

        double dmg = result.damage();
        if (plugin.getBossChallengeManager() != null) {
            dmg = plugin.getBossChallengeManager().adjustBossChallengeIncomingDamage(target, dmg);
        }
        boolean critical = result.critical();
        SulfurTrainingCubeManager.CustomDamageResult sulfurDamage = plugin.getSulfurTrainingCubeManager() == null
                ? new SulfurTrainingCubeManager.CustomDamageResult(false, false, 0.0)
                : plugin.getSulfurTrainingCubeManager().handleCustomDamage(target, attacker, dmg, null);
        if (sulfurDamage.handled() && !sulfurDamage.accepted()) {
            return;
        }

        if (dmg > 0.0) {
            forceDismountPetRideOnDamage(attacker);
        }

        double curHp = monsterStats.getCurrentHp();
        inst.addDamageCapped(attacker.getUniqueId(), dmg, curHp);

        if (!trainingBot) {
            curHp -= dmg;
            if (curHp < 0)
                curHp = 0;
            monsterStats.setCurrentHp(curHp);
        }

        MonsterNameUtil.updateHpBar(target, monsterStats);

        if (dmg >= 1.0
                && monsterStats.isBoss()
                && plugin.getBossRegionManager() != null
                && plugin.getBossRegionManager().getRegionByEntity(target) != null
                && plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(
                    attacker,
                    org.y0x79min.rPG_Server.QuestManager.QuestAction.FIELD_BOSS_DAMAGE);
        }

        if (monsterStats.isBoss() && plugin.getBossChallengeManager() != null) {
            plugin.getBossChallengeManager().updateHpBarByEntity(target);
        }

        if (!sulfurDamage.handled()) {
            spawnFloatingDamage(target, dmg, critical, skillId);
        }

        if (!sulfurDamage.handled()) {
            target.playHurtAnimation(0f);
            if (tryConsumeSkillHitKnockback(castKey, target)) {
                applySkillHitKnockback(attacker, target, monsterStats);
            }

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

        if (!trainingBot && dmg >= 1.0) {
            retargetIdleMobToAttacker(target, attacker);
        }

        if (!trainingBot && curHp <= 0) {
            target.setHealth(0.0);
        }

        // 플레이어 스킬로 실제 1 이상 피해를 줬을 때만 펫 타깃 갱신.
        // 단, pet.skill.* 로 들어온 펫 데미지는 다시 펫 타깃 등록하지 않음.
        if (dmg >= 1.0
                && plugin.getPetSystemManager() != null
                && !isPetSkillSource(skillId)
                && !isFireEnchantBurnSource(skillId)
                && !isSGradeOffensiveGachaSource(skillId)) {
            plugin.getPetSystemManager().rememberPetTargetFromOwnerAttack(attacker, target);
        }

        if (dmg >= 1.0 && !isPetSkillSource(skillId) && !isFireEnchantBurnSource(skillId)) {
            if (tryConsumeAttackProcKey(castKey, "gacha.s.fairy_arrow", target)) {
                tryTriggerFairyArrow(attacker, target, skillId, percent, effectiveSnapshot);
            }
            if (tryConsumeAttackProcKey(castKey, "gacha.s.chain_lightning", target)) {
                tryTriggerChainLightning(attacker, target, skillId, percent, effectiveSnapshot);
            }
            tryTriggerGhostSpear(attacker, target, castKey, skillId);
        }

        if (grantNormalSkillExp) {
            grantSkillExpOncePerCast(attacker, inst, castKey, skillId);
        }
    }

    private SkillDamageSnapshot findSkillDamageSnapshot(String castKey) {
        if (castKey == null || castKey.isBlank())
            return null;

        SkillDamageSnapshot snapshot = skillDamageSnapshots.get(castKey);
        if (snapshot != null)
            return snapshot;

        int dot = castKey.indexOf('.');
        if (dot <= 0)
            return null;

        return skillDamageSnapshots.get(castKey.substring(0, dot));
    }

    public boolean tryConsumeGachaProcKey(String procKey, String gachaSkillId) {
        return tryConsumeAttackProcKey(procKey, gachaSkillId);
    }

    public boolean tryConsumeAttackProcKey(String procKey, String effectId) {
        return tryConsumeAttackProcKey(procKey, effectId, null);
    }

    public boolean tryConsumeAttackProcKey(String procKey, String effectId, Entity target) {
        if (procKey == null || procKey.isBlank() || effectId == null || effectId.isBlank())
            return true;

        String normalizedProcKey = normalizeAttackProcKey(procKey);
        String targetToken = target == null ? "" : ":" + target.getUniqueId();
        String key = normalizedProcKey + ":" + effectId + targetToken;
        boolean consumed = consumedGachaProcKeys.add(key);
        if (consumed) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> consumedGachaProcKeys.remove(key), 20L * 30L);
        }
        return consumed;
    }

    private String normalizeAttackProcKey(String procKey) {
        String trimmed = procKey == null ? "" : procKey.trim();
        int suffix = trimmed.indexOf('.');
        return suffix > 0 ? trimmed.substring(0, suffix) : trimmed;
    }

    private boolean applyFairyArrowSnapshotDamage(Player attacker, LivingEntity target, Arrow arrow) {
        if (target instanceof Player playerTarget) {
            if (plugin.getPvpZoneManager() == null)
                return false;
            PersistentDataContainer dc = arrow.getPersistentDataContainer();
            Double min = dc.get(new NamespacedKey(plugin, "atk_min"), PersistentDataType.DOUBLE);
            Double max = dc.get(new NamespacedKey(plugin, "atk_max"), PersistentDataType.DOUBLE);
            Double crit = dc.get(new NamespacedKey(plugin, "crit"), PersistentDataType.DOUBLE);
            Double critDmg = dc.get(new NamespacedKey(plugin, "crit_dmg"), PersistentDataType.DOUBLE);
            Double acc = dc.get(new NamespacedKey(plugin, "accuracy"), PersistentDataType.DOUBLE);
            return plugin.getPvpZoneManager().applySkillDamage(attacker, playerTarget, 100.0, true,
                    min, max, crit, critDmg, acc, 1.0);
        }

        if (IslandWorkerManager.isIslandWorker(target))
            return false;

        String worldName = target.getWorld().getName();
        boolean trainingBot = TrainingBotManager.isTrainingTarget(target);

        if (!trainingBot && (worldName.equals("world") || worldName.equalsIgnoreCase("tutorial"))) {
            return false;
        }
        if (plugin.getPetSystemManager() != null && plugin.getPetSystemManager().isSummonedPet(target)) {
            return false;
        }

        MonsterInstance inst = plugin.getMonsterManager().getInstance(target);
        if (handleInvalidBossChallengeTarget(attacker, target, inst))
            return false;
        if (inst == null)
            return false;

        PlayerState state = plugin.getPlayerStateManager().getState(attacker.getUniqueId());
        if (state == null)
            return false;

        MonsterStats monsterStats = inst.getStats();
        if (monsterStats == null)
            return false;

        PersistentDataContainer dc = arrow.getPersistentDataContainer();
        Double min = dc.get(new NamespacedKey(plugin, "atk_min"), PersistentDataType.DOUBLE);
        Double max = dc.get(new NamespacedKey(plugin, "atk_max"), PersistentDataType.DOUBLE);
        Double crit = dc.get(new NamespacedKey(plugin, "crit"), PersistentDataType.DOUBLE);
        Double critDmg = dc.get(new NamespacedKey(plugin, "crit_dmg"), PersistentDataType.DOUBLE);
        Double acc = dc.get(new NamespacedKey(plugin, "accuracy"), PersistentDataType.DOUBLE);

        if (plugin.getSulfurTrainingCubeManager() != null) {
            plugin.getSulfurTrainingCubeManager().prepareForIncomingDamage(target);
        }
        PlayerMonsterDamageCalculator.Result result = PlayerMonsterDamageCalculator.calculate(
                state,
                monsterStats,
                PlayerMonsterDamageCalculator.Options.builder(PlayerMonsterDamageCalculator.DamageStat.SKILL_ATTACK)
                        .statOverrides(min, max, crit, critDmg, acc)
                        .build());

        if (result.missed()) {
            spawnFloatingDamage(target, -10, false, "gacha.s.fairy_arrow");
            return false;
        }

        double dmg = result.damage();
        if (plugin.getBossChallengeManager() != null) {
            dmg = plugin.getBossChallengeManager().adjustBossChallengeIncomingDamage(target, dmg);
        }
        boolean critical = result.critical();
        SulfurTrainingCubeManager.CustomDamageResult sulfurDamage = plugin.getSulfurTrainingCubeManager() == null
                ? new SulfurTrainingCubeManager.CustomDamageResult(false, false, 0.0)
                : plugin.getSulfurTrainingCubeManager().handleCustomDamage(target, attacker, dmg, null);
        if (sulfurDamage.handled() && !sulfurDamage.accepted()) {
            return false;
        }

        if (dmg > 0.0) {
            forceDismountPetRideOnDamage(attacker);
        }

        double curHp = monsterStats.getCurrentHp();
        inst.addDamageCapped(attacker.getUniqueId(), dmg, curHp);

        if (!trainingBot) {
            curHp -= dmg;
            if (curHp < 0)
                curHp = 0;
            monsterStats.setCurrentHp(curHp);
        }

        MonsterNameUtil.updateHpBar(target, monsterStats);

        if (monsterStats.isBoss() && plugin.getBossChallengeManager() != null) {
            plugin.getBossChallengeManager().updateHpBarByEntity(target);
        }

        if (!sulfurDamage.handled()) {
            spawnFloatingDamage(target, dmg, critical, "gacha.s.fairy_arrow");
        }

        if (!sulfurDamage.handled()) {
            target.playHurtAnimation(0f);
            applySkillHitKnockback(attacker, target, monsterStats);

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

        if (!trainingBot && dmg >= 1.0) {
            retargetIdleMobToAttacker(target, attacker);
        }

        if (!trainingBot && curHp <= 0) {
            target.setHealth(0.0);
        }

        return dmg >= 1.0;
    }

    private boolean isPetSkillSource(String sourceSkillId) {
        return sourceSkillId != null && sourceSkillId.startsWith(PetSkillController.PET_DAMAGE_SOURCE_PREFIX);
    }

    private void forceDismountPetRideOnDamage(Player attacker) {
        if (attacker == null || plugin.getPetSystemManager() == null)
            return;
        if (plugin.getPetSystemManager().isPetRiding(attacker.getUniqueId())) {
            plugin.getPetSystemManager().forceDismountPet(attacker, true);
        }
    }

    private boolean isFireEnchantBurnSource(String sourceSkillId) {
        return sourceSkillId != null && sourceSkillId.startsWith(FIRE_ENCHANT_ID + ".burn");
    }

    private void retargetIdleMobToAttacker(LivingEntity target, Player attacker) {
        if (!(target instanceof Mob mob))
            return;
        if (attacker == null || !attacker.isOnline() || attacker.isDead())
            return;
        if (attacker.getGameMode() == GameMode.SPECTATOR)
            return;
        if (!target.isValid() || target.isDead())
            return;
        if (!target.getWorld().equals(attacker.getWorld()))
            return;

        LivingEntity current = mob.getTarget();
        if (current instanceof Player currentPlayer
                && currentPlayer.isOnline()
                && currentPlayer.isValid()
                && !currentPlayer.isDead()
                && currentPlayer.getGameMode() != GameMode.SPECTATOR)
            return;

        mob.setTarget(attacker);
    }

    private boolean isSGradeOffensiveGachaSource(String sourceSkillId) {
        return "gacha.s.sword_master".equals(sourceSkillId)
                || "gacha.s.fairy_arrow".equals(sourceSkillId)
                || "gacha.s.chain_lightning".equals(sourceSkillId);
    }

    private SkillDamageSnapshot createSkillDamageSnapshotFromOverrides(PlayerState source,
            Double min,
            Double max,
            Double crit,
            Double critDmg,
            Double accuracy) {
        if (source == null || min == null || max == null || crit == null || critDmg == null || accuracy == null) {
            return null;
        }

        PlayerState snapshot = new PlayerState(source.getPlayerId());
        snapshot.setLevel(source.getLevel());
        snapshot.setFinalMinPower(min);
        snapshot.setFinalMaxPower(max);
        snapshot.setCritChance(crit);
        snapshot.setCritDamage(critDmg);
        snapshot.setAccuracy(accuracy);
        snapshot.setAttackSpeed(source.getAttackSpeed());
        snapshot.setBasicAttackDamage(source.getBasicAttackDamage());
        snapshot.setSkillAttackDamage(source.getSkillAttackDamage());
        snapshot.setNormalMonsterDamage(source.getNormalMonsterDamage());
        snapshot.setBossMonsterDamage(source.getBossMonsterDamage());
        return new SkillDamageSnapshot(snapshot, null);
    }

    private double estimateSnapshotDamagePercent(PlayerState state, Double minOverride, Double maxOverride) {
        if (state == null || minOverride == null || maxOverride == null)
            return 100.0;
        double baseAvg = (state.getFinalMinPower() + state.getFinalMaxPower()) * 0.5;
        if (baseAvg <= 0.0)
            return 100.0;
        double overrideAvg = (Math.max(0.0, minOverride) + Math.max(0.0, maxOverride)) * 0.5;
        return Math.max(0.0, overrideAvg / baseAvg * 100.0);
    }

    private void applySkillHitKnockback(Player attacker, LivingEntity target, MonsterStats monsterStats) {
        if (attacker == null || target == null || monsterStats == null)
            return;
        if (!target.isValid() || target.isDead())
            return;
        if (monsterStats.isBoss())
            return;

        Vector direction = target.getLocation().toVector().subtract(attacker.getLocation().toVector());
        direction.setY(0.0);

        if (direction.lengthSquared() < 0.0001) {
            direction = attacker.getLocation().getDirection().clone();
            direction.setY(0.0);
        }

        if (direction.lengthSquared() < 0.0001)
            return;

        Vector knockback = direction.normalize().multiply(0.22);
        knockback.setY(0.08);
        target.setVelocity(knockback);
    }

    public boolean tryConsumeSkillHitKnockback(String castKey, LivingEntity target) {
        String key = skillHitKnockbackKey(castKey, target);
        if (key == null) {
            return true;
        }
        boolean consumed = consumedSkillKnockbackKeys.add(key);
        if (consumed) {
            Bukkit.getScheduler().runTaskLater(plugin, () -> consumedSkillKnockbackKeys.remove(key), 20L * 30L);
        }
        return consumed;
    }

    public void releaseSkillHitKnockback(String castKey, LivingEntity target) {
        String key = skillHitKnockbackKey(castKey, target);
        if (key != null) {
            consumedSkillKnockbackKeys.remove(key);
        }
    }

    private String skillHitKnockbackKey(String castKey, LivingEntity target) {
        if (castKey == null || castKey.isBlank() || target == null) {
            return null;
        }
        return normalizeAttackProcKey(castKey) + ":" + target.getUniqueId();
    }

    public double applyPetBasicDamage(Player attacker, LivingEntity target, double percent, String sourceId) {
        if (IslandWorkerManager.isIslandWorker(target))
            return 0.0;

        String worldName = target.getWorld().getName();
        boolean trainingBot = TrainingBotManager.isTrainingTarget(target);

        if (!trainingBot && (worldName.equals("world") || worldName.equalsIgnoreCase("tutorial"))) {
            return 0.0;
        }

        if (plugin.getPetSystemManager() != null && plugin.getPetSystemManager().isSummonedPet(target)) {
            return 0.0;
        }

        MonsterInstance inst = plugin.getMonsterManager().getInstance(target);
        if (plugin.getPartyQuestManager() != null
                && plugin.getPartyQuestManager().handleInvalidDamageTarget(attacker, target)) {
            return 0.0;
        }
        if (handleInvalidBossChallengeTarget(attacker, target, inst))
            return 0.0;
        if (inst == null)
            return 0.0;

        PlayerState state = plugin.getPlayerStateManager().getState(attacker.getUniqueId());
        if (state == null)
            return 0.0;

        MonsterStats monsterStats = inst.getStats();
        if (monsterStats == null)
            return 0.0;

        double finalMultiplier = Math.max(0.0, state.getPetDamagePercent()) / 100.0;
        ItemStack handNow = attacker.getInventory().getItemInMainHand();
        WeaponType currentWeapon = WeaponType.fromItem(handNow);
        if (currentWeapon != null) {
            finalMultiplier *= weaponMasteryBonus(attacker, currentWeapon);
        }

        if (plugin.getSulfurTrainingCubeManager() != null) {
            plugin.getSulfurTrainingCubeManager().prepareForIncomingDamage(target);
        }
        PlayerMonsterDamageCalculator.Result result = PlayerMonsterDamageCalculator.calculate(
                state,
                monsterStats,
                PlayerMonsterDamageCalculator.Options.builder(PlayerMonsterDamageCalculator.DamageStat.BASIC_ATTACK)
                        .percent(percent)
                        .finalMultiplier(finalMultiplier)
                        .lowerLevelDefenseReduction(2, 90)
                        .build());

        if (result.missed()) {
            spawnFloatingDamage(target, -10, false, sourceId);
            return 0.0;
        }

        double dmg = result.damage();
        if (plugin.getBossChallengeManager() != null) {
            dmg = plugin.getBossChallengeManager().adjustBossChallengeIncomingDamage(target, dmg);
        }
        boolean critical = result.critical();

        if (dmg <= 0.0) {
            return 0.0;
        }
        SulfurTrainingCubeManager.CustomDamageResult sulfurDamage = plugin.getSulfurTrainingCubeManager() == null
                ? new SulfurTrainingCubeManager.CustomDamageResult(false, false, 0.0)
                : plugin.getSulfurTrainingCubeManager().handleCustomDamage(target, attacker, dmg, null);
        if (sulfurDamage.handled() && !sulfurDamage.accepted()) {
            return 0.0;
        }

        double curHp = monsterStats.getCurrentHp();
        inst.addDamageCapped(attacker.getUniqueId(), dmg, curHp);

        if (!trainingBot) {
            curHp -= dmg;
            if (curHp < 0)
                curHp = 0;

            monsterStats.setCurrentHp(curHp);
        }

        MonsterNameUtil.updateHpBar(target, monsterStats);

        if (monsterStats.isBoss() && plugin.getBossChallengeManager() != null) {
            plugin.getBossChallengeManager().updateHpBarByEntity(target);
        }

        if (!sulfurDamage.handled()) {
            spawnFloatingDamage(target, dmg, critical, sourceId);
        }

        if (!sulfurDamage.handled()) {
            target.playHurtAnimation(0f);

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

            target.getWorld().playSound(target.getLocation(), hurtSound, 0.8f, 1.15f);
        }

        if (!trainingBot && dmg >= 1.0) {
            retargetIdleMobToAttacker(target, attacker);
        }

        if (!trainingBot && curHp <= 0) {
            target.setHealth(0.0);
        }

        // 중요:
        // 펫 공격은 새 펫 타깃 등록을 하지 않음.
        return dmg;
    }

    private boolean handleInvalidBossChallengeTarget(Player attacker, LivingEntity target, MonsterInstance inst) {
        return plugin.getBossChallengeManager() != null
                && plugin.getBossChallengeManager().handleInvalidDamageTarget(attacker, target, inst);
    }

    private boolean grantSkillExpOncePerCast(Player attacker, MonsterInstance inst, String castKey, String skillId) {
        if (!isFullExpHostileMonster(inst))
            return false;

        ActiveSkill skill = activeSkills.get(skillId);
        if (skill == null)
            return false;

        PlayerState st = plugin.getPlayerStateManager().getState(attacker.getUniqueId());
        if (st == null)
            return false;

        if (!MonsterLevelRange.isWithin(st, inst.getStats()))
            return false;

        int lv = st.getNormalSkillLevels().getOrDefault(skillId, 1);

        // 이미 최대레벨이면 경험치 지급 자체를 막음
        if (lv >= skill.maxLevel()) {
            st.getNormalSkillLevels().put(skillId, skill.maxLevel());
            st.getNormalSkillExp().put(skillId, 0);
            return false;
        }

        Set<UUID> rewarded = castRewardedPlayers.computeIfAbsent(castKey, k -> ConcurrentHashMap.newKeySet());
        if (!rewarded.add(attacker.getUniqueId()))
            return false;

        new BukkitRunnable() {
            @Override
            public void run() {
                castRewardedPlayers.remove(castKey);
            }
        }.runTaskLater(plugin, 60L);

        int exp = st.getNormalSkillExp().getOrDefault(skillId, 0) + 1;
        int need = normalSkillRequiredExp(lv);

        while (exp >= need && lv < skill.maxLevel()) {
            exp -= need;
            lv += 1;

            if (lv >= skill.maxLevel()) {
                exp = 0;
                break;
            }

            need = normalSkillRequiredExp(lv);
        }

        st.getNormalSkillLevels().put(skillId, lv);
        st.getNormalSkillExp().put(skillId, exp);

        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().onNormalSkillExpChanged(attacker);
        }
        return true;
    }

    public void grantNormalSkillExpOnProjectileHit(Player attacker, MonsterInstance inst, String castKey,
            String skillId) {
        if (attacker == null || inst == null || castKey == null || castKey.isBlank()
                || skillId == null || skillId.isBlank()) {
            return;
        }
        String rewardKey = attacker.getUniqueId() + ":" + castKey + ":" + skillId;
        if (!projectileSkillExpRewardedCasts.add(rewardKey)) {
            return;
        }
        if (!grantSkillExpOncePerCast(attacker, inst, castKey, skillId)) {
            projectileSkillExpRewardedCasts.remove(rewardKey);
            return;
        }
        Bukkit.getScheduler().runTaskLater(plugin, () -> projectileSkillExpRewardedCasts.remove(rewardKey), 20L * 30L);
    }

    private int normalSkillRequiredExp(int level) {
        int safeLevel = Math.max(1, level);
        if (safeLevel <= 10) {
            return safeLevel * 5;
        }
        return safeLevel * 100;
    }

    private boolean isFullExpHostileMonster(MonsterInstance inst) {
        if (inst == null || inst.getStats() == null || inst.getEntity() == null)
            return false;

        if (inst.getStats().isBoss())
            return true;

        LivingEntity entity = inst.getEntity();
        return entity instanceof Monster
                || entity instanceof IronGolem
                || entity instanceof Hoglin
                || entity instanceof Zoglin;
    }

    private String buildActiveSkillTooltip(ActiveSkill skill, int level) {
        StringBuilder sb = new StringBuilder();
        sb.append("§b").append(skill.displayName() + " §7Lv.§f" + level).append("\n");
        sb.append("§7").append(skill.description(level)).append("\n");
        sb.append("§7스킬 레벨 제한: §cLv.").append(skill.requiredPlayerLevel());

        return sb.toString();
    }

    private static final String MSG_SKILL_WEAPON_OFFHAND = "§c스킬 무기는 왼손에 장착할 수 없습니다.";

    private void sendOffhandBlockFeedback(Player p) {
        p.sendMessage(MSG_SKILL_WEAPON_OFFHAND);
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f, 0.7f);
    }

    private boolean isSlotMachineUseBlocked(Player p, boolean showMessage) {
        if (p == null || plugin.getSlotMachineManager() == null || !plugin.getSlotMachineManager().isInSession(p)) {
            return false;
        }
        if (showMessage) {
            p.sendActionBar(Component.text("슬롯머신 이용 중에는 스킬을 사용할 수 없습니다.", NamedTextColor.RED));
        }
        return true;
    }

    private String formatSec(long remainMs) {
        return String.format(Locale.US, "%.1f", remainMs / 1000.0) + "s";
    }

    private long getSkillCooldownRemain(UUID uuid, String skillId, long now) {
        long until = skillCooldowns.getOrDefault(uuid, Collections.emptyMap()).getOrDefault(skillId, 0L);
        return Math.max(0, until - now);
    }

    public long getGlobalSlotRemain(UUID uuid, SkillShortcutSlot slot, long now) {
        long until = globalSlotCooldowns.getOrDefault(uuid, Collections.emptyMap()).getOrDefault(slot, 0L);
        return Math.max(0, until - now);
    }

    private void setSkillCooldown(UUID uuid, String skillId, long until) {
        skillCooldowns.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>()).put(skillId, until);
    }

    private void setGlobalSlotCooldown(UUID uuid, SkillShortcutSlot slot, long until) {
        globalSlotCooldowns.computeIfAbsent(uuid, k -> new ConcurrentHashMap<>()).put(slot, until);
        plugin.getPlayerStateManager().getScoreboardManager().startCooldownTicker(uuid, slot, until);
        scheduleScoreboardRefreshAtCooldownEnd(uuid, until);
    }

    private void scheduleScoreboardRefreshAtCooldownEnd(UUID uuid, long until) {
        if (uuid == null || until <= 0L)
            return;
        long delayTicks = Math.max(1L, (long) Math.ceil((until - System.currentTimeMillis()) / 50.0));
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Player player = Bukkit.getPlayer(uuid);
            if (player == null || !player.isOnline())
                return;
            long now = System.currentTimeMillis();
            long last = lastCooldownEndScoreboardRefresh.getOrDefault(uuid, 0L);
            if (now - last < 250L)
                return;
            lastCooldownEndScoreboardRefresh.put(uuid, now);
            PlayerState state = plugin.getPlayerStateManager().getState(uuid);
            if (state != null) {
                plugin.getPlayerStateManager().getScoreboardManager().updateCooldownRows(player);
            }
        }, delayTicks);
    }

    private ComboWindow getValidComboWindow(UUID uuid, SkillShortcutSlot slot, String triggerSkillId, long now) {
        Map<SkillShortcutSlot, ComboWindow> map = comboWindows.get(uuid);
        if (map == null)
            return null;

        ComboWindow window = map.get(slot);
        if (window == null)
            return null;

        if (window.untilMillis() <= now) {
            map.remove(slot);
            if (map.isEmpty()) {
                comboWindows.remove(uuid);
            }
            return null;
        }

        if (!window.triggerSkillId().equals(triggerSkillId))
            return null;
        return window;
    }

    private void clearComboWindow(UUID uuid, SkillShortcutSlot slot) {
        Map<SkillShortcutSlot, ComboWindow> map = comboWindows.get(uuid);
        if (map == null)
            return;
        map.remove(slot);
        if (map.isEmpty()) {
            comboWindows.remove(uuid);
        }
    }

    public ItemStack getActiveSkillTriggerItem(Player player) {
        if (player == null)
            return null;
        ItemStack item = activeSkillTriggerItems.get(player.getUniqueId());
        return item == null ? null : item.clone();
    }

    private void rememberActiveSkillTriggerItem(UUID uuid, ItemStack item) {
        if (uuid == null || item == null || item.getType().isAir()) {
            if (uuid != null) {
                activeSkillTriggerItems.remove(uuid);
            }
            return;
        }
        activeSkillTriggerItems.put(uuid, item.clone());
    }

    private void clearActiveSkillTriggerItem(UUID uuid) {
        if (uuid != null) {
            activeSkillTriggerItems.remove(uuid);
        }
    }

    private String getCurrentShortcutSkillId(Player player, SkillShortcutSlot slot) {
        if (player == null || slot == null)
            return null;
        WeaponType weaponType = getCurrentWeaponType(player.getInventory().getItemInMainHand());
        if (weaponType == null)
            return null;
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return null;
        return state.getSkillShortcuts().get(slot.key(weaponType));
    }

    // ===== ScoreboardManager용 브릿지 메서드 =====

    public long getRemainingComboMillis(Player player, SkillShortcut slot) {
        SkillShortcutSlot converted = convertShortcut(slot);
        if (converted == null)
            return 0L;

        long now = System.currentTimeMillis();
        String currentSkillId = getCurrentShortcutSkillId(player, converted);
        ComboWindow window = getValidComboWindow(player.getUniqueId(), converted, currentSkillId, now);
        if (window == null)
            return 0L;
        return Math.max(0L, window.untilMillis() - now);
    }

    public String getRemainingComboText(Player player, SkillShortcut slot) {
        long remainMs = getRemainingComboMillis(player, slot);
        if (remainMs <= 0L)
            return "";
        return roundedSecondText(remainMs);
    }

    public long getRemainingCooldownMillis(Player player, SkillShortcut slot) {
        if (slot == SkillShortcut.R && enhancedToolHasteSpec(player) != null) {
            return getEnhancedToolHasteCooldownRemain(player.getUniqueId(), System.currentTimeMillis());
        }

        SkillShortcutSlot converted = convertShortcut(slot);
        if (converted == null)
            return 0L;
        long now = System.currentTimeMillis();
        long globalRemain = getGlobalSlotRemain(player.getUniqueId(), converted, now);
        String currentSkillId = getCurrentShortcutSkillId(player, converted);
        if (currentSkillId == null || currentSkillId.isBlank()) {
            return globalRemain;
        }
        long skillRemain = getSkillCooldownRemain(player.getUniqueId(), currentSkillId, now);
        ActiveSkill currentSkill = activeSkills.get(currentSkillId);
        if (currentSkill != null && !currentSkill.usesSharedShortcutCooldown()) {
            return skillRemain;
        }
        return Math.max(globalRemain, skillRemain);
    }

    public String getRemainingCooldownText(Player player, SkillShortcut slot) {
        long remainMs = getRemainingCooldownMillis(player, slot);
        if (remainMs <= 0L)
            return "";

        long remainSec = roundedSeconds(remainMs);
        if (remainSec <= 100L) {
            return remainSec + "s";
        }

        long remainMin = (long) Math.ceil(remainSec / 60.0);
        return remainMin + "m";
    }

    private long roundedSeconds(long remainMs) {
        return Math.max(1L, Math.round(remainMs / 1000.0));
    }

    private String roundedSecondText(long remainMs) {
        return roundedSeconds(remainMs) + "s";
    }

    public boolean hasAnyScoreboardCooldown(Player player) {
        if (player == null)
            return false;
        for (SkillShortcut slot : SkillShortcut.values()) {
            if (getRemainingComboMillis(player, slot) > 0L || getRemainingCooldownMillis(player, slot) > 0L) {
                return true;
            }
        }
        return false;
    }

    private SkillShortcutSlot convertShortcut(SkillShortcut slot) {
        if (slot == null)
            return null;
        return switch (slot) {
            case L -> SkillShortcutSlot.LEFT_CLICK;
            case R -> SkillShortcutSlot.RIGHT_CLICK;
            case SL -> SkillShortcutSlot.SHIFT_LEFT_CLICK;
            case SR -> SkillShortcutSlot.SHIFT_RIGHT_CLICK;
            case Q -> SkillShortcutSlot.DROP_KEY;
            case F -> SkillShortcutSlot.SWAP_HAND_KEY;
        };
    }

    private SkillShortcutSlot toSlot(Action action, boolean sneak) {
        if (action == Action.LEFT_CLICK_AIR || action == Action.LEFT_CLICK_BLOCK) {
            return sneak ? SkillShortcutSlot.SHIFT_LEFT_CLICK : SkillShortcutSlot.LEFT_CLICK;
        }
        if (action == Action.RIGHT_CLICK_AIR || action == Action.RIGHT_CLICK_BLOCK) {
            return sneak ? SkillShortcutSlot.SHIFT_RIGHT_CLICK : SkillShortcutSlot.RIGHT_CLICK;
        }
        return null;
    }

    private WeaponType getCurrentWeaponType(ItemStack item) {
        return WeaponType.fromItem(item);
    }

    private String weaponTypeName(WeaponType type) {
        return type.displayNameKo();
    }

    public boolean canRegisterDropKeySkill(ItemStack item) {
        WeaponType weaponType = getCurrentWeaponType(item);
        if (weaponType == null)
            return false;

        return isSlotAllowedForWeapon(weaponType, SkillShortcutSlot.DROP_KEY);
    }

    public boolean hasAssignedDropKeySkill(Player p, ItemStack item) {
        return hasAssignedShortcutSkill(p, SkillShortcutSlot.DROP_KEY, item);
    }

    public boolean tryUseDropKeySkill(Player p, ItemStack triggerItem) {
        if (p == null || triggerItem == null || triggerItem.getType().isAir()) {
            return false;
        }

        ItemStack usedItem = triggerItem.clone();

        if (!hasAssignedShortcutSkill(p, SkillShortcutSlot.DROP_KEY, usedItem)) {
            return false;
        }

        boolean used = tryActivateShortcutSkill(
                p,
                SkillShortcutSlot.DROP_KEY,
                false,
                true,
                true,
                usedItem);

        if (!used) {
            return false;
        }

        suppressLeftClickAfterDropKey(p);
        return true;
    }

    @EventHandler(ignoreCancelled = false, priority = EventPriority.HIGHEST)
    public void onUseSwapHandSkill(PlayerSwapHandItemsEvent e) {
        Player p = e.getPlayer();

        if (p.isSneaking()) {
            return;
        }
        boolean used = tryActivateShortcutSkill(
                p,
                SkillShortcutSlot.SWAP_HAND_KEY,
                false,
                true,
                true);

        if (used) {
            e.setCancelled(true);
            return;
        }

        ItemStack main = e.getMainHandItem();
        ItemStack off = e.getOffHandItem();

        if (isSkillWeapon(main) || isSkillWeapon(off)) {
            e.setCancelled(true);
            sendOffhandBlockFeedback(p);
        }
    }

    private Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text);
    }

    private static final String FLOATING_DAMAGE_TAG = "rpg_floating_damage";
    private final Map<UUID, List<FloatingDamageState>> floatingDamagesByTarget = new ConcurrentHashMap<>();
    private static final double FLOATING_DAMAGE_STACK_PADDING = 0.0;

    private void spawnFloatingDamage(LivingEntity target, double damage, boolean critical, String skillId) {
        spawnFloatingDamage(target, damage, critical, skillId, 0.0);
    }

    public void spawnFloatingDamage(LivingEntity target, double damage, boolean critical, String skillId,
            double specialAttackPercent) {
        if (target == null || !target.isValid())
            return;

        Location hit = target.getLocation().add(0, target.getHeight() * 0.8, 0);
        boolean basicAttack = "basic_attack".equals(skillId) || "pvp_damage".equals(skillId);
        if ("normal.piercing_shot".equals(skillId)) {
            target.getWorld().spawnParticle(Particle.END_ROD, hit, 8, 0.16, 0.16, 0.16, 0.01);
            target.getWorld().spawnParticle(Particle.ELECTRIC_SPARK, hit, 6, 0.12, 0.12, 0.12, 0.02);
            target.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, hit, 3, 0.12, 0.1, 0.12, 0.0);
        } else if (!basicAttack) {
            target.getWorld().spawnParticle(Particle.CRIT, hit, 6, 0.2, 0.2, 0.2, 0.0);
            target.getWorld().spawnParticle(Particle.DAMAGE_INDICATOR, hit, 4, 0.15, 0.1, 0.15, 0.0);
            target.getWorld().spawnParticle(Particle.SWEEP_ATTACK,
                    target.getLocation().add(0, target.getHeight() * 0.7, 0),
                    1, 0.0, 0.0, 0.0, 0.0);
        }

        long now = System.currentTimeMillis();
        UUID targetId = target.getUniqueId();
        double visualHeight = getEffectiveFloatingDamageVisualHeight(damage, critical, specialAttackPercent);
        Location spawnLocation = target.getLocation().add(0, Math.max(0.7, target.getHeight() * 1.1), 0);

        List<FloatingDamageState> states = floatingDamagesByTarget.computeIfAbsent(
                targetId,
                k -> Collections.synchronizedList(new ArrayList<>()));

        synchronized (states) {
            double lowerY = spawnLocation.getY();
            double lowerHeight = visualHeight;
            ListIterator<FloatingDamageState> it = states.listIterator(states.size());
            while (it.hasPrevious()) {
                FloatingDamageState previous = it.previous();

                if (!hasValidFloatingDamageDisplay(previous)) {
                    it.remove();
                    continue;
                }

                double currentY = getFloatingDamageDisplayY(previous);
                if (!Double.isFinite(currentY)) {
                    it.remove();
                    continue;
                }

                double requiredY = lowerY
                        + (lowerHeight + previous.visualHeight()) * 0.5
                        + FLOATING_DAMAGE_STACK_PADDING;
                double extraUp = Math.max(0.0, requiredY - currentY);
                if (extraUp > 0.0) {
                    moveFloatingDamageDisplays(previous, 0.0, extraUp, 0.0);
                    currentY = requiredY;
                }

                lowerY = currentY;
                lowerHeight = previous.visualHeight();
            }

            if (states.isEmpty()) {
                floatingDamagesByTarget.remove(targetId);
            }
        }

        int shown = (int) Math.round(damage);
        double upPerTick = 0.055;
        float scaleValue = critical ? 1.8f : 1.4f;

        Component text = floatingDamageText(damage, shown, critical, skillId, specialAttackPercent);
        TextDisplay solidDisplay = spawnFloatingDamageDisplay(spawnLocation, text, critical, false);
        TextDisplay seeThroughDisplay = spawnFloatingDamageDisplay(spawnLocation, text, critical, true);
        FloatingDamageState newState = new FloatingDamageState(
                solidDisplay,
                seeThroughDisplay,
                now,
                upPerTick,
                visualHeight,
                scaleValue);

        List<FloatingDamageState> list = floatingDamagesByTarget.computeIfAbsent(
                targetId,
                k -> Collections.synchronizedList(new ArrayList<>()));
        synchronized (list) {
            list.add(newState);
        }

        new BukkitRunnable() {
            int lived = 0;

            @Override
            public void run() {
                if (!hasValidFloatingDamageDisplay(newState)) {
                    removeFloatingDamageState(targetId, newState);
                    cancel();
                    return;
                }

                double swayX = ThreadLocalRandom.current().nextDouble(-0.01, 0.01);
                double swayZ = ThreadLocalRandom.current().nextDouble(-0.01, 0.01);
                moveFloatingDamageDisplays(newState, swayX, upPerTick, swayZ);

                lived++;
                if (lived >= 40) {
                    removeFloatingDamageState(targetId, newState);
                    removeFloatingDamageDisplays(newState);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private TextDisplay spawnFloatingDamageDisplay(Location location, Component text, boolean critical,
            boolean seeThrough) {
        return location.getWorld().spawn(location.clone(), TextDisplay.class, td -> {
            td.addScoreboardTag(FLOATING_DAMAGE_TAG);
            td.setPersistent(false);
            td.text(text);
            td.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
            td.setShadowed(true);
            td.setSeeThrough(seeThrough);
            td.setAlignment(TextDisplay.TextAlignment.CENTER);
            td.setLineWidth(120);
            float scale = critical ? 1.8f : 1.4f;
            td.setTransformation(new Transformation(
                    new Vector3f(0, 0, 0), new Quaternionf(),
                    new Vector3f(scale, scale, scale), new Quaternionf()));
        });
    }

    private Component floatingDamageText(double damage, int shown, boolean critical, String skillId,
            double specialAttackPercent) {
        boolean petDamage = skillId != null && skillId.startsWith("pet");
        String prefix = petDamage ? "§a🐤 " : "";
        double specialMultiplier = 1.0 + Math.max(0.0, specialAttackPercent) / 100.0;

        if (damage == -10)
            return legacy(prefix + "§l§3회피!");
        if (specialAttackPercent > 0.0 && critical) {
            return legacy(prefix + "§3☆Bonus §l§9x"
                    + String.format(Locale.US, "%.1f", specialMultiplier)
                    + "\n§l§6☆ §4-" + shown);
        }
        if (specialAttackPercent > 0.0) {
            return legacy(prefix + "§3Bonus §l§9x"
                    + String.format(Locale.US, "%.1f", specialMultiplier)
                    + "\n§c-" + shown);
        }
        if (critical)
            return legacy(prefix + "§l§6☆ §4-" + shown);
        return legacy(prefix + "§c-" + shown);
    }

    private boolean hasValidFloatingDamageDisplay(FloatingDamageState state) {
        return state != null
                && (isValidFloatingDamageDisplay(state.solidDisplay())
                        || isValidFloatingDamageDisplay(state.seeThroughDisplay()));
    }

    private boolean isValidFloatingDamageDisplay(TextDisplay display) {
        return display != null && display.isValid() && !display.isDead();
    }

    private double getFloatingDamageDisplayY(FloatingDamageState state) {
        if (isValidFloatingDamageDisplay(state.solidDisplay()))
            return state.solidDisplay().getLocation().getY();
        if (isValidFloatingDamageDisplay(state.seeThroughDisplay()))
            return state.seeThroughDisplay().getLocation().getY();
        return Double.NaN;
    }

    private void moveFloatingDamageDisplays(FloatingDamageState state, double x, double y, double z) {
        if (isValidFloatingDamageDisplay(state.solidDisplay()))
            state.solidDisplay().teleport(state.solidDisplay().getLocation().add(x, y, z));
        if (isValidFloatingDamageDisplay(state.seeThroughDisplay()))
            state.seeThroughDisplay().teleport(state.seeThroughDisplay().getLocation().add(x, y, z));
    }

    private void removeFloatingDamageDisplays(FloatingDamageState state) {
        if (state == null)
            return;
        if (isValidFloatingDamageDisplay(state.solidDisplay()))
            state.solidDisplay().remove();
        if (isValidFloatingDamageDisplay(state.seeThroughDisplay()))
            state.seeThroughDisplay().remove();
    }

    private void clearFloatingDamageDisplays() {
        for (List<FloatingDamageState> list : new ArrayList<>(floatingDamagesByTarget.values())) {
            if (list == null)
                continue;

            synchronized (list) {
                for (FloatingDamageState state : new ArrayList<>(list)) {
                    removeFloatingDamageDisplays(state);
                }
                list.clear();
            }
        }

        floatingDamagesByTarget.clear();
        removeTaggedFloatingDamageDisplays();
    }

    private void removeTaggedFloatingDamageDisplays() {
        for (World world : Bukkit.getWorlds()) {
            for (TextDisplay display : world.getEntitiesByClass(TextDisplay.class)) {
                if (display.getScoreboardTags().contains(FLOATING_DAMAGE_TAG)) {
                    display.remove();
                }
            }
        }
    }

    private void removeFloatingDamageState(UUID targetId, FloatingDamageState targetState) {
        List<FloatingDamageState> list = floatingDamagesByTarget.get(targetId);
        if (list == null)
            return;

        synchronized (list) {
            list.removeIf(state -> state == targetState || !hasValidFloatingDamageDisplay(state));
            if (list.isEmpty()) {
                floatingDamagesByTarget.remove(targetId);
            }
        }
    }

    private double getFloatingDamageVisualHeight(double damage, boolean critical, double specialAttackPercent) {
        if (damage == -10) {
            return 0.34;
        }
        if (specialAttackPercent > 0.0) {
            return critical ? 0.70 : 0.68;
        }
        return critical ? 0.40 : 0.38;
    }

    private double getEffectiveFloatingDamageVisualHeight(double damage, boolean critical,
            double specialAttackPercent) {
        double height = getFloatingDamageVisualHeight(damage, critical, specialAttackPercent);
        return critical && damage != -10 ? height * 1.3 : height;
    }

    private record FloatingDamageState(
            TextDisplay solidDisplay,
            TextDisplay seeThroughDisplay,
            long spawnAtMillis,
            double upPerTick,
            double visualHeight,
            float scale) {
    }

    private record DrawResult(
            GachaSkillDefinition definition,
            int beforeLv,
            int beforeExp,
            int afterLv,
            int afterExp,
            boolean levelUp) {
    }

    private record GachaProgress(
            int level,
            int exp,
            boolean levelUp) {
    }

    private enum SkillManageMainTab {
        GACHA,
        SWORD,
        BOW,
        WAND,
        SPEAR,
        MACE,
        SHIELD
    }

    private record ParryState(
            long untilMillis,
            double radius,
            double damagePercent,
            String skillId,
            SkillShortcutSlot slot) {
    }

    private void startBowChargeMonitor(Player player) {
        if (player == null || !player.isOnline())
            return;

        UUID uuid = player.getUniqueId();
        BowChargeState existing = bowChargeStates.get(uuid);
        if (existing != null && existing.monitoring) {
            return;
        }

        BowChargeState state = new BowChargeState();
        state.monitoring = true;
        bowChargeStates.put(uuid, state);

        new BukkitRunnable() {
            @Override
            public void run() {
                BowChargeState current = bowChargeStates.get(uuid);
                if (current != state) {
                    cancel();
                    return;
                }

                if (!player.isOnline() || player.isDead()) {
                    bowChargeStates.remove(uuid);
                    cancel();
                    return;
                }

                if (!isUsingActiveBowLikeItem(player) && !state.firing) {
                    bowChargeStates.remove(uuid);
                    cancel();
                    return;
                }

                tickStormPoemWhileCharging(player, state);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private boolean isUsingActiveBowLikeItem(Player player) {
        if (player == null)
            return false;

        ItemStack hand = player.getInventory().getItemInMainHand();
        if (WeaponType.fromItem(hand) != WeaponType.BOW)
            return false;

        boolean handRaised = false;
        try {
            Object result = player.getClass().getMethod("isHandRaised").invoke(player);
            handRaised = result instanceof Boolean b && b;
        } catch (ReflectiveOperationException ignored) {
        }

        if (!handRaised) {
            try {
                Object result = player.getClass().getMethod("getHandRaisedTime").invoke(player);
                if (result instanceof Number n) {
                    handRaised = n.intValue() > 0;
                }
            } catch (ReflectiveOperationException ignored) {
            }
        }

        if (!handRaised)
            return false;

        try {
            Object result = player.getClass().getMethod("getActiveItem").invoke(player);
            if (result instanceof ItemStack active && active.getType() != Material.AIR) {
                return WeaponType.fromItem(active) == WeaponType.BOW;
            }
        } catch (ReflectiveOperationException ignored) {
        }

        return true;
    }

    private void tickStormPoemWhileCharging(Player player, BowChargeState state) {
        ActiveSkill skill = activeSkills.get(STORM_POEM_ID);
        if (skill == null)
            return;

        PlayerState st = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (st == null)
            return;

        ensureNormalSkillEntries(st);
        if (!st.isSecondJobCompleted() || !st.isNormalSkillEnabled(STORM_POEM_ID) || isActiveSkillLocked(st, skill)) {
            if (state.firing) {
                finishStormPoemCycle(player, state, true);
            }
            return;
        }

        long now = System.currentTimeMillis();
        if (getSkillCooldownRemain(player.getUniqueId(), STORM_POEM_ID, now) > 0) {
            return;
        }

        if (!state.firing) {
            state.firing = true;
            state.windupTicks = STORM_START_DELAY_TICKS;
            state.intervalTicks = 0;
            state.shotsFired = 0;
            state.level = st.getNormalSkillLevels().getOrDefault(STORM_POEM_ID, 1);
            state.castKey = nextCastKey(player);
            state.snapshot = createSkillDamageSnapshot(player);
            player.getWorld().playSound(player.getLocation(), Sound.ITEM_CROSSBOW_LOADING_START, SoundCategory.PLAYERS,
                    0.75f, 1.45f);
            if (plugin.getQuestManager() != null) {
                plugin.getQuestManager().onNormalSkillUsed(player, skill.requiredPlayerLevel());
            }
        }

        if (state.windupTicks > 0) {
            state.windupTicks--;
            spawnStormChargeParticles(player);
            return;
        }

        if (state.intervalTicks > 0) {
            state.intervalTicks--;
            return;
        }

        launchStormPoemArrow(player, state);
        state.shotsFired++;
        state.intervalTicks = STORM_FIRE_INTERVAL_TICKS - 1;

        if (state.shotsFired >= STORM_MAX_ARROWS) {
            finishStormPoemCycle(player, state, true);
        }
    }

    private void finishStormPoemCycle(Player player, BowChargeState state, boolean applyCooldown) {
        if (player == null || state == null)
            return;

        if (applyCooldown && state.firing) {
            ActiveSkill skill = activeSkills.get(STORM_POEM_ID);
            int level = Math.max(1, state.level);
            long now = System.currentTimeMillis();
            PlayerState playerState = plugin.getPlayerStateManager().getState(player.getUniqueId());
            double cooldown = skill == null ? 10.0
                    : effectiveSkillCooldownSeconds(player, playerState, skill, level);
            long endAt = now + Math.round(cooldown * 1000.0);
            setSkillCooldown(player.getUniqueId(), STORM_POEM_ID, endAt);
        }

        state.firing = false;
        state.windupTicks = 0;
        state.intervalTicks = 0;
        state.shotsFired = 0;
        state.castKey = null;
        state.snapshot = null;
    }

    private void spawnStormChargeParticles(Player player) {
        Location eye = player.getEyeLocation();
        Vector dir = eye.getDirection().normalize();
        Location point = eye.clone().add(dir.clone().multiply(0.85)).add(0.0, -0.12, 0.0);
        player.getWorld().spawnParticle(Particle.CRIT, point, 3, 0.08, 0.08, 0.08, 0.05);
        player.getWorld().spawnParticle(Particle.GLOW, point, 1, 0.04, 0.04, 0.04, 0.0);
    }

    private void launchStormPoemArrow(Player player, BowChargeState state) {
        if (player == null || state == null)
            return;

        Location eye = player.getEyeLocation().clone();
        Vector dir = eye.getDirection().normalize();
        Location start = eye.clone().add(dir.clone().multiply(0.85)).add(0.0, -0.10, 0.0);
        World world = player.getWorld();
        ++state.arrowSeq;
        String hitCastKey = state.castKey == null ? nextCastKey(player) : state.castKey;
        double percent = activeSkills.getOrDefault(STORM_POEM_ID, new StormPoemSkill()).damagePercent(state.level);

        Arrow arrow = world.spawnArrow(start, dir, 2.9f, 0.0f);
        arrow.setShooter(player);
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setDamage(0.0);
        arrow.setCritical(false);
        arrow.setGravity(false);
        arrow.setPierceLevel(127);
        arrow.setNoPhysics(true);
        arrow.addScoreboardTag("rpg_storm_poem_arrow");
        alignFairyArrow(arrow, dir);
        world.playSound(start, Sound.ENTITY_ARROW_SHOOT, SoundCategory.PLAYERS, 0.55f, 1.85f);

        new BukkitRunnable() {
            int ticks = 0;
            Location current = start.clone();
            final double speed = 1.65;
            final Set<UUID> hitTargets = new HashSet<>();

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || arrow.isDead() || !arrow.isValid()) {
                    arrow.remove();
                    cancel();
                    return;
                }

                ticks++;
                current.add(dir.clone().multiply(speed));
                arrow.teleport(current);
                arrow.setVelocity(dir.clone().multiply(speed));
                alignFairyArrow(arrow, dir);
                world.spawnParticle(Particle.CRIT, current, 2, 0.04, 0.04, 0.04, 0.01);

                for (LivingEntity target : findSkillTargets(player, current, 0.95)) {
                    if (!hitTargets.add(target.getUniqueId()))
                        continue;
                    applySkillDamage(player, target, percent, hitCastKey, STORM_POEM_ID, state.snapshot);
                    target.getWorld().spawnParticle(Particle.SWEEP_ATTACK, target.getLocation().add(0, 1.0, 0), 1, 0.15,
                            0.15, 0.15, 0.0);
                    arrow.remove();
                    cancel();
                    return;
                }

                if (ticks >= 24 || current.distanceSquared(start) >= 36.0 * 36.0) {
                    arrow.remove();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    public double effectiveSkillCooldownSeconds(Player player, PlayerState state, ActiveSkill skill, int level) {
        double cooldown = skill == null ? 0.0 : skill.cooldownSeconds(player, state, level);
        if (state != null) {
            cooldown -= Math.max(0.0, Math.min(10.0, state.getSkillCooldownReductionSeconds()));
        }
        return skill == null ? Math.max(0.0, cooldown) : Math.max(1.0, cooldown);
    }

    public int effectiveSkillRecoveryTicks(Player player, PlayerState state, ActiveSkill skill, int level) {
        return Math.max(0, skill == null ? 0 : skill.recoveryTicks(level));
    }

    public int getEnabledMaceElectricLevel(Player player) {
        if (player == null)
            return 0;

        ActiveSkill skill = activeSkills.get(MaceElectricSkill.ID);
        if (!(skill instanceof MaceElectricSkill))
            return 0;

        PlayerState st = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (st == null)
            return 0;

        if (!st.isThirdJobCompleted() || !st.isNormalSkillEnabled(MaceElectricSkill.ID) || isActiveSkillLocked(st, skill))
            return 0;
        if (st.getLevel() < skill.requiredPlayerLevel())
            return 0;
        if (st.getNormalSkillLevels().getOrDefault(FallingEnhancementSkill.ID, 1)
                < MaceElectricSkill.REQUIRED_FALLING_ENHANCEMENT_LEVEL)
            return 0;

        return Math.max(1, st.getNormalSkillLevels().getOrDefault(MaceElectricSkill.ID, 1));
    }

    public int getEnabledFireEnchantLevel(Player player) {
        if (player == null)
            return 0;
        if (getCurrentWeaponType(player.getInventory().getItemInMainHand()) != WeaponType.WAND)
            return 0;

        ActiveSkill skill = activeSkills.get(FIRE_ENCHANT_ID);
        if (skill == null)
            return 0;

        PlayerState st = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (st == null)
            return 0;

        ensureNormalSkillEntries(st);
        if (!st.isSecondJobCompleted() || !st.isNormalSkillEnabled(FIRE_ENCHANT_ID) || isActiveSkillLocked(st, skill)) {
            return 0;
        }

        return Math.max(1, st.getNormalSkillLevels().getOrDefault(FIRE_ENCHANT_ID, 1));
    }

    public boolean tryReserveFireEnchantProc(Player player, double additionalManaCost) {
        if (player == null) {
            return false;
        }

        if (getCurrentWeaponType(player.getInventory().getItemInMainHand()) != WeaponType.WAND) {
            return false;
        }

        ActiveSkill skill = activeSkills.get(FIRE_ENCHANT_ID);
        if (skill == null) {
            return false;
        }

        PlayerState st = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (st == null) {
            return false;
        }

        ensureNormalSkillEntries(st);

        if (!st.isSecondJobCompleted()) {
            return false;
        }

        if (!st.isNormalSkillEnabled(FIRE_ENCHANT_ID)) {
            return false;
        }

        if (isActiveSkillLocked(st, skill)) {
            return false;
        }

        int level = Math.max(1, st.getNormalSkillLevels().getOrDefault(FIRE_ENCHANT_ID, 1));

        // 일반 마나탄 MP는 이미 스킬 발동 과정에서 빠진 뒤임.
        // 추가 MP가 부족하면 화염부여는 발동하지 않고 일반 마나탄만 나감.
        if (st.getCurrentMana() < additionalManaCost) {
            return false;
        }

        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();

        // 별도 쿨맵을 쓰지 않고 화염부여 ActiveSkill의 기존 쿨타임을 그대로 사용함.
        if (getSkillCooldownRemain(uuid, FIRE_ENCHANT_ID, now) > 0) {
            return false;
        }

        st.setCurrentMana(st.getCurrentMana() - additionalManaCost);
        plugin.getPlayerStateManager().sendStatusActionBarMpDelta(player,
                "§b§l-" + (int) Math.round(additionalManaCost));
        plugin.getPlayerStateManager().triggerManaRegenBlockEffect(player);
        refreshScoreboard(player, st);

        long endAt = now + Math.round(effectiveSkillCooldownSeconds(player, st, skill, level) * 1000.0);
        setSkillCooldown(uuid, FIRE_ENCHANT_ID, endAt);

        return true;
    }

    public int getEnabledFrostEnchantLevel(Player player) {
        if (player == null)
            return 0;

        ActiveSkill skill = activeSkills.get(FROST_ENCHANT_ID);
        if (skill == null)
            return 0;

        PlayerState st = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (st == null)
            return 0;

        ensureNormalSkillEntries(st);
        if (!st.isThirdJobCompleted() || !st.isNormalSkillEnabled(FROST_ENCHANT_ID) || isActiveSkillLocked(st, skill))
            return 0;

        return Math.max(1, st.getNormalSkillLevels().getOrDefault(FROST_ENCHANT_ID, 1));
    }

    public boolean tryReserveFrostEnchantProc(Player player, double additionalManaCost) {
        if (player == null)
            return false;
        if (getCurrentWeaponType(player.getInventory().getItemInMainHand()) != WeaponType.WAND)
            return false;

        ActiveSkill skill = activeSkills.get(FROST_ENCHANT_ID);
        if (skill == null)
            return false;

        PlayerState st = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (st == null)
            return false;

        ensureNormalSkillEntries(st);
        if (!st.isThirdJobCompleted() || !st.isNormalSkillEnabled(FROST_ENCHANT_ID) || isActiveSkillLocked(st, skill))
            return false;
        if (st.getCurrentMana() < additionalManaCost)
            return false;

        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        int level = Math.max(1, st.getNormalSkillLevels().getOrDefault(FROST_ENCHANT_ID, 1));
        if (getSkillCooldownRemain(uuid, FROST_ENCHANT_ID, now) > 0)
            return false;

        st.setCurrentMana(st.getCurrentMana() - additionalManaCost);
        plugin.getPlayerStateManager().sendStatusActionBarMpDelta(player,
                "§b§l-" + (int) Math.round(additionalManaCost));
        plugin.getPlayerStateManager().triggerManaRegenBlockEffect(player);
        refreshScoreboard(player, st);

        long endAt = now + Math.round(effectiveSkillCooldownSeconds(player, st, skill, level) * 1000.0);
        setSkillCooldown(uuid, FROST_ENCHANT_ID, endAt);
        return true;
    }

    public void triggerFrostEnchantExplosion(Player player, Location center, int level, String castKey,
            SkillDamageSnapshot snapshot) {
        triggerFrostEnchantExplosion(player, center, null, level, castKey, snapshot);
    }

    public void triggerFrostEnchantExplosion(Player player, Location center, LivingEntity primary, int level,
            String castKey, SkillDamageSnapshot snapshot) {
        if (player == null || center == null || center.getWorld() == null || level <= 0)
            return;

        Location fieldCenter = frostFieldCenter(center, primary);
        World world = fieldCenter.getWorld();
        if (world == null)
            return;

        world.playSound(fieldCenter, Sound.BLOCK_GLASS_BREAK, SoundCategory.PLAYERS, 0.85f, 0.75f);
        world.playSound(fieldCenter, Sound.ENTITY_PLAYER_HURT_FREEZE, SoundCategory.PLAYERS, 0.65f, 0.85f);
        spawnFrostBurst(fieldCenter);
        startFrostEnchantField(player, fieldCenter, level,
                castKey == null || castKey.isBlank() ? nextCastKey(player) : castKey, snapshot);
    }

    private Location frostFieldCenter(Location impact, LivingEntity primary) {
        if (impact == null || impact.getWorld() == null)
            return impact;

        if (primary == null) {
            return impact.clone().add(0.0, -2.0, 0.0);
        }

        Location feet = primary.getLocation();
        Location ground = findNearbyGround(feet, 2.25);
        if (ground != null) {
            return ground;
        }

        return feet.clone().add(0.0, -2.0, 0.0);
    }

    private Location findNearbyGround(Location source, double maxDrop) {
        if (source == null || source.getWorld() == null)
            return null;

        World world = source.getWorld();
        int x = source.getBlockX();
        int z = source.getBlockZ();
        int startY = source.getBlockY() + 1;
        int minY = (int) Math.floor(source.getY() - maxDrop);
        for (int y = startY; y >= minY; y--) {
            if (world.getBlockAt(x, y - 1, z).getType().isSolid()) {
                return new Location(world, source.getX(), y, source.getZ());
            }
        }
        return null;
    }

    private void spawnFrostBurst(Location center) {
        World world = center.getWorld();
        if (world == null)
            return;

        Particle.DustOptions deepBlue = new Particle.DustOptions(Color.fromRGB(18, 85, 255), 1.45f);
        Particle.DustOptions paleBlue = new Particle.DustOptions(Color.fromRGB(145, 235, 255), 1.10f);
        int points = 72;
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2.0 * i / points;
            double speed = 0.16 + (i % 4) * 0.018;
            Vector out = new Vector(Math.cos(angle) * speed, 0.025 + (i % 3) * 0.01, Math.sin(angle) * speed);
            Location at = center.clone().add(0.0, 0.28 + (i % 5) * 0.018, 0.0);
            world.spawnParticle(Particle.DUST, at, 0, out.getX(), out.getY(), out.getZ(), 1.0, deepBlue, true);
            if (i % 3 == 0) {
                world.spawnParticle(Particle.SNOWFLAKE, at, 0, out.getX() * 0.85, out.getY(), out.getZ() * 0.85, 1.0);
            }
            if (i % 3 == 0) {
                world.spawnParticle(Particle.DUST, at, 0, out.getX() * 0.65, out.getY(), out.getZ() * 0.65, 1.0,
                        paleBlue, true);
            }
        }
        world.spawnParticle(Particle.CLOUD, center.clone().add(0.0, 0.25, 0.0), 35, 0.55, 0.16, 0.55, 0.025);
    }

    private void startFrostEnchantField(Player player, Location center, int level, String castKey,
            SkillDamageSnapshot snapshot) {
        Particle.DustOptions fieldDust = new Particle.DustOptions(Color.fromRGB(70, 180, 255), 1.0f);
        double damagePercent = activeSkills.getOrDefault(FROST_ENCHANT_ID, new FrostEnchantSkill()).damagePercent(level);
        double radius = FrostEnchantSkill.fieldRadius(level);

        new BukkitRunnable() {
            int tick = 0;
            int hitIndex = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || center.getWorld() == null) {
                    cancel();
                    return;
                }

                spawnFrostFieldParticles(center, tick, fieldDust, radius);
                List<LivingEntity> targets = limitedFrostFieldTargets(player, center, radius);
                for (LivingEntity target : targets) {
                    target.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 14, 1, false, false, true));
                }

                if (tick % FROST_ENCHANT_DAMAGE_INTERVAL_TICKS == 0 && hitIndex < FrostEnchantSkill.DAMAGE_HITS) {
                    String hitKey = castKey + ".frost_field";
                    for (LivingEntity target : targets) {
                        applySkillDamage(player, target, damagePercent, hitKey, FROST_ENCHANT_ID, snapshot);
                    }
                    hitIndex++;
                }

                tick++;
                if (tick > FROST_ENCHANT_FIELD_TICKS) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private List<LivingEntity> limitedFrostFieldTargets(Player player, Location center, double radius) {
        List<LivingEntity> targets = new ArrayList<>(findSkillTargets(player, center, radius));
        targets.sort(Comparator.comparingDouble(target -> target.getLocation().distanceSquared(center)));
        if (targets.size() > FROST_ENCHANT_MAX_TARGETS) {
            return new ArrayList<>(targets.subList(0, FROST_ENCHANT_MAX_TARGETS));
        }
        return targets;
    }

    private void spawnFrostFieldParticles(Location center, int tick, Particle.DustOptions fieldDust, double radius) {
        World world = center.getWorld();
        if (world == null)
            return;

        ThreadLocalRandom random = ThreadLocalRandom.current();
        for (int i = 0; i < 13; i++) {
            double x = random.nextDouble(-radius, radius);
            double z = random.nextDouble(-radius, radius);
            Location at = center.clone().add(x, 0.25 + random.nextDouble(0.0, FROST_ENCHANT_SNOW_HEIGHT), z);
            world.spawnParticle(Particle.SNOWFLAKE, at, 1, 0.08, 0.18, 0.08, 0.025);
            if (i % 3 == 0) {
                world.spawnParticle(Particle.DUST, at, 1, 0.035, 0.06, 0.035, 0.0, fieldDust, true);
            }
        }

        if (tick % 5 == 0) {
            int points = 42;
            for (int i = 0; i < points; i++) {
                double angle = Math.PI * 2.0 * i / points;
                Location ring = center.clone().add(
                        Math.cos(angle) * radius,
                        0.12,
                        Math.sin(angle) * radius);
                world.spawnParticle(Particle.DUST, ring, 1, 0.01, 0.01, 0.01, 0.0, fieldDust, true);
            }
        }
    }

    private Location groundLocation(Location source) {
        if (source == null || source.getWorld() == null)
            return source;

        World world = source.getWorld();
        int x = source.getBlockX();
        int z = source.getBlockZ();
        int startY = source.getBlockY() + 2;
        for (int y = startY; y >= startY - 8; y--) {
            if (world.getBlockAt(x, y - 1, z).getType().isSolid()) {
                return new Location(world, x + 0.5, y, z + 0.5);
            }
        }
        return source.clone();
    }

    public void triggerFireEnchantExplosion(Player player, Location center, LivingEntity primary, int level,
            String castKey,
            SkillDamageSnapshot snapshot) {
        if (player == null || center == null || center.getWorld() == null || level <= 0)
            return;

        World world = center.getWorld();
        world.playSound(center, Sound.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 0.7f, 1.55f);
        world.spawnParticle(Particle.EXPLOSION, center, 1, 0.0, 0.0, 0.0, 0.0);
        world.spawnParticle(Particle.DUST, center, 35, 0.9, 0.55, 0.9, 0.0,
                new Particle.DustOptions(Color.fromRGB(255, 70, 20), 1.7f), true);
        world.spawnParticle(Particle.FLAME, center, 25, 0.9, 0.55, 0.9, 0.03);

        List<LivingEntity> targets = new ArrayList<>();
        if (primary != null && isValidSkillTarget(player, primary)) {
            targets.add(primary);
        }
        for (LivingEntity nearby : findSkillTargets(player, center, FIRE_ENCHANT_EXPLOSION_RADIUS)) {
            if (targets.size() >= FIRE_ENCHANT_EXPLOSION_MAX_TARGETS)
                break;
            if (nearby == null)
                continue;
            if (primary != null && nearby.getUniqueId().equals(primary.getUniqueId()))
                continue;
            targets.add(nearby);
        }

        double percent = 200.0 + Math.max(0, level - 1) * 5.0;
        String keyPrefix = castKey == null || castKey.isBlank() ? nextCastKey(player) : castKey;
        String hitKey = keyPrefix + ".fire_explosion";
        for (LivingEntity target : targets) {
            applySkillDamage(player, target, percent, hitKey, FIRE_ENCHANT_ID, snapshot);
            tryApplyFireEnchantBurn(player, target, level, snapshot);
        }
    }

    public void tryApplyFireEnchantBurn(Player player, LivingEntity target, int level, SkillDamageSnapshot snapshot) {
        tryApplyFireEnchantBurn(player, target, level, snapshot, 30.0);
    }

    public void tryApplyFireEnchantBurn(Player player, LivingEntity target, int level, SkillDamageSnapshot snapshot,
            double chancePercent) {
        if (player == null || target == null || level <= 0)
            return;
        if (!isValidSkillTarget(player, target))
            return;
        double chance = Math.max(0.0, Math.min(100.0, chancePercent));
        if (ThreadLocalRandom.current().nextDouble(100.0) >= chance)
            return;

        double damagePercent = 30.0 + Math.max(0, level - 1);
        FireEnchantBurnState burn = new FireEnchantBurnState(
                player.getUniqueId(),
                target.getUniqueId(),
                damagePercent,
                FIRE_ENCHANT_BURN_TICKS,
                nextCastKey(player) + ".fire_burn." + target.getUniqueId(),
                snapshot);

        fireEnchantBurns.put(target.getUniqueId(), burn);
        startFireEnchantBurnTask(burn);
    }

    private void startFireEnchantBurnTask(FireEnchantBurnState burn) {
        if (burn == null)
            return;

        new BukkitRunnable() {
            int particleTick = 0;
            int damageDelay = 20;

            @Override
            public void run() {
                FireEnchantBurnState current = fireEnchantBurns.get(burn.targetId);
                if (current != burn) {
                    cancel();
                    return;
                }

                Entity rawTarget = Bukkit.getEntity(burn.targetId);
                if (!(rawTarget instanceof LivingEntity target) || !target.isValid() || target.isDead()) {
                    fireEnchantBurns.remove(burn.targetId, burn);
                    cancel();
                    return;
                }

                Entity rawAttacker = Bukkit.getEntity(burn.attackerId);
                if (!(rawAttacker instanceof Player attacker) || !attacker.isOnline()) {
                    fireEnchantBurns.remove(burn.targetId, burn);
                    cancel();
                    return;
                }

                Location head = target.getLocation().add(0.0, target.getHeight() + 0.15, 0.0);
                target.getWorld().spawnParticle(Particle.FLAME, head, 3, 0.16, 0.05, 0.16, 0.025);
                target.getWorld().spawnParticle(Particle.DUST, head, 2, 0.12, 0.04, 0.12, 0.0,
                        new Particle.DustOptions(Color.fromRGB(255, 80, 25), 1.0f), true);
                particleTick++;

                damageDelay--;
                if (damageDelay > 0) {
                    return;
                }
                damageDelay = 20;

                String hitKey = burn.castKey + "." + (FIRE_ENCHANT_BURN_TICKS - burn.remainingHits);
                applySkillDamageInternal(attacker, target, burn.damagePercent, hitKey, FIRE_ENCHANT_ID + ".burn", false,
                        burn.snapshot);
                burn.remainingHits--;

                if (burn.remainingHits <= 0 || target.isDead() || !target.isValid()) {
                    fireEnchantBurns.remove(burn.targetId, burn);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private static final class BowChargeState {
        private boolean monitoring;
        private boolean firing;
        private int windupTicks;
        private int intervalTicks;
        private int shotsFired;
        private int level = 1;
        private long arrowSeq;
        private String castKey;
        private SkillDamageSnapshot snapshot;
    }

    private static final class FireEnchantBurnState {
        private final UUID attackerId;
        private final UUID targetId;
        private final double damagePercent;
        private int remainingHits;
        private final String castKey;
        private final SkillDamageSnapshot snapshot;

        private FireEnchantBurnState(UUID attackerId, UUID targetId, double damagePercent, int remainingHits,
                String castKey, SkillDamageSnapshot snapshot) {
            this.attackerId = attackerId;
            this.targetId = targetId;
            this.damagePercent = damagePercent;
            this.remainingHits = remainingHits;
            this.castKey = castKey;
            this.snapshot = snapshot;
        }
    }

    public record SkillDamageSnapshot(PlayerState state, WeaponType weaponType) {
    }

    private boolean isSkillWeapon(ItemStack item) {
        return WeaponType.fromItem(item) != null;
    }

    private boolean isOffhandSlot(InventoryClickEvent e) {
        if (e.getClickedInventory() == null)
            return false;
        if (e.getClickedInventory().getType() != InventoryType.PLAYER)
            return false;

        // Bukkit PlayerInventory 기준 offhand slot은 40
        return e.getSlot() == 40;
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onPutSkillWeaponToOffhandClick(InventoryClickEvent e) {
        if (!(e.getWhoClicked() instanceof Player p))
            return;

        ItemStack cursor = e.getCursor();
        ItemStack current = e.getCurrentItem();

        // =========================================================
        // 인벤토리에서 방패/스킬무기 쉬프트 클릭 시
        // 바닐라가 자동으로 왼손 슬롯에 넣는 것 차단
        //
        // 기존 코드는 왼손 슬롯을 직접 클릭한 경우만 막아서,
        // 방패를 인벤토리에서 쉬프트 클릭하면 왼손에 들어갈 수 있었음.
        // =========================================================
        if (e.getAction() == org.bukkit.event.inventory.InventoryAction.MOVE_TO_OTHER_INVENTORY
                && e.getClickedInventory() != null
                && e.getClickedInventory().getType() == InventoryType.PLAYER
                && e.getView().getTopInventory().getType() == InventoryType.CRAFTING
                && isSkillWeapon(current)) {

            ItemStack offhand = p.getInventory().getItemInOffHand();

            // 왼손이 비어있을 때만 바닐라 자동 장착이 발생하므로 이때 차단
            if (offhand == null || offhand.getType().isAir()) {
                e.setCancelled(true);
                sendOffhandBlockFeedback(p);
                return;
            }
        }

        // 왼손 슬롯이 아닌 곳은 무시
        if (!isOffhandSlot(e))
            return;

        boolean blocked = false;

        switch (e.getAction()) {
            case PLACE_ALL,
                    PLACE_ONE,
                    PLACE_SOME,
                    SWAP_WITH_CURSOR -> {
                blocked = isSkillWeapon(cursor);
            }

            case HOTBAR_SWAP,
                    HOTBAR_MOVE_AND_READD -> {
                int hotbar = e.getHotbarButton();
                if (hotbar >= 0 && hotbar < 9) {
                    ItemStack hotbarItem = p.getInventory().getItem(hotbar);
                    blocked = isSkillWeapon(hotbarItem);
                }
            }

            case MOVE_TO_OTHER_INVENTORY -> {
                blocked = isSkillWeapon(current);
            }

            default -> {
            }
        }

        if (!blocked)
            return;

        e.setCancelled(true);
        sendOffhandBlockFeedback(p);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onPutSkillWeaponToOffhandDrag(InventoryDragEvent e) {
        if (!(e.getWhoClicked() instanceof Player p))
            return;

        // PlayerInventory 기준 offhand raw slot이 환경마다 헷갈릴 수 있어서
        // bottom inventory slot 40 기준으로 검사
        InventoryType topType = e.getView().getTopInventory().getType();
        int topSize = e.getView().getTopInventory().getSize();

        boolean touchesOffhand = false;

        for (int rawSlot : e.getRawSlots()) {
            int bottomSlot = rawSlot - topSize;

            if (topType == InventoryType.CRAFTING) {
                // 기본 인벤토리 화면에서는 raw slot이 다르게 잡힐 수 있으니 slot 40 직접도 같이 검사
                if (rawSlot == 45 || bottomSlot == 40) {
                    touchesOffhand = true;
                    break;
                }
            } else {
                if (bottomSlot == 40) {
                    touchesOffhand = true;
                    break;
                }
            }
        }

        if (!touchesOffhand)
            return;
        if (!isSkillWeapon(e.getOldCursor()))
            return;

        e.setCancelled(true);
        p.sendMessage("§c무기는 왼손에 장착할 수 없습니다.");
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f, 0.7f);
    }

    private int gachaExpMax(int level) {
        return Math.max(1, level);
    }

    private int gachaExpMax(GachaSkillDefinition definition, int level) {
        int maxLevel = gachaMaxLevel(definition);

        if (level >= maxLevel) {
            return maxLevel;
        }

        return Math.max(1, level);
    }

    private String gachaExpText(GachaSkillDefinition definition, int level, int exp) {
        if (level >= gachaMaxLevel(definition)) {
            return "§6§lMAX";
        }

        return "§8Exp(" + exp + "/" + gachaExpMax(definition, level) + ")";
    }

    public void tryTriggerSwordMasterBasicAttack(Player p, double cooldownRatio) {
        tryTriggerSwordMasterBasicAttack(p, cooldownRatio, null, null);
    }

    public void tryTriggerSwordMasterBasicAttack(Player p, double cooldownRatio, Vector attackDirection) {
        tryTriggerSwordMasterBasicAttack(p, cooldownRatio, attackDirection, null);
    }

    public void tryTriggerSwordMasterBasicAttack(Player p, double cooldownRatio, Vector attackDirection,
            Location attackOrigin) {
        if (p == null || cooldownRatio < 0.98)
            return;

        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;
        int level = st.getGachaSkillLevels().getOrDefault("gacha.s.sword_master", 0);
        if (level <= 0)
            return;
        if (!st.isGachaSkillEnabled("gacha.s.sword_master"))
            return;

        double chance = auraMasterChance(level);
        if (ThreadLocalRandom.current().nextDouble(100.0) >= chance)
            return;

        Vector fixedDirection = attackDirection != null && attackDirection.lengthSquared() > 0.0001
                ? attackDirection.clone().normalize()
                : null;
        Location fixedOrigin = attackOrigin == null ? null : attackOrigin.clone();
        int shots = auraMasterShotCount(level);
        for (int i = 0; i < shots; i++) {
            long delay = i * 2L;
            Bukkit.getScheduler().runTaskLater(plugin, () -> {
                if (!p.isOnline() || p.isDead())
                    return;
                launchSwordMasterWave(p, level, fixedDirection, fixedOrigin);
            }, delay);
        }
    }

    public void tryTriggerWhirlingBladeBasicAttack(Player p, double cooldownRatio) {
        if (p == null || cooldownRatio < 0.98)
            return;
        if (getCurrentWeaponType(p.getInventory().getItemInMainHand()) != WeaponType.SWORD)
            return;

        ActiveSkill skill = activeSkills.get("normal.sword.second.whirling_blade");
        if (skill == null)
            return;

        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;
        ensureNormalSkillEntries(st);
        if (!st.isSecondJobCompleted())
            return;
        if (!st.isNormalSkillEnabled(skill.id()))
            return;
        if (isActiveSkillLocked(st, skill))
            return;

        int level = st.getNormalSkillLevels().getOrDefault(skill.id(), 1);
        long now = System.currentTimeMillis();
        if (getSkillCooldownRemain(p.getUniqueId(), skill.id(), now) > 0)
            return;

        setSkillCooldown(p.getUniqueId(), skill.id(),
                now + Math.round(effectiveSkillCooldownSeconds(p, st, skill, level) * 1000.0));
        skill.cast(this, p, st, level);
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().onNormalSkillUsed(p, skill.requiredPlayerLevel());
        }
    }

    private void launchSwordMasterWave(Player p, int level, Vector attackDirection, Location attackOrigin) {
        World world = attackOrigin != null && attackOrigin.getWorld() != null
                ? attackOrigin.getWorld()
                : p.getWorld();
        Vector direction = attackDirection != null && attackDirection.lengthSquared() > 0.0001
                ? attackDirection.clone().normalize()
                : p.getEyeLocation().getDirection().normalize();
        Location start = attackOrigin != null
                ? attackOrigin.clone()
                : p.getLocation()
                        .add(0.0, p.getHeight() * 0.55, 0.0)
                        .add(direction.clone().multiply(0.75));
        double range = GachaSkillEffects.swordMasterRange(level);
        double damagePercent = GachaSkillEffects.swordMasterDamagePercent(level);
        int maxTargets = GachaSkillEffects.swordMasterMaxTargets();
        String skillId = "gacha.s.sword_master";
        String castKey = nextCastKey(p);

        world.playSound(p.getLocation(), Sound.ITEM_TRIDENT_RIPTIDE_1, SoundCategory.PLAYERS, 0.49f, 0.85f);
        world.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.63f, 0.65f);
        world.playSound(start, Sound.ENTITY_ILLUSIONER_CAST_SPELL, SoundCategory.PLAYERS, 0.385f, 1.45f);
        spawnSwordWaveParticles(world, start, direction, range);

        new BukkitRunnable() {
            private double traveled = 0.0;
            private final Set<UUID> hit = new HashSet<>();

            @Override
            public void run() {
                if (!p.isOnline() || traveled > range || hit.size() >= maxTargets) {
                    cancel();
                    return;
                }

                Location center = start.clone().add(direction.clone().multiply(traveled));

                for (LivingEntity le : world.getNearbyLivingEntities(center, 4.03, 1.1, 4.03)) {
                    if (hit.size() >= maxTargets)
                        break;
                    if (le.getUniqueId().equals(p.getUniqueId()))
                        continue;
                    if (!isValidSkillTarget(p, le))
                        continue;
                    if (!hit.add(le.getUniqueId()))
                        continue;

                    applySGradeSkillDamage(p, le, damagePercent, castKey + ".1", skillId);
                }

                traveled += 0.75;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void spawnSwordWaveParticles(World world, Location center, Vector direction, double range) {
        Vector side = direction.clone().crossProduct(new Vector(0, 1, 0));
        if (side.lengthSquared() < 0.001) {
            side = new Vector(1, 0, 0);
        }
        side.normalize();

        double upwardAngle = Math.toRadians(5.0);
        Vector vibrationDirection = direction.clone()
                .multiply(Math.cos(upwardAngle))
                .add(new Vector(0.0, Math.sin(upwardAngle), 0.0))
                .normalize();
        int arrivalTicks = Math.max(5, (int) Math.round((range / 0.75) * 1.2));

        int particleCount = 50;
        double width = 10.0;
        double interval = width / (particleCount - 1);
        double left = -width * 0.5;

        for (int i = 0; i < particleCount; i++) {
            double sideAmount = left + i * interval;
            Vector sideOffset = side.clone().multiply(sideAmount);
            Location from = center.clone().add(sideOffset);
            Location to = from.clone().add(vibrationDirection.clone().multiply(range));
            Vibration vibration = new Vibration(
                    from,
                    new Vibration.Destination.BlockDestination(to),
                    arrivalTicks);

            world.spawnParticle(Particle.VIBRATION, from, 1, vibration);
        }
    }

    public void tryTriggerChainLightning(Player attacker, LivingEntity damagedTarget, String sourceSkillId) {
        tryTriggerChainLightning(attacker, damagedTarget, sourceSkillId, 100.0);
    }

    public void tryTriggerChainLightning(Player attacker, LivingEntity damagedTarget, String sourceSkillId,
            double sourceDamagePercent) {
        tryTriggerChainLightning(attacker, damagedTarget, sourceSkillId, sourceDamagePercent, null);
    }

    private void tryTriggerChainLightning(Player attacker, LivingEntity damagedTarget, String sourceSkillId,
            double sourceDamagePercent, SkillDamageSnapshot snapshot) {
        if (attacker == null || damagedTarget == null)
            return;
        if (isSGradeOffensiveGachaSource(sourceSkillId))
            return;

        PlayerState st = plugin.getPlayerStateManager().getState(attacker.getUniqueId());
        if (st == null)
            return;

        int level = st.getGachaSkillLevels().getOrDefault("gacha.s.chain_lightning", 0);
        if (level <= 0)
            return;
        if (!st.isGachaSkillEnabled("gacha.s.chain_lightning"))
            return;

        double chance = GachaSkillEffects.chainLightningTriggerChance(level);
        if (ThreadLocalRandom.current().nextDouble(100.0) >= chance)
            return;

        double normalizedSourceDamagePercent = Math.max(0.0, sourceDamagePercent);
        String castKey = nextCastKey(attacker) + ".chain_lightning";
        launchChainLightning(attacker, damagedTarget, level, normalizedSourceDamagePercent, 1,
                GachaSkillEffects.chainLightningMaxStrikes(level), castKey, snapshot);
    }

    private void launchChainLightning(Player attacker, LivingEntity target, int level, double sourceDamagePercent,
            int strikeIndex, int maxStrikes, String castKey, SkillDamageSnapshot snapshot) {
        if (attacker == null || target == null)
            return;
        if (!attacker.isOnline() || !target.isValid() || target.isDead())
            return;

        World world = target.getWorld();
        Location strikeLoc = target.getLocation();
        spawnSilentChainLightningEffect(world, strikeLoc.clone().add(0.0, target.getHeight() * 0.5, 0.0));
        spawnChainLightningCountText(target, strikeIndex);

        double damagePercent = sourceDamagePercent
                * (GachaSkillEffects.chainLightningDamagePercent(level, strikeIndex) / 100.0);
        applySGradeSkillDamage(attacker, target, damagePercent, castKey + "." + strikeIndex, "gacha.s.chain_lightning",
                snapshot);

        if (strikeIndex >= maxStrikes)
            return;

        double continueChance = GachaSkillEffects.chainLightningContinueChance(level);
        if (ThreadLocalRandom.current().nextDouble(100.0) >= continueChance)
            return;

        Bukkit.getScheduler().runTaskLater(plugin, () -> launchChainLightning(attacker, target, level,
                sourceDamagePercent, strikeIndex + 1, maxStrikes, castKey, snapshot), 10L);
    }

    private void spawnSilentChainLightningEffect(World world, Location center) {
        if (world == null || center == null)
            return;

        // 노란 코어 파티클 밀도/크기 증가
        Particle.DustOptions core = new Particle.DustOptions(Color.fromRGB(255, 235, 70), 1.65f);

        // 바깥쪽 주황빛 번개 가지
        Particle.DustOptions edge = new Particle.DustOptions(Color.fromRGB(255, 150, 25), 1.15f);

        // 밝은 흰노랑 반짝임용
        Particle.DustOptions bright = new Particle.DustOptions(Color.fromRGB(255, 255, 170), 1.25f);

        // 몹 위 약 30칸에서 시작
        final double startHeight = 30.0;

        // 기존 36보다 살짝 증가. 너무 높이면 렉/시야 방해 있음
        final int points = 48;
        final double stepY = startHeight / points;

        Location top = center.clone().add(0.0, startHeight, 0.0);

        double driftX = ThreadLocalRandom.current().nextDouble(-0.25, 0.25);
        double driftZ = ThreadLocalRandom.current().nextDouble(-0.25, 0.25);

        for (int i = 0; i <= points; i++) {
            double progress = i / (double) points;

            // 위에서 아래로 내려오면서 살짝 지그재그
            double jitterPower = 0.18 + progress * 0.22;
            double jitterX = ThreadLocalRandom.current().nextDouble(-jitterPower, jitterPower)
                    + driftX * (1.0 - progress);
            double jitterZ = ThreadLocalRandom.current().nextDouble(-jitterPower, jitterPower)
                    + driftZ * (1.0 - progress);

            Location point = top.clone().add(jitterX, -i * stepY, jitterZ);

            // 메인 노란 번개 줄기: 기존 2개 -> 5개
            world.spawnParticle(
                    Particle.DUST,
                    point,
                    5,
                    0.035,
                    0.035,
                    0.035,
                    0.0,
                    core,
                    true);

            // 밝은 흰노랑 코어를 중간중간 섞어서 더 빛나는 느낌
            if (i % 2 == 0) {
                world.spawnParticle(
                        Particle.DUST,
                        point,
                        2,
                        0.025,
                        0.025,
                        0.025,
                        0.0,
                        bright,
                        true);
            }

            // 전기 스파크: 기존 2개 -> 4개
            world.spawnParticle(
                    Particle.ELECTRIC_SPARK,
                    point,
                    4,
                    0.10,
                    0.07,
                    0.10,
                    0.018);

            // 반짝이는 번개 느낌
            if (i % 2 == 0) {
                world.spawnParticle(
                        Particle.FIREWORK,
                        point,
                        2,
                        0.10,
                        0.10,
                        0.10,
                        0.018);
            }

            // 하얀 빛 점. 번개 중심이 더 선명해짐
            if (i % 3 == 0) {
                world.spawnParticle(
                        Particle.END_ROD,
                        point,
                        1,
                        0.045,
                        0.045,
                        0.045,
                        0.01);
            }

            // 은은한 반짝임. 너무 많으면 보라빛 느낌 날 수 있어서 낮게
            if (i % 4 == 0) {
                world.spawnParticle(
                        Particle.GLOW,
                        point,
                        1,
                        0.07,
                        0.07,
                        0.07,
                        0.01);
            }

            // 옆가지 번개 느낌 강화
            if (i % 4 == 0) {
                Location branch = point.clone().add(
                        ThreadLocalRandom.current().nextDouble(-0.55, 0.55),
                        ThreadLocalRandom.current().nextDouble(-0.18, 0.18),
                        ThreadLocalRandom.current().nextDouble(-0.55, 0.55));

                world.spawnParticle(
                        Particle.DUST,
                        branch,
                        2,
                        0.025,
                        0.025,
                        0.025,
                        0.0,
                        edge,
                        true);

                world.spawnParticle(
                        Particle.ELECTRIC_SPARK,
                        branch,
                        2,
                        0.08,
                        0.08,
                        0.08,
                        0.018);

                world.spawnParticle(
                        Particle.FIREWORK,
                        branch,
                        1,
                        0.08,
                        0.08,
                        0.08,
                        0.012);
            }

            // 더 긴 옆가지. 너무 자주는 말고 듬성듬성
            if (i % 8 == 0) {
                Location longBranch = point.clone().add(
                        ThreadLocalRandom.current().nextDouble(-0.9, 0.9),
                        ThreadLocalRandom.current().nextDouble(-0.22, 0.22),
                        ThreadLocalRandom.current().nextDouble(-0.9, 0.9));

                world.spawnParticle(
                        Particle.DUST,
                        longBranch,
                        2,
                        0.03,
                        0.03,
                        0.03,
                        0.0,
                        bright,
                        true);

                world.spawnParticle(
                        Particle.END_ROD,
                        longBranch,
                        1,
                        0.06,
                        0.06,
                        0.06,
                        0.012);
            }
        }

        // 위쪽 시작점 반짝임. FLASH는 제외
        world.spawnParticle(
                Particle.FIREWORK,
                top,
                18,
                0.65,
                0.40,
                0.65,
                0.03);

        world.spawnParticle(
                Particle.ELECTRIC_SPARK,
                top,
                14,
                0.50,
                0.30,
                0.50,
                0.025);

        world.spawnParticle(
                Particle.END_ROD,
                top,
                8,
                0.35,
                0.25,
                0.35,
                0.012);

        // 몹 몸 중앙 타격 지점. FLASH는 제외하고 더 화려하게
        world.spawnParticle(
                Particle.DUST,
                center,
                28,
                0.40,
                0.32,
                0.40,
                0.0,
                core,
                true);

        world.spawnParticle(
                Particle.FLASH,
                center,
                1,
                0.0,
                0.0,
                0.0,
                0.0,
                Color.fromRGB(255, 235, 70),
                true);

        world.spawnParticle(
                Particle.DUST,
                center,
                12,
                0.32,
                0.28,
                0.32,
                0.0,
                bright,
                true);

        world.spawnParticle(
                Particle.ELECTRIC_SPARK,
                center,
                34,
                0.50,
                0.38,
                0.50,
                0.025);

        world.spawnParticle(
                Particle.FIREWORK,
                center,
                22,
                0.50,
                0.38,
                0.50,
                0.04);

        world.spawnParticle(
                Particle.END_ROD,
                center,
                10,
                0.35,
                0.28,
                0.35,
                0.015);

        world.spawnParticle(
                Particle.GLOW,
                center,
                8,
                0.45,
                0.35,
                0.45,
                0.018);

        world.playSound(center, Sound.ENTITY_LIGHTNING_BOLT_IMPACT, SoundCategory.PLAYERS, 0.55f, 1.25f);
        world.playSound(center, Sound.ENTITY_LIGHTNING_BOLT_THUNDER, SoundCategory.PLAYERS, 0.35f, 1.45f);
    }

    private void spawnChainLightningCountText(LivingEntity target, int strikeIndex) {
        if (target == null || target.getWorld() == null)
            return;

        double scale = 1.5 + Math.max(0, strikeIndex - 1) * 0.2;
        Location spawnLoc = target.getLocation().add(1.25, target.getHeight() + 0.45, 0.45);
        TextDisplay display = target.getWorld().spawn(spawnLoc, TextDisplay.class, td -> {
            td.text(Component.text("⚡", NamedTextColor.GOLD).decorate(TextDecoration.BOLD)
                    .append(Component.text("x", NamedTextColor.GRAY))
                    .append(Component.text(strikeIndex, NamedTextColor.YELLOW).decorate(TextDecoration.BOLD)));
            td.setBillboard(org.bukkit.entity.Display.Billboard.CENTER);
            td.setAlignment(TextDisplay.TextAlignment.CENTER);
            td.setSeeThrough(true);
            td.setShadowed(true);
            td.setDefaultBackground(false);
            td.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf(),
                    new Vector3f((float) scale, (float) scale, (float) scale),
                    new Quaternionf()));
        });

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!display.isValid() || tick >= 24) {
                    display.remove();
                    cancel();
                    return;
                }

                display.teleport(display.getLocation().add(0.0, 0.045, 0.0));
                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    public void tryTriggerFairyArrow(Player attacker, LivingEntity damagedTarget, String sourceSkillId) {
        tryTriggerFairyArrow(attacker, damagedTarget, sourceSkillId, 100.0);
    }

    public void tryTriggerFairyArrow(Player attacker, LivingEntity damagedTarget, String sourceSkillId,
            double sourceDamagePercent) {
        tryTriggerFairyArrow(attacker, damagedTarget, sourceSkillId, sourceDamagePercent, null);
    }

    private void tryTriggerFairyArrow(Player attacker, LivingEntity damagedTarget, String sourceSkillId,
            double sourceDamagePercent, SkillDamageSnapshot skillSnapshot) {
        if (attacker == null || damagedTarget == null)
            return;
        if (isSGradeOffensiveGachaSource(sourceSkillId))
            return;

        PlayerState st = plugin.getPlayerStateManager().getState(attacker.getUniqueId());
        if (st == null)
            return;

        int level = st.getGachaSkillLevels().getOrDefault("gacha.s.fairy_arrow", 0);
        if (level <= 0)
            return;
        if (!st.isGachaSkillEnabled("gacha.s.fairy_arrow"))
            return;

        double chance = GachaSkillEffects.fairyArrowChance(level);
        if (ThreadLocalRandom.current().nextDouble(100.0) >= chance)
            return;

        Location searchOrigin = fairyArrowSearchOrigin(attacker);
        LivingEntity target = findFairyArrowTarget(attacker, searchOrigin, null, true);
        if (target == null)
            return;

        double normalizedSourceDamagePercent = Math.max(0.0, sourceDamagePercent);
        shootFairyArrow(attacker, searchOrigin, target, level, GachaSkillEffects.fairyArrowBounceCount(level), true,
                null, normalizedSourceDamagePercent, skillSnapshot);
    }

    public boolean isFairyArrow(Projectile projectile) {
        if (projectile == null)
            return false;
        Byte flag = projectile.getPersistentDataContainer().get(new NamespacedKey(plugin, "fairy_arrow"),
                PersistentDataType.BYTE);
        return flag != null && flag == (byte) 1;
    }

    public void handleFairyArrowBounce(Player attacker, LivingEntity hitTarget, Projectile projectile) {
        if (attacker == null || hitTarget == null || projectile == null)
            return;
        if (!isFairyArrow(projectile))
            return;

        PersistentDataContainer dc = projectile.getPersistentDataContainer();
        Integer remaining = dc.get(new NamespacedKey(plugin, "fairy_bounces"), PersistentDataType.INTEGER);
        if (remaining == null || remaining <= 0)
            return;

        Integer level = dc.get(new NamespacedKey(plugin, "fairy_level"), PersistentDataType.INTEGER);
        if (level == null || level <= 0)
            return;

        Location bounceStart = hitTarget.getLocation().add(0.0, hitTarget.getHeight() + 0.45, 0.0);
        LivingEntity next = findFairyArrowTarget(attacker, fairyArrowSearchOrigin(attacker), hitTarget.getUniqueId(),
                false);
        if (next == null)
            return;

        LivingEntity finalNext = next;
        int nextRemaining = remaining - 1;
        int finalLevel = level;
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!attacker.isOnline() || finalNext == null || !finalNext.isValid())
                return;
            shootFairyArrow(attacker, bounceStart, finalNext, finalLevel, nextRemaining, false,
                    fairySnapshotFrom(projectile), 100.0, null);
        });
    }

    @EventHandler(ignoreCancelled = false, priority = EventPriority.HIGHEST)
    public void onFairyArrowBlockHit(ProjectileHitEvent e) {
        if (!(e.getEntity() instanceof Arrow arrow))
            return;
        if (!isFairyArrow(arrow))
            return;
        if (e.getHitEntity() != null)
            return;

        Vector velocity = arrow.getVelocity();
        if (velocity.lengthSquared() < 0.0001) {
            velocity = arrow.getLocation().getDirection();
        }
        if (velocity.lengthSquared() < 0.0001)
            return;

        Vector direction = velocity.normalize();
        arrow.setNoPhysics(true);
        arrow.setGravity(false);
        arrow.teleport(arrow.getLocation().add(direction.clone().multiply(0.75)));
        alignFairyArrow(arrow, direction);
        arrow.setVelocity(direction.multiply(FAIRY_ARROW_SPEED));
    }

    private Location fairyArrowSearchOrigin(Player attacker) {
        if (attacker == null)
            return null;
        return attacker.getLocation().add(0.0, 2.0, 0.0);
    }

    private LivingEntity findFairyArrowTarget(Player attacker, Location origin, UUID exclude, boolean reservePerTick) {
        if (attacker == null || origin == null || origin.getWorld() == null)
            return null;

        long tick = Bukkit.getCurrentTick();
        Set<UUID> reserved = reservePerTick
                ? fairyArrowTargetReservations
                        .computeIfAbsent(attacker.getUniqueId(), ignored -> new ConcurrentHashMap<>())
                        .computeIfAbsent(tick, ignored -> ConcurrentHashMap.newKeySet())
                : Collections.emptySet();

        LivingEntity best = null;
        LivingEntity fallback = null;
        double bestDist = Double.MAX_VALUE;
        double fallbackDist = Double.MAX_VALUE;

        double range = GachaSkillEffects.fairyArrowSearchRange();
        for (LivingEntity le : origin.getWorld().getNearbyLivingEntities(origin, range, range * 0.5, range)) {
            if (le instanceof Player && !isValidSkillTarget(attacker, le))
                continue;
            if (exclude != null && le.getUniqueId().equals(exclude))
                continue;
            if (!isValidSkillTarget(attacker, le))
                continue;

            double dist = le.getLocation().distanceSquared(origin);
            if (dist < fallbackDist) {
                fallback = le;
                fallbackDist = dist;
            }
            if (!reserved.contains(le.getUniqueId()) && dist < bestDist) {
                best = le;
                bestDist = dist;
            }
        }

        LivingEntity chosen = best != null ? best : fallback;
        if (chosen != null && reservePerTick) {
            reserved.add(chosen.getUniqueId());
            cleanupFairyArrowReservations(attacker.getUniqueId(), tick);
        }
        return chosen;
    }

    private void cleanupFairyArrowReservations(UUID playerId, long currentTick) {
        Map<Long, Set<UUID>> byTick = fairyArrowTargetReservations.get(playerId);
        if (byTick == null)
            return;
        byTick.keySet().removeIf(tick -> tick < currentTick - 1);
    }

    private void shootFairyArrow(Player attacker, Location start, LivingEntity target, int level, int remainingBounces,
            boolean initialShot, FairyArrowSnapshot inheritedSnapshot, double sourceDamagePercent,
            SkillDamageSnapshot skillSnapshot) {
        if (attacker == null || start == null || target == null || start.getWorld() == null)
            return;

        PlayerState st = plugin.getPlayerStateManager().getState(attacker.getUniqueId());
        if (st == null)
            return;

        Vector direction = target.getLocation().add(0.0, target.getHeight() * 0.55, 0.0).toVector()
                .subtract(start.toVector());
        if (direction.lengthSquared() < 0.0001) {
            direction = attacker.getLocation().getDirection();
        }
        direction.normalize();

        double speed = initialShot ? FAIRY_ARROW_INITIAL_SPEED : FAIRY_ARROW_SPEED;
        Arrow arrow = start.getWorld().spawnArrow(start, direction, (float) speed, 0.0f);
        arrow.setShooter(attacker);
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setCritical(false);
        arrow.setDamage(0.0);
        arrow.setGlowing(true);
        applyFairyArrowGlowColor(arrow);
        arrow.setGravity(false);
        arrow.setPierceLevel(127);
        arrow.setNoPhysics(true);
        alignFairyArrow(arrow, direction);

        FairyArrowSnapshot snapshot = inheritedSnapshot;
        if (snapshot == null) {
            PlayerState damageState = skillSnapshot != null && skillSnapshot.state() != null ? skillSnapshot.state()
                    : st;
            double normalizedSourceDamagePercent = Math.max(0.0, sourceDamagePercent);
            double mul = (GachaSkillEffects.fairyArrowDamagePercent(level) / 100.0)
                    * (normalizedSourceDamagePercent / 100.0);
            snapshot = new FairyArrowSnapshot(
                    damageState.getFinalMinPower() * mul,
                    damageState.getFinalMaxPower() * mul,
                    damageState.getCritChance(),
                    damageState.getCritDamage(),
                    damageState.getAccuracy(),
                    normalizedSourceDamagePercent);
        }

        PersistentDataContainer dc = arrow.getPersistentDataContainer();
        dc.set(new NamespacedKey(plugin, "shooter_uuid"), PersistentDataType.STRING, attacker.getUniqueId().toString());
        dc.set(new NamespacedKey(plugin, "atk_min"), PersistentDataType.DOUBLE, snapshot.min());
        dc.set(new NamespacedKey(plugin, "atk_max"), PersistentDataType.DOUBLE, snapshot.max());
        dc.set(new NamespacedKey(plugin, "crit"), PersistentDataType.DOUBLE, snapshot.critChance());
        dc.set(new NamespacedKey(plugin, "crit_dmg"), PersistentDataType.DOUBLE, snapshot.critDamage());
        dc.set(new NamespacedKey(plugin, "accuracy"), PersistentDataType.DOUBLE, snapshot.accuracy());
        dc.set(new NamespacedKey(plugin, "source_damage_percent"), PersistentDataType.DOUBLE,
                snapshot.sourceDamagePercent());
        dc.set(new NamespacedKey(plugin, "damage_stat"), PersistentDataType.STRING, "skill");
        dc.set(new NamespacedKey(plugin, "ignore_hit_iframe"), PersistentDataType.BYTE, (byte) 1);
        dc.set(new NamespacedKey(plugin, "fairy_arrow"), PersistentDataType.BYTE, (byte) 1);
        dc.set(new NamespacedKey(plugin, "fairy_level"), PersistentDataType.INTEGER, level);
        dc.set(new NamespacedKey(plugin, "fairy_bounces"), PersistentDataType.INTEGER, Math.max(0, remainingBounces));

        start.getWorld().playSound(start, Sound.ENTITY_ILLUSIONER_CAST_SPELL, SoundCategory.PLAYERS, 0.45f, 1.75f);
        guideFairyArrow(arrow, attacker, target, level, Math.max(0, remainingBounces), speed, snapshot);
    }

    private void guideFairyArrow(Arrow arrow, Player attacker, LivingEntity target, int level, int remainingBounces,
            double speed, FairyArrowSnapshot snapshot) {
        new BukkitRunnable() {
            int lived = 0;
            boolean hit = false;
            LivingEntity currentTarget = target;

            @Override
            public void run() {
                if (hit || !arrow.isValid() || arrow.isDead() || attacker == null || !attacker.isOnline()) {
                    cancel();
                    return;
                }

                Location arrowLoc = arrow.getLocation();
                if (lived % 10 == 0) {
                    arrow.setGlowing(true);
                    applyFairyArrowGlowColor(arrow);
                }

                if (currentTarget == null || !currentTarget.isValid() || currentTarget.isDead()) {
                    currentTarget = findFairyArrowTarget(attacker, fairyArrowSearchOrigin(attacker), null, false);
                    if (currentTarget == null) {
                        arrow.setVelocity(new Vector(0.0, 0.0, 0.0));
                        spawnFairyArrowTrail(arrowLoc, lived);
                        lived++;
                        if (lived >= 80) {
                            removeFairyArrow(arrow);
                            cancel();
                        }
                        return;
                    }
                }

                LivingEntity hitTarget = findFairyArrowHit(attacker, arrowLoc, currentTarget);
                if (hitTarget != null) {
                    hit = true;
                    Location bounceStart = hitTarget.getLocation().add(0.0, hitTarget.getHeight() * 0.65, 0.0);
                    UUID hitTargetId = hitTarget.getUniqueId();
                    removeFairyArrow(arrow);

                    boolean damaged = applyFairyArrowSnapshotDamage(attacker, hitTarget, arrow);

                    if (damaged && remainingBounces > 0) {
                        launchFairyArrowBounceRise(attacker, bounceStart, hitTargetId, level, remainingBounces - 1,
                                snapshot);
                    }

                    cancel();
                    return;
                }

                Location aim = currentTarget.getLocation().add(0.0, currentTarget.getHeight() * 0.55, 0.0);
                Vector dir = aim.toVector().subtract(arrowLoc.toVector());
                if (dir.lengthSquared() > 0.0001) {
                    Vector direction = dir.normalize();
                    alignFairyArrow(arrow, direction);
                    arrow.setVelocity(direction.multiply(speed));
                }

                spawnFairyArrowTrail(arrowLoc, lived);

                lived++;
                if (lived >= 80) {
                    removeFairyArrow(arrow);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void applyFairyArrowGlowColor(Arrow arrow) {
        if (arrow == null)
            return;

        String entry = arrow.getUniqueId().toString();
        for (org.bukkit.scoreboard.Scoreboard board : getFairyArrowScoreboardsToApply()) {
            org.bukkit.scoreboard.Team team = getOrCreateFairyArrowTeam(board);
            team.addEntry(entry);
        }
    }

    private void removeFairyArrow(Arrow arrow) {
        if (arrow == null)
            return;
        String entry = arrow.getUniqueId().toString();
        removeFairyArrowGlowEntry(entry);
        arrow.remove();
    }

    private List<org.bukkit.scoreboard.Scoreboard> getFairyArrowScoreboardsToApply() {
        List<org.bukkit.scoreboard.Scoreboard> boards = new ArrayList<>();

        if (Bukkit.getScoreboardManager() != null) {
            boards.add(Bukkit.getScoreboardManager().getMainScoreboard());
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            org.bukkit.scoreboard.Scoreboard board = player.getScoreboard();
            if (board != null && !boards.contains(board)) {
                boards.add(board);
            }
        }

        return boards;
    }

    private org.bukkit.scoreboard.Team getOrCreateFairyArrowTeam(org.bukkit.scoreboard.Scoreboard board) {
        org.bukkit.scoreboard.Team team = board.getTeam("fairy_arrow");
        if (team == null) {
            team = board.registerNewTeam("fairy_arrow");
        }

        team.color(NamedTextColor.GREEN);
        team.setOption(org.bukkit.scoreboard.Team.Option.NAME_TAG_VISIBILITY,
                org.bukkit.scoreboard.Team.OptionStatus.NEVER);
        team.setAllowFriendlyFire(false);
        team.setCanSeeFriendlyInvisibles(false);

        return team;
    }

    private void removeFairyArrowGlowEntry(String entry) {
        if (entry == null)
            return;

        for (org.bukkit.scoreboard.Scoreboard board : getFairyArrowScoreboardsToApply()) {
            org.bukkit.scoreboard.Team team = board.getTeam("fairy_arrow");
            if (team != null && team.hasEntry(entry)) {
                team.removeEntry(entry);
            }
        }
    }

    private void spawnFairyArrowTrail(Location arrowLoc, int tick) {
        if (arrowLoc == null || arrowLoc.getWorld() == null)
            return;
        Particle.DustOptions fairyGreen = new Particle.DustOptions(Color.fromRGB(80, 255, 120), 1.2f);
        arrowLoc.getWorld().spawnParticle(Particle.DUST, arrowLoc, 2, 0.035, 0.035, 0.035, 0.0, fairyGreen, true);
        if (tick % 10 == 0) {
            arrowLoc.getWorld().spawnParticle(Particle.END_ROD, arrowLoc, 1, 0.025, 0.025, 0.025, 0.006);
        }
        if (tick % 2 == 0) {
            arrowLoc.getWorld().spawnParticle(
                    Particle.ENTITY_EFFECT,
                    arrowLoc,
                    1,
                    0.03,
                    0.03,
                    0.03,
                    0.0,
                    Color.fromRGB(80, 255, 120),
                    true);
        }
    }

    private void alignFairyArrow(Arrow arrow, Vector direction) {
        if (arrow == null || direction == null || direction.lengthSquared() < 0.0001)
            return;

        Vector dir = direction.clone().normalize().multiply(-1.0);
        float yaw = (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ()));
        float pitch = (float) Math.toDegrees(-Math.asin(dir.getY()));
        arrow.setRotation(yaw, pitch);
    }

    private void launchFairyArrowBounceRise(Player attacker, LivingEntity hitTarget, int level,
            int nextRemainingBounces, FairyArrowSnapshot snapshot) {
        if (attacker == null || hitTarget == null || !hitTarget.isValid() || hitTarget.getWorld() == null)
            return;

        Location start = hitTarget.getLocation().add(0.0, hitTarget.getHeight() * 0.65, 0.0);
        launchFairyArrowBounceRise(attacker, start, hitTarget.getUniqueId(), level, nextRemainingBounces, snapshot);
    }

    private void launchFairyArrowBounceRise(Player attacker, Location start, UUID hitTargetId, int level,
            int nextRemainingBounces, FairyArrowSnapshot snapshot) {
        if (attacker == null || start == null || start.getWorld() == null)
            return;

        Location peak = start.clone().add(0.0, FAIRY_ARROW_BOUNCE_RISE_HEIGHT, 0.0);
        Arrow arrow = start.getWorld().spawnArrow(start, new Vector(0.0, 1.0, 0.0), (float) FAIRY_ARROW_RISE_SPEED,
                0.0f);
        arrow.setShooter(attacker);
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setCritical(false);
        arrow.setDamage(0.0);
        arrow.setGlowing(true);
        applyFairyArrowGlowColor(arrow);
        arrow.setGravity(false);
        arrow.setPierceLevel(127);
        arrow.setNoPhysics(true);
        alignFairyArrow(arrow, new Vector(0.0, 1.0, 0.0));
        markFairyArrowVisual(arrow, attacker, level, nextRemainingBounces);

        new BukkitRunnable() {
            int lived = 0;

            @Override
            public void run() {
                if (!arrow.isValid() || arrow.isDead() || !attacker.isOnline()) {
                    cancel();
                    return;
                }

                Location loc = arrow.getLocation();
                if (lived % 10 == 0) {
                    arrow.setGlowing(true);
                    applyFairyArrowGlowColor(arrow);
                }

                Vector up = new Vector(0.0, 1.0, 0.0);
                alignFairyArrow(arrow, up);
                arrow.setVelocity(up.multiply(FAIRY_ARROW_RISE_SPEED));
                spawnFairyArrowTrail(loc, lived);

                lived++;
                if (loc.getY() >= peak.getY() || lived >= 18) {
                    Location launch = arrow.getLocation();
                    removeFairyArrow(arrow);

                    LivingEntity next = findFairyArrowTarget(attacker, fairyArrowSearchOrigin(attacker), hitTargetId,
                            false);
                    if (next == null) {
                        cancel();
                        return;
                    }
                    shootFairyArrow(attacker, launch, next, level, nextRemainingBounces, false, snapshot, 100.0, null);
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void markFairyArrowVisual(Arrow arrow, Player attacker, int level, int remainingBounces) {
        if (arrow == null || attacker == null)
            return;
        PersistentDataContainer dc = arrow.getPersistentDataContainer();
        dc.set(new NamespacedKey(plugin, "fairy_arrow"), PersistentDataType.BYTE, (byte) 1);
        dc.set(new NamespacedKey(plugin, "fairy_level"), PersistentDataType.INTEGER, level);
        dc.set(new NamespacedKey(plugin, "fairy_bounces"), PersistentDataType.INTEGER, Math.max(0, remainingBounces));
    }

    private FairyArrowSnapshot fairySnapshotFrom(Projectile projectile) {
        if (projectile == null)
            return null;

        PersistentDataContainer dc = projectile.getPersistentDataContainer();
        Double min = dc.get(new NamespacedKey(plugin, "atk_min"), PersistentDataType.DOUBLE);
        Double max = dc.get(new NamespacedKey(plugin, "atk_max"), PersistentDataType.DOUBLE);
        Double crit = dc.get(new NamespacedKey(plugin, "crit"), PersistentDataType.DOUBLE);
        Double critDmg = dc.get(new NamespacedKey(plugin, "crit_dmg"), PersistentDataType.DOUBLE);
        Double acc = dc.get(new NamespacedKey(plugin, "accuracy"), PersistentDataType.DOUBLE);
        Double sourceDamagePercent = dc.get(new NamespacedKey(plugin, "source_damage_percent"),
                PersistentDataType.DOUBLE);

        if (min == null || max == null || crit == null || critDmg == null || acc == null) {
            return null;
        }

        return new FairyArrowSnapshot(min, max, crit, critDmg, acc,
                sourceDamagePercent != null ? sourceDamagePercent : 100.0);
    }

    private record FairyArrowSnapshot(
            double min,
            double max,
            double critChance,
            double critDamage,
            double accuracy,
            double sourceDamagePercent) {
    }

    private LivingEntity findFairyArrowHit(Player attacker, Location arrowLoc, LivingEntity preferredTarget) {
        if (arrowLoc == null || arrowLoc.getWorld() == null)
            return null;

        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;

        for (LivingEntity le : arrowLoc.getWorld().getNearbyLivingEntities(arrowLoc, 0.75, 0.75, 0.75)) {
            if (!isValidSkillTarget(attacker, le))
                continue;

            double radius = Math.max(0.55, le.getWidth() * 0.5 + 0.35);
            double yMin = le.getLocation().getY() - 0.15;
            double yMax = le.getLocation().getY() + le.getHeight() + 0.25;
            if (arrowLoc.getY() < yMin || arrowLoc.getY() > yMax)
                continue;

            double dist = le.getLocation().add(0.0, le.getHeight() * 0.5, 0.0).distanceSquared(arrowLoc);
            if (le.equals(preferredTarget)) {
                dist *= 0.65;
            }
            if (dist <= radius * radius && dist < bestDist) {
                best = le;
                bestDist = dist;
            }
        }

        return best;
    }

    private Component buildDrawResultLine(DrawResult r) {
        GachaSkillDefinition definition = r.definition();

        boolean newlyOwned = r.beforeLv() <= 0;

        String text;

        if (newlyOwned) {
            text = definition.grade().colorCode()
                    + definition.name()
                    + " §4§l[신규스킬]";
        } else {
            if (r.levelUp()) {
                text = definition.grade().colorCode()
                        + definition.name()
                        + " §aLv." + r.afterLv()
                        + " " + gachaExpText(definition, r.afterLv(), r.afterExp())
                        + " §6[레벨 업!]";
            } else {
                text = definition.grade().colorCode()
                        + definition.name()
                        + " §7Lv." + r.afterLv()
                        + " " + gachaExpText(definition, r.afterLv(), r.afterExp())
                        + " §7[Exp +1]";
            }
        }

        return legacy(text)
                .hoverEvent(HoverEvent.showText(buildDrawResultTooltip(r)));
    }

    private Component buildDrawResultTooltip(DrawResult r) {
        GachaSkillDefinition definition = r.definition();

        String tooltip = definition.grade().colorCode()
                + definition.name()
                + " §7Lv.§f" + r.afterLv()
                + " " + gachaExpText(definition, r.afterLv(), r.afterExp())
                + "\n"
                + buildGachaSkillTooltip(definition, r.afterLv());

        return legacy(tooltip);
    }

    private String buildGachaSkillTooltip(GachaSkillDefinition definition, int level) {
        if (definition == null)
            return "";

        String id = definition.id();

        if ("gacha.s.sword_master".equals(id)) {
            int lv = Math.max(1, level);
            double chance = auraMasterChance(lv);
            int shots = auraMasterShotCount(lv);

            return "§6오러마스터"
                    + "\n§7기본 공격 시 확률적으로 오러를 발사합니다."
                    + "\n§7발동 확률: §f" + format1(chance) + "%"
                    + "\n§7발사 횟수: §f" + shots + "회"
                    + "\n§7총 피해량: §f" + format1(GachaSkillEffects.swordMasterTotalDamagePercent(lv)) + "%"
                    + "\n§71회당 피해량: §f" + format1(GachaSkillEffects.swordMasterDamagePercent(lv)) + "%"
                    + "\n§7범위: §f" + format1(GachaSkillEffects.swordMasterRange(lv)) + "칸";
        }

        if ("gacha.s.fairy_arrow".equals(id)) {
            int lv = Math.max(1, level);

            return "§a요정화살"
                    + "\n§7스킬 피해 발생 시 확률적으로 요정화살을 발사합니다."
                    + "\n§7발동 확률: §f" + format1(GachaSkillEffects.fairyArrowChance(lv)) + "%"
                    + "\n§7탐지 기준: §f플레이어 위치"
                    + "\n§7탐지 범위: §f" + format1(GachaSkillEffects.fairyArrowSearchRange()) + "칸"
                    + "\n§7피해량: §f" + format1(GachaSkillEffects.fairyArrowDamagePercent(lv)) + "%"
                    + "\n§7튕김 횟수: §f" + GachaSkillEffects.fairyArrowBounceCount(lv) + "회";
        }

        return definition.tooltip(level);
    }

    private String format1(double value) {
        if (Math.abs(value - Math.rint(value)) < 0.000001) {
            return String.valueOf((int) Math.round(value));
        }
        return String.format(Locale.US, "%.1f", value);
    }

    private double auraMasterChance(int level) {
        return GachaSkillEffects.swordMasterChance(level);
    }

    private int auraMasterShotCount(int level) {
        return GachaSkillEffects.swordMasterShotCount(level);
    }

}
