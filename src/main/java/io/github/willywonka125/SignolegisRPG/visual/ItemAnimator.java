package io.github.willywonka125.SignolegisRPG.visual;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import com.comphenix.protocol.PacketType;
import com.comphenix.protocol.events.ListenerPriority;
import com.comphenix.protocol.events.PacketAdapter;
import com.comphenix.protocol.events.PacketContainer;
import com.comphenix.protocol.events.PacketEvent;

import io.github.willywonka125.SignolegisRPG.Signolegis;

/**
 * Animated item names, done on the player's screen only (needs ProtocolLib). The real item never changes, so
 * stacking, clicking and saving behave normally. Outgoing item packets get the name rewritten with the current
 * animation frame, and a short repeating task resends the inventory of players who carry an animated item.
 * The item held in either hand keeps its static name: a changing held item makes the client replay the
 * item-switch bob on every frame.
 * <p>
 * To animate another item: {@code animator.add(new ItemAnimator.Animated() { ... })}.
 * (Items on the ground and inside open chests/menus other than the player's own inventory keep their static name
 * where the packet isn't rewritten; menus are rewritten but only refresh when the menu redraws.)
 */
public class ItemAnimator extends PacketAdapter {

	/** One animated item type. */
	public interface Animated {
		/** @return true if this item should be animated (check its hidden tag, not its name). */
		boolean matches(ItemStack item);

		/** @return The display name for this animation time (milliseconds). */
		String name(long millis);
	}

	private final Signolegis si;
	private final List<Animated> animated = new ArrayList<>();

	public ItemAnimator(Signolegis si) {
		super(si, ListenerPriority.NORMAL, PacketType.Play.Server.SET_SLOT, PacketType.Play.Server.WINDOW_ITEMS);
		this.si = si;
	}

	public void add(Animated a) {
		animated.add(a);
	}

	/** Starts listening for packets and the refresh task. */
	public void start() {
		com.comphenix.protocol.ProtocolLibrary.getProtocolManager().addPacketListener(this);
		Bukkit.getScheduler().runTaskTimer(si, this::refresh, 20L, Math.max(1, si.getConfig().getInt("visual.animated_names.interval_ticks", 4)));
	}

	public void stop() {
		com.comphenix.protocol.ProtocolLibrary.getProtocolManager().removePacketListener(this);
	}

	// -- Packets ----------------------------------------

	@Override
	public void onPacketSending(PacketEvent e) {
		try {
			PacketContainer packet = e.getPacket().deepClone();
			long now = System.currentTimeMillis();
			boolean changed = false;
			if (e.getPacketType() == PacketType.Play.Server.SET_SLOT) {
				ItemStack it = packet.getItemModifier().read(0);
				int window = packet.getIntegers().read(0);
				int slot = packet.getIntegers().read(2);
				ItemStack out = isHandSlot(e.getPlayer(), window, slot) ? it : rewrite(it, now);
				if (out != it) {
					packet.getItemModifier().write(0, out);
					changed = true;
				}
			} else {
				List<ItemStack> items = packet.getItemListModifier().read(0);
				int window = packet.getIntegers().read(0);
				List<ItemStack> outList = new ArrayList<>(items.size());
				for (int slot = 0; slot < items.size(); slot++) {
					ItemStack it = items.get(slot);
					// Every window ends with the player's 36 slots; the hotbar is the last 9 of them.
					boolean hand = window == 0 ? isHandSlot(e.getPlayer(), window, slot)
							: slot == items.size() - 9 + e.getPlayer().getInventory().getHeldItemSlot();
					ItemStack out = hand ? it : rewrite(it, now);
					changed |= out != it;
					outList.add(out);
				}
				if (changed) {
					packet.getItemListModifier().write(0, outList);
				}
			}
			if (changed) {
				e.setPacket(packet);
			}
		} catch (RuntimeException ex) {
			// Never break a player's inventory over a cosmetic effect.
			si.getLogger().fine("ItemAnimator skipped a packet: " + ex.getMessage());
		}
	}

	/** @return true if this window slot is what the player holds in their main hand or offhand. */
	private boolean isHandSlot(Player p, int window, int slot) {
		int held = p.getInventory().getHeldItemSlot();
		if (window == 0) { // the player's own inventory: hotbar is 36-44, offhand 45
			return slot == 36 + held || slot == 45;
		}
		// An open menu: its own slots come first, then 27 storage slots, then the hotbar.
		return slot == p.getOpenInventory().getTopInventory().getSize() + 27 + held;
	}

	private ItemStack rewrite(ItemStack item, long now) {
		if (item == null || item.getType().isAir() || !item.hasItemMeta()) {
			return item;
		}
		for (Animated a : animated) {
			if (a.matches(item)) {
				ItemStack copy = item.clone();
				ItemMeta meta = copy.getItemMeta();
				meta.setDisplayName(a.name(now));
				copy.setItemMeta(meta);
				return copy;
			}
		}
		return item;
	}

	// -- Refresh ----------------------------------------

	/** Resends the inventory of players who carry an animated item (only when it's safe: no menu open, nothing on the cursor). */
	private void refresh() {
		for (Player p : Bukkit.getOnlinePlayers()) {
			if (p.getOpenInventory().getType() != InventoryType.CRAFTING) {
				continue;
			}
			ItemStack cursor = p.getItemOnCursor();
			if (cursor != null && !cursor.getType().isAir()) {
				continue;
			}
			if (carries(p)) {
				p.updateInventory();
			}
		}
	}

	private boolean carries(Player p) {
		for (ItemStack it : p.getInventory().getStorageContents()) {
			if (isAnimated(it)) {
				return true;
			}
		}
		return isAnimated(p.getInventory().getItemInOffHand());
	}

	private boolean isAnimated(ItemStack it) {
		if (it == null || it.getType().isAir() || !it.hasItemMeta()) {
			return false;
		}
		for (Animated a : animated) {
			if (a.matches(it)) {
				return true;
			}
		}
		return false;
	}

	// -- Colour helper ----------------------------------

	/**
	 * A gradient that ripples: each letter blends between two hex colours following a moving wave.
	 * @param millis The animation time; one full ripple takes {@code periodMillis}.
	 */
	public static String wave(String text, int from, int to, long millis, long periodMillis, double ripple) {
		StringBuilder sb = new StringBuilder();
		double phase = (millis % periodMillis) / (double) periodMillis * Math.PI * 2;
		for (int i = 0; i < text.length(); i++) {
			double t = 0.5 + 0.5 * Math.sin(phase - i * ripple);
			int r = (int) Math.round(((from >> 16) & 0xFF) * (1 - t) + ((to >> 16) & 0xFF) * t);
			int g = (int) Math.round(((from >> 8) & 0xFF) * (1 - t) + ((to >> 8) & 0xFF) * t);
			int b = (int) Math.round((from & 0xFF) * (1 - t) + (to & 0xFF) * t);
			sb.append(net.md_5.bungee.api.ChatColor.of(new java.awt.Color(r, g, b))).append(text.charAt(i));
		}
		return sb.toString();
	}
}
