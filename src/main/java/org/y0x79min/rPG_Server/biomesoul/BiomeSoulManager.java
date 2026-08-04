package org.y0x79min.rPG_Server.biomesoul;

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ArmorMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.trim.ArmorTrim;
import org.bukkit.inventory.meta.trim.TrimMaterial;
import org.bukkit.inventory.meta.trim.TrimPattern;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.y0x79min.rPG_Server.BasicStats;
import org.y0x79min.rPG_Server.MonsterLevelRange;
import org.y0x79min.rPG_Server.LuckUtil;
import org.y0x79min.rPG_Server.OwnedDropUtil;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.RPG_Server;
import org.y0x79min.rPG_Server.enhanced.DedicatedEnhanceResource;
import org.y0x79min.rPG_Server.enhanced.EnhanceInfo;
import org.y0x79min.rPG_Server.enhanced.EquipmentAbsorb;
import org.y0x79min.rPG_Server.enhanced.SpecialEnchant;
import org.y0x79min.rPG_Server.mobs.MonsterInstance;
import org.y0x79min.rPG_Server.mobs.MonsterStats;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Biome rare mobs and collectible biome souls. Individual combat traits are
 * intentionally omitted.
 */
public final class BiomeSoulManager implements Listener {

    public static final String RARE_MOB_KEY_NAME = "rare_biome_mob";
    private static final double RARE_SPAWN_CHANCE = 0.03;
    private static final double SOUL_DROP_CHANCE = 0.60;
    private static final double BIOME_STAT_MULTIPLIER = 0.70;
    private static final double OWNER_DAMAGE_THRESHOLD = 0.20;
    private static final String GLOW_TEAM = "rare_biome_yel";
    private static final String EQUIPMENT_GLOW_TEAM_PREFIX = "rare_bio_";
    private static final double EQUIPMENT_DROP_CHANCE = 0.01;
    private static final double TESTER_EQUIPMENT_DROP_CHANCE = 0.50;
    private static final int MAX_PRESET_LEVEL = 100;
    private static final int BASE_RESOURCE_AMOUNT = 30;
    private static final int GEODE_SCAN_RADIUS = 10;
    private static final int GEODE_REQUIRED_BLOCKS = 12;

    private static final String[] ARMOR_TIER_PREFIXES = {
            "LEATHER", "COPPER", "IRON", "GOLDEN", "DIAMOND", "NETHERITE"
    };
    private static final String[] WEAPON_TIER_PREFIXES = {
            "WOODEN", "STONE", "COPPER", "IRON", "GOLDEN", "DIAMOND", "NETHERITE"
    };
    private static final String[] WEAPON_SUFFIXES = {
            "SWORD", "SPEAR", "PICKAXE", "AXE", "SHOVEL", "HOE"
    };
    private static final TrimPattern[] TRIM_PATTERNS = {
            TrimPattern.SENTRY, TrimPattern.VEX, TrimPattern.WILD, TrimPattern.COAST,
            TrimPattern.DUNE, TrimPattern.WAYFINDER, TrimPattern.RAISER, TrimPattern.SHAPER,
            TrimPattern.HOST, TrimPattern.WARD, TrimPattern.SILENCE, TrimPattern.TIDE,
            TrimPattern.SNOUT, TrimPattern.RIB, TrimPattern.EYE, TrimPattern.SPIRE,
            TrimPattern.FLOW, TrimPattern.BOLT
    };
    private static final TrimMaterial[] TRIM_MATERIALS = {
            TrimMaterial.AMETHYST, TrimMaterial.COPPER, TrimMaterial.DIAMOND,
            TrimMaterial.EMERALD, TrimMaterial.GOLD, TrimMaterial.IRON,
            TrimMaterial.LAPIS, TrimMaterial.QUARTZ, TrimMaterial.NETHERITE,
            TrimMaterial.REDSTONE, TrimMaterial.RESIN
    };

    private final RPG_Server plugin;
    private final OwnedDropUtil ownedDropUtil;
    private final NamespacedKey rareMobKey;
    private final NamespacedKey rareGroupKey;
    private final NamespacedKey rareEntryKey;
    private final NamespacedKey rareNameKey;
    private final NamespacedKey rareHeadKey;
    private final NamespacedKey rareDisplayKey;
    private final NamespacedKey rareDisplayOwnerKey;
    private final NamespacedKey soulItemKey;
    private final NamespacedKey soulGroupKey;
    private final NamespacedKey soulEntryKey;
    private final NamespacedKey soulNameKey;
    private final NamespacedKey soulMobLevelKey;
    private final NamespacedKey soulTierKey;
    private final NamespacedKey mobLevelKey;
    private final NamespacedKey biomeGearResourceKey;
    private final NamespacedKey biomeGearSlotKey;
    private final NamespacedKey equipmentDropKey;
    private final NamespacedKey equipmentRarityKey;
    private final NamespacedKey equipmentEnergyLevelKey;
    private final NamespacedKey equipmentEnergySpecsKey;

    private final Map<String, Definition> byEntry = new HashMap<>();
    private final Map<String, List<Definition>> byBiome = new HashMap<>();
    private final EnumMap<Group, List<Definition>> byGroup = new EnumMap<>(Group.class);
    private final Map<String, List<EquipmentPreset>> equipmentPresets = new HashMap<>();
    private final Set<UUID> yellowGlowEntities = ConcurrentHashMap.newKeySet();
    private final Map<UUID, EquipmentRarity> equipmentGlowEntities = new ConcurrentHashMap<>();
    private final Map<UUID, ItemDisplay> displayByMob = new ConcurrentHashMap<>();

    public BiomeSoulManager(RPG_Server plugin) {
        this.plugin = plugin;
        this.ownedDropUtil = new OwnedDropUtil(plugin);
        this.rareMobKey = new NamespacedKey(plugin, RARE_MOB_KEY_NAME);
        this.rareGroupKey = new NamespacedKey(plugin, "rare_biome_group");
        this.rareEntryKey = new NamespacedKey(plugin, "rare_biome_entry");
        this.rareNameKey = new NamespacedKey(plugin, "rare_biome_name");
        this.rareHeadKey = new NamespacedKey(plugin, "rare_biome_head");
        this.rareDisplayKey = new NamespacedKey(plugin, "rare_biome_display");
        this.rareDisplayOwnerKey = new NamespacedKey(plugin, "rare_biome_display_owner");
        this.soulItemKey = new NamespacedKey(plugin, "biome_soul_item");
        this.soulGroupKey = new NamespacedKey(plugin, "biome_soul_group");
        this.soulEntryKey = new NamespacedKey(plugin, "biome_soul_entry");
        this.soulNameKey = new NamespacedKey(plugin, "biome_soul_name");
        this.soulMobLevelKey = new NamespacedKey(plugin, "biome_soul_mob_level");
        this.soulTierKey = new NamespacedKey(plugin, "biome_soul_tier");
        this.mobLevelKey = new NamespacedKey(plugin, "mob_level");
        this.biomeGearResourceKey = new NamespacedKey(plugin, "biome_gear_resource");
        this.biomeGearSlotKey = new NamespacedKey(plugin, "biome_gear_slot");
        this.equipmentDropKey = new NamespacedKey(plugin, "biome_equipment_drop");
        this.equipmentRarityKey = new NamespacedKey(plugin, "biome_equipment_rarity");
        this.equipmentEnergyLevelKey = new NamespacedKey(plugin, "biome_equipment_energy_level");
        this.equipmentEnergySpecsKey = new NamespacedKey(plugin, "biome_equipment_energy_specs");

        for (Group group : Group.values())
            byGroup.put(group, new ArrayList<>());
        registerDefinitions();
        buildEquipmentPresets();
        Bukkit.getScheduler().runTask(plugin, this::restoreLoadedEntities);
        Bukkit.getScheduler().runTaskTimer(plugin, this::cleanupDetachedDisplays, 10L, 10L);
    }

    public boolean isRareMob(Entity entity) {
        return entity != null && entity.getPersistentDataContainer().has(rareMobKey, PersistentDataType.BYTE);
    }

