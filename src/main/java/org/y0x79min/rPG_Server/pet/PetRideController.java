package org.y0x79min.rPG_Server.pet;

import io.papermc.paper.event.entity.EntityMoveEvent;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInputEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.vehicle.VehicleExitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.skillsystem.GachaSkillEffects;

import java.util.ArrayList;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public class PetRideController implements Listener {

    private static final double RIDE_JUMP_POWER = 0.5;

    // 펫 등급별 자동 턱 오르기 높이.

    // 펫 앞쪽 몇 블럭 거리까지 턱을 검사할지.

    // 자동 턱 오르기 연속 발동 방지.

    // 마크 기본 플레이어 이동속도. 이 값을 100% 기준으로 봄.
    private static final double BASE_PLAYER_MOVE_SPEED = 0.1;

    // 플레이어 이동속도 반영 최대치. 2.0 = 200%
    private static final double MAX_PLAYER_SPEED_RATIO = 2.0;

    // 플레이어가 펫에 탑승했을 때만 플레이어별로 2틱마다 이동 처리한다.
    private static final long RIDE_CONTROL_PERIOD_TICKS = 2L;

    private static final double MAX_RIDE_SPEED = 1.5;

    // 입력이 없을 때 X/Z 속도를 즉시 0으로 죽이면 뚝 끊겨서 약간 감속시킨다.
    private static final double RIDE_STOP_FRICTION = 0.45;

    // 점프키를 꾹 누르고 있을 때 착지하자마자 과도하게 연속 점프하는 것을 막는 최소 간격.
    private static final long RIDE_JUMP_COOLDOWN_MS = 250L;
    private static final long RIDE_AIR_JUMP_VELOCITY_CARRY_MS = 300L;

    // SS급 플라잉 펫은 착지 리셋이 없으므로 공중점프/대쉬를 시간 쿨타임으로 제한한다.
    private static final long SS_RIDE_AIR_JUMP_COOLDOWN_MS = 1_000L;
    private static final double SS_RIDE_SPEED_MULTIPLIER = 1.2;

    // 라이딩 공중점프는 시선 pitch를 무시하고 수평 전방 + 약한 상승력만 준다.

    private final RPG_Server plugin;
    private final PetSystemManager petManager;

    // 탑승중인 플레이어 UUID -> 펫 엔티티 UUID
    private final Map<UUID, UUID> ridingPets = new ConcurrentHashMap<>();

    // 플레이어별 라이딩 이동 반복 작업
    private final Map<UUID, BukkitTask> rideTasks = new ConcurrentHashMap<>();

    // 우리가 코드로 하차시키는 경우만 VehicleExitEvent 허용
    private final Map<UUID, Boolean> allowedPetDismount = new ConcurrentHashMap<>();

    // PlayerInputEvent는 입력 변경 시점에만 호출되므로, 현재 누르고 있는 입력 상태를 따로 저장한다.
    private final Map<UUID, RideInputState> rideInputs = new ConcurrentHashMap<>();

    // 점프키를 꾹 누른 상태에서 착지마다 너무 빠르게 튀는 것을 막는다.
    private final Map<UUID, Long> lastRideJumpAt = new ConcurrentHashMap<>();

    // 한 칸 턱 자동 오르기 연속 발동 방지.
    // 일반 더블점프와 같은 입력 단계(0~5)를 라이딩 중에는 별도로 관리한다.
    private final Map<UUID, Integer> rideAirJumpStates = new ConcurrentHashMap<>();

    // 라이딩 이동은 매 틱 속도를 직접 지정하므로 공중점프 추진력을 짧게 감쇠시키며 합산한다.

    // SS급 플라잉 펫 전용 공중점프/대쉬 쿨타임.
    private final Map<UUID, Long> lastSsRideAirJumpAt = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> ssRideAirJumpUsesInWindow = new ConcurrentHashMap<>();
    private final Map<UUID, Long> rideAirJumpVelocityCarryUntil = new ConcurrentHashMap<>();

    private static final String TOWER_WORLD = "InfiniteTowerWorld";
    private static final String BOSS_WORLD = "BossWorld";
    private static final String PARTY_QUEST_WORLD = "PartyQuestWorld";

    public PetRideController(RPG_Server plugin, PetSystemManager petManager) {
        this.plugin = plugin;
        this.petManager = petManager;
    }

    public boolean isRiding(UUID playerId) {
        return playerId != null && ridingPets.containsKey(playerId);
    }

    private boolean isRideBlockedWorld(World world) {
        if (world == null)
            return false;

        String name = world.getName();

        return TOWER_WORLD.equals(name)
                || BOSS_WORLD.equals(name)
                || PARTY_QUEST_WORLD.equals(name)
                || plugin.getIslandManager().isIslandWorld(world);
    }

    public void handlePetInteract(PlayerInteractEntityEvent e, Mob mob, UUID ownerId, PetSpeciesDef petDef) {
        Player player = e.getPlayer();
        Entity clicked = e.getRightClicked();

        if (plugin.getSlotMachineManager() != null && plugin.getSlotMachineManager().isInSession(player)) {
            player.sendMessage("§c슬롯머신 이용 중에는 펫 라이딩을 사용할 수 없습니다.");
            return;
        }

        if (isRideBlockedWorld(player.getWorld())) {
            player.sendMessage("§c이 월드에서는 펫 라이딩을 사용할 수 없습니다.");
            return;
        }

        // 이미 이 펫에 타고 있으면 다시 우클릭으로 하차
        if (player.getVehicle() != null && player.getVehicle().getUniqueId().equals(clicked.getUniqueId())) {
            forceDismountPet(player, true);
            return;
        }

        // 다른 탈것에 타고 있으면 먼저 내림
        if (player.getVehicle() != null) {
            allowedPetDismount.put(player.getUniqueId(), true);
            player.leaveVehicle();
        }

        // 혹시 다른 승객이 있으면 제거
        for (Entity passenger : new ArrayList<>(mob.getPassengers())) {
            mob.removePassenger(passenger);

            if (passenger instanceof Player passengerPlayer) {
                clearRideState(passengerPlayer.getUniqueId());
            }
        }

        mob.setTarget(null);

        mob.setAI(false);
        mob.setGravity(petDef.grade() != PetGrade.SS);
        mob.getPathfinder().stopPathfinding();

        int petLevel = getPetLevel(player, petDef);
        double rideSpeed = mountedPetVelocitySpeed(player, petDef, petLevel);

        // 라이딩 시작 시점에도 속성값을 최종 라이딩 속도 기준으로 맞춰둔다.
        petManager.setPetMoveSpeed(mob, rideSpeed);
        setAttribute(mob, Attribute.STEP_HEIGHT, rideStepHeight(petDef.grade()));

        boolean mounted = mob.addPassenger(player);
        if (!mounted) {
            player.sendMessage("§c지금은 펫에 탑승할 수 없습니다.");
            restorePetAfterRide(ownerId, mob);
            return;
        }

        UUID playerId = player.getUniqueId();

        ridingPets.put(playerId, mob.getUniqueId());
        rideInputs.put(playerId, RideInputState.from(player.getCurrentInput()));
        lastRideJumpAt.remove(playerId);
        rideAirJumpStates.put(playerId, 0);
        lastSsRideAirJumpAt.remove(playerId);
        ssRideAirJumpUsesInWindow.remove(playerId);
        rideAirJumpVelocityCarryUntil.remove(playerId);

        startRideTask(player);
        if (plugin.getQuestManager() != null) {
            plugin.getQuestManager().progress(
                    player,
                    org.y0x79min.rPG_Server.QuestManager.QuestAction.PET_RIDE);
        }
    }

    private void startRideTask(Player player) {
        if (player == null)
            return;

        UUID playerId = player.getUniqueId();

        stopRideTask(playerId);

        BukkitTask task = new BukkitRunnable() {
            @Override
            public void run() {
                if (!player.isOnline()) {
                    clearRideState(playerId);
                    cancel();
                    return;
                }

                UUID petEntityId = ridingPets.get(playerId);
                if (petEntityId == null) {
                    clearRideState(playerId);
                    cancel();
                    return;
                }

                Entity vehicle = player.getVehicle();

                if (!(vehicle instanceof Mob mob)
                        || !vehicle.getUniqueId().equals(petEntityId)
                        || !petManager.isSummonedPet(vehicle)) {
                    clearRideState(playerId);

                    Entity pet = petManager.findEntityByUuid(petEntityId);
                    if (pet instanceof Mob petMob) {
                        restorePetAfterRide(playerId, petMob);
                    }

                    cancel();
                    return;
                }

                UUID ownerId = petManager.findPetOwnerId(mob.getUniqueId());
                if (ownerId == null || !ownerId.equals(playerId)) {
                    forceDismountPet(player, true);
                    cancel();
                    return;
                }

                String petId = petManager.getSummonedPetId(ownerId);
                PetSpeciesDef petDef = petId == null ? null : petManager.findSpeciesBySkinId(petId);
                if (petDef == null) {
                    forceDismountPet(player, true);
                    cancel();
                    return;
                }

                applyRideMovement(player, mob, petDef);
            }
        }.runTaskTimer(plugin, 0L, RIDE_CONTROL_PERIOD_TICKS);

        rideTasks.put(playerId, task);
    }

    @EventHandler
    public void onPetEntityMove(EntityMoveEvent e) {
        Entity entity = e.getEntity();

        if (!(entity instanceof Mob mob))
            return;

        // 소환된 펫만
        if (!petManager.isSummonedPet(mob))
            return;
        // 마이닝 월드만
        if (!plugin.getMiningWorldManager().isMiningWorld(mob.getWorld()))
            return;
        // 라이딩 중인 펫만
        Player rider = null;

        for (Entity passenger : mob.getPassengers()) {
            if (passenger instanceof Player p) {
                rider = p;
                break;
            }
        }

        if (rider == null)
            return;

        UUID playerId = rider.getUniqueId();

        UUID ridingPetId = ridingPets.get(playerId);
        if (ridingPetId == null || !ridingPetId.equals(mob.getUniqueId())) {
            return;
        }

        // 블록 좌표 바뀔 때만 처리
        if (e.getFrom().getWorld() == e.getTo().getWorld()
                && e.getFrom().getBlockX() == e.getTo().getBlockX()
                && e.getFrom().getBlockY() == e.getTo().getBlockY()
                && e.getFrom().getBlockZ() == e.getTo().getBlockZ()) {
            return;
        }

        handleRideMoveLikePlayerMove(rider, mob, e.getFrom(), e.getTo());
    }

    private void handleRideMoveLikePlayerMove(Player player, Mob mob, Location from, Location to) {
        if (player == null || mob == null || from == null || to == null)
            return;
        // 2. 보스 지역 진입/퇴장 처리
        plugin.getBossRegionListener().handleMove(player, to);
    }

    private void applyRideMovement(Player player, Mob mob, PetSpeciesDef petDef) {
        applyRideMovement(player, mob, petDef, null);
    }

    private void applyRideMovement(Player player, Mob mob, PetSpeciesDef petDef, RideInputState inputOverride) {
        UUID playerId = player.getUniqueId();
        Location moveFrom = player.getLocation().clone();
        // 캐시 말고 현재 입력을 매 라이딩 틱마다 직접 읽는다.
        RideInputState input = inputOverride != null
                ? inputOverride
                : RideInputState.from(player.getCurrentInput());
        rideInputs.put(playerId, input);

        boolean flyingRide = petDef.grade() == PetGrade.SS;
        mob.setGravity(!flyingRide);
        mob.setTarget(null);
        mob.getPathfinder().stopPathfinding();

        int petLevel = getPetLevel(player, petDef);
        double speed = mountedPetVelocitySpeed(player, petDef, petLevel);
        if (flyingRide) {
            speed *= SS_RIDE_SPEED_MULTIPLIER;
        }

        // 라이딩 중 플레이어 이속 버프/디버프가 바뀔 수 있으니 매번 갱신한다.
        petManager.setPetMoveSpeed(mob, speed);
        setAttribute(mob, Attribute.STEP_HEIGHT, rideStepHeight(petDef.grade()));

        Vector currentVelocity = mob.getVelocity();
        double y = flyingRide ? 0.0 : currentVelocity.getY();
        boolean grounded = mob.isOnGround() || mob.isInWater();
        mob.setAI(input.hasMoveInput() || (!flyingRide && !grounded));

        updateRideAirJumpGroundState(playerId, input.jump(), grounded, currentVelocity.getY(), flyingRide);

        if (!flyingRide && input.jump() && grounded) {
            long now = System.currentTimeMillis();
            long lastJump = lastRideJumpAt.getOrDefault(playerId, 0L);

            if (now - lastJump >= RIDE_JUMP_COOLDOWN_MS) {
                y = RIDE_JUMP_POWER;
                lastRideJumpAt.put(playerId, now);
            }
        }

        if (!input.hasMoveInput()) {

            boolean carryingAirJumpVelocity = isRideAirJumpVelocityCarryActive(playerId);
            double stopFriction = carryingAirJumpVelocity ? 1.0 : RIDE_STOP_FRICTION;
            double x = Math.abs(currentVelocity.getX()) < 0.01 ? 0 : currentVelocity.getX() * stopFriction;
            double z = Math.abs(currentVelocity.getZ()) < 0.01 ? 0 : currentVelocity.getZ() * stopFriction;
            double stopY = flyingRide
                    ? (Math.abs(currentVelocity.getY()) < 0.01 ? 0 : currentVelocity.getY() * stopFriction)
                    : y;

            mob.setVelocity(new Vector(x, stopY, z));
            mob.setRotation(player.getLocation().getYaw(), mob.getLocation().getPitch());
            return;
        }

        Vector forward = player.getLocation().getDirection();
        if (!flyingRide) {
            forward.setY(0);
        }

        if (forward.lengthSquared() < 0.0001) {
            forward = new Vector(0, 0, 1);
        } else {
            forward.normalize();
        }

        Vector flatForward = player.getLocation().getDirection();
        flatForward.setY(0);
        if (flatForward.lengthSquared() < 0.0001) {
            flatForward = new Vector(0, 0, 1);
        } else {
            flatForward.normalize();
        }
        Vector right = new Vector(-flatForward.getZ(), 0, flatForward.getX()).normalize();

        Vector move = new Vector();

        if (input.forward()) {
            move.add(forward);
        }

        if (input.backward()) {
            move.subtract(forward);
        }

        if (input.left()) {
            move.subtract(right);
        }

        if (input.right()) {
            move.add(right);
        }

        if (flyingRide && input.jump()) {
            move.add(new Vector(0, 1, 0));
        }

        if (flyingRide && input.sprint()) {
            move.add(new Vector(0, -1, 0));
        }

        if (move.lengthSquared() < 0.0001) {
            double carryFriction = isRideAirJumpVelocityCarryActive(playerId)
                    || (!flyingRide && input.jump() && !grounded) ? 1.0 : RIDE_STOP_FRICTION;
            mob.setVelocity(new Vector(currentVelocity.getX() * carryFriction, y,
                    currentVelocity.getZ() * carryFriction));
            mob.setRotation(player.getLocation().getYaw(), mob.getLocation().getPitch());
            return;
        }

        move.normalize().multiply(speed);

        // 앞에 한 칸짜리 턱이 있으면 자동으로 살짝 위로 올려준다.
        Vector applied;
        if (flyingRide) {
            applied = move;
        } else {
            applied = new Vector(move.getX(), y, move.getZ());
        }

        if (isRideAirJumpVelocityCarryActive(playerId)) {
            applied.setX(currentVelocity.getX());
            applied.setZ(currentVelocity.getZ());
            if (flyingRide) {
                applied.setY(currentVelocity.getY());
            }
        }

        mob.setVelocity(applied);
        mob.setRotation(player.getLocation().getYaw(), mob.getLocation().getPitch());

    }

    private int getPetLevel(Player player, PetSpeciesDef species) {
        PlayerState st = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (st == null)
            return 1;

        return Math.max(1, st.getPetLevels().getOrDefault(species.id(), 1));
    }

    private void stopRideTask(UUID playerId) {
        if (playerId == null)
            return;

        BukkitTask task = rideTasks.remove(playerId);
        if (task != null) {
            task.cancel();
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlayerInput(PlayerInputEvent e) {
        Player player = e.getPlayer();
        UUID playerId = player.getUniqueId();

        UUID petEntityId = ridingPets.get(playerId);
        if (petEntityId == null) {
            rideInputs.remove(playerId);
            lastRideJumpAt.remove(playerId);
            rideAirJumpStates.remove(playerId);
            lastSsRideAirJumpAt.remove(playerId);
            return;
        }

        Entity vehicle = player.getVehicle();
        if (!(vehicle instanceof Mob mob)
                || !vehicle.getUniqueId().equals(petEntityId)
                || !petManager.isSummonedPet(vehicle)) {
            clearRideState(playerId);
            return;
        }

        RideInputState input = RideInputState.from(e.getInput());
        rideInputs.put(playerId, input);
        handleRideAirJumpInput(player, mob, e.getInput().isJump());

        PetSpeciesDef petDef = currentPetSpecies(playerId);
        if (petDef != null) {
            applyRideMovement(player, mob, petDef, input);
        }
    }

    private void handleRideAirJumpInput(Player player, Mob mob, boolean nowJump) {
        UUID playerId = player.getUniqueId();
        PlayerState st = plugin.getPlayerStateManager().getState(playerId);
        if (st == null)
            return;

        int jumpLv = Math.min(10, st.getGachaSkillLevels().getOrDefault("gacha.a.double_jump", 0));
        if (jumpLv <= 0 || !st.isGachaSkillEnabled("gacha.a.double_jump")) {
            rideAirJumpStates.remove(playerId);
            lastSsRideAirJumpAt.remove(playerId);
            ssRideAirJumpUsesInWindow.remove(playerId);
            rideAirJumpVelocityCarryUntil.remove(playerId);
            return;
        }

        int state = rideAirJumpStates.getOrDefault(playerId, 0);
        boolean flyingRide = currentPetGrade(playerId) == PetGrade.SS;
        boolean grounded = mob.isOnGround() || mob.isInWater();

        if (!nowJump) {
            if (state == 1) {
                rideAirJumpStates.put(playerId, 2);
            } else if (state == 3) {
                rideAirJumpStates.put(playerId, 4);
            } else if (flyingRide && state == 5) {
                rideAirJumpStates.put(playerId, 2);
            }
            return;
        }

        // 지상 펫의 첫 점프와 SS 펫의 첫 상승 입력은 추가 점프 횟수에 포함하지 않는다.
        if (grounded || (flyingRide && state == 0)) {
            if (state == 0 || state == 5) {
                rideAirJumpStates.put(playerId, 1);
            }
            return;
        }

        if (state == 2) {
            useRideAirJump(player, mob, st, jumpLv, 3, flyingRide);
            return;
        }

        if (state == 4 && jumpLv >= 5) {
            useRideAirJump(player, mob, st, jumpLv, 5, flyingRide);
        }
    }

    private void useRideAirJump(
            Player player,
            Mob mob,
            PlayerState st,
            int jumpLv,
            int nextState,
            boolean flyingRide) {
        if (plugin.getPartyQuestManager() != null
                && plugin.getPartyQuestManager().isRestrictedEscapeSkill(player)) {
            player.sendActionBar(Component.text(
                    "파티퀘스트 중에는 더블점프를 사용할 수 없습니다.",
                    NamedTextColor.RED));
            return;
        }

        ItemStack chestplate = player.getInventory().getChestplate();
        if (chestplate != null && chestplate.getType() == Material.ELYTRA)
            return;

        double mana = GachaSkillEffects.doubleJumpMana(jumpLv);
        if (st.getCurrentMana() < mana)
            return;

        UUID playerId = player.getUniqueId();
        PetSpeciesDef species = currentPetSpecies(playerId);
        if (species == null)
            return;

        if (flyingRide) {
            long now = System.currentTimeMillis();
            long last = lastSsRideAirJumpAt.getOrDefault(playerId, 0L);
            int maxUses = jumpLv >= 5 ? 2 : 1;
            int uses = ssRideAirJumpUsesInWindow.getOrDefault(playerId, 0);

            if (now - last >= SS_RIDE_AIR_JUMP_COOLDOWN_MS) {
                lastSsRideAirJumpAt.put(playerId, now);
                uses = 0;
            } else if (uses >= maxUses) {
                return;
            }

            ssRideAirJumpUsesInWindow.put(playerId, uses + 1);
        }

        int petLevel = getPetLevel(player, species);
        double rideSpeed = mountedPetVelocitySpeed(player, species, petLevel);
        double jumpRideSpeed = remapRideSpeedForAirJump(rideSpeed);
        if (flyingRide) {
            jumpRideSpeed *= SS_RIDE_SPEED_MULTIPLIER;
        }
        rideAirJumpStates.put(playerId, flyingRide ? 5 : nextState);
        st.setCurrentMana(st.getCurrentMana() - mana);
        plugin.getPlayerStateManager().sendStatusActionBarMpDelta(
                player,
                "§b§l-" + (int) Math.round(mana));
        plugin.getPlayerStateManager().triggerManaRegenBlockEffect(player);

        Vector direction = player.getEyeLocation().getDirection();
        if (direction.lengthSquared() < 0.0001) {
            direction = new Vector(0, 0, 1);
        } else {
            direction.normalize();
        }

        // 펫 등급/레벨별 실제 라이딩 속도와 더블점프 레벨 양쪽에 비례한다.
        double propulsion = jumpRideSpeed * (0.7 + (jumpLv * 0.08));
        Vector boost = direction.multiply(propulsion);
        mob.setVelocity(mob.getVelocity().add(boost));
        rideAirJumpVelocityCarryUntil.put(playerId, System.currentTimeMillis() + RIDE_AIR_JUMP_VELOCITY_CARRY_MS);

        mob.getWorld().playSound(mob.getLocation(), Sound.ENTITY_BREEZE_JUMP, 0.8f, 1.2f);
        mob.getWorld().spawnParticle(
                Particle.CLOUD,
                mob.getLocation().add(0, 0.1, 0),
                18,
                0.18,
                0.08,
                0.18,
                0.01);
    }

    private double remapRideSpeedForAirJump(double rideSpeed) {
        double clamped = Math.max(0.40, Math.min(1.40, rideSpeed));

        // 0.40~1.40을 0.40~1.00으로 선형 변환
        return 0.40 + ((clamped - 0.40) / (1.40 - 0.40)) * (1.00 - 0.40);
    }

    private void updateRideAirJumpGroundState(
            UUID playerId,
            boolean holdingJump,
            boolean grounded,
            double verticalVelocity,
            boolean flyingRide) {
        int state = rideAirJumpStates.getOrDefault(playerId, 0);

        if (grounded) {
            if (!holdingJump) {
                rideAirJumpStates.put(playerId, 0);
            } else if (state == 0 || state == 5) {
                rideAirJumpStates.put(playerId, 1);
            }
            return;
        }

        if (!flyingRide && state == 0 && !holdingJump && verticalVelocity < -0.08) {
            rideAirJumpStates.put(playerId, 2);
        }
    }

    private PetSpeciesDef currentPetSpecies(UUID playerId) {
        String petId = petManager.getSummonedPetId(playerId);
        return petId == null ? null : petManager.findSpeciesBySkinId(petId);
    }

    private boolean isRideAirJumpVelocityCarryActive(UUID playerId) {
        Long until = rideAirJumpVelocityCarryUntil.get(playerId);
        if (until == null)
            return false;

        if (System.currentTimeMillis() > until) {
            rideAirJumpVelocityCarryUntil.remove(playerId);
            return false;
        }

        return true;
    }

    private PetGrade currentPetGrade(UUID playerId) {
        PetSpeciesDef species = currentPetSpecies(playerId);
        return species == null ? null : species.grade();
    }

    public void forceDismountPet(Player player, boolean restoreSpeed) {
        if (player == null)
            return;

        UUID playerId = player.getUniqueId();
        UUID petEntityId = ridingPets.get(playerId);

        stopRideTask(playerId);

        Entity vehicle = player.getVehicle();
        if (vehicle != null && petManager.isSummonedPet(vehicle)) {
            allowedPetDismount.put(playerId, true);
            player.leaveVehicle();
        }

        ridingPets.remove(playerId);
        rideInputs.remove(playerId);
        lastRideJumpAt.remove(playerId);
        rideAirJumpStates.remove(playerId);
        lastSsRideAirJumpAt.remove(playerId);
        ssRideAirJumpUsesInWindow.remove(playerId);
        rideAirJumpVelocityCarryUntil.remove(playerId);
        allowedPetDismount.remove(playerId);

        if (!restoreSpeed || petEntityId == null)
            return;

        Entity pet = petManager.findEntityByUuid(petEntityId);
        if (!(pet instanceof Mob mob))
            return;

        restorePetAfterRide(playerId, mob);
    }

    public void clearRideState(UUID playerId) {
        if (playerId == null)
            return;

        stopRideTask(playerId);
        ridingPets.remove(playerId);
        allowedPetDismount.remove(playerId);
        rideInputs.remove(playerId);
        lastRideJumpAt.remove(playerId);
        rideAirJumpStates.remove(playerId);
        lastSsRideAirJumpAt.remove(playerId);
        ssRideAirJumpUsesInWindow.remove(playerId);
        rideAirJumpVelocityCarryUntil.remove(playerId);
    }

    private void restorePetAfterRide(UUID ownerId, Mob mob) {
        if (ownerId == null || mob == null)
            return;

        String petId = petManager.getSummonedPetId(ownerId);
        PetSpeciesDef petDef = petId == null ? null : petManager.findSpeciesBySkinId(petId);
        if (petDef == null)
            return;

        mob.setAI(true);
        mob.setGravity(petDef.grade() != PetGrade.SS);
        mob.setTarget(null);
        mob.getPathfinder().stopPathfinding();
        petManager.applySummonPetBaseSpeed(mob);
    }

    private double mountedPetVelocitySpeed(Player player, PetSpeciesDef species, int petLevel) {
        double baseRideSpeed = rideMaxHorizontalSpeed(species.grade(), petLevel);
        double ratio = playerMoveSpeedRatioForPetRide(player);

        return Math.min(baseRideSpeed * ratio, MAX_RIDE_SPEED);
    }

    private double playerMoveSpeedRatioForPetRide(Player player) {
        double rawRatio = playerMoveSpeedRatio(player);

        // 기본 100% 이하는 펫 속도 보너스 없음
        if (rawRatio <= 1.0) {
            return 1.0;
        }

        // 플레이어 추가 이동속도의 20%만 펫 탑승 속도에 반영
        // 예: 플레이어 120% => 1 + ((1.2 - 1) * 0.2) = 1.04
        return 1.0 + ((rawRatio - 1.0) * 0.2);
    }

    private double playerMoveSpeedRatio(Player player) {
        double moveSpeed = playerMoveSpeed(player);

        double ratio = moveSpeed / BASE_PLAYER_MOVE_SPEED;

        if (ratio < 0.0) {
            return 0.0;
        }

        return Math.min(ratio, MAX_PLAYER_SPEED_RATIO);
    }

    public double rideMaxHorizontalSpeed(PetGrade grade, int petLevel) {
        double min = switch (grade) {
            case C -> 0.4;
            case B -> 0.55;
            case A -> 0.70;
            case S -> 0.85;
            case SS -> 1.15;
        };

        double max = switch (grade) {
            case C -> 0.50;
            case B -> 0.65;
            case A -> 0.80;
            case S -> 0.95;
            case SS -> 1.40;
        };

        int lv = Math.max(1, Math.min(5, petLevel));

        // Lv.1 = 0.0, Lv.5 = 1.0
        double t = (lv - 1) / 4.0;

        return min + ((max - min) * t);
    }

    public double rideStepHeight(PetGrade grade) {
        return switch (grade) {
            case C -> 2.0;
            case B -> 3.0;
            case A -> 4.0;
            case S, SS -> 5.0;
        };
    }

    private double playerMoveSpeed(Player player) {
        if (player == null)
            return BASE_PLAYER_MOVE_SPEED;

        AttributeInstance attr = player.getAttribute(Attribute.MOVEMENT_SPEED);
        if (attr == null)
            return BASE_PLAYER_MOVE_SPEED;

        return attr.getValue();
    }

    private void setAttribute(Mob mob, Attribute attribute, double value) {
        if (mob == null || attribute == null)
            return;

        AttributeInstance attr = mob.getAttribute(attribute);
        if (attr != null) {
            attr.setBaseValue(value);
        }
    }

    record RideInputState(boolean forward, boolean backward, boolean left, boolean right, boolean jump,
            boolean sprint) {
        static RideInputState from(Input input) {
            if (input == null) {
                return empty();
            }

            return new RideInputState(
                    input.isForward(),
                    input.isBackward(),
                    input.isLeft(),
                    input.isRight(),
                    input.isJump(),
                    input.isSprint());
        }

        static RideInputState empty() {
            return new RideInputState(false, false, false, false, false, false);
        }

        boolean hasMoveInput() {
            return forward || backward || left || right || jump || sprint;
        }

        String shortText() {
            return "F" + bit(forward)
                    + " B" + bit(backward)
                    + " L" + bit(left)
                    + " R" + bit(right)
                    + " J" + bit(jump)
                    + " S" + bit(sprint);
        }

        private static String bit(boolean value) {
            return value ? "1" : "0";
        }
    }
}
