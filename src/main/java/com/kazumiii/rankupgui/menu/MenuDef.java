package com.kazumiii.rankupgui.menu;

import com.kazumiii.rankupgui.RankupGUI;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.LinkedHashSet;

/** A menu read from menus/&lt;id&gt;.yml. */
public final class MenuDef {

    /** Items that are filled by the plugin instead of drawn once. */
    public enum Kind { ITEM, RANKS, DONOR_RANKS, NEXT_PAGE, PREVIOUS_PAGE, LEADERBOARD }

    /** How one state of a rank looks in a "ranks" or "donor-ranks" item (completed, current, next, locked, owned ...). */
    public record Look(String material, String name, List<String> lore, boolean glow, int model) {
        static Look read(ConfigurationSection s) {
            if (s == null) return null;
            return new Look(s.getString("material"), s.getString("name"), s.getStringList("lore"), s.getBoolean("glow"), s.getInt("model-data"));
        }
    }

    public record Item(String key, Kind kind, List<Integer> slots, int priority, String material, String name, List<String> lore,
                       int amount, int model, boolean glow, List<String> view, List<String> actions, List<String> left,
                       List<String> right, java.util.Map<String, Look> looks, String requirementLine, String perkLine,
                       String hiddenRequirement, String board, int from) {
    }

    public final String id;
    public final String title;
    public final int rows;
    public final List<String> commands;
    public final String permission;
    public final List<String> openActions;
    public final List<Item> items;
    /** The menu's "rewards:" section for [give], or null. */
    public final ConfigurationSection rewards;
    /** Plays sounds.menu-open when the menu opens ("open-sound: false" in the menu file turns it off). */
    public final boolean openSound;

    private MenuDef(String id, String title, int rows, List<String> commands, String permission, List<String> openActions, List<Item> items,
                    ConfigurationSection rewards, boolean openSound) {
        this.rewards = rewards;
        this.openSound = openSound;
        this.id = id;
        this.title = title;
        this.rows = rows;
        this.commands = commands;
        this.permission = permission;
        this.openActions = openActions;
        this.items = items;
    }

    public static MenuDef read(RankupGUI plugin, File file) {
        String id = file.getName().replaceFirst("\\.yml$", "").toLowerCase(Locale.ROOT);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        List<String> commands = new ArrayList<>();
        if (y.isList("command")) commands.addAll(y.getStringList("command"));
        else if (y.isString("command") && !y.getString("command", "").isBlank()) commands.add(y.getString("command"));
        List<Item> items = new ArrayList<>();
        ConfigurationSection is = y.getConfigurationSection("items");
        if (is != null) for (String key : is.getKeys(false)) {
            ConfigurationSection s = is.getConfigurationSection(key);
            if (s == null) continue;
            Kind kind;
            switch (s.getString("type", "item").toLowerCase(Locale.ROOT).replace('_', '-')) {
                case "ranks": kind = Kind.RANKS; break;
                case "donor-ranks": kind = Kind.DONOR_RANKS; break;
                case "next-page": kind = Kind.NEXT_PAGE; break;
                case "leaderboard": case "top": kind = Kind.LEADERBOARD; break;
                case "previous-page": case "prev-page": kind = Kind.PREVIOUS_PAGE; break;
                default: kind = Kind.ITEM;
            }
            List<Integer> slots = slots(s);
            if (slots.isEmpty()) {
                plugin.getLogger().warning("menus/" + file.getName() + ": item '" + key + "' has no slot.");
                continue;
            }
            java.util.Map<String, Look> looks = new java.util.HashMap<>();
            for (String state : List.of("completed", "current", "next", "locked", "owned", "not-owned", "max", "entry", "empty")) {
                Look l = Look.read(s.getConfigurationSection(state));
                if (l != null) looks.put(state, l);
            }
            List<String> view = new ArrayList<>();
            if (s.isList("view-requirement")) view.addAll(s.getStringList("view-requirement"));
            else if (s.isString("view-requirement")) view.add(s.getString("view-requirement"));
            items.add(new Item(key, kind, slots, s.getInt("priority", 0), s.getString("material", "STONE"), s.getString("name"),
                    s.getStringList("lore"), s.getInt("amount", 1), s.getInt("model-data", 0), s.getBoolean("glow"), view,
                    s.getStringList("actions"), s.getStringList("left-actions"), s.getStringList("right-actions"), looks,
                    s.getString("requirement-line", "%status% &#c9ccd1%requirement% &#5c5f66(%progress%)"),
                    s.getString("perk-line", " &#7bd88f+ &#c9ccd1%perk%"), s.getString("hidden-requirement", "&#5c5f66??? &#8a8f98Locked"),
                    s.getString("board", "prestige").toLowerCase(Locale.ROOT), Math.max(1, s.getInt("from", 1))));
        }
        // Higher priority is drawn last (wins the slot)
        items.sort((a, b) -> Integer.compare(a.priority(), b.priority()));
        return new MenuDef(id, y.getString("title", "&8" + id), Math.max(1, Math.min(6, y.getInt("rows", 6))), commands,
                y.getString("permission", ""), y.getStringList("open-actions"), Collections.unmodifiableList(items),
                y.getConfigurationSection("rewards"), y.getBoolean("open-sound", true));
    }

    /** "slot: 4", "slots: [0-8, 45]" or "slots: '10-16'". */
    private static List<Integer> slots(ConfigurationSection s) {
        LinkedHashSet<Integer> out = new LinkedHashSet<>(); // keeps the written order (for rank paths)
        List<String> parts = new ArrayList<>();
        if (s.isInt("slot")) out.add(s.getInt("slot"));
        else if (s.isString("slot")) parts.add(s.getString("slot"));
        if (s.isList("slots")) for (Object o : s.getList("slots")) parts.add(String.valueOf(o));
        else if (s.isString("slots")) parts.add(s.getString("slots"));
        else if (s.isInt("slots")) out.add(s.getInt("slots"));
        for (String part : parts) for (String bit : part.split(",")) {
            bit = bit.trim();
            if (bit.isEmpty()) continue;
            try {
                if (bit.contains("-")) {
                    int a = Integer.parseInt(bit.substring(0, bit.indexOf('-')).trim()), b = Integer.parseInt(bit.substring(bit.indexOf('-') + 1).trim());
                    for (int i = Math.min(a, b); i <= Math.max(a, b); i++) out.add(i);
                } else out.add(Integer.parseInt(bit));
            } catch (NumberFormatException ignored) {
            }
        }
        out.removeIf(i -> i < 0 || i > 53);
        return new ArrayList<>(out);
    }
}
