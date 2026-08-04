package org.y0x79min.rPG_Server.skillsystem;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

public class GachaSkillRegistry {

        private final Map<String, GachaSkillDefinition> definitions = new LinkedHashMap<>();
        private final Map<GachaGrade, List<GachaSkillDefinition>> byGrade = new EnumMap<>(GachaGrade.class);

        public GachaSkillRegistry() {
                for (GachaGrade grade : GachaGrade.values()) {
                        byGrade.put(grade, new ArrayList<>());
                }

                register(new GachaSkillDefinition(
                                "gacha.c.strong_body",
                                "튼튼한 신체",
                                GachaGrade.C,
                                level -> {
                                        if (level <= 0) {
                                                return "§f튼튼한 신체"
                                                                + "\n§7획득 효과: §fHP §a+"
                                                                + fmt(GachaSkillEffects.strongBodyHealth(1))
                                                                + "\n§f체력 재생 §a+"
                                                                + fmt(GachaSkillEffects.strongBodyHpRegen(1))
                                                                + "\n§f방어력 §a+"
                                                                + fmt(GachaSkillEffects.strongBodyDefense(1));
                                        }

                                        return currentNext("튼튼한 신체", level,
                                                        "HP §a+" + fmt(GachaSkillEffects.strongBodyHealth(level))
                                                                        + "\n§f체력 재생 §a+"
                                                                        + fmt(GachaSkillEffects
                                                                                        .strongBodyHpRegen(level))
                                                                        + "\n§f방어력 §a+"
                                                                        + fmt(GachaSkillEffects
                                                                                        .strongBodyDefense(level)),
                                                        "HP §a+" + fmt(GachaSkillEffects.strongBodyHealth(level + 1))
                                                                        + "\n§f체력 재생 §a+"
                                                                        + fmt(GachaSkillEffects
                                                                                        .strongBodyHpRegen(level + 1))
                                                                        + "\n§f방어력 §a+" + fmt(GachaSkillEffects
                                                                                        .strongBodyDefense(level + 1)));
                                }));

                register(simpleStatSkill("gacha.c.accuracy", "명중 훈련", GachaGrade.C, "명중",
                                GachaSkillEffects::accuracyTraining));
                register(simpleStatSkill("gacha.c.evasion", "회피 훈련", GachaGrade.C, "회피",
                                GachaSkillEffects::evasionTraining));
                register(simpleStatSkill("gacha.c.attackPercent", "전투 경험", GachaGrade.C, "공격력 퍼센트",
                                GachaSkillEffects::attackPercentTraining));
                register(simpleStatSkill("gacha.c.moveSpeed", "빠른 걸음", GachaGrade.C, "이동 속도",
                                GachaSkillEffects::moveSpeedTraining));
                register(simpleStatSkill("gacha.c.attackSpeed", "빠른 손놀림", GachaGrade.C, "공격 속도",
                                GachaSkillEffects::attackSpeedTraining));

                register(new GachaSkillDefinition(
                                "gacha.b.mana_resonance",
                                "마나 공명",
                                GachaGrade.B,
                                level -> {
                                        if (level <= 0) {
                                                return "§f마나 공명"
                                                                + "\n§7획득 효과: §fMP §a+"
                                                                + fmt(GachaSkillEffects.manaResonanceMaxMana(1))
                                                                + "\n§f마나 재생 §a+"
                                                                + fmt(GachaSkillEffects.manaResonanceManaRegen(1))
                                                                + "\n§f최대 마나 §a200§f당 스킬 피해 §a+1%";
                                        }

                                        return currentNext("마나 공명", level,
                                                        "MP §a+" + fmt(GachaSkillEffects.manaResonanceMaxMana(level))
                                                                        + "\n§f마나 재생 §a+"
                                                                        + fmt(GachaSkillEffects
                                                                                        .manaResonanceManaRegen(level))
                                                                        + "\n§f최대 마나 §a200§f당 스킬 피해 §a+1%",
                                                        "MP §a+" + fmt(GachaSkillEffects
                                                                        .manaResonanceMaxMana(level + 1))
                                                                        + "\n§f마나 재생 §a+"
                                                                        + fmt(GachaSkillEffects.manaResonanceManaRegen(
                                                                                        level + 1))
                                                                        + "\n§f최대 마나 §a200§f당 스킬 피해 §a+1%");
                                }));

                register(new GachaSkillDefinition(
                                "gacha.a.teleport",
                                "텔레포트",
                                GachaGrade.B,
                                level -> {
                                        double curMana = GachaSkillEffects.teleportMana(level);
                                        double nextMana = GachaSkillEffects.teleportMana(level + 1);
                                        double curRange = GachaSkillEffects.teleportRange(level);
                                        double nextRange = GachaSkillEffects.teleportRange(level + 1);

                                        if (level <= 0) {
                                                return "§b텔레포트"
                                                                + "\n§7웅크린 상태로 점프 시 순간이동"
                                                                + "\n§8획득 시 사거리 " + oneDecimal(curRange) + "칸 텔레포트"
                                                                + "\n§fMP §b" + fmt(curMana);
                                        }

                                        if (level >= 10) {
                                                return "§b텔레포트"
                                                                + "\n§6§lMAX"
                                                                + "\n§7현재 레벨: §f사거리 §a" + oneDecimal(curRange) + "칸"
                                                                + "\n§fMP §b" + fmt(curMana);
                                        }

                                        return "§b텔레포트"
                                                        + "\n§7웅크린 상태로 점프 시 순간이동"
                                                        + "\n§7현재 레벨: §f사거리 §a" + oneDecimal(curRange) + "칸"
                                                        + "\n§fMP §b" + fmt(curMana)
                                                        + "\n\n§7다음 레벨: §f사거리 §a" + oneDecimal(nextRange) + "칸"
                                                        + "\n§fMP §b" + fmt(nextMana);
                                }));

                register(weaponMastery("gacha.b.sword_mastery", "검 트레이닝", GachaGrade.B, "검"));
                register(weaponMastery("gacha.b.bow_mastery", "활 트레이닝", GachaGrade.B, "활"));
                register(weaponMastery("gacha.b.wand_mastery", "완드 트레이닝", GachaGrade.B, "완드"));
                register(weaponMastery("gacha.b.spear_mastery", "창 트레이닝", GachaGrade.B, "창"));
                register(weaponMastery("gacha.b.shield_mastery", "방패 트레이닝", GachaGrade.B, "방패"));
                register(weaponMastery("gacha.b.mace_mastery", "철퇴 트레이닝", GachaGrade.B, "철퇴"));

                register(new GachaSkillDefinition(
                                "gacha.a.double_jump",
                                "더블 점프",
                                GachaGrade.A,
                                level -> {
                                        double curMana = GachaSkillEffects.doubleJumpMana(level);
                                        double nextMana = GachaSkillEffects.doubleJumpMana(level + 1);

                                        if (level <= 0) {
                                                return "§b더블 점프"
                                                                + "\n§7공중에서 1회 추가 점프"
                                                                + "\n§7스킬 레벨 5 이상 달성 시 공중에서 2회 추가 점프"
                                                                + "\n§7펫 라이딩 중에도 사용 가능"
                                                                + "\n\n§7사용 마나: §fMP §b" + fmt(curMana);
                                        }

                                        if (level >= 10) {
                                                return "§b더블 점프"
                                                                + "\n§6§lMAX"
                                                                + "\n§7공중에서 1회 추가 점프"
                                                                + "\n§7스킬 레벨 5 이상 달성 시 공중에서 2회 추가 점프"
                                                                + "\n§7펫 라이딩 중에도 사용 가능"
                                                                + "\n§7현재 레벨: §fMP §b" + fmt(curMana);
                                        }

                                        return "§b더블 점프"
                                                        + "\n§7공중에서 1회 추가 점프"
                                                        + "\n§7스킬 레벨 5 이상 달성 시 공중에서 2회 추가 점프"
                                                        + "\n§7펫 라이딩 중에도 사용 가능"
                                                        + "\n§7현재 레벨: §fMP §b" + fmt(curMana)
                                                        + "\n\n§7다음 레벨: §fMP §b" + fmt(nextMana)
                                                        + "\n§7더블 점프 추진력 증가";
                                }));

                register(new GachaSkillDefinition(
                                "gacha.a.attack",
                                "근력 트레이닝",
                                GachaGrade.A,
                                level -> {
                                        if (level <= 0) {
                                                return "§f근력 트레이닝"
                                                                + "\n§7획득 효과: §f공격력 §a+"
                                                                + fmt(GachaSkillEffects.attackFlat(1))
                                                                + "\n§f플레이어 레벨 당 공격력 §a"
                                                                + fmt(GachaSkillEffects.attackPerPlayerLevel(1))
                                                                + "§f 증가";
                                        }

                                        return currentNext("근력 트레이닝", level,
                                                        "공격력 §a+" + fmt(GachaSkillEffects.attackFlat(level))
                                                                        + "\n§f플레이어 레벨 당 공격력 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .attackPerPlayerLevel(level))
                                                                        + "§f 증가",
                                                        "공격력 §a+" + fmt(GachaSkillEffects.attackFlat(level + 1))
                                                                        + "\n§f플레이어 레벨 당 공격력 §a"
                                                                        + fmt(GachaSkillEffects.attackPerPlayerLevel(
                                                                                        level + 1))
                                                                        + "§f 증가");
                                }));

                register(new GachaSkillDefinition(
                                "gacha.a.crit",
                                "급소 탐색",
                                GachaGrade.A,
                                level -> {
                                        if (level <= 0) {
                                                return "§f급소 탐색"
                                                                + "\n§7획득 효과: §f치명타 확률 §a+"
                                                                + fmt(GachaSkillEffects.critChance(1))
                                                                + ", §f치명타 피해 §a+"
                                                                + fmt(GachaSkillEffects.critDamage(1))
                                                                + "\n§f100%가 넘는 치명타 확률 5%당 치명타 피해 §a"
                                                                + fmt(GachaSkillEffects
                                                                                .critOverflowDamagePerFivePercent(1))
                                                                + "%§f 증가";
                                        }

                                        return currentNext("급소 탐색", level,
                                                        "치명타 확률 §a+" + fmt(GachaSkillEffects.critChance(level))
                                                                        + ", §f치명타 피해 §a+"
                                                                        + fmt(GachaSkillEffects.critDamage(level))
                                                                        + "\n§f100% 초과 치명타 확률 5%당 치명타 피해 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .critOverflowDamagePerFivePercent(
                                                                                                        level))
                                                                        + "%§f 증가",
                                                        "치명타 확률 §a+" + fmt(GachaSkillEffects.critChance(level + 1))
                                                                        + ", §f치명타 피해 §a+"
                                                                        + fmt(GachaSkillEffects.critDamage(level + 1))
                                                                        + "\n§f100% 초과 치명타 확률 5%당 치명타 피해 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .critOverflowDamagePerFivePercent(
                                                                                                        level + 1))
                                                                        + "%§f 증가");
                                }));

                register(new GachaSkillDefinition(
                                "gacha.a.Damage",
                                "공격 훈련",
                                GachaGrade.A,
                                level -> {
                                        if (level <= 0) {
                                                return "§f공격 훈련"
                                                                + "\n§7획득 효과: §f최소 데미지 §a+"
                                                                + fmt(GachaSkillEffects.minDamage(1))
                                                                + ", §f최대 데미지 §a+" + fmt(GachaSkillEffects.maxDamage(1))
                                                                + "\n§f초과 최소 데미지 1%당 공격력 §a"
                                                                + fmt(GachaSkillEffects.attackPerOverflowMinDamage(1))
                                                                + "§f 증가";
                                        }

                                        return currentNext("공격 훈련", level,
                                                        "최소 데미지 §a+" + fmt(GachaSkillEffects.minDamage(level))
                                                                        + ", §f최대 데미지 §a+"
                                                                        + fmt(GachaSkillEffects.maxDamage(level))
                                                                        + "\n§f초과 최소 데미지 1%당 공격력 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .attackPerOverflowMinDamage(
                                                                                                        level))
                                                                        + "§f 증가",
                                                        "최소 데미지 §a+" + fmt(GachaSkillEffects.minDamage(level + 1))
                                                                        + ", §f최대 데미지 §a+"
                                                                        + fmt(GachaSkillEffects.maxDamage(level + 1))
                                                                        + "\n§f초과 최소 데미지 1%당 공격력 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .attackPerOverflowMinDamage(
                                                                                                        level + 1))
                                                                        + "§f 증가");
                                }));

                register(new GachaSkillDefinition(
                                "gacha.a.extraOre",
                                "채광 숙련",
                                GachaGrade.A,
                                level -> {
                                        if (level <= 0) {
                                                return "§f채광 숙련"
                                                                + "\n§7획득 효과: §f추가 광물 확률 §a+"
                                                                + fmt(GachaSkillEffects.extraOreChance(1))
                                                                + "%§f, 추가 광물 개수 §a+"
                                                                + fmt(GachaSkillEffects.extraOreAmount(1)) + "개"
                                                                + "\n§f100%가 넘는 추가 광물 확률 5%당 추가 광물 개수 §a"
                                                                + fmt(GachaSkillEffects
                                                                                .extraOreOverflowAmountPerFivePercent(
                                                                                                1))
                                                                + "§f개 증가";
                                        }

                                        return currentNext("채광 숙련", level,
                                                        "추가 광물 확률 §a+" + fmt(GachaSkillEffects.extraOreChance(level))
                                                                        + "%§f, 추가 광물 개수 §a+"
                                                                        + fmt(GachaSkillEffects.extraOreAmount(level))
                                                                        + "개"
                                                                        + "\n§f100% 초과 추가 광물 확률 5%당 추가 광물 개수 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .extraOreOverflowAmountPerFivePercent(
                                                                                                        level))
                                                                        + "§f개 증가",
                                                        "추가 광물 확률 §a+" + fmt(
                                                                        GachaSkillEffects.extraOreChance(level + 1))
                                                                        + "%§f, 추가 광물 개수 §a+"
                                                                        + fmt(GachaSkillEffects
                                                                                        .extraOreAmount(level + 1))
                                                                        + "개"
                                                                        + "\n§f100% 초과 추가 광물 확률 5%당 추가 광물 개수 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .extraOreOverflowAmountPerFivePercent(
                                                                                                        level + 1))
                                                                        + "§f개 증가");
                                }));

                register(new GachaSkillDefinition(
                                "gacha.a.exp",
                                "빠른 학습",
                                GachaGrade.A,
                                level -> {
                                        if (level <= 0) {
                                                return "§f빠른 학습"
                                                                + "\n§7획득 효과: §f경험치 획득량 §a+"
                                                                + fmt(GachaSkillEffects.expFlat(1)) + "%§f 증가"
                                                                + "\n§f플레이어 레벨 당 경험치 획득량 §a"
                                                                + fmt(GachaSkillEffects.expPerPlayerLevel(1))
                                                                + "%§f 증가";
                                        }

                                        return currentNext("빠른 학습", level,
                                                        "경험치 획득량 §a+" + fmt(GachaSkillEffects.expFlat(level)) + "%§f 증가"
                                                                        + "\n§f플레이어 레벨 당 경험치 획득량 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .expPerPlayerLevel(level))
                                                                        + "%§f 증가",
                                                        "경험치 획득량 §a+" + fmt(GachaSkillEffects.expFlat(level + 1))
                                                                        + "%§f 증가"
                                                                        + "\n§f플레이어 레벨 당 경험치 획득량 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .expPerPlayerLevel(level + 1))
                                                                        + "%§f 증가");
                                }));

                register(new GachaSkillDefinition(
                                "gacha.s.sword_master",
                                "오러 마스터",
                                GachaGrade.S,
                                level -> {
                                        if (level <= 0) {
                                                return "§f오러 마스터"
                                                                + "\n§7획득 효과: §f기본 공격 시 §a" + auraMasterChanceText(1)
                                                                + "%§f 확률로 오러 발사"
                                                                + "\n§f총 오러 피해 §a"
                                                                + fmt(GachaSkillEffects
                                                                                .swordMasterTotalDamagePercent(1))
                                                                + "%"
                                                                + "\n§f1회당 피해 §a"
                                                                + fmt(GachaSkillEffects.swordMasterDamagePercent(1))
                                                                + "%"
                                                                + "\n§f발사 횟수 §a" + auraMasterShotCount(1) + "회"
                                                                + "\n§f오러 사거리 §a"
                                                                + fmt(GachaSkillEffects.swordMasterRange(1)) + "칸";
                                        }

                                        return currentNext("오러 마스터", GachaGrade.S, level,
                                                        "쿨타임을 다 채운 기본 공격 시 발동"
                                                                        + "\n§f발동 확률 §a" + auraMasterChanceText(level)
                                                                        + "%"
                                                                        + "\n§f총 오러 피해 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .swordMasterTotalDamagePercent(
                                                                                                        level))
                                                                        + "%"
                                                                        + "\n§f1회당 피해 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .swordMasterDamagePercent(
                                                                                                        level))
                                                                        + "%"
                                                                        + "\n§f발사 횟수 §a" + auraMasterShotCount(level)
                                                                        + "회"
                                                                        + "\n§f사거리 §a"
                                                                        + fmt(GachaSkillEffects.swordMasterRange(level))
                                                                        + "칸",
                                                        ""
                                                                        + "\n§f발동 확률 §a"
                                                                        + auraMasterChanceText(level + 1) + "%"
                                                                        + "\n§f총 오러 피해 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .swordMasterTotalDamagePercent(
                                                                                                        level + 1))
                                                                        + "%"
                                                                        + "\n§f1회당 피해 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .swordMasterDamagePercent(
                                                                                                        level + 1))
                                                                        + "%"
                                                                        + "\n§f발사 횟수 §a"
                                                                        + auraMasterShotCount(level + 1) + "회"
                                                                        + "\n§f사거리 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .swordMasterRange(level + 1))
                                                                        + "칸");
                                }));

                register(new GachaSkillDefinition(
                                "gacha.s.fairy_arrow",
                                "요정 화살",
                                GachaGrade.S,
                                level -> {
                                        if (level <= 0) {
                                                return "§f요정 화살"
                                                                + "\n§7획득 효과: §f피해를 줄 때 §a"
                                                                + fmt(GachaSkillEffects.fairyArrowChance(1)) + "%§f 확률로"
                                                                + "\n§f플레이어 기준 §a"
                                                                + GachaSkillEffects.fairyArrowSearchRange()
                                                                + "칸§f 범위 적 추격"
                                                                + "\n§f요정 화살 피해 §a"
                                                                + fmt(GachaSkillEffects.fairyArrowDamagePercent(1))
                                                                + "%"
                                                                + "\n§f튕김 횟수 §a"
                                                                + GachaSkillEffects.fairyArrowBounceCount(1) + "회";
                                        }

                                        return currentNext("요정 화살", GachaGrade.S, level,
                                                        "피해 시 발동 확률 §a" + fmt(GachaSkillEffects.fairyArrowChance(level))
                                                                        + "%"
                                                                        + "\n§f피해 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .fairyArrowDamagePercent(level))
                                                                        + "%"
                                                                        + "\n§f튕김 횟수 §a"
                                                                        + GachaSkillEffects.fairyArrowBounceCount(level)
                                                                        + "회",
                                                        "피해 시 발동 확률 §a" + fmt(
                                                                        GachaSkillEffects.fairyArrowChance(level + 1))
                                                                        + "%"
                                                                        + "\n§f피해 §a"
                                                                        + fmt(GachaSkillEffects.fairyArrowDamagePercent(
                                                                                        level + 1))
                                                                        + "%"
                                                                        + "\n§f튕김 횟수 §a"
                                                                        + GachaSkillEffects.fairyArrowBounceCount(
                                                                                        level + 1)
                                                                        + "회");
                                }));

                register(new GachaSkillDefinition(
                                "gacha.s.chain_lightning",
                                "연쇄 번개",
                                GachaGrade.S,
                                level -> {
                                        if (level <= 0) {
                                                return "§f연쇄 번개"
                                                                + "\n§7획득 효과: §f피해를 줄 때 §a"
                                                                + fmt(GachaSkillEffects.chainLightningTriggerChance(1))
                                                                + "%§f 확률로"
                                                                + "\n§f번개 피해 §a"
                                                                + fmt(GachaSkillEffects.chainLightningDamagePercent(1,
                                                                                1))
                                                                + "%"
                                                                + "\n§f연쇄될 때마다 직전 번개보다 §a10%§f 강해짐"
                                                                + "\n§f이후 §a"
                                                                + fmt(GachaSkillEffects.chainLightningContinueChance(1))
                                                                + "%§f 확률로 추가 연쇄"
                                                                + "\n§f최대 §a"
                                                                + GachaSkillEffects.chainLightningMaxStrikes(1) + "회";
                                        }

                                        return currentNext("연쇄 번개", GachaGrade.S, level,
                                                        "피해 시 발동 확률 §a" + fmt(GachaSkillEffects
                                                                        .chainLightningTriggerChance(level)) + "%"
                                                                        + "\n§f번개 피해 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .chainLightningDamagePercent(
                                                                                                        level, 1))
                                                                        + "%"
                                                                        + "\n§f연쇄마다 피해 증가 §a10%"
                                                                        + "\n§f추가 연쇄 확률 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .chainLightningContinueChance(
                                                                                                        level))
                                                                        + "%"
                                                                        + "\n§f최대 발동 §a"
                                                                        + GachaSkillEffects.chainLightningMaxStrikes(
                                                                                        level)
                                                                        + "회",
                                                        "피해 시 발동 확률 §a" + fmt(GachaSkillEffects
                                                                        .chainLightningTriggerChance(level + 1)) + "%"
                                                                        + "\n§f번개 피해 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .chainLightningDamagePercent(
                                                                                                        level + 1, 1))
                                                                        + "%"
                                                                        + "\n§f연쇄마다 피해 증가 §a10%"
                                                                        + "\n§f추가 연쇄 확률 §a"
                                                                        + fmt(GachaSkillEffects
                                                                                        .chainLightningContinueChance(
                                                                                                        level + 1))
                                                                        + "%"
                                                                        + "\n§f최대 발동 §a"
                                                                        + GachaSkillEffects.chainLightningMaxStrikes(
                                                                                        level + 1)
                                                                        + "회");
                                }));
        }

        private GachaSkillDefinition simpleStatSkill(String id, String name, GachaGrade grade, String statName,
                        java.util.function.IntToDoubleFunction value) {
                return new GachaSkillDefinition(
                                id,
                                name,
                                grade,
                                level -> {
                                        if (level <= 0) {
                                                return "§f" + name + "\n§7획득 효과: §f" + statName + " §a+"
                                                                + fmt(value.applyAsDouble(1));
                                        }

                                        return currentNext(name, level,
                                                        statName + " §a+" + fmt(value.applyAsDouble(level)),
                                                        statName + " §a+" + fmt(value.applyAsDouble(level + 1)));
                                });
        }

        private GachaSkillDefinition weaponMastery(String id, String name, GachaGrade grade, String weaponName) {
                return new GachaSkillDefinition(
                                id,
                                name,
                                grade,
                                level -> {
                                        if (level <= 0) {
                                                return "§f" + name
                                                                + "\n§7" + weaponName + " 착용 시 최소/최대 데미지 증가"
                                                                + "\n§7획득 효과: §f최소/최대 데미지 §a+"
                                                                + fmt(GachaSkillEffects.weaponMasteryDamagePercent(1))
                                                                + "%";
                                        }

                                        return currentNext(name, level,
                                                        weaponName + " 착용 시 최소/최대 데미지 §a+" + fmt(GachaSkillEffects
                                                                        .weaponMasteryDamagePercent(level)) + "%",
                                                        weaponName + " 착용 시 최소/최대 데미지 §a+" + fmt(GachaSkillEffects
                                                                        .weaponMasteryDamagePercent(level + 1)) + "%");
                                });
        }

        private static String currentNext(String name, int level, String current, String next) {
                return "§f" + name
                                + "\n§7현재 레벨: §f" + current
                                + "\n\n§7다음 레벨: §f" + next;
        }

        private static String currentNext(String name, GachaGrade grade, int level, String current, String next) {
                if (level >= maxLevel(grade)) {
                        return "§f" + name
                                        + "\n§6§lMAX"
                                        + "\n§7현재 레벨: §f" + current;
                }

                return currentNext(name, level, current, next);
        }

        private static int maxLevel(GachaGrade grade) {
                return switch (grade) {
                        case C -> 30;
                        case B -> 20;
                        case A, S -> 10;
                };
        }

        private static String oneDecimal(double value) {
                return String.format(Locale.US, "%.1f", value);
        }

        private static String fmt(double value) {
                if (Math.abs(value - Math.round(value)) < 0.0000001) {
                        return String.valueOf((long) Math.round(value));
                }

                return String.format(Locale.US, "%.2f", value)
                                .replaceAll("0+$", "")
                                .replaceAll("\\.$", "");
        }

        private static String auraMasterChanceText(int level) {
                return fmt(GachaSkillEffects.swordMasterChance(level));
        }

        private static int auraMasterShotCount(int level) {
                return GachaSkillEffects.swordMasterShotCount(level);
        }

        private void register(GachaSkillDefinition definition) {
                definitions.put(definition.id(), definition);
                byGrade.get(definition.grade()).add(definition);
        }

        public Collection<GachaSkillDefinition> all() {
                return definitions.values();
        }

        public GachaSkillDefinition get(String id) {
                return definitions.get(id);
        }

        public List<GachaSkillDefinition> getByGrade(GachaGrade grade) {
                return Collections.unmodifiableList(byGrade.getOrDefault(grade, Collections.emptyList()));
        }

        public GachaSkillDefinition rollRandomByGrade(GachaGrade grade) {
                List<GachaSkillDefinition> list = byGrade.getOrDefault(grade, Collections.emptyList());
                if (list.isEmpty()) {
                        throw new IllegalStateException("No gacha skills registered for grade: " + grade);
                }
                return list.get(ThreadLocalRandom.current().nextInt(list.size()));
        }
}
