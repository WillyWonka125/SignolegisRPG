package io.github.willywonka125.SignolegisRPG.combat;

/**
 * Modifiers a mob can spawn with (0 or 1 each): "[12] Brutal Husk". Stronger ones only in further zones.
 *
 * @param minZone  first zone number it can appear in
 * @param weight   how often it's picked, among those allowed
 * @param health   x health
 * @param damage   x damage
 * @param defense  x defense
 * @param speed    x movement speed
 * @param strength x XP (how much harder the mob is)
 */
public enum MobModifier {
	// name       minZone weight health damage defense speed strength
	SLUGGISH(1, 10, 1.0, 0.8, 1.0, 0.7, 0.8),
	FRAIL(1, 8, 0.6, 1.0, 0.8, 1.0, 0.7),
	SWIFT(1, 10, 1.0, 1.0, 1.0, 1.35, 1.2),
	BRUTAL(1, 10, 1.0, 1.4, 1.0, 1.0, 1.35),
	ARMORED(1, 8, 1.0, 1.0, 1.8, 0.95, 1.3),
	GIANT(2, 6, 1.8, 1.2, 1.2, 0.9, 1.7),
	VENOMOUS(2, 6, 1.0, 1.1, 1.0, 1.0, 1.4),
	VAMPIRIC(2, 5, 1.2, 1.1, 1.0, 1.0, 1.5),
	FRENZIED(3, 5, 0.9, 1.3, 0.8, 1.25, 1.6),
	REGENERATING(3, 5, 1.3, 1.0, 1.1, 1.0, 1.6),
	EXPLOSIVE(3, 4, 1.0, 1.2, 1.0, 1.05, 1.7),
	ANCIENT(4, 3, 2.0, 1.5, 1.5, 1.0, 2.5);

	public final int minZone;
	public final int weight;
	public final double health, damage, defense, speed, strength;

	MobModifier(int minZone, int weight, double health, double damage, double defense, double speed, double strength) {
		this.minZone = minZone;
		this.weight = weight;
		this.health = health;
		this.damage = damage;
		this.defense = defense;
		this.speed = speed;
		this.strength = strength;
	}

	/** @return e.g. "Brutal". */
	public String label() {
		return name().charAt(0) + name().substring(1).toLowerCase();
	}

	public static MobModifier parse(String s) {
		if (s == null || s.isEmpty()) {
			return null;
		}
		try {
			return valueOf(s);
		} catch (IllegalArgumentException e) {
			return null;
		}
	}
}
