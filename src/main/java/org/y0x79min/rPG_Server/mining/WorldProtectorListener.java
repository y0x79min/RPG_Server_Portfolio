package org.y0x79min.rPG_Server.mining;

import java.util.EnumSet;
import java.util.Set;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Animals;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Creeper;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.entity.Vehicle;
import org.bukkit.entity.Villager;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.*;
import org.bukkit.event.weather.ThunderChangeEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.plugin.java.JavaPlugin;

public class WorldProtectorListener implements Listener {

    private static final int MINING_SPAWN_PROTECT_RADIUS = 30;

    private final MiningWorldManager manager;
    private final JavaPlugin plugin;

    public WorldProtectorListener(MiningWorldManager manager, JavaPlugin plugin) {
        this.manager = manager;
        this.plugin = plugin;
    }

    // =========================================================
    // 메인월드 + 튜토리얼월드: OP 아니면 블럭 파괴 차단
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (p.isOp())
            return;
        if (isMiningCopperBlock(e.getBlock())) {
            e.setDropItems(false);
            e.setExpToDrop(0);
            return;
        }
        if (isMiningSpawnProtected(e.getBlock())) {
            e.setCancelled(true);
            p.sendMessage("§c마이닝 월드 스폰 주변에서는 블록을 파괴할 수 없습니다.");
            return;
        }
        if (!isProtectedBuildWorld(e.getBlock().getWorld()))
            return;

        e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onBlockUse(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK)
            return;
        if (e.getClickedBlock() == null)
            return;

        Material type = e.getClickedBlock().getType();

