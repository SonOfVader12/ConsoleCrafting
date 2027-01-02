package io.github.sonofvader12.consolecrafting.tabs;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A set of tabs with unique IDs, in no particular order. */
public record TabLayout(List<TabDefinition> tabs) {
	public static final TabLayout EMPTY = new TabLayout(List.of());
	/** The order the tabs are shown in. */
	public static final Comparator<TabDefinition> ORDER = Comparator.comparingInt(TabDefinition::order).thenComparing(TabDefinition::id);

	/** @throws IllegalArgumentException if two tabs share an ID */
	public TabLayout {
		tabs = List.copyOf(tabs);
		if (tabs.stream().map(TabDefinition::id).distinct().count() != tabs.size()) {
			throw new IllegalArgumentException("two tabs have the same id");
		}
	}

	/** Same ID replaces, new ID adds, everything else stays. */
	public TabLayout overriddenBy(List<TabDefinition> overrides) {
		Map<String, TabDefinition> merged = new LinkedHashMap<>();
		tabs.forEach(tab -> merged.put(tab.id(), tab));
		overrides.forEach(tab -> merged.put(tab.id(), tab));
		return new TabLayout(new ArrayList<>(merged.values()));
	}

	/** Favorites belong to one player, so they are never part of a server's layout. */
	public TabLayout withoutFavorites() {
		return new TabLayout(tabs.stream().filter(tab -> !tab.id().equals(Favorites.TAB_ID)).toList());
	}
}
