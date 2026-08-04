package org.y0x79min.rPG_Server.partyquest;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.concurrent.ThreadLocalRandom;

final class EscapePrisonQuest {
    static final String ID = "escape_prison";
    static final String NAME = "탈옥";
    static final int MAX_PLAYERS = 4;
    static final int STAGE_ONE_LAST_FLOOR = 5;
    static final int REQUIRED_LEVEL = 15;
    static final long ENTRY_FEE = 3_000L;
    static final int DAILY_LIMIT = 2;
    static final int TIME_LIMIT_SECONDS = 15 * 60;
    static final int ESCAPE_POINT_GOAL = 40;
    static final int STAGE_ONE_MAX_VINDICATORS = 10;
    static final int STAGE_THREE_MAX_RAVAGERS = 5;
    static final int REWARD_RESOURCE_ROLLS = 6;
    static final int REWARD_RESOURCE_AMOUNT_PER_ROLL = 5;
    static final int REWARD_EXP = 1_000;
    static final String DISPLAY_TAG = "partyquest_display";
    static final int STAGE_TWO_OFFSET_X = 35;
    static final int STAGE_THREE_OFFSET_X = 75;
    static final int STAGE_TWO_CELL_DOOR_REL_X = 0;
    static final int STAGE_TWO_BARS_REL_X = 1;
    static final int STAGE_TWO_EXIT_DOOR_REL_X = 29;

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    private final org.bukkit.NamespacedKey chestKeyItemKey;

    EscapePrisonQuest(org.bukkit.NamespacedKey chestKeyItemKey) {
        this.chestKeyItemKey = chestKeyItemKey;
    }

    void prepareSession(PartyQuestManager.PartyQuestSession session) {
        session.trueDoors.clear();
        for (int floor = 2; floor <= STAGE_ONE_LAST_FLOOR; floor++) {
            session.trueDoors.put(floor, ThreadLocalRandom.current().nextInt(1, 5));
        }
        initializeStageTwoChest(session);
    }

    void generateRoom(PartyQuestManager.RoomSlot slot) {
        generateStageOne(slot);
        generateStageTwo(slot);
        generateStageThree(slot);
    }

    private void generateStageOne(PartyQuestManager.RoomSlot slot) {
        int cx = slot.cx();
        int cy = slot.cy();
        int cz = slot.cz();
        for (int floor = 1; floor <= STAGE_ONE_LAST_FLOOR; floor++) {
            int baseY = cy + (floor - 1) * 7;
            int depth = floor == 1 ? 10 : 5;
            if (floor == 1) {
                fillRoom(slot.world(), cx - 14, baseY, cz - 32, cx + 14, baseY + 6, cz + depth + 2);
            } else {
                fillRoom(slot.world(), cx - 6, baseY, cz - depth - 2, cx + 6, baseY + 6, cz + depth + 2);
            }
            if (floor == 1) {
                for (int x = cx - 12; x <= cx + 12; x++) {
                    for (int y = baseY + 1; y <= baseY + 4; y++) {
                        slot.world().getBlockAt(x, y, cz).setType(Material.GLASS, false);
                    }
                }
                placeDoor(slot.world(), cx, baseY + 1, cz, Material.OAK_DOOR, BlockFace.SOUTH);
                placeDoor(slot.world(), cx, baseY + 1, cz + depth + 1, Material.IRON_DOOR, BlockFace.SOUTH);
                spawnDoorFloorText(slot.world(), cx, baseY, cz + depth + 1, floor);
                placeTrapdoor(slot.world(), cx, baseY + 1, cz + 7, Material.IRON_TRAPDOOR);
                spawnBillboardText(slot.world(), new Location(slot.world(), cx + 0.5, baseY + 2.2, cz + 7.5),
                        "§c파티퀘스트 포기", 1.2f, BlockFace.SOUTH);
                spawnText(slot.world(), new Location(slot.world(), cx + 0.5, baseY + 3.2, cz + depth + 2.5),
                        "§e1층", 2.0f, BlockFace.SOUTH);
            } else {
                Material[] doors = { Material.OAK_DOOR, Material.CHERRY_DOOR, Material.BAMBOO_DOOR,
                        Material.WARPED_DOOR };
                int[] xs = { cx - 3, cx - 1, cx + 1, cx + 3 };
                for (int i = 0; i < xs.length; i++) {
                    placeDoor(slot.world(), xs[i], baseY + 1, cz + depth + 1, doors[i], BlockFace.SOUTH);
                    spawnDoorFloorText(slot.world(), xs[i], baseY, cz + depth + 1, floor);
                }
                placeTrapdoor(slot.world(), cx, baseY + 1, cz - depth, Material.IRON_TRAPDOOR);
                spawnText(slot.world(), new Location(slot.world(), cx + 0.5, baseY + 1.2, cz - depth + 0.5),
                        "§b1층 내려가기", 1.0f, BlockFace.NORTH);
                spawnText(slot.world(), new Location(slot.world(), cx + 0.5, baseY + 3.2, cz + depth + 2.5),
                        "§e" + floor + "층", 2.0f, BlockFace.SOUTH);
            }
        }
    }

