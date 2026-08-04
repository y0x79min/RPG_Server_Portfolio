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

public class VindicatorCrossbowVolleySkill implements MonsterSkill {

    private final Plugin plugin;

    private static final long COOLDOWN_TICKS = 8L * 20L; // 8초
    private static final long CAST_TICKS = 60L;          // 약 2초

    private static final long PREP_TICKS = 10L;           // 0.3초
    private static final long FIRE_DELAY_TICKS = 18L;    // 소환 후 0.5초 뒤 발사 시작

    private static final int SUMMON_COUNT = 4;
    private static final int SHOTS_PER_SUMMON = 5;
    private static final long SHOT_INTERVAL_TICKS = 4L;  // 0.2초 간격

    private static final double TRIGGER_RANGE = 12.0;
    private static final double FRONT_DISTANCE = 2.0;
    private static final double SIDE_SPACING = 1.0;

    private static final double ARROW_SPEED = 2.2;
    private static final double SUMMON_DESPAWN_DELAY = 8L; // 마지막 발사 후 잠깐 있다 제거

    private final Map<UUID, Boolean> prevAi = new HashMap<>();

    public VindicatorCrossbowVolleySkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "vindicator_crossbow_volley";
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

        Vector fixedForward = player.getLocation().toVector().subtract(vindicator.getLocation().toVector());
        fixedForward.setY(0);
        if (fixedForward.lengthSquared() < 0.0001) {
            fixedForward = vindicator.getLocation().getDirection().setY(0);
        }
        if (fixedForward.lengthSquared() < 0.0001) {
            fixedForward = new Vector(0, 0, 1);
        }
        fixedForward.normalize();

        Vector right = new Vector(-fixedForward.getZ(), 0, fixedForward.getX()).normalize();

        world.playSound(
                vindicator.getLocation(),
                Sound.ITEM_CROSSBOW_LOADING_START,
                SoundCategory.HOSTILE,
                1.0f,
                0.9f
        );
        world.playSound(
                vindicator.getLocation(),
                Sound.ENTITY_VINDICATOR_AMBIENT,
                SoundCategory.HOSTILE,
                0.9f,
                0.75f
        );

