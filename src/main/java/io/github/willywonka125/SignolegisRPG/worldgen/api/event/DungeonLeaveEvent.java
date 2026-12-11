package io.github.willywonka125.SignolegisRPG.worldgen.api.event;

import io.github.willywonka125.SignolegisRPG.worldgen.api.DungeonInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** A player left a dungeon's bounds (or changed world / quit). */
public final class DungeonLeaveEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final DungeonInfo dungeon;

    public DungeonLeaveEvent(Player player, DungeonInfo dungeon) {
        super(player);
        this.dungeon = dungeon;
    }

    public DungeonInfo getDungeon() {
        return dungeon;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
