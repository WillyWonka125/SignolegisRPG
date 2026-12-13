package io.github.willywonka125.SignolegisRPG.quests;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Criteria;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Scoreboard;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.progression.Levels;
import io.github.willywonka125.SignolegisRPG.quests.progress.ActiveQuest;
import io.github.willywonka125.SignolegisRPG.quests.progress.PlayerQuestData;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * The always-visible quest display for the player's tracked quest:
 * <ul>
 * <li><b>Boss bar</b>: quest name + the next unfinished objective; the bar fills with the stage's progress.</li>
 * <li><b>Sidebar scoreboard</b>: quest name, stage, every objective of the stage with progress, other active quests.</li>
 * </ul>
 * The sidebar's top line is the player's level and zone (progression.sidebar); with no quest it shows only that.
 * Each can be turned off server-wide in config.yml (quests.hud.bossbar / quests.hud.scoreboard), and each
 * player can hide both with /quests hud. The sidebar never replaces another plugin's scoreboard.
 */
public class QuestHud {

	private static final int MAX_LINE = 40;
	/** Sidebar text is wrapped at this width (letters, not counting color codes). */
	private static final int WRAP_WIDTH = 30;
	/** Longest the stage description may get on the sidebar, in lines; longer is cut off with "…". */
	private static final int MAX_DESCRIPTION_LINES = 3;
	/** Same for each objective. */
	private static final int MAX_OBJECTIVE_LINES = 2;

	private final Signolegis si;
	private final QuestManager qm;
	private final Map<UUID, BossBar> bars = new HashMap<>();
	private final Map<UUID, Scoreboard> boards = new HashMap<>();
	private final Map<UUID, List<String>> shownLines = new HashMap<>();

	public QuestHud(Signolegis instance, QuestManager questManager) {
		si = instance;
		qm = questManager;
	}

	private boolean bossBarEnabled() {
		return si.getConfig().getBoolean("quests.hud.bossbar", true);
	}

	private boolean scoreboardEnabled() {
		return si.getConfig().getBoolean("quests.hud.scoreboard", true);
	}

	private boolean levelLineEnabled() {
		return si.getConfig().getBoolean("progression.sidebar", true);
	}

	/** @return "Level 12 | Zone 2", XP to the next level, an XP bar, and the distance to the next zone, for the top of the sidebar. */
	private List<String> levelLines(Player player) {
		return List.of(ChatColor.GREEN + "Level " + si.getLevels().getLevel(player)
				+ ChatColor.DARK_GRAY + " | " + ChatColor.AQUA + "Zone " + si.getProgression().zoneAt(player.getLocation()).number(),
				xpToNextLine(si.getLevels().xpToNextLevel(player)),
				xpBar(si.getLevels().getFraction(player)), distanceLine(player));
	}

	/** @return The exact XP left; shortened (1.25B) only if the line wouldn't fit the sidebar otherwise. */
	private static String xpToNextLine(long xp) {
		String label = " XP to next level";
		String number = Levels.formatFull(xp);
		if (number.length() + label.length() > WRAP_WIDTH) {
			number = Levels.format(xp);
		}
		return ChatColor.WHITE + number + ChatColor.GRAY + label;
	}

	/** @return "Zone 3 in 1.2k blocks" (to the next zone's edge), or "52k blocks from 0,0" past the last zone. */
	public String distanceLine(Player player) {
		double d = Math.hypot(player.getLocation().getX(), player.getLocation().getZ());
		for (io.github.willywonka125.SignolegisRPG.progression.Progression.Zone z : si.getProgression().zones()) {
			if (z.from() > d) {
				return ChatColor.GRAY + "Zone " + z.number() + " in " + ChatColor.WHITE + shortNumber(z.from() - d) + ChatColor.GRAY + " blocks";
			}
		}
		return ChatColor.WHITE + shortNumber(d) + ChatColor.GRAY + " blocks from 0,0";
	}

	/** @return 950 (nearest 10), 1.2k, 52k, 1.3M. */
	public static String shortNumber(double n) {
		long v = Math.round(n);
		if (v < 1000) {
			return String.valueOf(Math.round(v / 10.0) * 10); // to the nearest 10, so it doesn't redraw every block
		}
		if (v < 1_000_000) {
			return v < 10_000 ? String.format(java.util.Locale.ROOT, "%.1fk", v / 1000.0).replace(".0k", "k") : (v / 1000) + "k";
		}
		return String.format(java.util.Locale.ROOT, "%.1fM", v / 1_000_000.0).replace(".0M", "M");
	}

