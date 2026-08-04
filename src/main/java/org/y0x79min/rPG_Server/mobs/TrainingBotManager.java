package org.y0x79min.rPG_Server.mobs;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.y0x79min.rPG_Server.RPG_Server;

public class TrainingBotManager {

    public static final String TRAINING_BOT_TAG = "training_bot";

    private static final String MAIN_WORLD_NAME = "world";
    private static final double BASE_X = 39.5;
    private static final double BASE_Y = 37.0;
    private static final double BASE_Z = 56.5;
    private static final double SPACING = 4.0;
    private static final float YAW = 180.0f;
    private static final float PITCH = 0.0f;

    private final RPG_Server plugin;

    public TrainingBotManager(RPG_Server plugin) {
        this.plugin = plugin;
    }

    public void scheduleSpawnOnEnable() {
        Bukkit.getScheduler().runTaskLater(plugin, this::spawnTrainingBots, 20L);
    }

    public void shutdown() {
        removeTrainingBots();
    }

    public void spawnTrainingBots() {
        World world = Bukkit.getWorld(MAIN_WORLD_NAME);
        if (world == null) {
            world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().get(0);
        }
        if (world == null) return;

        removeTrainingBots();

        for (int zIndex = 0; zIndex < 3; zIndex++) {
            for (int xIndex = 0; xIndex < 3; xIndex++) {
                Location loc = new Location(
                        world,
                        BASE_X + (xIndex * SPACING),
                        BASE_Y,
                        BASE_Z - (zIndex * SPACING),
                        YAW,
                        PITCH
                );

                ArmorStand bot = (ArmorStand) world.spawnEntity(
                        loc,
                        org.bukkit.entity.EntityType.ARMOR_STAND,
                        CreatureSpawnEvent.SpawnReason.CUSTOM
                );
                bot.addScoreboardTag(TRAINING_BOT_TAG);
                bot.setGravity(false);
                bot.setRemoveWhenFarAway(false);
                bot.teleport(loc);

                plugin.getMobSpawner().setupMonster(bot, 1, false);
            }
        }
    }

    public void removeTrainingBots() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (!isTrainingBot(entity)) continue;
                if (entity instanceof LivingEntity living) {
                    plugin.getMonsterManager().removeInstance(living);
                }
                entity.remove();
            }
        }
    }

    public static boolean isTrainingBot(Entity entity) {
        return entity != null && entity.getScoreboardTags().contains(TRAINING_BOT_TAG);
    }

    public static boolean isTrainingTarget(Entity entity) {
        return isTrainingBot(entity) || SulfurTrainingCubeManager.isSulfurTrainingCube(entity);
    }
}
