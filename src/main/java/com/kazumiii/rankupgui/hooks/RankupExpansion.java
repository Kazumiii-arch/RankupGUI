package com.kazumiii.rankupgui.hooks;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.menu.Placeholders;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

/** %rankupgui_rank%, %rankupgui_next_rank%, %rankupgui_progress% ... for other plugins (chat, scoreboards, tab). */
public final class RankupExpansion extends PlaceholderExpansion {

    private final RankupGUI plugin;

    public RankupExpansion(RankupGUI plugin) {
        this.plugin = plugin;
    }

    @Override public String getIdentifier() { return "rankupgui"; }
    @Override public String getAuthor() { return "Kazumiii"; }
    @Override public String getVersion() { return plugin.getDescription().getVersion(); }
    @Override public boolean persist() { return true; }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        Player p = player == null ? null : player.getPlayer();
        if (p == null) return "";
        String v = Placeholders.value(p, params);
        return v == null ? null : v;
    }
}
