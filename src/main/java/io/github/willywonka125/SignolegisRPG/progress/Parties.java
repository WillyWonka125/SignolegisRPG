package io.github.willywonka125.SignolegisRPG.progress;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.boss.BarColor;
import org.bukkit.boss.BarStyle;
import org.bukkit.boss.BossBar;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import io.github.willywonka125.SignolegisRPG.Signolegis;
import io.github.willywonka125.SignolegisRPG.util.Chat;

/**
 * Parties of up to four players. They last until everyone leaves or the server restarts. Members can't hurt
 * each other, see each other's health, and share credit for kills made near each other.
 */
public final class Parties implements Listener, CommandExecutor {

	public static final int MAX_SIZE = 4;
	private static final long INVITE_MS = 60_000;

	static final class Party {
		UUID leader;
		final List<UUID> members = new ArrayList<>();
		boolean open = false;
		BossBar bar;
	}

	private record Invite(UUID from, long until) { }

	private final Signolegis si;
	private final Map<UUID, Party> byMember = new HashMap<>();
	private final Map<UUID, Invite> invites = new HashMap<>();

	public Parties(Signolegis instance) {
		si = instance;
	}

	public boolean on() {
		return si.getConfig().getBoolean("features.parties", true);
	}

	public void start() {
		Bukkit.getScheduler().runTaskTimer(si, this::updateBars, 20L, 20L);
	}

	public void stop() {
		for (Party party : byMember.values()) {
			party.bar.removeAll();
		}
		byMember.clear();
	}

	/** @return The player and their online party members, leader first. Just the player if they're alone. */
	public List<Player> group(Player player) {
		Party party = byMember.get(player.getUniqueId());
		if (party == null || !on()) {
			return List.of(player);
		}
		List<Player> out = new ArrayList<>();
		for (UUID id : party.members) {
			Player p = Bukkit.getPlayer(id);
			if (p != null) {
				out.add(p);
			}
		}
		return out;
	}

	public boolean isLeaderOrAlone(Player player) {
		Party party = byMember.get(player.getUniqueId());
		return party == null || !on() || party.leader.equals(player.getUniqueId());
	}

	/** @return Who gets credit for this player's kill at this spot: the player, plus party members close enough. */
	public List<Player> sharers(Player killer, Location at) {
		List<Player> out = new ArrayList<>();
		double range = si.getConfig().getDouble("parties.share_range", 48);
		for (Player p : group(killer)) {
			if (p.equals(killer) || (!p.isDead() && p.getWorld().equals(at.getWorld())
					&& p.getLocation().distanceSquared(at) <= range * range)) {
				out.add(p);
			}
		}
		return out;
	}

	private void invite(Player from, Player to) {
		if (to == null || !from.canSee(to)) {
			Chat.error(from, "That player isn't online.");
			return;
		}
		if (to.equals(from)) {
			Chat.error(from, "You can't invite yourself.");
			return;
		}
		Party party = byMember.get(from.getUniqueId());
		if (party != null && !party.leader.equals(from.getUniqueId())) {
			Chat.error(from, "Only the party leader can invite people.");
		} else if (party != null && party.members.size() >= MAX_SIZE) {
			Chat.error(from, "Your party is full.");
		} else if (byMember.containsKey(to.getUniqueId())) {
			Chat.error(from, to.getName() + " is already in a party.");
		} else {
			invites.put(to.getUniqueId(), new Invite(from.getUniqueId(), System.currentTimeMillis() + INVITE_MS));
			Chat.ok(from, "Invited " + to.getName() + ". They have a minute to accept.");
			Chat.ok(to, from.getName() + " invited you to their party. Type /party accept, or open Party in your Dicta.");
		}
	}

	private Player inviter(Player player) {
		Invite invite = invites.get(player.getUniqueId());
		return invite == null || invite.until() < System.currentTimeMillis() ? null : Bukkit.getPlayer(invite.from());
	}

	private void accept(Player player) {
		Player from = inviter(player);
		invites.remove(player.getUniqueId());
		if (from == null) {
			Chat.error(player, "You don't have a party invite, or it ran out.");
			return;
		}
		join(player, from);
	}

