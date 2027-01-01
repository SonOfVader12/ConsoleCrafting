package io.github.sonofvader12.consolecrafting.tabs;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;

/**
 * Which tab, slot and variant are selected, and which part of each row is scrolled into view. Search results can
 * stand in for the tab's slots. The tab keeps its own selection meanwhile, and the tab that the selected result lives
 * in is lit instead.
 */
public final class TabSelection {
	/** In place of a lit tab, when a search found nothing. */
	public static final int NO_TAB = -1;

	private record Place(int tab, int slot, int variant) {
	}

	private final List<ResolvedTabs.Tab> tabs;
	private final int visibleTabs;
	private final int visibleSlots;
	private final Predicate<ResolvedTabs.Variant> craftable;

	private int tab;
	private int firstTab;
	private Row tabRow;
	/** Null when not searching. The only row that can be empty. */
	private Row results;
	/** Where the selected result lives, or null if there is none. */
	private Place home;
	/** How far the tabs are scrolled during a search, so that leaving it can go back to {@link #firstTab}. */
	private int firstTabInSearch;
	/** The first place of every recipe in tab order, as in {@link RecipeSearch}. Null until the first search. */
	private Map<ResourceLocation, Place> places;

	/** @param tabs must have at least one tab */
	public TabSelection(ResolvedTabs tabs, int visibleTabs, int visibleSlots, Predicate<ResolvedTabs.Variant> craftable) {
		if (tabs.tabs().isEmpty()) {
			throw new IllegalArgumentException("There are no tabs to select from");
		}
		this.tabs = tabs.tabs();
		this.visibleTabs = visibleTabs;
		this.visibleSlots = visibleSlots;
		this.craftable = craftable;
		selectTab(0);
	}

	/** Starts at the tab's first slot, with each slot on its first craftable variant. Leaves the search. */
	public void selectTab(int index) {
		// From what is on show, so that a tab does not move away from under the mouse when clicked.
		firstTab = scrollIntoView(firstTab(), index, visibleTabs);
		tab = index;
		tabRow = new Row(tabs.get(index).slots());
		leaveSearch();
	}

	/** Stays where it is if there is no such tab. */
	public void selectTab(String id) {
		for (int index = 0; index < tabs.size(); index++) {
			if (tabs.get(index).id().equals(id)) {
				selectTab(index);
				return;
			}
		}
	}

	/**
	 * Goes to the recipe that was selected in an earlier set of tabs, so that a change of tabs does not put another
	 * recipe under the player's craft key. Prefers the same tab, and stays where it is if no tab has the recipe.
	 * Does not bring back a search, whose results depend on the tabs: see {@link #updateResults}.
	 */
	public void restore(TabSelection earlier) {
		selectTab(earlier.tab().id());
		ResourceLocation recipe = earlier.tabRow.variant().recipeId();
		if (tabRow.select(recipe)) {
			return;
		}
		int fallback = tab;
		for (int index = 0; index < tabs.size(); index++) {
			selectTab(index);
			if (tabRow.select(recipe)) {
				return;
			}
		}
		selectTab(fallback);
	}

	/** Shows search results in place of the tab's slots, starting at the first one. */
	public void showResults(List<ResolvedTabs.Slot> slots) {
		startResults(slots);
		findHome();
	}

	/** Shows the results of the same search in new tabs, and stays on the recipe if it is still there. */
	public void updateResults(List<ResolvedTabs.Slot> slots, Optional<ResourceLocation> recipe) {
		startResults(slots);
		recipe.ifPresent(results::select);
		findHome();
	}

	private void startResults(List<ResolvedTabs.Slot> slots) {
		if (!isSearching()) {
			firstTabInSearch = firstTab;
		}
		results = new Row(slots);
	}

	/** Call whenever another result may be selected. */
	private void findHome() {
		if (!isSearching()) {
			return;
		}
		if (places == null) {
			places = findPlaces();
		}
		home = variant().map(variant -> places.get(variant.recipeId())).orElse(null);
		if (home != null) {
			firstTabInSearch = scrollIntoView(firstTabInSearch, home.tab(), visibleTabs);
		}
	}

	private Map<ResourceLocation, Place> findPlaces() {
		Map<ResourceLocation, Place> found = new HashMap<>();
		for (int tabIndex = 0; tabIndex < tabs.size(); tabIndex++) {
			List<ResolvedTabs.Slot> slots = tabs.get(tabIndex).slots();
			for (int slot = 0; slot < slots.size(); slot++) {
				List<ResolvedTabs.Variant> variants = slots.get(slot).variants();
				for (int variant = 0; variant < variants.size(); variant++) {
					found.putIfAbsent(variants.get(variant).recipeId(), new Place(tabIndex, slot, variant));
				}
			}
		}
		return found;
	}

	/** Back to the tab and recipe from before the search. */
	public void leaveSearch() {
		results = null;
		home = null;
	}

