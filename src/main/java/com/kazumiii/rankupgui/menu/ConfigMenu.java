package com.kazumiii.rankupgui.menu;

import com.kazumiii.rankupgui.data.PlayerData;
import com.kazumiii.rankupgui.rank.Rank;
import com.kazumiii.rankupgui.rank.RankService;
import com.kazumiii.rankupgui.rank.Requirement;
import com.kazumiii.rankupgui.util.Lang;
import com.kazumiii.rankupgui.util.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** A menu drawn from a {@link MenuDef} for one player (with pages for rank lists). */
public final class ConfigMenu extends Menu {

    private final MenuDef def;
    private int page;

    public ConfigMenu(Player player, MenuDef def) {
        super(player);
        this.def = def;
    }

    public MenuDef def() { return def; }

    @Override
    protected String title() {
        return Text.color(Placeholders.apply(player, def.title.replace("%page%", String.valueOf(page + 1)).replace("%pages%", String.valueOf(pages()))));
    }

    @Override
    protected int size() {
        return def.rows * 9;
    }

    @Override
    protected void draw() {
        PlayerData d = plugin().getData().get(player);
        for (MenuDef.Item it : def.items) {
            if (!Conditions.all(player, d, it.view())) continue;
            switch (it.kind()) {
                case RANKS -> drawRanks(it, d);
                case DONOR_RANKS -> drawDonors(it, d);
                case LEADERBOARD -> drawBoard(it);
                case NEXT_PAGE -> { if (page + 1 < pages()) plain(it, () -> { page++; refresh(); }); }
                case PREVIOUS_PAGE -> { if (page > 0) plain(it, () -> { page--; refresh(); }); }
                default -> plain(it, null);
            }
        }
    }

    /** Pages needed by the largest rank list on this menu. */
    private int pages() {
        int n = 1;
        for (MenuDef.Item it : def.items) {
            int count = it.kind() == MenuDef.Kind.RANKS ? plugin().getRanks().path().size()
                    : it.kind() == MenuDef.Kind.DONOR_RANKS ? plugin().getRanks().donors().size() : 0;
            if (count > 0) n = Math.max(n, (count + it.slots().size() - 1) / it.slots().size());
        }
        return n;
    }

    private void plain(MenuDef.Item it, Runnable pageAction) {
        PlayerData d = plugin().getData().get(player);
        Rank next = plugin().getService().next(d);
        List<String> lore = new ArrayList<>();
        for (String l : it.lore()) {
            String t = l.trim();
            if (t.equals("%next-requirements%")) { if (next != null) lore.addAll(requirementLines(it, next, d, "next")); continue; }
            if (t.equals("%next-perks%")) { if (next != null) for (String p : next.perks()) lore.add(it.perkLine().replace("%perk%", p)); continue; }
            if (t.equals("%next-description%")) { if (next != null) lore.addAll(next.description()); continue; }
            if (t.equals("%prestige-requirements%")) { lore.addAll(requirementLines(it, null, d, "next")); continue; }
            lore.add(fill(l).replace("%page%", String.valueOf(page + 1)).replace("%pages%", String.valueOf(pages())));
        }
        ItemStack stack = ItemBuilder.build(player, fill(it.material()), it.name() == null ? null : fill(it.name())
                .replace("%page%", String.valueOf(page + 1)).replace("%pages%", String.valueOf(pages())), lore, it.amount(), it.model(), it.glow());
        boolean clickable = pageAction != null || !it.actions().isEmpty() || !it.left().isEmpty() || !it.right().isEmpty();
        for (int slot : it.slots()) {
            set(slot, stack, clickable ? click -> {
                if (pageAction != null) { Actions.sound(player); pageAction.run(); return; }
                Actions.run(player, this, pick(it, click), null);
            } : null);
        }
    }

    private static List<String> pick(MenuDef.Item it, ClickType click) {
        if (click.isRightClick() && !it.right().isEmpty()) return it.right();
        if (click.isLeftClick() && !it.left().isEmpty()) return it.left();
        return it.actions();
    }

    // ------------------------------------------------------------------ rank path

