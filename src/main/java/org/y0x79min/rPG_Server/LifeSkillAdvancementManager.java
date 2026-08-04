package org.y0x79min.rPG_Server;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.advancement.Advancement;
import org.bukkit.advancement.AdvancementProgress;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerAdvancementDoneEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Array;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.text.DecimalFormat;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@SuppressWarnings({ "unchecked", "rawtypes" })
public class LifeSkillAdvancementManager implements Listener {

    private static final String API_PLUGIN_NAME = "UltimateAdvancementAPI";

    private final Plugin plugin;
    private final DecimalFormat valueFormat = new DecimalFormat("0.0");

    // 플레이어별 탭 캐시
    private final Map<UUID, Object> tabCache = new ConcurrentHashMap<>();
    private final Map<UUID, String> tabNameCache = new ConcurrentHashMap<>();

    private boolean listenerRegistered = false;

    public LifeSkillAdvancementManager(Plugin plugin) {
        this.plugin = plugin;
    }

    public void registerListener() {
        if (listenerRegistered)
            return;
        Bukkit.getPluginManager().registerEvents(this, plugin);
        listenerRegistered = true;
    }

    public void shutdown() {
        HandlerList.unregisterAll(this);
        tabCache.clear();
        tabNameCache.clear();
        listenerRegistered = false;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        PlayerState state = RPG_Server.getInstance().getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;

        Bukkit.getScheduler().runTaskLater(plugin, () -> initializeFor(player, state), 20L);
    }

    @EventHandler
    public void onVanillaAdvancementDone(PlayerAdvancementDoneEvent event) {
        Advancement advancement = event.getAdvancement();
        if (advancement == null || advancement.getKey() == null)
            return;
        if (!"minecraft".equalsIgnoreCase(advancement.getKey().getNamespace()))
            return;

        suppressAdvancementBroadcast(event);
    }

    public void initializeFor(Player player, PlayerState state) {
        if (!plugin.getServer().getPluginManager().isPluginEnabled(API_PLUGIN_NAME))
            return;

        try {
            Object tab = ensureTabBuilt(player, state);
            Class<?> tabClass = Class.forName("com.fren_gor.ultimateAdvancementAPI.AdvancementTab");

            Method showTab = tabClass.getMethod("showTab", Player.class);
            showTab.invoke(tab, player);

            Method grantRoot = tabClass.getMethod("grantRootAdvancement", Player.class);
            grantRoot.invoke(tab, player);

            try {
                Method update = tabClass.getMethod("updateAdvancementsToTeam", Player.class);
                update.invoke(tab, player);
            } catch (NoSuchMethodException ignored) {
                try {
                    Method updateOld = tabClass.getMethod("updateEveryAdvancement", Player.class);
                    updateOld.invoke(tab, player);
                } catch (NoSuchMethodException ignored2) {
                }
            }
        } catch (Throwable ex) {
            Throwable real = unwrap(ex);
            plugin.getLogger().warning("생활 스킬 발전과제 초기화 실패: "
                    + real.getClass().getName() + ": " + real.getMessage());
        }
    }

    public void refreshProgress(Player player, PlayerState state) {
        removePlayerTab(player.getUniqueId());
        tabCache.remove(player.getUniqueId());
        initializeFor(player, state);
    }

