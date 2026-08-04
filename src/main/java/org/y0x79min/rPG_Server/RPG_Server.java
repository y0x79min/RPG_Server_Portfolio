package org.y0x79min.rPG_Server;

import org.bukkit.Bukkit;
import org.bukkit.GameRule;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;
import org.y0x79min.rPG_Server.boss.BossBoatBlockListener;
import org.y0x79min.rPG_Server.boss.BossRegionListener;
import org.y0x79min.rPG_Server.boss.BossRegionManager;
import org.y0x79min.rPG_Server.bosschallenge.BossChallengeManager;
import org.y0x79min.rPG_Server.biomesoul.BiomeSoulManager;
import org.y0x79min.rPG_Server.cash.CashChargeDialog;
import org.y0x79min.rPG_Server.cash.CashShopManager;
import org.y0x79min.rPG_Server.cash.Cashweb;
import org.y0x79min.rPG_Server.database.DatabaseManager;
import org.y0x79min.rPG_Server.enhanced.AbsorbDedicatedMaterialCommand;
import org.y0x79min.rPG_Server.enhanced.Enchant;
import org.y0x79min.rPG_Server.enhanced.EnhancedItemGuardListener;
import org.y0x79min.rPG_Server.enhanced.EnhancedItemStorageManager;
import org.y0x79min.rPG_Server.island.*;
import org.y0x79min.rPG_Server.infinite.InfiniteTowerManager;
import org.y0x79min.rPG_Server.mining.MiningWorldManager;
import org.y0x79min.rPG_Server.mining.OreBonusListener;
import org.y0x79min.rPG_Server.mobs.*;
import org.y0x79min.rPG_Server.partyquest.PartyQuestManager;
import org.y0x79min.rPG_Server.mobs.skills.CreakingReactiveStepSkill;
import org.y0x79min.rPG_Server.pet.PetSystemManager;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoBootstrap;
import org.y0x79min.rPG_Server.playerinfo.PlayerInfoManager;
import org.y0x79min.rPG_Server.shop.ShopManager;
import org.y0x79min.rPG_Server.skillsystem.PlayerRideDisplayManager;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.slotmachine.SlotMachineManager;
import org.y0x79min.rPG_Server.worldtravel.MiningHomeCommand;
import org.y0x79min.rPG_Server.worldtravel.WorldTravelListener;
import org.y0x79min.rPG_Server.worldtravel.WorldTravelStore;

import java.util.Objects;

public final class RPG_Server extends JavaPlugin {

    private static RPG_Server instance;

    private AllMenu allMenu;
    private FishingSystemManager fishingSystemManager;
    private KillRewardManager rewardManager;
    private PlayerStateManager playerStateManager;
    private QuestManager questManager;
    private MonsterDamageListener dmageListender;

    private MobSpawner mobSpawner;
    private MonsterManager monsterManager;
    private MobTags mobTags;
    private TrainingBotManager trainingBotManager;
    private SulfurTrainingCubeManager sulfurTrainingCubeManager;

    private BossRegionManager bossRegionManager;
    private MiningWorldManager miningWorldManager;
    private CreakingReactiveStepSkill creakingReactiveStepSkill;
    private InfiniteTowerManager infiniteTowerManager;
    private BossChallengeManager bossChallengeManager;
    private PartyQuestManager partyQuestManager;
    private RankingManager rankingManager;

    private IslandStore islandStore;
    private IslandManager islandManager;

    private ShopManager shopManager;
    private WorldTravelStore worldTravelStore;
    private PlayerRideDisplayManager playerRideDisplayManager;
    private SkillSystemManager skillSystemManager;
    private PetSystemManager petSystemManager;

