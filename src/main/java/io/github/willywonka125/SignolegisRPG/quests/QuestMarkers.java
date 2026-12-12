package io.github.willywonka125.SignolegisRPG.quests;

import org.bukkit.World;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.entity.Display.Billboard;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.util.Transformation;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.generated.GeneratedQuests;
import io.github.willywonka125.SignolegisRPG.quests.generated.Giver;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.util.QuestNPC;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;

/**
 * Markers above quest NPCs, different for every player:
 * <ul>
 * <li>Yellow "!": the NPC has a quest this player can start now.</li>
 * <li>Gray "?": the player is on a quest they got from this NPC.</li>
 * </ul>
 * Each marker is a text display above the NPC, shown only to its player and never saved with the world.
 * It follows the NPC by teleporting (smoothed) rather than riding it: Spigot won't teleport an entity that
 * has passengers, which would stop Citizens moving the NPC. Which markers to show is checked twice a second for
 * NPCs within 32 blocks; existing markers move with their NPC every tick (so they keep up with wandering NPCs).
 * config.yml: quests.markers.
 */
public class QuestMarkers implements Listener {

	private static final double RANGE = 32;
	private static final long PERIOD_TICKS = 10L;
	/** How far above the NPC's head (blocks): clear of its name tag. */
	private static final double ABOVE_HEAD = 0.85;
	private static final String AVAILABLE = ChatColor.YELLOW + "" + ChatColor.BOLD + "!";
	private static final String IN_PROGRESS = ChatColor.GRAY + "" + ChatColor.BOLD + "?";

	private final Signolegis si;
	/** Each player's markers, by NPC id. */
	private final Map<UUID, Map<Integer, TextDisplay>> markers = new HashMap<>();

	public QuestMarkers(Signolegis instance) {
		si = instance;
	}

	public void start() {
		Bukkit.getScheduler().runTaskTimer(si, this::update, PERIOD_TICKS, PERIOD_TICKS);
		Bukkit.getScheduler().runTaskTimer(si, this::follow, 1L, 1L);
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		removeAll(markers.remove(e.getPlayer().getUniqueId()));
	}

	/** Removes every marker (call from onDisable; they aren't saved with the world anyway). */
	public void removeAll() {
		for (Map<Integer, TextDisplay> mine : markers.values()) {
			removeAll(mine);
		}
		markers.clear();
	}

	/** The world is unloading: its markers go. */
	public void removeInWorld(World world) {
		for (Map<Integer, TextDisplay> mine : markers.values()) {
			mine.values().removeIf(marker -> {
				if (marker.getWorld() != world) {
					return false;
				}
				marker.remove();
				return true;
			});
		}
	}

