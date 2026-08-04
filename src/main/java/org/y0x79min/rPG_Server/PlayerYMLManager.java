package org.y0x79min.rPG_Server;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.y0x79min.rPG_Server.boss.BossRegionType;
import org.y0x79min.rPG_Server.database.PlayerDataRepository;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class PlayerYMLManager {

    private final RPG_Server plugin;
    private final File playerDir;
    private final PlayerDataRepository repository;

    public PlayerYMLManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.playerDir = new File(plugin.getDataFolder(), "players");
        this.repository = plugin.getDatabaseManager() == null ? null : plugin.getDatabaseManager().players();
        if (!playerDir.exists()) {
            playerDir.mkdirs();
        }
    }

    private File getPlayerFile(UUID uuid) {
        return new File(playerDir, uuid.toString() + ".yml");
    }

    // ✅ 들어온 키를 최종적으로 BossRegionType enum key(name)로 통일
    private String normalizeBossKey(String key) {
        if (key == null || key.isBlank()) return null;

        // 1) 이미 enum key면 그대로
        try {
            return BossRegionType.valueOf(key).name();
        } catch (IllegalArgumentException ignored) {
        }

        // 2) 보스 이름이면 enum key로 변환
        for (BossRegionType t : BossRegionType.values()) {
            if (key.equals(t.getBossTitleKo())) {
                return t.name();
            }
        }

        // 3) 지역명이면 enum key로 변환
        for (BossRegionType t : BossRegionType.values()) {
            if (key.equals(t.getDisplayNameKo())) {
                return t.name();
            }
        }

        // 4) 알 수 없으면 그대로 둠
        return key;
    }

    public PlayerState loadOrCreate(Player player) {
        YamlConfiguration cfg = loadConfig(player.getUniqueId());

        int level = cfg.getInt("level", 1);
        int exp = cfg.getInt("exp", 0);

        PlayerState state = new PlayerState(player.getUniqueId());
        state.setLevel(level);
        state.setExp(exp);

        double currentHealth = cfg.getDouble("currentHealth", -1);
        double currentMana = cfg.getDouble("currentMana", -1);
        state.setCurrentHealthRaw(currentHealth);
        state.setCurrentManaRaw(currentMana);

        // ✅ bossSouls.<ENUM_KEY> = int(영혼레벨 or 적용값)
        ConfigurationSection soulSec = cfg.getConfigurationSection("bossSouls");
        if (soulSec != null) {
            for (String key : soulSec.getKeys(false)) {
                int v = soulSec.getInt(key, 0);
                String enumKey = normalizeBossKey(key);
                if (enumKey != null) {
                    state.getBossSoulExtraAttack().put(enumKey, v);
                }
            }
        }

        // 타입 정보가 별도 저장 안 되어도 enum에서 복원 가능하므로 다시 채워 넣기
        for (String key : state.getBossSoulExtraAttack().keySet()) {
            try {
                BossRegionType type = BossRegionType.valueOf(key);
                state.getBossSoulStatTypeByRegion().put(key, type.getSoulStat().name());
            } catch (IllegalArgumentException ignored) {
            }
        }

        loadBiomeSouls(cfg, state);

        loadBuffs(cfg, state);

        List<String> achievements = cfg.getStringList("achievements");
        state.getAchievementIds().addAll(achievements);

        ConfigurationSection achProgSec = cfg.getConfigurationSection("achievementProgress");
        if (achProgSec != null) {
            for (String key : achProgSec.getKeys(false)) {
                int v = achProgSec.getInt(key, 0);
                if (v > 0) {
                    state.getAchievementProgress().put(key, v);
                }
            }
        }

        ConfigurationSection achAtSec = cfg.getConfigurationSection("achievementCompletedAt");
        if (achAtSec != null) {
            for (String key : achAtSec.getKeys(false)) {
                long ts = achAtSec.getLong(key, 0L);
                if (ts > 0) {
                    state.getAchievementAchievedAt().put(key, ts);
                }
            }
        }

        for (String id : state.getAchievementIds()) {
            state.getAchievementAchievedAt().putIfAbsent(id, System.currentTimeMillis());
        }

        String equipped = cfg.getString("equippedAchievement", null);
        if (equipped != null && !equipped.isBlank()) {
            state.setEquippedAchievementId(equipped);
        }
        ConfigurationSection lifeSec = cfg.getConfigurationSection("lifeSkills");
        if (lifeSec != null) {
            for (String key : state.getLifeSkillLevels().keySet()) {
                int lvl = Math.max(1, Math.min(10, lifeSec.getInt(key + ".level", 1)));
                int lifeExp = Math.max(0, lifeSec.getInt(key + ".exp", 0));
                state.getLifeSkillLevels().put(key, lvl);
                state.getLifeSkillExp().put(key, lifeExp);
            }
        }
        ConfigurationSection gachaSec = cfg.getConfigurationSection("gachaSkills");
        if (gachaSec != null) {
            loadSkillSection(gachaSec, state.getGachaSkillLevels(), state.getGachaSkillExp(), state.getGachaSkillEnabled(),0);
        }
        ConfigurationSection normalSec = cfg.getConfigurationSection("normalSkills");
        if (normalSec != null) {
            loadSkillSection(normalSec, state.getNormalSkillLevels(), state.getNormalSkillExp(), state.getNormalSkillEnabled(), 1, false);
        }
        ConfigurationSection petSec = cfg.getConfigurationSection("petSkills");
        if (petSec != null) {
            loadSkillSection(petSec, state.getPetLevels(), state.getPetExp(),0);
        }
        state.setPetFood(Math.max(0, cfg.getInt("petFood", 0)));
        state.setSummonedPetId(cfg.getString("petSummoned", ""));
        loadAccountFields(cfg, state);
        ConfigurationSection shortcutSec = cfg.getConfigurationSection("skillShortcuts");
        if (shortcutSec != null) {
            for (String key : shortcutSec.getKeys(false)) {
                ConfigurationSection child = shortcutSec.getConfigurationSection(key);
                if (child != null) {
                    for (String sub : child.getKeys(false)) {
                        String id = child.getString(sub, "");
                        if (id != null && !id.isBlank()) {
                            state.getSkillShortcuts().put(key + "." + sub, id);
                        }
                    }
                    continue;
                }
                String decodedKey = decodeSkillKey(key);
                String id = shortcutSec.getString(key, "");
                if (id != null && !id.isBlank()) {
                    state.getSkillShortcuts().put(decodedKey, id);
                }
            }
        }
        migrateChangedSkillShortcutKeys(state);

        cfg.set("level", state.getLevel());
        cfg.set("exp", state.getExp());
        cfg.set("currentHealth", state.getCurrentHealth());
        cfg.set("currentMana", state.getCurrentMana());

        if (!cfg.isConfigurationSection("bossSouls")) cfg.createSection("bossSouls");
        if (!cfg.isConfigurationSection("buffs")) cfg.createSection("buffs");
        if (!cfg.isList("achievements")) cfg.set("achievements", state.getAchievementIds().stream().toList());
        if (!cfg.isConfigurationSection("achievementProgress")) cfg.createSection("achievementProgress");
        if (!cfg.isConfigurationSection("achievementCompletedAt")) cfg.createSection("achievementCompletedAt");
        if (!cfg.isConfigurationSection("lifeSkills")) cfg.createSection("lifeSkills");
        if (!cfg.isConfigurationSection("gachaSkills")) cfg.createSection("gachaSkills");
        cfg.set("sGachaSkillSp", null);
        if (!cfg.isConfigurationSection("normalSkills")) cfg.createSection("normalSkills");
        if (!cfg.isConfigurationSection("skillShortcuts")) cfg.createSection("skillShortcuts");
        if (!cfg.isConfigurationSection("petSkills")) cfg.createSection("petSkills");
        if (!cfg.isSet("petFood")) cfg.set("petFood", state.getPetFood());
        if (!cfg.isSet("petSummoned")) cfg.set("petSummoned", state.getSummonedPetId());
        if (cfg.get("equippedAchievement") == null) cfg.set("equippedAchievement", state.getEquippedAchievementId());
        saveState(player.getUniqueId(), buildConfigFromState(state));

        return state;
    }

    public void save(Player player, PlayerState state) {
        saveState(player.getUniqueId(), buildConfigFromState(state));
    }

    private YamlConfiguration buildConfigFromState(PlayerState state) {
        YamlConfiguration cfg = new YamlConfiguration();

        cfg.set("level", state.getLevel());
        cfg.set("exp", state.getExp());
        cfg.set("currentHealth", state.getCurrentHealth());
        cfg.set("currentMana", state.getCurrentMana());

        // bossSouls
        ConfigurationSection soulSec = cfg.createSection("bossSouls");
        for (var entry : state.getBossSoulExtraAttack().entrySet()) {
            String enumKey = normalizeBossKey(entry.getKey());
            if (enumKey != null) {
                soulSec.set(enumKey, entry.getValue());
            }
        }

        ConfigurationSection biomeSoulSec = cfg.createSection("biomeSouls");
        for (var entry : state.getBiomeSoulLevels().entrySet()) {
            if (entry.getValue() != null && entry.getValue() > 0) {
                biomeSoulSec.set(entry.getKey(), entry.getValue());
            }
        }

        // buffs
        ConfigurationSection buffSec = cfg.createSection("buffs");
        for (var entry : state.getActiveBuffs().entrySet()) {
            ActiveBuff active = entry.getValue();
            if (active == null)
                continue;
            ConfigurationSection b = buffSec.createSection(entry.getKey());
            b.set("expireAt", active.getExpireAt());
            b.set("effectType", active.getEffectType() == null ? null : active.getEffectType().name());
            b.set("value", active.getValue());
            b.set("displayText", active.getDisplayText());
            b.set("durationSeconds", active.getDurationSeconds());
        }

        cfg.set("achievements", state.getAchievementIds().stream().toList());

        ConfigurationSection achProgSec = cfg.createSection("achievementProgress");
        for (var entry : state.getAchievementProgress().entrySet()) {
            if (entry.getValue() != null && entry.getValue() > 0) {
                achProgSec.set(entry.getKey(), entry.getValue());
            }
        }

        ConfigurationSection achAtSec = cfg.createSection("achievementCompletedAt");
        for (var entry : state.getAchievementAchievedAt().entrySet()) {
            if (entry.getValue() != null && entry.getValue() > 0L) {
                achAtSec.set(entry.getKey(), entry.getValue());
            }
        }

        cfg.set("equippedAchievement", state.getEquippedAchievementId());

        ConfigurationSection lifeSec = cfg.createSection("lifeSkills");
        for (String key : state.getLifeSkillLevels().keySet()) {
            ConfigurationSection one = lifeSec.createSection(key);
            one.set("level", Math.max(1, Math.min(10, state.getLifeSkillLevels().getOrDefault(key, 1))));
            one.set("exp", Math.max(0, state.getLifeSkillExp().getOrDefault(key, 0)));
        }
        ConfigurationSection gachaSec = cfg.createSection("gachaSkills");
        for (String key : state.getGachaSkillLevels().keySet()) {
            if ("gacha.s.bow_master".equals(key)) continue;
            ConfigurationSection one = gachaSec.createSection(encodeSkillKey(key));
            one.set("level", Math.max(0, state.getGachaSkillLevels().getOrDefault(key, 0)));
            one.set("exp", Math.max(0, state.getGachaSkillExp().getOrDefault(key, 0)));
            one.set("enabled", state.getGachaSkillEnabled().getOrDefault(key, true));
        }
        cfg.set("sGachaSkillSp", null);
        ConfigurationSection normalSec = cfg.createSection("normalSkills");
        for (String key : state.getNormalSkillLevels().keySet()) {
            ConfigurationSection one = normalSec.createSection(encodeSkillKey(key));
            one.set("level", Math.max(1, state.getNormalSkillLevels().getOrDefault(key, 1)));
            one.set("exp", Math.max(0, state.getNormalSkillExp().getOrDefault(key, 0)));
            if (state.getNormalSkillEnabled().containsKey(key)) {
                one.set("enabled", state.getNormalSkillEnabled().getOrDefault(key, false));
            }
        }
        ConfigurationSection shortcutSec = cfg.createSection("skillShortcuts");
        for (var e : state.getSkillShortcuts().entrySet()) {
            if (e.getValue() != null && !e.getValue().isBlank()) {
                shortcutSec.set(encodeSkillKey(e.getKey()), e.getValue());
            }
        }
        ConfigurationSection petSec = cfg.createSection("petSkills");
        for (String key : state.getPetLevels().keySet()) {
            ConfigurationSection one = petSec.createSection(encodeSkillKey(key));
            one.set("level", Math.max(0, state.getPetLevels().getOrDefault(key, 0)));
            one.set("exp", Math.max(0, state.getPetExp().getOrDefault(key, 0)));
        }
        cfg.set("petFood", Math.max(0, state.getPetFood()));
        cfg.set("petSummoned", state.getSummonedPetId());
        saveAccountFields(cfg, state);
        return cfg;
    }

    private void saveConfig(File file, YamlConfiguration cfg) {
        try {
            cfg.save(file);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }
    private void loadSkillSection(ConfigurationSection root,
                                  java.util.Map<String, Integer> levelMap,
                                  java.util.Map<String, Integer> expMap,
                                  int minLevel) {
        for (String key : root.getKeys(false)) {
            ConfigurationSection child = root.getConfigurationSection(key);
            if (child != null) {
                collectSkillNodes(child, key, levelMap, expMap, minLevel);
            }
        }
    }

    private void loadSkillSection(ConfigurationSection root,
                                  java.util.Map<String, Integer> levelMap,
                                  java.util.Map<String, Integer> expMap,
                                  java.util.Map<String, Boolean> enabledMap,
                                  int minLevel) {
        loadSkillSection(root, levelMap, expMap, enabledMap, minLevel, true);
    }

    private void loadSkillSection(ConfigurationSection root,
                                  java.util.Map<String, Integer> levelMap,
                                  java.util.Map<String, Integer> expMap,
                                  java.util.Map<String, Boolean> enabledMap,
                                  int minLevel,
                                  boolean defaultEnabled) {
        for (String key : root.getKeys(false)) {
            ConfigurationSection child = root.getConfigurationSection(key);
            if (child != null) {
                collectSkillNodes(child, key, levelMap, expMap, enabledMap, minLevel, defaultEnabled);
            }
        }
    }

    private void collectSkillNodes(ConfigurationSection sec,
                                   String path,
                                   java.util.Map<String, Integer> levelMap,
                                   java.util.Map<String, Integer> expMap,
                                   int minLevel) {
        if (sec.isSet("level") || sec.isSet("exp")) {
            String skillId = decodeSkillKey(path);
            int lvl = Math.max(minLevel, sec.getInt("level", minLevel));
            int skillExp = Math.max(0, sec.getInt("exp", 0));
            levelMap.put(skillId, lvl);
            expMap.put(skillId, skillExp);
        }

        for (String key : sec.getKeys(false)) {
            ConfigurationSection child = sec.getConfigurationSection(key);
            if (child == null) continue;
            collectSkillNodes(child, path + "." + key, levelMap, expMap, minLevel);
        }
    }

    private void collectSkillNodes(ConfigurationSection sec,
                                   String path,
                                   java.util.Map<String, Integer> levelMap,
                                   java.util.Map<String, Integer> expMap,
                                   java.util.Map<String, Boolean> enabledMap,
                                   int minLevel) {
        collectSkillNodes(sec, path, levelMap, expMap, enabledMap, minLevel, true);
    }

    private void collectSkillNodes(ConfigurationSection sec,
                                   String path,
                                   java.util.Map<String, Integer> levelMap,
                                   java.util.Map<String, Integer> expMap,
                                   java.util.Map<String, Boolean> enabledMap,
                                   int minLevel,
                                   boolean defaultEnabled) {
        if (sec.isSet("level") || sec.isSet("exp") || sec.isSet("enabled")) {
            String skillId = decodeSkillKey(path);
            int lvl = Math.max(minLevel, sec.getInt("level", minLevel));
            int skillExp = Math.max(0, sec.getInt("exp", 0));
            levelMap.put(skillId, lvl);
            expMap.put(skillId, skillExp);
            enabledMap.put(skillId, sec.getBoolean("enabled", defaultEnabled));
        }

        for (String key : sec.getKeys(false)) {
            ConfigurationSection child = sec.getConfigurationSection(key);
            if (child == null) continue;
            collectSkillNodes(child, path + "." + key, levelMap, expMap, enabledMap, minLevel, defaultEnabled);
        }
    }

    private String encodeSkillKey(String id) {
        if (id == null) return "";
        return id.replace(".", "__dot__");
    }

    private String decodeSkillKey(String encoded) {
        if (encoded == null) return "";
        if (encoded.contains("__dot__")) return encoded.replace("__dot__", ".");
        return encoded;
    }

    private void loadBuffs(YamlConfiguration cfg, PlayerState state) {
        ConfigurationSection buffSec = cfg.getConfigurationSection("buffs");
        if (buffSec == null)
            return;

        long now = System.currentTimeMillis();
        for (String key : buffSec.getKeys(false)) {
            long expireAt = buffSec.getLong(key + ".expireAt", 0L);
            if (expireAt <= now)
                continue;

            ActiveBuff.EffectType effectType = ActiveBuff.EffectType.parse(
                    buffSec.getString(key + ".effectType", null));
            ActiveBuff active;
            if (effectType == null) {
                active = ActiveBuff.legacy(key, expireAt);
            } else {
                double value = buffSec.getDouble(key + ".value", 0.0);
                String displayText = buffSec.getString(key + ".displayText", key);
                long durationSeconds = Math.max(1L,
                        buffSec.getLong(key + ".durationSeconds", (expireAt - now + 999L) / 1000L));
                active = new ActiveBuff(key, effectType, value, displayText, durationSeconds, expireAt);
            }

            if (active != null)
                state.getActiveBuffs().put(key, active);
        }
    }

    public PlayerState loadOrCreate(UUID uuid) {
        YamlConfiguration cfg = loadConfig(uuid);

        int level = cfg.getInt("level", 1);
        int exp = cfg.getInt("exp", 0);

        PlayerState state = new PlayerState(uuid);
        state.setLevel(level);
        state.setExp(exp);

        double currentHealth = cfg.getDouble("currentHealth", -1);
        double currentMana = cfg.getDouble("currentMana", -1);
        state.setCurrentHealthRaw(currentHealth);
        state.setCurrentManaRaw(currentMana);

        ConfigurationSection soulSec = cfg.getConfigurationSection("bossSouls");
        if (soulSec != null) {
            for (String key : soulSec.getKeys(false)) {
                int v = soulSec.getInt(key, 0);
                String enumKey = normalizeBossKey(key);
                if (enumKey != null) {
                    state.getBossSoulExtraAttack().put(enumKey, v);
                }
            }
        }

        for (String key : state.getBossSoulExtraAttack().keySet()) {
            try {
                BossRegionType type = BossRegionType.valueOf(key);
                state.getBossSoulStatTypeByRegion().put(key, type.getSoulStat().name());
            } catch (IllegalArgumentException ignored) {
            }
        }

        loadBiomeSouls(cfg, state);

        loadBuffs(cfg, state);

        List<String> achievements = cfg.getStringList("achievements");
        state.getAchievementIds().addAll(achievements);

        ConfigurationSection achProgSec = cfg.getConfigurationSection("achievementProgress");
        if (achProgSec != null) {
            for (String key : achProgSec.getKeys(false)) {
                int v = achProgSec.getInt(key, 0);
                if (v > 0) {
                    state.getAchievementProgress().put(key, v);
                }
            }
        }

        ConfigurationSection achAtSec = cfg.getConfigurationSection("achievementCompletedAt");
        if (achAtSec != null) {
            for (String key : achAtSec.getKeys(false)) {
                long ts = achAtSec.getLong(key, 0L);
                if (ts > 0) {
                    state.getAchievementAchievedAt().put(key, ts);
                }
            }
        }

        for (String id : state.getAchievementIds()) {
            state.getAchievementAchievedAt().putIfAbsent(id, System.currentTimeMillis());
        }

        String equipped = cfg.getString("equippedAchievement", null);
        if (equipped != null && !equipped.isBlank()) {
            state.setEquippedAchievementId(equipped);
        }

        ConfigurationSection lifeSec = cfg.getConfigurationSection("lifeSkills");
        if (lifeSec != null) {
            for (String key : state.getLifeSkillLevels().keySet()) {
                int lvl = Math.max(1, Math.min(10, lifeSec.getInt(key + ".level", 1)));
                int lifeExp = Math.max(0, lifeSec.getInt(key + ".exp", 0));
                state.getLifeSkillLevels().put(key, lvl);
                state.getLifeSkillExp().put(key, lifeExp);
            }
        }

        ConfigurationSection gachaSec = cfg.getConfigurationSection("gachaSkills");
        if (gachaSec != null) {
            loadSkillSection(gachaSec, state.getGachaSkillLevels(), state.getGachaSkillExp(), state.getGachaSkillEnabled(), 0);
        }

        ConfigurationSection normalSec = cfg.getConfigurationSection("normalSkills");
        if (normalSec != null) {
            loadSkillSection(normalSec, state.getNormalSkillLevels(), state.getNormalSkillExp(), state.getNormalSkillEnabled(), 1, false);
        }

        ConfigurationSection petSec = cfg.getConfigurationSection("petSkills");
        if (petSec != null) {
            loadSkillSection(petSec, state.getPetLevels(), state.getPetExp(), 0);
        }

        state.setPetFood(Math.max(0, cfg.getInt("petFood", 0)));
        state.setSummonedPetId(cfg.getString("petSummoned", ""));
        loadAccountFields(cfg, state);

        ConfigurationSection shortcutSec = cfg.getConfigurationSection("skillShortcuts");
        if (shortcutSec != null) {
            for (String key : shortcutSec.getKeys(false)) {
                ConfigurationSection child = shortcutSec.getConfigurationSection(key);
                if (child != null) {
                    for (String sub : child.getKeys(false)) {
                        String id = child.getString(sub, "");
                        if (id != null && !id.isBlank()) {
                            state.getSkillShortcuts().put(key + "." + sub, id);
                        }
                    }
                    continue;
                }

                String decodedKey = decodeSkillKey(key);
                String id = shortcutSec.getString(key, "");
                if (id != null && !id.isBlank()) {
                    state.getSkillShortcuts().put(decodedKey, id);
                }
            }
        }
        migrateChangedSkillShortcutKeys(state);

        saveState(uuid, buildConfigFromState(state));

        return state;
    }

    private void migrateChangedSkillShortcutKeys(PlayerState state) {
        if (state == null) return;

        Map<String, String> shortcuts = state.getSkillShortcuts();
        moveShortcutIfTargetEmpty(shortcuts, "wand.right_click", "wand.left_click");
        moveShortcutIfTargetEmpty(shortcuts, "bow.shift_right_click", "bow.left_click");

        shortcuts.remove("wand.right_click");
        shortcuts.remove("bow.right_click");
        shortcuts.remove("bow.shift_right_click");
    }

    private void moveShortcutIfTargetEmpty(Map<String, String> shortcuts, String from, String to) {
        if (shortcuts == null || from == null || to == null) return;

        String value = shortcuts.get(from);
        if (value == null || value.isBlank()) {
            shortcuts.remove(from);
            return;
        }

        String existing = shortcuts.get(to);
        if (existing == null || existing.isBlank()) {
            shortcuts.put(to, value);
        }
        shortcuts.remove(from);
    }

    public void save(UUID uuid, PlayerState state) {
        if (uuid == null || state == null) return;

        saveState(uuid, buildConfigFromState(state));
    }

    private YamlConfiguration loadConfig(UUID uuid) {
        if (repository != null) {
            return repository.loadStateConfig(uuid).orElseGet(() -> {
                File file = getPlayerFile(uuid);
                return YamlConfiguration.loadConfiguration(file);
            });
        }

        File file = getPlayerFile(uuid);
        return YamlConfiguration.loadConfiguration(file);
    }

    private void saveState(UUID uuid, YamlConfiguration cfg) {
        if (uuid == null || cfg == null) return;

        if (repository != null) {
            repository.saveStateConfig(uuid, cfg);
            return;
        }

        File file = getPlayerFile(uuid);
        saveConfig(file, cfg);
    }

    private void loadAccountFields(YamlConfiguration cfg, PlayerState state) {
        state.setEnergyPoints(cfg.getInt("energyPoints", 0));
        state.setFarmingPoints(cfg.getInt("islandPoints.farming", 0));
        state.setLumberPoints(cfg.getInt("islandPoints.lumber", 0));
        state.setSkillDrawTickets(cfg.getInt("skillDrawTickets", 0));
        state.setPetDrawTickets(cfg.getInt("petDrawTickets", 0));
        state.setSkillDrawLevel(cfg.getInt("skillDraw.level", 1));
        state.setSkillDrawExp(cfg.getInt("skillDraw.exp", 0));
        state.setPetDrawLevel(cfg.getInt("petDraw.level", 1));
        state.setPetDrawExp(cfg.getInt("petDraw.exp", 0));
        state.setGuaranteedPetAGradeDrawTickets(cfg.getInt("petDraw.guaranteedA", 0));
        state.setPetDrawLevel5RewardClaimed(cfg.getBoolean("petDraw.level5RewardClaimed", false));
        state.setAbilityPoints(cfg.getInt("ability.points", 0));
        state.setAbilityLevel(cfg.getInt("ability.level", 1));
        state.setAbilityExp(cfg.getInt("ability.exp", 0));
        for (EnhanceInfo.Res res : DedicatedEnhanceResource.ORDER) {
            state.getDedicatedEnhanceResources().put(
                    res,
                    Math.max(0, cfg.getInt("dedicatedEnhanceResources." + res.name(), 0))
            );
        }
        state.getAbilityLines().clear();
        for (Map<?, ?> raw : cfg.getMapList("ability.lines")) {
            Object stat = raw.get("stat");
            if (!(stat instanceof String statId) || statId.isBlank()) continue;

            double value = 0.0;
            Object valueObj = raw.get("value");
            if (valueObj instanceof Number number) {
                value = number.doubleValue();
            } else if (valueObj != null) {
                try {
                    value = Double.parseDouble(String.valueOf(valueObj));
                } catch (NumberFormatException ignored) {
                }
            }

            int lineLevel = 1;
            Object levelObj = raw.get("level");
            if (levelObj instanceof Number number) {
                lineLevel = number.intValue();
            } else if (levelObj != null) {
                try {
                    lineLevel = Integer.parseInt(String.valueOf(levelObj));
                } catch (NumberFormatException ignored) {
                }
            }

            int chance = 2;
            Object chanceObj = raw.get("chance");
            if (chanceObj instanceof Number number) {
                chance = number.intValue();
            } else if (chanceObj != null) {
                try {
                    chance = Integer.parseInt(String.valueOf(chanceObj));
                } catch (NumberFormatException ignored) {
                }
            }

            Object lockedObj = raw.containsKey("locked") ? raw.get("locked") : false;
            boolean locked = Boolean.parseBoolean(String.valueOf(lockedObj));
            if (state.getAbilityLines().size() < 6) {
                state.getAbilityLines().add(new PlayerState.AbilityLine(statId, value, lineLevel, chance, locked));
            }
        }
        state.setTutorial(cfg.getInt("tutorial", 0));
        state.setQuestNumber(cfg.getInt("quest.number", 0));
        state.setQuestProgress(cfg.getInt("quest.progress", 0));
        state.setAttendanceLastClaimDate(cfg.getString("attendance.lastClaimDate", ""));
        state.setAttendanceRewardDay(cfg.getInt("attendance.rewardDay", 0));
        state.setAttendanceKillCount(cfg.getInt("attendance.killCount", 0));
        state.setAttendancePass(cfg.getBoolean("attendance.pass", false));
        state.setAttendanceMonth(cfg.getString("attendance.month", ""));
        state.setAttendancePassMonth(cfg.getString("attendance.passMonth", ""));
        state.setAttendancePassRewardMultiplier(cfg.getInt("attendance.passRewardMultiplier", 0));
        state.setAttendanceExtraClaimCount(cfg.getInt("attendance.extraClaimCount", 0));
        state.setAttendancePassBonusClaimedDays(cfg.getIntegerList("attendance.passBonusClaimedDays"));
        state.setTreasureNormalChests(cfg.getInt("treasureEvent.normalChests", 0));
        state.setTreasureAdvancedChests(cfg.getInt("treasureEvent.advancedChests", 0));
        state.setTreasureDailyDate(cfg.getString("treasureEvent.dailyDate", ""));
        state.setTreasureNormalDailyAcquired(cfg.getInt("treasureEvent.normalDailyAcquired", 0));
        state.setTreasureAdvancedDailyAcquired(cfg.getInt("treasureEvent.advancedDailyAcquired", 0));
        state.setTreasurePassExpireAt(cfg.getLong("treasureEvent.passExpireAt", 0L));
        state.setDailyQuestDate(cfg.getString("dailyQuest.date", ""));
        state.setDailyQuestAvailableCount(cfg.getInt("dailyQuest.availableCount", 2));
        state.setDailyQuestCompletedCount(cfg.getInt("dailyQuest.completedCount", 0));
        state.setDailyQuestActiveBossKey(cfg.getString("dailyQuest.active.boss", ""));
        state.setDailyQuestActiveLevel(cfg.getInt("dailyQuest.active.level", 0));
        state.setDailyQuestReadyToClaim(cfg.getBoolean("dailyQuest.active.readyToClaim", false));
        state.setSecondJobCompleted(cfg.getBoolean("secondJob.completed", false));
        state.setSecondJobQuestStep(cfg.getInt("secondJob.questStep", 0));
        state.setSecondJobQuestProgress(cfg.getInt("secondJob.questProgress", 0));
        state.setThirdJobCompleted(cfg.getBoolean("thirdJob.completed", false));
        state.setThirdJobQuestStep(cfg.getInt("thirdJob.questStep", 0));
        state.setThirdJobQuestProgress(cfg.getInt("thirdJob.questProgress", 0));
        state.setChatBlockedUuids(parseUuidList(cfg.getStringList("blocks.chat")));
        state.setTradeBlockedUuids(parseUuidList(cfg.getStringList("blocks.trade")));
        state.getDailyQuestOffers().clear();
        for (Map<?, ?> raw : cfg.getMapList("dailyQuest.offers")) {
            Object boss = raw.get("boss");
            Object level = raw.get("level");
            if (!(boss instanceof String bossKey) || bossKey.isBlank()) continue;
            int lv = 1;
            if (level instanceof Number number) {
                lv = number.intValue();
            } else if (level != null) {
                try {
                    lv = Integer.parseInt(String.valueOf(level));
                } catch (NumberFormatException ignored) {
                }
            }
            state.getDailyQuestOffers().add(new PlayerState.DailyQuestOffer(bossKey, lv));
        }
        state.setDailyQuestExcludedBossKeys(cfg.getStringList("dailyQuest.excludedBosses"));
        ConfigurationSection voteSec = cfg.getConfigurationSection("voteRewards");
        if (voteSec != null) {
            state.getVoteRewardRecords().clear();
            for (String serviceKey : voteSec.getKeys(false)) {
                if (serviceKey == null || serviceKey.isBlank()) continue;
                String serviceName = voteSec.getString(serviceKey + ".serviceName", serviceKey);
                String lastRewardDate = voteSec.getString(serviceKey + ".lastRewardDate", "");
                String lastRewardAt = voteSec.getString(serviceKey + ".lastRewardAt", "");
                state.setVoteRewardRecord(serviceKey, serviceName, lastRewardDate, lastRewardAt);
            }
        }
    }

    private void saveAccountFields(YamlConfiguration cfg, PlayerState state) {
        cfg.set("energyPoints", Math.max(0, state.getEnergyPoints()));
        cfg.set("islandPoints.farming", Math.max(0, state.getFarmingPoints()));
        cfg.set("islandPoints.lumber", Math.max(0, state.getLumberPoints()));
        cfg.set("skillDrawTickets", Math.max(0, state.getSkillDrawTickets()));
        cfg.set("petDrawTickets", Math.max(0, state.getPetDrawTickets()));
        cfg.set("skillDraw.level", Math.max(1, state.getSkillDrawLevel()));
        cfg.set("skillDraw.exp", Math.max(0, state.getSkillDrawExp()));
        cfg.set("petDraw.level", Math.max(1, state.getPetDrawLevel()));
        cfg.set("petDraw.exp", Math.max(0, state.getPetDrawExp()));
        cfg.set("petDraw.guaranteedA", Math.max(0, state.getGuaranteedPetAGradeDrawTickets()));
        cfg.set("petDraw.level5RewardClaimed", state.isPetDrawLevel5RewardClaimed());
        cfg.set("ability.points", Math.max(0, state.getAbilityPoints()));
        cfg.set("ability.level", Math.max(1, Math.min(6, state.getAbilityLevel())));
        cfg.set("ability.exp", state.getAbilityLevel() >= 6 ? 0 : Math.max(0, state.getAbilityExp()));
        List<Map<String, Object>> abilityLines = new ArrayList<>();
        for (PlayerState.AbilityLine line : state.getAbilityLines()) {
            if (line == null || line.getStatId().isBlank()) continue;
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("stat", line.getStatId());
            one.put("value", line.getValue());
            one.put("level", Math.max(1, Math.min(6, line.getLevel())));
            one.put("chance", Math.max(1, Math.min(3, line.getChance())));
            one.put("locked", line.isLocked());
            abilityLines.add(one);
            if (abilityLines.size() >= 6) break;
        }
        cfg.set("ability.lines", abilityLines);
        for (EnhanceInfo.Res res : DedicatedEnhanceResource.ORDER) {
            cfg.set("dedicatedEnhanceResources." + res.name(),
                    Math.max(0, state.getDedicatedEnhanceResources().getOrDefault(res, 0)));
        }
        cfg.set("tutorial", state.getTutorial());
        cfg.set("quest.number", state.getQuestNumber());
        cfg.set("quest.progress", state.getQuestProgress());
        cfg.set("attendance.lastClaimDate", state.getAttendanceLastClaimDate());
        cfg.set("attendance.rewardDay", Math.max(0, Math.min(28, state.getAttendanceRewardDay())));
        cfg.set("attendance.killCount", Math.max(0, Math.min(50, state.getAttendanceKillCount())));
        cfg.set("attendance.pass", state.hasAttendancePass());
        cfg.set("attendance.month", state.getAttendanceMonth());
        cfg.set("attendance.passMonth", state.getAttendancePassMonth());
        cfg.set("attendance.passRewardMultiplier", state.getAttendancePassRewardMultiplier());
        cfg.set("attendance.extraClaimCount", Math.max(0, state.getAttendanceExtraClaimCount()));
        cfg.set("attendance.passBonusClaimedDays", new ArrayList<>(state.getAttendancePassBonusClaimedDays()));
        cfg.set("treasureEvent.normalChests", Math.max(0, state.getTreasureNormalChests()));
        cfg.set("treasureEvent.advancedChests", Math.max(0, state.getTreasureAdvancedChests()));
        cfg.set("treasureEvent.dailyDate", state.getTreasureDailyDate());
        cfg.set("treasureEvent.normalDailyAcquired", Math.max(0, state.getTreasureNormalDailyAcquired()));
        cfg.set("treasureEvent.advancedDailyAcquired", Math.max(0, state.getTreasureAdvancedDailyAcquired()));
        cfg.set("treasureEvent.passExpireAt", Math.max(0L, state.getTreasurePassExpireAt()));
        cfg.set("dailyQuest.date", state.getDailyQuestDate());
        cfg.set("dailyQuest.availableCount", Math.max(0, state.getDailyQuestAvailableCount()));
        cfg.set("dailyQuest.completedCount", Math.max(0, state.getDailyQuestCompletedCount()));
        cfg.set("dailyQuest.active.boss", state.getDailyQuestActiveBossKey());
        cfg.set("dailyQuest.active.level", Math.max(0, state.getDailyQuestActiveLevel()));
        cfg.set("dailyQuest.active.readyToClaim", state.isDailyQuestReadyToClaim());
        cfg.set("secondJob.completed", state.isSecondJobCompleted());
        cfg.set("secondJob.questStep", Math.max(0, state.getSecondJobQuestStep()));
        cfg.set("secondJob.questProgress", Math.max(0, state.getSecondJobQuestProgress()));
        cfg.set("thirdJob.completed", state.isThirdJobCompleted());
        cfg.set("thirdJob.questStep", Math.max(0, state.getThirdJobQuestStep()));
        cfg.set("thirdJob.questProgress", Math.max(0, state.getThirdJobQuestProgress()));
        cfg.set("blocks.chat", uuidList(state.getChatBlockedUuids()));
        cfg.set("blocks.trade", uuidList(state.getTradeBlockedUuids()));

        List<Map<String, Object>> offers = new ArrayList<>();
        for (PlayerState.DailyQuestOffer offer : state.getDailyQuestOffers()) {
            if (offer == null || offer.getBossKey().isBlank()) continue;
            Map<String, Object> one = new LinkedHashMap<>();
            one.put("boss", offer.getBossKey());
            one.put("level", Math.max(1, offer.getLevel()));
            offers.add(one);
        }
        cfg.set("dailyQuest.offers", offers);
        cfg.set("dailyQuest.excludedBosses", new ArrayList<>(state.getDailyQuestExcludedBossKeys()));
        ConfigurationSection voteSec = cfg.createSection("voteRewards");
        for (var entry : state.getVoteRewardRecords().entrySet()) {
            String serviceKey = entry.getKey();
            PlayerState.VoteRewardRecord record = entry.getValue();
            if (serviceKey == null || serviceKey.isBlank() || record == null) continue;
            ConfigurationSection one = voteSec.createSection(serviceKey);
            one.set("serviceName", record.getServiceName());
            one.set("lastRewardDate", record.getLastRewardDate());
            one.set("lastRewardAt", record.getLastRewardAt());
        }
    }

    private void loadBiomeSouls(YamlConfiguration cfg, PlayerState state) {
        ConfigurationSection root = cfg.getConfigurationSection("biomeSouls");
        if (root == null) return;

        for (String group : root.getKeys(false)) {
            ConfigurationSection entries = root.getConfigurationSection(group);
            if (entries == null) continue;
            for (String entry : entries.getKeys(false)) {
                int level = Math.max(0, entries.getInt(entry, 0));
                if (level > 0) {
                    state.getBiomeSoulLevels().put(group + "." + entry, level);
                }
            }
        }
    }

    private List<UUID> parseUuidList(List<String> rawList) {
        List<UUID> out = new ArrayList<>();
        if (rawList == null) return out;

        for (String raw : rawList) {
            if (raw == null || raw.isBlank()) continue;
            try {
                out.add(UUID.fromString(raw.trim()));
            } catch (IllegalArgumentException ignored) {
            }
        }

        return out;
    }

    private List<String> uuidList(Collection<UUID> uuids) {
        List<String> out = new ArrayList<>();
        if (uuids == null) return out;

        for (UUID uuid : uuids) {
            if (uuid != null) out.add(uuid.toString());
        }
        return out;
    }

}
