// IslandPermissionListener.java
package org.y0x79min.rPG_Server.island;

import org.bukkit.NamespacedKey;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import io.papermc.paper.event.player.PlayerOpenSignEvent;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Sign;
import org.bukkit.block.TileState;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.StorageMinecart;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.SignChangeEvent;
import org.bukkit.event.block.Action;
import org.bukkit.event.hanging.HangingBreakByEntityEvent;
import org.bukkit.event.hanging.HangingPlaceEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.vehicle.VehicleCreateEvent;
import org.bukkit.event.weather.ThunderChangeEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.UUID;

public class IslandPermissionListener implements Listener {

    private final IslandManager manager;
    private final IslandStore store;

    private final NamespacedKey OWNER_KEY;

    // perms bit
    public static final int PERM_PLACE = 1;       // 설치
    public static final int PERM_BREAK = 2;       // 파괴
    public static final int PERM_CHEST_ALL = 4;   // 모든상자 접근

    public IslandPermissionListener(IslandManager manager) {
        this.manager = manager;
        this.store = manager.getStore();
        this.OWNER_KEY = new NamespacedKey(manager.getPlugin(), "island_owner");
    }

    private boolean isIslandWorld(World w) {
        return manager.isIslandWorld(w);
    }

    @EventHandler(ignoreCancelled = true)
    public void onWaterFreeze(BlockFormEvent e) {
        if (!isIslandWorld(e.getBlock().getWorld())) return;
        if (e.getNewState().getType() == Material.ICE) {
            e.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onWeatherChange(WeatherChangeEvent e) {
        if (!isIslandWorld(e.getWorld())) return;
        if (e.toWeatherState()) {
            e.setCancelled(true);
            e.getWorld().setStorm(false);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onThunderChange(ThunderChangeEvent e) {
        if (!isIslandWorld(e.getWorld())) return;
        if (e.toThunderState()) {
            e.setCancelled(true);
            e.getWorld().setThundering(false);
        }
    }

    private UUID islandOwnerAt(Block b) {
        if (b == null) return null;
        return manager.getIslandOwnerAt(b.getLocation());
    }

    private UUID islandOwnerAt(Entity entity) {
        if (entity == null) return null;
        return manager.getIslandOwnerAt(entity.getLocation());
    }

    private boolean isStorage(BlockState st) {
        return st instanceof InventoryHolder;
    }

    private boolean isSign(BlockState st) {
        return st instanceof Sign;
    }

    private UUID getBlockOwner(BlockState st) {
        if (!(st instanceof TileState ts)) return null;
        PersistentDataContainer pdc = ts.getPersistentDataContainer();
        String s = pdc.get(OWNER_KEY, PersistentDataType.STRING);
        if (s == null) return null;
        try { return UUID.fromString(s); } catch (IllegalArgumentException e) { return null; }
    }

    private void setBlockOwner(BlockState st, UUID owner) {
        if (!(st instanceof TileState ts)) return;
        ts.getPersistentDataContainer().set(OWNER_KEY, PersistentDataType.STRING, owner.toString());
        ts.update(true, false);
    }

    private int getPerm(UUID owner, UUID who) {
        if (owner.equals(who)) return PERM_PLACE | PERM_BREAK | PERM_CHEST_ALL;
        return store.getWhitelistPerm(owner, who); // -1이면 화이트리스트 아님
    }

    private boolean has(int perm, int bit) { return (perm & bit) != 0; }
    private boolean canAllChest(int perm) { return has(perm, PERM_CHEST_ALL); }

    private boolean commonDeny(UUID islandOwner, Player p, int x, int y, int z) {
        // 배드락 아래 설치/작업 금지
        if (y < manager.getMinBuildY()) return true;

        // 셀 밖 / 현재 허용 넓이 밖 금지
        if (!manager.isInsideCell(islandOwner, x, z)) return true;
        if (!manager.isInsideCurrentBorder(islandOwner, x, z)) return true;

        // 입장권한 자체가 없으면 작업 금지
        if (!manager.canEnterIsland(islandOwner, p.getUniqueId())) return true;

        return false;
    }

    private boolean denyEntityAction(Entity entity, Player p, int requiredPerm) {
        UUID owner = islandOwnerAt(entity);
        if (owner == null) return true;

        Location loc = entity.getLocation();
        if (commonDeny(owner, p, loc.getBlockX(), loc.getBlockY(), loc.getBlockZ())) return true;

        int perm = getPerm(owner, p.getUniqueId());
        return perm < 0 || !has(perm, requiredPerm);
    }

    private boolean denyItemFrameInteract(ItemFrame itemFrame, Player p) {
        UUID owner = islandOwnerAt(itemFrame);
        if (owner == null) return true;

        Location loc = itemFrame.getLocation();
        if (commonDeny(owner, p, loc.getBlockX(), loc.getBlockY(), loc.getBlockZ())) return true;

        int perm = getPerm(owner, p.getUniqueId());
        return perm < 0 || (!has(perm, PERM_PLACE) && !has(perm, PERM_BREAK));
    }

    // ===== 설치 =====
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        Player p = e.getPlayer();
        Block placed = e.getBlockPlaced();
        World w = placed.getWorld();
        if (!isIslandWorld(w)) return;

        UUID owner = islandOwnerAt(placed);
        if (owner == null) {
            e.setCancelled(true);
            return;
        }

        int x = placed.getX();
        int y = placed.getY();
        int z = placed.getZ();

        if (commonDeny(owner, p, x, y, z)) {
            e.setCancelled(true);
            return;
        }

        int perm = getPerm(owner, p.getUniqueId());
        if (perm < 0 || !has(perm, PERM_PLACE)) {
            e.setCancelled(true);
            return;
        }

        // 높이 제한
        if (manager.isOverBuildHeight(owner, y)) {
            e.setCancelled(true);

            int maxY = manager.getBuildMaxY(owner);
            p.sendMessage("§c팜 높이 제한을 초과했습니다. §7현재 설치 가능 높이: §fY " + manager.getMinBuildY() + " ~ " + maxY);
            p.sendMessage("§e팜 상점에서 §f팜 높이 확장§e을 구매하면 더 높이 설치할 수 있습니다.");
            return;
        }

        // 보관류면 "본인상자" 판별을 위해 owner 태깅
        BlockState st = placed.getState();
        if (isStorage(st) || isSign(st)) {
            setBlockOwner(st, p.getUniqueId());
        }
    }

    // ===== 파괴 =====
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        Block b = e.getBlock();
        World w = b.getWorld();
        if (!isIslandWorld(w)) return;

        UUID owner = islandOwnerAt(b);
        if (owner == null) {
            e.setCancelled(true);
            return;
        }

        int x = b.getX();
        int y = b.getY();
        int z = b.getZ();

        if (commonDeny(owner, p, x, y, z)) {
            e.setCancelled(true);
            return;
        }

        int perm = getPerm(owner, p.getUniqueId());
        if (perm < 0 || !has(perm, PERM_BREAK)) {
            e.setCancelled(true);
            return;
        }

        // 보관류 파괴는 "상자권한"도 같이 적용
        BlockState st = b.getState();
        if (isStorage(st)) {
            if (canAllChest(perm)) return;

            UUID chestOwner = getBlockOwner(st);
            if (chestOwner == null || !chestOwner.equals(p.getUniqueId())) {
                e.setCancelled(true);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSignOpen(PlayerOpenSignEvent e) {
        Sign sign = e.getSign();
        if (sign == null) return;

        Block b = sign.getBlock();
        if (!canEditSign(e.getPlayer(), b, sign)) {
            e.setCancelled(true);
            e.getPlayer().sendMessage("§c이 표지판을 설치한 사람만 수정할 수 있습니다.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onSignChange(SignChangeEvent e) {
        Block b = e.getBlock();
        if (!isIslandWorld(b.getWorld())) return;

        BlockState st = b.getState();
        if (st instanceof Sign sign && !canEditSign(e.getPlayer(), b, sign)) {
            e.setCancelled(true);
            e.getPlayer().sendMessage("§c이 표지판을 설치한 사람만 수정할 수 있습니다.");
        }
    }

    // ===== 상자/보관류 접근(우클릭) =====
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getClickedBlock() == null) return;

        Player p = e.getPlayer();
        Block b = e.getClickedBlock();
        World w = b.getWorld();
        if (!isIslandWorld(w)) return;

        BlockState st = b.getState();

        if (e.getAction() == Action.RIGHT_CLICK_BLOCK && b.getType() == Material.SWEET_BERRY_BUSH) {
            UUID owner = islandOwnerAt(b);
            if (owner == null) {
                e.setCancelled(true);
                return;
            }

            int x = b.getX();
            int y = b.getY();
            int z = b.getZ();

            if (commonDeny(owner, p, x, y, z)) {
                e.setCancelled(true);
                return;
            }

            int perm = getPerm(owner, p.getUniqueId());
            if (perm < 0 || !has(perm, PERM_BREAK)) {
                e.setCancelled(true);
            }
            return;
        }

        // ✅ 핵심 수정:
        // 상자/보관류가 아니면 여기서 아무것도 막지 않음.
        // 배드락 우클릭 설치가 PlayerInteractEvent에서 먼저 캔슬되는 문제 방지.
        if (!isStorage(st)) return;

        UUID owner = islandOwnerAt(b);
        if (owner == null) {
            e.setCancelled(true);
            return;
        }

        int x = b.getX();
        int y = b.getY();
        int z = b.getZ();

        if (commonDeny(owner, p, x, y, z)) {
            e.setCancelled(true);
            return;
        }

        int perm = getPerm(owner, p.getUniqueId());
        if (perm < 0) {
            e.setCancelled(true);
            return;
        }

        if (canAllChest(perm)) return;

        UUID chestOwner = getBlockOwner(st);
        if (chestOwner == null || !chestOwner.equals(p.getUniqueId())) {
            e.setCancelled(true);
        }
    }

    private boolean canEditSign(Player player, Block signBlock, Sign sign) {
        if (player == null || signBlock == null || sign == null) return false;
        if (!isIslandWorld(signBlock.getWorld())) return true;

        UUID islandOwner = islandOwnerAt(signBlock);
        if (islandOwner == null) return false;

        int x = signBlock.getX();
        int y = signBlock.getY();
        int z = signBlock.getZ();
        if (commonDeny(islandOwner, player, x, y, z)) return false;

        UUID signOwner = getBlockOwner(sign);
        if (signOwner == null) {
            return islandOwner.equals(player.getUniqueId());
        }

        return signOwner.equals(player.getUniqueId());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHangingPlace(HangingPlaceEvent e) {
        Entity entity = e.getEntity();
        if (!isIslandWorld(entity.getWorld())) return;

        Player p = e.getPlayer();
        if (p == null || denyEntityAction(entity, p, PERM_PLACE)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHangingBreak(HangingBreakByEntityEvent e) {
        Entity entity = e.getEntity();
        if (!isIslandWorld(entity.getWorld())) return;

        if (!(e.getRemover() instanceof Player p) || denyEntityAction(entity, p, PERM_BREAK)) {
            e.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemFrameInteract(PlayerInteractEntityEvent e) {
        Entity entity = e.getRightClicked();
        if (!(entity instanceof ItemFrame itemFrame)) return;
        if (!isIslandWorld(entity.getWorld())) return;

        if (denyItemFrameInteract(itemFrame, e.getPlayer())) {
            e.setCancelled(true);
        }
    }

    // ✅ 버킷으로 아래쪽(배드락 밑) 흘리는 것도 막기
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBucketEmpty(PlayerBucketEmptyEvent e) {
        if (e.getBlockClicked() == null) return;

        Block target = e.getBlockClicked().getRelative(e.getBlockFace());
        World w = target.getWorld();
        if (!isIslandWorld(w)) return;

        UUID owner = islandOwnerAt(target);
        if (owner == null) {
            e.setCancelled(true);
            return;
        }

        int x = target.getX();
        int y = target.getY();
        int z = target.getZ();

        if (commonDeny(owner, e.getPlayer(), x, y, z)) {
            e.setCancelled(true);
            return;
        }

        // 설치 권한(물/용암도 설치 취급)
        int perm = getPerm(owner, e.getPlayer().getUniqueId());
        if (perm < 0 || !has(perm, PERM_PLACE)) {
            e.setCancelled(true);
        }
    }

    // ===== StorageMinecart =====
    @EventHandler(ignoreCancelled = true)
    public void onVehicleCreate(VehicleCreateEvent e) {
        Entity ent = e.getVehicle();
        if (!(ent instanceof StorageMinecart minecart)) return;

        World w = ent.getWorld();
        if (!isIslandWorld(w)) return;

        UUID owner = manager.getIslandOwnerAt(ent.getLocation());
        if (owner == null) return;

        Player near = null;
        double best = 2.5 * 2.5;
        for (Player p : w.getPlayers()) {
            double d2 = p.getLocation().distanceSquared(ent.getLocation());
            if (d2 < best) {
                best = d2;
                near = p;
            }
        }
        if (near == null) return;

        minecart.getPersistentDataContainer().set(OWNER_KEY, PersistentDataType.STRING, near.getUniqueId().toString());
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMinecartOpen(PlayerInteractEntityEvent e) {
        Entity ent = e.getRightClicked();
        if (!(ent instanceof StorageMinecart minecart)) return;

        World w = ent.getWorld();
        if (!isIslandWorld(w)) return;

        UUID owner = manager.getIslandOwnerAt(ent.getLocation());
        if (owner == null) {

            e.setCancelled(true);
            return;
        }

        Player p = e.getPlayer();

        int perm = getPerm(owner, p.getUniqueId());
        if (perm < 0) {

            e.setCancelled(true);
            return;
        }

        if (canAllChest(perm)) return;

        String s = minecart.getPersistentDataContainer().get(OWNER_KEY, PersistentDataType.STRING);
        UUID cartOwner = null;
        if (s != null) {
            try { cartOwner = UUID.fromString(s); } catch (IllegalArgumentException ignored) {}
        }

        if (cartOwner == null || !cartOwner.equals(p.getUniqueId())) {

            e.setCancelled(true);
        }
    }
}
