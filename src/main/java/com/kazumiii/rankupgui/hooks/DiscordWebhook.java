package com.kazumiii.rankupgui.hooks;

import com.kazumiii.rankupgui.RankupGUI;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

/** Posts rank ups and prestiges to a Discord channel (announce.discord-webhook in config.yml). */
public final class DiscordWebhook {

    private DiscordWebhook() { }

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    public static void post(Player p, String message, int color) {
        String url = RankupGUI.getInstance().getConfig().getString("announce.discord-webhook", "").trim();
        if (url.isEmpty() || message == null) return;
        if (!url.matches("^https://(canary\\.|ptb\\.)?(discord|discordapp)\\.com/api/webhooks/\\d+/[A-Za-z0-9_-]+$")) {
            RankupGUI.getInstance().getLogger().warning("announce.discord-webhook doesn't look like a Discord webhook link.");
            return;
        }
        String text = ChatColor.stripColor(message).replaceAll("&#[0-9a-fA-F]{6}|&[0-9a-fk-orA-FK-OR]", "").trim();
        if (text.isEmpty()) return;
        String json = "{\"username\":\"Ranks\",\"allowed_mentions\":{\"parse\":[]},\"embeds\":[{\"description\":" + quote(text)
                + ",\"color\":" + color + ",\"thumbnail\":{\"url\":\"https://mc-heads.net/avatar/" + p.getUniqueId() + "/64\"}}]}";
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(8))
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json)).build();
        HTTP.sendAsync(req, HttpResponse.BodyHandlers.discarding()).whenComplete((r, err) -> {
            if (err != null) RankupGUI.getInstance().getLogger().warning("Couldn't post to Discord: " + err.getMessage());
            else if (r.statusCode() >= 300) RankupGUI.getInstance().getLogger().warning("Discord refused the rank announcement (" + r.statusCode() + ").");
        });
    }

    private static String quote(String s) {
        StringBuilder b = new StringBuilder("\"");
        for (char c : s.toCharArray()) {
            switch (c) {
                case '"' -> b.append("\\\"");
                case '\\' -> b.append("\\\\");
                case '\n' -> b.append("\\n");
                case '\r' -> { }
                case '\t' -> b.append(' ');
                default -> { if (c < 0x20) b.append(' '); else b.append(c); }
            }
        }
        return b.append('"').toString();
    }
}
