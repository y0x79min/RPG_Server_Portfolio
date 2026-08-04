package org.y0x79min.rPG_Server.pet;

import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.event.entity.EntityMoveEvent;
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
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.*;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;
import org.y0x79min.rPG_Server.PetDrawLevelProfile;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public class PetSystemManager implements Listener {

    public static final UUID PET_GACHA_NPC_UUID = UUID.fromString("7b7da27f-46f1-216f-8421-c389b5e1dde0");

    private static final String TEAM_C = "PET_C";
    private static final String TEAM_B = "PET_B";
    private static final String TEAM_A = "PET_A";
    private static final String TEAM_S = "PET_S";
    private static final String TEAM_SS = "PET_SS";

    private final RPG_Server plugin;
    private final List<PetSpeciesDef> pets = PetCatalog.create();

    private final Map<UUID, UUID> summoned = new ConcurrentHashMap<>();
    private final Map<UUID, String> summonedPetIds = new ConcurrentHashMap<>();
    private final Map<UUID, PetGrade> tabs = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> drawAnimationSessions = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastFollowErrorLogAt = new ConcurrentHashMap<>();
    private final Set<UUID> scaleUnsupportedLogged = ConcurrentHashMap.newKeySet();

    private final PetRideController rideController;
    private final PetItemPickupController itemPickupController;
    private final PetSkillController skillController;

    public PetSystemManager(RPG_Server plugin) {
        this.plugin = plugin;

        this.rideController = new PetRideController(plugin, this);
        Bukkit.getPluginManager().registerEvents(rideController, plugin);

        this.itemPickupController = new PetItemPickupController(plugin, this);
        this.itemPickupController.start();

        this.skillController = new PetSkillController(plugin, this);
    }

    public void rememberPetTargetFromOwnerAttack(Player owner, LivingEntity target) {
        if (skillController == null)
            return;
        skillController.rememberTarget(owner, target);
    }

    Component legacy(String text) {
        return LegacyComponentSerializer.legacySection().deserialize(text);
    }

    public boolean isSummonedPet(Entity entity) {
        Entity petEntity = canonicalPetEntity(entity);
        return petEntity != null && summoned.containsValue(petEntity.getUniqueId());
    }

    String getSummonedPetId(UUID playerId) {
        return summonedPetIds.get(playerId);
    }

    UUID getSummonedPetEntityId(UUID playerId) {
        return summoned.get(playerId);
    }

    private String species(PetSpeciesDef d) {
        return d.id();
    }

    Entity canonicalPetEntity(Entity entity) {
        if (entity instanceof ComplexEntityPart part && part.getParent() instanceof Entity parent) {
            return parent;
        }
        return entity;
    }

    private String skinOwnedKey(PetSkinDef skin) {
        return "skin." + skin.id();
    }

    private boolean isSkinOwned(PlayerState st, PetSkinDef skin) {
        return st.getPetLevels().getOrDefault(skinOwnedKey(skin), 0) > 0;
    }

    private void markSkinOwned(PlayerState st, PetSkinDef skin) {
        st.getPetLevels().put(skinOwnedKey(skin), 1);
    }

    private PetSpeciesDef findSpeciesById(String id) {
        for (PetSpeciesDef d : pets) {
            if (d.id().equals(id)) {
                return d;
            }
        }
        return null;
    }

    PetSpeciesDef findSpeciesBySkinId(String skinId) {
        for (PetSpeciesDef species : pets) {
            for (PetSkinDef skin : species.skins()) {
                if (skin.id().equals(skinId)) {
                    return species;
                }
            }
        }
        return null;
    }

    PetSkinDef findSkinById(String skinId) {
        for (PetSpeciesDef species : pets) {
            for (PetSkinDef skin : species.skins()) {
                if (skin.id().equals(skinId)) {
                    return skin;
                }
            }
        }
        return null;
    }

    @EventHandler
    public void onNpcClick(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND)
            return;
        if (!e.getRightClicked().getUniqueId().equals(PET_GACHA_NPC_UUID))
            return;

        e.setCancelled(true);
        openDraw(e.getPlayer());
    }

    @EventHandler
    public void onPlayerQuit(PlayerQuitEvent e) {
        UUID playerId = e.getPlayer().getUniqueId();

        rideController.forceDismountPet(e.getPlayer(), false);
        despawnEntityOnly(playerId);
        tabs.remove(playerId);
        rideController.clearRideState(playerId);
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline())
                return;

            PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
            if (st == null)
                return;

            ensureAll(st);

            String petId = st.getSummonedPetId();
            if (petId == null || petId.isBlank())
                return;

            PetSkinDef skin = findSkinById(petId);
            PetSpeciesDef species = findSpeciesBySkinId(petId);
            if (skin == null || species == null || !isSkinOwned(st, skin)) {
                st.setSummonedPetId("");
                return;
            }

            int lv = st.getPetLevels().getOrDefault(species.id(), 0);
            if (lv <= 0) {
                st.setSummonedPetId("");
                return;
            }

            summon(p, species, skin, false);
        }, 20L);
    }

    public void summonSavedPetsForOnlinePlayers() {
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (!p.isOnline())
                    continue;

                PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
                if (st == null)
                    continue;

                ensureAll(st);

                String petId = st.getSummonedPetId();
                if (petId == null || petId.isBlank())
                    continue;

                PetSkinDef skin = findSkinById(petId);
                PetSpeciesDef species = findSpeciesBySkinId(petId);

                if (skin == null || species == null || !isSkinOwned(st, skin)) {
                    st.setSummonedPetId("");
                    continue;
                }

                int lv = st.getPetLevels().getOrDefault(species.id(), 0);
                if (lv <= 0) {
                    st.setSummonedPetId("");
                    continue;
                }

                // 이미 소환된 펫이 있으면 중복 소환 방지
                despawnEntityOnly(p.getUniqueId());

                // saveToState=false: 이미 저장된 소환 정보 기준으로 복구하는 거라 저장값 건드리지 않음
                summon(p, species, skin, false);
            }
        }, 40L);
    }

    private String petEffectAndRideText(PetSpeciesDef d, int lv) {
        int safeLv = Math.max(1, lv);
        int maxLevel = petMaxLevel(d.grade());
        boolean maxed = safeLv >= maxLevel;

        double currentBonus = petAttackBonus(d.grade(), safeLv);
        double nextBonus = petAttackBonus(d.grade(), safeLv + 1);

        double rideSpeed = rideController.rideMaxHorizontalSpeed(d.grade(), safeLv);
        double pickupRange = itemPickupController.itemPullRange(d.grade(), safeLv);
        String pickupText;
        if (safeLv >= 5) {
            pickupText = "§7아이템 줍기 범위: §a" + fmt2(pickupRange) + "칸 §7( 최고 범위 도달 )\n";
        } else {
            double nextPickupRange = itemPickupController.itemPullRange(d.grade(), safeLv + 1);
            pickupText = "§7아이템 줍기 범위: §a" + fmt2(pickupRange)
                    + "칸 §7( 다음 레벨: §f+" + fmt2(nextPickupRange) + "칸§7 )\n";
        }
        String speedText;
        if (safeLv >= 5) {
            speedText = "§7최대 속도: §a" + fmt2(rideSpeed) + " §7( 최고 최대 속도 도달 )\n";
        } else {
            double nextRideSpeed = rideController.rideMaxHorizontalSpeed(d.grade(), safeLv + 1);
            speedText = "§7최대 속도: §a" + fmt2(rideSpeed)
                    + " §7( 다음 레벨: §f+" + fmt2(nextRideSpeed) + "§7 )\n";

        }
        String stepHeightText = "§7턱 오르기 높이: §a" + fmt2(rideController.rideStepHeight(d.grade())) + "칸\n";

        if (lv > 0 && maxed) {
            return "§7보유 효과: §a공격력 +" + fmt(currentBonus) + " §7( MAX )\n"
                    + speedText
                    + stepHeightText
                    + pickupText
                    + petSkillText(d.grade(), safeLv);
        }

        if (lv <= 0) {
            return "§7획득 효과: §a공격력 +" + fmt(currentBonus) + "\n"
                    + speedText.split("§7\\(")[0]
                    + stepHeightText
                    + pickupText.split("§7\\(")[0]
                    + petSkillText(d.grade(), safeLv);
        }
        return "§7보유 효과: §a공격력 +" + fmt(currentBonus)
                + " §7( 다음 레벨: §f+" + fmt(nextBonus) + "§7 )\n"
                + speedText
                + stepHeightText
                + pickupText
                + petSkillText(d.grade(), safeLv);
    }

    public ActionButton createPetManageButton() {
        return ActionButton.builder(Component.text("펫 관리", NamedTextColor.DARK_PURPLE))
                .action(DialogAction.staticAction(ClickEvent.callback(a -> {
                    if (a instanceof Player p) {
                        openManage(p);
                    }
                })))
                .width(100)
                .build();
    }

    private ActionButton btn(String text, Runnable runnable) {
        return ActionButton.builder(legacy(text))
                .action(DialogAction.staticAction(ClickEvent.callback(a -> {
                    if (a instanceof Player) {
                        runnable.run();
                    }
                })))
                .build();
    }

    private ActionButton closeOnlyButton() {
        return ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .build();
    }

    public void openDraw(Player p) {
        int tickets = plugin.getPlayerInfoManager().getPetDrawTickets(p);
        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        int drawLevel = st == null ? 1 : st.getPetDrawLevel();
        int drawExp = st == null ? 0 : st.getPetDrawExp();
        int guaranteedA = st == null ? 0 : st.getGuaranteedPetAGradeDrawTickets();

        List<ActionButton> buttons = new ArrayList<>();

        if (guaranteedA > 0) {
            buttons.add(btn("§aA급 확정뽑기 §7(" + guaranteedA + "회)", () -> drawGuaranteedA(p)));
        }
        if (tickets <= 0) {
            buttons.add(ActionButton.builder(Component.text("뽑기권 부족")).action(null).build());
        } else {
            buttons.add(btn("§d펫 1회 뽑기", () -> draw(p, 1)));
            if (tickets > 1) {
                int bulk = Math.min(30, tickets);
                buttons.add(btn("§d펫 " + bulk + "회 뽑기", () -> draw(p, bulk)));
            }
        }

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(Component.text("보유 펫뽑기권: " + tickets), 400));
        if (guaranteedA > 0) {
            body.add(DialogBody.plainMessage(legacy("§aA급 확정뽑기: §f" + guaranteedA + "회"), 400));
        }
        body.add(DialogBody.plainMessage(
                legacy("§d펫뽑기 §fLv." + drawLevel + " §7[" + PetDrawLevelProfile.progressText(drawLevel, drawExp) + "]"),
                400));
        body.add(DialogBody.plainMessage(legacy("§75레벨 달성 시 §aA급 확정뽑기 §71회를 지급합니다."), 400));
        body.add(DialogBody.plainMessage(buildPetDrawProbabilityInfo(drawLevel), 500));

        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("펫뽑기", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(buttons, closeOnlyButton(), 1))));
    }

    private Component buildPetDrawProbabilityInfo(int currentLevel) {
        Component row = Component.empty();
        for (int level = 1; level <= PetDrawLevelProfile.MAX_LEVEL; level++) {
            if (level > 1) {
                row = row.append(Component.text(" "));
            }
            String color = level == currentLevel ? "§e§l" : "§7";
            row = row.append(legacy(color + "[" + level + "레벨 확률]")
                    .hoverEvent(HoverEvent.showText(legacy("§d펫 뽑기\n" + PetDrawLevelProfile.tooltip(level)))));
        }
        return row;
    }

    private void drawGuaranteedA(Player p) {
        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;
        if (!st.takeGuaranteedPetAGradeDrawTicket()) {
            openDraw(p);
            return;
        }

        ensureAll(st);
        List<DrawPetResult> results = new ArrayList<>();
        drawOnePet(st, PetGrade.A, results);
        grantPetDrawLevel5RewardIfNeeded(p, st);

        plugin.getPlayerStateManager().getYmlManager().save(p, st);
        plugin.getPlayerStateManager().recalcAll(p);
        refreshCustomNameDisplay(p);

        List<String> lines = new ArrayList<>();
        lines.add("§8..............");
        int sessionId = drawAnimationSessions.merge(p.getUniqueId(), 1, Integer::sum);
        showDrawDialogFrame(p, lines, results, sessionId);
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.2f);
        Bukkit.getScheduler().runTaskLater(plugin,
                () -> revealPetGradesSequentially(p, results, lines, "..............", 0, sessionId), 8L);
    }

    private void draw(Player p, int count) {
        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;

        int beforeTickets = plugin.getPlayerInfoManager().getPetDrawTickets(p);
        if (!plugin.getPlayerInfoManager().takePetDrawTickets(p, count)) {
            openDraw(p);
            return;
        }

        ensureAll(st);

        List<DrawPetResult> results = new ArrayList<>();

        for (int i = 0; i < count; i++) {
            drawOnePet(st, null, results);
        }

        grantPetDrawLevel5RewardIfNeeded(p, st);

        plugin.getPlayerStateManager().getYmlManager().save(p, st);

        plugin.getPlayerStateManager().recalcAll(p);
        refreshCustomNameDisplay(p);
        if (plugin.getGameLogManager() != null) {
            plugin.getGameLogManager().draw(p, true, count, beforeTickets,
                    plugin.getPlayerInfoManager().getPetDrawTickets(p), petDrawResultText(results));
        }
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(
                    p,
                    org.y0x79min.rPG_Server.QuestManager.QuestAction.PET_DRAW);
        }

        List<String> lines = new ArrayList<>();
        String dotLine = "..............";

        for (int i = 0; i < results.size(); i++) {
            lines.add("§8" + dotLine);
        }

        int sessionId = drawAnimationSessions.merge(p.getUniqueId(), 1, Integer::sum);

        showDrawDialogFrame(p, lines, results, sessionId);
        p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.2f);

        Bukkit.getScheduler().runTaskLater(plugin,
                () -> revealPetGradesSequentially(p, results, lines, dotLine, 0, sessionId), 8L);
    }

    private String petDrawResultText(List<DrawPetResult> results) {
        if (results == null || results.isEmpty())
            return "";
        StringBuilder sb = new StringBuilder();
        for (DrawPetResult result : results) {
            if (result == null)
                continue;
            if (!sb.isEmpty())
                sb.append(',');
            sb.append(result.grade())
                    .append(':')
                    .append(result.displayName())
                    .append(':')
                    .append(result.resultText());
        }
        return sb.toString();
    }

    private int petFoodCostPerExp(PetGrade grade) {
        return switch (grade) {
            case C -> 1;
            case B -> 5;
            case A -> 20;
            case S -> 100;
            case SS -> 300;
        };
    }

    private void drawOnePet(PlayerState st, PetGrade forcedGrade, List<DrawPetResult> results) {
        PetGrade grade = forcedGrade == null ? rollGrade(st.getPetDrawLevel()) : forcedGrade;

        List<PetSpeciesDef> pickSpecies = pets.stream()
                .filter(x -> x.grade() == grade)
                .toList();

        PetSpeciesDef species = pickSpecies.get(ThreadLocalRandom.current().nextInt(pickSpecies.size()));

        List<PetSkinDef> skins = species.skins();
        PetSkinDef skin = skins.get(ThreadLocalRandom.current().nextInt(skins.size()));

        int beforeLv = st.getPetLevels().getOrDefault(species.id(), 0);
        boolean alreadyOwnedSpecies = beforeLv > 0;
        boolean alreadyOwnedSkin = hasSkin(st, skin.id());

        if (!alreadyOwnedSkin) {
            unlockSkin(st, skin.id());
        }

        String resultText;

        if (!alreadyOwnedSpecies) {
            gain(st, species);
            resultText = " §4§l[신규획득]";
        } else if (!alreadyOwnedSkin) {
            int foodAmount = petFoodCostPerExp(grade);
            st.setPetFood(st.getPetFood() + foodAmount);
            resultText = " §d§l[신규스킨] §7[§f펫 사료 +" + foodAmount + "§7]";
        } else {
            int foodAmount = petFoodCostPerExp(grade);
            st.setPetFood(st.getPetFood() + foodAmount);
            resultText = " §7[보유중] [§f펫 사료 +" + foodAmount + "§7]";
        }

        results.add(new DrawPetResult(grade, skin.displayName(), false, resultText));
        st.addPetDrawExp(1);
    }

    private void grantPetDrawLevel5RewardIfNeeded(Player p, PlayerState st) {
        if (st == null || st.isPetDrawLevel5RewardClaimed() || st.getPetDrawLevel() < 5)
            return;
        st.setPetDrawLevel5RewardClaimed(true);
        st.addGuaranteedPetAGradeDrawTickets(1);
        p.sendMessage("§d펫뽑기 §fLv.5 달성 보상으로 §aA급 확정뽑기 §f1회를 획득했습니다.");
        p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 0.9f, 1.4f);
    }

    private boolean hasSkin(PlayerState st, String skinId) {
        return st.getPetLevels().getOrDefault(skinKey(skinId), 0) > 0;
    }

    private void unlockSkin(PlayerState st, String skinId) {
        st.getPetLevels().put(skinKey(skinId), 1);
    }

    private String skinKey(String skinId) {
        return "skin." + skinId;
    }

    private void showDrawDialogFrame(Player p, List<String> lines, List<DrawPetResult> results, int sessionId) {
        if (!p.isOnline())
            return;
        if (drawAnimationSessions.getOrDefault(p.getUniqueId(), -1) != sessionId)
            return;

        ActionButton skip = ActionButton.builder(Component.text("스킵", NamedTextColor.YELLOW))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;

                    // 기존 예약된 연출 프레임 무효화
                    drawAnimationSessions.merge(pl.getUniqueId(), 1, Integer::sum);

                    // 스킵 시 이번 결과 중 가장 높은 등급 연출음 1회 실행
                    PetGrade highestGrade = highestGrade(results);
                    if (highestGrade != null) {
                        playGradeRevealSound(pl, highestGrade);
                    }

                    // 바로 결과창 표시
                    revealAllPetNames(pl, results, lines);
                })))
                .width(120)
                .build();

        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("펫뽑기 결과", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .body(List.of(DialogBody.plainMessage(legacy(String.join("\n", lines)), 400)))
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(List.of(skip), null, 1))));
    }

    private PetGrade highestGrade(List<DrawPetResult> results) {
        PetGrade highest = null;

        for (DrawPetResult r : results) {
            if (r == null || r.grade() == null)
                continue;

            if (highest == null || r.grade().ordinal() > highest.ordinal()) {
                highest = r.grade();
            }
        }

        return highest;
    }

    private void revealPetGradesSequentially(
            Player p,
            List<DrawPetResult> results,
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

                revealAllPetNames(p, results, lines);
            }, 8L);
            return;
        }

        DrawPetResult r = results.get(idx);

        lines.set(idx, color(r.grade()) + "§k" + dotLine);
        showDrawDialogFrame(p, lines, results, sessionId);
        playGradeRevealSound(p, r.grade());

        Bukkit.getScheduler().runTaskLater(plugin,
                () -> revealPetGradesSequentially(p, results, lines, dotLine, idx + 1, sessionId), 6L);
    }

    private void revealAllPetNames(Player p, List<DrawPetResult> results, List<String> lines) {
        if (!p.isOnline())
            return;

        // 결과창이 뜬 뒤에는 이전 연출 예약들이 다시 창을 못 열게 무효화
        drawAnimationSessions.merge(p.getUniqueId(), 1, Integer::sum);

        for (int i = 0; i < results.size(); i++) {
            DrawPetResult r = results.get(i);

            if (r.food()) {
                lines.set(i, "§f[C] " + r.displayName());
            } else {
                lines.set(i, color(r.grade()) + r.displayName() + r.resultText());
            }
        }

        ActionButton confirm = ActionButton.builder(Component.text("확인", NamedTextColor.GREEN))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (aud instanceof Player pl) {
                        openDraw(pl);
                    }
                })))
                .width(120)
                .build();

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .width(120)
                .build();

        p.showDialog(Dialog.create(b -> b.empty()
                .base(DialogBase.builder(Component.text("펫뽑기 결과", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false)
                        .body(List.of(DialogBody.plainMessage(legacy(String.join("\n", lines)), 400)))
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(List.of(confirm), close, 1))));

        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.8f, 1.5f);
    }

    private void playGradeRevealSound(Player p, PetGrade grade) {
        switch (grade) {
            case C -> p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 0.8f, 1.1f);
            case B -> p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BELL, 0.9f, 1.2f);
            case A -> {
                p.playSound(p.getLocation(), Sound.BLOCK_BELL_USE, 1.2f, 1.6f);
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.8f);
            }
            case S -> {
                Location loc = p.getLocation().add(0, 1.2, 0);
                World w = p.getWorld();

                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
                p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 0.8f);
                p.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_TWINKLE, 1.2f, 1.1f);
                p.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1.0f, 1.5f);

                Particle.DustOptions whiteDust = new Particle.DustOptions(Color.WHITE, 0.75f);
                w.spawnParticle(Particle.DUST, loc, 18, 0.35, 0.45, 0.35, 0.02, whiteDust);
                w.spawnParticle(Particle.WHITE_ASH, loc, 10, 0.25, 0.35, 0.25, 0.01);
            }
            case SS -> {
                Location loc = p.getLocation().add(0, 1.2, 0);
                World w = p.getWorld();

                p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.2f, 0.8f);
                p.playSound(p.getLocation(), Sound.ENTITY_WITHER_SPAWN, 0.35f, 1.4f);
                p.playSound(p.getLocation(), Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.2f, 0.75f);
                p.playSound(p.getLocation(), Sound.BLOCK_BEACON_POWER_SELECT, 1.2f, 0.9f);

                w.spawnParticle(Particle.FIREWORK, loc, 140, 0.9, 1.0, 0.9, 0.12);
                w.spawnParticle(Particle.DRAGON_BREATH, loc, 80, 0.7, 0.9, 0.7, 0.05, 1.0f);
                w.spawnParticle(Particle.END_ROD, loc, 70, 0.6, 0.8, 0.6, 0.05);
                w.spawnParticle(Particle.SQUID_INK, loc, 90, 0.8, 0.9, 0.8, 0.08);
                w.spawnParticle(Particle.DUST, loc, 130, 0.9, 1.0, 0.9, 0.04,
                        new Particle.DustOptions(Color.BLACK, 1.2f));
            }
        }
    }

    private void ensureAll(PlayerState st) {
        for (PetSpeciesDef d : pets) {
            st.getPetLevels().putIfAbsent(d.id(), 0);
            st.getPetExp().putIfAbsent(d.id(), 0);

            int maxLevel = petMaxLevel(d.grade());
            int level = st.getPetLevels().getOrDefault(d.id(), 0);
            if (level > maxLevel) {
                st.getPetLevels().put(d.id(), maxLevel);
                st.getPetExp().put(d.id(), 0);
            }

            for (PetSkinDef skin : d.skins()) {
                st.getPetLevels().putIfAbsent(skinOwnedKey(skin), 0);
            }
        }
    }

    private int petMaxLevel(PetGrade grade) {
        return switch (grade) {
            case C -> 100;
            case B -> 50;
            case A -> 30;
            case S -> 20;
            case SS -> 10;
        };
    }

    private void gain(PlayerState st, PetSpeciesDef species) {
        String id = species.id();
        int maxLevel = petMaxLevel(species.grade());
        int lv = st.getPetLevels().getOrDefault(id, 0);
        int exp = st.getPetExp().getOrDefault(id, 0);

        if (lv == 0) {
            st.getPetLevels().put(id, 1);
            st.getPetExp().put(id, 0);
            return;
        }

        if (lv >= maxLevel) {
            st.getPetLevels().put(id, maxLevel);
            st.getPetExp().put(id, 0);
            return;
        }

        exp++;

        // 기존에는 현재 레벨만큼 필요했음.
        // 변경 후에는 다음 레벨 숫자만큼 필요.
        // 예: Lv.1 -> Lv.2 필요 경험치 2
        // 예: Lv.2 -> Lv.3 필요 경험치 3
        while (lv < maxLevel && exp >= requiredPetExp(lv)) {
            exp -= requiredPetExp(lv);
            lv++;
        }

        if (lv >= maxLevel) {
            lv = maxLevel;
            exp = 0;
        }

        st.getPetLevels().put(id, lv);
        st.getPetExp().put(id, exp);
    }

    // 펫뽑기확률
    private PetGrade rollGrade(int drawLevel) {
        PetDrawLevelProfile.Entry entry = PetDrawLevelProfile.entry(drawLevel);
        double r = ThreadLocalRandom.current().nextDouble() * entry.totalWeight();

        if (r < entry.c())
            return PetGrade.C;
        if (r < entry.c() + entry.b())
            return PetGrade.B;
        if (r < entry.c() + entry.b() + entry.a())
            return PetGrade.A;
        if (r < entry.c() + entry.b() + entry.a() + entry.s())
            return PetGrade.S;
        return PetGrade.SS;
    }

    private String color(PetGrade grade) {
        return switch (grade) {
            case C -> "§f[C] ";
            case B -> "§b[B] ";
            case A -> "§a[A] ";
            case S -> "§5[S] ";
            case SS -> "§4[SS] ";
        };
    }

    private String gradeName(PetGrade grade) {
        return switch (grade) {
            case C -> "C급";
            case B -> "B급";
            case A -> "A급";
            case S -> "S급";
            case SS -> "SS급";
        };
    }

    private double petAttackBonus(PetGrade grade, int lv) {
        if (lv <= 0)
            return 0;

        return switch (grade) {
            case C -> 1 + (lv - 1) * 0.1;
            case B -> 2 + (lv - 1) * 0.2;
            case A -> 5 + (lv - 1) * 0.5;
            case S -> 10 + (lv - 1) * 1;
            case SS -> 20 + (lv - 1) * 2;
        };
    }

    private double petAttackIncreasePerLevel(PetGrade grade) {
        return switch (grade) {
            case C -> 0.1;
            case B -> 0.2;
            case A -> 0.5;
            case S -> 1.0;
            case SS -> 2.0;
        };
    }

    private String fmt(double v) {
        if (Math.abs(v - Math.round(v)) < 0.000001) {
            return String.valueOf((long) Math.round(v));
        }
        return String.format(Locale.KOREA, "%.1f", v);
    }

    private String fmt2(double v) {
        if (Math.abs(v - Math.round(v)) < 0.000001) {
            return String.valueOf((long) Math.round(v));
        }

        String s = String.format(Locale.KOREA, "%.2f", v);

        // 0.10 -> 0.1, 1.50 -> 1.5
        if (s.endsWith("0")) {
            return fmt(v);
        }

        return s;
    }

    private String petSkillText(PetGrade grade, int petLevel) {
        int lv = Math.max(1, petLevel);
        int maxLevel = petMaxLevel(grade);
        int nextLv = Math.min(maxLevel, lv + 1);
        boolean maxed = lv >= maxLevel;

        StringBuilder sb = new StringBuilder();
        StringBuilder unlockSb = new StringBuilder();

        double direct = PetSkillController.directDamagePercent(grade, lv);
        double nextDirect = PetSkillController.directDamagePercent(grade, nextLv);

        if (grade == PetGrade.A && lv < 5) {
            unlockSb.append("§eLv.5 달성 시 신규 스킬 [침 폭발] §7개방\n");
        } else if (grade == PetGrade.S) {
            if (lv < 3) {
                unlockSb.append("§eLv.3 달성 시 신규 스킬 [침 폭발] §7개방\n");
            }
            if (lv < 5) {
                unlockSb.append("§eLv.5 달성 시 신규 스킬 [침 태우기] §7개방\n");
            }
        } else if (grade == PetGrade.SS) {
            if (lv < 2) {
                unlockSb.append("§eLv.2 달성 시 신규 스킬 [침 폭발] §7개방\n");
            }
            if (lv < 3) {
                unlockSb.append("§eLv.3 달성 시 신규 스킬 [침 태우기] §7개방\n");
            }
        }

        // =========================================================
        // 현재 레벨에서 사용 가능한 기본 스킬
        // =========================================================
        sb.append("§7펫 스킬 §f[침 뱉기] §7피해: §a")
                .append(fmt2(direct))
                .append("% ")
                .append(nextOrMax(maxed, nextDirect))
                .append("\n");

        // =========================================================
        // 현재 레벨에서 사용 가능한 침 폭발
        // A급/S급 2레벨부터 표시
        // =========================================================
        if (PetSkillController.canUseExplosion(grade, lv)) {
            double explosion = PetSkillController.explosionDamagePercent(grade, lv);
            double nextExplosion = PetSkillController.explosionDamagePercent(grade, nextLv);

            sb.append("§7펫 스킬 §f[침 폭발] §7피해: §a")
                    .append(fmt2(explosion))
                    .append("% ")
                    .append(nextOrMax(maxed, nextExplosion))
                    .append("\n");

            if (grade != PetGrade.SS) {
                sb.append("§7펫 스킬 §f[침 폭발] §7쿨타임: §a")
                        .append(fmt2(PetSkillController.explosionCooldownSeconds(grade)))
                        .append("초")
                        .append("\n");
            } else {
                sb.append("§7펫 스킬 §f[침 폭발] §7발동: §a침 뱉기마다 폭발\n");
            }
        }

        // =========================================================
        // 현재 레벨에서 사용 가능한 침 태우기
        // S급 3레벨부터 표시
        // =========================================================
        if (PetSkillController.canUseField(grade, lv)) {
            double field = PetSkillController.fieldTickDamagePercent(grade, lv);
            double nextField = PetSkillController.fieldTickDamagePercent(grade, nextLv);

            sb.append("§7펫 스킬 §f[침 태우기] §7틱당 피해: §a")
                    .append(fmt2(field))
                    .append("% ")
                    .append(nextOrMax(maxed, nextField))
                    .append("\n");

            sb.append("§7펫 스킬 §f[침 태우기] §7쿨타임: §a")
                    .append(fmt2(PetSkillController.fieldCooldownSeconds(grade)))
                    .append("초")
                    .append("\n");
        }

        // =========================================================
        // 공통 스킬 정보
        // =========================================================
        sb.append("§7펫 스킬 §f[침 뱉기]§7 쿨타임: §a")
                .append(fmt2(PetSkillController.cooldownSeconds(grade)))
                .append("초")
                .append("\n");

        sb.append("§7펫 스킬 발동 사거리: §a")
                .append(fmt2(PetSkillController.range(grade)))
                .append("칸 §8(플레이어 기준)")
                .append("\n");

        // =========================================================
        // 다음 레벨 해금 정보는 맨 마지막에 몰아서 표시
        // =========================================================
        if (!maxed && PetSkillController.canUnlockExplosionNextLevel(grade, lv)) {
            double nextExplosion = PetSkillController.explosionDamagePercent(grade, nextLv);

            unlockSb.append("§e다음 레벨 해금 §f[침 폭발] §7피해: §a")
                    .append(fmt2(nextExplosion))
                    .append("%")
                    .append("\n");

            if (grade != PetGrade.SS) {
                unlockSb.append("§e다음 레벨 해금 §f[침 폭발] §7쿨타임: §a")
                        .append(fmt2(PetSkillController.explosionCooldownSeconds(grade)))
                        .append("초")
                        .append("\n");
            }
        }

        if (!maxed && PetSkillController.canUnlockFieldNextLevel(grade, lv)) {
            double nextField = PetSkillController.fieldTickDamagePercent(grade, nextLv);

            unlockSb.append("§e다음 레벨 해금 §f[침 태우기] §7틱당 피해: §a")
                    .append(fmt2(nextField))
                    .append("%")
                    .append("\n");

            unlockSb.append("§e다음 레벨 해금 §f[침 태우기] §7쿨타임: §a")
                    .append(fmt2(PetSkillController.fieldCooldownSeconds(grade)))
                    .append("초")
                    .append("\n");
        }

        if (!unlockSb.isEmpty()) {
            sb.append("§8--------------------\n");
            sb.append(unlockSb);
        }

        return sb.toString();
    }

    private int requiredPetExp(int lv) {
        // 다음 레벨로 올라가기 위한 경험치통.
        // Lv.1 -> Lv.2 필요 경험치 = 2
        return Math.max(1, lv + 1);
    }

    private String petExpText(PetGrade grade, int lv, int exp) {
        if (lv >= petMaxLevel(grade)) {
            return "Exp(MAX)";
        }
        return "Exp(" + exp + "/" + requiredPetExp(lv) + ")";
    }

    private String nextOrMax(boolean maxed, double nextValue) {
        if (maxed) {
            return "§7( 최고 피해 도달 )";
        }

        return "§7( 다음 레벨: §f" + fmt2(nextValue) + "%§7 )";
    }

    private Component petTooltip(PetSpeciesDef d, int lv, int exp) {
        StringBuilder sb = new StringBuilder();

        sb.append(color(d.grade())).append(d.displayName());

        if (lv <= 0) {
            sb.append("\n§8미보유 상태\n");
        } else {
            sb.append("\n");
        }

        sb.append(petEffectAndRideText(d, lv));

        return legacy(sb.toString());
    }

    private Component petFoodTooltip(int food) {
        return legacy("§e펫 사료 개수 입니다\n" +
                "§7현재보유: §f" + food + "\n" +
                "§7펫 사료로 보유한 펫의 경험치를 올릴수있습니다.");
    }

    public void openManage(Player p) {
        openManage(p, tabs.getOrDefault(p.getUniqueId(), PetGrade.C));
    }

    public Component buildProfilePetBody(PlayerState st, String gradeId) {
        if (st == null)
            return legacy("§8펫 정보가 없습니다.");

        ensureAll(st);
        PetGrade grade = parseProfilePetGrade(gradeId);

        Component out = legacy("§l🦴 §f" + st.getPetFood())
                .hoverEvent(HoverEvent.showText(petFoodTooltip(st.getPetFood())))
                .append(Component.newline())
                .append(Component.newline());

        List<PetSpeciesDef> gradePets = pets.stream()
                .filter(x -> x.grade() == grade)
                .sorted(Comparator
                        .comparing((PetSpeciesDef d) -> st.getPetLevels().getOrDefault(d.id(), 0) <= 0)
                        .thenComparing(this::species)
                        .thenComparing(PetSpeciesDef::displayName))
                .toList();

        boolean first = true;
        for (PetSpeciesDef d : gradePets) {
            int lv = st.getPetLevels().getOrDefault(d.id(), 0);
            int exp = st.getPetExp().getOrDefault(d.id(), 0);
            String lineText = lv <= 0
                    ? "§7" + d.displayName() + " §8Lv.0 §8(미보유)"
                    : color(grade) + d.displayName() + " §7Lv." + lv + " §8" + petExpText(d.grade(), lv, exp);

            if (!first)
                out = out.append(Component.newline());
            out = out.append(legacy(lineText).hoverEvent(HoverEvent.showText(petTooltip(d, lv, exp))));
            first = false;
        }

        if (first)
            out = out.append(legacy("§8표시할 펫이 없습니다."));
        return out;
    }

    private PetGrade parseProfilePetGrade(String gradeId) {
        if (gradeId == null)
            return PetGrade.C;
        try {
            return PetGrade.valueOf(gradeId.toUpperCase(Locale.ROOT));
        } catch (Exception ignored) {
            return PetGrade.C;
        }
    }

    private void openManage(Player p, PetGrade grade) {
        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;

        ensureAll(st);
        tabs.put(p.getUniqueId(), grade);

        List<PetSpeciesDef> gradePets = pets.stream()
                .filter(x -> x.grade() == grade)
                .sorted(Comparator
                        .comparing((PetSpeciesDef d) -> st.getPetLevels().getOrDefault(d.id(), 0) <= 0)
                        .thenComparing(this::species)
                        .thenComparing(PetSpeciesDef::displayName))
                .toList();

        Component tab = Component.empty();

        for (PetGrade g : PetGrade.values()) {
            tab = tab
                    .append(legacy("§7[ " + (g == grade ? "§a" : "§7") + g.name() + "급 §7]")
                            .clickEvent(ClickEvent.callback(aud -> {
                                if (aud instanceof Player pl) {
                                    openManage(pl, g);
                                }
                            })))
                    .append(Component.text(" "));
        }

        Component petList = Component.empty();
        boolean firstLine = true;

        for (PetSpeciesDef d : gradePets) {
            int lv = st.getPetLevels().getOrDefault(d.id(), 0);
            int exp = st.getPetExp().getOrDefault(d.id(), 0);

            String lineText = lv <= 0
                    ? "§7" + d.displayName() + " §8Lv.0 §8(미보유)"
                    : color(grade) + d.displayName() + " §7Lv." + lv + " §8" + petExpText(d.grade(), lv, exp);

            Component line = legacy(lineText)
                    .hoverEvent(HoverEvent.showText(petTooltip(d, lv, exp)));

            if (lv > 0) {
                line = line.clickEvent(ClickEvent.callback(a -> {
                    if (a instanceof Player pl) {
                        openPetDetail(pl, d);
                    }
                }));
            }

            if (!firstLine) {
                petList = petList.append(Component.text("\n"));
            }

            petList = petList.append(line);
            firstLine = false;
        }

        List<DialogBody> body = new ArrayList<>();
        body.add(DialogBody.plainMessage(
                legacy("§l🦴 §f" + st.getPetFood())
                        .hoverEvent(HoverEvent.showText(petFoodTooltip(st.getPetFood()))),
                400));
        body.add(DialogBody.plainMessage(tab, 400));

        if (!firstLine) {
            body.add(DialogBody.plainMessage(petList, 500));
        }

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .width(120)
                .build();

        p.showDialog(Dialog.create(x -> x.empty()
                .base(DialogBase.builder(Component.text("펫 관리", NamedTextColor.GOLD))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(List.of(close), null, 1))));
    }

    private void openPetDetail(Player p, PetSpeciesDef d) {
        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;

        int lv = st.getPetLevels().getOrDefault(d.id(), 0);

        if (lv <= 0) {
            p.sendMessage("§c미보유 펫입니다.");
            openManage(p, d.grade());
            return;
        }

        int exp = st.getPetExp().getOrDefault(d.id(), 0);

        int cost = petFoodCostPerExp(d.grade());

        double currentBonus = petAttackBonus(d.grade(), lv);
        double nextBonus = petAttackBonus(d.grade(), lv + 1);
        double increase = petAttackIncreasePerLevel(d.grade());

        List<DialogBody> body = new ArrayList<>();

        body.add(DialogBody.plainMessage(
                legacy("§l🦴 §f" + st.getPetFood())
                        .hoverEvent(HoverEvent.showText(petFoodTooltip(st.getPetFood()))),
                400));

        body.add(DialogBody.plainMessage(
                legacy(color(d.grade()) + d.displayName() + " §7Lv." + lv + " §8" + petExpText(d.grade(), lv, exp)),
                500));
        body.add(DialogBody.plainMessage(
                legacy(petEffectAndRideText(d, lv)),
                500));

        ActionButton feed = ActionButton.builder(legacy("§e사료 주기 §7(필요:" + cost + ")"))
                .tooltip(legacy("§7펫 사료를 사용해서 경험치를 올립니다.\n§7현재 보유 사료: §f" + st.getPetFood()))
                .action(DialogAction.staticAction(ClickEvent.callback(a -> {
                    if (!(a instanceof Player pl))
                        return;
                    feed(pl, d, cost);
                })))
                .width(100)
                .build();

        int refundFood = resetRefundFood(d.grade(), lv, exp);
        ActionButton reset = ActionButton.builder(legacy("§c사료 초기화"))
                .tooltip(legacy("§7현재 펫을 Lv.1 Exp(0/2)로 초기화하고\n§7사용한 사료를 반환받습니다.\n§7반환 예정: §f" + refundFood))
                .action(DialogAction.staticAction(ClickEvent.callback(a -> {
                    if (!(a instanceof Player pl))
                        return;
                    openPetResetConfirm(pl, d);
                })))
                .width(100)
                .build();

        List<ActionButton> buttons = new ArrayList<>();
        buttons.add(emptyButton());
        buttons.add(feed);
        buttons.add(reset);

        // 사료주기 줄과 펫 스킨 줄 사이 공백 한 줄
        buttons.add(emptyButton());
        buttons.add(emptyButton());
        buttons.add(emptyButton());

        for (PetSkinDef skin : d.skins()) {
            boolean owned = isSkinOwned(st, skin);
            boolean summonedNow = owned && isThisSkinSummoned(p, skin);

            var builder = ActionButton.builder(
                    owned
                            ? (summonedNow
                                    ? legacy("§c" + skin.displayName() + " 해제")
                                    : legacy("§a" + skin.displayName() + " 소환"))
                            : legacy("§7" + skin.displayName() + " 미보유"))
                    .width(100)
                    .tooltip(owned
                            ? legacy("§a보유한 스킨입니다.\n§7클릭하면 이 스킨으로 소환합니다.")
                            : legacy("§8아직 뽑지 못한 스킨입니다."));

            if (owned) {
                builder.action(DialogAction.staticAction(ClickEvent.callback(a -> {
                    if (!(a instanceof Player pl))
                        return;

                    if (isThisSkinSummoned(pl, skin)) {
                        despawn(pl.getUniqueId());
                    } else {
                        summon(pl, d, skin);
                    }

                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (pl.isOnline()) {
                            openPetDetail(pl, d);
                        }
                    });
                })));
            } else {
                builder.action(null);
            }

            buttons.add(builder.build());
        }

        ActionButton back = ActionButton.builder(Component.text("목록으로", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    aud.closeDialog();

                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (pl.isOnline()) {
                            openManage(pl, d.grade());
                        }
                    });
                })))
                .width(120)
                .build();

        p.showDialog(Dialog.create(x -> x.empty()
                .base(DialogBase.builder(Component.text("펫 상세", NamedTextColor.GOLD))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(buttons, back, 3))));
    }

    private ActionButton emptyButton() {
        return ActionButton.builder(Component.text(" "))
                .action(null)
                .width(1)
                .build();
    }

    private boolean isThisSkinSummoned(Player p, PetSkinDef skin) {
        return skin.id().equals(summonedPetIds.get(p.getUniqueId()));
    }

    private void openPetResetConfirm(Player p, PetSpeciesDef d) {
        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;

        int lv = st.getPetLevels().getOrDefault(d.id(), 0);
        if (lv <= 0) {
            p.sendMessage("§c미보유 펫입니다.");
            openManage(p, d.grade());
            return;
        }

        int exp = st.getPetExp().getOrDefault(d.id(), 0);
        int refundFood = resetRefundFood(d.grade(), lv, exp);

        List<DialogBody> body = List.of(DialogBody.plainMessage(
                legacy("§c정말로 " + color(d.grade()) + d.displayName() + "§c 을(를) 초기화 하시겠습니까?\n\n"
                        + "§7초기화하면 §fLv.1 EXP(0/2)§7가 되고 사료를\n"
                        + "§f" + refundFood + "개 §7반환 받습니다."),
                500));

        ActionButton confirm = ActionButton.builder(legacy("§c초기화하기"))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> {
                    if (!(aud instanceof Player pl))
                        return;
                    resetPetFood(pl, d);
                })))
                .width(120)
                .build();

        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(aud -> aud.closeDialog())))
                .width(120)
                .build();

        p.showDialog(Dialog.create(x -> x.empty()
                .base(DialogBase.builder(Component.text("펫 초기화", NamedTextColor.RED))
                        .pause(false)
                        .body(body)
                        .canCloseWithEscape(true)
                        .afterAction(DialogBase.DialogAfterAction.NONE)
                        .build())
                .type(DialogType.multiAction(List.of(confirm, close), close, 2))));
    }

    private void resetPetFood(Player p, PetSpeciesDef d) {
        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;

        int lv = st.getPetLevels().getOrDefault(d.id(), 0);
        if (lv <= 0) {
            p.sendMessage("§c미보유 펫입니다.");
            openManage(p, d.grade());
            return;
        }

        int exp = st.getPetExp().getOrDefault(d.id(), 0);
        int refundFood = resetRefundFood(d.grade(), lv, exp);

        st.getPetLevels().put(d.id(), 1);
        st.getPetExp().put(d.id(), 0);
        st.setPetFood(st.getPetFood() + refundFood);

        plugin.getPlayerStateManager().getYmlManager().save(p, st);
        plugin.getPlayerStateManager().recalcAll(p);
        refreshCustomNameDisplay(p);

        p.sendMessage("§a펫을 초기화하고 펫 사료 " + refundFood + "개를 반환받았습니다.");
        openPetDetail(p, d);
    }

    private int resetRefundFood(PetGrade grade, int lv, int exp) {
        return totalPetExp(lv, exp) * petFoodCostPerExp(grade);
    }

    private int totalPetExp(int lv, int exp) {
        int total = Math.max(0, exp);

        for (int currentLv = 1; currentLv < lv; currentLv++) {
            total += requiredPetExp(currentLv);
        }

        return total;
    }

    private void feed(Player p, PetSpeciesDef d, int cost) {
        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;

        int currentLevel = st.getPetLevels().getOrDefault(d.id(), 0);

        if (currentLevel <= 0) {
            p.sendMessage("§c미보유 펫입니다.");
            openPetDetail(p, d);
            return;
        }

        if (currentLevel >= petMaxLevel(d.grade())) {
            st.getPetLevels().put(d.id(), petMaxLevel(d.grade()));
            st.getPetExp().put(d.id(), 0);
            p.sendMessage("§c이미 펫이 최대 레벨입니다.");
            openPetDetail(p, d);
            return;
        }

        if (st.getPetFood() < cost) {
            p.sendMessage("§c사료 부족");
            openPetDetail(p, d);
            return;
        }

        st.setPetFood(st.getPetFood() - cost);
        gain(st, d);

        plugin.getPlayerStateManager().getYmlManager().save(p, st);
        plugin.getPlayerStateManager().recalcAll(p);
        refreshCustomNameDisplay(p);

        openPetDetail(p, d);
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

    private void summon(Player p, PetSpeciesDef d, PetSkinDef skin) {
        summon(p, d, skin, true);
    }

    private void summon(Player p, PetSpeciesDef d, PetSkinDef skin, boolean saveToState) {
        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return;

        if (st.getPetLevels().getOrDefault(d.id(), 0) <= 0 || !isSkinOwned(st, skin)) {
            p.sendMessage("§c아직 보유하지 않은 펫 스킨입니다.");
            return;
        }

        UUID playerId = p.getUniqueId();

        despawnEntityOnly(playerId);

        Location spawnLoc = p.getLocation().clone();

        Vector dir = p.getLocation().getDirection();
        dir.setY(0);

        if (dir.lengthSquared() < 0.0001) {
            dir = new Vector(1, 0, 0);
        } else {
            dir.normalize();
        }

        spawnLoc.add(dir.multiply(1.5));
        spawnLoc.setY(p.getLocation().getY() + 1.0);

        Entity entity = p.getWorld().spawnEntity(spawnLoc, skin.type());

        if (!(entity instanceof Mob mob)) {
            entity.remove();
            return;
        }

        skin.applyVariant(mob);

        mob.setInvulnerable(true);
        mob.setPersistent(false);
        mob.setRemoveWhenFarAway(false);
        mob.setCanPickupItems(false);
        mob.customName(legacy(color(d.grade()) + skin.displayName()));
        mob.setCustomNameVisible(true);
        mob.setTarget(null);
        mob.setGlowing(true);
        mob.setAI(true);

        if (mob instanceof Ageable ageable) {
            ageable.setBaby();
            ageable.setAgeLock(true);
        }
        applyPetScale(d, mob);
        configureNonAggressiveBossPet(d, mob);
        if (mob instanceof Tameable tameable) {
            tameable.setTamed(true);
            tameable.setOwner(p);

            if (mob instanceof Wolf wolf) {
                wolf.setSitting(false);
            }

            if (mob instanceof Cat cat) {
                cat.setSitting(false);
            }
        }

        applySummonPetBaseSpeed(mob);

        summoned.put(playerId, mob.getUniqueId());
        summonedPetIds.put(playerId, skin.id());

        if (saveToState) {
            st.setSummonedPetId(skin.id());
        }

        applyGlowTeam(mob, d.grade());
        if (saveToState && plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(
                    p,
                    org.y0x79min.rPG_Server.QuestManager.QuestAction.PET_SUMMON);
        }
    }

    boolean isBossPet(PetSpeciesDef d) {
        return d != null && d.type() == EntityType.WITHER;
    }

    private void applyPetScale(PetSpeciesDef d, Mob mob) {
        if (mob == null)
            return;

        double scaleValue;
        if (d != null && d.type() == EntityType.WITHER) {
            scaleValue = 1.0 / 3.0;
        } else if (mob instanceof Turtle) {
            scaleValue = 2.2;
        } else {
            return;
        }

        AttributeInstance scale = mob.getAttribute(Attribute.SCALE);
        if (scale != null) {
            scale.setBaseValue(scaleValue);
        } else if (scaleUnsupportedLogged.add(mob.getUniqueId())) {
            plugin.getLogger().warning("Pet scale attribute is not supported for " + mob.getType()
                    + " (" + d.id() + ").");
        }
    }

    private void configureNonAggressiveBossPet(PetSpeciesDef d, Mob mob) {
        if (!isBossPet(d) || mob == null)
            return;

        mob.setTarget(null);
        mob.setAI(true);
        mob.setAware(true);
        mob.setAggressive(false);
        mob.setSilent(true);

        if (mob instanceof Wither wither) {
            wither.setInvulnerableTicks(0);
            wither.setCanTravelThroughPortals(false);
            wither.setTarget(null);
            for (Wither.Head head : Wither.Head.values()) {
                wither.setTarget(head, null);
            }
        }

        if (mob instanceof Boss boss && boss.getBossBar() != null) {
            boss.getBossBar().setVisible(false);
        }
    }

    public void applySummonPetBaseSpeed(Mob mob) {
        if (mob == null)
            return;

        var speed = mob.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED);
        if (speed == null)
            return;

        EntityType et = mob.getType();

        double baseSpeed = switch (et) {
            case AXOLOTL -> 0.8;
            case RABBIT -> 0.5;
            case TURTLE -> 1.7;

            case CAT,
                    CHICKEN,
                    COW,
                    FOX,
                    GOAT,
                    PANDA,
                    OCELOT,
                    PIG,
                    SHEEP,
                    WOLF ->
                0.36;

            default -> 0.36;
        };

        speed.setBaseValue(baseSpeed);
    }

    private void despawn(UUID playerId) {
        Player online = Bukkit.getPlayer(playerId);
        if (online != null) {
            rideController.forceDismountPet(online, false);
        } else {
            rideController.clearRideState(playerId);
        }

        despawnEntityOnly(playerId);

        PlayerState st = plugin.getPlayerStateManager().getState(playerId);
        if (st != null) {
            st.setSummonedPetId("");
        }
    }

    private void despawnEntityOnly(UUID playerId) {
        rideController.clearRideState(playerId);

        if (skillController != null) {
            skillController.clear(playerId);
        }

        UUID entityId = summoned.remove(playerId);
        summonedPetIds.remove(playerId);

        if (entityId == null)
            return;

        removeGlowEntry(entityId);

        for (World world : Bukkit.getWorlds()) {
            Entity entity = world.getEntity(entityId);
            if (entity != null) {
                entity.remove();
                return;
            }
        }
    }

    public void despawnAllPetsOnDisable() {

        itemPickupController.stop();
        for (UUID playerId : new ArrayList<>(summoned.keySet())) {

            rideController.clearRideState(playerId);

            UUID entityId = summoned.remove(playerId);
            summonedPetIds.remove(playerId);

            if (entityId == null)
                continue;

            removeGlowEntry(entityId);

            for (World world : Bukkit.getWorlds()) {
                Entity entity = world.getEntity(entityId);
                if (entity != null) {
                    entity.remove();
                    break;
                }
            }
        }

        summoned.clear();
        summonedPetIds.clear();
        tabs.clear();
        drawAnimationSessions.clear();
        if (skillController != null) {
            skillController.clearAll();
        }
    }

    private void applyGlowTeam(Entity entity, PetGrade grade) {
        String entry = entity.getUniqueId().toString();

        for (Scoreboard scoreboard : getScoreboardsToApply()) {
            removeEntryFromPetTeams(scoreboard, entry);

            Team team = getOrCreateGlowTeam(scoreboard, grade);
            team.addEntry(entry);
        }
    }

    private void removeGlowEntry(UUID entityId) {
        String entry = entityId.toString();

        for (Scoreboard scoreboard : getScoreboardsToApply()) {
            removeEntryFromPetTeams(scoreboard, entry);
        }
    }

    public void refreshGlowFor(Player viewer) {
        if (viewer == null)
            return;
        Scoreboard scoreboard = viewer.getScoreboard();
        if (scoreboard == null)
            return;

        for (var entry : new ArrayList<>(summoned.entrySet())) {
            UUID ownerId = entry.getKey();
            Entity entity = findEntityByUuid(entry.getValue());
            if (entity == null || !entity.isValid() || entity.isDead()) {
                continue;
            }

            String petId = summonedPetIds.get(ownerId);
            PetSpeciesDef petDef = petId == null ? null : findSpeciesBySkinId(petId);
            if (petDef == null) {
                continue;
            }

            String glowEntry = entity.getUniqueId().toString();
            removeEntryFromPetTeams(scoreboard, glowEntry);
            Team team = getOrCreateGlowTeam(scoreboard, petDef.grade());
            team.addEntry(glowEntry);
            entity.setGlowing(true);
        }
    }

    private List<Scoreboard> getScoreboardsToApply() {
        List<Scoreboard> boards = new ArrayList<>();

        if (Bukkit.getScoreboardManager() != null) {
            boards.add(Bukkit.getScoreboardManager().getMainScoreboard());
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            Scoreboard board = player.getScoreboard();

            if (board != null && !boards.contains(board)) {
                boards.add(board);
            }
        }

        return boards;
    }

    private Team getOrCreateGlowTeam(Scoreboard scoreboard, PetGrade grade) {
        String name = teamName(grade);

        Team team = scoreboard.getTeam(name);

        if (team == null) {
            team = scoreboard.registerNewTeam(name);
        }

        team.setColor(teamColor(grade));
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
        team.setAllowFriendlyFire(false);
        team.setCanSeeFriendlyInvisibles(false);

        return team;
    }

    private void removeEntryFromPetTeams(Scoreboard scoreboard, String entry) {
        for (String teamName : List.of(TEAM_C, TEAM_B, TEAM_A, TEAM_S, TEAM_SS)) {
            Team team = scoreboard.getTeam(teamName);

            if (team != null && team.hasEntry(entry)) {
                team.removeEntry(entry);
            }
        }
    }

    private String teamName(PetGrade grade) {
        return switch (grade) {
            case C -> TEAM_C;
            case B -> TEAM_B;
            case A -> TEAM_A;
            case S -> TEAM_S;
            case SS -> TEAM_SS;
        };
    }

    private org.bukkit.ChatColor teamColor(PetGrade grade) {
        return switch (grade) {
            case C -> org.bukkit.ChatColor.WHITE;
            case B -> org.bukkit.ChatColor.AQUA;
            case A -> org.bukkit.ChatColor.GREEN;
            case S -> org.bukkit.ChatColor.DARK_PURPLE;
            case SS -> org.bukkit.ChatColor.DARK_RED;
        };
    }

    public void tickFollow() {
        new BukkitRunnable() {
            @Override
            public void run() {
                for (var ent : new ArrayList<>(summoned.entrySet())) {
                    try {
                        tickFollowOne(ent.getKey(), ent.getValue());
                    } catch (Throwable t) {
                        logFollowError(ent.getKey(), t);
                    }
                }
            }
        }.runTaskTimer(plugin, 10L, 10L);
    }

    private void logFollowError(UUID playerId, Throwable t) {
        long now = System.currentTimeMillis();
        long last = lastFollowErrorLogAt.getOrDefault(playerId, 0L);
        if (now - last < 5000L)
            return;

        lastFollowErrorLogAt.put(playerId, now);
        plugin.getLogger().warning("Pet follow tick failed for " + playerId + ": " + t.getClass().getSimpleName()
                + " - " + t.getMessage());
        t.printStackTrace();
    }

    private void tickFollowOne(UUID playerId, UUID entityId) {
        Player p = Bukkit.getPlayer(playerId);
        if (p == null || !p.isOnline()) {
            despawnEntityOnly(playerId);
            return;
        }

        if (p.isDead()) {
            despawnEntityOnly(playerId);
            return;
        }

        Entity entity = findEntityByUuid(entityId);

        if (!(entity instanceof Mob mob)) {
            summoned.remove(playerId);
            summonedPetIds.remove(playerId);

            /*
             * if (plugin.getIslandManager() != null &&
             * plugin.getIslandManager().isIslandWorld(p.getWorld())) {
             * continue;
             * }
             */

            PlayerState st = plugin.getPlayerStateManager().getState(playerId);
            if (st == null)
                return;

            String petId = st.getSummonedPetId();
            if (petId == null || petId.isBlank())
                return;

            PetSkinDef skin = findSkinById(petId);
            PetSpeciesDef species = findSpeciesBySkinId(petId);

            if (skin == null || species == null)
                return;
            if (!isSkinOwned(st, skin))
                return;
            if (st.getPetLevels().getOrDefault(species.id(), 0) <= 0)
                return;

            summon(p, species, skin, false);
            return;
        }

        String petId = summonedPetIds.get(playerId);
        PetSkinDef petSkin = petId == null ? null : findSkinById(petId);
        PetSpeciesDef petDef = petId == null ? null : findSpeciesBySkinId(petId);

        if (petDef != null) {
            mob.setGlowing(true);
            applyPetScale(petDef, mob);
            configureNonAggressiveBossPet(petDef, mob);
        }

        if (!mob.getWorld().equals(p.getWorld())) {
            mob.setAI(true);
            mob.teleport(p.getLocation().add(1, 0, 0));

            return;
        }

        double distance = mob.getLocation().distance(p.getLocation());

        if (distance > 10) {
            mob.setAI(true);
            mob.teleport(p.getLocation().add(1, 0, 0));

            return;
        }

        // 펫 스킬 공격 체크
        // 펫 타깃이 있고, 사거리/쿨타임 조건이 맞으면 여기서 발사됨.
        if (petDef != null && skillController != null) {
            skillController.tryAttack(p, mob, petDef);
        }

        // 탑승중이면 따라오기 로직은 플레이어별 라이딩 작업이 담당
        // 단, 위에서 펫 공격 체크는 이미 했으므로 탑승 중에도 펫 공격은 가능함.
        if (rideController.isRiding(playerId) || mob.getPassengers().contains(p)) {
            return;
        }

        if (distance <= 4.0) {
            if (petDef != null && petDef.grade() == PetGrade.SS) {
                mob.setAI(false);
                mob.setVelocity(new Vector(0, 0, 0));
            } else if (mob.isOnGround()) {
                mob.setAI(false);
            }
            mob.setTarget(null);
            return;
        }

        Vector forward = p.getLocation().getDirection();
        forward.setY(0);

        if (forward.lengthSquared() < 0.0001) {
            forward = new Vector(1, 0, 0);
        } else {
            forward.normalize();
        }

        Vector right = new Vector(-forward.getZ(), 0, forward.getX()).normalize();

        double frontDistance = ThreadLocalRandom.current().nextDouble(1.0, 2.0);
        double sideOffset = ThreadLocalRandom.current().nextDouble(-0.5, 0.5);

        Location target = p.getLocation().clone()
                .add(forward.multiply(frontDistance))
                .add(right.multiply(sideOffset));

        target.setY(p.getLocation().getY());

        mob.setAI(true);

        PlayerState st = plugin.getPlayerStateManager().getState(playerId);
        double speed = 1.0;

        if (st != null) {
            speed = Math.min(st.getMoveSpeed() / 100.0, 2);
        }
        if (mob.getType().equals(EntityType.RABBIT))
            speed *= 2;
        if (mob.getType().equals(EntityType.WITHER)
                || mob.getType().equals(EntityType.BAT)
                || mob.getType().equals(EntityType.BEE)
                || mob.getType().equals(EntityType.PHANTOM)) {

            Location followTarget = p.getEyeLocation().clone();
            followTarget.add(0, 0.5, 0);

            Vector dir = followTarget.toVector().subtract(mob.getLocation().toVector());
            double dist = dir.length();

            if (dist > 0.15) {
                dir.normalize();

                double velocitySpeed = switch (mob.getType()) {
                    case WITHER -> 0.85;
                    case BAT -> 0.75;
                    case BEE -> 0.78;
                    case PHANTOM -> 0.8;
                    default -> 0.75;
                };

                velocitySpeed *= speed;

                if (dist < 3.0) {
                    velocitySpeed *= 0.55;
                }

                velocitySpeed = Math.min(velocitySpeed, 0.85);

                mob.setAI(true);
                mob.setGravity(false);
                mob.setTarget(null);
                mob.getPathfinder().moveTo(target, speed);
                mob.setVelocity(dir.multiply(velocitySpeed));
            } else {
                mob.setTarget(null);
                mob.getPathfinder().moveTo(target, speed);
            }

            return;
        }
        mob.getPathfinder().moveTo(target, speed);
        mob.setTarget(null);
    }

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent e) {
        UUID playerId = e.getEntity().getUniqueId();

        rideController.forceDismountPet(e.getEntity(), false);
        despawnEntityOnly(playerId);
    }

    @EventHandler
    public void onPlayerRespawn(PlayerRespawnEvent e) {
        Player p = e.getPlayer();
        UUID playerId = p.getUniqueId();

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline() || p.isDead())
                return;

            PlayerState st = plugin.getPlayerStateManager().getState(playerId);
            if (st == null)
                return;

            String petId = st.getSummonedPetId();
            if (petId == null || petId.isBlank())
                return;

            PetSkinDef skin = findSkinById(petId);
            PetSpeciesDef species = findSpeciesBySkinId(petId);

            if (skin == null || species == null)
                return;
            if (!isSkinOwned(st, skin))
                return;
            if (st.getPetLevels().getOrDefault(species.id(), 0) <= 0)
                return;

            despawnEntityOnly(playerId);
            summon(p, species, skin, false);
        }, 2L);
    }

    public boolean isPetRiding(UUID playerId) {
        return rideController != null && rideController.isRiding(playerId);
    }

    public void forceDismountPet(Player player, boolean restoreSpeed) {
        if (player == null)
            return;
        if (rideController == null)
            return;

        rideController.forceDismountPet(player, restoreSpeed);
    }

    @EventHandler
    public void onPetDamage(EntityDamageEvent e) {
        if (isSummonedPet(e.getEntity())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onPetAttack(EntityDamageByEntityEvent e) {
        boolean petDamager = isSummonedPet(e.getDamager());

        if (!petDamager && e.getDamager() instanceof Projectile projectile
                && projectile.getShooter() instanceof Entity shooter) {
            petDamager = isSummonedPet(shooter);
        }

        if (petDamager || isSummonedPet(e.getEntity())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onPetTarget(EntityTargetEvent e) {
        if (isSummonedPet(e.getEntity())) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onPetProjectileLaunch(ProjectileLaunchEvent e) {
        if (e.getEntity().getShooter() instanceof Entity shooter && isSummonedPet(shooter)) {
            e.setCancelled(true);
        }
    }

    @EventHandler
    public void onPetExplosion(EntityExplodeEvent e) {
        boolean petExplosion = isSummonedPet(e.getEntity());

        if (!petExplosion && e.getEntity() instanceof Projectile projectile
                && projectile.getShooter() instanceof Entity shooter) {
            petExplosion = isSummonedPet(shooter);
        }

        if (!petExplosion)
            return;

        e.blockList().clear();
        e.setCancelled(true);
    }

    @EventHandler
    public void onPetInteract(PlayerInteractEntityEvent e) {
        if (e.getHand() != EquipmentSlot.HAND)
            return;

        Entity clicked = e.getRightClicked();
        if (!isSummonedPet(clicked))
            return;

        e.setCancelled(true);

        Entity petEntity = canonicalPetEntity(clicked);
        if (!(petEntity instanceof Mob mob))
            return;

        Player player = e.getPlayer();

        UUID ownerId = findPetOwnerId(petEntity.getUniqueId());
        if (ownerId == null)
            return;

        if (!ownerId.equals(player.getUniqueId())) {
            return;
        }

        String petId = summonedPetIds.get(ownerId);
        PetSkinDef petSkin = petId == null ? null : findSkinById(petId);
        PetSpeciesDef petDef = petId == null ? null : findSpeciesBySkinId(petId);
        if (petDef == null)
            return;

        rideController.handlePetInteract(e, mob, ownerId, petDef);
    }

    @EventHandler
    public void onPetOwnerTeleport(PlayerTeleportEvent e) {
        Player p = e.getPlayer();

        rideController.forceDismountPet(p, true);

        if (e.getFrom().getWorld().equals(e.getTo().getWorld())) {
            return;
        }

        UUID playerId = p.getUniqueId();

        String petId = summonedPetIds.get(playerId);
        if (petId == null || petId.isBlank()) {
            PlayerState st = plugin.getPlayerStateManager().getState(playerId);
            if (st != null) {
                petId = st.getSummonedPetId();
            }
        }

        if (petId == null || petId.isBlank())
            return;

        String finalPetId = petId;

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline())
                return;

            PlayerState st = plugin.getPlayerStateManager().getState(playerId);
            if (st == null)
                return;

            PetSkinDef skin = findSkinById(finalPetId);
            PetSpeciesDef species = findSpeciesBySkinId(finalPetId);

            if (skin == null || species == null)
                return;
            if (!isSkinOwned(st, skin))
                return;
            if (st.getPetLevels().getOrDefault(species.id(), 0) <= 0)
                return;

            despawnEntityOnly(playerId);
            summon(p, species, skin, false);
        }, 2L);
    }

    UUID findPetOwnerId(UUID petEntityId) {
        if (petEntityId == null)
            return null;

        for (Map.Entry<UUID, UUID> entry : summoned.entrySet()) {
            if (petEntityId.equals(entry.getValue())) {
                return entry.getKey();
            }
        }

        return null;
    }

    Entity findEntityByUuid(UUID entityId) {
        if (entityId == null)
            return null;

        for (World world : Bukkit.getWorlds()) {
            Entity entity = world.getEntity(entityId);
            if (entity != null) {
                return entity;
            }
        }

        return null;
    }

    void setPetMoveSpeed(Mob mob, double speed) {
        if (mob == null)
            return;

        var attr = mob.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED);
        if (attr == null)
            return;

        attr.setBaseValue(speed);
    }

    public double getPetAttackBonus(Player p) {
        PlayerState st = plugin.getPlayerStateManager().getState(p.getUniqueId());
        if (st == null)
            return 0;

        double sum = 0;

        for (PetSpeciesDef d : pets) {
            int lv = st.getPetLevels().getOrDefault(d.id(), 0);
            if (lv <= 0)
                continue;

            sum += petAttackBonus(d.grade(), lv);
        }

        return sum;
    }

    record DrawPetResult(PetGrade grade, String displayName, boolean food, String resultText) {
    }

}
