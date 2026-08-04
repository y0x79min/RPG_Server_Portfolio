// BasicStats.java
package org.y0x79min.rPG_Server;

public class BasicStats {

    // 1~10 : 기존 10대 스탯
    private double attack;            // 공격력
    private double attackPercent;     // 공격력 퍼센트(0~100)
    private double critChance;        // 크리티컬 확률(0~100)
    private double critDamage;        // 크리티컬 추가 데미지(0~100)
    private double minDamage;         // 최소 데미지(0~100)
    private double maxDamage;         // 최대 데미지(0~100)
    private double moveSpeed;         // 이동속도(0~100)
    private double attackSpeed;       // 공격속도(0~100)
    private double maxHealth;         // 최대 체력
    private double defense;           // 방어력

    // 11~18 : 추가 8개 스탯
    private double hpRegen;              // 체력 재생량
    private double maxMana;             // 최대 마나량
    private double manaRegen;           // 마나 재생량
    private double expGain;             // 경험치 획득량 (기본 100 = 100%)
    private double extraOreChance;      // 추가 광물 획득 확률 (%)
    private double extraOreAmountRange; // 추가 광물 개수 범위
    private double accuracy;            // 명중률
    private double evasion;             // 회피율

    private double normalMonsterDamage; // 일반 몬스터 데미지%
    private double bossMonsterDamage;   // 보스 몬스터 데미지%
    private double basicAttackDamage;   // 기본 공격 데미지%
    private double skillAttackDamage;   // 스킬 공격 데미지%
    private double petDamagePercent;    // 펫 스킬 데미지% (기본 100)
    private double petSkillCooldownReduction; // 펫 스킬 쿨타임 감소율%
    private double goldGain;            // 골드 획득량% (기본 100)
    private double luck;                // 행운 (0~100)
    private double skillCooldownReductionSeconds; // 스킬 쿨타임 감소(초)

    public BasicStats() {
        reset();
    }

    public void reset() {
        this.attack = 0;
        this.attackPercent = 0;
        this.critChance = 0;
        this.critDamage = 0;
        this.minDamage = 0;
        this.maxDamage = 0;
        this.moveSpeed = 0;
        this.attackSpeed = 0;
        this.maxHealth = 0;
        this.defense = 0;

        this.hpRegen = 0;
        this.maxMana = 0;
        this.manaRegen = 0;
        this.expGain = 0;
        this.extraOreChance = 0;
        this.extraOreAmountRange = 0;
        this.accuracy = 0;
        this.evasion = 0;

        this.normalMonsterDamage = 0;
        this.bossMonsterDamage = 0;
        this.basicAttackDamage = 0;
        this.skillAttackDamage = 0;
        this.petDamagePercent = 0;
        this.petSkillCooldownReduction = 0;
        this.goldGain = 0;
        this.luck = 0;
        this.skillCooldownReductionSeconds = 0;
    }

    public void add(BasicStats other) {
        if (other == null) return;
        this.attack += other.attack;
        this.attackPercent += other.attackPercent;
        this.critChance += other.critChance;
        this.critDamage += other.critDamage;
        this.minDamage += other.minDamage;
        this.maxDamage += other.maxDamage;
        this.moveSpeed += other.moveSpeed;
        this.attackSpeed += other.attackSpeed;
        this.maxHealth += other.maxHealth;
        this.defense += other.defense;

        this.hpRegen += other.hpRegen;
        this.maxMana += other.maxMana;
        this.manaRegen += other.manaRegen;
        this.expGain += other.expGain;
        this.extraOreChance += other.extraOreChance;
        this.extraOreAmountRange += other.extraOreAmountRange;
        this.accuracy += other.accuracy;
        this.evasion += other.evasion;

        this.normalMonsterDamage += other.normalMonsterDamage;
        this.bossMonsterDamage += other.bossMonsterDamage;
        this.basicAttackDamage += other.basicAttackDamage;
        this.skillAttackDamage += other.skillAttackDamage;
        this.petDamagePercent += other.petDamagePercent;
        this.petSkillCooldownReduction += other.petSkillCooldownReduction;
        this.goldGain += other.goldGain;
        this.luck += other.luck;
        this.skillCooldownReductionSeconds += other.skillCooldownReductionSeconds;
    }

