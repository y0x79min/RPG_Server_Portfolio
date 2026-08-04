package org.y0x79min.rPG_Server.enhanced;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.object.ObjectContents;
import org.bukkit.Material;
import org.y0x79min.rPG_Server.PlayerState;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class DedicatedEnhanceResource {

    public static final int MAX_AMOUNT = Integer.MAX_VALUE;
    public static final List<EnhanceInfo.Res> ORDER = List.of(
            EnhanceInfo.Res.LEATHER,
            EnhanceInfo.Res.WOOD,
            EnhanceInfo.Res.STONE,
            EnhanceInfo.Res.COPPER,
            EnhanceInfo.Res.IRON,
            EnhanceInfo.Res.GOLD,
            EnhanceInfo.Res.DIAMOND,
            EnhanceInfo.Res.NETHER
    );

    private DedicatedEnhanceResource() {
    }

    public static EnumMap<EnhanceInfo.Res, Integer> newMap() {
        EnumMap<EnhanceInfo.Res, Integer> map = new EnumMap<>(EnhanceInfo.Res.class);
        for (EnhanceInfo.Res res : ORDER) {
            map.put(res, 0);
        }
        return map;
    }

    public static int get(PlayerState state, EnhanceInfo.Res res) {
        if (state == null || res == null) return 0;
        return Math.max(0, state.getDedicatedEnhanceResources().getOrDefault(res, 0));
    }

    public static boolean add(PlayerState state, EnhanceInfo.Res res, int amount) {
        if (state == null || res == null || amount <= 0) return false;
        Map<EnhanceInfo.Res, Integer> map = state.getDedicatedEnhanceResources();
        int current = Math.max(0, map.getOrDefault(res, 0));
        if ((long) current + amount > MAX_AMOUNT) return false;
        map.put(res, current + amount);
        return true;
    }

    public static boolean take(PlayerState state, EnhanceInfo.Res res, int amount) {
        if (state == null || res == null) return false;
        if (amount <= 0) return true;
        Map<EnhanceInfo.Res, Integer> map = state.getDedicatedEnhanceResources();
        int current = Math.max(0, map.getOrDefault(res, 0));
        if (current < amount) return false;
        map.put(res, current - amount);
        return true;
    }

    public static Material material(EnhanceInfo.Res res) {
        return switch (res) {
            case LEATHER -> Material.LEATHER;
            case WOOD -> Material.OAK_LOG;
            case STONE -> Material.SMOOTH_STONE;
            case COPPER -> Material.COPPER_INGOT;
            case IRON -> Material.IRON_INGOT;
            case GOLD -> Material.GOLD_INGOT;
            case DIAMOND -> Material.DIAMOND;
            case NETHER -> Material.NETHERITE_INGOT;
        };
    }

    public static String displayName(EnhanceInfo.Res res) {
        return res == null ? "자원" : res.matKo;
    }

    public static Component sprite(EnhanceInfo.Res res) {
        return switch (res) {
            case WOOD -> blockSprite("block/oak_log");
            case STONE -> blockSprite("block/smooth_stone");
            case COPPER -> itemSprite("item/copper_ingot");
            case IRON -> itemSprite("item/iron_ingot");
            case GOLD -> itemSprite("item/gold_ingot");
            case DIAMOND -> itemSprite("item/diamond");
            case NETHER -> itemSprite("item/netherite_ingot");
            case LEATHER -> itemSprite("item/leather");
        };
    }

    public static Component netherStarSprite() {
        return itemSprite("item/nether_star");
    }

    public static Component resourceSpritesCommaSeparated() {
        Component result = Component.empty();
        for (int i = 0; i < ORDER.size(); i++) {
            if (i > 0) {
                result = result.append(Component.text(", ", NamedTextColor.GRAY));
            }
            result = result.append(sprite(ORDER.get(i)));
        }
        return result;
    }

    public static EnhanceInfo.Res fromMaterial(Material material) {
        if (material == null) return null;
        for (EnhanceInfo.Res res : ORDER) {
            if (res.matches(material)) return res;
        }
        return null;
    }

    private static Component atlasSprite(String atlas, String spritePath) {
        return Component.object(ObjectContents.sprite(
                Key.key("minecraft", atlas),
                Key.key("minecraft", spritePath)
        )).color(NamedTextColor.WHITE);
    }

    private static Component blockSprite(String spritePath) {
        return atlasSprite("blocks", spritePath);
    }

    private static Component itemSprite(String spritePath) {
        return atlasSprite("items", spritePath.toLowerCase(Locale.ROOT));
    }
}