    public boolean tryReplaceNaturalSpawn(CreatureSpawnEvent event) {
        if (event.isCancelled()
                || event.getSpawnReason() != CreatureSpawnEvent.SpawnReason.NATURAL
                || isRareMob(event.getEntity()))
            return false;
        if (ThreadLocalRandom.current().nextDouble() >= RARE_SPAWN_CHANCE)
            return false;

        Location origin = event.getLocation().clone();
        String biomeName = biomeName(origin);
        if (biomeName.contains("SULFUR"))
            return false;

        Definition definition = pickDefinition(origin, biomeName);
        if (definition == null)
            return false;
        event.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> spawnRare(origin, definition));
        return true;
    }

    private Definition pickDefinition(Location location, String biomeName) {
        List<Definition> matches = byBiome.get(biomeName);
        if (matches != null && !matches.isEmpty()) {
            return matches.get(ThreadLocalRandom.current().nextInt(matches.size()));
        }
        if (isAmethystGeode(location))
            return byEntry.get("AMETHYST_RESONANT");
        return null;
    }

    private void spawnRare(Location location, Definition definition) {
        World world = location.getWorld();
        if (world == null || !location.getChunk().isLoaded())
            return;

        Location safe = findSafeSpawn(location, definition.type());
        if (safe == null)
            return;
        Entity spawned = world.spawnEntity(safe, definition.type(), CreatureSpawnEvent.SpawnReason.CUSTOM);
        if (!(spawned instanceof LivingEntity living)) {
            spawned.remove();
            return;
        }

        PersistentDataContainer pdc = living.getPersistentDataContainer();
        pdc.set(rareMobKey, PersistentDataType.BYTE, (byte) 1);
        pdc.set(rareGroupKey, PersistentDataType.STRING, definition.group().name());
        pdc.set(rareEntryKey, PersistentDataType.STRING, definition.entry());
        pdc.set(rareNameKey, PersistentDataType.STRING, definition.nameKo());
        pdc.set(rareHeadKey, PersistentDataType.STRING, definition.item().name());
        applyAppearance(living, definition);
    }

    private Location findSafeSpawn(Location origin, EntityType type) {
        World world = origin.getWorld();
        if (world == null)
            return null;
        if (type == EntityType.DROWNED)
            return origin.clone().add(0.0, 0.1, 0.0);

        for (int radius = 0; radius <= 3; radius++) {
            for (int attempt = 0; attempt < 8; attempt++) {
                int dx = radius == 0 ? 0 : ThreadLocalRandom.current().nextInt(-radius, radius + 1);
                int dz = radius == 0 ? 0 : ThreadLocalRandom.current().nextInt(-radius, radius + 1);
                int x = origin.getBlockX() + dx;
                int z = origin.getBlockZ() + dz;
                for (int dy = 2; dy >= -2; dy--) {
                    int y = origin.getBlockY() + dy;
                    if (!world.getBlockAt(x, y, z).isPassable())
                        continue;
                    if (!world.getBlockAt(x, y + 1, z).isPassable())
                        continue;
                    if (!world.getBlockAt(x, y - 1, z).getType().isSolid())
                        continue;
                    return new Location(world, x + 0.5, y, z + 0.5, origin.getYaw(), origin.getPitch());
                }
            }
        }
        return null;
    }

    @EventHandler
    public void onChunkLoad(ChunkLoadEvent event) {
        for (Entity entity : event.getChunk().getEntities()) {
            if (entity instanceof LivingEntity living && isRareMob(living)) {
                restoreAppearance(living);
            } else if (entity instanceof Item item && isSoulItem(item.getItemStack())) {
                applySoulDropGlow(item);
            } else if (entity instanceof Item item && isEquipmentDrop(item.getItemStack())) {
                restoreEquipmentDropGlow(item);
            } else if (isOrphanRareDisplay(entity)) {
                removeEntityNextTick(entity);
            }
        }
    }

    @EventHandler
    public void onEntityRemoveFromWorld(EntityRemoveFromWorldEvent event) {
        if (event.getEntity() instanceof LivingEntity living && isRareMob(living)) {
            removeFloatingDisplaysNextTick(living);
            yellowGlowEntities.remove(living.getUniqueId());
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Bukkit.getScheduler().runTask(plugin, () -> refreshGlowFor(event.getPlayer()));
    }

    private void restoreLoadedEntities() {
        for (World world : Bukkit.getWorlds()) {
            for (Entity entity : world.getEntities()) {
                if (entity instanceof LivingEntity living && isRareMob(living)) {
                    restoreAppearance(living);
                } else if (entity instanceof Item item && isSoulItem(item.getItemStack())) {
                    applySoulDropGlow(item);
                } else if (entity instanceof Item item && isEquipmentDrop(item.getItemStack())) {
                    restoreEquipmentDropGlow(item);
                } else if (isOrphanRareDisplay(entity)) {
                    removeEntityNextTick(entity);
                }
            }
        }
    }

    public void refreshGlowFor(Player viewer) {
        if (viewer == null)
            return;
        for (UUID uuid : new ArrayList<>(yellowGlowEntities)) {
            Entity entity = Bukkit.getEntity(uuid);
            if (entity == null || !entity.isValid() || entity.isDead()) {
                yellowGlowEntities.remove(uuid);
                continue;
            }
            addGlowEntry(viewer.getScoreboard(), entity);
        }
        for (var entry : new ArrayList<>(equipmentGlowEntities.entrySet())) {
            Entity entity = Bukkit.getEntity(entry.getKey());
            if (entity == null || !entity.isValid() || entity.isDead()) {
                equipmentGlowEntities.remove(entry.getKey());
                continue;
            }
            addEquipmentGlowEntry(viewer.getScoreboard(), entity, entry.getValue());
        }
    }

    private void restoreAppearance(LivingEntity living) {
        String entry = living.getPersistentDataContainer().get(rareEntryKey, PersistentDataType.STRING);
        Definition definition = entry == null ? null : byEntry.get(entry);
        if (definition != null)
            applyAppearance(living, definition);
    }

    private void applyAppearance(LivingEntity living, Definition definition) {
        living.setGlowing(true);
        addGlowToAllBoards(living);
        applyEquipmentPreset(living, definition);

        ItemDisplay display = null;
        for (Entity passenger : living.getPassengers()) {
            if (passenger instanceof ItemDisplay candidate
                    && candidate.getPersistentDataContainer().has(rareDisplayKey, PersistentDataType.BYTE)) {
                display = candidate;
                break;
            }
        }
        if (display == null) {
            display = living.getWorld().spawn(living.getLocation(), ItemDisplay.class, itemDisplay -> {
                itemDisplay.getPersistentDataContainer().set(rareDisplayKey, PersistentDataType.BYTE, (byte) 1);
                itemDisplay.getPersistentDataContainer().set(
                        rareDisplayOwnerKey, PersistentDataType.STRING, living.getUniqueId().toString());
                itemDisplay.setPersistent(false);
                itemDisplay.setBillboard(Display.Billboard.FIXED);
                itemDisplay.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.FIXED);
            });
            if (!living.addPassenger(display)) {
                display.remove();
                return;
            }
        }
        display.setBrightness(new Display.Brightness(15, 15));
        display.setTransformation(new Transformation(
                new Vector3f(0f, 0.45f, 0f), new Quaternionf(),
                new Vector3f(1.08f, 1.08f, 1.08f), new Quaternionf()));
        displayByMob.put(living.getUniqueId(), display);
        display.setItemStack(new ItemStack(definition.item()));
    }

    private void buildEquipmentPresets() {
        for (Definition definition : byEntry.values()) {
            List<EquipmentPreset> presets = new ArrayList<>(MAX_PRESET_LEVEL);

            TrimPattern[] biomePatterns = new TrimPattern[4];
            TrimMaterial[] biomeTrimMaterials = new TrimMaterial[4];
            Random styleRandom = new Random(stablePresetSeed(definition.entry(), 0, 0x51A7E));
            List<TrimPattern> shuffledPatterns = new ArrayList<>(List.of(TRIM_PATTERNS));
            List<TrimMaterial> shuffledMaterials = new ArrayList<>(List.of(TRIM_MATERIALS));
            java.util.Collections.shuffle(shuffledPatterns, styleRandom);
            java.util.Collections.shuffle(shuffledMaterials, styleRandom);
            for (int slot = 0; slot < 4; slot++) {
                biomePatterns[slot] = shuffledPatterns.get(slot);
                biomeTrimMaterials[slot] = shuffledMaterials.get(slot);
            }

            int weaponType = new Random(stablePresetSeed(definition.entry(), 0, 0x7EAF1))
                    .nextInt(WEAPON_SUFFIXES.length);
            for (int level = 1; level <= MAX_PRESET_LEVEL; level++) {
                int[] armorTiers = {
                        equipmentTierAt(level, 1, 14, 30, 46, 64, 87),
                        equipmentTierAt(level, 1, 22, 38, 54, 74, 100),
                        equipmentTierAt(level, 1, 18, 34, 50, 69, 93),
                        equipmentTierAt(level, 1, 10, 26, 42, 59, 81)
                };
                int weaponTier = equipmentTierAt(level, 1, 6, 22, 38, 54, 74, 100);

                presets.add(new EquipmentPreset(
                        armorTiers,
                        weaponTier,
                        weaponType,
                        biomePatterns.clone(),
                        biomeTrimMaterials.clone()));
            }
            equipmentPresets.put(definition.entry(), List.copyOf(presets));
        }
    }

    private int equipmentTierAt(int level, int... changeLevels) {
        int tier = 0;
        for (int i = 1; i < changeLevels.length; i++) {
            if (level < changeLevels[i])
                break;
            tier = i;
        }
        return tier;
    }

    private long stablePresetSeed(String entry, int level, long salt) {
        long hash = 0xcbf29ce484222325L;
        String value = entry == null ? "" : entry;
        for (int i = 0; i < value.length(); i++) {
            hash ^= value.charAt(i);
            hash *= 0x100000001b3L;
        }
        hash ^= (long) level * 0x9E3779B97F4A7C15L;
        return hash ^ salt;
    }

    private void applyEquipmentPreset(LivingEntity living, Definition definition) {
        EntityEquipment equipment = living.getEquipment();
        List<EquipmentPreset> presets = equipmentPresets.get(definition.entry());
        if (equipment == null || presets == null || presets.isEmpty())
            return;

        int mobLevel = getMobLevel(living);
        int presetLevel = Math.max(1, Math.min(MAX_PRESET_LEVEL, mobLevel));
        EquipmentPreset preset = presets.get(presetLevel - 1);

        equipment.setHelmet(createArmorItem(preset, 0, "HELMET", "HELMET"));
        equipment.setChestplate(createArmorItem(preset, 1, "CHESTPLATE", "CHESTPLATE"));
        equipment.setLeggings(createArmorItem(preset, 2, "LEGGINGS", "LEGGINGS"));
        equipment.setBoots(createArmorItem(preset, 3, "BOOTS", "BOOTS"));
        equipment.setItemInMainHand(createWeaponItem(preset));
        equipment.setItemInOffHand(new ItemStack(Material.AIR));

        equipment.setHelmetDropChance(0.0f);
        equipment.setChestplateDropChance(0.0f);
        equipment.setLeggingsDropChance(0.0f);
        equipment.setBootsDropChance(0.0f);
        equipment.setItemInMainHandDropChance(0.0f);
        equipment.setItemInOffHandDropChance(0.0f);
        if (living instanceof Mob mob)
            mob.setCanPickupItems(false);
    }

    private int getMobLevel(LivingEntity living) {
        MonsterInstance instance = plugin.getMonsterManager().getInstance(living);
        if (instance != null && instance.getStats() != null)
            return Math.max(1, instance.getStats().getLevel());
        Integer stored = living.getPersistentDataContainer().get(mobLevelKey, PersistentDataType.INTEGER);
        return Math.max(1, stored == null ? 1 : stored);
    }

    private ItemStack createArmorItem(EquipmentPreset preset, int slot, String suffix, String slotName) {
        int tier = preset.armorTiers()[slot];
        Material fallback = switch (suffix) {
            case "CHESTPLATE" -> Material.LEATHER_CHESTPLATE;
            case "LEGGINGS" -> Material.LEATHER_LEGGINGS;
            case "BOOTS" -> Material.LEATHER_BOOTS;
            default -> Material.LEATHER_HELMET;
        };
        Material material = materialOrFallback(
                ARMOR_TIER_PREFIXES[tier] + "_" + suffix,
                fallback);
        EnhanceInfo.Res resource = switch (tier) {
            case 0 -> EnhanceInfo.Res.LEATHER;
            case 1 -> EnhanceInfo.Res.COPPER;
            case 2 -> EnhanceInfo.Res.IRON;
            case 3 -> EnhanceInfo.Res.GOLD;
            case 4 -> EnhanceInfo.Res.DIAMOND;
            default -> EnhanceInfo.Res.NETHER;
        };
        return createBiomeGearItem(material, resource, slotName,
                preset.trimPatterns()[slot], preset.trimMaterials()[slot]);
    }

    private ItemStack createWeaponItem(EquipmentPreset preset) {
        int tier = preset.weaponTier();
        String materialName = WEAPON_TIER_PREFIXES[tier] + "_" + WEAPON_SUFFIXES[preset.weaponType()];
        Material material = materialOrFallback(materialName, Material.WOODEN_SWORD);
        EnhanceInfo.Res resource = switch (tier) {
            case 0 -> EnhanceInfo.Res.WOOD;
            case 1 -> EnhanceInfo.Res.STONE;
            case 2 -> EnhanceInfo.Res.COPPER;
            case 3 -> EnhanceInfo.Res.IRON;
            case 4 -> EnhanceInfo.Res.GOLD;
            case 5 -> EnhanceInfo.Res.DIAMOND;
            default -> EnhanceInfo.Res.NETHER;
        };
        return createBiomeGearItem(material, resource, "WEAPON", null, null);
    }

    private Material materialOrFallback(String name, Material fallback) {
        Material material = Material.matchMaterial(name);
        return material == null ? fallback : material;
    }

    private ItemStack createBiomeGearItem(Material material,
            EnhanceInfo.Res resource,
            String slot,
            TrimPattern trimPattern,
            TrimMaterial trimMaterial) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        if (meta == null)
            return item;

        meta.setEnchantmentGlintOverride(true);
        meta.getPersistentDataContainer().set(
                biomeGearResourceKey, PersistentDataType.STRING, resource.name());
        meta.getPersistentDataContainer().set(
                biomeGearSlotKey, PersistentDataType.STRING, slot);
        if (trimPattern != null && trimMaterial != null && meta instanceof ArmorMeta armorMeta) {
            armorMeta.setTrim(new ArmorTrim(trimMaterial, trimPattern));
        }
        item.setItemMeta(meta);
        return item;
    }

    private boolean isOrphanRareDisplay(Entity entity) {
        if (!(entity instanceof ItemDisplay display)
                || !display.getPersistentDataContainer().has(rareDisplayKey, PersistentDataType.BYTE)) {
            return false;
        }
        Entity vehicle = display.getVehicle();
        return !(vehicle instanceof LivingEntity living) || !isRareMob(living);
    }

    private void removeEntityNextTick(Entity entity) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (entity.isValid() && !entity.isDead()) {
                entity.remove();
            }
        });
    }

    private void removeFloatingDisplays(LivingEntity living) {
        ItemDisplay tracked = displayByMob.remove(living.getUniqueId());
        if (tracked != null) {
            tracked.remove();
        }
        for (Entity passenger : new ArrayList<>(living.getPassengers())) {
            if (passenger instanceof ItemDisplay
                    && passenger.getPersistentDataContainer().has(rareDisplayKey, PersistentDataType.BYTE)) {
                passenger.remove();
            }
        }
    }

    private void removeFloatingDisplaysNextTick(LivingEntity living) {
        Map<UUID, ItemDisplay> pending = new HashMap<>();
        ItemDisplay tracked = displayByMob.remove(living.getUniqueId());
        if (tracked != null) {
            pending.put(tracked.getUniqueId(), tracked);
        }
        for (Entity passenger : new ArrayList<>(living.getPassengers())) {
            if (passenger instanceof ItemDisplay display
                    && display.getPersistentDataContainer().has(rareDisplayKey, PersistentDataType.BYTE)) {
                pending.put(display.getUniqueId(), display);
            }
        }
        if (pending.isEmpty())
            return;

        Bukkit.getScheduler().runTask(plugin, () -> {
            for (ItemDisplay display : pending.values()) {
                if (display.isValid() && !display.isDead()) {
                    display.remove();
                }
            }
        });
    }

    private void cleanupDetachedDisplays() {
        for (var entry : new ArrayList<>(displayByMob.entrySet())) {
            UUID mobId = entry.getKey();
            ItemDisplay display = entry.getValue();
            Entity mob = Bukkit.getEntity(mobId);
            if (!(mob instanceof LivingEntity living) || !living.isValid() || living.isDead()
                    || display == null || !display.isValid() || display.getVehicle() != living) {
                displayByMob.remove(mobId, display);
                if (display != null) {
                    display.remove();
                }
            }
        }
        for (UUID itemId : new ArrayList<>(equipmentGlowEntities.keySet())) {
            Entity entity = Bukkit.getEntity(itemId);
            if (entity == null || !entity.isValid() || entity.isDead())
                equipmentGlowEntities.remove(itemId);
        }
    }

    private void addGlowToAllBoards(Entity entity) {
        yellowGlowEntities.add(entity.getUniqueId());
        Set<Scoreboard> boards = new HashSet<>();
        boards.add(Bukkit.getScoreboardManager().getMainScoreboard());
        for (Player player : Bukkit.getOnlinePlayers())
            boards.add(player.getScoreboard());
        for (Scoreboard board : boards)
            addGlowEntry(board, entity);
    }

    private void addGlowEntry(Scoreboard board, Entity entity) {
        Team team = board.getTeam(GLOW_TEAM);
        if (team == null)
            team = board.registerNewTeam(GLOW_TEAM);
        team.setColor(org.bukkit.ChatColor.WHITE);
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
        team.addEntity(entity);
    }

    private void removeGlowEntry(Entity entity) {
        yellowGlowEntities.remove(entity.getUniqueId());
        equipmentGlowEntities.remove(entity.getUniqueId());
        Set<Scoreboard> boards = new HashSet<>();
        boards.add(Bukkit.getScoreboardManager().getMainScoreboard());
        for (Player player : Bukkit.getOnlinePlayers())
            boards.add(player.getScoreboard());
        for (Scoreboard board : boards) {
            Team team = board.getTeam(GLOW_TEAM);
            if (team != null)
                team.removeEntity(entity);
            for (EquipmentRarity rarity : EquipmentRarity.values()) {
                Team equipmentTeam = board.getTeam(rarity.teamName());
                if (equipmentTeam != null)
                    equipmentTeam.removeEntity(entity);
            }
        }
    }

    private void applyEquipmentDropGlow(Item item, EquipmentRarity rarity) {
        if (item == null || rarity == null)
            return;
        item.setGlowing(true);
        equipmentGlowEntities.put(item.getUniqueId(), rarity);
        Set<Scoreboard> boards = new HashSet<>();
        boards.add(Bukkit.getScoreboardManager().getMainScoreboard());
        for (Player player : Bukkit.getOnlinePlayers())
            boards.add(player.getScoreboard());
        for (Scoreboard board : boards)
            addEquipmentGlowEntry(board, item, rarity);
    }

    private void addEquipmentGlowEntry(Scoreboard board, Entity entity, EquipmentRarity rarity) {
        Team team = board.getTeam(rarity.teamName());
        if (team == null)
            team = board.registerNewTeam(rarity.teamName());
        team.setColor(rarity.glowColor());
        team.setOption(Team.Option.NAME_TAG_VISIBILITY, Team.OptionStatus.ALWAYS);
        team.addEntity(entity);
    }

    private void restoreEquipmentDropGlow(Item item) {
        ItemMeta meta = item.getItemStack().getItemMeta();
        if (meta == null)
            return;
        Integer storedLevel = meta.getPersistentDataContainer()
                .get(equipmentEnergyLevelKey, PersistentDataType.INTEGER);
        int energyLevel = storedLevel == null ? 1 : storedLevel;
        EquipmentRarity glow = switch (energyLevel) {
            case 2 -> EquipmentRarity.RARE;
            case 3 -> EquipmentRarity.EPIC;
            case 4 -> EquipmentRarity.LEGENDARY;
            default -> EquipmentRarity.NORMAL;
        };
        applyEquipmentDropGlow(item, glow);
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onRareDeath(EntityDeathEvent event) {
        LivingEntity living = event.getEntity();
        if (!isRareMob(living))
            return;

        MonsterInstance instance = plugin.getMonsterManager().getInstance(living);
        UUID ownerUuid = findRewardOwner(instance);
        int mobLevel = instance != null && instance.getStats() != null
                ? Math.max(1, instance.getStats().getLevel())
                : getMobLevel(living);

        removeGlowEntry(living);
        removeFloatingDisplays(living);
        if (ownerUuid == null)
            return;
        PlayerState ownerState = plugin.getPlayerStateManager().getState(ownerUuid);
        dropEquipmentRewards(living, ownerUuid, mobLevel, ownerState);
        if (!LuckUtil.rollProbability(ownerState, SOUL_DROP_CHANCE))
            return;

        String entry = living.getPersistentDataContainer().get(rareEntryKey, PersistentDataType.STRING);
        Definition definition = entry == null ? null : byEntry.get(entry);
        if (definition != null) {
            BiomeSoulLevelRoll soulRoll = rollBiomeSoulLevel(mobLevel);
            int ownerLevel = ownerState == null ? 1 : Math.max(1, ownerState.getLevel());
            int soulLevel = Math.min(ownerLevel, Math.max(1, soulRoll.level()));
            Item drop = living.getWorld().dropItemNaturally(
                    living.getLocation(), createSoulItem(definition, soulLevel, soulRoll.tier()));
            drop.setPickupDelay(10);
            ownedDropUtil.applyOwner(drop, ownerUuid, 0);
            applySoulDropGlow(drop);
        }
    }

    private BiomeSoulLevelRoll rollBiomeSoulLevel(int mobLevel) {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int roll = random.nextInt(100);
        double baseLevel = Math.max(1, mobLevel);

        String tier;
        double rolledLevel;
        if (roll < 50) {
            tier = "LOW";
            rolledLevel = baseLevel * (20 + random.nextInt(11)) / 100.0;
        } else if (roll < 80) {
            tier = "MID";
            rolledLevel = baseLevel * (40 + random.nextInt(11)) / 100.0;
        } else if (roll < 95) {
            tier = "HIGH";
            rolledLevel = baseLevel * (60 + random.nextInt(11)) / 100.0;
        } else if (roll < 99) {
            tier = "SUPERIOR";
            rolledLevel = baseLevel * (80 + random.nextInt(11)) / 100.0;
        } else {
            tier = "TOP";
            rolledLevel = baseLevel;
        }

        return new BiomeSoulLevelRoll(tier, (int) Math.round(rolledLevel));
    }

    private UUID findRewardOwner(MonsterInstance instance) {
        if (instance == null || instance.getStats() == null)
            return null;
        MonsterStats stats = instance.getStats();
        double threshold = stats.getMaxHp() * OWNER_DAMAGE_THRESHOLD;
        UUID owner = null;
        double topDamage = -1.0;
        for (var entry : instance.getDamageByPlayer().entrySet()) {
            PlayerState state = plugin.getPlayerStateManager().getState(entry.getKey());
            if (!MonsterLevelRange.isWithin(state, stats))
                continue;
            double damage = entry.getValue() == null ? 0.0 : entry.getValue();
            if (damage < threshold || damage <= topDamage)
                continue;
            owner = entry.getKey();
            topDamage = damage;
        }
        return owner;
    }

    private void dropEquipmentRewards(LivingEntity living, UUID ownerUuid, int mobLevel, PlayerState ownerState) {
        EntityEquipment equipment = living.getEquipment();
        if (equipment == null)
            return;

        double chance = isEquipmentDropTester(ownerUuid)
                ? TESTER_EQUIPMENT_DROP_CHANCE
                : LuckUtil.boostProbability(ownerState, EQUIPMENT_DROP_CHANCE);
        List<ItemStack> equipped = java.util.Arrays.asList(
                equipment.getHelmet(),
                equipment.getChestplate(),
                equipment.getLeggings(),
                equipment.getBoots(),
                equipment.getItemInMainHand());

        for (ItemStack gear : equipped) {
            if (gear == null || gear.getType().isAir()
                    || ThreadLocalRandom.current().nextDouble() >= chance) {
                continue;
            }
            ItemStack dropStack = createEquipmentDrop(gear, mobLevel);
            if (dropStack == null)
                continue;
            Item drop = living.getWorld().dropItemNaturally(living.getLocation(), dropStack);
            drop.setPickupDelay(10);
            ownedDropUtil.applyOwner(drop, ownerUuid, 0);
            restoreEquipmentDropGlow(drop);
        }
    }

    private boolean isEquipmentDropTester(UUID ownerUuid) {
        String name = Bukkit.getOfflinePlayer(ownerUuid).getName();
        return name != null && name.equalsIgnoreCase("y0x79min");
    }

    private ItemStack createEquipmentDrop(ItemStack equipped, int mobLevel) {
        ItemStack drop = equipped.clone();
        drop.setAmount(1);
        ItemMeta meta = drop.getItemMeta();
        if (meta == null)
            return null;

        EnhanceInfo.Res baseResource = readGearResource(meta);
        if (baseResource == null)
            return null;

        EquipmentRarity rarity = rollEquipmentRarity();
        EnumMap<EnhanceInfo.Res, Integer> resources = rollEquipmentResources(baseResource, mobLevel, rarity);
        int energyLevel = rollEnergyLevel(mobLevel);
        List<EquipmentAbsorb.DedicatedEnergySpec> energySpecs = rollEnergySpecs(energyLevel);

        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(equipmentDropKey, PersistentDataType.BYTE, (byte) 1);
        pdc.set(equipmentRarityKey, PersistentDataType.STRING, rarity.name());
        pdc.set(equipmentEnergyLevelKey, PersistentDataType.INTEGER, energyLevel);
        pdc.set(equipmentEnergySpecsKey, PersistentDataType.STRING, encodeEnergySpecs(energySpecs));
        for (EnhanceInfo.Res resource : DedicatedEnhanceResource.ORDER) {
            pdc.set(equipmentResourceKey(resource), PersistentDataType.INTEGER,
                    Math.max(0, resources.getOrDefault(resource, 0)));
        }
        meta.setEnchantmentGlintOverride(true);
        meta.lore(List.of(
                Component.text("[" + rarity.displayName() + "] 바이옴 몬스터 장비", rarity.textColor()),
                Component.text("획득 시 강화량을 흡수전용재료로 변환합니다.", NamedTextColor.GRAY),
                Component.text("에너지 Lv." + energyLevel, NamedTextColor.AQUA)));
        drop.setItemMeta(meta);
        return drop;
    }

    private EnhanceInfo.Res readGearResource(ItemMeta meta) {
        String raw = meta.getPersistentDataContainer().get(biomeGearResourceKey, PersistentDataType.STRING);
        try {
            return EnhanceInfo.Res.valueOf(raw);
        } catch (Exception ignored) {
            return null;
        }
    }

    private EquipmentRarity rollEquipmentRarity() {
        double roll = ThreadLocalRandom.current().nextDouble();
        if (roll < 0.45)
            return EquipmentRarity.NORMAL;
        if (roll < 0.75)
            return EquipmentRarity.RARE;
        if (roll < 0.95)
            return EquipmentRarity.EPIC;
        return EquipmentRarity.LEGENDARY;
    }

    private EnumMap<EnhanceInfo.Res, Integer> rollEquipmentResources(
            EnhanceInfo.Res baseResource,
            int mobLevel,
            EquipmentRarity rarity) {
        EnumMap<EnhanceInfo.Res, Integer> resources = DedicatedEnhanceResource.newMap();
        resources.put(baseResource, BASE_RESOURCE_AMOUNT);

        int bonus = Math.max(10, Math.max(1, mobLevel) * rarity.resourceMultiplier());
        int total = BASE_RESOURCE_AMOUNT + bonus;
        int unit = total > 200 ? 40 : total > 100 ? 20 : 10;
        int maxIndex = DedicatedEnhanceResource.ORDER.indexOf(baseResource);
        if (maxIndex < 0)
            maxIndex = 0;

        ThreadLocalRandom random = ThreadLocalRandom.current();
        int left = bonus;
        while (left >= unit) {
            EnhanceInfo.Res selected = DedicatedEnhanceResource.ORDER.get(random.nextInt(maxIndex + 1));
            resources.merge(selected, unit, Integer::sum);
            left -= unit;
        }
        if (left > 0) {
            EnhanceInfo.Res selected = DedicatedEnhanceResource.ORDER.get(random.nextInt(maxIndex + 1));
            resources.merge(selected, left, Integer::sum);
        }
        return resources;
    }

    private int rollEnergyLevel(int mobLevel) {
        double levelFourChance = mobLevel < 80
                ? 0.0
                : Math.min(2.0, 1.0 + ((mobLevel - 80) * 0.01)) / 100.0;
        double levelThreeChance = mobLevel < 50
                ? 0.0
                : (2.0 + ((Math.min(mobLevel, 80) - 50) * 0.05)) / 100.0;
        double levelTwoChance = mobLevel < 30
                ? 0.0
                : (5.0 + ((Math.min(mobLevel, 50) - 30) * 0.2)) / 100.0;
        double roll = ThreadLocalRandom.current().nextDouble();
        if (roll < levelFourChance)
            return 4;
        if (roll < levelFourChance + levelThreeChance)
            return 3;
        if (roll < Math.min(1.0, levelFourChance + levelThreeChance + levelTwoChance))
            return 2;
        return 1;
    }

    private List<EquipmentAbsorb.DedicatedEnergySpec> rollEnergySpecs(int energyLevel) {
        List<SpecialEnchant.EStat> stats = new ArrayList<>(List.of(SpecialEnchant.EStat.values()));
        java.util.Collections.shuffle(stats);
        List<EquipmentAbsorb.DedicatedEnergySpec> specs = new ArrayList<>();
        for (int i = 0; i < Math.min(energyLevel, stats.size()); i++) {
            specs.add(new EquipmentAbsorb.DedicatedEnergySpec(
                    stats.get(i), ThreadLocalRandom.current().nextBoolean()));
        }
        return specs;
    }

    private String encodeEnergySpecs(List<EquipmentAbsorb.DedicatedEnergySpec> specs) {
        List<String> encoded = new ArrayList<>();
        for (EquipmentAbsorb.DedicatedEnergySpec spec : specs) {
            encoded.add(spec.stat().name() + ":" + (spec.good() ? "1" : "0"));
        }
        return String.join(",", encoded);
    }

    private NamespacedKey equipmentResourceKey(EnhanceInfo.Res resource) {
        return new NamespacedKey(plugin, "biome_equipment_res_" + resource.name().toLowerCase(Locale.ROOT));
    }

    private void applySoulDropGlow(Item item) {
        applyEquipmentDropGlow(item, soulGlowRarity(item.getItemStack()));
    }

    private EquipmentRarity soulGlowRarity(ItemStack item) {
        if (item == null || !item.hasItemMeta())
            return EquipmentRarity.NORMAL;
        String tier = item.getItemMeta().getPersistentDataContainer()
                .get(soulTierKey, PersistentDataType.STRING);
        return switch (tier == null ? "LOW" : tier) {
            case "MID" -> EquipmentRarity.RARE;
            case "HIGH" -> EquipmentRarity.EPIC;
            case "SUPERIOR" -> EquipmentRarity.MYTHIC;
            case "TOP" -> EquipmentRarity.LEGENDARY;
            default -> EquipmentRarity.NORMAL;
        };
    }

    private ItemStack createSoulItem(Definition definition, int soulLevel, String tier) {
        int capturedLevel = Math.max(1, soulLevel);
        String normalizedTier = normalizeSoulTier(tier);
        String tierName = soulTierName(normalizedTier);
        NamedTextColor tierColor = soulTierColor(normalizedTier);
        ItemStack item = new ItemStack(definition.item());
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Component.text("[" + tierName + " 바이옴 도감 Lv." + capturedLevel + "] ", tierColor)
                .append(Component.text(definition.nameKo(), NamedTextColor.WHITE)));
        meta.lore(List.of(
                Component.text("획득 시 해당 도감이 Lv." + capturedLevel + "까지 해금됩니다.", NamedTextColor.GRAY),
                Component.text("등급: " + tierName, tierColor),
                Component.text("분류: " + definition.group().displayName(), NamedTextColor.DARK_GRAY)));
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(soulItemKey, PersistentDataType.BYTE, (byte) 1);
        pdc.set(soulGroupKey, PersistentDataType.STRING, definition.group().name());
        pdc.set(soulEntryKey, PersistentDataType.STRING, definition.entry());
        pdc.set(soulNameKey, PersistentDataType.STRING, definition.nameKo());
        pdc.set(soulMobLevelKey, PersistentDataType.INTEGER, capturedLevel);
        pdc.set(soulTierKey, PersistentDataType.STRING, normalizedTier);
        item.setItemMeta(meta);
        return item;
    }

    private String normalizeSoulTier(String tier) {
        return switch (tier == null ? "LOW" : tier) {
            case "MID", "HIGH", "SUPERIOR", "TOP" -> tier;
            default -> "LOW";
        };
    }

    private String soulTierName(String tier) {
        return switch (normalizeSoulTier(tier)) {
            case "MID" -> "중급";
            case "HIGH" -> "상급";
            case "SUPERIOR" -> "최상급";
            case "TOP" -> "완전체";
            default -> "하급";
        };
    }

    private NamedTextColor soulTierColor(String tier) {
        return switch (normalizeSoulTier(tier)) {
            case "MID" -> NamedTextColor.AQUA;
            case "HIGH" -> NamedTextColor.GREEN;
            case "SUPERIOR" -> NamedTextColor.LIGHT_PURPLE;
            case "TOP" -> NamedTextColor.RED;
            default -> NamedTextColor.WHITE;
        };
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onSoulPickup(EntityPickupItemEvent event) {
        if (!(event.getEntity() instanceof Player player))
            return;
        Item drop = event.getItem();
        ItemStack stack = drop.getItemStack();
        if (isEquipmentDrop(stack)) {
            event.setCancelled(true);
            tryConvertEquipmentDrop(player, drop);
            return;
        }
        if (!isSoulItem(stack))
            return;

        event.setCancelled(true);
        if (!ownedDropUtil.canPickup(player, drop, false))
            return;
        if (!applySoul(player, stack, Math.max(1, stack.getAmount())))
            return;
        removeGlowEntry(drop);
        drop.remove();
    }

    public boolean tryPickupSoulDrop(Player player, Item drop) {
        if (player == null || drop == null || !drop.isValid() || drop.isDead())
            return false;
        ItemStack stack = drop.getItemStack();
        if (isEquipmentDrop(stack))
            return tryConvertEquipmentDrop(player, drop);
        if (!isSoulItem(stack))
            return false;
        if (!ownedDropUtil.canPickup(player, drop, false))
            return false;
        if (!applySoul(player, stack, Math.max(1, stack.getAmount())))
            return false;
        removeGlowEntry(drop);
        drop.remove();
        return true;
    }

    private boolean tryConvertEquipmentDrop(Player player, Item drop) {
        if (player == null || drop == null || !drop.isValid() || drop.isDead())
            return false;
        ItemStack equipment = drop.getItemStack();
        if (!isEquipmentDrop(equipment))
            return false;
        if (!ownedDropUtil.canPickup(player, drop, false))
            return true;

        ItemStack material = createDedicatedMaterialFromDrop(equipment);
        if (material == null)
            return true;
        if (player.getInventory().firstEmpty() < 0) {
            player.sendMessage("§c인벤토리에 빈칸이 없어 장비를 변환할 수 없습니다.");
            return true;
        }

        Map<Integer, ItemStack> leftover = player.getInventory().addItem(material);
        if (!leftover.isEmpty())
            return true;

        player.sendMessage("§7[§e바이옴 몬스터§7]§f장비의 강화량을 흡수전용재료로 변환했습니다.");
        player.playSound(player.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6f, 1.35f);
        removeGlowEntry(drop);
        ownedDropUtil.removeOwnerText(drop);
        drop.remove();
        return true;
    }

    private ItemStack createDedicatedMaterialFromDrop(ItemStack equipment) {
        ItemMeta meta = equipment.getItemMeta();
        if (meta == null)
            return null;
        PersistentDataContainer pdc = meta.getPersistentDataContainer();

        EnumMap<EnhanceInfo.Res, Integer> resources = DedicatedEnhanceResource.newMap();
        for (EnhanceInfo.Res resource : DedicatedEnhanceResource.ORDER) {
            Integer amount = pdc.get(equipmentResourceKey(resource), PersistentDataType.INTEGER);
            resources.put(resource, Math.max(0, amount == null ? 0 : amount));
        }
        Integer storedLevel = pdc.get(equipmentEnergyLevelKey, PersistentDataType.INTEGER);
        int energyLevel = Math.max(1, Math.min(4, storedLevel == null ? 1 : storedLevel));
        String encoded = pdc.get(equipmentEnergySpecsKey, PersistentDataType.STRING);
        List<EquipmentAbsorb.DedicatedEnergySpec> specs = decodeEnergySpecs(encoded, energyLevel);
        return EquipmentAbsorb.createDedicatedMaterial(resources, energyLevel, specs);
    }

    private List<EquipmentAbsorb.DedicatedEnergySpec> decodeEnergySpecs(String encoded, int energyLevel) {
        List<EquipmentAbsorb.DedicatedEnergySpec> specs = new ArrayList<>();
        if (encoded != null && !encoded.isBlank()) {
            for (String part : encoded.split(",")) {
                String[] values = part.split(":", 2);
                if (values.length != 2)
                    continue;
                try {
                    SpecialEnchant.EStat stat = SpecialEnchant.EStat.valueOf(values[0]);
                    specs.add(new EquipmentAbsorb.DedicatedEnergySpec(stat, "1".equals(values[1])));
                } catch (IllegalArgumentException ignored) {
                }
                if (specs.size() >= energyLevel)
                    break;
            }
        }
        while (specs.size() < energyLevel) {
            SpecialEnchant.EStat fallback = SpecialEnchant.EStat.values()[specs.size()];
            specs.add(new EquipmentAbsorb.DedicatedEnergySpec(fallback, false));
        }
        return specs;
    }

    private boolean isEquipmentDrop(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta())
            return false;
        ItemMeta meta = item.getItemMeta();
        return meta != null && meta.getPersistentDataContainer()
                .has(equipmentDropKey, PersistentDataType.BYTE);
    }

    @EventHandler(ignoreCancelled = true)
    public void onSoulUse(PlayerInteractEvent event) {
        ItemStack item = event.getItem();
        if (!isSoulItem(item))
            return;
        event.setCancelled(true);
        event.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
        event.setUseItemInHand(org.bukkit.event.Event.Result.DENY);
        if (event.getAction() == Action.PHYSICAL)
            return;
        EquipmentSlot hand = event.getHand();
        if (hand == null)
            return;
        consumeSoul(event.getPlayer(), item, () -> setHandItem(event.getPlayer(), hand, item));
    }

    @EventHandler(ignoreCancelled = true)
    public void onSoulInventoryUse(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player player) || !event.isRightClick())
            return;
        ItemStack item = event.getCurrentItem();
        if (!isSoulItem(item))
            return;
        event.setCancelled(true);
        if (event.getClickedInventory() == null || !event.getClickedInventory().equals(player.getInventory()))
            return;
        consumeSoul(player, item, () -> event.getClickedInventory().setItem(event.getSlot(), item));
        player.updateInventory();
    }

    public boolean isSoulItem(ItemStack item) {
        if (item == null || item.getType().isAir() || !item.hasItemMeta())
            return false;
        return item.getItemMeta().getPersistentDataContainer().has(soulItemKey, PersistentDataType.BYTE);
    }

    private void consumeSoul(Player player, ItemStack item, Runnable slotUpdater) {
        if (!applySoul(player, item, 1))
            return;

        item.setAmount(item.getAmount() - 1);
        slotUpdater.run();
    }

    private boolean applySoul(Player player, ItemStack item, int amount) {
        ItemMeta meta = item.getItemMeta();
        String group = meta.getPersistentDataContainer().get(soulGroupKey, PersistentDataType.STRING);
        String entry = meta.getPersistentDataContainer().get(soulEntryKey, PersistentDataType.STRING);
        Definition definition = entry == null ? null : byEntry.get(entry);
        if (definition == null || group == null || !definition.group().name().equals(group))
            return false;

        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return false;
        String key = soulLevelKey(definition.group(), definition.entry());
        int playerLevel = Math.max(1, state.getLevel());
        int storedLevel = state.getBiomeSoulLevels().getOrDefault(key, 0);
        int oldLevel = effectiveSoulLevel(state, storedLevel);
        Integer capturedLevel = meta.getPersistentDataContainer()
                .get(soulMobLevelKey, PersistentDataType.INTEGER);
        String tier = meta.getPersistentDataContainer().get(soulTierKey, PersistentDataType.STRING);
        int obtainedLevel = Math.min(playerLevel,
                capturedLevel == null ? Math.max(1, amount) : Math.max(1, capturedLevel));
        String tierName = soulTierName(tier);
        NamedTextColor tierColor = soulTierColor(tier);
        int newLevel = capturedLevel == null
                ? Math.min(playerLevel, oldLevel + Math.max(1, amount))
                : Math.max(oldLevel, obtainedLevel);

        if (newLevel == oldLevel) {
            player.sendMessage(Component.text("[" + tierName + " 바이옴 도감 Lv." + obtainedLevel + "] ", tierColor)
                    .append(Component.text(definition.nameKo(), NamedTextColor.WHITE))
                    .append(Component.text(" 도감은 이미 더 높은 레벨입니다. ", NamedTextColor.GRAY))
                    .append(Component.text("Lv." + oldLevel, NamedTextColor.YELLOW)));
            player.playSound(player.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 0.5f, 1.2f);
            return true;
        }

        state.getBiomeSoulLevels().put(key, newLevel);

        plugin.getPlayerStateManager().getYmlManager().save(player, state);
        plugin.getPlayerStateManager().recalcAll(player);
        player.sendMessage(Component.text("[" + tierName + " 바이옴 도감 Lv." + obtainedLevel + "] ", tierColor)
                .append(Component.text(definition.nameKo(), NamedTextColor.WHITE))
                .append(Component.text(" 레벨이 증가했습니다. ", NamedTextColor.GRAY))
                .append(Component.text("Lv." + oldLevel + " → Lv." + newLevel, NamedTextColor.YELLOW)));
        player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.7f, 1.5f);
        return true;
    }

    private void setHandItem(Player player, EquipmentSlot hand, ItemStack item) {
        if (hand == EquipmentSlot.HAND)
            player.getInventory().setItemInMainHand(item);
        else if (hand == EquipmentSlot.OFF_HAND)
            player.getInventory().setItemInOffHand(item);
    }

    public void applyStats(PlayerState state, BasicStats stats) {
        if (state == null || stats == null)
            return;
        for (Group group : Group.values()) {
            List<Definition> definitions = byGroup.get(group);
            int totalLevel = 0;
            boolean complete = true;
            for (Definition definition : definitions) {
                int level = effectiveSoulLevel(state,
                        state.getBiomeSoulLevels().getOrDefault(soulLevelKey(group, definition.entry()), 0));
                totalLevel += level;
                if (level <= 0)
                    complete = false;
            }
            if (!complete)
                continue;
            double averageLevel = totalLevel / (double) definitions.size();
            double value = calculateBiomeStat(group.statType(), averageLevel);
            addStat(stats, group.statType(), value);
        }
    }

    private double calculateBiomeStat(String statType, double averageLevel) {
        return plugin.getBossRegionManager().applySoulFormula(statType, averageLevel) * BIOME_STAT_MULTIPLIER;
    }

    private void addStat(BasicStats stats, String type, double value) {
        switch (type) {
            case "ATTACK" -> stats.setAttack(stats.getAttack() + value);
            case "DEFENSE" -> stats.setDefense(stats.getDefense() + value);
            case "MAX_HEALTH" -> stats.setMaxHealth(stats.getMaxHealth() + value);
            case "CRIT_CHANCE" -> stats.setCritChance(stats.getCritChance() + value);
            case "CRIT_DAMAGE" -> stats.setCritDamage(stats.getCritDamage() + value);
            case "HP_REGEN" -> stats.setHpRegen(stats.getHpRegen() + value);
            case "MAX_MANA" -> stats.setMaxMana(stats.getMaxMana() + value);
            case "EXP_GAIN" -> stats.setExpGain(stats.getExpGain() + value);
            case "EXTRA_ORE_CHANCE" -> stats.setExtraOreChance(stats.getExtraOreChance() + value);
        }
    }

    public void openCatalog(Player player) {
        PlayerState state = plugin.getPlayerStateManager().getState(player.getUniqueId());
        if (state == null)
            return;
        Component body = buildProfileBody(state);

        ActionButton back = ActionButton.builder(Component.text("이전", NamedTextColor.GRAY))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> {
                    if (audience instanceof Player p)
                        plugin.getAllMenu().openMenu(p);
                }))).width(100).build();
        ActionButton close = ActionButton.builder(Component.text("닫기", NamedTextColor.RED))
                .action(DialogAction.staticAction(ClickEvent.callback(audience -> audience.closeDialog())))
                .width(100).build();
        player.showDialog(Dialog.create(builder -> builder.empty()
                .base(DialogBase.builder(Component.text("바이옴 도감", NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                        .pause(false).afterAction(DialogBase.DialogAfterAction.NONE)
                        .body(List.of(DialogBody.plainMessage(body, 560))).build())
                .type(DialogType.multiAction(List.of(back, close), null, 2))));
    }

    public Component buildProfileBody(PlayerState state) {
        if (state == null)
            return Component.text("바이옴 도감 정보가 없습니다.", NamedTextColor.GRAY);

        Component body = Component.empty();
        for (Group group : Group.values()) {
            List<Definition> definitions = byGroup.get(group);
            int found = 0;
            int totalLevel = 0;
            Component entries = Component.empty();
            for (Definition definition : definitions) {
                int level = effectiveSoulLevel(state,
                        state.getBiomeSoulLevels().getOrDefault(soulLevelKey(group, definition.entry()), 0));
                if (level > 0)
                    found++;
                totalLevel += level;
                Component entryLine = Component.text("\n- " + definition.nameKo() + " Lv." + level,
                        level > 0 ? NamedTextColor.WHITE : NamedTextColor.DARK_GRAY)
                        .hoverEvent(biomeTooltip(definition));
                entries = entries.append(entryLine);
            }
            boolean complete = found == definitions.size();
            double averageLevel = complete ? totalLevel / (double) definitions.size() : 0.0;
            double value = complete
                    ? calculateBiomeStat(group.statType(), averageLevel)
                    : 0.0;
            body = body.append(Component.text(group.displayName(), NamedTextColor.GOLD).decorate(TextDecoration.BOLD))
                    .append(Component.text(" 수집 개수 [" + found + "/" + definitions.size() + "]", NamedTextColor.GRAY));
            if (complete) {
                body = body.append(Component.text(" 평균레벨: Lv." + format(averageLevel), NamedTextColor.AQUA));
            }
            body = body.append(Component.text(" " + group.statName() + ": +" + format(value)
                    + (group.percent() ? "%" : ""), complete ? NamedTextColor.GREEN : NamedTextColor.WHITE))
                    .append(entries).append(Component.text("\n\n"));
        }
        return body;
    }

    private int effectiveSoulLevel(PlayerState state, int storedLevel) {
        if (state == null)
            return 0;
        return Math.max(0, Math.min(storedLevel, Math.max(1, state.getLevel())));
    }

    private String format(double value) {
        return new DecimalFormat("0.##").format(value);
    }

    private Component biomeTooltip(Definition definition) {
        if (definition.biome() == null) {
            return Component.text("출현 위치: 자수정 정동 주변", NamedTextColor.AQUA)
                    .append(Component.text("\n조건: 자수정/방해석/매끄러운 현무암 근처", NamedTextColor.GRAY));
        }
        return Component.text("출현 바이옴: ", NamedTextColor.GRAY)
                .append(Component.text(biomeDisplayName(definition.biome()), NamedTextColor.AQUA))
                .append(Component.text("\n바이옴 ID: " + definition.biome(), NamedTextColor.DARK_GRAY));
    }

    private String biomeDisplayName(String biome) {
        return switch (biome) {
            case "SUNFLOWER_PLAINS" -> "해바라기 평원";
            case "DESERT" -> "사막";
            case "SAVANNA_PLATEAU" -> "사바나 고원";
            case "ERODED_BADLANDS" -> "침식된 악지";
            case "SNOWY_PLAINS" -> "눈 덮인 평원";
            case "ICE_SPIKES" -> "얼음 첨탑";
            case "FROZEN_PEAKS" -> "얼어붙은 봉우리";
            case "SNOWY_BEACH" -> "눈 덮인 해변";
            case "MEADOW" -> "목초지";
            case "SNOWY_SLOPES" -> "눈 덮인 비탈";
            case "JAGGED_PEAKS" -> "뾰족한 봉우리";
            case "STONY_PEAKS" -> "돌 봉우리";
            case "FLOWER_FOREST" -> "꽃 숲";
            case "CHERRY_GROVE" -> "벚나무 숲";
            case "DARK_FOREST" -> "어두운 숲";
            case "BAMBOO_JUNGLE" -> "대나무 정글";
            case "OLD_GROWTH_BIRCH_FOREST" -> "원시 자작나무 숲";
            case "OLD_GROWTH_PINE_TAIGA" -> "원시 소나무 타이가";
            case "OLD_GROWTH_SPRUCE_TAIGA" -> "원시 가문비 타이가";
            case "PALE_GARDEN" -> "창백한 정원";
            case "RIVER" -> "강";
            case "FROZEN_RIVER" -> "얼어붙은 강";
            case "SWAMP" -> "늪";
            case "MANGROVE_SWAMP" -> "맹그로브 늪";
            case "DEEP_OCEAN" -> "깊은 바다";
            case "FROZEN_OCEAN" -> "얼어붙은 바다";
            case "DEEP_COLD_OCEAN" -> "깊고 차가운 바다";
            case "WARM_OCEAN" -> "따뜻한 바다";
            case "MUSHROOM_FIELDS" -> "버섯 들판";
            case "WOODED_BADLANDS" -> "나무가 우거진 악지";
            case "WINDSWEPT_SAVANNA" -> "바람이 세찬 사바나";
            case "LUSH_CAVES" -> "무성한 동굴";
            case "DRIPSTONE_CAVES" -> "점적석 동굴";
            default -> biome;
        };
    }

    private String soulLevelKey(Group group, String entry) {
        return group.name() + "." + entry;
    }

    private String biomeName(Location location) {
        World world = location.getWorld();
        if (world == null)
            return "";
        Biome biome = world.getBiome(location.getBlockX(), location.getBlockY(), location.getBlockZ());
        NamespacedKey key = Registry.BIOME.getKey(biome);
        return key == null ? biome.toString().toUpperCase(Locale.ROOT) : key.getKey().toUpperCase(Locale.ROOT);
    }

    private boolean isAmethystGeode(Location location) {
        World world = location.getWorld();
        if (world == null)
            return false;
        Set<Material> geode = Set.of(Material.AMETHYST_BLOCK, Material.BUDDING_AMETHYST,
                Material.AMETHYST_CLUSTER, Material.CALCITE, Material.SMOOTH_BASALT);
        int found = 0;
        int ox = location.getBlockX();
        int oy = location.getBlockY();
        int oz = location.getBlockZ();
        for (int x = -GEODE_SCAN_RADIUS; x <= GEODE_SCAN_RADIUS; x += 2) {
            for (int y = -GEODE_SCAN_RADIUS; y <= GEODE_SCAN_RADIUS; y += 2) {
                for (int z = -GEODE_SCAN_RADIUS; z <= GEODE_SCAN_RADIUS; z += 2) {
                    if (geode.contains(world.getBlockAt(ox + x, oy + y, oz + z).getType())
                            && ++found >= GEODE_REQUIRED_BLOCKS)
                        return true;
                }
            }
        }
        return false;
    }

    private void registerDefinitions() {
        add(Group.PLAINS, "SUNFLOWER_PLAINS", "SUNFLOWER_ZOMBIE", "해바라기 좀비", EntityType.ZOMBIE, Material.SUNFLOWER);
        add(Group.PLAINS, "DESERT", "MUMMY_WARRIOR", "미라 전사", EntityType.HUSK, Material.SANDSTONE);
        add(Group.PLAINS, "SAVANNA_PLATEAU", "SAVANNA_RAIDER", "초원 약탈자", EntityType.SKELETON, Material.HAY_BLOCK);
        add(Group.PLAINS, "ERODED_BADLANDS", "RED_CANYON_ARCHER", "붉은 협곡 궁수", EntityType.SKELETON,
                Material.RED_TERRACOTTA);

        add(Group.SNOW, "SNOWY_PLAINS", "SNOW_ZOMBIE", "설원 좀비", EntityType.ZOMBIE, Material.SNOW_BLOCK);
        add(Group.SNOW, "ICE_SPIKES", "FROST_ARCHER", "서리 궁수", EntityType.STRAY, Material.PACKED_ICE);
        add(Group.SNOW, "FROZEN_PEAKS", "FROZEN_SENTINEL", "빙결 파수꾼", EntityType.ZOMBIE, Material.BLUE_ICE);
        add(Group.SNOW, "SNOWY_BEACH", "SNOW_BEACH_WANDERER", "눈해변 방랑자", EntityType.SKELETON, Material.WHITE_CONCRETE);

        add(Group.MOUNTAIN, "MEADOW", "WILDFLOWER_GUARDIAN", "들꽃 수호자", EntityType.ZOMBIE, Material.POPPY);
        add(Group.MOUNTAIN, "SNOWY_SLOPES", "AVALANCHE_ZOMBIE", "눈사태 좀비", EntityType.ZOMBIE, Material.WHITE_WOOL);
        add(Group.MOUNTAIN, "JAGGED_PEAKS", "CLIFF_SENTINEL", "절벽 파수꾼", EntityType.SKELETON, Material.GOAT_HORN);
        add(Group.MOUNTAIN, "STONY_PEAKS", "STONE_WATCHER", "암석 감시자", EntityType.ZOMBIE, Material.STONE);

        add(Group.FOREST, "FLOWER_FOREST", "POLLEN_SKELETON", "꽃가루 스켈레톤", EntityType.SKELETON, Material.DANDELION);
        add(Group.FOREST, "CHERRY_GROVE", "CHERRY_WRAITH", "벚꽃 망령", EntityType.ZOMBIE, Material.CHERRY_LEAVES);
        add(Group.FOREST, "DARK_FOREST", "SHADE_STALKER", "그늘 추적자", EntityType.ZOMBIE, Material.DARK_OAK_LEAVES);
        add(Group.FOREST, "BAMBOO_JUNGLE", "BAMBOO_SPEARMAN", "대나무 창병", EntityType.ZOMBIE, Material.BAMBOO_BLOCK);

        add(Group.ANCIENT_FOREST, "OLD_GROWTH_BIRCH_FOREST", "ANCIENT_BIRCH_ZOMBIE", "고목 좀비", EntityType.ZOMBIE,
                Material.BIRCH_LOG);
        add(Group.ANCIENT_FOREST, "OLD_GROWTH_PINE_TAIGA", "FANG_WOLF_SOLDIER", "송곳니 늑대병", EntityType.ZOMBIE,
                Material.BONE_BLOCK);
        add(Group.ANCIENT_FOREST, "OLD_GROWTH_SPRUCE_TAIGA", "SPRUCE_SENTINEL", "가문비 파수꾼", EntityType.SKELETON,
                Material.SPRUCE_LOG);
        add(Group.ANCIENT_FOREST, "PALE_GARDEN", "PALE_WATCHER", "창백한 감시자", EntityType.ZOMBIE,
                Material.PALE_OAK_LEAVES);

        add(Group.SWAMP, "RIVER", "RIVERBED_DROWNED", "강바닥 드라운드", EntityType.DROWNED, Material.CLAY);
        add(Group.SWAMP, "FROZEN_RIVER", "GLACIER_DROWNED", "빙하 익사자", EntityType.DROWNED, Material.ICE);
        add(Group.SWAMP, "SWAMP", "SWAMP_INFECTED", "늪지 감염체", EntityType.ZOMBIE, Material.LILY_PAD);
        add(Group.SWAMP, "MANGROVE_SWAMP", "MUD_AMBUSHER", "진흙 잠복자", EntityType.DROWNED, Material.MUD);

        add(Group.OCEAN, "DEEP_OCEAN", "ABYSS_DROWNED", "심해 드라운드", EntityType.DROWNED, Material.PRISMARINE);
        add(Group.OCEAN, "FROZEN_OCEAN", "FROZEN_SEA_GUARDIAN", "빙해 수호자", EntityType.DROWNED,
                Material.LIGHT_BLUE_CONCRETE);
        add(Group.OCEAN, "DEEP_COLD_OCEAN", "COLD_CURRENT_WATCHER", "한류 감시자", EntityType.DROWNED, Material.KELP);
        add(Group.OCEAN, "WARM_OCEAN", "CORAL_DROWNED", "산호 드라운드", EntityType.DROWNED, Material.TUBE_CORAL_BLOCK);

        add(Group.RARE_TERRAIN, "MUSHROOM_FIELDS", "MUSHROOM_INFECTED", "버섯 감염체", EntityType.ZOMBIE,
                Material.RED_MUSHROOM_BLOCK);
        add(Group.RARE_TERRAIN, "WOODED_BADLANDS", "PLATEAU_BANDIT", "고원 도적", EntityType.SKELETON, Material.DEAD_BUSH);
        add(Group.RARE_TERRAIN, "WINDSWEPT_SAVANNA", "STORM_HUNTER", "폭풍 사냥꾼", EntityType.SKELETON,
                Material.LIGHTNING_ROD);

        add(Group.CAVE, "LUSH_CAVES", "MOSS_ZOMBIE", "이끼 좀비", EntityType.ZOMBIE, Material.MOSS_BLOCK);
        add(Group.CAVE, "DRIPSTONE_CAVES", "DRIPSTONE_SKELETON", "종유석 해골", EntityType.SKELETON,
                Material.DRIPSTONE_BLOCK);
        add(Group.CAVE, null, "AMETHYST_RESONANT", "자수정 공명체", EntityType.SKELETON, Material.AMETHYST_BLOCK);
    }

    private void add(Group group, String biome, String entry, String nameKo, EntityType type, Material item) {
        Definition definition = new Definition(group, biome, entry, nameKo, type, item);
        byEntry.put(entry, definition);
        byGroup.get(group).add(definition);
        if (biome != null)
            byBiome.computeIfAbsent(biome, ignored -> new ArrayList<>()).add(definition);
    }

    private record Definition(Group group, String biome, String entry, String nameKo, EntityType type, Material item) {
    }

    private record BiomeSoulLevelRoll(String tier, int level) {
    }

    private record EquipmentPreset(
            int[] armorTiers,
            int weaponTier,
            int weaponType,
            TrimPattern[] trimPatterns,
            TrimMaterial[] trimMaterials) {
    }

    private enum EquipmentRarity {
        NORMAL("노말", 3, "white", org.bukkit.ChatColor.WHITE, NamedTextColor.WHITE),
        RARE("희귀", 5, "aqua", org.bukkit.ChatColor.AQUA, NamedTextColor.AQUA),
        EPIC("레어", 10, "green", org.bukkit.ChatColor.GREEN, NamedTextColor.GREEN),
        MYTHIC("신화", 20, "purple", org.bukkit.ChatColor.LIGHT_PURPLE, NamedTextColor.LIGHT_PURPLE),
        LEGENDARY("레전", 20, "red", org.bukkit.ChatColor.RED, NamedTextColor.RED);

        private final String displayName;
        private final int resourceMultiplier;
        private final String teamSuffix;
        private final org.bukkit.ChatColor glowColor;
        private final NamedTextColor textColor;

        EquipmentRarity(String displayName,
                int resourceMultiplier,
                String teamSuffix,
                org.bukkit.ChatColor glowColor,
                NamedTextColor textColor) {
            this.displayName = displayName;
            this.resourceMultiplier = resourceMultiplier;
            this.teamSuffix = teamSuffix;
            this.glowColor = glowColor;
            this.textColor = textColor;
        }

        String displayName() {
            return displayName;
        }

        int resourceMultiplier() {
            return resourceMultiplier;
        }

        String teamName() {
            return EQUIPMENT_GLOW_TEAM_PREFIX + teamSuffix;
        }

        org.bukkit.ChatColor glowColor() {
            return glowColor;
        }

        NamedTextColor textColor() {
            return textColor;
        }
    }

    private enum Group {
        PLAINS("평야 계열", "ATTACK", "공격력", false),
        SNOW("설원 / 얼음 계열", "DEFENSE", "방어력", false),
        MOUNTAIN("산악 / 비탈 계열", "MAX_HEALTH", "최대 체력", false),
        FOREST("산림 계열", "CRIT_CHANCE", "치명타 확률", true),
        ANCIENT_FOREST("원시림 / 아주 빽빽한 숲 계열", "CRIT_DAMAGE", "치명타 피해", false),
        SWAMP("습지 / 강 계열", "HP_REGEN", "체력 재생", false),
        OCEAN("해양 계열", "MAX_MANA", "최대 마나", false),
        RARE_TERRAIN("희귀 지형 계열", "EXP_GAIN", "경험치 획득량", true),
        CAVE("동굴 계열", "EXTRA_ORE_CHANCE", "추가 광물 확률", true);

        private final String displayName;
        private final String statType;
        private final String statName;
        private final boolean percent;

        Group(String displayName, String statType, String statName, boolean percent) {
            this.displayName = displayName;
            this.statType = statType;
            this.statName = statName;
            this.percent = percent;
        }

        String displayName() {
            return displayName;
        }

        String statType() {
            return statType;
        }

        String statName() {
            return statName;
        }

        boolean percent() {
            return percent;
        }
    }
}
