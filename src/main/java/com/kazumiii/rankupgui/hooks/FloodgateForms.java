package com.kazumiii.rankupgui.hooks;

import com.kazumiii.rankupgui.menu.Menu;
import com.kazumiii.rankupgui.util.Tasks;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.geysermc.cumulus.form.SimpleForm;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Turns a chest menu into a Bedrock form. Only loaded when Floodgate is installed. */
final class FloodgateForms {

    private FloodgateForms() { }

    static boolean isBedrock(Player p) {
        return FloodgateApi.getInstance().isFloodgatePlayer(p.getUniqueId());
    }

    static void send(Player p, Menu menu) {
        List<Integer> buttons = new ArrayList<>();
        StringBuilder content = new StringBuilder();
        SimpleForm.Builder form = SimpleForm.builder().title(clean(menu.formTitle()));
        for (int slot = 0; slot < menu.slots(); slot++) {
            ItemStack it = menu.itemAt(slot);
            if (it == null || it.getType().isAir()) continue;
            String name = name(it);
            if (menu.clickable(slot)) {
                String sub = firstLore(it);
                form.button((name.isEmpty() ? pretty(it) : name) + (sub.isEmpty() ? "" : "\n§7" + sub));
                buttons.add(slot);
            } else if (!name.isEmpty() && !it.getType().name().endsWith("GLASS_PANE")) {
                // Information items (your profile, leaderboard places ...) become text above the buttons
                content.append("§l").append(name).append("§r");
                for (String line : lore(it, 4)) content.append("\n§7").append(line);
                content.append("\n\n");
            }
        }
        form.content(content.toString().trim());
        form.validResultHandler(r -> {
            int i = r.clickedButtonId();
            if (i < 0 || i >= buttons.size()) return;
            int slot = buttons.get(i);
            Tasks.entity(p, () -> { if (menu.isOpenFor(p)) menu.clickFromForm(slot); });
        });
        form.closedOrInvalidResultHandler(() -> Tasks.entity(p, menu::closedForm));
        FloodgateApi.getInstance().sendForm(p.getUniqueId(), form.build());
    }

    private static String name(ItemStack it) {
        ItemMeta m = it.getItemMeta();
        return m != null && m.hasDisplayName() ? clean(m.getDisplayName()) : "";
    }

    private static String firstLore(ItemStack it) {
        List<String> l = lore(it, 1);
        String s = l.isEmpty() ? "" : l.get(0);
        return s.length() > 42 ? s.substring(0, 41) + "…" : s;
    }

    private static List<String> lore(ItemStack it, int max) {
        List<String> out = new ArrayList<>();
        ItemMeta m = it.getItemMeta();
        if (m == null || !m.hasLore() || m.getLore() == null) return out;
        for (String line : m.getLore()) {
            String c = clean(line);
            if (c.isEmpty()) continue;
            out.add(c);
            if (out.size() >= max) break;
        }
        return out;
    }

    /** Bedrock shows simple § colors but not hex colors, so colors are removed. */
    private static String clean(String s) {
        if (s == null) return "";
        return ChatColor.stripColor(s).replace(' ', ' ').trim();
    }

    private static String pretty(ItemStack it) {
        String n = it.getType().name().toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }
}
