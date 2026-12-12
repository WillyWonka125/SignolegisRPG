package io.github.willywonka125.SignolegisRPG.util;

import java.util.ArrayList;
import java.util.List;

import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;

import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.TextComponent;

/**
 * Every plugin chat message goes through here, so they all share the prefix and look, and long lines are wrapped
 * with an indent rather than by the client.
 * Messages that span several lines are wrapped in separator lines (see {@link #block}).
 * NPC dialogue and action bar messages don't use this.
 */
public final class Chat {

	public static final String PREFIX = ChatColor.GOLD + "⚔ " + ChatColor.RESET;
	/** Starts lines that continue a wrapped one: blank, as wide as the prefix, so the text lines up. */
	private static final String CONTINUE = "   ";
	/** Default chat width in pixels (the client's chat width setting at 100%). */
	private static final int CHAT_WIDTH = 320;
	/** Room for text after the prefix, with a little slack since glyph widths are estimates. */
	private static final int TEXT_WIDTH = CHAT_WIDTH - width(PREFIX) - 6;
	public static final String RULE = ChatColor.DARK_GRAY + "-".repeat(TEXT_WIDTH / width("-"));

	private Chat() {
	}

	/**
	 * One prefixed message. A "\n" starts a new prefixed line, keeping the color it was in.
	 * Lines too wide for the default chat width are broken between words, so the client doesn't wrap them
	 * (its wrapped lines start at the left edge, under the prefix); the extra lines are indented instead.
	 */
	public static void send(CommandSender to, String message) {
		String carry = "";
		for (String line : message.split("\n", -1)) {
			List<String> parts = wrap(carry + line, TEXT_WIDTH);
			for (int i = 0; i < parts.size(); i++) {
				to.sendMessage((i == 0 ? PREFIX : CONTINUE) + parts.get(i));
			}
			carry = ChatColor.getLastColors(carry + line);
		}
	}

	/**
	 * Breaks a line between words so each part fits the width. Each part after the first starts with the colors
	 * in effect where it was cut. A single word wider than the width is cut mid-word.
	 */
	static List<String> wrap(String line, int maxWidth) {
		List<String> parts = new ArrayList<>();
		if (width(line) <= maxWidth) {
			parts.add(line);
			return parts;
		}
		StringBuilder current = new StringBuilder();
		int currentWidth = 0;
		for (String word : line.split(" ", -1)) {
			int wordWidth = width(word);
			int space = current.length() == 0 ? 0 : width(" ");
			if (currentWidth + space + wordWidth > maxWidth && currentWidth > 0) {
				String done = current.toString();
				parts.add(done);
				current = new StringBuilder(ChatColor.getLastColors(done));
				currentWidth = 0;
				space = 0;
			}
			if (space > 0) {
				current.append(' ');
			}
			// Too wide on its own (a long id or path): cut it.
			while (wordWidth > maxWidth - currentWidth && word.length() > 1) {
				int cut = fit(word, maxWidth - currentWidth);
				current.append(word, 0, cut);
				String done = current.toString();
				parts.add(done);
				current = new StringBuilder(ChatColor.getLastColors(done));
				currentWidth = 0;
				word = word.substring(cut);
				wordWidth = width(word);
			}
			current.append(word);
			currentWidth += space + wordWidth;
		}
		if (current.length() > 0) {
			parts.add(current.toString());
		}
		return parts;
	}

	/** @return How many characters of the text fit in the width (at least 1, and never splitting a color code). */
	private static int fit(String text, int maxWidth) {
		int i = 1;
		while (i < text.length() && width(text.substring(0, i + 1)) <= maxWidth) {
			i++;
		}
		if (i < text.length() && text.charAt(i - 1) == ChatColor.COLOR_CHAR) {
			i--; // don't leave "§" at the end and its code letter at the start of the next part
		}
		return Math.max(1, i);
	}

