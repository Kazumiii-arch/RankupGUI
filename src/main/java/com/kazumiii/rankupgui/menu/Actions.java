package com.kazumiii.rankupgui.menu;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.rank.Rank;
import com.kazumiii.rankupgui.rank.RankService;
import com.kazumiii.rankupgui.util.Tasks;
import com.kazumiii.rankupgui.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/**
 * Click actions for menu items, written like DeluxeMenus:
 * <pre>
 * [player] spawn            [console] eco give %player% 100     [message] &aHello!     [broadcast] text
 * [open] ranks              [close]                             [back]                 [refresh]
 * [rankup]                  [rankup-max]                        [confirm-rankup]       [prestige]
 * [buy-donor] vip           [sound] ENTITY_PLAYER_LEVELUP 1 1.2
 * </pre>
 */
public final class Actions {

    private Actions() {
    }

    public static void sound(Player p) {
        if (RankupGUI.getInstance().getConfig().getBoolean("menus.click-sound", true)) p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 0.4f, 1.6f);
    }

    /** Runs actions for a click. {@code rank} is the rank item that was clicked (or null). */
    public static void run(Player p, ConfigMenu menu, List<String> actions, Rank rank) {
        if (actions.isEmpty()) return;
        sound(p);
        RankupGUI plugin = RankupGUI.getInstance();
        RankService s = plugin.getService();
        for (String raw : actions) {
            String line = raw.trim();
            String tag = line.startsWith("[") && line.indexOf(']') > 0 ? line.substring(1, line.indexOf(']')).toLowerCase(Locale.ROOT) : "player";
            String arg = line.startsWith("[") && line.indexOf(']') > 0 ? line.substring(line.indexOf(']') + 1).trim() : line;
            if (rank != null) arg = arg.replace("%rank_id%", rank.id());
            String filled = Placeholders.apply(p, arg.replace("%player%", p.getName()));
            switch (tag) {
                case "player" -> Tasks.entity(p, () -> p.performCommand(filled.startsWith("/") ? filled.substring(1) : filled));
                case "console" -> Tasks.global(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), filled.startsWith("/") ? filled.substring(1) : filled));
                case "message" -> p.sendMessage(Text.color(filled));
                case "broadcast" -> Bukkit.broadcastMessage(Text.color(filled));
                case "open" -> plugin.getMenus().open(p, filled, menu == null ? null : menu.def().id);
                case "back" -> plugin.getMenus().back(p);
                case "close" -> Tasks.entity(p, p::closeInventory);
                case "refresh" -> { if (menu != null) Tasks.entity(p, menu::refresh); }
                case "rankup" -> { s.rankup(p, false); Menu.refreshOpen(p); }
                case "rankup-max" -> { s.rankupMax(p); Menu.refreshOpen(p); }
                case "confirm-rankup" -> {
                    if (s.next(plugin.getData().get(p)) == null) { s.rankup(p, false); continue; }
                    if (plugin.getConfig().getBoolean("rankup.confirm-menu", true) && plugin.getMenus().exists("rankup-confirm")) {
                        plugin.getMenus().open(p, "rankup-confirm", menu == null ? null : menu.def().id);
                    } else {
                        s.rankup(p, false);
                        Menu.refreshOpen(p);
                    }
                }
                case "prestige" -> { s.prestige(p); Menu.refreshOpen(p); }
                case "buy-donor" -> {
                    Rank r = filled.isBlank() ? rank : plugin.getRanks().get(filled);
                    if (r != null && r.donor()) { s.buyDonor(p, r); Menu.refreshOpen(p); }
                }
                case "sound" -> {
                    String[] bits = filled.split(" ");
                    try {
                        Sound snd = Sound.valueOf(bits[0].toUpperCase(Locale.ROOT));
                        float vol = bits.length > 1 ? Float.parseFloat(bits[1]) : 1f, pitch = bits.length > 2 ? Float.parseFloat(bits[2]) : 1f;
                        p.playSound(p.getLocation(), snd, vol, pitch);
                    } catch (IllegalArgumentException ignored) {
                        plugin.getLogger().warning("Unknown sound in a menu action: " + filled);
                    }
                }
                default -> plugin.getLogger().warning("Unknown menu action: " + line);
            }
        }
    }
}
