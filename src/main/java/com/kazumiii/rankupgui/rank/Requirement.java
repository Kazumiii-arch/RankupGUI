package com.kazumiii.rankupgui.rank;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.data.PlayerData;
import com.kazumiii.rankupgui.util.Lang;
import com.kazumiii.rankupgui.util.Text;
import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * One thing a player needs to rank up. Some are checked live (money, playtime, level, items, statistics,
 * PlaceholderAPI values, permissions); "quests" count only what the player does while at the rank.
 */
public final class Requirement {

    public enum Type {
        MONEY(false), PLAYTIME(false), LEVEL(false), ITEMS(false), STATISTIC(false), PLACEHOLDER(false), PERMISSION(false),
        BREAK_BLOCK(true), PLACE_BLOCK(true), KILL_MOB(true), KILL_PLAYER(true), FISH(true), CRAFT(true), EAT(true),
        BREED(true), ENCHANT(true), HARVEST(true), WALK(true), TAME(true);

        public final boolean quest;

        Type(boolean quest) { this.quest = quest; }

        public static Type parse(String s) {
            try {
                return valueOf(s.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_'));
            } catch (IllegalArgumentException e) {
                return null;
            }
        }
    }

    private final Type type;
    private final double amount;
    private final boolean take;
    private final String name;
    private final Set<String> targets = new LinkedHashSet<>();
    private final Statistic statistic;
    private final String placeholder;

    private Requirement(Type type, double amount, boolean take, String name, List<String> targets, Statistic statistic, String placeholder) {
        this.type = type;
        this.amount = amount;
        this.take = take;
        this.name = name;
        for (String t : targets) this.targets.add(t.trim().toUpperCase(Locale.ROOT));
        this.statistic = statistic;
        this.placeholder = placeholder;
    }

