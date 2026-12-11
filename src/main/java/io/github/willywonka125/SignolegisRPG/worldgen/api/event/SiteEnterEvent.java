package io.github.willywonka125.SignolegisRPG.worldgen.api.event;

import io.github.willywonka125.SignolegisRPG.worldgen.api.CountrysideInfo;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

/** A player came onto a countryside site: inside the horizontal footprint of one of the site's buildings, fields or camp, or within 4 blocks of it; checked every half second; only for sites that were built. */
public final class SiteEnterEvent extends PlayerEvent {
    private static final HandlerList HANDLERS = new HandlerList();
    private final CountrysideInfo site;

    public SiteEnterEvent(Player player, CountrysideInfo site) {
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
