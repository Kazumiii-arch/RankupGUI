package com.kazumiii.rankupgui.command;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.data.PlayerData;
import com.kazumiii.rankupgui.menu.Menu;
import com.kazumiii.rankupgui.rank.Rank;
import com.kazumiii.rankupgui.rank.RankService;
import com.kazumiii.rankupgui.util.Lang;
import com.kazumiii.rankupgui.util.Tasks;
import com.kazumiii.rankupgui.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.stream.Collectors;

/** /rankup, /ranks, /prestige and /rankupgui. */
public final class Commands implements TabExecutor {

    private final RankupGUI plugin;

    public Commands(RankupGUI plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (command.getName().toLowerCase(Locale.ROOT)) {
            case "rankup" -> rankup(sender, args);
            case "ranks" -> { if (player(sender) != null) plugin.getMenus().open((Player) sender, plugin.getConfig().getString("menus.ranks-menu", "ranks"), null); }
            case "prestige" -> {
                Player p = player(sender);
                if (p == null) break;
                if (plugin.getConfig().getBoolean("prestige.confirm-menu", true) && plugin.getMenus().exists("prestige")) plugin.getMenus().open(p, "prestige", null);
                else plugin.getService().prestige(p);
            }
            default -> admin(sender, args);
        }
        return true;
    }

    private Player player(CommandSender s) {
        if (s instanceof Player p) return p;
        s.sendMessage("Only players can do that.");
        return null;
    }

    private void rankup(CommandSender sender, String[] args) {
        Player p = player(sender);
        if (p == null) return;
        if (args.length > 0 && args[0].equalsIgnoreCase("auto")) {
            if (!p.hasPermission("rankupgui.rankup.auto") || !plugin.getConfig().getBoolean("auto-rankup.enabled", true)) {
                Lang.send(p, "no-permission");
                return;
            }
            plugin.getService().toggleAuto(p);
            Menu.refreshOpen(p);
            return;
        }
        if (args.length > 0 && args[0].equalsIgnoreCase("max")) {
            if (!p.hasPermission("rankupgui.rankup.max")) { Lang.send(p, "no-permission"); return; }
            plugin.getService().rankupMax(p);
            Menu.refreshOpen(p);
            return;
        }
        PlayerData d = plugin.getData().get(p);
        if (plugin.getService().next(d) != null && plugin.getConfig().getBoolean("rankup.confirm-menu", true) && plugin.getMenus().exists("rankup-confirm")) {
            plugin.getMenus().open(p, "rankup-confirm", null);
        } else plugin.getService().rankup(p, false);
    }

    // ------------------------------------------------------------------ admin

