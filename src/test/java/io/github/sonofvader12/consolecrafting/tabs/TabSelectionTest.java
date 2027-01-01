package io.github.sonofvader12.consolecrafting.tabs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class TabSelectionTest {
	@Test
	void movingWrapsAround() {
		TabSelection selection = select(Set.of(), tab("a", 3, 1, 1), tab("b", 1));

		selection.moveVariant(-1);
		assertEquals("a/0/2", selected(selection));
		selection.moveVariant(1);
		assertEquals("a/0/0", selected(selection));
		selection.moveSlot(-1);
		assertEquals("a/2/0", selected(selection));
		selection.moveSlot(1);
		assertEquals("a/0/0", selected(selection));
		selection.moveTab(-1);
		assertEquals("b/0/0", selected(selection));
		selection.moveTab(1);
		assertEquals("a/0/0", selected(selection));
	}

	@Test
	void slotsStartOnTheirFirstCraftableVariantAndRememberChanges() {
		TabSelection selection = select(Set.of("a/0/2", "a/1/1", "a/1/2"), tab("a", 4, 3, 2));

		assertEquals("a/0/2", selected(selection));
		assertEquals("a/1/1", selection.variantOf(1).recipeId().getPath());
		assertEquals("a/2/0", selection.variantOf(2).recipeId().getPath());
		assertEquals("a/0/3", selection.neighbour(1).recipeId().getPath());

		selection.moveVariant(1);
		selection.moveSlot(1);
		selection.moveSlot(-1);
		assertEquals("a/0/3", selected(selection));
	}

	@Test
	void rowScrollsOnlyAsFarAsNeeded() {
		TabSelection selection = select(Set.of(), tab("a", 1, 1, 1, 1, 1));

		selection.selectSlot(2);
		assertEquals(0, selection.firstSlot());
		selection.moveSlot(1);
		assertEquals(1, selection.firstSlot());
		selection.moveSlot(-1);
		assertEquals(1, selection.firstSlot());
		selection.selectSlot(0);
		assertEquals(0, selection.firstSlot());
		selection.moveSlot(-1);
		assertEquals(2, selection.firstSlot());
	}

	@Test
	void tabStripScrollsAndTabsCanBeFoundById() {
		TabSelection selection = select(Set.of(), tab("a", 1), tab("b", 1), tab("c", 1, 1), tab("d", 1));

		selection.selectTab("c");
		assertEquals("c/0/0", selected(selection));
		assertEquals(1, selection.firstTab());
		selection.moveSlot(1);
		selection.selectTab("missing");
		assertEquals("c/1/0", selected(selection));
	}

	@Test
	void newTabsKeepTheSelectedRecipe() {
		TabSelection earlier = select(Set.of(), tab("a", 1), tab("b", 1, 1, 1, 1, 3));
		earlier.selectTab("b");
		earlier.selectSlot(4);
		earlier.moveVariant(2);

		TabSelection reordered = select(Set.of("b/4/0"), tab("new", 1), tab("b", 1, 1, 1, 1, 3), tab("a", 1));
		reordered.restore(earlier);
		assertEquals("b/4/2", selected(reordered));
		assertEquals(2, reordered.firstSlot());

		ResolvedTabs.Tab moved = new ResolvedTabs.Tab("other", "other", null, true, tab("b", 1, 1, 1, 1, 3).slots());
		TabSelection elsewhere = select(Set.of(), tab("a", 1), tab("b", 1), moved);
		elsewhere.restore(earlier);
		assertEquals("other", elsewhere.tab().id());
		assertEquals("b/4/2", selected(elsewhere));

		TabSelection gone = select(Set.of(), tab("a", 1), tab("b", 1));
		gone.restore(earlier);
		assertEquals("b/0/0", selected(gone));
	}

	@Test
	void searchResultsReplaceTheRowUntilTheSearchEnds() {
		TabSelection selection = select(Set.of("x/1/1"), tab("a", 1), tab("b", 1, 3));
		selection.selectTab("b");
		selection.selectSlot(1);
		selection.moveVariant(2);

		selection.showResults(tab("x", 1, 2, 1, 1).slots());
		assertTrue(selection.isSearching());
		assertEquals("x/0/0", selected(selection));
		assertEquals("b", selection.tab().id());
		selection.moveSlot(1);
		assertEquals("x/1/1", selected(selection));
		selection.moveSlot(2);
		assertEquals(1, selection.firstSlot());

		selection.leaveSearch();
		assertFalse(selection.isSearching());
		assertEquals("b/1/2", selected(selection));
		assertEquals(0, selection.firstSlot());
	}

	@Test
	void changingTabLeavesTheSearchAndCountsFromTheTabBeforeItWhenNoneIsLit() {
		TabSelection selection = select(Set.of(), tab("a", 1), tab("b", 1), tab("c", 1));
		selection.selectTab("b");

		selection.showResults(List.of());
		selection.moveTab(1);
		assertFalse(selection.isSearching());
		assertEquals("c/0/0", selected(selection));

		selection.showResults(tab("x", 1).slots());
		selection.selectTab("missing");
		assertTrue(selection.isSearching());
		selection.selectTab("c");
		assertEquals("c/0/0", selected(selection));
	}

	@Test
	void noResultsMeansNothingIsSelected() {
		TabSelection selection = select(Set.of(), tab("a", 2));
		selection.showResults(List.of());

		selection.moveSlot(1);
		selection.moveVariant(1);
		assertEquals("nothing", selected(selection));
		assertEquals(0, selection.variantCount());
		assertEquals(0, selection.variantIndex());
		assertTrue(selection.slots().isEmpty());

		selection.leaveSearch();
		assertEquals("a/0/0", selected(selection));
	}

	@Test
	void newTabsKeepTheSelectedResultAndTheTabBehindIt() {
		TabSelection earlier = select(Set.of(), tab("a", 1), tab("b", 1, 2));
		earlier.selectTab("b");
		earlier.selectSlot(1);
		earlier.moveVariant(1);
		earlier.showResults(tab("x", 1, 3).slots());
		earlier.selectSlot(1);
		earlier.moveVariant(2);
		Optional<ResourceLocation> recipe = earlier.variant().map(ResolvedTabs.Variant::recipeId);

		TabSelection later = select(Set.of("x/1/0"), tab("new", 1), tab("b", 1, 2));
		later.restore(earlier);
		assertEquals("b/1/1", selected(later));
		later.updateResults(tab("x", 1, 3, 1).slots(), recipe);
		assertEquals("x/1/2", selected(later));
		later.updateResults(tab("y", 1).slots(), recipe);
		assertEquals("y/0/0", selected(later));
		later.updateResults(List.of(), recipe);
		assertEquals("nothing", selected(later));
		later.leaveSearch();
		assertEquals("b/1/1", selected(later));
	}

	@Test
	void theTabOfTheSelectedResultIsLitAndScrolledIntoView() {
		TabSelection selection = select(Set.of(), tab("a", 1), tab("b", 2), tab("c", 1), tab("d", 1, 2));
		assertEquals(0, selection.litTab());

		selection.showResults(slots(recipes("b/0/0", "d/1/1"), recipes("a/0/0")));
		assertEquals(1, selection.litTab());
		assertEquals(0, selection.firstTab());
		assertEquals("a", selection.tab().id());
		selection.moveVariant(1);
		assertEquals(3, selection.litTab());
		assertEquals(2, selection.firstTab());
		selection.moveSlot(1);
		assertEquals(0, selection.litTab());
		assertEquals(0, selection.firstTab());
		selection.selectSlot(0);
		assertEquals(3, selection.litTab());
		selection.showResults(slots(recipes("c/0/0")));
		assertEquals(2, selection.litTab());
	}

	@Test
	void aRecipeInSeveralPlacesLivesInTheFirst() {
		ResolvedTabs.Tab twice = new ResolvedTabs.Tab("twice", "twice", null, false, slots(recipes("b/0/0", "a/0/1"), recipes("b/0/0")));
		TabSelection selection = select(Set.of(), twice, tab("a", 2), tab("b", 1));

		selection.showResults(slots(recipes("a/0/1")));
		assertEquals(0, selection.litTab());
		selection.goToResult();
		assertEquals("twice", selection.tab().id());
		assertEquals(0, selection.slotIndex());
		assertEquals(1, selection.variantIndex());
		selection.showResults(slots(recipes("b/0/0")));
		selection.goToResult();
		assertEquals(0, selection.slotIndex());
		assertEquals(0, selection.variantIndex());
	}

	@Test
	void goingToTheResultSelectsExactlyThatRecipe() {
		TabSelection selection = select(Set.of("d/4/0"), tab("a", 1), tab("b", 1), tab("c", 1), tab("d", 1, 1, 1, 1, 3, 1));
		selection.showResults(slots(recipes("a/0/0"), recipes("d/4/1", "d/4/2")));
		selection.moveSlot(1);
		selection.moveVariant(1);

		selection.goToResult();
		assertFalse(selection.isSearching());
		assertEquals("d/4/2", selected(selection));
		assertEquals("d", selection.tab().id());
		assertEquals(3, selection.litTab());
		assertEquals(4, selection.slotIndex());
		assertEquals(2, selection.variantIndex());
		assertEquals(2, selection.firstTab());
		assertEquals(2, selection.firstSlot());
	}

	@Test
	void leavingTheSearchReturnsHoweverOftenTheLitTabMoved() {
		TabSelection selection = select(Set.of(), tab("a", 1), tab("b", 1), tab("c", 1, 1, 1, 1, 2), tab("d", 1));
		selection.selectTab("c");
		selection.selectSlot(4);
		selection.moveVariant(1);

		selection.showResults(slots(recipes("a/0/0"), recipes("d/0/0")));
		assertEquals(0, selection.firstTab());
		selection.moveSlot(1);
		selection.showResults(List.of());
		selection.showResults(slots(recipes("b/0/0")));
		selection.leaveSearch();
		assertEquals("c/4/1", selected(selection));
		assertEquals(2, selection.litTab());
		assertEquals(1, selection.firstTab());
		assertEquals(2, selection.firstSlot());
	}

	@Test
	void withoutResultsNoTabIsLitAndTheSearchEndsWhereItBegan() {
		TabSelection selection = select(Set.of(), tab("a", 1), tab("b", 1, 1), tab("c", 1));
		selection.selectTab("b");
		selection.selectSlot(1);

		selection.showResults(slots(recipes("c/0/0")));
		selection.showResults(List.of());
		assertEquals(TabSelection.NO_TAB, selection.litTab());
		selection.goToResult();
		assertFalse(selection.isSearching());
		assertEquals("b/1/0", selected(selection));
		assertEquals(0, selection.firstTab());
	}

	@Test
	void nextAndPreviousTabCountFromTheLitTab() {
		TabSelection selection = select(Set.of(), tab("a", 1), tab("b", 1), tab("c", 1), tab("d", 1), tab("e", 1));

		selection.showResults(slots(recipes("d/0/0")));
		selection.moveTab(1);
		assertFalse(selection.isSearching());
		assertEquals("e/0/0", selected(selection));
		assertEquals(3, selection.firstTab());

		selection.showResults(slots(recipes("a/0/0")));
		selection.moveTab(-1);
		assertEquals("e/0/0", selected(selection));

		// A click on a tab must not scroll away from what the search was showing.
		selection.showResults(slots(recipes("b/0/0")));
		assertEquals(1, selection.firstTab());
		selection.selectTab(2);
		assertEquals(1, selection.firstTab());
	}

	@Test
	void newTabsDuringASearchLightTheTabTheResultIsInNow() {
		TabSelection earlier = select(Set.of(), tab("a", 1, 1), tab("b", 2));
		earlier.selectSlot(1);
		earlier.showResults(slots(recipes("b/0/0", "b/0/1")));
		earlier.moveVariant(1);
		Optional<ResourceLocation> recipe = earlier.variant().map(ResolvedTabs.Variant::recipeId);

		ResolvedTabs.Tab moved = new ResolvedTabs.Tab("moved", "moved", null, true, tab("b", 2).slots());
		TabSelection later = select(Set.of(), tab("a", 1, 1), tab("c", 1), tab("d", 1), moved);
		later.restore(earlier);
		later.updateResults(slots(recipes("b/0/0", "b/0/1")), recipe);
		assertEquals("b/0/1", selected(later));
		assertEquals(3, later.litTab());
		assertEquals(2, later.firstTab());
		later.leaveSearch();
		assertEquals("a/1/0", selected(later));
		assertEquals(0, later.firstTab());
	}

	@Test
	void refusesAnEmptyLayout() {
		assertThrows(IllegalArgumentException.class, () -> select(Set.of()));
	}

	/** Shows 2 tabs and 3 slots at once. */
	private static TabSelection select(Set<String> craftable, ResolvedTabs.Tab... tabs) {
		return new TabSelection(new ResolvedTabs(List.of(tabs)), 2, 3, variant -> craftable.contains(variant.recipeId().getPath()));
	}

	private static ResolvedTabs.Tab tab(String id, int... variantCounts) {
		List<ResolvedTabs.Slot> slots = new ArrayList<>();
		for (int count : variantCounts) {
			List<ResolvedTabs.Variant> variants = new ArrayList<>();
			for (int variant = 0; variant < count; variant++) {
				variants.add(new ResolvedTabs.Variant(ResourceLocation.withDefaultNamespace(id + "/" + slots.size() + "/" + variant), null));
			}
			slots.add(new ResolvedTabs.Slot(variants));
		}
		return new ResolvedTabs.Tab(id, id, null, false, slots);
	}

	@SafeVarargs
	private static List<ResolvedTabs.Slot> slots(List<ResolvedTabs.Variant>... slots) {
		return Arrays.stream(slots).map(ResolvedTabs.Slot::new).toList();
	}

	private static List<ResolvedTabs.Variant> recipes(String... paths) {
		return Arrays.stream(paths).map(path -> new ResolvedTabs.Variant(ResourceLocation.withDefaultNamespace(path), null)).toList();
	}

	private static String selected(TabSelection selection) {
		return selection.variant().map(variant -> variant.recipeId().getPath()).orElse("nothing");
	}
}
