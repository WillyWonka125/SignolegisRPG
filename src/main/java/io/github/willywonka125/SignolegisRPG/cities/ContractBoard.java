package io.github.willywonka125.SignolegisRPG.cities;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Which contracts a settlement offers on a given day. Purely calculated from the settlement and the date,
 * so nothing has to be stored until a player takes or finishes one.
 */
public final class ContractBoard {

	public static final int DAILY = 3;
	public static final int WEEKLY = 2;
	/** Today's dailies plus the two days before: a missed day's jobs wait this long. */
	public static final int BANKED_DAYS = 3;

	/**
	 * One job.
	 * @param id     unique per settlement, day (or week) and slot
	 * @param kill   true = defeat mobs, false = hand in items
	 * @param target an EntityType name (or "ANY") for kills, a Material name for deliveries
	 */
	public record Contract(String id, boolean weekly, boolean kill, String target, int amount) { }

	private record Option(boolean kill, String target, int amount) { }

	private static final List<Option> OPTIONS = List.of(
			new Option(true, "ZOMBIE", 15), new Option(true, "SKELETON", 12), new Option(true, "SPIDER", 12),
			new Option(true, "CREEPER", 6), new Option(true, "ANY", 25),
			new Option(false, "WHEAT", 48), new Option(false, "OAK_LOG", 48), new Option(false, "COAL", 32),
			new Option(false, "IRON_INGOT", 16), new Option(false, "COD", 16), new Option(false, "LEATHER", 16),
			new Option(false, "COBBLESTONE", 128), new Option(false, "BREAD", 24));

	private ContractBoard() { }

	/** @return Each item a delivery contract can ask for, with how many a daily wants. */
	public static java.util.Map<String, Integer> deliveries() {
		java.util.Map<String, Integer> out = new java.util.TreeMap<>();
		for (Option o : OPTIONS) {
			if (!o.kill()) {
				out.put(o.target(), o.amount());
			}
		}
		return out;
	}

	/** @return Everything on offer: the dailies of today and the banked days, oldest last, then this week's. */
	public static List<Contract> offered(String place, long epochDay) {
		List<Contract> out = new ArrayList<>();
		for (int back = 0; back < BANKED_DAYS; back++) {
			long day = epochDay - back;
			add(out, place, "d" + day, DAILY, false);
		}
		add(out, place, "w" + Math.floorDiv(epochDay + 3, 7), WEEKLY, true); // +3: weeks turn over on a Monday
		return out;
	}

	private static void add(List<Contract> out, String place, String period, int count, boolean weekly) {
		Random r = new Random((place + "|" + period).hashCode() * 0x9E3779B97F4A7C15L);
		List<Option> pool = new ArrayList<>(OPTIONS);
		for (int i = 0; i < count; i++) {
			Option o = pool.remove(r.nextInt(pool.size()));
			out.add(new Contract(place + "|" + period + "|" + i, weekly, o.kill(), o.target(), o.amount() * (weekly ? 4 : 1)));
		}
	}

	/** @return Coins a contract pays, for a settlement in a zone with this quest level. */
	public static int coins(Contract c, int zoneLevel, double base, double perLevel) {
		double daily = base + perLevel * zoneLevel;
		return (int) Math.round(daily * (c.weekly() ? 4 : 1));
	}
}