	private void join(Player player, Player host) {
		if (byMember.containsKey(player.getUniqueId())) {
			Chat.error(player, "You're already in a party. Leave it first.");
			return;
		}
		Party party = byMember.get(host.getUniqueId());
		if (party == null) {
			party = create(host);
		}
		if (party.members.size() >= MAX_SIZE) {
			Chat.error(player, "That party is full.");
			return;
		}
		party.members.add(player.getUniqueId());
		byMember.put(player.getUniqueId(), party);
		for (Player p : group(player)) {
			Chat.ok(p, player.getName() + " joined the party.");
		}
	}

	private Party create(Player leader) {
		Party party = new Party();
		party.leader = leader.getUniqueId();
		party.members.add(party.leader);
		party.bar = Bukkit.createBossBar("Party", BarColor.GREEN, BarStyle.SOLID);
		byMember.put(party.leader, party);
		return party;
	}

	private void leave(UUID id) {
		Party party = byMember.remove(id);
		if (party == null) {
			return;
		}
		party.members.remove(id);
		Player gone = Bukkit.getPlayer(id);
		if (gone != null) {
			party.bar.removePlayer(gone);
		}
		if (party.members.isEmpty()) {
			party.bar.removeAll();
			return;
		}
		if (party.leader.equals(id)) {
			party.leader = party.members.get(0);
		}
		for (UUID member : party.members) {
			Player p = Bukkit.getPlayer(member);
			if (p != null && gone != null) {
				Chat.ok(p, gone.getName() + " left the party.");
			}
		}
	}

	private void updateBars() {
		for (Party party : byMember.values().stream().distinct().toList()) {
			if (party.members.size() < 2) {
				party.bar.removeAll();
				continue;
			}
			StringBuilder title = new StringBuilder();
			for (UUID id : party.members) {
				Player p = Bukkit.getPlayer(id);
				if (p == null) {
					continue;
				}
				if (title.length() > 0) {
					title.append(ChatColor.DARK_GRAY).append("   ");
				}
				title.append(ChatColor.WHITE).append(p.getName()).append(' ').append(ChatColor.RED)
						.append((int) Math.ceil(p.getHealth())).append('❤');
				if (!party.bar.getPlayers().contains(p)) {
					party.bar.addPlayer(p);
				}
			}
			party.bar.setTitle(title.toString());
		}
	}

	@EventHandler
	public void onQuit(PlayerQuitEvent e) {
		leave(e.getPlayer().getUniqueId());
		invites.remove(e.getPlayer().getUniqueId());
	}

	@EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
	public void onFriendlyFire(EntityDamageByEntityEvent e) {
		if (!(e.getEntity() instanceof Player victim) || !on()) {
			return;
		}
		Entity source = e.getDamager();
		if (source instanceof Projectile shot && shot.getShooter() instanceof Entity shooter) {
			source = shooter;
		}
		if (source instanceof Player attacker && !attacker.equals(victim)) {
			Party party = byMember.get(victim.getUniqueId());
			if (party != null && party == byMember.get(attacker.getUniqueId())) {
				e.setCancelled(true);
			}
		}
	}

