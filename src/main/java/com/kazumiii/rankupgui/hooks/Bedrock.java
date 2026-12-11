package com.kazumiii.rankupgui.hooks;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.menu.Menu;
import com.kazumiii.rankupgui.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Shows menus to Bedrock players as native forms when Floodgate is installed.
 * Nothing here touches Floodgate's classes directly, so the plugin loads fine without it.
 */
public final class Bedrock {

    private Bedrock() { }

    private static Boolean present;
    /** The newest menu waiting to be sent per player (a click can redraw and open menus in the same tick). */
    private static final Map<UUID, Menu> PENDING = new ConcurrentHashMap<>();

    private static boolean floodgate() {
        if (present == null) {
            present = Bukkit.getPluginManager().getPlugin("floodgate") != null;
            if (present) {
                try {
                    Class.forName("org.geysermc.floodgate.api.FloodgateApi");
                    Class.forName("org.geysermc.cumulus.form.SimpleForm");
                } catch (ClassNotFoundException e) {
                    RankupGUI.getInstance().getLogger().warning("Floodgate is too old for Bedrock menus; Bedrock players get chest menus.");
                    present = false;
                }
            }
        }
        return present;
    }

    /** True if this player should get forms instead of chest menus. */
    public static boolean forms(Player p) {
        if (!RankupGUI.getInstance().getConfig().getBoolean("bedrock.forms", true) || !floodgate()) return false;
        try {
            return FloodgateForms.isBedrock(p);
        } catch (Throwable t) {
            return false;
        }
    }

    /** Sends the menu as a form a tick later, keeping only the newest one if several are asked for. */
    public static void show(Player p, Menu menu) {
        boolean first = PENDING.put(p.getUniqueId(), menu) == null;
        if (!first) return;
        Tasks.entityLater(p, () -> {
            Menu m = PENDING.remove(p.getUniqueId());
            if (m == null || !p.isOnline() || !m.isOpenFor(p)) return;
            try {
                FloodgateForms.send(p, m);
            } catch (Throwable t) {
                RankupGUI.getInstance().getLogger().warning("Couldn't send a Bedrock form: " + t);
            }
        }, 2);
    }

    public static void forget(UUID id) {
        PENDING.remove(id);
    }
}
