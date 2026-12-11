package com.kazumiii.rankupgui;

import com.kazumiii.rankupgui.rank.RankService;
import com.kazumiii.rankupgui.util.Lang;
import com.kazumiii.rankupgui.util.Tasks;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/** Loads and saves player data, tells admins about updates, and keeps rank-up fireworks harmless. */
public final class PlayerListener implements Listener {

    private final RankupGUI plugin;

    public PlayerListener(RankupGUI plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        plugin.getData().join(p);
        String update = plugin.getStats() == null ? null : plugin.getStats().update();
        if (update != null && p.hasPermission("rankupgui.admin")) {
            Tasks.entityLater(p, () -> {
                if (p.isOnline()) Lang.send(p, "update.available", "%current%", plugin.getDescription().getVersion(), "%latest%", update);
            }, 80L);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent e) {
        plugin.getData().quit(e.getPlayer());
        plugin.getQuests().forget(e.getPlayer().getUniqueId());
        plugin.getService().forgetReady(e.getPlayer().getUniqueId());
        com.kazumiii.rankupgui.hooks.Bedrock.forget(e.getPlayer().getUniqueId());
        com.kazumiii.rankupgui.menu.Actions.forget(e.getPlayer());
    }

    @EventHandler(ignoreCancelled = true)
    public void onFirework(EntityDamageByEntityEvent e) {
        if (e.getDamager() instanceof Firework fw && fw.hasMetadata(RankService.FIREWORK_TAG)) e.setCancelled(true);
    }
}
