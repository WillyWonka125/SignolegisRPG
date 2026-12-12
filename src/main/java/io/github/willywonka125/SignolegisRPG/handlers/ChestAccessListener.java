package io.github.willywonka125.SignolegisRPG.handlers;

import org.bukkit.ChatColor;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.inventory.InventoryHolder;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.chests.AccessMode;
import io.github.willywonka125.SignolegisRPG.chests.ChestRegister;
import io.github.willywonka125.SignolegisRPG.chests.RegisteredChest;


public class ChestAccessListener implements Listener {

	private Signolegis si;
	private ChestRegister cr;

	/**
	 * EventHandler for access with registered chests.
	 * @param instance Signolegis plugin main class.
	 */
	public ChestAccessListener(Signolegis instance) {
		si = instance;
		cr = si.getChestRegister();
	}
	
	@EventHandler(ignoreCancelled = true)
	public void onInventoryOpenEvent(InventoryOpenEvent e) {
		//Get InventoryHolder and check if this is a registered chest.
		InventoryHolder holder = e.getInventory().getHolder();
		RegisteredChest chest = cr.getChest(holder); //Returns null if no chest is registered, so this handles non-chest inventories implicitly.
		if (chest == null) {
			return;
		}
		
		//ANYONE
		if (chest.getAccessMode() == AccessMode.ANYONE) {
			return;
		}
		
		//PERMISSION
		if (chest.getAccessMode() == AccessMode.PERMISSION) {
			// Allowed only with the chest's permission.
			if (!e.getPlayer().hasPermission(chest.getPermissionAccessName())) {
				e.setCancelled(true);
				Chat.send(e.getPlayer(), ChatColor.RED + "You don't have permission to open this chest.");
			}
		}
		
		//GIVER (PER_PLAYER giver chests are checked in ChestHandler before the copy opens; this catches the rest)
		if (chest.getAccessMode() == AccessMode.GIVER && e.getPlayer() instanceof org.bukkit.entity.Player p) {
			String denied = giverDenial(si, p, chest);
			if (denied != null) {
				e.setCancelled(true);
				Chat.send(p, denied);
			}
		}

		//GROUP
		if (chest.getAccessMode() == AccessMode.GROUP) {
			// Groups are permissions for now: signolegis.group.<name>
			if (!e.getPlayer().hasPermission("signolegis.group." + chest.getGroupAccessName())) {
				e.setCancelled(true);
				Chat.send(e.getPlayer(), ChatColor.RED + "Only members of " + chest.getGroupAccessName() + " may open this chest.");
			}
		}
	}
	
	/**
	 * GIVER chests open once the player has finished every quest the giver offers right now.
	 * @return Why the player can't open it (a chat line), or null if they can.
	 */
	public static String giverDenial(Signolegis si, org.bukkit.entity.Player player, RegisteredChest chest) {
		String giverKey = chest.getGiverKey();
		String who = giverName(giverKey);
		if (giverKey == null || si.getGeneratedQuests() == null) {
			return ChatColor.RED + "This chest belongs to nobody in particular, and it's staying shut.";
		}
		java.util.List<String> left = si.getGeneratedQuests().chestBlockers(player, giverKey);
		if (left == null) {
			return null;
		}
		if (left.isEmpty()) {
			return ChatColor.GOLD + who + ChatColor.YELLOW + ": \"That's my chest. Talk to me first, then we'll see.\"";
		}
		return ChatColor.GOLD + who + ChatColor.YELLOW + ": \"Hands off. Do the job first.\" " + ChatColor.GRAY + "(Finish "
				+ String.join(", ", left.stream().map(io.github.willywonka125.SignolegisRPG.util.Text::strip).toList()) + ")";
	}

	/** @return The giver's name for "npc:12" keys, else "The owner". */
	private static String giverName(String giverKey) {
		if (giverKey != null && giverKey.startsWith("npc:")) {
			try {
				return io.github.willywonka125.SignolegisRPG.quests.Npcs.name(Integer.parseInt(giverKey.substring(4)));
			} catch (NumberFormatException ex) {
				// fall through
			}
		}
		return "The owner";
	}

}