	/** @return A 20-segment XP bar, e.g. green ▮▮▮▮ then gray ▮▮▮... */
	public static String xpBar(double fraction) {
		int segments = 20;
		int filled = (int) Math.floor(Math.max(0, Math.min(1, fraction)) * segments);
		return ChatColor.GREEN + "▮".repeat(filled) + ChatColor.DARK_GRAY + "▮".repeat(segments - filled);
	}

	/**
	 * @return The quest to show: the tracked one if still active, else the most recently started active quest
	 * (which then becomes the tracked one). Null if the player has no active quest.
	 */
	public ActiveQuest getTracked(Player player) {
		PlayerQuestData data = qm.getData(player);
		ActiveQuest tracked = data.getTracked() == null ? null : data.getActive(data.getTracked());
		if (tracked != null && si.getQuestRegister().isQuest(tracked.getQuestId())) {
			return tracked;
		}
		ActiveQuest latest = null;
		for (ActiveQuest aq : data.getActive().values()) {
			if (si.getQuestRegister().isQuest(aq.getQuestId())) {
				latest = aq; // insertion order: the last one is the newest
			}
		}
		if (latest != null) {
			data.setTracked(latest.getQuestId());
		}
		return latest;
	}

	/** Redraws the player's boss bar and sidebar (or hides them if there's nothing to show). */
	public void update(Player player) {
		if (!player.isOnline()) {
			return;
		}
		PlayerQuestData data = qm.getData(player);
		ActiveQuest aq = data.isHudEnabled() ? getTracked(player) : null;
		Quest quest = aq == null ? null : si.getQuestRegister().getQuest(aq.getQuestId());
		Stage stage = quest == null ? null : qm.currentStage(quest, aq);
		if (stage == null) {
			removeBar(player);
			// No quest: the sidebar still shows the player's level, if that's on.
			if (data.isHudEnabled() && scoreboardEnabled() && levelLineEnabled()) {
				showSidebar(player, ChatColor.GOLD + "" + ChatColor.BOLD + "Signolegis", levelLines(player));
			} else {
				removeSidebar(player);
			}
			return;
		}

		// Stage progress, and the first objective that isn't done yet.
		int have = 0, need = 0;
		String next = null;
		for (Map.Entry<String, Objective> e : stage.getObjectives().entrySet()) {
			Objective obj = e.getValue();
			int p = qm.getProgress(player, aq, e.getKey(), obj);
			have += Math.min(p, obj.getRequired());
			need += obj.getRequired();
			if (next == null && p < obj.getRequired()) {
				next = Text.strip(obj.getDescription()) + QuestManager.progressSuffix(obj, p);
			}
		}
		double fraction = need == 0 ? 1.0 : Math.max(0.0, Math.min(1.0, (double) have / need));
		String name = Text.strip(quest.getName());

		if (bossBarEnabled()) {
			String title = ChatColor.GOLD + name + ChatColor.GRAY + "  |  " + ChatColor.WHITE
					+ (next != null ? next : Text.strip(stage.getDescription()));
			BossBar bar = bars.computeIfAbsent(player.getUniqueId(),
					k -> Bukkit.createBossBar(title, BarColor.YELLOW, BarStyle.SEGMENTED_10));
			bar.setTitle(title);
			bar.setProgress(fraction);
			if (!bar.getPlayers().contains(player)) {
				bar.addPlayer(player);
			}
		} else {
			removeBar(player);
		}

		if (scoreboardEnabled()) {
			List<String> lines = new ArrayList<>();
			if (levelLineEnabled()) {
				lines.addAll(levelLines(player));
				lines.add(" ");
			}
			lines.add(ChatColor.YELLOW + quest.stageLabel(aq.getStage(), aq.getStep()));
			lines.addAll(wrap(ChatColor.WHITE + Text.strip(stage.getDescription()), MAX_DESCRIPTION_LINES, ""));
			lines.add("");
			for (Map.Entry<String, Objective> e : stage.getObjectives().entrySet()) {
				// Continuation lines are indented to line up after the "• " / "✔ " mark.
				lines.addAll(wrap(qm.objectiveLine(player, aq, e.getKey(), e.getValue()).trim(), MAX_OBJECTIVE_LINES, "  "));
			}
			int others = data.getActive().size() - 1;
			if (others > 0) {
				lines.add("");
				lines.add(ChatColor.GRAY + "+" + others + " other quest" + (others == 1 ? "" : "s") + " (/quests)");
			}
			showSidebar(player, ChatColor.GOLD + "" + ChatColor.BOLD + cut(name), lines);
		} else {
			removeSidebar(player);
		}
	}

