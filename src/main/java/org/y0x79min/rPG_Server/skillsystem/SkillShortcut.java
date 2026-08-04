package org.y0x79min.rPG_Server.skillsystem;

public enum SkillShortcut {
    L("L"),
    R("R"),
    SL("SL"),
    SR("SR"),
    Q("Q"),
    F("F");

    private final String display;

    SkillShortcut(String display) {
        this.display = display;
    }

    public String display() {
        return display;
    }
}