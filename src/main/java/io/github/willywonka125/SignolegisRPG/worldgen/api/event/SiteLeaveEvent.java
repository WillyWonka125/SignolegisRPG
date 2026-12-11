package io.github.willywonka125.SignolegisRPG.worldgen.api.event;

import io.github.willywonka125.SignolegisRPG.worldgen.api.CountrysideInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** A player left a countryside site (walked off, teleported away, changed world or quit). */
public final class SiteLeaveEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final CountrysideInfo site;

    public SiteLeaveEvent(Player player, CountrysideInfo site) {
        super(player);
        this.site = site;
    }

    public CountrysideInfo getSite() {
        return site;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
