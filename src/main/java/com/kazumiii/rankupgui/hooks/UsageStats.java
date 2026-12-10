package com.kazumiii.rankupgui.hooks;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.util.Tasks;
import org.bukkit.Bukkit;

import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.UUID;

/**
 * Anonymous usage stats (stats: true in config.yml) and the update notice (update-notify).
 * Sent every 2 hours: a random server ID, plugin version, server type and version and the player count.
 * Nothing about players, IPs or the server name.
 */
public final class UsageStats {

    private static final String URL = "https://kiqjlxhdnoxwsxzcdihm.supabase.co/functions/v1/license";

    private final RankupGUI plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private volatile String latest;

    public UsageStats(RankupGUI plugin) {
        this.plugin = plugin;
    }

    public void start() {
        if (!plugin.getConfig().getBoolean("stats", true) && !plugin.getConfig().getBoolean("update-notify", true)) return;
        Tasks.asyncTimer(this::ping, 20L * 60, 20L * 60 * 60 * 2);
    }

    private String serverId() {
        File f = new File(plugin.getDataFolder(), ".server-id");
        try {
            if (f.exists()) return Files.readString(f.toPath(), StandardCharsets.UTF_8).trim();
            String id = UUID.randomUUID().toString();
            Files.writeString(f.toPath(), id, StandardCharsets.UTF_8);
            return id;
        } catch (Exception e) {
            return "unknown";
        }
    }

    private void ping() {
        try {
            JsonObject body = new JsonObject();
            body.addProperty("ping", true);
            body.addProperty("product", "rankupgui");
            body.addProperty("version", plugin.getDescription().getVersion());
            if (plugin.getConfig().getBoolean("stats", true)) {
                body.addProperty("server_id", serverId());
                body.addProperty("platform", Bukkit.getName() + " " + Bukkit.getBukkitVersion().split("-")[0]);
                body.addProperty("players", Bukkit.getOnlinePlayers().size());
            }
            HttpRequest req = HttpRequest.newBuilder(URI.create(URL)).timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString())).build();
            HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
            if (res.statusCode() != 200) return;
            JsonObject json = JsonParser.parseString(res.body()).getAsJsonObject();
            if (json.has("latest") && !json.get("latest").isJsonNull()) {
                String v = json.get("latest").getAsString();
                boolean first = latest == null || !latest.equals(v);
                latest = v;
                if (first && update() != null) {
                    plugin.getLogger().warning("A new version of Rankup GUI is out: " + v + " (you have "
                            + plugin.getDescription().getVersion() + "). Get it at https://www.voltzstudio.online");
                }
            }
        } catch (Exception ignored) {
            // offline or blocked: try again later
        }
    }

    /** The newer version available, or null. */
    public String update() {
        String l = latest;
        if (l == null || !plugin.getConfig().getBoolean("update-notify", true)) return null;
        return newer(l, plugin.getDescription().getVersion()) ? l : null;
    }

    static boolean newer(String a, String b) {
        String[] x = a.replaceAll("[^0-9.]", "").split("\\."), y = b.replaceAll("[^0-9.]", "").split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length && !x[i].isEmpty() ? Integer.parseInt(x[i]) : 0;
            int q = i < y.length && !y[i].isEmpty() ? Integer.parseInt(y[i]) : 0;
            if (p != q) return p > q;
        }
        return false;
    }
}
