package org.y0x79min.rPG_Server.skillsystem.skills.spear;

import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.skillsystem.ActiveSkill;
import org.y0x79min.rPG_Server.skillsystem.SkillSystemManager;
import org.y0x79min.rPG_Server.skillsystem.SkillTier;
import org.y0x79min.rPG_Server.skillsystem.WeaponType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

public class HyeonwolSlashSkill implements ActiveSkill {

    private static final String ID = "normal.hyeonwol_slash";

    private static final double RADIUS = 6.5;
    private static final int MAX_TARGETS = 6;
    private static final int ANIMATION_TICKS = 8;

    private static final float DISPLAY_SCALE = 5.0f;
    private static final double TRIDENT_Y_OFFSET = 1.45;
    // 삼지창은 마구찌르기에서 쓰던 모델 원점 보정값 적용
    private static final double TRIDENT_CENTER_FORWARD_FROM_HANDLE = 0.5;
    private static final double TRIDENT_RIGHT_OFFSET = 0.5;

    // 네더라이트 창 보정값
    // RapidStabSkill 기준 그대로 사용
    private static final Quaternionf SPEAR_LEFT_ROTATION = new Quaternionf(
            new AxisAngle4f((float) Math.toRadians(-45.0), 0f, 0f, 1f));

    private static final Quaternionf SPEAR_RIGHT_ROTATION = new Quaternionf(
            new AxisAngle4f((float) Math.toRadians(90.0), 0f, 0f, 1f));

    // 삼지창 보정값
    // RapidStabSkill 기준 그대로 사용
    private static final Quaternionf TRIDENT_LEFT_ROTATION = new Quaternionf(
            new AxisAngle4f((float) Math.toRadians(90.0), 1f, 0f, 0f));

    private static final Quaternionf TRIDENT_RIGHT_ROTATION = new Quaternionf();

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String displayName() {
        return "현월참";
    }

    @Override
    public String description(int level) {
        int next = level + 1;

        return "§7창을 반구 형태로 크게 휘둘러 주변 §f§l8칸§7 내 적 §f§l최대 6마리§7에게 §f§l"
                + (int) Math.round(damagePercent(level)) + "%§7의 피해를 줍니다."
                + "\n§e쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(level)) + "초 §7/ §bMP소비: §f§l"
                + (int) Math.round(manaCost(level))
                + "\n"
                + "\n§c다음레벨:"
                + "\n§7피해량: §f§l" + (int) Math.round(damagePercent(next)) + "%"
                + "\n§7쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(next)) + "초";
    }

    @Override
    public WeaponType weaponType() {
        return WeaponType.SPEAR;
    }

    @Override
    public SkillTier tier() {
        return SkillTier.FIRST;
    }

    @Override
    public int requiredPlayerLevel() {
        return 22;
    }

    @Override
    public double cooldownSeconds(int level) {
        int safeLevel = Math.min(10, Math.max(1, level));
        return 10.0 - (safeLevel - 1) * (2.0 / 9.0);
    }

    @Override
    public double manaCost(int level) {
        return 100.0;
    }

    @Override
    public int castDelayTicks(int level) {
        return 5;
    }

    @Override
    public int recoveryTicks(int level) {
        return 10;
    }

    @Override
    public boolean canCancelRecovery() {
        return false;
    }

    @Override
    public boolean lockMovementDuringCast() {
        return true;
    }

    @Override
    public boolean lockMovementDuringRecovery() {
        return true;
    }

    @Override
    public boolean lockSkillUseDuringCast() {
        return true;
    }

    @Override
    public boolean lockSkillUseDuringRecovery() {
        return true;
    }

    @Override
    public double damagePercent(int level) {
        return 400.0 + Math.max(0, level - 1) * 20.0;
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        ItemStack heldItem = heldSpearItem(manager, player);

        if (!isSpearLikeItem(heldItem)) {
            player.sendMessage("§c창 또는 삼지창 종류 아이템을 들고 있어야 사용할 수 있습니다.");
            player.getWorld().playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, SoundCategory.PLAYERS, 0.8f,
                    0.7f);
            return false;
        }