    public boolean open(Player player, PlayerState state) {
        if (!plugin.getServer().getPluginManager().isPluginEnabled(API_PLUGIN_NAME)) {
            plugin.getLogger().warning("[LifeSkillAdvancement] UltimateAdvancementAPI 플러그인이 비활성화 상태입니다.");
            plugin.getLogger().warning("tab built for " + player.getName());
            return false;
        }

        try {
            Object tab = ensureTabBuilt(player, state);

            Class<?> tabClass = Class.forName("com.fren_gor.ultimateAdvancementAPI.AdvancementTab");
            // 1) 탭 표시
            Method showTab = tabClass.getMethod("showTab", Player.class);
            showTab.invoke(tab, player);

            // 2) 루트 지급
            Method grantRoot = tabClass.getMethod("grantRootAdvancement", Player.class);
            grantRoot.invoke(tab, player);

            try {
                Method isShownTo = tabClass.getMethod("isShownTo", Player.class);
                Object shown = isShownTo.invoke(tab, player);
                plugin.getLogger().warning("isShownTo = " + shown);
            } catch (Throwable ignored) {
            }
            // 3) 최신 패킷 갱신
            try {
                Method update = tabClass.getMethod("updateAdvancementsToTeam", Player.class);
                update.invoke(tab, player);
            } catch (NoSuchMethodException ignored) {
                // 버전 차이 대응
                try {
                    Method updateOld = tabClass.getMethod("updateEveryAdvancement", Player.class);
                    updateOld.invoke(tab, player);
                } catch (NoSuchMethodException ignored2) {
                }
            }

            // 4) 한 틱 뒤 한 번 더 밀어넣기
            Bukkit.getScheduler().runTask(plugin, () -> {
                try {
                    showTab.invoke(tab, player);
                    try {
                        Method update = tabClass.getMethod("updateAdvancementsToTeam", Player.class);
                        update.invoke(tab, player);
                    } catch (NoSuchMethodException ignored) {
                        try {
                            Method updateOld = tabClass.getMethod("updateEveryAdvancement", Player.class);
                            updateOld.invoke(tab, player);
                        } catch (NoSuchMethodException ignored2) {
                        }
                    }
                } catch (Throwable ex) {
                    Throwable real = unwrap(ex);
                    plugin.getLogger().warning("생활 스킬 발전과제 재표시 실패: "
                            + real.getClass().getName() + ": " + real.getMessage());
                    real.printStackTrace();
                }
            });

            return true;

        } catch (Throwable ex) {
            Throwable real = unwrap(ex);
            plugin.getLogger().warning("생활 스킬 발전과제 열기 실패: "
                    + real.getClass().getName() + ": " + real.getMessage());
            real.printStackTrace();
            return false;
        }
    }

    private Object ensureTabBuilt(Player player, PlayerState state) throws Exception {
        UUID uuid = player.getUniqueId();

        Object cached = tabCache.get(uuid);
        if (cached != null) {
            return cached;
        }

        Class<?> apiClass = Class.forName("com.fren_gor.ultimateAdvancementAPI.UltimateAdvancementAPI");
        Class<?> tabClass = Class.forName("com.fren_gor.ultimateAdvancementAPI.AdvancementTab");
        Class<?> advancementClass = Class.forName("com.fren_gor.ultimateAdvancementAPI.advancement.Advancement");
        Class<?> rootClass = Class.forName("com.fren_gor.ultimateAdvancementAPI.advancement.RootAdvancement");
        Class<?> baseClass = Class.forName("com.fren_gor.ultimateAdvancementAPI.advancement.BaseAdvancement");
        Class<?> displayClass = Class
                .forName("com.fren_gor.ultimateAdvancementAPI.advancement.display.AdvancementDisplay");
        Class<?> frameTypeClass = Class
                .forName("com.fren_gor.ultimateAdvancementAPI.advancement.display.AdvancementFrameType");
        Class<?> builderClass = getAdvancementDisplayBuilderClass();

        Method getInstance = apiClass.getMethod("getInstance", Plugin.class);
        Object api = getInstance.invoke(null, plugin);

        String tabName = getPlayerTabName(uuid);
        removeTabByName(apiClass, api, tabName);

        String backgroundTexture = "textures/block/water_still.png";
        Object tab = createAdvancementTab(apiClass, api, tabName, backgroundTexture);

        Object frameTask = Enum.valueOf((Class<Enum>) frameTypeClass.asSubclass(Enum.class), "TASK");
        RankingManager ranking = RPG_Server.getInstance().getRankingManager();
        String rankText = ranking.getPlayerRankOrPercentText(RankingManager.TITLE_FISHING, state.getPlayerId());

        Object rootDisplay = newDisplay(
                builderClass,
                displayClass,
                Material.FISHING_ROD,
                "낚시 스킬",
                frameTask,
                0f,
                0f,
                List.of("§6현재 주간 낚시 기록: \n  §f" + ranking.getFishRank(uuid),
                        "§6현재 주간 낚시 랭킹: \n  §f" + rankText,
                        "§6예상 보상: \n§f"
                                + ranking.getRewardDisplayText(RankingManager.TITLE_FISHING, state.getPlayerId())));

        Object root = createRootAdvancement(rootClass, tab, rootDisplay, backgroundTexture);

        List<Object> children = buildSkillAdvancements(
                root, state, baseClass, advancementClass, builderClass, displayClass, frameTask);

        Object baseArray = Array.newInstance(baseClass, children.size());
        for (int i = 0; i < children.size(); i++) {
            Array.set(baseArray, i, children.get(i));
        }

        Method register = tabClass.getMethod("registerAdvancements", rootClass, baseArray.getClass());
        register.invoke(tab, root, baseArray);

        tabCache.put(uuid, tab);
        tabNameCache.put(uuid, tabName);
        return tab;
    }

