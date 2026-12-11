package io.github.willywonka125.SignolegisRPG.worldgen.api.event;

import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** A player walked into a settlement (checked every half second). Not fired for cancelled settlements. */
public final class SettlementEnterEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final SettlementInfo settlement;

    public SettlementEnterEvent(Player player, SettlementInfo settlement) {
        super(player);
        this.settlement = settlement;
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
