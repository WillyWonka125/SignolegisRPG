package io.github.willywonka125.SignolegisRPG.worlds;

import java.util.Set;

import io.github.willywonka125.SignolegisRPG.quests.Objective;
import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.quests.objectives.BossObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.DeliverObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.EnterObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.FindObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.KillObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.LocationObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.TalkObjective;

/** Whether a quest can still be done once a world and the NPCs in it are gone. */
final class WorldTies {

	private WorldTies() {
	}

	/** @return true if the objective takes place in the world, or needs one of these NPCs. */
	static boolean needs(Objective objective, String world, Set<Integer> npcs) {
		String where = null;
		if (objective instanceof LocationObjective o) {
			where = o.getWorld();
		} else if (objective instanceof KillObjective o) {
			where = o.getWorld();
		} else if (objective instanceof BossObjective o) {
			where = o.getWorld();
		} else if (objective instanceof FindObjective o) {
			where = o.getWorld();
		} else if (objective instanceof EnterObjective o) {
			where = o.getWorld();
		} else if (objective instanceof TalkObjective o) {
			return npcs.contains(o.getNpcId());
		} else if (objective instanceof DeliverObjective o) {
			return npcs.contains(o.getNpcId());
		} else if (objective instanceof io.github.willywonka125.SignolegisRPG.quests.objectives.PayObjective o) {
			return npcs.contains(o.getNpcId());
		}
		return world.equalsIgnoreCase(where);
	}

	/** @return true if the current stage (index fromStage) or a later one needs the world or one of the NPCs. */
	static boolean needs(Quest quest, int fromStage, String world, Set<Integer> npcs) {
		for (int i = Math.max(0, fromStage); i < quest.getStages().size(); i++) {
			if (quest.getStages().get(i).getObjectives().values().stream().anyMatch(o -> needs(o, world, npcs))) {
				return true;
			}
		}
		return false;
	}
}
