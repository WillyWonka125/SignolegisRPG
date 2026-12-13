package io.github.willywonka125.SignolegisRPG.quests.generated;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import io.github.willywonka125.SignolegisRPG.quests.ItemSpec;
import io.github.willywonka125.SignolegisRPG.util.Text;

/**
 * Random item pools in templates: an objective or ITEMS reward with "pick: N" keeps N of its listed items,
 * chosen when the quest is made. With "random_amount: true", each kept item's amount is rolled from 1 up to
 * what is listed (after scaling).
 * <p>
 * Each objective's items (by objective id), and each reward's with a "ref", can be named in the template's
 * text: {item.&lt;ref&gt;} = what was chosen ("wheat"), {items.&lt;ref&gt;} = with amounts ("5 wheat and 2 bread").
 */
final class ItemPools {

	private ItemPools() { }

	/**
	 * @param body The template's quest settings (not changed).
	 * @param random Picks the items; null keeps them all, to check every one of them.
	 * @param values The placeholder values; the item and items groups are added.
	 * @return A copy of body with each pool narrowed down.
	 */
	static Map<String, Object> choose(Map<String, Object> body, Random random, Map<String, Object> values) {
		Map<String, Object> out = copy(body);
		Object questItems = out.get("quest_items");
		if (out.get("stages") instanceof List<?> stages) {
			for (Object stage : stages) {
				if (stage instanceof Map<?, ?> s && s.get("objectives") instanceof Map<?, ?> objectives) {
					for (Map.Entry<?, ?> e : objectives.entrySet()) {
						narrow(e.getValue(), String.valueOf(e.getKey()), random, values, questItems);
					}
				}
			}
		}
		if (out.get("rewards") instanceof List<?> rewards) {
			for (Object reward : rewards) {
				if (reward instanceof Map<?, ?> r) {
					narrow(reward, r.get("ref") == null ? null : String.valueOf(r.get("ref")), random, values, questItems);
				}
			}
		}
		return out;
	}

	@SuppressWarnings("unchecked")
	private static void narrow(Object entry, String ref, Random random, Map<String, Object> values, Object questItems) {
		if (!(entry instanceof Map<?, ?>)) {
			return;
		}
		Map<String, Object> map = (Map<String, Object>) entry;
		Object pick = map.remove("pick");
		map.remove("ref");
		boolean randomAmount = Boolean.TRUE.equals(map.remove("random_amount"));
		if (!(map.get("items") instanceof List<?> items) || items.isEmpty()) {
			return;
		}
		List<Object> chosen = new ArrayList<>(items);
		if (random != null && pick instanceof Number n && n.intValue() > 0 && n.intValue() < chosen.size()) {
			Collections.shuffle(chosen, random);
			chosen = new ArrayList<>(chosen.subList(0, n.intValue()));
			map.put("items", chosen);
		}
		if (random != null && randomAmount) {
			for (Object o : chosen) {
				if (o instanceof Map<?, ?> item) {
					Object most = item.get("amount") == null ? 1 : Placeholders.apply(item.get("amount"), values);
					if (most instanceof Number n && n.intValue() > 1) {
						((Map<Object, Object>) item).put("amount", 1 + random.nextInt(n.intValue()));
					}
				}
			}
		}
		if (ref == null) {
			return;
		}
		List<String> names = new ArrayList<>();
		List<String> counted = new ArrayList<>();
		for (Object o : chosen) {
			if (o instanceof Map<?, ?> item) {
				String name = name(item, values, questItems);
				Object amount = item.get("amount") == null ? 1 : Placeholders.apply(item.get("amount"), values);
				names.add(name);
				counted.add(amount + " " + name);
			}
		}
		values.put("item." + ref, join(names));
		values.put("items." + ref, join(counted));
	}

	private static String name(Map<?, ?> item, Map<String, Object> values, Object questItems) {
		if (item.get("name") != null) {
			return String.valueOf(Placeholders.apply(String.valueOf(item.get("name")), values));
		}
		if (item.get("quest_item") != null) {
			Object key = item.get("quest_item");
			return questItems instanceof Map<?, ?> all && all.get(key) instanceof Map<?, ?> q && q.get("name") != null
					? String.valueOf(Placeholders.apply(String.valueOf(q.get("name")), values))
					: String.valueOf(key);
		}
		String material = String.valueOf(item.get("material"));
		String label = ItemSpec.isTagText(material) ? ItemSpec.labelFor(material) : Text.pretty(material);
		return label.toLowerCase(Locale.ROOT);
	}

	/** @return "a", "a and b" or "a, b and c". */
	private static String join(List<String> parts) {
		if (parts.size() < 2) {
			return String.join("", parts);
		}
		return String.join(", ", parts.subList(0, parts.size() - 1)) + " and " + parts.get(parts.size() - 1);
	}

	private static Map<String, Object> copy(Map<String, Object> map) {
		Map<String, Object> out = new LinkedHashMap<>();
		map.forEach((k, v) -> out.put(k, copyValue(v)));
		return out;
	}

	private static Object copyValue(Object value) {
		if (value instanceof Map<?, ?> map) {
			Map<Object, Object> out = new LinkedHashMap<>();
			map.forEach((k, v) -> out.put(k, copyValue(v)));
			return out;
		}
		if (value instanceof List<?> list) {
			List<Object> out = new ArrayList<>();
			list.forEach(v -> out.add(copyValue(v)));
			return out;
		}
		return value;
	}
}
