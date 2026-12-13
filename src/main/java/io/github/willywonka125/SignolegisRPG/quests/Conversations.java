package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.quests.objectives.DeliverObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.PayObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.TalkObjective;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.util.Text;
import net.citizensnpcs.api.npc.NPC;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;

/**
 * Runs conversations on TALK / DELIVER objectives (see {@link Conversation}). Right-clicking the NPC starts one;
 * [Next] in chat or another right-click shows the next line; choices are clicked in chat. When it ends, the
 * objective counts (for DELIVER, once the items are handed in on the DeliveryScreen that opens then). Conversations are kept in memory only: walking away, logging
 * out or waiting too long drops it, and the next click starts it over.
 */
public class Conversations {

	/** Further than this from the NPC and the conversation is dropped. */
	private static final double MAX_DISTANCE = 10;
	private static final long TIMEOUT_MS = 5 * 60 * 1000;

	private final QuestManager qm;
	private final QuestRegister qr;
	private final Map<UUID, Talk> talks = new HashMap<>();
	private int nextToken = 1;

	/** One player's conversation in progress. line = index of the line shown last (-1 = none yet). */
	private static final class Talk {
		final String questId;
		final int stage;
		final String objectiveId;
		final int npcId;
		final Conversation conversation;
		final int token;
		int line = -1;
		long lastTime = System.currentTimeMillis();

		Talk(String questId, int stage, String objectiveId, int npcId, Conversation conversation, int token) {
			this.questId = questId;
			this.stage = stage;
			this.objectiveId = objectiveId;
			this.npcId = npcId;
			this.conversation = conversation;
			this.token = token;
		}
	}

	Conversations(QuestManager qm, QuestRegister qr) {
		this.qm = qm;
		this.qr = qr;
	}

	/** Forgets the player's conversation (they quit). */
	void forget(Player player) {
		talks.remove(player.getUniqueId());
	}

	/**
	 * The player right-clicked an NPC: continues their conversation with it, or starts one if an objective of
	 * theirs has a conversation with this NPC.
	 * @return true if the click was used for a conversation.
	 */
	public boolean onClick(Player player, NPC npc) {
		Talk talk = current(player);
		if (talk != null && talk.npcId == npc.getId()) {
			talk.lastTime = System.currentTimeMillis();
			Conversation.Line shown = talk.line >= 0 ? talk.conversation.getLines().get(talk.line) : null;
			if (shown != null && !shown.choices().isEmpty()) {
				showChoices(player, talk, shown); // waiting for a choice: show them again
			} else {
				next(player, talk);
			}
			return true;
		}
		for (ActiveQuest aq : qm.getData(player).getActive().values()) {
			Quest quest = qr.getQuest(aq.getQuestId());
			Stage stage = qm.currentStage(quest, aq);
			if (stage == null) {
				continue;
			}
			for (Map.Entry<String, Conversation> e : stage.getConversations().entrySet()) {
				Objective obj = stage.getObjectives().get(e.getKey());
				if (obj == null || aq.getProgress(e.getKey()) >= obj.getRequired()) {
					continue;
				}
				boolean here = obj instanceof TalkObjective t ? t.getNpcId() == npc.getId()
						: obj instanceof PayObjective p ? p.getNpcId() == npc.getId()
						: obj instanceof DeliverObjective d && d.getNpcId() == npc.getId() && d.hasItems(player);
				if (here) {
					Talk started = new Talk(quest.getId(), aq.getStage(), e.getKey(), npc.getId(), e.getValue(), nextToken++);
					talks.put(player.getUniqueId(), started);
					next(player, started);
					return true;
				}
			}
		}
		return false;
	}

	/** /quests talk next &lt;token&gt; */
	public void clickNext(Player player, int token) {
		Talk talk = checked(player, token);
		if (talk == null) {
			return;
		}
		Conversation.Line shown = talk.line >= 0 ? talk.conversation.getLines().get(talk.line) : null;
		if (shown != null && !shown.choices().isEmpty()) {
			showChoices(player, talk, shown);
			return;
		}
		next(player, talk);
	}

	/** /quests talk choose &lt;token&gt; &lt;n&gt; (n = index among all of the line's choices). */
	public void clickChoice(Player player, int token, int n) {
		Talk talk = checked(player, token);
		if (talk == null || talk.line < 0) {
			return;
		}
		Conversation.Line shown = talk.conversation.getLines().get(talk.line);
		ActiveQuest aq = qm.getData(player).getActive(talk.questId);
		if (n < 0 || n >= shown.choices().size() || aq == null) {
			return;
		}
		Conversation.Choice choice = shown.choices().get(n);
		if (!FlagTest.passes(choice.condition(), aq.getFlags()) || tooDear(player, talk, aq, shown).contains(choice)) {
			return;
		}
		player.sendMessage(ChatColor.GRAY + "[" + player.getName() + "] " + ChatColor.ITALIC + fill(player, choice.text()));
		if (choice.reply() != null) {
			QuestManager.speak(player, speakerName(player, talk, null), fill(player, choice.reply()));
		}
		finish(player, talk, choice);
	}

