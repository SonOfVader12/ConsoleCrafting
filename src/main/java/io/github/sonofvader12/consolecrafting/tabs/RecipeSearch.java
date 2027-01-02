package io.github.sonofvader12.consolecrafting.tabs;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import net.minecraft.resources.ResourceLocation;

/** Finds recipes by the name of what they make. Prepares every name once, so make a new one only for new tabs or names. */
public final class RecipeSearch {
	/** Only the accents of Latin, Greek and Cyrillic letters: in other scripts such marks can change the word. */
	private static final Pattern ACCENTS = Pattern.compile("[\\u0300-\\u036F]+");
	private static final Pattern SPACES = Pattern.compile("\\s+");

	private record Entry(ResolvedTabs.Variant variant, String name) {
	}

	private final List<List<Entry>> slots = new ArrayList<>();

	/** @param names gives the name a player sees for a recipe */
	public RecipeSearch(ResolvedTabs tabs, Function<ResolvedTabs.Variant, String> names) {
		Set<ResourceLocation> seen = new HashSet<>();
		for (int tab : tabs.searchOrder()) {
			for (ResolvedTabs.Slot slot : tabs.tabs().get(tab).slots()) {
				List<Entry> entries = slot.variants().stream()
						.filter(variant -> seen.add(variant.recipeId()))
						.map(variant -> new Entry(variant, simplify(names.apply(variant))))
						.toList();
				if (!entries.isEmpty()) {
					slots.add(entries);
				}
			}
		}
	}

	/** @return false if there is nothing to search for */
	public static boolean isSearch(String text) {
		return !simplify(text).isEmpty();
	}

	/**
	 * @return the slots with a name that has every typed word, reduced to those names. Slots with a name that starts
	 * with the whole text come first. Empty if nothing matches or the text is blank.
	 */
	public List<ResolvedTabs.Slot> find(String text) {
		String typed = simplify(text);
		if (typed.isEmpty()) {
			return List.of();
		}
		String[] words = typed.split(" ");
		List<ResolvedTabs.Slot> found = new ArrayList<>();
		List<ResolvedTabs.Slot> others = new ArrayList<>();
		for (List<Entry> slot : slots) {
			List<Entry> matches = slot.stream().filter(entry -> hasAll(entry.name(), words)).toList();
			if (!matches.isEmpty()) {
				boolean startsWithText = matches.stream().anyMatch(entry -> entry.name().startsWith(typed));
				(startsWithText ? found : others).add(new ResolvedTabs.Slot(matches.stream().map(Entry::variant).toList()));
			}
		}
		found.addAll(others);
		return List.copyOf(found);
	}

	private static boolean hasAll(String name, String[] words) {
		for (String word : words) {
			if (!name.contains(word)) {
				return false;
			}
		}
		return true;
	}

	/** Upper case rather than lower case, because it also makes the Turkish dotless i and the two Greek small sigmas alike. */
	private static String simplify(String text) {
		String withoutAccents = ACCENTS.matcher(Normalizer.normalize(text, Normalizer.Form.NFKD)).replaceAll("");
		return SPACES.matcher(withoutAccents).replaceAll(" ").strip().toUpperCase(Locale.ROOT);
	}
}
