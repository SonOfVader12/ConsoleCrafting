package io.github.sonofvader12.consolecrafting.tabs;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

/**
 * What the editor shows and does: every tab of a {@link TabDraft}, what is selected, what the player carries and where
 * it would land. Shows each item once, however many recipes it has, because tabs list items.
 *
 * <p>Something carried stays in its place in the draft until it is put down, so putting it back changes nothing.
 */
public final class TabEditor {
	public enum TabState {
		REGULAR,
		/** Holds what no other tab lists. Cannot be changed. */
		AUTOMATIC,
		/** The server's or a built-in tab without content, which the crafting screen leaves out. */
		HIDDEN,
		/** The player's own tab without content. */
		EMPTY,
		/** Lists only items without a recipe here, such as those of a missing mod. */
		NOTHING_HERE
	}

	/** Why something can only be copied. */
	public enum OnlyCopy {
		NO,
		/** It leaves an automatic tab by itself once another tab lists it. */
		FROM_AUTOMATIC,
		/** Recipes in Favorites keep their regular place. */
		INTO_FAVORITES
	}

	/**
	 * @param slot its number in its tab
	 * @param wholeSlot false for one item of a slot with more
	 * @param variants what is carried, never empty
	 */
	public record Carried(String tab, boolean automatic, int slot, boolean wholeSlot, List<ResolvedTabs.Variant> variants) {
		private List<ResourceLocation> items() {
			return variants.stream().map(ResolvedTabs.Variant::itemId).toList();
		}

		private TabDraft.Source source() {
			if (automatic) {
				return new TabDraft.Automatic(items());
			}
			return wholeSlot ? new TabDraft.Slot(tab, slot) : new TabDraft.Item(tab, slot, items().getFirst());
		}
	}

	/** @param automaticTab the name of the automatic tab that has it now, if no other tab does */
	public record Removal(EditResult result, Optional<String> automaticTab) {
	}

	private final TabDraft draft;
	private final Function<TabLayout, ResolvedTabs> resolver;
	private final int visibleTabs;
	private final int visibleSlots;
	private TabSelection selection;

	/** Null if nothing is carried. */
	private Carried carried;
	/** What was selected when it was taken, to select it again when it is put back. */
	private ResourceLocation takenOn;
	private boolean copying;
	private boolean joining;
	/** The slot to join, or the number of slots in front of the gap. */
	private int place;
	private int firstSlot;

	/** @param resolver as {@link TabResolver#resolve}. Must give at least one tab */
	public TabEditor(TabDraft draft, Function<TabLayout, ResolvedTabs> resolver, int visibleTabs, int visibleSlots) {
		this.draft = draft;
		this.resolver = resolver;
		this.visibleTabs = visibleTabs;
		this.visibleSlots = visibleSlots;
		selection = newSelection();
	}

	private TabSelection newSelection() {
		Map<String, ResolvedTabs.Tab> resolved = new LinkedHashMap<>();
		resolver.apply(draft.layout()).tabs().forEach(tab -> resolved.put(tab.id(), tab));
		List<ResolvedTabs.Tab> tabs = new ArrayList<>();
		for (TabDefinition tab : draft.tabs()) {
			ResolvedTabs.Tab shown = resolved.remove(tab.id());
			tabs.add(shown != null ? withItemsOnce(shown) : new ResolvedTabs.Tab(tab.id(), tab.name(),
					BuiltInRegistries.ITEM.getOptional(tab.icon()).map(ItemStack::new).orElse(ItemStack.EMPTY), false, List.of()));
		}
		resolved.values().forEach(tab -> tabs.add(withItemsOnce(tab)));
		return new TabSelection(new ResolvedTabs(List.copyOf(tabs)), visibleTabs, visibleSlots, variant -> true);
	}

