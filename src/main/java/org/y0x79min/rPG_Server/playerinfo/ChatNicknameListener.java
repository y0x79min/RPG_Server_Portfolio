// ChatNicknameListener.java
package org.y0x79min.rPG_Server.playerinfo;

import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.event.HoverEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;
import org.y0x79min.rPG_Server.AchievementManager;
import org.y0x79min.rPG_Server.PlayerState;
import org.y0x79min.rPG_Server.PlayerStateManager;
import org.y0x79min.rPG_Server.RPG_Server;

import java.util.Locale;
import java.util.UUID;

public class ChatNicknameListener implements Listener {

    private final Plugin plugin;
    private final PlayerInfoManager manager;

    private final LegacyComponentSerializer legacy = LegacyComponentSerializer.legacySection();

    public ChatNicknameListener(Plugin plugin, PlayerInfoManager manager) {
        this.plugin = plugin;
        this.manager = manager;
        Bukkit.getPluginManager().registerEvents(this, plugin);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (!p.isOnline()) return;

            String custom = manager.getCustomNickname(p);
            if (custom == null || custom.trim().isEmpty()) return;

            applyVisualNickname(p);
        }, 20L);
    }

    @EventHandler
    public void onChat(AsyncChatEvent e) {
        Player p = e.getPlayer();

        String custom = manager.getCustomNickname(p);
        if (custom == null || custom.trim().isEmpty()) {
            e.setCancelled(true);
            p.sendMessage("설정된 닉네임이 없어 채팅을 칠 수 없습니다.");
            Bukkit.getScheduler().runTask(plugin, () -> manager.getNicknameDialog().showIfNeeded(p));
            return;
        }

        Component displayName = buildDisplayNameComponent(p);
        Component renderedMessage = renderChatMessage(p, e.message());
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!p.isOnline()) return;
            applyVisualNickname(p);
        });

        e.viewers().removeIf(viewer -> viewer instanceof Player target
                && !target.getUniqueId().equals(p.getUniqueId())
                && isChatBlocked(target.getUniqueId(), p.getUniqueId()));

        e.renderer((source, sourceDisplayName, message, viewer) -> Component.empty()
                .append(displayName)
                .append(legacy.deserialize("§f: "))
                .append(renderedMessage));
    }

    @EventHandler(ignoreCancelled = true)
    public void onWhisperCommand(PlayerCommandPreprocessEvent e) {
        String raw = e.getMessage();
        if (raw == null || raw.isBlank()) return;

        String[] split = raw.substring(1).split("\\s+", 3);
        if (split.length < 2) return;

        String command = split[0].toLowerCase(Locale.ROOT);
        int colon = command.indexOf(':');
        if (colon >= 0) command = command.substring(colon + 1);
        if (!command.equals("msg") && !command.equals("tell") && !command.equals("w") && !command.equals("whisper")) return;

        Player sender = e.getPlayer();
        Player target = resolveWhisperTarget(split[1]);
        if (target == null || target.getUniqueId().equals(sender.getUniqueId())) return;

        if (isChatBlocked(target.getUniqueId(), sender.getUniqueId())
                || isChatBlocked(sender.getUniqueId(), target.getUniqueId())) {
            e.setCancelled(true);
            sender.sendMessage("§c상대와 귓속말을 할 수 없습니다.");
        }
    }

    public void applyVisualNickname(Player p) {
        String custom = manager.getCustomNickname(p);

        String name = (custom == null || custom.trim().isEmpty())
                ? "이름미정"
                : custom.trim();

        String displayNameText = (custom == null || custom.trim().isEmpty())
                ? "§7[이름미정]"
                : "§f" + name;

        Component displayName = LegacyComponentSerializer.legacySection().deserialize(displayNameText);

        p.displayName(displayName);

        if (plugin instanceof RPG_Server rpg && rpg.getPlayerStateManager() != null) {
            rpg.getPlayerStateManager().refreshTabName(p);
        } else {
            p.playerListName(buildTabName(p, name));
        }

        p.customName(displayName);
        p.setCustomNameVisible(true);
    }
    private Component buildTabName(Player p, String customName) {
        int level = 1;

        if (plugin instanceof RPG_Server rpg) {
            PlayerStateManager stateManager = rpg.getPlayerStateManager();
            if (stateManager != null) {
                PlayerState state = stateManager.getState(p.getUniqueId());
                if (state != null) {
                    level = state.getLevel();
                }
            }
        }

        String name = customName == null || customName.trim().isEmpty()
                ? "이름미정"
                : customName.trim();

        return legacy.deserialize("§7[§eLv." + level + "§7] §f" + name);
    }
    private String buildDisplayNameText(Player p) {
        String custom = manager.getCustomNickname(p);
        String name = custom == null || custom.trim().isEmpty()
                ? p.getName()
                : custom.trim();

        String prefix = buildAchievementPrefix(p);

        return prefix + name;
    }

    private Component buildDisplayNameComponent(Player p) {
        return legacy.deserialize(buildDisplayNameText(p))
                .hoverEvent(HoverEvent.showText(Component.text("클릭시 프로필 감상", NamedTextColor.YELLOW)))
                .clickEvent(ClickEvent.callback(audience -> {
                    if (!(audience instanceof Player viewer)) return;
                    if (!(plugin instanceof RPG_Server rpg)) return;
                    Bukkit.getScheduler().runTask(plugin, () -> {
                        if (!viewer.isOnline() || !p.isOnline()) return;
                        if (viewer.getUniqueId().equals(p.getUniqueId())) {
                            rpg.getPlayerStateManager().getStatBook().open(viewer);
                        } else {
                            rpg.getPlayerStateManager().getStatBook().openOtherPlayer(viewer, p);
                        }
                    });
                }));
    }

    private Component renderChatMessage(Player player, Component original) {
        String plain = PlainTextComponentSerializer.plainText().serialize(original);
        if (!plain.contains("{hand}")) return original;

        Component out = Component.empty();
        int cursor = 0;
        while (cursor < plain.length()) {
            int idx = plain.indexOf("{hand}", cursor);
            if (idx < 0) {
                out = out.append(Component.text(plain.substring(cursor), NamedTextColor.WHITE));
                break;
            }

            if (idx > cursor) out = out.append(Component.text(plain.substring(cursor, idx), NamedTextColor.WHITE));
            out = out.append(handItemComponent(player));
            cursor = idx + "{hand}".length();
        }
        return out;
    }

    private Component handItemComponent(Player player) {
        ItemStack item = player.getInventory().getItemInMainHand();
        if (item == null || item.getType() == Material.AIR) {
            return legacy.deserialize("§7§n[ 빈 손 §7§n]§f")
                    .hoverEvent(HoverEvent.showText(Component.text("손에 든 아이템이 없습니다.", NamedTextColor.GRAY)));
        }

        Component itemName = itemName(item);

        // 기존 아이템 이름 색코드 제거
        String plainName = stripLegacyColors(PlainTextComponentSerializer.plainText().serialize(itemName));
        if (plainName == null || plainName.isBlank()) {
            plainName = item.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
        }

        // §f§n 적용된 새 이름
        Component cleanItemName = Component.text(plainName)
                .color(NamedTextColor.WHITE)
                .decorate(TextDecoration.UNDERLINED);

        return legacy.deserialize("§7§n[ ")
                .append(cleanItemName)
                .append(legacy.deserialize(" §7§n]§f"))
                .hoverEvent(HoverEvent.showText(itemHoverText(item)));
    }

    private Component itemName(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        if (meta != null && meta.hasDisplayName() && meta.displayName() != null) return meta.displayName();
        String name = item.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Component.text(name, NamedTextColor.WHITE);
    }

    private Component itemHoverText(ItemStack item) {
        ItemMeta meta = item.getItemMeta();
        Component out = itemName(item);
        if (item.getAmount() > 1) out = out.append(Component.text(" x" + item.getAmount(), NamedTextColor.GRAY));
        if (meta != null && meta.lore() != null && !meta.lore().isEmpty()) {
            for (Component lore : meta.lore()) out = out.append(Component.newline()).append(lore);
        }
        return out;
    }

    private Player resolveWhisperTarget(String rawName) {
        if (rawName == null || rawName.isBlank()) return null;

        Player direct = Bukkit.getPlayerExact(rawName);
        if (direct != null) return direct;

        UUID byCustom = manager.getUuidByCustomNickname(rawName);
        if (byCustom != null) return Bukkit.getPlayer(byCustom);

        String target = normalizeNickname(rawName);
        for (Player player : Bukkit.getOnlinePlayers()) {
            String custom = manager.getCustomNickname(player);
            if (normalizeNickname(custom).equals(target)) return player;
            if (normalizeNickname(player.getName()).equals(target)) return player;
        }
        return null;
    }

    private boolean isChatBlocked(UUID blocker, UUID blocked) {
        if (!(plugin instanceof RPG_Server rpg)) return false;
        if (blocker == null || blocked == null) return false;

        PlayerState state = rpg.getPlayerStateManager().getState(blocker);
        return state != null && state.isChatBlocked(blocked);
    }

    private String normalizeNickname(String text) {
        String stripped = stripLegacyColors(text);
        return stripped == null ? "" : stripped.trim().toLowerCase(Locale.ROOT);
    }

    private String stripLegacyColors(String text) {
        if (text == null) return null;

        StringBuilder out = new StringBuilder(text.length());
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c == '§' || c == '&') && i + 1 < text.length()) {
                char code = Character.toLowerCase(text.charAt(i + 1));
                if ((code >= '0' && code <= '9') || (code >= 'a' && code <= 'f') || code == 'k' || code == 'l'
                        || code == 'm' || code == 'n' || code == 'o' || code == 'r') {
                    i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }

    private String buildAchievementPrefix(Player p) {
        if (!(plugin instanceof RPG_Server rpg)) return "";

        PlayerStateManager stateManager = rpg.getPlayerStateManager();
        if (stateManager == null) return "";

        PlayerState state = stateManager.getState(p.getUniqueId());
        if (state == null) return "";

        String equippedId = state.getEquippedAchievementId();
        if (equippedId == null || equippedId.isBlank()) return "";

        AchievementManager achievementManager = stateManager.getAchievementManager();
        if (achievementManager == null) return "";

        AchievementManager.AchievementDefinition def =
                achievementManager.getAchievementDefinition(equippedId);

        if (def == null) return "";
        if (!state.getAchievementIds().contains(equippedId)) return "";

        return "§f『" + def.getName() + "§f』 ";
    }
}
