package org.y0x79min.rPG_Server.mobs;

import org.bukkit.NamespacedKey;
import org.bukkit.entity.LivingEntity;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.Plugin;

public class MobTags {

    private final NamespacedKey LEVEL;
    private final NamespacedKey MAX_HP;
    private final NamespacedKey CUR_HP;
    private final NamespacedKey DEF;
    private final NamespacedKey ATK;
    private final NamespacedKey MOVE;
    private final NamespacedKey EXP;
    private final NamespacedKey ITEMS;      // 아이템 리스트는 일단 문자열(예: JSON or 커스텀 포맷)
    private final NamespacedKey IS_BOSS;

    public MobTags(Plugin plugin) {
        LEVEL   = new NamespacedKey(plugin, "mob_level");
        MAX_HP  = new NamespacedKey(plugin, "mob_max_hp");
        CUR_HP  = new NamespacedKey(plugin, "mob_cur_hp");
        DEF     = new NamespacedKey(plugin, "mob_defense");
        ATK     = new NamespacedKey(plugin, "mob_attack");
        MOVE    = new NamespacedKey(plugin, "mob_move_speed");
        EXP     = new NamespacedKey(plugin, "mob_experience");
        ITEMS   = new NamespacedKey(plugin, "mob_items");
        IS_BOSS = new NamespacedKey(plugin, "mob_is_boss");
    }

    private PersistentDataContainer pdc(LivingEntity e) {
        return e.getPersistentDataContainer();
    }

    // ---- 레벨 ----
    public void setLevel(LivingEntity e, int level) {
        pdc(e).set(LEVEL, PersistentDataType.INTEGER, level);
    }
    public int getLevel(LivingEntity e) {
        return pdc(e).getOrDefault(LEVEL, PersistentDataType.INTEGER, 1);
    }

    // ---- 최대체력 ----
    public void setMaxHp(LivingEntity e, double value) {
        pdc(e).set(MAX_HP, PersistentDataType.DOUBLE, value);
    }
    public double getMaxHp(LivingEntity e) {
        return pdc(e).getOrDefault(MAX_HP, PersistentDataType.DOUBLE, 0.0);
    }

    // ---- 현재체력 ----
    public void setCurHp(LivingEntity e, double value) {
        pdc(e).set(CUR_HP, PersistentDataType.DOUBLE, value);
    }
    public double getCurHp(LivingEntity e) {
        return pdc(e).getOrDefault(CUR_HP, PersistentDataType.DOUBLE, 0.0);
    }

    // ---- 방어력 ----
    public void setDefense(LivingEntity e, double value) {
        pdc(e).set(DEF, PersistentDataType.DOUBLE, value);
    }
    public double getDefense(LivingEntity e) {
        return pdc(e).getOrDefault(DEF, PersistentDataType.DOUBLE, 0.0);
    }

    // ---- 공격력 ----
    public void setAttack(LivingEntity e, double value) {
        pdc(e).set(ATK, PersistentDataType.DOUBLE, value);
    }
    public double getAttack(LivingEntity e) {
        return pdc(e).getOrDefault(ATK, PersistentDataType.DOUBLE, 0.0);
    }

    // ---- 이동속도 ----
    public void setMoveSpeed(LivingEntity e, double value) {
        pdc(e).set(MOVE, PersistentDataType.DOUBLE, value);
    }
    public double getMoveSpeed(LivingEntity e) {
        return pdc(e).getOrDefault(MOVE, PersistentDataType.DOUBLE, 0.0);
    }

    // ---- 경험치 ----
    public void setExperience(LivingEntity e, int value) {
        pdc(e).set(EXP, PersistentDataType.INTEGER, value);
    }
    public int getExperience(LivingEntity e) {
        return pdc(e).getOrDefault(EXP, PersistentDataType.INTEGER, 0);
    }

    // ---- 아이템 리스트(문자열) ----
    public void setItems(LivingEntity e, String items) {
        pdc(e).set(ITEMS, PersistentDataType.STRING, items);
    }
    public String getItems(LivingEntity e) {
        return pdc(e).getOrDefault(ITEMS, PersistentDataType.STRING, "");
    }

    // ---- 보스 여부 ----
    public void setBoss(LivingEntity e, boolean value) {
        pdc(e).set(IS_BOSS, PersistentDataType.BYTE, (byte) (value ? 1 : 0));
    }
    public boolean isBoss(LivingEntity e) {
        return pdc(e).getOrDefault(IS_BOSS, PersistentDataType.BYTE, (byte) 0) == 1;
    }
}