	private void update() {
		if (!si.getConfig().getBoolean("quests.markers", true)) {
			removeAll();
			return;
		}
		for (Player player : Bukkit.getOnlinePlayers()) {
			Map<Integer, TextDisplay> mine = markers.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>());
			Set<Integer> shown = new HashSet<>();
			for (NPC npc : CitizensAPI.getNPCRegistry()) {
				QuestNPC trait = npc.getTraitNullable(QuestNPC.class);
				if (trait == null || !npc.isSpawned() || npc.getEntity() == null) {
					continue;
				}
				Entity entity = npc.getEntity();
				if (entity.getWorld() != player.getWorld()
						|| entity.getLocation().distanceSquared(player.getLocation()) > RANGE * RANGE) {
					continue;
				}
				String text = markerText(player, npc, trait);
				if (text == null) {
					continue;
				}
				shown.add(npc.getId());
				Location at = markerLocation(entity);
				TextDisplay marker = mine.get(npc.getId());
				if (marker == null || !marker.isValid() || marker.getWorld() != entity.getWorld()) {
					if (marker != null) {
						marker.remove();
					}
					marker = spawn(player, at, text);
					mine.put(npc.getId(), marker);
				} else {
					if (!text.equals(marker.getText())) {
						marker.setText(text);
					}
					if (marker.getLocation().distanceSquared(at) > 0.0025) {
						marker.teleport(at); // smoothed by the teleport duration
					}
				}
			}
			// Markers for NPCs that are gone, out of range, or have nothing for the player anymore.
			for (Iterator<Map.Entry<Integer, TextDisplay>> it = mine.entrySet().iterator(); it.hasNext();) {
				Map.Entry<Integer, TextDisplay> e = it.next();
				if (!shown.contains(e.getKey())) {
					e.getValue().remove();
					it.remove();
				}
			}
		}
	}

	/** Moves every marker to its NPC (cheap: no quest checks). */
	private void follow() {
		for (Map<Integer, TextDisplay> mine : markers.values()) {
			for (Map.Entry<Integer, TextDisplay> e : mine.entrySet()) {
				TextDisplay marker = e.getValue();
				NPC npc = CitizensAPI.getNPCRegistry().getById(e.getKey());
				if (npc == null || !npc.isSpawned() || npc.getEntity() == null || !marker.isValid()
						|| marker.getWorld() != npc.getEntity().getWorld()) {
					continue; // update() sorts it out
				}
				Location at = markerLocation(npc.getEntity());
				if (marker.getLocation().distanceSquared(at) > 0.0004) {
					marker.teleport(at);
				}
			}
		}
	}

	/** What a quest giver has for a player. */
	public enum GiverState { AVAILABLE, IN_PROGRESS }

	/** @return The marker this player should see above the NPC, or null for none. */
	private String markerText(Player player, NPC npc, QuestNPC trait) {
		GiverState state = giverState(player, npc, trait);
		return state == null ? null : state == GiverState.AVAILABLE ? AVAILABLE : IN_PROGRESS;
	}

	/**
	 * @return AVAILABLE if the NPC has a quest the player can start now, IN_PROGRESS if the player is on
	 * a quest from it, else null. Also used for the locator bar.
	 */
	public GiverState giverState(Player player, NPC npc, QuestNPC trait) {
		QuestManager qm = si.getQuestManager();
		QuestRegister qr = si.getQuestRegister();
		for (String id : trait.getQuests()) {
			Quest quest = qr.getQuest(id);
			if (quest != null && qm.isVisible(player, quest) && qm.whyCannotStart(player, quest) == null) {
				return GiverState.AVAILABLE;
			}
		}
		if (!trait.getPools().isEmpty()) {
			// Generated offers: only look at offers that already exist. Before anyone has asked this giver
			// today there are none yet, but it will have some, so show the "!" anyway.
			List<Quest> offers = si.getGeneratedQuests().existingOffers(Giver.npcKey(npc.getId()));
			if (offers == null) {
				return GiverState.AVAILABLE;
			}
			for (Quest quest : offers) {
				if (qm.whyCannotStart(player, quest) == null) {
					return GiverState.AVAILABLE;
				}
			}
		}
		GeneratedQuests generated = si.getGeneratedQuests();
		String giverKey = Giver.npcKey(npc.getId());
		for (ActiveQuest aq : qm.getData(player).getActive().values()) {
			if (aq.getGiverNpc() == npc.getId() || generated.isFrom(aq.getQuestId(), giverKey)) {
				return GiverState.IN_PROGRESS;
			}
		}
		return null;
	}

	private static Location markerLocation(Entity npc) {
		return npc.getLocation().add(0, npc.getHeight() + ABOVE_HEAD, 0);
	}

	/** A text display above the NPC's name that only this player can see. */
	private TextDisplay spawn(Player player, Location at, String text) {
		TextDisplay marker = at.getWorld().spawn(at, TextDisplay.class, d -> {
			d.setVisibleByDefault(false);
			d.setPersistent(false);
			d.setBillboard(Billboard.CENTER);
			d.setText(text);
			d.setDefaultBackground(false);
			d.setBackgroundColor(Color.fromARGB(0, 0, 0, 0));
			d.setShadowed(true);
			d.setTeleportDuration(2); // glide between the per-tick moves instead of jumping
			d.setTransformation(new Transformation(new Vector3f(), new AxisAngle4f(),
					new Vector3f(1.6f, 1.6f, 1.6f), new AxisAngle4f()));
		});
		player.showEntity(si, marker);
		return marker;
	}

	private static void removeAll(Map<Integer, TextDisplay> mine) {
		if (mine == null) {
			return;
		}
		for (TextDisplay marker : mine.values()) {
			marker.remove();
		}
	}
}
