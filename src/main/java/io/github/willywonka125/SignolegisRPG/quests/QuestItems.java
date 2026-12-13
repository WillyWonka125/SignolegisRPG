package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.ChatColor;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.Signolegis;

/**
 * Quest items (quest setting quest_items): made for one player and one quest, e.g. the relic a boss drops.
 * <ul>
 * <li>Tagged in hidden item data with "&lt;quest id&gt;:&lt;key&gt;" and the owner, so a renamed item can't stand in.</li>
 * <li>Can't be dropped, put in chests or item frames, or picked up by anyone else.</li>
 * <li>Kept when the player dies.</li>
 * <li>Removed when the quest ends (handed in, abandoned or ended), and on join if its quest isn't active.</li>
 * </ul>
 * DELIVER and COLLECT take them with { quest_item: relic } in their items list.
 */
public class QuestItems implements Listener {

	private static NamespacedKey tagKey;
	private static NamespacedKey ownerKey;

	private final Signolegis si;
	/** Quest items taken out of death drops, given back on respawn. */
	private final Map<UUID, List<ItemStack>> keptOnDeath = new HashMap<>();

	public QuestItems(Signolegis instance) {
		si = instance;
		keys();
	}

	private static void keys() {
		if (tagKey == null) {
			JavaPlugin plugin = JavaPlugin.getPlugin(Signolegis.class);
			tagKey = new NamespacedKey(plugin, "quest_item");
			ownerKey = new NamespacedKey(plugin, "quest_item_owner");
		}
	}

	/** @return "&lt;quest id&gt;:&lt;key&gt;" for the tag. */
	public static String tag(String questId, String key) {
		return questId + ":" + key;
	}

	/** @return The item's quest item tag, or null if it isn't one. */
	public static String tagOf(ItemStack item) {
		if (item == null || !item.hasItemMeta()) {
			return null;
		}
		keys();
		return item.getItemMeta().getPersistentDataContainer().get(tagKey, PersistentDataType.STRING);
	}

	public static boolean isQuestItem(ItemStack item) {
		return tagOf(item) != null;
	}

