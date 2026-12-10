package com.kazumiii.rankupgui.data;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

/**
 * Player files in plugins/RankupGUI/data/&lt;uuid&gt;.yml. Online players are kept in memory and saved
 * every few minutes and when they leave; offline players (admin commands) are read on demand.
 */
public final class DataStore {

    private final RankupGUI plugin;
    private final File folder;
    private final Map<UUID, PlayerData> online = new ConcurrentHashMap<>();
    private final Object fileLock = new Object();

    public DataStore(RankupGUI plugin) {
        this.plugin = plugin;
        this.folder = new File(plugin.getDataFolder(), "data");
        if (!folder.exists() && !folder.mkdirs()) plugin.getLogger().warning("Couldn't create the data folder.");
    }

    /** The data of an online player (loaded on join). Never null for online players. */
    public PlayerData get(Player player) {
        return online.computeIfAbsent(player.getUniqueId(), id -> read(id, player.getName()));
    }

    public PlayerData getIfLoaded(UUID uuid) {
        return online.get(uuid);
    }

    /** Any player, online or not. Runs the file read off the main thread. */
    public CompletableFuture<PlayerData> load(OfflinePlayer player) {
        PlayerData cached = online.get(player.getUniqueId());
        if (cached != null) return CompletableFuture.completedFuture(cached);
        CompletableFuture<PlayerData> f = new CompletableFuture<>();
        Tasks.async(() -> f.complete(read(player.getUniqueId(), player.getName())));
        return f;
    }

    public void join(Player player) {
        Tasks.async(() -> {
            PlayerData d = read(player.getUniqueId(), player.getName());
            d.name(player.getName());
            PlayerData was = online.putIfAbsent(player.getUniqueId(), d);
            if (was == null && d.fresh()) {
                d.fresh(false);
                write(d);
                Tasks.global(() -> plugin.getService().firstJoin(player));
            }
        });
    }

    public void quit(Player player) {
        PlayerData d = online.remove(player.getUniqueId());
        if (d != null && d.dirty()) Tasks.async(() -> write(d));
    }

    /** Saves a player now (async). Used after rank changes so nothing is lost on a crash. */
    public void save(PlayerData d) {
        Tasks.async(() -> write(d));
    }

    public void saveAll(boolean sync) {
        List<PlayerData> all = new ArrayList<>(online.values());
        Runnable r = () -> all.stream().filter(PlayerData::dirty).forEach(this::write);
        if (sync) r.run(); else Tasks.async(r);
    }

    private PlayerData read(UUID uuid, String name) {
        File file = new File(folder, uuid + ".yml");
        String first = plugin.getRanks().first() == null ? "" : plugin.getRanks().first().id();
        PlayerData d = new PlayerData(uuid, name, first);
        if (!file.exists()) {
            d.markDirty();
            d.fresh(true);
            return d;
        }
        synchronized (fileLock) {
            YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
            String rank = y.getString("rank", first);
            d = new PlayerData(uuid, y.getString("name", name), plugin.getRanks().get(rank) != null ? rank : first);
            d.loaded(y.getInt("prestige", 0), y.getLong("rank-since", System.currentTimeMillis()), y.getLong("prestige-points", 0));
            ConfigurationSection bought = y.getConfigurationSection("purchases");
            if (bought != null) for (String k : bought.getKeys(false)) d.purchases().put(k, bought.getInt(k));
            d.donor().addAll(y.getStringList("donor"));
            ConfigurationSection q = y.getConfigurationSection("quests");
            if (q != null) for (String k : q.getKeys(false)) {
                try {
                    d.quests().put(Integer.parseInt(k), q.getLong(k));
                } catch (NumberFormatException ignored) {
                }
            }
            if (!rank.equals(d.rank())) d.markDirty();
        }
        return d;
    }

    private void write(PlayerData d) {
        YamlConfiguration y = new YamlConfiguration();
        y.set("name", d.name());
        y.set("rank", d.rank());
        y.set("rank-since", d.rankSince());
        y.set("prestige", d.prestige());
        y.set("prestige-points", d.points());
        d.purchases().forEach((k, v) -> y.set("purchases." + k, v));
        synchronized (d.donor()) {
            y.set("donor", new ArrayList<>(d.donor()));
        }
        d.quests().forEach((k, v) -> y.set("quests." + k, v));
        d.clean();
        synchronized (fileLock) {
            try {
                y.save(new File(folder, d.uuid() + ".yml"));
            } catch (IOException e) {
                d.markDirty();
                plugin.getLogger().log(Level.WARNING, "Couldn't save " + d.name(), e);
            }
        }
    }

    /** Online players' data (for leaderboards of who is online, broadcasts). */
    public Iterable<PlayerData> onlineData() {
        return online.values();
    }

    /** Loads data for players already online (after /reload). */
    public void loadOnline() {
        for (Player p : Bukkit.getOnlinePlayers()) join(p);
    }
}