    private TutorialManager tutorialManager;
    private InGameTipManager inGameTipManager;
    private PlayerInfoBootstrap playerInfoBootstrap;
    private AttendanceManager attendanceManager;
    private TreasureEventManager treasureEventManager;
    private MonsterInvasionManager monsterInvasionManager;
    private DailyQuestManager dailyQuestManager;
    private BossRewardDropManager bossRewardDropManager;
    private SecondJobQuestManager secondJobQuestManager;
    private ThirdJobQuestManager thirdJobQuestManager;
    private TeleportDelayManager teleportDelayManager;
    private AbilityManager abilityManager;
    private FieldBossFinderManager fieldBossFinderManager;
    private PvpZoneManager pvpZoneManager;
    private BiomeSoulManager biomeSoulManager;
    private DatabaseManager databaseManager;
    private ExperiencePassManager experiencePassManager;
    private VanillaTreasureSpiderManager vanillaTreasureSpiderManager;
    private PromotionalReferralManager promotionalReferralManager;
    private AfkManager afkManager;

    private Cashweb cashWeb;
    private ServerManagementWeb serverManagementWeb;
    private CashChargeDialog cashChargeDialog;
    private CashShopManager cashShopManager;
    private BossRegionListener bossRegionListener;
    private GameLogManager gameLogManager;
    private AdminVoucherCommand adminVoucherCommand;

    private EnhancedItemStorageManager enhancedItemStorageManager;
    private EnhancedItemGuardListener enhancedItemGuardListener;

    private org.y0x79min.rPG_Server.trade.TradeManager tradeManager;
    private TrashBinManager trashBinManager;
    private SlotMachineManager slotMachineManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        databaseManager = new DatabaseManager(this);
        databaseManager.initialize();

        boolean productionPort = isProductionServerPort();
        cashWeb = new Cashweb(this);
        if (productionPort) {
            cashWeb.start();
            serverManagementWeb = new ServerManagementWeb(this);
            serverManagementWeb.start();
        } else {
            cashWeb.initializeStorage();
            getLogger().info("Minecraft server port is " + Bukkit.getPort()
                    + ", so CashWeb/ServerManagementWeb ports are disabled.");
        }
        gameLogManager = new GameLogManager(this);

        // saveResource("ranking.yml", false);
        instance = this;
        keepNormalWorldWeatherClear();
        Bukkit.getPluginManager().registerEvents(new EntityRightClickBlockListener(this), this);
        Bukkit.getPluginManager().registerEvents(new CrafterDisableListener(), this);
        Bukkit.removeRecipe(NamespacedKey.minecraft("respawn_anchor"));
        Bukkit.getPluginManager().registerEvents(new RespawnAnchorRestrictionListener(), this);
        monsterManager = new MonsterManager();
        mobTags = new MobTags(this);
        mobSpawner = new MobSpawner(this, monsterManager);
        trainingBotManager = new TrainingBotManager(this);
        sulfurTrainingCubeManager = new SulfurTrainingCubeManager(this);
        getServer().getPluginManager().registerEvents(mobSpawner, this);
        getServer().getPluginManager().registerEvents(sulfurTrainingCubeManager, this);
        bossRegionManager = new BossRegionManager(this, monsterManager, mobSpawner);
        bossRegionListener = new BossRegionListener(bossRegionManager, this);
        this.playerStateManager = new PlayerStateManager(this);
        this.experiencePassManager = new ExperiencePassManager(this, databaseManager.playerPasses());
        this.biomeSoulManager = new BiomeSoulManager(this);
        this.questManager = new QuestManager(this);
        this.rewardManager = new KillRewardManager(this);
        this.treasureEventManager = new TreasureEventManager(this, monsterManager);
        this.dailyQuestManager = new DailyQuestManager(this);
        this.bossRewardDropManager = new BossRewardDropManager(this);
        this.secondJobQuestManager = new SecondJobQuestManager(this);
        this.thirdJobQuestManager = new ThirdJobQuestManager(this);
        this.teleportDelayManager = new TeleportDelayManager(this);
        this.abilityManager = new AbilityManager(this);
        this.fieldBossFinderManager = new FieldBossFinderManager(this);
        this.pvpZoneManager = new PvpZoneManager(this);
        this.vanillaTreasureSpiderManager = new VanillaTreasureSpiderManager(this);
        Bukkit.getPluginManager().registerEvents(pvpZoneManager, this);
        this.allMenu = new AllMenu(this);
        this.rankingManager = new RankingManager(this);
        this.fishingSystemManager = new FishingSystemManager(this);
        this.dmageListender = new MonsterDamageListener(this, monsterManager, mobTags, bossRegionManager);
        this.worldTravelStore = new WorldTravelStore(this);
        this.playerRideDisplayManager = new PlayerRideDisplayManager(this);
        skillSystemManager = new SkillSystemManager(this);
        petSystemManager = new PetSystemManager(this);
        petSystemManager.tickFollow();
        miningWorldManager = new MiningWorldManager(this);
        miningWorldManager.enable();
        monsterInvasionManager = new MonsterInvasionManager(this);
        Objects.requireNonNull(getCommand("miningworld")).setExecutor(miningWorldManager);
        Objects.requireNonNull(getCommand("miningworld")).setTabCompleter(miningWorldManager);
        Objects.requireNonNull(getCommand("유황큐브")).setExecutor(sulfurTrainingCubeManager);
        Objects.requireNonNull(getCommand("유황큐브")).setTabCompleter(sulfurTrainingCubeManager);