    private Throwable unwrap(Throwable ex) {
        Throwable cur = ex;
        while (true) {
            if (cur instanceof InvocationTargetException ite && ite.getTargetException() != null) {
                cur = ite.getTargetException();
                continue;
            }
            if (cur.getCause() != null && cur.getCause() != cur) {
                cur = cur.getCause();
                continue;
            }
            return cur;
        }
    }

    private List<Object> buildSkillAdvancements(Object root,
            PlayerState state,
            Class<?> baseClass,
            Class<?> advancementClass,
            Class<?> builderClass,
            Class<?> displayClass,
            Object frameTask) throws Exception {
        List<Object> out = new ArrayList<>();

        // 네가 준 원본 포맷 좌표: 1f,2f,3f,4f,5f
        out.add(createSkill(root, "fishing_ranking", Material.YELLOW_BUNDLE, 2f, 1f, state, baseClass, advancementClass,
                builderClass, displayClass, frameTask));
        out.add(createSkill(root, "fishing_bite_speed", Material.CLOCK, 1f, 2f, state, baseClass, advancementClass,
                builderClass, displayClass, frameTask));
        out.add(createSkill(root, "fishing_big_size", Material.TROPICAL_FISH, 2f, 2f, state, baseClass,
                advancementClass, builderClass, displayClass, frameTask));
        out.add(createSkill(root, "fishing_rank_up", Material.TROPICAL_FISH_BUCKET, 3f, 2f, state, baseClass,
                advancementClass, builderClass, displayClass, frameTask));
        out.add(createSkill(root, "fishing_resource_rate", Material.NETHERITE_INGOT, 4f, 2f, state, baseClass,
                advancementClass, builderClass, displayClass, frameTask));
        out.add(createSkill(root, "fishing_energy_rate", Material.END_CRYSTAL, 5f, 2f, state, baseClass,
                advancementClass, builderClass, displayClass, frameTask));

        return out;
    }

    private Object createSkill(Object root,
            String key,
            Material icon,
            float x,
            float y,
            PlayerState state,
            Class<?> baseClass,
            Class<?> advancementClass,
            Class<?> builderClass,
            Class<?> displayClass,
            Object frameTask) throws Exception {

        int level = state.getLifeSkillLevels().getOrDefault(key, 1);
        int exp = state.getLifeSkillExp().getOrDefault(key, 0);
        int need = Math.max(1, level * 300); // 레벨 * 100
        String title = "§a" + FishingSystemManager.getFishingSkillName(key) + " §7[§f§lLv." + level + "§7]";
        if (key.equals("fishing_ranking")) {
            title = "§b§l주간 랭킹 보상 표";
        }
        List<String> description = buildDescription(key, level, exp, need, state);

        Object display = newDisplay(builderClass, displayClass, icon, title, frameTask, x, y, description);

        return createBaseAdvancement(baseClass, root, key, display);
    }

