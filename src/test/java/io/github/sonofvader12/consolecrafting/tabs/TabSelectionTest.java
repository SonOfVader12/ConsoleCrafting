package io.github.sonofvader12.consolecrafting.tabs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.ArrayList;
import java.util.List;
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

	private static String selected(TabSelection selection) {
		return selection.variant().recipeId().getPath();
	}
}
