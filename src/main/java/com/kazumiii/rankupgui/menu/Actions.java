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
 * [auto-rankup]             turns /rankup auto on or off
 * [confirm] text            asks "are you sure?" first; the actions after it run on Confirm
 * </pre>
 */
public final class Actions {

    private Actions() {
    }

    /** Actions waiting for the player to press Confirm in the confirm menu. */
    private record Pending(ConfigMenu menu, List<String> actions, Rank rank, String text, String material) {
    }

    private static final java.util.Map<java.util.UUID, Pending> PENDING = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<java.util.UUID, String> CLICKED = new java.util.concurrent.ConcurrentHashMap<>();

    /** Remembers the material of the item a player just clicked (shown in the confirm menu). */
    static void clicked(Player p, org.bukkit.inventory.ItemStack item) {
        if (item != null && item.getType() != org.bukkit.Material.AIR) CLICKED.put(p.getUniqueId(), item.getType().name());
    }

    /** %confirm_text% and %confirm_material% for the confirm menu. */
    static String confirmValue(Player p, String key) {
        Pending pd = PENDING.get(p.getUniqueId());
        if (pd == null) return key.equals("confirm_material") ? "PAPER" : "";
        return key.equals("confirm_material") ? pd.material() : pd.text();
    }

    public static void forget(Player p) {
        PENDING.remove(p.getUniqueId());
        CLICKED.remove(p.getUniqueId());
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
        for (int index = 0; index < actions.size(); index++) {
            String raw = actions.get(index);
            String line = raw.trim();
            String tag = line.startsWith("[") && line.indexOf(']') > 0 ? line.substring(1, line.indexOf(']')).toLowerCase(Locale.ROOT) : "player";
            String arg = line.startsWith("[") && line.indexOf(']') > 0 ? line.substring(line.indexOf(']') + 1).trim() : line;
            if (rank != null) arg = arg.replace("%rank_id%", rank.id());
            String filled = Placeholders.apply(p, arg.replace("%player%", p.getName()));
            if (tag.equals("confirm")) {
                List<String> rest = actions.subList(index + 1, actions.size());
                // Check the price first, so nobody confirms something they can't afford
                for (String next : rest) {
                    String nt = next.trim();
                    if (!nt.startsWith("[") || nt.indexOf(']') < 0) continue;
                    String t = nt.substring(1, nt.indexOf(']')).toLowerCase(Locale.ROOT);
                    if (t.equals("buy") || t.equals("buy-money") || t.equals("take-points")) {
                        String a2 = Placeholders.apply(p, nt.substring(nt.indexOf(']') + 1).trim().replace("%player%", p.getName()));
                        if (!pay(p, t, a2, true)) return;
                        break;
                    }
                }
                if (!plugin.getMenus().exists("confirm")) continue; // no confirm menu: just go ahead
                PENDING.put(p.getUniqueId(), new Pending(menu, new java.util.ArrayList<>(rest), rank, Text.color(filled),
                        CLICKED.getOrDefault(p.getUniqueId(), "PAPER")));
                plugin.getMenus().open(p, "confirm", menu == null ? null : menu.def().id);
                return;
            }
            if (tag.equals("confirm-yes")) {
                Pending pd = PENDING.remove(p.getUniqueId());
                if (pd == null) { Tasks.entity(p, p::closeInventory); return; }
                boolean moves = pd.actions().stream().map(x -> x.trim().toLowerCase(Locale.ROOT))
                        .anyMatch(x -> x.startsWith("[close]") || x.startsWith("[open]") || x.startsWith("[back]"));
                run(p, pd.menu(), pd.actions(), pd.rank());
                if (!moves) plugin.getMenus().back(p);
                return;
            }
            if (tag.equals("confirm-no")) {
                PENDING.remove(p.getUniqueId());
                plugin.getMenus().back(p);
                return;
            }
            if ((tag.equals("buy") || tag.equals("buy-money") || tag.equals("take-points")) && !pay(p, tag, filled, false)) {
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
                case "auto-rankup" -> {
                    if (p.hasPermission("rankupgui.rankup.auto") && plugin.getConfig().getBoolean("auto-rankup.enabled", true)) s.toggleAuto(p);
                    else Lang.send(p, "no-permission");
                    Menu.refreshOpen(p);
                }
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
    private static boolean pay(Player p, String tag, String arg, boolean check) {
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
            if (check) return true;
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
            if (check) return true;
            d.points(d.points() - price);
        } else {
            if (plugin.economy() == null) { Lang.send(p, "shop.no-economy"); return false; }
            if (!plugin.economy().has(p, price)) {
                Lang.send(p, "shop.not-enough", "%price%", plugin.economy().format(price), "%currency%", "",
                        "%missing%", plugin.economy().format(price - plugin.economy().balance(p)));
                p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 0.6f, 1f);
                return false;
            }
            if (check) return true;
            String err = plugin.economy().withdraw(p, price);
            if (err != null) { p.sendMessage(Text.color("&#ff6b6b" + err)); return false; }
        }
        d.addPurchase(id);
        plugin.getData().save(d);
        p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6f, 1.6f);
        return true;
    }
}