    private Object newDisplay(Class<?> builderClass,
            Class<?> displayClass,
            Material icon,
            String title,
            Object frameTask,
            float x,
            float y,
            List<String> descriptionLines) throws Exception {

        Object builder = null;

        for (Constructor<?> ctor : builderClass.getConstructors()) {
            Class<?>[] params = ctor.getParameterTypes();
            if (params.length == 2 && params[0] == Material.class && params[1] == String.class) {
                builder = ctor.newInstance(icon, title);
                break;
            }
        }

        if (builder == null) {
            throw new IllegalStateException("AdvancementDisplayBuilder 생성자 탐색 실패");
        }

        invokeIfExists(builderClass, builder, "frame", new Class[] { frameTask.getClass() },
                new Object[] { frameTask });
        invokeIfExists(builderClass, builder, "showToast", new Class[] { boolean.class }, new Object[] { false });
        invokeIfExists(builderClass, builder, "announceChat", new Class[] { boolean.class }, new Object[] { false });
        invokeIfExists(builderClass, builder, "coords", new Class[] { float.class, float.class },
                new Object[] { x, y });
        invokeIfExists(builderClass, builder, "x", new Class[] { float.class }, new Object[] { x });
        invokeIfExists(builderClass, builder, "y", new Class[] { float.class }, new Object[] { y });

        boolean descriptionSet = false;

        try {
            Method m = builderClass.getMethod("description", String.class);
            m.invoke(builder, String.join("\n", descriptionLines));
            descriptionSet = true;
        } catch (NoSuchMethodException ignored) {
        }

        if (!descriptionSet) {
            try {
                Method m = builderClass.getMethod("description", String[].class);
                m.invoke(builder, (Object) descriptionLines.toArray(new String[0]));
                descriptionSet = true;
            } catch (NoSuchMethodException ignored) {
            }
        }

        if (!descriptionSet) {
            try {
                Method m = builderClass.getMethod("description", List.class);
                m.invoke(builder, descriptionLines);
                descriptionSet = true;
            } catch (NoSuchMethodException ignored) {
            }
        }

        if (!descriptionSet) {
            throw new IllegalStateException("AdvancementDisplayBuilder description 메서드 탐색 실패");
        }

        Method build = builderClass.getMethod("build");
        Object display = build.invoke(builder);

        if (!displayClass.isInstance(display)) {
            throw new IllegalStateException("build() 결과가 AdvancementDisplay가 아님");
        }

        return display;
    }

    private Class<?> getAdvancementDisplayBuilderClass() throws ClassNotFoundException {
        try {
            return Class.forName(
                    "com.fren_gor.ultimateAdvancementAPI.advancement.display.AdvancementDisplay$Builder");
        } catch (ClassNotFoundException ignored) {
            return Class.forName(
                    "com.fren_gor.ultimateAdvancementAPI.advancement.display.AdvancementDisplayBuilder");
        }
    }

    private Object createAdvancementTab(
            Class<?> apiClass,
            Object api,
            String tabName,
            String backgroundTexture) throws ReflectiveOperationException {
        try {
            Method createTab = apiClass.getMethod(
                    "createAdvancementTab",
                    String.class,
                    String.class);
            return createTab.invoke(api, tabName, backgroundTexture);
        } catch (NoSuchMethodException ignored) {
            Method createTab = apiClass.getMethod("createAdvancementTab", String.class);
            return createTab.invoke(api, tabName);
        }
    }

