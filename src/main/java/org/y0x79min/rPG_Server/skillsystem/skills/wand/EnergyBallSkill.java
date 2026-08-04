package org.y0x79min.rPG_Server.skillsystem.skills.wand;

import org.bukkit.Color;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

public class EnergyBallSkill implements ActiveSkill {

    private static final double BASE_COOLDOWN = 1.0;
    private static final double MIN_COOLDOWN = 0.1;

    private static final double BASE_PROJECTILE_SPEED = 0.45;
    private static final double MAX_PROJECTILE_SPEED_MULTIPLIER = 2.0;

    private static final double FIRE_ENCHANT_EXTRA_MANA_COST = 10.0;
    private static final double FIRE_ENCHANT_PROJECTILE_SPEED_MULTIPLIER = 1.5;
    private static final int BLOCK_COLLISION_CHECK_INTERVAL_TICKS = 3;
    private static final Color MANA_PROJECTILE_COLOR = Color.fromRGB(186, 120, 255);
    private static final Color MANA_HIT_COLOR = Color.fromRGB(220, 170, 255);

    @Override
    public String id() {
        return "normal.energy_ball";
    }

    @Override
    public String displayName() {
        return "마나탄";
    }

    @Override
    public String description(int level) {
        int next = level + 1;
        return "§7전방 §f§l15블럭§7까지 마나탄을 발사해 적 §f§l1마리§7에게 §f§l" + (int) Math.round(damagePercent(level)) + "%§7의 피해를 주며 공격속도에 따라 탄속이 증가합니다."
                + "\n§e쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(level)) + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(level))
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7쿨타임: §f§l" + String.format(java.util.Locale.US, "%.1f", cooldownSeconds(next)) + "초"
                + "\n§7MP소비: §f§l" + (int) Math.round(manaCost(next));
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.WAND;
    }

    @Override
    public int requiredPlayerLevel() {
        return 5;
    }

    @Override
    public double cooldownSeconds(int level) {
        int safeLevel = Math.max(1, level);
        double cooldown = BASE_COOLDOWN - (0.02 * (safeLevel - 1));
        return Math.max(MIN_COOLDOWN, Math.min(BASE_COOLDOWN, cooldown));
    }

    @Override
    public double manaCost(int level) {
        int safeLevel = Math.max(1, level);
        double cost = 6.0 - ((safeLevel - 1) / 3);
        return Math.max(1.0, cost);
    }

    @Override
    public int castDelayTicks(int level) {
        return 2;
    }

    @Override
    public int recoveryTicks(int level) {
        return 2;
    }

    @Override
    public boolean canCancelRecovery() {
        return false;
    }