	/** @return The text's width in pixels in Minecraft's default font (color codes take none; bold adds 1 per glyph). */
	static int width(String text) {
		int total = 0;
		boolean bold = false;
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c == ChatColor.COLOR_CHAR && i + 1 < text.length()) {
				char code = Character.toLowerCase(text.charAt(++i));
				if (code == 'l') {
					bold = true;
				} else if ("0123456789abcdefr".indexOf(code) >= 0) {
					bold = false; // a color (or reset) clears formatting
				}
				continue;
			}
			total += glyph(c) + (bold && c != ' ' ? 1 : 0);
		}
		return total;
	}

	/** Advance width of one character, spacing included. Anything not listed is 6 (most letters and digits). */
	private static int glyph(char c) {
		return switch (c) {
			case 'i', '!', ',', '.', ':', ';', '|', '\'' -> 2;
			case 'l', '`' -> 3;
			case 'I', 't', '[', ']', '"', ' ' -> 4;
			case 'f', 'k', '<', '>', '(', ')', '{', '}', '*' -> 5;
			case '@', '~' -> 7;
			default -> c > 0x7F ? 9 : 6; // symbols like ⚔ ✔ •: about 9 wide
		};
	}

	/** Something worked. */
	public static void ok(CommandSender to, String message) {
		send(to, ChatColor.GREEN + message);
	}

	/** Something didn't work, or can't be done. */
	public static void error(CommandSender to, String message) {
		send(to, ChatColor.RED + message);
	}

	/** Nothing went wrong, but there's nothing to do or show (or something to watch out for). */
	public static void warn(CommandSender to, String message) {
		send(to, ChatColor.YELLOW + message);
	}

	/** Plain information. */
	public static void info(CommandSender to, String message) {
		send(to, ChatColor.GRAY + message);
	}

	/** "Usage: /x <arg>" in red. */
	public static void usage(CommandSender to, String usage) {
		send(to, ChatColor.RED + "Usage: " + usage);
	}

	/** A prefixed line built from components (clickable text and such). */
	public static void send(Player to, BaseComponent... parts) {
		TextComponent line = new TextComponent(TextComponent.fromLegacyText(PREFIX));
		for (BaseComponent part : parts) {
			line.addExtra(part);
		}
		to.spigot().sendMessage(line);
	}

	/** A help line: aqua command, gray description. */
	public static String cmd(String command, String description) {
		return ChatColor.AQUA + command + ChatColor.DARK_GRAY + " - " + ChatColor.GRAY + description;
	}

	/** A heading line for a block. */
	public static String title(String text) {
		return ChatColor.GOLD + "" + ChatColor.BOLD + text;
	}

	/** Several lines between two separators, each prefixed. One line is sent plainly. */
	public static void block(CommandSender to, List<String> lines) {
		if (lines.size() == 1) {
			send(to, lines.get(0));
			return;
		}
		to.sendMessage(PREFIX + RULE);
		for (String line : lines) {
			send(to, line);
		}
		to.sendMessage(PREFIX + RULE);
	}

	public static void block(CommandSender to, String... lines) {
		block(to, List.of(lines));
	}

	/** Builds a block line by line; lines may be text or components. Send with {@link #send(CommandSender)}. */
	public static Lines lines() {
		return new Lines();
	}

	public static final class Lines {
		private final List<Object> lines = new ArrayList<>();

		private Lines() {
		}

		public Lines add(String line) {
			lines.add(line);
			return this;
		}

		public Lines add(BaseComponent... parts) {
			lines.add(parts);
			return this;
		}

		public Lines addAll(List<String> more) {
			lines.addAll(more);
			return this;
		}

		public boolean isEmpty() {
			return lines.isEmpty();
		}

		public void send(CommandSender to) {
			boolean wrap = lines.size() > 1;
			if (wrap) {
				to.sendMessage(PREFIX + RULE);
			}
			for (Object line : lines) {
				if (line instanceof String s) {
					Chat.send(to, s);
				} else if (to instanceof Player p) {
					Chat.send(p, (BaseComponent[]) line);
				} else {
					Chat.send(to, TextComponent.toLegacyText((BaseComponent[]) line));
				}
			}
			if (wrap) {
				to.sendMessage(PREFIX + RULE);
			}
		}
	}
}
