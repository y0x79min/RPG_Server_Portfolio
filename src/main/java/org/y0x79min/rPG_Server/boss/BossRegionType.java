package org.y0x79min.rPG_Server.boss;

import org.bukkit.entity.EntityType;
import org.bukkit.generator.structure.Structure;

import java.util.HashMap;
import java.util.Map;

public enum BossRegionType {

        // ===== 공격력 =====
        MINESHAFT(
                "일반 폐광",
                "폐광의 매몰자 좀비",
                EntityType.ZOMBIE,
                SoulStat.ATTACK,
                Structure.MINESHAFT
        ),
        SWAMP_HUT(
                "마녀 오두막",
                "늪안개의 마녀",
                EntityType.WITCH,
                SoulStat.ACCURACY,
                Structure.SWAMP_HUT
        ),

        // ===== 공격력 퍼센트 =====
        RUINED_PORTAL(
                "황폐해진 포탈",
                "공허의 엔더맨",
                EntityType.ENDERMAN,
                SoulStat.ATTACK_PERCENT,
                Structure.RUINED_PORTAL,
                Structure.RUINED_PORTAL_DESERT,
                Structure.RUINED_PORTAL_JUNGLE,
                Structure.RUINED_PORTAL_MOUNTAIN,
                Structure.RUINED_PORTAL_OCEAN,
                Structure.RUINED_PORTAL_SWAMP
        ),

        NETHER_FORTRESS(
                "네더요새",
                "지옥의 요새 수호 화염광",
                EntityType.BLAZE,
                SoulStat.SKILL_ATTACK_DAMAGE,
                Structure.FORTRESS
        ),

        BASTION_REMNANT(
                "보루잔해",
                "지옥의 금괴 미치광이",
                EntityType.PIGLIN_BRUTE,
                SoulStat.NORMAL_MONSTER_DAMAGE,
                Structure.BASTION_REMNANT
        ),

        NETHER_FOSSIL(
                "네더 화석",
                "지옥의 해골 용사",
                EntityType.WITHER_SKELETON,
                SoulStat.BASIC_ATTACK_DAMAGE,
                Structure.NETHER_FOSSIL
        ),

        RUINED_PORTAL_NETHER(
                "황폐해진 지옥의 포탈",
                "지옥의 수문장 호글린",
                EntityType.HOGLIN,
                SoulStat.BOSS_MONSTER_DAMAGE,
                Structure.RUINED_PORTAL_NETHER
        ),

        // ===== 최소 데미지 =====
        PILLAGER_OUTPOST(
                "약탈자 전초기지",
                "학살의 약탈자",
                EntityType.VINDICATOR,
                SoulStat.MIN_DAMAGE,
                Structure.PILLAGER_OUTPOST
        ),

        // ===== 최대 데미지 =====
        MANSION(
                "숲 대저택",
                "대저택의 화염술사",
                EntityType.EVOKER,
                SoulStat.MAX_DAMAGE,
                Structure.MANSION
        ),

        // ===== 크리티컬 확률 =====
        MINESHAFT_MESA(
                "메사 폐광",
                "붉은 협곡의 궁수 스켈레톤",
                EntityType.SKELETON,
                SoulStat.CRIT_CHANCE,
                Structure.MINESHAFT_MESA
        ),

        // ===== 크리티컬 데미지 =====
        ANCIENT_CITY(
                "고대 도시",
                "고대 도시의 주인 워든",
                EntityType.WARDEN,
                SoulStat.CRIT_DAMAGE,
                Structure.ANCIENT_CITY
        ),

        // ===== 공속 =====
        IGLOO(
                "이글루",
                "서리의 이글루 베어",
                EntityType.POLAR_BEAR,
                SoulStat.ATTACK_SPEED,
                Structure.IGLOO
        ),

        // ===== 최대 체력 =====
        JUNGLE_PYRAMID(
                "정글 사원",
                "정글의 수호자 크리퍼",
                EntityType.CREEPER,
                SoulStat.MAX_HEALTH,
                Structure.JUNGLE_PYRAMID
        ),

        // ===== 체력 재생 =====
        MONUMENT(
                "해양 기념비",
                "심해의 감시자 가디언",
                EntityType.GUARDIAN,
                SoulStat.HP_REGEN,
                Structure.MONUMENT
        ),

        // ===== 최대 마나 =====
        OCEAN_RUIN(
                "해양 폐허",
                "해양 폐허 속 침수자",
                EntityType.DROWNED,
                SoulStat.MAX_MANA,
                Structure.OCEAN_RUIN_COLD,
                Structure.OCEAN_RUIN_WARM
        ),

