package com.kazumiii.rankupgui.data;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** One player's progress: their rank, prestige, donor ranks and rank-quest counters. */
public final class PlayerData {

    private final UUID uuid;
    private volatile String name;
    private volatile String rank;
    private volatile int prestige;
    private volatile long rankSince;
    private volatile long points;
    private volatile boolean autoRankup;
    /** Prestige shop purchases: purchase id -> times bought. */
    private final Map<String, Integer> purchases = new ConcurrentHashMap<>();
    private final Set<String> donor = Collections.synchronizedSet(new LinkedHashSet<>());
    /** Rank-quest progress for the current rank: requirement index -> amount. Cleared on rank up. */
    private final Map<Integer, Long> quests = new ConcurrentHashMap<>();
    private volatile boolean dirty;
    private volatile boolean fresh;
    /** Set when the saved data couldn't be read: this copy is never saved, so nothing is overwritten. */
    private volatile boolean readFailed;

    public PlayerData(UUID uuid, String name, String rank) {
        this.uuid = uuid;
        this.name = name;
        this.rank = rank;
        this.rankSince = System.currentTimeMillis();
    }

    public UUID uuid() { return uuid; }
    public String name() { return name; }
    public String rank() { return rank; }
    public int prestige() { return prestige; }
    public long rankSince() { return rankSince; }
    public Set<String> donor() { return donor; }
    public Map<Integer, Long> quests() { return quests; }
    public boolean dirty() { return dirty; }
    public long points() { return points; }
    public boolean autoRankup() { return autoRankup; }
    public void autoRankup(boolean on) { autoRankup = on; dirty = true; }
    public Map<String, Integer> purchases() { return purchases; }
    public int bought(String id) { return purchases.getOrDefault(id.toLowerCase(java.util.Locale.ROOT), 0); }

    public void points(long points) { this.points = Math.max(0, points); dirty = true; }

    public void addPurchase(String id) {
        purchases.merge(id.toLowerCase(java.util.Locale.ROOT), 1, Integer::sum);
        dirty = true;
    }

    public void name(String name) {
        if (name != null && !name.equals(this.name)) { this.name = name; dirty = true; }
    }

    /** Moves to a rank; quest progress starts over. */
    public void rank(String rank) {
        this.rank = rank;
        this.rankSince = System.currentTimeMillis();
        quests.clear();
        dirty = true;
    }

    public void prestige(int prestige) { this.prestige = Math.max(0, prestige); dirty = true; }

    public void loaded(int prestige, long since, long points) { this.prestige = prestige; this.rankSince = since; this.points = points; }

    public long quest(int index) { return quests.getOrDefault(index, 0L); }

    public void addQuest(int index, long amount) {
        quests.merge(index, amount, Long::sum);
        dirty = true;
    }

    public void markDirty() { dirty = true; }

    /** A copy of everything that gets saved, taken on the thread that changes the data. */
    public Storage.Saved snapshot(int rankIndex) {
        java.util.List<String> donors;
        synchronized (donor) { donors = new java.util.ArrayList<>(donor); }
        return new Storage.Saved(uuid, name, rank, rankIndex, rankSince, prestige, points, autoRankup, donors,
                new java.util.HashMap<>(quests), new java.util.HashMap<>(purchases));
    }

    /** Fills a new PlayerData from saved values. */
    public static PlayerData from(Storage.Saved s, String rankIfUnknown, boolean rankKnown) {
        PlayerData d = new PlayerData(s.uuid(), s.name(), rankKnown ? s.rank() : rankIfUnknown);
        d.loaded(s.prestige(), s.rankSince(), s.points());
        d.autoRankup = s.autoRankup();
        d.donor.addAll(s.donor());
        d.quests.putAll(s.quests());
        d.purchases.putAll(s.purchases());
        if (!rankKnown) d.dirty = true;
        return d;
    }
    /** True for a player who had no data file yet (first join). */
    public boolean fresh() { return fresh; }
    public void fresh(boolean f) { fresh = f; }
    public void clean() { dirty = false; }
    public boolean readFailed() { return readFailed; }
    public void readFailed(boolean f) { readFailed = f; }
}
