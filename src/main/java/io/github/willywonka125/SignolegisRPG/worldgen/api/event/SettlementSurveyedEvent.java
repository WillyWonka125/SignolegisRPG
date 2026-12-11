package io.github.willywonka125.SignolegisRPG.worldgen.api.event;

import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementInfo;
import org.bukkit.World;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/**
 * A settlement's terrain survey finished: it now has a base height, or was cancelled
 * ({@link SettlementInfo#exists()} is false). Fired on the main thread.
 */
public final class SettlementSurveyedEvent extends Event {
    private static final HandlerList HANDLERS = new HandlerList();
    private final World world;
    private final SettlementInfo settlement;

    public SettlementSurveyedEvent(World world, SettlementInfo settlement) {
        this.world = world;
        this.settlement = settlement;
    }

    public World getWorld() {
        return world;
    }

    public SettlementInfo getSettlement() {
        return settlement;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