	/**
	 * Splits text into sidebar lines of at most WRAP_WIDTH letters, breaking between words.
	 * Colors carry over to the next line. If it needs more than maxLines, the last line ends in "…".
	 * @param indent Put at the start of every line after the first.
	 */
	private static List<String> wrap(String text, int maxLines, String indent) {
		List<String> lines = new ArrayList<>();
		StringBuilder line = new StringBuilder();
		int length = 0; // letters on the current line, without color codes
		String[] words = text.split(" ");
		for (int i = 0; i < words.length; i++) {
			String word = words[i];
			int wordLength = ChatColor.stripColor(word).length();
			if (length > 0 && length + 1 + wordLength > WRAP_WIDTH) {
				if (lines.size() + 1 == maxLines) {
					lines.add(line + "…"); // out of lines: cut off here
					return lines;
				}
				String colors = ChatColor.getLastColors(line.toString());
				lines.add(line.toString());
				line = new StringBuilder(indent + colors);
				length = indent.length();
			} else if (length > 0) {
				line.append(' ');
				length++;
			}
			line.append(word);
			length += wordLength;
		}
		lines.add(line.toString());
		return lines;
	}

	/** Shortens a line so the sidebar doesn't get too wide. */
	private String cut(String s) {
		String plain = ChatColor.stripColor(s);
		return plain.length() <= MAX_LINE ? s : s.substring(0, Math.max(0, s.length() - (plain.length() - MAX_LINE) - 1)) + "…";
	}

	private void showSidebar(Player player, String title, List<String> lines) {
		Scoreboard main = Bukkit.getScoreboardManager().getMainScoreboard();
		Scoreboard board = boards.get(player.getUniqueId());
		// Don't take over a scoreboard another plugin gave the player.
		if (player.getScoreboard() != main && player.getScoreboard() != board) {
			return;
		}
		if (board == null) {
			board = Bukkit.getScoreboardManager().getNewScoreboard();
			org.bukkit.scoreboard.Objective sidebar = board.registerNewObjective("sgquest", Criteria.DUMMY, title);
			sidebar.setDisplaySlot(DisplaySlot.SIDEBAR);
			boards.put(player.getUniqueId(), board);
		}
		org.bukkit.scoreboard.Objective sidebar = board.getObjective("sgquest");
		if (!sidebar.getDisplayName().equals(title)) {
			sidebar.setDisplayName(title);
		}

		// Only rebuild when something changed (avoids flicker). Lines are made unique with an invisible color code.
		List<String> entries = new ArrayList<>();
		for (int i = 0; i < lines.size() && i < 15; i++) {
			entries.add(lines.get(i) + ChatColor.values()[i] + ChatColor.RESET);
		}
		List<String> old = shownLines.get(player.getUniqueId());
		if (!entries.equals(old)) {
			if (old != null) {
				for (String entry : old) {
					board.resetScores(entry);
				}
			}
			for (int i = 0; i < entries.size(); i++) {
				sidebar.getScore(entries.get(i)).setScore(entries.size() - i);
			}
			shownLines.put(player.getUniqueId(), entries);
		}
		if (player.getScoreboard() != board) {
			player.setScoreboard(board);
		}
	}

	/** Hides the boss bar and sidebar. */
	public void hide(Player player) {
		removeBar(player);
		removeSidebar(player);
	}

	private void removeBar(Player player) {
		BossBar bar = bars.remove(player.getUniqueId());
		if (bar != null) {
			bar.removeAll();
		}
	}

	private void removeSidebar(Player player) {
		Scoreboard board = boards.remove(player.getUniqueId());
		shownLines.remove(player.getUniqueId());
		if (board != null && player.getScoreboard() == board) {
			player.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
		}
	}

	/** Removes everything for every player (on disable). */
	public void removeAll() {
		for (Player p : Bukkit.getOnlinePlayers()) {
			hide(p);
		}
		for (BossBar bar : bars.values()) {
			bar.removeAll();
		}
		bars.clear();
		boards.clear();
		shownLines.clear();
	}
}
