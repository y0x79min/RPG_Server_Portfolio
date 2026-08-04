package org.y0x79min.rPG_Server.partyquest;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.Door;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.entity.Display;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.concurrent.ThreadLocalRandom;

final class HoneyBeeRescueQuest {
    static final String ID = "honey_bee_rescue";
    static final String NAME = "꿀벌 구출";
    static final int MAX_PLAYERS = 4;
    static final int REQUIRED_LEVEL = 22;
    static final long ENTRY_FEE = 4_000L;
    static final int DAILY_LIMIT = 2;
    static final int TIME_LIMIT_SECONDS = 15 * 60;
    static final int REWARD_RESOURCE_ROLLS = 8;
    static final int REWARD_RESOURCE_AMOUNT_PER_ROLL = 5;
    static final int REWARD_EXP = 2_000;
    static final int FIRST_ROOM = 51;
    static final int LAST_ROOM = 100;
    static final int STAGE_TWO_OFFSET_X = 130;
    static final int STAGE_ONE_RADIUS = 20;
    static final int STAGE_TWO_RADIUS = 23;
    static final String DISPLAY_TAG = "partyquest_display";
    static final String LOCK_TAG = "honey_lock_display";
    static final String LOCK_SUBMIT_TAG = "honey_lock_submit";
    static final String LOCK_UP_PREFIX = "honey_lock_up_";
    static final String LOCK_DOWN_PREFIX = "honey_lock_down_";

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    void prepareSession(PartyQuestManager.PartyQuestSession session) {
        session.honeyPassword.clear();
        session.honeyEnteredDigits.clear();
        for (int i = 0; i < 4; i++) {
            session.honeyPassword.add(ThreadLocalRandom.current().nextInt(10));
            session.honeyEnteredDigits.add(0);
        }
    }

    void generateRoom(PartyQuestManager.RoomSlot slot) {
        generateStageOne(slot);
        generateStageTwo(slot);
    }

    private void generateStageOne(PartyQuestManager.RoomSlot slot) {
        World w = slot.world();
        int cx = slot.cx();
        int cy = slot.cy();
        int cz = slot.cz();
        fillCylinder(w, cx, cy, cz, STAGE_ONE_RADIUS, 50, Material.BEDROCK, Material.BEDROCK, Material.BEDROCK);
        buildTree(w, cx, cy, cz);
        buildHintRooms(slot);

        placeTrapdoor(w, cx, cy + 1, cz + 17, Material.IRON_TRAPDOOR, BlockFace.SOUTH);
        spawnBillboardText(w, new Location(w, cx + 0.5, cy + 2.2, cz + 17.5),
                "§c파티퀘스트 포기", 1.2f, BlockFace.SOUTH);
        spawnText(w, new Location(w, cx + 0.5, cy + 1.4, cz + 14.5),
                "§e1단계 스폰", 1.1f, BlockFace.SOUTH);
        spawnLockDisplays(w, cx, cy, cz);
    }

    private void buildTree(World w, int cx, int cy, int cz) {
        for (int x = cx - 4; x <= cx + 4; x++) {
            for (int y = cy + 1; y <= cy + 20; y++) {
                for (int z = cz - 4; z <= cz + 4; z++) {
                    w.getBlockAt(x, y, z).setType(Material.OAK_LOG, false);
                }
            }
        }
        int[] doorXs = { cx - 3, cx - 1, cx + 1, cx + 3 };
        for (int x : doorXs) {
            for (int y = cy + 1; y <= cy + 2; y++) {
                w.getBlockAt(x, y, cz + 4).setType(Material.AIR, false);
                w.getBlockAt(x, y, cz + 3).setType(Material.AIR, false);
            }
            placeDoor(w, x, cy + 1, cz + 5, Material.OAK_DOOR, BlockFace.SOUTH);
        }
        for (int y = cy + 1; y <= cy + 2; y++) {
            w.getBlockAt(cx, y, cz - 4).setType(Material.AIR, false);
        }
        placeDoor(w, cx, cy + 1, cz - 5, Material.IRON_DOOR, BlockFace.NORTH);
        for (int x = cx - 1; x <= cx + 1; x++) {
            for (int y = cy + 1; y <= cy + 3; y++) {
                for (int z = cz - 3; z <= cz - 1; z++) {
                    w.getBlockAt(x, y, z).setType(Material.AIR, false);
                }
            }
        }
        for (int x = cx - 1; x <= cx + 1; x++) {
            for (int y = cy + 12; y <= cy + 14; y++) {
                w.getBlockAt(x, y, cz + 7).setType(Material.BEE_NEST, false);
            }
        }
        blob(w, cx - 5, cy + 21, cz - 1, 8, 5, 7);
        blob(w, cx + 4, cy + 22, cz + 1, 9, 5, 7);
        blob(w, cx, cy + 25, cz, 8, 5, 9);
        blob(w, cx - 2, cy + 23, cz - 6, 7, 5, 7);
        blob(w, cx + 6, cy + 23, cz - 4, 7, 4, 8);
        blob(w, cx - 6, cy + 19, cz + 4, 6, 3, 6);
        blob(w, cx + 6, cy + 19, cz + 5, 6, 3, 6);
    }

