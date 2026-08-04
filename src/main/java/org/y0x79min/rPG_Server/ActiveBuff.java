package org.y0x79min.rPG_Server;

import java.util.Locale;

/**
 * 플레이어에게 실제로 적용 중인 버프 한 개의 스냅샷.
 * 같은 ID는 항상 같은 효과 종류를 사용하고, 수치와 지속시간은 사용할 때 정한다.
 */
public final class ActiveBuff {

    public enum EffectType {
        ATTACK,
        MOVE_SPEED,
        EXP_GAIN;

        public void apply(BasicStats stats, double value) {
            if (stats == null)
                return;
            switch (this) {
                case ATTACK -> stats.setAttack(stats.getAttack() + value);
                case MOVE_SPEED -> stats.setMoveSpeed(stats.getMoveSpeed() + value);
                case EXP_GAIN -> stats.setExpGain(stats.getExpGain() + value);
            }
        }

        public static EffectType parse(String raw) {
            if (raw == null || raw.isBlank())
                return null;
            try {
                return valueOf(raw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
                return null;
            }
        }
    }

    private final String id;
    private final EffectType effectType;
    private final double value;
    private final String displayText;
    private final long durationSeconds;
    private final long expireAt;

    public ActiveBuff(String id, EffectType effectType, double value, String displayText,
            long durationSeconds, long expireAt) {
        this.id = id == null ? "" : id;
        this.effectType = effectType;
        this.value = value;
        this.displayText = displayText == null ? "" : displayText;
        this.durationSeconds = Math.max(1L, durationSeconds);
        this.expireAt = expireAt;
    }

    public String getId() { return id; }
    public EffectType getEffectType() { return effectType; }
    public double getValue() { return value; }
    public String getDisplayText() { return displayText; }
    public long getDurationSeconds() { return durationSeconds; }
    public long getExpireAt() { return expireAt; }
    public long getRemainingMillis(long now) { return Math.max(0L, expireAt - now); }
    public boolean isExpired(long now) { return expireAt <= now; }

    public void apply(BasicStats stats) {
        if (effectType != null)
            effectType.apply(stats, value);
    }

    public static ActiveBuff legacy(String id, long expireAt) {
        long remainingSeconds = Math.max(1L, (expireAt - System.currentTimeMillis() + 999L) / 1000L);
        if ("ATK_10".equalsIgnoreCase(id)) {
            return new ActiveBuff(id, EffectType.ATTACK, 10.0, "공격력 +10", remainingSeconds, expireAt);
        }
        if ("MOVE_10".equalsIgnoreCase(id)) {
            return new ActiveBuff(id, EffectType.MOVE_SPEED, 10.0, "이동속도 +10%", remainingSeconds, expireAt);
        }
        return null;
    }
}