        islandStore = new IslandStore(this);
        islandManager = new IslandManager(this, islandStore, /* worldTravelStore */ null);
        playerInfoBootstrap = new PlayerInfoBootstrap(this);
        afkManager = new AfkManager(this);
        Objects.requireNonNull(getCommand("잠수")).setExecutor(afkManager);
        Bukkit.getPluginManager().registerEvents(afkManager, this);
        promotionalReferralManager = new PromotionalReferralManager(this);
        Bukkit.getPluginManager().registerEvents(promotionalReferralManager, this);

        inGameTipManager = new InGameTipManager(this);
        inGameTipManager.start();

        tutorialManager = new TutorialManager(this, getPlayerInfoManager().getYml());
        tutorialManager.init();
        shopManager = new ShopManager(this, playerInfoBootstrap);
        Objects.requireNonNull(getCommand("상점")).setExecutor(shopManager);
        Objects.requireNonNull(getCommand("상점")).setTabCompleter(shopManager);
        Objects.requireNonNull(getCommand("ranking")).setExecutor(rankingManager);
        Objects.requireNonNull(getCommand("ranking")).setTabCompleter(rankingManager);
        ProfileCommand profileCommand = new ProfileCommand(this);
        Objects.requireNonNull(getCommand("프로필")).setExecutor(profileCommand);
        Objects.requireNonNull(getCommand("프로필")).setTabCompleter(profileCommand);
        creakingReactiveStepSkill = new CreakingReactiveStepSkill(this);
        this.tradeManager = new org.y0x79min.rPG_Server.trade.TradeManager(this);
        this.trashBinManager = new TrashBinManager(this);
        this.slotMachineManager = new SlotMachineManager(this);
        if (getCommand("trash") != null) {
            Objects.requireNonNull(getCommand("trash")).setExecutor(trashBinManager);
        }
        if (getCommand("슬롯머신") != null) {
            Objects.requireNonNull(getCommand("슬롯머신")).setExecutor(slotMachineManager);
            Objects.requireNonNull(getCommand("슬롯머신")).setTabCompleter(slotMachineManager);
        }
        Bukkit.getPluginManager().registerEvents(trashBinManager, this);
        Bukkit.getPluginManager().registerEvents(slotMachineManager, this);
        slotMachineManager.enable();
        adminVoucherCommand = new AdminVoucherCommand(this);
        if (getCommand("지급") != null) {
            Objects.requireNonNull(getCommand("지급")).setExecutor(adminVoucherCommand);
            Objects.requireNonNull(getCommand("지급")).setTabCompleter(adminVoucherCommand);
        }
        if (getCommand("교환권") != null) {
            Objects.requireNonNull(getCommand("교환권")).setExecutor(adminVoucherCommand);
            Objects.requireNonNull(getCommand("교환권")).setTabCompleter(adminVoucherCommand);
        }
        PhysicalVoucherManager physicalVoucherManager = new PhysicalVoucherManager(this);
        Objects.requireNonNull(getCommand("지급권")).setExecutor(physicalVoucherManager);
        Objects.requireNonNull(getCommand("지급권")).setTabCompleter(physicalVoucherManager);
        Bukkit.getPluginManager().registerEvents(physicalVoucherManager, this);

