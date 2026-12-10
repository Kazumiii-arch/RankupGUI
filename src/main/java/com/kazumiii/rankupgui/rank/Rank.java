package com.kazumiii.rankupgui.rank;

import org.bukkit.Material;

import java.util.List;

/**
 * A rank on the path, or a donor rank.
 *
 * @param index position on the path (0 = first rank); -1 for donor ranks
 * @param price donor ranks only: price in money (0 = only from the store)
 */
public record Rank(String id, int index, String display, String prefix, Material icon, int model, String group,
                   List<String> description, List<String> perks, List<Requirement> requirements, List<String> commands,
                   double price, String storeUrl) {

    public boolean donor() {
        return index < 0;
    }
}
