package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.ToIntFunction;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Sound;
import org.bukkit.entity.Player;

import io.github.willywonka125.SignolegisRPG.util.Chat;
import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.objectives.PayObjective;
import io.github.willywonka125.SignolegisRPG.quests.objectives.DeliverObjective;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.quests.progress.PlayerQuestData;
import io.github.willywonka125.SignolegisRPG.quests.progress.QuestProgressStore;
import io.github.willywonka125.SignolegisRPG.util.Text;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;

/**
 * The quest rules: starting, progress, stages, completion, rewards, abandoning.
 * Listeners report what happened (a kill, an NPC click...) and this class decides what it means.
 * Everything here runs on the main server thread.
 */
public class QuestManager {

	/** How long a quest offered in chat can be accepted with /quests accept. */
	private static final long OFFER_TIMEOUT_MS = 2 * 60 * 1000;

	private final Signolegis si;
	private final QuestRegister qr;
	private final QuestProgressStore store;
	private final QuestHud hud;
	private final Conversations conversations;
	/** Quests offered in chat (NPC with one quest): player -> quest id -> giver NPC id. */
	private final Map<UUID, Map<String, Offer>> offers = new HashMap<>();

	private record Offer(int npcId, long time) {
	}

	/** Extra rules for starting quests, added by other parts of the plugin (e.g. generated quests' limits). */
	private final List<BiFunction<Player, Quest, String>> startChecks = new ArrayList<>();

	public QuestManager(Signolegis instance) {
		si = instance;
		qr = si.getQuestRegister();
		store = new QuestProgressStore(si);
		hud = new QuestHud(si, this);
		conversations = new Conversations(this, qr);
	}

	/** @return The hand-in screen for DELIVER objectives. */
	DeliveryScreen getDeliveries() {
		return si.getDeliveryScreen();
	}

	/** @return Conversations on TALK / DELIVER objectives. */
	public Conversations getConversations() {
		return conversations;
	}

	/**
	 * Adds a rule checked by {@link #whyCannotStart} (after the quest's own rules).
	 * @param check Returns null if the player may start the quest, otherwise why not (a message for the player).
	 */
	public void addStartCheck(BiFunction<Player, Quest, String> check) {
		startChecks.add(check);
	}

	/** @return The boss bar / sidebar display. */
	public QuestHud getHud() {
		return hud;
	}

	// -- Lifecycle ----------------------------------

	/** Loads online players (after /reload) and starts the repeating tasks. Call once from onEnable. */
	public void start() {
		for (Player p : Bukkit.getOnlinePlayers()) {
			onJoin(p);
		}
		// Live objectives (COLLECT, LEVEL, WAIT) change without a handy event: check them every second.
		Bukkit.getScheduler().runTaskTimer(si, () -> {
			for (Player p : Bukkit.getOnlinePlayers()) {
				checkLive(p);
			}
		}, 20L, 20L);
		// Autosave changed progress every 5 minutes (kills etc. aren't saved one by one).
		Bukkit.getScheduler().runTaskTimer(si, store::saveDirty, 6000L, 6000L);
	}

	/** Saves everyone and removes the HUD. Call from onDisable. */
	public void shutdown() {
		hud.removeAll();
		store.saveAll();
	}

	public void onJoin(Player player) {
		validate(player);
		// Live objectives may already be met (e.g. levelled up while the quest was edited).
		Bukkit.getScheduler().runTask(si, () -> checkLive(player));
	}

	/** Call after quests are reloaded or edited: fixes everyone online whose stage no longer exists. */
	public void validateAll() {
		for (Player p : Bukkit.getOnlinePlayers()) {
			onJoin(p);
		}
	}