	private static ResolvedTabs.Tab withItemsOnce(ResolvedTabs.Tab tab) {
		return new ResolvedTabs.Tab(tab.id(), tab.name(), tab.icon(), tab.automatic(), tab.slots().stream().map(slot -> {
			Map<ResourceLocation, ResolvedTabs.Variant> byItem = new LinkedHashMap<>();
			slot.variants().forEach(variant -> byItem.putIfAbsent(variant.itemId(), variant));
			return new ResolvedTabs.Slot(List.copyOf(byItem.values()));
		}).toList());
	}

	public TabDraft draft() {
		return draft;
	}

	/** For looking, and for moving the selection while nothing is carried. Another object after every change. */
	public TabSelection selection() {
		return selection;
	}

	public TabState state(ResolvedTabs.Tab tab) {
		if (tab.automatic()) {
			return TabState.AUTOMATIC;
		}
		if (!tab.slots().isEmpty()) {
			return TabState.REGULAR;
		}
		if (!draft.tab(tab.id()).map(TabDefinition::groups).orElse(List.of()).isEmpty()) {
			return TabState.NOTHING_HERE;
		}
		return draft.isOwn(tab.id()) ? TabState.EMPTY : TabState.HIDDEN;
	}

	/** Goes to an item in a tab, or else to the tab's first slot. Stays where it is if there is no such tab. */
	public void select(String tab, Optional<ResourceLocation> item) {
		selection.selectTab(tab);
		if (selection.tab().id().equals(tab)) {
			item.ifPresent(wanted -> selectItem(wanted, 0));
		}
	}

	/** @param nearSlot preferred, as a tab can list an item more than once */
	private boolean selectItem(ResourceLocation item, int nearSlot) {
		int slot = findItem(selection.slots(), item, nearSlot);
		if (slot < 0) {
			return false;
		}
		List<ResolvedTabs.Variant> variants = selection.slots().get(slot).variants();
		for (int index = 0; index < variants.size(); index++) {
			if (variants.get(index).itemId().equals(item)) {
				selection.select(slot, index);
			}
		}
		return true;
	}

	/** @return -1 if no slot has it */
	private static int findItem(List<ResolvedTabs.Slot> slots, ResourceLocation item, int nearSlot) {
		if (nearSlot < slots.size() && has(slots.get(nearSlot), item)) {
			return nearSlot;
		}
		for (int slot = 0; slot < slots.size(); slot++) {
			if (has(slots.get(slot), item)) {
				return slot;
			}
		}
		return -1;
	}

	private static boolean has(ResolvedTabs.Slot slot, ResourceLocation item) {
		return slot.variants().stream().anyMatch(variant -> variant.itemId().equals(item));
	}

	/**
	 * Call when the recipes or the draft may have changed. Stays on the same tab and item if they are still there, and
	 * lets go of what is carried if that is gone.
	 *
	 * @return false if something else is selected or carried now, or the place to put it is another one
	 */
	public boolean update() {
		TabSelection earlier = selection;
		Object before = situation();
		Optional<ResourceLocation> anchor = carried == null ? Optional.empty() : itemAt(place);
		int firstSlotBefore = firstSlot;

		selection = newSelection();
		selection.selectTab(Math.min(earlier.tabIndex(), selection.tabs().size() - 1));
		selection.selectTab(earlier.tab().id());
		if (!earlier.variant().map(variant -> selectItem(variant.itemId(), earlier.slotIndex())).orElse(false)
				&& !selection.slots().isEmpty()) {
			selection.selectSlot(Math.min(earlier.slotIndex(), selection.slots().size() - 1));
		}
		selection.scrollTo(earlier.firstTab(), earlier.firstSlot());

		if (carried != null) {
			String from = carried.tab();
			carried = findAgain(carried).orElse(null);
			if (carried == null) {
				select(from, Optional.empty());
			} else {
				int found = anchor.map(item -> findItem(selection.slots(), item, place)).orElse(-1);
				joining &= found >= 0;
				place = found >= 0 ? found : Math.min(place, selection.slots().size());
				firstSlot = firstSlotBefore;
				settlePlace();
			}
		}
		return before.equals(situation());
	}

