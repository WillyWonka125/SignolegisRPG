package io.github.willywonka125.SignolegisRPG.combat;

import java.util.EnumMap;
import java.util.Map;

/** A set of stat values. */
public final class StatBlock {

	private final EnumMap<Stat, Double> values = new EnumMap<>(Stat.class);

	public double get(Stat s) {
		return values.getOrDefault(s, 0.0);
	}

	public StatBlock set(Stat s, double v) {
		values.put(s, v);
		return this;
	}

	public StatBlock add(Stat s, double v) {
		values.merge(s, v, Double::sum);
		return this;
	}

	public StatBlock add(StatBlock other, double factor) {
		other.values.forEach((s, v) -> add(s, v * factor));
		return this;
	}

	public Map<Stat, Double> asMap() {
		return values;
	}

	public boolean isEmpty() {
		return values.values().stream().allMatch(v -> v == 0);
	}

	/** @return "attack=12.5;crit_chance=0.04" (for item data). */
	public String serialize() {
		StringBuilder b = new StringBuilder();
		values.forEach((s, v) -> {
			if (b.length() > 0) {
				b.append(';');
			}
			b.append(s.name().toLowerCase()).append('=').append(v);
		});
		return b.toString();
	}

	public static StatBlock parse(String text) {
		StatBlock out = new StatBlock();
		if (text == null || text.isEmpty()) {
			return out;
		}
		for (String part : text.split(";")) {
			String[] kv = part.split("=", 2);
			Stat s = kv.length == 2 ? Stat.parse(kv[0]) : null;
			if (s != null) {
				try {
					out.set(s, Double.parseDouble(kv[1]));
				} catch (NumberFormatException ignored) {
					// skip
				}
			}
		}
		return out;
	}
}