	/** Fixes stage numbers and objectives that no longer exist (an admin removed them from a quest). */
	private void validate(Player player) {
		PlayerQuestData data = getData(player);
		for (ActiveQuest aq : data.getActive().values()) {
			Quest quest = qr.getQuest(aq.getQuestId());
			if (quest != null && aq.getStage() >= quest.getStages().size()) {
				si.getLogger().warning(player.getName() + " was on stage " + (aq.getStage() + 1) + " of quest '" + quest.getId()
						+ "', which no longer exists; moved to the last stage.");
				aq.setStage(quest.getStages().size() - 1, System.currentTimeMillis());
				data.setDirty(true);
			}
			if (quest != null && aq.retainProgress(quest.getStages().get(aq.getStage()).getObjectives().keySet())) {
				data.setDirty(true); // objectives removed from the stage: their progress is dropped
			}
		}
	}

	public void onQuit(Player player) {
		offers.remove(player.getUniqueId());
		conversations.forget(player);
		hud.hide(player);
		store.unload(player.getUniqueId());
	}

	/** @return The player's quest data (loaded if needed). */
	public PlayerQuestData getData(Player player) {
		return store.get(player.getUniqueId());
	}

	// -- Starting / abandoning ----------------------

	/**
	 * @return true if NPCs should show this quest to the player: it isn't hidden, or the player meets its
	 * prerequisites, is on it, or has completed it before.
	 */
	public boolean isVisible(Player player, Quest quest) {
		if (!quest.isHidden()) {
			return true;
		}
		PlayerQuestData data = getData(player);
		if (data.isActive(quest.getId()) || data.getCompletion(quest.getId()) != null) {
			return true;
		}
		for (Condition condition : quest.getPrerequisites()) {
			if (!condition.test(player)) {
				return false;
			}
		}
		return true;
	}

	/**
	 * @return null if the player may start the quest now, otherwise why not (a message for the player).
	 */
	public String whyCannotStart(Player player, Quest quest) {
		PlayerQuestData data = getData(player);
		if (data.isActive(quest.getId())) {
			return "You are already on this quest.";
		}
		PlayerQuestData.Completion done = data.getCompletion(quest.getId());
		if (done != null) {
			if (quest.getMaxCompletions() > 0 && done.count() >= quest.getMaxCompletions()) {
				return quest.getMaxCompletions() == 1 ? "You have already completed this quest."
						: "You've already done this quest as many times as you can.";
			}
			long readyAt = done.last() + quest.getCooldown() * 1000L;
			long now = System.currentTimeMillis();
			if (now < readyAt) {
				return "You can do this quest again in " + Text.formatDuration((readyAt - now + 999) / 1000) + ".";
			}
		}
		for (Condition condition : quest.getPrerequisites()) {
			if (!condition.test(player)) {
				return "Requires: " + Text.strip(condition.getDescription());
			}
		}
		for (BiFunction<Player, Quest, String> check : startChecks) {
			String reason = check.apply(player, quest);
			if (reason != null) {
				return reason;
			}
		}
		return null;
	}

	/** @return true if the quest can never be started again by this player (completed the maximum number of times). */
	public boolean isFinishedForGood(Player player, Quest quest) {
		PlayerQuestData.Completion done = getData(player).getCompletion(quest.getId());
		return done != null && quest.getMaxCompletions() > 0 && done.count() >= quest.getMaxCompletions();
	}

	/**
	 * Starts a quest, if the player may.
	 * @param giverNpc Citizens id of the NPC who gave it, or -1.
	 * @param force true to skip the checks (admin command).
	 * @return true if started.
	 */
	public boolean start(Player player, Quest quest, int giverNpc, boolean force) {
		PlayerQuestData data = getData(player);
		if (force) {
			data.removeActive(quest.getId());
		} else {
			String reason = whyCannotStart(player, quest);
			if (reason != null) {
				Chat.send(player, ChatColor.RED + reason);
				return false;
			}
		}
		clearOffer(player, quest.getId());
		long now = System.currentTimeMillis();
		ActiveQuest aq = new ActiveQuest(quest.getId(), now, giverNpc);
		data.addActive(aq);
		data.setTracked(quest.getId()); // a newly started quest becomes the one shown in the HUD
		data.setNotified(quest.getId(), true); // the player found it; don't announce it later
		store.save(player.getUniqueId());

		Chat.send(player, ChatColor.GOLD + "" + ChatColor.BOLD + "Quest started: " + ChatColor.RESET + ChatColor.YELLOW + Text.color(quest.getName()));
		sendDialogue(player, quest, aq, "accept");
		sendStageDialogue(player, quest, aq, "start");
		player.playSound(player.getLocation(), Sound.UI_TOAST_IN, 1f, 1f);
		Bukkit.getPluginManager().callEvent(new QuestStartEvent(player, quest));
		showStage(player, quest, aq);
		checkStage(player, quest, aq);
		hud.update(player);
		return true;
	}

