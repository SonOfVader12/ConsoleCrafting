package io.github.sonofvader12.consolecrafting.tabs;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

class RecipeSearchTest {
	/** Names by recipe. Each name stands for one recipe, so using it twice means the same recipe twice. */
	private final Map<ResourceLocation, String> names = new HashMap<>();

	@Test
	void everyWordMustOccurInAnyOrder() {
		RecipeSearch search = search(tab(slot("Oak Stairs", "Birch Stairs"), slot("Oak Planks")));

		assertEquals("[[Oak Stairs]]", found(search, "stairs oak"));
		assertEquals("[[Oak Stairs]]", found(search, "ta ak"));
		assertEquals("[]", found(search, "oak stairs birch"));
		assertEquals("[]", found(search, "oakstairs"));
	}

	@Test
	void caseSpacingAndAccentsDoNotMatter() {
		RecipeSearch search = search(tab(slot("Pok\u00e9 Ball"), slot("\u0419\u043e\u0434"), slot("Stra\u00dfe"), slot("\u039f\u03b4\u03cc\u03c2")));

		assertEquals("[[Pok\u00e9 Ball]]", found(search, "poke"));
		assertEquals("[[Pok\u00e9 Ball]]", found(search, "  POK\u00c9 \t ball "));
		assertEquals("[[Pok\u00e9 Ball]]", found(search, "poke\u0301"));
		assertEquals("[[\u0419\u043e\u0434]]", found(search, "\u0439\u043e\u0434"));
		assertEquals("[[Stra\u00dfe]]", found(search, "strasse"));
		assertEquals("[[\u039f\u03b4\u03cc\u03c2]]", found(search, "\u03bf\u03b4\u03bf\u03c3"));
	}

	@Test
	void marksThatAreNotAccentsStillCount() {
		RecipeSearch search = search(tab(slot("\u30ab\u30ad"), slot("\u30ac\u30ad")));

		assertEquals("[[\u30ac\u30ad]]", found(search, "\u30ac"));
	}

	@Test
	void turkishSystemLocaleChangesNothing() {
		Locale before = Locale.getDefault();
		try {
			Locale.setDefault(Locale.forLanguageTag("tr-TR"));
			RecipeSearch search = search(tab(slot("Iron Pickaxe"), slot("Il\u0131k \u0130ksir")));

			assertEquals("[[Iron Pickaxe]]", found(search, "iron pick"));
			assertEquals("[[Iron Pickaxe]]", found(search, "IRON PICK"));
			assertEquals("[[Il\u0131k \u0130ksir]]", found(search, "\u0131l\u0131k iksir"));
			assertEquals("[[Il\u0131k \u0130ksir]]", found(search, "ilik \u0130ks\u0130r"));
		} finally {
			Locale.setDefault(before);
		}
	}

	@Test
	void slotsKeepOnlyTheirMatchesInOrder() {
		RecipeSearch search = search(
				tab(slot("Red Bed", "Blue Bed", "Red Wool", "Redstone Lamp"), slot("Torch")),
				tab(slot("Red Dye")));

		assertEquals("[[Red Bed, Red Wool, Redstone Lamp], [Red Dye]]", found(search, "red"));
	}

	@Test
	void slotsThatStartWithTheTextComeFirstAndTheRestKeepTabOrder() {
		RecipeSearch search = search(
				tab(slot("Dark Oak Door"), slot("Spruce Boat", "Oak Boat"), slot("Pale Oak Sign")),
				tab(slot("Oak Door"), slot("Dark Oak Log")));

		assertEquals("[[Oak Boat], [Oak Door], [Dark Oak Door], [Pale Oak Sign], [Dark Oak Log]]", found(search, "oak"));
		assertEquals("[[Oak Door], [Dark Oak Door]]", found(search, "oak do"));
		assertEquals("[[Dark Oak Door], [Oak Door]]", found(search, "door oak"));
	}