	@Override
	public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
		if (!(sender instanceof Player player)) {
			Chat.error(sender, "Only players can use this command.");
			return true;
		}
		if (!on()) {
			Chat.error(player, "Parties are turned off on this server.");
			return true;
		}
		String sub = args.length == 0 ? "" : args[0].toLowerCase(java.util.Locale.ROOT);
		switch (sub) {
			case "" -> open(player);
			case "accept" -> accept(player);
			case "leave" -> {
				if (byMember.containsKey(player.getUniqueId())) {
					leave(player.getUniqueId());
					Chat.ok(player, "You left the party.");
				} else {
					Chat.error(player, "You're not in a party.");
				}
			}
			case "invite" -> {
				if (args.length < 2) {
					Chat.error(player, "Who? /party invite <name>");
				} else {
					invite(player, Bukkit.getPlayerExact(args[1]));
				}
			}
			case "kick" -> {
				Party party = byMember.get(player.getUniqueId());
				Player target = args.length < 2 ? null : Bukkit.getPlayerExact(args[1]);
				if (party == null || !party.leader.equals(player.getUniqueId())) {
					Chat.error(player, "Only the party leader can remove people.");
				} else if (target == null || target.equals(player) || byMember.get(target.getUniqueId()) != party) {
					Chat.error(player, "That player isn't in your party. /party kick <name>");
				} else {
					leave(target.getUniqueId());
					Chat.error(target, "You were removed from the party.");
				}
			}
			default -> Chat.error(player, "Try /party, /party invite <name>, /party accept, /party leave or /party kick <name>.");
		}
		return true;
	}

	public void open(Player player) {
		Panel panel = new Panel(si, player, "Party");
		Party party = byMember.get(player.getUniqueId());
		panel.show(4, Material.BOOK, ChatColor.GOLD + "How parties work", List.of(
				ChatColor.GRAY + "Up to " + MAX_SIZE + " players. You can't hurt each other.",
				ChatColor.GRAY + "If a friend kills a monster near you,",
				ChatColor.GRAY + "it counts for your contracts and story too.",
				ChatColor.GRAY + "Party members nearby also get half the XP."));
		int slot = 10;
		if (party != null) {
			for (Player member : group(player)) {
				if (party.leader.equals(player.getUniqueId()) && !member.equals(player)) {
					panel.button(slot++, Material.PLAYER_HEAD, ChatColor.GREEN + member.getName(),
							List.of(ChatColor.GRAY + "Member", ChatColor.RED + "Click to remove"), () -> Panel.confirm(si, player, "Remove " + member.getName() + "?",
									List.of(ChatColor.GRAY + "They'll leave your party."), "Remove them", () -> {
								if (byMember.get(member.getUniqueId()) == party && party.leader.equals(player.getUniqueId())) {
									leave(member.getUniqueId());
									Chat.error(member, "You were removed from the party.");
								}
								open(player);
							}, () -> open(player)));
				} else {
					panel.show(slot++, Material.PLAYER_HEAD, ChatColor.GREEN + member.getName(),
							List.of(ChatColor.GRAY + (member.getUniqueId().equals(party.leader) ? "Party leader" : "Member")));
				}
			}
			panel.button(16, Material.OAK_DOOR, ChatColor.RED + "Leave the party", List.of(), () -> {
				leave(player.getUniqueId());
				open(player);
			});
			if (party.leader.equals(player.getUniqueId())) {
				panel.button(40, party.open ? Material.LIME_DYE : Material.GRAY_DYE,
						ChatColor.YELLOW + (party.open ? "Anyone can join" : "Invite only"),
						List.of(ChatColor.GRAY + "Click to switch."), () -> {
					party.open = !party.open;
					open(player);
				});
			}
		} else {
			Player from = inviter(player);
			if (from != null) {
				panel.button(13, Material.LIME_DYE, ChatColor.GREEN + "Join " + from.getName() + "'s party",
						List.of(ChatColor.GRAY + "They invited you."), () -> {
					accept(player);
					open(player);
				});
			}
			panel.button(40, Material.CAMPFIRE, ChatColor.YELLOW + "Look for a group",
					List.of(ChatColor.GRAY + "Starts a party that anyone can join."), () -> {
				create(player).open = true;
				open(player);
			});
		}
		slot = 28;
		for (Player other : Bukkit.getOnlinePlayers()) {
			if (slot > 34) {
				break;
			}
			if (other.equals(player) || !player.canSee(other)) {
				continue;
			}
			Party theirs = byMember.get(other.getUniqueId());
			if (party == null && theirs != null && theirs.open && theirs.leader.equals(other.getUniqueId())
					&& theirs.members.size() < MAX_SIZE) {
				panel.button(slot++, Material.PLAYER_HEAD, ChatColor.AQUA + other.getName() + "'s party",
						List.of(ChatColor.GRAY + "" + theirs.members.size() + " / " + MAX_SIZE + " players", ChatColor.YELLOW + "Click to join"), () -> {
					if (byMember.get(other.getUniqueId()) == theirs && theirs.open) {
						join(player, other);
					}
					open(player);
				});
			} else if (theirs == null && (party == null || party.leader.equals(player.getUniqueId()))) {
				panel.button(slot++, Material.PLAYER_HEAD, ChatColor.WHITE + other.getName(),
						List.of(ChatColor.YELLOW + "Click to invite"), () -> {
					invite(player, other);
					player.closeInventory();
				});
			}
		}
		panel.open();
	}
}