	/** Abandons a quest: removes it and all its progress (not counted as completed). @return true if it was active. */
	public boolean abandon(Player player, String questId) {
		ActiveQuest removed = getData(player).removeActive(questId);
		if (removed == null) {
			return false;
		}
		store.save(player.getUniqueId());
		Quest quest = qr.getQuest(questId);
		Chat.send(player, ChatColor.RED + "Quest abandoned: " + (quest != null ? Text.color(quest.getName()) : questId));
		hud.update(player);
		Bukkit.getPluginManager().callEvent(new QuestAbandonEvent(player, questId, quest));
		return true;
	}

	/**
	 * Ends a quest for a player without completing it (not counted as completed), e.g. someone else
	 * finished a shared quest first, or its world was reset.
	 * @param message Told to the player (with the quest's name in front).
	 * @return true if it was active.
	 */
	public boolean end(Player player, String questId, String message) {
		ActiveQuest removed = getData(player).removeActive(questId);
		if (removed == null) {
			return false;
		}
		store.save(player.getUniqueId());
		Quest quest = qr.getQuest(questId);
		Chat.send(player, ChatColor.GOLD + "Quest ended: " + ChatColor.YELLOW + (quest != null ? Text.color(quest.getName()) : questId)
				+ ChatColor.GRAY + " - " + message);
		hud.update(player);
		Bukkit.getPluginManager().callEvent(new QuestAbandonEvent(player, questId, quest));
		return true;
	}

	/** @return Every player's active quests, online or not (players without any are left out). */
	public Map<UUID, List<ActiveQuest>> allActive() {
		Map<UUID, List<ActiveQuest>> all = new HashMap<>();
		for (UUID uuid : store.allPlayers()) {
			List<ActiveQuest> active = new ArrayList<>(store.peek(uuid).getActive().values());
			if (!active.isEmpty()) {
				all.put(uuid, active);
			}
		}
		return all;
	}

	/** Like {@link #end(Player, String, String)}; an offline player's quest is removed without a message. */
	public void end(UUID uuid, String questId, String message) {
		Player online = Bukkit.getPlayer(uuid);
		if (online != null) {
			end(online, questId, message);
			return;
		}
		boolean keep = store.isLoaded(uuid);
		if (store.get(uuid).removeActive(questId) != null) {
			store.save(uuid);
		}
		if (!keep) {
			store.unload(uuid);
		}
	}

	// -- Offers (quests offered in chat) -------------

