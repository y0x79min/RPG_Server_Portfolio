package org.y0x79min.rPG_Server;

import org.bukkit.GameMode;
import org.bukkit.entity.Player;

import java.util.UUID;

public final class AdminAccess {

    public static final UUID OWNER_UUID = UUID.fromString("a2d58f9c-3ed4-4495-b9ea-1c58d0f674e5");

    private AdminAccess() {
    }

    public static boolean isOwner(Player player) {
        return player != null && OWNER_UUID.equals(player.getUniqueId());
    }

    public static boolean isOwnerSpectator(Player player) {
        return isOwner(player) && player.getGameMode() == GameMode.SPECTATOR;
    }
}