    private void drawRanks(MenuDef.Item it, PlayerData d) {
        RankService s = plugin().getService();
        List<Rank> path = plugin().getRanks().path();
        Rank cur = s.current(d);
        int per = it.slots().size();
        for (int i = 0; i < per; i++) {
            int idx = page * per + i;
            if (idx >= path.size()) break;
            Rank r = path.get(idx);
            String state = r.index() < cur.index() ? "completed" : r.index() == cur.index() ? "current" : r.index() == cur.index() + 1 ? "next" : "locked";
            if ("current".equals(state) && s.next(d) == null && it.looks().containsKey("max")) state = "max";
            MenuDef.Look look = it.looks().getOrDefault(state, it.looks().get("locked"));
            ItemStack stack = rankItem(it, look, r, d, state);
            final String st = state;
            set(it.slots().get(i), stack, click -> {
                if ("next".equals(st)) Actions.run(player, this, pick(it, click).isEmpty() ? List.of("[confirm-rankup]") : pick(it, click), r);
                else if ("max".equals(st) || ("current".equals(st) && s.next(d) == null)) Actions.run(player, this, List.of("[open] prestige"), r);
            });
        }
    }

    private void drawDonors(MenuDef.Item it, PlayerData d) {
        List<Rank> donors = plugin().getRanks().donors();
        int per = it.slots().size();
        for (int i = 0; i < per; i++) {
            int idx = page * per + i;
            if (idx >= donors.size()) break;
            Rank r = donors.get(idx);
            String state = d.donor().contains(r.id()) ? "owned" : "not-owned";
            MenuDef.Look look = it.looks().getOrDefault(state, it.looks().get("not-owned"));
            set(it.slots().get(i), rankItem(it, look, r, d, state), click -> {
                if ("owned".equals(state)) Actions.run(player, this, List.of("[message] " + Lang.raw("donor.owned")), r);
                else Actions.run(player, this, pick(it, click).isEmpty() ? List.of("[buy-donor]") : pick(it, click), r);
            });
        }
    }

    // ------------------------------------------------------------------ leaderboards

    /** Places from "from" on, one per slot, with the "entry" look (or "empty" for places nobody has yet). */
    private void drawBoard(MenuDef.Item it) {
        for (int i = 0; i < it.slots().size(); i++) {
            int position = it.from() + i;
            com.kazumiii.rankupgui.top.Leaderboards.Entry e = plugin().getLeaderboards().at(it.board(), position);
            MenuDef.Look look = it.looks().get(e == null ? "empty" : "entry");
            if (look == null) continue;
            List<String> lore = new ArrayList<>();
            for (String l : look.lore()) lore.add(fillEntry(l, e, position));
            set(it.slots().get(i), ItemBuilder.build(player, fillEntry(look.material(), e, position), fillEntry(look.name(), e, position),
                    lore, 1, look.model(), look.glow() || position == 1), it.actions().isEmpty() ? null : click -> Actions.run(player, this, pick(it, click), null));
        }
    }

    private String fillEntry(String text, com.kazumiii.rankupgui.top.Leaderboards.Entry e, int position) {
        if (text == null) return null;
        Rank r = e == null ? null : plugin().getRanks().get(e.rank());
        return fill(text.replace("%top_position%", String.valueOf(position))
                .replace("%top_name%", e == null ? "" : e.name())
                .replace("%top_uuid%", e == null ? "" : e.uuid().toString())
                .replace("%top_rank%", r == null ? (e == null ? "" : e.rank()) : r.display())
                .replace("%top_prestige%", e == null ? "0" : String.valueOf(e.prestige()))
                .replace("%top_points%", e == null ? "0" : Text.number(e.points())));
    }

