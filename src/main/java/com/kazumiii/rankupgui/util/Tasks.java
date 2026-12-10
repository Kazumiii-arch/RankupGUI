package com.kazumiii.rankupgui.util;

import com.kazumiii.rankupgui.RankupGUI;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.scheduler.BukkitTask;

import java.util.concurrent.TimeUnit;

/**
 * One place for scheduling, so the plugin runs on Spigot, Paper and Folia.
 * On Folia, work for a player runs on that player's region thread, and world work on the
 * location's region thread; elsewhere everything goes through the normal Bukkit scheduler.
 */
public final class Tasks {

    private static final boolean FOLIA = detect();

    private Tasks() {
    }

    private static boolean detect() {
        try {
            Class.forName("io.papermc.paper.threadedregions.RegionizedServer");
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    public static boolean isFolia() {
        return FOLIA;
    }

    private static RankupGUI plugin() {
        return RankupGUI.getInstance();
    }

    /** A handle that can be cancelled the same way on every server type. */
    public interface Handle {
        void cancel();
    }

    private static Handle of(BukkitTask t) {
        return t::cancel;
    }

    private static Handle of(io.papermc.paper.threadedregions.scheduler.ScheduledTask t) {
        return t == null ? () -> { } : t::cancel;
    }

    /** Server-wide work (commands, broadcasts, data). */
    public static void global(Runnable r) {
        if (FOLIA) Bukkit.getGlobalRegionScheduler().execute(plugin(), r);
        else Bukkit.getScheduler().runTask(plugin(), r);
    }

    public static void globalLater(Runnable r, long delayTicks) {
        if (FOLIA) Bukkit.getGlobalRegionScheduler().runDelayed(plugin(), t -> r.run(), Math.max(1, delayTicks));
        else Bukkit.getScheduler().runTaskLater(plugin(), r, delayTicks);
    }

    public static Handle globalTimer(Runnable r, long delayTicks, long periodTicks) {
        if (FOLIA) return of(Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin(), t -> r.run(), Math.max(1, delayTicks), periodTicks));
        return of(Bukkit.getScheduler().runTaskTimer(plugin(), r, delayTicks, periodTicks));
    }

    public static void async(Runnable r) {
        if (FOLIA) Bukkit.getAsyncScheduler().runNow(plugin(), t -> r.run());
        else Bukkit.getScheduler().runTaskAsynchronously(plugin(), r);
    }

    public static Handle asyncTimer(Runnable r, long delayTicks, long periodTicks) {
        if (FOLIA) return of(Bukkit.getAsyncScheduler().runAtFixedRate(plugin(), t -> r.run(),
                Math.max(1, delayTicks) * 50, periodTicks * 50, TimeUnit.MILLISECONDS));
        return of(Bukkit.getScheduler().runTaskTimerAsynchronously(plugin(), r, delayTicks, periodTicks));
    }

    /** Work on an entity (opening menus, giving items, sounds). Skipped if the entity is gone. */
    public static void entity(Entity e, Runnable r) {
        entityLater(e, r, 1);
    }

    public static void entityLater(Entity e, Runnable r, long delayTicks) {
        if (FOLIA) e.getScheduler().runDelayed(plugin(), t -> r.run(), null, Math.max(1, delayTicks));
        else Bukkit.getScheduler().runTaskLater(plugin(), r, delayTicks);
    }

    /** Work at a location (spawning or editing the hologram). */
    public static void at(Location l, Runnable r) {
        if (FOLIA) Bukkit.getRegionScheduler().execute(plugin(), l, r);
        else Bukkit.getScheduler().runTask(plugin(), r);
    }

    /** Runs now if this thread may touch the entity, otherwise schedules it. */
    public static void onEntity(Entity e, Runnable r) {
        if (!FOLIA ? Bukkit.isPrimaryThread() : Bukkit.isOwnedByCurrentRegion(e)) r.run();
        else entity(e, r);
    }
}
