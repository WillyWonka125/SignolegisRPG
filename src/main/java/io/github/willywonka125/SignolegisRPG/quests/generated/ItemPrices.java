package io.github.willywonka125.SignolegisRPG.quests.generated;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.ToDoubleFunction;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import io.github.willywonka125.SignolegisRPG.quests.ItemSpec;

/**
 * What one of an item is worth, for money rewards that pay for delivered items. Vault only handles balances,
 * so prices come from, first found wins: config quests.generated.item_prices, CrownEconomy's server shop
 * (shop.yml sell-price), EssentialsX's worth.yml. The other plugins' files are only read.
 */
public final class ItemPrices implements ToDoubleFunction<String> {

	private final Map<String, Double> prices = new HashMap<>();

	ItemPrices(Map<String, Double> prices) {
		this.prices.putAll(prices);
	}

	/** Reads the price lists as they are now. */
	public static ItemPrices load(JavaPlugin plugin) {
		File plugins = plugin.getDataFolder().getAbsoluteFile().getParentFile();
		Map<String, Double> prices = new HashMap<>();
		// Lowest priority first; later ones overwrite.
		File worth = new File(plugins, "Essentials/worth.yml");
		if (worth.isFile()) {
			addWorth(YamlConfiguration.loadConfiguration(worth).getConfigurationSection("worth"), prices);
		}
		File shop = new File(plugins, "CrownEconomy/shop.yml");
		if (shop.isFile()) {
			addShop(YamlConfiguration.loadConfiguration(shop).getConfigurationSection("sections"), prices);
		}
		ConfigurationSection own = plugin.getConfig().getConfigurationSection("quests.generated.item_prices");
		if (own != null) {
			for (String key : own.getKeys(false)) {
				prices.put(key.toUpperCase(Locale.ROOT), own.getDouble(key));
			}
		}
		return new ItemPrices(prices);
	}

	private static void addShop(ConfigurationSection sections, Map<String, Double> prices) {
		if (sections == null) {
			return;
		}
		for (String section : sections.getKeys(false)) {
			ConfigurationSection items = sections.getConfigurationSection(section + ".items");
			if (items == null) {
				continue;
			}
			for (String key : items.getKeys(false)) {
				String material = items.getString(key + ".material");
				double sell = items.getDouble(key + ".sell-price", 0);
				if (material != null && sell > 0) {
					prices.put(material.toUpperCase(Locale.ROOT), sell / Math.max(1, items.getInt(key + ".amount", 1)));
				}
			}
		}
	}

	/** worth.yml names items without underscores ("ironingot"), with a number or per data value. */
	private static void addWorth(ConfigurationSection worth, Map<String, Double> prices) {
		if (worth == null) {
			return;
		}
		Map<String, String> materials = new HashMap<>();
		for (Material m : Material.values()) {
			materials.put(m.name().replace("_", "").toLowerCase(Locale.ROOT), m.name());
		}
		for (String key : worth.getKeys(false)) {
			String material = materials.get(key.replace("_", "").toLowerCase(Locale.ROOT));
			double price = worth.isConfigurationSection(key) ? worth.getDouble(key + ".0", worth.getDouble(key + ".*", 0))
					: worth.getDouble(key, 0);
			if (material != null && price > 0) {
				prices.put(material, price);
			}
		}
	}

	/** @return The price of one, or 0 if no list has it. For a group like "#logs", its cheapest priced member. */
	@Override
	public double applyAsDouble(String material) {
		if (material == null) {
			return 0;
		}
		if (ItemSpec.isTagText(material)) {
			String name = material.trim().toLowerCase(Locale.ROOT).replaceFirst("^(#|tag:)", "").replaceFirst("^minecraft:", "");
			var tag = ItemSpec.findTag(name);
			return tag == null ? 0
					: tag.getValues().stream().map(m -> prices.get(m.name())).filter(p -> p != null).mapToDouble(Double::doubleValue).min().orElse(0);
		}
		Material m = Material.matchMaterial(material);
		return prices.getOrDefault(m == null ? material.toUpperCase(Locale.ROOT) : m.name(), 0.0);
	}

	/** @return What every DELIVER objective in the quest asks for is worth altogether. */
	static double delivered(Map<String, Object> body, ToDoubleFunction<String> price) {
		double total = 0;
		if (body.get("stages") instanceof List<?> stages) {
			for (Object stage : stages) {
				if (stage instanceof Map<?, ?> s && s.get("objectives") instanceof Map<?, ?> objectives) {
					for (Object o : objectives.values()) {
						if (o instanceof Map<?, ?> objective && "DELIVER".equalsIgnoreCase(String.valueOf(objective.get("type")))
								&& objective.get("items") instanceof List<?> items) {
							for (Object i : items) {
								if (i instanceof Map<?, ?> item && item.get("material") != null) {
									int amount = item.get("amount") instanceof Number n ? n.intValue() : 1;
									total += amount * price.applyAsDouble(String.valueOf(item.get("material")));
								}
							}
						}
					}
				}
			}
		}
		return total;
	}

	/** @return true if the quest has a DELIVER objective. */
	static boolean hasDelivery(Map<String, Object> body) {
		return body.get("stages") instanceof List<?> stages && stages.stream().anyMatch(st -> st instanceof Map<?, ?> m
				&& m.get("objectives") instanceof Map<?, ?> objs
				&& objs.values().stream().anyMatch(o -> o instanceof Map<?, ?> om && "DELIVER".equalsIgnoreCase(String.valueOf(om.get("type")))));
	}
}