	/** Leaves the search for the selected result's own tab, with the same recipe selected. Without one, as {@link #leaveSearch}. */
	public void goToResult() {
		Place target = home;
		if (target == null) {
			leaveSearch();
			return;
		}
		selectTab(target.tab());
		tabRow.select(target.slot(), target.variant());
	}

	public boolean isSearching() {
		return results != null;
	}

	/** Counts from the lit tab, or from the tab from before the search if none is lit. */
	public void moveTab(int by) {
		int from = litTab() == NO_TAB ? tab : litTab();
		selectTab(Math.floorMod(from + by, tabs.size()));
	}

	public void selectSlot(int index) {
		row().selectSlot(index);
		findHome();
	}

	public void moveSlot(int by) {
		if (!slots().isEmpty()) {
			selectSlot(Math.floorMod(slotIndex() + by, slots().size()));
		}
	}

	public void moveVariant(int by) {
		if (!slots().isEmpty()) {
			row().variants[slotIndex()] = Math.floorMod(variantIndex() + by, variantCount());
			findHome();
		}
	}

	public List<ResolvedTabs.Tab> tabs() {
		return tabs;
	}

	/** While searching, the tab from before the search. */
	public ResolvedTabs.Tab tab() {
		return tabs.get(tab);
	}

	public int tabIndex() {
		return tab;
	}

	/** The tab to show as selected: while searching the one the selected result lives in, or {@link #NO_TAB}. */
	public int litTab() {
		if (!isSearching()) {
			return tab;
		}
		return home == null ? NO_TAB : home.tab();
	}

	public int firstTab() {
		return isSearching() ? firstTabInSearch : firstTab;
	}

	/** Empty if a search found nothing. */
	public List<ResolvedTabs.Slot> slots() {
		return row().slots;
	}

	public int slotIndex() {
		return row().slot;
	}

	public int firstSlot() {
		return row().firstSlot;
	}

	public int variantIndex() {
		return slots().isEmpty() ? 0 : row().variantIndex(slotIndex());
	}

	/** 0 if a search found nothing. */
	public int variantCount() {
		return slots().isEmpty() ? 0 : slots().get(slotIndex()).variants().size();
	}

	/** Empty if a search found nothing. */
	public Optional<ResolvedTabs.Variant> variant() {
		return slots().isEmpty() ? Optional.empty() : Optional.of(row().variant());
	}

	/** The variant a slot shows while it is not selected too. */
	public ResolvedTabs.Variant variantOf(int slotIndex) {
		return row().variantOf(slotIndex);
	}

	/** The variant {@code by} steps from the selected one, wrapping around. There must be a selected one. */
	public ResolvedTabs.Variant neighbour(int by) {
		return slots().get(slotIndex()).variants().get(Math.floorMod(variantIndex() + by, variantCount()));
	}

	private Row row() {
		return results != null ? results : tabRow;
	}

	/** Scrolls no further than needed, so a slot does not move away from under the mouse when clicked. */
	private static int scrollIntoView(int first, int selected, int visible) {
		return Math.max(Math.min(first, selected), selected - visible + 1);
	}

	private final class Row {
		/** Decided once the slot is looked at, because planning a craft for a thousand search results takes a while. */
		private static final int UNDECIDED = -1;

		private final List<ResolvedTabs.Slot> slots;
		private final int[] variants;
		private int slot;
		private int firstSlot;

		private Row(List<ResolvedTabs.Slot> slots) {
			this.slots = slots;
			variants = new int[slots.size()];
			Arrays.fill(variants, UNDECIDED);
		}

		private int variantIndex(int slotIndex) {
			if (variants[slotIndex] == UNDECIDED) {
				variants[slotIndex] = firstCraftable(slots.get(slotIndex));
			}
			return variants[slotIndex];
		}

		private int firstCraftable(ResolvedTabs.Slot candidate) {
			for (int index = 0; index < candidate.variants().size(); index++) {
				if (craftable.test(candidate.variants().get(index))) {
					return index;
				}
			}
			return 0;
		}

		private void selectSlot(int index) {
			slot = index;
			firstSlot = scrollIntoView(firstSlot, slot, visibleSlots);
		}

		private void select(int slotIndex, int variant) {
			selectSlot(slotIndex);
			variants[slotIndex] = variant;
		}

		/** @return false if it is not in this row, which then stays as it is */
		private boolean select(ResourceLocation recipe) {
			for (int index = 0; index < slots.size(); index++) {
				List<ResolvedTabs.Variant> options = slots.get(index).variants();
				for (int variant = 0; variant < options.size(); variant++) {
					if (options.get(variant).recipeId().equals(recipe)) {
						select(index, variant);
						return true;
					}
				}
			}
			return false;
		}

		private ResolvedTabs.Variant variant() {
			return variantOf(slot);
		}

		private ResolvedTabs.Variant variantOf(int slotIndex) {
			return slots.get(slotIndex).variants().get(variantIndex(slotIndex));
		}
	}
}
