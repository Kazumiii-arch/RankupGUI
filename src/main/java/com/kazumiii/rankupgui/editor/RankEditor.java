package com.kazumiii.rankupgui.editor;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.menu.ItemBuilder;
import com.kazumiii.rankupgui.menu.Menu;
import com.kazumiii.rankupgui.rank.Requirement;
import com.kazumiii.rankupgui.util.Sounds;
import com.kazumiii.rankupgui.util.Text;
import org.bukkit.Material;
import org.bukkit.Statistic;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

/**
 * In-game rank editor (/rgui editor): create, edit, reorder and delete ranks without touching ranks.yml.
 * Every change is saved to ranks.yml right away and the ranks are reloaded.
 */
public final class RankEditor {

    private RankEditor() { }

    private static final String FILL = "GRAY_STAINED_GLASS_PANE";
    private static final String BACK = "&#c9ccd1← Back";

    public static void open(Player p) {
        new RankList(p, 0).open();
    }

    // ------------------------------------------------------------------ helpers

    private static ItemStack item(Player p, String material, String name, String... lore) {
        return ItemBuilder.build(p, material, name, Arrays.asList(lore), 1, 0, false);
    }

    private static ItemStack item(Player p, String material, String name, List<String> lore) {
        return ItemBuilder.build(p, material, name, lore, 1, 0, false);
    }

    private static void saved(Player p, YamlConfiguration y, Runnable reopen) {
        if (RankFile.save(y)) {
            Sounds.play(p, "purchase");
            Text.send(p, "&#7bd88f✔ &#c9ccd1Saved to ranks.yml.");
        } else {
            Sounds.play(p, "deny");
            Text.send(p, "&#ff6b6bCouldn't save ranks.yml. Check the console.");
        }
        reopen.run();
    }

    private static String pretty(String s) {
        String n = s.toLowerCase(Locale.ROOT).replace('_', ' ');
        return n.isEmpty() ? n : Character.toUpperCase(n.charAt(0)) + n.substring(1);
    }

