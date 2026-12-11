package com.kazumiii.rankupgui.editor;

import com.kazumiii.rankupgui.RankupGUI;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Level;

/** Reads and writes ranks.yml for the in-game editor, then reloads the ranks. */
final class RankFile {

    private RankFile() { }

    static File file() {
        return new File(RankupGUI.getInstance().getDataFolder(), "ranks.yml");
    }

    static YamlConfiguration load() {
        YamlConfiguration y = new YamlConfiguration();
        y.options().parseComments(true);
        try {
            y.load(file());
        } catch (Exception e) {
            RankupGUI.getInstance().getLogger().log(Level.WARNING, "Couldn't read ranks.yml", e);
        }
        return y;
    }

    /** Saves the file and reloads the ranks. Returns false if saving failed. */
    static boolean save(YamlConfiguration y) {
        try {
            y.save(file());
        } catch (IOException e) {
            RankupGUI.getInstance().getLogger().log(Level.WARNING, "Couldn't save ranks.yml", e);
            return false;
        }
        RankupGUI plugin = RankupGUI.getInstance();
        plugin.getRanks().load();
        plugin.getService().setupGroups();
        return true;
    }

    static List<String> ids(YamlConfiguration y) {
        ConfigurationSection s = y.getConfigurationSection("ranks");
        return s == null ? new ArrayList<>() : new ArrayList<>(s.getKeys(false));
    }

    static ConfigurationSection rank(YamlConfiguration y, String id) {
        return y.getConfigurationSection("ranks." + id);
    }

    static String cleanId(String raw) {
        return raw.toLowerCase(Locale.ROOT).trim().replace(' ', '_').replaceAll("[^a-z0-9_-]", "");
    }

    /** Moves a rank earlier (-1) or later (+1) in the path. */
    static void move(YamlConfiguration y, String id, int delta) {
        List<String> order = ids(y);
        int i = order.indexOf(id);
        int j = i + delta;
        if (i < 0 || j < 0 || j >= order.size()) return;
        order.remove(i);
        order.add(j, id);
        Map<String, Object> copy = new LinkedHashMap<>();
        for (String k : order) copy.put(k, toMap(rank(y, k)));
        y.set("ranks", null);
        for (Map.Entry<String, Object> en : copy.entrySet()) y.createSection("ranks." + en.getKey(), castMap(en.getValue()));
    }

    static List<Map<String, Object>> requirements(ConfigurationSection rank) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<?, ?> m : rank.getMapList("requirements")) {
            Map<String, Object> c = new LinkedHashMap<>();
            m.forEach((k, v) -> c.put(String.valueOf(k), v));
            out.add(c);
        }
        return out;
    }

    static void setRequirements(ConfigurationSection rank, List<Map<String, Object>> list) {
        rank.set("requirements", list.isEmpty() ? null : list);
    }

    private static Map<String, Object> toMap(ConfigurationSection s) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (s == null) return out;
        for (String k : s.getKeys(false)) {
            Object v = s.get(k);
            out.put(k, v instanceof ConfigurationSection cs ? toMap(cs) : v);
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> castMap(Object o) {
        return (Map<String, Object>) o;
    }
}
