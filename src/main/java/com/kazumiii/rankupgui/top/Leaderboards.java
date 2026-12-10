package com.kazumiii.rankupgui.top;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.data.MysqlStorage;
import com.kazumiii.rankupgui.data.Storage;
import com.kazumiii.rankupgui.data.YamlStorage;
import com.kazumiii.rankupgui.util.Tasks;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;

/**
 * The top players by prestige (then rank) and by prestige points. Worked out off the main thread every
 * few minutes, with online players' latest progress mixed in.
 */
public final class Leaderboards {

    public static final List<String> BOARDS = List.of("prestige", "points");

    /** One place on a board. */
    public record Entry(int position, UUID uuid, String name, String rank, int prestige, long points) {
    }

    private final RankupGUI plugin;
    private volatile Map<String, List<Entry>> boards = Map.of();
    private volatile Map<String, Map<UUID, Integer>> positions = Map.of();
    private Tasks.Handle task;
    private volatile boolean running;

    public Leaderboards(RankupGUI plugin) {
        this.plugin = plugin;
    }

    public void start() {
        stop();
        long every = 20L * Math.max(30, plugin.getConfig().getLong("leaderboard.refresh-seconds", 120));
        task = Tasks.asyncTimer(this::refresh, 100L, every);
    }

    public void stop() {
        if (task != null) task.cancel();
        task = null;
    }

    /** The board's entries, best first (may be shorter than the board size). */
    public List<Entry> top(String board) {
        return boards.getOrDefault(board.toLowerCase(Locale.ROOT), List.of());
    }

    /** The entry at a 1-based position, or null. */
    public Entry at(String board, int position) {
        List<Entry> list = top(board);
        return position >= 1 && position <= list.size() ? list.get(position - 1) : null;
    }

    /** A player's place on a board, or 0 if not known yet. */
    public int position(String board, UUID uuid) {
        Map<UUID, Integer> m = positions.get(board.toLowerCase(Locale.ROOT));
        return m == null ? 0 : m.getOrDefault(uuid, 0);
    }

    public void refresh() {
        if (running) return;
        running = true;
        try {
            int size = Math.max(1, Math.min(100, plugin.getConfig().getInt("leaderboard.size", 10)));
            Set<String> hidden = new HashSet<>();
            for (String n : plugin.getConfig().getStringList("leaderboard.hidden")) hidden.add(n.toLowerCase(Locale.ROOT));
            List<Storage.Saved> online = plugin.getData().onlineSnapshots();
            Storage st = plugin.getData().storage();
            List<Storage.Saved> everyone = st instanceof YamlStorage ? st.all() : null;

            Map<String, List<Entry>> newBoards = new HashMap<>();
            Map<String, Map<UUID, Integer>> newPositions = new HashMap<>();
            for (String board : BOARDS) {
                Map<UUID, Storage.Saved> merged = new LinkedHashMap<>();
                for (Storage.Saved s : everyone != null ? everyone : st.top(board, size + hidden.size() + online.size())) merged.put(s.uuid(), s);
                for (Storage.Saved s : online) merged.put(s.uuid(), s);
                List<Storage.Saved> sorted = new ArrayList<>();
                for (Storage.Saved s : merged.values()) if (!hidden.contains(String.valueOf(s.name()).toLowerCase(Locale.ROOT))) sorted.add(s);
                sorted.sort(YamlStorage.order(board));

                List<Entry> entries = new ArrayList<>();
                for (int i = 0; i < Math.min(size, sorted.size()); i++) {
                    Storage.Saved s = sorted.get(i);
                    entries.add(new Entry(i + 1, s.uuid(), s.name(), s.rank(), s.prestige(), s.points()));
                }
                newBoards.put(board, Collections.unmodifiableList(entries));

                Map<UUID, Integer> pos = new HashMap<>();
                if (everyone != null) {
                    for (int i = 0; i < sorted.size(); i++) pos.put(sorted.get(i).uuid(), i + 1);
                } else {
                    for (int i = 0; i < entries.size(); i++) pos.put(entries.get(i).uuid(), i + 1);
                    for (Storage.Saved s : online) {
                        if (!pos.containsKey(s.uuid()) && st instanceof MysqlStorage m) pos.put(s.uuid(), m.better(board, s) + 1);
                    }
                }
                newPositions.put(board, pos);
            }
            boards = newBoards;
            positions = newPositions;
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Couldn't update the leaderboards", e);
        } finally {
            running = false;
        }
    }
}