    private static Double number(String s) {
        try {
            String t = s.trim().toLowerCase(Locale.ROOT).replace(",", "");
            double mult = 1;
            if (t.endsWith("k")) { mult = 1_000; t = t.substring(0, t.length() - 1); }
            else if (t.endsWith("m")) { mult = 1_000_000; t = t.substring(0, t.length() - 1); }
            else if (t.endsWith("b")) { mult = 1_000_000_000; t = t.substring(0, t.length() - 1); }
            double v = Double.parseDouble(t) * mult;
            return v < 0 || Double.isNaN(v) || Double.isInfinite(v) ? null : v;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Object whole(double v) {
        return v == Math.rint(v) && Math.abs(v) < 9e15 ? (Object) (long) v : (Object) v;
    }

    /** Frames the bottom row and fills the empty slots with glass. */
    private abstract static class Screen extends Menu {
        Screen(Player p) { super(p); }

        void filler(int from, int to) {
            for (int i = from; i <= to; i++) if (getInventory().getItem(i) == null) set(i, item(player, FILL, ""), null);
        }

        void button(int slot, ItemStack it, Consumer<ClickType> click) {
            set(slot, it, click);
        }
    }

    // ------------------------------------------------------------------ list of ranks

    private static final class RankList extends Screen {
        private final int page;

        RankList(Player p, int page) { super(p); this.page = page; }

        @Override protected String title() { return Text.color("&8Rank editor"); }
        @Override protected int size() { return 54; }

        @Override
        protected void draw() {
            YamlConfiguration y = RankFile.load();
            List<String> ids = RankFile.ids(y);
            int per = 45;
            int pages = Math.max(1, (ids.size() + per - 1) / per);
            for (int i = 0; i < per; i++) {
                int idx = page * per + i;
                if (idx >= ids.size()) break;
                String id = ids.get(idx);
                ConfigurationSection r = RankFile.rank(y, id);
                if (r == null) continue;
                List<String> lore = new ArrayList<>();
                lore.add("&#5c5f66#" + (idx + 1) + " in the path · id: " + id);
                lore.add("");
                List<Map<String, Object>> reqs = RankFile.requirements(r);
                if (idx == 0) lore.add("&#8a8f98Everyone starts here.");
                else if (reqs.isEmpty()) lore.add("&#ffd27aNo requirements yet");
                else for (Map<String, Object> m : reqs) lore.add("&#8a8f98• &#c9ccd1" + label(m));
                lore.add("");
                lore.add("&#9ec5ffClick to edit");
                String icon = Material.matchMaterial(r.getString("icon", "PAPER")) == null ? "PAPER" : r.getString("icon", "PAPER");
                button(i, item(player, icon, r.getString("display", id), lore), c -> new RankEdit(player, id).open());
            }
            if (page > 0) button(45, item(player, "ARROW", "&#c9ccd1← Previous page"), c -> new RankList(player, page - 1).open());
            if (page + 1 < pages) button(53, item(player, "ARROW", "&#c9ccd1Next page →"), c -> new RankList(player, page + 1).open());
            button(49, item(player, "EMERALD", "&#7bd88f+ New rank", "&#8a8f98Added at the end of the path.", "", "&#9ec5ffClick to name it"),
                    c -> ChatPrompt.ask(player, "&#c9ccd1Type an &#9ec5ffid &#c9ccd1for the new rank (like &#9ec5ffwarrior&#c9ccd1):", answer -> {
                        String id = RankFile.cleanId(answer);
                        YamlConfiguration yy = RankFile.load();
                        if (id.isEmpty() || RankFile.ids(yy).contains(id) || yy.isConfigurationSection("donor-ranks." + id)) {
                            Sounds.play(player, "deny");
                            Text.send(player, "&#ff6b6bThat id is empty or already used.");
                            new RankList(player, page).open();
                            return;
                        }
                        String name = pretty(id);
                        ConfigurationSection s = yy.createSection("ranks." + id);
                        s.set("display", "&#c9ccd1" + name);
                        s.set("prefix", "&8[&#c9ccd1" + name + "&8] ");
                        s.set("icon", "PAPER");
                        s.set("group", id);
                        s.set("description", List.of("&#8a8f98A new rank."));
                        s.set("perks", new ArrayList<String>());
                        Map<String, Object> money = new LinkedHashMap<>();
                        money.put("type", "money");
                        money.put("amount", 1000L);
                        s.set("requirements", List.of(money));
                        s.set("commands", new ArrayList<String>());
                        saved(player, yy, () -> new RankEdit(player, id).open());
                    }, () -> new RankList(player, page).open()));
            button(48, item(player, "BOOK", "&#c9ccd1How it works",
                    "&#8a8f98Players climb the ranks from",
                    "&#8a8f98first to last. Every change is",
                    "&#8a8f98saved to ranks.yml at once."), null);
            filler(45, 53);
        }
    }

    // ------------------------------------------------------------------ one rank

    private static final class RankEdit extends Screen {
        private final String id;

        RankEdit(Player p, String id) { super(p); this.id = id; }

        @Override protected String title() { return Text.color("&8Editing " + id); }
        @Override protected int size() { return 45; }

        private void edit(Consumer<ConfigurationSection> change) {
            YamlConfiguration y = RankFile.load();
            ConfigurationSection r = RankFile.rank(y, id);
            if (r == null) { RankEditor.open(player); return; }
            change.accept(r);
            saved(player, y, () -> new RankEdit(player, id).open());
        }

        private void askText(String question, String key, boolean allowNone) {
            ChatPrompt.ask(player, question, answer -> edit(r -> r.set(key, allowNone && answer.equalsIgnoreCase("none") ? "" : answer)),
                    () -> new RankEdit(player, id).open());
        }

        @Override
        protected void draw() {
            YamlConfiguration y = RankFile.load();
            ConfigurationSection r = RankFile.rank(y, id);
            if (r == null) { button(22, item(player, "BARRIER", "&#ff6b6bThis rank was deleted"), c -> RankEditor.open(player)); return; }
            List<String> ids = RankFile.ids(y);
            int index = ids.indexOf(id);
            String icon = Material.matchMaterial(r.getString("icon", "PAPER")) == null ? "PAPER" : r.getString("icon", "PAPER");

            List<String> preview = new ArrayList<>();
            preview.add("&#5c5f66#" + (index + 1) + " of " + ids.size() + " · id: " + id);
            preview.add("&#8a8f98Chat: " + r.getString("prefix", "") + player.getName());
            preview.add("");
            preview.addAll(r.getStringList("description"));
            button(4, item(player, icon, r.getString("display", id), preview), null);

            button(19, item(player, "NAME_TAG", "&#c9ccd1Name", "&#8a8f98Now: &r" + r.getString("display", id), "", "&#9ec5ffClick to change",
                    "&#5c5f66Colors: & codes or &#rrggbb hex"),
                    c -> askText("&#c9ccd1Type the rank's &#9ec5ffname &#c9ccd1(colors allowed):", "display", false));
            button(20, item(player, "OAK_SIGN", "&#c9ccd1Chat prefix", "&#8a8f98Now: &r" + r.getString("prefix", "") + "&r" + player.getName(), "",
                    "&#9ec5ffClick to change", "&#5c5f66Type none for no prefix"),
                    c -> askText("&#c9ccd1Type the &#9ec5ffchat prefix &#c9ccd1(or none):", "prefix", true));
            button(21, item(player, icon, "&#c9ccd1Icon", "&#8a8f98Now: " + pretty(icon), "", "&#9ec5ffHold an item and click", "&#8a8f98to use it as the icon"), c -> {
                ItemStack hand = player.getInventory().getItemInMainHand();
                if (hand.getType().isAir()) { Sounds.play(player, "deny"); Text.send(player, "&#ff6b6bHold the item you want first."); return; }
                edit(rr -> rr.set("icon", hand.getType().name()));
            });
            button(22, item(player, "WRITABLE_BOOK", "&#c9ccd1Permission group",
                    "&#8a8f98Now: " + (r.getString("group", "").isBlank() ? "&#5c5f66none" : "&#c9ccd1" + r.getString("group")),
                    "&#8a8f98Players get this LuckPerms/Vault", "&#8a8f98group at this rank.", "", "&#9ec5ffClick to change"),
                    c -> askText("&#c9ccd1Type the &#9ec5ffpermission group &#c9ccd1(or none):", "group", true));

            List<Map<String, Object>> reqs = RankFile.requirements(r);
            List<String> reqLore = new ArrayList<>();
            if (reqs.isEmpty()) reqLore.add(index == 0 ? "&#8a8f98The first rank needs nothing." : "&#ffd27aNone yet");
            for (Map<String, Object> m : reqs) reqLore.add("&#8a8f98• &#c9ccd1" + label(m));
            reqLore.add("");
            reqLore.add("&#9ec5ffClick to edit");
            button(23, item(player, "GOLD_INGOT", "&#ffd27aRequirements &#5c5f66(" + reqs.size() + ")", reqLore), c -> new RequirementList(player, id).open());
            button(24, item(player, "COMMAND_BLOCK", "&#c9ccd1Rewards &#5c5f66(" + r.getStringList("commands").size() + " commands)",
                    lines(r.getStringList("commands"), "&#8a8f98Commands run on rank up.")), c -> new Lines(player, id, "commands").open());
            button(25, item(player, "PAPER", "&#c9ccd1Description", lines(r.getStringList("description"), "&#8a8f98Shown on the rank in /ranks.")),
                    c -> new Lines(player, id, "description").open());
            button(31, item(player, "NETHER_STAR", "&#c9ccd1Perks", lines(r.getStringList("perks"), "&#8a8f98\"You'll get\" lines in menus.")),
                    c -> new Lines(player, id, "perks").open());

            if (index > 0) button(29, item(player, "SPECTRAL_ARROW", "&#c9ccd1Move earlier", "&#8a8f98Swap with the rank before."), c -> {
                YamlConfiguration yy = RankFile.load();
                RankFile.move(yy, id, -1);
                saved(player, yy, () -> new RankEdit(player, id).open());
            });
            if (index >= 0 && index < ids.size() - 1) button(33, item(player, "SPECTRAL_ARROW", "&#c9ccd1Move later", "&#8a8f98Swap with the rank after."), c -> {
                YamlConfiguration yy = RankFile.load();
                RankFile.move(yy, id, 1);
                saved(player, yy, () -> new RankEdit(player, id).open());
            });
            button(36, item(player, "ARROW", BACK), c -> RankEditor.open(player));
            if (ids.size() > 1) button(40, item(player, "BARRIER", "&#ff6b6bDelete rank", "&#8a8f98Players at this rank go back", "&#8a8f98to the first rank.", "",
                    "&#ff6b6bShift-click to delete"), c -> {
                if (!c.isShiftClick() && !com.kazumiii.rankupgui.hooks.Bedrock.forms(player)) {
                    Sounds.play(player, "deny");
                    Text.send(player, "&#ffd27aShift-click to delete " + id + ".");
                    return;
                }
                YamlConfiguration yy = RankFile.load();
                yy.set("ranks." + id, null);
                saved(player, yy, () -> RankEditor.open(player));
            });
            filler(0, 44);
        }

        private static List<String> lines(List<String> list, String hint) {
            List<String> out = new ArrayList<>();
            out.add(hint);
            out.add("");
            if (list.isEmpty()) out.add("&#5c5f66None yet");
            for (int i = 0; i < Math.min(6, list.size()); i++) out.add("&#8a8f98• &r" + list.get(i));
            if (list.size() > 6) out.add("&#5c5f66+" + (list.size() - 6) + " more");
            out.add("");
            out.add("&#9ec5ffClick to edit");
            return out;
        }
    }

    // ------------------------------------------------------------------ requirements

    private static final Map<String, String> ICONS = Map.ofEntries(
            Map.entry("money", "GOLD_INGOT"), Map.entry("playtime", "CLOCK"), Map.entry("level", "EXPERIENCE_BOTTLE"),
            Map.entry("items", "CHEST"), Map.entry("statistic", "MAP"), Map.entry("placeholder", "NAME_TAG"),
            Map.entry("permission", "TRIPWIRE_HOOK"), Map.entry("break_block", "IRON_PICKAXE"), Map.entry("place_block", "BRICKS"),
            Map.entry("kill_mob", "IRON_SWORD"), Map.entry("kill_player", "DIAMOND_SWORD"), Map.entry("fish", "FISHING_ROD"),
            Map.entry("craft", "CRAFTING_TABLE"), Map.entry("eat", "COOKED_BEEF"), Map.entry("breed", "WHEAT"),
            Map.entry("enchant", "ENCHANTING_TABLE"), Map.entry("harvest", "HAY_BLOCK"), Map.entry("walk", "LEATHER_BOOTS"),
            Map.entry("tame", "BONE"));

    private static final Map<String, String> HELP = Map.ofEntries(
            Map.entry("money", "Pay money (taken on rank up)"), Map.entry("playtime", "Total time played, in minutes"),
            Map.entry("level", "Experience levels"), Map.entry("items", "Have (or hand in) an item"),
            Map.entry("statistic", "Any Minecraft statistic"), Map.entry("placeholder", "Any PlaceholderAPI number"),
            Map.entry("permission", "Have a permission"), Map.entry("break_block", "Quest: break blocks"),
            Map.entry("place_block", "Quest: place blocks"), Map.entry("kill_mob", "Quest: kill mobs"),
            Map.entry("kill_player", "Quest: kill players"), Map.entry("fish", "Quest: catch fish"),
            Map.entry("craft", "Quest: craft items"), Map.entry("eat", "Quest: eat food"), Map.entry("breed", "Quest: breed animals"),
            Map.entry("enchant", "Quest: enchant items"), Map.entry("harvest", "Quest: harvest crops"),
            Map.entry("walk", "Quest: travel blocks"), Map.entry("tame", "Quest: tame animals"));

    private static final List<String> TYPES = List.of("money", "playtime", "level", "items", "statistic", "placeholder", "permission",
            "break_block", "place_block", "kill_mob", "kill_player", "fish", "craft", "eat", "breed", "enchant", "harvest", "walk", "tame");

    static String label(Map<String, Object> m) {
        Requirement r = Requirement.read(RankupGUI.getInstance(), "editor", m);
        return r == null ? "&#ff6b6b" + m.get("type") + " (broken)" : Text.color(r.label());
    }

    private static final class RequirementList extends Screen {
        private final String id;

        RequirementList(Player p, String id) { super(p); this.id = id; }

        @Override protected String title() { return Text.color("&8Requirements · " + id); }
        @Override protected int size() { return 54; }

        @Override
        protected void draw() {
            YamlConfiguration y = RankFile.load();
            ConfigurationSection r = RankFile.rank(y, id);
            if (r == null) { RankEditor.open(player); return; }
            List<Map<String, Object>> reqs = RankFile.requirements(r);
            for (int i = 0; i < Math.min(45, reqs.size()); i++) {
                Map<String, Object> m = reqs.get(i);
                String type = String.valueOf(m.get("type")).toLowerCase(Locale.ROOT).replace('-', '_');
                String icon = type.equals("items") && m.get("material") != null && Material.matchMaterial(String.valueOf(m.get("material"))) != null
                        ? String.valueOf(m.get("material")) : ICONS.getOrDefault(type, "PAPER");
                List<String> lore = new ArrayList<>();
                lore.add("&#8a8f98" + HELP.getOrDefault(type, type));
                if (m.get("targets") instanceof List<?> t && !t.isEmpty()) lore.add("&#8a8f98Only: &#c9ccd1" + t);
                if (type.equals("items")) lore.add("&#8a8f98Taken on rank up: " + (Boolean.TRUE.equals(m.get("take")) ? "&#7bd88fyes" : "&#c9ccd1no"));
                lore.add("");
                if (!type.equals("permission")) lore.add("&#9ec5ffLeft-click &#8a8f98to change the amount");
                if (type.equals("items")) lore.add("&#9ec5ffShift-left-click &#8a8f98to switch hand-in on/off");
                lore.add("&#9ec5ffRight-click &#8a8f98to remove");
                final int idx = i;
                button(i, item(player, icon, "&#ffd27a" + label(m), lore), click -> {
                    if (click.isRightClick()) {
                        change(list -> list.remove(idx));
                    } else if (click.isShiftClick() && type.equals("items")) {
                        change(list -> list.get(idx).put("take", !Boolean.TRUE.equals(list.get(idx).get("take"))));
                    } else if (!type.equals("permission")) {
                        ChatPrompt.ask(player, "&#c9ccd1Type the new &#9ec5ffamount &#c9ccd1(like 2500, 10k or 1.5m):", answer -> {
                            Double v = number(answer);
                            if (v == null) { bad(); return; }
                            change(list -> list.get(idx).put("amount", whole(v)));
                        }, () -> new RequirementList(player, id).open());
                    }
                });
            }
            button(45, item(player, "ARROW", BACK), c -> new RankEdit(player, id).open());
            button(49, item(player, "EMERALD", "&#7bd88f+ Add requirement", "&#8a8f98Money, playtime, items, quests…", "", "&#9ec5ffClick to choose"),
                    c -> new TypePicker(player, id).open());
            button(53, item(player, "BOOK", "&#c9ccd1Tip",
                    "&#8a8f98Quest progress is counted from",
                    "&#8a8f98the moment a player reaches the",
                    "&#8a8f98rank before this one. Removing a",
                    "&#8a8f98quest can mix up progress for",
                    "&#8a8f98players working on this rank."), null);
            filler(45, 53);
        }

        private void bad() {
            Sounds.play(player, "deny");
            Text.send(player, "&#ff6b6bThat's not a number.");
            new RequirementList(player, id).open();
        }

        private void change(Consumer<List<Map<String, Object>>> c) {
            YamlConfiguration y = RankFile.load();
            ConfigurationSection r = RankFile.rank(y, id);
            if (r == null) { RankEditor.open(player); return; }
            List<Map<String, Object>> list = RankFile.requirements(r);
            c.accept(list);
            RankFile.setRequirements(r, list);
            saved(player, y, () -> new RequirementList(player, id).open());
        }
    }

    private static final class TypePicker extends Screen {
        private final String id;

        TypePicker(Player p, String id) { super(p); this.id = id; }

        @Override protected String title() { return Text.color("&8Add a requirement"); }
        @Override protected int size() { return 36; }

        @Override
        protected void draw() {
            for (int i = 0; i < TYPES.size(); i++) {
                String type = TYPES.get(i);
                button(i, item(player, ICONS.get(type), "&#c9ccd1" + pretty(type), "&#8a8f98" + HELP.get(type)), c -> ask(type));
            }
            button(31, item(player, "ARROW", BACK), c -> new RequirementList(player, id).open());
            filler(27, 35);
        }

        private void back() { new RequirementList(player, id).open(); }

        private void bad(String why) {
            Sounds.play(player, "deny");
            Text.send(player, "&#ff6b6b" + why);
            back();
        }

        private void add(Map<String, Object> m) {
            if (Requirement.read(RankupGUI.getInstance(), "editor", m) == null) { bad("That requirement isn't valid. Check the console."); return; }
            YamlConfiguration y = RankFile.load();
            ConfigurationSection r = RankFile.rank(y, id);
            if (r == null) { RankEditor.open(player); return; }
            List<Map<String, Object>> list = RankFile.requirements(r);
            list.add(m);
            RankFile.setRequirements(r, list);
            saved(player, y, () -> new RequirementList(player, id).open());
        }

        private void ask(String type) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("type", type);
            switch (type) {
                case "permission" -> ChatPrompt.ask(player, "&#c9ccd1Type the &#9ec5ffpermission &#c9ccd1needed:", a -> {
                    m.put("node", a.trim());
                    m.put("name", "Have " + a.trim());
                    add(m);
                }, this::back);
                case "items" -> ChatPrompt.ask(player, "&#c9ccd1Hold the item, then type &#9ec5ffhow many&#c9ccd1. Add &#9ec5fftake &#c9ccd1to take them on rank up (like &#9ec5ff16 take&#c9ccd1):", a -> {
                    ItemStack hand = player.getInventory().getItemInMainHand();
                    if (hand.getType().isAir()) { bad("Hold the item first."); return; }
                    String[] bits = a.trim().split("\\s+");
                    Double v = number(bits[0]);
                    if (v == null || v < 1) { bad("That's not a number."); return; }
                    m.put("material", hand.getType().name());
                    m.put("amount", whole(v));
                    if (bits.length > 1 && bits[1].equalsIgnoreCase("take")) m.put("take", true);
                    add(m);
                }, this::back);
                case "statistic" -> ChatPrompt.ask(player, "&#c9ccd1Type the &#9ec5ffstatistic &#c9ccd1and amount (like &#9ec5ffMOB_KILLS 100&#c9ccd1):", a -> {
                    String[] bits = a.trim().split("\\s+");
                    Double v = bits.length > 1 ? number(bits[1]) : null;
                    if (v == null) { bad("Type the statistic and then the amount."); return; }
                    try { Statistic.valueOf(bits[0].toUpperCase(Locale.ROOT)); } catch (IllegalArgumentException e) { bad("Unknown statistic " + bits[0] + "."); return; }
                    m.put("statistic", bits[0].toUpperCase(Locale.ROOT));
                    m.put("amount", whole(v));
                    add(m);
                }, this::back);
                case "placeholder" -> ChatPrompt.ask(player, "&#c9ccd1Type the &#9ec5ffplaceholder&#c9ccd1, the amount and a short name (like &#9ec5ff%mcmmo_power_level% 500 Power level 500&#c9ccd1):", a -> {
                    String[] bits = a.trim().split("\\s+", 3);
                    Double v = bits.length > 1 ? number(bits[1]) : null;
                    if (v == null || !bits[0].startsWith("%")) { bad("Type the placeholder (with %) and then the amount."); return; }
                    m.put("placeholder", bits[0]);
                    m.put("amount", whole(v));
                    m.put("name", bits.length > 2 ? bits[2] : bits[0] + " " + bits[1]);
                    add(m);
                }, this::back);
                case "break_block", "place_block", "kill_mob", "harvest" -> ChatPrompt.ask(player,
                        "&#c9ccd1Type the &#9ec5ffamount&#c9ccd1, then optionally which " + (type.equals("kill_mob") ? "mobs" : "blocks")
                                + " count (like &#9ec5ff250 STONE DEEPSLATE&#c9ccd1). Just the amount counts all.", a -> {
                    String[] bits = a.trim().split("[\\s,]+");
                    Double v = number(bits[0]);
                    if (v == null) { bad("That's not a number."); return; }
                    m.put("amount", whole(v));
                    if (bits.length > 1) m.put("targets", new ArrayList<>(Arrays.asList(bits).subList(1, bits.length)).stream()
                            .map(s -> s.toUpperCase(Locale.ROOT)).toList());
                    add(m);
                }, this::back);
                default -> ChatPrompt.ask(player, "&#c9ccd1Type the &#9ec5ffamount &#c9ccd1(" + HELP.get(type).toLowerCase(Locale.ROOT) + "):", a -> {
                    Double v = number(a);
                    if (v == null) { bad("That's not a number."); return; }
                    m.put("amount", whole(v));
                    add(m);
                }, this::back);
            }
        }
    }

    // ------------------------------------------------------------------ text lists (commands, description, perks)

    private static final class Lines extends Screen {
        private final String id;
        private final String key;

        Lines(Player p, String id, String key) { super(p); this.id = id; this.key = key; }

        @Override protected String title() { return Text.color("&8" + pretty(key) + " · " + id); }
        @Override protected int size() { return 54; }

        @Override
        protected void draw() {
            YamlConfiguration y = RankFile.load();
            ConfigurationSection r = RankFile.rank(y, id);
            if (r == null) { RankEditor.open(player); return; }
            List<String> list = r.getStringList(key);
            String icon = key.equals("commands") ? "COMMAND_BLOCK" : key.equals("perks") ? "NETHER_STAR" : "PAPER";
            for (int i = 0; i < Math.min(45, list.size()); i++) {
                final int idx = i;
                button(i, item(player, icon, "&r" + list.get(i), "&#5c5f66Line " + (i + 1), "", "&#9ec5ffLeft-click &#8a8f98to change", "&#9ec5ffRight-click &#8a8f98to remove"), click -> {
                    if (click.isRightClick()) change(l -> l.remove(idx));
                    else ChatPrompt.ask(player, "&#c9ccd1Type the new line:", a -> change(l -> l.set(idx, a)), () -> new Lines(player, id, key).open());
                });
            }
            String hint = key.equals("commands") ? "&#8a8f98Like: give %player% diamond 3" : "&#8a8f98Colors: & codes or &#rrggbb hex";
            button(49, item(player, "EMERALD", "&#7bd88f+ Add line", hint, "", "&#9ec5ffClick to type it"),
                    c -> ChatPrompt.ask(player, key.equals("commands")
                            ? "&#c9ccd1Type the &#9ec5ffcommand &#c9ccd1(no /, use %player%). Start with [player] to run it as the player:"
                            : "&#c9ccd1Type the &#9ec5ffline&#c9ccd1:", a -> change(l -> l.add(key.equals("commands") && a.startsWith("/") ? a.substring(1) : a)),
                            () -> new Lines(player, id, key).open()));
            button(45, item(player, "ARROW", BACK), c -> new RankEdit(player, id).open());
            filler(45, 53);
        }

        private void change(Consumer<List<String>> c) {
            YamlConfiguration y = RankFile.load();
            ConfigurationSection r = RankFile.rank(y, id);
            if (r == null) { RankEditor.open(player); return; }
            List<String> list = new ArrayList<>(r.getStringList(key));
            c.accept(list);
            r.set(key, list);
            saved(player, y, () -> new Lines(player, id, key).open());
        }
    }
}