    @Override
    public double damagePercent(int level) {
        return 110.0 + Math.max(0, level - 1);
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        Location eye = player.getEyeLocation().clone();
        Vector direction = eye.getDirection().normalize();

        Vector right = new Vector(-direction.getZ(), 0, direction.getX());
        if (right.lengthSquared() < 0.0001) {
            right = new Vector(1, 0, 0);
        } else {
            right.normalize();
        }

        Vector up = new Vector(0, 1, 0);

        Location start = eye.clone()
                .add(direction.clone().multiply(0.6))
                .add(right.clone().multiply(0.28))
                .add(up.clone().multiply(0.12));

        World world = player.getWorld();
        String castKey = manager.nextCastKey(player);
        SkillSystemManager.SkillDamageSnapshot damageSnapshot = manager.createSkillDamageSnapshot(player);

        int fireEnchantLevel = manager.getEnabledFireEnchantLevel(player);
        int frostEnchantLevel = manager.getEnabledFrostEnchantLevel(player);

        // 화염부여 ON이어도 아래면 false:
        // 1. 화염부여 스킬 쿨타임 3초 중
        // 2. 일반 마나탄 MP를 뺀 뒤 추가 MP 10이 부족함
        // false면 그냥 일반 마나탄으로 나감.
        boolean fireEnchant = fireEnchantLevel > 0
                && manager.tryReserveFireEnchantProc(player, FIRE_ENCHANT_EXTRA_MANA_COST);
        boolean frostEnchant = frostEnchantLevel > 0
                && manager.tryReserveFrostEnchantProc(player, FrostEnchantSkill.EXTRA_MANA_COST);

        Particle.DustOptions projectileDust = fireEnchant
                ? new Particle.DustOptions(Color.fromRGB(255, 70, 20), 1.25f)
                : frostEnchant
                        ? new Particle.DustOptions(Color.fromRGB(120, 225, 255), 1.25f)
                : new Particle.DustOptions(MANA_PROJECTILE_COLOR, 1.2f);

        Particle.DustOptions hitDust = fireEnchant
                ? new Particle.DustOptions(Color.fromRGB(255, 70, 20), 1.35f)
                : frostEnchant
                        ? new Particle.DustOptions(Color.fromRGB(50, 155, 255), 1.35f)
                : new Particle.DustOptions(MANA_HIT_COLOR, 1.3f);

        double projectileSpeed = BASE_PROJECTILE_SPEED
                * getProjectileSpeedMultiplier(state)
                * (fireEnchant ? FIRE_ENCHANT_PROJECTILE_SPEED_MULTIPLIER : 1.0);

        world.playSound(
                player.getLocation(),
                Sound.ENTITY_BREEZE_SHOOT,
                0.9f,
                fireEnchant ? 0.85f : 1.4f
        );

        new BukkitRunnable() {
            double traveled = 0.0;
            boolean hit = false;
            Location lastLoc = start.clone();
            Location lastBlockCheckLoc = start.clone();
            int tick = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead() || hit) {
                    cancel();
                    return;
                }

                traveled += projectileSpeed;
                tick++;

                if (traveled > 15.0) {
                    if (fireEnchant) {
                        manager.triggerFireEnchantExplosion(
                                player,
                                lastLoc,
                                null,
                                fireEnchantLevel,
                                castKey,
                                damageSnapshot
                        );
                    }
                    if (frostEnchant) {
                        manager.triggerFrostEnchantExplosion(
                                player,
                                lastLoc,
                                frostEnchantLevel,
                                castKey,
                                damageSnapshot
                        );
                    }

                    cancel();
                    return;
                }

                Location p = start.clone().add(direction.clone().multiply(traveled));
                lastLoc = p.clone();

                if (tick % BLOCK_COLLISION_CHECK_INTERVAL_TICKS == 0) {
                    Location blockImpact = findBlockImpact(lastBlockCheckLoc, p);
                    lastBlockCheckLoc = p.clone();
                    if (blockImpact != null) {
                        triggerBlockImpact(
                                manager,
                                player,
                                blockImpact,
                                fireEnchant,
                                fireEnchantLevel,
                                frostEnchant,
                                frostEnchantLevel,
                                castKey,
                                damageSnapshot
                        );
                        hit = true;
                        cancel();
                        return;
                    }
                }

                world.spawnParticle(
                        Particle.DUST,
                        p,
                        4,
                        0.12, 0.12, 0.12,
                        0.0,
                        projectileDust
                );

                if (fireEnchant) {
                    world.spawnParticle(
                            Particle.FLAME,
                            p,
                            2,
                            0.05, 0.05, 0.05,
                            0.01
                    );
                } else if (frostEnchant) {
                    world.spawnParticle(
                            Particle.SNOWFLAKE,
                            p,
                            2,
                            0.05, 0.05, 0.05,
                            0.01
                    );
                } else {
                    world.spawnParticle(
                            Particle.ENCHANT,
                            p,
                            2,
                            0.05, 0.05, 0.05,
                            0.01
                    );
                }

                if (frostEnchant) {
                    spawnFrostScrew(world, p, direction, traveled, (int) Math.round(traveled / projectileSpeed),
                            fireEnchant);
                }

                for (LivingEntity le : manager.findSkillTargets(player, p, 1.04)) {
                    manager.applySkillDamage(player, le, damagePercent(level), castKey, id(), damageSnapshot);
                    if (manager.tryConsumeAttackProcKey(castKey, "gacha.s.sword_master", le)) {
                        manager.tryTriggerSwordMasterBasicAttack(
                                player,
                                1.0,
                                direction,
                                le.getLocation().add(0.0, le.getHeight() * 0.5, 0.0));
                    }

                    if (fireEnchant && manager.tryConsumeAttackProcKey(
                            castKey, SkillSystemManager.FIRE_ENCHANT_ID + ".burn", le)) {
                        manager.tryApplyFireEnchantBurn(player, le, fireEnchantLevel, damageSnapshot);
                    }

                    le.getWorld().playSound(
                            le.getLocation(),
                            fireEnchant ? Sound.ITEM_FIRECHARGE_USE : Sound.ENTITY_PLAYER_ATTACK_CRIT,
                            0.8f,
                            fireEnchant ? 1.25f : 1.6f
                    );

                    le.getWorld().spawnParticle(
                            Particle.DUST,
                            le.getLocation().add(0, 1.0, 0),
                            15,
                            0.2, 0.2, 0.2,
                            0.0,
                            hitDust
                    );

                    if (fireEnchant) {
                        manager.triggerFireEnchantExplosion(
                                player,
                                le.getLocation().add(0.0, le.getHeight() * 0.5, 0.0),
                                le,
                                fireEnchantLevel,
                                castKey,
                                damageSnapshot
                        );
                    }
                    if (frostEnchant) {
                        manager.triggerFrostEnchantExplosion(
                                player,
                                le.getLocation().add(0.0, le.getHeight() * 0.5, 0.0),
                                le,
                                frostEnchantLevel,
                                castKey,
                                damageSnapshot
                        );
                    }

                    hit = true;
                    cancel();
                    return;
                }
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);