	/** @return The player's conversation if it is still valid, else null (and it's dropped). */
	private Talk current(Player player) {
		Talk talk = talks.get(player.getUniqueId());
		if (talk == null) {
			return null;
		}
		ActiveQuest aq = qm.getData(player).getActive(talk.questId);
		if (aq == null || aq.getStage() != talk.stage || System.currentTimeMillis() - talk.lastTime > TIMEOUT_MS) {
			talks.remove(player.getUniqueId());
			return null;
		}
		return talk;
	}

	/** For chat clicks: the conversation, if the token matches and the player is still near the NPC. */
	private Talk checked(Player player, int token) {
		Talk talk = current(player);
		if (talk == null || talk.token != token) {
			player.sendMessage(ChatColor.GRAY + "That conversation is over. Talk to them again to start it over.");
			return null;
		}
		NPC npc = Npcs.get(talk.npcId);
		Location at = npc != null && npc.isSpawned() ? npc.getEntity().getLocation() : null;
		if (at == null || at.getWorld() != player.getWorld() || at.distance(player.getLocation()) > MAX_DISTANCE) {
			talks.remove(player.getUniqueId());
			player.sendMessage(ChatColor.GRAY + "You walked away from the conversation. Talk to them again to start it over.");
			return null;
		}
		talk.lastTime = System.currentTimeMillis();
		return talk;
	}

