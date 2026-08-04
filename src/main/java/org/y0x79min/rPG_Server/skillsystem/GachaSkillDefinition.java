package org.y0x79min.rPG_Server.skillsystem;

import java.util.function.IntFunction;

public class GachaSkillDefinition {
    private final String id;
    private final String name;
    private final GachaGrade grade;
    private final IntFunction<String> tooltipProvider;

    public GachaSkillDefinition(String id, String name, GachaGrade grade, IntFunction<String> tooltipProvider) {
        this.id = id;
        this.name = name;
        this.grade = grade;
        this.tooltipProvider = tooltipProvider;
    }

    public String id() {
        return id;
    }

    public String name() {
        return name;
    }

    public GachaGrade grade() {
        return grade;
    }

    public String tooltip(int level) {
        return tooltipProvider.apply(level);
    }
}