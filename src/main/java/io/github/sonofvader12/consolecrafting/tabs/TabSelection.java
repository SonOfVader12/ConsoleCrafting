package io.github.sonofvader12.consolecrafting.tabs;

import java.util.List;
import java.util.function.Predicate;

/** Which tab, slot and variant are selected, and which part of each row is scrolled into view. */
public final class TabSelection {
	private final List<ResolvedTabs.Tab> tabs;
	private final int visibleTabs;
	private final int visibleSlots;
	private final Predicate<ResolvedTabs.Variant> craftable;

	private int tab;
	private int firstTab;
	private int slot;
	private int firstSlot;
	private int[] variants;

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

	/** Starts at the tab's first slot, with each slot on its first craftable variant. */
	public void selectTab(int index) {
		tab = index;
		firstTab = scrollIntoView(firstTab, tab, visibleTabs);
		slot = 0;
		firstSlot = 0;
		variants = slots().stream().mapToInt(this::firstCraftable).toArray();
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

	public void moveTab(int by) {
		selectTab(Math.floorMod(tab + by, tabs.size()));
	}

	public void selectSlot(int index) {
		slot = index;
		firstSlot = scrollIntoView(firstSlot, slot, visibleSlots);
	}

	public void moveSlot(int by) {
		selectSlot(Math.floorMod(slot + by, slots().size()));
	}

	public void moveVariant(int by) {
		variants[slot] = Math.floorMod(variants[slot] + by, slots().get(slot).variants().size());
	}

	public List<ResolvedTabs.Tab> tabs() {
		return tabs;
	}

	public ResolvedTabs.Tab tab() {
		return tabs.get(tab);
	}

	public int tabIndex() {
		return tab;
	}

	public int firstTab() {
		return firstTab;
	}

	public List<ResolvedTabs.Slot> slots() {
		return tab().slots();
	}

	public int slotIndex() {
		return slot;
	}

	public int firstSlot() {
		return firstSlot;
	}

	public int variantIndex() {
		return variants[slot];
	}

	public int variantCount() {
		return slots().get(slot).variants().size();
	}

	public ResolvedTabs.Variant variant() {
		return variantOf(slot);
	}

	/** The variant a slot shows while it is not selected too. */
	public ResolvedTabs.Variant variantOf(int slotIndex) {
		return slots().get(slotIndex).variants().get(variants[slotIndex]);
	}

	/** The variant {@code by} steps from the selected one, wrapping around. */
	public ResolvedTabs.Variant neighbour(int by) {
		return slots().get(slot).variants().get(Math.floorMod(variants[slot] + by, variantCount()));
	}

	private int firstCraftable(ResolvedTabs.Slot candidate) {
		for (int index = 0; index < candidate.variants().size(); index++) {
			if (craftable.test(candidate.variants().get(index))) {
				return index;
			}
		}
		return 0;
	}

	/** Scrolls no further than needed, so a slot does not move away from under the mouse when clicked. */
	private static int scrollIntoView(int first, int selected, int visible) {
		return Math.max(Math.min(first, selected), selected - visible + 1);
	}
}
