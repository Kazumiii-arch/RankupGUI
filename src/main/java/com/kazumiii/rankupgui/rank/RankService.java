package com.kazumiii.rankupgui.rank;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.data.PlayerData;
import com.kazumiii.rankupgui.util.Lang;
import com.kazumiii.rankupgui.util.Tasks;
import com.kazumiii.rankupgui.util.Text;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.OfflinePlayer;
import com.kazumiii.rankupgui.util.Sounds;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.metadata.FixedMetadataValue;

import java.util.ArrayList;
import java.util.List;

/** Ranking up, prestige, donor ranks, LuckPerms groups and the rank-up effects. */
public final class RankService {

    public enum Result { OK, MAX, NOT_MET, PAYMENT_FAILED, NO_PRESTIGE }

    public static final String FIREWORK_TAG = "rankupgui-firework";

    private final RankupGUI plugin;

    public RankService(RankupGUI plugin) {
        this.plugin = plugin;
    }

    private FileConfiguration cfg() { return plugin.getConfig(); }

    public Rank current(PlayerData d) { return plugin.getRanks().pathRank(d.rank()); }

    public Rank next(PlayerData d) { return plugin.getRanks().next(current(d)); }

    /** Requirements of the next rank that aren't met yet (with their index). */
    public List<Integer> missing(Player p, PlayerData d, List<Requirement> reqs) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < reqs.size(); i++) if (!reqs.get(i).met(p, d, i)) out.add(i);
        return out;
    }

    /** 0..1 across all requirements of the next rank (each counts the same). */
    public double progress(Player p, PlayerData d) {
        Rank next = next(d);
        if (next == null || next.requirements().isEmpty()) return 1;
        double sum = 0;
        for (int i = 0; i < next.requirements().size(); i++) sum += next.requirements().get(i).fraction(p, d, i);
        return sum / next.requirements().size();
    }

    // ------------------------------------------------------------------ rank up

    public Result rankup(Player p, boolean quiet) {
        PlayerData d = plugin.getData().get(p);
        Rank from = current(d);
        Rank to = plugin.getRanks().next(from);
        if (to == null) {
            if (!quiet) {
                Lang.send(p, cfg().getBoolean("prestige.enabled", true) && canPrestigeMore(d) ? "rankup.max-prestige" : "rankup.max");
                Sounds.play(p, "deny");
            }
            return Result.MAX;
        }
        List<Integer> missing = missing(p, d, to.requirements());
        if (!missing.isEmpty()) {
            if (!quiet) {
                Lang.send(p, "rankup.not-ready", "%rank%", Text.color(to.display()));
                Sounds.play(p, "deny");
                for (int i : missing) {
                    Requirement r = to.requirements().get(i);
                    p.sendMessage(Lang.get("rankup.missing-line", "%requirement%", Text.color(r.label()), "%progress%", r.progress(p, d, i)));
                }
            }
            return Result.NOT_MET;
        }
        if (!pay(p, d, to.requirements())) {
            if (!quiet) { Lang.send(p, "rankup.payment-failed"); Sounds.play(p, "deny"); }
            return Result.PAYMENT_FAILED;
        }
        d.rank(to.id());
        readyShown.remove(p.getUniqueId());
        plugin.getData().save(d);
        groups(p, from, to);
        commands(p, to.commands(), to);
        if (!quiet) celebrate(p, d, to);
        return Result.OK;
    }

    // ------------------------------------------------------------------ "you can rank up" reminder

    private final java.util.Map<java.util.UUID, String> readyShown = new java.util.concurrent.ConcurrentHashMap<>();
    private Tasks.Handle readyTask;

    /** Every 10 seconds: tells players once per rank when they can rank up, with a sound and a clickable message. */
    public void startReadyCheck() {
        if (readyTask != null) readyTask.cancel();
        readyTask = null;
        if (!cfg().getBoolean("rankup.ready-reminder", true)) return;
        readyTask = Tasks.globalTimer(() -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                PlayerData d = plugin.getData().getIfLoaded(p.getUniqueId());
                if (d != null && !d.autoRankup()) Tasks.entity(p, () -> checkReady(p, d));
            }
        }, 200L, 200L);
    }

    /** Sends the "ready to rank up" message if the player can rank up and hasn't been told for this rank yet. */
    public void checkReady(Player p, PlayerData d) {
        if (!p.isOnline() || !cfg().getBoolean("rankup.ready-reminder", true)) return;
        Rank to = next(d);
        if (to == null || to.id().equals(readyShown.get(p.getUniqueId()))) return;
        if (!missing(p, d, to.requirements()).isEmpty()) return;
        readyShown.put(p.getUniqueId(), to.id());
        String msg = Lang.get("quest.ready", "%rank%", Text.color(to.display()));
        if (!msg.isEmpty()) {
            net.md_5.bungee.api.chat.BaseComponent[] parts = net.md_5.bungee.api.chat.TextComponent.fromLegacyText(Text.prefix() + msg);
            net.md_5.bungee.api.chat.ClickEvent click = new net.md_5.bungee.api.chat.ClickEvent(net.md_5.bungee.api.chat.ClickEvent.Action.RUN_COMMAND, "/rankup");
            @SuppressWarnings("deprecation")
            net.md_5.bungee.api.chat.HoverEvent hover = new net.md_5.bungee.api.chat.HoverEvent(net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT,
                    net.md_5.bungee.api.chat.TextComponent.fromLegacyText(Lang.get("quest.ready-hover")));
            for (net.md_5.bungee.api.chat.BaseComponent b : parts) { b.setClickEvent(click); b.setHoverEvent(hover); }
            p.spigot().sendMessage(parts);
        }
        Sounds.play(p, "ready");
    }

    public void forgetReady(java.util.UUID id) {
        readyShown.remove(id);
    }

    // ------------------------------------------------------------------ auto rank up

    private Tasks.Handle autoTask;

    /** Checks every few seconds whether players with /rankup auto on can rank up. */
    public void startAuto() {
        if (autoTask != null) autoTask.cancel();
        autoTask = null;
        if (!cfg().getBoolean("auto-rankup.enabled", true)) return;
        long every = 20L * Math.max(2, cfg().getLong("auto-rankup.check-seconds", 5));
        autoTask = Tasks.globalTimer(() -> {
            for (Player p : Bukkit.getOnlinePlayers()) {
                PlayerData d = plugin.getData().getIfLoaded(p.getUniqueId());
                if (d != null && d.autoRankup() && p.hasPermission("rankupgui.rankup.auto")) Tasks.entity(p, () -> autoRankup(p, d));
            }
        }, every, every);
    }

    private void autoRankup(Player p, PlayerData d) {
        if (!p.isOnline()) return;
        Rank to = next(d);
        if (to == null) return;
        // Don't take a player's items without them asking
        if (cfg().getBoolean("auto-rankup.skip-ranks-that-take-items", true)
                && to.requirements().stream().anyMatch(r -> r.takes() && r.type() == Requirement.Type.ITEMS)) return;
        if (!missing(p, d, to.requirements()).isEmpty()) return;
        if (rankup(p, false) == Result.OK) com.kazumiii.rankupgui.menu.Menu.refreshOpen(p);
    }

    /** /rankup auto: turns auto rank up on or off. Returns the new state. */
    public boolean toggleAuto(Player p) {
        PlayerData d = plugin.getData().get(p);
        d.autoRankup(!d.autoRankup());
        plugin.getData().save(d);
        Lang.send(p, d.autoRankup() ? "rankup.auto-on" : "rankup.auto-off");
        Sounds.play(p, "toggle");
        if (d.autoRankup()) {
            Rank to = next(d);
            if (to != null && cfg().getBoolean("auto-rankup.skip-ranks-that-take-items", true)
                    && to.requirements().stream().anyMatch(r -> r.takes() && r.type() == Requirement.Type.ITEMS)) Lang.send(p, "rankup.auto-items");
        }
        return d.autoRankup();
    }

    /** Ranks up as many times as the player can. Returns how many ranks were gained. */
    public int rankupMax(Player p) {
        PlayerData d = plugin.getData().get(p);
        Rank start = current(d);
        int n = 0;
        while (n < 200 && rankup(p, true) == Result.OK) n++;
        if (n == 0) return rankup(p, false) == Result.OK ? 1 : 0;
        Rank now = current(d);
        Lang.send(p, "rankup.max-done", "%count%", n, "%from%", Text.color(start.display()), "%rank%", Text.color(now.display()));
        celebrate(p, d, now);
        return n;
    }

    private boolean pay(Player p, PlayerData d, List<Requirement> reqs) {
        List<Requirement> paid = new ArrayList<>();
        for (Requirement r : reqs) {
            if (!r.takes()) continue;
            if (!r.pay(p, d)) {
                for (Requirement back : paid) back.refund(p, d);
                return false;
            }
            paid.add(r);
        }
        return true;
    }

    // ------------------------------------------------------------------ prestige

    public boolean canPrestigeMore(PlayerData d) {
        int max = cfg().getInt("prestige.max", 10);
        return max <= 0 || d.prestige() < max;
    }

    public Result prestige(Player p) {
        PlayerData d = plugin.getData().get(p);
        if (!cfg().getBoolean("prestige.enabled", true)) {
            Lang.send(p, "prestige.disabled");
            Sounds.play(p, "deny");
            return Result.NO_PRESTIGE;
        }
        if (plugin.getRanks().next(current(d)) != null) {
            Lang.send(p, "prestige.not-last", "%rank%", Text.color(plugin.getRanks().last().display()));
            Sounds.play(p, "deny");
            return Result.NOT_MET;
        }
        if (!canPrestigeMore(d)) {
            Lang.send(p, "prestige.max");
            Sounds.play(p, "deny");
            return Result.MAX;
        }
        List<Requirement> reqs = plugin.getRanks().prestigeRequirements();
        List<Integer> missing = missing(p, d, reqs);
        if (!missing.isEmpty()) {
            Lang.send(p, "prestige.not-ready");
            Sounds.play(p, "deny");
            for (int i : missing) {
                Requirement r = reqs.get(i);
                p.sendMessage(Lang.get("rankup.missing-line", "%requirement%", Text.color(r.label()), "%progress%", r.progress(p, d, i)));
            }
            return Result.NOT_MET;
        }
        if (!pay(p, d, reqs)) {
            Lang.send(p, "rankup.payment-failed");
            Sounds.play(p, "deny");
            return Result.PAYMENT_FAILED;
        }
        Rank from = current(d);
        Rank first = plugin.getRanks().first();
        d.prestige(d.prestige() + 1);
        d.rank(first.id());
        plugin.getData().save(d);
        groups(p, from, first);
        List<String> cmds = new ArrayList<>(cfg().getStringList("prestige.commands"));
        commands(p, cmds, first);
        String tag = tag(d);
        Lang.send(p, "prestige.done", "%prestige%", d.prestige(), "%tag%", tag);
        long earned = pointsFor(d.prestige());
        if (earned > 0) {
            d.points(d.points() + earned);
            plugin.getData().save(d);
            Lang.send(p, "points.earned", "%amount%", Text.number(earned), "%points%", Text.number(d.points()), "%currency%", currency());
        }
        if (cfg().getBoolean("prestige.broadcast", true)) {
            String msg = Lang.get("prestige.broadcast", "%player%", p.getName(), "%prestige%", d.prestige(), "%tag%", tag);
            if (!msg.isEmpty()) Bukkit.broadcastMessage(Text.prefix() + msg);
            for (Player o : Bukkit.getOnlinePlayers()) if (!o.equals(p)) Sounds.play(o, "prestige-everyone");
        }
        Sounds.play(p, "prestige");
        com.kazumiii.rankupgui.hooks.DiscordWebhook.post(p, Lang.get("discord.prestige", "%player%", p.getName(),
                "%prestige%", d.prestige(), "%tag%", tag), 0xb48cff);
        effects(p, true);
        return Result.OK;
    }

    /** Prestige points for reaching a prestige level: earn + earn-bonus for every level after the first. */
    public long pointsFor(int level) {
        if (!cfg().getBoolean("prestige-points.enabled", true) || level <= 0) return 0;
        return Math.max(0, cfg().getLong("prestige-points.earn", 10) + cfg().getLong("prestige-points.earn-bonus", 5) * (level - 1));
    }

    /** The prestige currency's name, e.g. "Prestige Points". */
    public String currency() {
        return Text.color(cfg().getString("prestige-points.name", "&#ffd27aPrestige Points"));
    }

    /** "&8[&b✦2&8] " for prestige 2, "" for prestige 0. */
    public String tag(PlayerData d) {
        if (d.prestige() <= 0) return "";
        return Text.color(cfg().getString("prestige.tag", "&8[&#9ec5ff✦%prestige%&8] ").replace("%prestige%", String.valueOf(d.prestige())));
    }

    // ------------------------------------------------------------------ admin + donor

    /** Puts a player on a rank (admin). Groups follow; rank commands only when {@code commands} is true. */
    public void setRank(OfflinePlayer target, PlayerData d, Rank to, boolean commands) {
        Rank from = current(d);
        d.rank(to.id());
        plugin.getData().save(d);
        Player online = target.getPlayer();
        groupCommands(target.getName(), from, to);
        if (commands && online != null) commands(online, to.commands(), to);
    }

    /** Gives a brand-new player the first rank's group. */
    public void firstJoin(Player p) {
        Rank first = plugin.getRanks().first();
        if (first != null && !first.group().isBlank()) lp(p.getName(), "add", first.group());
    }

    public boolean giveDonor(OfflinePlayer target, PlayerData d, Rank donor) {
        if (!d.donor().add(donor.id())) return false;
        d.markDirty();
        plugin.getData().save(d);
        if (!donor.group().isBlank()) lp(target.getName(), "add", donor.group());
        Player online = target.getPlayer();
        if (online != null) {
            commands(online, donor.commands(), donor);
            Lang.send(online, "donor.received", "%rank%", Text.color(donor.display()));
            effects(online, true);
        } else {
            for (String c : donor.commands()) console(c.replace("%player%", String.valueOf(target.getName())).replace("%rank%", donor.id()));
        }
        if (cfg().getBoolean("donor.broadcast", true)) {
            String msg = Lang.get("donor.broadcast", "%player%", String.valueOf(target.getName()), "%rank%", Text.color(donor.display()));
            if (!msg.isEmpty()) Bukkit.broadcastMessage(Text.prefix() + msg);
        }
        return true;
    }

    public boolean takeDonor(OfflinePlayer target, PlayerData d, Rank donor) {
        if (!d.donor().remove(donor.id())) return false;
        d.markDirty();
        plugin.getData().save(d);
        if (!donor.group().isBlank()) lp(target.getName(), "remove", donor.group());
        return true;
    }

    /** Buying a donor rank with in-game money (when it has a price). */
    public void buyDonor(Player p, Rank donor) {
        PlayerData d = plugin.getData().get(p);
        if (d.donor().contains(donor.id())) { Lang.send(p, "donor.owned"); Sounds.play(p, "deny"); return; }
        if (donor.price() <= 0 || plugin.economy() == null) {
            String url = donor.storeUrl().isBlank() ? cfg().getString("donor.store-url", "") : donor.storeUrl();
            Lang.send(p, "donor.store", "%rank%", Text.color(donor.display()), "%url%", url);
            return;
        }
        if (!plugin.economy().has(p, donor.price())) {
            Sounds.play(p, "deny");
            Lang.send(p, "donor.not-enough", "%price%", plugin.economy().format(donor.price()), "%balance%", plugin.economy().format(plugin.economy().balance(p)));
            return;
        }
        String err = plugin.economy().withdraw(p, donor.price());
        if (err != null) { Lang.send(p, "rankup.payment-failed"); Sounds.play(p, "deny"); return; }
        giveDonor(p, d, donor);
    }

    /** The donor rank shown in chat placeholders: the highest one (last in ranks.yml) the player owns. */
    public Rank topDonor(PlayerData d) {
        Rank best = null;
        for (Rank r : plugin.getRanks().donors()) if (d.donor().contains(r.id())) best = r;
        return best;
    }

    // ------------------------------------------------------------------ LuckPerms setup

    /**
     * Creates the LuckPerms groups of all ranks and sets their prefixes, once per group
     * (luckperms.auto-setup). Done groups are remembered in luckperms-setup.yml.
     */
    public void setupGroups() {
        if (!cfg().getBoolean("luckperms.enabled", true) || !cfg().getBoolean("luckperms.auto-setup", true)) return;
        if (Bukkit.getPluginManager().getPlugin("LuckPerms") == null) return;
        java.io.File file = new java.io.File(plugin.getDataFolder(), "luckperms-setup.yml");
        org.bukkit.configuration.file.YamlConfiguration done = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
        List<String> list = new ArrayList<>(done.getStringList("groups"));
        List<Rank> all = new ArrayList<>(plugin.getRanks().path());
        all.addAll(plugin.getRanks().donors());
        int made = 0;
        for (Rank r : all) {
            String g = r.group().trim().toLowerCase(java.util.Locale.ROOT);
            if (g.isEmpty() || list.contains(g)) continue;
            int weight = r.donor() ? 100 + plugin.getRanks().donors().indexOf(r) * 10 : 10 + r.index();
            console("lp creategroup " + g);
            console("lp group " + g + " setweight " + weight);
            if (!r.prefix().isBlank()) console("lp group " + g + " meta setprefix " + weight + " \"" + Text.color(r.prefix()).replace('§', '&').replace("\"", "") + "\"");
            list.add(g);
            made++;
        }
        if (made == 0) return;
        done.set("groups", list);
        try {
            done.save(file);
        } catch (java.io.IOException ignored) {
        }
        plugin.getLogger().info("Created " + made + " LuckPerms groups with their prefixes.");
    }

    // ------------------------------------------------------------------ helpers

    private void groups(Player p, Rank from, Rank to) {
        groupCommands(p.getName(), from, to);
    }

    private void groupCommands(String name, Rank from, Rank to) {
        if (to.group().isBlank()) return;
        lp(name, "add", to.group());
        if (cfg().getBoolean("luckperms.remove-previous-group", true) && from != null && !from.group().isBlank() && !from.group().equalsIgnoreCase(to.group())) {
            lp(name, "remove", from.group());
        }
    }

    private void lp(String player, String action, String group) {
        if (player == null || !cfg().getBoolean("luckperms.enabled", true)) return;
        if (Bukkit.getPluginManager().getPlugin("LuckPerms") == null) return;
        String cmd = cfg().getString("luckperms." + action + "-command", "lp user %player% parent " + action + " %group%");
        console(cmd.replace("%player%", player).replace("%group%", group));
    }

    private void commands(Player p, List<String> cmds, Rank rank) {
        for (String c : cmds) {
            String line = c.replace("%player%", p.getName()).replace("%uuid%", p.getUniqueId().toString()).replace("%rank%", rank.id());
            if (line.startsWith("[player] ")) {
                String run = Text.papi(p, line.substring(9));
                Tasks.entity(p, () -> p.performCommand(run));
            } else if (line.startsWith("[message] ")) {
                p.sendMessage(Text.color(Text.papi(p, line.substring(10))));
            } else {
                console(Text.papi(p, line.startsWith("[console] ") ? line.substring(10) : line));
            }
        }
    }

    private void console(String cmd) {
        String c = cmd.startsWith("/") ? cmd.substring(1) : cmd;
        Tasks.global(() -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), c));
    }

    private void celebrate(Player p, PlayerData d, Rank to) {
        Lang.send(p, "rankup.done", "%rank%", Text.color(to.display()), "%prefix%", Text.color(to.prefix()));
        Rank next = plugin.getRanks().next(to);
        if (next != null) Lang.send(p, "rankup.next-hint", "%rank%", Text.color(next.display()));
        else if (cfg().getBoolean("prestige.enabled", true) && canPrestigeMore(d)) Lang.send(p, "rankup.last-hint");
        if (cfg().getBoolean("effects.broadcast", true)) {
            String msg = Lang.get("rankup.broadcast", "%player%", p.getName(), "%rank%", Text.color(to.display()), "%prefix%", Text.color(to.prefix()));
            if (!msg.isEmpty()) Bukkit.broadcastMessage(Text.prefix() + msg);
        }
        if (cfg().getBoolean("effects.title", true)) {
            Tasks.entity(p, () -> p.sendTitle(Lang.get("rankup.title", "%rank%", Text.color(to.display())),
                    Lang.get("rankup.subtitle", "%rank%", Text.color(to.display())), 8, 50, 14));
        }
        Sounds.play(p, next == null ? "last-rank" : "rankup");
        if (next == null || cfg().getBoolean("announce.discord-rankups", false)) {
            com.kazumiii.rankupgui.hooks.DiscordWebhook.post(p, Lang.get(next == null ? "discord.last-rank" : "discord.rankup",
                    "%player%", p.getName(), "%rank%", Text.color(to.display())), next == null ? 0xffd27a : 0x4a8dff);
        }
        effects(p, next == null);
    }

    private void effects(Player p, boolean big) {
        Tasks.entity(p, () -> {
            if (!cfg().getBoolean("effects.firework", true)) return;
            Firework fw = p.getWorld().spawn(p.getLocation().add(0, 1, 0), Firework.class);
            fw.setMetadata(FIREWORK_TAG, new FixedMetadataValue(plugin, true));
            FireworkMeta meta = fw.getFireworkMeta();
            meta.addEffect(FireworkEffect.builder().with(big ? FireworkEffect.Type.STAR : FireworkEffect.Type.BALL)
                    .withColor(Color.fromRGB(0x4a8dff), Color.fromRGB(0x9ec5ff)).withFade(Color.WHITE).trail(big).flicker(big).build());
            meta.setPower(0);
            fw.setFireworkMeta(meta);
            Tasks.entityLater(fw, fw::detonate, 2);
        });
    }
}