	private static UUID ownerOf(ItemStack item) {
		if (item == null || !item.hasItemMeta()) {
			return null;
		}
		String s = item.getItemMeta().getPersistentDataContainer().get(ownerKey, PersistentDataType.STRING);
		try {
			return s == null ? null : UUID.fromString(s);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}

	/** Makes the quest item for this player. */
	public ItemStack create(Quest quest, QuestItemDef def, Player owner) {
		ItemStack item = new ItemStack(def.material());
		ItemMeta meta = item.getItemMeta();
		meta.setDisplayName(def.name());
		List<String> lore = new ArrayList<>(def.lore());
		lore.add(ChatColor.DARK_GRAY + "Quest item: " + ChatColor.stripColor(quest.getName()));
		meta.setLore(lore);
		if (def.glint()) {
			meta.addEnchant(Enchantment.UNBREAKING, 1, true);
			meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
		}
		PersistentDataContainer pdc = meta.getPersistentDataContainer();
		pdc.set(tagKey, PersistentDataType.STRING, tag(quest.getId(), def.key()));
		pdc.set(ownerKey, PersistentDataType.STRING, owner.getUniqueId().toString());
		item.setItemMeta(meta);
		if (def.gear() != null) {
			def.gear().apply(item);
		}
		return item;
	}

	/**
	 * Gives the player a quest's item; if the inventory is full it drops at their feet, and only they can pick it up.
	 * @return false if the quest has no item with that key.
	 */
	public boolean give(Player player, Quest quest, String key) {
		QuestItemDef def = quest.getQuestItem(key);
		if (def == null) {
			si.getLogger().warning("Quest '" + quest.getId() + "' has no quest item '" + key + "'.");
			return false;
		}
		ItemStack item = create(quest, def, player);
		for (ItemStack left : player.getInventory().addItem(item).values()) {
			Item dropped = player.getWorld().dropItem(player.getLocation(), left);
			dropped.setOwner(player.getUniqueId());
			dropped.setUnlimitedLifetime(true);
		}
		Chat.send(player, ChatColor.GOLD + "You got " + def.name() + ChatColor.GOLD + ".");
		return true;
	}

	/** Removes every item of this quest from the player (inventory, cursor, kept-on-death). */
	public void removeAll(Player player, String questId) {
		String prefix = questId + ":";
		ItemStack[] contents = player.getInventory().getContents();
		boolean changed = false;
		for (int i = 0; i < contents.length; i++) {
			String t = tagOf(contents[i]);
			if (t != null && t.startsWith(prefix)) {
				contents[i] = null;
				changed = true;
			}
		}
		if (changed) {
			player.getInventory().setContents(contents);
		}
		String cursor = tagOf(player.getItemOnCursor());
		if (cursor != null && cursor.startsWith(prefix)) {
			player.setItemOnCursor(null);
		}
		List<ItemStack> kept = keptOnDeath.get(player.getUniqueId());
		if (kept != null) {
			kept.removeIf(it -> {
				String t = tagOf(it);
				return t != null && t.startsWith(prefix);
			});
			saveKept(player.getUniqueId());
		}
	}

	// -- Cleanup ------------------------------------

	@EventHandler(priority = EventPriority.MONITOR)
	public void onComplete(QuestCompleteEvent e) {
		removeAll(e.getPlayer(), e.getQuest().getId());
	}

	@EventHandler(priority = EventPriority.MONITOR)
	public void onAbandon(QuestAbandonEvent e) {
		removeAll(e.getPlayer(), e.getQuestId());
	}

	/** Items whose quest the player no longer has (reset, deleted quest...) disappear on join. */
	@EventHandler
	public void onJoin(PlayerJoinEvent e) {
		Player player = e.getPlayer();
		ItemStack[] contents = player.getInventory().getContents();
		boolean changed = false;
		for (int i = 0; i < contents.length; i++) {
			String t = tagOf(contents[i]);
			if (t == null) {
				continue;
			}
			String questId = t.substring(0, Math.max(0, t.lastIndexOf(':')));
			if (si.getQuestManager().getData(player).getActive(questId) == null) {
				contents[i] = null;
				changed = true;
			}
		}
		if (changed) {
			player.getInventory().setContents(contents);
		}
	}

	// -- Protection ---------------------------------

	@EventHandler(ignoreCancelled = true)
	public void onDrop(PlayerDropItemEvent e) {
		if (isQuestItem(e.getItemDrop().getItemStack())) {
			e.setCancelled(true);
			Chat.send(e.getPlayer(), ChatColor.RED + "You can't drop a quest item.");
		}
	}

	/** Quest items stay in the player's own inventory: not into chests, furnaces, other players' views. */
	@EventHandler(ignoreCancelled = true)
	public void onClick(InventoryClickEvent e) {
		InventoryType top = e.getView().getTopInventory().getType();
		if (top == InventoryType.CRAFTING || top == InventoryType.CREATIVE) {
			return; // only the player's own inventory is open
		}
		if (DeliveryScreen.isScreen(e.getView().getTopInventory())) {
			return; // handing in; anything not taken comes straight back
		}
		ItemStack hotbar = e.getHotbarButton() >= 0 ? e.getWhoClicked().getInventory().getItem(e.getHotbarButton()) : null;
		boolean involved = isQuestItem(e.getCurrentItem()) || isQuestItem(e.getCursor()) || isQuestItem(hotbar)
				|| (e.getClick().name().contains("OFFHAND") && isQuestItem(e.getWhoClicked().getInventory().getItemInOffHand()));
		if (involved) {
			e.setCancelled(true);
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onDrag(InventoryDragEvent e) {
		InventoryType top = e.getView().getTopInventory().getType();
		if (top != InventoryType.CRAFTING && top != InventoryType.CREATIVE && isQuestItem(e.getOldCursor())
				&& !DeliveryScreen.isScreen(e.getView().getTopInventory())) {
			e.setCancelled(true);
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onFrame(PlayerInteractEntityEvent e) {
		if (e.getRightClicked() instanceof ItemFrame && isQuestItem(e.getPlayer().getInventory().getItem(e.getHand()))) {
			e.setCancelled(true);
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onPickup(EntityPickupItemEvent e) {
		ItemStack item = e.getItem().getItemStack();
		if (!isQuestItem(item)) {
			return;
		}
		UUID owner = ownerOf(item);
		if (!(e.getEntity() instanceof Player p) || (owner != null && !owner.equals(p.getUniqueId()))) {
			e.setCancelled(true);
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onHopper(InventoryPickupItemEvent e) {
		if (isQuestItem(e.getItem().getItemStack())) {
			e.setCancelled(true);
		}
	}

	@EventHandler(ignoreCancelled = true)
	public void onDespawn(ItemDespawnEvent e) {
		if (isQuestItem(e.getEntity().getItemStack())) {
			e.setCancelled(true);
		}
	}

	@EventHandler(priority = EventPriority.HIGH)
	public void onDeath(PlayerDeathEvent e) {
		if (e.getKeepInventory()) {
			return;
		}
		List<ItemStack> kept = new ArrayList<>();
		e.getDrops().removeIf(it -> {
			if (isQuestItem(it)) {
				kept.add(it);
				return true;
			}
			return false;
		});
		if (!kept.isEmpty()) {
			keptOnDeath.computeIfAbsent(e.getEntity().getUniqueId(), k -> new ArrayList<>()).addAll(kept);
			saveKept(e.getEntity().getUniqueId()); // survives quitting on the death screen or a restart
		}
	}

	private java.io.File keptFile() {
		return new java.io.File(si.getDataFolder(), "kept_quest_items.yml");
	}

	/** Writes (or, if nothing is kept, removes) this player's kept items to kept_quest_items.yml. */
	private void saveKept(UUID uuid) {
		java.io.File file = keptFile();
		org.bukkit.configuration.file.YamlConfiguration yml = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(file);
		List<ItemStack> kept = keptOnDeath.get(uuid);
		yml.set(uuid.toString(), kept == null || kept.isEmpty() ? null : kept);
		try {
			yml.save(file);
		} catch (java.io.IOException ex) {
			si.getLogger().warning("Could not save kept_quest_items.yml: " + ex.getMessage());
		}
	}

	/** Gives back items kept from a death the player never respawned from (quit, or restart). */
	@EventHandler
	public void onJoinKept(PlayerJoinEvent e) {
		UUID uuid = e.getPlayer().getUniqueId();
		if (keptOnDeath.containsKey(uuid) || e.getPlayer().isDead()) {
			return;
		}
		List<?> saved = org.bukkit.configuration.file.YamlConfiguration.loadConfiguration(keptFile()).getList(uuid.toString());
		if (saved == null || saved.isEmpty()) {
			return;
		}
		for (Object o : saved) {
			if (o instanceof ItemStack it) {
				for (ItemStack left : e.getPlayer().getInventory().addItem(it).values()) {
					Item dropped = e.getPlayer().getWorld().dropItem(e.getPlayer().getLocation(), left);
					dropped.setOwner(uuid);
					dropped.setUnlimitedLifetime(true);
				}
			}
		}
		saveKept(uuid);
		Chat.send(e.getPlayer(), ChatColor.YELLOW + "Your quest items were returned to you.");
	}

	@EventHandler
	public void onRespawn(PlayerRespawnEvent e) {
		List<ItemStack> kept = keptOnDeath.remove(e.getPlayer().getUniqueId());
		if (kept != null) {
			saveKept(e.getPlayer().getUniqueId());
			for (ItemStack left : e.getPlayer().getInventory().addItem(kept.toArray(new ItemStack[0])).values()) {
				Item dropped = e.getPlayer().getWorld().dropItem(e.getRespawnLocation(), left);
				dropped.setOwner(e.getPlayer().getUniqueId());
				dropped.setUnlimitedLifetime(true);
			}
		}
	}
}