	/**
	 * The NPC offers the quest in chat: its offer line (or the quest description), then a clickable [Accept]
	 * that runs /quests accept &lt;id&gt;. Used for single-quest NPCs and when a quest is picked in the NPC's menu.
	 */
	public void offerInChat(Player player, Quest quest, int npcId, String npcName) {
		if (quest.getDialogue("offer") != null) {
			sendDialogue(player, quest, npcId, "offer");
		} else {
			player.sendMessage(ChatColor.GOLD + "[" + npcName + "] " + ChatColor.WHITE + Text.color(quest.getDescription()));
		}
		offer(player, quest, npcId);
		TextComponent accept = new TextComponent(ChatColor.GREEN + "" + ChatColor.BOLD + "[Accept]");
		accept.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/quests accept " + quest.getId()));
		accept.setHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT,
				new net.md_5.bungee.api.chat.hover.content.Text("Start '" + Text.strip(quest.getName()) + "'")));
		TextComponent line = new TextComponent(ChatColor.YELLOW + "Quest: " + Text.color(quest.getName()) + "  ");
		line.addExtra(accept);
		Chat.send(player, line);
	}

	/** Remembers that an NPC offered this quest, so /quests accept &lt;id&gt; can accept it. */
	public void offer(Player player, Quest quest, int npcId) {
		offers.computeIfAbsent(player.getUniqueId(), k -> new HashMap<>())
				.put(quest.getId(), new Offer(npcId, System.currentTimeMillis()));
	}

	/** @return The NPC id that recently offered this quest to the player, or null if it wasn't offered (or expired). */
	public Integer getOfferNpc(Player player, String questId) {
		Map<String, Offer> mine = offers.get(player.getUniqueId());
		Offer offer = mine == null ? null : mine.get(questId);
		if (offer == null || System.currentTimeMillis() - offer.time() > OFFER_TIMEOUT_MS) {
			return null;
		}
		return offer.npcId();
	}

	private void clearOffer(Player player, String questId) {
		Map<String, Offer> mine = offers.get(player.getUniqueId());
		if (mine != null) {
			mine.remove(questId);
		}
	}

	// -- Progress -----------------------------------

	/**
	 * Adds progress to counted objectives of one type in the current stage of every active quest.
	 * <p>
	 * Example (a kill): {@code addProgress(p, KillObjective.class, o -> o.matches(type) ? 1 : 0)}.
	 * The function is only called for objectives that aren't complete yet, so it may have side effects.
	 * @return true if any objective progressed.
	 */
	public <T extends Objective> boolean addProgress(Player player, Class<T> type, ToIntFunction<T> amount) {
		PlayerQuestData data = getData(player);
		if (data.getActive().isEmpty()) {
			return false;
		}
		boolean any = false;
		// Copy: completing a quest removes it from the map while we loop.
		for (ActiveQuest aq : new ArrayList<>(data.getActive().values())) {
			Quest quest = qr.getQuest(aq.getQuestId());
			Stage stage = currentStage(quest, aq);
			if (stage == null) {
				continue;
			}
			boolean changed = false;
			for (Map.Entry<String, Objective> e : stage.getObjectives().entrySet()) {
				if (!type.isInstance(e.getValue())) {
					continue;
				}
				Objective obj = e.getValue();
				int current = aq.getProgress(e.getKey());
				if (current >= obj.getRequired()) {
					continue;
				}
				int add = amount.applyAsInt(type.cast(obj));
				if (add <= 0) {
					continue;
				}
				int next = Math.min(obj.getRequired(), current + add);
				aq.setProgress(e.getKey(), next);
				data.setDirty(true);
				changed = true;
				actionBar(player, ChatColor.YELLOW + Text.strip(quest.getName()) + ChatColor.GRAY + " - "
						+ ChatColor.WHITE + Text.strip(obj.getDescription()) + ChatColor.GRAY + progressSuffix(obj, next));
			}
			if (changed) {
				any = true;
				checkStage(player, quest, aq);
			}
		}
		if (any) {
			hud.update(player);
		}
		return any;
	}

	/** Re-checks every active quest's current stage (for live objectives), then refreshes the HUD. */
	public void checkLive(Player player) {
		if (!player.isOnline()) {
			return;
		}
		PlayerQuestData data = getData(player);
		for (ActiveQuest aq : new ArrayList<>(data.getActive().values())) {
			checkStage(player, qr.getQuest(aq.getQuestId()), aq);
		}
		hud.update(player);
	}

	/**
	 * Shows a quest in the HUD.
	 * @return false if the player isn't on that quest.
	 */
	public boolean track(Player player, String questId) {
		PlayerQuestData data = getData(player);
		if (!data.isActive(questId)) {
			return false;
		}
		data.setTracked(questId);
		hud.update(player);
		return true;
	}

	/**
	 * @return The player's progress in one objective: live progress for live objectives, else the saved count.
	 */
	public int getProgress(Player player, ActiveQuest aq, String objectiveId, Objective obj) {
		int live = obj.liveProgress(player, aq);
		if (live >= 0) {
			return Math.min(live, obj.getRequired());
		}
		return aq.getProgress(objectiveId);
	}

	/** @return The quest's current stage for this progress, or null if the quest/stage doesn't exist. */
	public Stage currentStage(Quest quest, ActiveQuest aq) {
		if (quest == null || aq.getStage() < 0 || aq.getStage() >= quest.getStages().size()) {
			return null;
		}
		return quest.getStages().get(aq.getStage());
	}

	/** A PAY objective's money has been taken: saved straight away, before the stage is checked. */
	void markPaid(Player player, String questId, String objectiveId) {
		ActiveQuest aq = getData(player).getActive(questId);
		if (aq != null) {
			aq.setProgress(objectiveId, 1);
			aq.setChoicePoint(null); // no going back past a payment
			getData(player).setDirty(true);
			store.save(player.getUniqueId());
		}
	}

	/** @return The confirm screen for PAY objectives. */
	/** Puts the quest back to just before the player's last choice (the PAY screen's way out). */
	void goBack(Player player, String questId) {
		ActiveQuest aq = getData(player).getActive(questId);
		Quest quest = qr.getQuest(questId);
		if (aq == null || quest == null || aq.getChoicePoint() == null) {
			return;
		}
		aq.goBack(System.currentTimeMillis());
		getData(player).setDirty(true);
		store.save(player.getUniqueId());
		Chat.send(player, ChatColor.YELLOW + "Changed your mind? Talk to them again to choose differently.");
		showStage(player, quest, aq);
	}

	/** @return What a choice answering this objective would have the player pay next (0 = nothing). */
	double priceAfter(ActiveQuest aq, String gotoStage) {
		Quest quest = qr.getQuest(aq.getQuestId());
		Stage stage = currentStage(quest, aq);
		if (stage == null) {
			return 0;
		}
		String target = gotoStage != null ? gotoStage : aq.getPendingGoto() != null ? aq.getPendingGoto() : stage.getNext();
		int next = target != null ? quest.getStageIndex(target) : stage.isEnd() ? -1 : aq.getStage() + 1;
		if (next < 0 || next >= quest.getStages().size()) {
			return 0;
		}
		return quest.getStages().get(next).getObjectives().values().stream()
				.mapToDouble(o -> o instanceof PayObjective p ? p.getAmount() : 0).sum();
	}

	PayScreen getPayments() {
		return si.getPayScreen();
	}

	/**
	 * Completes one counted objective of the current stage (e.g. a conversation finished), then checks the stage.
	 * @return false if the quest isn't active or the objective isn't in its current stage.
	 */
	public boolean completeObjective(Player player, String questId, String objectiveId) {
		ActiveQuest aq = getData(player).getActive(questId);
		Quest quest = qr.getQuest(questId);
		Stage stage = aq == null ? null : currentStage(quest, aq);
		Objective obj = stage == null ? null : stage.getObjectives().get(objectiveId);
		if (obj == null) {
			return false;
		}
		aq.setProgress(objectiveId, obj.getRequired());
		getData(player).setDirty(true);
		actionBar(player, ChatColor.YELLOW + Text.strip(quest.getName()) + ChatColor.GRAY + " - " + ChatColor.WHITE
				+ Text.strip(obj.getDescription()) + ChatColor.GREEN + " ✔");
		checkStage(player, quest, aq);
		hud.update(player);
		return true;
	}

	/**
	 * Where the quest goes when this stage is done: the stage a choice picked, else the stage's next, else
	 * the next stage in order. @return The stage index, or -1 to complete the quest.
	 */
	private int nextStageIndex(Quest quest, ActiveQuest aq, Stage stage) {
		String target = aq.getPendingGoto() != null ? aq.getPendingGoto() : stage.getNext();
		if (target != null) {
			int i = quest.getStageIndex(target);
			if (i >= 0) {
				return i;
			}
			si.getLogger().warning("Quest '" + quest.getId() + "': stage '" + target + "' doesn't exist; going on in order.");
		} else if (stage.isEnd()) {
			return -1;
		}
		return aq.getStage() + 1 >= quest.getStages().size() ? -1 : aq.getStage() + 1;
	}

	/** If the current stage is complete, moves on (possibly several stages) or completes the quest. */
	private void checkStage(Player player, Quest quest, ActiveQuest aq) {
		int moves = 0;
		while (true) {
			Stage stage = currentStage(quest, aq);
			if (stage == null) {
				return;
			}
			for (Map.Entry<String, Objective> e : stage.getObjectives().entrySet()) {
				if (getProgress(player, aq, e.getKey(), e.getValue()) < e.getValue().getRequired()) {
					return; // not done yet
				}
			}
			if (!getData(player).isActive(quest.getId())) {
				return; // ended meanwhile (a choice failed the quest)
			}
			// Items handed in after the choice are gone, so going back would make the player bring them twice.
			if (aq.getChoicePoint() != null && aq.getChoicePoint().stage() != aq.getStage()
					&& stage.getObjectives().values().stream().anyMatch(o -> o instanceof DeliverObjective)) {
				aq.setChoicePoint(null);
			}
			sendStageDialogue(player, quest, aq, "complete");
			int next = nextStageIndex(quest, aq, stage);
			if (next < 0 || ++moves > quest.getStages().size()) {
				complete(player, quest, aq);
				return;
			}
			aq.setStage(next, System.currentTimeMillis());
			aq.setStep(aq.getStep() + 1);
			getData(player).setDirty(true);
			store.save(player.getUniqueId()); // milestone: save now, not at the next autosave
			Chat.send(player, ChatColor.GREEN + "Stage complete!");
			player.playSound(player.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1.2f);
			sendStageDialogue(player, quest, aq, "start");
			showStage(player, quest, aq);
			// Loop: the new stage's live objectives may already be met.
		}
	}

	private void complete(Player player, Quest quest, ActiveQuest aq) {
		PlayerQuestData data = getData(player);
		data.removeActive(quest.getId());
		data.recordCompletion(quest.getId(), System.currentTimeMillis());
		store.save(player.getUniqueId());

		Chat.send(player, ChatColor.GOLD + "" + ChatColor.BOLD + "Quest complete: " + ChatColor.RESET + ChatColor.YELLOW + Text.color(quest.getName()));
		sendDialogue(player, quest, aq, "complete");
		player.sendTitle(ChatColor.GOLD + "Quest Complete", Text.color(quest.getName()), 10, 50, 20);
		player.playSound(player.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);

		for (Reward reward : quest.getRewards()) {
			if (reward instanceof ConditionalReward c && !c.applies(aq.getFlags())) {
				continue; // the player's choices didn't earn this one
			}
			try {
				reward.give(player);
				String received = reward.getReceivedDescription(player);
				if (received != null) {
					Chat.send(player, ChatColor.GREEN + " + " + Text.color(received));
				}
			} catch (RuntimeException ex) {
				si.getLogger().warning("Quest '" + quest.getId() + "': a reward failed for " + player.getName() + ": " + ex);
				Chat.send(player, ChatColor.RED + " ! One of your rewards couldn't be given. An admin has been told in the console; please report it.");
			}
		}
		Bukkit.getPluginManager().callEvent(new QuestCompleteEvent(player, quest));
	}

	// -- Admin --------------------------------------

	/** Forgets one quest (or all, if questId is null) for a player: active progress and completions. */
	public void reset(Player player, String questId) {
		PlayerQuestData data = getData(player);
		if (questId == null) {
			data.resetAll();
		} else {
			data.reset(questId);
		}
		store.save(player.getUniqueId());
		hud.update(player);
	}

	/**
	 * Like reset, for a player who is offline: loads their file, resets, saves and forgets it again.
	 * @return false if the player has no quest progress file.
	 */
	public boolean resetOffline(java.util.UUID uuid, String questId) {
		if (!store.hasFile(uuid)) {
			return false;
		}
		PlayerQuestData data = store.get(uuid);
		if (questId == null) {
			data.resetAll();
		} else {
			data.reset(questId);
		}
		store.unload(uuid);
		return true;
	}

	// -- Messages -----------------------------------

	/** Lists the current stage and its objectives in chat. */
	public void showStage(Player player, Quest quest, ActiveQuest aq) {
		Stage stage = currentStage(quest, aq);
		if (stage == null) {
			return;
		}
		Chat.send(player, ChatColor.YELLOW + quest.stageLabel(aq.getStage(), aq.getStep()) + ": "
				+ ChatColor.WHITE + Text.color(stage.getDescription()));
		for (Map.Entry<String, Objective> e : stage.getObjectives().entrySet()) {
			Chat.send(player, objectiveLine(player, aq, e.getKey(), e.getValue()));
		}
	}

	/** @return e.g. "  ✔ Kill Zombie x10" (green, done) or "  • Collect 16 Wheat (4/16)" / "  • Keep watch (1m 52s left)" (gray). */
	public String objectiveLine(Player player, ActiveQuest aq, String objectiveId, Objective obj) {
		int progress = getProgress(player, aq, objectiveId, obj);
		if (progress >= obj.getRequired()) {
			return ChatColor.GREEN + "  ✔ " + Text.strip(obj.getDescription());
		}
		return ChatColor.GRAY + "  • " + Text.strip(obj.getDescription()) + progressSuffix(obj, progress);
	}

	/** @return " (4/10)", " (1m 52s left)", or "" - the objective's own progress format in brackets. */
	public static String progressSuffix(Objective obj, int progress) {
		String text = obj.formatProgress(progress);
		return text == null || text.isEmpty() ? "" : " (" + text + ")";
	}

	/**
	 * Sends a dialogue line from the quest, spoken by the giving NPC if known (else by the quest).
	 * Does nothing if the quest has no line for this key.
	 */
	public void sendDialogue(Player player, Quest quest, ActiveQuest aq, String key) {
		sendDialogue(player, quest, aq != null ? aq.getGiverNpc() : -1, key);
	}

	/** Same as above, with the speaking NPC given directly (-1 = none). */
	public void sendDialogue(Player player, Quest quest, int npcId, String key) {
		String line = quest.getDialogue(key);
		if (line == null) {
			return;
		}
		speak(player, npcId >= 0 && Npcs.get(npcId) != null ? Npcs.name(npcId) : Text.strip(quest.getName()), line);
	}

	/**
	 * Sends a line from the current stage's dialogue (start, in_progress, complete), spoken by the giving NPC
	 * if known (else by the quest). @return false if the stage has no line for this key.
	 */
	public boolean sendStageDialogue(Player player, Quest quest, ActiveQuest aq, String key) {
		Stage stage = currentStage(quest, aq);
		String line = stage == null ? null : stage.getDialogue(key);
		if (line == null) {
			return false;
		}
		int npcId = aq.getGiverNpc();
		speak(player, npcId >= 0 && Npcs.get(npcId) != null ? Npcs.name(npcId) : Text.strip(quest.getName()), line);
		return true;
	}

	/** Sends "[speaker] line" in chat, the way all NPC dialogue looks. */
	public static void speak(Player player, String speaker, String line) {
		player.sendMessage(ChatColor.GOLD + "[" + speaker + "] " + ChatColor.WHITE + Text.color(line));
	}

	private void actionBar(Player player, String message) {
		player.spigot().sendMessage(ChatMessageType.ACTION_BAR, new TextComponent(message));
	}
}
