package com.kazumiii.rankupgui.menu;

import com.kazumiii.rankupgui.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Builds menu items: material (or a player head), name, lore, amount, custom model data and glow. */
public final class ItemBuilder {

    // Looked up by key: the field names changed between 1.20.4 and 1.21
    private static final Enchantment GLOW = org.bukkit.Registry.ENCHANTMENT.get(org.bukkit.NamespacedKey.minecraft("unbreaking"));

    private ItemBuilder() {
    }

    /**
     * @param material a material name, "head-%player%" (a player's head) or "basehead-&lt;base64 texture&gt;"
     */
    public static ItemStack build(Player viewer, String material, String name, List<String> lore, int amount, int model, boolean glow) {
        ItemStack item = base(viewer, material == null ? "STONE" : material.trim());
        ItemMeta meta = item.getItemMeta();
        if (meta != null) {
            if (name != null) meta.setDisplayName(name.isEmpty() ? " " : Text.color("&r" + name));
            if (lore != null) meta.setLore(Text.color(lore.stream().map(l -> "&r" + l).toList()));
            if (model > 0) meta.setCustomModelData(model);
            if (glow && GLOW != null) {
                meta.addEnchant(GLOW, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            item.setItemMeta(meta);
        }
        item.setAmount(Math.max(1, Math.min(64, amount)));
        return item;
    }

    private static ItemStack base(Player viewer, String material) {
        String lower = material.toLowerCase(Locale.ROOT);
        if (lower.startsWith("head-") || lower.startsWith("head:")) {
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta meta = (SkullMeta) head.getItemMeta();
            String who = material.substring(5).replace("%player%", viewer.getName());
            Player online = Bukkit.getPlayerExact(who);
            if (meta != null) {
                meta.setOwningPlayer(online != null ? online : Bukkit.getOfflinePlayer(who));
                head.setItemMeta(meta);
            }
            return head;
        }
        if (lower.startsWith("basehead-") || lower.startsWith("basehead:")) {
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            try {
                String json = new String(Base64.getDecoder().decode(material.substring(9)), StandardCharsets.UTF_8);
                int i = json.indexOf("http");
                String url = json.substring(i, json.indexOf('"', i));
                org.bukkit.profile.PlayerProfile profile = Bukkit.createPlayerProfile(UUID.nameUUIDFromBytes(url.getBytes(StandardCharsets.UTF_8)), "rgui");
                org.bukkit.profile.PlayerTextures tex = profile.getTextures();
                tex.setSkin(new URL(url));
                profile.setTextures(tex);
                SkullMeta meta = (SkullMeta) head.getItemMeta();
                if (meta != null) {
                    meta.setOwnerProfile(profile);
                    head.setItemMeta(meta);
                }
            } catch (Exception ignored) {
                // a bad texture just shows a plain head
            }
            return head;
        }
        Material m = Material.matchMaterial(material);
        return new ItemStack(m == null || !m.isItem() || m.isAir() ? Material.STONE : m);
    }
}
