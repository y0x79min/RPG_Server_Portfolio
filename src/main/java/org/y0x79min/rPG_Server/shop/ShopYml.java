// ShopYml.java
package org.y0x79min.rPG_Server.shop;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.*;

public class ShopYml {

    // =========================
    // Trade 저장용
    // =========================
    public static class Spec {
        public enum Kind { EMPTY, ITEM, MONEY }

        public final Kind kind;
        public final ItemStack item; // kind=ITEM
        public final long money;     // kind=MONEY (price)
        public final int amount;     // kind=MONEY (stack amount)

        private Spec(Kind kind, ItemStack item, long money, int amount) {
            this.kind = kind;
            this.item = item;
            this.money = money;
            this.amount = amount;
        }

        public static Spec empty() { return new Spec(Kind.EMPTY, null, 0L, 0); }

        public static Spec item(ItemStack it) {
            return new Spec(Kind.ITEM, it == null ? null : it.clone(), 0L, 0);
        }

        public static Spec money(long price, int amount) {
            return new Spec(Kind.MONEY, null, Math.max(0L, price), Math.max(1, amount));
        }
    }

    public static class Trade {
        public final int index; // 1~18
        public final Spec cond1;
        public final Spec cond2;
        public final Spec result;

        public Trade(int index, Spec c1, Spec c2, Spec r) {
            this.index = index;
            this.cond1 = c1;
            this.cond2 = c2;
            this.result = r;
        }
    }

    // =========================
    // NPC 바인딩 저장용
    // =========================
    public static class NpcBinding {
        public final int id;
        public final UUID entityUuid;
        public final String name;
        public final String shopName;

        public NpcBinding(int id, UUID entityUuid, String name, String shopName) {
            this.id = id;
            this.entityUuid = entityUuid;
            this.name = name;
            this.shopName = shopName;
        }
    }

    private final Plugin plugin;
    private final File file;
    private YamlConfiguration cfg;