    public void multiply(double factor) {
        this.attack *= factor;
        this.attackPercent *= factor;
        this.critChance *= factor;
        this.critDamage *= factor;
        this.minDamage *= factor;
        this.maxDamage *= factor;
        this.moveSpeed *= factor;
        this.attackSpeed *= factor;
        this.maxHealth *= factor;
        this.defense *= factor;

        this.hpRegen *= factor;
        this.maxMana *= factor;
        this.manaRegen *= factor;
        this.expGain *= factor;
        this.extraOreChance *= factor;
        this.extraOreAmountRange *= factor;
        this.accuracy *= factor;
        this.evasion *= factor;

        this.normalMonsterDamage *= factor;
        this.bossMonsterDamage *= factor;
        this.basicAttackDamage *= factor;
        this.skillAttackDamage *= factor;
        this.petDamagePercent *= factor;
        this.petSkillCooldownReduction *= factor;
        this.goldGain *= factor;
        this.luck *= factor;
        this.skillCooldownReductionSeconds *= factor;
    }

    // Getters / Setters
    public double getAttack() { return attack; }
    public void setAttack(double attack) { this.attack = attack; }

    public double getAttackPercent() { return attackPercent; }
    public void setAttackPercent(double attackPercent) { this.attackPercent = attackPercent; }

    public double getCritChance() { return critChance; }
    public void setCritChance(double critChance) { this.critChance = critChance; }

    public double getCritDamage() { return critDamage; }
    public void setCritDamage(double critDamage) { this.critDamage = critDamage; }

    public double getMinDamage() { return minDamage; }
    public void setMinDamage(double minDamage) { this.minDamage = minDamage; }

    public double getMaxDamage() { return maxDamage; }
    public void setMaxDamage(double maxDamage) { this.maxDamage = maxDamage; }

    public double getMoveSpeed() { return moveSpeed; }
    public void setMoveSpeed(double moveSpeed) { this.moveSpeed = moveSpeed; }

    public double getAttackSpeed() { return attackSpeed; }
    public void setAttackSpeed(double attackSpeed) { this.attackSpeed = attackSpeed; }

    public double getMaxHealth() { return maxHealth; }
    public void setMaxHealth(double maxHealth) { this.maxHealth = maxHealth; }

    public double getDefense() { return defense; }
    public void setDefense(double defense) { this.defense = defense; }

    public double getHpRegen() { return hpRegen; }
    public void setHpRegen(double hpRegen) { this.hpRegen = hpRegen; }

    public double getMaxMana() { return maxMana; }
    public void setMaxMana(double maxMana) { this.maxMana = maxMana; }

    public double getManaRegen() { return manaRegen; }
    public void setManaRegen(double manaRegen) { this.manaRegen = manaRegen; }

    public double getExpGain() { return expGain; }
    public void setExpGain(double expGain) { this.expGain = expGain; }

    public double getExtraOreChance() { return extraOreChance; }
    public void setExtraOreChance(double extraOreChance) { this.extraOreChance = extraOreChance; }

    public double getExtraOreAmountRange() { return extraOreAmountRange; }
    public void setExtraOreAmountRange(double extraOreAmountRange) { this.extraOreAmountRange = extraOreAmountRange; }

    public double getAccuracy() { return accuracy; }
    public void setAccuracy(double accuracy) { this.accuracy = accuracy; }

    public double getEvasion() { return evasion; }
    public void setEvasion(double evasion) { this.evasion = evasion; }

    public double getNormalMonsterDamage() { return normalMonsterDamage; }
    public void setNormalMonsterDamage(double v) { this.normalMonsterDamage = v; }

    public double getBossMonsterDamage() { return bossMonsterDamage; }
    public void setBossMonsterDamage(double v) { this.bossMonsterDamage = v; }

    public double getBasicAttackDamage() { return basicAttackDamage; }
    public void setBasicAttackDamage(double v) { this.basicAttackDamage = v; }

    public double getSkillAttackDamage() { return skillAttackDamage; }
    public void setSkillAttackDamage(double v) { this.skillAttackDamage = v; }

    public double getPetDamagePercent() { return petDamagePercent; }
    public void setPetDamagePercent(double v) { this.petDamagePercent = v; }

    public double getPetSkillCooldownReduction() { return petSkillCooldownReduction; }
    public void setPetSkillCooldownReduction(double v) { this.petSkillCooldownReduction = v; }

    public double getGoldGain() { return goldGain; }
    public void setGoldGain(double v) { this.goldGain = v; }

    public double getLuck() { return luck; }
    public void setLuck(double v) { this.luck = v; }

    public double getSkillCooldownReductionSeconds() { return skillCooldownReductionSeconds; }
    public void setSkillCooldownReductionSeconds(double v) { this.skillCooldownReductionSeconds = v; }
}