        // 4) 이벤트 등록
        AdminModerationCommand adminModerationCommand = new AdminModerationCommand(this);
        Objects.requireNonNull(getCommand("k")).setExecutor(adminModerationCommand);
        Objects.requireNonNull(getCommand("k")).setTabCompleter(adminModerationCommand);
        Objects.requireNonNull(getCommand("b")).setExecutor(adminModerationCommand);
        Objects.requireNonNull(getCommand("b")).setTabCompleter(adminModerationCommand);
        Objects.requireNonNull(getCommand("t")).setExecutor(adminModerationCommand);
        Objects.requireNonNull(getCommand("t")).setTabCompleter(adminModerationCommand);
        FieldBossCommand fieldBossCommand = new FieldBossCommand(this);
        Objects.requireNonNull(getCommand("필드보스")).setExecutor(fieldBossCommand);
        Objects.requireNonNull(getCommand("필드보스")).setTabCompleter(fieldBossCommand);
        Objects.requireNonNull(getCommand("경쿠")).setExecutor(playerStateManager.getBuffManager());
        Objects.requireNonNull(getCommand("경쿠")).setTabCompleter(playerStateManager.getBuffManager());
        getServer().getPluginManager().registerEvents(experiencePassManager, this);
        getServer().getPluginManager().registerEvents(playerStateManager, this);
        getServer().getPluginManager().registerEvents(playerStateManager.getBuffManager(), this);
        getServer().getPluginManager().registerEvents(biomeSoulManager, this);
        getServer().getPluginManager().registerEvents(questManager, this);
        getServer().getPluginManager().registerEvents(rewardManager, this);
        getServer().getPluginManager().registerEvents(allMenu, this);
        getServer().getPluginManager().registerEvents(fishingSystemManager, this);
        getServer().getPluginManager().registerEvents(dmageListender, this);
        getServer().getPluginManager().registerEvents(bossRegionListener, this);
        getServer().getPluginManager().registerEvents(new ParticleWarningListener(this), this);
        getServer().getPluginManager().registerEvents(treasureEventManager, this);
        getServer().getPluginManager().registerEvents(monsterInvasionManager, this);
        getServer().getPluginManager().registerEvents(dailyQuestManager, this);
        getServer().getPluginManager().registerEvents(bossRewardDropManager, this);
        getServer().getPluginManager().registerEvents(secondJobQuestManager, this);
        getServer().getPluginManager().registerEvents(thirdJobQuestManager, this);
        getServer().getPluginManager().registerEvents(teleportDelayManager, this);
        getServer().getPluginManager().registerEvents(vanillaTreasureSpiderManager, this);
        HiddenTreasureChestListener hiddenTreasureChestListener = new HiddenTreasureChestListener(this);
        getServer().getPluginManager().registerEvents(hiddenTreasureChestListener, this);
        if (getCommand("보물상자") != null) {
            Objects.requireNonNull(getCommand("보물상자")).setExecutor(hiddenTreasureChestListener);
            Objects.requireNonNull(getCommand("보물상자")).setTabCompleter(hiddenTreasureChestListener);
        }
        // 몬스터 죽음 처리
        getServer().getPluginManager().registerEvents(
                new MonsterDeathListener(monsterManager, mobTags, playerStateManager, bossRegionManager, this), this);
        infiniteTowerManager = new InfiniteTowerManager(this, mobSpawner);
        if (getCommand("시련의탑") != null) {
            Objects.requireNonNull(getCommand("시련의탑")).setExecutor(infiniteTowerManager);
            Objects.requireNonNull(getCommand("시련의탑")).setTabCompleter(infiniteTowerManager);
        }
        bossChallengeManager = new BossChallengeManager(this);
        partyQuestManager = new PartyQuestManager(this);
        Bukkit.getPluginManager().registerEvents(
                new WorldTravelListener(worldTravelStore, infiniteTowerManager, bossChallengeManager), this);
        getServer().getPluginManager().registerEvents(new OreBonusListener(), this);
        getServer().getPluginManager().registerEvents(new EquipmentRepairNpcListener(this), this);
        getServer().getPluginManager().registerEvents(new NurseNpcListener(this), this);
        getServer().getPluginManager().registerEvents(skillSystemManager, this);
        getServer().getPluginManager().registerEvents(petSystemManager, this);
        getServer().getPluginManager().registerEvents(infiniteTowerManager, this);
        getServer().getPluginManager().registerEvents(bossChallengeManager, this);
        getServer().getPluginManager().registerEvents(partyQuestManager, this);
        Bukkit.getPluginManager().registerEvents(new BossBoatBlockListener(this), this);
        this.rankingManager.enable();
        attendanceManager = new AttendanceManager(this, getPlayerInfoManager().getYml());
        attendanceManager.init();

