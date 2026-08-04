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
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.TrapDoor;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.TextDisplay;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

final class PyramidTreasureQuest {
    static final String ID = "pyramid_treasure";
    static final String NAME = "피라미드 보물찾기";
    static final int MAX_PLAYERS = 4;
    static final int REQUIRED_LEVEL = 30;
    static final long ENTRY_FEE = 5_000L;
    static final int DAILY_LIMIT = 2;
    static final int TIME_LIMIT_SECONDS = 15 * 60;
    static final int REWARD_RESOURCE_ROLLS = 10;
    static final int REWARD_RESOURCE_AMOUNT_PER_ROLL = 5;
    static final int REWARD_EXP = 3_000;
    static final int FIRST_ROOM = 101;
    static final int LAST_ROOM = 150;

    static final int STAGE_TWO_OFFSET_X = 250;
    static final int TOTAL_WAVES = 6;
    static final int STATUE_MAX_HEALTH = 20;
    static final int WAVE_LANES = 4;
    static final int MOBS_PER_LANE = 10;
    static final int TREASURE_SPIDER_EXP = 30;

    static final String DISPLAY_TAG = "partyquest_display";
    static final String WAVE_BOSS_TAG = "pyramid_wave_boss";
    static final String WAVE_BOSS_HORSE_TAG = "pyramid_wave_boss_horse";
    static final String WAVE_BOSS_RIDER_TAG = "pyramid_wave_boss_rider";
    static final String TREASURE_SPIDER_TAG = "pyramid_treasure_spider";
    static final String WAVE_MOB_TAG = "pyramid_wave_mob";

    private static final int STAGE_ONE_RADIUS = 20;
    private static final int STAGE_ONE_HEIGHT = 24;
    private static final int PARKOUR_LENGTH = 60;
    private static final int PARKOUR_HALF_WIDTH = 10;
    private static final int PARKOUR_HEIGHT = 18;
    private static final int PARKOUR_PLATFORM_HEIGHT = 10;
    private static final int STAGE_TWO_LOWER_Y = 2;
    private static final int STAGE_TWO_UPPER_Y = 9;
    private static final int WAVE_START_REL_X = -15;
    private static final int STATUE_HIT_REL_X = 10;
    private static final int TREASURE_WALL_REL_X = -16;
    private static final int[] LANE_Z = { -5, 5, -5, 5 };
    private static final int[] LANE_Y = { STAGE_TWO_LOWER_Y, STAGE_TWO_LOWER_Y, STAGE_TWO_UPPER_Y,
            STAGE_TWO_UPPER_Y };

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacySection();

    void prepareSession(PartyQuestManager.PartyQuestSession session) {
        session.pyramidCheckedChests.clear();
        session.pyramidKeyChestIndex = ThreadLocalRandom.current().nextInt(4);
        session.pyramidKeySpiderIndex = ThreadLocalRandom.current().nextInt(5);
        session.pyramidKeyFound = false;
        session.pyramidWave = 0;
        session.pyramidStatueHealth = STATUE_MAX_HEALTH;
        session.pyramidWaveSpawning = false;
        session.pyramidWaveStarted = false;
        session.pyramidVictorySequence = false;
        session.pyramidPendingSpawns = 0;
        session.pyramidNextWaveAt = 0L;
        session.pyramidWavePulseAt = 0L;
        session.pyramidWaveSpawnIndex = 0;
        session.pyramidWavePulseCount = 0;
        session.pyramidWaveBlocksSinceLastSpawn = 0.0;
        session.pyramidWaveLanes.clear();
        session.pyramidWaveNextMoveAt.clear();
        session.pyramidWaveSteps.clear();
        session.pyramidWaveProgress.clear();
        session.pyramidFailureSequence = false;
    }

    void generateRoom(PartyQuestManager.RoomSlot slot) {
        generateStageOneArena(slot);
        for (int i = 0; i < 4; i++) {
            generateParkourRoom(slot, i);
        }
        generateStageTwoArena(slot);
    }

    private void generateStageOneArena(PartyQuestManager.RoomSlot slot) {
        World world = slot.world();
        int cx = slot.cx();
        int cy = slot.cy();
        int cz = slot.cz();
        int minX = cx - STAGE_ONE_RADIUS;
        int maxX = cx + STAGE_ONE_RADIUS - 1;
        int minZ = cz - STAGE_ONE_RADIUS;
        int maxZ = cz + STAGE_ONE_RADIUS - 1;

        for (int x = minX; x <= maxX; x++) {
            for (int y = cy; y <= cy + STAGE_ONE_HEIGHT; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    boolean bedrockShell = x == minX || x == maxX || z == minZ || z == maxZ
                            || y == cy || y == cy + STAGE_ONE_HEIGHT;
                    Material type = bedrockShell ? Material.BEDROCK : Material.AIR;
                    world.getBlockAt(x, y, z).setType(type, false);
                }
            }
        }