    private Object createRootAdvancement(
            Class<?> rootClass,
            Object tab,
            Object display,
            String backgroundTexture) throws ReflectiveOperationException {
        for (Constructor<?> ctor : rootClass.getConstructors()) {
            Class<?>[] params = ctor.getParameterTypes();

            // UAA 2.x: (AdvancementTab, String, AdvancementDisplay, String)
            if (params.length == 4
                    && params[0].isInstance(tab)
                    && params[1] == String.class
                    && params[2].isInstance(display)
                    && params[3] == String.class) {
                return ctor.newInstance(tab, "life_root", display, backgroundTexture);
            }

            // UAA 3.x: (AdvancementTab, String, AbstractAdvancementDisplay)
            if (params.length == 3
                    && params[0].isInstance(tab)
                    && params[1] == String.class
                    && params[2].isInstance(display)) {
                return ctor.newInstance(tab, "life_root", display);
            }
        }

        throw new NoSuchMethodException("지원되는 RootAdvancement 생성자를 찾지 못했습니다.");
    }

    private Object createBaseAdvancement(
            Class<?> baseClass,
            Object parent,
            String key,
            Object display) throws ReflectiveOperationException {
        for (Constructor<?> ctor : baseClass.getConstructors()) {
            Class<?>[] params = ctor.getParameterTypes();

            // UAA 2.x: (String, AdvancementDisplay, Advancement, int)
            if (params.length == 4
                    && params[0] == String.class
                    && params[1].isInstance(display)
                    && params[2].isInstance(parent)
                    && params[3] == int.class) {
                return ctor.newInstance(key, display, parent, 1);
            }

            // UAA 3.x: (Advancement, String, int, AbstractAdvancementDisplay)
            if (params.length == 4
                    && params[0].isInstance(parent)
                    && params[1] == String.class
                    && params[2] == int.class
                    && params[3].isInstance(display)) {
                return ctor.newInstance(parent, key, 1, display);
            }

            // UAA 3.x convenience constructor with max progression 1.
            if (params.length == 3
                    && params[0].isInstance(parent)
                    && params[1] == String.class
                    && params[2].isInstance(display)) {
                return ctor.newInstance(parent, key, display);
            }
        }

        throw new NoSuchMethodException("지원되는 BaseAdvancement 생성자를 찾지 못했습니다.");
    }

    private void invokeIfExists(Class<?> type, Object instance, String name, Class<?>[] params, Object[] args) {
        try {
            Method m = type.getMethod(name, params);
            m.invoke(instance, args);
        } catch (Throwable ignored) {
        }
    }