        if (type == Material.ANVIL
                || type == Material.CHIPPED_ANVIL
                || type == Material.DAMAGED_ANVIL
                || type == Material.ENCHANTING_TABLE) {

            e.setCancelled(true);
            e.setUseInteractedBlock(Event.Result.DENY);
            e.setUseItemInHand(Event.Result.DENY);

            e.getPlayer().sendMessage("§c이 기능은 사용할 수 없습니다.");
        }
    }

    // =========================================================
    // 메인월드 + 튜토리얼월드: OP 아니면 블럭 설치 차단
    // TNT 설치도 여기서 같이 막힘
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        if (p.isOp())
            return;
        if (isMiningCopperBlock(e.getBlockPlaced())) {
            e.setCancelled(true);
            p.sendMessage("§c마이닝 월드에서는 구리 관련 블록을 설치할 수 없습니다.");
            return;
        }
        if (isMiningSpawnProtected(e.getBlockPlaced())) {
            e.setCancelled(true);
            p.sendMessage("§c마이닝 월드 스폰 주변에서는 블록을 설치할 수 없습니다.");
            return;
        }
        if (!isProtectedBuildWorld(e.getBlock().getWorld()))
            return;

        e.setCancelled(true);
    }

    // =========================================================
    // 침대폭발
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent e) {
        Block block = e.getBlock();
        Material type = block.getType();

        // 침대 폭발 + 리스폰 앵커 폭발 차단
        if (isBed(type) || type == Material.RESPAWN_ANCHOR) {
            e.setCancelled(true);
            e.blockList().clear();
            e.setYield(0.0f);
        }
    }

    private boolean isBed(Material type) {
        return type.name().endsWith("_BED");
    }

    // =========================================================
    // 레드스톤 관련 차단
    // =========================================================
    private static final Set<Material> BLOCKED_REDSTONE_BLOCKS = EnumSet.of(
            Material.REDSTONE_WIRE, // 레드스톤 가루 설치 후 블록
            Material.PISTON, // 일반 피스톤
            Material.STICKY_PISTON, // 끈끈이 피스톤
            Material.REPEATER, // 레드스톤 리피터
            Material.COMPARATOR // 레드스톤 비교기
    );

    @EventHandler(ignoreCancelled = true)
    public void onPlaceRedstoneBlocks(BlockPlaceEvent e) {
        Material type = e.getBlockPlaced().getType();

        if (!BLOCKED_REDSTONE_BLOCKS.contains(type))
            return;

        e.setCancelled(true);
        e.getPlayer().sendMessage("§c이 아이템은 설치할 수 없습니다.");
    }

    // =========================================================
    // 모든 월드: 농작물 밟힘 차단 + 침대 폭발 방지
    // FARMLAND -> DIRT 되는 것 방지
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onPhysicalBlockTrample(PlayerInteractEvent e) {
        Block block = e.getClickedBlock();
        if (block == null)
            return;

        Action action = e.getAction();
        Material type = block.getType();

        // 침대 폭발 방지
        // 침대는 부수는 건 허용하고, 네더/엔드에서 우클릭해서 터지는 것만 차단
        if (action == Action.RIGHT_CLICK_BLOCK && isBed(type)) {
            World.Environment env = block.getWorld().getEnvironment();

            if (env == World.Environment.NETHER || env == World.Environment.THE_END) {
                e.setCancelled(true);
                e.getPlayer().sendMessage("§c이 월드에서는 침대를 사용할 수 없습니다.");
            }

            return;
        }

        // 농작물 밟힘 / 거북알 밟힘 방지
        if (action != Action.PHYSICAL)
            return;

        if (type == Material.FARMLAND || type == Material.TURTLE_EGG) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityTrampleBlock(org.bukkit.event.entity.EntityInteractEvent e) {
        Material type = e.getBlock().getType();

        if (type == Material.FARMLAND || type == Material.TURTLE_EGG) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent e) {
        if (!isProtectedBuildWorld(e.getBlock().getWorld()))
            return;

        e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onBucketFill(PlayerBucketFillEvent e) {
        Player p = e.getPlayer();
        if (p.isOp())
            return;
        if (!isProtectedBuildWorld(e.getBlockClicked().getWorld()))
            return;

        e.setCancelled(true);
    }

    // =========================================================
    // 메인월드 + 튜토리얼월드: 표지판 글자 수정 차단
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onSignChange(SignChangeEvent e) {
        Player p = e.getPlayer();
        if (p.isOp())
            return;
        if (!isProtectedBuildWorld(e.getBlock().getWorld()))
            return;

        e.setCancelled(true);
    }

    // =========================================================
    // 모든 월드: 동물 번식 차단
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onBreed(EntityBreedEvent e) {
        e.getBreeder().sendMessage("§c동물 번식은 렉 방지를 위해 막아두었습니다.");
        e.setCancelled(true);
    }

    // =========================================================
    // 메인월드 + 튜토리얼월드: 물/용암 양동이 사용 차단
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        Player p = e.getPlayer();
        if (p.isOp())
            return;
        if (!isProtectedBuildWorld(e.getBlockClicked().getWorld()))
            return;

        Material bucket = e.getBucket();
        if (bucket == Material.WATER_BUCKET || bucket == Material.LAVA_BUCKET) {
            e.setCancelled(true);
        }
    }

    // 불사의토템 불토 방지
    @EventHandler
    public void onTotemUse(EntityResurrectEvent e) {
        if (!(e.getEntity() instanceof Player p))
            return;

        // 불사의 토템 발동 막기
        e.setCancelled(true);

        // p.sendMessage("§c이 서버에서는 불사의 토템을 사용할 수 없습니다.");
    }

    // =========================================================
    // 메인월드 + 튜토리얼월드:
    // 라이터/화염구 사용 차단
    // 엔드 크리스탈/보트/마인카트 설치 차단
    // 디스펜서/드로퍼 우클릭 사용 차단
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onDangerousInteract(PlayerInteractEvent e) {
        Player p = e.getPlayer();
        if (p.isOp())
            return;

        Material itemType = e.getItem() == null ? Material.AIR : e.getItem().getType();

        // 모든 월드: 폭죽 사용 금지
        if (itemType == Material.FIREWORK_ROCKET) {
            e.setCancelled(true);
            e.setUseItemInHand(Event.Result.DENY);
            p.sendMessage("§7[§a달숲 서버§7]§c폭죽은 사용할 수 없습니다.");
            return;
        }

        World world = null;

        if (e.getClickedBlock() != null) {
            world = e.getClickedBlock().getWorld();
        } else {
            world = p.getWorld();
        }

        if (!isProtectedBuildWorld(world))
            return;

        // 디스펜서/드로퍼 열기 자체 차단
        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && e.getClickedBlock() != null) {
            Material clicked = e.getClickedBlock().getType();

            if (clicked == Material.DISPENSER || clicked == Material.DROPPER) {
                e.setCancelled(true);
                return;
            }
            if (clicked == Material.FLOWER_POT
                    || clicked.name().endsWith("_POT")
                    || clicked == Material.DECORATED_POT
                    || clicked == Material.CHISELED_BOOKSHELF
                    || clicked == Material.COMPOSTER
                    || clicked == Material.BEEHIVE
                    || clicked == Material.BEE_NEST
                    || clicked == Material.CAKE
                    || clicked == Material.SUSPICIOUS_SAND
                    || clicked == Material.SUSPICIOUS_GRAVEL) {
                e.setCancelled(true);
                return;
            }
        }

        // 라이터 / 화염구
        if (itemType == Material.FLINT_AND_STEEL || itemType == Material.FIRE_CHARGE) {
            e.setCancelled(true);
            return;
        }

        // 엔드 크리스탈
        if (itemType == Material.END_CRYSTAL) {
            e.setCancelled(true);
            return;
        }

        // 보트 / 마인카트 / 뗏목
        if (isBoatOrMinecartItem(itemType)) {
            e.setCancelled(true);
        }
    }

    // =========================================================
    // 마이닝월드: 비/천둥 금지
    // =========================================================
    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onElytraGlide(EntityToggleGlideEvent e) {
        if (!e.isGliding())
            return;
        if (!(e.getEntity() instanceof Player p))
            return;
        if (p.isOp())
            return;

        e.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (p.isOnline()) {
                p.setGliding(false);
            }
        });
        p.sendMessage("§7[§a달숲 서버§7]§c겉날개 비행은 사용할 수 없습니다.");
    }

    @EventHandler(ignoreCancelled = true, priority = EventPriority.HIGHEST)
    public void onPlayerFireworkLaunch(ProjectileLaunchEvent e) {
        if (!(e.getEntity() instanceof Firework firework))
            return;
        if (!(firework.getShooter() instanceof Player p))
            return;
        if (p.isOp())
            return;

        e.setCancelled(true);
        if (p.isGliding()) {
            p.setGliding(false);
            p.sendMessage("§7[§a달숲 서버§7]§c겉날개 비행 중 폭죽은 사용할 수 없습니다.");
        } else {
            p.sendMessage("§7[§a달숲 서버§7]§c폭죽은 사용할 수 없습니다.");
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMiningWorldWeatherChange(WeatherChangeEvent e) {
        if (!manager.isMiningWorld(e.getWorld()))
            return;

        // 맑음 -> 비로 바뀌려는 경우만 차단
        if (e.toWeatherState()) {
            e.setCancelled(true);
            clearWeather(e.getWorld());
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onMiningWorldThunderChange(ThunderChangeEvent e) {
        if (!manager.isMiningWorld(e.getWorld()))
            return;

        // 천둥 시작만 차단
        if (e.toThunderState()) {
            e.setCancelled(true);
            clearWeather(e.getWorld());
        }
    }

    private void clearWeather(World world) {
        if (world == null)
            return;

        world.setStorm(false);
        world.setThundering(false);
        world.setWeatherDuration(0);
        world.setThunderDuration(0);
        world.setClearWeatherDuration(20 * 60 * 60);
    }

    // =========================================================
    // 메인월드 + 튜토리얼월드: TNT 점화 차단
    // 이미 설치된 TNT, 레드스톤 점화 등 방지
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onTntPrime(TNTPrimeEvent e) {
        if (!isProtectedBuildWorld(e.getBlock().getWorld()))
            return;

        e.setCancelled(true);
    }

    // =========================================================
    // 메인월드 + 튜토리얼월드:
    // 엔드 크리스탈 / 보트 / 마인카트 / 아머스탠드 같은 설치형 엔티티 차단
    //
    // 전체 EntitySpawnEvent를 막으면 튜토리얼 NPC, 텍스트디스플레이,
    // 커스텀몹까지 막힐 수 있어서 이렇게 설치형만 막는 게 안전함.
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onEntityPlace(EntityPlaceEvent e) {
        if (e.getPlayer() != null && e.getPlayer().isOp())
            return;
        if (!isProtectedBuildWorld(e.getEntity().getWorld()))
            return;

        Entity entity = e.getEntity();

        if (entity instanceof EnderCrystal
                || entity instanceof ArmorStand
                || entity instanceof Minecart
                || entity instanceof Vehicle) {
            e.setCancelled(true);
        }
    }

    // =========================================================
    // 메인월드 + 튜토리얼월드: 디스펜서/드로퍼 작동 차단
    // 물/용암/TNT/화살 등 발사 자체 차단
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onDispense(BlockDispenseEvent e) {
        if (!isProtectedBuildWorld(e.getBlock().getWorld()))
            return;

        Material blockType = e.getBlock().getType();
        if (blockType == Material.DISPENSER || blockType == Material.DROPPER) {
            e.setCancelled(true);
        }
    }

    // =========================================================
    // 메인월드 + 튜토리얼월드: 아이템 액자 조작 차단
    // 아이템 넣기 / 빼기 / 회전 방지
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onItemFrameInteract(PlayerInteractEntityEvent e) {
        if (e.getPlayer().isOp())
            return;
        if (!isProtectedBuildWorld(e.getRightClicked().getWorld()))
            return;

        if (e.getRightClicked() instanceof ItemFrame) {

            e.setCancelled(true);
        }
    }

    // =========================================================
    // 메인월드 + 튜토리얼월드: 그림/액자 설치 차단
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent e) {
        Player p = e.getPlayer();
        if (p != null && p.isOp())
            return;
        if (!isProtectedBuildWorld(e.getEntity().getWorld()))
            return;

        e.setCancelled(true);
    }

    // =========================================================
    // 메인월드 + 튜토리얼월드: 그림/액자 파괴 차단
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent e) {
        if (!isProtectedBuildWorld(e.getEntity().getWorld()))
            return;

        if (e.getRemover() instanceof Player p && p.isOp())
            return;

        e.setCancelled(true);
    }

    // =========================================================
    // 메인월드 + 튜토리얼월드: 갑옷거치대 장비 조작 차단
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onArmorStandManipulate(PlayerArmorStandManipulateEvent e) {
        if (e.getPlayer().isOp())
            return;
        if (!isProtectedBuildWorld(e.getRightClicked().getWorld()))
            return;

        e.setCancelled(true);
    }

    // =========================================================
    // 메인월드 + 튜토리얼월드:
    // 주민/동물/아머스탠드/액자/그림 피해 차단
    //
    // 기존 몬스터 데미지 리스너에서 메인월드 차단이 있어도,
    // MonsterInstance 없는 주민/동물은 리스너가 return 하면서
    // 바닐라 데미지가 들어갈 수 있음. 그래서 여기서 막는 게 안전함.
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onProtectedEntityDamage(EntityDamageByEntityEvent e) {
        if (!isProtectedBuildWorld(e.getEntity().getWorld()))
            return;

        if (e.getDamager() instanceof Player p && p.isOp())
            return;

        Entity entity = e.getEntity();

        if (entity instanceof Villager
                || entity instanceof Animals
                || entity instanceof ArmorStand
                || entity instanceof Hanging
                || entity instanceof ItemFrame) {
            e.setCancelled(true);
        }
    }

    // =========================================================
    // 모든 월드: 폭발 방지
    // 크리퍼는 폭발 연출/데미지는 가능, 블럭 파괴만 제거
    // 나머지 폭발은 이벤트 자체 취소
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent e) {
        if (e.getEntity() instanceof Creeper) {
            e.blockList().clear();
            return;
        }

        e.setCancelled(true);
        e.blockList().clear();
    }

    // =========================================================
    // 모든 월드: 불은 잠깐 붙을 수 있지만 1초 뒤 제거
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onIgnite(BlockIgniteEvent e) {
        Location loc = e.getBlock().getLocation();

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            Block b = loc.getBlock();

            if (b.getType() == Material.FIRE || b.getType() == Material.SOUL_FIRE) {
                b.setType(Material.AIR, false);
            }
        }, 20L);
    }

    // =========================================================
    // 모든 월드: 불에 타서 블럭 사라지는 것 방지
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onBurn(BlockBurnEvent e) {
        e.setCancelled(true);
    }

    // =========================================================
    // 모든 월드: 불 번짐 방지
    // 기존처럼 모든 BlockSpreadEvent를 막지 않고 불만 막음
    // =========================================================
    @EventHandler(ignoreCancelled = true)
    public void onSpread(BlockSpreadEvent e) {
        Material sourceType = e.getSource().getType();

        if (sourceType == Material.FIRE || sourceType == Material.SOUL_FIRE) {
            e.setCancelled(true);
        }
    }

    // =========================================================
    // 보호 대상 월드
    // 메인월드 + tutorial 월드
    // =========================================================
    private boolean isProtectedBuildWorld(World w) {
        if (w == null)
            return false;

        String name = w.getName();

        return name.equals(manager.getMainWorldName())
                || name.equalsIgnoreCase("tutorial")
                || name.equalsIgnoreCase("PartyQuestWorld");
    }

    private boolean isMiningSpawnProtected(Block block) {
        if (block == null)
            return false;

        World world = block.getWorld();
        if (!manager.isMiningWorld(world))
            return false;

        Location spawn = world.getSpawnLocation();
        int dx = block.getX() - spawn.getBlockX();
        int dz = block.getZ() - spawn.getBlockZ();

        return dx * dx + dz * dz <= MINING_SPAWN_PROTECT_RADIUS * MINING_SPAWN_PROTECT_RADIUS;
    }

    private boolean isMiningCopperBlock(Block block) {
        if (block == null || !manager.isMiningWorld(block.getWorld()))
            return false;

        Material type = block.getType();
        if (!type.isBlock())
            return false;
        if (type == Material.RAW_COPPER_BLOCK)
            return false;

        String name = type.name();
        return name.contains("COPPER") && !name.endsWith("_ORE");
    }

    private boolean isBoatOrMinecartItem(Material type) {
        if (type == null)
            return false;

        String name = type.name();

        return type == Material.MINECART
                || name.endsWith("_MINECART")
                || name.endsWith("_BOAT")
                || name.endsWith("_CHEST_BOAT")
                || name.endsWith("_RAFT")
                || name.endsWith("_CHEST_RAFT");
    }
}