	private Object situation() {
		List<Object> situation = new ArrayList<>(List.of(selection.tab().id(), selection.variant().map(ResolvedTabs.Variant::itemId)));
		if (carried != null) {
			situation.addAll(List.of(carried.items(), joining, itemAt(place)));
		}
		return situation;
	}

	private Optional<ResourceLocation> itemAt(int slot) {
		return slot < selection.slots().size() ? Optional.of(selection.slots().get(slot).variants().getFirst().itemId()) : Optional.empty();
	}

	private Optional<Carried> findAgain(Carried old) {
		List<ResolvedTabs.Slot> slots = List.of();
		for (ResolvedTabs.Tab tab : selection.tabs()) {
			if (tab.id().equals(old.tab())) {
				slots = tab.slots();
			}
		}
		for (ResourceLocation item : old.items()) {
			int slot = findItem(slots, item, old.slot());
			if (slot >= 0) {
				List<ResolvedTabs.Variant> variants = slots.get(slot).variants();
				boolean wholeSlot = old.wholeSlot() || variants.size() == 1;
				return Optional.of(new Carried(old.tab(), old.automatic(), slot, wholeSlot, wholeSlot ? variants
						: variants.stream().filter(variant -> variant.itemId().equals(item)).toList()));
			}
		}
		return Optional.empty();
	}

	// --- Taking ---

	/** Empty if nothing is carried. */
	public Optional<Carried> carried() {
		return Optional.ofNullable(carried);
	}

	/** Takes the selected slot with everything in it. @return false if nothing is selected */
	public boolean take() {
		return take(true);
	}

	/** Whether the selected slot has more than the selected item. */
	public boolean canTakeOne() {
		return selection.variantCount() > 1 && !selection.tab().automatic();
	}

	/** Takes only the selected item out of its slot. @return false if not {@link #canTakeOne} */
	public boolean takeOne() {
		return canTakeOne() && take(false);
	}

	private boolean take(boolean wholeSlot) {
		if (carried != null || selection.variant().isEmpty()) {
			return false;
		}
		int slot = selection.slotIndex();
		carried = new Carried(selection.tab().id(), selection.tab().automatic(), slot, wholeSlot,
				wholeSlot ? selection.slots().get(slot).variants() : List.of(selection.variant().get()));
		takenOn = selection.variant().get().itemId();
		copying = false;
		joining = false;
		firstSlot = selection.firstSlot();
		// Directly behind its slot if it comes out of one.
		place = wholeSlot ? slot : slot + 1;
		settlePlace();
		return true;
	}

	/** Lets go without changing anything, and goes back to where it is. */
	public void putBack() {
		Carried back = carried;
		if (back == null) {
			return;
		}
		carried = null;
		selection.selectTab(back.tab());
		if (!selectItem(takenOn, back.slot())) {
			selectItem(back.items().getFirst(), back.slot());
		}
	}

	// --- Moving or copying ---

	/** Whether putting it down here leaves it in its old place too. */
	public boolean isCopying() {
		return copying || onlyCopy() != OnlyCopy.NO;
	}

	public OnlyCopy onlyCopy() {
		if (carried == null) {
			return OnlyCopy.NO;
		}
		if (carried.automatic()) {
			return OnlyCopy.FROM_AUTOMATIC;
		}
		return selection.tab().id().equals(Favorites.TAB_ID) && !isInOwnTab() ? OnlyCopy.INTO_FAVORITES : OnlyCopy.NO;
	}

	/** @return false if it can only be copied here */
	public boolean switchCopying() {
		if (carried == null || onlyCopy() != OnlyCopy.NO) {
			return false;
		}
		copying = !copying;
		settlePlace();
		return true;
	}

	// --- Choosing the place ---

