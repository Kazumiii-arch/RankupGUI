package com.kazumiii.rankupgui.util;

import com.kazumiii.rankupgui.RankupGUI;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Level;

/**
 * Player-facing text from messages.yml, so servers can translate Rankup GUI.
 * Missing keys are filled in from the built-in English file (and added to the server's file).
 */
public final class Lang {

    private static YamlConfiguration messages = new YamlConfiguration();

    private Lang() {
    }

    public static void load(RankupGUI plugin) {
        File file = new File(plugin.getDataFolder(), "messages.yml");
        if (!file.exists()) plugin.saveResource("messages.yml", false);
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        try (InputStream in = plugin.getResource("messages.yml")) {
            if (in != null) {
                YamlConfiguration defaults = YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
                boolean added = false;
                for (String key : defaults.getKeys(true)) {
                    if (defaults.isConfigurationSection(key) || yml.contains(key)) continue;
                    yml.set(key, defaults.get(key));
                    added = true;
                }
                if (added) yml.save(file);
            }
        } catch (IOException e) {
            plugin.getLogger().log(Level.WARNING, "Couldn't update messages.yml", e);
        }
        messages = yml;
    }

    /** A message with placeholders replaced: get("pull.not-enough", "%price%", 160, "%have%", 20). */
    public static String get(String key, Object... replacements) {
        String text = messages.getString(key);
        if (text == null) text = key;
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            text = text.replace(String.valueOf(replacements[i]), String.valueOf(replacements[i + 1]));
        }
        return Text.color(text);
    }

    /** A list of lines (lore) with placeholders replaced. */
    public static java.util.List<String> lines(String key, Object... replacements) {
        java.util.List<String> out = new java.util.ArrayList<>();
        for (String line : messages.getStringList(key)) {
            for (int i = 0; i + 1 < replacements.length; i += 2) line = line.replace(String.valueOf(replacements[i]), String.valueOf(replacements[i + 1]));
            out.add(Text.color(line));
        }
        return out;
    }

    /** The raw (uncolored) text, for templates that are filled in later. */
    public static String raw(String key) {
        String text = messages.getString(key);
        return text == null ? key : text;
    }

    /** Sends a message with the plugin prefix. Empty messages are not sent (lets owners turn one off). */
    public static void send(CommandSender to, String key, Object... replacements) {
        String text = get(key, replacements);
        if (text.isEmpty()) return;
        to.sendMessage(Text.prefix() + text);
    }
}
