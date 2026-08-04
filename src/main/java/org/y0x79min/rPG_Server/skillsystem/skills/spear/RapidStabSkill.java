package org.y0x79min.rPG_Server.skillsystem.skills.spear;

import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.EntityType;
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

import java.util.Locale;
import java.util.concurrent.ThreadLocalRandom;

public class RapidStabSkill implements ActiveSkill {

    private static final int STAB_REPEAT_COUNT = 40; // 1틱마다 40회 = 2초
    private static final int VISUALS_PER_TICK = 2;  // 매 틱 2개씩 = 총 80개

    // 랜덤 기준점:
    // Y는 플레이어 기준 +0.5 ~ +1.5
    // 좌우는 발사 방향 기준 ±0.8
    // 앞뒤는 발사 방향 기준 ±0.3
    private static final double RANDOM_BASE_Y_MIN_OFFSET = 0.5;
    private static final double RANDOM_BASE_Y_MAX_OFFSET = 1.5;
    private static final double RANDOM_BASE_SIDE_RANGE = 0.8;
    private static final double RANDOM_BASE_FORWARD_RANGE = 0.3;

    // 플레이어 주변 구체면에 손잡이 쪽이 붙는 느낌의 반지름
    private static final double HANDLE_ANCHOR_RADIUS = 1.0;

    // 네더라이트 창은 anchor 지점을 거의 중심처럼 써도 기존 공식이 잘 맞음
    private static final double SPEAR_CENTER_FORWARD_FROM_HANDLE = 0.0;

    // 삼지창은 우리가 찾은 공식상 앞쪽 보정이 더 필요함
    private static final double TRIDENT_CENTER_FORWARD_FROM_HANDLE = 0.5;
    private static final double TRIDENT_RIGHT_OFFSET = 0.5;

    private static final double STAB_DISTANCE = 2.1;
    private static final double DAMAGE_RANGE = 5.0;
    private static final double DAMAGE_HALF_WIDTH = 1.0;
    private static final double DAMAGE_HALF_HEIGHT = 1.0;
    private static final int MAX_DAMAGE_TARGETS = 3;

    // 네더라이트 창 보정값
    // 커맨드 기준:
    // Rotation:[yaw, pitch]
    // left_rotation:[0f,0f,-0.3826834f,0.9238795f]
    // right_rotation:[0f,0f,0.7071068f,0.7071068f]
    private static final Quaternionf SPEAR_LEFT_ROTATION =
            new Quaternionf(new AxisAngle4f((float) Math.toRadians(-45.0), 0f, 0f, 1f));

    private static final Quaternionf SPEAR_RIGHT_ROTATION =
            new Quaternionf(new AxisAngle4f((float) Math.toRadians(90.0), 0f, 0f, 1f));
    private static final Quaternionf SPEAR_DOWN_RIGHT_ROTATION =
            new Quaternionf(new AxisAngle4f((float) Math.toRadians(-90.0), 0f, 0f, 1f));

    // 삼지창 보정값
    // 커맨드 기준:
    // Rotation:[yaw,0f]
    // transformation left_rotation:[0.7071068f,0f,0f,0.7071068f]
    // right_rotation:[0f,0f,0f,1f]
    private static final Quaternionf TRIDENT_LEFT_ROTATION =
            new Quaternionf(new AxisAngle4f((float) Math.toRadians(90.0), 1f, 0f, 0f));

    private static final Quaternionf TRIDENT_RIGHT_ROTATION =
            new Quaternionf();

    @Override
    public String id() {
        return "normal.spear_rapid_stab";
    }

    @Override
    public String displayName() {
        return "마구 찌르기";
    }

        @Override
    public String description(int lv) {
        int next = lv + 1;
        return "§7§f§l2초§7 동안 전방 §f§l5블럭§7내의 적 §f§l최대 3마리§7를 대상으로 §f§l10회§7 찔러 매 타격마다 §f§l" + (int) Math.round(damagePercent(lv)) + "%§7의 피해를 줍니다."
                + "\n§e쿨타임: §f§l" + String.format(Locale.US, "%.1f", cooldownSeconds(lv)) + "초 §7/ §bMP소비: §f§l" + (int) Math.round(manaCost(lv))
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
        return 15;
    }

    @Override
    public double cooldownSeconds(int lv) {
        int safeLevel = Math.min(10, Math.max(1, lv));
        return 10.0 - (safeLevel - 1) * (2.0 / 9.0);
    }

    @Override
    public double manaCost(int lv) {
        return 50;
    }

