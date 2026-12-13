package io.github.willywonka125.SignolegisRPG.quests.generated;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;

import io.github.willywonka125.SignolegisRPG.util.QuestNPC;
import net.citizensnpcs.api.CitizensAPI;
import net.citizensnpcs.api.npc.NPC;

/**
 * template.other_npc: which other NPC {other.npc}, {other.name} and {other.place} stand for. Picked when the
 * quest is made, from the NPCs that give quests, other than the quest giver itself. template.other_npc2,
 * other_npc3 and other_npc4 do the same for {other2.*} and so on; no NPC is picked twice.
 * <pre>
 * other_npc:
 *   min_distance: 50    # blocks from the quest giver; closer NPCs are not picked
 *   max_distance: 500
 *   closest: false      # true = the closest NPC that qualifies, false = a random one
 *   pools: [farmer]     # only NPCs with one of these jobs (empty = any quest giver)
 * </pre>
 */
public record OtherNpcSpec(int minDistance, int maxDistance, boolean closest, List<String> pools) {

	/** Used when a template has {other.*} placeholders but no other_npc section. */
	public static final OtherNpcSpec DEFAULT = new OtherNpcSpec(0, 1000, false, List.of());

	public static final int MAX = 4;

	/** @return The template.* key of other NPC n (from 1): other_npc, other_npc2, ... */
	public static String key(int n) {
		return n == 1 ? "other_npc" : "other_npc" + n;
	}

	/** @return The placeholder prefix of other NPC n (from 1): other, other2, ... */
	public static String prefix(int n) {
		return n == 1 ? "other" : "other" + n;
	}

	static OtherNpcSpec load(ConfigurationSection s) {
		int min = Math.max(0, s.getInt("min_distance", 0));
		int max = s.getInt("max_distance", 1000);
		if (max <= min) {
			throw new IllegalArgumentException("other_npc: max_distance must be more than min_distance");
		}
		List<String> pools = new ArrayList<>();
		s.getStringList("pools").forEach(p -> pools.add(p.toLowerCase(Locale.ROOT)));
		return new OtherNpcSpec(min, max, s.getBoolean("closest", false), List.copyOf(pools));
	}

	/**
	 * @param taken NPC ids never picked: the quest giver and the other NPCs already chosen.
	 * @return The NPC, or null if none qualifies.
	 */
	public NPC pick(Location from, Set<Integer> taken, Random random) {
		List<NPC> found = new ArrayList<>();
		for (NPC npc : CitizensAPI.getNPCRegistry()) {
			QuestNPC q = npc.getTraitNullable(QuestNPC.class);
			if (q == null || q.isEmpty() || taken.contains(npc.getId())) {
				continue;
			}
			if (!pools.isEmpty() && q.getPools().stream().noneMatch(p -> pools.contains(p.toLowerCase(Locale.ROOT)))) {
				continue;
			}
			double d = distance(from, npc);
			if (d >= minDistance && d <= maxDistance) {
				found.add(npc);
			}
		}
		if (found.isEmpty()) {
			return null;
		}
		return closest ? found.stream().min(Comparator.comparingDouble(n -> distance(from, n))).orElse(null)
				: found.get(random.nextInt(found.size()));
	}

	/** @return Blocks from the point to the NPC; infinite if it's in another world or has no place. */
	static double distance(Location from, NPC npc) {
		Location at = npc.isSpawned() ? npc.getEntity().getLocation() : npc.getStoredLocation();
		if (at == null || at.getWorld() == null || !at.getWorld().equals(from.getWorld())) {
			return Double.POSITIVE_INFINITY;
		}
		return at.distance(from);
	}
}