        // ===== 마나 재생 =====
        SHIPWRECK(
                "난파선",
                "난파선장 드라운드",
                EntityType.DROWNED,
                SoulStat.MANA_REGEN,
                Structure.SHIPWRECK,
                Structure.SHIPWRECK_BEACHED
        ),

        // ===== 방어력 =====
        VILLAGE(
                "마을",
                "마을의 수호자 아이언 골렘",
                EntityType.IRON_GOLEM,
                SoulStat.DEFENSE,
                Structure.VILLAGE_PLAINS,
                Structure.VILLAGE_DESERT,
                Structure.VILLAGE_SAVANNA,
                Structure.VILLAGE_SNOWY,
                Structure.VILLAGE_TAIGA
        ),

        // ===== 이속 =====
        DESERT_PYRAMID(
                "사막 피라미드",
                "사막왕 허스크",
                EntityType.HUSK,
                SoulStat.MOVE_SPEED,
                Structure.DESERT_PYRAMID
        ),

        // ===== 경험치 획득 =====
        STRONGHOLD(
                "스트롱홀드",
                "균열의 군체 실버피쉬",
                EntityType.SILVERFISH,
                SoulStat.EXP_GAIN,
                Structure.STRONGHOLD
        ),

        // ===== 추가 광물 확률 =====
        TRAIL_RUINS(
                "흔적 유적",
                "유적의 망령 기병",
                EntityType.SKELETON_HORSE,
                SoulStat.EXTRA_ORE_CHANCE,
                Structure.TRAIL_RUINS
        ),

        // ===== 추가 광물 개수 =====
        TRIAL_CHAMBERS(
                "시련의 전당",
                "지하의 추적자 크리킹",
                EntityType.CREAKING,
                SoulStat.EXTRA_ORE_AMOUNT_RANGE,
                Structure.TRIAL_CHAMBERS
        );



    public enum SoulStat {
        BASIC_ATTACK_DAMAGE("일반 공격 데미지"),
        NORMAL_MONSTER_DAMAGE("일반 몬스터 데미지"),
        SKILL_ATTACK_DAMAGE("스킬 추가 데미지"),
        BOSS_MONSTER_DAMAGE("보스 추가 데미지"),
        ACCURACY("명중"),
        ATTACK("공격력"),
        ATTACK_PERCENT("공격력%"),
        CRIT_CHANCE("크리티컬 확률"),
        CRIT_DAMAGE("크리티컬 추가 데미지"),
        MIN_DAMAGE("최소 데미지"),
        MAX_DAMAGE("최대 데미지"),
        MOVE_SPEED("이동 속도"),
        ATTACK_SPEED("공격 속도"),
        MAX_HEALTH("최대 체력"),
        DEFENSE("방어력"),
        HP_REGEN("체력 재생"),
        MAX_MANA("최대 마나"),
        MANA_REGEN("마나 재생"),
        EXP_GAIN("경험치 획득"),
        EXTRA_ORE_CHANCE("추가 광물 확률"),
        EXTRA_ORE_AMOUNT_RANGE("추가 광물 개수 범위");

        private final String ko;
        SoulStat(String ko) { this.ko = ko; }
        public String ko() { return ko; }
    }

    private final String displayNameKo;
    private final String bossTitleKo;
    private final EntityType defaultBossType;
    private final SoulStat soulStat;
    private final Structure[] structures;

    BossRegionType(String displayNameKo,
                   String bossTitleKo,
                   EntityType defaultBossType,
                   SoulStat soulStat,
                   Structure... structures) {
        this.displayNameKo = displayNameKo;
        this.bossTitleKo = bossTitleKo;
        this.defaultBossType = defaultBossType;
        this.soulStat = soulStat;
        this.structures = structures;
    }

    public String getDisplayNameKo() { return displayNameKo; }
    public String getBossTitleKo() { return bossTitleKo; }
    public EntityType getDefaultBossType() { return defaultBossType; }
    public Structure[] getStructures() { return structures; }

    public SoulStat getSoulStat() { return soulStat; }
    public String getSoulStatKo() { return soulStat.ko(); }

    // Structure → BossRegionType 매핑
    private static final Map<Structure, BossRegionType> BY_STRUCTURE = new HashMap<>();

    static {
        for (BossRegionType type : values()) {
            for (Structure s : type.structures) {
                BY_STRUCTURE.put(s, type);
            }
        }
    }

    public static BossRegionType fromStructure(Structure structure) {
        return BY_STRUCTURE.get(structure);
    }
}
