package com.kazumiii.rankupgui.data;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** One file per player in plugins/RankupGUI/data/&lt;uuid&gt;.yml. */
public final class YamlStorage implements Storage {

    private final File folder;
    private final Object lock = new Object();
    private final java.util.function.ToIntFunction<String> rankIndex;

    /** @param rankIndex a rank id's place on the rank path (for sorting leaderboards) */
    public YamlStorage(File folder, java.util.function.ToIntFunction<String> rankIndex) {
        this.folder = folder;
        this.rankIndex = rankIndex;
        folder.mkdirs();
    }

    @Override
    public Saved read(UUID uuid) {
        File file = new File(folder, uuid + ".yml");
        if (!file.exists()) return null;
        YamlConfiguration y;
        synchronized (lock) {
            y = YamlConfiguration.loadConfiguration(file);
        }
        return parse(uuid, y);
    }

    private Saved parse(UUID uuid, YamlConfiguration y) {
        Map<Integer, Long> quests = new HashMap<>();
        ConfigurationSection q = y.getConfigurationSection("quests");
        if (q != null) for (String k : q.getKeys(false)) {
            try {
                quests.put(Integer.parseInt(k), q.getLong(k));
            } catch (NumberFormatException ignored) {
            }
        }
        Map<String, Integer> bought = new HashMap<>();
        ConfigurationSection b = y.getConfigurationSection("purchases");
        if (b != null) for (String k : b.getKeys(false)) bought.put(k, b.getInt(k));
        String rank = y.getString("rank", "");
        return new Saved(uuid, y.getString("name", "?"), rank, rankIndex.applyAsInt(rank),
                y.getLong("rank-since", System.currentTimeMillis()), y.getInt("prestige", 0), y.getLong("prestige-points", 0),
                y.getBoolean("auto-rankup", false), y.getStringList("donor"), quests, bought);
    }

    @Override
    public void write(Saved d) throws Exception {
        YamlConfiguration y = new YamlConfiguration();
        y.set("name", d.name());
        y.set("rank", d.rank());
        y.set("rank-since", d.rankSince());
        y.set("prestige", d.prestige());
        y.set("prestige-points", d.points());
        if (d.autoRankup()) y.set("auto-rankup", true);
        if (!d.donor().isEmpty()) y.set("donor", d.donor());
        d.purchases().forEach((k, v) -> y.set("purchases." + k, v));
        d.quests().forEach((k, v) -> y.set("quests." + k, v));
        synchronized (lock) {
            y.save(new File(folder, d.uuid() + ".yml"));
        }
    }

    @Override
    public List<Saved> all() {
        List<Saved> out = new ArrayList<>();
        File[] files = folder.listFiles((dir, n) -> n.endsWith(".yml"));
        if (files == null) return out;
        for (File f : files) {
            UUID id;
            try {
                id = UUID.fromString(f.getName().substring(0, f.getName().length() - 4));
            } catch (IllegalArgumentException e) {
                continue;
            }
            YamlConfiguration y;
            synchronized (lock) {
                y = YamlConfiguration.loadConfiguration(f);
            }
            out.add(parse(id, y));
        }
        return out;
    }

    @Override
    public List<Saved> top(String board, int limit) {
        List<Saved> all = all();
        all.sort(order(board));
        return all.size() > limit ? new ArrayList<>(all.subList(0, limit)) : all;
    }

    /** Best first. Ties go to whoever got there first. */
    public static Comparator<Saved> order(String board) {
        Comparator<Saved> c = board.equals("points")
                ? Comparator.comparingLong(Saved::points).reversed()
                : Comparator.comparingInt(Saved::prestige).reversed().thenComparing(Comparator.comparingInt(Saved::rankIndex).reversed());
        return c.thenComparingLong(Saved::rankSince);
    }

    @Override
    public String name() {
        return "YAML";
    }

    @Override
    public void close() {
    }
}