    public ShopYml(Plugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "shop.yml");
        ensureFile();
        reload();
    }

    private void ensureFile() {
        try {
            if (!plugin.getDataFolder().exists()) plugin.getDataFolder().mkdirs();
            if (!file.exists()) file.createNewFile();
        } catch (IOException e) {
            throw new RuntimeException("shop.yml 생성 실패", e);
        }
    }

    public void reload() {
        cfg = YamlConfiguration.loadConfiguration(file);

        if (cfg.getConfigurationSection("shops") == null) {
            cfg.createSection("shops");
        }

        // npc 섹션 준비
        if (cfg.getConfigurationSection("npc") == null) {
            ConfigurationSection npc = cfg.createSection("npc");
            npc.set("nextId", 1);
            npc.createSection("list");
        } else {
            if (!cfg.isInt("npc.nextId")) cfg.set("npc.nextId", 1);
            if (cfg.getConfigurationSection("npc.list") == null) cfg.createSection("npc.list");
        }

        save();
    }

    public void save() {
        try {
            cfg.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("shop.yml 저장 실패: " + e.getMessage());
        }
    }

    // =========================
    // Shop CRUD
    // =========================
    private String baseShop(String shopName) {
        return "shops." + shopName;
    }

    public boolean hasShop(String shopName) {
        return cfg.isConfigurationSection(baseShop(shopName));
    }

    public Set<String> getShopNames() {
        ConfigurationSection sec = cfg.getConfigurationSection("shops");
        if (sec == null) return Collections.emptySet();
        return sec.getKeys(false);
    }

    public void saveShop(String shopName, Map<Integer, Trade> trades) {
        String base = baseShop(shopName);
        cfg.set(base, null);

        ConfigurationSection shop = cfg.createSection(base);
        ConfigurationSection trSec = shop.createSection("trades");

        for (int idx : new TreeSet<>(trades.keySet())) {
            Trade t = trades.get(idx);
            ConfigurationSection one = trSec.createSection(String.valueOf(idx));

            writeSpec(one.createSection("cond1"), t.cond1);
            writeSpec(one.createSection("cond2"), t.cond2);
            writeSpec(one.createSection("result"), t.result);
        }
        save();
    }

    public Map<Integer, Trade> loadShop(String shopName) {
        Map<Integer, Trade> out = new HashMap<>();
        ConfigurationSection trSec = cfg.getConfigurationSection(baseShop(shopName) + ".trades");
        if (trSec == null) return out;

        for (String key : trSec.getKeys(false)) {
            int idx;
            try { idx = Integer.parseInt(key); }
            catch (NumberFormatException e) { continue; }

            ConfigurationSection one = trSec.getConfigurationSection(key);
            if (one == null) continue;

            Spec c1 = readSpec(one.getConfigurationSection("cond1"));
            Spec c2 = readSpec(one.getConfigurationSection("cond2"));
            Spec r  = readSpec(one.getConfigurationSection("result"));

            out.put(idx, new Trade(idx, c1, c2, r));
        }
        return out;
    }

    private void writeSpec(ConfigurationSection sec, Spec spec) {
        if (spec == null || spec.kind == Spec.Kind.EMPTY) {
            sec.set("kind", "EMPTY");
            return;
        }

        if (spec.kind == Spec.Kind.MONEY) {
            sec.set("kind", "MONEY");
            sec.set("money", spec.money);
            sec.set("amount", spec.amount);
            return;
        }

        sec.set("kind", "ITEM");
        sec.set("data", ItemStackCodec.toBase64(spec.item));
    }

    private Spec readSpec(ConfigurationSection sec) {
        if (sec == null) return Spec.empty();
        String kind = sec.getString("kind", "EMPTY").toUpperCase(Locale.ROOT);

        if (kind.equals("MONEY")) {
            long money = sec.getLong("money", 0L);
            int amount = sec.getInt("amount", 1);
            return Spec.money(money, amount);
        }

        if (kind.equals("ITEM")) {
            String data = sec.getString("data", null);
            if (data == null || data.isEmpty()) return Spec.empty();
            ItemStack it = ItemStackCodec.fromBase64(data);
            return Spec.item(it);
        }

        return Spec.empty();
    }

    // =========================
    // NPC 바인딩
    // npc:
    //   nextId: 1
    //   list:
    //     "1":
    //       uuid: "..."
    //       name: "..."
    //       shop: "shopName"
    // =========================
    private ConfigurationSection npcList() {
        ConfigurationSection sec = cfg.getConfigurationSection("npc.list");
        if (sec == null) sec = cfg.createSection("npc.list");
        return sec;
    }

    public List<Integer> getNpcIds() {
        ConfigurationSection list = npcList();
        List<Integer> ids = new ArrayList<>();
        for (String k : list.getKeys(false)) {
            try { ids.add(Integer.parseInt(k)); } catch (Exception ignored) {}
        }
        Collections.sort(ids);
        return ids;
    }

    public NpcBinding findNpc(UUID entityUuid, String entityName) {
        if (entityUuid == null && (entityName == null || entityName.isEmpty())) return null;

        ConfigurationSection list = npcList();

        // 1) UUID 우선
        if (entityUuid != null) {
            for (String k : list.getKeys(false)) {
                ConfigurationSection one = list.getConfigurationSection(k);
                if (one == null) continue;
                String u = one.getString("uuid", null);
                if (u == null) continue;
                if (u.equalsIgnoreCase(entityUuid.toString())) {
                    int id;
                    try { id = Integer.parseInt(k); } catch (Exception e) { continue; }
                    return new NpcBinding(
                            id,
                            entityUuid,
                            one.getString("name", ""),
                            one.getString("shop", "")
                    );
                }
            }
        }

        // 2) 이름 fallback (유저가 npc마다 이름 다르게 준다고 했으니)
        if (entityName != null && !entityName.isEmpty()) {
            for (String k : list.getKeys(false)) {
                ConfigurationSection one = list.getConfigurationSection(k);
                if (one == null) continue;
                String n = one.getString("name", "");
                if (entityName.equals(n)) {
                    int id;
                    try { id = Integer.parseInt(k); } catch (Exception e) { continue; }
                    UUID u = null;
                    String us = one.getString("uuid", null);
                    if (us != null) {
                        try { u = UUID.fromString(us); } catch (Exception ignored) {}
                    }
                    return new NpcBinding(id, u, n, one.getString("shop", ""));
                }
            }
        }

        return null;
    }

    public int registerNpc(UUID entityUuid, String entityName, String shopName) {
        if (shopName == null) shopName = "";
        if (entityName == null) entityName = "";
        ConfigurationSection list = npcList();

        // 이미 등록된 UUID면 갱신
        if (entityUuid != null) {
            for (String k : list.getKeys(false)) {
                ConfigurationSection one = list.getConfigurationSection(k);
                if (one == null) continue;
                String u = one.getString("uuid", null);
                if (u != null && u.equalsIgnoreCase(entityUuid.toString())) {
                    one.set("name", entityName);
                    one.set("shop", shopName);
                    save();
                    try { return Integer.parseInt(k); } catch (Exception ignored) { }
                }
            }
        }

        // 이름이 이미 있으면 UUID/상점 갱신 (이름 unique 가정)
        if (!entityName.isEmpty()) {
            for (String k : list.getKeys(false)) {
                ConfigurationSection one = list.getConfigurationSection(k);
                if (one == null) continue;
                String n = one.getString("name", "");
                if (entityName.equals(n)) {
                    if (entityUuid != null) one.set("uuid", entityUuid.toString());
                    one.set("shop", shopName);
                    save();
                    try { return Integer.parseInt(k); } catch (Exception ignored) { }
                }
            }
        }

        int next = cfg.getInt("npc.nextId", 1);
        if (next < 1) next = 1;

        ConfigurationSection one = list.createSection(String.valueOf(next));
        if (entityUuid != null) one.set("uuid", entityUuid.toString());
        one.set("name", entityName);
        one.set("shop", shopName);

        cfg.set("npc.nextId", next + 1);
        save();
        return next;
    }

    public boolean removeNpc(int id) {
        ConfigurationSection list = npcList();
        String key = String.valueOf(id);
        if (!list.isConfigurationSection(key) && !list.isSet(key)) return false;
        list.set(key, null);
        save();
        return true;
    }

    public NpcBinding getNpcById(int id) {
        ConfigurationSection one = npcList().getConfigurationSection(String.valueOf(id));
        if (one == null) return null;

        UUID u = null;
        String us = one.getString("uuid", null);
        if (us != null) {
            try { u = UUID.fromString(us); } catch (Exception ignored) {}
        }
        return new NpcBinding(id, u, one.getString("name", ""), one.getString("shop", ""));
    }
}