    private void generateStageTwo(PartyQuestManager.RoomSlot slot) {
        World w = slot.world();
        int cx = slot.cx() + STAGE_TWO_OFFSET_X;
        int cy = slot.cy();
        int cz = slot.cz();
        fillRoom(w, cx - 15, cy, cz - 16, cx + 30, cy + 11, cz + 17);

        for (int layer = 0; layer < 3; layer++) {
            int y = cy + 1 + layer * 3;
            for (int x = cx - 13; x <= cx - 4; x++) {
                for (int z = cz - 5; z <= cz + 4; z++) {
                    w.getBlockAt(x, y, z).setType(Material.CHEST, false);
                }
            }
            spawnStageTwoLayerLabels(w, cx, y, cz);
        }

        for (int y = cy + 1; y <= cy + 9; y++) {
            w.getBlockAt(cx - 3, y, cz - 5).setType(Material.LADDER, false);
            setFacing(w.getBlockAt(cx - 3, y, cz - 5), BlockFace.WEST);
            w.getBlockAt(cx - 3, y, cz + 4).setType(Material.LADDER, false);
            setFacing(w.getBlockAt(cx - 3, y, cz + 4), BlockFace.WEST);
        }

        for (int z = cz - 15; z <= cz + 16; z++) {
            for (int y = cy + 1; y <= cy + 9; y++) {
                placeConnectedBars(w.getBlockAt(cx + STAGE_TWO_BARS_REL_X, y, z),
                        z > cz - 15, z < cz + 16, false, false);
            }
        }
        placeDoor(w, cx + STAGE_TWO_CELL_DOOR_REL_X, cy + 1, cz, Material.OAK_DOOR, BlockFace.WEST);
        placeDoor(w, cx + STAGE_TWO_BARS_REL_X + 1, cy + 1, cz, Material.OAK_DOOR, BlockFace.EAST);
        placeDoor(w, cx + STAGE_TWO_EXIT_DOOR_REL_X, cy + 1, cz, Material.IRON_DOOR, BlockFace.EAST);
        placeTrapdoor(w, cx - 1, cy + 1, cz, Material.IRON_TRAPDOOR);
        spawnBillboardText(w, new Location(w, cx - 0.5, cy + 2.2, cz + 0.5), "§c파티퀘스트 포기", 1.2f,
                BlockFace.SOUTH);
        spawnText(w, new Location(w, cx + STAGE_TWO_EXIT_DOOR_REL_X + 0.5, cy + 3.2, cz + 0.5), "§a다음단계 문", 1.3f,
                BlockFace.EAST);
    }

