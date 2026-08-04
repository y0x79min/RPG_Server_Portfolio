package org.y0x79min.rPG_Server.mobs;

public class MonsterStats {

    private int level;

    private double maxHp;
    private double currentHp;
    private double defense;
    private double attack;
    private double moveSpeed;
    private double experience;
    private boolean boss;
    private double accuracy;
    private double evasion;

    public MonsterStats(int level, double maxHp, double currentHp,
                        double defense, double attack,
                        double moveSpeed, double experience, boolean boss) {
        this(level, maxHp, currentHp, defense, attack, moveSpeed, experience, boss, level, level);
    }

    public MonsterStats(int level, double maxHp, double currentHp,
                        double defense, double attack,
                        double moveSpeed, double experience, boolean boss,
                        double accuracy, double evasion) {
        this.level = level;
        this.maxHp = maxHp;
        this.currentHp = currentHp;
        this.defense = defense;
        this.attack = attack;
        this.moveSpeed = moveSpeed;
        this.experience = experience;
        this.boss = boss;
        this.accuracy = accuracy;
        this.evasion = evasion;
    }

    public int getLevel() { return level; }
    public void setLevel(int level) { this.level = level; }

    public double getMaxHp() { return maxHp; }
    public void setMaxHp(double maxHp) { this.maxHp = maxHp; }

    public double getCurrentHp() { return currentHp; }
    public void setCurrentHp(double currentHp) { this.currentHp = currentHp; }

    public double getDefense() { return defense; }
    public void setDefense(double defense) { this.defense = defense; }

    public double getAttack() { return attack; }
    public void setAttack(double attack) { this.attack = attack; }

    public double getMoveSpeed() { return moveSpeed; }
    public void setMoveSpeed(double moveSpeed) { this.moveSpeed = moveSpeed; }

    public double getExperience() { return experience; }
    public void setExperience(int experience) { this.experience = experience; }

    public boolean isBoss() { return boss; }
    public void setBoss(boolean boss) { this.boss = boss; }

    public double getAccuracy() { return accuracy; }
    public void setAccuracy(double accuracy) { this.accuracy = accuracy; }

    public double getEvasion() { return evasion; }
    public void setEvasion(double evasion) { this.evasion = evasion; }
}
