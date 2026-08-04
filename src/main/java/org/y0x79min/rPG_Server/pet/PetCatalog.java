package org.y0x79min.rPG_Server.pet;

import org.bukkit.DyeColor;
import org.bukkit.entity.*;

import java.util.ArrayList;
import java.util.List;

public final class PetCatalog {

    private PetCatalog() {
    }

    public static List<PetSpeciesDef> create() {
        List<PetSpeciesDef> pets = new ArrayList<>();

        addAll(pets, "turtle", "거북이", EntityType.TURTLE,
                skin("default_turtle", "거북이", EntityType.TURTLE));

        addAll(pets, "sheep", "양", EntityType.SHEEP,
                skin("white_sheep", "흰 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.WHITE);
                    }
                }),
                skin("orange_sheep", "주황 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.ORANGE);
                    }
                }),
                skin("magenta_sheep", "자홍 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.MAGENTA);
                    }
                }),
                skin("light_blue_sheep", "하늘색 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.LIGHT_BLUE);
                    }
                }),
                skin("yellow_sheep", "노란 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.YELLOW);
                    }
                }),
                skin("lime_sheep", "연두 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.LIME);
                    }
                }),
                skin("pink_sheep", "분홍 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.PINK);
                    }
                }),
                skin("gray_sheep", "회색 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.GRAY);
                    }
                }),
                skin("light_gray_sheep", "밝은 회색 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.LIGHT_GRAY);
                    }
                }),
                skin("cyan_sheep", "청록 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.CYAN);
                    }
                }),
                skin("purple_sheep", "보라 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.PURPLE);
                    }
                }),
                skin("blue_sheep", "파란 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.BLUE);
                    }
                }),
                skin("brown_sheep", "갈색 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.BROWN);
                    }
                }),
                skin("green_sheep", "초록 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.GREEN);
                    }
                }),
                skin("red_sheep", "빨간 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.RED);
                    }
                }),
                skin("black_sheep", "검은 양", EntityType.SHEEP, mob -> {
                    if (mob instanceof Sheep sheep) {
                        sheep.setColor(DyeColor.BLACK);
                    }
                }));

        addAll(pets, "normal_panda", "판다", EntityType.PANDA,
                skin("normal_panda", "평범한 판다", EntityType.PANDA, mob -> {
                    if (mob instanceof Panda panda) {
                        panda.setMainGene(Panda.Gene.NORMAL);
                        panda.setHiddenGene(Panda.Gene.NORMAL);
                    }
                }),
                skin("playful_panda", "장난꾸러기 판다", EntityType.PANDA, mob -> {
                    if (mob instanceof Panda panda) {
                        panda.setMainGene(Panda.Gene.PLAYFUL);
                        panda.setHiddenGene(Panda.Gene.PLAYFUL);
                    }
                }),
                skin("lazy_panda", "게으른 판다", EntityType.PANDA, mob -> {
                    if (mob instanceof Panda panda) {
                        panda.setMainGene(Panda.Gene.LAZY);
                        panda.setHiddenGene(Panda.Gene.LAZY);
                    }
                }),
                skin("aggressive_panda", "사나운 판다", EntityType.PANDA, mob -> {
                    if (mob instanceof Panda panda) {
                        panda.setMainGene(Panda.Gene.AGGRESSIVE);
                        panda.setHiddenGene(Panda.Gene.AGGRESSIVE);
                    }
                }),
                skin("worried_panda", "겁쟁이 판다", EntityType.PANDA, mob -> {
                    if (mob instanceof Panda panda) {
                        panda.setMainGene(Panda.Gene.WORRIED);
                        panda.setHiddenGene(Panda.Gene.WORRIED);
                    }
                }),
                skin("weak_panda", "나약한 판다", EntityType.PANDA, mob -> {
                    if (mob instanceof Panda panda) {
                        panda.setMainGene(Panda.Gene.WEAK);
                        panda.setHiddenGene(Panda.Gene.WEAK);
                    }
                }),
                skin("brown_panda", "갈색 판다", EntityType.PANDA, mob -> {
                    if (mob instanceof Panda panda) {
                        panda.setMainGene(Panda.Gene.BROWN);
                        panda.setHiddenGene(Panda.Gene.BROWN);
                    }
                })


        );

        addAll(pets, "ocelot", "오실롯", EntityType.OCELOT,
                skin("ocelot", "오실롯", EntityType.OCELOT));

        addAll(pets, "goat", "염소", EntityType.GOAT,
                skin("goat", "염소", EntityType.GOAT));

        addAll(pets, "fox", "여우", EntityType.FOX,
                skin("red_fox", "붉은 여우", EntityType.FOX, mob -> {
                    if (mob instanceof Fox fox) {
                        fox.setFoxType(Fox.Type.RED);
                    }
                }),
                skin("snow_fox", "북극 여우", EntityType.FOX, mob -> {
                    if (mob instanceof Fox fox) {
                        fox.setFoxType(Fox.Type.SNOW);
                    }
                }));

        addAll(pets, "rabbit", "토끼", EntityType.RABBIT,
                skin("brown_rabbit", "갈색 토끼", EntityType.RABBIT, mob -> {
                    if (mob instanceof Rabbit rabbit) {
                        rabbit.setRabbitType(Rabbit.Type.BROWN);
                    }
                }),
                skin("white_rabbit", "흰 토끼", EntityType.RABBIT, mob -> {
                    if (mob instanceof Rabbit rabbit) {
                        rabbit.setRabbitType(Rabbit.Type.WHITE);
                    }
                }),
                skin("black_rabbit", "검은 토끼", EntityType.RABBIT, mob -> {
                    if (mob instanceof Rabbit rabbit) {
                        rabbit.setRabbitType(Rabbit.Type.BLACK);
                    }
                }),
                skin("black_white_rabbit", "흰얼룩 토끼", EntityType.RABBIT, mob -> {
                    if (mob instanceof Rabbit rabbit) {
                        rabbit.setRabbitType(Rabbit.Type.BLACK_AND_WHITE);
                    }
                }),
                skin("gold_rabbit", "금색 토끼", EntityType.RABBIT, mob -> {
                    if (mob instanceof Rabbit rabbit) {
                        rabbit.setRabbitType(Rabbit.Type.GOLD);
                    }
                }),
                skin("salt_rabbit", "소금색 토끼", EntityType.RABBIT, mob -> {
                    if (mob instanceof Rabbit rabbit) {
                        rabbit.setRabbitType(Rabbit.Type.SALT_AND_PEPPER);
                    }
                })

        );

        addAll(pets, "pig", "돼지", EntityType.PIG,
                skin("temperate_pig", "따뜻한 돼지", EntityType.PIG, mob -> {
                    if (mob instanceof Pig pig) {
                        pig.setVariant(Pig.Variant.TEMPERATE);
                    }
                }),
                skin("cold_pig", "추운 돼지", EntityType.PIG, mob -> {
                    if (mob instanceof Pig pig) {
                        pig.setVariant(Pig.Variant.COLD);
                    }
                }),
                skin("warm_pig", "더운 돼지", EntityType.PIG, mob -> {
                    if (mob instanceof Pig pig) {
                        pig.setVariant(Pig.Variant.WARM);
                    }
                }));

        addAll(pets, "cow", "소", EntityType.COW,
                skin("temperate_cow", "따뜻한 소", EntityType.COW, mob -> {
                    if (mob instanceof Cow cow) {
                        cow.setVariant(Cow.Variant.TEMPERATE);
                    }
                }),
                skin("cold_cow", "추운 소", EntityType.COW, mob -> {
                    if (mob instanceof Cow cow) {
                        cow.setVariant(Cow.Variant.COLD);
                    }
                }),
                skin("warm_cow", "더운 소", EntityType.COW, mob -> {
                    if (mob instanceof Cow cow) {
                        cow.setVariant(Cow.Variant.WARM);
                    }
                })
                );

        addAll(pets, "chicken", "병아리", EntityType.CHICKEN,
                skin("temperate_chicken", "따뜻한 병아리", EntityType.CHICKEN, mob -> {
                    if (mob instanceof Chicken chicken) {
                        chicken.setVariant(Chicken.Variant.TEMPERATE);
                    }
                }),
                skin("cold_chicken", "추운 병아리", EntityType.CHICKEN, mob -> {
                    if (mob instanceof Chicken chicken) {
                        chicken.setVariant(Chicken.Variant.COLD);
                    }
                }),
                skin("warm_chicken", "더운 병아리", EntityType.CHICKEN, mob -> {
                    if (mob instanceof Chicken chicken) {
                        chicken.setVariant(Chicken.Variant.WARM);
                    }
                }));

        addAll(pets, "wolf", "늑대", EntityType.WOLF,
                skin("pale_wolf", "회백색 늑대", EntityType.WOLF, mob -> {
                    if (mob instanceof Wolf wolf) {
                        wolf.setVariant(Wolf.Variant.PALE);
                    }
                }),
                skin("ashen_wolf", "잿빛 늑대", EntityType.WOLF, mob -> {
                    if (mob instanceof Wolf wolf) {
                        wolf.setVariant(Wolf.Variant.ASHEN);
                    }
                }),
                skin("black_wolf", "검은 늑대", EntityType.WOLF, mob -> {
                    if (mob instanceof Wolf wolf) {
                        wolf.setVariant(Wolf.Variant.BLACK);
                    }
                }),
                skin("chestnut_wolf", "밤색 늑대", EntityType.WOLF, mob -> {
                    if (mob instanceof Wolf wolf) {
                        wolf.setVariant(Wolf.Variant.CHESTNUT);
                    }
                }),
                skin("rusty_wolf", "적갈색 늑대", EntityType.WOLF, mob -> {
                    if (mob instanceof Wolf wolf) {
                        wolf.setVariant(Wolf.Variant.RUSTY);
                    }
                }),
                skin("snowy_wolf", "흰 늑대", EntityType.WOLF, mob -> {
                    if (mob instanceof Wolf wolf) {
                        wolf.setVariant(Wolf.Variant.SNOWY);
                    }
                }),
                skin("spotted_wolf", "반점 늑대", EntityType.WOLF, mob -> {
                    if (mob instanceof Wolf wolf) {
                        wolf.setVariant(Wolf.Variant.SPOTTED);
                    }
                }),
                skin("striped_wolf", "줄무늬 늑대", EntityType.WOLF, mob -> {
                    if (mob instanceof Wolf wolf) {
                        wolf.setVariant(Wolf.Variant.STRIPED);
                    }
                }),
                skin("woods_wolf", "숲 늑대", EntityType.WOLF, mob -> {
                    if (mob instanceof Wolf wolf) {
                        wolf.setVariant(Wolf.Variant.WOODS);
                    }
                }));

        addAll(pets, "axolotl", "아홀로틀", EntityType.AXOLOTL,
                skin("lucy_axolotl", "아홀로틀 루시", EntityType.AXOLOTL, mob -> {
                    if (mob instanceof Axolotl axolotl) {
                        axolotl.setVariant(Axolotl.Variant.LUCY);
                    }
                }),
                skin("wild_axolotl", "아홀로틀 야생", EntityType.AXOLOTL, mob -> {
                    if (mob instanceof Axolotl axolotl) {
                        axolotl.setVariant(Axolotl.Variant.WILD);
                    }
                }),
                skin("gold_axolotl", "아홀로틀 금색", EntityType.AXOLOTL, mob -> {
                    if (mob instanceof Axolotl axolotl) {
                        axolotl.setVariant(Axolotl.Variant.GOLD);
                    }
                }),
                skin("cyan_axolotl", "아홀로틀 청록", EntityType.AXOLOTL, mob -> {
                    if (mob instanceof Axolotl axolotl) {
                        axolotl.setVariant(Axolotl.Variant.CYAN);
                    }
                }),
                skin("blue_axolotl", "아홀로틀 파랑", EntityType.AXOLOTL, mob -> {
                    if (mob instanceof Axolotl axolotl) {
                        axolotl.setVariant(Axolotl.Variant.BLUE);
                    }
                }));

        addAll(pets, "cat", "고양이", EntityType.CAT,
                skin("black_cat", "검은 고양이", EntityType.CAT, mob -> {
                    if (mob instanceof Cat cat) {
                        cat.setCatType(Cat.Type.ALL_BLACK);
                    }
                }),
                skin("british_cat", "브리티시 고양이", EntityType.CAT, mob -> {
                    if (mob instanceof Cat cat) {
                        cat.setCatType(Cat.Type.BRITISH_SHORTHAIR);
                    }
                }),
                skin("calico_cat", "칼리코 고양이", EntityType.CAT, mob -> {
                    if (mob instanceof Cat cat) {
                        cat.setCatType(Cat.Type.CALICO);
                    }
                }),
                skin("jellie_cat", "젤리 고양이", EntityType.CAT, mob -> {
                    if (mob instanceof Cat cat) {
                        cat.setCatType(Cat.Type.JELLIE);
                    }
                }),
                skin("persian_cat", "페르시안 고양이", EntityType.CAT, mob -> {
                    if (mob instanceof Cat cat) {
                        cat.setCatType(Cat.Type.PERSIAN);
                    }
                }),
                skin("ragdoll_cat", "랙돌 고양이", EntityType.CAT, mob -> {
                    if (mob instanceof Cat cat) {
                        cat.setCatType(Cat.Type.RAGDOLL);
                    }
                }),
                skin("red_cat", "레드 고양이", EntityType.CAT, mob -> {
                    if (mob instanceof Cat cat) {
                        cat.setCatType(Cat.Type.RED);
                    }
                }),
                skin("siamese_cat", "샴 고양이", EntityType.CAT, mob -> {
                    if (mob instanceof Cat cat) {
                        cat.setCatType(Cat.Type.SIAMESE);
                    }
                }),
                skin("tabby_cat", "태비 고양이", EntityType.CAT, mob -> {
                    if (mob instanceof Cat cat) {
                        cat.setCatType(Cat.Type.TABBY);
                    }
                }),
                skin("tuxedo_cat", "턱시도 고양이", EntityType.CAT, mob -> {
                    if (mob instanceof Cat cat) {
                        cat.setCatType(Cat.Type.BLACK);
                    }
                }),
                skin("white_cat", "하얀 고양이", EntityType.CAT, mob -> {
                    if (mob instanceof Cat cat) {
                        cat.setCatType(Cat.Type.WHITE);
                    }
                })

        );

        addSs(pets, "bat", "박쥐", EntityType.BAT,
                skin("bat", "박쥐", EntityType.BAT));

        addSs(pets, "bee", "벌", EntityType.BEE,
                skin("bee", "벌", EntityType.BEE));

        addSs(pets, "wither", "위더", EntityType.WITHER,
                skin("wither", "위더", EntityType.WITHER));

        addSs(pets, "phantom", "팬텀", EntityType.PHANTOM,
                skin("phantom", "팬텀", EntityType.PHANTOM));

        return List.copyOf(pets);
    }

    private static void addAll(List<PetSpeciesDef> pets, String speciesKey, String displayName, EntityType type, PetSkinDef... skins) {
        for (PetGrade grade : List.of(PetGrade.C, PetGrade.B, PetGrade.A, PetGrade.S)) {
            add(pets, grade, speciesKey, displayName, type, skins);
        }
    }

    private static void addSs(List<PetSpeciesDef> pets, String speciesKey, String displayName, EntityType type, PetSkinDef... skins) {
        add(pets, PetGrade.SS, speciesKey, displayName, type, skins);
    }

    private static void add(List<PetSpeciesDef> pets, PetGrade grade, String speciesKey, String displayName, EntityType type, PetSkinDef... skins) {
        String gradeKey = grade.name().toLowerCase();
        List<PetSkinDef> gradeSkins = new ArrayList<>();

        for (PetSkinDef skin : skins) {
            gradeSkins.add(new PetSkinDef(
                    gradeKey + "." + speciesKey + "." + skin.id(),
                    skin.displayName(),
                    skin.type(),
                    skin.variantApplier()
            ));
        }

        pets.add(new PetSpeciesDef(
                grade,
                gradeKey + "." + speciesKey,
                displayName,
                type,
                List.copyOf(gradeSkins)
        ));
    }

    private static PetSkinDef skin(String id, String displayName, EntityType type) {
        return new PetSkinDef(id, displayName, type, null);
    }

    private static PetSkinDef skin(String id, String displayName, EntityType type, java.util.function.Consumer<Mob> variantApplier) {
        return new PetSkinDef(id, displayName, type, variantApplier);
    }
}
