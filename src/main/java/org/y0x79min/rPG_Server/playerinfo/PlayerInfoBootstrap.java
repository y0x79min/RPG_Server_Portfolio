// (등록용) PlayerInfoBootstrap.java
package org.y0x79min.rPG_Server.playerinfo;

import org.y0x79min.rPG_Server.RPG_Server;

public class PlayerInfoBootstrap {

    private final PlayerInfoManager manager;
    private final ChatNicknameListener chatListener;

    public PlayerInfoBootstrap(RPG_Server plugin) {
        this.manager = new PlayerInfoManager(plugin);
        this.chatListener = new ChatNicknameListener(plugin, manager);
    }

    public PlayerInfoManager getManager() {
        return manager;
    }
}