	@Test
	void recipesInSeveralPlacesShowOnce() {
		RecipeSearch search = search(tab(slot("Torch", "Torch"), slot("Torch")), tab(slot("Soul Torch", "Torch")));

		assertEquals("[[Torch], [Soul Torch]]", found(search, "torch"));
	}

	/** The first place of a recipe is where the results show it, and Favorites comes first among the tabs. */
	@Test
	void favoritesDoNotReplaceTheRegularPlace() {
		ResolvedTabs.Tab favorites = new ResolvedTabs.Tab("my_favorites", "F", null, false, List.of(slot("Oak Planks"), slot("Oak Only Here")));
		RecipeSearch search = search(favorites, tab(slot("Oak Stairs")), tab(slot("Oak Planks", "Birch Planks")));

		assertEquals("[[Oak Stairs], [Oak Planks], [Oak Only Here]]", found(search, "oak"));
		assertEquals("[[Oak Planks, Birch Planks]]", found(search, "planks"));
	}

	@Test
	void recipesForTheSameItemAllShow() {
		RecipeSearch search = new RecipeSearch(tabs(tab(slot("Stick from planks", "Stick from bamboo"))), variant -> "Stick");

		assertEquals("[[Stick from planks, Stick from bamboo]]", found(search, "stick"));
	}

	@Test
	void blankTextIsNoSearch() {
		RecipeSearch search = search(tab(slot("Torch")));

		for (String blank : List.of("", " ", " \t\u00a0\u3000", "\u0301")) {
			assertFalse(RecipeSearch.isSearch(blank));
			assertEquals("[]", found(search, blank));
		}
		assertTrue(RecipeSearch.isSearch(" a "));
	}

	@Test
	void specialCharactersAreOrdinaryText() {
		RecipeSearch search = search(tab(slot("TNT (Large) [x2] 50% a\\b"), slot("Torch")));

		assertEquals("[]", found(search, ".*"));
		assertEquals("[]", found(search, "t.rch"));
		assertEquals("[]", found(search, "^torch$"));
		assertEquals(1, search.find("(large) [x2]").size());
		assertEquals(1, search.find("50% a\\b").size());
		assertEquals(0, search.find("(").getFirst().variants().indexOf(search.find("[").getFirst().variants().getFirst()));
	}

	@Test
	void namesAreReadOnceHoweverOftenThePlayerTypes() {
		AtomicInteger reads = new AtomicInteger();
		RecipeSearch search = new RecipeSearch(tabs(tab(slot("Torch", "Lantern"))), variant -> {
			reads.incrementAndGet();
			return names.get(variant.recipeId());
		});
		search.find("t");
		search.find("to");
		assertEquals(2, reads.get());
	}

	private RecipeSearch search(ResolvedTabs.Tab... tabs) {
		return new RecipeSearch(tabs(tabs), variant -> names.get(variant.recipeId()));
	}

	private static ResolvedTabs tabs(ResolvedTabs.Tab... tabs) {
		return new ResolvedTabs(List.of(tabs));
	}

	private static ResolvedTabs.Tab tab(ResolvedTabs.Slot... slots) {
		return new ResolvedTabs.Tab("tab", "Tab", null, false, List.of(slots));
	}

	private ResolvedTabs.Slot slot(String... variantNames) {
		List<ResolvedTabs.Variant> variants = new ArrayList<>();
		for (String name : variantNames) {
			ResourceLocation id = ResourceLocation.withDefaultNamespace("recipe_" + Integer.toHexString(name.hashCode()));
			names.put(id, name);
			variants.add(new ResolvedTabs.Variant(id, null));
		}
		return new ResolvedTabs.Slot(variants);
	}

	private String found(RecipeSearch search, String text) {
		return search.find(text).stream()
				.map(slot -> slot.variants().stream().map(variant -> names.get(variant.recipeId())).toList())
				.toList().toString();
	}
}