        cashChargeDialog = new CashChargeDialog(this);
        cashShopManager = new CashShopManager(this);

        MiningHomeCommand miningHomeCommand = new MiningHomeCommand(this, worldTravelStore);

        getCommand("sh").setExecutor(miningHomeCommand);
        getCommand("h").setExecutor(miningHomeCommand);

        // 추천
        if (!productionPort) {
            getLogger().info("마인크래프트 서버 포트가 " + Bukkit.getPort()
                    + "이므로 VotifierPlus 추천 보상 연동을 비활성화합니다.");
        } else if (Bukkit.getPluginManager().getPlugin("VotifierPlus") != null) {
            Bukkit.getPluginManager().registerEvents(new VoteListener(this), this);
            getLogger().info("VotifierPlus 추천 보상 연동 활성화");
        } else {
            getLogger().warning("VotifierPlus가 없어 추천 보상 기능은 비활성화됩니다.");
        }

        for (World world : Bukkit.getWorlds()) {
            world.setGameRule(GameRule.LOCATOR_BAR, false);
        }

        this.enhancedItemStorageManager = new EnhancedItemStorageManager(this);
        Bukkit.getPluginManager().registerEvents(enhancedItemStorageManager, this);

        // 스킬 주기 실행
        new MonsterSkillTask(this, monsterManager).runTaskTimer(this, 20L, 10L);
        // 5) 기존 코드 유지
        Enchant.init(this);
        if (getCommand("흡수전용재료") != null) {
            AbsorbDedicatedMaterialCommand absorbMaterialCommand = new AbsorbDedicatedMaterialCommand(this);
            Objects.requireNonNull(getCommand("흡수전용재료")).setExecutor(absorbMaterialCommand);
            Objects.requireNonNull(getCommand("흡수전용재료")).setTabCompleter(absorbMaterialCommand);
        }

        syncOnlinePlayersToDatabase();
        experiencePassManager.loadOnlinePlayers();
        playerStateManager.initializeOnlinePlayersAfterEnable();