    @Override
    public int castDelayTicks(int lv) {
        return 4;
    }

    @Override
    public int recoveryTicks(int lv) {
        return 40;
    }

    @Override
    public boolean canCancelRecovery() {
        return false;
    }

    @Override
    public boolean lockMovementDuringRecovery() {
        return false;
    }

    @Override
    public double damagePercent(int lv) {
        return 30.0 + Math.max(0, lv - 1);
    }

    @Override
    public boolean canActivate(SkillSystemManager manager, Player player, PlayerState state, int level) {
        return true;
    }

    @Override
    public boolean cast(SkillSystemManager m, Player p, PlayerState s, int lv) {
        if (!p.isOnline() || p.isDead()) return false;

        ItemStack heldItem = p.getInventory().getItemInMainHand().clone();

        if (!isSpearLikeItem(heldItem)) {
            p.sendMessage("§c창 또는 삼지창 종류 아이템을 들고 있어야 사용할 수 있습니다.");
            return false;
        }

        String key = m.nextCastKey(p);
        double dmg = damagePercent(lv);

        ActiveSkill enhancementRaw = m.getActiveSkill(RapidStabEnhancementSkill.ID);
        if (enhancementRaw instanceof RapidStabEnhancementSkill enhancement && enhancement.isEnabled(s)) {
            enhancement.launchForRapidStab(m, p, s, heldItem, key);
        }

        p.getWorld().playSound(p.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.8f, 1.45f);

        new BukkitRunnable() {
            int count = 0;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead()) {
                    cancel();
                    return;
                }

                if (count >= STAB_REPEAT_COUNT) {
                    cancel();
                    return;
                }

                for (int i = 0; i < VISUALS_PER_TICK; i++) {
                    doOneStabVisual(m, p, heldItem);
                }

                // 이펙트는 40틱 동안 매틱 나오지만,
                // 데미지는 기존처럼 총 10번만.
                // 0, 4, 8, ..., 36틱에만 공격.
                if (count % 4 == 0) {
                    applyOneStabDamage(m, p, dmg, key);
                }

                count++;
            }
        }.runTaskTimer(m.getPlugin(), 0L, 1L);

        return true;
    }

    private void doOneStabVisual(SkillSystemManager m, Player p, ItemStack heldItem) {
        ThreadLocalRandom r = ThreadLocalRandom.current();

        boolean trident = isTridentItem(heldItem);

        // 상하각 포함한 실제 조준 방향
        Vector baseAimDir = p.getEyeLocation().getDirection();
        if (baseAimDir.lengthSquared() < 0.0001) {
            baseAimDir = new Vector(0, 0, 1);
        }
        baseAimDir.normalize();

        // 약간 퍼지는 느낌만 주되, Y축 각도는 유지하면서 yaw 쪽만 흔듦
        double angleOffset = r.nextDouble(-8.0, 8.0);
        Vector aimDir = rotateAroundY(baseAimDir, Math.toRadians(angleOffset)).normalize();

        // 좌우 계산용 수평 방향
        Vector flatForward = aimDir.clone().setY(0);
        if (flatForward.lengthSquared() < 0.0001) {
            // 완전히 위/아래를 볼 때는 플레이어 yaw 기준으로 좌우를 잡음
            flatForward = p.getLocation().getDirection().clone().setY(0);
            if (flatForward.lengthSquared() < 0.0001) {
                flatForward = new Vector(0, 0, 1);
            }
        }
        flatForward.normalize();

        Vector right = getRightVector(flatForward);

        // 플레이어 주변 랜덤 기준점.
        // 월드 X/Z 랜덤이 아니라, 발사 방향 기준:
        // 좌우 ±0.8, 앞뒤 ±0.3, Y +0.5~+1.5
        Location virtualCenter = p.getLocation().clone()
                .add(0, r.nextDouble(RANDOM_BASE_Y_MIN_OFFSET, RANDOM_BASE_Y_MAX_OFFSET), 0)
                .add(right.clone().multiply(r.nextDouble(-RANDOM_BASE_SIDE_RANGE, RANDOM_BASE_SIDE_RANGE)))
                .add(flatForward.clone().multiply(r.nextDouble(-RANDOM_BASE_FORWARD_RANGE, RANDOM_BASE_FORWARD_RANGE)));

        /*
         * 핵심:
         * 창/삼지창의 손잡이 쪽이 플레이어 주변 구체면에 붙어있다고 보고,
         * 먼저 손잡이 anchor를 만든다.
         *
         * 기존처럼 엔티티 중심점을 바로 플레이어 앞에 놓으면,
         * 위/아래 볼 때 거리감이 들쭉날쭉해짐.
         */
        Location handleAnchor = virtualCenter.clone()
                .add(aimDir.clone().multiply(HANDLE_ANCHOR_RADIUS));

        Location start;

        if (trident) {
            // 삼지창:
            // 손잡이 anchor에서 앞쪽으로 0.5 보정,
            // 삼지창 모델 원점 때문에 오른쪽 0.5 보정 유지.
            start = handleAnchor.clone()
                    .add(aimDir.clone().multiply(TRIDENT_CENTER_FORWARD_FROM_HANDLE))
                    .add(right.clone().multiply(TRIDENT_RIGHT_OFFSET));
        } else {
            // 네더라이트 창:
            // 손잡이 anchor 자체를 거의 중심으로 사용.
            start = handleAnchor.clone()
                    .add(aimDir.clone().multiply(SPEAR_CENTER_FORWARD_FROM_HANDLE));
        }

        float yaw = yawFromDirection(aimDir);
        float pitch = pitchFromDirection(aimDir);

        ItemDisplay display = (ItemDisplay) p.getWorld().spawnEntity(start, EntityType.ITEM_DISPLAY);
        display.setItemStack(heldItem);
        display.setInterpolationDuration(1);
        display.setInterpolationDelay(0);

        applyWeaponDisplayPose(display, start, yaw, pitch, trident);

        p.getWorld().playSound(
                start,
                Sound.ENTITY_ARROW_SHOOT,
                0.25f,
                1.6f + (float) r.nextDouble(-0.1, 0.15)
        );

        new BukkitRunnable() {
            int tick = 0;

            @Override
            public void run() {
                if (!display.isValid()) {
                    cancel();
                    return;
                }

                if (tick >= 4) {
                    display.remove();
                    cancel();
                    return;
                }

                double progress = tick / 3.0;

                // 이동은 상하각 포함한 aimDir 방향으로만 증가.
                Location loc = start.clone().add(aimDir.clone().multiply(progress * STAB_DISTANCE));

                applyWeaponDisplayPose(display, loc, yaw, pitch, trident);

                if (tick == 1) {
                    // 파티클은 창보다 살짝 플레이어 쪽으로 당겨서 생성
                    Location particleLoc = loc.clone().subtract(aimDir.clone().multiply(0.45));
                    p.getWorld().spawnParticle(Particle.ASH, particleLoc, 1, 0.04, 0.04, 0.04, 0.0);
                    p.getWorld().spawnParticle(Particle.WHITE_ASH, particleLoc, 1, 0.04, 0.04, 0.04, 0.0);
                }

                tick++;
            }
        }.runTaskTimer(m.getPlugin(), 0L, 1L);
    }

    private void applyWeaponDisplayPose(ItemDisplay display, Location loc, float yaw, float pitch, boolean trident) {
        if (trident) {
            applyTridentDisplayPose(display, loc, yaw, pitch);
        } else {
            applySpearDisplayPose(display, loc, yaw, pitch);
        }
    }

    private void applySpearDisplayPose(ItemDisplay display, Location loc, float yaw, float pitch) {
        Location tp = loc.clone();
        boolean aimingDown = pitch > 0.0f;

        /*
         * 네더라이트 창 기준:
         * 수평 공식은 Rotation:[yaw,90f]
         *
         * 상하각 포함 시 위쪽은 pitch + 90을 사용한다.
         * 아래쪽은 pitch + 90이 90도를 넘지 않도록 180 - (pitch + 90)으로 접고
         * yaw를 180도 더해 창축을 아래로 향하게 한다. 이때 아이템 모델의 앞뒤도
         * 뒤집히므로 right rotation을 추가로 180도 돌려 창끝을 바깥쪽으로 맞춘다.
         */
        if (aimingDown) {
            // 아래 조준: 피치와 yaw로 창축을 맞추고 모델 회전으로 창끝을 다시 바깥으로 돌린다.
            tp.setYaw(yaw + 180.0f);
            tp.setPitch(90.0f - pitch);
        } else {
            tp.setYaw(yaw);
            tp.setPitch(pitch + 90.0f);
        }

        display.teleport(tp);

        display.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                new Quaternionf(SPEAR_LEFT_ROTATION),
                new Vector3f(1.0f, 1.0f, 1.0f),
                aimingDown
                        ? new Quaternionf(SPEAR_DOWN_RIGHT_ROTATION)
                        : new Quaternionf(SPEAR_RIGHT_ROTATION)
        ));
    }

    private void applyTridentDisplayPose(ItemDisplay display, Location loc, float yaw, float pitch) {
        Location tp = loc.clone();

        /*
         * 삼지창 기준:
         * 수평 공식은 Rotation:[yaw,0f]
         * 상하각은 pitch 그대로 반영.
         */
        tp.setYaw(yaw);
        tp.setPitch(pitch);

        display.teleport(tp);

        display.setTransformation(new Transformation(
                new Vector3f(0f, 0f, 0f),
                new Quaternionf(TRIDENT_LEFT_ROTATION),
                new Vector3f(1.0f, 1.0f, 1.0f),
                new Quaternionf(TRIDENT_RIGHT_ROTATION)
        ));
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

        /*
         * 우리가 삼지창 테스트에서 찾은 오른쪽 기준:
         * 앞 Z+일 때 오른쪽 보정은 X- 방향.
         */
        return new Vector(-f.getZ(), 0, f.getX()).normalize();
    }

    private void applyOneStabDamage(SkillSystemManager m, Player p, double dmg, String key) {
        int hit = 0;

        for (LivingEntity le : findBoxTargets(m, p)) {
            m.applySkillDamage(p, le, dmg, key, id());

            if (++hit >= MAX_DAMAGE_TARGETS) {
                break;
            }
        }
    }

    private java.util.List<LivingEntity> findBoxTargets(SkillSystemManager m, Player p) {
        java.util.List<LivingEntity> out = new java.util.ArrayList<>();
        Location eye = p.getEyeLocation();
        Vector forward = eye.getDirection().clone();
        if (forward.lengthSquared() <= 0.0001) {
            forward = new Vector(0, 0, 1);
        }
        forward.normalize();

        Vector flatForward = forward.clone().setY(0.0);
        if (flatForward.lengthSquared() <= 0.0001) {
            flatForward = p.getLocation().getDirection().clone().setY(0.0);
        }
        if (flatForward.lengthSquared() <= 0.0001) {
            flatForward = new Vector(0, 0, 1);
        }
        flatForward.normalize();

        Vector right = getRightVector(flatForward);
        Vector up = right.clone().crossProduct(forward).normalize();
        Location center = eye.clone().add(forward.clone().multiply(DAMAGE_RANGE * 0.5));
        double searchHalf = Math.max(DAMAGE_RANGE * 0.5, Math.max(DAMAGE_HALF_WIDTH, DAMAGE_HALF_HEIGHT)) + 1.0;

        for (org.bukkit.entity.Entity entity : p.getWorld().getNearbyEntities(center, searchHalf, searchHalf,
                searchHalf)) {
            if (!(entity instanceof LivingEntity living)) {
                continue;
            }
            if (!m.isValidSkillTarget(p, living)) {
                continue;
            }

            Location body = living.getLocation().clone().add(0.0, living.getHeight() * 0.5, 0.0);
            Vector rel = body.toVector().subtract(eye.toVector());
            double forwardDist = rel.dot(forward);
            if (forwardDist < 0.0 || forwardDist > DAMAGE_RANGE) {
                continue;
            }

            double side = Math.abs(rel.dot(right));
            if (side > DAMAGE_HALF_WIDTH + Math.max(0.0, living.getWidth() * 0.35)) {
                continue;
            }

            double height = Math.abs(rel.dot(up));
            if (height > DAMAGE_HALF_HEIGHT + Math.max(0.0, living.getHeight() * 0.35)) {
                continue;
            }

            out.add(living);
            if (out.size() >= MAX_DAMAGE_TARGETS) {
                break;
            }
        }

        return out;
    }

    private Vector rotateAroundY(Vector v, double rad) {
        double cos = Math.cos(rad);
        double sin = Math.sin(rad);

        double x = v.getX() * cos - v.getZ() * sin;
        double z = v.getX() * sin + v.getZ() * cos;

        return new Vector(x, v.getY(), z);
    }

    private boolean isSpearLikeItem(ItemStack item) {
        return isSpearItem(item) || isTridentItem(item);
    }

    private boolean isSpearItem(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;

        String name = item.getType().name();
        return name.endsWith("_SPEAR") || name.equals("SPEAR");
    }

    private boolean isTridentItem(ItemStack item) {
        if (item == null || item.getType().isAir()) return false;

        return item.getType().name().equals("TRIDENT");
    }
}