        Vector finalFixedForward = fixedForward;
        new BukkitRunnable() {
            long tick = 0;
            Pillager[] summons = null;
            boolean spawned = false;
            boolean shootersStarted = false;

            @Override
            public void run() {
                if (vindicator.isDead() || !vindicator.isValid()) {
                    restoreCaster(vindicator);
                    restoreWeapon(vindicator, oldMainHand);
                    removeSummons(summons);
                    cancel();
                    return;
                }

                if (!inst.isCasting()) {
                    restoreCaster(vindicator);
                    restoreWeapon(vindicator, oldMainHand);
                    removeSummons(summons);
                    cancel();
                    return;
                }

                vindicator.setVelocity(new Vector(0, 0, 0));

                LivingEntity currentTarget = vindicator.getTarget();
                if (currentTarget instanceof Player p && isValidTargetPlayer(vindicator, p)) {
                    faceTarget(vindicator, p.getLocation().clone().add(0, 1.0, 0));
                }

                if (tick < PREP_TICKS) {
                    spawnPrepEffect(vindicator, tick);

                    if (tick % 3L == 0L) {
                        world.playSound(
                                vindicator.getLocation(),
                                Sound.ITEM_CROSSBOW_LOADING_MIDDLE,
                                SoundCategory.HOSTILE,
                                0.7f,
                                0.95f
                        );
                    }
                }

                if (!spawned && tick >= PREP_TICKS) {
                    spawned = true;
                    summons = spawnCrossbowPillagers(world, vindicator, finalFixedForward, right);

                    world.playSound(
                            vindicator.getLocation(),
                            Sound.ENTITY_ILLUSIONER_CAST_SPELL,
                            SoundCategory.HOSTILE,
                            0.9f,
                            0.8f
                    );
                    world.playSound(
                            vindicator.getLocation(),
                            Sound.ENTITY_ENDERMAN_TELEPORT,
                            SoundCategory.HOSTILE,
                            0.6f,
                            1.3f
                    );
                }

                if (spawned && !shootersStarted && tick >= PREP_TICKS + FIRE_DELAY_TICKS) {
                    shootersStarted = true;
                    startVolley(inst, vindicator, summons, finalFixedForward);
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
        // 실제 동작은 onCastStart 내부 타이머에서 처리
    }

    @Override
    public void onCastEnd(MonsterInstance inst) {
        LivingEntity le = inst.getEntity();
        if (le instanceof Vindicator vindicator) {
            restoreCaster(vindicator);
        }
    }

    private Pillager[] spawnCrossbowPillagers(World world, Vindicator vindicator, Vector forward, Vector right) {
        Pillager[] result = new Pillager[SUMMON_COUNT];

        double[] offsets = new double[]{
                -SIDE_SPACING * 1.5,
                -SIDE_SPACING * 0.5,
                SIDE_SPACING * 0.5,
                SIDE_SPACING * 1.5
        };

        for (int i = 0; i < SUMMON_COUNT; i++) {
            Location base = vindicator.getLocation().clone()
                    .add(forward.clone().multiply(FRONT_DISTANCE))
                    .add(right.clone().multiply(offsets[i]));
            base.setY(vindicator.getLocation().getY());

            Location spawnLoc = findSafeSpawn(world, base);
            if (spawnLoc == null) {
                spawnLoc = base.clone().add(0, 0.1, 0);
            }

            Pillager pillager = world.spawn(spawnLoc, Pillager.class, p -> {
                FieldBossSummonUtil.mark(plugin, p);
                p.setPersistent(false);
                p.setRemoveWhenFarAway(true);
                p.setSilent(true);
                p.setAI(false);
                p.setCanPickupItems(false);
                if (p.getEquipment() != null) {
                    p.getEquipment().setItemInMainHand(new ItemStack(Material.CROSSBOW));
                }
            });

            faceDirection(pillager, forward);

            spawnSummonEffect(world, pillager.getLocation());
            result[i] = pillager;
        }

        return result;
    }

    private void startVolley(MonsterInstance inst, Vindicator vindicator, Pillager[] summons, Vector fixedForward) {
        if (summons == null) return;

        for (Pillager pillager : summons) {
            if (pillager == null || !pillager.isValid() || pillager.isDead()) continue;
            startSingleShooter(inst, vindicator, pillager, fixedForward);
        }

        long totalShotDuration = (SHOTS_PER_SUMMON - 1) * SHOT_INTERVAL_TICKS;
        long removeAt = (long) (totalShotDuration + SUMMON_DESPAWN_DELAY);

        Bukkit.getScheduler().runTaskLater(plugin, () -> removeSummons(summons), removeAt);
    }

    private void startSingleShooter(MonsterInstance inst, Vindicator vindicator, Pillager shooter, Vector fixedForward) {
        final double arrowDamage = inst.getStats().getAttack();

        shooter.getWorld().playSound(
                shooter.getLocation(),
                Sound.ITEM_CROSSBOW_LOADING_END,
                SoundCategory.HOSTILE,
                0.8f,
                1.0f
        );

        new BukkitRunnable() {
            int fired = 0;

            @Override
            public void run() {
                if (!shooter.isValid() || shooter.isDead() || !vindicator.isValid() || vindicator.isDead()) {
                    if (shooter.isValid()) shooter.remove();
                    cancel();
                    return;
                }

                faceDirection(shooter, fixedForward);
                shootArrow(shooter, fixedForward, arrowDamage);

                fired++;
                if (fired >= SHOTS_PER_SUMMON) {
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 0L, SHOT_INTERVAL_TICKS);
    }

    private void shootArrow(Pillager shooter, Vector dir, double damage) {
        World world = shooter.getWorld();
        Location eye = shooter.getEyeLocation();
        Vector shootDir = dir.clone().normalize();

        Arrow arrow = world.spawnArrow(
                eye.clone().add(shootDir.clone().multiply(0.6)),
                shootDir,
                (float) ARROW_SPEED,
                0.0f
        );

        arrow.setShooter(shooter);
        arrow.setCritical(false);
        arrow.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
        arrow.setDamage(damage);

        world.playSound(
                shooter.getLocation(),
                Sound.ITEM_CROSSBOW_SHOOT,
                SoundCategory.HOSTILE,
                0.9f,
                1.0f
        );

        Location muzzle = eye.clone().add(shootDir.clone().multiply(0.9));
        world.spawnParticle(Particle.SMOKE, muzzle, 5, 0.05, 0.05, 0.05, 0.02);
        world.spawnParticle(
                Particle.DUST,
                muzzle,
                6,
                0.08, 0.08, 0.08,
                0.0,
                new Particle.DustOptions(Color.fromRGB(180, 180, 180), 1.0f)
        );
    }

    private void spawnPrepEffect(Vindicator vindicator, long tick) {
        World world = vindicator.getWorld();
        Location center = vindicator.getLocation().clone().add(0, 1.0, 0);

        Vector forward = vindicator.getLocation().getDirection().setY(0).normalize();
        if (forward.lengthSquared() < 0.0001) forward = new Vector(0, 0, 1);
        Vector right = new Vector(-forward.getZ(), 0, forward.getX()).normalize();

        for (int i = 0; i < 8; i++) {
            double angle = (tick * 0.6) + (Math.PI * 2 * i / 8.0);
            double radius = 0.8 + 0.12 * Math.sin((tick + i) * 0.4);

            double x = Math.cos(angle) * radius;
            double z = Math.sin(angle) * radius;
            double y = 0.15 + (0.18 * Math.sin((tick + i * 2) * 0.22));

            Location p = center.clone().add(x, y, z);
            world.spawnParticle(Particle.SMOKE, p, 1, 0.03, 0.03, 0.03, 0.0);
            world.spawnParticle(Particle.ENCHANT, p, 1, 0.02, 0.02, 0.02, 0.0);
        }

        Location front = center.clone().add(forward.clone().multiply(1.2));
        for (int i = -1; i <= 1; i++) {
            Location p = front.clone().add(right.clone().multiply(i * 0.45));
            world.spawnParticle(
                    Particle.DUST,
                    p,
                    2,
                    0.04, 0.04, 0.04,
                    0.0,
                    new Particle.DustOptions(Color.fromRGB(120, 120, 120), 1.2f)
            );
        }
    }

    private void spawnSummonEffect(World world, Location loc) {
        Location center = loc.clone().add(0, 1.0, 0);

        world.spawnParticle(Particle.SMOKE, center, 18, 0.35, 0.45, 0.35, 0.03);
        world.spawnParticle(Particle.ENCHANT, center, 10, 0.25, 0.35, 0.25, 0.01);
        world.playSound(
                loc,
                Sound.ENTITY_PILLAGER_AMBIENT,
                SoundCategory.HOSTILE,
                0.7f,
                0.9f
        );
    }

    private Location findSafeSpawn(World world, Location base) {
        int x = base.getBlockX();
        int z = base.getBlockZ();
        int startY = base.getBlockY();

        int minY = Math.max(world.getMinHeight() + 1, startY - 4);
        int maxY = Math.min(world.getMaxHeight() - 2, startY + 4);

        for (int y = maxY; y >= minY; y--) {
            Material ground = world.getBlockAt(x, y - 1, z).getType();
            Material body = world.getBlockAt(x, y, z).getType();
            Material head = world.getBlockAt(x, y + 1, z).getType();

            if (ground.isSolid() && body.isAir() && head.isAir()) {
                return new Location(world, x + 0.5, y, z + 0.5);
            }
        }

        return null;
    }

    private void removeSummons(Pillager[] summons) {
        if (summons == null) return;
        for (Pillager p : summons) {
            if (p != null && p.isValid() && !p.isDead()) {
                p.remove();
            }
        }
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

    private void faceDirection(LivingEntity caster, Vector dir) {
        Vector flat = dir.clone().setY(0);
        if (flat.lengthSquared() < 0.0001) return;

        Location loc = caster.getLocation();
        loc.setYaw(yawFromDirection(flat.normalize()));
        caster.teleport(loc);
    }

    private float yawFromDirection(Vector dir) {
        return (float) Math.toDegrees(Math.atan2(-dir.getX(), dir.getZ()));
    }
}
