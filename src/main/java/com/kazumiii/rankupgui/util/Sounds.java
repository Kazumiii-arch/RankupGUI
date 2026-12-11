package com.kazumiii.rankupgui.util;

import com.kazumiii.rankupgui.RankupGUI;
import org.bukkit.Bukkit;
import org.bukkit.Sound;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Plays the sounds set in the "sounds" section of config.yml.
 * A sound is "NAME volume pitch", for example "ENTITY_VILLAGER_NO 0.8 1". Several sounds are joined with ";",
 * and "@ticks" at the end of one plays it a little later, so short tunes are possible:
 * "BLOCK_NOTE_BLOCK_BELL 1 1; BLOCK_NOTE_BLOCK_BELL 1 1.26 @3".
 * Resource-pack sounds work too, written with dots: "custom.rankup 1 1". An empty value turns a sound off.
 */
public final class Sounds {

    private Sounds() { }

    /** Used when a key is missing from an older config.yml. */
    private static final Map<String, String> DEFAULTS = Map.ofEntries(
            Map.entry("menu-open", "ITEM_BOOK_PAGE_TURN 0.7 1.1"),
            Map.entry("click", "UI_BUTTON_CLICK 0.4 1.6"),
            Map.entry("deny", "ENTITY_VILLAGER_NO 0.8 1"),
            Map.entry("rankup", "ENTITY_PLAYER_LEVELUP 0.8 1.2; BLOCK_NOTE_BLOCK_CHIME 0.7 1.2 @3; BLOCK_NOTE_BLOCK_CHIME 0.7 1.6 @6"),
            Map.entry("last-rank", "UI_TOAST_CHALLENGE_COMPLETE 0.7 1"),
            Map.entry("prestige", "UI_TOAST_CHALLENGE_COMPLETE 0.8 1; ENTITY_FIREWORK_ROCKET_TWINKLE 0.6 1 @12"),
            Map.entry("prestige-everyone", "ENTITY_FIREWORK_ROCKET_LARGE_BLAST_FAR 0.5 1"),
            Map.entry("purchase", "BLOCK_AMETHYST_BLOCK_CHIME 1 1.2; ENTITY_PLAYER_LEVELUP 0.5 1.8 @2"),
            Map.entry("quest-done", "BLOCK_NOTE_BLOCK_PLING 0.8 1.6"),
            Map.entry("ready", "BLOCK_NOTE_BLOCK_BELL 0.8 1; BLOCK_NOTE_BLOCK_BELL 0.8 1.26 @3; BLOCK_NOTE_BLOCK_BELL 0.8 1.5 @6"),
            Map.entry("toggle", "BLOCK_LEVER_CLICK 0.6 1.4"));

    /** Keys that the older on/off switches still control. */
    private static final Set<String> CELEBRATION = Set.of("rankup", "last-rank", "prestige", "prestige-everyone");

    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    public static void play(Player p, String key) {
        if (p == null || !p.isOnline()) return;
        FileConfiguration c = RankupGUI.getInstance().getConfig();
        if (!c.getBoolean("sounds.enabled", true)) return;
        if (CELEBRATION.contains(key) && !c.getBoolean("effects.sound", true)) return;
        if (key.equals("click") && !c.getBoolean("menus.click-sound", true)) return;
        String spec = c.isSet("sounds." + key) ? c.getString("sounds." + key, "") : DEFAULTS.getOrDefault(key, "");
        if (spec == null || spec.isBlank()) return;
        for (String part : spec.split(";")) {
            String s = part.trim();
            if (s.isEmpty()) continue;
            long delay = 0;
            int at = s.indexOf('@');
            if (at >= 0) {
                try { delay = Math.max(0, Long.parseLong(s.substring(at + 1).trim())); } catch (NumberFormatException ignored) { }
                s = s.substring(0, at).trim();
            }
            String[] bits = s.split("\\s+");
            float vol = bits.length > 1 ? num(bits[1], 1f) : 1f;
            float pitch = bits.length > 2 ? num(bits[2], 1f) : 1f;
            String name = bits[0];
            if (delay == 0) Tasks.onEntity(p, () -> one(p, name, vol, pitch, key));
            else Tasks.entityLater(p, () -> one(p, name, vol, pitch, key), delay);
        }
    }

    /** Plays a sound to every online player (used for prestige announcements). */
    public static void everyone(String key) {
        for (Player p : Bukkit.getOnlinePlayers()) play(p, key);
    }

    private static void one(Player p, String name, float vol, float pitch, String key) {
        if (!p.isOnline()) return;
        try {
            if (name.contains(".") || name.contains(":")) {
                p.playSound(p.getLocation(), name.toLowerCase(Locale.ROOT), vol, pitch);
            } else {
                p.playSound(p.getLocation(), Sound.valueOf(name.toUpperCase(Locale.ROOT)), vol, pitch);
            }
        } catch (IllegalArgumentException e) {
            if (WARNED.add(name)) RankupGUI.getInstance().getLogger().warning("Unknown sound \"" + name + "\" in sounds." + key + " (config.yml)");
        }
    }

    private static float num(String s, float def) {
        try { return Float.parseFloat(s); } catch (NumberFormatException e) { return def; }
    }
}
