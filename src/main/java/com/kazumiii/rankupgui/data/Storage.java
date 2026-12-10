package com.kazumiii.rankupgui.data;

import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Where player progress is kept: YAML files (one server) or MySQL / MariaDB (shared by a network). */
public interface Storage {

    /** Everything saved for one player. */
    record Saved(UUID uuid, String name, String rank, int rankIndex, long rankSince, int prestige, long points,
                 boolean autoRankup, List<String> donor, Map<Integer, Long> quests, Map<String, Integer> purchases) {
    }

    /** The saved data, or null for a player who has none yet. Called off the main thread. */
    Saved read(UUID uuid) throws Exception;

    void write(Saved data) throws Exception;

    /** Every saved player, for leaderboards and /rgui migrate. Called off the main thread. */
    List<Saved> all() throws Exception;

    /** Top players: board "prestige" (prestige, then rank) or "points". Called off the main thread. */
    List<Saved> top(String board, int limit) throws Exception;

    String name();

    void close();
}
