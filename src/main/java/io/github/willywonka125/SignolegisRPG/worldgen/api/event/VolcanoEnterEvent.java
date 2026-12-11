package io.github.willywonka125.SignolegisRPG.worldgen.api.event;

import io.github.willywonka125.SignolegisRPG.worldgen.api.VolcanoInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** A player came onto a volcano's cone (checked every half second). */
public final class VolcanoEnterEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final VolcanoInfo volcano;

    public VolcanoEnterEvent(Player player, VolcanoInfo volcano) {
        super(player);
        this.volcano = volcano;
    }

    public VolcanoInfo getVolcano() {
        return volcano;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