	/** Shows the next line whose "if" passes; ends the conversation after the last one. */
	private void next(Player player, Talk talk) {
		ActiveQuest aq = qm.getData(player).getActive(talk.questId);
		if (aq == null) {
			talks.remove(player.getUniqueId());
			return;
		}
		int i = nextLine(talk, aq, talk.line + 1);
		if (i < 0) {
			finish(player, talk, null);
			return;
		}
		talk.line = i;
		Conversation.Line line = talk.conversation.getLines().get(i);
		boolean hasChoices = !line.choices().isEmpty() && line.choices().stream()
				.anyMatch(c -> FlagTest.passes(c.condition(), aq.getFlags()));
		boolean last = !hasChoices && nextLine(talk, aq, i + 1) < 0;

		String speaker = speakerName(player, talk, line.speaker());
		String text = fill(player, line.text());
		TextComponent msg = new TextComponent(Conversation.PLAYER.equals(line.speaker())
				? ChatColor.GRAY + "[" + speaker + "] " + ChatColor.ITALIC + Text.color(text)
				: ChatColor.GOLD + "[" + speaker + "] " + ChatColor.WHITE + Text.color(text));
		if (!last && !hasChoices) {
			TextComponent button = new TextComponent(ChatColor.GREEN + " [Next]");
			button.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/quests talk next " + talk.token));
			button.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
					new net.md_5.bungee.api.chat.hover.content.Text("Continue (or right-click them again)")));
			msg.addExtra(button);
		}
		player.spigot().sendMessage(msg);
		player.playSound(player.getLocation(), Sound.UI_BUTTON_CLICK, 0.3f, 1.4f);
		if (hasChoices) {
			showChoices(player, talk, line);
		} else if (last) {
			finish(player, talk, null);
		}
	}

	/** @return The index of the first line from 'from' on whose "if" passes, or -1. */
	private static int nextLine(Talk talk, ActiveQuest aq, int from) {
		List<Conversation.Line> lines = talk.conversation.getLines();
		for (int i = from; i < lines.size(); i++) {
			if (FlagTest.passes(lines.get(i).condition(), aq.getFlags())) {
				return i;
			}
		}
		return -1;
	}

	private void showChoices(Player player, Talk talk, Conversation.Line line) {
		ActiveQuest aq = qm.getData(player).getActive(talk.questId);
		if (aq == null) {
			return;
		}
		List<TextComponent> shown = new ArrayList<>();
		Set<Conversation.Choice> dear = tooDear(player, talk, aq, line);
		for (int n = 0; n < line.choices().size(); n++) {
			Conversation.Choice c = line.choices().get(n);
			if (!FlagTest.passes(c.condition(), aq.getFlags())) {
				continue;
			}
			if (dear.contains(c)) {
				shown.add(new TextComponent(ChatColor.DARK_GRAY + "  ▸ " + Text.strip(Text.color(fill(player, c.text())))
						+ ChatColor.RED + " (you'll need " + price(qm.priceAfter(aq, c.gotoStage())) + ")"));
				continue;
			}
			TextComponent option = new TextComponent(ChatColor.AQUA + "  ▸ " + Text.color(fill(player, c.text())));
			option.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/quests talk choose " + talk.token + " " + n));
			option.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
					new net.md_5.bungee.api.chat.hover.content.Text("Say this")));
			shown.add(option);
		}
		if (shown.isEmpty()) {
			finish(player, talk, null);
			return;
		}
		for (TextComponent option : shown) {
			player.spigot().sendMessage(option);
		}
	}

	/**
	 * Choices that lead to a payment the player can't afford, greyed out so they can't get stuck there. Only
	 * when another choice is still open to them: otherwise they go on and earn the money.
	 */
	private Set<Conversation.Choice> tooDear(Player player, Talk talk, ActiveQuest aq, Conversation.Line line) {
		Stage stage = qm.currentStage(qr.getQuest(talk.questId), aq);
		Object economy = MoneyReward.economy();
		// Paying is part of answering a PAY objective, whatever is chosen.
		if (stage == null || economy == null || stage.getObjectives().get(talk.objectiveId) instanceof PayObjective) {
			return Set.of();
		}
		double has;
		try {
			has = MoneyReward.balance(economy, player);
		} catch (ReflectiveOperationException ex) {
			return Set.of();
		}
		Set<Conversation.Choice> dear = new HashSet<>();
		boolean open = false;
		for (Conversation.Choice c : line.choices()) {
			if (FlagTest.passes(c.condition(), aq.getFlags())) {
				if (c.fail() == null && qm.priceAfter(aq, c.gotoStage()) > has) {
					dear.add(c);
				} else {
					open = true;
				}
			}
		}
		return open ? dear : Set.of();
	}

	private static String price(double amount) {
		return MoneyReward.format(MoneyReward.economy(), amount);
	}

	/** The conversation is over: applies the choice (if any) and completes the objective. */
	private void finish(Player player, Talk talk, Conversation.Choice choice) {
		talks.remove(player.getUniqueId());
		ActiveQuest aq = qm.getData(player).getActive(talk.questId);
		Quest quest = qr.getQuest(talk.questId);
		Stage stage = aq == null ? null : qm.currentStage(quest, aq);
		if (stage == null || aq.getStage() != talk.stage) {
			return;
		}
		// How many answers the player had to pick from (there's nothing to go back to with only one).
		int offered = choice == null || aq == null ? 0 : (int) talk.conversation.getLines().get(talk.line).choices().stream()
				.filter(c -> FlagTest.passes(c.condition(), aq.getFlags())).count();
		if (choice != null && choice.fail() != null) {
			qm.end(player, talk.questId, Text.color(fill(player, choice.fail())));
			return;
		}
		if (stage.getObjectives().get(talk.objectiveId) instanceof DeliverObjective d) {
			if (!d.hasItems(player)) {
				QuestManager.speak(player, speakerName(player, talk, null), "You still need to bring me " + d.describeMissing(player) + ".");
				return;
			}
			String questId = talk.questId, objectiveId = talk.objectiveId;
			qm.getDeliveries().open(player, questId, talk.stage, objectiveId, speakerName(player, talk, null), () -> {
				ActiveQuest now = qm.getData(player).getActive(questId);
				if (now != null) {
					complete(player, now, questId, objectiveId, choice, offered);
				}
			});
			return;
		}
		if (stage.getObjectives().get(talk.objectiveId) instanceof PayObjective) {
			String questId = talk.questId, objectiveId = talk.objectiveId;
			qm.getPayments().open(player, questId, talk.stage, objectiveId, speakerName(player, talk, null), () -> {
				ActiveQuest now = qm.getData(player).getActive(questId);
				if (now != null) {
					complete(player, now, questId, objectiveId, choice, offered);
				}
			});
			return;
		}
		complete(player, aq, talk.questId, talk.objectiveId, choice, offered);
	}

	private void complete(Player player, ActiveQuest aq, String questId, String objectiveId, Conversation.Choice choice,
			int offered) {
		if (choice != null) {
			Stage stage = qm.currentStage(qr.getQuest(questId), aq);
			// Not for deliveries: going back would have the player hand the items in again.
			if (stage != null && offered >= 2 && !(stage.getObjectives().get(objectiveId) instanceof DeliverObjective)) {
				aq.markChoice(objectiveId);
			}
			choice.set().forEach(aq::setFlag);
			if (choice.gotoStage() != null) {
				aq.setPendingGoto(choice.gotoStage());
			}
			qm.getData(player).setDirty(true);
		}
		qm.completeObjective(player, questId, objectiveId);
	}

	/** @return The name shown for a line's speaker (null = the conversation's NPC). */
	private static String speakerName(Player player, Talk talk, String speaker) {
		if (speaker == null) {
			return Npcs.name(talk.npcId);
		}
		if (Conversation.PLAYER.equals(speaker)) {
			return player.getName();
		}
		if (speaker.matches("\\d+")) {
			return Npcs.name(Integer.parseInt(speaker));
		}
		return Text.color(speaker);
	}

	private static String fill(Player player, String text) {
		return text.replace("{player}", player.getName());
	}
}