    /** One rank's item, with %requirements%, %perks% and %description% turned into lore lines. */
    private ItemStack rankItem(MenuDef.Item it, MenuDef.Look look, Rank r, PlayerData d, String state) {
        if (look == null) look = new MenuDef.Look(null, "%rank_display%", List.of(), false, 0);
        String material = look.material() == null || look.material().isBlank() || look.material().equalsIgnoreCase("rank-icon")
                ? r.icon().name() : look.material();
        List<String> lore = new ArrayList<>();
        for (String line : look.lore()) {
            String t = line.trim();
            if (t.equals("%requirements%")) lore.addAll(requirementLines(it, r, d, state));
            else if (t.equals("%perks%")) for (String p : r.perks()) lore.add(it.perkLine().replace("%perk%", p));
            else if (t.equals("%description%")) lore.addAll(r.description());
            else if (t.equals("%prestige-requirements%")) lore.addAll(requirementLines(it, null, d, "next"));
            else lore.add(fillRank(line, r, d, state));
        }
        // drop doubled blank lines left by empty sections
        List<String> clean = new ArrayList<>();
        for (String l : lore) {
            boolean blank = Text.strip(Text.color(l)).isBlank();
            if (blank && (clean.isEmpty() || Text.strip(Text.color(clean.get(clean.size() - 1))).isBlank())) continue;
            clean.add(l);
        }
        while (!clean.isEmpty() && Text.strip(Text.color(clean.get(clean.size() - 1))).isBlank()) clean.remove(clean.size() - 1);
        Material m = Material.matchMaterial(material);
        return ItemBuilder.build(player, m == null ? material : m.name(), fillRank(look.name(), r, d, state), clean, 1,
                look.model() > 0 ? look.model() : r.model(), look.glow());
    }

    private List<String> requirementLines(MenuDef.Item it, Rank r, PlayerData d, String state) {
        List<String> out = new ArrayList<>();
        List<Requirement> reqs = r == null ? plugin().getRanks().prestigeRequirements() : r.requirements();
        boolean live = "next".equals(state) || r == null;
        for (int i = 0; i < reqs.size(); i++) {
            Requirement q = reqs.get(i);
            if ("locked".equals(state) && plugin().getConfig().getBoolean("menus.hide-locked-requirements", false)) {
                out.add(it.hiddenRequirement());
                continue;
            }
            boolean met = "completed".equals(state) || "current".equals(state) || "max".equals(state) || (live && q.met(player, d, i));
            String status = Lang.raw(met ? "requirement.met" : "requirement.unmet");
            String progress = live ? q.progress(player, d, i) : q.type().quest || q.type() == Requirement.Type.PERMISSION ? Text.shortNumber(q.needed(d))
                    : q.type() == Requirement.Type.MONEY && plugin().economy() != null ? plugin().economy().format(q.needed(d)) : Text.shortNumber(q.needed(d));
            if (met && !live) progress = Lang.raw("requirement.done-word");
            out.add(it.requirementLine().replace("%status%", status).replace("%requirement%", q.label()).replace("%progress%", progress)
                    .replace("%bar%", live ? Text.bar(q.fraction(player, d, i), 10, "&#4a8dff", "&#3a4256", "▪") : ""));
        }
        return out;
    }

    private String fillRank(String text, Rank r, PlayerData d, String state) {
        if (text == null) return null;
        RankService s = plugin().getService();
        double progress = "next".equals(state) ? s.progress(player, d) : "completed".equals(state) || "current".equals(state) ? 1 : 0;
        String price = r.price() > 0 && plugin().economy() != null ? plugin().economy().format(r.price()) : Lang.raw("donor.store-price");
        return fill(text.replace("%rank_display%", r.display()).replace("%rank_prefix%", r.prefix()).replace("%rank_id%", r.id())
                .replace("%rank_number%", String.valueOf(r.index() + 1)).replace("%rank_percent%", String.valueOf((int) Math.floor(progress * 100)))
                .replace("%rank_bar%", Text.bar(progress, plugin().getConfig().getInt("progress-bar.length", 10),
                        plugin().getConfig().getString("progress-bar.done", "&#4a8dff"), plugin().getConfig().getString("progress-bar.left", "&#3a4256"),
                        plugin().getConfig().getString("progress-bar.symbol", "■")))
                .replace("%rank_price%", price));
    }

    private String fill(String text) {
        return text == null ? null : Placeholders.apply(player, text);
    }
}
