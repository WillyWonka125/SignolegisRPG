package io.github.willywonka125.SignolegisRPG.core;

import java.util.List;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.Plugin;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.quests.rewards.MoneyReward;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/** /sg selftest, /sg coins and /sg shopcheck. All work from the console too. */
public final class AdminTools {

	private final Signolegis si;

	public AdminTools(Signolegis instance) {
		si = instance;
	}

	/** @return true if the command was one of ours. */
	public boolean handle(CommandSender sender, String[] args) {
		if (args.length == 0) {
			return false;
		}
		if (args[0].equalsIgnoreCase("selftest")) {
			selftest(sender);
			return true;
		}
		if (args[0].equalsIgnoreCase("shopcheck")) {
			si.getExploitGuards().shopcheck(sender);
			return true;
		}
		if (args[0].equalsIgnoreCase("coins")) {
			coins(sender, args);
			return true;
		}
		return false;
	}

	private void selftest(CommandSender sender) {
		Chat.Lines out = Chat.lines().add(Chat.title("SignolegisRPG self-test"));
		int[] failed = { 0 };
		check(out, failed, enabled("Citizens"), "Citizens is running");
		check(out, failed, enabled("Vault"), "Vault is running");
		check(out, failed, MoneyReward.economy() != null, "An economy plugin is connected to Vault");
		check(out, failed, enabled("ProtocolLib"), "ProtocolLib is running");
		if (si.getConfig().getBoolean("features.database", true)) {
			PlayerStore store = si.getPlayerStore();
			check(out, failed, store != null && store.healthy(), "Player database is healthy"
					+ (store == null ? " (it didn't open; see the startup log)"
							: " (" + store.players(PlayerStore.QUESTS).size() + " players with quest/level data, "
									+ store.players(PlayerStore.SKILLS).size() + " with skills)"));
		} else {
			out.add(ChatColor.YELLOW + "OFF   " + ChatColor.GRAY + "Player database (features.database is false)");
		}
		int quests = si.getQuestRegister().getQuests().size();
		out.add(ChatColor.GREEN + "PASS  " + ChatColor.GRAY + quests + " quests loaded");
		check(out, failed, si.getProgression().zones().size() > 0, "Zones are configured");
		if (si.getConfig().getBoolean("features.story", true)) {
			check(out, failed, si.getStory().chapterCount() > 0, "Story loaded (" + si.getStory().chapterCount() + " chapters)");
		}
		out.add(failed[0] == 0 ? ChatColor.GREEN + "Everything passed." : ChatColor.RED + "" + failed[0] + " check(s) failed.");
		out.send(sender);
	}

	private static boolean enabled(String name) {
		Plugin p = Bukkit.getPluginManager().getPlugin(name);
		return p != null && p.isEnabled();
	}

	private static void check(Chat.Lines out, int[] failed, boolean ok, String what) {
		if (!ok) {
			failed[0]++;
		}
		out.add((ok ? ChatColor.GREEN + "PASS  " : ChatColor.RED + "FAIL  ") + ChatColor.GRAY + what);
	}

	private void coins(CommandSender sender, String[] args) {
		PlayerStore store = si.getPlayerStore();
		if (store == null) {
			Chat.error(sender, "The coin log needs the player database, which isn't running.");
			return;
		}
		int days = 7;
		if (args.length > 1) {
			try {
				days = Math.max(1, Integer.parseInt(args[1]));
			} catch (NumberFormatException ex) {
				Chat.usage(sender, "/sg coins [days]");
				return;
			}
		}
		final int shown = days;
		long since = System.currentTimeMillis() - days * 86_400_000L;
		Bukkit.getScheduler().runTaskAsynchronously(si, () -> {
			List<PlayerStore.CoinTotal> totals;
			try {
				totals = store.coinTotals(since);
			} catch (Exception ex) {
				si.getLogger().warning("Could not read the coin log: " + ex);
				return;
			}
			Bukkit.getScheduler().runTask(si, () -> {
				Chat.Lines out = Chat.lines().add(Chat.title("Coins, last " + shown + " day" + (shown == 1 ? "" : "s")));
				if (totals.isEmpty()) {
					out.add(ChatColor.GRAY + "Nothing logged yet.");
				}
				double net = 0;
				Object economy = MoneyReward.economy();
				for (PlayerStore.CoinTotal t : totals) {
					net += t.amount();
					out.add((t.amount() >= 0 ? ChatColor.GREEN + "+" : ChatColor.RED + "")
							+ MoneyReward.format(economy, Math.round(t.amount())) + ChatColor.GRAY + "  " + t.reason()
							+ ChatColor.DARK_GRAY + " (" + t.times() + "x)");
				}
				if (!totals.isEmpty()) {
					out.add(ChatColor.GRAY + "Net: " + ChatColor.WHITE + MoneyReward.format(economy, Math.round(net)));
				}
				out.send(sender);
			});
		});
	}
}