        if (petSystemManager != null) {
            petSystemManager.summonSavedPetsForOnlinePlayers();
        }
        if (trainingBotManager != null) {
            trainingBotManager.scheduleSpawnOnEnable();
        }
        if (sulfurTrainingCubeManager != null) {
            sulfurTrainingCubeManager.enable();
        }
        Bukkit.getConsoleSender().sendMessage("§f[§a달숲 서버§f] §e플러그인 활성화됨 §c화이팅!!!!! §8| §bwith §fCodex");

    }

    private boolean isProductionServerPort() {
        return Bukkit.getPort() == 25565;
    }

    private void syncOnlinePlayersToDatabase() {
        if (playerInfoBootstrap != null && playerInfoBootstrap.getManager() != null) {
            playerInfoBootstrap.getManager().syncOnlinePlayersToDatabase();
        }

        if (playerStateManager != null) {
            Bukkit.getOnlinePlayers().forEach(player -> {
                PlayerState state = playerStateManager.getState(player.getUniqueId());
                if (state != null) {
                    playerStateManager.getYmlManager().save(player, state);
                }
            });
        }
    }

    @Override
    public void onDisable() {
        Bukkit.getConsoleSender().sendMessage("§f[§a달숲 서버§f] §4플러그인 비활성화");

        if (cashWeb != null) {
            cashWeb.stop();
        }
        if (serverManagementWeb != null) {
            serverManagementWeb.stop();
        }
        if (cashShopManager != null) {
            cashShopManager.shutdown();
        }
        if (trashBinManager != null) {
            trashBinManager.dropAllPendingItems();
        }
        if (slotMachineManager != null) {
            slotMachineManager.shutdown();
        }
        if (gameLogManager != null) {
            gameLogManager.close();
        }

        if (bossRegionManager != null) {
            bossRegionManager.shutdown();
        }

        if (miningWorldManager != null)
            miningWorldManager.disable();

        if (monsterInvasionManager != null) {
            monsterInvasionManager.shutdown();
        }

        syncOnlinePlayersToDatabase();

        if (infiniteTowerManager != null) {
            infiniteTowerManager.shutdown();
        }

        if (bossChallengeManager != null) {
            bossChallengeManager.shutdown();
        }
        if (partyQuestManager != null) {
            partyQuestManager.shutdown();
        }

        if (rankingManager != null) {
            rankingManager.disable();
        }

        if (inGameTipManager != null) {
            inGameTipManager.stop();
        }

        if (petSystemManager != null) {
            petSystemManager.despawnAllPetsOnDisable();
        }
        if (trainingBotManager != null) {
            trainingBotManager.shutdown();
        }
        if (sulfurTrainingCubeManager != null) {
            sulfurTrainingCubeManager.shutdown();
        }
        if (skillSystemManager != null) {
            skillSystemManager.shutdown();
        }
        if (playerStateManager != null && playerStateManager.getBuffManager() != null) {
            playerStateManager.getBuffManager().shutdown();
        }
        if (experiencePassManager != null) {
            experiencePassManager.shutdown();
        }
        if (fieldBossFinderManager != null) {
            fieldBossFinderManager.shutdown();
        }
        if (afkManager != null) {
            afkManager.shutdown();
        }

        if (playerInfoBootstrap != null && playerInfoBootstrap.getManager() != null) {
            playerInfoBootstrap.getManager().shutdown();
        }
        if (islandManager != null) {
            islandManager.shutdown();
        }
        if (databaseManager != null) {
            databaseManager.shutdown();
        }
    }

    public MonsterManager getMonsterManager() {
        return monsterManager;
    }

    public MobSpawner getMobSpawner() {
        return mobSpawner;
    }

    public KillRewardManager getRewardManager() {
        return rewardManager;
    }

    public TrainingBotManager getTrainingBotManager() {
        return trainingBotManager;
    }

    public SulfurTrainingCubeManager getSulfurTrainingCubeManager() {
        return sulfurTrainingCubeManager;
    }

    public static RPG_Server getInstance() {
        return instance;
    }

    private void keepNormalWorldWeatherClear() {
        World world = Bukkit.getWorld("world");
        if (world == null)
            return;

        world.setStorm(false);
        world.setThundering(false);
        world.setWeatherDuration(Integer.MAX_VALUE);
        world.setThunderDuration(0);
        world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
    }

    public PlayerStateManager getPlayerStateManager() {
        return playerStateManager;
    }

    public QuestManager getQuestManager() {
        return questManager;
    }

    public BossRegionManager getBossRegionManager() {
        return bossRegionManager;
    }

    public MiningWorldManager getMiningWorldManager() {
        return miningWorldManager;
    }

    public IslandManager getIslandManager() {
        return islandManager;
    }

    public PlayerInfoManager getPlayerInfoManager() {
        return playerInfoBootstrap.getManager();
    }

    public ShopManager getShopManager() {
        return shopManager;
    }

    public InfiniteTowerManager getInfiniteTowerManager() {
        return infiniteTowerManager;
    }

    public BossChallengeManager getBossChallengeManager() {
        return bossChallengeManager;
    }

    public FishingSystemManager getFishingSystemManager() {
        return fishingSystemManager;
    }

    public RankingManager getRankingManager() {
        return rankingManager;
    }

    public WorldTravelStore getWorldTravelStore() {
        return worldTravelStore;
    }

    public SkillSystemManager getSkillSystemManager() {
        return skillSystemManager;
    }

    public BiomeSoulManager getBiomeSoulManager() {
        return biomeSoulManager;
    }

    public PlayerRideDisplayManager getPlayerRideDisplayManager() {
        return playerRideDisplayManager;
    }

    public PvpZoneManager getPvpZoneManager() {
        return pvpZoneManager;
    }

    public AfkManager getAfkManager() {
        return afkManager;
    }

    public MonsterDamageListener getMonsterDamageListener() {
        return dmageListender;
    }

    public PetSystemManager getPetSystemManager() {
        return petSystemManager;
    }

    public TutorialManager getTutorialManager() {
        return tutorialManager;
    }

    public AttendanceManager getAttendanceManager() {
        return attendanceManager;
    }

    public TreasureEventManager getTreasureEventManager() {
        return treasureEventManager;
    }

    public MonsterInvasionManager getMonsterInvasionManager() {
        return monsterInvasionManager;
    }

    public DailyQuestManager getDailyQuestManager() {
        return dailyQuestManager;
    }

    public BossRewardDropManager getBossRewardDropManager() {
        return bossRewardDropManager;
    }

    public SecondJobQuestManager getSecondJobQuestManager() {
        return secondJobQuestManager;
    }

    public ThirdJobQuestManager getThirdJobQuestManager() {
        return thirdJobQuestManager;
    }

    public TeleportDelayManager getTeleportDelayManager() {
        return teleportDelayManager;
    }

    public AbilityManager getAbilityManager() {
        return abilityManager;
    }

    public FieldBossFinderManager getFieldBossFinderManager() {
        return fieldBossFinderManager;
    }

    public AllMenu getAllMenu() {
        return allMenu;
    }

    public Cashweb getCashweb() {
        return cashWeb;
    }

    public BossRegionListener getBossRegionListener() {
        return bossRegionListener;
    }

    public CashChargeDialog getCashChargeDialog() {
        return cashChargeDialog;
    }

    public CashShopManager getCashShopManager() {
        return cashShopManager;
    }

    public GameLogManager getGameLogManager() {
        return gameLogManager;
    }

    public org.y0x79min.rPG_Server.trade.TradeManager getTradeManager() {
        return tradeManager;
    }

    public EnhancedItemStorageManager getEnhancedItemStorageManager() {
        return enhancedItemStorageManager;
    }

    public EnhancedItemGuardListener getEnhancedItemGuardListener() {
        return enhancedItemGuardListener;
    }

    public void setEnhancedItemGuardListener(EnhancedItemGuardListener enhancedItemGuardListener) {
        this.enhancedItemGuardListener = enhancedItemGuardListener;
    }

    public DatabaseManager getDatabaseManager() {
        return databaseManager;
    }

    public ExperiencePassManager getExperiencePassManager() {
        return experiencePassManager;
    }

    public VanillaTreasureSpiderManager getVanillaTreasureSpiderManager() {
        return vanillaTreasureSpiderManager;
    }

    public PromotionalReferralManager getPromotionalReferralManager() {
        return promotionalReferralManager;
    }

    public PartyQuestManager getPartyQuestManager() {
        return partyQuestManager;
    }

    public SlotMachineManager getSlotMachineManager() {
        return slotMachineManager;
    }
}
