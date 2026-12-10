package com.kazumiii.rankupgui.menu;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.util.Tasks;
import com.kazumiii.rankupgui.util.Text;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Registry;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Items a menu gives with [give] &lt;reward&gt;, written in the menu file:
 * <pre>
 * rewards:
 *   star_pickaxe:
 *     material: NETHERITE_PICKAXE
 *     name: "&amp;6Star Pickaxe"
 *     lore: ["&amp;7Owned by %player%"]
 *     enchantments: {efficiency: 5, fortune: 3}
 *     unbreakable: true
 *   star_set:              # several items at once
 *     items:
 *       helmet: {material: NETHERITE_HELMET, enchantments: {protection: 4}}
 *       chestplate: {material: NETHERITE_CHESTPLATE}
 * </pre>
 * Items that don't fit in the inventory drop at the player's feet.
 */
public final class Rewards {

    private Rewards() {
    }

    /** Gives a reward; false if the menu has no reward with that id. */
    public static boolean give(Player p, MenuDef def, String id) {
        ConfigurationSection all = def.rewards;
        ConfigurationSection r = all == null ? null : all.getConfigurationSection(id.trim());
        if (r == null) return false;
        List<ItemStack> items = new ArrayList<>();
        ConfigurationSection many = r.getConfigurationSection("items");
        if (many != null) {
            for (String k : many.getKeys(false)) {
                ItemStack it = build(p, many.getConfigurationSection(k));
                if (it != null) items.add(it);
            }
        } else {
            ItemStack it = build(p, r);
            if (it != null) items.add(it);
        }
        Tasks.entity(p, () -> {
            for (ItemStack left : p.getInventory().addItem(items.toArray(new ItemStack[0])).values()) {
                p.getWorld().dropItemNaturally(p.getLocation(), left);
            }
        });
        return true;
    }

    static ItemStack build(Player p, ConfigurationSection s) {
        if (s == null) return null;
        Material mat = Material.matchMaterial(s.getString("material", "STONE"));
        if (mat == null || !mat.isItem()) {
            RankupGUI.getInstance().getLogger().warning("Unknown material in reward '" + s.getCurrentPath() + "': " + s.getString("material"));
            return null;
        }
        ItemStack item = new ItemStack(mat, Math.max(1, Math.min(mat.getMaxStackSize(), s.getInt("amount", 1))));
        ItemMeta meta = item.getItemMeta();
        if (meta == null) return item;
        if (s.isString("name")) meta.setDisplayName(Text.color(Placeholders.apply(p, s.getString("name"))));
        if (s.isList("lore")) {
            List<String> lore = new ArrayList<>();
            for (String line : s.getStringList("lore")) lore.add(Text.color(Placeholders.apply(p, line)));
            meta.setLore(lore);
        }
        ConfigurationSection ench = s.getConfigurationSection("enchantments");
        if (ench != null) {
            for (Map.Entry<String, Object> e : ench.getValues(false).entrySet()) {
                Enchantment en = Registry.ENCHANTMENT.get(NamespacedKey.minecraft(e.getKey().toLowerCase(Locale.ROOT).replace(' ', '_')));
                if (en == null) {
                    RankupGUI.getInstance().getLogger().warning("Unknown enchantment in reward '" + s.getCurrentPath() + "': " + e.getKey());
                    continue;
                }
                int level = e.getValue() instanceof Number n ? n.intValue() : 1;
                meta.addEnchant(en, Math.max(1, level), true);
            }
        }
        if (s.getBoolean("glow") && ench == null) {
            Enchantment glow = Registry.ENCHANTMENT.get(NamespacedKey.minecraft("unbreaking"));
            if (glow != null) meta.addEnchant(glow, 1, true);
            meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
        }
        if (s.getBoolean("unbreakable")) meta.setUnbreakable(true);
        if (s.getInt("model-data", 0) != 0) meta.setCustomModelData(s.getInt("model-data"));
        if (s.getBoolean("hide-flags")) meta.addItemFlags(ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE);
        item.setItemMeta(meta);
        return item;
    }
}