    /** Reads one entry of a rank's requirements list. Returns null (and logs why) if it can't be used. */
    public static Requirement read(RankupGUI plugin, String where, Map<?, ?> raw) {
        ConfigurationSection s = new org.bukkit.configuration.MemoryConfiguration().createSection("r", raw);
        Type type = Type.parse(s.getString("type", ""));
        if (type == null) {
            plugin.getLogger().warning(where + ": unknown requirement type '" + s.getString("type") + "'.");
            return null;
        }
        Statistic stat = null;
        if (type == Type.STATISTIC) {
            try {
                stat = Statistic.valueOf(s.getString("statistic", "").toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning(where + ": unknown statistic '" + s.getString("statistic") + "'.");
                return null;
            }
        }
        if (type == Type.ITEMS && Material.matchMaterial(s.getString("material", "")) == null) {
            plugin.getLogger().warning(where + ": unknown item '" + s.getString("material") + "'.");
            return null;
        }
        List<String> targets = new ArrayList<>(s.getStringList("targets"));
        if (s.isString("material")) targets.add(s.getString("material"));
        if (s.isString("node")) targets.add(s.getString("node"));
        boolean defTake = type == Type.MONEY;
        return new Requirement(type, Math.max(0, s.getDouble("amount", 1)), s.getBoolean("take", defTake),
                s.getString("name"), targets, stat, s.getString("placeholder"));
    }

    public Type type() { return type; }
    public boolean takes() { return take && (type == Type.MONEY || type == Type.LEVEL || type == Type.ITEMS); }
    public Set<String> targets() { return targets; }

    /** The amount needed; money goes up with prestige (prestige.cost-multiplier). */
    public double needed(PlayerData data) {
        if (type != Type.MONEY) return amount;
        double mult = RankupGUI.getInstance().getConfig().getDouble("prestige.cost-multiplier", 0.25);
        return amount * (1 + Math.max(0, mult) * data.prestige());
    }

    /** How far the player is (in the same unit as {@link #needed}). */
    public double current(Player p, PlayerData data, int index) {
        RankupGUI plugin = RankupGUI.getInstance();
        switch (type) {
            case MONEY:
                return plugin.economy() == null ? 0 : plugin.economy().balance(p);
            case PLAYTIME:
                return p.getStatistic(Statistic.PLAY_ONE_MINUTE) / 20.0 / 60.0; // minutes
            case LEVEL:
                return p.getLevel();
            case ITEMS: {
                Material m = Material.matchMaterial(targets.iterator().next());
                int n = 0;
                for (ItemStack it : p.getInventory().getStorageContents()) if (it != null && it.getType() == m) n += it.getAmount();
                return n;
            }
            case STATISTIC:
                return statistic(p);
            case PLACEHOLDER: {
                String v = Text.strip(Text.papi(p, placeholder == null ? "" : placeholder)).replaceAll("[^0-9.\\-]", "");
                try {
                    return v.isEmpty() ? 0 : Double.parseDouble(v);
                } catch (NumberFormatException e) {
                    return 0;
                }
            }
            case PERMISSION:
                return targets.stream().allMatch(p::hasPermission) ? 1 : 0;
            default:
                return data.quest(index);
        }
    }

    private double statistic(Player p) {
        try {
            if (statistic.getType() == Statistic.Type.UNTYPED) return p.getStatistic(statistic);
            long sum = 0;
            for (String t : targets) {
                if (statistic.getType() == Statistic.Type.ENTITY) {
                    EntityType e = EntityType.valueOf(t);
                    sum += p.getStatistic(statistic, e);
                } else {
                    Material m = Material.matchMaterial(t);
                    if (m != null) sum += p.getStatistic(statistic, m);
                }
            }
            return sum;
        } catch (IllegalArgumentException e) {
            return 0;
        }
    }

    public boolean met(Player p, PlayerData data, int index) {
        if (type == Type.PERMISSION) return current(p, data, index) >= 1;
        if (type == Type.MONEY && RankupGUI.getInstance().economy() == null) return true; // no economy: money is ignored
        return current(p, data, index) + 1e-9 >= needed(data);
    }

    /** Takes money, levels or items when ranking up (only if "take" is on). Returns false if it failed. */
    public boolean pay(Player p, PlayerData data) {
        if (!takes()) return true;
        double need = needed(data);
        switch (type) {
            case MONEY: {
                if (RankupGUI.getInstance().economy() == null) return true;
                return RankupGUI.getInstance().economy().withdraw(p, need) == null;
            }
            case LEVEL:
                if (p.getLevel() < need) return false;
                p.setLevel(p.getLevel() - (int) need);
                return true;
            case ITEMS: {
                Material m = Material.matchMaterial(targets.iterator().next());
                int left = (int) need;
                ItemStack[] inv = p.getInventory().getStorageContents();
                for (int i = 0; i < inv.length && left > 0; i++) {
                    ItemStack it = inv[i];
                    if (it == null || it.getType() != m) continue;
                    int use = Math.min(left, it.getAmount());
                    it.setAmount(it.getAmount() - use);
                    if (it.getAmount() <= 0) inv[i] = null;
                    left -= use;
                }
                p.getInventory().setStorageContents(inv);
                return left <= 0;
            }
            default:
                return true;
        }
    }

    /** Gives back what {@link #pay} took (used when a later payment fails). */
    public void refund(Player p, PlayerData data) {
        if (!takes()) return;
        double need = needed(data);
        if (type == Type.MONEY && RankupGUI.getInstance().economy() != null) RankupGUI.getInstance().economy().refund(p, need);
        else if (type == Type.LEVEL) p.setLevel(p.getLevel() + (int) need);
        else if (type == Type.ITEMS) {
            Material m = Material.matchMaterial(targets.iterator().next());
            p.getInventory().addItem(new ItemStack(m, (int) need)).values().forEach(i -> p.getWorld().dropItemNaturally(p.getLocation(), i));
        }
    }

    /** The line shown in menus and messages, e.g. "Mine 500 Stone" or "Money". */
    public String label() {
        if (name != null && !name.isBlank()) return name.replace("%amount%", Text.shortNumber(amount));
        String what = targets.isEmpty() ? "" : " " + nice(String.join(", ", targets));
        String key = "requirement." + type.name().toLowerCase(Locale.ROOT).replace('_', '-');
        return Lang.raw(key).replace("%amount%", Text.shortNumber(amount)).replace("%target%", what.trim()).replace("  ", " ").trim();
    }

    /** "1.2K / 5K" style progress text. */
    public String progress(Player p, PlayerData data, int index) {
        double have = Math.min(current(p, data, index), needed(data));
        if (type == Type.PERMISSION) return have >= 1 ? Lang.raw("requirement.done-word") : Lang.raw("requirement.missing-word");
        if (type == Type.MONEY) {
            RankupGUI plugin = RankupGUI.getInstance();
            if (plugin.economy() == null) return Lang.raw("requirement.no-economy");
            return plugin.economy().format(have) + " / " + plugin.economy().format(needed(data));
        }
        if (type == Type.PLAYTIME) return time(have) + " / " + time(needed(data));
        if (type == Type.WALK) return Text.shortNumber(Math.floor(have)) + " / " + Text.shortNumber(needed(data)) + " blocks";
        return Text.shortNumber(Math.floor(have)) + " / " + Text.shortNumber(needed(data));
    }

    public double fraction(Player p, PlayerData data, int index) {
        double need = needed(data);
        if (need <= 0) return 1;
        if (type == Type.PERMISSION) return current(p, data, index);
        return Math.max(0, Math.min(1, current(p, data, index) / need));
    }

    private static String time(double minutes) {
        long m = (long) minutes;
        return m >= 60 ? (m / 60) + "h" + (m % 60 > 0 ? " " + (m % 60) + "m" : "") : m + "m";
    }

    private static String nice(String s) {
        StringBuilder b = new StringBuilder();
        for (String w : s.toLowerCase(Locale.ROOT).replace('_', ' ').split(" ")) {
            if (w.isEmpty()) continue;
            b.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1)).append(' ');
        }
        return b.toString().trim();
    }
}