    private List<String> buildDescription(String key, int level, int exp, int need, PlayerState state) {
        List<String> lines = new ArrayList<>();

        switch (key) {
            case "fishing_ranking" -> {
                String rewardTable = "";
                RankingManager ranking = RPG_Server.getInstance().getRankingManager();
                String[] rows = ranking.getAllRewardInfoText("fishing").split("\n");
                for (int i = 0; i < rows.length; i++) {
                    rewardTable += "§7- " + rows[i].replace(":", "\n   ");
                    if (i != rows.length - 1) {
                        rewardTable += "\n\n";
                    }
                }
                lines.add(rewardTable);

                return lines;
            }
            case "fishing_bite_speed" -> {
                double curMin = FishingSystemManager.getFishingMinWaitSecondsByLevel(level);
                double curMax = FishingSystemManager.getFishingMaxWaitSecondsByLevel(level);
                double nextMin = FishingSystemManager.getFishingMinWaitSecondsByLevel(
                        Math.min(FishingSystemManager.MAX_FISHING_SKILL_LEVEL, level + 1));
                double nextMax = FishingSystemManager.getFishingMaxWaitSecondsByLevel(
                        Math.min(FishingSystemManager.MAX_FISHING_SKILL_LEVEL, level + 1));

                lines.add("§7입질 까지의 시간을 단축합니다.");
                lines.add("§7낚싯대 미끼 인챈트는 §f레벨 1당 최대시간 1초§7를 추가로 감소시킵니다.");
                lines.add("§8");
                lines.add("§a현재 레벨: §f§l" + valueFormat.format(curMin) + "초 ~ " + valueFormat.format(curMax) + "초");
                if (level < FishingSystemManager.MAX_FISHING_SKILL_LEVEL)
                    lines.add(
                            "§a다음 레벨: §f§l" + valueFormat.format(nextMin) + "초 ~ " + valueFormat.format(nextMax) + "초");
            }

            case "fishing_energy_rate" -> {
                double cur = FishingSystemManager.getEnergyChanceByLevel(level);
                double next = FishingSystemManager
                        .getEnergyChanceByLevel(Math.min(FishingSystemManager.MAX_FISHING_SKILL_LEVEL, level + 1));

                lines.add("§7떠다니는 에너지를 캐치해 낚아챕니다.");
                lines.add("§a에너지를 찾을 확률");
                lines.add("§8");
                lines.add("§a현재 레벨: §f§l" + (cur) + "%");
                if (level < FishingSystemManager.MAX_FISHING_SKILL_LEVEL)
                    lines.add("§a다음 레벨: §f§l" + (next) + "%");
                lines.add("§8");
            }

            case "fishing_rank_up" -> {
                double[] cur = getRankChanceArray(level);
                double[] nxt = getRankChanceArray(Math.min(FishingSystemManager.MAX_FISHING_SKILL_LEVEL, level + 1));

                lines.add("§7높은 랭크의 열대어를 골라잡습니다.");
                lines.add("§8");
                if (level < FishingSystemManager.MAX_FISHING_SKILL_LEVEL)
                    lines.add("§a현재 레벨  /   다음 레벨");
                lines.add(
                        "§a  S: §f§l" + valueFormat.format(cur[4]) + "%  §7/ §f§l" + valueFormat.format(nxt[4]) + "%");
                lines.add(
                        "§a  A: §f§l" + valueFormat.format(cur[3]) + "%  §7/ §f§l" + valueFormat.format(nxt[3]) + "%");
                lines.add(
                        "§a  B: §f§l" + valueFormat.format(cur[2]) + "%  §7/ §f§l" + valueFormat.format(nxt[2]) + "%");
                lines.add(
                        "§a  C: §f§l" + valueFormat.format(cur[1]) + "%  §7/ §f§l" + valueFormat.format(nxt[1]) + "%");
                lines.add(
                        "§a  D: §f§l" + valueFormat.format(cur[0]) + "%  §7/ §f§l" + valueFormat.format(nxt[0]) + "%");

            }

            case "fishing_resource_rate" -> {
                double cur = FishingSystemManager.getResourceChanceByLevel(level);
                double next = FishingSystemManager
                        .getResourceChanceByLevel(Math.min(FishingSystemManager.MAX_FISHING_SKILL_LEVEL, level + 1));

                lines.add("§7떠다니는 자원을 캐치해 낚아챕니다.");
                lines.add("§8");
                lines.add("§a자원을 찾을 확률");
                lines.add("§a현재 레벨: §f§l" + valueFormat.format(cur) + "%");
                if (level < FishingSystemManager.MAX_FISHING_SKILL_LEVEL)
                    lines.add("§a다음 레벨: §f§l" + valueFormat.format(next) + "%");
                lines.add("§8");
                lines.add("§7자원을 찾았을 때 아래 확률로 자원을 획득합니다. (고정)");
                lines.add("§a가죽: §f§l20%");
                lines.add("§a참나무 원목: §f§l15%");
                lines.add("§a매끄러운 돌: §f§l15%");
                lines.add("§a구리 주괴: §f§l13%");
                lines.add("§a철 주괴: §f§l13%");
                lines.add("§a금 주괴: §f§l13%");
                lines.add("§a다이아몬드: §f§l8%");
                lines.add("§a네더라이트 파편: §f§l3%");
            }

            case "fishing_big_size" -> {
                double cur = FishingSystemManager.getFishSizeRollChanceByLevel(level);
                double next = FishingSystemManager.getFishSizeRollChanceByLevel(
                        Math.min(FishingSystemManager.MAX_FISHING_SKILL_LEVEL, level + 1));

                lines.add("§7크기가 10인 물고기부터 일정 확률로 걸러냅니다.");
                lines.add("§7거르기에 성공하면");
                lines.add("§7다음 크기도 같은 확률로 거르기를 반복합니다.");
                lines.add("§7최대 1000까지 걸러내면");
                lines.add("§7크기 900~1000에서");
                lines.add("§7동일한 확률로 하나를 잡습니다.");
                lines.add("§8");
                lines.add("§a현재 레벨: §f§l" + valueFormat.format(100 - cur) + "%");
                if (level < FishingSystemManager.MAX_FISHING_SKILL_LEVEL)
                    lines.add("§a다음 레벨: §f§l" + valueFormat.format(100 - next) + "%");
            }

            default -> lines.add("§7효과 정보 없음");
        }
        lines.add("§8");

        if (level < FishingSystemManager.MAX_FISHING_SKILL_LEVEL) {
            lines.add("§aEXP: §f§l" + exp + " §7/ §f§l" + need);
        } else {
            lines.add("§c 최고 레벨 입니다.");
        }
        return lines;
    }