    private void blob(World w, int cx, int cy, int cz, int rx, int ry, int rz) {
        for (int x = cx - rx; x <= cx + rx; x++) {
            for (int y = cy - ry; y <= cy + ry; y++) {
                for (int z = cz - rz; z <= cz + rz; z++) {
                    double v = Math.pow((x - cx) / (double) rx, 2)
                            + Math.pow((y - cy) / (double) ry, 2)
                            + Math.pow((z - cz) / (double) rz, 2);
                    if (v <= 1.0 && w.getBlockAt(x, y, z).getType() == Material.AIR) {
                        setNoDecayLeaves(w.getBlockAt(x, y, z), Material.OAK_LEAVES);
                    }
                }
            }
        }
    }

    private void buildHintRooms(PartyQuestManager.RoomSlot slot) {
        World w = slot.world();
        for (int i = 0; i < 4; i++) {
            int cx = hintRoomCx(slot, i);
            int cy = slot.cy();
            int cz = hintRoomCz(slot);
            fillBox(w, cx - 5, cy, cz - 5, cx + 5, cy + 20, cz + 5, Material.OAK_LOG);
            for (int x = cx - 4; x <= cx + 4; x++) {
                for (int z = cz - 4; z <= cz; z++) {
                    w.getBlockAt(x, cy + 14, z).setType(Material.OAK_PLANKS, false);
                }
            }
            int[] ladderXs = { cx - 4, cx + 4 };
            for (int x : ladderXs) {
                for (int y = cy + 2; y <= cy + 14; y++) {
                    w.getBlockAt(x, y, cz).setType(Material.OAK_PLANKS, false);
                    w.getBlockAt(x, y, cz + 1).setType(Material.LADDER, false);
                    setFacing(w.getBlockAt(x, y, cz + 1), BlockFace.SOUTH);
                }
            }
            for (int x = cx - 4; x <= cx + 4; x++) {
                w.getBlockAt(x, cy + 1, cz).setType(Material.AIR, false);
                w.getBlockAt(x, cy + 1, cz + 1).setType(Material.AIR, false);
            }
            placeDoor(w, cx, cy + 15, cz - 5, Material.OAK_DOOR, BlockFace.NORTH);
            spawnText(w, new Location(w, cx + 0.5, cy + 17.2, cz - 5.5),
                    "§e힌트방 " + (i + 1), 1.1f, BlockFace.NORTH);
        }
    }

    private void generateStageTwo(PartyQuestManager.RoomSlot slot) {
        World w = slot.world();
        int cx = slot.cx() + STAGE_TWO_OFFSET_X;
        int cy = slot.cy();
        int cz = slot.cz();
        fillStageTwoCylinder(w, cx, cy, cz, STAGE_TWO_RADIUS, 40);
        placeTrapdoor(w, cx + 2, cy + 1, cz, Material.IRON_TRAPDOOR, BlockFace.SOUTH);
        spawnBillboardText(w, new Location(w, cx + 2.5, cy + 2.2, cz + 0.5),
                "§c파티퀘스트 포기", 1.2f, BlockFace.SOUTH);
    }

