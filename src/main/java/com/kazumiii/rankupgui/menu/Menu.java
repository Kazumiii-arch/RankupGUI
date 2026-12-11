package com.kazumiii.rankupgui.menu;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.util.Tasks;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * Base for every GUI. Buttons are tied to slots, clicks in the player's own inventory never trigger them,
 * and nothing can be taken out or put in, so menu items can't be stolen or duplicated.
 */
public abstract class Menu implements InventoryHolder {

    private static final Map<UUID, Menu> OPEN = new HashMap<>();

    protected final Player player;
    protected Inventory inventory;
    private final Map<Integer, Consumer<ClickType>> actions = new HashMap<>();

    protected Menu(Player player) {
        this.player = player;
    }

    protected abstract String title();

    protected abstract int size();

    protected abstract void draw();

    protected void onClose() {
    }

    protected RankupGUI plugin() {
        return RankupGUI.getInstance();
    }

    public void open() {
        inventory = Bukkit.createInventory(this, size(), title());
        actions.clear();
        draw();
        OPEN.put(player.getUniqueId(), this);
        // Bedrock players (Geyser + Floodgate) get the same menu as a native form
        if (com.kazumiii.rankupgui.hooks.Bedrock.forms(player)) {
            com.kazumiii.rankupgui.hooks.Bedrock.show(player, this);
            return;
        }
        player.openInventory(inventory);
    }

    /** Redraws in place (same inventory, so the cursor doesn't jump). */
    public void refresh() {
        if (inventory == null) { open(); return; }
        actions.clear();
        inventory.clear();
        draw();
        if (com.kazumiii.rankupgui.hooks.Bedrock.forms(player)) com.kazumiii.rankupgui.hooks.Bedrock.show(player, this);
    }

    // ------------------------------------------------------------------ used by Bedrock forms

    /** The menu's title, as drawn. */
    public String formTitle() {
        return title();
    }

    /** The item in a slot (null if empty). */
    public ItemStack itemAt(int slot) {
        return inventory == null ? null : inventory.getItem(slot);
    }

    public int slots() {
        return inventory == null ? 0 : inventory.getSize();
    }

    public boolean clickable(int slot) {
        return actions.containsKey(slot);
    }

    /** A button was pressed in the Bedrock form: same as a left click on that slot. */
    public void clickFromForm(int slot) {
        Consumer<ClickType> a = actions.get(slot);
        if (a == null) return;
        Actions.clicked(player, itemAt(slot));
        a.accept(ClickType.LEFT);
    }

    /** The Bedrock form was closed without a choice. */
    public void closedForm() {
        if (OPEN.remove(player.getUniqueId(), this)) onClose();
    }

    public boolean isOpenFor(Player p) {
        return OPEN.get(p.getUniqueId()) == this;
    }

    public static void closeAll() {
        for (Menu m : new ArrayList<>(OPEN.values())) if (m.player.isOnline()) m.player.closeInventory();
        OPEN.clear();
    }

    /** Redraws the menu a player has open (after a rank up, a purchase ...). */
    public static void refreshOpen(Player p) {
        Menu m = OPEN.get(p.getUniqueId());
        if (m != null) Tasks.entity(p, m::refresh);
    }

    protected void set(int slot, ItemStack item, Consumer<ClickType> action) {
        if (slot < 0 || slot >= inventory.getSize()) return;
        inventory.setItem(slot, item);
        if (action != null) actions.put(slot, action);
        else actions.remove(slot);
    }

    public void handleClick(InventoryClickEvent e) {
        e.setCancelled(true);
        if (e.getAction() == InventoryAction.COLLECT_TO_CURSOR) return;
        Inventory clicked = e.getClickedInventory();
        if (clicked == null || !clicked.equals(e.getInventory())) return;
        Consumer<ClickType> a = actions.get(e.getSlot());
        if (a != null) {
            Actions.clicked(player, e.getCurrentItem());
            a.accept(e.getClick());
        }
    }

    public void handleDrag(InventoryDragEvent e) {
        int top = e.getInventory().getSize();
        for (int raw : e.getRawSlots()) if (raw < top) { e.setCancelled(true); return; }
    }

    public void handleClose(InventoryCloseEvent e) {
        OPEN.remove(player.getUniqueId(), this);
        onClose();
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
