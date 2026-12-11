package com.kazumiii.rankupgui;

import com.kazumiii.rankupgui.command.Commands;
import com.kazumiii.rankupgui.data.DataStore;
import com.kazumiii.rankupgui.hooks.EconomyHook;
import com.kazumiii.rankupgui.hooks.UsageStats;
import com.kazumiii.rankupgui.menu.Menu;
import com.kazumiii.rankupgui.menu.MenuListener;
import com.kazumiii.rankupgui.menu.MenuManager;
import com.kazumiii.rankupgui.quest.QuestListener;
import com.kazumiii.rankupgui.rank.RankManager;
import com.kazumiii.rankupgui.rank.RankService;
import com.kazumiii.rankupgui.util.Lang;
import com.kazumiii.rankupgui.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Rankup GUI by Voltz Studio: rank up with requirements and quests, donor ranks, prestige,
 * LuckPerms groups and fully custom menus.
 */
public final class RankupGUI extends JavaPlugin {

    private static RankupGUI instance;

    private RankManager ranks;
    private RankService service;
    private DataStore data;
    private MenuManager menus;
    private QuestListener quests;
    private UsageStats stats;
    private EconomyHook economy;
    private boolean papi;
    private Tasks.Handle autosave;
    private com.kazumiii.rankupgui.top.Leaderboards leaderboards;

    public static RankupGUI getInstance() {
        return instance;
    }

    @Override
    public void onEnable() {
        instance = this;
        saveDefaultConfig();
        getConfig().options().copyDefaults(true);
        saveConfig();
        Lang.load(this);

        ranks = new RankManager(this);
        ranks.load();
        service = new RankService(this);
        data = new DataStore(this);
        menus = new MenuManager(this);
        menus.load();
        quests = new QuestListener(this);

        if (Bukkit.getPluginManager().getPlugin("Vault") != null) {
            try {
                economy = new EconomyHook();
            } catch (Throwable t) {
                economy = null;
            }
        }
        papi = Bukkit.getPluginManager().getPlugin("PlaceholderAPI") != null;
        if (papi) {
            try {
                new com.kazumiii.rankupgui.hooks.RankupExpansion(this).register();
            } catch (Throwable t) {
                getLogger().warning("Couldn't register PlaceholderAPI placeholders: " + t.getMessage());
            }
        }

        Commands commands = new Commands(this);
        for (String name : new String[]{"rankup", "ranks", "prestige", "rankupgui"}) {
            PluginCommand c = getCommand(name);
            if (c != null) {
                c.setExecutor(commands);
                c.setTabCompleter(commands);
            }
        }
        Bukkit.getPluginManager().registerEvents(new MenuListener(), this);
        Bukkit.getPluginManager().registerEvents(new PlayerListener(this), this);
        Bukkit.getPluginManager().registerEvents(new com.kazumiii.rankupgui.editor.ChatPrompt(), this);
        Bukkit.getPluginManager().registerEvents(quests, this);

        data.loadOnline();
        int minutes = Math.max(1, getConfig().getInt("autosave-minutes", 5));
        autosave = Tasks.asyncTimer(() -> data.saveAll(false), 20L * 60 * minutes, 20L * 60 * minutes);
        leaderboards = new com.kazumiii.rankupgui.top.Leaderboards(this);
        leaderboards.start();
        service.startAuto();
        service.startReadyCheck();
        stats = new UsageStats(this);
        stats.start();
        Tasks.globalLater(service::setupGroups, 100L); // after LuckPerms has loaded

        getLogger().info("Rankup GUI " + getDescription().getVersion() + " is ready."
                + (economy == null ? " Vault not found: money requirements are skipped." : "")
                + (papi ? "" : " PlaceholderAPI not found: its placeholders are off."));
    }

    @Override
    public void onDisable() {
        Menu.closeAll();
        if (autosave != null) autosave.cancel();
        if (leaderboards != null) leaderboards.stop();
        if (menus != null) menus.unregisterAll();
        if (data != null) data.close();
    }

    /** /rgui reload: config, messages, ranks and menus. Player progress is kept. */
    public void reload() {
        Menu.closeAll();
        reloadConfig();
        Lang.load(this);
        ranks.load();
        menus.load();
        service.setupGroups();
        service.startAuto();
        service.startReadyCheck();
        leaderboards.start();
    }

    public RankManager getRanks() { return ranks; }
    public RankService getService() { return service; }
    public DataStore getData() { return data; }
    public MenuManager getMenus() { return menus; }
    public com.kazumiii.rankupgui.top.Leaderboards getLeaderboards() { return leaderboards; }
    public QuestListener getQuests() { return quests; }
    public UsageStats getStats() { return stats; }
    public boolean hasPlaceholderApi() { return papi; }

    /** The Vault economy, or null if Vault or an economy plugin is missing. */
    public EconomyHook economy() {
        return economy != null && economy.isReady() ? economy : null;
    }
}
