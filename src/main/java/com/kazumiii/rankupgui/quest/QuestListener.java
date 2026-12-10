package com.kazumiii.rankupgui.quest;

import com.kazumiii.rankupgui.RankupGUI;
import com.kazumiii.rankupgui.data.PlayerData;
import com.kazumiii.rankupgui.rank.Rank;
import com.kazumiii.rankupgui.rank.Requirement;
import com.kazumiii.rankupgui.util.Lang;
import com.kazumiii.rankupgui.util.Text;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTameEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerItemConsumeEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.metadata.FixedMetadataValue;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Counts what players do for "rank quests" (requirements like break_block, kill_mob, fish ...).
 * Progress only counts toward the player's next rank and starts at 0 after each rank up.
 * Blocks placed by players don't count when broken (no place-and-break farming).
 */
public final class QuestListener implements Listener {

    private static final String PLACED = "rankupgui-placed";

    private final RankupGUI plugin;
    private final Map<UUID, Double> walked = new ConcurrentHashMap<>();
    private final Map<UUID, Long> lastNotice = new ConcurrentHashMap<>();

    public QuestListener(RankupGUI plugin) {
        this.plugin = plugin;
    }

    /** Adds progress to every matching quest of the player's next rank. */
    private void count(Player p, Requirement.Type type, String target, long amount) {
        if (p == null || amount <= 0 || plugin.getConfig().getStringList("quests.disabled-worlds").contains(p.getWorld().getName())) return;
        if (p.getGameMode() == GameMode.CREATIVE && !plugin.getConfig().getBoolean("quests.count-creative", false)) return;
        PlayerData d = plugin.getData().getIfLoaded(p.getUniqueId());
        if (d == null) return;
        Rank next = plugin.getRanks().next(plugin.getRanks().pathRank(d.rank()));
        List<Requirement> reqs = next != null ? next.requirements()
                : plugin.getService().canPrestigeMore(d) ? plugin.getRanks().prestigeRequirements() : List.of();
        for (int i = 0; i < reqs.size(); i++) {
            Requirement r = reqs.get(i);
            if (r.type() != type) continue;
            if (!r.targets().isEmpty() && (target == null || !r.targets().contains(target.toUpperCase(Locale.ROOT)))) continue;
            long before = d.quest(i);
            double need = r.needed(d);
            if (before >= need) continue;
            d.addQuest(i, amount);
            if (before + amount >= need) {
                Lang.send(p, "quest.complete", "%requirement%", Text.color(r.label()));
                if (next != null && plugin.getService().missing(p, d, next.requirements()).isEmpty()) {
                    Lang.send(p, "quest.ready", "%rank%", Text.color(next.display()));
                }
            } else if (plugin.getConfig().getBoolean("quests.actionbar", true)) {
                long now = System.currentTimeMillis();
                if (now - lastNotice.getOrDefault(p.getUniqueId(), 0L) > 800) {
                    lastNotice.put(p.getUniqueId(), now);
                    p.spigot().sendMessage(net.md_5.bungee.api.ChatMessageType.ACTION_BAR,
                            net.md_5.bungee.api.chat.TextComponent.fromLegacyText(Lang.get("quest.actionbar", "%requirement%",
                                    Text.color(r.label()), "%progress%", r.progress(p, d, i))));
                }
            }
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        boolean placed = b.hasMetadata(PLACED);
        if (placed) b.removeMetadata(PLACED, plugin);
        if (b.getBlockData() instanceof Ageable age) {
            if (age.getAge() >= age.getMaximumAge()) count(e.getPlayer(), Requirement.Type.HARVEST, b.getType().name(), 1);
        }
        if (placed && plugin.getConfig().getBoolean("quests.ignore-placed-blocks", true)) return;
        count(e.getPlayer(), Requirement.Type.BREAK_BLOCK, b.getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        e.getBlock().setMetadata(PLACED, new FixedMetadataValue(plugin, true));
        count(e.getPlayer(), Requirement.Type.PLACE_BLOCK, e.getBlock().getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onDeath(EntityDeathEvent e) {
        Entity dead = e.getEntity();
        Player killer = e.getEntity().getKiller();
        if (killer == null) return;
        if (dead instanceof Player) count(killer, Requirement.Type.KILL_PLAYER, "PLAYER", 1);
        else if (!(plugin.getConfig().getBoolean("quests.ignore-spawner-mobs", true) && dead.fromMobSpawner())) {
            count(killer, Requirement.Type.KILL_MOB, dead.getType().name(), 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onFish(PlayerFishEvent e) {
        if (e.getState() == PlayerFishEvent.State.CAUGHT_FISH && e.getCaught() instanceof org.bukkit.entity.Item item) {
            count(e.getPlayer(), Requirement.Type.FISH, item.getItemStack().getType().name(), 1);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onCraft(CraftItemEvent e) {
        if (!(e.getWhoClicked() instanceof Player p) || e.getCurrentItem() == null) return;
        int amount = e.getCurrentItem().getAmount();
        if (e.isShiftClick()) {
            int min = Integer.MAX_VALUE;
            for (org.bukkit.inventory.ItemStack it : e.getInventory().getMatrix()) if (it != null && !it.getType().isAir()) min = Math.min(min, it.getAmount());
            amount *= min == Integer.MAX_VALUE ? 1 : min;
        }
        count(p, Requirement.Type.CRAFT, e.getCurrentItem().getType().name(), amount);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEat(PlayerItemConsumeEvent e) {
        count(e.getPlayer(), Requirement.Type.EAT, e.getItem().getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreed(EntityBreedEvent e) {
        if (e.getBreeder() instanceof Player p) count(p, Requirement.Type.BREED, e.getEntity().getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTame(EntityTameEvent e) {
        if (e.getOwner() instanceof Player p) count(p, Requirement.Type.TAME, e.getEntity().getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent e) {
        count(e.getEnchanter(), Requirement.Type.ENCHANT, e.getItem().getType().name(), 1);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        if (e.getTo() == null || e.getFrom().getWorld() != e.getTo().getWorld()) return;
        double dx = e.getTo().getX() - e.getFrom().getX(), dz = e.getTo().getZ() - e.getFrom().getZ();
        if (dx == 0 && dz == 0) return;
        Player p = e.getPlayer();
        if (p.isFlying() || p.isInsideVehicle() || p.isGliding()) return;
        double total = walked.merge(p.getUniqueId(), Math.min(1.5, Math.sqrt(dx * dx + dz * dz)), Double::sum);
        if (total >= 10) {
            walked.put(p.getUniqueId(), total - 10);
            count(p, Requirement.Type.WALK, null, 10);
        }
    }

    public void forget(UUID id) {
        walked.remove(id);
        lastNotice.remove(id);
    }
}
