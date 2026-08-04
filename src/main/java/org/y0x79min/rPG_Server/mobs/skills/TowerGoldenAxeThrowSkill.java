package org.y0x79min.rPG_Server.mobs.skills;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.entity.*;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterSkill;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

public class TowerGoldenAxeThrowSkill implements MonsterSkill {

    private final Plugin plugin;

    // ===== 조절용 변수 =====
    private static final double AXE_SPEED_PER_TICK = 0.55; // 1틱당 이동 속도
    private static final double AXE_MAX_DISTANCE = 40.0;   // 최대 비행 거리
    private static final float AXE_SCALE = 1.6f;           // 도끼 크기 (1.0 = 기본)
    private static final double HITBOX_RADIUS = 0.9;       // 플레이어 충돌 판정 범위
    // =====================

    public TowerGoldenAxeThrowSkill(Plugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getId() {
        return "tower_golden_axe_throw";
    }

    @Override
    public long getCooldownTicks() {
        return 20L * 5L;
    }

    @Override
    public long getCastTicks() {
        return 6L;
    }

    @Override
    public boolean shouldCast(MonsterInstance inst, long nowTick) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof PiglinBrute zombie)) return false;
        if (caster.isDead() || !caster.isValid()) return false;
        Map<UUID, Double> damageByPlayer = inst.getDamageByPlayer();
        if (damageByPlayer == null || damageByPlayer.isEmpty()) return false;

        for (UUID uuid : damageByPlayer.keySet()) {
            Player player = Bukkit.getPlayer(uuid);

            if (player.getLocation().distanceSquared(zombie.getLocation()) <= 40 * 40) {
                if (caster.getAttribute(Attribute.FOLLOW_RANGE) != null) {
                    caster.getAttribute(Attribute.FOLLOW_RANGE).setBaseValue(64.0);
                }

                zombie.setTarget(player);
                if (ThreadLocalRandom.current().nextDouble() > 0.15) return false;
                return true;
            }
        }

        return false;
    }

    @Override
    public void onCastStart(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof PiglinBrute zombie)) return;

        zombie.setAI(false);
        zombie.setVelocity(new Vector());
    }

    @Override
    public void cast(MonsterInstance inst) {
        LivingEntity caster = inst.getEntity();
        if (!(caster instanceof PiglinBrute zombie)) return;

        if (!(zombie.getTarget() instanceof Player target)) {
            zombie.setAI(true);
            return;
        }

        Location start = zombie.getLocation().clone().add(0, 1.2, 0);
        Vector dir = target.getLocation().clone().add(0, 1.0, 0).toVector()
                .subtract(start.toVector())
                .normalize();

        spawnAxe(inst, start, dir);
        zombie.setAI(true);
    }

    private void spawnAxe(MonsterInstance inst, Location start, Vector dir) {
        World w = start.getWorld();
        if (w == null) return;

        ItemDisplay display = (ItemDisplay) w.spawnEntity(start, EntityType.ITEM_DISPLAY);
        display.setItemStack(new ItemStack(Material.GOLDEN_AXE));
        display.setBillboard(Display.Billboard.FIXED);

        // 크기 조절
        display.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                new AxisAngle4f(0f, 0f, 0f, 1f),
                new Vector3f(AXE_SCALE, AXE_SCALE, AXE_SCALE),
                new AxisAngle4f(0f, 0f, 0f, 1f)
        ));

        // 발광 효과
        display.setGlowing(true);

        new BukkitRunnable() {
            double traveled = 0;
            float spin = 0f;

            @Override
            public void run() {
                if (!display.isValid()) {
                    cancel();
                    return;
                }

                if (inst.getEntity() == null || !inst.getEntity().isValid() || inst.getEntity().isDead()) {
                    display.remove();
                    cancel();
                    return;
                }

                Vector vel = dir.clone().multiply(AXE_SPEED_PER_TICK);
                Location next = display.getLocation().clone().add(vel);
                display.teleport(next);
                traveled += vel.length();

                // 회전 연출
                spin += 0.45f;
                display.setTransformation(new Transformation(
                        new Vector3f(0f, 0f, 0f),
                        new AxisAngle4f(spin, 0f, 0f, 1f),
                        new Vector3f(AXE_SCALE, AXE_SCALE, AXE_SCALE),
                        new AxisAngle4f(0f, 0f, 0f, 1f)
                ));

                // 이동 궤적 파티클
                World world = display.getWorld();
                world.spawnParticle(Particle.CRIT, next, 2, 0.05, 0.05, 0.05, 0.0);

                for (Entity near : display.getNearbyEntities(HITBOX_RADIUS, HITBOX_RADIUS, HITBOX_RADIUS)) {
                    if (near instanceof Player p && !p.isDead()) {
                        damagePlayer(inst, p, inst.getStats().getAttack() * 1.6);
                        world.playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_CRIT, 1.0f, 1.2f);
                        display.remove();
                        cancel();
                        return;
                    }
                }

                if (traveled >= AXE_MAX_DISTANCE) {
                    display.remove();
                    cancel();
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
    }
}
