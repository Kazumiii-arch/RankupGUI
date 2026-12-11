package com.kazumiii.rankupgui.editor;

import com.kazumiii.rankupgui.util.Sounds;
import com.kazumiii.rankupgui.util.Tasks;
import com.kazumiii.rankupgui.util.Text;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/** Asks an editor a question in chat; their next chat message is the answer (not shown to others). */
public final class ChatPrompt implements Listener {

    private record Ask(Consumer<String> answer, Runnable cancelled, long until) { }

    private static final Map<UUID, Ask> WAITING = new ConcurrentHashMap<>();

    /** Closes the menu and asks. "cancel" (or 2 minutes without an answer) runs {@code cancelled}. */
    public static void ask(Player p, String question, Consumer<String> answer, Runnable cancelled) {
        p.closeInventory();
        WAITING.put(p.getUniqueId(), new Ask(answer, cancelled, System.currentTimeMillis() + 120_000));
        p.sendMessage("");
        Text.send(p, question);
        p.sendMessage(Text.color("&#8a8f98  Type it in chat, or type &#ff6b6bcancel&#8a8f98 to go back."));
        Sounds.play(p, "click");
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    @SuppressWarnings("deprecation")
    public void onChat(AsyncPlayerChatEvent e) {
        Ask a = WAITING.remove(e.getPlayer().getUniqueId());
        if (a == null) return;
        e.setCancelled(true);
        Player p = e.getPlayer();
        String msg = e.getMessage().trim();
        if (System.currentTimeMillis() > a.until() || msg.equalsIgnoreCase("cancel")) {
            Tasks.entity(p, a.cancelled());
            return;
        }
        Tasks.entity(p, () -> a.answer().accept(msg));
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        WAITING.remove(e.getPlayer().getUniqueId());
    }
}