        for (int x = minX + 1; x <= maxX - 1; x++) {
            for (int z = minZ + 1; z <= maxZ - 1; z++) {
                world.getBlockAt(x, cy + 1, z).setType(Material.SAND, false);
                Material roof = ((x + z) % 11 == 0) ? Material.SHROOMLIGHT : Material.SANDSTONE;
                world.getBlockAt(x, cy + STAGE_ONE_HEIGHT - 1, z).setType(roof, false);
            }
        }
        for (int y = cy + 2; y <= cy + STAGE_ONE_HEIGHT - 2; y++) {
            for (int x = minX + 1; x <= maxX - 1; x++) {
                world.getBlockAt(x, y, minZ + 1).setType(wallMaterial(x, y), false);
                world.getBlockAt(x, y, maxZ - 1).setType(wallMaterial(x, y), false);
            }
            for (int z = minZ + 1; z <= maxZ - 1; z++) {
                world.getBlockAt(minX + 1, y, z).setType(wallMaterial(z, y), false);
                world.getBlockAt(maxX - 1, y, z).setType(wallMaterial(z, y), false);
            }
        }

        buildPyramid(slot);
        placeTrapdoor(world, cx, cy + 2, cz + 16, Material.IRON_TRAPDOOR, BlockFace.SOUTH, false);
        spawnBillboardText(world, new Location(world, cx + 0.5, cy + 2.2, cz + 16.5),
                "§c파티퀘스트 포기", 1.0f, BlockFace.SOUTH);
    }

    private Material wallMaterial(int axis, int y) {
        return Math.floorMod(axis + y, 13) == 0 ? Material.SHROOMLIGHT : Material.SANDSTONE;
    }

    private void buildPyramid(PartyQuestManager.RoomSlot slot) {
        World world = slot.world();
        int cx = slot.cx();
        int cy = slot.cy();
        int cz = slot.cz();

        // 21x21 바닥에서 시작해 한 층마다 사방으로 1칸씩 줄어드는 11단 피라미드.
        for (int layer = 0; layer <= 10; layer++) {
            int half = 10 - layer;
            int y = cy + 2 + layer;

            for (int x = cx - half; x <= cx + half; x++) {
                for (int z = cz - half; z <= cz + half; z++) {
                    Material material = Math.floorMod(layer + x + z, 9) == 0
                            ? Material.CHISELED_SANDSTONE
                            : Material.SMOOTH_SANDSTONE;
                    world.getBlockAt(x, y, z).setType(material, false);
                }
            }
        }

        /*
         * 내부 방은 9x9, 높이 6칸만 비운다.
         * layer 6의 9x9 면(cy + 8)이 그대로 천장이 되므로
         * 그 위의 7~11단이 잘리지 않고 정상적으로 꼭대기까지 이어진다.
         */
        for (int x = cx - 4; x <= cx + 4; x++) {
            for (int y = cy + 2; y <= cy + 7; y++) {
                for (int z = cz - 4; z <= cz + 4; z++) {
                    world.getBlockAt(x, y, z).setType(Material.AIR, false);
                }
            }
        }

        // 남쪽 입구 통로.
        for (int x = cx - 1; x <= cx + 1; x++) {
            for (int y = cy + 2; y <= cy + 5; y++) {
                for (int z = cz + 5; z <= cz + 10; z++) {
                    world.getBlockAt(x, y, z).setType(Material.AIR, false);
                }
            }
        }

        int[][] trapdoors = {
                { cx - 4, cy + 2, cz - 2 },
                { cx - 4, cy + 2, cz + 2 },
                { cx + 4, cy + 2, cz - 2 },
                { cx + 4, cy + 2, cz + 2 }
        };
        for (int i = 0; i < trapdoors.length; i++) {
            int[] p = trapdoors[i];
            placeTrapdoor(world, p[0], p[1], p[2], Material.OAK_TRAPDOOR,
                    i < 2 ? BlockFace.WEST : BlockFace.EAST, false);
            spawnText(world, new Location(world, p[0] + 0.5, p[1] + 1.1, p[2] + 0.5),
                    "§e점프맵 " + (i + 1), 0.8f, i < 2 ? BlockFace.EAST : BlockFace.WEST);
        }

        placeTrapdoor(world, cx, cy + 2, cz - 4, Material.IRON_TRAPDOOR, BlockFace.NORTH, false);
        spawnText(world, new Location(world, cx + 0.5, cy + 3.3, cz - 4.5),
                "§6다음으로 가는 문", 0.9f, BlockFace.SOUTH);

        // 조명은 천장이 아니라 방 바닥에 매립한다.
        for (int x = cx - 4; x <= cx + 4; x += 4) {
            world.getBlockAt(x, cy + 1, cz).setType(Material.SHROOMLIGHT, false);
        }
    }

    private void generateParkourRoom(PartyQuestManager.RoomSlot slot, int index) {
        World world = slot.world();
        int cy = slot.cy();
        int startX = parkourStartX(slot, index);
        int centerZ = parkourCenterZ(slot, index);
        int minX = startX - 1;
        int maxX = startX + PARKOUR_LENGTH;
        int minZ = centerZ - PARKOUR_HALF_WIDTH;
        int maxZ = centerZ + PARKOUR_HALF_WIDTH + 1;

        for (int x = minX; x <= maxX; x++) {
            for (int y = cy; y <= cy + PARKOUR_HEIGHT; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    boolean shell = x == minX || x == maxX || z == minZ || z == maxZ
                            || y == cy || y == cy + PARKOUR_HEIGHT;
                    world.getBlockAt(x, y, z).setType(shell ? Material.BEDROCK : Material.AIR, false);
                }
            }
        }
        coverParkourShell(world, minX, maxX, minZ, maxZ, cy);

        for (int x = startX; x <= startX + 3; x++) {
            fillColumnPlatform(world, x, cy, centerZ - 8, centerZ + 8);
        }
        for (int x = startX + PARKOUR_LENGTH - 4; x <= startX + PARKOUR_LENGTH - 1; x++) {
            fillColumnPlatform(world, x, cy, centerZ - 8, centerZ + 8);
        }

        int ladderX = startX + 4;
        for (int y = cy + 1; y <= cy + PARKOUR_PLATFORM_HEIGHT; y++) {
            Block ladder = world.getBlockAt(ladderX, y, centerZ);
            ladder.setType(Material.LADDER, false);
            setFacing(ladder, BlockFace.EAST);
        }
        int[] zPattern = { 0, 2, 2, 0, -2, -2, 0, 2, 2, 0, -2, -2, 0, 2, 0, -2, 0 };
        int[] yPattern = { 0, 0, 1, 1, 0, 1, 1, 2, 1, 1, 0, 1, 0, 1, 1, 0, 0 };
        int step = 0;
        for (int x = startX + 6; x <= startX + PARKOUR_LENGTH - 6; x += 3) {
            int z = centerZ + zPattern[step % zPattern.length];
            int y = cy + PARKOUR_PLATFORM_HEIGHT + yPattern[step % yPattern.length];
            boolean fence = step % 6 == 4;
            if (fence) {
                world.getBlockAt(x, y - 1, z).setType(Material.CUT_SANDSTONE, false);
                world.getBlockAt(x, y, z).setType(Material.OAK_FENCE, false);
            } else {
                world.getBlockAt(x, y, z).setType(step % 4 == 0 ? Material.CHISELED_SANDSTONE : Material.SANDSTONE,
                        false);
                if (step % 5 == 2) {
                    world.getBlockAt(x, y, z + 1).setType(Material.SANDSTONE, false);
                }
            }
            if (step % 5 == 0) {
                world.getBlockAt(x, cy + PARKOUR_HEIGHT - 1, z).setType(Material.SHROOMLIGHT, false);
            }
            step++;
        }

        int chestX = startX + PARKOUR_LENGTH - 2;
        Block chest = world.getBlockAt(chestX, cy + PARKOUR_PLATFORM_HEIGHT + 1, centerZ);
        chest.setType(Material.CHEST, false);
        setFacing(chest, BlockFace.WEST);
        spawnBillboardText(world,
                new Location(world, chestX + 0.5, cy + PARKOUR_PLATFORM_HEIGHT + 3.0, centerZ + 0.5),
                "§6§l보물상자", 1.0f, BlockFace.SOUTH);
        spawnBillboardText(world,
                new Location(world, startX + 1.5, cy + PARKOUR_PLATFORM_HEIGHT + 2.8, centerZ + 0.5),
                "§e점프맵 " + (index + 1), 1.0f, BlockFace.SOUTH);
        placeTrapdoor(world, startX + 1, cy + PARKOUR_PLATFORM_HEIGHT + 1, centerZ - 1,
                Material.OAK_TRAPDOOR, BlockFace.SOUTH, false);
        spawnBillboardText(world,
                new Location(world, startX + 1.5, cy + PARKOUR_PLATFORM_HEIGHT + 1.9, centerZ - 1.5),
                "§a피라미드로 나가기", 0.75f, BlockFace.NORTH);
    }

    private void fillColumnPlatform(World world, int x, int cy, int minZ, int maxZ) {
        for (int y = cy + 1; y <= cy + PARKOUR_PLATFORM_HEIGHT; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                world.getBlockAt(x, y, z).setType(Material.SMOOTH_SANDSTONE, false);
            }
        }
    }

    private void coverParkourShell(World world, int minX, int maxX, int minZ, int maxZ, int cy) {
        for (int x = minX + 1; x <= maxX - 1; x++) {
            for (int z = minZ + 1; z <= maxZ - 1; z++) {
                world.getBlockAt(x, cy + 1, z).setType(
                        Math.floorMod(x + z, 11) == 0 ? Material.SHROOMLIGHT : Material.SANDSTONE, false);
                world.getBlockAt(x, cy + PARKOUR_HEIGHT - 1, z).setType(
                        Math.floorMod(x + z, 13) == 0 ? Material.SHROOMLIGHT : Material.SANDSTONE, false);
            }
        }
        for (int y = cy + 1; y <= cy + PARKOUR_HEIGHT - 1; y++) {
            for (int z = minZ + 1; z <= maxZ - 1; z++) {
                world.getBlockAt(minX + 1, y, z).setType(
                        Math.floorMod(y + z, 10) == 0 ? Material.SHROOMLIGHT : Material.SANDSTONE, false);
                world.getBlockAt(maxX - 1, y, z).setType(
                        Math.floorMod(y + z, 10) == 0 ? Material.SHROOMLIGHT : Material.SANDSTONE, false);
            }
            for (int x = minX + 1; x <= maxX - 1; x++) {
                world.getBlockAt(x, y, minZ + 1).setType(
                        Math.floorMod(x + y, 10) == 0 ? Material.SHROOMLIGHT : Material.SANDSTONE, false);
                world.getBlockAt(x, y, maxZ - 1).setType(
                        Math.floorMod(x + y, 10) == 0 ? Material.SHROOMLIGHT : Material.SANDSTONE, false);
            }
        }
    }

    private void generateStageTwoArena(PartyQuestManager.RoomSlot slot) {
        World world = slot.world();
        int sx = slot.cx() + STAGE_TWO_OFFSET_X;
        int cy = slot.cy();
        int cz = slot.cz();
        int minX = sx - 22;
        int maxX = sx + 18;
        int minZ = cz - 14;
        int maxZ = cz + 14;
        int maxY = cy + 17;

        for (int x = minX; x <= maxX; x++) {
            for (int y = cy; y <= maxY; y++) {
                for (int z = minZ; z <= maxZ; z++) {
                    boolean shell = x == minX || x == maxX || z == minZ || z == maxZ || y == cy || y == maxY;
                    world.getBlockAt(x, y, z).setType(shell ? Material.BEDROCK : Material.AIR, false);
                }
            }
        }

        for (int x = minX + 1; x <= maxX - 1; x++) {
            for (int z = minZ + 1; z <= maxZ - 1; z++) {
                Material lowerFloor = Math.floorMod(x + z, 10) == 0 ? Material.SHROOMLIGHT : Material.SMOOTH_SANDSTONE;
                Material upperFloor = Math.floorMod(x + z, 11) == 0 ? Material.SHROOMLIGHT
                        : Material.ORANGE_STAINED_GLASS;
                world.getBlockAt(x, cy + 1, z).setType(lowerFloor, false);
                world.getBlockAt(x, cy + 8, z).setType(upperFloor, false);
                world.getBlockAt(x, maxY - 1, z).setType((x + z) % 9 == 0 ? Material.SHROOMLIGHT : Material.SANDSTONE,
                        false);
            }
        }

        for (int y = cy + 1; y <= maxY - 1; y++) {
            for (int z = minZ + 1; z <= maxZ - 1; z++) {
                Material wall = Math.floorMod(y + z, 9) == 0 ? Material.SHROOMLIGHT : Material.SANDSTONE;
                world.getBlockAt(minX + 1, y, z).setType(wall, false);
                world.getBlockAt(maxX - 1, y, z).setType(wall, false);
            }
            for (int x = minX + 1; x <= maxX - 1; x++) {
                Material wall = Math.floorMod(x + y, 9) == 0 ? Material.SHROOMLIGHT : Material.SANDSTONE;
                world.getBlockAt(x, y, minZ + 1).setType(wall, false);
                world.getBlockAt(x, y, maxZ - 1).setType(wall, false);
            }
        }

        for (int floor = 0; floor < 2; floor++) {
            int floorY = cy + (floor == 0 ? 1 : 8);
            for (int lane = 0; lane < 2; lane++) {
                int laneZ = cz + (lane == 0 ? -5 : 5);
                for (int x = sx + WAVE_START_REL_X; x <= sx + STATUE_HIT_REL_X; x++) {
                    for (int z = laneZ - 1; z <= laneZ + 1; z++) {
                        world.getBlockAt(x, floorY, z).setType(
                                floor == 0 ? Material.SMOOTH_RED_SANDSTONE : Material.RED_STAINED_GLASS, false);
                    }
                }
                for (int z = laneZ - 1; z <= laneZ + 1; z++) {
                    world.getBlockAt(sx + STATUE_HIT_REL_X, floorY, z).setType(Material.RED_WOOL, false);
                }
            }
        }

        buildTreasureWallAndVault(slot);
        buildPharaohStatue(slot);
        spawnFloorMoveControls(slot);
        placeTrapdoor(world, sx + 7, cy + 2, cz, Material.IRON_TRAPDOOR, BlockFace.WEST, false);
        spawnBillboardText(world, new Location(world, sx + 7.5, cy + 3.1, cz + 0.5),
                "§c나가는 문", 0.9f, BlockFace.SOUTH);
        spawnBillboardText(world, new Location(world, sx + 0.5, cy + 4.5, cz + 0.5),
                "§6§l파라오 수호전", 1.3f, BlockFace.SOUTH);
    }

    private void buildTreasureWallAndVault(PartyQuestManager.RoomSlot slot) {
        World world = slot.world();
        int sx = slot.cx() + STAGE_TWO_OFFSET_X;
        int cy = slot.cy();
        int cz = slot.cz();
        int wallX = sx + TREASURE_WALL_REL_X;

        for (int y = cy + 1; y <= cy + 15; y++) {
            for (int z = cz - 13; z <= cz + 13; z++) {
                world.getBlockAt(wallX, y, z).setType(Material.SANDSTONE, false);
            }
        }
        for (int lane = 0; lane < WAVE_LANES; lane++) {
            Location hole = waveHoleLocation(slot, lane);
            int fromY = hole.getBlockY() - 1;
            int toY = hole.getBlockY() + 1;
            for (int y = fromY; y <= toY; y++) {
                for (int z = hole.getBlockZ() - 1; z <= hole.getBlockZ() + 1; z++) {
                    world.getBlockAt(wallX, y, z).setType(Material.BLACK_CONCRETE, false);
                }
            }
        }

        Material[] treasure = {
                Material.NETHERITE_BLOCK,
                Material.DIAMOND_BLOCK,
                Material.GOLD_BLOCK,
                Material.EMERALD_BLOCK
        };
        for (int x = wallX - 4; x <= wallX - 2; x++) {
            for (int y = cy + 2; y <= cy + 14; y++) {
                for (int z = cz - 11; z <= cz + 11; z++) {
                    if ((x + y + z) % 3 == 0 || y <= cy + 4) {
                        Material material = treasure[Math.floorMod(x + y + z, treasure.length)];
                        world.getBlockAt(x, y, z).setType(material, false);
                    }
                }
            }
        }
    }

    private void buildPharaohStatue(PartyQuestManager.RoomSlot slot) {
        World world = slot.world();
        int sx = slot.cx() + STAGE_TWO_OFFSET_X;
        int cy = slot.cy();
        int cz = slot.cz();
        int statueX = sx + 12;

        for (int y = cy + 2; y <= cy + 6; y++) {
            for (int x = statueX; x <= statueX + 2; x++) {
                world.getBlockAt(x, y, cz - 3).setType(Material.CUT_SANDSTONE, false);
                world.getBlockAt(x, y, cz + 3).setType(Material.CUT_SANDSTONE, false);
            }
        }
        for (int y = cy + 6; y <= cy + 12; y++) {
            for (int x = statueX - 1; x <= statueX + 2; x++) {
                for (int z = cz - 4; z <= cz + 4; z++) {
                    world.getBlockAt(x, y, z).setType((x + y + z) % 7 == 0
                            ? Material.CHISELED_SANDSTONE
                            : Material.SMOOTH_SANDSTONE, false);
                }
            }
        }
        for (int y = cy + 12; y <= cy + 15; y++) {
            for (int x = statueX - 2; x <= statueX + 2; x++) {
                for (int z = cz - 3; z <= cz + 3; z++) {
                    world.getBlockAt(x, y, z).setType(Material.CHISELED_SANDSTONE, false);
                }
            }
        }
        for (Location eye : statueEyeLocations(slot)) {
            eye.getBlock().setType(Material.ORANGE_STAINED_GLASS, false);
        }
    }

    private void spawnFloorMoveControls(PartyQuestManager.RoomSlot slot) {
        World world = slot.world();
        int sx = slot.cx() + STAGE_TWO_OFFSET_X;
        int cy = slot.cy();
        int cz = slot.cz();
        placeTrapdoor(world, sx, cy + 2, cz, Material.OAK_TRAPDOOR, BlockFace.SOUTH, false);
        spawnBillboardText(world, new Location(world, sx + 0.5, cy + 3.1, cz + 0.5),
                "§62층 이동", 0.9f, BlockFace.SOUTH);
        placeTrapdoor(world, sx, cy + 9, cz, Material.OAK_TRAPDOOR, BlockFace.NORTH, false);
        spawnBillboardText(world, new Location(world, sx + 0.5, cy + 10.1, cz + 0.5),
                "§61층 이동", 0.9f, BlockFace.SOUTH);
    }

    Location stageOneSpawn(PartyQuestManager.PartyQuestSession session) {
        return new Location(session.slot.world(), session.slot.cx() + 0.5, session.slot.cy() + 2.1,
                session.slot.cz() + 16.5, 180f, 0f);
    }

    Location stageOneCenter(PartyQuestManager.PartyQuestSession session) {
        return new Location(session.slot.world(), session.slot.cx() + 0.5, session.slot.cy() + 2.1,
                session.slot.cz() + 0.5, 180f, 0f);
    }

    Location parkourSpawn(PartyQuestManager.PartyQuestSession session, int index) {
        return new Location(session.slot.world(), parkourStartX(session.slot, index) + 1.5,
                session.slot.cy() + PARKOUR_PLATFORM_HEIGHT + 1.1,
                parkourCenterZ(session.slot, index) + 0.5, -90f, 0f);
    }

    Location stageTwoSpawn(PartyQuestManager.PartyQuestSession session) {
        return new Location(session.slot.world(), session.slot.cx() + STAGE_TWO_OFFSET_X + 0.5,
                session.slot.cy() + 2.1, session.slot.cz() + 0.5, 90f, 0f);
    }

    int pyramidTrapdoorIndex(PartyQuestManager.PartyQuestSession session, Block block) {
        int cy = session.slot.cy();
        if (block.getY() != cy + 2 || block.getType() != Material.OAK_TRAPDOOR) {
            return -1;
        }
        int cx = session.slot.cx();
        int cz = session.slot.cz();
        int[][] points = {
                { cx - 4, cz - 2 }, { cx - 4, cz + 2 },
                { cx + 4, cz - 2 }, { cx + 4, cz + 2 }
        };
        for (int i = 0; i < points.length; i++) {
            if (block.getX() == points[i][0] && block.getZ() == points[i][1]) {
                return i;
            }
        }
        return -1;
    }

    boolean isStageTwoGate(PartyQuestManager.PartyQuestSession session, Block block) {
        return block.getType() == Material.IRON_TRAPDOOR
                && block.getX() == session.slot.cx()
                && block.getY() == session.slot.cy() + 2
                && block.getZ() == session.slot.cz() - 4;
    }

    boolean isGiveUpTrapdoor(PartyQuestManager.PartyQuestSession session, Block block) {
        return block.getType() == Material.IRON_TRAPDOOR
                && block.getX() == session.slot.cx()
                && block.getY() == session.slot.cy() + 2
                && block.getZ() == session.slot.cz() + 16;
    }

    boolean isFloorMoveTrapdoor(PartyQuestManager.PartyQuestSession session, Block block) {
        if (block.getType() != Material.OAK_TRAPDOOR) {
            return false;
        }
        int sx = session.slot.cx() + STAGE_TWO_OFFSET_X;
        int cy = session.slot.cy();
        int cz = session.slot.cz();
        return block.getX() == sx && block.getZ() == cz
                && (block.getY() == cy + 2 || block.getY() == cy + 9);
    }

    boolean isStageTwoExitTrapdoor(PartyQuestManager.PartyQuestSession session, Block block) {
        return block.getType() == Material.IRON_TRAPDOOR
                && block.getX() == session.slot.cx() + STAGE_TWO_OFFSET_X + 7
                && block.getY() == session.slot.cy() + 2
                && block.getZ() == session.slot.cz();
    }

    int parkourExitIndex(PartyQuestManager.PartyQuestSession session, Block block) {
        if (block.getType() != Material.OAK_TRAPDOOR) {
            return -1;
        }
        for (int i = 0; i < 4; i++) {
            if (block.getX() == parkourStartX(session.slot, i) + 1
                    && block.getY() == session.slot.cy() + PARKOUR_PLATFORM_HEIGHT + 1
                    && block.getZ() == parkourCenterZ(session.slot, i) - 1) {
                return i;
            }
        }
        return -1;
    }

    int chestIndex(PartyQuestManager.PartyQuestSession session, Block block) {
        if (block.getType() != Material.CHEST) {
            return -1;
        }
        for (int i = 0; i < 4; i++) {
            if (block.getX() == parkourStartX(session.slot, i) + PARKOUR_LENGTH - 2
                    && block.getY() == session.slot.cy() + PARKOUR_PLATFORM_HEIGHT + 1
                    && block.getZ() == parkourCenterZ(session.slot, i)) {
                return i;
            }
        }
        return -1;
    }

    int parkourFallIndex(PartyQuestManager.PartyQuestSession session, Location location) {
        if (location == null || location.getWorld() != session.slot.world()) {
            return -1;
        }
        if (location.getY() > session.slot.cy() + 3.0) {
            return -1;
        }
        for (int i = 0; i < 4; i++) {
            int startX = parkourStartX(session.slot, i);
            int centerZ = parkourCenterZ(session.slot, i);
            if (location.getX() >= startX - 1 && location.getX() <= startX + PARKOUR_LENGTH + 1
                    && location.getZ() >= centerZ - PARKOUR_HALF_WIDTH + 1
                    && location.getZ() <= centerZ + PARKOUR_HALF_WIDTH) {
                return i;
            }
        }
        return -1;
    }

    Location floorMoveTarget(PartyQuestManager.PartyQuestSession session, Block block) {
        if (block == null) {
            return null;
        }
        int sx = session.slot.cx() + STAGE_TWO_OFFSET_X;
        int cy = session.slot.cy();
        int cz = session.slot.cz();
        if (block.getX() != sx || block.getZ() != cz) {
            return null;
        }
        if (block.getY() == cy + 2) {
            return new Location(session.slot.world(), sx + 0.5, cy + 9.1, cz + 0.5, 0f, 0f);
        }
        if (block.getY() == cy + 9) {
            return new Location(session.slot.world(), sx + 0.5, cy + 2.1, cz + 0.5, 0f, 0f);
        }
        return null;
    }

    Location waveSpawn(PartyQuestManager.PartyQuestSession session, int lane) {
        int safeLane = Math.max(0, Math.min(WAVE_LANES - 1, lane));
        return new Location(session.slot.world(),
                session.slot.cx() + STAGE_TWO_OFFSET_X + WAVE_START_REL_X + 0.5,
                session.slot.cy() + LANE_Y[safeLane],
                session.slot.cz() + LANE_Z[safeLane] + 0.5,
                -90f, 0f);
    }

    Location waveHoleLocation(PartyQuestManager.RoomSlot slot, int lane) {
        int safeLane = Math.max(0, Math.min(WAVE_LANES - 1, lane));
        return new Location(slot.world(), slot.cx() + STAGE_TWO_OFFSET_X + TREASURE_WALL_REL_X + 0.5,
                slot.cy() + LANE_Y[safeLane] + 1.5,
                slot.cz() + LANE_Z[safeLane] + 0.5);
    }

    boolean moveWaveMobDistance(PartyQuestManager.PartyQuestSession session, Entity entity, int lane, double distance) {
        if (entity == null || !entity.isValid()) {
            return false;
        }
        int safeLane = Math.max(0, Math.min(WAVE_LANES - 1, lane));
        double safeDistance = Math.max(0.0, distance);
        Location next = entity.getLocation();
        next.setX(session.slot.cx() + STAGE_TWO_OFFSET_X + WAVE_START_REL_X + 0.5 + safeDistance);
        next.setY(session.slot.cy() + LANE_Y[safeLane]);
        next.setZ(session.slot.cz() + LANE_Z[safeLane] + 0.5);
        next.setYaw(-90f);
        next.setPitch(0f);
        entity.teleport(next);
        return safeDistance >= (STATUE_HIT_REL_X - WAVE_START_REL_X);
    }

    double waveMoveBlocksPerPulse(int wave) {
        if (wave >= TOTAL_WAVES) {
            return 1.0;
        }
        int lastNormalWave = Math.max(1, TOTAL_WAVES - 1);
        int safeWave = Math.max(1, Math.min(lastNormalWave, wave));
        return 1.0 + ((safeWave - 1) / (double) Math.max(1, lastNormalWave - 1));
    }

    int mobsPerLane(int wave) {
        return wave >= TOTAL_WAVES ? 1 : MOBS_PER_LANE;
    }

    void removeStatuePiece(PartyQuestManager.PartyQuestSession session, int damageNumber) {
        List<Location> parts = statueDamageParts(session.slot);
        if (parts.isEmpty()) {
            return;
        }
        int safeDamage = Math.max(0, Math.min(STATUE_MAX_HEALTH - 1, damageNumber));
        double brokenRatio = 0.5 * (safeDamage / (double) Math.max(1, STATUE_MAX_HEALTH - 1));
        removeStatuePiecesByRatio(parts, brokenRatio);
    }

    void collapseStatueToRemnant(PartyQuestManager.PartyQuestSession session, double remainingRatio) {
        List<Location> parts = statueDamageParts(session.slot);
        if (parts.isEmpty()) {
            return;
        }
        double safeRemaining = Math.max(0.10, Math.min(0.50, remainingRatio));
        removeStatuePiecesByRatio(parts, 1.0 - safeRemaining);
    }

    private void removeStatuePiecesByRatio(List<Location> parts, double brokenRatio) {
        int broken = Math.max(0, Math.min(parts.size(), (int) Math.ceil(parts.size() * brokenRatio)));
        for (int i = 0; i < broken; i++) {
            Block block = parts.get(i).getBlock();
            if (block.getType() != Material.AIR) {
                block.setType(Material.AIR, false);
            }
        }
    }

    void setStatueEyesRed(PartyQuestManager.PartyQuestSession session) {
        for (Location eye : statueEyeLocations(session.slot)) {
            eye.getBlock().setType(Material.REDSTONE_BLOCK, false);
        }
    }

    List<Location> statueEyeLocations(PartyQuestManager.RoomSlot slot) {
        int sx = slot.cx() + STAGE_TWO_OFFSET_X;
        int statueX = sx + 10;
        int y = slot.cy() + 13;
        int cz = slot.cz();
        return List.of(
                new Location(slot.world(), statueX, y, cz - 2),
                new Location(slot.world(), statueX, y, cz + 2));
    }

    List<Location> waveHoleLocations(PartyQuestManager.RoomSlot slot) {
        List<Location> out = new ArrayList<>();
        for (int lane = 0; lane < WAVE_LANES; lane++) {
            out.add(waveHoleLocation(slot, lane));
        }
        return out;
    }

    void revealTreasure(PartyQuestManager.PartyQuestSession session) {
        World world = session.slot.world();
        int sx = session.slot.cx() + STAGE_TWO_OFFSET_X;
        int cy = session.slot.cy();
        int cz = session.slot.cz();
        int wallX = session.slot.cx() + STAGE_TWO_OFFSET_X + TREASURE_WALL_REL_X;
        for (int lane = 0; lane < WAVE_LANES; lane++) {
            Location hole = waveHoleLocation(session.slot, lane);
            for (int y = hole.getBlockY() - 2; y <= hole.getBlockY() + 2; y++) {
                for (int z = hole.getBlockZ() - 2; z <= hole.getBlockZ() + 2; z++) {
                    world.getBlockAt(wallX, y, z).setType(Material.AIR, false);
                }
            }
        }
        for (int y = cy + 2; y <= cy + 11; y++) {
            for (int z = cz - 5; z <= cz + 5; z++) {
                world.getBlockAt(wallX, y, z).setType(Material.AIR, false);
            }
        }
        for (int x = sx - 4; x <= sx + 4; x++) {
            for (int z = cz - 4; z <= cz + 4; z++) {
                if (Math.abs(x - sx) + Math.abs(z - cz) <= 6) {
                    world.getBlockAt(x, cy + 8, z).setType(Material.AIR, false);
                }
            }
        }
    }

    private List<Location> statueDamageParts(PartyQuestManager.RoomSlot slot) {
        int sx = slot.cx() + STAGE_TWO_OFFSET_X;
        int statueX = sx + 12;
        int cy = slot.cy();
        int cz = slot.cz();
        List<Location> out = new ArrayList<>();
        List<Location> preservedEyes = statueEyeLocations(slot);

        for (int y = cy + 2; y <= cy + 6; y++) {
            for (int x = statueX; x <= statueX + 2; x++) {
                addStatueDamagePart(out, preservedEyes, slot.world(), x, y, cz - 3);
                addStatueDamagePart(out, preservedEyes, slot.world(), x, y, cz + 3);
            }
        }
        for (int y = cy + 6; y <= cy + 12; y++) {
            for (int distance = 4; distance >= 0; distance--) {
                for (int x = statueX - 1; x <= statueX + 2; x++) {
                    if (distance == 0) {
                        addStatueDamagePart(out, preservedEyes, slot.world(), x, y, cz);
                    } else {
                        addStatueDamagePart(out, preservedEyes, slot.world(), x, y, cz - distance);
                        addStatueDamagePart(out, preservedEyes, slot.world(), x, y, cz + distance);
                    }
                }
            }
        }
        for (int y = cy + 12; y <= cy + 15; y++) {
            for (int distance = 3; distance >= 0; distance--) {
                for (int x = statueX - 2; x <= statueX + 2; x++) {
                    if (distance == 0) {
                        addStatueDamagePart(out, preservedEyes, slot.world(), x, y, cz);
                    } else {
                        addStatueDamagePart(out, preservedEyes, slot.world(), x, y, cz - distance);
                        addStatueDamagePart(out, preservedEyes, slot.world(), x, y, cz + distance);
                    }
                }
            }
        }
        return out;
    }

    private void addStatueDamagePart(List<Location> parts, List<Location> preservedEyes, World world, int x, int y,
            int z) {
        if (isPreservedStatueEye(preservedEyes, x, y, z)) {
            return;
        }
        for (Location part : parts) {
            if (part.getBlockX() == x && part.getBlockY() == y && part.getBlockZ() == z) {
                return;
            }
        }
        parts.add(new Location(world, x, y, z));
    }

    private boolean isPreservedStatueEye(List<Location> preservedEyes, int x, int y, int z) {
        for (Location eye : preservedEyes) {
            if (eye.getBlockX() == x && eye.getBlockY() == y && eye.getBlockZ() == z) {
                return true;
            }
        }
        return false;
    }

    private int parkourStartX(PartyQuestManager.RoomSlot slot, int index) {
        return slot.cx() - 120 + (index % 2) * 140;
    }

    private int parkourCenterZ(PartyQuestManager.RoomSlot slot, int index) {
        return slot.cz() - 80 + (index / 2) * 160;
    }

    private void placeTrapdoor(World world, int x, int y, int z, Material material, BlockFace facing, boolean open) {
        Block block = world.getBlockAt(x, y, z);
        block.setType(material, false);
        TrapDoor trapDoor = (TrapDoor) block.getBlockData();
        trapDoor.setFacing(facing);
        trapDoor.setHalf(Bisected.Half.BOTTOM);
        trapDoor.setOpen(open);
        block.setBlockData(trapDoor, false);
    }

    private void setFacing(Block block, BlockFace face) {
        if (block.getBlockData() instanceof Directional directional) {
            directional.setFacing(face);
            block.setBlockData(directional, false);
        }
    }

    private TextDisplay spawnText(World world, Location location, String text, float scale, BlockFace face) {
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

    private float yawFromFace(BlockFace face) {
        return switch (face) {
            case SOUTH -> 180f;
            case WEST -> -90f;
            case EAST -> 90f;
            default -> 0f;
        };
    }
}
