package com.kazumiii.rankupgui.menu;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.rank.Rank;
import com.kazumiii.rankupgui.rank.RankService;
import com.kazumiii.rankupgui.util.Tasks;
import com.kazumiii.rankupgui.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import com.kazumiii.rankupgui.data.PlayerData;
import com.kazumiii.rankupgui.util.Lang;

import java.util.List;
import java.util.Locale;

/**
 * Click actions for menu items, written like DeluxeMenus:
 * <pre>
 * [player] spawn            [console] eco give %player% 100     [message] &aHello!     [broadcast] text
 * [open] ranks              [close]                             [back]                 [refresh]
 * [rankup]                  [rankup-max]                        [confirm-rankup]       [prestige]
 * [buy-donor] vip           [sound] ENTITY_PLAYER_LEVELUP 1 1.2
 * [buy] &lt;id&gt; &lt;price&gt; [limit]   pay with prestige points; the actions after it only run if it worked
 * [buy-money] &lt;id&gt; &lt;price&gt; [limit]   the same, paid with money (Vault)
 * [give] &lt;reward&gt;            gives an item from the menu's "rewards:" section
 * [give-points] 5           [take-points] 5                     [give-money] 1000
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
            if ((tag.equals("buy") || tag.equals("buy-money") || tag.equals("take-points")) && !pay(p, tag, filled)) {
                Menu.refreshOpen(p);
                return; // not bought: skip the rest of this click's actions
            }
            switch (tag) {
                case "buy", "buy-money", "take-points" -> Menu.refreshOpen(p);
                case "give" -> {
                    if (menu == null || !Rewards.give(p, menu.def(), filled)) plugin.getLogger().warning("Unknown reward in a menu action: " + filled);
                }
                case "give-points" -> {
                    long n = amount(filled);
                    if (n > 0) { PlayerData d = plugin.getData().get(p); d.points(d.points() + n); Menu.refreshOpen(p); }
                }
                case "give-money" -> {
                    double n = amount(filled);
                    if (n > 0 && plugin.economy() != null) { plugin.economy().refund(p, n); Menu.refreshOpen(p); }
                }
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

    private static long amount(String s) {
        try {
            return (long) Math.floor(Double.parseDouble(s.trim().split(" ")[0].replace(",", "")));
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            RankupGUI.getInstance().getLogger().warning("Not a number in a menu action: " + s);
            return -1;
        }
    }

    /** [buy] id price [limit], [buy-money] id price [limit] or [take-points] n. True if the player paid. */
    private static boolean pay(Player p, String tag, String arg) {
        RankupGUI plugin = RankupGUI.getInstance();
        PlayerData d = plugin.getData().get(p);
        String[] bits = arg.trim().split("\\s+");
        if (tag.equals("take-points")) {
            long n = amount(arg);
            if (n < 0) return false;
            if (d.points() < n) {
                Lang.send(p, "shop.not-enough", "%price%", Text.number(n), "%currency%", plugin.getService().currency(), "%missing%", Text.number(n - d.points()));
                return false;
            }
            d.points(d.points() - n);
            return true;
        }
        if (bits.length < 2) {
            plugin.getLogger().warning("Use [" + tag + "] <id> <price> [limit] in menus, not: " + arg);
            return false;
        }
        String id = bits[0].toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_-]", "");
        long price = amount(bits[1]);
        int limit = 0;
        if (bits.length > 2) try { limit = Integer.parseInt(bits[2]); } catch (NumberFormatException ignored) { }
        if (id.isEmpty() || price < 0) return false;
        if (limit > 0 && d.bought(id) >= limit) {
            Lang.send(p, limit == 1 ? "shop.owned" : "shop.limit", "%limit%", limit);
            return false;
        }
        if (tag.equals("buy")) {
            if (d.points() < price) {
                Lang.send(p, "shop.not-enough", "%price%", Text.number(price), "%currency%", plugin.getService().currency(), "%missing%", Text.number(price - d.points()));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
                return false;
            }
            d.points(d.points() - price);
        } else {
            if (plugin.economy() == null) { Lang.send(p, "shop.no-economy"); return false; }
            if (!plugin.economy().has(p, price)) {
                Lang.send(p, "shop.not-enough", "%price%", plugin.economy().format(price), "%currency%", "",
                        "%missing%", plugin.economy().format(price - plugin.economy().balance(p)));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
                return false;
            }
            String err = plugin.economy().withdraw(p, price);
            if (err != null) { p.sendMessage(Text.color("&#ff6b6b" + err)); return false; }
        }
        d.addPurchase(id);
        plugin.getData().save(d);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
        return true;
    }
}
