package com.kazumiii.rankupgui.menu;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.util.Lang;
import com.kazumiii.rankupgui.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandMap;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Loads every menu in plugins/RankupGUI/menus/ and registers each menu's own command
 * (e.g. "command: [shop]" opens that menu with /shop).
 */
public final class MenuManager {

    /** The built-in menus copied on first start. */
    public static final String[] DEFAULTS = {"ranks", "rankup-confirm", "prestige", "donor", "profile", "prestige-shop"};

    private final RankupGUI plugin;
    private final Map<String, MenuDef> menus = new LinkedHashMap<>();
    private final Map<UUID, String> previous = new HashMap<>();
    private final List<Command> registered = new ArrayList<>();

    public MenuManager(RankupGUI plugin) {
        this.plugin = plugin;
    }

    public void load() {
        File folder = new File(plugin.getDataFolder(), "menus");
        folder.mkdirs();
        // Each default menu is written once; one a server owner deleted stays deleted
        File installed = new File(plugin.getDataFolder(), "menus-installed.yml");
        org.bukkit.configuration.file.YamlConfiguration done = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(installed);
        java.util.List<String> list = new java.util.ArrayList<>(done.getStringList("installed"));
        for (String id : DEFAULTS) {
            if (list.contains(id)) continue;
            if (!new File(folder, id + ".yml").exists()) plugin.saveResource("menus/" + id + ".yml", false);
            list.add(id);
        }
        done.set("installed", list);
        try {
            done.save(installed);
        } catch (java.io.IOException e) {
            plugin.getLogger().warning("Couldn't save menus-installed.yml");
        }
        menus.clear();
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".yml"));
        if (files != null) for (File f : files) {
            try {
                MenuDef def = MenuDef.read(plugin, f);
                menus.put(def.id, def);
            } catch (Exception e) {
                plugin.getLogger().warning("Couldn't read menus/" + f.getName() + ": " + e.getMessage());
            }
        }
        registerCommands();
        plugin.getLogger().info("Loaded " + menus.size() + " menus.");
    }

    public boolean exists(String id) {
        return menus.containsKey(id.toLowerCase(Locale.ROOT));
    }

    public java.util.Set<String> ids() {
        return menus.keySet();
    }

    /** Opens a menu (next tick, so it's safe from inside a click). {@code from} is remembered for [back]. */
    public void open(Player p, String id, String from) {
        MenuDef def = menus.get(id.toLowerCase(Locale.ROOT).trim());
        if (def == null) {
            Lang.send(p, "menu.unknown", "%menu%", id);
            return;
        }
        if (!def.permission.isBlank() && !p.hasPermission(def.permission)) {
            Lang.send(p, "no-permission");
            return;
        }
        if (from != null) previous.put(p.getUniqueId(), from);
        else previous.remove(p.getUniqueId());
        Tasks.entity(p, () -> {
            new ConfigMenu(p, def).open();
            if (!def.openActions.isEmpty()) Actions.run(p, null, def.openActions, null);
        });
    }

    public void back(Player p) {
        String prev = previous.remove(p.getUniqueId());
        if (prev != null) open(p, prev, null);
        else Tasks.entity(p, p::closeInventory);
    }

    // ------------------------------------------------------------------ menu commands

    private void registerCommands() {
        CommandMap map = commandMap();
        if (map == null) return;
        Map<String, Command> known = knownCommands(map);
        for (Command c : registered) {
            c.unregister(map);
            if (known != null) known.values().removeIf(v -> v == c);
        }
        registered.clear();
        for (MenuDef def : menus.values()) for (String name : def.commands) {
            String label = name.trim().toLowerCase(Locale.ROOT).replaceFirst("^/", "");
            if (label.isEmpty()) continue;
            Command cmd = new Command(label) {
                @Override
                public boolean execute(CommandSender sender, String alias, String[] args) {
                    if (!(sender instanceof Player p)) {
                        sender.sendMessage("Only players can open menus.");
                        return true;
                    }
                    open(p, def.id, null);
                    return true;
                }
            };
            cmd.setDescription("Opens the " + def.id + " menu.");
            if (!def.permission.isBlank()) cmd.setPermission(def.permission);
            map.register("rankupgui", cmd);
            registered.add(cmd);
        }
        try {
            Bukkit.getServer().getClass().getMethod("syncCommands").invoke(Bukkit.getServer()); // so new commands show in tab-complete
        } catch (Exception ignored) {
        }
    }

    private static CommandMap commandMap() {
        try {
            return Bukkit.getCommandMap();
        } catch (Throwable t) {
            try {
                java.lang.reflect.Field f = Bukkit.getServer().getClass().getDeclaredField("commandMap");
                f.setAccessible(true);
                return (CommandMap) f.get(Bukkit.getServer());
            } catch (Exception e) {
                return null;
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Command> knownCommands(CommandMap map) {
        try {
            return map.getKnownCommands();
        } catch (Throwable t) {
            return null;
        }
    }

    public void unregisterAll() {
        CommandMap map = commandMap();
        if (map == null) return;
        Map<String, Command> known = knownCommands(map);
        for (Command c : registered) {
            c.unregister(map);
            if (known != null) known.values().removeIf(v -> v == c);
        }
        registered.clear();
    }
}