    private void generateStageThree(PartyQuestManager.RoomSlot slot) {
        World w = slot.world();
        int cx = slot.cx() + STAGE_THREE_OFFSET_X;
        int cy = slot.cy();
        int cz = slot.cz();
        int safeY = cy + 12;
        fillRoom(w, cx - 9, cy, cz - 9, cx + 9, cy + 17, cz + 9);
        for (int x = cx - 5; x <= cx + 4; x++) {
            for (int z = cz - 7; z <= cz - 5; z++) {
                w.getBlockAt(x, safeY, z).setType(Material.BEDROCK, false);
            }
        }
        w.getBlockAt(cx, safeY + 1, cz - 6).setType(Material.BELL, false);
        placeTrapdoor(w, cx + 4, safeY + 1, cz - 6, Material.IRON_TRAPDOOR);
        spawnBillboardText(w, new Location(w, cx + 4.5, safeY + 2.2, cz - 5.5), "§c파티퀘스트 포기", 1.2f,
                BlockFace.SOUTH);
        for (int x = cx - 5; x <= cx + 4; x++) {
            for (int y = cy + 1; y <= safeY; y++) {
                w.getBlockAt(x, y, cz - 4).setType(Material.LADDER, false);
                setFacing(w.getBlockAt(x, y, cz - 4), BlockFace.SOUTH);
            }
        }
        for (int x = cx - 6; x <= cx - 4; x++) {
            for (int z = cz; z <= cz + 2; z++) {
                w.getBlockAt(x, cy, z).setType(Material.REDSTONE_BLOCK, false);
            }
        }
        for (int x = cx + 4; x <= cx + 6; x++) {
            for (int z = cz; z <= cz + 2; z++) {
                w.getBlockAt(x, cy, z).setType(Material.LAPIS_BLOCK, false);
            }
        }
        placeDoor(w, cx, cy + 1, cz + 8, Material.IRON_DOOR, BlockFace.SOUTH);
        spawnText(w, new Location(w, cx + 0.5, cy + 3.2, cz + 5.9), "§a탈옥 출구", 1.3f,
                BlockFace.SOUTH);
    }

    private void initializeStageTwoChest(PartyQuestManager.PartyQuestSession session) {
        session.stage2Chests.clear();
        int cx = session.slot.cx() + STAGE_TWO_OFFSET_X;
        int cy = session.slot.cy();
        int cz = session.slot.cz();
        int layer = ThreadLocalRandom.current().nextInt(1, 4);
        int col = ThreadLocalRandom.current().nextInt(1, 11);
        int rowIndex = ThreadLocalRandom.current().nextInt(0, 10);
        int x = cx - 14 + col;
        int y = cy + 1 + (layer - 1) * 3;
        int z = cz - 5 + rowIndex;
        session.trueChest = blockKey(x, y, z);
        session.trueChestLayer = layer;
        session.trueChestCol = col;
        session.trueChestRow = String.valueOf((char) ('a' + rowIndex));
        for (int l = 0; l < 3; l++) {
            int yy = cy + 1 + l * 3;
            for (int xx = cx - 13; xx <= cx - 4; xx++) {
                for (int zz = cz - 5; zz <= cz + 4; zz++) {
                    session.stage2Chests.add(blockKey(xx, yy, zz));
                    Block block = session.slot.world().getBlockAt(xx, yy, zz);
                    if (block.getState() instanceof Chest chest) {
                        chest.getBlockInventory().clear();
                    }
                }
            }
        }
        Block trueBlock = session.slot.world().getBlockAt(x, y, z);
        if (trueBlock.getState() instanceof Chest chest) {
            chest.getBlockInventory().setItem(13, stageTwoKeyItem());
        }
    }

