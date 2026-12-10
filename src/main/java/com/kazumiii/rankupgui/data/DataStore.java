package com.kazumiii.rankupgui.data;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.rank.Rank;
import com.kazumiii.rankupgui.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Player progress. Online players are kept in memory and saved every few minutes, after rank changes and
 * when they leave; offline players (admin commands) are read on demand. Saved in YAML files or MySQL.
 */
public final class DataStore {

    private final RankupGUI plugin;
    private final Storage storage;
    private final Map<UUID, PlayerData> online = new ConcurrentHashMap<>();

    public DataStore(RankupGUI plugin) {
        this.plugin = plugin;
        this.storage = open(plugin);
    }

    private static int rankIndex(RankupGUI plugin, String id) {
        Rank r = plugin.getRanks().get(id);
        return r == null ? 0 : r.index();
    }

    private static Storage open(RankupGUI plugin) {
        File yaml = new File(plugin.getDataFolder(), "data");
        String type = plugin.getConfig().getString("storage.type", "yaml").toLowerCase(Locale.ROOT);
        if (type.equals("mysql") || type.equals("mariadb")) {
            ConfigurationSection c = plugin.getConfig().getConfigurationSection("storage.mysql");
            try {
                Storage s = new MysqlStorage(c == null ? plugin.getConfig().createSection("storage.mysql") : c);
                plugin.getLogger().info("Saving player progress in MySQL.");
                return s;
            } catch (Throwable t) {
                plugin.getLogger().log(Level.SEVERE, "Couldn't connect to MySQL (" + t.getMessage() + "). Check storage.mysql in config.yml."
                        + " Using YAML files for now: progress on this server won't be shared until MySQL works.");
            }
        }
        return new YamlStorage(yaml, id -> rankIndex(plugin, id));
    }

    public Storage storage() {
        return storage;
    }

    public boolean isShared() {
        return storage instanceof MysqlStorage;
    }

    /** The data of an online player (loaded on join). Never null for online players. */
    public PlayerData get(Player player) {
        return online.computeIfAbsent(player.getUniqueId(), id -> read(id, player.getName()));
    }

    public PlayerData getIfLoaded(UUID uuid) {
        return online.get(uuid);
    }

    /** Any player, online or not. Reads off the main thread. */
    public CompletableFuture<PlayerData> load(OfflinePlayer player) {
        PlayerData cached = online.get(player.getUniqueId());
        if (cached != null) return CompletableFuture.completedFuture(cached);
        CompletableFuture<PlayerData> f = new CompletableFuture<>();
        Tasks.async(() -> f.complete(read(player.getUniqueId(), player.getName())));
        return f;
    }

    public void join(Player player) {
        // On a network the server the player came from saves as they leave: give it a moment first
        long delay = isShared() ? Math.max(0, plugin.getConfig().getLong("storage.mysql.join-delay-ticks", 20)) : 0;
        Runnable load = () -> {
            if (!player.isOnline()) return;
            PlayerData d = read(player.getUniqueId(), player.getName());
            d.name(player.getName());
            PlayerData kept = online.compute(player.getUniqueId(), (id, was) -> was == null || (!was.dirty() && !d.readFailed()) ? d : was);
            if (kept == d && d.fresh()) {
                d.fresh(false);
                write(d);
                Tasks.global(() -> plugin.getService().firstJoin(player));
            }
        };
        if (delay > 0) Tasks.globalLater(() -> Tasks.async(load), delay);
        else Tasks.async(load);
    }

    public void quit(Player player) {
        PlayerData d = online.remove(player.getUniqueId());
        if (d != null && d.dirty()) {
            Storage.Saved s = snapshot(d);
            Tasks.async(() -> write(d, s));
        }
    }

    /** Saves a player now (async). Used after rank changes so nothing is lost on a crash. */
    public void save(PlayerData d) {
        Storage.Saved s = snapshot(d);
        Tasks.async(() -> write(d, s));
    }

    public void saveAll(boolean sync) {
        List<PlayerData> all = new ArrayList<>(online.values());
        Runnable r = () -> all.stream().filter(PlayerData::dirty).forEach(this::write);
        if (sync) r.run(); else Tasks.async(r);
    }

    private PlayerData read(UUID uuid, String name) {
        String first = plugin.getRanks().first() == null ? "" : plugin.getRanks().first().id();
        try {
            Storage.Saved s = storage.read(uuid);
            if (s != null) return PlayerData.from(s, first, plugin.getRanks().get(s.rank()) != null);
        } catch (Exception e) {
            plugin.getLogger().log(Level.WARNING, "Couldn't read " + name + "'s progress; it won't be saved until it can be read.", e);
            PlayerData d = new PlayerData(uuid, name, first);
            d.readFailed(true);
            return d;
        }
        PlayerData d = new PlayerData(uuid, name, first);
        d.markDirty();
        d.fresh(true);
        return d;
    }

    private Storage.Saved snapshot(PlayerData d) {
        return d.snapshot(rankIndex(plugin, d.rank()));
    }

    private void write(PlayerData d) {
        write(d, snapshot(d));
    }

    private void write(PlayerData d, Storage.Saved s) {
        if (d.readFailed()) return;
        d.clean();
        try {
            storage.write(s);
        } catch (Exception e) {
            d.markDirty();
            plugin.getLogger().log(Level.WARNING, "Couldn't save " + d.name(), e);
        }
    }

    /** Online players' data. */
    public Iterable<PlayerData> onlineData() {
        return online.values();
    }

    /** Snapshots of online players, for leaderboards. */
    public List<Storage.Saved> onlineSnapshots() {
        List<Storage.Saved> out = new ArrayList<>();
        for (PlayerData d : online.values()) if (!d.readFailed()) out.add(snapshot(d));
        return out;
    }

    /**
     * Copies every YAML player file into MySQL, replacing what MySQL has for those players (online players too).
     * Returns how many were copied, or -1 when MySQL isn't in use. Run it off the main thread.
     */
    public int migrateFromYaml() throws Exception {
        if (!isShared()) return -1;
        String first = plugin.getRanks().first() == null ? "" : plugin.getRanks().first().id();
        int n = 0;
        for (Storage.Saved s : new YamlStorage(new File(plugin.getDataFolder(), "data"), id -> rankIndex(plugin, id)).all()) {
            storage.write(s);
            if (online.containsKey(s.uuid())) online.put(s.uuid(), PlayerData.from(s, first, plugin.getRanks().get(s.rank()) != null));
            n++;
        }
        return n;
    }

    /** Loads data for players already online (after /reload). */
    public void loadOnline() {
        for (Player p : Bukkit.getOnlinePlayers()) join(p);
    }

    public void close() {
        saveAll(true);
        storage.close();
    }
}
