package io.github.willywonka125.SignolegisRPG.worldgen.api.event;

import io.github.willywonka125.SignolegisRPG.worldgen.api.SettlementInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** A player left a settlement (walked out, teleported away, changed world or quit). */
public final class SettlementLeaveEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final SettlementInfo settlement;

    public SettlementLeaveEvent(Player player, SettlementInfo settlement) {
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
