package com.kazumiii.rankupgui.hooks;

import me.clip.placeholderapi.PlaceholderAPI;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

/** Fills PlaceholderAPI placeholders. Only called when PlaceholderAPI is installed. */
public final class PapiHook {

    private PapiHook() {
    }

    public static String apply(Player player, String text) {
        try {
            return PlaceholderAPI.setPlaceholders((OfflinePlayer) player, text);
        } catch (Throwable t) {
            return text;
        }
    }
}
