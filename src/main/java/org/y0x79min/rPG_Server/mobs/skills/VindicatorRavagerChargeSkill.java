package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class VindicatorRavagerChargeSkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 8L * 20L; // 8초
    private static final long CAST_TICKS = 2L * 20L;     // 2초
    private static final long PREP_TICKS = 1L * 16L;     // 1초 손들기
    private static final double TRIGGER_RANGE = 10.0;

    private static final double CHARGE_DISTANCE = 15.0;  // 15칸 돌진 후 사라짐
    private static final double CHARGE_SPEED = 0.9;      // 틱당 이동거리
    private static final double HIT_RADIUS_XZ = 1.4;
    private static final double HIT_RADIUS_Y = 1.6;

    private final Map<UUID, Boolean> prevAi = new HashMap<>();

    public VindicatorRavagerChargeSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "vindicator_ravager_charge";
    }

    @Override
    public long getCooldownTicks() {
        return COOLDOWN_TICKS;
    }

    @Override
    public long getCastTicks() {
        return CAST_TICKS;
    }

    @Override
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        if( ThreadLocalRandom.current().nextDouble() > 0.10 ) return false;
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Vindicator vindicator)) return false;
        if (vindicator.isDead() || !vindicator.isValid()) return false;

        LivingEntity target = vindicator.getTarget();
        if (!(target instanceof Player player)) return false;
        if (!isValidTargetPlayer(vindicator, player)) return false;

        return vindicator.getLocation().distanceSquared(player.getLocation()) <= TRIGGER_RANGE * TRIGGER_RANGE;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (!(le instanceof Vindicator vindicator)) return;
        if (vindicator.isDead() || !vindicator.isValid()) return;

        LivingEntity target = vindicator.getTarget();
        if (!(target instanceof Player player)) return;
        if (!isValidTargetPlayer(vindicator, player)) return;

        lockCaster(vindicator);

        World world = vindicator.getWorld();
        ItemStack oldMainHand = vindicator.getEquipment() != null ? vindicator.getEquipment().getItemInMainHand() : null;
        if (vindicator.getEquipment() != null) {
            vindicator.getEquipment().setItemInMainHand(new ItemStack(Material.IRON_AXE));
        }

        Vector toTarget = player.getLocation().toVector().subtract(vindicator.getLocation().toVector());
        toTarget.setY(0);
        if (toTarget.lengthSquared() < 0.0001) {
            toTarget = vindicator.getLocation().getDirection().setY(0);
        }
        Vector forward = toTarget.normalize();
        Vector right = new Vector(-forward.getZ(), 0, forward.getX()).normalize();

        Location spawnLoc = vindicator.getLocation().clone()
                .add(forward.clone().multiply(-1.8))
                .add(right.clone().multiply((Math.random() < 0.5 ? -1 : 1) * 1.4));
        spawnLoc.setY(vindicator.getLocation().getY());

        // 스폰 순간의 플레이어 위치 고정
        Location fixedTargetLoc = player.getLocation().clone();

        Ravager ravager = world.spawn(spawnLoc, Ravager.class, r -> {
            FieldBossSummonUtil.mark(plugin, r);
            r.setPersistent(false);
            r.setRemoveWhenFarAway(true);
            r.setInvulnerable(true);
            r.setAI(false);
            r.setSilent(false);
        });

        faceTarget(ravager, fixedTargetLoc.clone().add(0, 0.5, 0));

        world.playSound(
                vindicator.getLocation(),
                Sound.ENTITY_RAVAGER_ROAR,
                SoundCategory.HOSTILE,
                1.0f,
                0.65f
        );
        world.playSound(
                vindicator.getLocation(),
                Sound.ITEM_GOAT_HORN_SOUND_0,
                SoundCategory.HOSTILE,
                0.9f,
                0.8f
        );

        world.playSound(
                spawnLoc,
                Sound.ENTITY_RAVAGER_AMBIENT,
                SoundCategory.HOSTILE,
                1.1f,
                0.8f
        );
        world.playSound(
                spawnLoc,
                Sound.ENTITY_ENDERMAN_TELEPORT,
                SoundCategory.HOSTILE,
                0.7f,
                0.65f
        );

        spawnSpawnBurst(spawnLoc);

        new BukkitRunnable() {
            long tick = 0;
            boolean chargeStarted = false;

            @Override
            public void run() {
                if (vindicator.isDead() || !vindicator.isValid()) {
                    restoreCaster(vindicator);
                    restoreWeapon(vindicator, oldMainHand);
                    if (ravager.isValid()) ravager.remove();
                    cancel();
                    return;
                }

                if (!inst.isCasting()) {
                    restoreCaster(vindicator);
                    restoreWeapon(vindicator, oldMainHand);
                    if (ravager.isValid()) ravager.remove();
                    cancel();
                    return;
                }

                if (tick < PREP_TICKS) {
                    vindicator.setVelocity(new Vector(0, 0, 0));

                    LivingEntity currentTarget = vindicator.getTarget();
                    if (currentTarget instanceof Player currentPlayer && isValidTargetPlayer(vindicator, currentPlayer)) {
                        faceTarget(vindicator, currentPlayer.getLocation().clone().add(0, 1.0, 0));
                    }

                    spawnSummonPrepParticles(vindicator, tick);

                    if (ravager.isValid()) {
                        ravager.setVelocity(new Vector(0, 0, 0));
                        faceTarget(ravager, fixedTargetLoc.clone().add(0, 0.5, 0));
                        spawnIdleHeatEffect(world, ravager);
                    }

                    if (tick % 10L == 0L) {
                        world.playSound(
                                vindicator.getLocation(),
                                Sound.ENTITY_RAVAGER_AMBIENT,
                                SoundCategory.HOSTILE,
                                0.8f,
                                0.75f
                        );
                    }
                }

                // 1초 뒤 돌진 시작
                if (!chargeStarted && tick >= PREP_TICKS) {
                    chargeStarted = true;

                    restoreCaster(vindicator);
                    restoreWeapon(vindicator, oldMainHand);

                    startFixedCharge(inst, vindicator, ravager, fixedTargetLoc);
                }

                if (tick >= CAST_TICKS - 1) {
                    restoreCaster(vindicator);
                    restoreWeapon(vindicator, oldMainHand);
                    cancel();
                    return;
                }

                tick++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    @Override
    public void cast(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (caster == null || !caster.isValid()) return;

        caster.getWorld().playSound(
                caster.getLocation(),
                Sound.ENTITY_VINDICATOR_AMBIENT,
                SoundCategory.HOSTILE,
                0.9f,
                0.8f
        );
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof Vindicator vindicator) {
            restoreCaster(vindicator);
        }
    }

    private void startFixedCharge(MonsterInstance inst, Vindicator vindicator, Ravager ravager, Location fixedTargetLoc) {
        if (!ravager.isValid() || ravager.isDead()) return;

        World world = ravager.getWorld();

        Vector fixedDir = fixedTargetLoc.toVector().subtract(ravager.getLocation().toVector());
        fixedDir.setY(0);
        if (fixedDir.lengthSquared() < 0.0001) {
            fixedDir = ravager.getLocation().getDirection().setY(0);
        }
        fixedDir.normalize();

        faceTarget(ravager, fixedTargetLoc.clone().add(0, 0.5, 0));

        world.playSound(
                ravager.getLocation(),
                Sound.ENTITY_RAVAGER_ROAR,
                SoundCategory.HOSTILE,
                1.3f,
                0.8f
        );
        world.playSound(
                ravager.getLocation(),
                Sound.ENTITY_GENERIC_EXPLODE,
                SoundCategory.HOSTILE,
                0.7f,
                1.4f
        );

        final double damage = inst.getStats().getAttack() * 5.0;

        Vector finalFixedDir = fixedDir;
        new BukkitRunnable() {
            double traveled = 0.0;
            boolean hitDone = false;

            @Override
            public void run() {
                if (!ravager.isValid() || ravager.isDead() || vindicator.isDead() || !vindicator.isValid()) {
                    if (ravager.isValid()) ravager.remove();
                    cancel();
                    return;
                }

                Location current = ravager.getLocation().clone();
                Location next = current.clone().add(finalFixedDir.clone().multiply(CHARGE_SPEED));
                float yaw = yawFromDirection(finalFixedDir);

                next.setYaw(yaw);
                ravager.teleport(next);

                spawnChargeHeatEffect(world, ravager, finalFixedDir);
                spawnChargeDust(world, ravager);

                if (((int) (traveled * 10)) % 9 == 0) {
                    world.playSound(
                            ravager.getLocation(),
                            Sound.ENTITY_RAVAGER_STEP,
                            SoundCategory.HOSTILE,
                            0.9f,
                            0.9f
                    );
                }

                if (!hitDone) {
                    for (Entity e : world.getNearbyEntities(
                            ravager.getLocation(),
                            HIT_RADIUS_XZ, HIT_RADIUS_Y, HIT_RADIUS_XZ,
                            ent -> ent instanceof Player
                    )) {
                        Player hit = (Player) e;
                        if (!isValidTargetPlayer(vindicator, hit)) continue;

                        hitDone = true;
                        applyChargeHit(inst, vindicator, hit, damage, finalFixedDir);
                        break;
                    }
                }

                traveled += CHARGE_SPEED;
                if (traveled >= CHARGE_DISTANCE) {
                    world.spawnParticle(
                            Particle.SMOKE,
                            ravager.getLocation().clone().add(0, 1.0, 0),
                            20,
                            0.5, 0.4, 0.5,
                            0.02
                    );
                    world.playSound(
                            ravager.getLocation(),
                            Sound.ENTITY_RAVAGER_DEATH,
                            SoundCategory.HOSTILE,
                            0.8f,
                            1.3f
                    );
                    ravager.remove();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void applyChargeHit(MonsterInstance inst, Vindicator caster, Player hit, double damage, Vector dir) {
        World world = hit.getWorld();
        Location burst = hit.getLocation().clone().add(0, 1.0, 0);

        world.spawnParticle(
                Particle.EXPLOSION,
                burst,
                2,
                0.2, 0.2, 0.2,
                0.0
        );
        world.spawnParticle(
                Particle.DUST,
                burst,
                18,
                0.4, 0.35, 0.4,
                0.0,
                new Particle.DustOptions(Color.fromRGB(255, 70, 70), 1.5f)
        );
        world.spawnParticle(
                Particle.SMOKE,
                burst,
                18,
                0.35, 0.3, 0.35,
                0.04
        );

        world.playSound(
                burst,
                Sound.ENTITY_PLAYER_ATTACK_KNOCKBACK,
                SoundCategory.HOSTILE,
                1.0f,
                0.8f
        );
        world.playSound(
                burst,
                Sound.ENTITY_GENERIC_EXPLODE,
                SoundCategory.HOSTILE,
                0.9f,
                1.15f
        );

        damagePlayer(inst, hit, damage);

        Vector launch = dir.clone().normalize().multiply(1.8);
        launch.setY(1.0);
        hit.setVelocity(launch);
    }

    private void spawnSummonPrepParticles(Vindicator vindicator, long tick) {
        World world = vindicator.getWorld();
        Location center = vindicator.getLocation().clone().add(0, 1.1, 0);

        Vector facing = vindicator.getLocation().getDirection().setY(0).normalize();
        if (facing.lengthSquared() < 0.0001) facing = new Vector(0, 0, 1);
        Vector right = new Vector(-facing.getZ(), 0, facing.getX()).normalize();

        Location axePos = center.clone()
                .add(facing.clone().multiply(0.35))
                .add(right.clone().multiply(0.28))
                .add(0, 0.2, 0);

        for (int i = 0; i < 8; i++) {
            double angle = tick * 0.42 + (Math.PI * 2 * i / 8.0);
            double radius = 0.9 + 0.15 * Math.sin((tick + i) * 0.35);

            double x = Math.cos(angle) * radius;
            double z = Math.sin(angle) * radius;
            double y = 0.1 + (0.25 * Math.sin((tick + i * 2) * 0.22));

            Location p = center.clone().add(x, y, z);
            world.spawnParticle(Particle.SMOKE, p, 1, 0.03, 0.03, 0.03, 0.0);
            world.spawnParticle(
                    Particle.DUST,
                    p,
                    1,
                    0, 0, 0, 0.0,
                    new Particle.DustOptions(Color.fromRGB(180, 40, 40), 1.1f)
            );
        }

        world.spawnParticle(
                Particle.DUST,
                axePos,
                6,
                0.08, 0.08, 0.08,
                0.0,
                new Particle.DustOptions(Color.fromRGB(255, 90, 60), 1.4f)
        );
        world.spawnParticle(
                Particle.FLAME,
                axePos,
                4,
                0.06, 0.06, 0.06,
                0.01
        );
    }

    private void spawnSpawnBurst(Location loc) {
        World world = loc.getWorld();
        if (world == null) return;

        world.spawnParticle(
                Particle.DUST,
                loc.clone().add(0, 1.0, 0),
                28,
                0.55, 0.5, 0.55,
                0.0,
                new Particle.DustOptions(Color.fromRGB(180, 35, 35), 1.6f)
        );
        world.spawnParticle(
                Particle.SMOKE,
                loc.clone().add(0, 1.0, 0),
                24,
                0.55, 0.45, 0.55,
                0.03
        );
    }

    private void spawnIdleHeatEffect(World world, Ravager ravager) {
        Location base = ravager.getLocation().clone().add(0, 1.5, 0);
        Vector forward = ravager.getLocation().getDirection().setY(0).normalize();
        if (forward.lengthSquared() < 0.0001) forward = new Vector(0, 0, 1);
        Vector right = new Vector(-forward.getZ(), 0, forward.getX()).normalize();

        Location front = base.clone().add(forward.clone().multiply(1.0));

        for (int i = 0; i < 3; i++) {
            double side = (i - 1) * 0.28;
            Location p = front.clone().add(right.clone().multiply(side));

            world.spawnParticle(
                    Particle.DUST,
                    p,
                    1,
                    0.03, 0.03, 0.03,
                    0.0,
                    new Particle.DustOptions(Color.fromRGB(255, 80, 60), 1.2f)
            );
            world.spawnParticle(
                    Particle.FLAME,
                    p,
                    1,
                    0.02, 0.02, 0.02,
                    0.005
            );
        }
    }

    private void spawnChargeHeatEffect(World world, Ravager ravager, Vector dir) {
        Location base = ravager.getLocation().clone().add(0, 1.5, 0);
        Vector forward = dir.clone().normalize();
        Vector right = new Vector(-forward.getZ(), 0, forward.getX()).normalize();

        Location front = base.clone().add(forward.clone().multiply(1.0));

        for (int i = 0; i < 3; i++) {
            double side = (i - 1) * 0.28;
            Location p = front.clone().add(right.clone().multiply(side));

            world.spawnParticle(
                    Particle.DUST,
                    p,
                    2,
                    0.05, 0.05, 0.05,
                    0.0,
                    new Particle.DustOptions(Color.fromRGB(255, 60, 60), 1.3f)
            );
            world.spawnParticle(
                    Particle.FLAME,
                    p,
                    1,
                    0.03, 0.03, 0.03,
                    0.01
            );
        }
    }

    private void spawnChargeDust(World world, Ravager ravager) {
        Location l = ravager.getLocation().clone().add(0, 0.2, 0);

        world.spawnParticle(
                Particle.SMOKE,
                l,
                3,
                0.35, 0.05, 0.35,
                0.01
        );
        world.spawnParticle(
                Particle.BLOCK,
                l,
                4,
                0.3, 0.05, 0.3,
                0.0,
                Material.DIRT.createBlockData()
        );
    }

    private boolean isValidTargetPlayer(Vindicator vindicator, Player player) {
        if (player == null) return false;
        if (!player.isOnline() || player.isDead()) return false;
        if (player.getGameMode() == GameMode.SPECTATOR) return false;
        return player.getWorld().equals(vindicator.getWorld());
    }

    private void lockCaster(Vindicator vindicator) {
        if (vindicator instanceof Mob mob) {
            prevAi.put(vindicator.getUniqueId(), mob.hasAI());
            mob.setAI(false);
        }
        vindicator.setVelocity(new Vector(0, 0, 0));
    }

    private void restoreCaster(Vindicator vindicator) {
        if (!(vindicator instanceof Mob mob)) return;

        Boolean old = prevAi.remove(vindicator.getUniqueId());
        if (old != null) mob.setAI(old);
        else mob.setAI(true);
    }

    private void restoreWeapon(Vindicator vindicator, ItemStack oldMainHand) {
        if (vindicator.getEquipment() == null) return;
        vindicator.getEquipment().setItemInMainHand(oldMainHand);
    }

    private void faceTarget(LivingEntity caster, Location target) {
        Location loc = caster.getLocation();
        Vector dir = target.toVector().subtract(loc.toVector());
        dir.setY(0);
        if (dir.lengthSquared() < 0.0001) return;

        loc.setYaw(yawFromDirection(dir.normalize()));
        caster.teleport(loc);
    }

    private float yawFromDirection(Vector dir) {
        return (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ()));
    }
}