	/** Takes along what is carried, which then goes last unless another place is chosen. */
	public void selectTab(int index) {
		selection.selectTab(index);
		arrive();
	}

	public void moveTab(int by) {
		selection.moveTab(by);
		arrive();
	}

	private void arrive() {
		if (carried == null) {
			return;
		}
		joining = false;
		place = isInOwnTab() ? carried.slot() + (carried.wholeSlot() ? 0 : 1) : selection.slots().size();
		firstSlot = 0;
		settlePlace();
	}

	private boolean isInOwnTab() {
		return selection.tab().id().equals(carried.tab());
	}

	/** False in an automatic tab. */
	public boolean canPutHere() {
		return carried != null && !selection.tab().automatic();
	}

	/** Whether it would become a variant of slot {@link #place}. Otherwise it gets a slot of its own in front of that one. */
	public boolean isJoining() {
		return joining;
	}

	/** See {@link #isJoining}. Can be one more than the last slot if not joining. */
	public int place() {
		return place;
	}

	/** Whether putting it down here would leave it where it is. */
	public boolean isOldPlace() {
		return carried != null && isInOwnTab() && !isCopying() && place == carried.slot() && joining != carried.wholeSlot();
	}

	/** The first slot on show, which follows the place while something is carried. */
	public int firstSlot() {
		return carried == null ? selection.firstSlot() : firstSlot;
	}

	public void movePlace(int by) {
		if (!canPutHere()) {
			return;
		}
		int count = selection.slots().size() + (joining ? 0 : 1);
		do {
			place = Math.floorMod(place + by, count);
		} while (!isPlace(joining, place));
		scrollToPlace();
	}

	/** Changes between joining a slot and a slot of its own. @return false if there is no slot to join */
	public boolean switchJoining() {
		if (!canPutHere()) {
			return false;
		}
		if (joining) {
			joining = false;
			settlePlace();
			return true;
		}
		// The slot behind the gap, or else the nearest one.
		for (int distance = 0; distance <= selection.slots().size(); distance++) {
			for (int slot : new int[] {place + distance, place - distance}) {
				if (slot >= 0 && slot < selection.slots().size() && isPlace(true, slot)) {
					joining = true;
					place = slot;
					scrollToPlace();
					return true;
				}
			}
		}
		return false;
	}

	/** Chooses a place directly, without scrolling. @param slot may be too high, which means last */
	public void setPlace(boolean join, int slot) {
		if (canPutHere()) {
			joining = join && slot < selection.slots().size() && isPlace(true, slot);
			place = Math.min(slot, selection.slots().size());
			if (!joining && !isPlace(false, place)) {
				place--;
			}
		}
	}

	/** Scrolls the row without changing the place. */
	public void scroll(int by) {
		firstSlot = Math.clamp(firstSlot + by, 0, Math.max(0, selection.slots().size() - visibleSlots));
	}

	/** A slot cannot join itself, and has the same gap on both sides of it. */
	private boolean isPlace(boolean join, int slot) {
		if (!isInOwnTab() || !carried.wholeSlot()) {
			return true;
		}
		return join ? slot != carried.slot() : slot != carried.slot() + 1;
	}

	private void settlePlace() {
		if (!isPlace(joining, place)) {
			joining = false;
			place = carried.slot();
		}
		scrollToPlace();
	}

	private void scrollToPlace() {
		scroll(0);
		// A gap also fits behind the last slot on show.
		firstSlot = Math.max(Math.min(firstSlot, place), place - visibleSlots + (joining ? 1 : 0));
	}

	// --- Putting down and removing ---

