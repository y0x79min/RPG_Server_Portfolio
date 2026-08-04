package org.y0x79min.rPG_Server.skillsystem;

public enum SkillTier {
    FIRST("1차"),
    SECOND("2차"),
    THIRD("3차");

    private final String displayName;

    SkillTier(String displayName) {
        this.displayName = displayName;
    }

    public String displayName() {
        return displayName;
    }
}
