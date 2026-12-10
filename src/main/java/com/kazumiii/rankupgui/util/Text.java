package com.kazumiii.rankupgui.util;

import com.kazumiii.rankupgui.RankupGUI;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Small helpers for colors and messages.
 */
public final class Text {

    private static final DecimalFormat NUMBER = new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT));

    private Text() {
    }

    private static final Pattern HEX = Pattern.compile("(?:&#|<#)([0-9a-fA-F]{6})>?");
    private static final Pattern GRADIENT = Pattern.compile("<gradient:#([0-9a-fA-F]{6}):#([0-9a-fA-F]{6})>(.*?)</gradient>");
    /** Color and format codes inside a gradient's text (e.g. a colored %season%): the gradient replaces them. */
    private static final Pattern CODES = Pattern.compile("(?i)&#[0-9a-f]{6}|<#[0-9a-f]{6}>|[&§]x(?:[&§][0-9a-f]){6}|[&§][0-9a-fk-or]");
    private static final Pattern FORMATS = Pattern.compile("^((?:[&§][lmnokLMNOK])*)(.*)$", Pattern.DOTALL);

    /**
     * Translates '&amp;' codes and hex colors. Hex can be written as &amp;#RRGGBB or &lt;#RRGGBB&gt;, and a
     * gradient as &lt;gradient:#ffb347:#ffd27a&gt;Text&lt;/gradient&gt; (bold etc. right after the tag is kept on
     * every letter). Null becomes an empty string.
     */
    public static String color(String text) {
        if (text == null) return "";
        if (text.contains("<gradient:")) text = gradients(text);
        if (text.contains("&#") || text.contains("<#")) {
            Matcher matcher = HEX.matcher(text);
            StringBuffer out = new StringBuffer();
            while (matcher.find()) matcher.appendReplacement(out, Matcher.quoteReplacement(hex(matcher.group(1))));
            matcher.appendTail(out);
            text = out.toString();
        }
        return ChatColor.translateAlternateColorCodes('&', text);
    }

    private static String hex(String rrggbb) {
        StringBuilder b = new StringBuilder("§x");
        for (char c : rrggbb.toCharArray()) b.append('§').append(c);
        return b.toString();
    }

    private static String gradients(String text) {
        Matcher m = GRADIENT.matcher(text);
        StringBuffer out = new StringBuffer();
        while (m.find()) {
            int from = Integer.parseInt(m.group(1), 16), to = Integer.parseInt(m.group(2), 16);
            Matcher f = FORMATS.matcher(m.group(3));
            String formats = "", body = m.group(3);
            if (f.matches()) {
                formats = f.group(1).replace('&', '§');
                body = f.group(2);
            }
            body = CODES.matcher(body).replaceAll("");
            StringBuilder g = new StringBuilder();
            int n = body.codePointCount(0, body.length());
            int i = 0;
            for (int off = 0; off < body.length(); ) {
                int cp = body.codePointAt(off);
                double t = n <= 1 ? 0 : (double) i / (n - 1);
                int r = (int) Math.round(((from >> 16) & 255) + t * (((to >> 16) & 255) - ((from >> 16) & 255)));
                int gr = (int) Math.round(((from >> 8) & 255) + t * (((to >> 8) & 255) - ((from >> 8) & 255)));
                int bl = (int) Math.round((from & 255) + t * ((to & 255) - (from & 255)));
                if (cp != ' ') g.append(hex(String.format("%02x%02x%02x", r, gr, bl))).append(formats);
                g.appendCodePoint(cp);
                off += Character.charCount(cp);
                i++;
            }
            m.appendReplacement(out, Matcher.quoteReplacement(g.toString()));
        }
        m.appendTail(out);
        return out.toString();
    }

    public static List<String> color(List<String> lines) {
        List<String> out = new ArrayList<>(lines.size());
        for (String line : lines) out.add(color(line));
        return out;
    }

    public static String strip(String text) {
        return text == null ? "" : ChatColor.stripColor(text);
    }

    public static String prefix() {
        return prefixRaw();
    }

    private static String prefixRaw() {
        return color(RankupGUI.getInstance().getConfig().getString("prefix", "<gradient:#4a8dff:#9ec5ff>&lRanks</gradient> &#5c5f66» &#c9ccd1"));
    }


    /** Fills PlaceholderAPI placeholders for a player, if PlaceholderAPI is installed. */
    public static String papi(org.bukkit.entity.Player player, String text) {
        RankupGUI plugin = RankupGUI.getInstance();
        if (plugin == null || !plugin.hasPlaceholderApi() || text == null || text.indexOf('%') < 0) return text;
        return com.kazumiii.rankupgui.hooks.PapiHook.apply(player, text);
    }

    /** Sends a message with the plugin prefix. Supports '&' and '§' colors. */
    public static void send(CommandSender to, String message) {
        to.sendMessage(prefix() + color(message));
    }

    /** 1500 -> "1.5K", 2500000 -> "2.5M" (for lore and messages). */
    public static String shortNumber(double value) {
        double a = Math.abs(value);
        if (a >= 1e12) return number(value / 1e12) + "T";
        if (a >= 1e9) return number(value / 1e9) + "B";
        if (a >= 1e6) return number(value / 1e6) + "M";
        if (a >= 1e4) return number(value / 1e3) + "K";
        return number(value);
    }

    /** A bar like ■■■■■□□□□□ in two colors. */
    public static String bar(double fraction, int length, String done, String left, String symbol) {
        int filled = (int) Math.round(Math.max(0, Math.min(1, fraction)) * length);
        return color(done + symbol.repeat(filled) + left + symbol.repeat(length - filled));
    }

    /** Formats a number with at most two decimals (25.0 -> "25", 1.255 -> "1.26"). */
    public static String number(double value) {
        synchronized (NUMBER) {
            return NUMBER.format(value);
        }
    }
}