	/**
	 * Puts down what is carried and selects it there. If that is not possible it stays in the player's hand, except that
	 * {@link EditResult#UNCHANGED} means it is back where it was.
	 */
	public EditResult putDown() {
		if (carried == null) {
			return EditResult.NOT_THERE;
		}
		if (!canPutHere()) {
			return EditResult.AUTOMATIC_TAB;
		}
		if (isOldPlace()) {
			putBack();
			return EditResult.UNCHANGED;
		}
		String tab = selection.tab().id();
		boolean movesSlotInTab = isInOwnTab() && !isCopying() && carried.wholeSlot();
		int target = movesSlotInTab && place > carried.slot() ? place - 1 : place;
		TabDraft.Target to = joining ? new TabDraft.Into(tab, place) : new TabDraft.Place(tab, target);
		EditResult result = isCopying() ? draft.copy(carried.source(), to) : draft.move(carried.source(), to);
		if (result == EditResult.UNCHANGED) {
			putBack();
		}
		if (result != EditResult.DONE) {
			return result;
		}
		List<ResourceLocation> items = carried.items();
		int scrolled = firstSlot;
		carried = null;
		rebuild(scrolled);
		for (ResourceLocation item : items) {
			// Some may have been left out, because the tab had them already.
			if (target < selection.slots().size() && has(selection.slots().get(target), item)) {
				selectItem(item, target);
				break;
			}
		}
		selection.scrollTo(selection.firstTab(), scrolled);
		return result;
	}

	/** Takes what is carried out of its tab, and selects what took its place there. */
	public Removal remove() {
		if (carried == null) {
			return new Removal(EditResult.NOT_THERE, Optional.empty());
		}
		Carried gone = carried;
		Set<ResourceLocation> automaticBefore = new HashSet<>();
		selection.tabs().stream().filter(ResolvedTabs.Tab::automatic).flatMap(tab -> tab.slots().stream())
				.flatMap(slot -> slot.variants().stream()).forEach(variant -> automaticBefore.add(variant.itemId()));
		EditResult result = draft.remove(gone.source());
		if (result != EditResult.DONE) {
			return new Removal(result, Optional.empty());
		}
		putBack();
		int slot = selection.slotIndex();
		int variant = selection.variantIndex();
		int scrolled = selection.firstSlot();
		rebuild(scrolled);
		if (!selection.slots().isEmpty()) {
			int neighbour = Math.min(slot, selection.slots().size() - 1);
			selection.select(neighbour, gone.wholeSlot() ? 0 : Math.min(variant, selection.slots().get(neighbour).variants().size() - 1));
		}
		selection.scrollTo(selection.firstTab(), scrolled);
		Optional<String> automatic = selection.tabs().stream().filter(ResolvedTabs.Tab::automatic)
				.filter(tab -> gone.items().stream().anyMatch(item -> !automaticBefore.contains(item) && findItem(tab.slots(), item, 0) >= 0))
				.map(ResolvedTabs.Tab::name).findFirst();
		return new Removal(result, automatic);
	}

	/** Shows the draft as it is now, in the same tab. */
	private void rebuild(int scrolled) {
		TabSelection earlier = selection;
		selection = newSelection();
		selection.selectTab(earlier.tab().id());
		selection.scrollTo(earlier.firstTab(), scrolled);
	}

	// --- Whole tabs ---

	/** The tab beside another as shown here, where hidden tabs count too. Empty beside an automatic tab or the end. */
	public Optional<TabDefinition> neighbour(String tab, int by) {
		List<TabDefinition> tabs = draft.tabs();
		int index = tabs.stream().map(TabDefinition::id).toList().indexOf(tab);
		return index < 0 || index + by < 0 || index + by >= tabs.size() ? Optional.empty() : Optional.of(tabs.get(index + by));
	}

	/** @param by -1 or 1 */
	public EditResult moveTabItself(String tab, int by) {
		Optional<TabDefinition> neighbour = neighbour(tab, by);
		if (neighbour.isEmpty()) {
			return EditResult.UNCHANGED;
		}
		EditResult result = by < 0 ? draft.moveTabBefore(tab, neighbour.get().id()) : draft.moveTabAfter(tab, neighbour.get().id());
		update();
		return result;
	}
}
