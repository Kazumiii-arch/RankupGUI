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
     * @param material a material name, "head-%player%" (a player's head), "basehead-&lt;base64 value&gt;" or
     *                 "texture-&lt;texture id&gt;" (both from sites like minecraft-heads.com)
     */
    private static org.bukkit.attribute.Attribute dummyAttribute;
    private static boolean dummyLooked;

    /**
     * Hides "When in Main Hand: 4 Attack Damage" lines. Since 1.20.5 the hide flag only covers attributes the item
     * sets itself, so an empty one is added first.
     */
    static void hideAttributes(ItemMeta meta) {
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
        try {
            if (!dummyLooked) {
                dummyLooked = true;
                for (String key : new String[]{"armor", "generic.armor"}) {
                    dummyAttribute = org.bukkit.Registry.ATTRIBUTE.get(org.bukkit.NamespacedKey.minecraft(key));
                    if (dummyAttribute != null) break;
                }
            }
            if (dummyAttribute != null && !meta.hasAttributeModifiers()) {
                meta.addAttributeModifier(dummyAttribute, new org.bukkit.attribute.AttributeModifier(
                        UUID.nameUUIDFromBytes("rankupgui".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "rankupgui", 0,
                        org.bukkit.attribute.AttributeModifier.Operation.ADD_NUMBER));
            }
        } catch (Throwable ignored) {
            // Older or newer API without this: the flag alone is used
        }
    }

    private static java.lang.reflect.Method hideTooltip;
    private static boolean tooltipLooked;

    /** No tooltip box at all for name-less filler items (1.20.5+; older versions show a blank name). */
    static void hideTooltip(ItemMeta meta) {
        try {
            if (!tooltipLooked) {
                tooltipLooked = true;
                hideTooltip = ItemMeta.class.getMethod("setHideTooltip", boolean.class);
            }
            if (hideTooltip != null) hideTooltip.invoke(meta, true);
        } catch (Throwable ignored) {
            hideTooltip = null;
        }
    }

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
            hideAttributes(meta);
            if (name != null && name.isEmpty() && (lore == null || lore.isEmpty())) hideTooltip(meta);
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
            if (who.isBlank()) return head;
            UUID id = null;
            if (who.length() == 36) try { id = UUID.fromString(who); } catch (IllegalArgumentException ignored) { }
            Player online = id != null ? Bukkit.getPlayer(id) : Bukkit.getPlayerExact(who);
            if (meta != null) {
                meta.setOwningPlayer(online != null ? online : id != null ? Bukkit.getOfflinePlayer(id) : Bukkit.getOfflinePlayer(who));
                head.setItemMeta(meta);
            }
            return head;
        }
        boolean hash = lower.startsWith("texture-") || lower.startsWith("texture:");
        if (hash || lower.startsWith("basehead-") || lower.startsWith("basehead:")) {
            ItemStack head = new ItemStack(Material.PLAYER_HEAD);
            try {
                String url;
                if (hash) url = "http://textures.minecraft.net/texture/" + material.substring(8).trim();
                else {
                    String json = new String(Base64.getDecoder().decode(material.substring(9).trim()), StandardCharsets.UTF_8);
                    int i = json.indexOf("http");
                    url = json.substring(i, json.indexOf('"', i));
                }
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
