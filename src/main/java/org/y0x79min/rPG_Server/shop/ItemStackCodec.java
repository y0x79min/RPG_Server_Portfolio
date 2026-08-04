package org.y0x79min.rPG_Server.shop;

import org.bukkit.inventory.ItemStack;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;

public final class ItemStackCodec {

    private ItemStackCodec() {}

    public static String toBase64(ItemStack item) {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            try (BukkitObjectOutputStream out = new BukkitObjectOutputStream(bos)) {
                out.writeObject(item);
            }
            return Base64.getEncoder().encodeToString(bos.toByteArray());
        } catch (Exception e) {
            throw new RuntimeException("ItemStack toBase64 실패", e);
        }
    }

    public static ItemStack fromBase64(String base64) {
        try {
            byte[] data = Base64.getDecoder().decode(base64);
            try (BukkitObjectInputStream in = new BukkitObjectInputStream(new ByteArrayInputStream(data))) {
                Object obj = in.readObject();
                return (ItemStack) obj;
            }
        } catch (Exception e) {
            throw new RuntimeException("ItemStack fromBase64 실패", e);
        }
    }
}