    private String formatRankChances(int level) {
        double[] arr = getRankChanceArray(level);
        return "D " + valueFormat.format(arr[0]) + "% / "
                + "C " + valueFormat.format(arr[1]) + "% / "
                + "B " + valueFormat.format(arr[2]) + "% / "
                + "A " + valueFormat.format(arr[3]) + "% / "
                + "S " + valueFormat.format(arr[4]) + "%";
    }

    private double[] getRankChanceArray(int level) {
        Map<FishingSystemManager.FishingRankTier, Double> map = FishingSystemManager.getRankChanceMapByLevel(level);

        return new double[] {
                map.get(FishingSystemManager.FishingRankTier.D),
                map.get(FishingSystemManager.FishingRankTier.C),
                map.get(FishingSystemManager.FishingRankTier.B),
                map.get(FishingSystemManager.FishingRankTier.A),
                map.get(FishingSystemManager.FishingRankTier.S)
        };
    }

    private String getPlayerTabName(UUID uuid) {
        return "life_skills_" + uuid.toString().replace("-", "");
    }

    private void removePlayerTab(UUID uuid) {
        String tabName = tabNameCache.getOrDefault(uuid, getPlayerTabName(uuid));
        tabNameCache.remove(uuid);

        try {
            Class<?> apiClass = Class.forName("com.fren_gor.ultimateAdvancementAPI.UltimateAdvancementAPI");
            Method getInstance = apiClass.getMethod("getInstance", Plugin.class);
            Object api = getInstance.invoke(null, plugin);
            removeTabByName(apiClass, api, tabName);
        } catch (Throwable ignored) {
        }
    }

    private void removeTabByName(Class<?> apiClass, Object api, String tabName) {
        String[] removeMethods = {
                "removeAdvancementTab",
                "deleteAdvancementTab",
                "unregisterAdvancementTab",
                "removeTab"
        };

        for (String methodName : removeMethods) {
            try {
                Method m = apiClass.getMethod(methodName, String.class);
                m.invoke(api, tabName);
                return;
            } catch (NoSuchMethodException ignored) {
            } catch (Throwable ex) {
                Throwable real = unwrap(ex);
                plugin.getLogger().warning("생활 스킬 발전과제 탭 제거 실패(" + methodName + "): "
                        + real.getClass().getName() + ": " + real.getMessage());
                return;
            }
        }
    }

    private void suppressAdvancementBroadcast(PlayerAdvancementDoneEvent event) {
        try {
            Method m = event.getClass().getMethod("message", Class.forName("net.kyori.adventure.text.Component"));
            m.invoke(event, new Object[] { null });
            return;
        } catch (Throwable ignored) {
        }

        try {
            Method m = event.getClass().getMethod("setMessage", String.class);
            m.invoke(event, new Object[] { null });
        } catch (Throwable ignored) {
        }
    }

}
