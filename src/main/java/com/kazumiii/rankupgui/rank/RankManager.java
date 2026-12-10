package com.kazumiii.rankupgui.rank;

import com.kazumiii.rankupgui.RankupGUI;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Reads ranks.yml: the rank path (in file order), donor ranks and the prestige requirements. */
public final class RankManager {

    private final RankupGUI plugin;
    private final List<Rank> path = new ArrayList<>();
    private final Map<String, Rank> byId = new LinkedHashMap<>();
    private final List<Rank> donors = new ArrayList<>();
    private final List<Requirement> prestigeRequirements = new ArrayList<>();

    public RankManager(RankupGUI plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File file = new File(plugin.getDataFolder(), "ranks.yml");
        if (!file.exists()) plugin.saveResource("ranks.yml", false);
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        path.clear();
        byId.clear();
        donors.clear();
        prestigeRequirements.clear();

        ConfigurationSection ranks = y.getConfigurationSection("ranks");
        if (ranks != null) for (String id : ranks.getKeys(false)) {
            Rank r = read(ranks.getConfigurationSection(id), id.toLowerCase(Locale.ROOT), path.size());
            if (r == null) continue;
            path.add(r);
            byId.put(r.id(), r);
        }
        ConfigurationSection d = y.getConfigurationSection("donor-ranks");
        if (d != null) for (String id : d.getKeys(false)) {
            Rank r = read(d.getConfigurationSection(id), id.toLowerCase(Locale.ROOT), -1);
            if (r == null) continue;
            if (byId.containsKey(r.id())) {
                plugin.getLogger().warning("ranks.yml: donor rank '" + id + "' has the same id as a normal rank; skipped.");
                continue;
            }
            donors.add(r);
            byId.put(r.id(), r);
        }
        for (Map<?, ?> m : y.getMapList("prestige.requirements")) {
            Requirement req = Requirement.read(plugin, "ranks.yml prestige", m);
            if (req != null) prestigeRequirements.add(req);
        }
        if (path.isEmpty()) plugin.getLogger().warning("ranks.yml has no ranks. Add some under 'ranks:'.");
        else plugin.getLogger().info("Loaded " + path.size() + " ranks and " + donors.size() + " donor ranks.");
    }

    private Rank read(ConfigurationSection s, String id, int index) {
        if (s == null) return null;
        String where = "ranks.yml " + id;
        Material icon = Material.matchMaterial(s.getString("icon", "PAPER"));
        if (icon == null) {
            plugin.getLogger().warning(where + ": unknown icon '" + s.getString("icon") + "', using PAPER.");
            icon = Material.PAPER;
        }
        List<Requirement> reqs = new ArrayList<>();
        for (Map<?, ?> m : s.getMapList("requirements")) {
            Requirement r = Requirement.read(plugin, where, m);
            if (r != null) reqs.add(r);
        }
        return new Rank(id, index, s.getString("display", id), s.getString("prefix", ""), icon, s.getInt("model-data", 0),
                s.getString("group", ""), s.getStringList("description"), s.getStringList("perks"), Collections.unmodifiableList(reqs),
                s.getStringList("commands"), s.getDouble("price", 0), s.getString("store-url", ""));
    }

    public List<Rank> path() { return path; }
    public List<Rank> donors() { return donors; }
    public List<Requirement> prestigeRequirements() { return prestigeRequirements; }

    public Rank first() { return path.isEmpty() ? null : path.get(0); }
    public Rank last() { return path.isEmpty() ? null : path.get(path.size() - 1); }

    public Rank get(String id) {
        return id == null ? null : byId.get(id.toLowerCase(Locale.ROOT));
    }

    /** The next rank on the path, or null at the last rank. */
    public Rank next(Rank r) {
        if (r == null || r.donor() || r.index() + 1 >= path.size()) return null;
        return path.get(r.index() + 1);
    }

    public Rank pathRank(String id) {
        Rank r = get(id);
        return r == null || r.donor() ? first() : r;
    }
}
