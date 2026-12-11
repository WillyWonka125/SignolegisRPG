package io.github.willywonka125.SignolegisRPG.worldgen.api.event;

import io.github.willywonka125.SignolegisRPG.worldgen.api.PoiInfo;
import org.bukkit.World;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * A point of interest finished generating: a settlement building, a countryside site or one of its
 * parts, a ruin, a dungeon entrance, a volcano or a world tree. Fired on the main thread shortly
 * after its chunk generated (the chunk is usually still loaded, but check before editing blocks).
 *
 * <p>Fired once per point of interest: a regenerated chunk records its POIs again, but they are
 * already known, so no event. Only fired while SettlementsWorldGen and your plugin are running;
 * points of interest generated earlier have to be queried.
 */
public final class PoiGeneratedEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final World world;
    private final PoiInfo poi;

    public PoiGeneratedEvent(World world, PoiInfo poi) {
        this.world = world;
        this.poi = poi;
    }

    public World getWorld() {
        return world;
    }

    public PoiInfo getPoi() {
        return poi;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
