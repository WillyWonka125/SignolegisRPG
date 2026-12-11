package io.github.willywonka125.SignolegisRPG.worldgen.api;

import org.bukkit.NamespacedKey;

/**
 * Lets another plugin choose the loot table of chests as they generate, e.g. to put quest items
 * in a specific dungeon's boss chest via a datapack loot table.
 *
 * <p><b>Called on world-generation threads</b>, possibly concurrently: implementations must be
 * thread-safe, fast, and must not touch the world or most of the Bukkit API.
 */
@FunctionalInterface
public interface LootResolver {

    /**
     * @return the loot table to use, or null to keep {@link LootContext#defaultTable()} (or let the
     *     next resolver decide)
     */
    NamespacedKey resolve(LootContext context);
}