    private void fillStageTwoCylinder(World w, int cx, int cy, int cz, int radius, int height) {
        int r2 = radius * radius;
        int innerWall2 = (radius - 2) * (radius - 2);
        int grassStart2 = (radius - 4) * (radius - 4);
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int z = cz - radius; z <= cz + radius; z++) {
                int d2 = (x - cx) * (x - cx) + (z - cz) * (z - cz);
                if (d2 > r2) {
                    continue;
                }
                for (int y = cy; y <= cy + height; y++) {
                    boolean floorBlock = y == cy;
                    boolean roofBlock = y >= cy + height - 1;
                    boolean wall = d2 >= innerWall2;
                    Material type = Material.AIR;
                    if (floorBlock) {
                        type = d2 >= grassStart2 ? Material.GRASS_BLOCK : Material.OAK_LEAVES;
                    } else if (roofBlock) {
                        type = Material.BEDROCK;
                    } else if (wall) {
                        type = d2 >= (radius - 1) * (radius - 1) ? Material.BEDROCK : Material.OAK_LEAVES;
                    }
                    setTypedBlock(w.getBlockAt(x, y, z), type);
                }
            }
        }
        for (int x = cx - radius + 3; x <= cx + radius - 3; x += 5) {
            for (int z = cz - radius + 3; z <= cz + radius - 3; z += 5) {
                if ((x - cx) * (x - cx) + (z - cz) * (z - cz) <= (radius - 3) * (radius - 3)) {
                    w.getBlockAt(x, cy, z).setType(Material.SHROOMLIGHT, false);
                    w.getBlockAt(x, cy + height - 2, z).setType(Material.SHROOMLIGHT, false);
                }
            }
        }
        for (int y = cy + 5; y <= cy + height - 5; y += 8) {
            w.getBlockAt(cx + radius - 1, y, cz).setType(Material.SHROOMLIGHT, false);
            w.getBlockAt(cx - radius + 1, y, cz).setType(Material.SHROOMLIGHT, false);
            w.getBlockAt(cx, y, cz + radius - 1).setType(Material.SHROOMLIGHT, false);
            w.getBlockAt(cx, y, cz - radius + 1).setType(Material.SHROOMLIGHT, false);
        }
    }

    private void fillCylinder(World w, int cx, int cy, int cz, int radius, int height,
            Material outerWall, Material innerWall, Material floor) {
        int r2 = radius * radius;
        int inner2 = (radius - 2) * (radius - 2);
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int z = cz - radius; z <= cz + radius; z++) {
                int d2 = (x - cx) * (x - cx) + (z - cz) * (z - cz);
                if (d2 > r2) {
                    continue;
                }
                for (int y = cy; y <= cy + height; y++) {
                    boolean floorBlock = y == cy;
                    boolean roofBlock = y >= cy + height - 1;
                    boolean outer = d2 >= inner2;
                    Material type = Material.AIR;
                    if (floorBlock) {
                        type = floor;
                    } else if (roofBlock || outer) {
                        type = d2 >= (radius - 1) * (radius - 1) ? outerWall : innerWall;
                    }
                    setTypedBlock(w.getBlockAt(x, y, z), type);
                }
            }
        }
        for (int x = cx - radius + 3; x <= cx + radius - 3; x += 5) {
            for (int z = cz - radius + 3; z <= cz + radius - 3; z += 5) {
                if ((x - cx) * (x - cx) + (z - cz) * (z - cz) <= (radius - 3) * (radius - 3)) {
                    w.getBlockAt(x, cy, z).setType(Material.SHROOMLIGHT, false);
                    w.getBlockAt(x, cy + height - 2, z).setType(Material.SHROOMLIGHT, false);
                }
            }
        }
        for (int y = cy + 5; y <= cy + height - 5; y += 8) {
            w.getBlockAt(cx + radius - 1, y, cz).setType(Material.SHROOMLIGHT, false);
            w.getBlockAt(cx - radius + 1, y, cz).setType(Material.SHROOMLIGHT, false);
            w.getBlockAt(cx, y, cz + radius - 1).setType(Material.SHROOMLIGHT, false);
            w.getBlockAt(cx, y, cz - radius + 1).setType(Material.SHROOMLIGHT, false);
        }
    }

    private void fillBox(World w, int minX, int minY, int minZ, int maxX, int maxY, int maxZ, Material shellMaterial) {
        for (int x = minX; x <= maxX; x++) {
            for (int y = minY; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    boolean shell = x == minX || x == maxX || y == minY || y == maxY || z == minZ || z == maxZ;
                    Material type = shell ? shellMaterial : Material.AIR;
                    if (shell && ((x - minX) + (y - minY) + (z - minZ)) % 23 == 0) {
                        type = Material.SHROOMLIGHT;
                    }
                    w.getBlockAt(x, y, z).setType(type, false);
                }
            }
        }
    }

    private void setTypedBlock(Block block, Material type) {
        if (type == Material.OAK_LEAVES) {
            setNoDecayLeaves(block, type);
        } else {
            block.setType(type, false);
        }
    }

    private void setNoDecayLeaves(Block block, Material type) {
        block.setType(type, false);
        if (block.getBlockData() instanceof Leaves leaves) {
            leaves.setPersistent(true);
            block.setBlockData(leaves, false);
        }
    }

    private void spawnLockDisplays(World w, int cx, int cy, int cz) {
        double startX = cx - 1.72;
        double lockZ = cz + 5.15;
        for (int i = 0; i < 4; i++) {
            double x = startX + i * 0.82;
            TextDisplay up = spawnLockText(w, new Location(w, x, cy + 6.2, lockZ), "△", 3.0f, BlockFace.NORTH);
            up.addScoreboardTag(LOCK_UP_PREFIX + i);
            spawnLockHitbox(w, up.getLocation(), LOCK_UP_PREFIX + i);
            TextDisplay digit = spawnLockText(w, new Location(w, x, cy + 5.2, lockZ), "§l0", 4.0f, BlockFace.NORTH);
            digit.addScoreboardTag("honey_lock_digit_" + i);
            TextDisplay down = spawnLockText(w, new Location(w, x, cy + 4.1, lockZ), "▽", 3.0f, BlockFace.NORTH);
            down.addScoreboardTag(LOCK_DOWN_PREFIX + i);
            spawnLockHitbox(w, down.getLocation(), LOCK_DOWN_PREFIX + i);
        }
        TextDisplay submit = spawnLockText(w, new Location(w, startX + 4 * 0.82 + 0.25, cy + 5.2, lockZ),
                "§9§l#", 4.0f, BlockFace.NORTH);
        submit.addScoreboardTag(LOCK_SUBMIT_TAG);
        spawnLockHitbox(w, submit.getLocation(), LOCK_SUBMIT_TAG);
    }

    private void spawnLockHitbox(World world, Location location, String actionTag) {
        Interaction interaction = (Interaction) world.spawnEntity(location, EntityType.INTERACTION);
        interaction.addScoreboardTag(DISPLAY_TAG);
        interaction.addScoreboardTag(LOCK_TAG);
        interaction.addScoreboardTag(actionTag);
        interaction.setInteractionWidth(0.7f);
        interaction.setInteractionHeight(0.7f);
        interaction.setResponsive(true);
    }

    private TextDisplay spawnLockText(World world, Location location, String text, float scale, BlockFace face) {
        TextDisplay display = spawnText(world, location, text, scale, face);
        display.addScoreboardTag(LOCK_TAG);
        display.setBackgroundColor(Color.fromARGB(255, 0, 0, 0));
        display.setTextOpacity((byte) 255);
        display.setSeeThrough(false);
        return display;
    }

    TextDisplay spawnText(World world, Location location, String text, float scale, BlockFace face) {
        TextDisplay display = (TextDisplay) world.spawnEntity(location, EntityType.TEXT_DISPLAY);
        display.text(LEGACY.deserialize(text));
        display.setBillboard(Display.Billboard.FIXED);
        display.setRotation(yawFromFace(face), 0f);
        display.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
                new Vector3f(scale, scale, scale), new AxisAngle4f()));
        display.addScoreboardTag(DISPLAY_TAG);
        display.setAlignment(TextDisplay.TextAlignment.CENTER);
        return display;
    }

    private TextDisplay spawnBillboardText(World world, Location location, String text, float scale, BlockFace face) {
        TextDisplay display = spawnText(world, location, text, scale, face);
        display.setBillboard(Display.Billboard.CENTER);
        return display;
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

    private void placeTrapdoor(World w, int x, int y, int z, Material material, BlockFace facing) {
        Block block = w.getBlockAt(x, y, z);
        block.setType(material, false);
        TrapDoor data = (TrapDoor) block.getBlockData();
        data.setOpen(false);
        data.setFacing(facing);
        data.setHalf(Bisected.Half.BOTTOM);
        block.setBlockData(data, false);
    }

    private void setFacing(Block block, BlockFace face) {
        if (block.getBlockData() instanceof Directional directional) {
            directional.setFacing(face);
            block.setBlockData(directional, false);
        }
    }

    Location stageOneSpawn(PartyQuestManager.PartyQuestSession session) {
        return new Location(session.slot.world(), session.slot.cx() + 0.5, session.slot.cy() + 1.1,
                session.slot.cz() + 14.5, 180f, 0f);
    }

    Location stageTwoSpawn(PartyQuestManager.PartyQuestSession session) {
        return new Location(session.slot.world(), session.slot.cx() + STAGE_TWO_OFFSET_X + 0.5,
                session.slot.cy() + 1.1, session.slot.cz() + 2.5, 180f, 0f);
    }

    Location hintRoomSpawn(PartyQuestManager.PartyQuestSession session, int index) {
        return new Location(session.slot.world(), hintRoomCx(session.slot, index) + 0.5,
                session.slot.cy() + 15.1, hintRoomCz(session.slot) - 2.5, 180f, 0f);
    }

    Location hintMobSpawn(PartyQuestManager.PartyQuestSession session, int index) {
        return new Location(session.slot.world(), hintRoomCx(session.slot, index) + 0.5,
                session.slot.cy() + 1.1, hintRoomCz(session.slot) + 2.5, 180f, 0f);
    }

    int hintRoomIndexAt(PartyQuestManager.PartyQuestSession session, Location loc) {
        if (loc == null) {
            return -1;
        }
        int cz = hintRoomCz(session.slot);
        if (Math.abs(loc.getBlockZ() - cz) > 6) {
            return -1;
        }
        for (int i = 0; i < 4; i++) {
            if (Math.abs(loc.getBlockX() - hintRoomCx(session.slot, i)) <= 6) {
                return i;
            }
        }
        return -1;
    }

    int treeDoorIndex(PartyQuestManager.PartyQuestSession session, Block block, boolean front) {
        int lowerY = block.getBlockData() instanceof Door door && door.getHalf() == Bisected.Half.TOP
                ? block.getY() - 1
                : block.getY();
        int z = front ? session.slot.cz() + 5 : session.slot.cz() - 5;
        if (lowerY != session.slot.cy() + 1 || block.getZ() != z) {
            return -1;
        }
        if (!front) {
            return block.getX() == session.slot.cx() ? 0 : -1;
        }
        int[] xs = { session.slot.cx() - 3, session.slot.cx() - 1, session.slot.cx() + 1, session.slot.cx() + 3 };
        for (int i = 0; i < xs.length; i++) {
            if (block.getX() == xs[i]) {
                return i;
            }
        }
        return -1;
    }

    boolean isStageTwoTrigger(PartyQuestManager.PartyQuestSession session, Location loc) {
        return loc != null
                && session.honeyLockSolved
                && loc.getBlockX() >= session.slot.cx() - 1
                && loc.getBlockX() <= session.slot.cx() + 1
                && loc.getBlockY() >= session.slot.cy() + 1
                && loc.getBlockY() <= session.slot.cy() + 3
                && loc.getBlockZ() >= session.slot.cz() - 3
                && loc.getBlockZ() <= session.slot.cz() - 1;
    }

    private int hintRoomCx(PartyQuestManager.RoomSlot slot, int index) {
        return slot.cx() - 36 + index * 24;
    }

    private int hintRoomCz(PartyQuestManager.RoomSlot slot) {
        return slot.cz() + 40;
    }

    private float yawFromFace(BlockFace face) {
        return switch (face) {
            case SOUTH -> 180f;
            case WEST -> -90f;
            case EAST -> 90f;
            default -> 0f;
        };
    }
}