        return true;
    }

    private Location findBlockImpact(Location from, Location to) {
        if (from == null || to == null || from.getWorld() == null || to.getWorld() == null)
            return null;
        if (!from.getWorld().equals(to.getWorld()))
            return null;

        World world = from.getWorld();
        Vector delta = to.toVector().subtract(from.toVector());
        double distance = delta.length();
        if (distance <= 0.0001) {
            return isBlockingManaBlock(to.getBlock()) ? to.clone() : null;
        }

        RayTraceResult result = world.rayTraceBlocks(
                from,
                delta.clone().normalize(),
                distance + 0.08,
                FluidCollisionMode.NEVER,
                true
        );
        if (result != null && result.getHitBlock() != null && isBlockingManaBlock(result.getHitBlock())) {
            return result.getHitPosition().toLocation(world);
        }

        return isBlockingManaBlock(to.getBlock()) ? to.clone() : null;
    }

    private boolean isBlockingManaBlock(Block block) {
        return block != null && block.getType().isSolid();
    }

    private void triggerBlockImpact(SkillSystemManager manager, Player player, Location impact,
            boolean fireEnchant, int fireEnchantLevel, boolean frostEnchant, int frostEnchantLevel, String castKey,
            SkillSystemManager.SkillDamageSnapshot damageSnapshot) {
        if (fireEnchant) {
            manager.triggerFireEnchantExplosion(
                    player,
                    impact,
                    null,
                    fireEnchantLevel,
                    castKey,
                    damageSnapshot
            );
        }
        if (frostEnchant) {
            manager.triggerFrostEnchantExplosion(
                    player,
                    impact,
                    frostEnchantLevel,
                    castKey,
                    damageSnapshot
            );
        }
    }

    private void spawnFrostScrew(World world, Location center, Vector direction, double traveled, int tick,
            boolean fireEnchant) {
        Vector forward = direction.clone();
        if (forward.lengthSquared() < 0.0001) {
            forward = new Vector(0.0, 0.0, 1.0);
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

        Particle.DustOptions frostDust = new Particle.DustOptions(
                fireEnchant ? Color.fromRGB(120, 235, 255) : Color.fromRGB(55, 170, 255),
                fireEnchant ? 0.85f : 1.0f);
        double baseAngle = traveled * 4.7 + tick * 0.42;
        double radius = fireEnchant ? 0.38 : 0.32;
        for (int i = 0; i < 2; i++) {
            double angle = baseAngle + Math.PI * i;
            Location at = center.clone()
                    .add(right.clone().multiply(Math.cos(angle) * radius))
                    .add(up.clone().multiply(Math.sin(angle) * radius));
            world.spawnParticle(Particle.SNOWFLAKE, at, 1, 0.02, 0.02, 0.02, 0.005);
            world.spawnParticle(Particle.DUST, at, 1, 0.01, 0.01, 0.01, 0.0, frostDust);
            if ((tick + i) % 3 == 0) {
                world.spawnParticle(Particle.ITEM, at, 1, 0.015, 0.015, 0.015, 0.004,
                        new ItemStack(Material.SNOWBALL));
            }
        }
    }

    private double getProjectileSpeedMultiplier(PlayerState state) {
        double attackSpeed = 100.0;

        if (state != null) {
            attackSpeed = state.getAttackSpeed();
        }

        // 공속 100% = 1배
        // 공속 200% = 2배
        // 200% 초과해도 최대 2배
        double bonusAttackSpeed = Math.max(0.0, attackSpeed - 100.0);
        double multiplier = 1.0 + Math.min(1.0, bonusAttackSpeed / 100.0);

        return Math.min(MAX_PROJECTILE_SPEED_MULTIPLIER, multiplier);
    }
}
