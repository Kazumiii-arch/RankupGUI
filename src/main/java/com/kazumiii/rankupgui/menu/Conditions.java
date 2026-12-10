package com.kazumiii.rankupgui.menu;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.data.PlayerData;
import com.kazumiii.rankupgui.rank.Rank;
import com.kazumiii.rankupgui.util.Text;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/**
 * View requirements for menu items. Every line must pass; start a line with "!" to flip it.
 * <pre>
 * permission: vip.kit          rank: knight          rank-at-least: knight
 * prestige-at-least: 1         donor: vip            max-rank
 * placeholder: %vault_eco_balance% >= 1000           (also >, <, <=, ==, !=, or text with == and !=)
 * </pre>
 */
public final class Conditions {

    private Conditions() {
    }

    public static boolean all(Player p, PlayerData d, List<String> lines) {
        for (String line : lines) if (!one(p, d, line)) return false;
        return true;
    }

    private static boolean one(Player p, PlayerData d, String raw) {
        String line = raw.trim();
        boolean not = line.startsWith("!");
        if (not) line = line.substring(1).trim();
        return not != test(p, d, line);
    }

    private static boolean test(Player p, PlayerData d, String line) {
        RankupGUI plugin = RankupGUI.getInstance();
        int colon = line.indexOf(':');
        String key = (colon < 0 ? line : line.substring(0, colon)).trim().toLowerCase(Locale.ROOT);
        String arg = colon < 0 ? "" : line.substring(colon + 1).trim();
        Rank cur = plugin.getService().current(d);
        switch (key) {
            case "permission": return p.hasPermission(arg);
            case "rank": return cur != null && cur.id().equalsIgnoreCase(arg);
            case "rank-at-least": {
                Rank r = plugin.getRanks().get(arg);
                return r != null && cur != null && cur.index() >= r.index();
            }
            case "prestige-at-least":
                try { return d.prestige() >= Integer.parseInt(arg); } catch (NumberFormatException e) { return false; }
            case "donor": return d.donor().contains(arg.toLowerCase(Locale.ROOT));
            case "max-rank": return plugin.getService().next(d) == null;
            case "auto-rankup": return d.autoRankup();
            case "points-at-least":
                try { return d.points() >= Long.parseLong(arg); } catch (NumberFormatException e) { return false; }
            case "bought": {
                String[] b = arg.split("\\s+");
                int need = 1;
                if (b.length > 1) try { need = Integer.parseInt(b[1]); } catch (NumberFormatException ignored) { }
                return d.bought(b[0]) >= need;
            }
            case "placeholder": return compare(Text.strip(Placeholders.apply(p, arg)));
            default:
                plugin.getLogger().warning("Unknown view requirement: " + line);
                return true;
        }
    }

    /** "1500 >= 1000" or "VIP == VIP". */
    private static boolean compare(String expr) {
        for (String op : new String[]{">=", "<=", "!=", "==", ">", "<"}) {
            int i = expr.indexOf(" " + op + " ");
            if (i < 0) continue;
            String a = expr.substring(0, i).trim(), b = expr.substring(i + op.length() + 2).trim();
            try {
                double x = Double.parseDouble(a.replace(",", "")), y = Double.parseDouble(b.replace(",", ""));
                switch (op) {
                    case ">=": return x >= y;
                    case "<=": return x <= y;
                    case ">": return x > y;
                    case "<": return x < y;
                    case "==": return x == y;
                    default: return x != y;
                }
            } catch (NumberFormatException e) {
                if (op.equals("==")) return a.equalsIgnoreCase(b);
                if (op.equals("!=")) return !a.equalsIgnoreCase(b);
                return false;
            }
        }
        return Boolean.parseBoolean(expr.trim()) || expr.trim().equals("yes");
    }
}