        return true;
    }

    @Override
    public void onCastStart(SkillSystemManager manager, Player player, PlayerState state, int level) {
        World world = player.getWorld();

        world.playSound(player.getLocation(), Sound.ITEM_TRIDENT_RETURN, SoundCategory.PLAYERS, 0.65f, 1.45f);
        world.playSound(player.getLocation(), Sound.BLOCK_BEACON_AMBIENT, SoundCategory.PLAYERS, 0.35f, 1.75f);

        Location center = player.getLocation().add(0.0, 1.0, 0.0);
        Particle.DustOptions dust = new Particle.DustOptions(Color.fromRGB(120, 210, 255), 1.25f);

        for (int i = 0; i < 18; i++) {
            double angle = Math.PI * 2.0 * i / 18.0;
            double x = Math.cos(angle) * 1.1;
            double z = Math.sin(angle) * 1.1;

            world.spawnParticle(
                    Particle.DUST,
                    center.clone().add(x, 0.0, z),
                    1,
                    0.0,
                    0.0,
                    0.0,
                    0.0,
                    dust,
                    true);
        }
    }

    @Override
    public boolean cast(SkillSystemManager manager, Player player, PlayerState state, int level) {
        if (!player.isOnline() || player.isDead())
            return false;

        ItemStack heldItem = heldSpearItem(manager, player);

        if (!isSpearLikeItem(heldItem)) {
            player.sendMessage("§c창 또는 삼지창 종류 아이템을 들고 있어야 사용할 수 있습니다.");
            return false;
        }

        String castKey = manager.nextCastKey(player);

        damageTargets(manager, player, level, castKey);
        startAnimation(manager, player, heldItem);

        return true;
    }

    private void damageTargets(SkillSystemManager manager, Player player, int level, String castKey) {
        Location center = player.getLocation().add(0.0, 1.0, 0.0);

        List<LivingEntity> targets = new ArrayList<>(manager.findSkillTargets(player, center, RADIUS));
        targets.sort(Comparator.comparingDouble(le -> le.getLocation().distanceSquared(player.getLocation())));

        int hitCount = 0;

        for (LivingEntity target : targets) {
            if (hitCount >= MAX_TARGETS)
                break;
            if (!isInsideUpperHemisphere(player, target))
                continue;

            manager.applySkillDamage(player, target, damagePercent(level), castKey, ID);
            spawnHitEffect(target);

            hitCount++;
        }
    }

    /**
     * 플레이어 주변 8칸의 윗쪽 반구 판정.
     * 너무 아래에 있는 몹까지 맞는 걸 막기 위해 플레이어 발 기준 -1.2칸 아래는 제외.
     */
    private boolean isInsideUpperHemisphere(Player player, LivingEntity target) {
        Location p = player.getLocation();
        Location t = target.getLocation().add(0.0, target.getHeight() * 0.5, 0.0);

        double dx = t.getX() - p.getX();
        double dy = t.getY() - (p.getY() + 1.0);
        double dz = t.getZ() - p.getZ();

        double distSq = dx * dx + dy * dy + dz * dz;
        if (distSq > RADIUS * RADIUS)
            return false;

        return t.getY() >= p.getY() - 1.2;
    }

    private void spawnHitEffect(LivingEntity target) {
        World world = target.getWorld();
        Location hit = target.getLocation().add(0.0, target.getHeight() * 0.55, 0.0);

        world.spawnParticle(Particle.SWEEP_ATTACK, hit, 2, 0.35, 0.25, 0.35, 0.0);
        world.spawnParticle(Particle.CRIT, hit, 14, 0.25, 0.25, 0.25, 0.08);
        world.spawnParticle(Particle.END_ROD, hit, 8, 0.18, 0.18, 0.18, 0.035);

        world.playSound(hit, Sound.ENTITY_PLAYER_ATTACK_SWEEP, SoundCategory.PLAYERS, 0.75f, 0.85f);
    }

    private void startAnimation(SkillSystemManager manager, Player player, ItemStack heldItem) {
        World world = player.getWorld();

        ItemStack spearItem = heldItem.clone();
        if (spearItem.getType().isAir()) {
            spearItem = new ItemStack(Material.TRIDENT);
        }

        boolean trident = isTridentItem(spearItem);

        ItemDisplay ringSpear = spawnSpearDisplay(world, player.getLocation(), spearItem);
        ItemDisplay overheadSpear = spawnSpearDisplay(world, player.getLocation(), spearItem);
        ItemDisplay diagonalSpear = spawnSpearDisplay(world, player.getLocation(), spearItem);

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!player.isOnline() || player.isDead()) {
                    removeDisplays(ringSpear, overheadSpear, diagonalSpear);
                    cancel();
                    return;
                }

                if (tick >= ANIMATION_TICKS) {
                    removeDisplays(ringSpear, overheadSpear, diagonalSpear);
                    cancel();
                    return;
                }

                Location base = player.getLocation();

                Vector forward = base.getDirection().setY(0.0);
                if (forward.lengthSquared() < 0.0001) {
                    forward = new Vector(0.0, 0.0, 1.0);
                }
                forward.normalize();

                Vector right = getRightVector(forward);

                double progress = tick / (double) (ANIMATION_TICKS - 1);
                double angle = progress * Math.PI * 2.0;

                updateRingSpear(ringSpear, base, forward, right, angle, trident);
                updateOverheadSpear(overheadSpear, base, forward, right, angle, trident);
                updateDiagonalSpear(diagonalSpear, base, forward, right, angle, trident);

                drawHemisphereTrail(world, base, forward, right, progress);

                if (tick == 0) {
                    world.playSound(base, Sound.ITEM_TRIDENT_RIPTIDE_1, SoundCategory.PLAYERS, 0.9f, 0.65f);
                }

                tick++;
            }
        }.runTaskTimer(manager.getPlugin(), 0L, 1L);
    }

    private ItemDisplay spawnSpearDisplay(World world, Location loc, ItemStack item) {
        return world.spawn(loc, ItemDisplay.class, display -> {
            display.setItemStack(item);

            display.setPersistent(false);
            display.setInvulnerable(true);
            display.setGlowing(true);
            display.setInterpolationDelay(0);
            display.setInterpolationDuration(1);

            display.setTransformation(new Transformation(
                    new Vector3f(0.0f, 0.0f, 0.0f),
                    new Quaternionf(),
                    new Vector3f(DISPLAY_SCALE, DISPLAY_SCALE, DISPLAY_SCALE),
                    new Quaternionf()));
        });
    }

    /**
     * 1번 창:
     * 플레이어 몸 주변을 360도 회전.
     * 손잡이는 배 쪽, 창끝은 바깥쪽을 향하는 느낌.
     */
    private void updateRingSpear(ItemDisplay display,
            Location base,
            Vector forward,
            Vector right,
            double angle,
            boolean trident) {
        Vector radial = forward.clone().multiply(Math.cos(angle))
                .add(right.clone().multiply(Math.sin(angle)))
                .normalize();

        Location loc = base.clone()
                .add(0.0, 1.05, 0.0)
                .add(radial.clone().multiply(1.05));

        applyWeaponDisplayPose(display, loc, radial, trident, right);
    }

    /**
     * 2번 창:
     * 위쪽으로 들어 올린 뒤, 창끝이 뒤쪽으로 가도록 180도 회전하는 느낌.
     */
    private void updateOverheadSpear(ItemDisplay display,
            Location base,
            Vector forward,
            Vector right,
            double angle,
            boolean trident) {
        double half = angle * 0.5;

        Vector back = forward.clone().multiply(-1.0);
        Vector side = right.clone().multiply(Math.sin(half) * 0.55);

        Vector dir = back.clone()
                .multiply(Math.cos(half))
                .add(new Vector(0.0, Math.sin(half), 0.0))
                .normalize();

        Location loc = base.clone()
                .add(0.0, 1.85, 0.0)
                .add(back.clone().multiply(0.65))
                .add(side);

        applyWeaponDisplayPose(display, loc, dir, trident, right);
    }

    /**
     * 3번 창:
     * 몸 주변 회전축 + 위아래 회전축을 같이 섞어서 대각선 위로 베는 궤도.
     */
    private void updateDiagonalSpear(ItemDisplay display,
            Location base,
            Vector forward,
            Vector right,
            double angle,
            boolean trident) {
        Vector horizontal = forward.clone().multiply(Math.cos(angle))
                .add(right.clone().multiply(Math.sin(angle)))
                .normalize();

        double y = 0.75 + Math.sin(angle) * 0.65;

        Vector dir = horizontal.clone()
                .multiply(0.85)
                .add(new Vector(0.0, 0.45 + Math.sin(angle) * 0.35, 0.0))
                .normalize();

        Location loc = base.clone()
                .add(0.0, 1.05 + y * 0.45, 0.0)
                .add(horizontal.clone().multiply(1.35));

        applyWeaponDisplayPose(display, loc, dir, trident, right);
    }

    private void applyWeaponDisplayPose(ItemDisplay display,
            Location loc,
            Vector direction,
            boolean trident,
            Vector right) {
        if (display == null || !display.isValid())
            return;
        if (direction == null || direction.lengthSquared() < 0.0001)
            return;

        if (trident) {
            applyTridentDisplayPose(display, loc, direction, right);
        } else {
            applySpearDisplayPose(display, loc, direction);
        }
    }

    private void applySpearDisplayPose(ItemDisplay display, Location loc, Vector direction) {
        Vector dir = direction.clone().normalize();

        Location tp = loc.clone();
        tp.setYaw(yawFromDirection(dir));
        tp.setPitch(correctSpearPitch(pitchFromDirection(dir)));

        display.teleport(tp);

        display.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                new Quaternionf(SPEAR_LEFT_ROTATION),
                new Vector3f(DISPLAY_SCALE, DISPLAY_SCALE, DISPLAY_SCALE),
                new Quaternionf(SPEAR_RIGHT_ROTATION)));
    }

    private void applyTridentDisplayPose(ItemDisplay display, Location loc, Vector direction, Vector right) {
        Vector dir = direction.clone().normalize();

        Location tp = loc.clone()
                .add(0.0, TRIDENT_Y_OFFSET, 0.0)
                .add(dir.clone().multiply(TRIDENT_CENTER_FORWARD_FROM_HANDLE));

        if (right != null && right.lengthSquared() > 0.0001) {
            tp.add(right.clone().normalize().multiply(TRIDENT_RIGHT_OFFSET));
        }

        tp.setYaw(yawFromDirection(dir));
        tp.setPitch(pitchFromDirection(dir));

        display.teleport(tp);

        display.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                new Quaternionf(TRIDENT_LEFT_ROTATION),
                new Vector3f(DISPLAY_SCALE, DISPLAY_SCALE, DISPLAY_SCALE),
                new Quaternionf(TRIDENT_RIGHT_ROTATION)));
    }

    private float correctSpearPitch(float pitch) {
        return pitch + 90f;
    }

    private float yawFromDirection(Vector dir) {
        Vector d = dir.clone();
        if (d.lengthSquared() < 0.0001) {
            return 0f;
        }

        d.normalize();

        // Minecraft yaw 기준:
        // Z+ = 0
        // X+ = -90
        // Z- = 180
        // X- = 90
        return (float) Math.toDegrees(Math.atan2(-d.getX(), d.getZ()));
    }

    private float pitchFromDirection(Vector dir) {
        Vector d = dir.clone();
        if (d.lengthSquared() < 0.0001) {
            return 0f;
        }

        d.normalize();

        double horizontal = Math.sqrt(d.getX() * d.getX() + d.getZ() * d.getZ());

        // Minecraft pitch 기준:
        // 위 = 음수, 아래 = 양수
        return (float) Math.toDegrees(Math.atan2(-d.getY(), horizontal));
    }

    private Vector getRightVector(Vector forward) {
        Vector f = forward.clone().setY(0);
        if (f.lengthSquared() < 0.0001) {
            f = new Vector(0, 0, 1);
        }
        f.normalize();

        // RapidStabSkill에서 쓰던 오른쪽 기준
        // 앞 Z+일 때 오른쪽 보정은 X- 방향
        return new Vector(-f.getZ(), 0, f.getX()).normalize();
    }

    private void drawHemisphereTrail(World world, Location base, Vector forward, Vector right, double progress) {
        Location center = base.clone().add(0.0, 1.0, 0.0);

        Particle.DustOptions blue = new Particle.DustOptions(Color.fromRGB(90, 190, 255), 1.35f);
        Particle.DustOptions white = new Particle.DustOptions(Color.fromRGB(210, 250, 255), 1.05f);

        double sweepStart = -Math.PI * 0.95;
        double sweepEnd = Math.PI * 0.95;
        double current = sweepStart + (sweepEnd - sweepStart) * progress;

        // 큰 반구 궤적
        for (int ring = 0; ring < 4; ring++) {
            double heightRatio = ring / 3.0;
            double y = Math.sin(heightRatio * Math.PI * 0.5) * 2.1;
            double radius = RADIUS * Math.cos(heightRatio * Math.PI * 0.5);

            for (int i = 0; i < 12; i++) {
                double a = current - 0.75 + i * 0.12;

                Vector offset = forward.clone().multiply(Math.cos(a) * radius)
                        .add(right.clone().multiply(Math.sin(a) * radius));

                Location particleLoc = center.clone()
                        .add(offset)
                        .add(0.0, y - 0.35, 0.0);

                world.spawnParticle(
                        Particle.DUST,
                        particleLoc,
                        1,
                        0.0,
                        0.0,
                        0.0,
                        0.0,
                        (i % 3 == 0) ? white : blue,
                        true);
            }
        }

        // 중심부 휘두르는 느낌
        if (((int) (progress * 100)) % 2 == 0) {
            world.spawnParticle(
                    Particle.SWEEP_ATTACK,
                    center.clone().add(forward.clone().multiply(1.2)),
                    1,
                    0.4,
                    0.2,
                    0.4,
                    0.0);
        }

        if (progress >= 0.85) {
            world.spawnParticle(
                    Particle.FLASH,
                    center,
                    1,
                    0.3,
                    0.3,
                    0.3,
                    0.0,
                    Color.fromRGB(120, 210, 255),
                    true);
        }
    }

    private void removeDisplays(ItemDisplay... displays) {
        for (ItemDisplay display : displays) {
            if (display != null && display.isValid()) {
                display.remove();
            }
        }
    }

    private boolean isSpearLikeItem(ItemStack item) {
        return isSpearItem(item) || isTridentItem(item);
    }

    private ItemStack heldSpearItem(SkillSystemManager manager, Player player) {
        ItemStack trigger = manager.getActiveSkillTriggerItem(player);
        if (isSpearLikeItem(trigger)) {
            return trigger.clone();
        }

        return player.getInventory().getItemInMainHand().clone();
    }

    private boolean isSpearItem(ItemStack item) {
        if (item == null || item.getType().isAir())
            return false;

        String name = item.getType().name();
        return name.endsWith("_SPEAR") || name.equals("SPEAR");
    }

    private boolean isTridentItem(ItemStack item) {
        if (item == null || item.getType().isAir())
            return false;

        return item.getType().name().equals("TRIDENT");
    }
}