    private void admin(CommandSender s, String[] a) {
        if (!s.hasPermission("rankupgui.admin")) { Lang.send(s, "no-permission"); return; }
        String sub = a.length == 0 ? "help" : a[0].toLowerCase(Locale.ROOT);
        RankService svc = plugin.getService();
        switch (sub) {
            case "reload" -> {
                plugin.reload();
                Lang.send(s, "admin.reloaded", "%ranks%", plugin.getRanks().path().size(), "%donors%", plugin.getRanks().donors().size(),
                        "%menus%", plugin.getMenus().ids().size());
            }
            case "info" -> withPlayer(s, a, 1, (t, d) -> {
                Rank cur = svc.current(d), next = svc.next(d);
                Lang.send(s, "admin.info", "%player%", d.name(), "%rank%", Text.color(cur.display()), "%prestige%", d.prestige(), "%points%", Text.number(d.points()),
                        "%next%", next == null ? "-" : Text.color(next.display()), "%donor%", d.donor().isEmpty() ? "-" : String.join(", ", d.donor()));
            });
            case "set" -> {
                if (a.length < 3) { Lang.send(s, "admin.usage", "%usage%", "/rgui set <player> <rank>"); return; }
                Rank r = plugin.getRanks().get(a[2]);
                if (r == null || r.donor()) { Lang.send(s, "admin.unknown-rank", "%rank%", a[2]); return; }
                withPlayer(s, a, 1, (t, d) -> {
                    svc.setRank(t, d, r, a.length > 3 && a[3].equalsIgnoreCase("-commands"));
                    Lang.send(s, "admin.set", "%player%", d.name(), "%rank%", Text.color(r.display()));
                    if (t.getPlayer() != null) Menu.refreshOpen(t.getPlayer());
                });
            }
            case "reset" -> withPlayer(s, a, 1, (t, d) -> {
                svc.setRank(t, d, plugin.getRanks().first(), false);
                d.prestige(0);
                plugin.getData().save(d);
                Lang.send(s, "admin.reset", "%player%", d.name());
            });
            case "prestige" -> {
                if (a.length < 3) { Lang.send(s, "admin.usage", "%usage%", "/rgui prestige <player> <number>"); return; }
                int n;
                try { n = Integer.parseInt(a[2]); } catch (NumberFormatException e) { Lang.send(s, "admin.usage", "%usage%", "/rgui prestige <player> <number>"); return; }
                final int level = n;
                withPlayer(s, a, 1, (t, d) -> {
                    d.prestige(level);
                    plugin.getData().save(d);
                    Lang.send(s, "admin.prestige", "%player%", d.name(), "%prestige%", level);
                });
            }
            case "donor" -> {
                if (a.length < 4 || !(a[1].equalsIgnoreCase("give") || a[1].equalsIgnoreCase("take"))) {
                    Lang.send(s, "admin.usage", "%usage%", "/rgui donor <give|take> <player> <rank>");
                    return;
                }
                Rank r = plugin.getRanks().get(a[3]);
                if (r == null || !r.donor()) { Lang.send(s, "admin.unknown-rank", "%rank%", a[3]); return; }
                boolean give = a[1].equalsIgnoreCase("give");
                withPlayer(s, a, 2, (t, d) -> {
                    boolean changed = give ? svc.giveDonor(t, d, r) : svc.takeDonor(t, d, r);
                    Lang.send(s, changed ? (give ? "admin.donor-given" : "admin.donor-taken") : (give ? "admin.donor-already" : "admin.donor-none"),
                            "%player%", d.name(), "%rank%", Text.color(r.display()));
                });
            }
            case "open" -> {
                if (a.length < 2) { Lang.send(s, "admin.usage", "%usage%", "/rgui open <menu> [player]"); return; }
                Player target = a.length > 2 ? Bukkit.getPlayerExact(a[2]) : s instanceof Player p ? p : null;
                if (target == null) { Lang.send(s, "admin.player-offline", "%player%", a.length > 2 ? a[2] : "?"); return; }
                plugin.getMenus().open(target, a[1], null);
            }
            case "menus" -> Lang.send(s, "admin.menus", "%menus%", String.join(", ", plugin.getMenus().ids()));
            case "editor" -> {
                if (!(s instanceof org.bukkit.entity.Player ep)) { Lang.send(s, "admin.player-only"); return; }
                com.kazumiii.rankupgui.editor.RankEditor.open(ep);
            }
            case "migrate" -> {
                if (!plugin.getData().isShared()) { Lang.send(s, "admin.migrate-no-mysql"); return; }
                Lang.send(s, "admin.migrate-start");
                Tasks.async(() -> {
                    try {
                        int n = plugin.getData().migrateFromYaml();
                        Tasks.global(() -> Lang.send(s, "admin.migrate-done", "%count%", n));
                        plugin.getLeaderboards().refresh();
                    } catch (Exception e) {
                        plugin.getLogger().log(java.util.logging.Level.WARNING, "Migration failed", e);
                        Tasks.global(() -> Lang.send(s, "admin.migrate-failed", "%error%", String.valueOf(e.getMessage())));
                    }
                });
            }
            case "top" -> {
                Lang.send(s, "admin.top-refresh");
                Tasks.async(() -> plugin.getLeaderboards().refresh());
            }
            case "points" -> {
                String usage = "/rgui points <player> <give|take|set> <amount>";
                if (a.length < 4) { Lang.send(s, "admin.usage", "%usage%", usage); return; }
                String how = a[2].toLowerCase(Locale.ROOT);
                long n;
                try { n = Long.parseLong(a[3]); } catch (NumberFormatException e) { n = -1; }
                if (n < 0 || !List.of("give", "take", "set").contains(how)) { Lang.send(s, "admin.usage", "%usage%", usage); return; }
                final long amount = n;
                withPlayer(s, a, 1, (t, d) -> {
                    d.points(how.equals("set") ? amount : how.equals("give") ? d.points() + amount : d.points() - amount);
                    plugin.getData().save(d);
                    Lang.send(s, "admin.points", "%player%", d.name(), "%points%", Text.number(d.points()), "%currency%", svc.currency());
                    if (t.getPlayer() != null) Menu.refreshOpen(t.getPlayer());
                });
            }
            default -> {
                for (String line : Lang.lines("admin.help")) s.sendMessage(line);
            }
        }
    }