    private ItemStack stageTwoKeyItem() {
        ItemStack item = new ItemStack(Material.OMINOUS_TRIAL_KEY);
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("2단계 감옥 탈출 열쇠", NamedTextColor.GOLD).decorate(TextDecoration.BOLD));
        meta.getPersistentDataContainer().set(chestKeyItemKey, PersistentDataType.BYTE, (byte) 1);
        item.setItemMeta(meta);
        return item;
    }

    boolean isStageTwoKey(ItemStack item) {
        if (item == null || item.getType() != Material.OMINOUS_TRIAL_KEY || !item.hasItemMeta()) {
            return false;
        }
        Byte flag = item.getItemMeta().getPersistentDataContainer().get(chestKeyItemKey, PersistentDataType.BYTE);
        return flag != null && flag == (byte) 1;
    }

    private void fillRoom(World w, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    boolean shell = x <= minX + 1 || x >= maxX - 1 || y == minY || y >= maxY - 1
                            || z <= minZ + 1 || z >= maxZ - 1;
                    w.getBlockAt(x, y, z).setType(shell ? Material.BEDROCK : Material.AIR, false);
                }
            }
        }
        for (int x = minX + 3; x <= maxX - 3; x += 5) {
            for (int z = minZ + 3; z <= maxZ - 3; z += 5) {
                w.getBlockAt(x, minY, z).setType(Material.SHROOMLIGHT, false);
                w.getBlockAt(x, maxY - 1, z).setType(Material.SHROOMLIGHT, false);
            }
        }
    }

    private void placeDoor(World w, int x, int y, int z, Material material, BlockFace facing) {
        Block lower = w.getBlockAt(x, y, z);
        Block upper = w.getBlockAt(x, y + 1, z);
        lower.setType(material, false);
        upper.setType(material, false);
        Door bottom = (Door) lower.getBlockData();
        bottom.setHalf(Bisected.Half.BOTTOM);
        bottom.setFacing(facing);
        bottom.setHinge(Door.Hinge.LEFT);
        lower.setBlockData(bottom, false);
        Door top = (Door) upper.getBlockData();
        top.setHalf(Bisected.Half.TOP);
        top.setFacing(facing);
        top.setHinge(Door.Hinge.LEFT);
        upper.setBlockData(top, false);
    }

    private void placeTrapdoor(World w, int x, int y, int z, Material material) {
        Block block = w.getBlockAt(x, y, z);
        block.setType(material, false);
        TrapDoor data = (TrapDoor) block.getBlockData();
        data.setOpen(false);
        data.setHalf(Bisected.Half.BOTTOM);
        block.setBlockData(data, false);
    }

    private TextDisplay spawnText(World world, Location location, String text, float scale, BlockFace face) {
        TextDisplay display = (TextDisplay) world.spawnEntity(location, EntityType.TEXT_DISPLAY);
        display.text(LEGACY.deserialize(text));
        display.setBillboard(Display.Billboard.FIXED);
        display.setRotation(yawFromFace(face), 0f);
        display.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f(scale, scale, scale), new AxisAngle4f()));
        display.addScoreboardTag(DISPLAY_TAG);
        return display;
    }

    private TextDisplay spawnBillboardText(World world, Location location, String text, float scale, BlockFace face) {
        TextDisplay display = spawnText(world, location, text, scale, face);
        display.setBillboard(Display.Billboard.CENTER);
        return display;
    }

    private void spawnDoorFloorText(World world, int x, int baseY, int z, int floor) {
        spawnText(world, new Location(world, x + 0.5, baseY + 3.25, z - 2.1),
                "§e" + floor + "층", 1.2f, BlockFace.SOUTH);
    }

    private void spawnStageTwoLayerLabels(World world, int cx, int y, int cz) {
        for (int i = 0; i < 10; i++) {
            spawnCenterText(world, new Location(world, cx - 12.5 + i, y + 1.45, cz + 5.15),
                    String.valueOf(i + 1), 0.75f);
            spawnCenterText(world, new Location(world, cx - 2.75, y + 1.45, cz - 4.5 + i),
                    String.valueOf((char) ('a' + i)), 0.75f);
        }
    }

    private TextDisplay spawnCenterText(World world, Location location, String text, float scale) {
        TextDisplay display = (TextDisplay) world.spawnEntity(location, EntityType.TEXT_DISPLAY);
        display.text(Component.text(text, NamedTextColor.YELLOW).decorate(TextDecoration.BOLD));
        display.setBillboard(Display.Billboard.CENTER);
        display.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f(scale, scale, scale), new AxisAngle4f()));
        display.addScoreboardTag(DISPLAY_TAG);
        return display;
    }

    private void placeConnectedBars(Block block, boolean north, boolean south, boolean west, boolean east) {
        block.setType(Material.IRON_BARS, false);
        if (block.getBlockData() instanceof MultipleFacing bars) {
            if (bars.getAllowedFaces().contains(BlockFace.NORTH)) {
                bars.setFace(BlockFace.NORTH, north);
            }
            if (bars.getAllowedFaces().contains(BlockFace.SOUTH)) {
                bars.setFace(BlockFace.SOUTH, south);
            }
            if (bars.getAllowedFaces().contains(BlockFace.EAST)) {
                bars.setFace(BlockFace.EAST, east);
            }
            if (bars.getAllowedFaces().contains(BlockFace.WEST)) {
                bars.setFace(BlockFace.WEST, west);
            }
            block.setBlockData(bars, true);
        }
    }

    private void setFacing(Block block, BlockFace face) {
        if (block.getBlockData() instanceof Directional directional) {
            directional.setFacing(face);
            block.setBlockData(directional, false);
        }
    }

    private float yawFromFace(BlockFace face) {
        return switch (face) {
            case SOUTH -> 180f;
            case WEST -> -90f;
            case EAST -> 90f;
            default -> 0f;
        };
    }

    private String blockKey(int x, int y, int z) {
        return x + ":" + y + ":" + z;
    }
}
