package io.github.willywonka125.SignolegisRPG.quests.bosses;

import java.util.ArrayList;
import java.util.Map;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.Objective;
import io.github.willywonka125.SignolegisRPG.quests.Quest;
import io.github.willywonka125.SignolegisRPG.quests.QuestManager;
import io.github.willywonka125.SignolegisRPG.quests.Stage;
import io.github.willywonka125.SignolegisRPG.quests.objectives.FindObjective;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * Runs FIND objectives: within 16 blocks of the hidden item the holder (only) sees sparkles, within 8 a hint,
 * and within 2 they find it.
 */
public class FindSpots {

	private final Signolegis si;

	public FindSpots(Signolegis instance) {
		si = instance;
	}

	public void start() {
		Bukkit.getScheduler().runTaskTimer(si, this::tick, 40L, 10L);
	}

	private void tick() {
		QuestManager qm = si.getQuestManager();
		for (Player p : Bukkit.getOnlinePlayers()) {
			for (ActiveQuest aq : new ArrayList<>(qm.getData(p).getActive().values())) {
				Quest quest = si.getQuestRegister().getQuest(aq.getQuestId());
				Stage stage = quest == null ? null : qm.currentStage(quest, aq);
				if (stage == null) {
					continue;
				}
				for (Map.Entry<String, Objective> e : stage.getObjectives().entrySet()) {
					if (e.getValue() instanceof FindObjective find && qm.getProgress(p, aq, e.getKey(), find) < 1) {
						check(p, quest, find);
					}
				}
			}
		}
	}

	private void check(Player p, Quest quest, FindObjective find) {
		if (!p.getWorld().getName().equals(find.getWorld())) {
			return;
		}
		double dx = p.getLocation().getX() - find.getX(), dz = p.getLocation().getZ() - find.getZ();
		if (dx * dx + dz * dz > 18 * 18) {
			return; // far away: don't load the chunk for a "surface" spot
		}
		Location spot = find.spot();
		if (spot == null) {
			return;
		}
		double d2 = p.getLocation().distanceSquared(spot);
		if (d2 > 16 * 16) {
			return;
		}
		p.spawnParticle(Particle.END_ROD, spot.clone().add(0, 0.6, 0), 4, 0.2, 0.3, 0.2, 0.01);
		if (d2 > 2.5 * 2.5) {
			if (d2 <= 8 * 8) {
				p.spigot().sendMessage(net.md_5.bungee.api.ChatMessageType.ACTION_BAR,
						net.md_5.bungee.api.chat.TextComponent.fromLegacyText(ChatColor.LIGHT_PURPLE + Text.color(find.getHint())));
			}
			return;
		}
		p.playSound(spot, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1f, 1.2f);
		p.spawnParticle(Particle.ENCHANT, spot.clone().add(0, 1, 0), 40, 0.4, 0.6, 0.4, 0.5);
		si.getQuestItems().give(p, quest, find.getItem());
		si.getQuestManager().addProgress(p, FindObjective.class, o -> o.getKey().equals(find.getKey()) ? 1 : 0);
	}
}
