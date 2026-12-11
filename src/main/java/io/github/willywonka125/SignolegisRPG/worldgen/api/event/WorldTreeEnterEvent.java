package io.github.willywonka125.SignolegisRPG.worldgen.api.event;

import io.github.willywonka125.SignolegisRPG.worldgen.api.WorldTreeInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** A player came under a world tree: within the tree's canopy (horizontal distance from the trunk centre up to {@link io.github.willywonka125.SignolegisRPG.worldgen.api.WorldTreeInfo#canopyRadius()}); checked every half second. */
public final class WorldTreeEnterEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final WorldTreeInfo tree;

    public WorldTreeEnterEvent(Player player, WorldTreeInfo tree) {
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
