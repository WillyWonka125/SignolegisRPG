package io.github.willywonka125.SignolegisRPG.worldgen.api.event;

import io.github.willywonka125.SignolegisRPG.worldgen.api.WorldTreeInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** A player left a world tree's canopy (walked out, teleported away, changed world or quit). */
public final class WorldTreeLeaveEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final WorldTreeInfo tree;

    public WorldTreeLeaveEvent(Player player, WorldTreeInfo tree) {
        super(player);
        this.tree = tree;
    }

    public WorldTreeInfo getTree() {
        return tree;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
