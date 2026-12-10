package com.kazumiii.rankupgui.menu;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.data.PlayerData;
import com.kazumiii.rankupgui.rank.Rank;
import com.kazumiii.rankupgui.rank.RankService;
import com.kazumiii.rankupgui.util.Text;
import org.bukkit.entity.Player;

import java.util.Locale;

/**
 * Rankup GUI's own placeholders. They work in menus and messages without PlaceholderAPI, and the same
 * names are offered to other plugins through PlaceholderAPI as %rankupgui_&lt;name&gt;%.
 */
public final class Placeholders {

    private Placeholders() {
    }

    /** One value by name (rank, next_rank, prestige, progress ...), or null if unknown. */
    public static String value(Player p, String name) {
        RankupGUI plugin = RankupGUI.getInstance();
        PlayerData d = plugin.getData().get(p);
        RankService s = plugin.getService();
        Rank cur = s.current(d);
        Rank next = s.next(d);
        Rank donor = s.topDonor(d);
        double progress = s.progress(p, d);
        String bar = plugin.getConfig().getString("progress-bar.symbol", "■");
        switch (name.toLowerCase(Locale.ROOT)) {
            case "rank": return cur == null ? "" : cur.id();
            case "rank_display": case "rank_name": return cur == null ? "" : Text.color(cur.display());
            case "rank_prefix": case "prefix": return cur == null ? "" : Text.color(cur.prefix());
            case "rank_number": return cur == null ? "0" : String.valueOf(cur.index() + 1);
            case "ranks_total": return String.valueOf(plugin.getRanks().path().size());
            case "next_rank": return next == null ? "" : next.id();
            case "next_rank_display": case "next_rank_name":
                return next == null ? Text.color(plugin.getConfig().getString("placeholders.max-rank", "&#7bd88fMax rank")) : Text.color(next.display());
            case "next_rank_prefix": return next == null ? "" : Text.color(next.prefix());
            case "progress": case "percent": return String.valueOf((int) Math.floor(progress * 100));
            case "progress_bar":
                return Text.bar(progress, plugin.getConfig().getInt("progress-bar.length", 10),
                        plugin.getConfig().getString("progress-bar.done", "&#4a8dff"), plugin.getConfig().getString("progress-bar.left", "&#3a4256"), bar);
            case "prestige": return String.valueOf(d.prestige());
            case "prestige_tag": return s.tag(d);
            case "is_max": case "max_rank": return String.valueOf(next == null);
            case "donor": case "donor_rank": return donor == null ? "" : donor.id();
            case "donor_display": case "donor_name": return donor == null ? "" : Text.color(donor.display());
            case "donor_prefix": return donor == null ? "" : Text.color(donor.prefix());
            case "full_prefix":
                return s.tag(d) + (donor == null ? "" : Text.color(donor.prefix())) + (cur == null ? "" : Text.color(cur.prefix()));
            case "balance": case "money":
                return plugin.economy() == null ? "0" : plugin.economy().format(plugin.economy().balance(p));
            case "player": return p.getName();
            case "points": case "prestige_points": return Text.number(d.points());
            case "points_short": return Text.shortNumber(d.points());
            case "points_name": case "currency": return s.currency();
            case "points_next_prestige": return Text.number(s.pointsFor(d.prestige() + 1));
            case "confirm_text": case "confirm_material": return Actions.confirmValue(p, name.toLowerCase(Locale.ROOT));
            case "auto_rankup": return Text.color(plugin.getConfig().getString(d.autoRankup() ? "placeholders.on" : "placeholders.off", d.autoRankup() ? "On" : "Off"));
            case "position_prestige": case "position": return position(plugin, "prestige", p);
            case "position_points": return position(plugin, "points", p);
            default:
                if (name.startsWith("bought_")) return String.valueOf(d.bought(name.substring(7)));
                if (name.startsWith("top_")) return top(plugin, name.substring(4));
                return null;
        }
    }

    private static String position(RankupGUI plugin, String board, Player p) {
        int n = plugin.getLeaderboards().position(board, p.getUniqueId());
        return n > 0 ? String.valueOf(n) : "-";
    }

    /** top_&lt;board&gt;_&lt;position&gt;_&lt;name|uuid|rank|prestige|points|value&gt;, e.g. top_prestige_1_name. */
    private static String top(RankupGUI plugin, String rest) {
        String[] bits = rest.split("_", 3);
        if (bits.length < 3 || !com.kazumiii.rankupgui.top.Leaderboards.BOARDS.contains(bits[0])) return null;
        int position;
        try { position = Integer.parseInt(bits[1]); } catch (NumberFormatException e) { return null; }
        com.kazumiii.rankupgui.top.Leaderboards.Entry e = plugin.getLeaderboards().at(bits[0], position);
        String none = Text.color(plugin.getConfig().getString("leaderboard.empty", "&#5c5f66---"));
        switch (bits[2]) {
            case "name": return e == null ? none : e.name();
            case "uuid": return e == null ? "" : e.uuid().toString();
            case "rank": {
                if (e == null) return none;
                Rank r = plugin.getRanks().get(e.rank());
                return r == null ? e.rank() : Text.color(r.display());
            }
            case "prestige": return e == null ? "0" : String.valueOf(e.prestige());
            case "points": return e == null ? "0" : Text.number(e.points());
            case "value": return e == null ? "0" : bits[0].equals("points") ? Text.number(e.points()) : String.valueOf(e.prestige());
            default: return null;
        }
    }

    /** Replaces %player%, %rank%, %rankupgui_rank% ... and then PlaceholderAPI placeholders. */
    public static String apply(Player p, String text) {
        if (text == null || text.indexOf('%') < 0) return text;
        StringBuilder out = new StringBuilder();
        int i = 0;
        while (i < text.length()) {
            int a = text.indexOf('%', i);
            if (a < 0) { out.append(text, i, text.length()); break; }
            int b = text.indexOf('%', a + 1);
            if (b < 0) { out.append(text, i, text.length()); break; }
            String key = text.substring(a + 1, b);
            String own = key.startsWith("rankupgui_") ? key.substring(10) : key;
            String v = key.indexOf(' ') < 0 && !key.isEmpty() ? value(p, own) : null;
            if (v != null) {
                out.append(text, i, a).append(v);
                i = b + 1;
            } else {
                out.append(text, i, b);
                i = b;
            }
        }
        return Text.papi(p, out.toString());
    }
}