    /** Loads a player (online or offline) and runs the action on the main/global thread. */
    @SuppressWarnings("deprecation")
    private void withPlayer(CommandSender s, String[] a, int index, BiConsumer<OfflinePlayer, PlayerData> action) {
        if (a.length <= index) { Lang.send(s, "admin.usage", "%usage%", "/rgui " + a[0] + " <player>"); return; }
        OfflinePlayer t = Bukkit.getPlayerExact(a[index]);
        if (t == null) t = Bukkit.getOfflinePlayer(a[index]);
        if (!t.isOnline() && !t.hasPlayedBefore()) { Lang.send(s, "admin.never-played", "%player%", a[index]); return; }
        OfflinePlayer target = t;
        plugin.getData().load(target).thenAccept(d -> Tasks.global(() -> action.accept(target, d)));
    }

    @Override
    public List<String> onTabComplete(CommandSender s, Command command, String alias, String[] a) {
        String name = command.getName().toLowerCase(Locale.ROOT);
        if (name.equals("rankup")) return a.length == 1 ? filter(List.of("max", "auto"), a[0]) : List.of();
        if (!name.equals("rankupgui") || !s.hasPermission("rankupgui.admin")) return List.of();
        if (a.length == 1) return filter(List.of("help", "editor", "reload", "info", "set", "reset", "prestige", "points", "donor", "open", "menus", "top", "migrate"), a[0]);
        String sub = a[0].toLowerCase(Locale.ROOT);
        if (sub.equals("donor")) {
            if (a.length == 2) return filter(List.of("give", "take"), a[1]);
            if (a.length == 3) return filter(players(), a[2]);
            if (a.length == 4) return filter(plugin.getRanks().donors().stream().map(Rank::id).collect(Collectors.toList()), a[3]);
            return List.of();
        }
        if (sub.equals("open")) {
            if (a.length == 2) return filter(new ArrayList<>(plugin.getMenus().ids()), a[1]);
            if (a.length == 3) return filter(players(), a[2]);
            return List.of();
        }
        if (a.length == 2 && List.of("info", "set", "reset", "prestige", "points").contains(sub)) return filter(players(), a[1]);
        if (a.length == 3 && sub.equals("points")) return filter(List.of("give", "take", "set"), a[2]);
        if (a.length == 3 && sub.equals("set")) return filter(plugin.getRanks().path().stream().map(Rank::id).collect(Collectors.toList()), a[2]);
        return List.of();
    }

    private static List<String> players() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).collect(Collectors.toList());
    }

    private static List<String> filter(List<String> options, String typed) {
        String t = typed.toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.toLowerCase(Locale.ROOT).startsWith(t)).collect(Collectors.toList());
    }
}
