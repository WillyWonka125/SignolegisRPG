package io.github.willywonka125.SignolegisRPG.util;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.Signolegis;

import org.bukkit.ChatColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

public class GeneralUtil implements Listener {
	
	Signolegis si = null;
	
	public GeneralUtil(Signolegis signolegis) {
		si = signolegis;
	}

	@EventHandler
	public void onPlayerChat(AsyncPlayerChatEvent e) {
		// Case-insensitive, so "Staff" and "STAFF" are caught too.
		if (e.getMessage().toLowerCase().contains("staff")) {
			if (!e.getPlayer().hasPermission("signolegis.bypassfilter")) {
				e.setCancelled(true);
				Chat.send(e.getPlayer(), ChatColor.RED + "Asking for staff gets you nowhere.");
			}
		}
		/*
		 * Kept for posterity: the original MineChat joke, from the plugin's first version.
		 *
		 * if (e.getMessage().contains("MineChat")) {
		 * 	if (e.getPlayer().hasPermission("signolegis.bypassfilter")) {
		 * 		e.setMessage("I'm using a chat app. Hate me.");
		 * 	}
		 * }
		 */
	}
	
	
}
